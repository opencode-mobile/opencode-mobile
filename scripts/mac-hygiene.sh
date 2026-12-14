#!/usr/bin/env bash
# Keep the shared macOS machine (CI runner and agent workstation) within bounds:
# disk caches that grow without limit, simulators and emulators left running.
#
# Usage: scripts/mac-hygiene.sh [--apply] [--if-free-below GB] [--stop-idle-devices HOURS]
#
# Without --apply it only reports what it would do. With --if-free-below it
# does the disk part only when the start volume has less than GB free (so CI
# can call it before every job at no cost). --stop-idle-devices shuts down
# simulators that are not CI's and emulators that have been up for longer
# than HOURS.
#
# Disk:
# - Xcode's compilation cache (DerivedData/CompilationCache.noindex): removed
#   when larger than $COMPILATION_CACHE_CAP_GB (default 6). Builds also cap it
#   with COMPILATION_CACHE_LIMIT_SIZE; this catches builds that don't.
# - DerivedData folders not built in $DERIVED_DATA_MAX_DAYS (default 7) days.
# - Simulators: unavailable ones; ones not booted in $SIMULATOR_MAX_DAYS
#   (default 14) days, except the shared ones ($KEEP_SIMULATORS).
# - Kotlin/Native toolchains other than the newest in ~/.konan.
# - Gradle wrapper distributions not used in 30 days.
# - Git worktrees of this repository whose branch is merged or gone are only
#   listed: removing one is the owner's call.
set -uo pipefail

apply=0
free_below=""
idle_hours=""
while [[ $# -gt 0 ]]; do
  case "$1" in
    --apply) apply=1 ;;
    --if-free-below) free_below="$2"; shift ;;
    --stop-idle-devices) idle_hours="$2"; shift ;;
    *) echo "usage: scripts/mac-hygiene.sh [--apply] [--if-free-below GB] [--stop-idle-devices HOURS]" >&2; exit 2 ;;
  esac
  shift
done

cap_gb="${COMPILATION_CACHE_CAP_GB:-6}"
dd_days="${DERIVED_DATA_MAX_DAYS:-7}"
sim_days="${SIMULATOR_MAX_DAYS:-14}"
keep_sims="${KEEP_SIMULATORS:-OpenCode Mobile CI|Hex Code CI|OpenCode Mobile Agent}"
derived_data="${HOME}/Library/Developer/Xcode/DerivedData"
repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
summary=()

note() { echo "mac-hygiene: $*"; summary+=("$*"); }
free_gb() { df -g / | awk 'NR==2 {print $4}'; }
size_gb() { du -sg "$1" 2>/dev/null | awk '{print $1}'; }
remove() { # remove <path> <why>
  local size
  size="$(du -sh "$1" 2>/dev/null | awk '{print $1}')"
  if [[ "${apply}" -eq 1 ]]; then
    rm -rf "$1" && note "removed ${1/#${HOME}/~} (${size}): $2"
  else
    note "would remove ${1/#${HOME}/~} (${size}): $2"
  fi
}

# Days since a path last changed (0 when missing).
age_days() {
  local mtime
  mtime="$(stat -f %m "$1" 2>/dev/null || echo 0)"
  echo $(( ($(date +%s) - mtime) / 86400 ))
}

stop_idle_devices() {
  local limit=$(( $1 * 3600 ))
  # Simulators: each booted one runs a launchd_sim whose arguments name its device.
  while read -r etime command; do
    local udid secs name
    udid="$(grep -oE '[0-9A-F]{8}-[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{12}' <<<"${command}" | head -1)"
    [[ -n "${udid}" ]] || continue
    secs="$(awk -F'[-:]' '{ if (NF==4) print $1*86400+$2*3600+$3*60+$4; else if (NF==3) print $1*3600+$2*60+$3; else print $1*60+$2 }' <<<"${etime}")"
    name="$(xcrun simctl list devices | grep "${udid}" | sed -E 's/^ *(.*) \([0-9A-F-]{36}\).*/\1/')"
    [[ "${name}" == *" CI" ]] && continue
    if (( secs > limit )); then
      if [[ "${apply}" -eq 1 ]]; then
        xcrun simctl shutdown "${udid}" >/dev/null 2>&1 && note "shut down simulator \"${name}\", up ${etime}"
      else
        note "would shut down simulator \"${name}\", up ${etime}"
      fi
    fi
  done < <(ps -axo etime=,command= | grep '[l]aunchd_sim')
  # Emulators.
  while read -r pid etime; do
    local secs
    secs="$(awk -F'[-:]' '{ if (NF==4) print $1*86400+$2*3600+$3*60+$4; else if (NF==3) print $1*3600+$2*60+$3; else print $1*60+$2 }' <<<"${etime}")"
    if (( secs > limit )); then
      if [[ "${apply}" -eq 1 ]]; then
        kill "${pid}" 2>/dev/null && note "stopped an emulator up ${etime}"
      else
        note "would stop an emulator up ${etime}"
      fi
    fi
  done < <(ps -axo pid=,etime=,comm= | awk '/qemu-system/ {print $1, $2}')
}

clean_disk() {
  # Compilation cache over its cap.
  local cas="${derived_data}/CompilationCache.noindex"
  if [[ -d "${cas}" ]] && (( $(size_gb "${cas}") > cap_gb )); then
    remove "${cas}" "compilation cache over ${cap_gb} GB"
  fi
  # DerivedData folders not built recently. A folder's Logs/Build changes on every build.
  for dir in "${derived_data}"/*/; do
    dir="${dir%/}"
    case "$(basename "${dir}")" in
      CompilationCache.noindex|SDKExplicitPrecompiledModules|ModuleCache.noindex) continue ;;
    esac
    local marker="${dir}/Logs/Build"
    [[ -d "${marker}" ]] || marker="${dir}"
    if (( $(age_days "${marker}") > dd_days )); then
      remove "${dir}" "not built in ${dd_days} days"
    fi
  done
  # Simulators.
  if [[ "${apply}" -eq 1 ]]; then
    xcrun simctl delete unavailable >/dev/null 2>&1 && note "deleted unavailable simulators"
  fi
  local devices="${HOME}/Library/Developer/CoreSimulator/Devices"
  for plist in "${devices}"/*/device.plist; do
    local udid name state
    udid="$(basename "$(dirname "${plist}")")"
    name="$(plutil -extract name raw "${plist}" 2>/dev/null)"
    state="$(plutil -extract state raw "${plist}" 2>/dev/null)"
    [[ -n "${name}" ]] || continue
    if [[ "${name}" =~ ^(${keep_sims})$ ]] || [[ "${state}" == "3" ]]; then
      continue # shared, or booted right now
    fi
    # CoreSimulator rewrites device.plist on every boot and shutdown.
    if (( $(age_days "${plist}") > sim_days )); then
      local size
      size="$(du -sh "$(dirname "${plist}")" 2>/dev/null | awk '{print $1}')"
      if [[ "${apply}" -eq 1 ]]; then
        xcrun simctl delete "${udid}" >/dev/null 2>&1 && note "deleted simulator \"${name}\" (${size}), not booted in ${sim_days} days"
      else
        note "would delete simulator \"${name}\" (${size}), not booted in ${sim_days} days"
      fi
    fi
  done
  # Kotlin/Native toolchains other than the newest.
  local newest=""
  newest="$(ls -dt "${HOME}"/.konan/kotlin-native-prebuilt-* 2>/dev/null | head -1)"
  for toolchain in "${HOME}"/.konan/kotlin-native-prebuilt-*; do
    [[ -d "${toolchain}" && "${toolchain}" != "${newest}" ]] || continue
    remove "${toolchain}" "older Kotlin/Native toolchain"
  done
  # Gradle wrapper distributions not used in 30 days.
  for dist in "${HOME}"/.gradle/wrapper/dists/*/; do
    dist="${dist%/}"
    [[ -d "${dist}" ]] || continue
    if (( $(age_days "${dist}") > 30 )); then
      remove "${dist}" "Gradle wrapper not used in 30 days"
    fi
  done
  # Worktrees whose branch was deleted on the remote (merged pull requests delete
  # theirs) or is already in main: listed only. Branches never pushed stay out.
  if git -C "${repo_root}" rev-parse --git-common-dir >/dev/null 2>&1; then
    git -C "${repo_root}" fetch -q --prune origin 2>/dev/null || true
    git -C "${repo_root}" worktree list --porcelain | awk '/^worktree /{w=$2} /^branch /{print w"\t"$2}' |
      while IFS=$'\t' read -r path ref; do
        local branch="${ref#refs/heads/}" track
        [[ "${branch}" == "main" ]] && continue
        track="$(git -C "${repo_root}" for-each-ref --format='%(upstream:track)' "${ref}")"
        if [[ "${track}" == "[gone]" ]] ||
          { [[ "$(git -C "${repo_root}" for-each-ref --format='%(upstream)' "${ref}")" == "refs/remotes/origin/${branch}" ]] &&
            git -C "${repo_root}" merge-base --is-ancestor "${ref}" origin/main 2>/dev/null; }; then
          echo "mac-hygiene: worktree whose branch was merged or deleted: ${path/#${HOME}/~} (${branch}, $(du -sh "${path}" 2>/dev/null | awk '{print $1}'))"
        fi
      done
  fi
}

before="$(free_gb)"
if [[ -n "${idle_hours}" ]]; then
  stop_idle_devices "${idle_hours}"
fi
if [[ -z "${free_below}" ]] || (( before < free_below )); then
  clean_disk
else
  echo "mac-hygiene: ${before} GB free, at least ${free_below} GB; disk cleanup skipped"
fi
after="$(free_gb)"
echo "mac-hygiene: free space ${before} GB -> ${after} GB$([[ "${apply}" -eq 1 ]] || echo " (dry run)")"

if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then
  {
    echo "### Mac hygiene"
    echo "Free space: ${before} GB → ${after} GB"
    # ${summary[@]+...}: macOS bash 3.2 treats an empty array as unset under set -u.
    for line in ${summary[@]+"${summary[@]}"}; do echo "- ${line}"; done
  } >> "${GITHUB_STEP_SUMMARY}"
fi
