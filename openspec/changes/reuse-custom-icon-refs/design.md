# 技术设计（第 153 批）

## 1 现状核查（HEAD `e6604ed`）

| 位置 | 现状 |
|---|---|
| `AssetsScreen.kt:1416-1431` | 一行 3 个 `TextButton(weight=1f)`：预置 / 导入图片 / 自动；`showPreset` 展开 `chunked(5)` 预制网格 |
| `AssetsScreen.kt:1211` | `collectOldCustom(ref)` 把旧 `custom:` ref 追加进 `pendingDeleteRefs`，**不删文件** |
| `AccountDetailScreen.kt:551` | `deletedIconRefs.forEach { AccountCustomIcons.delete(context, it) }` —— 保存成功后无条件删 |
| `AccountDetailScreen.kt:591` | `acc.iconRef?.let { AccountCustomIcons.delete(context, it) }` —— 删账户后无条件删 |
| `AccountIconManageScreen.kt` | 已有引用意识：`usersOf(ref)`、`unused = refs.filter { usersOf(it).isEmpty() }`，单删与「清理全部未使用」都调 `AccountCustomIcons.delete(context, ref)` |
| `AccountDao.all()` | `SELECT * FROM accounts ORDER BY sortOrder, id`，**不带归档过滤** → 归档账户天然算引用，与使用者拍板一致 |
| `check_account_icon_import.py` | 三处正面断言写死 `AccountCustomIcons.delete(context, it)` / `delete(context, ref)`，实现时 MUST 整体翻转 |
| `check_account_edit_form.py` | 断言 `if (showPreset) {`、`iconRef, pendingDeleteRefs`、11 参数签名 —— 加 `showLocal` 时这些 MUST 原样保留 |
| `AppFacts` | 「自定义账户图标规格」目前没提「已导入图标可复用」，实现阶段补一句，单一真相不另起一份 |

**关键判断**：共享不需要改表，也不需要新字段。`iconRef` 是字符串引用，
多对一天然成立；管理页的 `usersOf` 已经是「按引用查使用者」的正确模型。
缺的是 UI 入口，以及把删除逻辑从「一图标一账户」的旧假设校正到多对一。

## 2 数据模型：新增纯 JVM `core/icon/IconRefPolicy`

**不新增表、不新增依赖、不新增权限。**

```kotlin
object IconRefPolicy {
    /** 归档账户也在 all() 里，传进来的列表天然包含它们。 */
    fun isReferenced(ref: String, allIconRefs: List<String?>): Boolean =
        allIconRefs.any { it == ref }

    /** 只有「本机导入」且「再无任何账户引用」才允许删文件。 */
    fun shouldDelete(ref: String, allIconRefs: List<String?>): Boolean =
        ref.startsWith("custom:") && !isReferenced(ref, allIconRefs)
}
```

单测（纯 JVM，`IconRefPolicyTest`）：

- 空列表 / 只有 `preset:icbc` / 含 `null` → `shouldDelete("custom:x", ...)` 为 true
- 1 个账户引用 → false；2 个账户引用 → false
- `ref = "preset:icbc"` → 永远 false（预制是 APK 内置，不该删）
- `allIconRefs` 含「已归档账户的 ref」→ false（回归锁）

**为什么单独抽一个类**：删除判定是这次唯一会丢数据的逻辑，
`AccountCustomIcons` 依赖 `Context` / `Bitmap` 跑不了 JVM 单测。
沿用第 152 批 `IconImagePolicy` 的做法，把可测判定放纯 JVM，
`deleteIfUnused` 只做「取 DAO 列表 → 问策略 → 删文件」。

## 3 删除收口：`AccountCustomIcons.deleteIfUnused`

```kotlin
// 原 public delete 降为 private，只允许本文件内部用
private fun delete(context: Context, ref: String) { ...原实现... }

/**
 * 第 153 批：删除自定义图标文件的**唯一出口**。
 * 调用方 MUST NOT 再直接 delete；共享后无条件删会让其他账户图标变空白。
 */
suspend fun deleteIfUnused(context: Context, ref: String, dao: AccountDao) {
    if (!ref.startsWith("custom:")) return
    val refs = dao.all().map { it.iconRef }
    if (IconRefPolicy.shouldDelete(ref, refs)) {
        delete(context, ref)
    }
}
```

三处调用点改造：

| 调用点 | 改后 |
|---|---|
| `AccountDetailScreen` 保存成功 | `deletedIconRefs.forEach { AccountCustomIcons.deleteIfUnused(context, it, dao) }`，`dao = LedgerDi.entryPoint(context).accountDao()` |
| `AccountDetailScreen` 删账户成功 | `acc.iconRef?.let { AccountCustomIcons.deleteIfUnused(context, it, dao) }` |
| `AccountIconManageScreen` 单删 / 清理全部 | 同样改走 `deleteIfUnused`；页面已有 `accounts` 列表，但为口径单一仍走 DAO 重查（图标数量少，成本可忽略） |

`deleteIfUnused` 是 `suspend`，三个调用点都已在 `scope.launch` /
`LaunchedEffect(Dispatchers.IO)` 里，`withContext` 不需要额外切线程
（Room 的 `suspend` 自带调度）。

**顺序保证**：`editAccount` / `deleteAccount` 落库成功之后才调，
所以 `dao.all()` 读到的是**已经换完 / 已经删完**的最新状态。
这比「先查再删」稳：不会出现「查时 A 还在用，保存后 A 换了」的窗口。

**取消 / 失败路径不变**：`pendingDeleteRefs` 只是内存列表，
`onDismiss` 不删文件（第 111 批 3A 契约保持）。

## 4 UI：4 按钮 + 本机网格

```kotlin
var showPreset by remember { mutableStateOf(false) }
var showLocal  by remember { mutableStateOf(false) }
var localRefs  by remember { mutableStateOf(emptyList<String>()) }
LaunchedEffect(Unit) {
    localRefs = withContext(Dispatchers.IO) { AccountCustomIcons.listRefs(context) }
}
```

按钮行（`Row` 里 4 个 `TextButton(Modifier.weight(1f))`）：

| 按钮 | 行为 |
|---|---|
| 预置 | `showLocal = false; showPreset = !showPreset` |
| 本机 | `showPreset = false; showLocal = !showLocal` |
| 导入图片 | 原 `importLauncher`；**成功回调补 `localRefs = localRefs + it`** 并 `showLocal = false; showPreset = false` |
| 自动 | `collectOldCustom(iconRef); iconRef = null; showPreset = false; showLocal = false` |

本机网格与预制网格同构（`chunked(5)`、`heightIn(min = 44.dp)`、
`clip(RoundedCornerShape(10.dp))`、选中态 `Primary.copy(alpha = 0.12f)`、
`AccountIconBox(name = "", cardKind = null, iconKey = null, iconRef = ref, size = 30)`），
点选时 `collectOldCustom(iconRef); iconRef = ref; showLocal = false`。
MUST NOT 加内层 `verticalScroll`（外层全页滚动已能带到，第 59 批同款）。

> 实现注记：第 3 个按钮沿用既有字面「导入图片」而非「导入」，
> 保留 `check_icon_formats.py` 的正面锚点，使第 152 批契约零改动
> （见 design 第 6.2 节）。四个按钮均 `weight(1f)`，窄屏观感由真机验收项第 1 条确认。

**为什么用两个互斥布尔而不是一个 `mode` 枚举**：预置网格的既有静态契约
`if (showPreset) {` 要求字面量在位（`check_account_edit_form.py`），
改动面最小；两个布尔在按钮点击处显式关另一个，语义也够清楚。

**4 个按钮宽度**：手机 360dp 宽减去页面 32dp padding = 328dp，
每个约 82dp；「预置 / 本机 / 导入图片 / 自动」都是 2 字，`TextButton` 默认内边距
下不换行。真机观感仍需使用者确认（验收项第 1 条）。

## 5 文案（单一真相）

- `AppFacts`「自定义账户图标规格」补一句：
  「已导入的图标可在其他账户的『本机』里直接选用，不会重复存文件」。
  保留 128×128 / 104px / 保留原色 / 三格式 / 不进主备份 / 可清理未使用文件。
- 管理页：
  - 空态补「已有图标可在其他账户的『本机』里直接选用」
  - 顶部统计卡片补「同一图标可给多个账户用，不会重复落盘」
  - 底部说明从「被使用的图标请到对应账户…换掉」改成
    「换掉某个账户的图标不会删文件；最后一个账户也换掉后，文件才会在
    『清理全部未使用』里出现」——如实反映新的删除契约
- `AccountIconManageScreen` 的 `usersOf` / `unused` 计算不变，
  「被 N 个账户使用」标签保留。

## 6 静态契约

### 6.1 新增 `check_custom_icon_reuse.py`（挂双 workflow）

正面锚点：

- `showLocal`、`"本机"` 按钮、`localRefs`、`listRefs(context)`、
  `AccountIconBox(` 在本机网格段、`showPreset = false` 互斥、
  `localRefs + it`（导入后即时可见）
- `IconRefPolicy` / `fun shouldDelete(` / `fun isReferenced(` /
  `deleteIfUnused(context` / `dao.all().map { it.iconRef }` /
  `IconRefPolicyTest` / 三处调用点
- `check_account_icon_import.py` 已翻转为 `deleteIfUnused` 断言
- 双 workflow 挂载、`gradle_matches()`

反面锚点：

- 调用点 MUST NOT 出现 `AccountCustomIcons.delete(context, it)` /
  `AccountCustomIcons.delete(context, ref)`
- `AccountCustomIcons.kt` 里 `fun delete(` MUST 为 `private`
- MUST NOT 新增 `icon_library` 表 / `CREATE TABLE` / DB version 变更
- MUST NOT 在网格里加 `verticalScroll`
- MUST NOT 改 `custom:` 前缀 / `.png` 输出 / 11 参数签名

### 6.2 `check_account_icon_import.py` 三处翻转

| 旧断言 | 改后 |
|---|---|
| `"AccountCustomIcons.delete(context, it)" not in detail` → 报错 | 改为 `"AccountCustomIcons.deleteIfUnused(context, it" not in detail` → 报错 |
| `"acc.iconRef?.let { AccountCustomIcons.delete(context, it) }" not in detail` | 改为 `deleteIfUnused` 版 |
| 管理页 `"AccountCustomIcons.delete(context, ref)"` | 改为 `deleteIfUnused(context, ref` |
| `onDismiss = { AccountCustomIcons.delete` 反面断言 | 保留，并补 `deleteIfUnused` 同样禁在 onDismiss |

同时补反面断言：三处调用点 MUST NOT 残留裸 `delete(context, ...)`。
沿用第 150 / 152 批教训 —— 边界翻转时旧口径要同时进反面断言。

`check_account_edit_form.py`、`check_icon_formats.py`、
`check_assets_header_ia.py`、`check_preset_icon_sources.py` 的既有断言零改动
（实现时保留 `showPreset`、`iconRef, pendingDeleteRefs`、11 参数、透明底等锚点）。

## 7 版本与装包

- `defaultVersionName` / `EXPECTED_VERSION` → `0.2.130`（实现阶段同步，四件套阶段不动）。
- 零改表（DB version 14）→ 直接覆盖安装；Release body 沿用「装前仍建议先导出备份」。
- 双 workflow 静态检查 + 单测 + Debug + lintVital + R8 Release 全绿后，
  打 `v0.2.130` tag、传坚果云 `/my-apps/offline-ledger-releases/`。
- `check_archive_state.py` 当期白名单加 `reuse-custom-icon-refs`。

## 8 考虑过的其他方案

| 方案 | 为何否决 |
|---|---|
| 每账户复制一份文件 | 就是使用者反馈的重复；且 uuid 失去「同一图标」语义，管理页引用计数失真 |
| 新增 `icon_library` 表 / `icon_id` 外键 | 改表 + Entity/DTO/CSV/恢复链路全动；现有 `custom:` 字符串已够表达多对一，违反「最小且清晰」 |
| 导入时按像素内容去重自动复用 | 要读像素比对、uuid 与内容解耦、轻微差异误判；使用者已明确「不自动合并」 |
| 管理页加「应用到账户」反选入口 | 多一步跳转，不如编辑页就地选；记一笔路径更长 |
| 删文件时只查「非归档账户」 | 取消归档后图标会空白；`all()` 不带过滤天然算引用，正是推荐口径 |
| 把 `deleteIfUnused` 做成非 suspend、由调用方传 accounts | 三个调用点口径会漂（管理页用内存列表、详情页用 DAO）；单一出口自己查 DB 最稳 |

## 9 已知遗留（登记，不修）

- 已存在的重复文件不自动合并，由管理页「清理全部未使用」手动清；
  若两个账户各用一份不同 uuid 但内容相同的图，管理页会显示两个「被 1 个账户使用」。
- 本机网格不显示「被几个账户使用」（管理页才有），避免编辑页信息过载。
- 本机网格不提供重命名 / 备注；图标靠缩略图辨认，沿用第 111 批口径。
