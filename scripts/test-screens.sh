#!/usr/bin/env bash
# Runs some of the tests in ScreensTest on the connected phone or emulator and collects their pictures in build/smoke/fl/.
#
#   ./scripts/test-screens.sh h_copyTheOtherHomeScreen i_foldersStayInTheirPlace
. "$(dirname "$0")/_lib.sh"
[[ $# -gt 0 ]] || die "Name at least one test (see ScreensTest.kt)."
adb="$(adb_bin)"; [[ -x "$adb" ]] || die "adb not found; run ./scripts/setup.sh"
c=io.github.lin8x.fluidlauncher.ScreensTest; l=""; for t in "$@"; do l="$l${l:+,}$c#$t"; done
"$adb" shell settings put global hide_error_dialogs 1 # a slow emulator's own launcher must not cover the pictures
"$adb" shell am force-stop com.android.launcher3 # closes that window if it is already there
"$adb" shell rm -rf /sdcard/fl >/dev/null 2>&1 || true
rc=0; run ./gradlew --console=plain :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=$l" || rc=$?
mkdir -p build/smoke; "$adb" pull /sdcard/fl build/smoke/ >/dev/null 2>&1 || warn "no pictures from the tests"
"$adb" logcat -d >build/smoke/log.txt 2>/dev/null || true
# How long a start from nothing takes: the first time, and once names and icons are kept.
if "$adb" install -r app/build/outputs/apk/debug/app-debug.apk >/dev/null 2>&1; then
  for _ in 1 2 3; do
    "$adb" shell am force-stop "${c%.*}"; "$adb" logcat -c || true; "$adb" shell am start -W -n "${c%.*}/.MainActivity" | grep TotalTime || true; sleep 12
    "$adb" logcat -d -s FluidLauncher:I | grep "after the start" || true
  done | tee build/smoke/start.txt
fi
exit "$rc"
