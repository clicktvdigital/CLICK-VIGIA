"""Genera el banner panorámico de Android TV y la versión compacta para celular
a partir del icono oficial (app/src/main/res/drawable-nodpi/click_vigia_icono_oficial.png)
y de la identidad de docs/branding/CLICK_VIGIA.png (textos y colores).

Uso: python3 -I tools/branding/generar_banners.py <raiz-del-repo> <ruta-fuente-ttf-variable>
Escribe en app/src/main/res/drawable-nodpi/ (JPEG, sin transparencia):
  click_vigia_banner_tv.jpg   1280x720  banner del lanzador de Android TV (16:9)
  click_vigia_cabecera_tv.jpg 1920x400  cabecera panorámica dentro de la app en TV
  click_vigia_compacto.jpg     960x240  cabecera compacta en celular
No toca mipmap/ic_launcher*.
"""
import sys
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter, ImageFont

root = Path(sys.argv[1])
font_path = sys.argv[2]
icon = Image.open(root / "app/src/main/res/drawable-nodpi/click_vigia_icono_oficial.png").convert("RGBA")
out_dir = root / "app/src/main/res/drawable-nodpi"

WHITE = (240, 246, 255)
BLUE_TOP = (90, 200, 255)
BLUE_BOTTOM = (20, 110, 255)
SUB = (190, 214, 240)


def font(size, weight):
    f = ImageFont.truetype(font_path, size)
    axes = f.get_variation_axes()
    f.set_variation_by_axes([weight] + [a["default"] for a in axes[1:]])
    return f


def background(w, h):
    bg = Image.new("RGBA", (w, h), (5, 9, 20, 255))
    glow = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(glow)
    d.ellipse((-int(h * 0.4), -int(h * 0.2), int(h * 1.3), int(h * 1.2)), fill=(20, 90, 230, 120))
    d.ellipse((int(w * 0.55), int(h * 0.35), int(w * 1.2), int(h * 1.4)), fill=(0, 170, 255, 45))
    glow = glow.filter(ImageFilter.GaussianBlur(h // 5))
    return Image.alpha_composite(bg, glow)


def gradient_text(img, xy, text, fnt, top, bottom, glow_rgb):
    w, h = img.size
    mask = Image.new("L", (w, h), 0)
    ImageDraw.Draw(mask).text(xy, text, font=fnt, fill=255)
    bbox = mask.getbbox()
    grad = Image.new("RGBA", (w, h))
    gd = ImageDraw.Draw(grad)
    y0, y1 = bbox[1], bbox[3]
    for y in range(h):
        t = min(1, max(0, (y - y0) / max(1, y1 - y0)))
        gd.line([(0, y), (w, y)], fill=tuple(int(top[i] + (bottom[i] - top[i]) * t) for i in range(3)) + (255,))
    halo = Image.new("RGBA", (w, h), glow_rgb + (0,))
    halo.putalpha(mask.filter(ImageFilter.GaussianBlur(max(2, fnt.size // 14))).point(lambda v: int(v * 0.7)))
    img.alpha_composite(halo)
    img.paste(grad, (0, 0), mask)
    return bbox


def compose(w, h, icon_size, title_size, sub_size, x_text, tagline):
    img = background(w, h)
    ic = icon.resize((icon_size, icon_size), Image.LANCZOS)
    img.alpha_composite(ic, (int(h * 0.08), (h - icon_size) // 2))
    f_title = font(title_size, 900)
    f_sub = font(sub_size, 600)
    line_gap = int(title_size * 0.02)
    # Bloque de texto centrado verticalmente.
    block_h = int(title_size * 1.85) + sub_size + (sub_size if tagline else 0)
    y = (h - block_h) // 2 - int(title_size * 0.12)
    gradient_text(img, (x_text, y), "CLICK", f_title, WHITE, (200, 215, 235), (120, 180, 255))
    y += int(title_size * 0.92) + line_gap
    gradient_text(img, (x_text, y), "VIGÍA", f_title, BLUE_TOP, BLUE_BOTTOM, (0, 140, 255))
    y += int(title_size * 1.0)
    d = ImageDraw.Draw(img)
    d.text((x_text + 4, y), "by CLICK TV DIGITAL", font=f_sub, fill=SUB)
    if tagline:
        d.text((x_text + 4, y + int(sub_size * 1.35)), tagline, font=font(int(sub_size * 0.8), 500), fill=(150, 176, 205))
    return img.convert("RGB")


def save(img, name):
    img.save(out_dir / name, "JPEG", quality=90, optimize=True, progressive=False)


# Android TV: banner del lanzador 16:9 (320x180 dp).
save(compose(1280, 720, 560, 190, 54, 650, "Control Local de Cámaras IP"), "click_vigia_banner_tv.jpg")
# Android TV: cabecera panorámica dentro de la app.
save(compose(1920, 400, 340, 128, 40, 420, "Control Local de Cámaras IP"), "click_vigia_cabecera_tv.jpg")
# Celular: franja compacta 4:1.
save(compose(960, 240, 212, 92, 30, 250, None), "click_vigia_compacto.jpg")
print("ok")
