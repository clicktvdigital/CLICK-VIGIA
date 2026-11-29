"""Genera el icono de la app (capa frontal adaptativa) desde el arte oficial CLICK VIGÍA.

Uso: python3 -I tools/branding/generar_icono_app.py <raiz_repo>
Toma docs/branding/CLICK_VIGIA.png, recorta la parte de marca (cámara + escudo +
«CLICK VIGÍA» + «by CLICK TV DIGITAL»), la centra en un lienzo cuadrado oscuro y
escribe app/src/main/res/drawable-nodpi/click_vigia_icono_app.png.
"""
import sys
from pathlib import Path
from PIL import Image

root = Path(sys.argv[1])
art = Image.open(root / "docs/branding/CLICK_VIGIA.png").convert("RGB")
w, h = art.size
# Parte de marca: desde arriba hasta debajo de «by CLICK TV DIGITAL» (~74 % del alto).
brand = art.crop((0, 0, w, int(h * 0.745)))
side = 512
canvas = Image.new("RGB", (side, side), (6, 14, 32))
scale = min(side / brand.width, side / brand.height)
bw, bh = int(brand.width * scale), int(brand.height * scale)
brand = brand.resize((bw, bh), Image.LANCZOS)
canvas.paste(brand, ((side - bw) // 2, (side - bh) // 2))
out = root / "app/src/main/res/drawable-nodpi/click_vigia_icono_app.png"
canvas.save(out, optimize=True)
print(out, canvas.size)
