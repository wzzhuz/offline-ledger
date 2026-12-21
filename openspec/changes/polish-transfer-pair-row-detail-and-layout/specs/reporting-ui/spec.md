# Delta for reporting-ui

## ADDED Requirements

### Requirement: 流水行账户信息独占一行并由共享出口给出

两套流水行组件（`RecordRowCard` 明细 Tab / 账户详情内嵌，`RecordListRowCard` 统计独立页 /
账户全量页 / 账单周期明细页）SHALL 共用 `core/AccountLabel.kt` 的
`accountPairLabel(isTransfer, fromName, fromLast4, toName, toLast4)` 作为账户显示的
**唯一组合出口**，MUST NOT 各自内联 `accountLabel(from) ?: accountLabel(to)`。

- 行结构 SHALL 统一为「主标题 / 分类·对方·备注（secondary）/ 时间行 / 账户行 / 标签」：
  时间行 SHALL 只承载 `（showDate ? 日期 + " · " : ""）+ timeLabel`、`maxLines = 1` +
  `TextOverflow.Ellipsis`；账户行 SHALL 独占一行、用满中间列宽度、`maxLines = 2` +
  `TextOverflow.Ellipsis`，MUST NOT 把账户并回时间行或 secondary 行；
- 分类 SHALL 留在 `secondary` 行一字不动（含两套组件各自的「转账」/「未分类」回退与
  `listOfNotNull(...).joinToString(" · ")` 组成），时间行 MUST NOT 混入分类；
- `heightIn(min = 60.dp)`、`.clickable`、padding、`labelSmall` / Neutral 与 ≥40dp 可点区
  SHALL 不变，只在长账户名时增高；MUST NOT 用固定 `height` 裁切；
- 主标题回退链、`partyTag`、`TagChips`、方向箭头、accent 与金额配色、划线原价、
  优惠手续费标签、金额列宽度、`ListDivider` SHALL 零回归；
- `accountLabel()` / `stripAccountCardSuffix()` 实现、`RecordRow`（22 字段）/
  `DrillRow`（18 字段）/ `RecordListRow` 投影、`toListRow()` 边界转换、
  `pagedFiltered` SQL SHALL 零改动，**MUST NOT 砍卡号后四位**；
- 纯 JVM 单测 `AccountPairLabelTest` SHALL 覆盖转账双账户 / 非转账回退 / 缺转入 /
  只有转入 / 两侧都无 / 旧库后缀不重复，MUST NOT 声称已覆盖 DAO 查询。

**理由**：使用者反馈「账户名称加上卡号比较长，前面又是日期和时间，一行显示不全」。
`MonthRange.dateLabel()` 是 `2026-12-21` 全宽 10 位，`accountLabel()` 产出
`招行储蓄卡 (1122)`，第 183 批的 `2026-12-21 · 19:08 · 招行储蓄卡 (1122) → 花呗 (3344)`
在 `maxLines = 1` 下恰好裁掉最想看的转入账户。分类并进时间行经评估会挤独立页
（≈132dp 余量）、拆散 secondary 同组语义、让转账态冒出 `· 未分类` 伪信息，故一并否决。
§7.120 教训：主 spec 同名 Requirement 正文 MUST 整块替换，MUST NOT 只在末尾补充说明。

#### Scenario: 长账户名不被裁
- **GIVEN** 一笔 TRANSFER，转出「招行储蓄卡 (1122)」、转入「花呗 (3344)」，独立页 `showDate = true`
- **WHEN** 渲染该行
- **THEN** 时间行只显示 `2026-12-21 · 19:08`，账户行显示 `招行储蓄卡 (1122) → 花呗 (3344)`，两行完整不裁切
- **AND** 明细 Tab 的时间行只 `19:08`、账户行同样显示两账户；`heightIn(min)` 与可点区不退化

#### Scenario: 分类仍在 secondary
- **GIVEN** 一笔支出带分类「餐饮」、交易对方「肯德基」、备注「午饭」
- **WHEN** 查看该行
- **THEN** 分类 / 对方 / 备注仍在 secondary 行，时间行 MUST NOT 出现「餐饮」或「未分类」
- **AND** 时间行与账户行分离、主标题与金额列口径不变

#### Scenario: 两组件共用单一出口
- **GIVEN** 有人想改账户显示口径（如补卡种或调整箭头）
- **WHEN** 查两套行组件代码
- **THEN** 两者都只调用 `accountPairLabel(`，组合逻辑只在 `core/AccountLabel.kt` 一处
- **AND** 静态检查同时读两组件与共享函数文件，漏改任一处即 CI 失败

#### Scenario: 转账缺一侧不崩
- **GIVEN** 一笔 TRANSFER 的转入账户已被删除
- **WHEN** 渲染该行
- **THEN** 账户行只显示转出账户，MUST NOT 出现 ` → -` 之类伪账户
- **AND** 两侧都无时回退 `-`，`accountLabel` 旧库后缀不重复拼

### Requirement: 转账行双账户在明细 Tab 与独立页同口径生效

明细 Tab 的 `RecordRowCard` 与四处独立页的 `RecordListRowCard` SHALL 在 `TRANSFER`
类型时**同口径**给出转出与转入账户，MUST NOT 只在独立页生效而要求点进详情页核对。

- 明细 Tab SHALL 继续使用 `RecordRowCard`，`DetailScreen.kt` / Paging3 / `DayHeader`
  日合计 / 组合筛选 / 撤销与批量编辑 SHALL 零改动；
  **MUST NOT 借本批执行** `unify-record-list-pages` §9 登记的二期迁移
  （迁到 `RecordListRowCard(showDate = false)`），其前置条件「公共组件稳定跑过一个版本、
  真机无回归后再迁」当前恰恰不成立；
- `check_record_list_pages.py` 的「明细 Tab 本批 MUST 零改动（二期迁移登记）」断言
  SHALL 保留不动，作为「不做二期迁移」的静态证据；
- 第 183 批活跃 delta 的「转账流水行同时显示转出与转入账户」Requirement 正文与
  两个 Scenario SHALL 由本批当场修订并加「口径翻转留痕（第 184 批）」段，
  主 spec 同名 Requirement 正文 SHALL 整块替换，
  活文档 §7.174 表格的「改公共出口一次，明细 Tab 一起生效」错误结论 SHALL 翻转；
- `check_transfer_pair_row.py` SHALL 由「只读 `RecordListRowCard`」翻转为
  「同时读两组件 + 共享函数文件」，`check_record_list_pages.py` 的第 183 批锚点
  SHALL 同步翻转，二者 MUST NOT 放宽既有断言（§7.119 / §7.120）。

**理由**：使用者反馈「转账那个只有资产页改了，明细页的没有」。根因不是漏了一个调用点，
而是同一事实两处实现：第 106 批 `RecordRowCard` 与第 168 批 `RecordListRowCard` 各自内联
账户组合，第 183 批只动了后者，静态脚本也只读后者。把它下沉到共享纯函数并让断言同时读两处，
才能从结构上杜绝再次「只改了资产页」。活文档 §7.174 的错误结论 MUST 当场翻转留痕，
否则归档后会把旧口径写回主 spec。

#### Scenario: 五处同口径
- **GIVEN** 一笔 TRANSFER 带双账户
- **WHEN** 分别在明细 Tab / 资产页账户内嵌速览 / 账户全量页 / 统计独立页 /
  账单周期明细页查看
- **THEN** 五处账户行都显示 `转出账户 → 转入账户`，无需点进详情
- **AND** 方向箭头 `⇄`、金额与配色、主标题与标签行与既有口径一致

#### Scenario: 明细 Tab 未被顺手迁移
- **GIVEN** 本批落地后跑静态检查
- **WHEN** 查 `DetailScreen.kt` 与 `check_record_list_pages.py`
- **THEN** 明细 Tab 仍调 `RecordRowCard(row = row`，零改动断言仍在，Paging3 / `DayHeader` 未动
- **AND** 第 183 批活跃 delta 与主 spec 已带第 184 批翻转留痕，无旧契约残留

#### Scenario: 其它类型零回归
- **GIVEN** 一笔 EXPENSE，只有 `fromAccountId`
- **WHEN** 渲染明细 Tab 与独立页的该行
- **THEN** 时间行 `HH:mm`（独立页带日期前缀）、账户行只显示付款账户，MUST NOT 出现 ` → `
- **AND** 长账户名仍按账户行两行省略，不新增行高下限
