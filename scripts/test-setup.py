#!/usr/bin/env python3
"""Goes through first-time setup on a connected phone or emulator, tapping every button the way a finger does.

  ./scripts/test-setup.py new.apk                  every step and button must work
  ./scripts/test-setup.py new.apk --before old.apk first shows what the same taps do in an older version (never fails)

A finger always moves a few pixels during a tap, so every tap here does too. It removes FluidLauncher from the device before
and after, so use an emulator. Pictures go to build/smoke/setup/.
"""
import argparse, os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

APP = "io.github.lin8x.fluidlauncher"; OUT = "build/smoke/setup"; bad = []


def adb(*a, raw=False, ok=True):
    r = subprocess.run(["adb", *a], capture_output=True, timeout=120)
    if ok and r.returncode: raise SystemExit(f"adb {' '.join(a)}: {r.stderr.decode()}")
    return r.stdout if raw else r.stdout.decode(errors="replace")


def nodes():
    """Everything on screen that has words: (words, x, y)."""
    for _ in range(6):
        adb("shell", "rm -f /sdcard/w.xml", ok=False); adb("shell", "uiautomator dump /sdcard/w.xml", ok=False); x = adb("exec-out", "cat", "/sdcard/w.xml", ok=False)
        if x.lstrip().startswith("<?xml"):
            out = []
            for n in ET.fromstring(x).iter("node"):
                w = n.get("text") or n.get("content-desc") or ""; b = [int(v) for v in re.findall(r"\d+", n.get("bounds", ""))]
                if w and len(b) == 4 and b[2] > b[0] and b[3] > b[1]: out.append((w, (b[0] + b[2]) // 2, (b[1] + b[3]) // 2))
            # The emulator's own apps sometimes freeze while it starts, and that window covers ours. A freeze of ours stays a failure.
            stuck = next((w for w, _, _ in out if w.endswith("isn't responding")), None); close = next(((x, y) for w, x, y in out if w == "Close app"), None)
            if stuck and close and "FluidLauncher" not in stuck:
                print(f"     (closed the phone's own window: {stuck})", flush=True); adb("shell", f"input tap {close[0]} {close[1]}"); time.sleep(1.5); continue
            return out
        time.sleep(.5)
    return []


def find(label): return next(((x, y) for w, x, y in nodes() if w.lower() == label.lower()), None)
def sees(label, secs=8.0):
    end = time.time() + secs
    while True:
        if any(label in w for w, _, _ in nodes()): return True
        if time.time() > end: return False
def tap(label, moving=True):
    p = find(label)
    if p is None: return False
    x, y = p; adb("shell", f"input swipe {x} {y} {x + 5} {y + 4} 90" if moving else f"input tap {x} {y}"); return True
def shot(name):
    os.makedirs(OUT, exist_ok=True); open(f"{OUT}/{name}.png", "wb").write(adb("exec-out", "screencap", "-p", raw=True))
def step(label, then, name=None):
    """Taps [label] and expects to see [then]."""
    hit = tap(label); good = hit and sees(then); print(("ok   " if good else "BAD  ") + f"{label!r} -> {then!r}" + ("" if hit else " (button not on screen)"), flush=True)
    if name: time.sleep(1.2); shot(name)
    if not good: bad.append(label); shot(f"bad-{len(bad)}")
    return good
def start(secs=30):
    """Opens the app. If it doesn't show up, the phone's log and a picture say why."""
    adb("shell", f"am start -n {APP}/.MainActivity")
    if sees("Welcome to FluidLauncher", secs): return True
    shot("not-open"); log = adb("logcat", "-d", "-t", "3000", ok=False); open(f"{OUT}/not-open.txt", "w").write(log); print("BAD  the app didn't open"); bad.append("opening")
    print(adb("logcat", "-d", "-b", "crash", ok=False)[-3000:]); print("\n".join(l for l in log.splitlines() if "ANR" in l or "fluidlauncher" in l)[-6000:]); return False
def fresh(apk, wait=True):
    adb("uninstall", APP, ok=False); adb("install", apk); adb("logcat", "-c", ok=False)
    if wait: start()
    else: adb("shell", f"am start -n {APP}/.MainActivity")
def again():
    adb("shell", f"pm clear {APP}"); start()


def before(apk):
    print(f"== the older version: {apk}"); fresh(apk); shot("old-first-moment"); print("welcome page:", sees("Welcome to FluidLauncher", 15)); shot("old-hi")
    tap("Start", True); print("a tap with a slightly moving finger opens step 1:", sees("Pick a look", 4))
    if not sees("Pick a look", 0): tap("Start", False); print("a perfectly still tap opens step 1:          ", sees("Pick a look", 4))


def icons(apk):
    print("== icon colors"); fresh(apk)
    # The app's own icon, in each color.
    tap("Skip setup"); time.sleep(2); shot("icon-home"); adb("shell", f"am start -a android.intent.action.APPLICATION_PREFERENCES -n {APP}/.MainActivity"); time.sleep(2)
    if not sees("Wallpaper and colors", 5): adb("shell", f"am start -a android.intent.action.APPLICATION_PREFERENCES -n {APP}/.MainActivity"); time.sleep(2)
    if step('Wallpaper and colors', 'Wallpaper and colors'):
        time.sleep(1); w, h = map(int, re.findall(r"(\d+)x(\d+)", adb("shell", "wm size"))[-1])
        for i in range(12):
            seen = [n[0] for n in nodes()]; print(f"     {i}: " + " | ".join(seen)[:300], flush=True); shot(f"page-{i}")
            if "Icon color" in seen and "Violet" in seen: break
            adb("shell", f"input swipe {w // 2} {h * 7 // 10} {w // 2} {h * 4 // 10} 500"); time.sleep(.8)
        shot("icon-colors")
        for c in ("Mint", "Blue"): step(c, "Icon color", f"icon-{c.lower()}")


def look(): step("Start", "Bring your home screen over"); step("Set up as new", "Pick a look")


def windows():
    """The launcher's windows, each with what kind of task it is in: home, or standard for an ordinary app."""
    kind = ""; out = []
    for l in adb("shell", "dumpsys activity activities").splitlines():
        m = re.search(r"\* Task\{.*?type=(\w+)", l); kind = m[1] if m else kind
        if re.search(r"\* Hist .*" + APP + r"/.*MainActivity", l) or re.search(r"\* Hist .*" + APP + r"/\.Icon", l): out.append(kind)
    return out


def home(apk):
    """Choosing the home app must not start setup again, and must leave one window: the home screen."""
    print("== becoming the home app"); fresh(apk); look()
    for t in ("Choose how it moves", "Show what's waiting"): step("Next", t)
    for t in ("Find people in search", "Weather where you are", "Make it your home screen"): step("Not now", t)
    tap("Choose home app"); time.sleep(2.5); tap("FluidLauncher"); time.sleep(1); tap("Set as default"); time.sleep(4); shot("home-chosen")
    def check(ok, what): print(("ok   " if ok else "BAD  ") + what, flush=True); ok or bad.append(what)
    check(sees("You're ready", 6), "setup goes on after choosing the home app"); check(windows() == ["home"], f"one window, the home screen: {windows()}")
    tap("Go to my home screen"); time.sleep(3); shot("home-1"); adb("shell", f"am start -n {APP}/.MainActivity"); time.sleep(3); check(windows() == ["home"], f"opened from its icon it is still the home screen: {windows()}"); shot("home-2")
    adb("shell", f"am start -a android.intent.action.APPLICATION_PREFERENCES -n {APP}/.MainActivity"); check(sees("Wallpaper and colors", 8), "its settings open from the phone's settings"); shot("home-3")
    adb("shell", "input keyevent KEYCODE_HOME"); time.sleep(2); check(not find("Wallpaper and colors"), "home closes them")
    adb("shell", "am start -a android.settings.SETTINGS"); time.sleep(2); adb("shell", "input keyevent KEYCODE_HOME"); time.sleep(2); check(not find("Skip setup") and windows() == ["home"], f"home comes back from another app: {windows()}"); shot("home-4")
    adb("shell", f"am force-stop {APP}"); adb("shell", "input keyevent KEYCODE_HOME"); time.sleep(4); check(not find("Skip setup"), "setup stays done after a restart"); shot("home-5")


def walk(apk):
    print(f"== {apk}"); fresh(apk, False)
    for i in range(6): shot(f"open-{i}")
    if not sees("Welcome to FluidLauncher", 5) and not start(): return
    time.sleep(1); shot("hi")
    step("Start", "Bring your home screen over", "bring"); other = next((w for w, _, _ in nodes() if w.startswith("Copy from ")), "Copy from"); step(other, "Copy the home screen of", "copy-question"); step("Not now", "Bring your home screen over"); step("Back", "Welcome to FluidLauncher")
    look()
    step("Back", "Welcome to FluidLauncher"); look(); shot("0-look"); step("Keep mine", "Next"); step("From the look", "Next"); step("Soft squares", "Next"); step("Signature", "Next"); step("Dark", "Next", "0-dark"); step("Light", "Next"); step("System", "Next")
    step("Next", "Choose how it moves", "1-feel"); step("Snappy", "Next"); step("Fluid", "Next"); step("Swipe up", "Next"); step("Both", "Next")
    step("Next", "Show what's waiting", "2-badges"); step("Back", "Choose how it moves"); step("Next", "Show what's waiting")
    if tap("Allow"):  # the phone's own settings page
        time.sleep(2.5); there = not any(w == "Not now" for w, _, _ in nodes()); print(("ok   " if there else "BAD  ") + "'Allow' opens the phone's settings"); shot("2-settings"); there or bad.append("Allow (notifications)"); adb("shell", "input keyevent KEYCODE_BACK"); time.sleep(1.5)
    step("Not now", "Find people in search", "3-people")
    if tap("Allow"):
        there = sees("access your contacts", 6); print(("ok   " if there else "BAD  ") + "'Allow' asks for contacts"); there or bad.append("Allow (contacts)"); shot("3-ask")
        if there: step("Allow", "Weather where you are", "4-weather")
    else: bad.append("Allow (contacts)")
    if tap("Allow"):
        there = sees("approximate location", 6); print(("ok   " if there else "BAD  ") + "'Allow' asks for the location"); there or bad.append("Allow (location)"); shot("4-ask")
        if there:
            step("While using the app", "Finding your city", "4-finding"); done = any(sees(w, 9) for w in ("Are you in", "Found your area", "Your city couldn't be found")); print(("ok   " if done else "BAD  ") + "it says which city it found"); done or bad.append("finding the city"); time.sleep(3); shot("4-found")
            if find("Type another city"): step("Type another city", "pick it from the list", "4-type")
    step("Not now", "Make it your home screen", "5-home")
    if tap("Choose home app"):
        time.sleep(2.5); there = not find("Not now"); print(("ok   " if there else "BAD  ") + "'Choose home app' opens the phone's question"); there or bad.append("Choose home app"); shot("5-ask"); adb("shell", "input keyevent KEYCODE_BACK"); time.sleep(1.5)
    step("Not now", "You're ready", "end"); tap("Go to my home screen"); time.sleep(2.5); gone = not find("Go to my home screen"); print(("ok   " if gone else "BAD  ") + "'Go to my home screen' closes setup"); gone or bad.append("Go to my home screen"); shot("home")
    again(); tap("Skip setup"); time.sleep(2.5); gone = not find("Skip setup"); print(("ok   " if gone else "BAD  ") + "'Skip setup' closes setup"); gone or bad.append("Skip setup")
    for label, then in (("Lock private apps", "App locks"), ("Set up decoy mode", "Decoy"), ("Check permissions", "Permissions")):
        again(); look()
        for t in ("Choose how it moves", "Show what's waiting"): step("Next", t)
        for t in ("Find people in search", "Weather where you are", "Make it your home screen", "You're ready"): step("Not now", t)
        step(label, then, "after-" + label.split()[0].lower())
    # The animations: a few pictures in a row right after a tap.
    again(); tap("Start"); [shot(f"move-{i}") for i in range(5)]
    crash = adb("logcat", "-d", "-b", "crash", ok=False); open(f"{OUT}/crash.txt", "w").write(crash)
    if APP in crash: bad.append("a crash"); print(crash[:3000])


a = argparse.ArgumentParser(); a.add_argument("apk"); a.add_argument("--before"); a.add_argument("--icons", action="store_true", help="only the icon color setting"); o = a.parse_args()
if o.before: before(o.before)
os.makedirs(OUT, exist_ok=True); log = subprocess.Popen(["adb", "logcat"], stdout=open(f"{OUT}/log.txt", "wb"), stderr=subprocess.DEVNULL)
adb("shell", "settings put global hide_error_dialogs 1", ok=False)  # a slow emulator's own launcher must not cover ours
if o.icons: icons(o.apk)
if not o.icons: adb("emu", "geo", "fix", "-97.74", "30.27", ok=False); walk(o.apk); home(o.apk)
log.terminate(); adb("uninstall", APP, ok=False); print(f"== {len(bad)} problems" + (": " + ", ".join(bad) if bad else "")); sys.exit(1 if bad else 0)
