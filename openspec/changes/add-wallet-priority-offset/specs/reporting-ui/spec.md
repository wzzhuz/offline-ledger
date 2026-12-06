# Delta for reporting-ui

## ADDED Requirements

### Requirement: 记一笔提供「用权益账户抵扣」入口且复用现成选择器

EXPENSE 表单 SHALL 在「优惠 / 分期 / 标签 / 模板」同族 chips 栏新增
「用权益账户抵扣」入口，点开用现成 `AccountSelectDialog` 选账户，
候选 SHALL 限定 `AccountType.PREPAID`、未归档、与实付账户同币种。
分类 / 标签 / 时间 SHALL 复用 `CategorySelectDialog` /
`TagPickerDialog` / `DateTimeRow`，MUST NOT 使用 `DropdownMenu`，
MUST NOT 另写时间组件。保存前 SHALL 预览
「原价 X / 立减金 Y / 实付 Z」，MUST NOT 静默拆成两条。

**理由**：第 151 批真机已验证下拉框手感差、缺对方等输入框；
现成选择器与字段组件是既有稳定契约。

#### Scenario: 预览后再保存

- **GIVEN** 原价 200、立减金余额 30
- **WHEN** 选「用权益账户抵扣」
- **THEN** 预览显示「原价 200 / 立减金 30 / 实付 170」后才可保存

---

### Requirement: 同组两条在详情页合成展示

明细列表 SHALL 仍显示两条流水（对齐账户流水）；
记录详情页 SHALL 按 `paymentGroupId` 查同组记录，合成显示
「原价 / 权益抵扣 / 实付」，字号沿用 `bodyLarge`。
删一条时同组另一条 MUST NOT 跟着删；回收站恢复后关联 MUST 不丢。

**理由**：列表要能逐笔对账，人读的「一笔消费」要在详情页还原，
两者不冲突。

#### Scenario: 混合抵扣详情

- **GIVEN** 一笔 200 / 30 / 170 的混合抵扣
- **WHEN** 打开任一详情
- **THEN** 显示合成三段且两条流水仍可在明细列表分别看到

---

### Requirement: 关于页案例新增「立减金怎么记」

`AppFacts.CASE_STUDIES` SHALL 由 4 条增至 5 条，新增标题
「立减金怎么记」，含 5000 / 1000 / 4000 具体数字与
「充值 / 储值卡」「报销 / 退款」「到账」「统计」「明细」
「用立减金抵扣」等 UI 原词，转义 `\n` 拆 6~9 行、每行 ≤28 字，
MUST NOT 承载 `paymentGroupId` / 「原价」等设计口径。
本批 MUST NOT 重复修改第 157 批已追加的「刷卡金返还怎么记」锚点。

**理由**：使用者要求两种场景都进案例；场景 1 的入口随本批才存在，
故案例与本批实现同批落地，保证「词与 UI 逐词对齐」。

#### Scenario: 五条案例均可点开

- **GIVEN** 关于 → 案例（5 条）
- **WHEN** 逐条整行点击
- **THEN** 均进入 `about-detail` 新页，`bodyLarge` 字号，返回后四块不变
