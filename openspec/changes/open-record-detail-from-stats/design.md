# Design：顶层 RecordDetailHost 复用，不切 Tab

## 1. 现状（已读远端 `64d4da9` 代码）

```
LedgerApp.kt:142   openEditor(recordId) { editorRecordId = ...; showEditor = true }
LedgerApp.kt:416   if (showEditor) RecordEditorDialog(...)
```

四个 `onEditRecord` 分流全部指向 `openEditor`：
`LedgerApp:211`（明细 Tab `onEdit`）、`:233`（账户详情）、
`:271`（统计页）、`:396`（虚拟账本）。

`DetailScreen.kt:296–390` 的 `actionRow?.let { target -> ... }` 里承载：

- 3 份摘要查询（`settlementSummary` / `prizeReturnSummary` / `walletOffsetSummary`）
- 第 163 批 `relatedRecord` + `relatedStack` + `BackHandler`（返回先回上一个详情页）
- `RecordDetailPage(...)` 与 3 个动作回调
- `settleRow` / `prizeReturnRow` / `giftRebateRow` 三个二级态 +
  退款弹窗 `BackHandler`（picker 展开时先关 picker）
- `detailRevision` 让三份摘要在退款 / 返款保存后即时刷新

`RecordDetailPage.kt` 是纯展示 + 回调，**本批零改动**。

## 2. 为什么选 B（顶层 host）而不是 A（切 Tab）

| | A 跨 Tab | **B 顶层 host** |
|---|---|---|
| 改动量 | 最小（换 `navigate`） | 要抽一大块状态 |
| 第 69/125 批禁令 | **要翻** | 保住（不切 Tab、不注入 VM） |
| 详情关闭后 | 停在明细列表 | **回原页**（统计 / 账户 / 台账 / 明细） |
| 四处统一 | 否（明细 Tab 特殊） | 是 |

B 与现有 `if (showEditor) RecordEditorDialog(...)` **同构**：
顶层再挂一个 `if (detailRecordId != null) RecordDetailHost(...)`，
盖在 NavHost 之上，不新增路由、不动 4 Tab。使用者第 4 项拍板
「详情关闭回原页」由这个结构天然保证。

## 3. 实现结构

```kotlin
// LedgerApp.kt
var detailRecordId by remember { mutableStateOf<Long?>(null) }
fun openRecordDetail(id: Long) { detailRecordId = id }
fun openEditor(id: Long?) { editorRecordId = id; showEditor = true }  // 不变

// NavHost 四处入口（参数统一改名，语义清晰）
DetailScreen(..., onEdit = { id -> openEditor(id) },
             onOpenRecord = { id -> openRecordDetail(id) })
StatsScreen(..., onOpenRecord = { rid -> openRecordDetail(rid) })
AccountDetailScreen(..., onOpenRecord = { rid -> openRecordDetail(rid) })
VirtualBookScreen(..., onOpenRecord = { rid -> openRecordDetail(rid) })

// 顶层，与编辑器同级
if (detailRecordId != null) {
    RecordDetailHost(
        recordId = detailRecordId!!,
        vm = detailVm,                 // 复用同一个 VM，不新建
        refreshTick = refreshTick,
        onClose = { detailRecordId = null },
        onEdit = { id -> detailRecordId = null; openEditor(id) },
        onChanged = { refreshTick += 1 }
    )
}
if (showEditor) { RecordEditorDialog(...) }
```

**参数改名 `onEditRecord` → `onOpenRecord`**：原名字面是「编辑」，
现在打开的是只读详情页，继续沿用会把语义写糊（使用者一直要「定义清晰」）。
受影响的三处静态脚本锚点一并翻转，清单见 §5。

## 4. 抽 `ui/detail/RecordDetailHost.kt`

从 `DetailScreen.kt` 搬出 `actionRow?.let { ... }` 整块，改成：

```kotlin
@Composable
fun RecordDetailHost(recordId: Long, vm: DetailViewModel, refreshTick: Int,
                     onClose: () -> Unit, onEdit: (Long) -> Unit,
                     onChanged: () -> Unit) {
    var currentId by remember(recordId) { mutableStateOf(recordId) }
    var relatedStack by remember { mutableStateOf(listOf<RecordRow>()) }
    val target by produceState<RecordRow?>(null, currentId, refreshTick) {
        value = vm.rowById(currentId)          // 第 163 批现成方法，MUST NOT 逐行查库
    }
    // 3 份摘要 + relatedRecord + detailRevision 原样搬
    // BackHandler：relatedStack 非空 → 回上一条；否则 onClose()
    // RecordDetailPage(..., onEdit = { id -> onEdit(id) } ...)
    // 三个动作弹窗与各自 BackHandler 原样搬
}
```

`DetailScreen.kt` 列表侧 `RecordRowCard(onClick = { actionRow = row })`
改为 `onOpenRecord(row.id)`，本地 `actionRow` 及那一大块状态**删除**。
明细 Tab 从此也走顶层 host —— 四处唯一实现，MUST NOT 留第二套详情页。

**必须整体回归的四条历史语义**（都是真机修过的）：
1. 第 159 批：动作入口**保留详情页在底层**，弹窗盖在上面；
   `BackHandler` 让系统返回先关弹窗 / picker，MUST NOT 直接退出 App
2. 第 163 批：关联记录点开另一条，系统返回先回上一个详情页
3. 第 157 批：退款日期 / 时间 picker 与 `AlertDialog` 互斥壳，
   金额与到账账户在切换时不丢
4. 第 164 批：从详情页点锁图标进编辑，`existing.copy` 保留 8 列关联

**打开编辑器时 MUST 先 `detailRecordId = null`**，否则全屏编辑器与
host 叠两层；关闭编辑器后回原页（不是回详情页），与现状一致。

## 5. 静态契约整体翻转

| 脚本 | 原锚点 | 本批改法 |
|---|---|---|
| `check_stats_merge.py:273` | 正面 `onEditRecord` in sheet | 改 `onOpenRecord` in sheet |
| `check_stats_merge.py:275` | 正面 `onEditRecord = { rid -> openEditor(rid) }` in LedgerApp | 改 `onOpenRecord = { rid -> openRecordDetail(rid) }`，并**反面拦**旧整句 |
| `check_installment.py:169` | 正面 `"onEditRecord"` in AccountDetailScreen | 改 `"onOpenRecord"` |
| `check_virtual_books.py:76` | 正面 `"onEditRecord"` in VirtualBookScreen | 改 `"onOpenRecord"` |
| 新增 `check_record_detail_entry.py` | — | 见下 |

**新增脚本正面**：`LedgerApp.kt` 含 `detailRecordId` /
`openRecordDetail(` / `RecordDetailHost(` / 顶层 `if (detailRecordId != null)`；
`ui/detail/RecordDetailHost.kt` 含 `vm.rowById(` / `relatedStack` /
`RecordDetailPage(` / 三个动作回调 / `BackHandler`；
`RecordDetailPage.kt` 仍含 `Icons.Filled.Lock` 与「交易详情」；
四处入口参数均为 `onOpenRecord`；版本 `0.2.142` DB 16；双 workflow 挂载。

**反面（主动拦）**：
- `LedgerApp.kt` 统计 / 账户 / 台账分流残留 `onEditRecord = { rid -> openEditor(rid) }`
- `StatsScreen.kt` / `AccountDetailScreen.kt` / `VirtualBookScreen.kt`
  残留 `onEditRecord`
- `DrillDownDialog.kt` 残留 `onEditRecord(id)`（应 `onOpenRecord(id)`）
- `DetailScreen.kt` 残留 `actionRow` 那一大块（应只剩列表 + `onOpenRecord`）
- 出现 `navigate("detail")` 作为打开单条的落点（MUST NOT 切 Tab）
- 出现第二份 `RecordDetailPage(` 宿主或新做只读 Dialog

沿用第 150/152/154/158/161/163/164/165 批正反锚点口径。

**一个易踩的坑**：`check_stats_merge.py:281–283` 用 `_req_body()` 断言
主 spec 两条 Requirement 正文含「第 125 批」字样。第 166 批 MODIFIED
这两条时 **MUST 保留「第 125 批」历史字样**（写成「第 125 批原口径……
第 166 批修订」），否则脚本立刻假红；实现轮同步把脚本改成检查
「第 125 批」或「第 166 批」任一。

## 6. 版本与安装口径

- `defaultVersionName` / `scripts/version_contract.py` → `0.2.142`
- **零改表**：DB 仍 16、`Migrations.ALL` 空
- 从 `v0.2.141` 可直接覆盖安装；从 `v0.2.134`（DB 14）跳装仍开库失败，
  `release.yml` else 分支既有提醒自动生效，本批不改模板
- Release body MUST NOT 写成「改表 / 卸载重装」
- 包仍 debug 密钥签名，勿对外分发

## 7. 不做的（如实登记）

- 不改 `RecordDetailPage.kt` 一个字（锁图标保留、三个入口保留）
- 不做「编辑 / 查看」双按钮、不做轻量只读层
- 不切 Tab、不新增 NavHost 路由、不注入 `DetailViewModel` 筛选状态
- 不动 `DrillRow` SQL / `LIMIT 100` / 第 161 批收支维度
- 不动 3 个既有活跃 change、不改备份 DTO / 全量 CSV
- 不引入任何新依赖 / 权限 / drawable / INTERNET

## 8. 真机验收（留白）

见 `docs/真机验收待确认清单.md` 第 166 批，9 项全部 `[ ]`：
统计页点行进详情非表单、四类关联可见、三个动作入口可用且能选时间、
锁图标才进编辑、详情关闭回统计页、账户页 / 虚拟账本页一致、
明细 Tab 零回归、关联跳转返回栈、覆盖安装冷启动。
CI 全绿不替代真机返回栈与弹窗层级观感。


## 9. 实施期勘误（2026-12-07）

### 9.1 仍有 4 个脚本读 `DetailScreen.kt`，四件套 §5 漏列

实现轮全仓扫描发现，除 §5 列出的 3 个入口锚点脚本外，还有 **4 个**历史守护脚本
把退款 / 返款 / 时间组件的结构锚点**正面锁在 `DetailScreen.kt`** 上：

| 脚本 | 锁的锚点 |
|---|---|
| `check_gift_rebate.py` | `GiftRebateScreen(` / `giftRebateRow` / `relatedStack` / `vm.relatedRecordSummary(` |
| `check_prize_return.py` | `PrizeReturnScreen(` / `prizeReturnSummary` / `vm.prizeReturnSummary(` |
| `check_refund_settlement.py` | 到账账户 state / `AccountSelectDialog(` / 摘要传参 / `vm.settle(` 多行精确缩进 |
| `check_settlement_time.py` | 第 157 批时间 picker、第 159 批真机修复、四个摘要 `detailRevision`、返回栈 |

代码搬到 `RecordDetailHost.kt` 后，这 4 个脚本若只读旧文件会立刻假红。
**改法**：只把各自的 `screen = read(...DetailScreen.kt)` 改成指向
`RecordDetailHost.kt`，断言内容一字不动 —— 契约的约束对象随实现移动，
约束强度不降低。`check_refund_settlement.py` 那条**缩进敏感**的多行锚点
`vm.settle(\n + 28 空格 + 参数 + \n + 24 空格 + )` 已逐字验证在新文件成立；
`check_settlement_time.py` 的「四个摘要 count == 4」与时间 picker 反面切片
也逐项验证通过。

**教训**：四件套阶段只按「参数改名」推演影响面，漏了「按文件读结构锚点」这一维；
以后凡搬动 UI 宿主，MUST 先全仓扫 `scripts/*.py` 里对该文件的所有 `read/src` 引用。

### 9.2 关联跳转改为换 id，由 `produceState` 统一重查

原 `DetailScreen` 的 `onOpenRelated` 是
`scope.launch { val next = vm.rowById(relatedId); if (current != null && next != null) { 压栈; actionRow = next } }`。
新宿主用 `currentId` 作唯一真相、`produceState(currentId, ...)` 统一取流水，
所以关联跳转改为「压栈当前 `RecordRow` → `currentId = relatedId`」，
返回时「弹栈 → `currentId = previous.id`」。
好处是摘要永远查最新数据、无两层状态；**已知边界**：若关联 id 指向已彻底删除的
流水（正常 FK 不会出现），`target` 会短暂为 null、详情页空白，
但 `BackHandler(enabled = true)` 仍生效，一次返回即回到上一条。

### 9.3 删除确认框层级变化

原 `onDelete = { actionRow = null; pendingDelete = target }`：点删除图标**立即**
让详情页让位回列表，确认框显示在列表上。
新宿主的确认框**盖在详情页之上**，取消则留在详情；确认删除成功后
`vm.delete` → `onChanged()` → `onClose()` 回原页。
这是抽宿主后的自然结果，行为更连贯，登记为已知变化，真机第 6.8 项覆盖。

### 9.4 `RecordDetailPage.kt` 仍零改动，但留痕注释过时

`RecordDetailPage.kt:67` 的 KDoc 仍写「由 `DetailScreen` 压栈换 `actionRow`」。
按本批契约「`RecordDetailPage.kt` 零改动」与 `check_record_detail_entry.py`
正面锁死其结构锚点，本批**不改**这行注释；留待归档轮或后续批次一次性订正，
MUST NOT 为了让注释好看而动已验证过的详情页 UI。
