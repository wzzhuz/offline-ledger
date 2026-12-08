## MODIFIED Requirements

### Requirement: 三级下钻路径

系统 SHALL 支持「分类占比卡 → 该分类流水」的连续路径，
MUST NOT 让使用者看完图还得重新去翻账。
**第 69 批改法**：下钻落点 SHALL 为**统计页内底部 sheet**
（按明细页行样式渲染），「按大类」口径走 `rootCategoryId` 查该大类全部流水、
「按小类」口径走 `categoryId` 查该分类流水；
「要看小类」SHALL 通过左上角「按大类 ⇄ / 按小类 ⇄」标签切换，
MUST NOT 用一级行「⌄」内联展开二级构成。
明细 SHALL 走带 `LIMIT :limit` 与 `excludeFromStats = 0` 唯一口径的参数化 SQL，
MUST NOT 全量加载、MUST NOT 新建第二套分页列表。
系统 MUST NOT 跳明细 Tab、MUST NOT 向 `DetailViewModel` 注入筛选状态、
MUST NOT 在 sheet 内提供「去明细」按钮。

**第 125 批原口径**（历史留痕）：下钻 sheet 内每一行 SHALL 可点击，
点击 SHALL 关闭 sheet 并调用 `openEditor(recordId)` 打开既有记录编辑器。
**第 166 批修订**：该句整体作废。下钻 sheet 内每一行 SHALL 仍可点击，
点击 SHALL 先关闭 sheet，再调用 `onOpenRecord(recordId)` 打开
**只读「交易详情」页**（顶层 `RecordDetailHost`，与明细 Tab 同一份实现），
使使用者先看到全部字段、四类关联记录与「报销 / 退款」等动作入口；
编辑 SHALL 降级为详情页右上角锁图标的显式动作，MUST NOT 直接打开编辑器。
MUST NOT 切 Tab、MUST NOT 改 `DetailViewModel` 筛选状态、
MUST NOT 新增任何按钮、MUST NOT 出现 `Text("明细")`
或「查看该大类全部流水 ›」跨 Tab 出口；
详情关闭 SHALL 回统计页，MUST NOT 落到明细 Tab。
`DrillRow.id` SHALL 直接作为 recordId 传入，MUST NOT 新增查询、
MUST NOT 改 `LIMIT :limit` 投影、MUST NOT 逐行查库。

**理由**：第 125 批把「不禁止打开单条记录」理解成「打开编辑器」，
导致统计页看不到第 163 批四类关联、也没有退款等动作入口。
第 166 批把「查看」与「编辑」拆成两步，且不翻第 69 批
「MUST NOT 切 Tab / 注入 VM」——用顶层宿主而非跨 Tab 跳转实现。

#### Scenario: 下钻点行先出详情而非表单

- **GIVEN** 月报中「餐饮」为最大支出扇区，点扇区打开下钻 sheet
- **WHEN** 点其中一行
- **THEN** sheet 关闭，显示标题「交易详情」的只读页，
      MUST NOT 出现「金额（元）」输入框等编辑表单
- **AND** 右上角保留锁图标「解锁进入编辑」，点它才打开

#### Scenario: 详情里能看关联与发起退款

- **GIVEN** 该行是一笔有报销 / 退款关联的支出
- **WHEN** 在详情页查看
- **THEN** 四类关联记录整行可见可点，三份摘要与三个动作入口与明细页逐字同款
- **WHEN** 点「报销 / 退款」并选日期与时刻
- **THEN** 走既有写路径，MUST NOT 新开第二套写方法

#### Scenario: 关闭回统计页

- **GIVEN** 从统计页打开的详情页
- **WHEN** 点关闭或系统返回
- **THEN** 回到统计页且筛选 / 收支维度 / 周期 / 币种状态不变，
      MUST NOT 落到明细 Tab

---

### Requirement: 下钻明细复用组合筛选且不全量加载

`DrillRow` 新增字段 SHALL 全部带默认值，旧调用点零改动可编译；
新增字段 MUST NOT 改写统计口径或 `SUM(amountCents)` 结果。
`DetailViewModel` 的三个 `filterBy*` 方法 SHALL 保留不删，
但统计侧 MUST NOT 再触发它们。
分类占比卡的扇区与**图例** SHALL 都能触发同一份页内下钻。

**第 125 批原口径**（历史留痕）：行点击 SHALL 只走
`openEditor(recordId)`，复用明细页、账户详情页、虚拟账本页共用的
同一条编辑路径。
**第 166 批修订**：行点击 SHALL 只走 `onOpenRecord(recordId)`，
复用**四处入口共用的同一个顶层 `RecordDetailHost`**（明细 Tab /
统计页 / 账户详情页 / 虚拟账本页）。编辑仍由详情页锁图标触发，
四处 MUST NOT 各自再留一套详情页或直接打开编辑器。
`DrillRow.id` SHALL 直接作为 recordId 传入，MUST NOT 新增查询、
MUST NOT 改 `LIMIT :limit` 投影、MUST NOT 逐行查库；
点击后 sheet SHALL 先 `closeDrill()` 再开详情页，避免返回时残留。

**理由**：与「三级下钻路径」同批翻转。第 125 批所谓「共用同一条路径」
实际上是四处共用同一个**编辑器**；第 166 批改成共用同一个**详情页宿主**，
编辑降级为其内部动作，行为才与明细 Tab 一致。

#### Scenario: 四处入口行为一致

- **GIVEN** 同一条流水分别从明细 Tab、统计页下钻、账户详情页、
      虚拟账本页点开
- **WHEN** 比较四次的落点
- **THEN** 四次都是同一份「交易详情」只读页，
      关联 / 摘要 / 三个动作入口逐字同款，MUST NOT 有任一入口直接进表单

---
