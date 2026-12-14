#!/usr/bin/env python3
"""Takes the store screenshots of the app on the emulator, in every language.

Drives the installed app through ADB (taps found with "uiautomator dump", texts read from the
app string resources of each language) and writes, for each fastlane locale:

    1.jpg  main screen (list of the tabs)
    2.jpg  tab edit dialog
    3.jpg  expenses tab
    4.jpg  balances tab
    5.jpg  members tab
    6.jpg  edit screen of the first expense of the list
    7.jpg  edit screen of the reimbursement Lucas → Alice
    8.jpg  PDF report, zoomed so that its tables fill the width of the screen
    9.jpg  settings screen

into <fastlane>/<locale>/images/phoneScreenshots/, replacing a PNG of the same number.

Before the screenshots of a language, the example tab of that language
(bill-samples/pbill-london-<locale>.json, with the fastlane locale) is imported through Settings → Import the tabs: it
replaces the tab of the previous language, which has the same id. The app data is erased once
at the start, so that the example tab is the only one.

Run through "make store-screenshots", which restarts the emulator and installs the app first.
"""

import argparse
import json
import math
import re
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET
from dataclasses import dataclass
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
RES_DIR = ROOT / "app/src/main/res"

# Fastlane locale (also the app language tag and the suffix of the example file) → values folder
LOCALES = {
    "en-US": "values",
    "de-DE": "values-de",
    "es-ES": "values-es",
    "fr-FR": "values-fr",
    "it-IT": "values-it",
    "pt-BR": "values-pt",
    "ru-RU": "values-ru",
    "vi": "values-vi",
    "zh-CN": "values-zh-rCN",
}

DEVICE_DOWNLOADS = "/sdcard/Download"
DEVICE_DUMP = "/sdcard/pbill-ui.xml"
DEVICE_TMP = "/data/local/tmp"
DRIVE_PACKAGE = "com.google.android.apps.docs"
# Background of the table headers of the PDF report (PdfReport.headerBackground)
PDF_HEADER_RGB = (0xE8, 0xF5, 0xE9)
JPEG_QUALITY = 90
TIMEOUT = 20.0

# One-finger zoom ("quick scale": double tap, then drag down) of the PDF viewer, run on the device
QUICK_SCALE_SH = """
x=$1; y=$2; d=$3
input tap $x $y
sleep 0.05
input motionevent DOWN $x $y
i=1; while [ $i -le 15 ]; do input motionevent MOVE $x $((y + d * i / 15)); i=$((i+1)); done
sleep 0.5
input motionevent UP $x $((y + d))
"""
QUICK_SCALE = "pbill-quick-scale.sh"
# Slow drag, held still before release so that it does not fling
DRAG_SH = """
x1=$1; y1=$2; x2=$3; y2=$4
input motionevent DOWN $x1 $y1
i=1; while [ $i -le 10 ]; do input motionevent MOVE $((x1 + (x2 - x1) * i / 10)) $((y1 + (y2 - y1) * i / 10)); i=$((i+1)); done
sleep 0.5
input motionevent UP $x2 $y2
"""
DRAG = "pbill-drag.sh"


class ScreenshotError(Exception):
    pass


@dataclass
class Node:
    text: str
    desc: str
    package: str
    left: int
    top: int
    right: int
    bottom: int

    @property
    def center(self) -> tuple[int, int]:
        return (self.left + self.right) // 2, (self.top + self.bottom) // 2


class Device:
    def __init__(self, adb: str, app_id: str):
        self.adb = [adb, "-e"]
        self.app_id = app_id

    def run(self, *args: str, binary: bool = False) -> str | bytes:
        out = subprocess.run(self.adb + list(args), check=True, capture_output=True)
        return out.stdout if binary else out.stdout.decode("utf-8", "replace")

    def shell(self, command: str) -> str:
        return self.run("shell", command)

    # ── Screen ──

    def nodes(self) -> list[Node]:
        # The dump fails now and then while the screen changes: try again
        for _ in range(5):
            out = self.shell(f"uiautomator dump {DEVICE_DUMP} >/dev/null 2>&1 && cat {DEVICE_DUMP}")
            start = out.find("<?xml")
            if start >= 0:
                break
            time.sleep(0.5)
        else:
            raise ScreenshotError("uiautomator dump failed")
        nodes = []
        for n in ET.fromstring(out[start:]).iter("node"):
            left, top, right, bottom = map(int, re.findall(r"-?\d+", n.get("bounds", "[0,0][0,0]")))
            nodes.append(Node(n.get("text", ""), n.get("content-desc", ""), n.get("package", ""),
                              left, top, right, bottom))
        return nodes

    def find(self, text: str | None = None, desc: str | None = None) -> list[Node]:
        return [n for n in self.nodes()
                if (text is None or n.text == text) and (desc is None or n.desc == desc)]

    def wait(self, text: str | None = None, desc: str | None = None, timeout: float = TIMEOUT) -> list[Node]:
        end = time.monotonic() + timeout
        while True:
            found = self.find(text, desc)
            if found:
                return found
            if time.monotonic() > end:
                raise ScreenshotError(f"not found on screen: text={text!r} desc={desc!r}")
            time.sleep(0.5)

    def tap(self, node: Node) -> None:
        x, y = node.center
        self.shell(f"input tap {x} {y}")

    def tap_text(self, text: str | None = None, desc: str | None = None) -> None:
        self.tap(self.wait(text, desc)[0])
        time.sleep(0.8)

    def back(self) -> None:
        self.shell("input keyevent BACK")
        time.sleep(0.8)

    def screencap(self) -> Image.Image:
        with tempfile.NamedTemporaryFile(suffix=".png") as f:
            f.write(self.run("exec-out", "screencap -p", binary=True))
            f.flush()
            return Image.open(f.name).convert("RGB")

    def install_script(self, name: str, script: str) -> None:
        """Copies a shell script to the device (inlined in "sh -c", the gestures are not recognized)."""
        with tempfile.NamedTemporaryFile("w", suffix=".sh") as f:
            f.write(script.lstrip())
            f.flush()
            self.run("push", f.name, f"{DEVICE_TMP}/{name}")

    def run_script(self, name: str, *args: int) -> None:
        self.shell(f"sh {DEVICE_TMP}/{name} " + " ".join(str(a) for a in args))

    def top_package(self) -> str:
        out = self.shell("dumpsys activity activities | grep -m1 topResumedActivity")
        m = re.search(r" u\d+ ([^/ ]+)/", out)
        return m.group(1) if m else ""

    # ── App ──

    def stop_app(self) -> None:
        self.shell(f"am force-stop {self.app_id}")

    def start_app(self) -> None:
        self.shell(f"am start -n {self.app_id}/net.cardolan.pbill.MainActivity")

    def set_app_locale(self, tag: str) -> None:
        self.shell(f"cmd locale set-app-locales {self.app_id} --locales {tag}")


def read_strings(values_dir: str) -> dict[str, str]:
    """String resources of one language, falling back to the default ones."""
    def load(path: Path) -> dict[str, str]:
        if not path.exists():
            return {}
        strings = {}
        for s in ET.parse(path).getroot().iter("string"):
            text = "".join(s.itertext())
            text = re.sub(r"\\u([0-9a-fA-F]{4})", lambda m: chr(int(m.group(1), 16)), text)
            text = text.replace("\\n", "\n").replace("\\'", "'").replace('\\"', '"').replace("\\@", "@")
            strings[s.get("name")] = text
        return strings

    strings = load(RES_DIR / "values/strings.xml")
    strings.update(load(RES_DIR / values_dir / "strings.xml"))
    return strings


def android_format(template: str, *args: str) -> str:
    """Fills the %1$s… placeholders of a string resource."""
    return re.sub(r"%(\d+)\$s", lambda m: args[int(m.group(1)) - 1], template)


# ── PDF zoom ──

def pdf_header(im: Image.Image, top: int) -> tuple[int, int, int] | None:
    """First table header row of the PDF report below `top`: (y, left x, right x)."""
    width, height = im.size
    px = im.load()

    def is_header(x: int, y: int) -> bool:
        return all(abs(c - e) <= 3 for c, e in zip(px[x, y], PDF_HEADER_RGB))

    for y in range(top, height, 2):
        xs = [x for x in range(0, width, 2) if is_header(x, y)]
        if len(xs) > width // 6:
            # Rows of the header strip may hold text: take the widest extent near the first row
            return y, xs[0], xs[-1] + 1
    return None


# Zoom of the quick scale of the viewer, measured: exp(QS_LOG_ZOOM_PER_PX × (drag − QS_SLOP)),
# the first pixels of the drag only crossing the touch slop
QS_LOG_ZOOM_PER_PX = 0.00163
QS_SLOP = 24


def zoom_pdf(device: Device, top: int) -> None:
    """Zooms the PDF viewer so that the first table spans the screen width, then centers it."""
    width = device.screencap().size[0]
    # Aim a little below the full width: a table cut by the screen edges cannot be measured
    target = width * 0.985
    good_enough = width * 0.95
    for _ in range(8):
        header = pdf_header(device.screencap(), top)
        if header is None:
            raise ScreenshotError("PDF table header not found")
        y, left, right = header
        span = right - left
        clipped = left <= 1 or right >= width - 1
        if not clipped and span >= good_enough:
            break
        # A table wider than the screen is cut by its edges: zoom out a bit
        ratio = 0.93 if clipped else target / span
        length = abs(math.log(ratio)) / QS_LOG_ZOOM_PER_PX + QS_SLOP
        drag = round(min(300, length)) * (1 if ratio > 1 else -1)
        device.run_script(QUICK_SCALE, width // 2, y, drag)
        time.sleep(1.2)
    else:
        raise ScreenshotError("could not zoom the PDF to the screen width")
    # Centers the table horizontally (a drag shorter than the touch slop does not move)
    shift = (width - span) // 2 - left
    if abs(shift) > 2:
        y0 = min(y + 300, device.screencap().size[1] - 400)
        sign = 1 if shift > 0 else -1
        device.run_script(DRAG, width // 2 - sign * QS_SLOP, y0, width // 2 + shift, y0)
        time.sleep(1)


# ── Screenshots ──

def save(device: Device, out_dir: Path, number: int) -> None:
    time.sleep(1.0)  # ripples and transitions
    out_dir.mkdir(parents=True, exist_ok=True)
    path = out_dir / f"{number}.jpg"
    device.screencap().save(path, "JPEG", quality=JPEG_QUALITY, optimize=True)
    old = out_dir / f"{number}.png"
    if old.exists():
        old.unlink()
    print(f"  ✓ {path.relative_to(ROOT)}", flush=True)


def import_sample(device: Device, s: dict[str, str], sample: Path) -> None:
    """Settings → Import the tabs → the example file, alone in Downloads."""
    device.shell(f"rm -f {DEVICE_DOWNLOADS}/pbill-london-*.json")
    device.run("push", str(sample), f"{DEVICE_DOWNLOADS}/{sample.name}")
    device.tap_text(desc=s["action_more"])
    device.tap_text(s["action_settings"])
    device.tap_text(s["settings_import"])
    device.tap_text(sample.name)
    # Confirmation dialog: its button has the same text as the settings item, hidden behind it
    device.wait(s["import_confirm_title"])
    device.tap_text(s["settings_import"])
    time.sleep(1.5)
    device.shell(f"rm -f {DEVICE_DOWNLOADS}/{sample.name}")
    device.back()


def take_locale(device: Device, locale: str, fastlane_dir: Path, samples_dir: Path) -> None:
    s = read_strings(LOCALES[locale])
    sample = samples_dir / f"pbill-london-{locale}.json"
    if not sample.exists():
        raise ScreenshotError(f"{sample} not found")
    tab = json.loads(sample.read_text(encoding="utf-8"))["tabs"][0]
    members = {m["id"]: m["name"] for m in tab["members"]}
    titles = {e["title"] for e in tab["expenses"] if e["kind"] == "EXPENSE" and e["title"]}
    out_dir = fastlane_dir / locale / "images/phoneScreenshots"
    print(f"→ {locale} ({sample.name})", flush=True)

    device.stop_app()
    device.set_app_locale(locale)
    device.start_app()
    device.wait(desc=s["action_more"])
    import_sample(device, s, sample)

    # 1. Tabs
    device.wait(tab["name"])
    save(device, out_dir, 1)

    # 2. Tab edit dialog
    device.tap_text(tab["name"])
    device.wait(s["tab_members"])
    device.tap_text(desc=s["action_more"])
    device.tap_text(s["action_edit_group"])
    device.wait(s["action_cancel"])
    save(device, out_dir, 2)
    device.tap_text(s["action_cancel"])

    # 3-5. Expenses, balances, members
    device.wait(s["tab_expenses"])
    save(device, out_dir, 3)
    device.tap_text(s["tab_balances"])
    save(device, out_dir, 4)
    device.tap_text(s["tab_members"])
    save(device, out_dir, 5)

    # 6. First expense of the list
    device.tap_text(s["tab_expenses"])
    end = time.monotonic() + TIMEOUT
    while not (shown := [n for n in device.nodes() if n.text in titles]):
        if time.monotonic() > end:
            raise ScreenshotError("no expense on screen")
        time.sleep(0.5)
    device.tap(min(shown, key=lambda n: n.top))
    device.wait(desc=s["action_save"])
    save(device, out_dir, 6)
    device.back()

    # 7. Reimbursement Lucas → Alice (the transfers come after the settlements header)
    device.tap_text(s["tab_balances"])
    label = android_format(s["transfer_label"], "Lucas", "Alice")
    for _ in range(4):
        nodes = device.nodes()
        header = next((n for n in nodes if n.text == s["transfers_header"]), None)
        rows = [n for n in nodes if n.text == label and header is not None and n.top > header.bottom]
        if rows:
            device.tap(rows[0])
            break
        device.run_script(DRAG, 540, 1800, 540, 1000)
    else:
        raise ScreenshotError(f"reimbursement {label!r} not found")
    device.wait(desc=s["action_save"])
    save(device, out_dir, 7)
    device.back()

    # 8. PDF report in the viewer, started afresh (it would show the previous report)
    device.shell(f"am force-stop {DRIVE_PACKAGE}")
    device.tap_text(desc=s["action_more"])
    device.tap_text(s["action_open_pdf"])
    end = time.monotonic() + TIMEOUT
    while device.top_package() != DRIVE_PACKAGE:
        if time.monotonic() > end:
            raise ScreenshotError(f"the PDF viewer ({DRIVE_PACKAGE}) did not open")
        time.sleep(0.5)
    viewer_top = 300  # below the viewer toolbar
    while pdf_header(device.screencap(), viewer_top) is None:
        if time.monotonic() > end:
            raise ScreenshotError("the PDF report is not shown")
        time.sleep(0.5)
    time.sleep(1)
    zoom_pdf(device, viewer_top)
    save(device, out_dir, 8)
    device.back()

    # 9. Settings
    device.wait(s["tab_members"])
    device.back()
    device.tap_text(desc=s["action_more"])
    device.tap_text(s["action_settings"])
    device.wait(s["settings_import"])
    save(device, out_dir, 9)
    device.back()


ANIMATION_SETTINGS = ("window_animation_scale", "transition_animation_scale", "animator_duration_scale")


def demo_mode(device: Device, on: bool) -> None:
    """Clean status bar: fixed clock, full signal and battery, no notification icons."""
    def demo(command: str, extras: str = "") -> None:
        device.shell(f"am broadcast -a com.android.systemui.demo -e command {command} {extras} >/dev/null")

    if not on:
        demo("exit")
        return
    device.shell("settings put global sysui_demo_allowed 1")
    demo("enter")
    demo("clock", "-e hhmm 1000")
    demo("battery", "-e level 100 -e plugged false")
    demo("network", "-e wifi show -e level 4")
    demo("network", "-e mobile hide")
    demo("notifications", "-e visible false")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    parser.add_argument("--adb", default="adb")
    parser.add_argument("--app-id", required=True)
    parser.add_argument("--fastlane-dir", type=Path, required=True)
    parser.add_argument("--samples-dir", type=Path, required=True)
    parser.add_argument("locales", nargs="*", help=f"fastlane locales (default: all: {' '.join(LOCALES)})")
    args = parser.parse_args()

    locales = args.locales or list(LOCALES)
    unknown = [loc for loc in locales if loc not in LOCALES]
    if unknown:
        parser.error(f"unknown locale(s): {' '.join(unknown)} (known: {' '.join(LOCALES)})")

    device = Device(args.adb, args.app_id)
    saved = {k: device.shell(f"settings get global {k}").strip() for k in ANIMATION_SETTINGS}
    try:
        for k in ANIMATION_SETTINGS:
            device.shell(f"settings put global {k} 0")
        demo_mode(device, True)
        device.install_script(QUICK_SCALE, QUICK_SCALE_SH)
        device.install_script(DRAG, DRAG_SH)
        # Only the example tab must be listed
        device.shell(f"pm clear {args.app_id} >/dev/null")
        for locale in locales:
            take_locale(device, locale, args.fastlane_dir.resolve(), args.samples_dir.resolve())
    except (ScreenshotError, subprocess.CalledProcessError) as e:
        print(f"✗ {e}", file=sys.stderr)
        return 1
    finally:
        demo_mode(device, False)
        for k, v in saved.items():
            device.shell(f"settings put global {k} {v if v != 'null' else 1}")
    print("✓ Screenshots done")
    return 0


if __name__ == "__main__":
    sys.exit(main())
