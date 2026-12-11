#!/bin/sh
set -e

repo_root="$(cd "$SRCROOT/../.." && pwd)"
framework="$TARGET_BUILD_DIR/$FRAMEWORKS_FOLDER_PATH/OpenCodeMarkdownCore.framework"
# FRAMEWORK_SEARCH_PATHS: Swift compiles against this copy.
search_path_framework="$repo_root/shared/markdown-core/build/xcode-frameworks/$CONFIGURATION/$SDK_NAME/OpenCodeMarkdownCore.framework"
# Lives in DerivedData, so a clean build drops it with the framework copy.
stamp="$DERIVED_FILE_DIR/opencode-markdown-core-inputs"

# Fingerprint everything the framework is built from: the Kotlin modules it
# compiles, the Gradle build files every Gradle run configures, this script, and
# the build settings the Kotlin Gradle plugin reads. Contents, not timestamps,
# so a checkout that restores the same files still matches.
inputs_fingerprint() {
  {
    cd "$repo_root"
    find shared/markdown-core shared/highlight-core shared/highlight-bench android/gradle \
      \( -name build -o -name .gradle -o -name .kotlin \) -prune -o -type f -print
    ls android/*.gradle.kts android/gradle.properties android/gradlew
    echo "ios/OpenCode Mobile/compile-opencode-markdown-core.sh"
  } | LC_ALL=C sort | (cd "$repo_root" && tr '\n' '\0' | xargs -0 shasum -a 256)
  echo "CONFIGURATION=$CONFIGURATION KOTLIN_FRAMEWORK_BUILD_TYPE=${KOTLIN_FRAMEWORK_BUILD_TYPE:-}"
  echo "SDK_NAME=$SDK_NAME ARCHS=$ARCHS PLATFORM_NAME=$PLATFORM_NAME"
  echo "XCODE_PRODUCT_BUILD_VERSION=${XCODE_PRODUCT_BUILD_VERSION:-} FRAMEWORK=$framework"
}

# The inputs fingerprint plus the two framework binaries this build last
# produced. Another checkout or DerivedData folder that rebuilds the shared
# search-path copy changes its binary, so that is caught too.
build_state() {
  printf '%s\n' "$fingerprint"
  shasum -a 256 "$framework/OpenCodeMarkdownCore" "$search_path_framework/OpenCodeMarkdownCore" 2>/dev/null | cut -d' ' -f1
}

# Gradle takes 10–90 s even when nothing changed (daemon start, configuration,
# up-to-date checks), and this phase runs on every build. Skip it when the inputs
# and both framework copies match what the last run here produced. Archives
# always run Gradle; set OPENCODE_ALWAYS_BUILD_MARKDOWN_CORE=1 to force it.
fingerprint=""
if [ "${ACTION:-build}" != "install" ] && [ "${OPENCODE_ALWAYS_BUILD_MARKDOWN_CORE:-0}" != "1" ]; then
  fingerprint="$(inputs_fingerprint | shasum -a 256 | cut -d' ' -f1)"
  if [ -f "$stamp" ] && [ -f "$framework/OpenCodeMarkdownCore" ] &&
    [ -f "$search_path_framework/OpenCodeMarkdownCore" ] &&
    [ "$(build_state)" = "$(cat "$stamp")" ]; then
    echo "OpenCodeMarkdownCore inputs unchanged since the last build; skipping Gradle."
    exit 0
  fi
fi

if [ -z "${JAVA_HOME:-}" ]; then
  if command -v /usr/libexec/java_home >/dev/null 2>&1 && /usr/libexec/java_home -v 17 >/dev/null 2>&1; then
    export JAVA_HOME="$(/usr/libexec/java_home -v 17)"
  elif [ -d "/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home" ]; then
    export JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
  elif [ -d "/Applications/Android Studio.app/Contents/jbr/Contents/Home" ]; then
    export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
  fi
fi

# Drop the stamp first so a failed Gradle run never leaves one behind.
rm -f "$stamp"

cd "$repo_root/android"
# KMP codesigns when EXPANDED_CODE_SIGN_IDENTITY is present (inherited from
# Xcode), including as an empty string. Empty → codesign --sign "" →
# "no identity found". Nested Gradle also cannot use the Mac Mini keychain
# (errSecInternalComponent). Unset so Gradle only embeds; this script signs
# with Xcode's identity afterward when signing is allowed.
env -u EXPANDED_CODE_SIGN_IDENTITY \
  CODE_SIGNING_ALLOWED=NO \
  ./gradlew :markdown-core:embedAndSignAppleFrameworkForXcode

if [ "${CODE_SIGNING_ALLOWED:-YES}" != "NO" ] && [ -d "$framework" ]; then
  identity="${EXPANDED_CODE_SIGN_IDENTITY:-}"
  if [ -n "$identity" ]; then
    /usr/bin/codesign --force --sign "$identity" --generate-entitlement-der "$framework"
  fi
fi

if [ -n "$fingerprint" ] && [ -f "$framework/OpenCodeMarkdownCore" ] &&
  [ -f "$search_path_framework/OpenCodeMarkdownCore" ]; then
  mkdir -p "$DERIVED_FILE_DIR"
  build_state > "$stamp"
fi
