# CustomLoadingScreen JSON 配置文档

本文档说明 1.12.2 版本 CustomLoadingScreen（CLS）的 JSON 配置格式。英文版见 [JSON_CONFIG_EN.md](JSON_CONFIG_EN.md)。

> 从本版本开始，CLS 不再在 jar 内附带示例模板，也不在首次启动时生成 `example.json`。
> 默认 `screen_config` 为空，此时直接使用 Forge 原版加载界面。示例已迁移到 [docs/examples](examples)。

## 1. 快速开始

1. 在 `config/customloadingscreen/` 下新建一个 JSON 文件，例如 `my_screen.json`。
2. 打开 `config/customloadingscreen.cfg`，把 `general.screen_config` 改成 `config/my_screen`。
3. 重启游戏。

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

- JSON 文本会被缓存，修改后必须重启游戏才生效。
- `screen_config` 留空 = 不接管加载界面，显示 Forge 原版画面。
- 配置写错或文件不存在时，CLS 会记录日志并退回简单进度界面。

## 2. 文件位置与路径规则

JSON 名字最后都会转成 `ResourceLocation` 并补上 `.json`。规则如下：

| 写法 | 解析到的文件 |
| --- | --- |
| `config:my_screen` 或 `config/my_screen` | `config/customloadingscreen/my_screen.json`（配置） |
| `config:my_image`（作为图片引用） | `config/customloadingscreen/image/my_image.json` |
| `config:my_part`（作为渲染部件引用） | `config/customloadingscreen/imagemeta/my_part.json`，找不到时回退到 `image/my_part.json` |
| `config:my_instruction` | `config/customloadingscreen/instruction/my_instruction.json` |
| `builtin/image` 等 | Java 内置渲染类型，不读取 JSON 文件 |
| `sample/default` | 旧的内置示例路径，已移除，不再可用 |
| `modid:path` | 使用指定命名空间的资源包路径 |

图片文件本身同样支持 `config:` 前缀，例如 `"image": "config:my_background.png"` 会读取 `config/customloadingscreen/my_background.png`。

## 3. schema v1 字段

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

| 字段 | 说明 |
| --- | --- |
| `schema_version` | 当前为 `1`。更高版本只警告，不会拒绝加载 |
| `parent` | 继承另一个配置，可以是字符串或内联对象。字符串形式最常用 |
| `styles` / `presets` | 命名样式表，`presets` 与 `styles` 等价，同名时 `presets` 覆盖 `styles` |
| `renders` | 渲染部件数组，每个元素是一个部件对象，或引用部件/图片的字符串 |
| `functions` | `名字` → 表达式，用于自定义函数，例如 `"f(float x)": "x * 2"` |
| `variables` / `constants` | 自定义变量与常量 |
| `actions` / `factories` | 进阶功能，分别对应动作与工厂 |

### 统一简写

以下字段可以在部件或图片对象里直接使用：

| 简写 | 等价写法 |
| --- | --- |
| `color` | `colour` |
| 顶层 `x` / `y` / `width` / `height` | `position: { x, y, width, height }` |
| `visible` | `should_render` |
| `style` / `preset` | 引用 `styles` / `presets` 中的命名样式 |

顶层位置简写缺省时：`x`/`y` 补 `0`，`width` 补 `screen_width`，`height` 补 `screen_height`。

## 4. 继承与样式

### 配置继承

```json
{
    "parent": "config:base",
    "renders": [
        { "image": { "type": "text", "text": "loading...", "colour": "0xFF_FF_FF_FF" } }
    ]
}
```

- 父子数组会拼接：先父配置的 `renders`，再子配置的 `renders`。
- 子配置同名样式覆盖父配置样式。
- 父配置的部件在父配置解析时就已构造完成，子配置覆盖样式不会回头影响它们。

### 命名样式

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

- 样式可以继续引用其他样式，支持链式合并。
- 循环引用会抛出 `Style cycle detected`。
- 引用不存在的样式会报错并列出可用样式名。
- 合并是深合并：对象逐字段合并，数组与普通值整体覆盖。

## 5. 内置渲染类型

在图片对象里通过 `type` 或 `parent` 引用：

| 类型 | 说明 | 常用字段 |
| --- | --- | --- |
| `text` | 文本 | `text`、`scale`、`colour`、`position`、`position_type`、`offset_pos` |
| `image` | 静态图片 | `image`、`texture`、`colour`、`position` |
| `slideshow` | 序列帧 | `image`（用 `#` 表示序号）、`frame`、`texture` |
| `panorama` | 全景背景 | `image`（`panorama_x.png`）、`angle` |
| `animated_mojang` | 动画 Mojang 标志 | 参数在 `.cfg` 的 `animated_mojang` 分类 |
| `scramble_image` | 图片乱码重组 | `image`、`scramble_mode`、`tile_size`、`strength`、`rotation`、`stagger`、`duration`、`delay`、`fade_in`、`seed` |

- `type` 支持简写：`animated_mojang`、`scramble` 会自动补成 `builtin/...`，其他名字补成 `builtin/<type>`。
- `builtin/animated_mojang` 作为配置文件已经不再内置；需要在配置里直接写 `"type": "animated_mojang"`。

## 6. 常用对象字段

### 部件（renders 元素）

| 字段 | 说明 |
| --- | --- |
| `image` | 图片对象，或字符串引用 |
| `instructions` | 渲染前后的指令数组 |
| `should_render` / `visible` | 布尔或表达式，决定本部件是否绘制 |
| `style` / `preset` | 引用命名样式 |

### 图片对象

| 字段 | 说明 |
| --- | --- |
| `type` / `parent` | 内置类型或父图片 |
| `image` | 纹理路径 |
| `colour` / `color` | ARGB 颜色表达式 |
| `position_type` | 锚点，例如 `CENTER`、`TOP_LEFT` |
| `offset_pos` | 偏移锚点 |
| `position` | `{ x, y, width, height }` |
| `texture` | 纹理裁剪区域 `{ x, y, width, height }` |

### 文本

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

### 动画 Mojang 标志

```json
{
    "renders": [
        { "image": { "type": "animated_mojang" } }
    ]
}
```

## 7. 表达式与变量

字段值可以是数字、布尔、字符串，也可以是 BuildCraft 表达式。常用变量：

| 变量 | 说明 |
| --- | --- |
| `time` | 加载已进行的秒数 |
| `percentage` | 当前进度，`0` 到 `1` |
| `screen_width` / `screen_height` | 屏幕尺寸 |
| `status` / `sub_status` | 当前加载状态文本 |
| `is_reloading` | 是否在重载资源 |
| `elem_width` / `elem_height` | 当前元素尺寸 |
| `text` | 文本渲染时的当前文本 |
| `memory_total` / `memory_used` / `memory_free` / `memory_max` | 内存信息（MB） |

自定义函数：

```json
{
    "functions": {
        "double(double x)": "x * 2",
        "fade(float t)": "min(1, t / 3)"
    }
}
```

## 8. 从示例迁移

所有原有内置示例已迁移到 [docs/examples](examples)，共 52 个文件。目录对应关系：

| 文档目录 | 复制到 |
| --- | --- |
| `docs/examples/sample/config/` | `config/customloadingscreen/` |
| `docs/examples/sample/image/` | `config/customloadingscreen/image/` |
| `docs/examples/sample/imagemeta/` | `config/customloadingscreen/imagemeta/` |
| `docs/examples/sample/instruction/` | `config/customloadingscreen/instruction/` |
| `docs/examples/sample/action/` | `config/customloadingscreen/action/` |
| `docs/examples/builtin/config/animated_mojang.json` | `config/customloadingscreen/animated_mojang.json`（可选） |

示例内部原本的 `sample/...` 引用已经统一改成 `config:...`。例如：

- `sample/default` → `config:default`
- `sample/horizontal_stripe` → `config:horizontal_stripe`

复制完成后，设置：

```ini
general {
    S:screen_config=config:default
}
```

注意：只复制单个配置文件通常不够，它引用的图片和其他配置也要一起复制。

## 9. 回退行为

| 情况 | 结果 |
| --- | --- |
| `screen_config` 为空 | Forge 原版加载界面 |
| `use_custom=false` | Forge 原版加载界面 |
| `screen_config=builtin/random` 且 `random_configs` 为空 | Forge 原版加载界面 |
| 指定的配置不存在或解析失败 | 记录日志，显示 CLS 简单进度回退界面 |
| 烘焙表达式失败 | 记录日志，显示 CLS 简单进度回退界面 |

旧的 `sample/generic_error` 兜底模板已移除，不会再自动加载。
