"""Turns the floating chart on in a connected emulator, then opens, moves and closes it over the home screen."""
import pathlib
import re
import subprocess
import sys
import time

PACKAGE = "app.pokertrainer"
SHOTS = pathlib.Path("emulator")


def adb(*args):
    return subprocess.run(["adb", *args], capture_output=True, check=True, timeout=120).stdout


def shot(name):
    SHOTS.mkdir(exist_ok=True)
    (SHOTS / f"overlay-{name}.png").write_bytes(adb("exec-out", "screencap", "-p"))


def find(text):
    """Returns the bounds of the first element, in any window, with this text or description."""
    try:
        adb("shell", "uiautomator", "dump", "--windows", "/sdcard/windows.xml")
        xml = adb("exec-out", "cat", "/sdcard/windows.xml").decode()
    except subprocess.CalledProcessError:
        return None  # The screen was still moving.
    for node in re.findall(r"<node [^>]*>", xml):
        if f'text="{text}"' in node or f'content-desc="{text}"' in node:
            return [int(n) for n in re.search(r'bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"', node).groups()]
    return None


def wait(text, seconds=60):
    end = time.time() + seconds
    while time.time() < end:
        if bounds := find(text):
            return bounds
        time.sleep(1)
    shot("failed")
    sys.exit(f"Did not see {text!r}")


def centre(bounds):
    return (bounds[0] + bounds[2]) // 2, (bounds[1] + bounds[3]) // 2


def tap(text):
    adb("shell", "input", "tap", *map(str, centre(wait(text))))


adb("install", "-r", sys.argv[1])
adb("shell", "appops", "set", PACKAGE, "SYSTEM_ALERT_WINDOW", "allow")
adb("shell", "am", "start", "-W", "-n", f"{PACKAGE}/.MainActivity")
tap("Overlay")
wait("Show hand chart")
shot("1-on")

adb("shell", "input", "keyevent", "KEYCODE_HOME")
time.sleep(2)
tap("Show hand chart")
wait("Hide hand chart")
before = wait("AA, UTG")
shot("2-open")

x, y = centre(before)
adb("shell", "input", "swipe", str(x + 200), str(y + 200), str(x + 200), str(y + 500), "500")
time.sleep(1)
after = wait("AA, UTG")
shot("3-moved")
assert after[1] > before[1] + 100, f"The chart did not move: {before} to {after}"

adb("shell", "cmd", "window", "user-rotation", "lock", "1")
time.sleep(3)
wait("22, CO")
wait("Hide hand chart")
shot("4-landscape")
adb("shell", "cmd", "window", "user-rotation", "lock", "0")
time.sleep(3)

tap("Hide hand chart")
wait("Show hand chart")
assert find("AA, UTG") is None, "The chart is still on screen"
shot("5-closed")

adb("shell", "am", "start", "-W", "-n", f"{PACKAGE}/.MainActivity")
tap("Overlay")
time.sleep(2)
assert find("Show hand chart") is None, "The button is still on screen"
print("The floating chart opens, moves, turns and closes.")
