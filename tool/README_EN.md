# Galactic Decode Animation Frame Generator

A small toolkit for generating "Galactic alphabet gibberish → English decode"
animation frames for CustomLoadingScreen.

The default style imitates the Mojang loading animation: alien glyphs scramble,
then dissolve into the target text one character at a time. Output is a sequence
of transparent PNG frames that works directly with `custom_frame_dir`.

English | [中文](README.md)

## Layout

```
tool/
├─ generate_frames.py     # main generator
├─ extract_glyphs.py      # optional: extract alien glyphs from a reference image
├─ requirements.txt
├─ alien_glyphs/          # default alien glyphs (taken from the first Mojang frame)
│  ├─ alien_01.png
│  └─ ...
├─ README.md
└─ README_EN.md
```

## Requirements

Python 3.9+ and the dependencies:

```powershell
python -m pip install -r requirements.txt
```

On Windows the default font is `C:\Windows\Fonts\ARLRDBD.TTF`
(Arial Rounded MT Bold). On macOS/Linux, pass a bold TTF/OTF with `--font`.

## Quick start

Run from the `tool` directory:

```powershell
python generate_frames.py --text CANOE --output ..\run\config\customloadingscreen\canoe_frames
```

This produces:

```
canoe_frames/
├─ frame_0001.png
├─ ...
├─ frame_0079.png
└─ preview.png
```

`preview.png` is only a preview; the loader reads only the `frame_XXXX.png` files.

## Using the frames in CustomLoadingScreen

Put the frame folder under the game instance:

```
config/customloadingscreen/canoe_frames/
```

First copy `docs/examples/builtin/config/animated_mojang.json` to
`config/customloadingscreen/animated_mojang.json`, then set the following in
`config/customloadingscreen.cfg`:

```properties
general {
    S:screen_config=config:animated_mojang
}

animated_mojang {
    S:custom_frame_dir=config:canoe_frames
    I:custom_frame_count=79
}
```

`custom_frame_count` must match the actual number of frames. A `config:` path is
resolved relative to `config/customloadingscreen/`.

## Common options

| Option | Default | Description |
|---|---|---|
| `--text` | `CANOE` | Text to decode into |
| `--output` | `frames` | Frame output directory |
| `--frames` | `79` | Frame count; keep `custom_frame_count` in sync |
| `--width` / `--height` | `2400` / `514` | Canvas size, matching the built-in frames |
| `--font` | auto | Path to a TTF/OTF font |
| `--font-size` | `0` | 0 means auto-fit to the canvas |
| `--alien-dir` | `tool/alien_glyphs` | Directory containing alien glyph PNGs |
| `--tracking` | `0.06` | Letter spacing as a ratio of font size |
| `--decode-base-start` | `0.34` | Decode start time of the first character (0–1) |
| `--decode-stagger` | `0.07` | Decode start offset between characters |
| `--decode-duration` | `0.20` | Decode duration of a single character (0–1) |
| `--scramble-step` | `2.5` | Frames per alien glyph switch during the scramble phase |
| `--block` | `10` | Block size of the dissolve noise |
| `--dissolve-sharpness` | `6` | Dissolve edge sharpness; higher is harder |
| `--seed` | `20261209` | Random seed |
| `--background` | `#282828` | Preview background color |
| `--no-preview` | off | Skip preview generation |

Example: slower and softer decode:

```powershell
python generate_frames.py `
  --text CANOE `
  --output ..\run\config\customloadingscreen\canoe_frames `
  --decode-base-start 0.40 `
  --decode-stagger 0.08 `
  --decode-duration 0.28 `
  --dissolve-sharpness 3
```

## Custom alien glyphs

Any number of transparent PNGs in `alien_glyphs/` will be cycled through.
Replace them with your own symbols to get a different "gibberish" theme.

You can also extract glyphs from a reference image:

```powershell
python extract_glyphs.py `
  --source ..\src\main\resources\assets\customloadingscreen\textures\mojang\frames\frame_0001.png `
  --output alien_glyphs
```

Note: this overwrites the existing `alien_*.png` files in `alien_glyphs/`;
back them up first if needed.

## Notes

- The default `2400×514` canvas matches the built-in Mojang frames and gives the
  most predictable layout.
- If you change the frame count, update `custom_frame_count` accordingly.
- The default `frame_cache_size=16` avoids uploading all 79 frames to VRAM at
  once; set it to `0` to preload every frame.
- The six bundled alien glyphs are taken from the Mojang loading animation as a
  style reference. Replace them with your own assets if you publish a modpack.
