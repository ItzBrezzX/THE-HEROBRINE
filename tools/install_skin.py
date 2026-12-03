#!/usr/bin/env python3
"""
Installs a Herobrine skin taken from the web, replacing the placeholder skin shipped with the mod.

  python tools/install_skin.py skin.png                       a skin PNG you downloaded (NameMC, Planet Minecraft, ...)
  python tools/install_skin.py https://example.com/skin.png   direct link to a skin PNG
  python tools/install_skin.py SomeMinecraftName              downloads that account's current skin from Mojang

Old 64x32 skins are converted to the modern 64x64 layout automatically. Slim (3 px arm) skins are not detected:
the model uses wide arms, so a slim skin shows a 1 px gap in the arm textures.
Then rebuild the mod. No rebuild needed if you only want to test: put the PNG in a resource pack at
assets/the_herobrine/textures/entity/herobrine.png

Skins belong to their authors - check the licence before publishing a build that contains someone's skin.
needs: pip install pillow
"""
import argparse, base64, io, json, sys, urllib.request
from pathlib import Path
from PIL import Image

DEFAULT_OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/the_herobrine/textures/entity/herobrine.png"
UA = {"User-Agent": "the-herobrine-skin-installer"}


def get(url: str) -> bytes:
    with urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=20) as r:
        return r.read()


def skin_from_name(name: str) -> bytes:
    uuid = json.loads(get(f"https://api.mojang.com/users/profiles/minecraft/{name}"))["id"]
    profile = json.loads(get(f"https://sessionserver.mojang.com/session/minecraft/profile/{uuid}"))
    props = {p["name"]: p["value"] for p in profile["properties"]}
    textures = json.loads(base64.b64decode(props["textures"]))
    return get(textures["textures"]["SKIN"]["url"])


def modernise(img: Image.Image) -> Image.Image:
    """64x32 legacy skin -> 64x64 (mirror the right leg/arm onto the left ones, like the game does)."""
    if img.size == (64, 64):
        return img
    if img.size != (64, 32):
        sys.exit(f"unsupported skin size {img.size}; expected 64x64 or 64x32")
    out = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    out.paste(img, (0, 0))
    # (x, y, dx, dy, w, h): copy the rect, flip it horizontally, paste at (x+dx, y+dy)
    for x, y, dx, dy, w, h in (
        (4, 16, 16, 32, 4, 4), (8, 16, 16, 32, 4, 4), (0, 20, 24, 32, 4, 12), (4, 20, 16, 32, 4, 12),
        (8, 20, 8, 32, 4, 12), (12, 20, 16, 32, 4, 12),
        (44, 16, -8, 32, 4, 4), (48, 16, -8, 32, 4, 4), (40, 20, 0, 32, 4, 12), (44, 20, -8, 32, 4, 12),
        (48, 20, -16, 32, 4, 12), (52, 20, -8, 32, 4, 12),
    ):
        part = out.crop((x, y, x + w, y + h)).transpose(Image.FLIP_LEFT_RIGHT)
        out.paste(part, (x + dx, y + dy))
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("source", help="PNG file, direct PNG URL, or a Minecraft username")
    ap.add_argument("-o", "--out", type=Path, default=DEFAULT_OUT)
    args = ap.parse_args()

    src = args.source
    if Path(src).is_file():
        data = Path(src).read_bytes()
    elif src.lower().startswith(("http://", "https://")):
        data = get(src)
    else:
        data = skin_from_name(src)
    img = modernise(Image.open(io.BytesIO(data)).convert("RGBA"))
    args.out.parent.mkdir(parents=True, exist_ok=True)
    img.save(args.out)
    print(f"skin installed -> {args.out}  (rebuild the mod)")


if __name__ == "__main__":
    main()
