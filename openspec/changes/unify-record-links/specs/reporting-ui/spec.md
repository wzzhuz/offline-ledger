# reporting-ui delta（unify-record-links）

## ADDED Requirements

### Requirement: 按 kind 分流展示关联信息
详情页 SHALL 按所属组的 kind 选择展示模板；`INVESTMENT_LOT` 给组汇总卡，
其余四类沿用与迁移前逐字等价的展示。

**理由**：使用者要「一笔定期实际收益 / 收益率」，同时不能让既有关联展示漂移。

**Scenario: 定期组汇总卡**
- GIVEN 一个 `INVESTMENT_LOT` 组含 1 条 BUY 与 N 条 EXIT
- WHEN 打开组内任一记录的详情页
- THEN SHALL 展示累计投入、累计到账、已实现收益、持有天数、简化年化收益率，
  并标注「简化年化（首笔买入至末笔取回）」

**Scenario: 非投资组**
- GIVEN 一个 `SETTLEMENT_ORIGINAL` 组
- WHEN 打开详情页
- THEN 仍显示「被冲减的原支出」等原文案，MUST NOT 出现收益 / 年化字段

### Requirement: 关联候选过滤与完全取回
关联买入时 SHALL 只列时间严格更早（同日比 timestamp）、同投资账户、
所在组 status 为 OPEN、账户未归档的买入行；一条买入行 SHALL 可被多条取回行关联。

**理由**：定期存在一次买入分多次取回；「完全取回」后不该再出现在候选。

**Scenario: CLOSED 后不出现**
- GIVEN 一条买入行已被标记「完全取回」（组 status = CLOSED）
- WHEN 打开另一条取回行的关联候选
- THEN 该买入行 MUST NOT 出现在列表

**Scenario: 时间更早**
- GIVEN 同日两笔、时间戳不同的买入与取回
- WHEN 取回行打开关联候选
- THEN MUST 只列出 timestamp 严格更早的买入行

**Scenario: 不自动挑**
- GIVEN 多个候选
- WHEN 打开关联 sheet
- THEN 全部列出供人工选择，MUST NOT `firstOrNull`、不整批拒

### Requirement: 组汇总卡守恒与只读
组汇总卡 SHALL 满足 `Σ组收益 = 账户投资损益`、`组内 Σprincipal = 组内 Σ投入`，
且 MUST NOT 产生任何写库。

**理由**：组只是下钻维度，不能变成第二套统计口径。

**Scenario: 收益同源**
- GIVEN 若干 `INVESTMENT_LOT` 组
- WHEN 汇总各组收益
- THEN 等于该账户投资损益总额，净资产不受关联操作影响
