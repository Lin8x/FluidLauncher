#!/usr/bin/env bash
# Runs the tests.
#
#   ./scripts/test.sh            JVM unit tests (./gradlew testDebugUnitTest) and the script checks
#   ./scripts/test.sh --device   also, on the connected phone or emulator:
#                                  - the instrumented tests (./gradlew :app:connectedDebugAndroidTest),
#                                    with pictures of every screen at every size in build/smoke/fl/
#                                  - a smoke test: builds the release APK, installs it, opens
#                                    MainActivity, checks it is the resumed activity
#                                    (adb shell dumpsys activity activities) and saves a screenshot
#                                    in build/smoke/
# With several devices attached: ANDROID_SERIAL=<serial> ./scripts/test.sh --device
. "$(dirname "$0")/_lib.sh"
device=0
for a in "$@"; do
  case "$a" in --device) device=1 ;; -h|--help) usage; exit 0 ;; *) die "Unknown option: $a (see --help)" ;; esac
done

step "Unit tests"
run ./gradlew --console=plain -q testDebugUnitTest
t=0; f=0
for x in app/build/test-results/testDebugUnitTest/*.xml; do
  [[ -f "$x" ]] || continue
  t=$((t + $(sed -nE 's/.*<testsuite[^>]* tests="([0-9]+)".*/\1/p' "$x" | head -1)))
  f=$((f + $(sed -nE 's/.*<testsuite[^>]* failures="([0-9]+)".*/\1/p' "$x" | head -1)))
done
ok "unit tests passed ($t tests, $f failed)"

step "Script checks"
./scripts/lint.sh --scripts >/dev/null || die "the scripts have problems: ./scripts/lint.sh --scripts"
[[ "$(./scripts/version.sh)" =~ ^[0-9]+\.[0-9]+\.[0-9]+(-[0-9A-Za-z.]+)?$ ]] || die "VERSION isn't a version"
if have jq; then
  ./scripts/mockup-status.sh --json | jq -e '.mockups | type == "array"' >/dev/null || die "mockup-status.sh --json isn't valid JSON"
  ./scripts/status.sh --no-fetch --offline --json | jq -e '.local.version' >/dev/null || die "status.sh --json isn't valid JSON"
fi
ok "scripts"

(( device )) || exit 0

adb="$(adb_bin)"; [[ -x "$adb" ]] || die "adb not found; run ./scripts/setup.sh"
[[ "$("$adb" devices | awk 'NR>1 && $2=="device"' | wc -l)" -ge 1 ]] || die "No phone or emulator attached (needed for --device)."

step "Instrumented tests"
"$adb" shell rm -rf /sdcard/fl >/dev/null 2>&1 || true
rc=0; run ./gradlew --console=plain -q :app:connectedDebugAndroidTest || rc=$?
mkdir -p build/smoke; "$adb" pull /sdcard/fl build/smoke/ >/dev/null 2>&1 || warn "no pictures from the tests"
"$adb" logcat -d -b crash >build/smoke/crash.txt 2>/dev/null || true
(( rc == 0 )) || die "the instrumented tests failed (app/build/reports/androidTests, build/smoke/crash.txt)"
ok "instrumented tests passed"

step "Smoke test: release APK on $("$adb" shell getprop ro.product.model | tr -d '\r')"
run ./gradlew --console=plain -q :app:assembleRelease
apk=app/build/outputs/apk/release/app-release.apk
[[ -f "$apk" ]] || die "No release APK in app/build/outputs/apk/release/"
if ! out="$("$adb" install -r "$apk" 2>&1)"; then
  echo "$out" >&2
  grep -q UPDATE_INCOMPATIBLE <<<"$out" && die "The phone has FluidLauncher signed with another key. Uninstall it first (this deletes its data): $adb uninstall $APP_ID"
  die "adb install failed."
fi
ok "installed $(basename "$apk")"
"$adb" shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1 || true
"$adb" shell wm dismiss-keyguard >/dev/null 2>&1 || true
"$adb" shell am force-stop "$APP_ID"
run "$adb" shell am start -W -n "$APP_ID/.MainActivity" | sed -n 's/^\(TotalTime\|WaitTime\):/  &/p'
resumed=""
for _ in $(seq 1 20); do
  resumed="$("$adb" shell dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity|ResumedActivity:' | head -1 | tr -d '\r')"
  grep -q "$APP_ID/.MainActivity" <<<"$resumed" && break
  sleep 0.5
done
grep -q "$APP_ID/.MainActivity" <<<"$resumed" || die "MainActivity isn't the resumed activity (got: ${resumed:-nothing}). Crash log: $adb logcat -b crash -d"
ok "MainActivity is resumed"
sleep 2
mkdir -p build/smoke
shot="build/smoke/$(date +%Y%m%d-%H%M%S).png"
"$adb" exec-out screencap -p >"$shot"
[[ -s "$shot" ]] && ok "screenshot: $shot" || warn "couldn't take a screenshot"
"$adb" shell pidof "$APP_ID" >/dev/null || die "The app stopped after starting. Crash log: $adb logcat -b crash -d"
ok "Smoke test passed"
