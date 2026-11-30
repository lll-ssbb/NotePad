# NotePad：原生 Android 笔记应用

在 [fjnu-cse/NotePad](https://github.com/fjnu-cse/NotePad) 教学示例上扩展的 Java 笔记应用，保留 `Activity + ContentProvider + SQLite` 架构，增加全文搜索、分类、原生富文本编辑、两种展示模式和回收站。

编辑器通过 Android 原生 `EditText + Span` 实时显示格式，不依赖 WebView、HTML、CSS 或第三方富文本编辑器。笔记和导入图片保存在本机。

<a id="contents"></a>

## 目录

| 阅读内容 | 快速入口 |
| --- | --- |
| 原版对照与新增功能 | [功能对照](#features) |
| 功能截图与操作介绍 | [列表与卡片](#screen-home) · [搜索分类](#screen-search) · [编辑器](#screen-editor) · [加粗等操作实拍](#editor-format-demos) · [背景配色](#screen-palette) · [回收站与批量操作](#screen-trash) |
| 编辑器使用方法 | [标题、格式、Markdown、图片与链接](#editor-guide) |
| 实现原理与关键代码 | [架构与字段](#implementation) · [搜索筛选](#code-search) · [局部格式](#code-format) · [文档保存](#code-save) · [回收与彻底删除](#code-trash) · [数据库升级](#code-upgrade) |
| 运行与验证 | [构建步骤](#build) · [测试与验收](#testing) |
| 维护与范围 | [代码规范](#code-style) · [当前限制](#limitations) · [项目来源](#credits) |

<a id="features"></a>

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

[返回目录](#contents)

<a id="screenshots"></a>

## 二、页面示例

以下 **14 张完整页面截图 + 3 张局部放大图** 来自当前版本模拟器。局部图只裁剪原截图，方便查看控件细节；截图中的 `README…` 是临时演示笔记标识。演示数据在截图后已清理，不代表应用预置内容。

<a id="screen-home"></a>

### 2.1 首页：列表与卡片展示

| 列表模式 | 双列卡片模式 |
| --- | --- |
| ![列表模式：标题、更新时间、分类及悬浮新增按钮](docs/screenshots/notes-list.png) | ![双列卡片模式：标题与正文摘要](docs/screenshots/notes-cards.png) |

**功能介绍：** 列表适合快速查找标题，每条记录显示中国标准时间和分类；卡片额外展示正文摘要，适合浏览内容。两种模式使用同一份笔记数据。

**如何操作：** 点击分类栏右下方的两个展示图标切换，应用记住上次选择。右下角加号直接进入新增页面；按钮固定在屏幕位置，闲置 3 秒后渐隐，触摸或滚动后重新出现。

**查看效果：** 切换展示方式不会改动笔记正文；选择分类后点击加号，新笔记会继承该分类。

[返回目录](#contents)

<a id="screen-search"></a>

### 2.2 搜索与分类：组合缩小查找范围

| 搜索结果 | 搜索与分类栏局部放大 |
| --- | --- |
| ![搜索框输入 README，并选择学习分类后的结果](docs/screenshots/search-category.png) | ![局部放大：搜索框、分类图标及展示切换按钮](docs/screenshots/search-controls-detail.png) |

**功能介绍：** 关键词同时匹配标题和完整正文，再与“未分类、学习、工作、生活”组合筛选。“全部”是筛选入口，不是第五种笔记分类。

**如何操作：** 在搜索框输入关键词，点击分类图标；清空关键词可保留分类筛选，点“全部”可取消分类限制。图中输入 `README` 后选择“学习”，只展示同时满足两个条件的笔记。

**查看效果：** 查询覆盖完整正文，卡片摘要的长度不会限制搜索范围。回收站也支持同样的搜索和分类操作。

[返回目录](#contents)

<a id="screen-editor"></a>

### 2.3 编辑页：独立标题、统计与原生格式工具栏

![原生编辑器完整页面：分类、标题、保存统计、正文及底部图标工具栏](docs/screenshots/native-editor.png)

**功能介绍：** 标题、正文独立编辑，分类在顶部选择；标题下展示最后保存时间与实时字数。底部使用图标表示图片、链接、分割线和格式展开入口。

**如何操作：** 选中文字后点 `T` 展开格式栏，再选择加粗、斜体、下划线或删除线；长按图标可查看用途。格式栏可左右滑动以访问更多段落功能。点击保存或离开页面时保存笔记。

| 分类、标题与统计局部放大 | 底部格式工具栏局部放大 |
| --- | --- |
| ![局部放大：编辑分类、独立标题、最后保存时间与正文字数](docs/screenshots/editor-statistics-detail.png) | ![局部放大：加粗、斜体、下划线、删除线、列表、引用和插入入口](docs/screenshots/editor-toolbar-detail.png) |

**查看效果：** 格式直接绘制在正文中，不需要切换预览页。完整截图展示工具栏展开状态；具体格式支持与输入规则见[编辑器使用方法](#editor-guide)。

<a id="editor-format-demos"></a>

#### 编辑器操作实拍：选中文字后设置格式

下面 6 张图展示真实操作过程与结果。每篇演示笔记都使用三行正文，只选择中间的“这几个字展示格式。”，便于对比选区内外的变化；屏幕下方同时保留键盘和图标栏，可直接找到对应按钮。

**通用操作步骤：**

1. 在正文中长按文字，拖动选择手柄，选中需要设置格式的部分。
2. 点击底部 `T` 展开格式栏；按钮就在输入法上方。
3. 点击 `B`、`I`、`U` 或 `S` 图标，对选中文字设置对应格式。
4. 点击正文空白位置取消选区高亮，检查实际效果；点击保存，重新打开后格式仍然保留。

| 第一步：选中文字 | 同一选区叠加多种格式 |
| --- | --- |
| ![选区操作实拍：只选中中间一行文字，上下两行未选中](docs/screenshots/editor-text-selection.png) | ![组合样式实拍：中间一行同时加粗、斜体并添加下划线](docs/screenshots/editor-combined-format.png) |

**选区图怎么看：** 蓝色高亮表示将要修改的文字范围，标题和上下两行没有被选中；底部格式工具栏位于输入法上方，不需要先退出输入状态。

**组合格式怎么做：** 对同一段文字依次应用粗体、斜体和下划线；每次操作前确认选区仍是目标文字，必要时重新选中。三种样式可以叠加，不必只选一种。

| 加粗：点击 `B` | 斜体：点击 `I` |
| --- | --- |
| ![加粗效果实拍：中间一行字重明显增加，上下两行维持普通样式](docs/screenshots/editor-bold.png) | ![斜体效果实拍：中间一行文字向右倾斜，上下两行维持普通样式](docs/screenshots/editor-italic.png) |

**加粗：** 用于强调重点、结论或关键词。选中文字后点 `B`，目标文字字重增加；再次选中已加粗的同一段并点 `B` 可取消。物理键盘也可使用 `Ctrl+B`。

**斜体：** 用于补充说明或强调语气。选中文字后点 `I`，目标文字倾斜；再次操作可取消。物理键盘快捷键为 `Ctrl+I`。

| 下划线：点击 `U` | 删除线：点击 `S` |
| --- | --- |
| ![下划线效果实拍：中间一行底部出现横线，其他行保持原样](docs/screenshots/editor-underline.png) | ![删除线效果实拍：中间一行文字中部出现横线，其他行保持原样](docs/screenshots/editor-strikethrough.png) |

**下划线：** 用于标记需要留意的文字，点 `U` 后在文字下方绘制横线。快捷键为 `Ctrl+U`。下划线本身不代表超链接，点击它不会自动打开网页。

**删除线：** 用于保留已经取消、过时或完成的文字，点 `S` 后在文字中间绘制横线。快捷键为 `Ctrl+Shift+S`；再次对相同选区操作即可取消。

**保存核对：** 这组截图通过实际点击工具栏生成，离开编辑页后检查了数据库中的格式记录；图片不是在普通文本截图上后期绘制的效果。未选择文字时会提示先选择，不会将整篇笔记一起加粗。

[返回目录](#contents)

<a id="screen-palette"></a>

### 2.4 背景配色：保存用户的阅读偏好

![背景配色选择对话框：清爽灰、雾蓝、薄荷绿、暖米白](docs/screenshots/background-palettes.png)

**功能介绍：** 提供清爽灰、雾蓝、薄荷绿、暖米白四种浅色背景；页面与悬浮加号采用对应配色，系统状态栏保持蓝色。

**如何操作：** 首页右上角更多菜单 → 背景配色 → 选择一种颜色。重新打开应用后继续使用所选方案。

**查看效果：** 图中背景变暗是系统对话框的遮罩；关闭对话框后恢复所选页面配色。

[返回目录](#contents)

<a id="screen-trash"></a>

### 2.5 回收站与批量选择：先回收，再按需恢复

| 回收站列表 | 连续勾选两篇笔记 |
| --- | --- |
| ![回收站页面：可搜索、按分类筛选的已回收笔记](docs/screenshots/recycle-bin.png) | ![回收站多选状态：已选两项，可全选或批量恢复](docs/screenshots/batch-selection.png) |

**功能介绍：** 回收后的笔记从首页隐藏，但仍保留标题、正文、分类、格式和图片引用。回收站支持恢复；长按进入多选后可继续点击其他条目，不必反复长按。

**如何操作：** 首页长按 → 连续勾选 → 移入回收站；进入更多菜单 → 回收站，点击单篇选择恢复，或长按多选后批量恢复。图中批量选择发生在回收站，因此顶部主要操作为“恢复”。

**查看效果：** 顶部显示所选数量，选中条目显示勾选标记。全选只选择当前搜索与分类结果；修改筛选条件会清除选区。恢复后可在首页原分类中找到笔记。

### 2.6 彻底删除：单篇和批量操作均需确认

![批量彻底删除确认对话框：显示两篇笔记及无法恢复提示](docs/screenshots/permanent-delete.png)

**功能介绍：** 回收站中的笔记可以永久移除，支持单篇或批量操作，确认框明确显示数量与“无法恢复”提示。

**如何操作：** 回收站点击单篇 → 彻底删除 → 再次确认；批量操作为长按多选 → 顶部更多菜单 → 彻底删除 → 确认。

**查看效果：** 点“取消”保留记录；确认后从数据库移除，无法再恢复。当前不自动清理孤立图片文件，详细边界见[当前范围](#limitations)。

[返回目录](#contents)

<a id="editor-guide"></a>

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

[返回目录](#contents)

<a id="implementation"></a>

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

<a id="key-code"></a>

### 关键代码：功能如何落到实现

以下片段摘自当前源码，保留实际字段名和方法名；它们依赖所在类的成员与辅助方法，用于阅读实现，不是可独立运行的示例。点击源文件链接可查看完整上下文。

<a id="code-search"></a>

#### 4.1 搜索与分类共用后台查询

源码：[NotesList.java](app/src/main/java/com/example/android/notepad/NotesList.java)，`onCreateLoader()`。

```java
public Loader<Cursor> onCreateLoader(int id, Bundle args) {
    mEmptyView.setText(R.string.notes_loading);
    String selection = null;
    String[] selectionArgs = null;
    if (!mSearchQuery.isEmpty()) {
        // 参数绑定避免将用户输入拼接进 SQL；转义通配符以按原文字面查询。
        String escapedQuery = mSearchQuery.replace("\\", "\\\\").replace("%", "\\%")
                .replace("_", "\\_");
        String pattern = "%" + escapedQuery + "%";
        selection = "(" + NotePad.Notes.COLUMN_NAME_TITLE + " LIKE ? ESCAPE '\\' OR "
                + NotePad.Notes.COLUMN_NAME_NOTE + " LIKE ? ESCAPE '\\')";
        selectionArgs = new String[]{pattern, pattern};
    }

    if (mCategoryFilter != NoteCategories.ALL) {
        // 分类条件与已加括号的标题/正文条件使用 AND 组合，避免 OR 越过分类。
        String categorySelection = NotePad.Notes.COLUMN_NAME_CATEGORY + " = ?";
        if (selection == null) {
            selection = categorySelection;
            selectionArgs = new String[]{String.valueOf(mCategoryFilter)};
        } else {
            selection += " AND " + categorySelection;
            selectionArgs = new String[]{selectionArgs[0], selectionArgs[1],
                    String.valueOf(mCategoryFilter)};
        }
    }

    // 列表与卡片共享后台查询，仅加载 240 字符摘要，不读取完整长文。
    return new CursorLoader(this, getIntent().getData(), PROJECTION, selection, selectionArgs,
            mInTrash
                    ? NotePad.Notes.COLUMN_NAME_DELETED_AT + " DESC, _id DESC"
                    : NotePad.Notes.DEFAULT_SORT_ORDER);
}
```

**原理：** 先把用户输入的 `%`、`_` 和反斜线转义，再通过 `?` 参数绑定查询。标题和正文的 `OR` 条件加括号后再追加分类 `AND`，避免正文匹配绕过分类条件；`CursorLoader` 在后台读取数据，减少主线程阻塞。

<a id="code-format"></a>

#### 4.2 只切换选区格式，保留选区外样式

源码：[RichNoteEditText.java](app/src/main/java/com/example/android/notepad/RichNoteEditText.java)，`toggleInline()`。

```java
private void toggleInline(String action, int start, int end) {
    Editable text = getText();
    // 多个相邻 Span 也可能共同覆盖选区；不能只检查某一个是否单独覆盖。
    int coveredUntil = start;
    Object[] spans = text.getSpans(start, end, Object.class);
    java.util.Arrays.sort(spans,
            (left, right) -> text.getSpanStart(left) - text.getSpanStart(right));
    for (Object span : spans) {
        if (matches(span, action) && text.getSpanStart(span) <= coveredUntil) {
            coveredUntil = Math.max(coveredUntil, text.getSpanEnd(span));
        }
    }
    boolean covered = coveredUntil >= end;
    for (Object span : spans) {
        if (!matches(span, action)) {
            continue;
        }
        int a = text.getSpanStart(span), b = text.getSpanEnd(span);
        text.removeSpan(span);
        if (a < start) {
            text.setSpan(inlineSpan(action), a, start, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if (b > end) {
            text.setSpan(inlineSpan(action), end, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }
    if (!covered) {
        // 选区边界不继续扩张，之后在选区外输入不会沿用本次格式。
        text.setSpan(inlineSpan(action), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }
}
```

**原理：** 先判断选区是否已被同类样式完整覆盖，再移除相交样式并保留左右两段；未完整覆盖时才给选区添加新样式。例如整句已加粗、只选中中间两字取消加粗，两侧仍保留粗体。`SPAN_EXCLUSIVE_EXCLUSIVE` 控制区间边界，避免在选区外继续输入时无意扩展格式。

<a id="code-save"></a>

#### 4.3 正文与格式一起保存，避免区间错位

源码：[NoteEditor.java](app/src/main/java/com/example/android/notepad/NoteEditor.java)，`writeDocument()`；格式编解码见 [RichTextSpans.java](app/src/main/java/com/example/android/notepad/RichTextSpans.java)。

```java
private void writeDocument(String[] document) {
    ContentValues values = new ContentValues();
    for (int i = 0; i < PROJECTION.length; i++) {
        values.put(PROJECTION[i], document[i]);
    }
    long modifiedTime = System.currentTimeMillis();
    values.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, modifiedTime);
    if (getContentResolver().update(mUri, values, null, null) > 0) {
        mModifiedTime = modifiedTime;
        refreshStatistics();
    }
}
```

**原理：** `document` 按编辑页 `PROJECTION` 的顺序包含标题、正文、格式 JSON 和分类。它们在同一次更新中写入，防止正文已保存而样式范围仍对应旧文字；保存成功后再刷新显示时间。上层保存逻辑会先判断是否变化，避免单纯打开笔记就改变修改时间。

<a id="code-trash"></a>

#### 4.4 回收、恢复与彻底删除的状态保护

源码：[TrashOperations.java](app/src/main/java/com/example/android/notepad/TrashOperations.java)。

```java
static int setTrashed(ContentResolver resolver, long[] ids, boolean trashed) {
    if (ids.length == 0) {
        return 0;
    }
    String selection = selectedIdsWhere(ids) + " AND " + NotePad.Notes.COLUMN_NAME_DELETED_AT
            + (trashed ? " = 0" : " > 0");
    ContentValues values = new ContentValues();
    values.put(NotePad.Notes.COLUMN_NAME_DELETED_AT, trashed ? System.currentTimeMillis() : 0L);
    // 一次 UPDATE 原子完成整批操作；重复回收／恢复不改变原来的时间。
    return resolver.update(NotePad.Notes.CONTENT_URI, values, selection, null);
}
```

```java
static int permanentlyDelete(ContentResolver resolver, long[] ids) {
    if (ids.length == 0) {
        return 0;
    }
    String selection = selectedIdsWhere(ids) + " AND " + NotePad.Notes.COLUMN_NAME_DELETED_AT
            + " > 0";
    return resolver.delete(NotePad.Notes.CONTENT_URI, selection, null);
}
```

**原理：** 回收／恢复仅修改 `deleted_at`，保留正文、格式和原修改时间；每次批量操作只执行一次数据库写入。`selectedIdsWhere()` 校验正数 ID 并生成选区条件；彻底删除还要求 `deleted_at > 0`，即使确认期间记录已恢复，也不会误删正常笔记。界面的二次确认与数据库状态条件共同保护操作边界。

<a id="code-upgrade"></a>

#### 4.5 数据库升级保留原有笔记

源码：[NotePadProvider.java](app/src/main/java/com/example/android/notepad/NotePadProvider.java)，`DatabaseHelper.onUpgrade()`。

```java
public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {

    // 原地追加分类列；旧笔记自动归入未分类，保留标题、正文及时间。
    if (oldVersion < 3) {
        db.execSQL("ALTER TABLE " + NotePad.Notes.TABLE_NAME + " ADD COLUMN "
                + NotePad.Notes.COLUMN_NAME_CATEGORY + " INTEGER NOT NULL DEFAULT 0");
    }
    // 新增格式列，不转换或删除任何旧正文。
    if (oldVersion < 4) {
        db.execSQL("ALTER TABLE " + NotePad.Notes.TABLE_NAME + " ADD COLUMN "
                + NotePad.Notes.COLUMN_NAME_RICH_TEXT + " TEXT NOT NULL DEFAULT ''");
    }
    // 软删除只追加状态列，升级时所有旧笔记仍为正常状态，不清库。
    if (oldVersion < 5) {
        db.execSQL("ALTER TABLE " + NotePad.Notes.TABLE_NAME + " ADD COLUMN "
                + NotePad.Notes.COLUMN_NAME_DELETED_AT + " INTEGER NOT NULL DEFAULT 0");
    }
}
```

**原理：** 按旧版本逐步追加分类、格式和回收时间字段，不通过删除旧表重建数据库。默认分类为未分类、格式为空、回收时间为 0，使旧笔记仍能正常读取；从较早版本升级时可依次执行多个分支。

[返回目录](#contents)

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

[返回目录](#contents)

<a id="build"></a>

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

[返回目录](#contents)

<a id="testing"></a>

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

[返回目录](#contents)

<a id="code-style"></a>

## 七、代码规范

- UTF-8 编码、4 空格缩进、文件末尾换行，清理行尾空格；通用规则见 `.editorconfig`。
- Java 排版使用 Eclipse JDT，项目配置见 [`config/java-formatter.properties`](config/java-formatter.properties)，目标行宽为 100 列；保留原版权及注释。
- 类名使用 `UpperCamelCase`，方法和局部变量使用 `lowerCamelCase`；常量使用大写下划线，界面成员沿用 Android 示例的 `m` 前缀。
- 界面、数据库访问、回收操作、格式绘制和编解码按职责组织，复用 ID 校验及选区条件生成逻辑。
- 中文注释重点解释保存时机、范围边界、后台执行和兼容原因，避免逐句重复代码。
- 修改格式代码后检查编译与回归测试，纯排版以 Java token 对比确认没有改变执行逻辑。
- 不提交 SDK 路径、IDE 缓存、构建产物、签名文件或临时测试数据。

安装了 Eclipse JDT 的环境可用其 `org.eclipse.jdt.core.JavaCodeFormatter` 应用读取上述配置；Android Studio 日常编辑仍以 `.editorconfig` 为基础。

[返回目录](#contents)

<a id="limitations"></a>

## 八、当前范围与后续方向

- 当前没有账号、云同步、导入导出、备份恢复、历史版本、笔记置顶或自定义多标签。
- 分类目前是四个固定分类；回收站没有自动到期清空。
- 富文本没有大纲、任务清单、H1–H6 按钮或自定义撤销／重做；代码块不含语法高亮，链接不自动抓取网页标题。
- 输入转换不是完整 Markdown 支持，格式主要在本应用内保存恢复。
- 彻底删除移除数据库记录；当前未实现孤立图片文件的自动回收，不应将其描述为安全擦除或完整存储清理。
- 最低系统版本仅为工程声明，实际验证以文中模拟器环境为准。

[返回目录](#contents)

<a id="credits"></a>

## 九、来源

原始教学项目：[fjnu-cse/NotePad](https://github.com/fjnu-cse/NotePad)。原示例解析：[Android Sample—NotePad 解析](https://blog.csdn.net/llfjfz/article/details/67638499)。原有 Android Open Source Project 源文件的版权和 Apache 2.0 声明继续保留。

[返回目录](#contents)
