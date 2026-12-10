# 银河文解码动画帧生成工具

[English](README_EN.md) | 中文

给 CustomLoadingScreen 生成「银河文乱码 → 英文解码」动画帧的小工具。

默认模仿 Mojang 加载动画的效果：外星字形先乱码滚动，然后逐字溶解成目标文字。
输出是透明 PNG 序列，直接配合 `custom_frame_dir` 使用。

## 目录结构

```
tool/
├─ generate_frames.py     # 主生成器
├─ extract_glyphs.py      # 从参考图提取外星字形（可选）
├─ requirements.txt
├─ alien_glyphs/          # 默认外星字形（来自 Mojang 首帧）
│  ├─ alien_01.png
│  └─ ...
├─ README.md
└─ README_EN.md
```

## 环境

需要 Python 3.9+，安装依赖：

```powershell
python -m pip install -r requirements.txt
```

Windows 默认使用 `C:\Windows\Fonts\ARLRDBD.TTF`（Arial Rounded MT Bold）。
macOS / Linux 请用 `--font` 指定一个粗体 TTF/OTF。

## 快速开始

在 `tool` 目录执行：

```powershell
python generate_frames.py --text CANOE --output ..\run\config\customloadingscreen\canoe_frames
```

会生成：

```
canoe_frames/
├─ frame_0001.png
├─ ...
├─ frame_0079.png
└─ preview.png
```

`preview.png` 只是预览图，加载器只读取 `frame_0001.png` 这种帧文件。

## 接入 CustomLoadingScreen

把帧目录放到游戏实例的：

```
config/customloadingscreen/canoe_frames/
```

先把 `docs/examples/builtin/config/animated_mojang.json` 复制到
`config/customloadingscreen/animated_mojang.json`，然后在 `config/customloadingscreen.cfg` 中设置：

```properties
general {
    S:screen_config=config:animated_mojang
}

animated_mojang {
    S:custom_frame_dir=config:canoe_frames
    I:custom_frame_count=79
}
```

`custom_frame_count` 必须和实际帧数一致。`config:` 路径相对
`config/customloadingscreen/` 目录解析。

## 常用参数

| 参数 | 默认值 | 说明 |
|---|---|---|
| `--text` | `CANOE` | 最终解码出的文字 |
| `--output` | `frames` | 帧输出目录 |
| `--frames` | `79` | 帧数，需同步 `custom_frame_count` |
| `--width` / `--height` | `2400` / `514` | 画布尺寸，与内置帧一致 |
| `--font` | 自动 | TTF/OTF 字体路径 |
| `--font-size` | `0` | 0 表示按画布自动适配 |
| `--alien-dir` | `tool/alien_glyphs` | 外星字形目录 |
| `--tracking` | `0.06` | 字距，相对字号的比例 |
| `--decode-base-start` | `0.34` | 第一个字开始解码的时间（0~1） |
| `--decode-stagger` | `0.07` | 每个字解码的错峰 |
| `--decode-duration` | `0.20` | 单个字解码持续时间（0~1） |
| `--scramble-step` | `2.5` | 乱码阶段每隔多少帧换一次字形 |
| `--block` | `10` | 溶解噪声的方块尺寸 |
| `--dissolve-sharpness` | `6` | 溶解边缘锐度，越大越硬 |
| `--seed` | `20261209` | 随机种子 |
| `--background` | `#282828` | 预览图背景色 |
| `--no-preview` | 关闭 | 不生成预览图 |

示例：更慢、更柔和的解码：

```powershell
python generate_frames.py `
  --text CANOE `
  --output ..\run\config\customloadingscreen\canoe_frames `
  --decode-base-start 0.40 `
  --decode-stagger 0.08 `
  --decode-duration 0.28 `
  --dissolve-sharpness 3
```

## 自定义外星字形

`alien_glyphs/` 里任意数量的透明 PNG 都会被循环使用。
替换成你自己的符号即可得到不同主题的「乱码」。

也可以从一张参考图自动切出字形：

```powershell
python extract_glyphs.py `
  --source ..\src\main\resources\assets\customloadingscreen\textures\mojang\frames\frame_0001.png `
  --output alien_glyphs
```

注意：这会覆盖 `alien_glyphs/` 里已有的 `alien_*.png`，建议先备份。

## 说明

- 默认帧尺寸 `2400×514` 与内置 Mojang 帧一致，布局最稳。
- 帧数改小或改大时，记得同步 `custom_frame_count`。
- 默认 `frame_cache_size=16`，不会一次性占用 79 帧显存；设为 `0` 可全部预加载。
- 内置的 6 个外星字形来自 Mojang 加载动画，仅作为效果样例；
  如果你要公开发布自己的整合包，建议换成自己的素材。
