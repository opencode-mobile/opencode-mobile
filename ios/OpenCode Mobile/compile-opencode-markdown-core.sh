#!/bin/sh
set -e

repo_root="$(cd "$SRCROOT/../.." && pwd)"
# The copy embedded in the app bundle.
framework="$TARGET_BUILD_DIR/$FRAMEWORKS_FOLDER_PATH/OpenCodeMarkdownCore.framework"
# Where Gradle writes the framework.
gradle_framework="$repo_root/shared/markdown-core/build/xcode-frameworks/$CONFIGURATION/$SDK_NAME/OpenCodeMarkdownCore.framework"
# FRAMEWORK_SEARCH_PATHS: Swift compiles against this copy. It lives in
# DerivedData, not in the checkout, so a `git clean` of the checkout (as CI
# does before every job) does not delete it.
search_path_framework="$BUILD_DIR/OpenCodeMarkdownCore/$CONFIGURATION/$SDK_NAME/OpenCodeMarkdownCore.framework"
# What the embedded copy was last made from; it lives in DerivedData with it.
embedded_stamp="$DERIVED_FILE_DIR/opencode-markdown-core-embedded"
# Frameworks built from the same inputs, kept across checkouts, branches, and
# DerivedData folders, most recently used first. Each is ~tens of MB.
cache_root="${OPENCODE_MARKDOWN_CORE_CACHE:-$HOME/Library/Caches/opencode-mobile/markdown-core}"
cache_keep=6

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
  echo "XCODE_PRODUCT_BUILD_VERSION=${XCODE_PRODUCT_BUILD_VERSION:-}"
}

# A hash of every file in framework $1, names and contents.
content_hash() {
  (cd "$1" && find . -type f -print0 | LC_ALL=C sort -z | xargs -0 shasum -a 256) | shasum -a 256 | cut -d' ' -f1
}

# Make $2 hold the same files as $1, writing only files whose bytes differ.
# Files that already match keep their timestamps: Swift's module cache follows
# header timestamps, so rewriting identical headers would recompile every file
# of the app. Prints "changed" when anything was written or removed.
sync_by_content() {
  src="$1" dst="$2" changed=""
  mkdir -p "$dst"
  (cd "$src" && find . -type f | LC_ALL=C sort) > "$DERIVED_FILE_DIR/.opencode-markdown-core-files"
  while IFS= read -r path; do
    if [ ! -f "$dst/$path" ] || ! cmp -s "$src/$path" "$dst/$path"; then
      rm -rf "${dst:?}/$path"
      mkdir -p "$(dirname "$dst/$path")"
      cp "$src/$path" "$dst/$path"
      changed=1
    fi
  done < "$DERIVED_FILE_DIR/.opencode-markdown-core-files"
  (cd "$dst" && find . -type f) | while IFS= read -r path; do
    if [ ! -f "$src/$path" ]; then
      rm -f "$dst/$path"
      echo removed
    fi
  done | grep -q removed && changed=1
  rm -f "$DERIVED_FILE_DIR/.opencode-markdown-core-files"
  if [ -n "$changed" ]; then echo changed; fi
}

mkdir -p "$DERIVED_FILE_DIR"

# Archives always build with Gradle and never read or write the cache, so a
# release never ships a framework another build produced. Set
# OPENCODE_ALWAYS_BUILD_MARKDOWN_CORE=1 to force Gradle for other builds too.
key=""
if [ "${ACTION:-build}" != "install" ] && [ "${OPENCODE_ALWAYS_BUILD_MARKDOWN_CORE:-0}" != "1" ]; then
  key="$(inputs_fingerprint | shasum -a 256 | cut -c1-32)"
fi
cached_framework="$cache_root/$key/OpenCodeMarkdownCore.framework"

if [ -n "$key" ] && [ -f "$cached_framework/OpenCodeMarkdownCore" ]; then
  echo "OpenCodeMarkdownCore inputs match cached build $key; skipping Gradle."
  touch "$cache_root/$key"
  source_framework="$cached_framework"
else
  if [ -z "${JAVA_HOME:-}" ]; then
    if command -v /usr/libexec/java_home >/dev/null 2>&1 && /usr/libexec/java_home -v 17 >/dev/null 2>&1; then
      export JAVA_HOME="$(/usr/libexec/java_home -v 17)"
    elif [ -d "/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home" ]; then
      export JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
    elif [ -d "/Applications/Android Studio.app/Contents/jbr/Contents/Home" ]; then
      export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
    fi
  fi
  # Gradle rewrites the embedded copy unsigned, so it must be embedded and
  # signed again below.
  rm -f "$embedded_stamp"
  # KMP codesigns when EXPANDED_CODE_SIGN_IDENTITY is present (inherited from
  # Xcode), including as an empty string. Empty → codesign --sign "" →
  # "no identity found". Nested Gradle also cannot use the Mac Mini keychain
  # (errSecInternalComponent). Unset so Gradle only embeds; this script signs
  # with Xcode's identity afterward when signing is allowed.
  # On CI, leave no Gradle or Kotlin daemon behind: they hold up to 7 GB on
  # the 8 GB macOS runner for hours after the job. Locally, keep them warm.
  daemon_args=""
  if [ -n "${CI:-}" ]; then
    daemon_args="--no-daemon -Pkotlin.compiler.execution.strategy=in-process"
  fi
  (
    cd "$repo_root/android"
    # shellcheck disable=SC2086 # daemon_args is a list of flags.
    env -u EXPANDED_CODE_SIGN_IDENTITY \
      CODE_SIGNING_ALLOWED=NO \
      ./gradlew $daemon_args :markdown-core:embedAndSignAppleFrameworkForXcode
  )
  source_framework="$gradle_framework"
  if [ -n "$key" ]; then
    # Publish atomically, so a build reading the cache never sees half a framework.
    mkdir -p "$cache_root"
    find "$cache_root" -maxdepth 1 -name '.incoming.*' -mmin +60 -exec rm -rf {} + 2>/dev/null || true
    staging="$(mktemp -d "$cache_root/.incoming.XXXXXX")"
    cp -R "$gradle_framework" "$staging/"
    if [ ! -e "$cache_root/$key" ] && mv "$staging" "$cache_root/$key" 2>/dev/null; then
      echo "Cached OpenCodeMarkdownCore as $key."
    else
      rm -rf "$staging"
    fi
    ls -t "$cache_root" | tail -n +$((cache_keep + 1)) | while IFS= read -r old; do
      rm -rf "${cache_root:?}/$old"
    done
  fi
fi

if [ -n "$(sync_by_content "$source_framework" "$search_path_framework")" ]; then
  echo "Updated the framework Swift compiles against."
fi

# Targets without the search path (the unit tests) find the framework in the
# products directory. Gradle links it there to its own output in the checkout,
# which `git clean` deletes; link it to the DerivedData copy instead. A dSYM
# link left dangling the same way goes.
products_framework="$BUILT_PRODUCTS_DIR/OpenCodeMarkdownCore.framework"
if [ "$(readlink "$products_framework" 2>/dev/null)" != "$search_path_framework" ]; then
  rm -rf "$products_framework"
  mkdir -p "$BUILT_PRODUCTS_DIR"
  ln -s "$search_path_framework" "$products_framework"
fi
products_dsym="$BUILT_PRODUCTS_DIR/OpenCodeMarkdownCore.framework.dSYM"
if [ -L "$products_dsym" ] && [ ! -e "$products_dsym" ]; then
  rm -f "$products_dsym"
fi

# The embedded copy: replace and sign it whenever its source changed or Gradle
# rewrote it. Signing changes its files, so it is tracked by a stamp rather
# than compared with the source.
source_state="$(content_hash "$source_framework") signing=${CODE_SIGNING_ALLOWED:-YES}:${EXPANDED_CODE_SIGN_IDENTITY:-}"
if [ ! -f "$framework/OpenCodeMarkdownCore" ] || [ ! -f "$embedded_stamp" ] ||
  [ "$(cat "$embedded_stamp")" != "$source_state" ]; then
  rm -f "$embedded_stamp"
  rm -rf "$framework"
  mkdir -p "$(dirname "$framework")"
  cp -R "$source_framework" "$framework"
  if [ "${CODE_SIGNING_ALLOWED:-YES}" != "NO" ]; then
    identity="${EXPANDED_CODE_SIGN_IDENTITY:-}"
    if [ -n "$identity" ]; then
      /usr/bin/codesign --force --sign "$identity" --generate-entitlement-der "$framework"
    fi
  fi
  printf '%s\n' "$source_state" > "$embedded_stamp"
  echo "Embedded OpenCodeMarkdownCore."
fi
