# NotePad 原生 Android 笔记本

基于 Android 早期 NotePad 示例扩展的 Java 笔记应用。项目沿用 `Activity + ContentProvider + SQLite` 结构，增加时间戳、标题／正文搜索、分类筛选、列表／卡片切换、背景配色及原生富文本编辑。

编辑器使用 Android 原生 `EditText` 和 `Span` 实现，没有使用 WebView、HTML、CSS 或第三方富文本编辑器。

## 一、功能说明

### 基础功能

| 功能 | 操作与效果 | 主要实现 |
| --- | --- | --- |
| 时间戳 | 每条笔记显示最后保存时间；修改后按更新时间倒序排列 | 保存毫秒时间戳，使用 `Asia/Shanghai` 时区格式化为 `yyyy-MM-dd HH:mm` |
| 关键词搜索 | 在顶部搜索栏输入文字，标题或正文包含关键词即可匹配；清空后恢复列表 | `CursorLoader` 后台查询，250ms 输入防抖，参数化 `LIKE` 条件 |
| 新增与编辑 | 点击右下角加号新增，点击条目编辑；标题与正文分别输入 | `NoteEditor` 负责加载、保存和恢复编辑状态 |
| 自动保存与回收 | 返回或离开编辑页时保存；菜单支持保存、放弃修改和移入回收站 | `onPause()` 保存；实际内容未变化时不更新时间 |

标题为空时使用“无标题笔记”，不截取正文前若干字作为标题。刚新建且标题、正文都为空的草稿在退出时直接丢弃；已有笔记不会因为清空正文而被永久删除。

### 扩展功能

| 功能 | 使用方法 | 实现要点 |
| --- | --- | --- |
| 分类管理 | 编辑页选择“未分类、学习、工作、生活”；列表点击对应图标筛选 | 固定分类编号保存在数据库，图标与名称共同区分类别 |
| 分类与搜索组合 | 先选择分类，再输入关键词，或反过来操作 | 分类条件与带括号的标题／正文条件用 `AND` 组合 |
| 两种展示模式 | 点击分类栏下方的列表／卡片小图标切换 | `ListView` 和双列 `GridView` 共用同一查询结果，记住展示偏好 |
| 批量回收 | 长按任一笔记进入多选，再点击其他笔记勾选；顶部支持全选和移入回收站 | 选区保存稳定的笔记 ID，列表／卡片切换、滚动复用不会选错记录；整批后台原子更新 |
| 回收站与恢复 | 首页右上角菜单 → 回收站；点击单篇恢复，或长按多选后批量恢复 | 保留正文、格式、图片、分类和原编辑时间；回收站同样支持搜索与分类筛选 |
| 背景配色 | 右上角菜单 → 背景配色 | 提供清爽灰、雾蓝、薄荷绿、暖米白，使用 `SharedPreferences` 保存 |
| 悬浮新增按钮 | 右下角加号直接进入新增页 | 固定在屏幕右下方；停止操作 3 秒后淡出，触摸或滚动后重新出现 |
| 文字格式 | 选中文字后点击浮动菜单，或点击底栏 `T` 展开格式栏 | 支持加粗、斜体、下划线、删除线，格式只修改选区 |
| 列表、引用与代码 | 选中正文后，在 `T` 格式栏中选择对应操作 | 支持有序／无序列表、块引用、行内代码、等宽代码块与代码复制 |
| 插入内容 | 底栏点击图片、链接或分割线 | 本地图片复制到应用私有目录；链接文字由用户填写，可跳转外部浏览器 |

背景切换会同时调整页面纸面色和新增按钮颜色，顶部系统状态栏保持原有蓝色。

回收站目前不自动清空，也不提供永久删除入口。移入回收站时需要确认；按返回键或顶部关闭按钮可退出多选。筛选条件变化时清除选区，“全选”仅选中当前筛选结果。

## 二、页面截图

以下为当前版本在模拟器中拍摄的实际页面，笔记内容为临时演示数据。

| 列表模式：标题、时间与分类 | 卡片模式：增加正文摘要 |
| --- | --- |
| ![列表模式](docs/screenshots/notes-list.png) | ![卡片模式](docs/screenshots/notes-cards.png) |

| 搜索与分类组合筛选 | 原生编辑页及展开的格式工具栏 |
| --- | --- |
| ![搜索和分类筛选](docs/screenshots/search-category.png) | ![原生编辑器](docs/screenshots/native-editor.png) |

![背景配色选择](docs/screenshots/background-palettes.png)

## 三、编辑器使用说明

1. 输入标题和正文；标题可以留空。
2. 长按选中文字，使用系统选区菜单中的格式操作，或点击底栏 `T` 展开格式栏。
3. 工具栏采用线条图标；`B / I / U / S` 排版图标分别切换加粗、斜体、下划线和删除线。长按图标可以查看用途，没有选中文字时会提示先选择。
4. 格式栏可以左右滑动，查看列表、引用、代码块、复制代码和清除段落格式等操作。
5. 行内格式只影响所选字符；列表、引用和代码块作用于选区覆盖的自然段。
6. 点击底栏“链接”，填写完整的 `http://` 或 `https://` 地址；不填链接文字时使用地址本身。
7. 点击“图片”，从系统文件选择器导入本地图片。单张原始文件限制为 20MB，解码后按最长边不超过 1200 像素采样保存。

标题下显示最后保存时间和实时正文字数，例如“11月27日 上午10:30 | 70字”。时间使用中国标准时间；字数按 Unicode 字符统计，排除空白、图片和分割线占位符，不包含独立标题。文字数量随输入变化，时间在实际保存成功后更新。

### 物理键盘快捷键

| 快捷键 | 功能 |
| --- | --- |
| `Ctrl+B` | 加粗选中文字 |
| `Ctrl+I` | 倾斜选中文字 |
| `Ctrl+U` | 为选中文字添加下划线 |
| `Ctrl+Shift+S` | 为选中文字添加删除线 |

### Markdown 输入快捷转换

输入闭合的行内标记后，编辑器会移除标记并直接显示格式效果，无需切换编辑／预览页面。

| 输入 | 转换效果 |
| --- | --- |
| `**文字**` 或 `__文字__` | 加粗 |
| `*文字*` 或 `_文字_` | 斜体 |
| `~~文字~~` | 删除线 |
| `++文字++` | 下划线 |
| 一个反引号包围文字 | 行内等宽代码 |
| 行首输入 `- ` 或 `* ` | 无序列表 |
| 行首输入 `1. ` | 有序列表 |
| 行首输入 `> ` | 块引用 |
| 行首输入三个反引号，再输入空格 | 代码块 |

列表回车会续写下一项；空列表项再次回车会退出列表。此功能是少量输入快捷规则，并非完整 Markdown 解析器，整段粘贴也不保证将其中所有标记批量转换。

### 当前范围

为保持实现简洁，当前版本已移除大纲、任务复选框、自定义撤销／重做和 H1–H6 工具按钮。代码块仅提供等宽显示和复制，不包含语法高亮；链接不自动抓取网页标题。图片、列表等格式在本应用中保存和恢复，未提供通用 Markdown 或富文本文件导出。

## 四、技术实现

### 1. 数据与页面结构

```text
NotesList（列表、卡片、搜索、分类）
    └─ CursorLoader → ContentResolver → NotePadProvider → SQLite

NoteEditor（标题、正文、分类、插入操作）
    ├─ RichNoteEditText（选区格式、Markdown 快捷转换）
    ├─ RichTextSpans（原生绘制、格式 JSON 编解码）
    └─ EditorToolbar（底部常驻栏和可展开格式栏）
```

数据库当前版本为 **5**，`notes` 表的主要字段如下：

| 字段 | 用途 |
| --- | --- |
| `_id` | 笔记主键 |
| `title` | 独立标题 |
| `note` | 完整纯文本正文，供搜索和旧接口使用 |
| `created` / `modified` | 创建／最后保存时间，单位毫秒 |
| `category` | 分类编号：0 未分类、1 学习、2 工作、3 生活 |
| `rich_text` | 正文对应的格式 JSON，包括 Span 类型、起止位置和必要属性 |
| `deleted_at` | 0 为正常笔记，正数为回收时间；恢复时只将它重置为 0 |

升级通过 `ALTER TABLE` 补充缺少的分类、格式和回收字段，不清空旧笔记。普通查询自动排除回收记录，`/trash` 接口仅查询回收记录；两者变化时同时通知 Loader 刷新。卡片摘要使用查询投影 `substr(note, 1, 240)`，仅用于展示，正文和搜索范围不因此截断。

### 2. 时间戳与搜索

- 保存笔记时写入 `System.currentTimeMillis()`；列表固定使用中国标准时间 `Asia/Shanghai` 显示，避免模拟器默认时区影响。
- 标题和正文按 `(title LIKE ? OR note LIKE ?)` 匹配；有分类时追加 `AND category = ?`。
- 查询参数绑定到占位符，并转义 `%`、`_` 和反斜线，按输入文字本身搜索。
- `CursorLoader` 在后台执行查询，连续输入合并为一次延迟查询；列表与卡片共享游标，由 Loader 管理游标生命周期。

### 3. 原生富文本与保存

- `StyleSpan`、`UnderlineSpan` 等负责行内格式，自定义 Span 绘制列表标记、代码背景和分割线，图片使用 `ImageSpan`。
- 切换局部格式时拆分跨越选区的 Span，保留左右未选部分；选区边界使用 `SPAN_EXCLUSIVE_EXCLUSIVE`，避免后续在边界外输入时格式继续扩张。
- `TextWatcher` 只解析光标所在行，并用状态标记避免程序替换文字时递归触发转换。
- 正文和格式在同一次更新中保存。恢复时先检查 JSON 中的正文是否仍与纯文本一致，避免外部修改文字后继续套用过期位置。
- 仅恢复白名单内的格式；未知类型和无效数据不执行脚本。旧笔记没有格式数据时仍按纯文本打开。

### 4. 图片与页面状态

图片读取、尺寸检查、采样和压缩放在单线程后台执行器中完成，最终复制到应用私有的 `note_images` 目录。恢复图片只接受导入时生成的文件名，不任意读取格式数据中的路径。

页面重建时保留笔记 URI、正文、格式和光标；从系统图片选择器返回时，不重新查询并覆盖正在编辑的内容。工具栏放在页面底部，窗口使用 `adjustResize`，由原生布局随输入法调整可用高度。

## 五、项目目录

```text
app/src/main/
├─ java/com/example/android/notepad/
│  ├─ NotesList.java              # 列表／卡片、搜索、分类、多选和回收站界面
│  ├─ TrashOperations.java        # 按 ID 原子批量回收／恢复
│  ├─ NoteEditor.java             # 编辑页生命周期、保存、图片和链接
│  ├─ RichNoteEditText.java       # 原生文本格式与输入转换
│  ├─ RichTextSpans.java          # 格式绘制、序列化与恢复
│  ├─ EditorToolbar.java         # 原生编辑工具栏
│  ├─ NotePadProvider.java        # SQLite 建表、升级和增删改查
│  ├─ NotePad.java                # 数据库字段及 URI 契约
│  ├─ NoteCategories.java         # 分类编号、图标与控件绑定
│  ├─ CategoryFlowLayout.java     # 单行分类栏测量与布局
│  ├─ CategoryFilterButton.java   # 分类图标与文字整体居中
│  ├─ FloatingAddButton.java      # 悬浮加号绘制
│  └─ AppearanceSettings.java     # 背景配色、偏好保存和删除确认
├─ res/layout/                    # 原生 XML 页面布局
└─ AndroidManifest.xml
docs/screenshots/                 # README 实机截图
```

## 六、构建与运行

### 构建配置

| 项目 | 当前配置 |
| --- | --- |
| 开发语言 | Java |
| Gradle Wrapper | 8.13 |
| Android Gradle Plugin | 8.13.2 |
| compileSdk / targetSdk | 35 / 26 |
| minSdk | 11（工程声明；未覆盖所有旧系统实测） |
| Build Tools | 36.0.0 |
| 本地验证 JDK | 21 |
| 应用包名 | `com.example.android.notepad` |

1. 使用 Android Studio 打开仓库根目录，配置 Gradle JDK。
2. 在 SDK Manager 中安装 Android SDK Platform 35、Build Tools 36.0.0 和 Platform Tools。
3. 按本机 SDK 路径创建 `local.properties`，例如 `sdk.dir=D\:/Android_sdk`。该文件不提交到仓库。
4. 同步 Gradle，启动模拟器或连接已启用 USB 调试的设备，运行 `app`。

Windows PowerShell 命令：

```powershell
# 已配置 JAVA_HOME 时，可直接执行。
.\gradlew.bat :app:assembleDebug --console=plain

# 有设备连接时安装调试版本。
.\gradlew.bat :app:installDebug --console=plain
```

调试 APK 输出到 `app/build/outputs/apk/debug/app-debug.apk`。只有已缓存构建所需依赖时才可追加 `--offline`；首次构建需要联网下载。当前 Wrapper 使用腾讯 Gradle 镜像，无法访问时可在 `gradle/wrapper/gradle-wrapper.properties` 中调整分发地址。

## 七、验证方法

已完成调试应用、测试包编译和模拟器列表启动测试。本次新增的 `RichEditorRegressionTest` 共 12 项，在 Android 17 模拟器上通过，覆盖四种行内格式、相邻／部分选区切换、快捷键、逐字输入 Markdown、链接替换和点击范围、格式保存重开、快速开合工具栏及首页模式切换。测试只创建和清理自己的测试笔记。

工具栏使用 180 毫秒高度动画，列表／卡片切换使用 160 毫秒内容淡入；反复点击会取消旧动画并恢复正确状态。动画使用系统 Animator，跟随系统动画时长设置。Android 10 及以上关闭 Force Dark，避免系统二次处理应用自带的浅色配色。

```powershell
# 编译应用及仓库自带的 instrumentation 测试包。
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest --console=plain

# 安装两个 APK 后，单独运行原示例的列表启动测试。
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -e class com.example.android.notepad.NotePadActivityTest com.example.android.notepad.tests/android.test.InstrumentationTestRunner

# 富文本及切换动画的回归测试。
adb shell am instrument -w -e class com.example.android.notepad.RichEditorRegressionTest com.example.android.notepad.tests/android.test.InstrumentationTestRunner

# 回收站、批量恢复、图片格式保留、模式重叠回归及数据库升级的 8 项测试。
adb shell am instrument -w -e class com.example.android.notepad.RecycleBinTest com.example.android.notepad.tests/android.test.InstrumentationTestRunner
```

仓库中的 Provider 测试来自早期示例，不能将列表启动测试通过等同于全部功能通过。新增功能还应逐项进行以下手动验收：

| 场景 | 预期结果 |
| --- | --- |
| 新增、保存并重新打开 | 标题、正文、分类和格式保留 |
| 修改正文后返回列表 | 时间戳更新，使用中国标准时间，排序相应变化 |
| 搜索只出现在正文中的关键词 | 能匹配到笔记；清空关键词后恢复展示 |
| 分类和搜索同时使用 | 结果同时满足分类与关键词条件 |
| 列表／卡片切换 | 展示方式改变，笔记内容不变，重新打开保留模式 |
| 切换背景并重开应用 | 配色保留，状态栏颜色保持原样 |
| 无选区点击 `B`，随后输入 | 提示先选择，后续输入不被整段加粗或放大 |
| 选中中间文字设置格式 | 仅选区改变，前后文字和继续输入不受影响 |
| 图片导入后重开笔记 | 图片仍能显示；取消选择图片不覆盖正文 |
| 静止、触摸和惯性滚动 | 加号静止 3 秒后淡出，移动后出现，滚动期间不提前消失 |

## 八、代码约定与来源

- 使用 UTF-8、4 空格缩进；根目录 `.editorconfig` 提供统一设置。
- 常量集中命名，界面、数据访问、格式绘制与编解码按职责拆分。
- 关键状态和边界处理补充中文注释，重点解释保存时机、选区范围、后台任务和兼容处理。
- 不提交 SDK 路径、IDE 配置、构建产物和签名密钥。

原始教学仓库：[fjnu-cse/NotePad](https://github.com/fjnu-cse/NotePad)。原示例解析参考：[Android Sample—NotePad 解析](https://blog.csdn.net/llfjfz/article/details/67638499)。原有源文件中的 Android Open Source Project 版权与 Apache 2.0 声明予以保留。
