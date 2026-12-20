#!/usr/bin/env python3
"""Package the launcher artwork without changing the themed or notification glyphs."""

from pathlib import Path
from shutil import copyfile

from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / "icon.png"
RES = ROOT / "app" / "src" / "main" / "res"

# Never package obsolete resources alongside the selected launcher.
LEGACY_NAMES = {
    "ic_launcher.png",
    "ic_launcher_round.png",
    "ic_launcher_foreground.png",
    "ic_launcher_monochrome.png",
    "ic_launcher_tgwsproxy_foreground_v2.png",
    "ic_notification.png",
    "ic_notification_large.png",
    "ic_notification_small.png",
    "notification_app_icon.png",
    "ic_stat_connected.png",
    "ic_stop.png",
    "ic_launcher.xml",
    "ic_launcher_round.xml",
    "ic_notification.xml",
}
ARTWORK = "ic_launcher_tgwsproxy_artwork_v2"
FOREGROUND = "ic_launcher_tgwsproxy_adaptive_v2"
MONOCHROME = "ic_launcher_tgwsproxy_monochrome_v2"
NOTIFICATION_LARGE = "notification_app_icon_v2"
HEADER = '<?xml version="1.0" encoding="utf-8"?>'
NS = 'xmlns:android="http://schemas.android.com/apk/res/android"'

FOREGROUND_XML = f"""\
{HEADER}
<inset {NS}
    android:insetLeft="18%"
    android:insetRight="18%"
    android:insetTop="18%"
    android:insetBottom="18%">
    <bitmap
        android:src="@drawable/{ARTWORK}"
        android:gravity="fill"
        android:filter="true" />
</inset>
"""
ADAPTIVE_XML = f"""\
{HEADER}
<adaptive-icon {NS}>
    <background android:drawable="@color/ic_launcher_background" />
    <foreground android:drawable="@drawable/{FOREGROUND}" />
    <monochrome android:drawable="@drawable/{MONOCHROME}" />
</adaptive-icon>
"""


def write_xml(path: Path, contents: str) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(contents, encoding="utf-8", newline="\n")


def main() -> None:
    if not SRC.is_file():
        raise SystemExit(f"Missing source icon: {SRC}")
    with Image.open(SRC) as icon:
        if icon.format != "PNG" or icon.width != icon.height:
            raise SystemExit("Launcher artwork must be a square PNG")
        icon.verify()

    nodpi = RES / "drawable-nodpi"
    # IconResources and themed launchers use separately committed assets.
    for name in (MONOCHROME, NOTIFICATION_LARGE):
        if not (nodpi / f"{name}.png").is_file():
            raise SystemExit(f"Missing independent icon resource: {name}")

    for path in RES.rglob("*"):
        if path.is_file() and path.name in LEGACY_NAMES:
            path.unlink()

    copyfile(SRC, nodpi / f"{ARTWORK}.png")
    write_xml(RES / "drawable" / f"{FOREGROUND}.xml", FOREGROUND_XML)
    anydpi = RES / "mipmap-anydpi-v26"
    for name in ("ic_launcher_tgwsproxy_v2", "ic_launcher_tgwsproxy_round_v2"):
        write_xml(anydpi / f"{name}.xml", ADAPTIVE_XML)


if __name__ == "__main__":
    main()
