# CustomLoadingScreen JSON Configuration Reference (Minecraft 1.12.2)

This is the complete reference for CustomLoadingScreen (CLS) JSON loading screens. It covers configuration loading, path resolution, inheritance and styles, every render component, expression variables, instructions, factories, the animated Mojang screen, the example catalogue, and troubleshooting. The Chinese edition is [JSON_CONFIG.md](JSON_CONFIG.md).

> Current behaviour you must keep in mind:
> - `general.screen_config` is empty by default and `general.use_custom` is `true`, so CLS does not take over the loading screen and Forge's original screen is used.
> - The in-game screen shown when entering a world is controlled by `general.world_loading_screen` (enabled by default and drawing the built-in terrain screenshot background).
> - The jar ships no configuration templates; all examples live only in [docs/examples](examples) and must be copied into `config/customloadingscreen/` before use.
> - JSON text is read once at startup and cached. Restart the game after editing a file.

## Contents

1. [Runtime behaviour and defaults](#1-runtime-behaviour-and-defaults)
2. [Resolving a name to a ResourceLocation](#2-resolving-a-name-to-a-resourcelocation)
3. [Top-level fields](#3-top-level-fields)
4. [Inheritance, styles and presets](#4-inheritance-styles-and-presets)
5. [Render component reference](#5-render-component-reference)
6. [Built-in type mapping](#6-built-in-type-mapping)
7. [Expression system: variables, functions and constants](#7-expression-system-variables-functions-and-constants)
8. [Instructions, actions and factories](#8-instructions-actions-and-factories)
9. [Complete runnable examples](#9-complete-runnable-examples)
10. [Complete example catalogue (52 files)](#10-complete-example-catalogue-52-files)
11. [Migration and troubleshooting](#11-migration-and-troubleshooting)
12. [animated_mojang animation configuration](#12-animated_mojang-animation-configuration)
13. [Pre-loading animation (`animation`)](#13-pre-loading-animation-animation)

## 1. Runtime behaviour and defaults

### 1.1 Configuration file and switches

Runtime options live in `config/customloadingscreen.cfg` (Forge configuration format).

| Option | Default | Purpose |
| --- | --- | --- |
| `general.use_custom` | `true` | Whether CLS may take over the loading screen. When `false`, Forge's original screen is always used. |
| `general.screen_config` | empty string | Configuration name to load. Empty means the vanilla/Forge screen. |
| `general.world_loading_screen` | `true` | Whether to use the built-in terrain screenshot background while entering a world (`Loading world`, `Downloading terrain`). |
| `general.world_loading_background` | `customloadingscreen:textures/loading/backgrounds/#.jpg` | Image pattern for the world loading background. `#` is replaced with `1`, `2`, `3`, ... until the first missing image; without `#` only one image is used. |
| `general.random_configs` | empty list | When `screen_config=builtin/random`, one entry is picked at random on each launch. Entries are used verbatim, so local files must be written as `config:name`. |
| `general.smooth_init` | `true` | Briefly sleeps at every mod loading stage so configurations that depend on receiving all stages behave better. |
| `general.fps_limit` | `75` | Target frame rate for the custom screen; allowed range `2` to `300`. |
| `general.use_frame` | `false` | Enables the separate frame window (FrameDisplayer). Unrelated to JSON. |
| `performance.texture_clear_interval` | `10` | Seconds after which unused textures are released; `0` disables clearing. Affects textures only, never JSON text. |
| `debug.resource_loading` | `false` | Logs resource and `config:` file lookups; very useful when diagnosing missing files. |
| `animation.frame_dir` | empty | Frame directory for the pre-loading animation (filesystem path relative to the game directory). Empty disables it; see section 13. |
| `animation.frame_delay` | `0.04` | Time each frame is shown, in seconds (`0.005` to `1.0`). |
| `animation.fade_out` | `1.0` | Fade-out duration for the last frame, in seconds; `0` switches instantly. |
| `animation.scale_up` | `false` | Allow scaling up when the screen is larger than the frames. |
| `animation.scale_down` | `true` | Allow scaling down when the screen is smaller than the frames. |
| `animation.filter` | `true` | Linear filtering while scaling (otherwise nearest neighbour). |
| `animation.background` | `000000` | Background colour behind the animation, hex RGB. |

Special values of `screen_config`:

| Value | Behaviour |
| --- | --- |
| Empty string | `useVanillaSplash()` returns true; Forge's original screen is shown. |
| `builtin/random` | Picks one entry from `random_configs`; an empty list behaves like an empty string, i.e. vanilla. |
| Anything else | Resolved to a `ResourceLocation` using section 2 and loaded as JSON. |

The world loading screen uses the 34 screenshots bundled inside the jar by default. To use your own images, both ways start numbering at `1` and scan until the first missing image:

- Resource pack: place images under `assets/<namespace>/textures/...` and set `world_loading_background` to `<namespace>:textures/...#.png`.
- Local files: place `1.png`, `2.png`, `3.png`, ... into `config/customloadingscreen/backgrounds/` and set `world_loading_background` to `config:backgrounds/#.png`.

For example:

```ini
general {
    S:world_loading_background=config:backgrounds/#.png
}
```

Set `general.world_loading_screen=false` to disable the whole world loading screen and keep Forge's original one.

### 1.2 Startup flow

1. The coremod (`ClsTransformer`) transforms Forge's `SplashProgress`. The original `SplashProgress$3.run()` is preserved verbatim as `runOriginal()`, and a new `run()` dispatches through `MainSplashRenderer.useOriginalSplash()`:
   - when the vanilla screen is wanted, it calls `runOriginal()`;
   - otherwise it calls CLS's `runCustom()`, which ends up in `MainSplashRenderer.run()`.
2. During `FMLConstructionEvent`, `MainSplashRenderer.onReachConstruct()` calls `ClsManager.load()` to read and bake the configuration.
3. If `animation.frame_dir` is set, that frame animation plays in full first (see section 13); otherwise Forge's own Mojang logo is drawn for roughly the first 2.5 seconds before the custom screen (or the CLS simple fallback) appears.
4. On every frame, `MinecraftDisplayerRenderer.render()`:
   - updates `time`, `percentage`, `status`, `sub_status`, `is_reloading`, the screen size and the Forge progress-bar values;
   - draws `renders` in array order;
   - ticks `factories`, then `actions`;
   - finally services the texture cache.

### 1.3 JSON caching and when changes take effect

`ConfigManager` caches successfully read JSON text in a static `Map<ResourceLocation, String>`:

- a given `ResourceLocation` is successfully read at most once per game process;
- resource-pack reloads (`F5` / `/reload`) do not re-read JSON;
- failed locations go into `failedCache` and are retried on the next lookup, but the loading pipeline itself only runs at startup;
- therefore a JSON edit requires a restart. Texture edits may additionally be affected by the texture cache and `texture_clear_interval`.

### 1.4 Defaults and fallbacks

| Situation | Result |
| --- | --- |
| `screen_config` is empty | Forge's original loading screen. |
| `use_custom=false` | Forge's original loading screen regardless of `screen_config`. |
| `screen_config=builtin/random` and `random_configs` is empty | Forge's original loading screen. |
| The JSON file is missing, empty, malformed, or has an invalid top-level shape | A warning is logged, `ClsManager.load()` returns false, and CLS shows its built-in simple progress fallback (black text, status, Forge progress bars and memory information). |
| Expression baking fails (undefined variable, type mismatch, missing `text`/`position`/`colour`, etc.) | A warning is logged and the same simple fallback is shown. |
| The custom screen throws while rendering | One warning is logged, custom rendering stops, and startup continues. |
| The file exists but `renders` is missing | A `NullPointerException` occurs while baking, is caught by the startup path, and the simple fallback is shown. |

On first launch, the only things created are:

- the `config/customloadingscreen/` directory;
- `config/customloadingscreen_tips.txt` (an empty file created by the tips system).

`sample/generic_error` is no longer loaded automatically as an error template.

### 1.5 Local config directory versus resource packs

- JSON: the `config:` namespace reads only from the local `config/customloadingscreen/` directory and **never** falls back to resource packs. Any other namespace (`customloadingscreen:`, `mymod:`) is read only through the resource manager (the `assets/` tree of resource packs and jars).
- Textures: for the `config:` namespace, `TextureLoader` first checks the local file `config/customloadingscreen/<path>`. If it does not exist, it continues through the resource manager for the same `config:<path>` location (that is, `assets/config/<path>`).
- Consequently, JSON “same-name overriding” only happens within one lookup path. Local JSON and resource-pack JSON use different namespaces and do not override each other. If a resource pack should supply a configuration, use `modid:name`, not `config:`.

## 2. Resolving a name to a ResourceLocation

### 2.1 Type prefixes

`ConfigManager.EType` defines the six loadable object kinds, each with its own resource directory prefix:

| EType | Java type | `resourceBase` | Purpose |
| --- | --- | --- | --- |
| `CONFIG` | `JsonConfig` | `config` | Top-level loading-screen configuration |
| `RENDERING_PART` | `JsonRenderingPart` | `imagemeta` | Rendering-part metadata used by `renders` |
| `IMAGE` | `JsonRender` | `image` | Image/text/slideshow/etc. render object |
| `INSTRUCTION` | `JsonInsn` | `instruction` | OpenGL transformation instruction |
| `FACTORY` | `JsonFactory` | `factory` | Factory that creates parts dynamically |
| `ACTION` | `JsonAction` | `action` | Actions (unsupported in this version; see section 8) |

Only `RENDERING_PART` has `hasDefault() == true`: when `imagemeta/<name>.json` does not exist, CLS tries the same name as `image/<name>.json` and wraps it in a default rendering part.

### 2.2 The algorithm

Every name is converted into a `ResourceLocation`, and `.json` is **always** appended (texture paths do not go through this function).

1. The default namespace is `customloadingscreen`.
2. If the first colon appears before the first slash (or there is no slash), the text before the colon is the namespace:
   - when the namespace is `config` and the type is `CONFIG`, the path is the text after the colon with **no** `config` prefix;
   - otherwise the path is `resourceBase + "/" + text-after-colon`.
3. If there is no namespace:
   - prefix `builtin/`: path = `builtin/<resourceBase>/<rest>`;
   - prefix `sample/`: path = `sample/<resourceBase>/<rest>`;
   - prefix `config/`: namespace becomes `config`; for `CONFIG` the path is the text after `config/`, for every other type `resourceBase/` is prepended;
   - anything else: path = `<resourceBase>/<name>`.

### 2.3 Resolution tables

#### Top-level configurations (`screen_config`, `parent`, string configuration references)

| Written as | ResourceLocation | Actual file |
| --- | --- | --- |
| `config:my_screen` | `config:my_screen.json` | `config/customloadingscreen/my_screen.json` |
| `config/my_screen` | `config:my_screen.json` | `config/customloadingscreen/my_screen.json` |
| `config:sub/dir/screen` | `config:sub/dir/screen.json` | `config/customloadingscreen/sub/dir/screen.json` |
| `my_screen` | `customloadingscreen:config/my_screen.json` | Resource pack `assets/customloadingscreen/config/my_screen.json` |
| `builtin/foo` | `customloadingscreen:builtin/config/foo.json` | Resource pack `assets/customloadingscreen/builtin/config/foo.json` |
| `sample/foo` | `customloadingscreen:sample/config/foo.json` | Legacy bundled path; no longer shipped, normally fails |
| `mymod:foo` | `mymod:config/foo.json` | Resource pack `assets/mymod/config/foo.json` |
| `mymod:sub/foo` | `mymod:config/sub/foo.json` | Resource pack `assets/mymod/config/sub/foo.json` |

#### Rendering parts (strings inside `renders`)

| Written as | Lookup order |
| --- | --- |
| `config:part` / `config/part` | `config/customloadingscreen/imagemeta/part.json`; if absent, `config/customloadingscreen/image/part.json` is wrapped into a default part. |
| `part` | `customloadingscreen:imagemeta/part.json` (resource pack), with the same image fallback. |
| `mymod:part` | `mymod:imagemeta/part.json`, with the same image fallback. |
| `sample/part` | `customloadingscreen:sample/imagemeta/part.json`; not shipped. |

If neither `imagemeta` nor `image` exists, a `JsonSyntaxException: Invalid location ...` is thrown and configuration loading fails.

#### Images (string `image` fields and `parent` references inside a part)

| Written as | ResourceLocation |
| --- | --- |
| `config:img` | `config:image/img.json` (local `config/customloadingscreen/image/img.json`) |
| `config/img` | `config:image/img.json` |
| `img` | `customloadingscreen:image/img.json` |
| `mymod:img` | `mymod:image/img.json` |
| `builtin/image` and similar | **Not** valid as a string image reference. Built-in types are recognised only in the `type`/`parent` fields by `ImageDeserialiser`. As a string it would look for `customloadingscreen:builtin/image/image.json` and fail. |

#### Instructions, factories and actions

| Type | `config:name` resolves to |
| --- | --- |
| `INSTRUCTION` | `config/customloadingscreen/instruction/name.json` |
| `FACTORY` | `config/customloadingscreen/factory/name.json` |
| `ACTION` | `config/customloadingscreen/action/name.json` (cannot be deserialised in this version; see section 8) |

Names such as `builtin/rotate` are meaningful only in an instruction object's `parent` field. As a string reference they would look for `builtin/instruction/rotate.json`, which does not exist.

### 2.4 Texture paths use a different rule set

Values of `image` and texture paths inside expressions are handed directly to `new ResourceLocation(...)`. No `.json` is appended and no type prefix is added:

| Written as | Lookup |
| --- | --- |
| `config:my_background.png` | `config/customloadingscreen/my_background.png`; if absent, resource pack `assets/config/my_background.png` |
| `textures/blocks/dirt.png` | `minecraft:textures/blocks/dirt.png` |
| `customloadingscreen:textures/generic/white.png` | Texture bundled in the CLS jar |
| `mymod:textures/gui/foo.png` | `assets/mymod/textures/gui/foo.png` |
| `config/my_background.png` (slash) | Wrong: this becomes `minecraft:config/my_background.png`. Local textures require `config:` with a colon. |

## 3. Top-level fields

A configuration file is a JSON object, or a string that references another configuration.

```json
{
    "schema_version": 1,
    "parent": "config:base",
    "styles": {},
    "presets": {},
    "renders": [],
    "functions": {},
    "variables": {},
    "constants": {},
    "actions": [],
    "factories": []
}
```

| Field | Type | Default | Merge/override semantics | Error behaviour |
| --- | --- | --- | --- | --- |
| `schema_version` | number | none (not checked) | Checked per file; never inherited. | Non-number: `'schema_version' must be a number`; `< 1`: `Unsupported schema_version`; `> 1`: warning only, loading continues. |
| `parent` | string or object | none | The parent is parsed first; array fields are concatenated and style tables merged (section 4). | A parent failure propagates; parent cycles are not detected and may overflow the stack. |
| `renders` | array | **required unless a parent supplies it** | Parent entries first, then child entries. An empty child array does not clear the parent. | With neither `renders` nor a parent, baking throws a `NullPointerException`; a non-array is a JSON syntax error. |
| `styles` | object | `{}` | Parent styles are copied first, then child styles; a same-name child style **replaces** the parent style entirely. | Non-object: `'styles' must be an object of style names to style objects`; a non-object style value: `Style 'x' in 'styles' must be an object`. |
| `presets` | object | `{}` | Exactly equivalent to `styles`; `styles` is applied first, then `presets`, so `presets` wins on a name collision. | Same as `styles`, with `presets` in the message. |
| `functions` | object | `{}` | Parent functions first, then child functions; a later definition with the same name wins. | Non-object: warning `Ignoring a legacy 'functions' array...` and the field is ignored; object/array values fail at `getAsString()`. |
| `variables` | object | `{}` | Parent entries first, then child entries; later same-name entries win in the expression context. | Non-object fails at `getAsJsonObject()`; values must be strings, numbers or booleans. |
| `constants` | object | `{}` | Same array concatenation as `variables`; constants are baked before functions and variables. | As above. |
| `actions` | array | `[]` | Parent entries first, then child entries. | **Non-empty arrays are unsupported**: no `JsonAction` deserialiser is registered and the class is abstract, so loading fails. Keep `[]`. |
| `factories` | array | `[]` | Parent entries first, then child entries. | Each element must be an object or string; objects must contain `parent`. |

Additional notes:

- Old examples often use empty arrays for `functions`, `factories` and `actions`. They still load; a `functions` array produces one warning and is ignored.
- Values in `variables`/`constants` are usually expression strings, but numbers and booleans also work (they are converted to strings before compilation).
- `schema_version` currently supports only `1`.

## 4. Inheritance, styles and presets

### 4.1 Configuration inheritance (`parent`)

`parent` may be a string:

```json
{ "parent": "config:base", "renders": [] }
```

or an inline object:

```json
{
    "parent": {
        "renders": [
            { "image": { "type": "image", "image": "textures/blocks/dirt.png" } }
        ]
    },
    "renders": []
}
```

Rules:

- `renders`, `functions`, `factories`, `actions`, `constants` and `variables` are **concatenated**: parent first, child second. An empty array in the child does not remove parent content.
- `styles`/`presets` copy the parent table and then apply the child table. A same-name style is **replaced entirely** by the child, not deep-merged. To change one field, override it on the actual part/image in `renders`, or duplicate the complete style.
- Parent parts are fully style-resolved and constructed while the parent is parsed. Overriding a style in the child does **not** retroactively change parent parts.
- The merged style table is passed down, so child `renders` may reference style names defined in the parent.
- Image objects have their own `parent` (a parent image or built-in type); this is unrelated to configuration `parent`.
- Configuration `parent` cycles are not detected; mutual references recurse until the stack overflows.

### 4.2 Named styles and style chains

```json
{
    "styles": {
        "base": {
            "image": {
                "type": "image",
                "image": "customloadingscreen:textures/generic/white.png",
                "position": { "x": "0", "y": "0", "width": "screen_width", "height": "screen_height" },
                "colour": "0xFF_20_20_20"
            }
        },
        "background": {
            "style": "base",
            "image": { "colour": "0xFF_10_10_10" }
        }
    },
    "renders": [
        { "style": "background" }
    ]
}
```

- Parts and images may use `style` or `preset`; they are equivalent. If both are present, `style` wins.
- A style object may itself contain `style`/`preset`, forming a chain. The resolver recursively resolves the parent style and then deep-merges.
- Merge rules: objects are merged field by field recursively; arrays, strings, numbers and booleans are replaced wholesale.
- After resolution, the `style`/`preset` keys are removed from the result.
- A cycle throws `Style cycle detected while resolving 'x' in ...`.
- An unknown name throws `Unknown style 'x' in .... Available styles: [...]`, listing the currently available names.
- Styles are resolved only on part objects in `renders` and on the part's `image` object. Nested objects such as `texture` and `position` are not style-resolved.

### 4.3 Shorthands (normalised after style resolution)

| Shorthand | Equivalent | Scope |
| --- | --- | --- |
| `color` | `colour` | Image objects; copied only when `colour` is absent. |
| Top-level `x`/`y`/`width`/`height` | `position: { x, y, width, height }` | Image objects; if any one is present, a `position` object is created and the four keys are removed. Defaults: `x`/`y` = `"0"`, `width` = `"screen_width"`, `height` = `"screen_height"`. |
| `visible` | `should_render` | Part objects; copied only when `should_render` is absent. `visible` must be a boolean or a string expression. |
| `style` / `preset` | Named style reference | Part and image objects. |

The flat position shorthand only applies when the whole `position` object is absent. If both `position` and a top-level `x` are present, the top-level `x` is ignored (not deleted or merged).

## 5. Render component reference

### 5.1 Rendering part (an element of `renders`)

An element may be an object or a string. A string is loaded as a rendering-part reference per section 2.3.

| Field | Type | Default | Description |
| --- | --- | --- | --- |
| `parent` | string or object | none | Parent part. A string references another part; an object is an inline parent. The child inherits the parent's `image`, `instructions` and `should_render`. |
| `image` | object or string | parent's `image` | Image object. A string is loaded as an image reference. |
| `instructions` | array | `[]` | Instruction array; parent instructions first, child instructions after. Elements may be objects or string references. |
| `should_render` / `visible` | boolean or expression string | `"true"` | When false the whole part is skipped (neither drawn nor instructions executed). |
| `style` / `preset` | string | none | Named style reference. |

There is no `name`, `id` or `enabled` field. Use `should_render` to control visibility.

### 5.2 Common image object (`JsonRender`)

Fields shared by all render types.

| Field | Type | Default | Description |
| --- | --- | --- | --- |
| `parent` / `type` | string | none | Parent image or built-in type. `parent` takes precedence. If neither exists: `Expected either a builtin parent/type, or a known existing parent!`. |
| `image` | string | `"missingno"` | Texture path or font path. For text this is the font texture; `missingno` selects the default ASCII font. |
| `colour` / `color` | expression string/number | `"0xFFFFFFFF"` | ARGB colour. Used by images, text and slideshows; ignored by panoramas, the Mojang intro and scramble images. |
| `style` / `preset` | string | none | Named style reference. |

### 5.3 Positioned images (`JsonRenderPositioned`)

`text`, `image`, `slideshow` and `scramble_image` inherit these fields.

| Field | Type | Default | Description |
| --- | --- | --- | --- |
| `position_type` | `EPosition` name | `CENTER` | Element anchor: where the reference point sits on the screen. |
| `offset_pos` | `EPosition` name | `CENTER` | How the element's own size offsets it; uses `elem_width`/`elem_height`. |
| `position` | object | per type | `{ "x", "y", "width", "height" }`; every value is an expression. |

All `EPosition` values:

| Value | Horizontal | Vertical |
| --- | --- | --- |
| `TOP_LEFT` | left | top |
| `TOP_CENTER` | centre | top |
| `TOP_RIGHT` | right | top |
| `CENTER_LEFT` | left | middle |
| `CENTER` | centre | middle |
| `CENTER_RIGHT` | right | middle |
| `BOTTOM_LEFT` | left | bottom |
| `BOTTOM_CENTER` | centre | bottom |
| `BOTTOM_RIGHT` | right | bottom |

Automatic translation (`position_type` uses screen size, `offset_pos` uses element size):

- `-1` (left/top): use `position.x`/`position.y` directly; offset is 0.
- `0` (centre): `screen_width / 2 + position.x`; offset is `-elem_width / 2`.
- `+1` (right/bottom): `screen_width + position.x`; offset is `-elem_width`.

The vertical axis behaves identically. The final drawing origin is anchor + offset, and `position.x`/`position.y` translate further from there. The part's matrix is restored after drawing, so parts do not affect each other.

### 5.4 `Area` and defaults

`position` and `texture` both use `Area`.

| Field | Type | Description |
| --- | --- | --- |
| `x` | expression string/number | Defaults to `"0"`. |
| `y` | expression string/number | Defaults to `"0"`. |
| `width` | expression string/number | **No universal default**; `Area.bake` throws `Missing 'width'!`. |
| `height` | expression string/number | **No universal default**; throws `Missing 'height'!`. |

Exceptions and defaults:

- If an `image` has no `position` at all, `(0, 0, screen_width, screen_height)` is used.
- If an `image`/`slideshow`/`scramble_image` has no `texture` at all, `(0, 0, 1, 1)` is used (the whole texture).
- Text uses only `position.x`/`position.y`, never `position.width`/`height`; `position` must still exist and contain `x` and `y`.
- Texture coordinates are normalised UVs (0 to 1), not pixels. For example, a 5-pixel-high region of `progress_bars.png` is written `"5 / 256.0"`.
- In inheritance scenarios a missing field usually inherits the parent value; if neither exists and an empty string is left behind, the failure appears as an empty-expression compile error rather than `Missing 'width'!`.
- A child image may use `"width": "super * 2"`: `consolidateArea` replaces `super` inside the string with `(parent expression)`. The same replacement applies to `should_render`.

### 5.5 `text` (`builtin/text`)

| Field | Type | Default | Description |
| --- | --- | --- | --- |
| `text` | expression string | none | The string expression to draw, e.g. using `status`, `sub_status`, `percentage`. Missing: `Missing element 'text'`. |
| `scale` | expression | `1` | Font scale. |
| `image` | string | `"missingno"` | Font texture. `missingno` selects the default ASCII font. |
| `position_type` / `offset_pos` | `EPosition` | `CENTER` | Text-block anchor. `elem_width`/`elem_height` are computed from the text width and font height multiplied by `scale`. |
| `position` | object | none | Required, with at least `x` and `y`; `width`/`height` are not used for drawing. |
| `colour` | expression | `0xFFFFFFFF` | Text colour. |

The final text position is anchor + offset + `position.x/y`. For example, `position_type=CENTER`, `offset_pos=CENTER`, `position.y=30` means 30 pixels below the screen centre.

Colour special case (text and slideshow): if the ARGB alpha bits are `0`, they are forced to `0xFF`; if alpha is exactly `0x01`, the value is treated as RGB and forced opaque. Image colours do not get this treatment, so always write a full 8-digit ARGB value; otherwise an alpha of 0 makes the image fully transparent.

### 5.6 `image` (`builtin/image`)

| Field | Type | Default | Description |
| --- | --- | --- | --- |
| `image` | string | `"missingno"` | Texture path. |
| `position` | object | full screen | Drawing rectangle. |
| `texture` | object | `(0, 0, 1, 1)` | Crop rectangle in normalised UVs. |
| `frame` | expression | `"time"` | Used only when the image is multi-frame (a format ImageIO can read as multiple frames, such as GIF). |
| `loop` | boolean | `true` | Whether a multi-frame image loops; when false, out-of-range frames clamp to the last frame. |
| `colour` | expression | `0xFFFFFFFF` | Texture tint. |

Static PNGs never use `frame`/`loop`; they apply only to multi-frame images recognised by `TextureAnimator`. Minecraft `.mcmeta` animated textures do not go through this mechanism.

### 5.7 `slideshow` (`builtin/slideshow`)

`slideshow` inherits every `image` field and additionally treats `#` in `image` as the frame index.

| Field | Type | Default | Description |
| --- | --- | --- | --- |
| `image` | string | `missingno` | Must contain `#`, e.g. `config:slideshow_#.png`. `#` is replaced by `0`, `1`, `2`, ... |
| `frame` | expression | `"time"` | Current frame index. Negative values clamp to 0; values beyond the count wrap modulo the frame count. |
| `frame_count` | read-only constant | automatic | **Only visible inside the `frame` expression**; equals the number of discovered images. |
| `position` | object | none | **Required**; a missing position fails while baking (`position` is null). |
| `texture` | object | `(0, 0, 1, 1)` | Crop rectangle shared by every frame. |
| `colour` | expression | `0xFFFFFFFF` | Colour; the alpha special case from 5.5 applies. |

Frame discovery:

1. Starting at index 0, replace every `#` in `image` with the index, build a `ResourceLocation`, and test whether it exists.
2. A missing index 0 is tolerated and scanning continues at 1; once a gap appears after at least one existing frame, scanning stops immediately.
3. At most 10000 indices are scanned.
4. If nothing is found, `missingno` is used.

Start files at `slideshow_0.png` and number them contiguously. Starting at 1 merely skips 0, but there must be no gaps afterwards.

### 5.8 `panorama` (`builtin/panorama`)

| Field | Type | Default | Description |
| --- | --- | --- | --- |
| `image` | string | `missingno` | Path template shared by the six cube faces; it must contain `_x`. |
| `angle` | expression | `"time * 40"` | Panorama rotation angle in degrees. |

`_x` is replaced by `_0` through `_5`, producing six `ResourceLocation`s. For example, `textures/gui/title/background/panorama_x.png` loads the vanilla `panorama_0.png` ... `panorama_5.png`. If the path has no `_x`, all six faces use the same texture.

`panorama` does not use `position_type`, `offset_pos`, `position`, `texture`, `frame` or `colour`: it sets up its own projection and draws the skybox. It does not emit the automatic colour/position instructions either, though explicit instructions in the part's `instructions` array still run.

### 5.9 `scramble_image` (`builtin/scramble_image`)

Image pieces start scattered and reassemble over `time`.

| Field | Type | Default | Description |
| --- | --- | --- | --- |
| `image` | string | `missingno` | Texture to scramble and reassemble. |
| `position` | object | full screen | Drawing rectangle. |
| `scramble_mode` | string literal | `"tiles"` | `tiles` for flying blocks; `scanlines` for glitched strips. Any other value is treated as `tiles`. **Not evaluated as an expression.** |
| `tile_size` | expression | `"16"` | Tile/strip size in GUI pixels; values `<= 0` draw nothing. |
| `strength` | expression | `"0.6"` | Scatter distance as a fraction of the element size. |
| `rotation` | boolean | `true` | Whether tiles rotate randomly in `tiles` mode. |
| `stagger` | expression | `"0.4"` | Spread of per-piece reassembly delays. |
| `duration` | expression | `"3.16"` | Seconds from start to fully assembled; `<= 0` means immediate. |
| `delay` | expression | `"0"` | Seconds to wait after the first draw before starting. |
| `fade_in` | expression | `"0.3"` | Fade-in duration in seconds; `<= 0` means no fade. |
| `seed` | integer | `0` | Random seed; change it for a different pattern. |
| `texture` | object | none | Inherited from `JsonRenderImage`, but unused by scramble. |
| `frame` | expression | `"time"` | Inherited from `JsonRenderImage`, but unused by scramble. |
| `loop` | boolean | `true` | Inherited from `JsonRenderImage`, but unused by scramble. |
| `colour` | expression | `0xFFFFFFFF` | Inherited from `JsonRender`; the scramble renderer resets the GL colour, so no tint is visible. |

Timing:

- the first draw records the current `time` as the start;
- `localTime = max(0, time - start) - delay`; nothing is drawn while `localTime <= 0`;
- `alpha = clamp(localTime / fade_in)`, `progress = clamp(localTime / duration)`;
- once `progress` reaches 1 it stays fully assembled.

`colour` does not participate in scramble rendering (the renderer resets the GL colour), and `texture`, `frame` and `loop` are unused.

### 5.10 `animated_mojang` (`builtin/animated_mojang`)

```json
{ "image": { "type": "animated_mojang" } }
```

This type ignores the ordinary image fields and draws the Mojang Studios intro, the progress bar and the STUDIOS logo. All settings live in the `animated_mojang` category of `config/customloadingscreen.cfg`; see section 12.

## 6. Built-in type mapping

Use `type` or `parent` inside an image object:

| `type` value | Built-in type | Description |
| --- | --- | --- |
| `text` | `builtin/text` | Text |
| `image` | `builtin/image` | Static/multi-frame image |
| `slideshow` | `builtin/slideshow` | Frame sequence |
| `panorama` | `builtin/panorama` | Panorama skybox |
| `animated_mojang` / `mojang` | `builtin/animated_mojang` | Animated Mojang logo |
| `scramble_image` / `scramble` | `builtin/scramble_image` | Scramble/reassemble image |
| A string containing `:` or `/` | used verbatim | e.g. `builtin/text`, `config:my_image` |
| Any other name | `builtin/<type>` | e.g. `type: "foo"` becomes `builtin/foo` (fails if it does not exist) |

Key distinctions:

- `type` accepts short names and adds `builtin/` automatically.
- `parent` performs no short-name conversion: `"parent": "text"` is treated as a configuration reference and looks for `customloadingscreen:image/text.json`, which normally fails. Use the full `builtin/text` or a `config:...` reference in `parent`.
- Built-in types are valid only as an image object's `parent`/`type`, **never** as a top-level configuration name. `screen_config=builtin/text` or `screen_config=builtin/animated_mojang` would look for `builtin/config/*.json` inside a resource pack; the current jar does not ship those files, so it fails. To use a type, write a configuration JSON whose `renders` reference it.
- `builtin/animated_mojang` is no longer bundled as a *configuration*; use `{ "image": { "type": "animated_mojang" } }`.

## 7. Expression system: variables, functions and constants

### 7.1 Value forms

- JSON numbers are used as numeric literals.
- JSON booleans are converted by Gson to `"true"`/`"false"` in string-expression fields; `visible` accepts booleans natively.
- JSON strings are compiled as BuildCraft expressions.
- Numeric literals support hexadecimal and underscore separators, e.g. `0xFF_FF_FF_FF`, `0x01_01_01`.
- String literals use single quotes, e.g. `'%'`, `'loading'`. Escape them for JSON when necessary: `"text": "status + ': ' + sub_status"`.

Operators:

| Category | Operators |
| --- | --- |
| Arithmetic | `+` `-` `*` `/` `%` |
| Comparison | `==` `!=` `<` `<=` `>` `>=` |
| Logical | `&&` `\|\|` `!` (booleans also accept `&`, `\|`) |
| Bitwise | `&` `\|` `^` `<<` `>>` |
| Ternary | `condition ? value1 : value2` |
| Method call | `value.method(args...)`, e.g. `(0xFF - x).max(0x20)`, `'abc'.length()` |

Strings concatenate with `+`; numbers and strings may be mixed and are converted automatically (e.g. `floor(percentage * 100) + '%'`).

### 7.2 Available variables

Registered in `ClsManager.FUNC_CTX`:

| Name | Type | Description |
| --- | --- | --- |
| `time` | double | Seconds since the CLS custom renderer started, including the first ~2.5 seconds of the Forge logo phase. |
| `percentage` | double | Smoothed overall progress, 0 to 1. While the raw progress stalls, it keeps moving based on the timings of the previous start (a default duration on the first start) and never goes backwards. |
| `screen_width` | long | Effective width after GUI scaling (Minecraft GUI coordinates, not raw window pixels). |
| `screen_height` | long | Effective height after GUI scaling. |
| `status` | string | Current loading status text. |
| `sub_status` | string | Current sub-status text. |
| `is_reloading` | boolean | Whether resources are currently reloading. |
| `error_message` | string | Set to `Unknown error! Check your logs + config file...` after a successful load, and to a specific error when loading fails. Only templates such as `text_generic_error` display it. |
| `dark_mode` | boolean constant | Always `false` in this version (the option is commented out). |
| `elem_width` | double | Width of the current rendering part, updated by the specific renderer just before drawing. |
| `elem_height` | double | Height of the current rendering part. |
| `text` | string | Internal self-reference in the text renderer; not normally needed in configurations. |
| `partial_ticks` | double | Variable from BuildCraft's rendering context; CLS never updates it, so it is always 0. |
| `factory_index` | long | Factory element index, starting at 0; valid only in factory-created parts. |
| `factory_count` | long | Total number of elements created by the factory; valid only in factory expressions/parts. |

Memory (returns MiB):

| Name | Type | Description |
| --- | --- | --- |
| `memory_total()` / `memory_total` | long | Allocated JVM memory in MiB. |
| `memory_max()` / `memory_max` | long | Maximum available memory in MiB. |
| `memory_free()` / `memory_free` | long | Free memory in MiB. |
| `memory_used()` / `memory_used` | long | Used memory in MiB. |
| `memory_bytes_total()` etc. | long | Same values in bytes. |

Zero-argument functions may be written with or without parentheses; both forms appear in the examples.

Forge progress bars:

| Name | Description |
| --- | --- |
| `forge_progress_bar_count` | Number of current Forge progress bars. |
| `forge_progress_bar_title(index)` | Title of bar `index`; out of range returns `"Invalid Index"`. |
| `forge_progress_bar_message(index)` | Message of bar `index`. |
| `forge_progress_bar_percent(index)` | Progress of bar `index`, 0 to 1. |

Tips:

| Name | Description |
| --- | --- |
| `has_tips()` | Whether any valid tips were loaded. |
| `tip()` | First tip (the tip list is shuffled when loaded). |
| `tip(index)` | Tip at `index`; out-of-range indices wrap. |
| `tip_count()` | Number of tips. |

The tips file is `config/customloadingscreen_tips.txt` and supports `[lang:en_us,zh_cn]` sections and `#` comments.

Caution: `elem_width`/`elem_height` are assigned during the drawing phase. Using them inside `should_render` yields the previous frame's value (0 on the first frame). Positioning and instructions are unaffected because they are evaluated after that frame's values are set.

### 7.3 The `functions` object

The key is a function signature; the value is the function body expression.

```json
{
    "functions": {
        "double(double x)": "x * 2",
        "fade(float t, float length)": "clamp(t / length, 0, 1)",
        "label(string prefix)": "prefix + ': ' + status"
    }
}
```

Rules:

- A signature is `name(type arg, type arg, ...)`. Parameter types: `long`, `int` (alias of long), `double`, `float` (alias of double), `boolean`, `bool`, `String`.
- The body is a value expression and may use parameters, constants, variables, other functions and global functions.
- Functions are compiled after constants and before variables and parts; variables and parts may call them.
- A later definition with the same name wins (parent functions are registered first, child functions afterwards).
- The inline-body form `name { ... }` is recognised by the signature parser, but CLS rejects it with `Cannot provide two function implementations!` because both a key and a value are present. It is unsupported in this version.
- Legacy `functions` arrays (for example `[{ "name": "...", "function": "..." }]`) are ignored with a warning. Files under `docs/examples/sample/function/` cannot be loaded as functions.

### 7.4 `constants` and `variables`

Both are objects mapping a name to an expression:

```json
{
    "constants": {
        "bar_width": 182,
        "two_pi": "pi * 2",
        "random_slide_order": false
    },
    "variables": {
        "item_rotation": "time * 50",
        "scroll_text": "status + (is_reloading ? '' : (' - ' + sub_status))"
    }
}
```

Differences:

| Aspect | `constants` | `variables` |
| --- | --- | --- |
| Bake time | Before user functions and variables; evaluated once | After functions; re-evaluated every frame |
| Expression context | Global built-in functions/variables/constants, but not this configuration's user functions (they are not registered yet) | Constants, user functions and other variables |
| Update order | Never updated | Assigned one by one in array order (parent first, child second, JSON insertion order within an object) |
| Cyclic references | Mutual references fail to compile/evaluate | Reading another variable yields its previous-frame value |

Key prefixes change the kind, and work in both objects:

| Key form | Result |
| --- | --- |
| `"variable foo"` | Forces a runtime variable. |
| `"constant foo"` / `"const foo"` | Forces a constant. |
| `"foo"` | Uses the default kind of the containing object. |

When names collide, the last write into the final expression context wins. Parent entries are written first and child entries afterwards, so a same-name child entry overrides the parent. Both entries remain in the underlying arrays.

### 7.5 Built-in global functions

Math (from BuildCraft `DefaultContexts`):

| Function | Description |
| --- | --- |
| `abs(x)` | Absolute value (long/double overloads). |
| `round(x)` | Round to long. |
| `round_float(x)` | Round to double. |
| `floor(x)` / `ceil(x)` | Round down/up to long. |
| `sign(x)` | Sign: -1, 0 or 1. |
| `log(x)` / `log10(x)` | Natural/common logarithm. |
| `sqrt(x)` / `cbrt(x)` | Square/cube root. |
| `degrees(x)` / `radians(x)` | Radians to degrees and back. |
| `sin` `cos` `tan` `asin` `acos` `atan` | Trigonometric functions. |
| `atan2(y, x)` | Two-argument arctangent. |
| `sinh` `cosh` `tanh` | Hyperbolic functions. |
| `min(a, b)` / `max(a, b)` | Minimum/maximum (long/double overloads). |
| `pow(a, b)` | Power. |
| `clamp(value, min, max)` | Clamp to a range (long/double overloads). |
| `pi` / `e` | Constants. |

Random (from `ClsRandom`):

| Function | Description |
| --- | --- |
| `generate_seed()` | Generates a random long seed. |
| `random(seed)` | Double in 0..1 derived from the seed. |
| `random(seed, index)` | Double in 0..1 derived from the seed and index. |
| `random_int(seed, max)` | Integer in 0..`max - 1` (returns 0 when `max <= 1`). |
| `random_int(seed, index, max)` | Indexed integer random. |

CLS functions:

| Function | Description |
| --- | --- |
| `translate(key)` | Translates a Minecraft language key. |
| `tip()` / `tip(index)` / `tip_count()` / `has_tips()` | See 7.2. |
| `memory_*()` / `forge_progress_bar_*()` | See 7.2. |

String methods (written after a string value):

| Method | Description |
| --- | --- |
| `s.length()` | Number of characters. |
| `s.toLowerCase()` / `s.toUpperCase()` | Case conversion. |
| `s.char_at(i)` | Character at `i`. |
| `s.substring(start, end)` | Substring. |
| `s.substring_rel(start, end)` | Relative substring. |

Numbers also support method forms such as `value.max(other)`.

## 8. Instructions, actions and factories

### 8.1 `instructions`

Instructions apply to a single rendering part. Before drawing, the part pushes the projection/model-view matrices, runs the instructions, draws, and restores the matrices.

Elements may be:

- instruction objects (must contain `parent`);
- string references (loaded as `INSTRUCTION` from `instruction/<name>.json`).

Supported instruction types:

| `parent` | Fields | Description |
| --- | --- | --- |
| `builtin/translate` | `x` (required), `y` (required), `z` (default `"0"`) | Translation. |
| `builtin/scale` | `x`, `y` (required), `z` (default `"0"`) | Scale. Note that the default `z` of 0 flattens the Z axis; usually harmless in 2D. |
| `builtin/rotate` | `angle` (required), `x`/`y`/`z` (default `"0"`) | Rotate around an axis; `angle` is in degrees. |
| `builtin/colour` | `argb`, or `r`/`g`/`b` plus optional `a` (default `"0xFF"`) | Set the GL colour. |

Example:

```json
{
    "image": "config:cake",
    "instructions": [
        {
            "parent": "builtin/rotate",
            "angle": "time * 50",
            "x": "0",
            "y": "0",
            "z": "1"
        }
    ]
}
```

Execution order:

1. the automatic `colour` instruction (from the image's `colour` field);
2. the automatic `translate` generated by the positioned type (anchor + offset);
3. the explicit instructions, in array order.

Explicit `rotate`/`scale` therefore use the already-positioned element origin. An explicit `colour` overrides the automatic colour.

Errors and limits:

- Object form recognises only `parent`, not `type`; an unknown type reports `Unknown instruction type ..., should be one of [...]`.
- `builtin/colour` has an `rgb` branch that actually reads the `argb` field, treats that value as RGB, and ORs it with `0xFF000000`. Use `argb` (including alpha) or `r`/`g`/`b` directly; do not use `rgb`.
- Missing `translate`/`scale` `x` or `y` is an error; missing `z` defaults to `"0"`.
- Missing `rotate` `angle` is an error.

### 8.2 `factories`

Factories create and destroy parts dynamically from expressions. Only `builtin/change` is supported.

```json
{
    "factories": [
        {
            "parent": "builtin/change",
            "change": "factory_count < 8",
            "should_destroy": "false",
            "variables": {
                "factory_age": "factory_count - factory_index"
            },
            "kept_variables": {
                "factory_status": "status"
            },
            "to_create": [
                {
                    "should_render": "factory_age < 10",
                    "image": {
                        "type": "text",
                        "image": "textures/font/ascii.png",
                        "text": "factory_status",
                        "position_type": "BOTTOM_LEFT",
                        "offset_pos": "BOTTOM_LEFT",
                        "position": { "x": "10", "y": "(factory_index - factory_count) * 16" },
                        "colour": "0xFF_00_00_00"
                    }
                }
            ]
        }
    ]
}
```

| Field | Type | Default | Description |
| --- | --- | --- | --- |
| `parent` | string/object | none | Must be `builtin/change` or another factory reference. Object form must contain `parent`. |
| `change` | expression | `"false"` | Evaluated every frame; whenever the value changes, a new element is created. The first element is always created on the first tick. |
| `should_destroy` | expression | `"false"` | Evaluated for every element every frame; the element is removed when true. |
| `variables` | object | `{}` | Variables re-evaluated for every element every frame. |
| `kept_variables` | object | `{}` | Variables frozen into constants when the element is created, commonly used to preserve the status text at creation time. |
| `to_create` | object or array | none (required) | Parts drawn by each new element. Arrays are drawn in order. |

Runtime variables:

- `factory_index`: element creation index, starting at 0;
- `factory_count`: total number of elements created by the factory so far (incremented when a new element is created).

Parts in `to_create` are baked once, but every draw first sets `factory_index`/`factory_count` and ticks the variables, enabling scrolling lists and stacked text.

### 8.3 `actions` (unsupported in this version)

To be explicit:

- The registration of `ActionDeserialiser` in `ConfigManager` is commented out, and no `json/serial/ActionDeserialiser.java` exists in the project.
- `JsonAction` is abstract and has no Gson adapter. A non-empty `actions` array fails during deserialisation because the abstract class cannot be instantiated, which aborts configuration loading.
- Even if that were bypassed, `JsonActionSound`/`ActionSound` is unfinished: the playback code in `start()` is commented out, `tick()` does not actually play anything, and the source says `TODO finish action sound`.
- The legacy `docs/examples/sample/action/sound_at_end.json` uses `builtin/sound` and an `arguments` array; neither is supported.

Conclusion: keep `actions` as an empty array `[]`. Implement “actions” with `should_render`, variables and factories instead.

## 9. Complete runnable examples

Each configuration below can be saved as `config/customloadingscreen/<name>.json` and selected with `screen_config=config:<name>`.

### 9.1 Minimal background

Put `my_background.png` at `config/customloadingscreen/my_background.png`.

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

### 9.2 Full loading bar and status text

This example needs no external images; it uses textures bundled with CLS.

```json
{
    "schema_version": 1,
    "renders": [
        {
            "image": {
                "type": "image",
                "image": "customloadingscreen:textures/generic/white.png",
                "position_type": "TOP_LEFT",
                "offset_pos": "TOP_LEFT",
                "position": {
                    "x": "0",
                    "y": "0",
                    "width": "screen_width",
                    "height": "screen_height"
                },
                "texture": { "x": "0", "y": "0", "width": "1", "height": "1" },
                "colour": "0xFF_18_18_18"
            }
        },
        {
            "image": {
                "type": "image",
                "image": "customloadingscreen:textures/generic/white.png",
                "position_type": "CENTER",
                "offset_pos": "CENTER",
                "position": {
                    "x": "0",
                    "y": "50",
                    "width": "182",
                    "height": "5"
                },
                "texture": { "x": "0", "y": "0", "width": "1", "height": "1" },
                "colour": "0xFF_30_30_30"
            }
        },
        {
            "image": {
                "type": "image",
                "image": "customloadingscreen:textures/generic/white.png",
                "position_type": "CENTER",
                "offset_pos": "CENTER",
                "position": {
                    "x": "percentage * 91 - 91",
                    "y": "50",
                    "width": "percentage * 182",
                    "height": "5"
                },
                "texture": { "x": "0", "y": "0", "width": "1", "height": "1" },
                "colour": "0xFF_44_AA_FF"
            }
        },
        {
            "image": {
                "type": "text",
                "image": "textures/font/ascii.png",
                "position_type": "CENTER",
                "offset_pos": "CENTER",
                "text": "is_reloading ? status : (status + ': ' + sub_status)",
                "position": { "x": "0", "y": "28" },
                "colour": "0xFF_FF_FF_FF"
            }
        },
        {
            "image": {
                "type": "text",
                "image": "textures/font/ascii.png",
                "position_type": "CENTER",
                "offset_pos": "CENTER",
                "text": "sub_status",
                "position": { "x": "0", "y": "42" },
                "colour": "0xFF_B0_B0_B0"
            }
        },
        {
            "image": {
                "type": "text",
                "image": "textures/font/ascii.png",
                "position_type": "CENTER",
                "offset_pos": "CENTER",
                "text": "(floor(percentage * 100)) + '%'",
                "position": { "x": "0", "y": "66" },
                "colour": "0xFF_FF_FF_FF"
            }
        }
    ]
}
```

### 9.3 Reusing styles

```json
{
    "schema_version": 1,
    "styles": {
        "background": {
            "image": {
                "type": "image",
                "image": "customloadingscreen:textures/generic/white.png",
                "position_type": "TOP_LEFT",
                "offset_pos": "TOP_LEFT",
                "position": {
                    "x": "0",
                    "y": "0",
                    "width": "screen_width",
                    "height": "screen_height"
                },
                "texture": { "x": "0", "y": "0", "width": "1", "height": "1" },
                "colour": "0xFF_10_10_10"
            }
        },
        "bar": {
            "image": {
                "type": "image",
                "image": "customloadingscreen:textures/generic/white.png",
                "position_type": "CENTER",
                "offset_pos": "CENTER",
                "position": {
                    "x": "percentage * 91 - 91",
                    "y": "0",
                    "width": "percentage * 182",
                    "height": "5"
                },
                "texture": { "x": "0", "y": "0", "width": "1", "height": "1" },
                "colour": "0xFF_44_AA_FF"
            }
        },
        "status": {
            "image": {
                "type": "text",
                "image": "textures/font/ascii.png",
                "position_type": "CENTER",
                "offset_pos": "CENTER",
                "text": "is_reloading ? status : (status + ': ' + sub_status)",
                "position": { "x": "0", "y": "-20" },
                "colour": "0xFF_FF_FF_FF"
            }
        }
    },
    "renders": [
        { "style": "background" },
        { "style": "bar", "image": { "colour": "0xFF_FF_88_00" } },
        { "style": "status" },
        {
            "preset": "status",
            "image": {
                "text": "(floor(percentage * 100)) + '%'",
                "position": { "x": "0", "y": "0" }
            }
        }
    ]
}
```

Notes:

- `{ "style": "bar", "image": { "colour": ... } }` deep-merges onto the style result, overriding only the colour while keeping position and texture.
- The final part reuses the `status` style but overrides `text` and `position.y`.
- `preset` is equivalent to `style`.

### 9.4 Inheriting with parent

`base.json`:

```json
{
    "schema_version": 1,
    "styles": {
        "bg": {
            "image": {
                "type": "image",
                "image": "customloadingscreen:textures/generic/white.png",
                "position_type": "TOP_LEFT",
                "offset_pos": "TOP_LEFT",
                "position": {
                    "x": "0",
                    "y": "0",
                    "width": "screen_width",
                    "height": "screen_height"
                },
                "texture": { "x": "0", "y": "0", "width": "1", "height": "1" },
                "colour": "0xFF_20_20_20"
            }
        }
    },
    "renders": [
        { "style": "bg" },
        {
            "image": {
                "type": "text",
                "image": "textures/font/ascii.png",
                "text": "'base screen'",
                "position_type": "CENTER",
                "offset_pos": "CENTER",
                "position": { "x": "0", "y": "-20" },
                "colour": "0xFF_FF_FF_FF"
            }
        }
    ]
}
```

`child.json`:

```json
{
    "schema_version": 1,
    "parent": "config:base",
    "renders": [
        {
            "style": "bg",
            "image": { "colour": "0xFF_00_00_00" }
        },
        {
            "image": {
                "type": "text",
                "image": "textures/font/ascii.png",
                "text": "'child screen'",
                "position_type": "CENTER",
                "offset_pos": "CENTER",
                "position": { "x": "0", "y": "20" },
                "colour": "0xFF_FF_88_00"
            }
        }
    ]
}
```

Set `screen_config=config:child`. The final order is: the parent's two parts (using the parent style's original colour), then the child's two parts (the first overrides the style colour to black; the second draws orange text).

Caution: if `child.json` instead wrote `"styles": { "bg": { "image": { "colour": "..." } } }`, it would **replace** the whole parent `bg` style, losing `image`, `position`, etc., and loading would fail. When reusing styles across configurations, override fields on the `renders`/`image` objects.

### 9.5 animated_mojang

```json
{
    "schema_version": 1,
    "renders": [
        {
            "image": {
                "type": "animated_mojang"
            }
        }
    ]
}
```

Save as `config/customloadingscreen/animated.json` and set `screen_config=config:animated`.

To use a custom frame sequence, add the following to `config/customloadingscreen.cfg`:

```ini
animated_mojang {
    S:custom_frame_dir=config:my_frames
    I:custom_frame_count=79
}
```

Name the frames `frame_0001.png`, `frame_0002.png`, ... and place them in `config/customloadingscreen/my_frames/`.

### 9.6 scramble_image

Put `my_logo.png` at `config/customloadingscreen/my_logo.png`.

```json
{
    "schema_version": 1,
    "renders": [
        {
            "image": {
                "type": "scramble_image",
                "image": "config:my_logo.png",
                "position_type": "CENTER",
                "offset_pos": "CENTER",
                "position": {
                    "x": "0",
                    "y": "0",
                    "width": "256",
                    "height": "64"
                },
                "scramble_mode": "tiles",
                "tile_size": "16",
                "strength": "0.6",
                "rotation": true,
                "stagger": "0.4",
                "duration": "3.16",
                "delay": "0.5",
                "fade_in": "0.3",
                "seed": 1234
            }
        }
    ]
}
```

### 9.7 slideshow

Prepare `slideshow_0.png`, `slideshow_1.png`, ... in `config/customloadingscreen/`.

```json
{
    "schema_version": 1,
    "renders": [
        {
            "image": {
                "type": "slideshow",
                "image": "config:slideshow_#.png",
                "frame": "floor(time * 2) % frame_count",
                "position_type": "CENTER",
                "offset_pos": "CENTER",
                "position": {
                    "x": "0",
                    "y": "0",
                    "width": "screen_width",
                    "height": "screen_height"
                },
                "texture": { "x": "0", "y": "0", "width": "1", "height": "1" }
            }
        }
    ]
}
```

`frame_count` is visible only inside the `frame` expression; the renderer wraps out-of-range values automatically.

### 9.8 panorama

Uses the vanilla panorama textures directly.

```json
{
    "schema_version": 1,
    "renders": [
        {
            "image": {
                "type": "panorama",
                "image": "textures/gui/title/background/panorama_x.png",
                "angle": "time * 20"
            }
        }
    ]
}
```

`_x` is replaced by `_0` through `_5`. If `angle` is omitted, the default is `time * 40`.

## 10. Complete example catalogue (52 files)

All examples live in `docs/examples/`. Preserve the directory structure when copying:

| Documentation folder | Copy to |
| --- | --- |
| `docs/examples/sample/config/` | `config/customloadingscreen/` |
| `docs/examples/sample/image/` | `config/customloadingscreen/image/` |
| `docs/examples/sample/imagemeta/` | `config/customloadingscreen/imagemeta/` |
| `docs/examples/sample/instruction/` | `config/customloadingscreen/instruction/` |
| `docs/examples/sample/action/` | `config/customloadingscreen/action/` |
| `docs/examples/builtin/config/animated_mojang.json` | `config/customloadingscreen/animated_mojang.json` (optional) |

References inside the examples have already been rewritten from `sample/...` to `config:...`, e.g. `sample/default` → `config:default` and `sample/horizontal_stripe` → `config:horizontal_stripe`. Copying one file is usually not enough; the images, parts and other configurations it references must be copied too.

### 10.1 `sample/config/` (11 files)

| File | Purpose | Notes |
| --- | --- | --- |
| `dark.json` | Assembled example: black flat background + Mojang logo + boss bar + status/percentage text. | Depends on several files in `image/`. |
| `default.json` | Default combination: panorama + horizontal dark stripe + bevel loading bar + status/sub-status/percentage. | Depends on `panorama`, `horizontal_stripe`, `loading_bar_bevel*`, `text_*`, etc. |
| `forge_duplicate.json` | Uses a `builtin/change` factory to create one title/message line per Forge progress bar. | Demonstrates `variables`, `factory_count` and `forge_progress_bar_*`. |
| `generic_error.json` | Inherits `config:default` and adds red `error_message` text. | Former automatic error template; now manual. |
| `panorama_lower.json` | Panorama + bottom dirt strip + bottom loading bar + status/sub-status/percentage/tip. | Demonstrates `BOTTOM_*` anchors, `super` and `has_tips()`. |
| `rotating_cakes.json` | Four rotating cakes + 4-wide cake strips + status/percentage. | Depends on `imagemeta/rotating_cake_*` and `instruction/*`. |
| `scrolling.json` | Scrolling status text: the factory creates lines when the status changes and fades old lines out. | Demonstrates `change`, `kept_variables` and bitwise colour math. |
| `scrolling_detailed.json` | Adds memory and timing details to the scrolling status layout. | Similar to `scrolling.json` with a denser layout. |
| `slideshow.json` | Slideshow background with crossfade + status/percentage/tip. | Demonstrates `constants`, `functions`, `random_int` and `generate_seed()`. |
| `white.json` | Light/dark switch example: background and text colours depend on `dark_mode`. | In this version `dark_mode` is always false, so the dark branch never runs. |
| `worldload.json` | World loading screen: panorama + bottom dirt strip + two bar layers + text. | Demonstrates bottom anchors and layered bars. |

### 10.2 `sample/image/` (31 files)

| File | Purpose | Notes |
| --- | --- | --- |
| `block_4_wide.json` | Base 4-block-wide strip (256×64 area). | Example of a `texture` region 4 wide and 1 high in UVs. |
| `block_4_wide_percentage.json` | 4-wide strip cropped and shifted by `percentage`. | Inherits `config:block_4_wide`. |
| `block_cake_inner_4_wide.json` | Cake-inner texture version of the 4-wide strip. | Inherits `block_4_wide_percentage`. |
| `block_cake_side_4_wide.json` | Cake-side texture version of the 4-wide strip. | Inherits `block_4_wide`. |
| `bottom_bar.json` | Bottom progress bar: white texture tinted blue, width follows `percentage`. | Commonly used bar part. |
| `cake.json` | Base cake icon part (64×64). | Parent of the four corner cake parts. |
| `cake_bottom_left.json` | Cake icon anchored bottom-left. | Inherits `cake`. |
| `cake_bottom_right.json` | Cake icon anchored bottom-right. | Inherits `cake`. |
| `cake_top_left.json` | Cake icon anchored top-left. | Inherits `cake`. |
| `cake_top_right.json` | Cake icon anchored top-right. | Inherits `cake`. |
| `dirt_background.json` | Tiled dirt background (64×16 texture scaled up). | Uses a `CENTER` anchor. |
| `flat_background.json` | Flat full-screen colour background. | Uses CLS's bundled `white.png`. |
| `horizontal_stripe.json` | Centred horizontal dark blurred stripe (height 100). | Used by `default.json`. |
| `item.json` | Base item icon template (1×1 texture, `frame: "0"`). | Contains an unsupported camel-case `shouldRender` key that has no effect. |
| `loading_bar_bevel.json` | Bevel loading-bar background, scaled up from the standard bar. | Demonstrates `"width": "super * 2"`. |
| `loading_bar_bevel_percentage.json` | Bevel loading-bar fill. | Inherits the standard fill and uses `super`. |
| `loading_bar_boss.json` | Boss-bar background style. | Inherits the standard bar and changes only the texture `y`. |
| `loading_bar_boss_percentage.json` | Boss-bar fill style. | Inherits the standard fill. |
| `loading_bar_standard.json` | Standard loading-bar background. | Uses `progress_bars.png`. |
| `loading_bar_standard_percentage.json` | Standard loading-bar fill. | Width/crop follow `percentage`. |
| `mojang_splash.json` | Mojang logo (256×256). | Uses vanilla `textures/gui/title/mojang.png`. |
| `mojang_splash_dark.json` | Dark Mojang logo. | Uses `mojang_dark.png`. |
| `panorama.json` | Panorama background part. | Minimal wrapper around `builtin/panorama`. |
| `text_generic_error.json` | Red text showing `error_message`. | Used by `generic_error.json`. |
| `text_percentage.json` | Centred percentage text. | `y=40`, black. |
| `text_percentage_scrolling.json` | Bottom-left percentage text. | Inherits `text_percentage`. |
| `text_percentage_white.json` | White percentage text. | Inherits `text_percentage`. |
| `text_status.json` | Status text: `status` while reloading, otherwise `status: sub_status`. | Black, centred. |
| `text_status_white.json` | White status text. | Inherits `text_status` and moves it up. |
| `text_sub_status.json` | Sub-status text. | Shown while reloading, empty otherwise. |
| `text_sub_status_white.json` | White sub-status text. | Inherits `text_sub_status`. |

### 10.3 `sample/imagemeta/` (4 files)

| File | Purpose | Notes |
| --- | --- | --- |
| `rotating_cake_top_left.json` | Top-left cake part with a clockwise rotation instruction. | `image` references `config:cake_top_left`. |
| `rotating_cake_top_right.json` | Top-right cake part with a counter-clockwise rotation instruction. | References `config:cake_top_right`. |
| `rotating_cake_bottom_left.json` | Bottom-left cake part with a clockwise rotation instruction. | References `config:cake_bottom_left`. |
| `rotating_cake_bottom_right.json` | Bottom-right cake part with a counter-clockwise rotation instruction. | References `config:cake_bottom_right`. |

### 10.4 `sample/instruction/` (2 files)

| File | Purpose | Notes |
| --- | --- | --- |
| `item_rotate_clockwise.json` | Rotates positively around Z by `item_rotation / 10`. | Requires the `item_rotation` variable defined in `rotating_cakes.json`. |
| `item_rotate_anti_clockwise.json` | Rotates negatively around Z. | Same requirement. |

### 10.5 `sample/action/` (1 file)

| File | Purpose | Notes |
| --- | --- | --- |
| `sound_at_end.json` | Legacy “play a sound at the end” action definition. | **Unsupported in this version**: there is no `builtin/sound` deserialiser, and a non-empty `actions` array aborts configuration loading. |

### 10.6 `sample/function/` (2 files)

| File | Purpose | Notes |
| --- | --- | --- |
| `interpolate.json` | Legacy interpolate-function description (`name`/`function`/`arguments`). | Cannot be loaded as a function. Put functions in the configuration's `functions` object using the new format. |
| `item_rotation.json` | Legacy `item_rotation` function. | Same; the modern equivalent is `"variables": { "item_rotation": "time * 50" }`. |

### 10.7 `builtin/config/` (1 file)

| File | Purpose | Notes |
| --- | --- | --- |
| `animated_mojang.json` | Complete configuration using `type: animated_mojang` (referenced through a style). | Copy to `config/customloadingscreen/animated_mojang.json` and set `screen_config=config:animated_mojang`. |

## 11. Migration and troubleshooting

### 11.1 Legacy paths no longer work

| Legacy usage | Status |
| --- | --- |
| `sample/default` | Resolves to `customloadingscreen:sample/config/default.json`; no longer shipped, so loading fails. |
| `builtin/animated_mojang` as `screen_config` | Resolves to `assets/customloadingscreen/builtin/config/animated_mojang.json`; no longer shipped. Use `config:animated` containing `type: animated_mojang` instead. |
| `builtin/sound` action | No deserialiser; a non-empty `actions` array aborts loading. |
| `sample/function/*.json` | There is no `FUNCTION` loader entry, so they cannot be referenced. |
| `builtin/image` / `builtin/text` as a string `image` | Looks for files such as `builtin/image/image.json`; put them in `type`/`parent` instead. |
| `sample/...` internal references | The examples have been rewritten to `config:...`; older files must be updated manually. |

Migration steps:

1. Copy the needed `sample/config/*.json` into `config/customloadingscreen/`.
2. Copy `sample/image/*.json` into `config/customloadingscreen/image/`.
3. Copy `sample/imagemeta/*.json` into `config/customloadingscreen/imagemeta/`.
4. Copy `sample/instruction/*.json` into `config/customloadingscreen/instruction/`.
5. Rewrite every `sample/...` reference inside the files to `config:...`.
6. Set `screen_config=config:<name>` and restart.

### 11.2 Common errors

| Message | Meaning and fix |
| --- | --- |
| `Unknown style 'x' in renders. Available styles: [...]` | A style reference does not exist. Check `styles`/`presets`; remember that a same-name style across configurations is replaced entirely. |
| `Style cycle detected while resolving 'x' in ...` | The style chain loops. Remove one `style`/`preset` reference. |
| `Missing 'width'!` / `Missing 'height'!` | A `position` or `texture` object lacks a width/height. Add an expression, or remove the whole object to use defaults. |
| `Missing element 'text'` | A text part has no `text` field. |
| `Missing element 'position'` / `'position.x'` / `'position.y'` | A text part lacks positioning; text needs at least `position.x` and `position.y`. |
| `Missing element 'colour'` | A text part has an empty colour; write `colour` explicitly. |
| `Expected either a builtin parent/type, or a known existing parent!` | An image object has neither `parent` nor `type`. |
| `'type' must be a string` | `type` is not a string. |
| `Unknown instruction type x, should be one of [...]` | The instruction `parent` is not `builtin/translate`/`scale`/`rotate`/`colour`. |
| `Invalid location 'x': the text inside it was null!` | The file is missing or empty. Check the path, namespace and `config:` prefix. |
| `Failed to read from <loc>` plus the raw JSON | JSON syntax or type error; the exception includes the file contents. |
| `Couldn't load the loading screen config 'x', using the fallback screen.` | The top-level configuration failed and CLS fell back to its simple progress screen. |
| `Failed to bake 'x', check your logs for details!` | Expression compilation failed or a required field is missing. |
| `Unable to invoke no-args constructor for class ... JsonAction` | `actions` is non-empty and unsupported; use `[]`. |
| `'visible' must be a boolean or a string expression` | `visible` is a number or an object. |
| `Invalid custom_frame_dir 'x', using the built-in Mojang frames.` | The frame directory is not a valid `ResourceLocation`; use `config:my_frames` or `modid:path`. |
| `Invalid custom_sheet 'x', using the built-in Mojang frames.` | The sprite-sheet path is invalid. |
| `Invalid custom_logo 'x' in the animated_mojang config, using the built-in frames instead.` | The custom logo path is invalid; the built-in frames are used. |
| `Failed to preload the animated Mojang logo frame ...` | A frame is missing or unreadable; check numbering and the directory. |
| `The custom splash screen failed to render; skipping the rest of the custom splash.` | Rendering threw an exception and the custom screen stopped. |
| `Failed to compile expression ...` | An undefined variable, mismatched function signature or syntax error. |

### 11.3 Restoring the vanilla loading screen

Use either:

```ini
general {
    S:screen_config=
}
```

or:

```ini
general {
    B:use_custom=false
}
```

Then restart. Pointing `screen_config` at a missing file does not silently restore vanilla; it shows the CLS simple fallback. To truly restore vanilla, clear the value or disable `use_custom`. These options only affect the startup splash; set `general.world_loading_screen=false` to also restore Forge's in-game loading screen.

### 11.4 Switching to Canoe custom frames

1. Generate the frames in `tool/`:

   ```powershell
   python generate_frames.py --text CANOE --output ..\run\config\customloadingscreen\canoe_frames
   ```

2. Confirm `frame_0001.png` through `frame_0079.png` exist (`preview.png` is not loaded).
3. Create a configuration using the animated Mojang type, for example `config/customloadingscreen/animated.json`:

   ```json
   {
       "schema_version": 1,
       "renders": [
           { "image": { "type": "animated_mojang" } }
       ]
   }
   ```

4. Set:

   ```ini
   general {
       S:screen_config=config:animated
   }

   animated_mojang {
       S:custom_frame_dir=config:canoe_frames
       I:custom_frame_count=79
   }
   ```

5. Restart. If the frame count is not 79, set `custom_frame_count` to the actual number.

Note: `tool/README.md` suggests `screen_config=builtin/animated_mojang`, which does not work in this version because no such configuration JSON is bundled. Use the `config:animated` route above.

## 12. animated_mojang animation configuration

All fields are in the `animated_mojang` category of `config/customloadingscreen.cfg`. By default CLS uses the 79 built-in Mojang frames (25 FPS, about 3.16 seconds), followed by the STUDIOS logo.

### 12.1 Playback and timing

| Field | Type | Default | Meaning |
| --- | --- | --- | --- |
| `play_sound` | boolean | `true` | Play `customloadingscreen:startup` when the animation begins. Playback is retried until the sound registry is ready. |
| `only_play_once` | boolean | `true` | When true, the full intro plays only once per game session; later loading screens show just the background, progress bar and STUDIOS. When false it does not loop within the current screen (the timeline stops on the last frame), but every new loading screen replays the intro. |
| `hold_seconds` | float | `1.5` | How long the STUDIOS logo is held after the animation; clamped to 0..5 seconds. |
| `wait_for_animation` | boolean | `false` | Keeps the loading screen visible after loading completes until the intro has played once; animated_mojang only, waits at most 20 seconds. |

Timeline (seconds):

- frame animation: `frame_count / 25`;
- then a 0.6-second lead-in to STUDIOS (fade starts at `animDuration + 0.2` and lasts 0.4 seconds);
- plus `hold_seconds`;
- plus a final 1.0-second finish delay.

### 12.2 Custom frames, sprite sheets and single images

| Field | Type | Default | Meaning |
| --- | --- | --- | --- |
| `custom_frame_dir` | string | empty | Directory of custom frames. Frames must be `frame_0001.png`, `frame_0002.png`, ... (4 digits, starting at 1). Use `config:my_frames` or `modid:textures/my_frames`. Highest priority. |
| `custom_frame_count` | integer | `0` | Number of frames in the directory or sheet, 0..512. `0` disables custom frames. |
| `custom_sheet` | string | empty | Single sprite sheet laid out left-to-right, top-to-bottom. `custom_frame_dir` takes priority. |
| `custom_sheet_columns` | integer | `1` | Sheet columns, 1..256. |
| `custom_sheet_rows` | integer | `1` | Sheet rows, 1..256. The number of frames actually played is `min(custom_frame_count, columns * rows)`. |
| `custom_logo` | string | empty | Single image that is scrambled and reassembled instead of a frame sequence. Used only when no frame directory or sheet is configured. `config:my_logo.png` or `modid:textures/...`. |
| `frame_cache_size` | integer | `16` | Number of frame textures kept in VRAM, 0..512. `0` preloads and keeps every frame (the 79 built-in frames need roughly 400 MB); smaller values save VRAM but load frames during playback. |

Priority: `custom_frame_dir` (with `custom_frame_count > 0`) → `custom_sheet` (with a valid count and grid) → `custom_logo` → the 79 built-in frames.

Built-in frames are `customloadingscreen:textures/mojang/frames/frame_0001.png` through `frame_0079.png`; the STUDIOS logo is `textures/mojang/studios.png`.

### 12.3 Single-image scramble settings (`custom_logo`)

| Field | Type | Default | Meaning |
| --- | --- | --- | --- |
| `scramble_mode` | string | `"tiles"` | `tiles` for flying/rotating blocks; `scanlines` for glitched strips. |
| `scramble_tile_size` | integer | `16` | Tile/strip size in GUI pixels, clamped to 4..64. |
| `scramble_strength` | float | `0.12` | Scatter amount, clamped to 0..2. |
| `scramble_rotation` | boolean | `false` | Random tile rotation (tiles mode only). |
| `scramble_stagger` | float | `0.25` | Spread of per-piece reassembly delays, clamped to 0..0.9. |
| `scramble_seed` | integer | `0` | Random seed, -999999..999999. |

The single-image animation duration follows the frame count: `79 / 25 ≈ 3.16` seconds. The logo aspect ratio is read from the image and limited to 75% of the screen width.

### 12.4 Colour overrides

| Field | Type | Default | Meaning |
| --- | --- | --- | --- |
| `override_colors` | boolean | `false` | When false, Mojang branding is used: brand red background `0xFFEF323D`, white progress bar/border/text. The colours below apply only when true. |
| `background` | hex string | `14181C` | Background colour (6-digit RGB or 8-digit ARGB). |
| `bar` | hex string | `E22837` | Progress-bar fill colour. |
| `bar_background` | hex string | `14181C` | Progress-bar background colour. |
| `border` | hex string | `3A3336` | Progress-bar border colour. |
| `logo` | hex string | `FFFFFF` | Tint of the Mojang logo. |
| `studios` | hex string | `FFFFFF` | Tint of the STUDIOS logo. |

Colour parsing accepts an optional `#`; 6 digits get an `FF` alpha; 8 digits are ARGB; invalid values log a warning and use the default. These custom colours take effect only when `override_colors=true`.

### 12.5 Drawing details of the built-in animation

- The progress bar is centred horizontally, about `min(screen_width * 0.75, screen_height)` wide, at roughly 83.25% of the screen height.
- Progress is smoothed with `smoothed = smoothed * 0.95 + percentage * 0.05` to avoid jumps.
- Frames are preloaded at up to 3 frames every 50 ms; until preloading finishes, only the background and progress bar are drawn.
- With `frame_cache_size > 0`, a sliding window preloads `max(2, cache/4)` frames ahead and evicts old ones.
- The logo area is `min(screen_width * 0.75, screen_height) * 0.24` high, centred horizontally and slightly above centre to leave room for the progress bar.
- The STUDIOS logo is drawn below the logo at 30% of its height.

All of this is implemented by `BakedMojangRender`; there are no per-frame JSON fields.

## 13. Pre-loading animation (`animation`)

`animation` is an optional pre-loading stage: before the CLS loading screen appears, a numbered-frame animation (like the SplashAnimation mod) plays full-screen, fades out, and then the normal CLS screen continues. It is completely independent of the JSON configuration and needs no coremod.

### 13.1 Configuration

Every option lives in the `animation` category of `config/customloadingscreen.cfg`; there is no separate config file:

```ini
animation {
    S:frame_dir=animation
    F:frame_delay=0.04
    F:fade_out=1.0
    B:scale_up=false
    B:scale_down=true
    B:filter=true
    S:background=000000
}
```

| Option | Default | Meaning |
| --- | --- | --- |
| `frame_dir` | empty | Frame directory. A **filesystem path** relative to the game working directory (the `run/` folder in a dev workspace); absolute paths work too. It is not a `ResourceLocation`, so `config:` / `modid:` prefixes are not supported. Empty disables the animation. |
| `frame_delay` | `0.04` | Time each frame is shown, in seconds (`0.005` to `1.0`); `0.04` is roughly 25 fps. |
| `fade_out` | `1.0` | Fade-out duration for the last frame in seconds; `0` switches immediately. |
| `scale_up` | `false` | Allow scaling up when the screen is bigger than the frames. |
| `scale_down` | `true` | Allow scaling down when the screen is smaller than the frames. |
| `filter` | `true` | Linear filtering while scaling; `false` uses nearest neighbour (sharper for pixel art). |
| `background` | `000000` | Solid background colour behind the animation, hex RGB, with or without `#`. |

### 13.2 Frame files

- Images are sorted by the first run of digits in the file name, so `000.png`, `0001.png` and `frame_0001.png` all work.
- Files without digits are ignored; a missing or empty directory disables the animation.
- Keep all frames the same size; the first frame defines the texture size and the scaling base.

### 13.3 Playback

1. While the animation is active, every splash frame is drawn by it; the CLS JSON screen is not drawn at the same time.
2. The current frame is `elapsed / frame_delay`; after the last frame it fades out over `fade_out`.
3. Once the fade completes, the normal CLS loading screen (or Forge's original screen) continues.
4. If mod loading finishes before the animation ends, the loading thread waits for it (at most 20 seconds), then the progress bar fills to 100% before the game opens, so the intro is never cut off.
5. If the first frame cannot be read or the image exceeds the GPU's maximum texture size, a warning is logged and the animation is skipped.

### 13.4 Implementation notes

- Implemented by `SplashAnimationStage` inside CLS's existing splash loop; Forge's `SplashProgress` is not replaced.
- One reusable GL texture (padded to the next power of two) is updated per frame with `glTexSubImage2D`.
- A daemon thread pre-reads PNGs into a bounded queue at `frame_delay`, so disk I/O never blocks rendering.
- Restart the game after changing the configuration or the frame files.
