# CustomLoadingScreen JSON 配置参考（Minecraft 1.12.2）

本文是 CustomLoadingScreen（以下简称 CLS）JSON 加载界面的完整参考手册，覆盖配置解析、路径规则、继承与样式、所有渲染组件、表达式变量、指令、工厂、动画配置、示例清单和排错。英文版见 [JSON_CONFIG_EN.md](JSON_CONFIG_EN.md)。

> 重要前提（与当前版本一致）：
> - 默认 `general.screen_config` 为空，`general.use_custom=true`，此时 CLS 不接管加载界面，直接使用 Forge 原版加载画面。
> - 进入世界时的加载界面由 `general.world_loading_screen` 控制（默认开启，显示内置地形截图背景）。
> - jar 内不再附带任何配置模板；所有示例只存在于 [docs/examples](examples)，需要手动复制到 `config/customloadingscreen/` 才能使用。
> - JSON 文本在启动时读取并缓存，修改文件后必须重启游戏。

## 目录

1. [运行机制与默认行为](#1-运行机制与默认行为)
2. [配置名到 ResourceLocation 的解析规则](#2-配置名到-resourcelocation-的解析规则)
3. [顶层字段完整参考](#3-顶层字段完整参考)
4. [继承、样式与 presets](#4-继承样式与-presets)
5. [渲染组件字段完整参考](#5-渲染组件字段完整参考)
6. [内置类型映射](#6-内置类型映射)
7. [表达式系统：变量、函数、常量](#7-表达式系统变量函数常量)
8. [instructions、actions 与 factories](#8-instructionsactions-与-factories)
9. [完整可运行示例](#9-完整可运行示例)
10. [示例目录完整清单（52 个文件）](#10-示例目录完整清单52-个文件)
11. [迁移与排错](#11-迁移与排错)
12. [animated_mojang 动画配置](#12-animated_mojang-动画配置)
13. [启动前置动画（animation）](#13-启动前置动画animation)

## 1. 运行机制与默认行为

### 1.1 配置文件与开关

CLS 的运行时选项位于 `config/customloadingscreen.cfg`（Forge 配置格式）。

| 选项 | 默认值 | 作用 |
| --- | --- | --- |
| `general.use_custom` | `true` | 是否允许 CLS 接管加载界面。设为 `false` 时始终使用 Forge 原版加载界面。 |
| `general.screen_config` | 空字符串 | 要加载的配置名。为空时使用 Forge 原版加载界面。 |
| `general.world_loading_screen` | `true` | 进入世界（`Loading world`、`Downloading terrain`）时是否使用内置的地形截图背景加载界面。 |
| `general.world_loading_background` | `customloadingscreen:textures/loading/backgrounds/#.jpg` | 世界加载背景的图片路径。`#` 会被替换为 `1`、`2`、`3`…，遇到第一张缺失图片就停止；不含 `#` 时只显示一张图。 |
| `general.random_configs` | 空数组 | 当 `screen_config=builtin/random` 时，每次启动从中随机选择一个配置名。数组元素按原样使用，本地文件需要写成 `config:xxx`。 |
| `general.smooth_init` | `true` | 在每个 mod 加载阶段短暂休眠，便于依赖完整加载阶段的配置工作。 |
| `general.fps_limit` | `75` | 自定义加载界面的目标帧率，允许 `2` 到 `300`。 |
| `general.use_frame` | `false` | 是否额外开启独立的帧窗口（FrameDisplayer），与 JSON 配置无关。 |
| `performance.texture_clear_interval` | `10` | 纹理在多少秒未使用后被释放；`0` 表示不释放。只影响纹理，不影响 JSON 文本。 |
| `debug.resource_loading` | `false` | 输出资源和 `config:` 文件查找日志，排错时很有用。 |
| `animation.frame_dir` | 空字符串 | 启动前置动画的帧目录（文件系统路径，相对游戏目录）。为空表示不播放动画，详见第 13 节。 |
| `animation.frame_delay` | `0.04` | 每帧显示时间（秒），`0.005` 到 `1.0`。 |
| `animation.fade_out` | `1.0` | 最后一帧淡出时长（秒），`0` 表示直接消失。 |
| `animation.scale_up` | `false` | 屏幕比帧大时是否允许放大。 |
| `animation.scale_down` | `true` | 屏幕比帧小时是否允许缩小。 |
| `animation.filter` | `true` | 缩放时使用线性过滤（否则最近邻）。 |
| `animation.background` | `000000` | 动画背景色，十六进制 RGB。 |

`screen_config` 的特殊值：

| 值 | 行为 |
| --- | --- |
| 空字符串 | `useVanillaSplash()` 返回 true，Forge 原版加载画面。 |
| `builtin/random` | 从 `random_configs` 随机取一个；数组为空时等同于空字符串，即原版画面。 |
| 其他值 | 按第 2 节的规则解析为 `ResourceLocation` 并加载 JSON。 |

世界加载界面（进入世界时）的默认背景是 jar 内的 34 张截图。换成自己的图片有两种方式，帧序号都从 `1` 开始，遇到第一张缺失图片就停止扫描：

- 资源包：图片放到 `assets/<命名空间>/textures/...`，把 `world_loading_background` 设为 `<命名空间>:textures/...#.png`。
- 本地文件：把 `1.png`、`2.png`、`3.png`… 放到 `config/customloadingscreen/backgrounds/`，把 `world_loading_background` 设为 `config:backgrounds/#.png`。

例如：

```ini
general {
    S:world_loading_background=config:backgrounds/#.png
}
```

设置 `general.world_loading_screen=false` 可以完全关闭这个世界加载界面，恢复 Forge 原版。

### 1.2 启动流程

1. Coremod（`ClsTransformer`）转换 Forge 的 `SplashProgress`：原来的 `SplashProgress$3.run()` 被完整保留并重命名为 `runOriginal()`，生成的新 `run()` 通过 `MainSplashRenderer.useOriginalSplash()` 分发：
   - 需要原版界面时调用 `runOriginal()`；
   - 否则调用 CLS 的 `runCustom()`，最终进入 `MainSplashRenderer.run()`。
2. 在 `FMLConstructionEvent` 阶段执行 `MainSplashRenderer.onReachConstruct()`，此时调用 `ClsManager.load()` 读取并烘焙配置。
3. 如果有 `animation.frame_dir` 帧动画，先完整播放该动画（见第 13 节）；否则启动最初约 2.5 秒绘制 Forge 自带的 Mojang 标志，之后才切换到自定义画面或 CLS 简单回退画面。
4. 每帧由 `MinecraftDisplayerRenderer.render()`：
   - 更新 `time`、`percentage`、`status`、`sub_status`、`is_reloading`、屏幕尺寸和 Forge 进度条变量；
   - 按数组顺序绘制 `renders`；
   - 依次 tick `factories` 与 `actions`；
   - 最后处理纹理缓存。

### 1.3 JSON 缓存与生效时机

`ConfigManager` 用静态 `Map<ResourceLocation, String>` 缓存读取成功的 JSON 文本：

- 同一个 `ResourceLocation` 在一次游戏进程中只会成功读取一次；
- 资源包重载（`F5`/`/reload`）不会重新读取 JSON；
- 读取失败的位置会进入 `failedCache`，下次查询会重试，但加载流程本身只在启动阶段执行一次；
- 因此修改 JSON 后必须重启游戏；修改纹理则可能受纹理缓存和 `texture_clear_interval` 影响。

### 1.4 默认行为与回退

| 情况 | 结果 |
| --- | --- |
| `screen_config` 为空 | Forge 原版加载画面。 |
| `use_custom=false` | 无论 `screen_config` 是什么，都使用 Forge 原版加载画面。 |
| `screen_config=builtin/random` 且 `random_configs` 为空 | Forge 原版加载画面。 |
| 配置 JSON 不存在、读取为空、JSON 语法错误或顶层结构错误 | 记录警告，`ClsManager.load()` 返回 false，显示 CLS 内置的简单进度回退画面（黑字、状态、Forge 进度条和内存信息）。 |
| 表达式烘焙失败（如变量未定义、类型不匹配，或缺少 `text`/`position`/`colour`） | 同样记录警告并显示简单回退画面。 |
| 自定义画面在渲染过程中抛出异常 | 记录一次警告，停止后续自定义渲染并继续启动流程。 |
| 配置存在但 `renders` 缺失 | 烘焙阶段抛出 `NullPointerException`，被启动流程捕获，显示简单回退画面。 |

首次启动时唯一会被创建的是：

- `config/customloadingscreen/` 目录；
- `config/customloadingscreen_tips.txt`（由提示系统创建的空文件）。

启动时不会再自动加载 `sample/generic_error` 作为错误兜底模板。

### 1.5 本地 config 目录与资源包的优先级

- JSON 配置：`config:` 命名空间只从本地 `config/customloadingscreen/` 读取，**不会**回退到资源包。其他命名空间（如 `customloadingscreen:`、`mymod:`）只从资源管理器（资源包/jar 的 `assets/`）读取。
- 纹理：`config:` 命名空间的纹理先查本地文件 `config/customloadingscreen/<path>`；本地不存在时，`TextureLoader` 会继续用资源管理器查找同名 `config:<path>` 资源（即 `assets/config/<path>`）。
- 因此 JSON 的“同名覆盖”只发生在同一套查找路径内；本地 JSON 与资源包 JSON 使用不同命名空间，互不覆盖。若希望资源包提供配置，请使用 `modid:name`，不要使用 `config:`。

## 2. 配置名到 ResourceLocation 的解析规则

### 2.1 类型前缀

`ConfigManager.EType` 定义了六种可加载对象，每种都有自己的资源目录前缀：

| EType | Java 类型 | 路径前缀 `resourceBase` | 用途 |
| --- | --- | --- | --- |
| `CONFIG` | `JsonConfig` | `config` | 顶层加载界面配置 |
| `RENDERING_PART` | `JsonRenderingPart` | `imagemeta` | `renders` 中的部件元数据 |
| `IMAGE` | `JsonRender` | `image` | 图片/文本/幻灯片等渲染对象 |
| `INSTRUCTION` | `JsonInsn` | `instruction` | OpenGL 变换指令 |
| `FACTORY` | `JsonFactory` | `factory` | 动态创建部件的工厂 |
| `ACTION` | `JsonAction` | `action` | 动作（当前版本不支持，见第 8 节） |

只有 `RENDERING_PART` 的 `hasDefault()` 为 true：当 `imagemeta/<name>.json` 不存在时，会尝试把同名 `image/<name>.json` 当作默认部件的图片。

### 2.2 解析算法

所有名字最终都会转成 `ResourceLocation`，并**无条件**追加 `.json`（图片/纹理路径除外，它们不经过这个函数）。

1. 默认命名空间为 `customloadingscreen`。
2. 若名字中第一个冒号出现在第一个斜杠之前（或没有斜杠），冒号前是命名空间：
   - 命名空间为 `config` 且类型为 `CONFIG`：路径 = 冒号后的部分，**不加** `config` 前缀；
   - 其他情况：路径 = `resourceBase + "/" + 冒号后的部分`。
3. 若没有命名空间：
   - 以 `builtin/` 开头：路径 = `builtin/<resourceBase>/<剩余部分>`；
   - 以 `sample/` 开头：路径 = `sample/<resourceBase>/<剩余部分>`；
   - 以 `config/` 开头：命名空间改为 `config`；`CONFIG` 去掉 `config/` 后直接作为路径，其他类型加 `resourceBase/` 前缀；
   - 其他：路径 = `<resourceBase>/<名字>`。

### 2.3 各类对象的解析对照

#### 顶层配置（`screen_config`、`parent`、字符串形式的配置引用）

| 写法 | ResourceLocation | 实际文件 |
| --- | --- | --- |
| `config:my_screen` | `config:my_screen.json` | `config/customloadingscreen/my_screen.json` |
| `config/my_screen` | `config:my_screen.json` | `config/customloadingscreen/my_screen.json` |
| `config:sub/dir/screen` | `config:sub/dir/screen.json` | `config/customloadingscreen/sub/dir/screen.json` |
| `my_screen` | `customloadingscreen:config/my_screen.json` | 资源包 `assets/customloadingscreen/config/my_screen.json` |
| `builtin/foo` | `customloadingscreen:builtin/config/foo.json` | 资源包 `assets/customloadingscreen/builtin/config/foo.json` |
| `sample/foo` | `customloadingscreen:sample/config/foo.json` | 旧内置路径，当前 jar 不提供，通常会失败 |
| `mymod:foo` | `mymod:config/foo.json` | 资源包 `assets/mymod/config/foo.json` |
| `mymod:sub/foo` | `mymod:config/sub/foo.json` | 资源包 `assets/mymod/config/sub/foo.json` |

#### 渲染部件（`renders` 中的字符串）

| 写法 | 查找顺序 |
| --- | --- |
| `config:part` / `config/part` | `config/customloadingscreen/imagemeta/part.json`，不存在则尝试 `config/customloadingscreen/image/part.json` 并自动包装成默认部件。 |
| `part` | `customloadingscreen:imagemeta/part.json`（资源包），同样有图片回退。 |
| `mymod:part` | `mymod:imagemeta/part.json`，同样有图片回退。 |
| `sample/part` | `customloadingscreen:sample/imagemeta/part.json`，当前不存在。 |

若 `imagemeta` 与 `image` 都不存在，抛出 `JsonSyntaxException: Invalid location ...`，配置加载失败。

#### 图片（部件中的字符串 `image`、`parent` 引用）

| 写法 | ResourceLocation |
| --- | --- |
| `config:img` | `config:image/img.json`（本地 `config/customloadingscreen/image/img.json`） |
| `config/img` | `config:image/img.json` |
| `img` | `customloadingscreen:image/img.json` |
| `mymod:img` | `mymod:image/img.json` |
| `builtin/image` 等 | **不能**作为字符串图片引用；内置类型只能写在 `type`/`parent` 字段中，由 `ImageDeserialiser` 直接识别。字符串形式会去找 `customloadingscreen:builtin/image/image.json` 之类的文件，必然失败。 |

#### 指令、工厂、动作

| 类型 | `config:name` 解析到 |
| --- | --- |
| `INSTRUCTION` | `config/customloadingscreen/instruction/name.json` |
| `FACTORY` | `config/customloadingscreen/factory/name.json` |
| `ACTION` | `config/customloadingscreen/action/name.json`（当前无法反序列化，见第 8 节） |

`builtin/rotate` 等指令名只用于指令对象的 `parent` 字段；作为字符串引用会去找 `builtin/instruction/rotate.json`，不存在。

### 2.4 纹理路径是另一套规则

`image` 字符串和指令/表达式里的纹理路径直接交给 `new ResourceLocation(...)`，不追加 `.json`，也不加类型前缀：

| 写法 | 实际查找 |
| --- | --- |
| `config:my_background.png` | `config/customloadingscreen/my_background.png`，找不到时再查资源包 `assets/config/my_background.png` |
| `textures/blocks/dirt.png` | `minecraft:textures/blocks/dirt.png` |
| `customloadingscreen:textures/generic/white.png` | CLS jar 内自带纹理 |
| `mymod:textures/gui/foo.png` | `assets/mymod/textures/gui/foo.png` |
| `config/my_background.png`（斜杠） | 错误写法，会变成 `minecraft:config/my_background.png`；本地纹理必须使用 `config:` 冒号。 |

## 3. 顶层字段完整参考

一个配置文件是一个 JSON 对象；也可以是字符串（表示直接引用另一个配置）。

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

| 字段 | 类型 | 默认值 | 合并/覆盖语义 | 错误行为 |
| --- | --- | --- | --- | --- |
| `schema_version` | 数字 | 无（不检查） | 每个文件独立检查，不继承。 | 非数字报 `'schema_version' must be a number`；`< 1` 报 `Unsupported schema_version`；`> 1` 只警告并继续。 |
| `parent` | 字符串或对象 | 无 | 父配置先解析；数组字段拼接，样式表合并（见第 4 节）。 | 父配置解析失败会直接向上抛出；父链循环没有检测，可能导致栈溢出。 |
| `renders` | 数组 | **必须有父配置或自行提供** | 父数组在前，子数组在后。空数组不会清空父数组。 | 既没有 `renders` 也没有父配置时会在烘焙阶段 `NullPointerException`；不是数组会报 JSON 语法错误。 |
| `styles` | 对象 | `{}` | 父样式先复制，再写入子样式；同名子样式**整体替换**父样式。 | 不是对象报 `'styles' must be an object of style names to style objects`；样式值不是对象报 `Style 'x' in 'styles' must be an object`。 |
| `presets` | 对象 | `{}` | 与 `styles` 完全等价；先应用 `styles`，再应用 `presets`，同名时 `presets` 覆盖 `styles`。 | 同上，错误信息中的键名为 `presets`。 |
| `functions` | 对象 | `{}` | 父函数在前，子函数在后；同名后定义覆盖先定义。 | 不是对象时只警告 `Ignoring a legacy 'functions' array...` 并忽略；值是对象/数组会在 `getAsString()` 处失败。 |
| `variables` | 对象 | `{}` | 父数组在前，子数组在后；同名变量在表达式上下文中后写入者生效。 | 不是对象会在 `getAsJsonObject()` 处失败；值必须是字符串/数字/布尔。 |
| `constants` | 对象 | `{}` | 与 `variables` 相同的数组拼接规则；常量在函数和变量之前烘焙。 | 同上。 |
| `actions` | 数组 | `[]` | 父数组在前，子数组在后。 | **当前版本不支持非空数组**：没有注册 `JsonAction` 的反序列化器，抽象类无法实例化，配置加载失败。空数组可以保留。 |
| `factories` | 数组 | `[]` | 父数组在前，子数组在后。 | 元素必须是对象或字符串；对象必须含 `parent`。 |

补充说明：

- `functions`、`factories`、`actions` 在旧示例里常写成空数组，仍然能加载；其中 `functions` 数组会触发一条警告并被忽略。
- `variables`/`constants` 的值虽然通常写成字符串表达式，但写成数字或布尔也可以（会被转换成字符串再编译）。
- `schema_version` 当前只支持 `1`。

## 4. 继承、样式与 presets

### 4.1 配置继承（`parent`）

`parent` 可以是：

```json
{ "parent": "config:base", "renders": [] }
```

也可以是内联对象：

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

继承规则：

- `renders`、`functions`、`factories`、`actions`、`constants`、`variables` 都是**数组拼接**：先父后子。子配置写空数组不会清除父内容。
- `styles`/`presets` 先复制父样式表，再写入子样式；同名样式由子配置**整体替换**，不是深合并。若只想改一个字段，应在 `renders` 的具体部件/图片上覆盖，或复制完整样式。
- 父配置的部件在父配置解析时就已经解析完样式并构造完成；子配置覆盖同名样式**不会**回头改变父配置已经生成的部件。
- 样式表本身会继续传给子配置使用，因此子配置的 `renders` 可以引用父配置里定义的样式名。
- 图片对象也有自己的 `parent`（父图片/内置类型），与配置的 `parent` 是两件事。
- 配置 `parent` 的循环引用没有检测；互相引用会导致递归解析直至栈溢出。

### 4.2 命名样式与样式链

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

- 部件和图片都可以写 `style` 或 `preset`，二者等价；同时出现时 `style` 优先。
- 样式对象本身也可以写 `style`/`preset`，形成样式链。解析器会递归解析父样式，再做深合并。
- 合并规则：对象逐字段递归合并；数组、字符串、数字、布尔整体覆盖。
- 样式解析完成后，`style`/`preset` 键会从结果中移除。
- 循环引用抛出 `Style cycle detected while resolving 'x' in ...`。
- 引用不存在的样式抛出 `Unknown style 'x' in .... Available styles: [...]`，并列出当前可用样式名。
- 样式只在 `renders` 部件对象和部件内的 `image` 对象上解析；`texture`、`position` 等嵌套对象内部不解析样式。

### 4.3 便捷写法（在样式解析之后统一转换）

| 便捷写法 | 等价写法 | 作用范围 |
| --- | --- | --- |
| `color` | `colour` | 图片对象；只有缺少 `colour` 时才复制。 |
| 顶层 `x`/`y`/`width`/`height` | `position: { x, y, width, height }` | 图片对象；只要出现任意一个，就生成 `position` 并删除这四个键。缺省值：`x`/`y` = `"0"`，`width` = `"screen_width"`，`height` = `"screen_height"`。 |
| `visible` | `should_render` | 部件对象；只有缺少 `should_render` 时才复制。`visible` 必须是布尔或字符串表达式。 |
| `style` / `preset` | 引用命名样式 | 部件和图片对象。 |

注意：扁平位置简写只在整个 `position` 缺失时生效；如果同时写了 `position` 和顶层 `x`，顶层 `x` 会被忽略（不会被删除或合并）。

## 5. 渲染组件字段完整参考

### 5.1 渲染部件（`renders` 的元素）

元素可以是对象或字符串。字符串按第 2.3 节作为渲染部件引用加载。

| 字段 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `parent` | 字符串或对象 | 无 | 父部件。字符串引用另一个部件；对象是内联父部件。子部件继承父部件的 `image`、`instructions` 和 `should_render`。 |
| `image` | 对象或字符串 | 父部件的 `image` | 图片对象。字符串形式按图片引用加载。 |
| `instructions` | 数组 | `[]` | 指令数组；父指令在前，子指令在后。元素可以是对象或字符串引用。 |
| `should_render` / `visible` | 布尔或表达式字符串 | `"true"` | 为 false 时跳过整个部件（不绘制，也不执行其指令）。 |
| `style` / `preset` | 字符串 | 无 | 引用命名样式。 |

部件没有 `name`、`id` 或 `enabled` 字段；控制显隐请用 `should_render`。

### 5.2 通用图片对象（`JsonRender`）

所有渲染类型的基类字段。

| 字段 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `parent` / `type` | 字符串 | 无 | 父图片或内置类型。`parent` 优先；两者都没有时抛 `Expected either a builtin parent/type, or a known existing parent!`。 |
| `image` | 字符串 | `"missingno"` | 纹理路径或字体路径。文本类型中它是字体纹理，`missingno` 表示默认 ASCII 字体。 |
| `colour` / `color` | 表达式字符串/数字 | `"0xFFFFFFFF"` | ARGB 颜色。图片/文本/幻灯片会使用；全景、Mojang 动画和 scramble 忽略。 |
| `style` / `preset` | 字符串 | 无 | 命名样式引用。 |

### 5.3 带定位的图片（`JsonRenderPositioned`）

`text`、`image`、`slideshow`、`scramble_image` 都继承这些字段。

| 字段 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `position_type` | `EPosition` 名称 | `CENTER` | 元素锚点，决定基准坐标在屏幕的哪个位置。 |
| `offset_pos` | `EPosition` 名称 | `CENTER` | 元素自身尺寸的偏移方式；使用 `elem_width`/`elem_height`。 |
| `position` | 对象 | 见各类型 | `{ "x", "y", "width", "height" }`，值都是表达式。 |

`EPosition` 的全部取值：

| 值 | 水平 | 垂直 |
| --- | --- | --- |
| `TOP_LEFT` | 左 | 上 |
| `TOP_CENTER` | 中 | 上 |
| `TOP_RIGHT` | 右 | 上 |
| `CENTER_LEFT` | 左 | 中 |
| `CENTER` | 中 | 中 |
| `CENTER_RIGHT` | 右 | 中 |
| `BOTTOM_LEFT` | 左 | 下 |
| `BOTTOM_CENTER` | 中 | 下 |
| `BOTTOM_RIGHT` | 右 | 下 |

自动平移公式（`position_type` 使用屏幕宽高，`offset_pos` 使用元素宽高）：

- `x = -1`（左）：直接使用 `position.x`；`offset` 为 0。
- `x = 0`（中）：`screen_width / 2 + position.x`；`offset` 为 `-elem_width / 2`。
- `x = 1`（右）：`screen_width + position.x`；`offset` 为 `-elem_width`。
- 垂直方向同理。

最终绘制原点 = 锚点 + 偏移，`position.x`/`position.y` 在此基础上继续平移。部件矩阵在绘制后恢复，不会影响其他部件。

### 5.4 `Area` 与缺省值

`position` 和 `texture` 都使用 `Area`。

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `x` | 表达式字符串/数字 | 缺省 `"0"`。 |
| `y` | 表达式字符串/数字 | 缺省 `"0"`。 |
| `width` | 表达式字符串/数字 | **没有通用缺省值**；`Area.bake` 缺失时报 `Missing 'width'!`。 |
| `height` | 表达式字符串/数字 | **没有通用缺省值**；缺失时报 `Missing 'height'!`。 |

例外与默认：

- `image` 的整个 `position` 缺失时，使用 `(0, 0, screen_width, screen_height)`。
- `image`/`slideshow`/`scramble_image` 的整个 `texture` 缺失时，使用 `(0, 0, 1, 1)`，即整张纹理。
- 文本只使用 `position.x`/`position.y`，不使用 `position.width`/`height`；但仍要求 `position` 存在且包含 `x`、`y`。
- `texture` 坐标是归一化 UV（0 到 1），不是像素；例如裁剪 `progress_bars.png` 的 5 像素高度要写 `"5 / 256.0"`。
- 在继承场景中，缺失字段通常会继承父值；如果既没有父值又留下空字符串，错误会表现为空表达式编译失败，而不是 `Missing 'width'!` 消息。
- 子图片可以用 `"width": "super * 2"` 引用父值：`consolidateArea` 会把字符串中的 `super` 替换为 `(父表达式)`。该替换同样适用于 `should_render`。

### 5.5 `text`（内置 `builtin/text`）

文本字段：

| 字段 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `text` | 表达式字符串 | 无 | 要显示的字符串表达式，可使用 `status`、`sub_status`、`percentage` 等。缺失时报 `Missing element 'text'`。 |
| `scale` | 表达式 | `1` | 字体缩放倍数。 |
| `image` | 字符串 | `"missingno"` | 字体纹理。`missingno` 使用默认 ASCII 字体。 |
| `position_type` / `offset_pos` | `EPosition` | `CENTER` | 文本块的锚点。`elem_width`/`elem_height` 由文本渲染器按文本宽度和字体高度乘以 `scale` 计算。 |
| `position` | 对象 | 无 | 必须提供，至少包含 `x` 和 `y`；`width`/`height` 不参与文本绘制。 |
| `colour` | 表达式 | `0xFFFFFFFF` | 文本颜色。 |

文本绘制的最终位置 = 锚点 + 偏移 + `position.x/y`。例如 `position_type=CENTER`、`offset_pos=CENTER`、`position.y=30` 表示屏幕中心下方 30 像素。

颜色特殊规则（文本和幻灯片）：如果 ARGB 的 alpha 位为 `0`，会被强制当作 `0xFF`；如果 alpha 恰好是 `0x01`，则只取 RGB 并强制不透明。图片颜色没有这个特殊处理，必须写完整 8 位 ARGB，否则 alpha 为 0 时会完全透明。

### 5.6 `image`（内置 `builtin/image`）

| 字段 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `image` | 字符串 | `"missingno"` | 纹理路径。 |
| `position` | 对象 | 全屏 | 绘制区域。 |
| `texture` | 对象 | `(0, 0, 1, 1)` | 纹理裁剪区域，归一化 UV。 |
| `frame` | 表达式 | `"time"` | 仅当图片是多帧图像（ImageIO 能读出多帧，例如 GIF）时使用。 |
| `loop` | 布尔 | `true` | 多帧图片是否循环；false 时超出范围会夹到最后一帧。 |
| `colour` | 表达式 | `0xFFFFFFFF` | 纹理 tint。 |

普通静态 PNG 不会使用 `frame`/`loop`；它们只对 `TextureAnimator` 识别出的多帧图像生效。Minecraft 的 `.mcmeta` 动画纹理不通过这套机制处理。

### 5.7 `slideshow`（内置 `builtin/slideshow`）

`slideshow` 继承 `image` 的所有字段，并额外把 `image` 中的 `#` 当作帧序号。

| 字段 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `image` | 字符串 | `missingno` | 必须包含 `#`，例如 `config:slideshow_#.png`。`#` 会被替换为 `0`、`1`、`2`…… |
| `frame` | 表达式 | `"time"` | 当前帧索引；负数夹到 0，超出后对帧数取模。 |
| `frame_count` | 只读常量 | 自动 | **只在 `frame` 表达式内部可用**，等于扫描到的图片数量。 |
| `position` | 对象 | 无 | **必须提供**；缺少时烘焙会失败（`position` 为 null）。 |
| `texture` | 对象 | `(0, 0, 1, 1)` | 每帧共用的裁剪区域。 |
| `colour` | 表达式 | `0xFFFFFFFF` | 颜色，支持 5.5 节的 alpha 特殊规则。 |

帧扫描规则：

1. 从索引 0 开始，把 `image` 中所有 `#` 替换为索引，生成 `ResourceLocation` 并检查是否存在。
2. 索引 0 不存在时允许跳过，继续找 1；一旦在某个索引之后出现缺失，扫描立即停止。
3. 最多扫描 10000 个索引。
4. 一个都没找到时使用 `missingno` 占位。

因此帧文件应从 `slideshow_0.png` 开始连续编号；如果从 1 开始，0 会被跳过，但后续不能有断号。

### 5.8 `panorama`（内置 `builtin/panorama`）

| 字段 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `image` | 字符串 | `missingno` | 六个立方体面共用的路径模板，必须包含 `_x`。 |
| `angle` | 表达式 | `"time * 40"` | 全景旋转角度（度）。 |

`image` 中的 `_x` 会被替换为 `_0` 到 `_5`，生成六个 `ResourceLocation`。例如 `textures/gui/title/background/panorama_x.png` 会读取原版的 `panorama_0.png` 到 `panorama_5.png`。如果路径不含 `_x`，六个面会使用同一张纹理。

`panorama` 不使用 `position_type`、`offset_pos`、`position`、`texture`、`frame`、`colour`：它自己设置投影矩阵并绘制天空盒。它也不会生成自动颜色/定位指令；显式写在部件 `instructions` 中的指令仍然会执行。

### 5.9 `scramble_image`（内置 `builtin/scramble_image`）

图片碎片先散开，再随 `time` 重新拼合。

| 字段 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `image` | 字符串 | `missingno` | 要乱码重组的纹理。 |
| `position` | 对象 | 全屏 | 绘制区域。 |
| `scramble_mode` | 字符串字面量 | `"tiles"` | `tiles` 为方块飞散；`scanlines` 为扫描线错位。其他值一律按 `tiles` 处理。**不会作为表达式求值**。 |
| `tile_size` | 表达式 | `"16"` | 每块/每条的大小（GUI 像素），小于等于 0 时不绘制。 |
| `strength` | 表达式 | `"0.6"` | 散开幅度，相对于元素宽高的比例。 |
| `rotation` | 布尔 | `true` | `tiles` 模式下是否随机旋转碎片。 |
| `stagger` | 表达式 | `"0.4"` | 每块重排延迟的分散程度。 |
| `duration` | 表达式 | `"3.16"` | 从开始到完全拼合所需秒数；`<= 0` 视为立即完成。 |
| `delay` | 表达式 | `"0"` | 首次绘制后等待多少秒才开始动画。 |
| `fade_in` | 表达式 | `"0.3"` | 淡入时长（秒）；`<= 0` 表示不淡入。 |
| `seed` | 整数 | `0` | 随机模式种子，改变取值可得到不同散开方式。 |
| `texture` | 对象 | 无 | 从 `JsonRenderImage` 继承，但 scramble 不使用。 |
| `frame` | 表达式 | `"time"` | 从 `JsonRenderImage` 继承，但 scramble 不使用。 |
| `loop` | 布尔 | `true` | 从 `JsonRenderImage` 继承，但 scramble 不使用。 |
| `colour` | 表达式 | `0xFFFFFFFF` | 从 `JsonRender` 继承；scramble 会重置 GL 颜色，实际不产生 tint 效果。 |

运行时序：

- 第一次绘制时记录 `time` 作为起点；
- `localTime = max(0, time - 起点) - delay`，`localTime <= 0` 时不绘制；
- `alpha = clamp(localTime / fade_in)`，`progress = clamp(localTime / duration)`；
- `progress` 到达 1 后保持完全拼合状态。

`colour` 不参与 scramble 绘制（内部会重置 GL 颜色），`texture`、`frame`、`loop` 也不使用。

### 5.10 `animated_mojang`（内置 `builtin/animated_mojang`）

```json
{ "image": { "type": "animated_mojang" } }
```

该类型忽略普通图片字段，绘制 Mojang Studios 开场动画、进度条和 STUDIOS 标志。所有可调参数都在 `config/customloadingscreen.cfg` 的 `animated_mojang` 分类中，见第 12 节。

## 6. 内置类型映射

在图片对象中通过 `type` 或 `parent` 引用：

| `type` 写法 | 实际内置类型 | 说明 |
| --- | --- | --- |
| `text` | `builtin/text` | 文本 |
| `image` | `builtin/image` | 静态/多帧图片 |
| `slideshow` | `builtin/slideshow` | 序列帧 |
| `panorama` | `builtin/panorama` | 全景天空盒 |
| `animated_mojang` / `mojang` | `builtin/animated_mojang` | 动画 Mojang 标志 |
| `scramble_image` / `scramble` | `builtin/scramble_image` | 乱码重组图片 |
| 含 `:` 或 `/` 的字符串 | 原样使用 | 例如 `builtin/text`、`config:my_image` |
| 其他名字 | `builtin/<type>` | 例如 `type: "foo"` → `builtin/foo`（不存在时失败） |

关键区别：

- `type` 支持短名，并会自动补上 `builtin/`。
- `parent` 不做短名转换：`"parent": "text"` 会被当作配置引用去找 `customloadingscreen:image/text.json`，通常失败。写 `parent` 时必须使用完整的 `builtin/text` 或 `config:...` 引用。
- 这些内置类型只能作为图片对象的 `parent`/`type`，**不能**直接作为顶层配置名。`screen_config=builtin/text`、`screen_config=builtin/animated_mojang` 都会去找资源包里的 `builtin/config/*.json`；当前 jar 不提供这些文件，因此会失败。要使用某类型，请写一个配置 JSON，在 `renders` 中引用它。
- `builtin/animated_mojang` 作为“配置”已不再内置；必须通过 `{ "image": { "type": "animated_mojang" } }` 使用。

## 7. 表达式系统：变量、函数、常量

### 7.1 值的形式

- JSON 数字：直接作为数字字面量。
- JSON 布尔：在需要字符串表达式的字段中会被 Gson 转成 `"true"`/`"false"`；`visible` 原生支持布尔。
- JSON 字符串：按 BuildCraft 表达式编译。
- 数字字面量支持十六进制和下划线分隔，例如 `0xFF_FF_FF_FF`、`0x01_01_01`。
- 字符串字面量使用单引号，例如 `'%'`、`'loading'`。JSON 本身需要转义时写成 `"text": "status + ': ' + sub_status"`。

运算符：

| 类别 | 运算符 |
| --- | --- |
| 算术 | `+` `-` `*` `/` `%` |
| 比较 | `==` `!=` `<` `<=` `>` `>=` |
| 逻辑 | `&&` `\|\|` `!`（布尔也用 `&`、`\|`） |
| 位运算 | `&` `\|` `^` `<<` `>>` |
| 三元 | `条件 ? 值1 : 值2` |
| 方法调用 | `值.方法(参数...)`，例如 `(0xFF - x).max(0x20)`、`'abc'.length()` |

字符串用 `+` 拼接；数字和字符串混用会自动转换（例如 `floor(percentage * 100) + '%'`）。

### 7.2 可用变量

CLS 注册在 `ClsManager.FUNC_CTX` 中的变量/无参函数：

| 名称 | 类型 | 说明 |
| --- | --- | --- |
| `time` | double | 从 CLS 自定义渲染线程启动（含开头约 2.5 秒的 Forge 标志阶段）到现在的秒数。 |
| `percentage` | double | 平滑后的总进度，0 到 1。原始进度长时间不变时，会按上一轮各阶段耗时（首次启动按默认时长）估算继续推进，且不会回退。 |
| `screen_width` | long | 按 GUI 缩放后的有效宽度（与 Minecraft GUI 坐标一致，不是原始窗口像素）。 |
| `screen_height` | long | 按 GUI 缩放后的有效高度。 |
| `status` | string | 当前加载状态文本。 |
| `sub_status` | string | 当前子状态文本。 |
| `is_reloading` | boolean | 是否处于资源重载阶段。 |
| `error_message` | string | 加载成功后会被设为 `Unknown error! Check your logs + config file...`，加载失败时设为具体错误。只有 `text_generic_error` 这类模板会显示它。 |
| `dark_mode` | boolean 常量 | 当前版本恒为 `false`（配置项已被注释）。 |
| `elem_width` | double | 当前渲染部件的宽度；由具体渲染器在绘制前更新。 |
| `elem_height` | double | 当前渲染部件的高度。 |
| `text` | string | 文本渲染器内部的自引用变量，通常不需要在配置中使用。 |
| `partial_ticks` | double | BuildCraft 渲染上下文自带的变量；CLS 不更新它，实际恒为 0。 |
| `factory_index` | long | 工厂元素索引，从 0 开始；只在工厂生成的部件中有效。 |
| `factory_count` | long | 工厂已创建的元素总数；只在工厂表达式/部件中有效。 |

内存（返回 MiB）：

| 名称 | 类型 | 说明 |
| --- | --- | --- |
| `memory_total()` / `memory_total` | long | 已分配的 JVM 内存（MiB）。 |
| `memory_max()` / `memory_max` | long | 最大可用内存（MiB）。 |
| `memory_free()` / `memory_free` | long | 空闲内存（MiB）。 |
| `memory_used()` / `memory_used` | long | 已用内存（MiB）。 |
| `memory_bytes_total()` 等 | long | 与上面相同，但单位是字节。 |

零参数函数可以写括号，也可以直接写名字（示例中两种写法都出现过）。

Forge 进度条：

| 名称 | 说明 |
| --- | --- |
| `forge_progress_bar_count` | 当前 Forge 进度条数量。 |
| `forge_progress_bar_title(index)` | 第 `index` 个进度条的标题；越界返回 `"Invalid Index"`。 |
| `forge_progress_bar_message(index)` | 第 `index` 个进度条的消息。 |
| `forge_progress_bar_percent(index)` | 第 `index` 个进度条的进度，0 到 1。 |

提示（tips）：

| 名称 | 说明 |
| --- | --- |
| `has_tips()` | 是否加载到有效提示。 |
| `tip()` | 第一条提示（提示列表在加载时已随机打乱）。 |
| `tip(index)` | 第 `index` 条提示；越界会循环取模。 |
| `tip_count()` | 提示数量。 |

提示文件为 `config/customloadingscreen_tips.txt`，支持 `[lang:en_us,zh_cn]` 分段和 `#` 注释。

注意：`elem_width`/`elem_height` 在部件绘制阶段才被赋值；如果在 `should_render` 中使用，得到的是上一帧的值（第一帧为 0）。定位和指令中的使用没有这个问题，因为它们在该帧求值之后再执行。

### 7.3 `functions` 对象

格式：键是函数签名，值是函数体表达式。

```json
{
    "functions": {
        "double(double x)": "x * 2",
        "fade(float t, float length)": "clamp(t / length, 0, 1)",
        "label(string prefix)": "prefix + ': ' + status"
    }
}
```

规则：

- 签名格式为 `name(type arg, type arg, ...)`，参数类型可用：`long`、`int`（等同 long）、`double`、`float`（等同 double）、`boolean`、`bool`、`String`。
- 函数体是值表达式，可以使用参数、常量、变量、其他函数和全局函数。
- 函数在常量之后、变量和部件之前编译；变量和部件都可以调用它们。
- 同名函数后定义覆盖先定义（父配置的先注册，子配置的后注册）。
- `name { ... }` 形式的内联函数体虽然能被签名解析器识别，但 CLS 会因“键和值同时提供实现”而抛出 `Cannot provide two function implementations!`，当前版本不支持。
- 旧格式的 `functions` 数组（例如 `[{ "name": "...", "function": "..." }]`）会被忽略并记录警告；`docs/examples/sample/function/*.json` 不能作为函数加载。

### 7.4 `constants` 与 `variables`

两者都是“名字 → 表达式”的对象：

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

行为差异：

| 项目 | `constants` | `variables` |
| --- | --- | --- |
| 烘焙时机 | 在用户函数和变量之前，只求值一次 | 在函数之后烘焙，每帧重新求值 |
| 表达式上下文 | 可使用全局内置函数/变量/常量，但不能使用本配置的用户函数（此时尚未注册） | 可以使用常量、用户函数和其他变量 |
| 更新顺序 | 不更新 | 按数组顺序（父配置在前，子配置在后，JSON 对象插入顺序）逐个赋值 |
| 循环引用 | 常量之间互相引用会编译/求值失败 | 变量引用其他变量时读到的是上一帧的值 |

键名前缀可以改变类型，对 `constants` 和 `variables` 都生效：

| 键名写法 | 结果 |
| --- | --- |
| `"variable foo"` | 强制作为运行时变量。 |
| `"constant foo"` / `"const foo"` | 强制作为常量。 |
| `"foo"` | 使用所在对象决定的默认类型。 |

同名变量/常量在最终表达式上下文中后写入者生效；父配置先写，子配置后写，因此子配置同名项会覆盖父项。数组本身仍会保留两份。

### 7.5 内置全局函数

数学函数（来自 BuildCraft `DefaultContexts`）：

| 函数 | 说明 |
| --- | --- |
| `abs(x)` | 绝对值（long/double 两个重载）。 |
| `round(x)` | 四舍五入到 long。 |
| `round_float(x)` | 四舍五入到 double。 |
| `floor(x)` / `ceil(x)` | 向下/向上取整到 long。 |
| `sign(x)` | 符号：-1、0、1。 |
| `log(x)` / `log10(x)` | 自然对数/常用对数。 |
| `sqrt(x)` / `cbrt(x)` | 平方根/立方根。 |
| `degrees(x)` / `radians(x)` | 弧度与角度互转。 |
| `sin` `cos` `tan` `asin` `acos` `atan` | 三角函数。 |
| `atan2(y, x)` | 两参数反正切。 |
| `sinh` `cosh` `tanh` | 双曲函数。 |
| `min(a, b)` / `max(a, b)` | 最小值/最大值（long/double 重载）。 |
| `pow(a, b)` | 幂。 |
| `clamp(value, min, max)` | 夹取到区间（long/double 重载）。 |
| `pi` / `e` | 常量。 |

随机函数（来自 `ClsRandom`）：

| 函数 | 说明 |
| --- | --- |
| `generate_seed()` | 生成一个随机 long 种子。 |
| `random(seed)` | 基于种子返回 0 到 1 的 double。 |
| `random(seed, index)` | 基于种子和索引返回 0 到 1 的 double。 |
| `random_int(seed, max)` | 返回 0 到 `max - 1` 的整数（`max <= 1` 时返回 0）。 |
| `random_int(seed, index, max)` | 带索引的整数随机。 |

CLS 函数：

| 函数 | 说明 |
| --- | --- |
| `translate(key)` | 使用 Minecraft 语言文件翻译键。 |
| `tip()` / `tip(index)` / `tip_count()` / `has_tips()` | 见 7.2。 |
| `memory_*()` / `forge_progress_bar_*()` | 见 7.2。 |

字符串方法（写在字符串值后面）：

| 方法 | 说明 |
| --- | --- |
| `s.length()` | 字符数。 |
| `s.toLowerCase()` / `s.toUpperCase()` | 大小写转换。 |
| `s.char_at(i)` | 第 `i` 个字符。 |
| `s.substring(start, end)` | 子串。 |
| `s.substring_rel(start, end)` | 相对子串。 |

数值也可以使用 `value.max(other)` 这类方法形式。

## 8. instructions、actions 与 factories

### 8.1 `instructions`

指令数组作用于单个渲染部件：部件渲染前会压入投影/模型视图矩阵，执行指令，绘制，再恢复矩阵。

元素可以是：

- 指令对象（必须含 `parent`）；
- 字符串引用（按 `INSTRUCTION` 类型加载 `instruction/<name>.json`）。

支持的指令类型：

| `parent` | 字段 | 说明 |
| --- | --- | --- |
| `builtin/translate` | `x`（必填）、`y`（必填）、`z`（默认 `"0"`） | 平移。 |
| `builtin/scale` | `x`、`y`（必填）、`z`（默认 `"0"`） | 缩放。注意 `z` 默认 0 会把 Z 轴压扁；2D 场景通常无影响。 |
| `builtin/rotate` | `angle`（必填）、`x`/`y`/`z`（默认 `"0"`） | 绕指定轴旋转，`angle` 单位为度。 |
| `builtin/colour` | `argb`，或 `r`/`g`/`b` + 可选 `a`（默认 `"0xFF"`） | 设置 GL 颜色。 |

示例：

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

执行顺序：

1. `colour` 自动指令（使用图片的 `colour` 字段）；
2. 带定位类型自动生成的 `translate`（锚点 + 偏移）；
3. 部件中显式列出的指令，按数组顺序。

因此显式 `rotate`/`scale` 以已经定位好的元素原点为中心。显式 `colour` 会覆盖自动颜色。

错误与限制：

- 对象形式只认 `parent`，不认 `type`；未知类型报 `Unknown instruction type ..., should be one of [...]`。
- `builtin/colour` 中虽然存在 `rgb` 键的分支，但该分支实际读取的仍是 `argb` 字段，并把该值当作 RGB 再与 `0xFF000000` 组合。请直接使用 `argb`（含 alpha）或 `r`/`g`/`b`，不要使用 `rgb`。
- `translate`/`scale` 的 `x`、`y` 缺失会直接报错；`z` 缺失使用 `"0"`。
- `rotate` 的 `angle` 缺失会报错。

### 8.2 `factories`

工厂用于根据表达式动态创建/销毁部件。当前只支持 `builtin/change`。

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

| 字段 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `parent` | 字符串/对象 | 无 | 必须是 `builtin/change` 或另一个工厂引用。对象形式必须带 `parent`。 |
| `change` | 表达式 | `"false"` | 每帧求值；值发生变化时创建一个新元素。首个元素在第一次 tick 时总会创建。 |
| `should_destroy` | 表达式 | `"false"` | 每个元素每帧求值；为 true 时移除该元素。 |
| `variables` | 对象 | `{}` | 每个元素每帧重新求值的变量。 |
| `kept_variables` | 对象 | `{}` | 元素创建时冻结为常量并保存的变量，常用于保留创建瞬间的状态文本。 |
| `to_create` | 对象或数组 | 无（必填） | 新元素要绘制的部件。数组会按顺序绘制。 |

运行时变量：

- `factory_index`：元素创建序号，从 0 开始；
- `factory_count`：工厂当前已创建的元素总数（创建新元素时递增）。

`to_create` 中的部件只烘焙一次，但每次绘制前会先设置 `factory_index`/`factory_count` 并 tick 变量，因此可以用它们做滚动列表、堆叠文本等效果。

### 8.3 `actions`（当前版本不支持）

如实说明：

- `ConfigManager` 中 `ActionDeserialiser` 的注册被注释掉了，项目中也不存在 `json/serial/ActionDeserialiser.java`。
- `JsonAction` 是抽象类，没有注册 Gson 适配器。非空 `actions` 数组在反序列化时会因无法实例化抽象类而失败，导致整个配置加载失败。
- 即使绕过了反序列化，`JsonActionSound`/`ActionSound` 也只是未完成的实现：`start()` 中的播放代码被注释，`tick()` 也没有实际播放声音，注释写着 `TODO finish action sound`。
- 旧的 `docs/examples/sample/action/sound_at_end.json` 使用了 `builtin/sound` 和 `arguments` 数组，这些结构当前都无法加载。

结论：`actions` 只能保持为空数组 `[]`。需要“动作”效果时，请用 `should_render`、变量和工厂实现。

## 9. 完整可运行示例

以下配置都可以直接保存为 `config/customloadingscreen/<name>.json`，并把 `screen_config` 设为 `config:<name>`。

### 9.1 最小背景图配置

需要把 `my_background.png` 放到 `config/customloadingscreen/my_background.png`。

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

### 9.2 带加载条和状态文本的完整配置

不依赖任何外部图片，直接使用 CLS 自带纹理。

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

### 9.3 使用 styles 复用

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

说明：

- `{ "style": "bar", "image": { "colour": ... } }` 会在样式结果上深合并，只覆盖颜色，保留位置和纹理。
- 最后一个部件复用 `status` 样式，但覆盖 `text` 和 `position.y`。
- `preset` 与 `style` 等价。

### 9.4 使用 parent 继承

`base.json`：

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

`child.json`：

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

设置 `screen_config=config:child`。最终顺序是：父配置的两个部件（使用父样式原色），再是子配置的两个部件（第一个把样式颜色覆盖为黑色，第二个显示橙色文本）。

注意：如果 `child.json` 写成 `"styles": { "bg": { "image": { "colour": "..." } } }`，它会**整体替换**父 `bg` 样式，导致 `bg` 丢失 `image`、`position` 等字段，从而加载失败。跨配置复用样式时，字段覆盖应写在 `renders`/`image` 上。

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

保存为 `config/customloadingscreen/animated.json` 后设置 `screen_config=config:animated`。

如果要使用自定义帧序列，在 `config/customloadingscreen.cfg` 中增加：

```ini
animated_mojang {
    S:custom_frame_dir=config:my_frames
    I:custom_frame_count=79
}
```

帧文件命名为 `frame_0001.png`、`frame_0002.png`……放到 `config/customloadingscreen/my_frames/`。

### 9.6 scramble_image

需要把 `my_logo.png` 放到 `config/customloadingscreen/my_logo.png`。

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

需要准备 `slideshow_0.png`、`slideshow_1.png`……放到 `config/customloadingscreen/`。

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

`frame_count` 只在 `frame` 表达式里可见；超出帧数时渲染器会自动取模。

### 9.8 panorama

直接使用原版全景图。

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

`_x` 会被替换为 `_0` 到 `_5`。如果不写 `angle`，默认是 `time * 40`。

## 10. 示例目录完整清单（52 个文件）

所有示例都位于 `docs/examples/`。复制时保持相对目录结构：

| 文档目录 | 复制到 |
| --- | --- |
| `docs/examples/sample/config/` | `config/customloadingscreen/` |
| `docs/examples/sample/image/` | `config/customloadingscreen/image/` |
| `docs/examples/sample/imagemeta/` | `config/customloadingscreen/imagemeta/` |
| `docs/examples/sample/instruction/` | `config/customloadingscreen/instruction/` |
| `docs/examples/sample/action/` | `config/customloadingscreen/action/` |
| `docs/examples/builtin/config/animated_mojang.json` | `config/customloadingscreen/animated_mojang.json`（可选） |

示例内部的引用已经从 `sample/...` 改写为 `config:...`，例如 `sample/default` → `config:default`、`sample/horizontal_stripe` → `config:horizontal_stripe`。复制单个文件通常不够，必须把它引用的图片、部件和其他配置一起复制。

### 10.1 `sample/config/`（11 个）

| 文件 | 用途 | 备注 |
| --- | --- | --- |
| `dark.json` | 黑色纯色背景 + Mojang 标志 + Boss 条 + 状态/百分比文字的组装示例。 | 依赖同目录 `image/` 中的多个文件。 |
| `default.json` | 默认组合：全景背景 + 水平暗条 + 斜面进度条 + 状态/子状态/百分比。 | 依赖 `panorama`、`horizontal_stripe`、`loading_bar_bevel*`、`text_*` 等。 |
| `forge_duplicate.json` | 用 `builtin/change` 工厂为每个 Forge 进度条生成一行标题和消息。 | 演示 `variables`、`factory_count`、`forge_progress_bar_*`。 |
| `generic_error.json` | 继承 `config:default`，额外显示 `error_message` 红字。 | 旧版自动兜底模板，现在需要手动使用。 |
| `panorama_lower.json` | 全景背景 + 底部泥土条 + 底部进度条 + 状态/子状态/百分比/提示。 | 演示 `BOTTOM_*` 锚点、`super`、`has_tips()`。 |
| `rotating_cakes.json` | 四角旋转蛋糕 + 4 格宽蛋糕条 + 状态/百分比。 | 依赖 `imagemeta/rotating_cake_*` 和 `instruction/*`。 |
| `scrolling.json` | 滚动状态文本：工厂按状态变化创建文本行并让旧行淡出。 | 演示 `change`、`kept_variables`、颜色位运算。 |
| `scrolling_detailed.json` | 在滚动状态基础上增加内存、时间等详细信息。 | 与 `scrolling.json` 类似但布局更详细。 |
| `slideshow.json` | 幻灯片背景 + 淡入淡出 + 状态/百分比/提示。 | 演示 `constants`、`functions`、`random_int`、`generate_seed()`。 |
| `white.json` | 亮/暗模式切换示例：根据 `dark_mode` 选择背景和文字颜色。 | 当前版本 `dark_mode` 恒为 false，暗色分支不会触发。 |
| `worldload.json` | 世界加载画面：全景 + 底部泥土条 + 两层条 + 文字。 | 演示底部锚点和多层叠加。 |

### 10.2 `sample/image/`（31 个）

| 文件 | 用途 | 备注 |
| --- | --- | --- |
| `block_4_wide.json` | 4 格宽方块条的基础图片（256×64 区域）。 | `texture` 宽度 4、高度 1 的 UV 示例。 |
| `block_4_wide_percentage.json` | 随 `percentage` 裁切和移动的 4 格宽条。 | 继承 `config:block_4_wide`。 |
| `block_cake_inner_4_wide.json` | 蛋糕内部纹理版 4 格宽条。 | 继承 `block_4_wide_percentage`。 |
| `block_cake_side_4_wide.json` | 蛋糕侧面纹理版 4 格宽条。 | 继承 `block_4_wide`。 |
| `bottom_bar.json` | 底部进度条：白色贴图 + 蓝色 tint，宽度按 `percentage`。 | 常用进度条部件。 |
| `cake.json` | 蛋糕图标基础部件（64×64）。 | 供四角蛋糕部件继承。 |
| `cake_bottom_left.json` | 蛋糕图标左下锚点版本。 | 继承 `cake`。 |
| `cake_bottom_right.json` | 蛋糕图标右下锚点版本。 | 继承 `cake`。 |
| `cake_top_left.json` | 蛋糕图标左上锚点版本。 | 继承 `cake`。 |
| `cake_top_right.json` | 蛋糕图标右上锚点版本。 | 继承 `cake`。 |
| `dirt_background.json` | 泥土平铺背景（64×16 纹理放大）。 | 用 `CENTER` 锚点。 |
| `flat_background.json` | 纯色全屏背景。 | 使用 CLS 自带 `white.png`。 |
| `horizontal_stripe.json` | 居中的水平暗色模糊条（高度 100）。 | 用于 `default.json`。 |
| `item.json` | 物品图标基础模板（1×1 纹理、`frame: "0"`）。 | 含未支持的 `shouldRender` 驼峰键，实际不生效。 |
| `loading_bar_bevel.json` | 斜面进度条背景，继承标准条并放大。 | 演示 `"width": "super * 2"`。 |
| `loading_bar_bevel_percentage.json` | 斜面进度条填充。 | 继承标准填充，使用 `super`。 |
| `loading_bar_boss.json` | Boss 条样式背景。 | 继承标准条，只改纹理 `y`。 |
| `loading_bar_boss_percentage.json` | Boss 条样式填充。 | 继承标准填充。 |
| `loading_bar_standard.json` | 标准进度条背景。 | 使用 `progress_bars.png`。 |
| `loading_bar_standard_percentage.json` | 标准进度条填充。 | 宽度/裁剪随 `percentage`。 |
| `mojang_splash.json` | Mojang 标志（256×256）。 | 使用原版 `textures/gui/title/mojang.png`。 |
| `mojang_splash_dark.json` | 深色 Mojang 标志。 | 使用 `mojang_dark.png`。 |
| `panorama.json` | 全景背景部件。 | `builtin/panorama` 的最小封装。 |
| `text_generic_error.json` | 显示 `error_message` 的红色文本。 | 供 `generic_error.json` 使用。 |
| `text_percentage.json` | 居中百分比文本。 | 位置 `y=40`、黑色。 |
| `text_percentage_scrolling.json` | 左下角百分比文本。 | 继承 `text_percentage`。 |
| `text_percentage_white.json` | 白色百分比文本。 | 继承 `text_percentage`。 |
| `text_status.json` | 状态文本：重载时只显示 `status`，否则显示 `status: sub_status`。 | 黑色居中。 |
| `text_status_white.json` | 白色状态文本。 | 继承 `text_status`，上移。 |
| `text_sub_status.json` | 子状态文本。 | 重载时显示，否则为空。 |
| `text_sub_status_white.json` | 白色子状态文本。 | 继承 `text_sub_status`。 |

### 10.3 `sample/imagemeta/`（4 个）

| 文件 | 用途 | 备注 |
| --- | --- | --- |
| `rotating_cake_top_left.json` | 左上蛋糕部件，附加顺时针旋转指令。 | `image` 引用 `config:cake_top_left`。 |
| `rotating_cake_top_right.json` | 右上蛋糕部件，附加逆时针旋转指令。 | 引用 `config:cake_top_right`。 |
| `rotating_cake_bottom_left.json` | 左下蛋糕部件，附加顺时针旋转指令。 | 引用 `config:cake_bottom_left`。 |
| `rotating_cake_bottom_right.json` | 右下蛋糕部件，附加逆时针旋转指令。 | 引用 `config:cake_bottom_right`。 |

### 10.4 `sample/instruction/`（2 个）

| 文件 | 用途 | 备注 |
| --- | --- | --- |
| `item_rotate_clockwise.json` | 绕 Z 轴正向旋转，角度为 `item_rotation / 10`。 | 依赖变量 `item_rotation`（`rotating_cakes.json` 中定义）。 |
| `item_rotate_anti_clockwise.json` | 绕 Z 轴负向旋转。 | 同上。 |

### 10.5 `sample/action/`（1 个）

| 文件 | 用途 | 备注 |
| --- | --- | --- |
| `sound_at_end.json` | 旧版“结束播放声音”的动作定义。 | **当前版本不支持**：`builtin/sound` 没有反序列化器，`actions` 非空会导致配置加载失败。 |

### 10.6 `sample/function/`（2 个）

| 文件 | 用途 | 备注 |
| --- | --- | --- |
| `interpolate.json` | 旧格式的插值函数说明（`name`/`function`/`arguments`）。 | 不能作为函数加载；新格式请把函数写进配置的 `functions` 对象。 |
| `item_rotation.json` | 旧格式的 `item_rotation` 函数。 | 同上；现在应写成 `"variables": { "item_rotation": "time * 50" }`。 |

### 10.7 `builtin/config/`（1 个）

| 文件 | 用途 | 备注 |
| --- | --- | --- |
| `animated_mojang.json` | 使用 `type: animated_mojang` 的完整配置（通过 style 引用）。 | 复制为 `config/customloadingscreen/animated_mojang.json`，然后设置 `screen_config=config:animated_mojang`。 |

## 11. 迁移与排错

### 11.1 旧路径失效

| 旧写法 | 现状 |
| --- | --- |
| `sample/default` | 会解析到 `customloadingscreen:sample/config/default.json`；jar 内不再提供，加载失败。 |
| `builtin/animated_mojang` 作为 `screen_config` | 会解析到 `assets/customloadingscreen/builtin/config/animated_mojang.json`；jar 内不再提供。请改用 `config:animated`（内容为 `type: animated_mojang`）。 |
| `builtin/sound` 动作 | 没有反序列化器，非空 `actions` 会导致配置加载失败。 |
| `sample/function/*.json` | 没有 `FUNCTION` 类型的加载入口，无法引用。 |
| `builtin/image` / `builtin/text` 作为字符串 `image` | 会去找 `builtin/image/image.json` 之类的文件；请写在 `type`/`parent` 字段。 |
| `sample/...` 内部引用 | 示例已改为 `config:...`；如果使用旧文件，需要手动替换。 |

迁移步骤：

1. 把需要的 `sample/config/*.json` 复制到 `config/customloadingscreen/`。
2. 把 `sample/image/*.json` 复制到 `config/customloadingscreen/image/`。
3. 把 `sample/imagemeta/*.json` 复制到 `config/customloadingscreen/imagemeta/`。
4. 把 `sample/instruction/*.json` 复制到 `config/customloadingscreen/instruction/`。
5. 确保文件内所有 `sample/...` 引用都改成 `config:...`。
6. 把 `screen_config` 设为 `config:<配置名>`，重启游戏。

### 11.2 常见报错

| 日志/异常信息 | 含义与处理 |
| --- | --- |
| `Unknown style 'x' in renders. Available styles: [...]` | 引用了不存在的样式；检查 `styles`/`presets` 名称，注意跨配置同名样式会被整体替换。 |
| `Style cycle detected while resolving 'x' in ...` | 样式链出现循环；删除其中一个 `style`/`preset` 引用。 |
| `Missing 'width'!` / `Missing 'height'!` | `position` 或 `texture` 对象缺少宽/高；补上表达式，或删除整个对象以使用默认值。 |
| `Missing element 'text'` | 文本部件没有 `text` 字段。 |
| `Missing element 'position'` / `'position.x'` / `'position.y'` | 文本部件缺少定位信息；`text` 至少需要 `position.x` 和 `position.y`。 |
| `Missing element 'colour'` | 文本部件的颜色为空；显式写 `colour`。 |
| `Expected either a builtin parent/type, or a known existing parent!` | 图片对象既没有 `parent` 也没有 `type`。 |
| `'type' must be a string` | `type` 不是字符串。 |
| `Unknown instruction type x, should be one of [...]` | 指令对象的 `parent` 不是 `builtin/translate`/`scale`/`rotate`/`colour`。 |
| `Invalid location 'x': the text inside it was null!` | 文件不存在或读取为空；检查路径、命名空间和 `config:` 前缀。 |
| `Failed to read from <loc>` + 原始 JSON | JSON 语法或类型错误；异常中会附带文件内容。 |
| `Couldn't load the loading screen config 'x', using the fallback screen.` | 顶层配置加载失败，已回退到 CLS 简单进度画面。 |
| `Failed to bake 'x', check your logs for details!` | 表达式编译失败或缺少必需字段。 |
| `Unable to invoke no-args constructor for class ... JsonAction` | `actions` 非空；当前版本不支持，改为 `[]`。 |
| `'visible' must be a boolean or a string expression` | `visible` 写成了数字/对象。 |
| `Invalid custom_frame_dir 'x', using the built-in Mojang frames.` | 帧目录不是合法 `ResourceLocation`；使用 `config:my_frames` 或 `modid:path`。 |
| `Invalid custom_sheet 'x', using the built-in Mojang frames.` | 精灵表路径非法。 |
| `Invalid custom_logo 'x' in the animated_mojang config, using the built-in frames instead.` | 自定义 logo 路径非法，已退回内置帧。 |
| `Failed to preload the animated Mojang logo frame ...` | 帧文件缺失或无法读取；检查编号和目录。 |
| `The custom splash screen failed to render; skipping the rest of the custom splash.` | 渲染过程中抛出异常，自定义画面已停止。 |
| `Failed to compile expression ...` | 变量未定义、函数签名不匹配或语法错误。 |

### 11.3 恢复原版加载界面

任选一种：

```ini
general {
    S:screen_config=
}
```

或：

```ini
general {
    B:use_custom=false
}
```

然后重启游戏。把 `screen_config` 指向不存在文件并不会“静默恢复原版”，而是显示 CLS 简单回退画面，因此要恢复原版请显式清空或关闭 `use_custom`。

### 11.4 切换到 Canoe 自定义帧

1. 在 `tool/` 目录生成帧：

   ```powershell
   python generate_frames.py --text CANOE --output ..\run\config\customloadingscreen\canoe_frames
   ```

2. 确认生成 `frame_0001.png` 到 `frame_0079.png`（`preview.png` 不会被加载）。
3. 准备一个使用动画 Mojang 的配置，例如 `config/customloadingscreen/animated.json`：

   ```json
   {
       "schema_version": 1,
       "renders": [
           { "image": { "type": "animated_mojang" } }
       ]
   }
   ```

4. 设置：

   ```ini
   general {
       S:screen_config=config:animated
   }

   animated_mojang {
       S:custom_frame_dir=config:canoe_frames
       I:custom_frame_count=79
   }
   ```

5. 重启游戏。如果帧数不是 79，把 `custom_frame_count` 改成实际数量。

注意：`tool/README.md` 中写的 `screen_config=builtin/animated_mojang` 在当前版本不可用（jar 内没有该配置 JSON），应使用上面的 `config:animated` 方式。

## 12. animated_mojang 动画配置

所有字段位于 `config/customloadingscreen.cfg` 的 `animated_mojang` 分类。默认使用 jar 内置的 79 帧 Mojang 动画（25 FPS，约 3.16 秒），随后显示 STUDIOS 标志。

### 12.1 播放与时间

| 字段 | 类型 | 默认值 | 含义 |
| --- | --- | --- | --- |
| `play_sound` | 布尔 | `true` | 动画开始时播放 `customloadingscreen:startup` 音效。声音注册表尚未就绪时会自动重试。 |
| `only_play_once` | 布尔 | `true` | 为 true 时，同一游戏会话中动画只完整播放一次；之后再次进入加载界面只显示背景、进度条和 STUDIOS。为 false 时不会在当前界面内循环（时间线结束后停在最后一帧），但每个新的加载界面都会重新播放。 |
| `hold_seconds` | 浮点 | `1.5` | 动画结束后 STUDIOS 标志保持的时间，限制在 0 到 5 秒。 |
| `wait_for_animation` | 布尔 | `false` | 加载完成后继续停留在加载界面，直到本次动画完整播放一遍再进入游戏；仅对 animated_mojang 生效，最多等待 20 秒。 |

时间线（秒）：

- 帧动画：`frame_count / 25`；
- 之后 0.6 秒进入 STUDIOS 淡入（从 `animDuration + 0.2` 开始，持续 0.4 秒）；
- 再加 `hold_seconds`；
- 最后 1.0 秒收尾延迟。

### 12.2 自定义帧、精灵表与单图

| 字段 | 类型 | 默认值 | 含义 |
| --- | --- | --- | --- |
| `custom_frame_dir` | 字符串 | 空 | 自定义帧目录。帧必须命名为 `frame_0001.png`、`frame_0002.png`……（4 位数字，从 1 开始）。使用 `config:my_frames` 或 `modid:textures/my_frames`。优先级最高。 |
| `custom_frame_count` | 整数 | `0` | 帧目录或精灵表的帧数，范围 0 到 512。`0` 表示禁用自定义帧。 |
| `custom_sheet` | 字符串 | 空 | 单张精灵表，帧从左到右、从上到下排列。`custom_frame_dir` 优先于它。 |
| `custom_sheet_columns` | 整数 | `1` | 精灵表列数，1 到 256。 |
| `custom_sheet_rows` | 整数 | `1` | 精灵表行数，1 到 256。实际播放帧数取 `min(custom_frame_count, 列数 * 行数)`。 |
| `custom_logo` | 字符串 | 空 | 单张自定义图片，用乱码重组动画代替帧序列。只有未配置帧目录/精灵表时生效。`config:my_logo.png` 或 `modid:textures/...`。 |
| `frame_cache_size` | 整数 | `16` | 同时保留在显存中的帧纹理数量，0 到 512。`0` 表示预加载并保留全部帧（内置 79 帧约需 400 MB 显存）；较小的值更省显存，但播放时会边播边加载。 |

优先级：`custom_frame_dir`（且 `custom_frame_count > 0`）→ `custom_sheet`（且计数/行列有效）→ `custom_logo` → 内置 79 帧。

内置帧路径为 `customloadingscreen:textures/mojang/frames/frame_0001.png` 到 `frame_0079.png`；STUDIOS 标志为 `textures/mojang/studios.png`。

### 12.3 单图乱码参数（配合 `custom_logo`）

| 字段 | 类型 | 默认值 | 含义 |
| --- | --- | --- | --- |
| `scramble_mode` | 字符串 | `"tiles"` | `tiles` 为方块飞散旋转；`scanlines` 为扫描线错位。 |
| `scramble_tile_size` | 整数 | `16` | 每块/每条大小（GUI 像素），限制在 4 到 64。 |
| `scramble_strength` | 浮点 | `0.12` | 散开幅度，限制在 0 到 2。 |
| `scramble_rotation` | 布尔 | `false` | 是否随机旋转碎片（仅 `tiles` 模式）。 |
| `scramble_stagger` | 浮点 | `0.25` | 每块重排延迟的分散程度，限制在 0 到 0.9。 |
| `scramble_seed` | 整数 | `0` | 随机种子，范围 -999999 到 999999。 |

单图乱码的动画时长由内置帧数决定：`79 / 25 ≈ 3.16` 秒。`custom_logo` 的宽高比会从图片读取，并限制在屏幕宽度的 75% 以内。

### 12.4 颜色覆盖

| 字段 | 类型 | 默认值 | 含义 |
| --- | --- | --- | --- |
| `override_colors` | 布尔 | `false` | 为 false 时使用 Mojang 品牌色：红色背景 `0xFFEF323D`，进度条/边框/文字为白色。为 true 时才使用下面的颜色。 |
| `background` | 十六进制字符串 | `14181C` | 背景颜色（6 位 RGB 或 8 位 ARGB）。 |
| `bar` | 十六进制字符串 | `E22837` | 进度条填充颜色。 |
| `bar_background` | 十六进制字符串 | `14181C` | 进度条背景颜色。 |
| `border` | 十六进制字符串 | `3A3336` | 进度条边框颜色。 |
| `logo` | 十六进制字符串 | `FFFFFF` | Mojang 标志的 tint 颜色。 |
| `studios` | 十六进制字符串 | `FFFFFF` | STUDIOS 标志的 tint 颜色。 |

颜色解析：可以带或不带 `#`；6 位自动补 `FF` alpha；8 位按 ARGB 解析；非法值会记录警告并使用默认值。只有 `override_colors=true` 时这些自定义颜色才会生效。

### 12.5 内置动画的绘制细节

- 进度条位于屏幕宽度中心，宽度约为 `min(screen_width * 0.75, screen_height)`，垂直位置约为屏幕高度的 83.25%。
- 进度使用 `smoothed = smoothed * 0.95 + percentage * 0.05` 平滑，避免跳变。
- 启动阶段会按每 50 毫秒最多 3 帧的速度预加载帧；预加载完成前只显示背景和进度条。
- `frame_cache_size > 0` 时采用滑动窗口，提前加载当前帧之后 `max(2, cache/4)` 帧，并淘汰旧帧。
- 标志区域按 `min(screen_width * 0.75, screen_height) * 0.24` 的高度绘制，水平居中，垂直位置略高于中心（为进度条留出空间）。
- STUDIOS 标志绘制在标志下方，高度为标志高度的 30%。

以上行为均由 `BakedMojangRender` 实现，不存在 JSON 级别的逐帧字段。

## 13. 启动前置动画（animation）

`animation` 是一个可选的启动前置阶段：在 CLS 加载界面出现之前，先全屏播放一段编号帧动画（复刻 SplashAnimation 的效果），播完并淡出后自动进入正常的 CLS 加载界面。它与 JSON 配置完全独立，也不依赖任何 coremod。

### 13.1 配置

所有选项都在 `config/customloadingscreen.cfg` 的 `animation` 段，没有单独的配置文件：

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

| 选项 | 默认值 | 含义 |
| --- | --- | --- |
| `frame_dir` | 空 | 帧目录。**文件系统路径**，相对游戏工作目录（开发环境是 `run/`），可填绝对路径；不是 `ResourceLocation`，不支持 `config:` / `modid:` 前缀。为空表示关闭动画。 |
| `frame_delay` | `0.04` | 每帧显示时间（秒），范围 `0.005` 到 `1.0`；`0.04` 约等于 25fps。 |
| `fade_out` | `1.0` | 最后一帧淡出时长（秒），`0` 表示立即切换。 |
| `scale_up` | `false` | 屏幕比帧大时是否放大。 |
| `scale_down` | `true` | 屏幕比帧小时是否缩小。 |
| `filter` | `true` | 缩放使用线性过滤；`false` 为最近邻（像素风更锐利）。 |
| `background` | `000000` | 动画背后的纯色背景，十六进制 RGB，可带或不带 `#`。 |

### 13.2 帧文件

- 目录里的图片按文件名中的第一段连续数字排序，`000.png`、`0001.png`、`frame_0001.png` 都可以。
- 没有数字的文件会被忽略；目录为空或不存在时动画自动关闭。
- 建议所有帧尺寸一致；首帧尺寸决定纹理大小和缩放基准。

### 13.3 播放流程

1. 动画激活时，加载界面的每一帧都先交给动画渲染，CLS 的 JSON 界面不会同时绘制。
2. 按 `elapsed / frame_delay` 取当前帧；最后一帧播完后按 `fade_out` 淡出。
3. 淡出结束、动画标记完成后，才进入正常的 CLS 加载界面（或 Forge 原版界面）。
4. 如果 mod 加载在动画结束前就完成了，加载线程会等待动画播完（最多 20 秒），然后进度条补满 100%，再进入游戏，不会截断开场。
5. 首帧读取失败或图片超过 GPU 最大纹理尺寸时，记录警告并直接跳过动画，不影响正常加载。

### 13.4 实现说明

- 动画由 `SplashAnimationStage` 实现，运行在 CLS 已有的 splash 渲染循环中，不替换 Forge 的 `SplashProgress`。
- 使用一张可复用的 GL 纹理（尺寸为帧尺寸的最小 2 次幂），每帧通过 `glTexSubImage2D` 更新。
- 独立的守护线程按 `frame_delay` 预读 PNG 到有界队列，避免磁盘 IO 卡住渲染。
- 修改配置或帧文件后需要重启游戏。
