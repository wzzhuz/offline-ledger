# reporting-ui Delta（第 103 批，已合并主 spec）

## MODIFIED Requirements

### Requirement: 分期消费一次性全额记账

分期消费 SHALL 在建立时记一笔 EXPENSE 全额，净资产 SHALL 一次性体现负债；
逐月还款 SHALL 走 TRANSFER，净资产 MUST 保持恒定。记一笔 SHALL 在新建支出时提供
「每期金额 / 总期数」输入，首期出账月 SHALL 按本笔流水所在月写入。
每期金额 × 期数 MAY 不等于本笔金额，差额 SHALL 作手续费 / 尾差显式留存，
MUST NOT 拦截保存、MUST NOT 改写流水金额。

#### Scenario: 银行账单对账无需手算

- **GIVEN** 分期 1000 元（5 × 200）+ 其他消费 380，一次性记账后信用卡余额 -1380 元
- **WHEN** 当月查看资产页
- **THEN** 主行仍显示全额 -1380 元，另显示「本期对账 -580 元」，与银行账单一致
- **AND** 逐月还款后该行始终等于当期应还，MUST NOT 要求用户手工扣减未到期期数

### Requirement: 分期对账金额只读展示

资产页与账户详情 SHALL 显示两行金额：主行是全额欠款（进净资产），
第二行是「本期对账 = 账户余额 + Σ 未到期分期金额」。第二行 SHALL 为只读推算值，
MUST NOT 写流水、MUST NOT 改余额、MUST NOT 进收支统计与预算。
已出期数 SHALL 按当前年月自动推算；隐藏金额开关 SHALL 同时遮蔽两行。
结清后未到期金额 SHALL 归零。

#### Scenario: 统计口径零回归

- **GIVEN** 一笔带分期计划的 EXPENSE
- **WHEN** 查看月度支出 / 预算 / 趋势
- **THEN** 仍按那笔一次性 EXPENSE 计入，MUST NOT 出现逐期摊薄的重复支出
- **AND** 隐藏金额开启时全额行与对账行都显示遮罩

### Requirement: 分期计划随加密备份往返

分期计划 SHALL 写入 `BackupPayload.installmentPlans`（全部字段带默认值），
`BackupSchema.CURRENT` SHALL 升 6、`MIN_SUPPORTED` SHALL 保持 1。
导出加密备份 SHALL 带上计划；恢复 SHALL 在事务末尾整体写回 SharedPreferences，
卸载重装后 MUST NOT 要求用户重新录入分期信息。旧备份缺键 SHALL 解析为空列表。

#### Scenario: 卸载重装后恢复

- **GIVEN** 用户已建立分期计划并导出加密备份
- **WHEN** 卸载重装 App 并恢复该备份
- **THEN** 资产页对账行与账户详情里的分期计划原样出现，MUST NOT 需要重新设置
- **AND** 恢复 v1~v5 旧备份时分期列表为空，历史流水零影响
