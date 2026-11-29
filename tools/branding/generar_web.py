"""Genera las imágenes de la página web (docs/) desde el arte oficial CLICK VIGÍA.

Uso: python3 -I tools/branding/generar_web.py <raiz-del-repo> <ruta-fuente-ttf-variable>
Escribe en docs/branding/ (JPEG):
  click-vigia-og.jpg      1200x630  vista previa Open Graph (WhatsApp, Facebook, X, Telegram…)
  click-vigia-banner.jpg  2400x600  banner panorámico de la landing
"""
import sys
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter, ImageFont

root = Path(sys.argv[1])
font_path = sys.argv[2]
icon = Image.open(root / "app/src/main/res/drawable-nodpi/click_vigia_icono_oficial.png").convert("RGBA")
out_dir = root / "docs/branding"

WHITE = (240, 246, 255)
BLUE_TOP = (90, 200, 255)
BLUE_BOTTOM = (20, 110, 255)
SUB = (190, 214, 240)
TAGLINE = "Tu Cámaras. Tu Control. Tu Seguridad."
FEATURES = "Cámaras IP  ·  Monitoreo  ·  Alertas  ·  Control  ·  Acceso Remoto"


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


def compose(w, h, icon_size, x_text, title, sub, tag, feat):
    img = background(w, h)
    ic = icon.resize((icon_size, icon_size), Image.LANCZOS)
    img.alpha_composite(ic, (int(h * 0.07), (h - icon_size) // 2))
    block = int(title * 1.9) + int(sub * 1.4) + int(tag * 1.5) + feat
    y = (h - block) // 2 - int(title * 0.1)
    gradient_text(img, (x_text, y), "CLICK", font(title, 900), WHITE, (200, 215, 235), (120, 180, 255))
    y += int(title * 0.92)
    gradient_text(img, (x_text, y), "VIGÍA", font(title, 900), BLUE_TOP, BLUE_BOTTOM, (0, 140, 255))
    y += int(title * 1.02)
    d = ImageDraw.Draw(img)
    d.text((x_text + 4, y), "by CLICK TV DIGITAL", font=font(sub, 600), fill=SUB)
    y += int(sub * 1.45)
    d.text((x_text + 4, y), TAGLINE, font=font(tag, 700), fill=WHITE)
    y += int(tag * 1.55)
    d.text((x_text + 4, y), FEATURES, font=font(feat, 500), fill=(120, 205, 255))
    return img.convert("RGB")


compose(1200, 630, 430, 500, 118, 34, 33, 21).save(out_dir / "click-vigia-og.jpg", "JPEG", quality=88, optimize=True)
compose(2400, 600, 500, 620, 150, 44, 48, 34).save(out_dir / "click-vigia-banner.jpg", "JPEG", quality=86, optimize=True, progressive=True)
print("ok")
