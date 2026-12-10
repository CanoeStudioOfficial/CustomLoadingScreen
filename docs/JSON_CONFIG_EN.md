# CustomLoadingScreen JSON Configuration

This document describes the JSON configuration format used by CustomLoadingScreen (CLS) for Minecraft 1.12.2.
The Chinese version is available at [JSON_CONFIG.md](JSON_CONFIG.md).

> Starting with this version, CLS no longer bundles example templates in the jar and no longer generates
> `example.json` on first launch. The default `screen_config` is empty, which keeps the vanilla Forge loading
> screen. All previous examples have been moved to [docs/examples](examples).

## 1. Quick start

1. Create a JSON file under `config/customloadingscreen/`, for example `my_screen.json`.
2. Open `config/customloadingscreen.cfg` and set `general.screen_config` to `config/my_screen`.
3. Restart the game.

```json
{
    "schema_version": 1,
    "renders": [
        {
            "image": {
                "type": "image",
                "image": "config:my_background.png",
                "x": "0",
                "y": "0",
                "width": "screen_width",
                "height": "screen_height"
            }
        }
    ]
}
```

- JSON text is cached. You must restart the game after editing a file.
- An empty `screen_config` means CLS does not take over the loading screen; Forge's original screen is used.
- If a config is missing or invalid, CLS logs the error and falls back to a simple progress screen.

## 2. File locations and path rules

Every name is converted into a `ResourceLocation` and gets a `.json` suffix. The rules are:

| Written as | Resolved file |
| --- | --- |
| `config:my_screen` or `config/my_screen` | `config/customloadingscreen/my_screen.json` (config) |
| `config:my_image` (as an image reference) | `config/customloadingscreen/image/my_image.json` |
| `config:my_part` (as a rendering part reference) | `config/customloadingscreen/imagemeta/my_part.json`, falling back to `image/my_part.json` |
| `config:my_instruction` | `config/customloadingscreen/instruction/my_instruction.json` |
| `builtin/image` and friends | Java built-in render types, no JSON file is read |
| `sample/default` | Legacy bundled example path, no longer available |
| `modid:path` | A resource pack path in the given namespace |

Texture paths also support the `config:` prefix. For example, `"image": "config:my_background.png"` reads
`config/customloadingscreen/my_background.png`.

## 3. schema v1 fields

```json
{
    "schema_version": 1,
    "parent": "config:base",
    "styles": { },
    "presets": { },
    "renders": [ ],
    "functions": { },
    "variables": { },
    "constants": { },
    "actions": [ ],
    "factories": [ ]
}
```

| Field | Description |
| --- | --- |
| `schema_version` | Currently `1`. Newer versions only produce a warning |
| `parent` | Inherit another config. Accepts a string or an inline object; strings are the common case |
| `styles` / `presets` | Named style tables. `presets` is an alias of `styles`; on a name collision `presets` wins |
| `renders` | Array of rendering parts. Each entry is a part object or a string referencing a part/image |
| `functions` | `name` → expression, for custom functions such as `"f(float x)": "x * 2"` |
| `variables` / `constants` | Custom variables and constants |
| `actions` / `factories` | Advanced features for actions and factories |

### Unified shorthands

These fields can be used directly on part or image objects:

| Shorthand | Equivalent |
| --- | --- |
| `color` | `colour` |
| Top-level `x` / `y` / `width` / `height` | `position: { x, y, width, height }` |
| `visible` | `should_render` |
| `style` / `preset` | Reference a named entry in `styles` / `presets` |

For the flat position shorthand, omitted values default to: `x`/`y` = `0`,
`width` = `screen_width`, `height` = `screen_height`.

## 4. Inheritance and styles

### Config inheritance

```json
{
    "parent": "config:base",
    "renders": [
        { "image": { "type": "text", "text": "loading...", "colour": "0xFF_FF_FF_FF" } }
    ]
}
```

- Arrays are concatenated: the parent's `renders` come first, then the child's.
- Child styles override parent styles with the same name.
- Parent parts are fully constructed while the parent is parsed. Overriding a style in a child does not
  retroactively change parent parts.

### Named styles

```json
{
    "styles": {
        "background": {
            "image": {
                "type": "image",
                "image": "config:my_background.png",
                "x": "0",
                "y": "0",
                "width": "screen_width",
                "height": "screen_height"
            }
        }
    },
    "renders": [
        { "style": "background" }
    ]
}
```

- Styles may reference other styles, forming merge chains.
- Cyclic references raise `Style cycle detected`.
- Referencing an unknown style raises an error that lists the available style names.
- Merging is deep: objects are merged field by field; arrays and plain values are replaced.

## 5. Built-in render types

Reference them through `type` or `parent` inside an image object:

| Type | Description | Common fields |
| --- | --- | --- |
| `text` | Text | `text`, `scale`, `colour`, `position`, `position_type`, `offset_pos` |
| `image` | Static image | `image`, `texture`, `colour`, `position` |
| `slideshow` | Frame sequence | `image` (use `#` for the index), `frame`, `texture` |
| `panorama` | Panorama background | `image` (`panorama_x.png`), `angle` |
| `animated_mojang` | Animated Mojang logo | Settings live in the `animated_mojang` category of the `.cfg` |
| `scramble_image` | Scramble-and-reassemble image | `image`, `scramble_mode`, `tile_size`, `strength`, `rotation`, `stagger`, `duration`, `delay`, `fade_in`, `seed` |

- `type` accepts short names: `animated_mojang` and `scramble` map to `builtin/...`; other names map to
  `builtin/<type>`.
- The `builtin/animated_mojang` config file is no longer bundled. Use `"type": "animated_mojang"` directly.

## 6. Common object fields

### Part (entry in `renders`)

| Field | Description |
| --- | --- |
| `image` | Image object or string reference |
| `instructions` | Instruction array applied around rendering |
| `should_render` / `visible` | Boolean or expression controlling whether the part is drawn |
| `style` / `preset` | Reference a named style |

### Image object

| Field | Description |
| --- | --- |
| `type` / `parent` | Built-in type or parent image |
| `image` | Texture path |
| `colour` / `color` | ARGB colour expression |
| `position_type` | Anchor, for example `CENTER` or `TOP_LEFT` |
| `offset_pos` | Offset anchor |
| `position` | `{ x, y, width, height }` |
| `texture` | Texture crop rectangle `{ x, y, width, height }` |

### Text

```json
{
    "image": {
        "type": "text",
        "image": "textures/font/ascii.png",
        "text": "status + ': ' + sub_status",
        "scale": "1",
        "colour": "0xFF_FF_FF_FF",
        "position_type": "CENTER",
        "offset_pos": "CENTER",
        "position": { "x": "0", "y": "0", "width": "0", "height": "0" }
    }
}
```

### Animated Mojang logo

```json
{
    "renders": [
        { "image": { "type": "animated_mojang" } }
    ]
}
```

## 7. Expressions and variables

Values can be numbers, booleans, strings, or BuildCraft expressions. Common variables:

| Variable | Description |
| --- | --- |
| `time` | Seconds since loading started |
| `percentage` | Current progress from `0` to `1` |
| `screen_width` / `screen_height` | Screen size |
| `status` / `sub_status` | Current loading status text |
| `is_reloading` | Whether resources are reloading |
| `elem_width` / `elem_height` | Current element size |
| `text` | Current text when rendering text |
| `memory_total` / `memory_used` / `memory_free` / `memory_max` | Memory information in MB |

Custom functions:

```json
{
    "functions": {
        "double(double x)": "x * 2",
        "fade(float t)": "min(1, t / 3)"
    }
}
```

## 8. Migrating the old examples

All previous bundled examples have been moved to [docs/examples](examples), 52 files in total.
Copy them as follows:

| Documentation folder | Copy to |
| --- | --- |
| `docs/examples/sample/config/` | `config/customloadingscreen/` |
| `docs/examples/sample/image/` | `config/customloadingscreen/image/` |
| `docs/examples/sample/imagemeta/` | `config/customloadingscreen/imagemeta/` |
| `docs/examples/sample/instruction/` | `config/customloadingscreen/instruction/` |
| `docs/examples/sample/action/` | `config/customloadingscreen/action/` |
| `docs/examples/builtin/config/animated_mojang.json` | `config/customloadingscreen/animated_mojang.json` (optional) |

References inside the examples were rewritten from `sample/...` to `config:...`, for example:

- `sample/default` → `config:default`
- `sample/horizontal_stripe` → `config:horizontal_stripe`

Then set:

```ini
general {
    S:screen_config=config:default
}
```

Note that copying a single config file is usually not enough; the images and other configs it references
must be copied as well.

## 9. Fallback behaviour

| Situation | Result |
| --- | --- |
| `screen_config` is empty | Vanilla Forge loading screen |
| `use_custom=false` | Vanilla Forge loading screen |
| `screen_config=builtin/random` with an empty `random_configs` | Vanilla Forge loading screen |
| The configured file is missing or invalid | Error is logged; CLS simple progress fallback is shown |
| Expression baking fails | Error is logged; CLS simple progress fallback is shown |

The old `sample/generic_error` fallback template has been removed and is no longer loaded automatically.
