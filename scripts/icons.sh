#!/usr/bin/env bash
# Exports the app icon from design/icons/*.svg: the layers of the adaptive icon, the store icon and the README picture.
# Needs Chrome or Chromium. To change the icon: edit the SVG files, run this, and commit both.
#
#   ./scripts/icons.sh
. "$(dirname "$0")/_lib.sh"
chrome="$(command -v google-chrome || command -v chromium || command -v chromium-browser || true)"
[[ -n "$chrome" ]] || { echo "Chrome or Chromium is needed to draw the icons." >&2; exit 1; }
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
# draw <svg> <png> <pixels>
draw() {
  { printf '<!doctype html><style>*{margin:0}svg{display:block;width:%spx;height:%spx}</style>' "$3" "$3"; cat "$1"; } >"$tmp/p.html"
  "$chrome" --headless --no-sandbox --disable-gpu --hide-scrollbars --user-data-dir="$tmp/profile" --default-background-color=00000000 \
    --window-size="$3,$3" --screenshot="$tmp/out.png" "file://$tmp/p.html" >/dev/null 2>&1
  mkdir -p "$(dirname "$2")"; mv "$tmp/out.png" "$2"; echo "$2"
}
res=app/src/main/res/drawable-xxxhdpi
draw design/icons/foreground.svg "$res/ic_fg.png" 432
for v in dark light mint sunset violet; do draw "design/icons/foreground-$v.svg" "$res/ic_fg_$v.png" 432; done
draw design/icons/monochrome.svg "$res/ic_mono.png" 432
draw design/icons/icon-default.svg docs/images/icon.png 512
draw design/icons/icon-default.svg fastlane/metadata/android/en-US/images/icon.png 512
