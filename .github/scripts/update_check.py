"""Drives the app on a connected emulator: chart, debug menu, then an in-app update."""
import json
import pathlib
import re
import subprocess
import sys
import time
import urllib.error
import urllib.request
import xml.etree.ElementTree as ET

PACKAGE = "app.pokertrainer"
LATEST = "https://github.com/padawinz-png/poker/releases/latest/download/version.json"
SHOTS = pathlib.Path("emulator")


def adb(*args):
    return subprocess.run(["adb", *args], capture_output=True, check=True, timeout=120).stdout


def shot(name):
    SHOTS.mkdir(exist_ok=True)
    (SHOTS / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p"))


def nodes():
    try:
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
        return list(ET.fromstring(adb("exec-out", "cat", "/sdcard/ui.xml")).iter("node"))
    except (subprocess.CalledProcessError, ET.ParseError):
        return []  # The screen was still moving.


def find(pattern):
    """Returns the centre of the first element whose text or description matches."""
    for node in nodes():
        if any(re.fullmatch(pattern, node.get(key, "")) for key in ("text", "content-desc")):
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
            return str((x1 + x2) // 2), str((y1 + y2) // 2)
    return None


def wait(pattern, seconds=90):
    end = time.time() + seconds
    while time.time() < end:
        if place := find(pattern):
            print(f"Saw {pattern!r}", flush=True)
            return place
        time.sleep(1)
    shot("failed")
    seen = [node.get("text") or node.get("content-desc") for node in nodes()]
    print("On screen:", [text for text in seen if text], flush=True)
    sys.exit(f"Did not see {pattern!r}")


def tap(pattern):
    adb("shell", "input", "tap", *wait(pattern))


def installed():
    return int(re.search(rb"versionCode=(\d+)", adb("shell", "dumpsys", "package", PACKAGE))[1])


def latest():
    try:
        with urllib.request.urlopen(LATEST) as response:
            return json.load(response)["versionCode"]
    except urllib.error.HTTPError as error:
        if error.code == 404:
            return None
        raise


adb("install", "-r", sys.argv[1])
adb("shell", "appops", "set", PACKAGE, "REQUEST_INSTALL_PACKAGES", "allow")
adb("shell", "am", "start", "-W", "-n", f"{PACKAGE}/.MainActivity")
wait("AA, UTG")
shot("1-chart")
tap("Debug menu.*")
wait("Check for updates")
target = latest()
if target is None:
    wait("No published build was found.")
    shot("2-no-release")
    print("::notice::Nothing is published yet, so the update itself was not tested.")
    sys.exit()

# The emulator's network can still be starting, so retry like a person would.
for attempt in range(4):
    wait("(?s)Update available: .*|The update failed.*")
    failure = next((n.get("text") for n in nodes() if n.get("text", "").startswith("The update failed")), None)
    if not failure:
        break
    print(f"Check {attempt + 1}: {failure}", flush=True)
    time.sleep(5)
    tap("Check for updates")
wait("Update available: .*")
shot("2-update-available")
tap("Update now")
tap("(?i)update")
end = time.time() + 90
while installed() == 1 and time.time() < end:
    time.sleep(1)
shot("3-installed")
assert installed() >= target, f"Still on build {installed()}, expected {target}"

print(f"Installed build {installed()}", flush=True)
tap("(?i)open")  # The system installer offers this when it is done.
tap("Debug menu.*")
wait("You have the latest version")
shot("4-up-to-date")
print(f"Updated from build 1 to build {installed()}")
