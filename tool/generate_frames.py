#!/usr/bin/env python3
"""Mojang 风格文字动画帧生成器。

多种风格可切换：
- mojang：字母柔和浮现，成形后持续轻微摆动和扫光。
- decode：银河字形乱码闪烁 + 倒滚，再溶解重组成目标文字。
- flip：每个字母从倒转 180° 转正归位。
- spin：每个字母做反向 3D 翻滚后转正。
- slide：字母从左右两侧滑入归位。
成形后都会保留轻微漂移，不会定格。

依赖：Pillow、numpy（见 requirements.txt）。
"""
from __future__ import annotations

import argparse
import glob
import math
import random
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

SCRIPT_DIR = Path(__file__).resolve().parent

DEFAULT_FONTS = [
    r"C:\Windows\Fonts\ARLRDBD.TTF",
    r"C:\Windows\Fonts\ariblk.ttf",
    r"C:\Windows\Fonts\arialbd.ttf",
    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
    "/System/Library/Fonts/Supplemental/Arial Bold.ttf",
]


def parse_color(value: str) -> tuple[int, int, int, int]:
    text = value.lstrip("#")
    if len(text) == 6:
        text += "FF"
    if len(text) != 8:
        raise argparse.ArgumentTypeError("颜色格式应为 RRGGBB 或 RRGGBBAA")
    return tuple(int(text[index:index + 2], 16) for index in (0, 2, 4, 6))


def find_font(explicit: str) -> str:
    if explicit:
        path = Path(explicit)
        if not path.is_file():
            raise SystemExit("字体文件不存在：%s" % path)
        return str(path)
    for candidate in DEFAULT_FONTS:
        if Path(candidate).is_file():
            return candidate
    raise SystemExit("未找到默认字体，请使用 --font 指定一个 TTF/OTF 文件。")


def measure_text(font: ImageFont.FreeTypeFont, text: str) -> tuple[list[tuple[int, int, int, int]], list[int], list[int]]:
    scratch = ImageDraw.Draw(Image.new("L", (8, 8)))
    boxes = []
    widths = []
    heights = []
    for character in text:
        if character.strip() == "":
            boxes.append((0, 0, 0, 0))
            widths.append(0)
            heights.append(0)
            continue
        box = scratch.textbbox((0, 0), character, font=font)
        boxes.append(box)
        widths.append(max(1, box[2] - box[0]))
        heights.append(max(1, box[3] - box[1]))
    return boxes, widths, heights


def pick_font_size(
    font_path: str,
    text: str,
    tracking_ratio: float,
    max_width: float,
    max_height: float,
    explicit_size: int,
) -> tuple[int, list[tuple[int, int, int, int]], list[int], list[int], int, int, int]:
    if explicit_size > 0:
        font = ImageFont.truetype(font_path, explicit_size)
        boxes, widths, heights = measure_text(font, text)
        tracking = int(explicit_size * tracking_ratio)
        total = sum(widths) + tracking * (len(text) - 1)
        return explicit_size, boxes, widths, heights, tracking, total, max(heights)

    best = None
    for size in range(12, 1200, 2):
        font = ImageFont.truetype(font_path, size)
        boxes, widths, heights = measure_text(font, text)
        tracking = int(size * tracking_ratio)
        total = sum(widths) + tracking * (len(text) - 1)
        cap_height = max(heights)
        if total <= max_width and cap_height <= max_height:
            best = (size, boxes, widths, heights, tracking, total, cap_height)
        else:
            break
    if best is None:
        raise SystemExit("文字太长或画布太小，请减小 --tracking、增加画布尺寸，或缩短 --text。")
    return best


def render_latin(character: str, font_path: str, size: int) -> tuple[Image.Image, int, int]:
    if character.strip() == "":
        return Image.new("RGBA", (1, 1), (0, 0, 0, 0)), 1, 1

    scale = 2
    font = ImageFont.truetype(font_path, size * scale)
    scratch = ImageDraw.Draw(Image.new("L", (8, 8)))
    box = scratch.textbbox((0, 0), character, font=font)
    glyph_width = max(1, box[2] - box[0])
    glyph_height = max(1, box[3] - box[1])
    depth = max(8, int(size * scale * 0.022))
    stroke = max(2, int(size * scale * 0.006))
    padding = depth + stroke + 8
    sprite = Image.new(
        "RGBA",
        (glyph_width + padding * 2, glyph_height + padding * 2),
        (0, 0, 0, 0),
    )
    draw = ImageDraw.Draw(sprite)
    origin_x = padding - box[0]
    origin_y = padding - box[1]
    draw.text(
        (origin_x + depth, origin_y + depth),
        character,
        font=font,
        fill=(198, 198, 198, 255),
    )
    draw.text(
        (origin_x, origin_y),
        character,
        font=font,
        fill=(255, 255, 255, 255),
        stroke_width=stroke,
        stroke_fill=(214, 214, 214, 255),
    )
    sprite = sprite.resize(
        (max(1, sprite.width // scale), max(1, sprite.height // scale)),
        Image.LANCZOS,
    )
    return sprite, glyph_width // scale, glyph_height // scale


def load_alien_glyphs(alien_dir: Path) -> list[Image.Image]:
    paths = sorted(glob.glob(str(alien_dir / "*.png")))
    if not paths:
        raise SystemExit("外星字形目录中没有 PNG：%s" % alien_dir)
    return [Image.open(path).convert("RGBA") for path in paths]


def scale_alien(image: Image.Image, target_height: int, max_width: int) -> Image.Image:
    ratio = target_height / float(image.height)
    width = max(1, int(image.width * ratio))
    height = target_height
    if width > max_width:
        ratio = max_width / float(image.width)
        width = max_width
        height = max(1, int(image.height * ratio))
    return image.resize((width, height), Image.LANCZOS)


def make_block_noise(width: int, height: int, block: int, seed: int) -> np.ndarray:
    blocks_x = (width + block - 1) // block
    blocks_y = (height + block - 1) // block
    rng = np.random.default_rng(seed)
    noise = rng.random((blocks_y, blocks_x)).astype(np.float32)
    noise = np.repeat(np.repeat(noise, block, axis=0), block, axis=1)
    return noise[:height, :width]


def compose_centered(base: Image.Image, sprite: Image.Image) -> None:
    base.alpha_composite(
        sprite,
        ((base.width - sprite.width) // 2, (base.height - sprite.height) // 2),
    )


def extrude(layer: Image.Image, dx: float, dy: float, steps: int, shade: float) -> Image.Image:
    pad_x = int(abs(dx)) + 2
    pad_y = int(abs(dy)) + 2
    base = Image.new("RGBA", (layer.width + pad_x * 2, layer.height + pad_y * 2), (0, 0, 0, 0))

    side = layer.copy()
    side_array = np.array(side)
    side_array[..., :3] = np.clip(side_array[..., :3].astype(np.float32) * shade, 0, 255).astype(np.uint8)
    side = Image.fromarray(side_array)

    for step in range(steps, 0, -1):
        offset_x = pad_x + int(round(dx * step / steps))
        offset_y = pad_y + int(round(dy * step / steps))
        base.alpha_composite(side, (offset_x, offset_y))
    base.alpha_composite(layer, (pad_x, pad_y))
    return base


def dissolve(
    alien: Image.Image,
    latin: Image.Image,
    noise: np.ndarray,
    blend: float,
    sharpness: float,
    slot_size: tuple[int, int],
) -> Image.Image:
    width, height = slot_size
    alien_layer = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    latin_layer = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    compose_centered(alien_layer, alien)
    compose_centered(latin_layer, latin)

    alien_array = np.array(alien_layer)
    latin_array = np.array(latin_layer)
    threshold = np.clip((blend - noise) * sharpness, 0.0, 1.0)
    if blend >= 0.999:
        # A fully finished frame must contain the letter only, without faint alien leftovers.
        threshold = np.ones_like(threshold)
    alien_array[..., 3] = (alien_array[..., 3] * (1.0 - threshold)).astype(np.uint8)
    latin_array[..., 3] = (latin_array[..., 3] * threshold).astype(np.uint8)

    result = Image.fromarray(alien_array)
    result.alpha_composite(Image.fromarray(latin_array))
    return result


def smoothstep(value: float) -> float:
    return value * value * (3.0 - 2.0 * value)


def main() -> None:
    parser = argparse.ArgumentParser(
        description="生成银河文乱码 → 英文解码动画帧（CustomLoadingScreen custom_frame_dir 格式）。",
        formatter_class=argparse.ArgumentDefaultsHelpFormatter,
    )
    parser.add_argument("--text", default="CANOE", help="最终要显示的文字")
    parser.add_argument(
        "--style",
        choices=(
            "mojang",
            "decode",
            "flip",
            "spin",
            "slide",
            "galaxy_flip",
            "galaxy_spin",
            "galaxy_turn",
            "galaxy_combo",
            "galaxy_glitch",
            "galaxy_fragments",
            "galaxy_scan",
            "galaxy_roll",
            "galaxy_roll_fade",
        ),
        default="mojang",
        help=(
            "mojang：字母浮现；decode：银河字乱码+倒滚；flip/spin/slide：纯字母翻转/翻滚/滑入；"
            "galaxy_flip/galaxy_spin/galaxy_turn：固定银河字形做平面反转/反向翻滚/垂直翻转后重组；"
            "galaxy_combo：平面反转→反向翻滚→垂直翻转→重组；"
            "galaxy_glitch/galaxy_fragments/galaxy_scan：故障撕裂/碎片聚合/光栅扫描后重组；"
            "galaxy_roll：完整翻滚后噪点溶解重组；galaxy_roll_fade：完整翻滚后直接淡入字母（无噪点）"
        ),
    )
    parser.add_argument("--output", default="frames", help="帧输出目录")
    parser.add_argument("--frames", type=int, default=79, help="帧数")
    parser.add_argument("--width", type=int, default=2400, help="画布宽度")
    parser.add_argument("--height", type=int, default=514, help="画布高度")
    parser.add_argument("--font", default="", help="TTF/OTF 字体路径；留空则自动查找")
    parser.add_argument("--font-size", type=int, default=0, help="字号；0 表示按画布自动适配")
    parser.add_argument("--alien-dir", default=str(SCRIPT_DIR / "alien_glyphs"), help="外星字形 PNG 目录")
    parser.add_argument("--tracking", type=float, default=0.06, help="字距（相对字号的比例）")
    parser.add_argument("--max-width-ratio", type=float, default=0.82, help="文字最大宽度占画布比例")
    parser.add_argument("--max-height-ratio", type=float, default=0.70, help="文字最大高度占画布比例")
    parser.add_argument("--decode-base-start", type=float, default=0.34, help="第一个字的解码开始时间（0~1）")
    parser.add_argument("--decode-stagger", type=float, default=0.07, help="每个字解码开始时间的错峰")
    parser.add_argument("--decode-duration", type=float, default=0.20, help="单个字解码持续时间（0~1）")
    parser.add_argument("--block", type=int, default=10, help="溶解噪声的方块尺寸")
    parser.add_argument("--dissolve-sharpness", type=float, default=6.0, help="溶解边缘锐度")
    parser.add_argument("--seed", type=int, default=20261209, help="随机种子")
    parser.add_argument("--preview", default="", help="预览图输出路径；留空则输出到 <output>/preview.png")
    parser.add_argument("--no-preview", action="store_true", help="不生成预览图")
    parser.add_argument("--background", type=parse_color, default=parse_color("#282828"), help="预览图背景色")
    args = parser.parse_args()

    if args.frames < 2:
        raise SystemExit("--frames 至少为 2")
    if args.width < 16 or args.height < 16:
        raise SystemExit("画布尺寸过小")
    if not args.text:
        raise SystemExit("--text 不能为空")
    if "\n" in args.text or "\r" in args.text:
        raise SystemExit("--text 暂不支持换行")

    font_path = find_font(args.font)
    output_dir = Path(args.output).resolve()
    alien_dir = Path(args.alien_dir).resolve()

    (
        font_size,
        boxes,
        glyph_widths,
        glyph_heights,
        tracking,
        total_width,
        cap_height,
    ) = pick_font_size(
        font_path,
        args.text,
        args.tracking,
        args.width * args.max_width_ratio,
        args.height * args.max_height_ratio,
        args.font_size,
    )

    print("字体：", font_path)
    print("字号：", font_size, "总宽：", total_width, "字高：", cap_height, "字距：", tracking)

    baseline = args.height / 2.0 + cap_height / 2.0 - 2
    cursor = (args.width - total_width) / 2.0
    centers: list[tuple[float, float]] = []
    for index in range(len(args.text)):
        centers.append(
            (
                cursor + glyph_widths[index] / 2.0,
                baseline - glyph_heights[index] / 2.0,
            )
        )
        cursor += glyph_widths[index] + tracking

    latin_sprites = [
        render_latin(character, font_path, font_size)[0] for character in args.text
    ]

    alien_orders: list[list[int]] = []
    alien_sets: list[list[Image.Image]] = []
    slot_sizes: list[tuple[int, int]] = []
    noise_masks: list[np.ndarray] = []

    if args.style == "decode" or args.style.startswith("galaxy_"):
        alien_images = load_alien_glyphs(alien_dir)
        for index in range(len(args.text)):
            order = list(range(len(alien_images)))
            random.Random(args.seed + index).shuffle(order)
            alien_orders.append(order)

        for index in range(len(args.text)):
            max_width = max(1, int(glyph_widths[index] * 1.2))
            scaled = [
                scale_alien(image, cap_height, max_width) for image in alien_images
            ]
            alien_sets.append(scaled)
            slot_width = max([sprite.width for sprite in scaled] + [latin_sprites[index].width]) + 12
            slot_height = max([sprite.height for sprite in scaled] + [latin_sprites[index].height]) + 12
            slot_sizes.append((slot_width, slot_height))
            noise_masks.append(
                make_block_noise(slot_width, slot_height, args.block, args.seed + index * 131)
            )

    alien_slots: list[Image.Image] = []
    fragment_tiles: list[list[tuple]] = []
    if args.style in ("galaxy_glitch", "galaxy_fragments", "galaxy_scan") and alien_sets:
        for index in range(len(args.text)):
            width, height = slot_sizes[index]
            slot_image = Image.new("RGBA", (width, height), (0, 0, 0, 0))
            compose_centered(slot_image, alien_sets[index][alien_orders[index][0]])
            alien_slots.append(slot_image)
        if args.style == "galaxy_fragments":
            tile_size = 64
            rng = random.Random(args.seed + 991)
            for index in range(len(args.text)):
                width, height = slot_sizes[index]
                base = alien_slots[index]
                tiles = []
                for top in range(0, height, tile_size):
                    for left in range(0, width, tile_size):
                        piece = base.crop(
                            (left, top, min(width, left + tile_size), min(height, top + tile_size))
                        )
                        if piece.getbbox() is None:
                            continue
                        tiles.append(
                            (
                                piece,
                                left,
                                top,
                                rng.uniform(-width * 0.9, width * 0.9),
                                rng.uniform(-height * 0.9, height * 0.9),
                                rng.uniform(-90.0, 90.0),
                            )
                        )
                fragment_tiles.append(tiles)

    def blend_at(slot: int, time: float) -> float:
        start = min(0.94, args.decode_base_start + slot * args.decode_stagger)
        end = min(1.0, start + args.decode_duration)
        if time <= start:
            return 0.0
        if time >= end:
            return 1.0
        return smoothstep((time - start) / (end - start))

    def render_mojang_frame(frame_number: int) -> Image.Image:
        """Letters rise into place with a soft focus-in, then keep gently drifting and shimmering."""
        time = frame_number / float(args.frames - 1)
        reveal = smoothstep(min(1.0, time / 0.30))
        blur = (1.0 - reveal) * 2.2
        canvas = Image.new("RGBA", (args.width, args.height), (0, 0, 0, 0))

        for slot, sprite in enumerate(latin_sprites):
            center_x, center_y = centers[slot]
            phase = slot * 0.85
            angle = 1.8 * math.sin(time * math.tau * 2.0 + phase)
            bob = 3.0 * math.sin(time * math.tau * 1.5 + phase * 1.3)
            sway = 1.5 * math.sin(time * math.tau * 1.1 + phase * 0.7)
            rise = (1.0 - reveal) * 16.0
            scale = 1.0 + 0.012 * math.sin(time * math.tau * 1.3 + phase)

            layer = sprite
            if abs(scale - 1.0) > 1e-4:
                layer = layer.resize(
                    (max(1, int(layer.width * scale)), max(1, int(layer.height * scale))),
                    Image.LANCZOS,
                )
            if abs(angle) > 0.05:
                layer = layer.rotate(angle, resample=Image.BICUBIC, expand=True)
            if blur > 0.05:
                layer = layer.filter(ImageFilter.GaussianBlur(blur))

            if reveal < 0.999:
                array = np.array(layer)
                array[..., 3] = (array[..., 3].astype(np.float32) * reveal).astype(np.uint8)
                layer = Image.fromarray(array)

            canvas.alpha_composite(
                layer,
                (
                    int(center_x - layer.width / 2.0 + sway),
                    int(center_y - layer.height / 2.0 + bob + rise),
                ),
            )

        # A soft highlight band sweeps across the word, like the light moving over the Mojang logo.
        sweep = (time * 1.6) % 1.0
        center = (-0.25 + 1.5 * sweep) * args.width
        xs = np.arange(args.width, dtype=np.float32)
        band = np.exp(-((xs - center) / (args.width * 0.09)) ** 2) * 0.22
        array = np.array(canvas).astype(np.float32)
        array[..., :3] = np.clip(array[..., :3] * (1.0 + band[None, :, None]), 0.0, 255.0)
        return Image.fromarray(array.astype(np.uint8))

    def render_letter_motion_frame(frame_number: int, mode: str) -> Image.Image:
        """Letter-only variants: no alien glyphs, each letter settles from a flip, spin or slide."""
        time = frame_number / float(args.frames - 1)
        canvas = Image.new("RGBA", (args.width, args.height), (0, 0, 0, 0))

        for slot, sprite in enumerate(latin_sprites):
            center_x, center_y = centers[slot]
            progress = smoothstep(min(1.0, max(0.0, (time - slot * 0.05) / 0.45)))
            layer = sprite
            angle = 0.0
            sway = 0.0
            reveal = progress

            if mode == "flip":
                angle = 180.0 * (1.0 - progress)
            elif mode == "spin":
                yaw = -180.0 * (1.0 - progress)
                scale_x = max(0.08, abs(math.cos(math.radians(yaw))))
                layer = layer.resize(
                    (max(1, int(layer.width * scale_x)), layer.height), Image.LANCZOS
                )
                layer = extrude(layer, 24.0 * math.sin(math.radians(yaw)), 0.0, 10, 0.7)
            elif mode == "slide":
                direction = -1.0 if slot % 2 == 0 else 1.0
                sway = direction * (1.0 - progress) * args.width * 0.10
                angle = direction * 10.0 * (1.0 - progress)

            # Gentle idle drift so the finished word never freezes.
            sway += 1.2 * math.sin(time * math.tau * 1.2 + slot * 0.7)
            bob = 2.0 * math.sin(time * math.tau * 1.4 + slot * 1.3)

            if abs(angle) > 0.05:
                layer = layer.rotate(angle, resample=Image.BICUBIC, expand=True)

            if reveal < 0.999:
                array = np.array(layer)
                array[..., 3] = (array[..., 3].astype(np.float32) * reveal).astype(np.uint8)
                layer = Image.fromarray(array)

            canvas.paste(
                layer,
                (
                    int(center_x - layer.width / 2.0 + sway),
                    int(center_y - layer.height / 2.0 + bob),
                ),
                layer,
            )

        return canvas

    def render_roll_fade_frame(frame_number: int) -> Image.Image:
        """Fixed glyph rolls once, then the letter fades in directly without the particle-like dissolve."""
        time = frame_number / float(args.frames - 1)
        canvas = Image.new("RGBA", (args.width, args.height), (0, 0, 0, 0))

        for slot in range(len(args.text)):
            center_x, center_y = centers[slot]
            latin = latin_sprites[slot]
            width, height = slot_sizes[slot]
            settle_end = min(0.94, 0.55 + slot * 0.03)
            progress = smoothstep(min(1.0, time / max(1e-6, settle_end)))
            rest = 1.0 - progress

            layer = alien_sets[slot][alien_orders[slot][0]]
            yaw = -360.0 * rest
            pitch = 14.0 * rest * math.sin(time * math.tau * 2.0 + slot)
            scale_x = max(0.06, abs(math.cos(math.radians(yaw))))
            scale_y = max(0.30, abs(math.cos(math.radians(pitch))))
            layer = layer.resize(
                (max(1, int(layer.width * scale_x)), max(1, int(layer.height * scale_y))),
                Image.LANCZOS,
            )
            layer = extrude(
                layer,
                30.0 * math.sin(math.radians(yaw)),
                12.0 * math.sin(math.radians(pitch)),
                10,
                0.72,
            )
            if rest > 0.05:
                layer = layer.filter(ImageFilter.GaussianBlur(rest * 0.6))

            blend = 0.0
            if time >= settle_end:
                blend = smoothstep(min(1.0, (time - settle_end) / 0.25))
            if blend > 0.0:
                slot_image = Image.new("RGBA", (width, height), (0, 0, 0, 0))
                compose_centered(slot_image, layer)
                alien_array = np.array(slot_image)
                alien_array[..., 3] = (
                    alien_array[..., 3].astype(np.float32) * (1.0 - blend)
                ).astype(np.uint8)

                latin_image = Image.new("RGBA", (width, height), (0, 0, 0, 0))
                compose_centered(latin_image, latin)
                latin_array = np.array(latin_image)
                latin_array[..., 3] = (
                    latin_array[..., 3].astype(np.float32) * blend
                ).astype(np.uint8)

                merged = Image.fromarray(alien_array)
                merged.alpha_composite(Image.fromarray(latin_array))
                layer = merged

            sway = 0.0
            bob = 0.0
            if blend >= 0.999:
                sway = 1.0 * math.sin(time * math.tau * 1.2 + slot * 0.7)
                bob = 2.0 * math.sin(time * math.tau * 1.4 + slot * 1.3)

            canvas.alpha_composite(
                layer,
                (
                    int(center_x - layer.width / 2.0 + sway),
                    int(center_y - layer.height / 2.0 + bob),
                ),
            )

        return canvas

    def render_galaxy_effect_frame(frame_number: int, effect: str) -> Image.Image:
        """Fixed glyphs with a glitch-tear, fragment-assembly or raster-scan intro, then dissolved into the word."""
        time = frame_number / float(args.frames - 1)
        canvas = Image.new("RGBA", (args.width, args.height), (0, 0, 0, 0))

        for slot in range(len(args.text)):
            center_x, center_y = centers[slot]
            latin = latin_sprites[slot]
            width, height = slot_sizes[slot]
            settle_end = min(0.94, 0.55 + slot * 0.03)
            progress = smoothstep(min(1.0, time / max(1e-6, settle_end)))
            rest = 1.0 - progress

            if effect == "fragments":
                layer = Image.new("RGBA", (width, height), (0, 0, 0, 0))
                for piece, left, top, dx, dy, spin in fragment_tiles[slot]:
                    piece_image = piece
                    angle = spin * rest
                    if abs(angle) > 0.5:
                        piece_image = piece.rotate(angle, resample=Image.BICUBIC, expand=True)
                    layer.paste(
                        piece_image,
                        (
                            int(left + dx * rest - (piece_image.width - piece.width) / 2),
                            int(top + dy * rest - (piece_image.height - piece.height) / 2),
                        ),
                        piece_image,
                    )
            elif effect == "glitch":
                array = np.array(alien_slots[slot])
                rng = np.random.default_rng(int(args.seed * 97 + frame_number * 131 + slot * 7))
                band_height = max(1, height // 22)
                for band in range(0, height, band_height):
                    end_row = min(height, band + band_height)
                    shift = int(rng.normal(0.0, 80.0 * (0.15 + 0.85 * rest)))
                    if shift:
                        array[band:end_row] = np.roll(array[band:end_row], shift, axis=1)
                if rest > 0.1:
                    flicker = 0.78 + 0.22 * math.sin(frame_number * 1.9 + slot * 1.3)
                    array[..., :3] = np.clip(
                        array[..., :3].astype(np.float32) * flicker, 0.0, 255.0
                    ).astype(np.uint8)
                layer = Image.fromarray(array)
            else:  # scan
                array = np.array(alien_slots[slot])
                rows = np.arange(height, dtype=np.float32)[:, None]
                line = (-0.1 + 1.2 * progress) * height
                mask = np.clip((line - rows) / (height * 0.06), 0.0, 1.0)
                array[..., 3] = (array[..., 3].astype(np.float32) * mask).astype(np.uint8)
                glow = (
                    np.exp(-(((rows - line) / (height * 0.02)) ** 2)) * 150.0 * mask
                )[..., None]
                array[..., :3] = np.clip(
                    array[..., :3].astype(np.float32) + glow, 0.0, 255.0
                ).astype(np.uint8)
                layer = Image.fromarray(array)

            blend = 0.0
            if time >= settle_end:
                blend = smoothstep(min(1.0, (time - settle_end) / 0.28))
                if blend > 0.0:
                    layer = dissolve(
                        alien_sets[slot][alien_orders[slot][0]],
                        latin,
                        noise_masks[slot],
                        blend,
                        args.dissolve_sharpness,
                        slot_sizes[slot],
                    )

            sway = 0.0
            bob = 0.0
            if blend >= 0.999:
                sway = 1.0 * math.sin(time * math.tau * 1.2 + slot * 0.7)
                bob = 2.0 * math.sin(time * math.tau * 1.4 + slot * 1.3)

            canvas.alpha_composite(
                layer,
                (
                    int(center_x - layer.width / 2.0 + sway),
                    int(center_y - layer.height / 2.0 + bob),
                ),
            )

        return canvas

    def render_combo_frame(frame_number: int) -> Image.Image:
        """In-plane flip, then reverse 3D tumble, then vertical flip, then dissolve into the word."""
        time = frame_number / float(args.frames - 1)
        canvas = Image.new("RGBA", (args.width, args.height), (0, 0, 0, 0))

        for slot in range(len(args.text)):
            center_x, center_y = centers[slot]
            alien = alien_sets[slot][alien_orders[slot][0]]
            latin = latin_sprites[slot]
            layer = alien
            wobble = 0.0

            if time < 0.30:
                # Phase 1: in-plane 180 degree flip.
                progress = smoothstep(min(1.0, time / 0.30))
                angle = 180.0 * (1.0 - progress)
                if abs(angle) > 0.05:
                    layer = layer.rotate(angle, resample=Image.BICUBIC, expand=True)
                wobble = 1.0 - progress
            elif time < 0.58:
                # Phase 2: reverse tumble around the vertical axis.
                progress = smoothstep((time - 0.30) / 0.28)
                yaw = -180.0 * (1.0 - progress)
                scale_x = max(0.08, abs(math.cos(math.radians(yaw))))
                layer = layer.resize(
                    (max(1, int(layer.width * scale_x)), layer.height), Image.LANCZOS
                )
                layer = extrude(layer, 26.0 * math.sin(math.radians(yaw)), 0.0, 10, 0.72)
                wobble = 1.0 - progress
            elif time < 0.80:
                # Phase 3: vertical flip.
                progress = smoothstep((time - 0.58) / 0.22)
                pitch = 180.0 * (1.0 - progress)
                scale_y = max(0.08, abs(math.cos(math.radians(pitch))))
                layer = layer.resize(
                    (layer.width, max(1, int(layer.height * scale_y))), Image.LANCZOS
                )
                layer = extrude(layer, 0.0, 26.0 * math.sin(math.radians(pitch)), 10, 0.72)
                wobble = 1.0 - progress

            if wobble > 0.05:
                layer = layer.filter(ImageFilter.GaussianBlur(wobble * 0.6))

            # Phase 4: dissolve into the letter, staggered per slot.
            blend = 0.0
            if time >= 0.80:
                blend = smoothstep(min(1.0, (time - (0.80 + slot * 0.022)) / 0.18))
                if blend > 0.0:
                    layer = dissolve(
                        alien,
                        latin,
                        noise_masks[slot],
                        blend,
                        args.dissolve_sharpness,
                        slot_sizes[slot],
                    )

            sway = 0.0
            bob = 0.0
            if blend >= 0.999:
                sway = 1.0 * math.sin(time * math.tau * 1.2 + slot * 0.7)
                bob = 2.0 * math.sin(time * math.tau * 1.4 + slot * 1.3)

            canvas.alpha_composite(
                layer,
                (
                    int(center_x - layer.width / 2.0 + sway),
                    int(center_y - layer.height / 2.0 + bob),
                ),
            )

        return canvas

    def render_decode_frame(frame_number: int, mode: str = "scramble") -> Image.Image:
        time = frame_number / float(args.frames - 1)
        canvas = Image.new("RGBA", (args.width, args.height), (0, 0, 0, 0))

        for slot in range(len(args.text)):
            center_x, center_y = centers[slot]
            blend = blend_at(slot, time)
            order = alien_orders[slot]
            glyph_count = len(order)
            if mode == "scramble":
                # Cycle through the alien glyphs (garbled flicker) until this slot starts dissolving.
                scramble_time = min(time, min(0.94, args.decode_base_start + slot * args.decode_stagger))
                pick = int(scramble_time * 24.0 + slot * 3) % max(1, glyph_count)
            else:
                # Fixed glyph per slot: no garbling, only the requested flip motion.
                pick = 0
            alien_layer = alien_sets[slot][order[pick]]
            latin = latin_sprites[slot]

            if blend <= 0.0:
                layer = alien_layer
            elif blend >= 1.0:
                layer = latin
            else:
                layer = dissolve(
                    alien_layer,
                    latin,
                    noise_masks[slot],
                    blend,
                    args.dissolve_sharpness,
                    slot_sizes[slot],
                )

            bob = 0.0
            sway = 0.0
            if blend < 0.95:
                wobble = 1.0 - blend
                if mode == "scramble":
                    # One full backwards tumble over the clip, plus a wobble that fades as the letters form.
                    yaw = -360.0 * time + wobble * 26.0 * math.sin(time * math.tau * 3.0 + slot * 1.7)
                    pitch = wobble * (16.0 + 10.0 * math.sin(time * math.tau * 2.2 + slot * 2.3))
                    scale_x = max(0.14, abs(math.cos(math.radians(yaw))))
                    scale_y = max(0.38, abs(math.cos(math.radians(pitch))))
                    layer = layer.resize(
                        (
                            max(1, int(layer.width * scale_x)),
                            max(1, int(layer.height * scale_y)),
                        ),
                        Image.LANCZOS,
                    )
                    layer = extrude(
                        layer,
                        30.0 * math.sin(math.radians(yaw)),
                        16.0 * math.sin(math.radians(pitch)),
                        10,
                        0.72,
                    )
                    layer = layer.filter(ImageFilter.GaussianBlur(wobble * 0.8))
                    angle = wobble * 4.0 * math.sin(frame_number * 0.23 + slot * 1.1)
                    if abs(angle) > 0.05:
                        layer = layer.rotate(angle, resample=Image.BICUBIC, expand=True)
                    bob = 4.0 * math.sin(frame_number * 0.45 + slot) * wobble
                else:
                    # Fixed glyph that flips/rolls upright once, then dissolves into the letter.
                    decode_start = min(0.94, args.decode_base_start + slot * args.decode_stagger)
                    progress = smoothstep(min(1.0, time / max(1e-6, decode_start)))
                    rest = 1.0 - progress
                    if mode == "flip":
                        angle = 180.0 * rest
                        if abs(angle) > 0.05:
                            layer = layer.rotate(angle, resample=Image.BICUBIC, expand=True)
                    elif mode == "spin":
                        yaw = -180.0 * rest
                        scale_x = max(0.08, abs(math.cos(math.radians(yaw))))
                        layer = layer.resize(
                            (max(1, int(layer.width * scale_x)), layer.height), Image.LANCZOS
                        )
                        layer = extrude(layer, 26.0 * math.sin(math.radians(yaw)), 0.0, 10, 0.72)
                    elif mode == "turn":
                        pitch = 180.0 * rest
                        scale_y = max(0.08, abs(math.cos(math.radians(pitch))))
                        layer = layer.resize(
                            (layer.width, max(1, int(layer.height * scale_y))), Image.LANCZOS
                        )
                        layer = extrude(layer, 0.0, 26.0 * math.sin(math.radians(pitch)), 10, 0.72)
                    elif mode == "roll":
                        # A full backwards roll of the fixed glyph before it dissolves into the letter.
                        yaw = -360.0 * rest
                        pitch = 14.0 * rest * math.sin(time * math.tau * 2.0 + slot)
                        scale_x = max(0.06, abs(math.cos(math.radians(yaw))))
                        scale_y = max(0.30, abs(math.cos(math.radians(pitch))))
                        layer = layer.resize(
                            (
                                max(1, int(layer.width * scale_x)),
                                max(1, int(layer.height * scale_y)),
                            ),
                            Image.LANCZOS,
                        )
                        layer = extrude(
                            layer,
                            30.0 * math.sin(math.radians(yaw)),
                            12.0 * math.sin(math.radians(pitch)),
                            10,
                            0.72,
                        )
                    if rest > 0.05:
                        layer = layer.filter(ImageFilter.GaussianBlur(rest * 0.6))
            else:
                # After the word has formed, keep a gentle drift so the last frames never freeze.
                sway = 1.5 * math.sin(time * math.tau * 1.1 + slot * 0.7)
                angle = 1.1 * math.sin(time * math.tau * 1.6 + slot * 0.9)
                if abs(angle) > 0.05:
                    layer = layer.rotate(angle, resample=Image.BICUBIC, expand=True)
                bob = 2.0 * math.sin(time * math.tau * 1.4 + slot * 1.3)

            canvas.alpha_composite(
                layer,
                (
                    int(center_x - layer.width / 2.0 + sway),
                    int(center_y - layer.height / 2.0 + bob),
                ),
            )

        return canvas

    if args.style == "mojang":
        render_frame = render_mojang_frame
    elif args.style == "decode":
        render_frame = render_decode_frame
    elif args.style == "galaxy_roll_fade":
        render_frame = render_roll_fade_frame
    elif args.style in ("galaxy_glitch", "galaxy_fragments", "galaxy_scan"):
        effect_mode = args.style.split("_", 1)[1]
        render_frame = lambda number, mode=effect_mode: render_galaxy_effect_frame(number, mode)
    elif args.style == "galaxy_combo":
        render_frame = render_combo_frame
    elif args.style.startswith("galaxy_"):
        galaxy_mode = args.style.split("_", 1)[1]
        render_frame = lambda number, mode=galaxy_mode: render_decode_frame(number, mode)
    else:
        motion_mode = args.style
        render_frame = lambda number, mode=motion_mode: render_letter_motion_frame(number, mode)

    output_dir.mkdir(parents=True, exist_ok=True)
    for old_frame in glob.glob(str(output_dir / "frame_*.png")):
        Path(old_frame).unlink()

    print("正在生成", args.frames, "帧到", output_dir)
    for frame_number in range(args.frames):
        render_frame(frame_number).save(
            output_dir / ("frame_%04d.png" % (frame_number + 1))
        )
        if (frame_number + 1) % 10 == 0 or frame_number == args.frames - 1:
            print("已生成", frame_number + 1)

    if not args.no_preview:
        preview_path = (
            Path(args.preview).resolve()
            if args.preview
            else output_dir / "preview.png"
        )
        preview_count = min(9, args.frames)
        if preview_count == 9:
            indices = [
                round(1 + index * (args.frames - 1) / 8.0)
                for index in range(9)
            ]
        else:
            indices = list(range(1, args.frames + 1))
        thumb_width = max(64, args.width // 5)
        thumb_height = max(16, args.height // 5)
        columns = 3
        rows = (len(indices) + columns - 1) // columns
        sheet = Image.new(
            "RGBA",
            (thumb_width * columns, thumb_height * rows),
            args.background,
        )
        for position, number in enumerate(indices):
            path = output_dir / ("frame_%04d.png" % number)
            if not path.exists():
                continue
            image = Image.open(path).convert("RGBA")
            image.thumbnail((thumb_width, thumb_height), Image.LANCZOS)
            x = (position % columns) * thumb_width + (thumb_width - image.width) // 2
            y = (position // columns) * thumb_height + (thumb_height - image.height) // 2
            sheet.alpha_composite(image, (x, y))
        sheet.convert("RGB").save(preview_path)
        print("预览：", preview_path)

    print("完成。")


if __name__ == "__main__":
    main()
