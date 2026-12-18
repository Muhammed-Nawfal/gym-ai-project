#!/usr/bin/env python3
"""Generates the web icons / social preview image from the JackZilla artwork.

Run from frontend-react/gym-ai-mobile:   python3 scripts/generate-pwa-assets.py
Needs Pillow (pip install pillow). Outputs go to public/ (copied to the site root by
`expo export`) plus assets/images/favicon.png.
"""
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
LOGO = Image.open(ROOT / "assets/images/jackzilla-icon.jpg").convert("RGB")      # gold mark on black
WORDMARK = Image.open(ROOT / "assets/images/jackzilla-wordmark.png").convert("RGBA")
PUBLIC = ROOT / "public"
PUBLIC.mkdir(exist_ok=True)

BLACK = (0, 0, 0)
GOLD = (212, 175, 55)
MUTED = (161, 161, 170)


def square(size: int, scale: float = 1.0) -> Image.Image:
    """Logo centered on black. scale < 1 leaves padding (needed for maskable icons)."""
    canvas = Image.new("RGB", (size, size), BLACK)
    inner = round(size * scale)
    logo = LOGO.resize((inner, inner), Image.LANCZOS)
    offset = (size - inner) // 2
    canvas.paste(logo, (offset, offset))
    return canvas


# Install icons. "maskable" icons get cropped into circles/squircles by Android, so the art
# must sit inside the central ~80% "safe zone".
square(192).save(PUBLIC / "icon-192.png")
square(512).save(PUBLIC / "icon-512.png")
square(512, 0.72).save(PUBLIC / "icon-maskable-512.png")
# iOS "Add to Home Screen" icon: opaque, iOS rounds the corners itself.
square(180, 0.92).save(PUBLIC / "apple-touch-icon.png")

# Browser tab icon (replaces Expo's default blue "A").
fav = square(256)
fav.save(PUBLIC / "favicon.ico", sizes=[(16, 16), (32, 32), (48, 48)])
fav.resize((48, 48), Image.LANCZOS).save(ROOT / "assets/images/favicon.png")

# Social preview (LinkedIn / Slack / iMessage link cards): 1200x630.
og = Image.new("RGB", (1200, 630), BLACK)
og.paste(LOGO.resize((360, 360), Image.LANCZOS), (90, 135))
word = WORDMARK.copy()
word.thumbnail((620, 240), Image.LANCZOS)
og.paste(word, (500, 165), word)
draw = ImageDraw.Draw(og)
try:
    bold = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 34)
    regular = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", 26)
except OSError:
    bold = regular = ImageFont.load_default()
draw.text((505, 380), "Your AI gym coach", font=bold, fill=GOLD)
draw.text((505, 432), "Track workouts and PRs, and get plans", font=regular, fill=MUTED)
draw.text((505, 468), "that fit you from Jack, your AI coach.", font=regular, fill=MUTED)
og.save(PUBLIC / "og-image.png", optimize=True)

print("wrote:", ", ".join(sorted(p.name for p in PUBLIC.iterdir())))
