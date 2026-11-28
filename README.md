# NotePad：原生 Android 笔记应用

在 [fjnu-cse/NotePad](https://github.com/fjnu-cse/NotePad) 教学示例上扩展的 Java 笔记应用，保留 `Activity + ContentProvider + SQLite` 架构，增加全文搜索、分类、原生富文本编辑、两种展示模式和回收站。

编辑器通过 Android 原生 `EditText + Span` 实时显示格式，不依赖 WebView、HTML、CSS 或第三方富文本编辑器。笔记和导入图片保存在本机。

## 一、与原版 NotePad 相比，新增了什么？

对比基准为上游教学仓库的 `main` 分支。原版已经提供新增、编辑、删除、自动保存、独立的标题字段、标题修改入口，以及“粘贴为新笔记”。这些基础能力被保留或改进，不作为本项目全新实现的功能。

| 功能 | 原版示例 | 本项目的新增或改进 |
| --- | --- | --- |
| 列表时间戳 | 数据库有创建、修改时间，列表主要显示标题 | **新增时间展示**：每条笔记显示更新时间，按中国标准时间格式化 |
| 标题与正文 | 数据库有两个字段，主要编辑页以正文为主；保存时可从正文前 30 字生成标题 | **改进编辑流程**：同页分别输入标题、正文；标题为空使用“无标题笔记”，不截取正文 |
| 查询笔记 | 没有首页关键词搜索栏 | **新增搜索**：按标题或完整正文查询；输入防抖，支持与分类共同筛选 |
| 分类 | 没有分类字段或筛选栏 | **新增分类**：未分类、学习、工作、生活；分类配图标，列表可一键筛选 |
| 展示方式 | 单一标题列表 | **新增双模式**：列表／双列卡片切换，卡片显示正文摘要，记住展示偏好 |
| 页面配色 | 示例默认主题 | **新增配色**：清爽灰、雾蓝、薄荷绿、暖米白，保存用户选择 |
| 新增入口 | 顶部新建菜单 | **改进交互**：固定位置的悬浮加号；随配色变化，闲置 3 秒后渐隐，触摸或滚动后出现 |
| 正文格式 | 纯文本编辑 | **新增富文本**：加粗、斜体、下划线、删除线，支持选区按钮和快捷键 |
| 输入转换 | 无格式转换 | **新增 Markdown 快捷输入**：部分行内标记、列表和引用可实时转成原生格式 |
| 结构化内容 | 普通正文 | **新增列表、引用、代码**：有序／无序列表、块引用、行内代码、代码块及复制 |
| 扩展插入 | 普通正文 | **新增图片、链接、分割线**：本地图片导入，HTTP(S) 链接插入与跳转 |
| 编辑统计 | 无正文统计栏 | **新增统计**：标题下显示最后保存时间和实时正文字数 |
| 删除流程 | 单篇物理删除 | **新增批量回收**：长按进入多选、连续勾选、全选，确认后移入回收站 |
| 恢复与清理 | 删除后没有回收站 | **新增回收站**：单篇／批量恢复；单篇／批量彻底删除，删除前再次确认 |
| 页面反馈 | 原生示例交互 | **改进切换**：格式栏展开收起动画、列表／卡片短淡入，处理快速反复切换 |

### 主要功能入口

- **新增**：首页右下角加号；创建时继承当前筛选的分类。
- **搜索**：首页搜索框，匹配标题或完整正文；回收站同样可搜索和按分类筛选。
- **配色**：右上角更多菜单 → 背景配色。系统状态栏保持蓝色。
- **批量回收**：长按一篇笔记 → 点击其他笔记继续勾选 → 顶部“移入回收站” → 确认。
- **恢复**：更多菜单 → 回收站 → 点击笔记后选“恢复”；也可长按多选后批量恢复。
- **彻底删除**：回收站中点击笔记后选“彻底删除”；批量操作为长按多选 → 顶部更多菜单 → 彻底删除。

多选按笔记 ID 保存，切换列表／卡片不会选错记录。按返回键或顶部关闭按钮退出多选；修改搜索或分类会清除选区。“全选”只选择当前筛选结果。

回收站不会自动清空。恢复保留原标题、正文、格式、分类、图片引用和原编辑时间；**彻底删除后无法恢复**。确认期间已恢复的笔记不会被永久删除操作误删。

## 二、页面示例

以下为当前版本的模拟器实机截图，使用临时演示笔记展示功能；截图完成后已清理演示数据。

| 列表：标题、更新时间和分类 | 卡片：增加正文摘要 |
| --- | --- |
| ![列表模式](docs/screenshots/notes-list.png) | ![卡片模式](docs/screenshots/notes-cards.png) |

| 搜索与分类共同筛选 | 原生编辑器 |
| --- | --- |
| ![搜索与分类](docs/screenshots/search-category.png) | ![编辑页示例](docs/screenshots/native-editor.png) |

![背景配色选择](docs/screenshots/background-palettes.png)

| 回收站：查看和恢复已回收笔记 | 批量选择：连续勾选多篇笔记 |
| --- | --- |
| ![回收站](docs/screenshots/recycle-bin.png) | ![批量选择](docs/screenshots/batch-selection.png) |

彻底删除需要再次确认，取消操作不会删除笔记：

![彻底删除确认](docs/screenshots/permanent-delete.png)

## 三、编辑器怎么使用？

### 标题、保存与统计

标题和正文分别输入。标题留空时保存为“无标题笔记”；新建后标题、正文都为空的草稿在退出时丢弃。已有笔记不会因为清空正文而直接永久删除。

离开编辑页时通过 `onPause()` 保存，内容没有变化时不更新修改时间。菜单也提供保存、放弃修改和移入回收站。编辑页移入回收站前先保存当前草稿，恢复后仍是刚编辑的内容。

标题下显示最后保存时间和实时正文字数，如“11月28日 上午10:30 | 70字”。时间使用 `Asia/Shanghai`；字数按 Unicode 码点计数，排除空白、图片和分割线占位符，不含标题。字数随输入刷新，时间在保存成功后更新。

### 选区格式与工具栏

1. 选中文字，点击系统浮动选区菜单里的格式操作，或点击底部 `T` 图标展开格式栏。
2. `B / I / U / S` 图标分别切换加粗、斜体、下划线和删除线；长按图标可查看用途。
3. 行内格式仅影响选区；列表、引用和代码块按选区覆盖的自然段应用。
4. 格式栏可左右滑动，提供列表、引用、行内代码、代码块、复制代码和清除段落格式。
5. 无选区执行格式操作时提示先选择，避免无意改变整篇文字；分割线可直接插入光标处。

工具栏在窗口随输入法缩小时位于键盘上方；格式效果直接显示在正文中，无须切换编辑和预览模式。

| 物理键盘快捷键 | 作用 |
| --- | --- |
| `Ctrl+B` | 加粗 |
| `Ctrl+I` | 斜体 |
| `Ctrl+U` | 下划线 |
| `Ctrl+Shift+S` | 删除线 |

### Markdown 快捷输入

输入闭合标记后自动移除符号、显示格式。这是少量输入快捷规则，并非完整 Markdown 解析器；整段粘贴不保证批量转换所有标记。

| 输入 | 转换结果 |
| --- | --- |
| `**文字**` 或 `__文字__` | 加粗 |
| `*文字*` 或 `_文字_` | 斜体 |
| `~~文字~~` | 删除线 |
| `++文字++` | 下划线 |
| 一对反引号包围文字 | 行内代码 |
| 行首 `- ` 或 `* ` | 无序列表 |
| 行首 `1. ` | 有序列表 |
| 行首 `> ` | 块引用 |
| 行首三个反引号后加空格 | 代码块 |

列表项回车会续写下一项；空列表项再次回车退出列表。

### 图片、链接与分割线

- **图片**：点击底部图片图标，从系统文件选择器导入。原始文件限制为 20 MB，后台检查并采样压缩，最长边不超过 1200 像素，复制到应用私有目录。
- **链接**：点击链接图标，填写完整的 `http://` 或 `https://` 地址；可自定义锚文本，留空使用地址。短按正文链接调用外部浏览器，长按保留文字选择行为。
- **分割线**：点击分割线图标，在选区或光标位置插入。

## 四、实现原理与代码位置

### 页面与数据流

```text
NotesList：列表／卡片、搜索、分类、多选、回收站
    ├─ CursorLoader → ContentResolver → NotePadProvider → SQLite
    └─ TrashOperations → 后台批量回收、恢复、彻底删除

NoteEditor：标题、正文、分类、保存与插入操作
    ├─ RichNoteEditText：选区格式、快捷键、输入转换
    ├─ RichTextSpans：原生格式绘制、JSON 编解码
    ├─ EditorToolbar / EditorIconDrawable：工具栏与图标
    └─ 后台图片导入 → 应用私有 note_images 目录
```

### 数据库升级

数据库版本为 **5**。原版已有 `_id`、`title`、`note`、`created`、`modified`；本项目增加 `category`、`rich_text`、`deleted_at`。

| 字段 | 用途 |
| --- | --- |
| `_id` | 笔记主键，多选按该 ID 定位，不依赖列表位置 |
| `title` / `note` | 独立标题／完整纯文本正文 |
| `created` / `modified` | 创建／最后编辑时间，单位毫秒 |
| `category` | 0 未分类、1 学习、2 工作、3 生活 |
| `rich_text` | 与正文对应的格式 JSON，存储 Span 类型、范围和必要属性 |
| `deleted_at` | 0 为正常笔记，正数为移入回收站的毫秒时间 |

升级通过 `ALTER TABLE` 追加缺少的字段，保留旧笔记。没有格式数据的旧记录仍按纯文本打开。

普通集合 `/notes` 和单篇查询自动排除回收记录，`/trash` 只返回回收记录。回收、恢复和彻底删除都通知列表与回收站刷新。回收／恢复只改 `deleted_at`，不改正文和原编辑时间；彻底删除的 SQL 同时限制已选 ID 和 `deleted_at > 0`，避免误删正常或已恢复记录。

批量写入在后台一次执行，失败时保留选区并提示重试；图片文件不会在移入回收站时被删除。

### 搜索、摘要与性能

- 使用 `(title LIKE ? OR note LIKE ?)` 查询，分类追加 `AND category = ?`。
- 使用参数绑定，转义 `%`、`_`、反斜线，按用户输入的字面文字匹配。
- `CursorLoader` 后台查询，输入采用 250 ms 防抖，避免每次按键立即访问数据库。
- 列表和卡片共用游标；卡片只读取 `substr(note, 1, 240)` 摘要，搜索仍覆盖完整正文。
- 加号渐隐只作用于按钮；格式栏展开收起 180 ms，模式切换淡入 160 ms，快速切换会取消旧动画。
- Android 10 及以上关闭系统 Force Dark，保持应用自带四套浅色配色。

### 富文本与页面恢复

`StyleSpan`、`UnderlineSpan` 等绘制行内格式，自定义 Span 绘制列表、代码和分割线，图片使用 `ImageSpan`。切换局部样式时拆分跨选区的范围，保留选区外格式；边界采用 `SPAN_EXCLUSIVE_EXCLUSIVE`，避免继续输入时错误扩展。

正文和格式在同一次数据库更新中保存；读取时检查格式 JSON 与正文是否匹配，只恢复已知格式类型。`TextWatcher` 仅解析光标所在行，并用状态标记避免转换引发递归回调。

页面重建时保留笔记 URI、正文、格式和光标；从图片选择器返回时不重新加载并覆盖草稿。图片解码、采样和压缩在后台完成；恢复图片只接受导入时生成的受限文件名。

### 主要文件

| 文件 | 职责 |
| --- | --- |
| `NotesList.java` | 首页、回收站、多选、搜索、分类及展示模式 |
| `TrashOperations.java` | 按 ID 批量回收、恢复、彻底删除 |
| `NoteEditor.java` | 编辑页生命周期、保存、统计、图片与链接插入 |
| `RichNoteEditText.java` / `RichTextSpans.java` | 格式操作、绘制及序列化 |
| `EditorToolbar.java` / `EditorIconDrawable.java` | 原生工具栏、图标、展开动画 |
| `NotePad.java` / `NotePadProvider.java` | 字段与 URI 契约、SQLite 升级和数据访问 |
| `NoteCategories.java` / `CategoryFlowLayout.java` / `CategoryFilterButton.java` | 分类编号、图标和紧凑分类栏 |
| `AppearanceSettings.java` / `FloatingAddButton.java` | 配色偏好、确认框与新增按钮 |
| `RoundedListLayout.java` | 列表最外层圆角裁剪 |

Java 源码位于 `app/src/main/java/com/example/android/notepad/`，界面和图标资源位于 `app/src/main/res/`，测试位于 `app/src/androidTest/java/com/example/android/notepad/`。

## 五、构建与运行

| 配置 | 值 |
| --- | --- |
| 开发语言 | Java |
| Gradle Wrapper / Android Gradle Plugin | 8.13 / 8.13.2 |
| compileSdk / targetSdk | 35 / 26 |
| minSdk | 11（工程声明，未覆盖所有旧系统实测） |
| Build Tools | 36.0.0 |
| 本地验证 JDK | 21 |
| 应用包名 | `com.example.android.notepad` |

1. 使用 Android Studio 打开项目根目录，配置 Gradle JDK。
2. 安装 Android SDK Platform 35、Build Tools 36.0.0 和 Platform Tools。
3. 在本地创建 `local.properties`，填写 SDK 路径，例如 `sdk.dir=D\:/Android_sdk`，不要提交该文件。
4. 同步 Gradle，启动模拟器或连接开启 USB 调试的设备，运行 `app`。

```powershell
# 编译调试版。
.\gradlew.bat :app:assembleDebug --console=plain

# 安装到已连接的设备。
.\gradlew.bat :app:installDebug --console=plain
```

APK 输出：`app/build/outputs/apk/debug/app-debug.apk`。只有依赖已经缓存时才可追加 `--offline`。首次构建需要联网；Wrapper 的镜像地址见 `gradle/wrapper/gradle-wrapper.properties`。

## 六、测试与验收

### 自动化测试

使用原工程的 Android instrumentation 测试框架。以下三组共 **23 项**，在本地 Android 17 模拟器上验证：

| 测试类 | 数量 | 主要覆盖 |
| --- | --- | --- |
| `NotePadActivityTest` | 1 | 首页启动 |
| `RichEditorRegressionTest` | 12 | 格式切换、局部选区、快捷键、Markdown 输入、链接替换和触摸范围、保存重开、工具栏及模式切换 |
| `RecycleBinTest` | 10 | 回收与恢复、批量操作、搜索隔离、格式和图片保留、版本 4→5 升级、视图重叠、永久删除保护 |

```powershell
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest --console=plain
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk

adb shell am instrument -w -e class com.example.android.notepad.NotePadActivityTest,com.example.android.notepad.RichEditorRegressionTest,com.example.android.notepad.RecycleBinTest com.example.android.notepad.tests/android.test.InstrumentationTestRunner
```

测试仅创建、操作和清理自己的临时笔记。原版 `NotePadProviderTest` 保留在仓库中，不包含在上述 23 项统计内；不能据此宣称原版完整测试套件全部通过。

### 建议演示顺序

1. 新建一篇笔记，分别填写标题、正文，选择“学习”，返回后查看更新时间。
2. 搜索只出现在正文中的关键词，再结合分类筛选，展示查询覆盖完整正文。
3. 切换列表／卡片，切换配色，观察加号颜色和闲置渐隐。
4. 选中文字添加粗体、斜体；输入 Markdown 快捷标记，插入链接或图片，保存重开检查格式。
5. 长按两篇笔记，取消一次回收确认，再确认批量回收；在首页搜索确认它们已隐藏。
6. 进入回收站搜索并恢复一篇，检查原分类、正文、格式仍然保留。
7. 对剩余测试笔记执行彻底删除，先取消、再确认，检查它从回收站消失且不能恢复。

## 七、代码规范

- UTF-8 编码、4 空格缩进、文件末尾换行，清理行尾空格；通用规则见 `.editorconfig`。
- Java 排版使用 Eclipse JDT，项目配置见 [`config/java-formatter.properties`](config/java-formatter.properties)，目标行宽为 100 列；保留原版权及注释。
- 类名使用 `UpperCamelCase`，方法和局部变量使用 `lowerCamelCase`；常量使用大写下划线，界面成员沿用 Android 示例的 `m` 前缀。
- 界面、数据库访问、回收操作、格式绘制和编解码按职责组织，复用 ID 校验及选区条件生成逻辑。
- 中文注释重点解释保存时机、范围边界、后台执行和兼容原因，避免逐句重复代码。
- 修改格式代码后检查编译与回归测试，纯排版以 Java token 对比确认没有改变执行逻辑。
- 不提交 SDK 路径、IDE 缓存、构建产物、签名文件或临时测试数据。

安装了 Eclipse JDT 的环境可用其 `org.eclipse.jdt.core.JavaCodeFormatter` 应用读取上述配置；Android Studio 日常编辑仍以 `.editorconfig` 为基础。

## 八、当前范围与后续方向

- 当前没有账号、云同步、导入导出、备份恢复、历史版本、笔记置顶或自定义多标签。
- 分类目前是四个固定分类；回收站没有自动到期清空。
- 富文本没有大纲、任务清单、H1–H6 按钮或自定义撤销／重做；代码块不含语法高亮，链接不自动抓取网页标题。
- 输入转换不是完整 Markdown 支持，格式主要在本应用内保存恢复。
- 彻底删除移除数据库记录；当前未实现孤立图片文件的自动回收，不应将其描述为安全擦除或完整存储清理。
- 最低系统版本仅为工程声明，实际验证以文中模拟器环境为准。

## 九、来源

原始教学项目：[fjnu-cse/NotePad](https://github.com/fjnu-cse/NotePad)。原示例解析：[Android Sample—NotePad 解析](https://blog.csdn.net/llfjfz/article/details/67638499)。原有 Android Open Source Project 源文件的版权和 Apache 2.0 声明继续保留。
