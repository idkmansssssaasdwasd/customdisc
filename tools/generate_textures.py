#!/usr/bin/env python3
"""Generates the two 16x16 item textures. Needs Pillow: pip install pillow"""
import math, os
from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources",
                   "assets", "customdisc", "textures", "item")
os.makedirs(OUT, exist_ok=True)

def hexc(h, a=255):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)

# ---------------- YouTube disc: red/white, clearly not a vanilla (black) disc ----------------
def disc():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    cx = cy = 7.5
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - cx, y - cy)
            if d > 7.6:
                continue
            if d > 6.7:   c = hexc("#7a0d10")            # dark rim
            elif d > 4.6: c = hexc("#e52d27")            # red body
            elif d > 4.0: c = hexc("#a81a1d")            # groove ring
            else:         c = hexc("#fafafa")            # white label
            # soft highlight on the upper-left of the red body
            if 4.0 < d <= 6.7 and (x + y) <= 10 and x < 8:
                c = hexc("#ff6a5e")
            px[x, y] = c
    # red play triangle on the label
    for (x, y) in [(6,5),(6,6),(6,7),(6,8),(6,9),
                   (7,6),(7,7),(7,8),
                   (8,7)]:
        px[x, y] = hexc("#e52d27")
    px[9, 7] = hexc("#e52d27")  # tip
    img.save(os.path.join(OUT, "youtube_disc.png"))

# ---------------- MP3 player: iPod-style ----------------
def mp3():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    body, edge, hi = hexc("#2b2c31"), hexc("#0c0c0e"), hexc("#4a4c54")
    # body x 3..12, y 0..15 with rounded corners
    for y in range(0, 16):
        for x in range(3, 13):
            corner = (x in (3, 12)) and (y in (0, 15))
            if corner:
                continue
            border = x in (3, 12) or y in (0, 15)
            px[x, y] = edge if border else body
    for y in range(1, 14):          # left highlight
        px[4, y] = hi if y > 0 else px[4, y]
    # screen x 4..11, y 2..6
    scr_bg, scr_edge = hexc("#cfe9f2"), hexc("#5d7480")
    for y in range(2, 7):
        for x in range(4, 12):
            px[x, y] = scr_edge if (y in (2, 6) or x in (4, 11)) else scr_bg
    # music note (x 5..6, y 3..5): stem + head
    note = hexc("#1b2a33")
    for p in [(6,3),(6,4),(5,5),(6,5)]:
        px[p] = note
    # equalizer bars (x 8,9,10), alternating shades so they stay distinct
    for x, h, col in [(8,1,"#2a7fd4"),(9,3,"#1c5ea8"),(10,2,"#2a7fd4")]:
        for k in range(h):
            px[x, 5 - k] = hexc(col)
    # click wheel: centre (7.5, 10.5) radius 3.4
    wheel, wheel_edge = hexc("#55575f"), hexc("#17171a")
    cx, cy = 7.5, 10.5
    for y in range(7, 15):
        for x in range(4, 12):
            d = math.hypot(x - cx, y - cy)
            if d <= 3.6:
                px[x, y] = wheel_edge if d > 3.0 else wheel
    # centre button (2x2)
    for p in [(7,10),(8,10),(7,11),(8,11)]:
        px[p] = hexc("#1d1e22")
    # four lighter dots: top, bottom, left, right
    dot = hexc("#c9ccd4")
    for p in [(7,8),(7,13),(5,10),(10,10)]:
        px[p] = dot
    img.save(os.path.join(OUT, "mp3_player.png"))

disc()
mp3()
print("textures written to", os.path.abspath(OUT))
