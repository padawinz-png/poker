"""Turns the floating chart on in a connected emulator, then opens, moves and closes it over the home screen."""
import base64
import os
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
    png = adb("exec-out", "screencap", "-p")
    (SHOTS / f"overlay-{name}.png").write_bytes(png)
    if os.environ.get("GITHUB_EVENT_NAME") == "pull_request":
        # Also in the log, for reviewers who cannot download the artifact.
        print(f"::group::SHOT {name}\n{base64.b64encode(png).decode()}\n::endgroup::", flush=True)


def window(name):
    """Returns the bounds of one of the overlay's windows, or None when it is not showing."""
    dump = adb("shell", "dumpsys", "window", "windows").decode()
    for block in re.split(r"\n(?=  Window #)", dump):
        if re.search(rf"Window\{{\w+ u0 {name}\}}:", block.split("\n")[0]) and "isVisible=true" in block:
            return [int(n) for n in re.search(r" frame=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", block).groups()]
    return None


def app_button(text):
    """Returns the bounds of an element in the open app."""
    try:
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
        xml = adb("exec-out", "cat", "/sdcard/ui.xml").decode()
    except subprocess.CalledProcessError:
        return None  # The screen was still moving.
    for node in re.findall(r"<node [^>]*>", xml):
        if f'text="{text}"' in node:
            return [int(n) for n in re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node).groups()]
    return None


def wait(what, check, seconds=60):
    end = time.time() + seconds
    while time.time() < end:
        if result := check():
            print(f"{what}: {result}", flush=True)
            return result
        time.sleep(1)
    shot("failed")
    dump = adb("shell", "dumpsys", "window", "windows").decode()
    print("\n".join(block for block in re.split(r"\n(?=  Window #)", dump) if "Hand chart" in block))
    sys.exit(f"Failed: {what}")


def tap(bounds):
    adb("shell", "input", "tap", str((bounds[0] + bounds[2]) // 2), str((bounds[1] + bounds[3]) // 2))


def chart():
    return window("Hand chart")


def button():
    return window("Hand chart button")


def home_screen():
    focus = re.search(r"mCurrentFocus=.*", adb("shell", "dumpsys", "window").decode())
    return focus and "auncher" in focus[0] and focus[0]


def whole(place):
    """Whether the window has the shape of 13 rows of hands and one row of positions."""
    return abs((place[3] - place[1]) - (place[2] - place[0]) * 14 / 13) < 20


def open_app():
    adb("shell", "am", "start", "-W", "-n", f"{PACKAGE}/.MainActivity")


adb("install", "-r", sys.argv[1])
adb("shell", "appops", "set", PACKAGE, "SYSTEM_ALERT_WINDOW", "allow")
open_app()
tap(wait("Overlay button in the app", lambda: app_button("Overlay")))
wait("+ button", button)
assert not chart(), "The chart is open before + was tapped"
shot("1-on")

# Not over Android's Settings, which hides every overlay.
adb("shell", "am", "start", "-W", "-a", "android.intent.action.MAIN", "-c", "android.intent.category.HOME")
wait("Home screen", home_screen)
time.sleep(2)
tap(wait("+ button over the home screen", button))
before = wait("Open chart", chart)
assert whole(before), f"The chart is cut off: {before}"
time.sleep(1)
shot("2-open")

x, y = before[0] + 300, before[1] + 300
adb("shell", "input", "swipe", str(x), str(y), str(x), str(y + 300), "500")
wait("Moved chart", lambda: (place := chart()) and place[1] > before[1] + 100 and place)
shot("3-moved")

open_app()  # The home screen does not turn.
adb("shell", "cmd", "window", "user-rotation", "lock", "1")


def fits_landscape():
    place = chart()
    return place and place[2] > 1080 and place[0] >= 0 and place[1] >= 0 and place[3] <= 1080 and whole(place) and place


turned = wait("Chart in landscape", fits_landscape)
wait("Button beside the chart", lambda: (place := button()) and place[0] >= turned[2] and place)
time.sleep(2)
shot("4-landscape")
adb("shell", "cmd", "window", "user-rotation", "lock", "0")
time.sleep(3)

tap(wait("- button", button))
wait("Closed chart", lambda: not chart())
shot("5-closed")

open_app()
tap(wait("Overlay button in the app", lambda: app_button("Overlay")))
wait("Overlay off", lambda: not button())
print("The floating chart opens, moves, turns and closes.")
