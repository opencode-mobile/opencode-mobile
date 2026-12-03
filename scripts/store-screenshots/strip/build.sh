#!/bin/zsh
# Builds the 8-frame phone store strip for Google Play and the App Store.
#
#   scripts/store-screenshots/strip/build.sh <captures-dir> <out-dir>
#
# <captures-dir> is the --out folder of `npm run store:screenshots` run with
# --appearance dark --scene home --scene chat-code --scene settings --scene changes
# for --target ios and --target android-phone. Frames 1, 3, 5 and 7 frame those captures
# (frame.html); 2, 4, 6 and 8 are drawn from graphics/*.html. Output:
# <out-dir>/android/NN-*.jpg at 1080×2160 and <out-dir>/ios/NN-*.jpg at 1320×2868.
set -euo pipefail
here="${0:A:h}"
captures="${1:A}"
out="${2:A}"
chrome="${CHROME:-/Applications/Google Chrome.app/Contents/MacOS/Google Chrome}"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

mkdir -p "$work/raw/android" "$work/raw/ios" "$out/android" "$out/ios"
cp "$captures"/android-phone/dark/*.png "$work/raw/android/"
cp "$captures"/ios-6.9/dark/*.png "$work/raw/ios/"

render() { # <url> <WxH> <output.jpg>
  "$chrome" --headless=new --hide-scrollbars --force-device-scale-factor=1 --virtual-time-budget=10000 \
    --window-size="$2" --screenshot="$work/frame.png" "$1" 2>/dev/null
  sips -s format jpeg -s formatOptions 92 "$work/frame.png" --out "$3" >/dev/null
}

for target in android:1080,2160 ios:1320,2868; do
  p="${target%%:*}"; size="${target#*:}"
  render "file://$here/frame.html?p=$p&i=1&raw=$work/raw" "$size" "$out/$p/01-home.jpg"
  render "file://$here/graphics/worktrees.html?f=wt" "$size" "$out/$p/02-worktrees.jpg"
  render "file://$here/frame.html?p=$p&i=2&raw=$work/raw" "$size" "$out/$p/03-session-chat.jpg"
  render "file://$here/graphics/composer-shortcuts.html?f=composer" "$size" "$out/$p/04-composer-shortcuts.jpg"
  render "file://$here/frame.html?p=$p&i=3&raw=$work/raw" "$size" "$out/$p/05-settings.jpg"
  render "file://$here/graphics/languages.html?p=$p&f=language" "$size" "$out/$p/06-languages.jpg"
  render "file://$here/frame.html?p=$p&i=4&raw=$work/raw" "$size" "$out/$p/07-changes.jpg"
  render "file://$here/graphics/open-source.html?p=$p&f=o22a" "$size" "$out/$p/08-open-source.jpg"
done
ls "$out"/android "$out"/ios
