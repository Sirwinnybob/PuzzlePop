#!/usr/bin/env python3
"""Remakes every Play listing picture (and the README's) from the app as it is now. One command, about 5 minutes:

    tools/store_screenshots.py                     everything
    tools/store_screenshots.py --only phone        one kind of device: phone, tablet7, tablet, laptop
    tools/store_screenshots.py --scenes play,sheet only these screens
    tools/store_screenshots.py --frame-only        new captions or frames around the screenshots already taken
    tools/store_screenshots.py --no-build          use the debug app as last built

It builds the debug app, starts one emulator without a window, and gives it each device's screen size in turn (one
emulator, so it is light on memory). The debug app's StoreSceneActivity fills the library with tools/store-photos
and shows one screen at a time. PhotoCraft then draws the background, device and caption. Real devices that
are plugged in are never touched.

Raw screenshots: build/store-raw/. Results: play-store/ and docs/images/.
Needs: the Android SDK with an emulator image (see IMAGE), photocraft-cli, Open Sans, and Pillow.
"""
import argparse
import json
import math
import os
import subprocess
import sys
import time
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RAW = ROOT / "build/store-raw"
STORE = ROOT / "play-store"
DOCS = ROOT / "docs/images"
PHOTOS = ROOT / "tools/store-photos"
APK = ROOT / "app/build/outputs/apk/debug/app-debug.apk"
PACKAGE = "io.github.sirwinnybob.puzzlepop.debug"
SCENE_ACTIVITY = f"{PACKAGE}/com.family.puzzlepop.store.StoreSceneActivity"

SDK = Path(os.environ.get("ANDROID_SDK_ROOT") or os.environ.get("ANDROID_HOME") or Path.home() / "Android/Sdk")
IMAGE = "system-images;android-36;google_apis;x86_64"
AVD = "PuzzlePop_Store"
PORT = 5560
SERIAL = f"emulator-{PORT}"

# Screen in pixels and its density. A laptop also gets the app's laptop layout.
DEVICES = {
    "phone": dict(size=(1080, 2340), dpi=420, canvas=(1080, 1920)),
    "tablet7": dict(size=(1920, 1200), dpi=320, canvas=(2560, 1440)),
    "tablet": dict(size=(2560, 1600), dpi=320, canvas=(2560, 1440)),
    "laptop": dict(size=(2304, 1440), dpi=240, canvas=(2560, 1440)),
}

# In listing order (Play takes at most 8 per device): screen, headline, smaller line, background colours.
SKY, GRAPE, CORAL, SUN, LEAF = ("#d7f0ff", "#86cbff"), ("#ebe2ff", "#b79bff"), ("#ffe5df", "#ffa899"), ("#fff4cf", "#ffd064"), ("#e0f8e2", "#92dd9c")
SCENES = [
    ("play", "Your photos, now puzzles", "Pick a picture and start playing", SKY),
    ("kid_play", "Made for little hands", "Chunky pieces that pull into place", SUN),
    ("sheet", "From 10 to 1000 pieces", "Eight piece shapes, easy to expert", GRAPE),
    ("kid_home", "A kid mode you can hand over", "Big pictures, and nothing else to tap", LEAF),
    ("finish", "A party for every finish", "Trumpets, confetti and fireworks", CORAL),
    ("library", "Stop now, carry on later", "Every puzzle saves as you play", SKY),
    ("kid_draw", "A drawing table, too", "Crayons, stamps and colouring pages", SUN),
    ("settings", "You set the play time", "Limits per sitting and per day, behind a PIN", GRAPE),
]
# Another caption on one kind of device.
CAPTIONS = {("laptop", "play"): ("Puzzles on your laptop, too", "Made for a mouse, touchpad and keyboard")}

# README picture <- tablet screen
README = {"playing": "play", "library": "library", "new-puzzle": "sheet", "hint": "hint", "settings": "settings", "kid-mode": "kid_home", "kid-play": "kid_play", "drawing": "kid_draw", "papers": "kid_papers"}

# Seconds between "the screen is up" and the picture. The finish show: trumpets and confetti, before it goes dark
# for the fireworks and the "You did it!" card comes up.
WAIT = {"finish": 1.3}

INK, INK_SOFT = "#2e1f66", "#4d3f85"


# --- Taking the screenshots -------------------------------------------------------------------------------------


def adb(*args, **kw):
    kw.setdefault("check", True)
    return subprocess.run([SDK / "platform-tools/adb", "-s", SERIAL, *args], capture_output=True, **kw).stdout


def shell(command, **kw):
    return adb("shell", command, **kw).decode(errors="replace").strip()


def start_emulator():
    if SERIAL.encode() in subprocess.run([SDK / "platform-tools/adb", "devices"], capture_output=True).stdout:
        print(f"{AVD} is already running")
        return None
    env = dict(os.environ, ANDROID_SDK_ROOT=str(SDK), ANDROID_HOME=str(SDK))
    if not (Path.home() / f".android/avd/{AVD}.ini").exists():
        print(f"Creating the emulator {AVD}")
        made = subprocess.run(
            [SDK / "cmdline-tools/latest/bin/avdmanager", "create", "avd", "-n", AVD, "-k", IMAGE, "-d", "pixel_tablet"],
            input=b"no\n", env=env, capture_output=True,
        )
        if made.returncode:
            sys.exit(f"{made.stderr.decode()}\nIs the system image there? sdkmanager '{IMAGE}'")
    print("Starting the emulator")
    # Software graphics: slow but the same on every computer ("swiftshader_indirect" crashes on Fedora).
    emulator = subprocess.Popen(
        [SDK / "emulator/emulator", "-avd", AVD, "-port", str(PORT), "-no-window", "-no-audio", "-no-snapshot", "-no-boot-anim",
         "-memory", "2048", "-cores", "4", "-gpu", os.environ.get("EMU_GPU", "angle_indirect"), "-camera-back", "none", "-camera-front", "none"],
        env=env, stdout=open(RAW / "emulator.log", "wb"), stderr=subprocess.STDOUT, stdin=subprocess.DEVNULL, start_new_session=True,
    )
    end = time.time() + 300
    while shell("getprop sys.boot_completed", check=False) != "1":
        if emulator.poll() is not None or time.time() > end:
            stop_emulator(emulator)
            sys.exit(f"The emulator did not start; see {RAW}/emulator.log")
        time.sleep(2)
    return emulator


def stop_emulator(emulator):
    adb("emu", "kill", check=False)
    try:
        emulator.wait(60)
    except subprocess.TimeoutExpired:
        emulator.kill()


def install():
    print("Installing the app")
    adb("uninstall", PACKAGE, check=False)  # no settings left over from last time
    adb("install", str(APK))
    shell("rm -rf /data/local/tmp/store")
    adb("push", str(PHOTOS), "/data/local/tmp/store")
    shell(f"run-as {PACKAGE} sh -c 'rm -rf files/store; mkdir -p files/store; cp /data/local/tmp/store/*.jpg files/store/'")


def set_device(name):
    d = DEVICES[name]
    shell(f"wm size {d['size'][0]}x{d['size'][1]}; wm density {d['dpi']}; cmd uimode night no")
    shell(f"settings put global puzzlepop_desktop {int(name == 'laptop')}")
    # A tidy status bar: 10:00, full battery and signal, no notifications.
    shell("settings put global sysui_demo_allowed 1; settings put global heads_up_notifications_enabled 0")
    demo = "am broadcast -a com.android.systemui.demo -e command"
    time.sleep(4)  # the system bars restart in the new size
    shell(f"{demo} exit; sleep 1; {demo} enter; {demo} network -e wifi hide; {demo} clock -e hhmm 1000; {demo} battery -e level 100 -e plugged false; {demo} notifications -e visible false; "
          f"{demo} network -e wifi show -e level 4 -e fully true; {demo} network -e mobile hide")


def take(device, scene):
    """One screenshot, tried twice: a busy computer can make the emulator show a "not responding" box."""
    out = RAW / f"{device}_{scene}.png"
    for attempt in (1, 2):
        adb("logcat", "-c")
        shell(f"am start -S -n {SCENE_ACTIVITY} --es scene {scene}")
        end = time.time() + 60
        while time.time() < end:
            log = shell("logcat -d -s PuzzlePopScene AndroidRuntime:E")
            if "FATAL" in log:
                sys.exit(f"The app crashed showing {scene}:\n{log}")
            if f"ready {scene}" in log:
                time.sleep(WAIT.get(scene, 0.5))
                png = adb("exec-out", "screencap", "-p")
                if "StoreSceneActivity" in shell("dumpsys window | grep mCurrentFocus"):
                    out.write_bytes(png)
                    print(f"  {out.name}")
                    return
                break
            time.sleep(0.1)
    sys.exit(f"{scene} never came up on the {device}; something else is in front:\n{shell('dumpsys window | grep mCurrentFocus')}")


# --- Drawing with PhotoCraft --------------------------------------------------------------------------------------


class Art:
    """A PhotoCraft document as a list of commands, run in one go by [save]."""

    def __init__(self, size):
        self.size, self.args = size, []

    def add(self, command, **params):
        self.args += ["--cmd", command, "--params", json.dumps(params)]

    def background(self, colours):
        w, h = self.size
        self.add("layer.newFillLayer.gradient", **{"from": colours[1], "to": colours[0], "angle": 60})
        # Big, faint puzzle pieces, partly off the edge.
        unit = min(w, h)
        for x, y, s, turn in ((0.02, 0.9, 0.5, 18), (0.97, 0.2, 0.42, -24)):
            self.piece(x * w, y * h, s * unit, turn, [1, 1, 1, 0.2])

    def piece(self, cx, cy, size, turn, fill):
        """A jigsaw piece: tabs at the top and right, a hole at the left."""
        r, n = 0.17, 24
        knob = [(math.cos(a), math.sin(a)) for a in (math.radians(140 + k * 260 / n) for k in range(n + 1))]
        pts = [(-0.5, -0.5)] + [(r * c, -0.5 - 0.11 + r * s) for c, s in knob]
        pts += [(0.5, -0.5)] + [(0.5 + 0.11 - r * s, r * c) for c, s in knob]
        pts += [(0.5, 0.5), (-0.5, 0.5)] + [(-0.5 + 0.11 - r * s, -r * c) for c, s in knob]
        a = math.radians(turn)
        knots = [[cx + size * (x * math.cos(a) - y * math.sin(a)), cy + size * (x * math.sin(a) + y * math.cos(a))] for x, y in pts]
        self.add("shape.create", kind="path", path={"subpaths": [{"closed": True, "knots": knots}]}, fill=fill, name="Puzzle piece")

    def box(self, rect, radii, fill, name):
        self.add("shape.create", kind="roundedRect", rect=[round(v, 1) for v in rect], radii=radii, fill=fill, name=name)

    def shadow(self, size):
        self.add("layer.layerStyle.dropShadow", color="#1d1147", opacity=38, angle=90, distance=round(size / 2), size=size)

    def text(self, words, y, size, weight, colour, x=None):
        """One line, centred unless [x] is given; [y] is its baseline."""
        self.add("type.create", x=self.size[0] / 2 if x is None else x, y=y, text=words, name=words, align="center" if x is None else "left",
                 font="Open Sans", weight=weight, size=size, color=colour)

    def screen(self, shot, rect, radius):
        """[shot] with rounded corners, exactly filling [rect]."""
        x, y, w, h = rect
        self.box(rect, radius, "#000000", "Screen")
        self.add("file.placeEmbedded", path=str(shot), center=[x + w / 2, y + h / 2], scale=100 * w / image_size(shot)[0])
        self.add("layer.createClippingMask")

    def save(self, out):
        w, h = self.size
        cmd = ["photocraft-cli", "run", "--new", json.dumps({"width": w, "height": h, "background": "white"}), *self.args, "--out", str(out)]
        done = subprocess.run(cmd, capture_output=True, text=True)
        if done.returncode:
            sys.exit(f"PhotoCraft could not make {out.name}:\n{done.stderr[-1500:]}")
        print(f"  {out.relative_to(ROOT)}")


def image_size(path):
    from PIL import Image

    with Image.open(path) as im:
        return im.size


def text_width(words, size, weight):
    from PIL import ImageFont

    face = {800: "ExtraBold", 600: "Semibold"}[weight]
    return ImageFont.truetype(f"/usr/share/fonts/open-sans/OpenSans-{face}.ttf", 100).getlength(words) * size / 100


def device_art(art, shot, device, area):
    """A [device] showing [shot], as big as fits in [area], centred at its top."""
    x, y, w, h = area
    sw, sh = image_size(shot)
    laptop = device == "laptop"
    bezel = {"phone": 0.019, "tablet7": 0.02, "tablet": 0.018, "laptop": 0.012}[device]  # of the shot's longer side
    base = 0.05 if laptop else 0
    k = min(w / (sw + 2 * bezel * max(sw, sh) + (0.16 * sw if laptop else 0)), h / (sh + 2 * bezel * max(sw, sh) + base * sw))
    sw, sh, b = sw * k, sh * k, bezel * max(sw, sh) * k
    left = x + (w - sw) / 2
    shadow = round(0.05 * min(art.size))
    corner = {"phone": 0.1, "tablet7": 0.03, "tablet": 0.025, "laptop": 0.016}[device] * min(sw, sh)
    if laptop:
        deck = (left - 0.08 * sw, y + sh + 2 * b, 1.16 * sw, 0.036 * sw)
        art.box(deck, [6, 6, deck[3] * 0.8, deck[3] * 0.8], "#c3c0d1", "Laptop base")
        art.shadow(shadow)
    art.box((left - b, y, sw + 2 * b, sh + 2 * b), [corner + b] * 2 + ([0, 0] if laptop else [corner + b] * 2), "#17131f", "Device")
    if laptop:
        notch = 0.16 * sw
        art.box((left + (sw - notch) / 2, deck[1], notch, 0.011 * sw), [0, 0, 0.01 * sw, 0.01 * sw], "#9f9bb3", "Laptop notch")
    else:
        art.shadow(shadow)
    art.screen(shot, (left, y + b, sw, sh), corner)


def listing_picture(device, scene, headline, line, colours, out):
    w, h = DEVICES[device]["canvas"]
    art = Art((w, h))
    art.background(colours)
    upright = h > w
    # The longest words decide the size for the whole set, so every picture matches.
    words = [CAPTIONS.get((device, s[0]), s[1:3]) for s in SCENES]
    big = min([h * (0.044 if upright else 0.075)] + [0.9 * w / text_width(t[0], 1, 800) for t in words])
    small = min([h * (0.0215 if upright else 0.035)] + [0.9 * w / text_width(t[1], 1, 600) for t in words])
    art.text(headline, h * (0.082 if upright else 0.115), round(big), 800, INK)
    art.text(line, h * (0.117 if upright else 0.18), round(small), 600, INK_SOFT)
    top = h * (0.15 if upright else 0.225)
    device_art(art, RAW / f"{device}_{scene}.png", device, (0.05 * w, top, 0.9 * w, h * 0.965 - top))
    art.save(out)


def feature_graphic(out):
    """The banner at the top of the listing. Play may cover its edges, so the words stay well inside."""
    art = Art((1024, 500))
    art.background(SKY)
    device_art(art, RAW / "tablet_play.png", "tablet", (440, 78, 560, 360))
    art.text("PuzzlePop", 232, 64, 800, INK, x=56)
    art.text("Jigsaw puzzles from", 292, 30, 600, INK_SOFT, x=59)
    art.text("your own photos", 332, 30, 600, INK_SOFT, x=59)
    art.save(out)


def readme_picture(name, scene):
    from PIL import Image

    im = Image.open(RAW / f"tablet_{scene}.png").convert("RGB")
    im.resize((1400, 875), Image.LANCZOS).save(DOCS / f"{name}.jpg", quality=88, optimize=True)
    print(f"  docs/images/{name}.jpg")


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--only", default=",".join(DEVICES), help="devices, separated by commas")
    ap.add_argument("--scenes", default="", help="screens, separated by commas")
    ap.add_argument("--frame-only", action="store_true", help="take no screenshots")
    ap.add_argument("--raw-only", action="store_true", help="only take screenshots")
    ap.add_argument("--no-build", action="store_true")
    a = ap.parse_args()
    sys.stdout.reconfigure(line_buffering=True)  # show progress live, also in a log
    devices = a.only.split(",")
    if set(devices) - set(DEVICES):
        ap.error(f"devices are {', '.join(DEVICES)}")
    chosen = a.scenes.split(",") if a.scenes else None

    RAW.mkdir(parents=True, exist_ok=True)
    if not a.frame_only:
        if not a.no_build:
            print("Building the app")
            subprocess.run(["./gradlew", ":app:assembleDebug", "-q"], cwd=ROOT, check=True)
        emulator = start_emulator()
        try:
            install()
            for device in devices:
                print(f"{device}:")
                set_device(device)
                scenes = [s[0] for s in SCENES]
                if device == "tablet":
                    scenes += [s for s in README.values() if s not in scenes]
                for scene in chosen or scenes:
                    take(device, scene)
        finally:
            if emulator:  # one that was already running is left alone
                stop_emulator(emulator)
    if a.raw_only:
        return

    print("Drawing the pictures")
    jobs = []
    for device in devices:
        for n, (scene, headline, line, colours) in enumerate(SCENES, 1):
            if (chosen is None or scene in chosen) and (RAW / f"{device}_{scene}.png").exists():
                headline, line = CAPTIONS.get((device, scene), (headline, line))
                jobs.append((listing_picture, device, scene, headline, line, colours, STORE / f"{device}-{n}.png"))
    if "tablet" in devices:
        jobs.append((feature_graphic, STORE / "feature-graphic.png"))
        jobs += [(readme_picture, name, scene) for name, scene in README.items() if chosen is None or scene in chosen]
    with ThreadPoolExecutor(3) as pool:
        for job in [pool.submit(f, *args) for f, *args in jobs]:
            job.result()


if __name__ == "__main__":
    main()
