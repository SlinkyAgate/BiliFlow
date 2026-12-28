#!/usr/bin/env python3
"""BiliFlow 启动图标生成器（Pillow）。

风格来源：深靛紫圆角底 + 青/品红双色霓虹复古电视（天线、双脚、
播放三角、音符），叠加高斯光晕模拟霓虹灯管发光。输出：
  - 各密度 mipmap/ic_launcher.png（圆角方形）
  - 各密度 mipmap/ic_launcher_round.png（圆形）
  - 各密度 mipmap/ic_launcher_foreground.png（自适应图标前景，透明底）
  - tools/icon_preview.png（1080 主图，供文档/预览使用）

运行：python tools/generate_launcher_icon.py
"""
from __future__ import annotations

import math
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "app/src/main/res"
SIZE = 1080  # 基准画布

CYAN = (35, 229, 255)
PINK = (255, 48, 197)
PURPLE = (122, 74, 255)
WHITE = (255, 255, 255)

DENSITIES = {
    "mipmap-mdpi": (1.0, 48, 108),
    "mipmap-hdpi": (1.5, 72, 162),
    "mipmap-xhdpi": (2.0, 96, 216),
    "mipmap-xxhdpi": (3.0, 144, 324),
    "mipmap-xxxhdpi": (4.0, 192, 432),
}


def lerp(a: float, b: float, t: float) -> float:
    return a + (b - a) * t


def mix(c1: tuple[int, int, int], c2: tuple[int, int, int], t: float) -> tuple[int, int, int]:
    return tuple(int(lerp(c1[i], c2[i], t)) for i in range(3))


def linear_gradient(c1, c2, diagonal: bool = True) -> Image.Image:
    """整幅线性渐变，用作霓虹线段的着色源。"""
    grad = Image.new("RGBA", (SIZE, SIZE))
    px = grad.load()
    for y in range(SIZE):
        for x in range(SIZE):
            t = (x / SIZE * 0.55 + y / SIZE * 0.45) if diagonal else y / SIZE
            r, g, b = mix(c1, c2, t)
            px[x, y] = (r, g, b, 255)
    return grad


GRAD_CYAN_PINK = linear_gradient(CYAN, PINK)
GRAD_PINK_PURPLE = linear_gradient(PINK, PURPLE)
GRAD_CYAN = linear_gradient((150, 250, 255), (25, 220, 255), diagonal=False)
GRAD_PINK = linear_gradient((255, 130, 230), (255, 35, 190), diagonal=False)
GRAD_SHADOW = linear_gradient((120, 50, 220), (90, 30, 190), diagonal=False)


def make_background() -> Image.Image:
    """深靛紫径向渐变 + 隐约同心圆纹理 + 右上柔光。"""
    bg = Image.new("RGBA", (SIZE, SIZE))
    px = bg.load()
    cx, cy, max_r = 540.0, 470.0, 760.0
    for y in range(SIZE):
        for x in range(SIZE):
            r = math.hypot(x - cx, y - cy) / max_r
            t = min(r, 1.0)
            # 中心偏亮的紫 → 边缘近黑的深靛蓝
            col = mix((43, 22, 122), (9, 5, 40), t ** 0.75)
            # 右上角极淡的品红柔光
            glow = max(0.0, 1.0 - math.hypot(x - 900, y - 150) / 520.0) ** 2
            col = mix(col, (92, 32, 140), glow * 0.35)
            px[x, y] = (*col, 255)

    rings = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    rd = ImageDraw.Draw(rings)
    for radius in range(120, 800, 44):
        rd.ellipse(
            [540 - radius, 540 - radius, 540 + radius, 540 + radius],
            outline=(180, 170, 255, 10), width=2,
        )
    bg = Image.alpha_composite(bg, rings.filter(ImageFilter.GaussianBlur(1.2)))

    # 圆角方形遮罩（四角透明），圆角半径与参考图一致
    mask = Image.new("L", (SIZE, SIZE), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, SIZE - 1, SIZE - 1], radius=250, fill=255)
    bg.putalpha(mask)
    return bg


class Neon:
    """把霓虹线段/图形画到 core 层，并统一生成光晕。"""

    def __init__(self) -> None:
        self.core = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))

    def _stamp(self, draw_fn, gradient, white_core: bool = True, core_width: int = 3):
        mask = Image.new("L", (SIZE, SIZE), 0)
        draw_fn(ImageDraw.Draw(mask))
        colored = Image.composite(gradient, Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0)), mask)
        self.core = Image.alpha_composite(self.core, colored)
        if white_core:
            inner = Image.new("L", (SIZE, SIZE), 0)
            draw_fn(ImageDraw.Draw(inner), core_width, 150)
            white = Image.new("RGBA", (SIZE, SIZE), (*WHITE, 255))
            self.core = Image.alpha_composite(
                self.core, Image.composite(white, Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0)), inner)
            )

    def line(self, points, width, gradient, white_width: int = 3):
        def draw(d: ImageDraw.ImageDraw, w: int | None = None, fill: int = 255):
            d.line(points, fill=fill, width=w or width, joint="curve")
            r = (w or width) / 2
            for x, y in (points[0], points[-1]):
                d.ellipse([x - r, y - r, x + r, y + r], fill=fill)

        self._stamp(draw, gradient, white_core=white_width > 0, core_width=white_width)

    def rounded_outline(self, box, radius, width, gradient, white_width: int = 3):
        def draw(d: ImageDraw.ImageDraw, w: int | None = None, fill: int = 255):
            d.rounded_rectangle(box, radius=radius, outline=fill, width=w or width)

        self._stamp(draw, gradient, white_core=white_width > 0, core_width=white_width)

    def polygon(self, points, gradient, white_outline: int = 2):
        def draw(d: ImageDraw.ImageDraw, w: int | None = None, fill: int = 255):
            d.polygon(points, fill=fill)
            if w:
                d.line(points + [points[0]], fill=fill, width=w, joint="curve")

        self._stamp(draw, gradient, white_core=False)
        if white_outline:
            hi = Image.new("L", (SIZE, SIZE), 0)
            ImageDraw.Draw(hi).line(points + [points[0]], fill=110, width=white_outline, joint="curve")
            white = Image.new("RGBA", (SIZE, SIZE), (*WHITE, 255))
            self.core = Image.alpha_composite(
                self.core, Image.composite(white, Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0)), hi)
            )

    def glow(self, image: Image.Image) -> Image.Image:
        """环境柔光 + 大半径彩色光晕 + 小半径亮晕 + 清晰灯管。"""
        ambient = self.core.filter(ImageFilter.GaussianBlur(72))
        ambient.putalpha(ambient.getchannel("A").point(lambda a: int(a * 0.38)))
        big = self.core.filter(ImageFilter.GaussianBlur(34))
        big.putalpha(big.getchannel("A").point(lambda a: int(a * 0.85)))
        small = self.core.filter(ImageFilter.GaussianBlur(10))
        small.putalpha(small.getchannel("A").point(lambda a: int(a * 1.0)))
        out = image
        # 大光晕叠两次，让霓虹管的彩色外扩光足够明显
        for layer in (ambient, big, big, small, self.core):
            out = Image.alpha_composite(out, layer)
        return out


def draw_neon() -> Neon:
    n = Neon()

    # 天线：左右各一条青色主线 + 一条品红平行线，构成 V 字
    n.line([(395, 215), (505, 368)], 11, GRAD_CYAN, white_width=4)
    n.line([(425, 248), (512, 368)], 9, GRAD_PINK, white_width=3)
    n.line([(682, 215), (595, 368)], 11, GRAD_CYAN, white_width=4)
    n.line([(710, 248), (640, 368)], 9, GRAD_PINK, white_width=3)

    # 双脚：细长圆角 U 形霓虹管，青 / 品红双线平行错开
    n.line([(405, 812), (330, 872), (352, 884), (435, 818)], 10, GRAD_CYAN)
    n.line([(430, 818), (355, 878), (377, 890), (460, 824)], 9, GRAD_PINK)
    n.line([(650, 818), (715, 884), (737, 872), (672, 812)], 9, GRAD_PINK)
    n.line([(625, 812), (690, 878), (712, 866), (647, 806)], 10, GRAD_CYAN)

    # 电视双层外框：外青、内品红，形成双霓虹灯管
    n.rounded_outline([228, 362, 882, 822], 78, 12, GRAD_CYAN, white_width=4)
    n.rounded_outline([262, 398, 848, 792], 54, 10, GRAD_PINK, white_width=3)

    # 播放三角：紫色拖影 + 青色主体
    n.polygon([(458, 505), (458, 685), (622, 595)], GRAD_SHADOW, white_outline=0)
    n.polygon([(440, 485), (440, 665), (605, 575)], GRAD_CYAN, white_outline=2)

    # 品红音符 ♫：两个符头 + 两根符干 + 顶部横梁
    def note(d: ImageDraw.ImageDraw, w: int | None = None, fill: int = 255):
        d.ellipse([592, 632, 648, 680], fill=fill)
        d.ellipse([648, 532, 700, 574], fill=fill)
        d.line([(640, 652), (640, 486)], fill=fill, width=w or 10)
        d.line([(692, 550), (692, 486)], fill=fill, width=w or 10)
        d.line([(640, 486), (692, 510)], fill=fill, width=w or 10, joint="curve")
        d.line([(640, 652), (692, 630)], fill=fill, width=w or 8, joint="curve")

    # 音符保持纯品红实心（不加白芯，避免符头被冲淡成灰粉）
    n._stamp(note, GRAD_PINK, white_core=False)
    return n


def scale_neon(neon: Neon, factor: float = 1.22) -> Neon:
    """围绕画布中心放大霓虹主体，压缩四周留白；天线与双脚仍留在圆形遮罩内。"""
    side = int(round(SIZE * factor))
    scaled = neon.core.resize((side, side), Image.LANCZOS)
    left = (side - SIZE) // 2
    top = (side - SIZE) // 2
    out = Neon()
    out.core = scaled.crop((left, top, left + SIZE, top + SIZE))
    return out


def foreground_only(neon: Neon) -> Image.Image:
    """透明底霓虹图，供自适应图标前景缩放使用。"""
    return neon.glow(Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0)))


def adaptive_foreground(neon_fg: Image.Image, px: int) -> Image.Image:
    """108dp 画布，主体放大到约 70% 边长（圆形遮罩下天线与双脚不裁切）。"""
    canvas = Image.new("RGBA", (px, px), (0, 0, 0, 0))
    inner = int(px * 0.70)
    scaled = neon_fg.resize((inner, inner), Image.LANCZOS)
    offset = (px - inner) // 2
    canvas.alpha_composite(scaled, (offset, offset))
    return canvas


def main() -> None:
    bg = make_background()
    neon = scale_neon(draw_neon(), 1.22)
    master = neon.glow(bg.copy())
    master.save(ROOT / "tools/icon_preview.png")
    fg = foreground_only(neon)

    for folder, (_scale, icon_px, fg_px) in DENSITIES.items():
        out = RES / folder
        out.mkdir(parents=True, exist_ok=True)
        master.resize((icon_px, icon_px), Image.LANCZOS).save(out / "ic_launcher.png")

        round_mask = Image.new("L", (icon_px, icon_px), 0)
        ImageDraw.Draw(round_mask).ellipse([0, 0, icon_px - 1, icon_px - 1], fill=255)
        round_icon = master.resize((icon_px, icon_px), Image.LANCZOS)
        round_icon.putalpha(ImageChops.multiply(round_icon.getchannel("A"), round_mask))
        round_icon.save(out / "ic_launcher_round.png")

        adaptive_foreground(fg, fg_px).save(out / "ic_launcher_foreground.png")
        print(f"{folder}: icon={icon_px}px foreground={fg_px}px")

    print("preview: tools/icon_preview.png")


# ImageChops 用于圆形遮罩的 alpha 相乘
from PIL import ImageChops  # noqa: E402

if __name__ == "__main__":
    main()
