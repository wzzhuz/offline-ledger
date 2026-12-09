## ADDED Requirements

### Requirement: 账户编辑与详情展示期初余额起算日

账户编辑表单 SHALL 在「期初余额」下方提供「起算日」选择，
复用现成 `LedgerDatePicker`，**只选日期、不挂 `TimePickerDialog`**
（第 157 批 picker 层级修复不扩面）；SHALL 可清空，空值显示「未指定」。
账户详情页 SHALL 展示「期初 ¥X · 起算日 YYYY-MM-DD」；
字段为 `null` 时 SHALL 显示「起算日未指定」，MUST NOT 显示 0 或 1970 之类伪日期。

本批 MUST NOT 新增关于页案例（`AppFacts.CASE_STUDIES` 单一真相与案例数断言零改动），
MUST NOT 改动账户卡片布局、第 168 批公共流水列表组件、明细 Tab 与 4 Tab 骨架。

**理由**：字段要能被看见、能被改，才谈得上追溯；用现成日期组件把改动面压到最小，
避免为一个可空标注引入新的交互层。

#### Scenario: 设置与清空

- **GIVEN** 新建或编辑任一账户
- **WHEN** 选 2026-01-01 保存，再进入编辑清空保存
- **THEN** 详情页先显示「起算日 2026-01-01」，后显示「起算日未指定」
- **AND** 两次保存后余额、流水、统计逐分不变
