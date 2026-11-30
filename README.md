# NotePad 记事本 —— 移动软件开发期中实验

基于 Android 官方示例 **NotePad**，完成期中实验的 **2 项基本功能**与 **3 项扩展功能**，
并对这个早期工程做了 **AGP 8 / compileSdk 34 / AndroidX 的现代化升级**，
可在当前 Android Studio 下一键构建，在 Android 15（API 35 模拟器）上稳定运行，**界面全中文**。

| 项目信息 | 内容 |
|---|---|
| 包名 / applicationId | `com.example.android.notepad` |
| 构建环境 | AGP 8.12.2 + Gradle 8.13 + JDK 17，compileSdk 34 / minSdk 21 / targetSdk 34 |
| 数据库版本 | v3（v2 基础上原地 ALTER TABLE 新增 4 列，**旧数据不丢**） |
| 运行验证 | Pixel 6 / API 35 模拟器实机截图 |

---

## 一、功能总览

本作业对应评分细则的三部分：**基本功能（10 分）、扩展功能（8 分）、README 文档（2 分）**。

| 评分项 | 内容 | 状态 |
|---|---|---|
| **基本功能 ①** | 笔记列表显示条目**时间戳** | ✅ 5 分项 |
| **基本功能 ②** | 笔记**内容搜索**（标题 / 正文） | ✅ 5 分项 |
| **扩展功能 ①** | **UI 美化**：便签颜色 + 白天/夜间/护眼主题 + 列表隔行变色（可开关）+ 圆角标签 | ✅ 4 分项 |
| **扩展功能 ②** | **笔记分类**：分类标签、按分类筛选、分类管理 | ✅ 4 分项 |
| **扩展功能 ③** | **排序 + 置顶**：4 种排序方式、长按置顶、置顶永远最前 | ✅ 加分项 |
| **README 文档** | 本文档：图文并茂，基本/扩展功能与技术实现说明清晰 | ✅ 2 分项 |

![笔记列表：中文时间戳 + 隔行变色 + 圆角标签](docs/01_notes_list_timestamp.png)

---

## 二、基本功能 ①：笔记条目显示时间戳

**实现要点**

- 数据来源：复用原有的 `created` / `modified` 两列，无需改表结构。
- 布局：`noteslist_item.xml` 由单 `TextView` 改为「标题 + 时间」两行。
- 绑定：`NotesList#buildAdapter` 用 `SimpleCursorAdapter.ViewBinder` 把毫秒值格式化为可读文本。
- 格式化（`NoteTimeUtils`）：`刚刚` → `N 分钟前` → `N 小时前` → `昨天` → `N 天前` → 同年 `11-13 08:21` → 跨年 `2025-12-01 03:01`。

**效果**：见上方列表图，每条笔记标题下方显示中文时间戳。

---

## 三、基本功能 ②：笔记内容搜索

**实现要点**

- 契约层（`NotePad.Notes`）：`SEARCH_SELECTION = "title LIKE ? OR note LIKE ?"`，标题或正文任一命中。
- 查询层：关键字放进 `selectionArgs`，**参数化查询**，防 SQL 注入且能正确处理 `%`、`_`。
- 交互层：ActionBar 挂 `SearchView`，**边输入边过滤**；收起搜索框恢复全部；无结果 Toast 提示。

**效果**（按内容搜 “note” / 按标题搜 “Shopping”）：

| 按内容搜索 | 按标题搜索 |
|---|---|
| ![](docs/02_search_by_content.png) | ![](docs/03_search_by_title.png) |

---

## 四、扩展功能 ①：UI 美化

包含四个子功能：**便签颜色、阅读背景主题、隔行变色、圆角标签**。

### 4.1 便签颜色（只用于列表区分，不改变阅读背景）

列表页长按或编辑页点击画笔图标 → 10 色调色板 → 列表行着色 + 左侧色条 + 编辑页顶部细色条。
**关键设计**：便签颜色与阅读背景**互不干扰**，阅读区底色始终由“背景主题”决定。

| 便签调色板 |
|---|
| ![](docs/09_color_picker.png) |

### 4.2 阅读背景主题（白天 / 夜间 / 护眼）

溢出菜单 →「背景主题」→ 三选一，**列表页与编辑页同步生效**并持久化。
**导航栏与状态栏颜色随主题一起变化**，与内容区保持同一色系，不会出现深色内容配白色导航栏的割裂感。
**列表页和编辑页的溢出菜单里都有「背景主题」入口**，在编辑页里可直接切换，无需退回列表页。

| 主题 | 内容区底色 | 导航栏 / 状态栏 | 正文色 |
|---|---|---|---|
| 白天模式 | `#FFFFFF` | `#FFFFFF` 纯白 | `#212121` |
| 夜间模式 | `#1E1E22` | `#1E1E22` 深灰 | `#E8E8E8` |
| 护眼模式 | `#CCE8CF` 豆沙绿 | `#DCEFDA` 浅豆绿 | `#212121` |

| 主题选择 | 白天模式 | 夜间模式 | 护眼模式 |
|---|---|---|---|
| ![](docs/16_theme_dialog.png) | ![](docs/16_theme_day.png) | ![](docs/17_theme_night.png) | ![](docs/20_theme_eye.png) |

编辑页同样跟随主题：白天为白底白导航栏，夜间为深底深导航栏（下图为夜间编辑页）。

| 白天编辑页 | 夜间编辑页 |
|---|---|
| ![](docs/10_editor_color.png) | ![](docs/18_editor_night.png) |

此外，导航栏采用 Material 风格的 ActionBar，标题使用深色/浅色 19sp 文字（随栏底色反色）；
搜索框做了圆角化处理（8dp 圆角 + 浅灰底），替换系统默认的方正灰框。

### 4.3 列表隔行变色（含开关）

**问题**：相邻两行若同色，扫读容易串行。
**方案**：奇数行叠加一层明暗，偶数行保持原色，严格“一浅一深”；判断只依赖 `position % 2`（纯函数），
并把绘制放进自定义 `CursorAdapter#getView()`，避免 ListView 复用视图导致颜色错乱。
**开关**：「显示设置 → 列表隔行变色」，关闭后恢复纯色并重新显示分隔线。

| 隔行变色效果 | 显示设置开关 |
|---|---|
| ![](docs/05_list_zebra.png) | ![](docs/19_display_settings.png) |

### 4.4 圆角标签（分类 / 置顶）

统一 6dp 圆角 + 低饱和浅灰底；**时间戳在左下角、标签在右下角**分居两端。
分类标签前有 7dp 便签颜色小圆点（所有分类都画，默认色为中性灰）。

---

## 五、扩展功能 ②：笔记分类

**交互**

1. 编辑页溢出菜单 →「笔记分类」→ 选择分类（未分类 / 工作 / 生活 / 学习 / 想法 / 自定义）。
2. 列表每条右下角显示圆角分类标签（小圆点表示该笔记的便签颜色）。
3. 列表页「笔记分类」→ 按分类筛选，每项带笔记数量；「管理分类…」可新建 / 删除。

| 分类筛选 | 筛选结果 | 分类管理 |
|---|---|---|
| ![](docs/07_category_filter.png) | ![](docs/08_category_filter_result.png) | ![](docs/13_category_manage.png) |

**实现要点**

- 轻量标签模型：分类名直接存 `notes.category`，不建额外分类表。
- 分类来源 = 内置默认分类 ∪ 用户自定义（SharedPreferences）∪ 数据库中出现过的分类。
- 「关键字 + 分类」动态拼成 `(title LIKE ? OR note LIKE ?) AND category = ?`，参数顺序严格对应。

---

## 六、扩展功能 ③：排序 + 置顶

**交互**

1. 列表页「排序方式」→ 4 种：修改时间、创建时间、标题 A→Z、自定义顺序。
2. 长按列表项 →「置顶 / 取消置顶」；置顶笔记标题加粗 + 橙色“置顶”标签。
3. **置顶始终第一优先级**：无论选哪种排序，置顶组都排在最前。
4. 排序方式持久化，重启后保持。

| 排序方式 | 按标题排序结果 | 长按菜单 |
|---|---|---|
| ![](docs/06_sort_dialog.png) | ![](docs/11_sort_by_title.png) | ![](docs/12_context_menu_pin.png) |

**实现要点**

- **排序键带表名前缀**（`notes.pinned DESC`）：查询走 `SQLiteQueryBuilder` 会改写投影列名，
  裸列名在部分查询下解析失败，会导致“置顶偶尔不在最上面”。
- 置顶只更新 `pinned` 列，**不修改 modified**（否则语义变成“刚编辑过”）。
- 自定义顺序新增 `sort_order` 列，插入时由 provider 自动分配 `MAX+1`，新笔记稳定追加末尾。

---

## 七、技术实现与工程适配

### 7.1 数据库升级（v2 → v3，原地升级不丢数据）

早期示例 `onUpgrade` 是 `DROP TABLE` 重建（数据全丢），本次改为逐列 `ALTER TABLE`：

```java
if (oldVersion < 3) {
    addColumnIfMissing(db, "pinned",     "INTEGER NOT NULL DEFAULT 0");
    addColumnIfMissing(db, "sort_order", "INTEGER NOT NULL DEFAULT 0");
    addColumnIfMissing(db, "category",   "TEXT NOT NULL DEFAULT ''");
    addColumnIfMissing(db, "color",      "INTEGER NOT NULL DEFAULT 0");
}
```

`addColumnIfMissing()` 先用 `PRAGMA table_info` 判断列是否存在，避免重复 ALTER 报错；
实测 7 条历史笔记全部保留。同时把 `insert/update/delete` 的 `notifyChange` 补成
**同时通知单条 URI 与整表 URI**，否则列表页在置顶、改色后不会自动刷新。

### 7.2 旧工程现代化适配

| 问题 | 处理 |
|---|---|
| `jcenter()` 停服 | 改用 `google()` + `mavenCentral()` |
| `compileSdk 23` 过旧 | 升级为 `compileSdk 34` / `minSdk 21` / Java 11 |
| 缺 AndroidX 开关 | 新增 `gradle.properties`（`android.useAndroidX=true`） |
| Kotlin stdlib 重复类 | `resolutionStrategy` 统一 stdlib 版本 |
| `package` 属性废弃 | 删除，改用 namespace；补 `android:exported` |
| `managedQuery` 废弃 | 改为 `ContentResolver#query` + 手动关游标 |

### 7.3 代码结构

```
app/src/main/java/com/example/android/notepad/
├── NotesList.java         // 列表页：时间戳 + 搜索 + 排序 + 分类筛选 + 主题 + 装饰
├── NoteEditor.java        // 编辑页：便签颜色、分类选择、跟随主题
├── NotePadProvider.java   // Provider：v3 表结构、原地升级、双 URI 通知
├── NotePad.java           // 契约类：搜索/分类/颜色/排序常量
├── NoteTimeUtils.java     // 【新增】中文时间戳格式化
├── NoteTheme.java         // 【新增】白天/夜间/护眼主题 + 斑马纹 + 标签配色
├── NoteColors.java        // 【新增】便签调色板
├── NoteColorPicker.java   // 【新增】调色板弹窗
├── NoteCategoryStore.java // 【新增】分类集合存取
└── NoteBadge.java         // 【新增】分类/置顶标签统一渲染
```

### 7.4 开发要点（踩坑记录）

1. **JDK 版本**：Android Studio 自带 JBR 25 过新，AGP 8.12 需用 JDK 17。
2. **androidx SearchView 崩溃**：Holo 主题缺 `abc_*` 属性 → 代码中改用系统 `SearchView`。
3. **ListActivity 不能 setContentView**：空态提示改用 Toast。
4. **`<view class>` 内部类**：`$` 被误判为非法字符 → 用完整内部类名。
5. **Java 常量前向引用**：`SORT_BY_*` 改为直接写 SQL 列名。
6. **系统对话框按钮英文**：`button1Text` 是私有属性，改为每个 Builder 显式指定中文。

---

## 八、自测清单

| 场景 | 结果 |
|---|---|
| 列表显示中文时间戳，最近修改在前 | ✅ |
| 搜索标题 / 正文命中，无结果有提示 | ✅ |
| 便签颜色：列表着色，编辑区背景不变 | ✅ |
| 三套主题切换：列表、编辑页、导航栏、状态栏同步、持久化 | ✅ |
| 搜索框圆角样式，输入文字在浅色背景上清晰可读 | ✅ |
| 隔行变色：滚动、筛选、三套主题下均严格交替 | ✅ |
| 隔行变色开关：关闭后恢复纯色 | ✅ |
| 分类：设置、筛选、新建/删除 | ✅ |
| 排序：4 种方式生效并持久化 | ✅ |
| 置顶：多条置顶稳定在最前 | ✅ |
| 数据库 v2→v3 升级，旧笔记保留 | ✅ |
