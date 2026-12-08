# 跨入口记录查看统一：先「交易详情」再编辑

**Change ID**：`open-record-detail-from-stats`
**批次**：第 166 批
**版本**：计划 `v0.2.142`，零改表（DB 16）
**前置**：第 165 批已于本轮归档（`v0.2.141` 真机组级确认）；第 45 / 69 / 125 / 159 / 163 / 164 批均已归档

## Why

使用者真机反馈：统计页分类下钻点某条流水，**直接打开编辑界面**，
看不到关联交易等详细信息，也没有「报销 / 退款」等动作入口；
而明细 Tab 是「列表 → 交易详情 → 右上角锁图标才进编辑」。

核查 `LedgerApp.kt` 四个点行回调，只有明细 Tab 走详情页：

| 入口 | 当前点行去哪 |
|---|---|
| 明细 Tab `DetailScreen` | `actionRow` → **交易详情页** ✅ |
| 统计页 `StatsDrillSheet` | `onDismiss(); onEditRecord(id)` → **编辑器** ❌ |
| 账户详情页 `AccountDetailScreen` | `onEditRecord(id)` → **编辑器** ❌ |
| 虚拟账本页 `VirtualBookScreen` | `onEditRecord(id)` → **编辑器** ❌ |

这不是顺手写成这样：`category-stats` 主 spec 第 90 条「三级下钻路径」
与第 370 条「下钻明细复用组合筛选且不全量加载」明确写
「点击 SHALL 关闭 sheet 并调用 `openEditor(recordId)`……
MUST NOT 切 Tab、MUST NOT 改 `DetailViewModel`」，
`check_stats_merge.py:273–276` 正面锁死
`onEditRecord = { rid -> openEditor(rid) }`。所以本批是**既有口径整体翻转**。

**详情页里现成的东西正好是使用者要的**：`RecordDetailPage` 标题「交易详情」，
右上角锁图标 = 解锁进编辑、删除；下面「报销 / 退款」「中奖返款」
「返红包 / 赠送」三个并列入口、第 163 批刚补的**四类关联记录**
（整行可点跳原流水）、退款 / 中奖 / 权益三份摘要、以及 `relatedStack`
返回栈。编辑器 `RecordEditorDialog` 里这些一个都没有。

**关键约束**：`RecordDetailPage` 只是纯展示 + 回调，约 200 行状态
（3 个动作弹窗、4 份摘要查询、BackHandler、关联压栈）全在
`DetailScreen.kt:296–520`，绑在 `actionRow` 上。所以「统计页也打开详情页」
不是换个回调名就行，得决定详情页宿主放哪。

## 五项对齐结论

① **要解决什么**：统计页 / 账户页 / 虚拟账本页点流水先进「查看」而非「编辑」，
能看到关联交易、直接操作退款等动作，编辑降级成详情页里的一个显式入口；
四处入口行为一致。

② **改什么 / 不改什么**
- **改**：抽出顶层 `RecordDetailHost`（复用 `RecordDetailPage` 与现有全部状态）；
  `LedgerApp` 新增 `detailRecordId` 顶层态与 `openRecordDetail(id)`；
  四处入口参数 `onEditRecord` → `onOpenRecord` 并统一分流；
  主 spec 第 90 / 370 条 MODIFIED + 新增一条通用 Requirement；
  `check_stats_merge.py` / `check_installment.py` / `check_virtual_books.py`
  三处锚点整体翻转，新增 `check_record_detail_entry.py` 挂双 workflow；
  版本 `0.2.142`。
- **不改**：`RecordDetailPage.kt`（锁图标、三个动作入口、四类关联展示零改动）、
  第 159 批返回栈与弹窗互斥壳语义、第 163 批 `relatedStack` 与
  `vm.rowById`、第 164 批编辑保留 8 列关联、第 157 批退款可选日期时间、
  第 165 批 sheet 跳过半屏态、第 161 批收支维度与下钻收口、
  `DrillRow` 投影与 `LIMIT 100`、统计口径 / 6 条聚合 SQL /
  `SettlementNet` / `CostNet`、4 Tab 骨架与 NavHost 路由、
  表结构（DB 16）、备份 DTO / 全量 CSV、3 个既有活跃 change、
  零新增依赖 / 权限 / drawable / INTERNET。

③ **关键约束**：MUST NOT 切 Tab、MUST NOT 向 `DetailViewModel` 注入
筛选状态、MUST NOT 新增 NavHost 路由（第 45/69/125 批口径保住）；
`vm.rowById(id)` 是现成的（第 163 批已用于关联跳转），MUST NOT 逐行查库
或改 `DrillRow` 投影；详情页里三个动作入口 MUST 与明细页逐字同款，
MUST NOT 复制第二套写路径；关联记录点开另一条后系统返回 MUST 先回
上一个详情页；详情关闭 MUST 回原页；零改表可直接覆盖安装。

④ **验收（可测）**：统计页点任一行 → 关 sheet → 显示「交易详情」而非表单；
能看到四类关联、能点「报销 / 退款」并选时间；点锁图标才进编辑器；
详情关闭回统计页（不落明细 Tab）；账户页 / 虚拟账本页行为一致；
明细 Tab 零回归；关联跳转后系统返回先回上一条；旧备份 / CSV 往返、
覆盖安装冷启动零回归；静态契约反面拦「统计页残留 `openEditor(rid)`」；
本地全量 `check_*.py` 零失败、push CI 与 release 全绿。

⑤ **被否决方案**
- **A 跨 Tab 复用 DetailScreen**：改动最小，但要 `navigate("detail")`
  翻第 69/125 批「MUST NOT 切 Tab」，且详情关闭停在明细列表、回不去统计页
- **C 轻量只读查看层**：第三套 UI、关联信息不全、动作入口要重接写路径
- 只把统计页换成「编辑 + 查看」双按钮（多一步、仍两套）
- 把退款入口塞进编辑器（写路径与派生动作混在一起，
  且第 164 批刚修的关联保留逻辑会被误改）

## 限制与风险

- 要搬动 `DetailScreen.kt` 一大块状态，第 159 批返回栈、第 163 批关联压栈、
  第 157 批退款 picker 互斥壳、第 164 批编辑保留关联都要整体回归
- 真机上从统计页打开的返回栈、三个动作弹窗盖在哪、关联跳转后的回退路径，
  沙盒验不了，必须装到手机看
- 从 `v0.2.134`（DB 14）跳装 `v0.2.142` 仍会开库失败，
  Release body 沿用既有提醒
