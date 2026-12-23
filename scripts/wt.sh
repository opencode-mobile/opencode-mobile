#!/usr/bin/env bash
# Create and remove the worktrees feature work happens in.
#
# Usage: scripts/wt.sh new <issue-number> [slug]   branch named per AGENTS.md
#        scripts/wt.sh new <branch>                e.g. chore/local-dev-tooling
#        scripts/wt.sh done [<path>|<branch>]      default: this worktree
#
# new:  branches from a freshly fetched origin/main into a folder next to the
#       main checkout and writes the Android SDK path.
# done: removes the worktree, its build folder and its local branch, but only
#       when nothing is uncommitted, every commit is on main or in a merged pull
#       request, and no ignored files are left besides build output. Git would
#       delete ignored files (prototypes, .env, research) without a word.
set -euo pipefail

gh="${GH:-gh}"
die() { echo "wt: $*" >&2; exit 1; }
usage() { sed -n 's/^# \{0,1\}//; 4,6p' "${BASH_SOURCE[0]}" >&2; exit 2; }

main_checkout="$(git worktree list --porcelain | sed -n '1s/^worktree //p')"
[[ -n "${main_checkout}" ]] || die "not in a git repository"

slugify() {
  printf '%s' "$1" | tr '[:upper:]' '[:lower:]' | LC_ALL=C sed -E 's/[^a-z0-9]+/-/g; s/^-+//; s/-+$//'
}

issue_branch() {
  local number="$1" slug="${2:-}" title kind key
  title="$("${gh}" issue view "${number}" --json title -q .title)" || die "cannot read issue #${number}"
  kind=feature
  if "${gh}" issue view "${number}" --json labels -q '.labels[].name' | grep -qix bug; then kind=fix; fi
  key="${number}"
  if [[ "${title}" =~ ^OPE-([0-9]+): ]]; then
    key="ope-${BASH_REMATCH[1]}"
    title="${title#*:}"
  fi
  slug="$(slugify "${slug:-${title}}")"
  printf '%s/%s-%s' "${kind}" "${key}" "${slug}" | cut -c1-80 | sed -E 's/-+$//'
}

new_worktree() {
  local branch path sdk
  [[ $# -ge 1 && $# -le 2 ]] || usage
  if [[ "$1" =~ ^#?([0-9]+)$ ]]; then
    branch="$(issue_branch "${BASH_REMATCH[1]}" "${2:-}")"
  else
    [[ $# -eq 1 ]] || usage
    branch="$1"
    [[ "${branch}" == */* ]] || die "branch needs a prefix such as feature/, fix/ or chore/"
  fi
  path="$(dirname "${main_checkout}")/$(basename "${main_checkout}")-$(slugify "${branch#*/}" | cut -c1-40 | sed -E 's/-+$//')"
  [[ ! -e "${path}" ]] || die "${path} already exists"
  git fetch -q origin
  if git show-ref -q --verify "refs/heads/${branch}"; then
    echo "wt: reusing the existing local branch, $(git rev-list --count "${branch}..origin/main") commits behind main" >&2
    git worktree add -q "${path}" "${branch}"
  elif git show-ref -q --verify "refs/remotes/origin/${branch}"; then
    git worktree add -q --track -b "${branch}" "${path}" "origin/${branch}"
  else
    git worktree add -q --no-track -b "${branch}" "${path}" origin/main
  fi
  sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-${HOME}/Library/Android/sdk}}"
  if [[ -d "${sdk}" ]]; then
    printf 'sdk.dir=%s\n' "${sdk}" > "${path}/android/local.properties"
  fi
  echo "wt: ${branch}" >&2
  echo "${path}"
}

# Every commit on the branch is on main, or in a merged pull request from it.
is_merged() {
  local branch="$1" tip oid
  tip="$(git rev-parse "refs/heads/${branch}")"
  if git merge-base --is-ancestor "${tip}" origin/main; then return 0; fi
  for oid in $("${gh}" pr list --state merged --head "${branch}" --json headRefOid -q '.[].headRefOid'); do
    if [[ "${oid}" == "${tip}" ]] || git merge-base --is-ancestor "${tip}" "${oid}" 2>/dev/null; then return 0; fi
  done
  return 1
}

# finish <path> <branch>: prints why not and returns 1 when it must stay.
finish() {
  local path="$1" branch="$2" ignored
  if [[ "${path}" == "${main_checkout}" ]]; then echo "wt: keeping the main checkout" >&2; return 1; fi
  if [[ -z "${branch}" ]]; then echo "wt: keeping ${path}: no branch checked out" >&2; return 1; fi
  if [[ -n "$(git -C "${path}" status --porcelain)" ]]; then
    echo "wt: keeping ${path}: uncommitted changes" >&2; return 1
  fi
  if ! is_merged "${branch}"; then echo "wt: keeping ${path}: ${branch} has unmerged commits" >&2; return 1; fi
  ignored="$(git -C "${path}" ls-files --others --ignored --exclude-standard --directory \
    | grep -vE '(^|/)(build|node_modules|\.gradle|\.kotlin|\.cxx|\.swiftpm|DerivedData|xcuserdata)/$|(^|/)(local\.properties|\.DS_Store)$' || true)"
  if [[ -n "${ignored}" ]]; then
    echo "wt: keeping ${path}: move or delete these ignored files first:" >&2
    printf '%s\n' "${ignored}" | head -20 >&2
    return 1
  fi
  git -C "${main_checkout}" worktree remove "${path}"
  git -C "${main_checkout}" branch -q -D "${branch}"
  echo "wt: removed ${path} and ${branch}"
}

# "path<TAB>branch" per worktree.
worktrees() {
  git worktree list --porcelain | awk '
    /^worktree / { path = substr($0, 10); branch = "" }
    /^branch / { branch = substr($0, 19) }
    /^$/ { if (path != "") print path "\t" branch; path = "" }
    END { if (path != "") print path "\t" branch }'
}

command="${1:-}"
[[ $# -eq 0 ]] || shift
case "${command}" in
  new) new_worktree "$@" ;;
  done)
    [[ $# -le 1 ]] || usage
    target="${1:-$(git rev-parse --show-toplevel)}"
    if [[ -d "${target}" ]]; then target="$(cd "${target}" && pwd -P)"; fi
    match="$(worktrees | awk -F'\t' -v t="${target}" '$1 == t || $2 == t')"
    [[ -n "${match}" ]] || die "no worktree for ${target}"
    git fetch -q origin
    finish "${match%%$'\t'*}" "${match#*$'\t'}"
    ;;
  *) usage ;;
esac
