#!/usr/bin/env python3
"""从一张包含多个外星字形的参考图中提取独立 PNG。

用法示例：
    python extract_glyphs.py --source reference.png --output alien_glyphs
"""
from __future__ import annotations

import argparse
from pathlib import Path

import numpy as np
from PIL import Image


def main() -> None:
    parser = argparse.ArgumentParser(
        description="从参考图中按透明间隙提取独立的外星字形。",
        formatter_class=argparse.ArgumentDefaultsHelpFormatter,
    )
    parser.add_argument("--source", required=True, help="参考图路径（PNG，建议透明背景）")
    parser.add_argument("--output", required=True, help="字形输出目录")
    parser.add_argument("--gap", type=int, default=8, help="相邻字形之间允许的最大间隙（像素）")
    parser.add_argument("--min-width", type=int, default=30, help="忽略小于此宽度的碎片")
    parser.add_argument("--column-threshold", type=int, default=200, help="列透明度的占用阈值")
    parser.add_argument("--row-threshold", type=int, default=50, help="行透明度的占用阈值")
    parser.add_argument("--preview", default="", help="预览图路径；留空则输出到 <output>/preview.png")
    parser.add_argument("--no-preview", action="store_true", help="不生成预览图")
    args = parser.parse_args()

    source = Path(args.source).resolve()
    output = Path(args.output).resolve()
    if not source.is_file():
        raise SystemExit("参考图不存在：%s" % source)
    output.mkdir(parents=True, exist_ok=True)

    image = Image.open(source).convert("RGBA")
    alpha = np.array(image.getchannel("A"))
    height, width = alpha.shape

    occupied = alpha.sum(axis=0) > args.column_threshold
    runs: list[list[int]] = []
    start = None
    for x, value in enumerate(occupied):
        if value and start is None:
            start = x
        elif not value and start is not None:
            runs.append([start, x - 1])
            start = None
    if start is not None:
        runs.append([start, width - 1])

    merged: list[list[int]] = []
    for run in runs:
        if merged and run[0] - merged[-1][1] <= args.gap:
            merged[-1][1] = run[1]
        else:
            merged.append(run)

    glyphs: list[Image.Image] = []
    for left, right in merged:
        if right - left < args.min_width:
            continue
        band = alpha[:, left:right + 1]
        rows = np.where(band.sum(axis=1) > args.row_threshold)[0]
        if rows.size == 0:
            continue
        top, bottom = int(rows[0]), int(rows[-1])
        glyph = image.crop((left, top, right + 1, bottom + 1))
        path = output / ("alien_%02d.png" % (len(glyphs) + 1))
        glyph.save(path)
        glyphs.append(glyph)
        print("输出", path, glyph.size)

    if not glyphs:
        raise SystemExit("没有提取到任何字形，请调整 --column-threshold / --gap / --min-width。")

    if not args.no_preview:
        preview_path = (
            Path(args.preview).resolve()
            if args.preview
            else output / "preview.png"
        )
        thumb_height = 220
        thumbnails = []
        for glyph in glyphs:
            ratio = thumb_height / float(glyph.height)
            thumbnails.append(
                glyph.resize(
                    (max(1, int(glyph.width * ratio)), thumb_height),
                    Image.LANCZOS,
                )
            )
        pad = 20
        sheet_width = sum(item.width for item in thumbnails) + pad * (len(thumbnails) + 1)
        sheet = Image.new(
            "RGBA",
            (sheet_width, thumb_height + pad * 2),
            (40, 40, 40, 255),
        )
        x = pad
        for item in thumbnails:
            sheet.alpha_composite(item, (x, pad))
            x += item.width + pad
        sheet.convert("RGB").save(preview_path)
        print("预览：", preview_path)

    print("共提取", len(glyphs), "个字形。")


if __name__ == "__main__":
    main()
