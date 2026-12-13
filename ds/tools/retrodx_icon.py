#!/usr/bin/env python3
"""RetroDX's launcher icon (#77) from the RetroDX logo, the owner's own art.

RetroDS's launcher layout (RETRO over the D/S box) on RetroDS's dark, with
the logo's paint: the green underline, the X over the box, DX beside it.
One adaptive icon (Android masks it to its own shape) for both builds: a
solid background, the foreground cut from the logo, and a monochrome layer
(the foreground's shape) for themed icons.

  python3 ds/tools/retrodx_icon.py LOGO.png android/app/src/main

LOGO.png: the logo cut out on a transparent background, 2720x1530 (the
workspace's showcase/RetroDX.png). Needs Pillow.
"""
import sys
from PIL import Image

BG = (17, 17, 20, 255)  # RetroDS's avatar background
# the logo's parts, in its own pixels: RETRO with its underline, and the
# crossed D/S box with DX (they overlap in the logo, so they stay one piece)
RETRO = (40, 440, 1438, 1210)
BOX_DX = (1443, 315, 2685, 1255)
DENSITIES = [("mdpi", 1), ("hdpi", 1.5), ("xhdpi", 2), ("xxhdpi", 3), ("xxxhdpi", 4)]


def foreground(logo, size, content_h=0.51, gap=0.03):
    """The foreground layer, 108 dp at size px: the parts stacked, centred in the 66 dp safe zone."""
    retro, group = logo.crop(RETRO), logo.crop(BOX_DX)
    s = content_h * size / (retro.height + group.height + gap / content_h * retro.height)
    r = retro.resize((round(retro.width * s), round(retro.height * s)), Image.LANCZOS)
    g = group.resize((round(group.width * s), round(group.height * s)), Image.LANCZOS)
    fg = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    top = round((size - (r.height + g.height + gap * size)) / 2)
    fg.alpha_composite(r, (round((size - r.width) / 2), top))
    fg.alpha_composite(g, (round((size - g.width) / 2) + round(0.02 * size), top + r.height + round(gap * size)))
    return fg


def flat(fg):
    im = Image.new("RGBA", fg.size, BG)
    im.alpha_composite(fg)
    return im


def main(logo_path, main_dir):
    logo = Image.open(logo_path).convert("RGBA")
    if logo.size != (2720, 1530):
        sys.exit(f"{logo_path}: expected the 2720x1530 logo, got {logo.size}")
    for name, k in DENSITIES:
        n = round(108 * k)
        fg = foreground(logo, n)
        out = f"{main_dir}/res/mipmap-{name}/"
        fg.save(out + "ic_launcher_foreground.png", optimize=True)
        Image.new("RGBA", (n, n), BG).save(out + "ic_launcher_background.png", optimize=True)
        mono = Image.new("RGBA", (n, n), (255, 255, 255, 0))
        mono.putalpha(fg.getchannel("A"))
        mono.save(out + "ic_launcher_monochrome.png", optimize=True)
        # the square icon (Android 8 and later use the adaptive one): the middle 72 of 108 dp
        o, size = n * 18 // 108, round(48 * k)
        flat(fg).crop((o, o, n - o, n - o)).resize((size, size), Image.LANCZOS).save(out + "ic_launcher.png", optimize=True)
    # the store's 512 px square: the whole 108 dp, as an adaptive icon's full bleed
    flat(foreground(logo, 512)).convert("RGB").save(f"{main_dir}/ic_launcher-playstore.png", optimize=True)


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2])
