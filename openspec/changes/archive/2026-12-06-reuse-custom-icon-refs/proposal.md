# reuse-custom-icon-refs（第 153 批 · v0.2.130）

## Why

使用者装 v0.2.129 确认「可以导入了」后提新问题：

> 自定义导入的没有选择入口，比如导入的图片要给多个账户使用，每个都要自己导入，造成重复。

现状核查（HEAD `e6604ed`）：

- **数据模型本来就支持共享**：`AccountEntity.iconRef` 存 `custom:<uuid>` 字符串，
  多个账户指向同一个 ref 完全合法；「记账配置 → 账户图标」管理页甚至已经在显示
  「被 N 个账户使用」。
- **缺的只是入口**：账户编辑图标区只有一行 3 个按钮「预置 / 导入图片 / 自动」，
  「预置」展开 26 个内置图标网格，但**没有任何地方能选已导入的本机图标**。
  每次点「导入图片」都生成一个新 uuid、新 PNG 文件，于是同一张图被重复落盘。
- **但直接加选择入口会造一个新数据丢失 bug**：现有三处删除都是无条件的 ——
  换图标时 `deletedIconRefs.forEach { AccountCustomIcons.delete(context, it) }`、
  删账户时 `acc.iconRef?.let { AccountCustomIcons.delete(context, it) }`、
  管理页只在「unused」时删。一旦 A、B 共用同一 ref，把 A 换掉就会删掉文件，
  B 的图标当场变空白。只有管理页有引用计数意识。

使用者拍板：**按推荐来** —— 4 个按钮「预置 / 本机 / 导入图片 / 自动」、
已存在的重复文件不自动合并（管理页手动清）、归档账户也算引用、升 v0.2.130 出包。

## 对齐结论（阶段 0 · 已经使用者确认）

| # | 项 | 结论 |
|---|---|---|
| 1 | 要解决什么 | 同一张自定义图标要给多个账户复用，不再每个账户重复导入、重复落盘 |
| 2 | 改什么 / 不改什么 | 改账户编辑图标区（新增「本机」选择网格、4 按钮互斥）、删除链路（引用计数安全）、纯 JVM `IconRefPolicy` + 单测、管理页文案与静态契约；**不改**表结构 / `iconRef` 语义 / `custom:<uuid>` 文件命名 / 26 个预制 / 128×128 与 104px / 备份 `.icons.zip` 与全量 CSV / 第 152 批导入与抠图逻辑 / 零新增依赖权限 |
| 3 | 关键约束 | 删除 MUST 收口到单一出口「查还有没有其他账户引用 → 为 0 才删文件」，换图标 / 删账户 / 管理页清理全部走它；归档账户仍算引用（还在 DB 里，`accountDao().all()` 不带归档过滤）；本机网格 MUST 复用 `AccountIconBox` 与预置同款点选、不套内层滚动；零改表可直接覆盖安装 |
| 4 | 验收标准 | A、B 共用同一 ref 后，改 A / 删 A / 管理页清理都不影响 B；管理页显示「被 2 个账户使用」；最后一个引用被移除时文件才真删；导入成功后新 ref 立刻出现在网格；静态契约主动拦「直接 `AccountCustomIcons.delete`」；备份往返、旧 ref、透明底 PNG 零回归；CI 全绿、`v0.2.130` 出包并传坚果云 |
| 5 | 被否决方案 | 给每个账户复制一份文件（就是使用者遇到的重复，正是要解决的）；新增 `icon_library` 表存图标（改表 + 备份 DTO / CSV / 恢复链路全动，而现有 `custom:` 引用已经够表达共享）；靠「导入时检测内容相同自动复用」（要读像素比对，uuid 与内容解耦后语义变糊、误判风险高，且使用者已选「不自动合并」）；管理页加「应用到账户」反选入口（多一步跳转，记一笔路径更长） |

### 取舍说明

**这次的核心不是「加一个 UI 入口」，是「把删除契约补完整」**。
数据层从一开始就允许共享，只是 UI 没暴露、删除逻辑按「一个图标只属于一个账户」
的旧假设写的。先收口删除，再开选择入口，顺序反了就会丢文件 —— 这正是使用者
一贯强调的「架构合理、定义清晰」。

## What Changes

### 1 账户编辑图标区：3 按钮 → 4 按钮

```
[ 预置 ] [ 本机 ] [ 导入图片 ] [ 自动 ]
```

- `showPreset` / `showLocal` 两个布尔**互斥**，点一个关另一个。
- 「本机」展开 `AccountCustomIcons.listRefs(context)` 的网格，`chunked(5)`、
  `AccountIconBox(name="", iconRef=ref, size=30)`、选中态 `Primary.copy(alpha=0.12f)`，
  与预置网格同款点选；MUST NOT 套内层 `verticalScroll`（沿用第 59 / 113 批口径）。
- 点选已导入 ref：`collectOldCustom(iconRef)` 记旧 ref → `iconRef = ref` → 收起。
- 导入成功后把新 ref 追加进 `localRefs`，立刻能在「本机」里看到，不用重开对话框。
- 管理页空态文案从「到账户详情…导入图片添加」补一句「已有图标可在其他账户的
  『本机』里直接选用」。

### 2 删除收口：纯 JVM 策略 + 单一出口

新增 `core/icon/IconRefPolicy`（纯 JVM、零 Android 依赖，沿用 `IconImagePolicy` 做法）：

```kotlin
fun isReferenced(ref: String, allIconRefs: List<String?>): Boolean =
    allIconRefs.any { it == ref }

fun shouldDelete(ref: String, allIconRefs: List<String?>): Boolean =
    ref.startsWith("custom:") && !isReferenced(ref, allIconRefs)
```

`AccountCustomIcons` 把 `delete` 降为 `private`，只暴露一个挂 DAO 的出口：

```kotlin
suspend fun deleteIfUnused(context: Context, ref: String, dao: AccountDao) {
    val refs = dao.all().map { it.iconRef }
    if (IconRefPolicy.shouldDelete(ref, refs)) runCatching { ...delete() }
}
```

**三处调用点全部改走它**：
`AccountDetailScreen` 的 `deletedIconRefs.forEach`、删账户分支、
`AccountIconManageScreen` 的单删与「清理全部未使用」。
`pendingDeleteRefs` 的收集逻辑不变（只记录旧 ref、不删），语义更纯粹了：
「这些 ref 曾经被选中过，保存后由统一出口判断还有没有人用」。

### 3 共享后的边界

- 归档账户算引用：`all()` 不带 `WHERE isArchived = 0`，取消归档后图标仍在。
- 同一编辑会话里反复换图标、最后又换回某个 ref：`pendingDeleteRefs` 会包含它，
  但保存后 DB 里自己还在用 → `shouldDelete` 为 false，不会误删。
- 已存在的重复文件**不自动合并**：使用者手动到管理页点「清理全部未使用」清一次。
- 管理页「被 N 个账户使用」文案保留，补一句「可在其他账户复用，不会重复落盘」。

### 4 不改

`iconRef` 字段与 `custom:<uuid>` 命名；26 个预制与 `AccountIconCatalog`；
`AccountCustomIcons.import` / `load` / `listRefs` / 128×128 白圆底 / 104px / 输出仍 `.png`；
加密主备份 DTO 与 `.icons.zip` 伴随包、全量 CSV、恢复链路；
第 152 批的三格式 / 抠纯色背景 / EXIF / 中文异常兜底 / Toast；
`EditAccountDialog` 11 参数签名；设置一级 7 个入口；DB version 14。

## 验收标准（可测）

- 4 个按钮齐全且 `showPreset` / `showLocal` 互斥；本机网格复用 `AccountIconBox`
- 纯 JVM 单测覆盖：0 / 1 / 2 个引用、`preset:` 前缀、`null`、归档账户算引用
- 静态契约主动拦 `AccountCustomIcons.delete(context, ...)` 出现在**调用点**
  （只允许 `deleteIfUnused` 内部私有调用）
- `check_account_icon_import.py` 三处旧 delete 断言整体翻转为 `deleteIfUnused`
- A、B 共用 → 改 A / 删 A / 清理全部未使用，B 图标仍显示（真机 + 单测口径）
- 最后一个引用移除后文件真删；旧备份 / 全量 CSV 往返零回归
- 本地全量 `check_*.py` 零失败；push CI / release 全绿，`v0.2.130` tag + 坚果云 step 未跳过

## 真机验收（本轮不勾，实施后由使用者确认）

- [ ] 账户编辑页 4 个按钮不挤、点区好按
- [ ] 「本机」展开能看到此前导入的图标，点一下就换上
- [ ] 同一图标给 2 个账户用，管理页显示「被 2 个账户使用」
- [ ] 改掉其中一个账户的图标，另一个不受影响
- [ ] 删掉其中一个账户，另一个图标仍在
- [ ] 把两个账户都换掉后，文件才从「清理全部未使用」里消失
- [ ] 导入新图后立刻能在「本机」网格看到，不用重开对话框
- [ ] v0.2.130 覆盖安装 v0.2.129 不丢数据、不崩、旧图标不丢

## 备注

- 目标版本 `v0.2.130`；本批零改表，装前仍建议导出备份。
- 批次号第 153 批；`check_archive_state.py` 当期白名单同步登记本 change。
- 第 152 批（`extend-icon-import-formats`）尚未归档；v0.2.129 真机「可以导入了」
  按组级确认口径在归档时一并回填，本轮不动它的 `tasks.md`。
