#!/usr/bin/env python3
"""Gera ícones do app e logo da tela inicial a partir do logo Tenkaichi Zero."""
import os
from PIL import Image

SRC = "/home/alogerf/Downloads/71_Sem_Titulo_20260625192304.png"
RES = "/home/alogerf/dmz-pojav/app_pojavlauncher/src/main/res"
SIZES = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}

img = Image.open(SRC).convert("RGB")
w, h = img.size
side = min(w, h)
sq = img.crop(((w - side) // 2, 0, (w - side) // 2 + side, side))

for d, px in SIZES.items():
    out = os.path.join(RES, "mipmap-" + d)
    for name in ("ic_launcher.png", "ic_launcher_round.png"):
        sq.resize((px, px), Image.LANCZOS).save(os.path.join(out, name))
    for name in ("ic_launcher_foreground.png",):
        p = os.path.join(out, name)
        if os.path.exists(p):
            sq.resize((px, px), Image.LANCZOS).save(p)

nodpi = os.path.join(RES, "drawable-nodpi")
os.makedirs(nodpi, exist_ok=True)
logo = img.copy()
logo.thumbnail((900, 900), Image.LANCZOS)
logo.save(os.path.join(nodpi, "dmz_logo.png"), optimize=True)
print("ok", logo.size)
