"""Makes the pictures in store-assets/ and fastlane/ from the screens the tests draw.

Run from the repository root, with Pillow installed:
    ./gradlew testDebugUnitTest --tests '*HaloScreensTest.store_*'
    python tools/store_assets.py
"""
import shutil
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

SCREENS = Path("app/build/screens")
OUT = Path("store-assets")
FASTLANE = Path("fastlane/metadata/android/en-US/images")
FONTS = Path("app/src/main/res/font")
BLUE = "#1E6BF1"
SHOTS = {
    "store-1-folders": "screenshot-1-folders",
    "store-2-videos": "screenshot-2-videos",
    "store-3-player": "screenshot-3-player",
    "store-4-equalizer": "screenshot-4-equalizer",
    "store-5-landscape": "screenshot-5-landscape",
}
# The middle 72 of the launcher icon's 108 units, which is what a launcher shows.
SVG = f"""<svg xmlns="http://www.w3.org/2000/svg" viewBox="18 18 72 72" width="512" height="512">
  <rect x="18" y="18" width="72" height="72" rx="16" fill="{BLUE}"/>
  <path d="M43 37v34L72 54z" fill="#fff" stroke="#fff" stroke-width="6" stroke-linejoin="round"/>
</svg>
"""


def icon(size):
    big = size * 4
    unit = big / 72
    at = lambda v: (v - 18) * unit
    image = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    draw = ImageDraw.Draw(image)
    draw.rounded_rectangle((0, 0, big - 1, big - 1), 16 * unit, BLUE)
    points = [(at(43), at(37)), (at(43), at(71)), (at(72), at(54))]
    draw.polygon(points, "white")
    draw.line(points + points[:2], "white", round(6 * unit))
    for x, y in points:
        draw.ellipse((x - 3 * unit, y - 3 * unit, x + 3 * unit, y + 3 * unit), "white")
    return image.resize((size, size), Image.LANCZOS)


def rounded(image, radius, border=0):
    """Rounds the corners and puts a dark phone edge around the picture."""
    scale = 3
    w, h = image.width + border * 2, image.height + border * 2
    frame = Image.new("RGB", (w, h), "#0B1B3A")
    inner = Image.new("L", (image.width * scale, image.height * scale))
    ImageDraw.Draw(inner).rounded_rectangle((0, 0, inner.width - 1, inner.height - 1), (radius - border) * scale, 255)
    frame.paste(image, (border, border), inner.resize(image.size, Image.LANCZOS))
    mask = Image.new("L", (w * scale, h * scale))
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, mask.width - 1, mask.height - 1), radius * scale, 255)
    frame.putalpha(mask.resize((w, h), Image.LANCZOS))
    return frame


def banner():
    image = Image.new("RGBA", (1280, 720), "#EAF1FF")
    rings = Image.new("RGBA", (2560, 1440), (0, 0, 0, 0))
    draw = ImageDraw.Draw(rings)
    for radius, color in ((1040, "#DCE8FF"), (760, "#C9DCFF"), (480, "#B3CDFF")):
        draw.ellipse((1920 - radius, 720 - radius, 1920 + radius, 720 + radius), color)
    image.alpha_composite(rings.resize(image.size, Image.LANCZOS))
    font = lambda weight, size: ImageFont.truetype(str(FONTS / f"plus_jakarta_sans{weight}.ttf"), size)
    draw = ImageDraw.Draw(image)
    image.alpha_composite(icon(168), (80, 118))
    draw.text((78, 322), "VX Player", "#0B1B3A", font("_bold", 80))
    draw.text((82, 436), "Your videos, your folders, no ads.", "#33476B", font("_medium", 29))
    x, y = 80, 506
    for chip in ("Works offline", "HW and SW decoding", "10-band equalizer", "Subtitles", "Open source"):
        face = font("_semibold", 20)
        width = round(draw.textlength(chip, face)) + 36
        if x + width > 640:
            x, y = 80, y + 52
        pill = Image.new("L", (width * 4, 160))
        ImageDraw.Draw(pill).rounded_rectangle((0, 0, width * 4 - 1, 159), 80, 255)
        image.paste(BLUE, (x, y), pill.resize((width, 40), Image.LANCZOS))
        draw.text((x + width / 2, y + 20), chip, "white", face, anchor="mm")
        x += width + 12
    for name, left, top, width in (("store-2-videos", 1000, 150, 250), ("store-1-folders", 680, 150, 250), ("store-3-player", 826, 70, 290)):
        shot = Image.open(SCREENS / f"{name}.png").convert("RGB")
        shot = shot.resize((width, shot.height * width // shot.width), Image.LANCZOS)
        image.alpha_composite(rounded(shot, 30, 7), (left, top))
    return image.convert("RGB")


def main():
    phone = FASTLANE / "phoneScreenshots"
    for folder in (OUT, phone):
        folder.mkdir(parents=True, exist_ok=True)
    (OUT / "icon.svg").write_text(SVG, encoding="utf-8", newline="\n")
    icon(1024).save(OUT / "icon-1024.png", optimize=True)
    icon(512).save(OUT / "icon.png", optimize=True)
    banner().save(OUT / "feature-graphic.png", optimize=True)
    for number, (source, name) in enumerate(SHOTS.items(), 1):
        Image.open(SCREENS / f"{source}.png").convert("RGB").save(OUT / f"{name}.png", optimize=True)
        shutil.copyfile(OUT / f"{name}.png", phone / f"{number}.png")
    shutil.copyfile(OUT / "icon.png", FASTLANE / "icon.png")
    banner().resize((1024, 576), Image.LANCZOS).crop((0, 38, 1024, 538)).save(FASTLANE / "featureGraphic.png", optimize=True)


if __name__ == "__main__":
    main()
