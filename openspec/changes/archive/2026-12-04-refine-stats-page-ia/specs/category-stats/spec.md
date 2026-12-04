# Delta for category-stats（第 125 批）

## MODIFIED Requirements

### Requirement: 三级下钻路径（完整替换文本）

系统 SHALL 支持「分类占比卡 → 该分类流水」的连续路径，
MUST NOT 让使用者看完图还得重新去翻账。下钻落点 SHALL 为
**统计页内底部 sheet**（按明细页行样式渲染），
「按大类」口径走 `rootCategoryId` 查该大类全部流水、
「按小类」口径走 `categoryId` 查该分类流水。
明细 SHALL 走带 `LIMIT :limit` 与 `excludeFromStats = 0` 唯一口径的参数化 SQL，
MUST NOT 全量加载、MUST NOT 新建第二套分页列表。
系统 MUST NOT 跳明细 Tab、MUST NOT 向 `DetailViewModel` 注入筛选状态、
MUST NOT 在 sheet 内提供「去明细」按钮。
**第 125 批澄清与增补**：第 69 批 Q6A「彻底解耦」禁止的是
**跳明细 Tab + 向 `DetailViewModel` 注入筛选状态 + sheet 内『去明细』按钮**，
不是禁止打开单条记录。下钻 sheet 内每一行 SHALL 可点击：
点击 SHALL 关闭 sheet 并调用 `openEditor(recordId)` 打开既有记录编辑器，
使使用者能查看全部字段并编辑，返回后仍在统计页。
MUST NOT 切 Tab、MUST NOT 改 `DetailViewModel`、MUST NOT 新增任何按钮，
MUST NOT 出现 `Text("明细")` 或「查看该大类全部流水 ›」跨 Tab 出口。

#### Scenario: 点下钻行查看并编辑

- **GIVEN** 月报中「餐饮」扇区已打开页内流水 sheet
- **WHEN** 点其中任意一行
- **THEN** sheet 关闭并打开该笔记录的编辑器，可查看全部字段并修改
- **AND** 保存 / 返回后仍在统计页，不切 Tab、明细页筛选 chip 不出现「来自统计」

### Requirement: 下钻明细复用组合筛选且不全量加载（完整替换文本）

统计页点击分类查看流水时，系统 SHALL 在**统计页内**以底部 sheet 展示，
SHALL 带入 `categoryId`（按小类）或 `rootCategoryId`（按大类）、
当前 `StatsDrillRange` 与当前币种，复用带 `LIMIT :limit` 的既有
`drillDownRowsForCurrency` / `drillDownRowsForRootCurrency` 只读 SQL。
MUST NOT 跳转明细 Tab、MUST NOT 调用 `detailVm.filterBy*`、
MUST NOT 向明细页注入只读展示名或「来自统计」筛选 chip、
MUST NOT 新建第二套分页列表。
sheet 内每行 SHALL 按明细页 `RecordRowCard` 的样式渲染：
方向箭头、描述 / 收款方 / 分类主标题、「分类 · 收款方 · 备注」副行、
经 `accountLabel` 组合的带卡号账户名、红 / 绿金额、
划线原价与「优惠 / 手续费」标签、日期，
SHALL 由 `DrillRow` 投影一次 LEFT JOIN 取回，MUST NOT 渲染时逐行查库。
`DetailViewModel` 的三个 `filterBy*` 方法 SHALL 保留不删，
但统计侧 MUST NOT 再触发它们。
**第 125 批增补**：上一条「MUST NOT 跳明细 Tab / 注入筛选」继续成立；
新增的行点击 SHALL 只走 `openEditor(recordId)`，
复用明细页、账户详情页、虚拟账本页共用的同一条编辑路径。
`DrillRow.id` SHALL 直接作为 recordId 传入，MUST NOT 新增查询、
MUST NOT 改 `LIMIT :limit` 投影、MUST NOT 逐行查库。
点击后 sheet SHALL 先 `closeDrill()` 再开编辑器，避免返回时残留。

#### Scenario: 点行不新增查询

- **WHEN** 点下钻 sheet 内任意一行
- **THEN** 仅用该行已有的 `DrillRow.id` 打开编辑器，不触发新 SQL
- **AND** 统计口径、`LIMIT 100`、下钻范围三者零改动
