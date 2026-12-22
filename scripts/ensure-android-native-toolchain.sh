#!/usr/bin/env bash
set -euo pipefail

# Installs the NDK and CMake that :voice-engine's native library builds with when a
# runner does not have them, and checks for the `patch` tool that build needs.
# Every app that links :voice-engine (OpenCode Mobile and Hex Code) builds it when
# it assembles or bundles, not when it runs unit tests or lint.
#
# The versions come from shared/voice-engine/adapter/android/build.gradle.kts
# (ndkVersion, and externalNativeBuild's cmake version), so there is one place to
# change them. android/app's ndkVersion, for release native symbols, is the same NDK.
#
# The native build also downloads transcribe.cpp from codeload.github.com, so the
# runner needs HTTPS access to GitHub.
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ENGINE_BUILD="${ROOT}/shared/voice-engine/adapter/android/build.gradle.kts"
CMDLINE_TOOLS_VERSION="${ANDROID_CMDLINE_TOOLS_VERSION:-14742923}"

ndk_version="$(sed -nE 's/^[[:space:]]*ndkVersion = "([0-9.]+)".*/\1/p' "$ENGINE_BUILD" | head -1)"
cmake_version="$(sed -nE 's/^[[:space:]]*version = "([0-9.]+)".*/\1/p' "$ENGINE_BUILD" | head -1)"
if [[ -z "$ndk_version" || -z "$cmake_version" ]]; then
  echo "Could not read ndkVersion and the CMake version from ${ENGINE_BUILD}." >&2
  exit 1
fi

sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
if [[ -z "$sdk" && -f "${ROOT}/android/local.properties" ]]; then
  sdk="$(sed -n 's/^sdk.dir=//p' "${ROOT}/android/local.properties" | head -1)"
fi
if [[ -z "$sdk" || ! -d "$sdk" ]]; then
  echo "Android SDK not found. Set ANDROID_HOME or android/local.properties sdk.dir." >&2
  exit 1
fi

packages=()
if [[ ! -d "${sdk}/ndk/${ndk_version}" ]]; then
  packages+=("ndk;${ndk_version}")
fi
if [[ ! -d "${sdk}/cmake/${cmake_version}" ]]; then
  packages+=("cmake;${cmake_version}")
fi

pick_manager() {
  local candidate
  for candidate in \
    "${sdk}/cmdline-tools/latest/bin/sdkmanager" \
    "${sdk}/cmdline-tools/latest-2/bin/sdkmanager"
  do
    if [[ -f "$candidate" ]]; then
      echo "$candidate"
      return 0
    fi
  done
  if [[ -d "${sdk}/cmdline-tools" ]]; then
    find "${sdk}/cmdline-tools" -type f -name sdkmanager -print -quit || true
  fi
  command -v sdkmanager || true
}

install_cmdline_tools() {
  local host tmp
  case "$(uname -s)" in
    Darwin) host=mac ;;
    Linux) host=linux ;;
    *)
      echo "Cannot download cmdline-tools on $(uname -s)" >&2
      return 1
      ;;
  esac
  tmp="$(mktemp -d)"
  curl -fsSL -o "${tmp}/cmdtools.zip" \
    "https://dl.google.com/android/repository/commandlinetools-${host}-${CMDLINE_TOOLS_VERSION}_latest.zip"
  unzip -q "${tmp}/cmdtools.zip" -d "${tmp}/cmdtools"
  mkdir -p "${sdk}/cmdline-tools"
  rm -rf "${sdk}/cmdline-tools/latest"
  mv "${tmp}/cmdtools/cmdline-tools" "${sdk}/cmdline-tools/latest"
  rm -rf "${tmp}"
  echo "Installed Android cmdline-tools ${CMDLINE_TOOLS_VERSION} into ${sdk}/cmdline-tools/latest"
}

if [[ ${#packages[@]} -eq 0 ]]; then
  echo "NDK ${ndk_version} and CMake ${cmake_version} already installed at ${sdk}"
else
  manager="$(pick_manager | head -1)"
  if [[ -z "$manager" ]]; then
    install_cmdline_tools
    manager="$(pick_manager | head -1)"
  fi
  # `yes` dies of SIGPIPE once sdkmanager exits, which pipefail would report as a failure;
  # the directory checks below decide instead.
  set +o pipefail
  yes | "$manager" --sdk_root="$sdk" "${packages[@]}" || true
  set -o pipefail
  for dir in "ndk/${ndk_version}" "cmake/${cmake_version}"; do
    if [[ ! -d "${sdk}/${dir}" ]]; then
      echo "Failed to install ${dir} into ${sdk}" >&2
      exit 1
    fi
  done
fi

# CMakeLists.txt applies its patches to transcribe.cpp with `patch` (find_program ... REQUIRED).
# A runner without it fails inside Gradle with a CMake error; say so here instead. It needs a
# system package (patch on Debian, Ubuntu and Fedora), which this script cannot install.
if ! command -v patch >/dev/null 2>&1; then
  echo "The 'patch' tool is not on PATH. :voice-engine's native build needs it: install the" >&2
  echo "system package 'patch' on this runner." >&2
  exit 1
fi
echo "patch: $(command -v patch)"
