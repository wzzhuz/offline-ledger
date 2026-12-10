## ADDED Requirements

### Requirement: 中行导入前移起点不生成校准记录

「导入中行流水」前移起点时，系统 SHALL 复用既有 FF3「覆盖」口径：真相源 `initialBalanceCents` 改写后，锚点之后的账面余额随 `rebuildAllBalancesInternal()` 重算变化；预览 SHALL 对存在 `lastReconciledAt` / `lastReconciledBalanceCents` 的账户显式提示「已对账余额将随起点前移变化」。

系统 MUST NOT 自动生成 `BalanceAdjustment`，MUST NOT 写「记一笔虚拟支出」找平，MUST NOT 修改 `lastReconciledAt` / `lastReconciledBalanceCents` 本身，MUST NOT 撤销既有校准记录。未撤销的 `BalanceAdjustment` SHALL 照常参与重算，逐分不变。

若使用者在本 change 实施前另行拍板「差额调整」口径，SHALL 以一份 MODIFIED 收口本 Requirement，MUST NOT 静默切换策略。

**理由**：校准是给「历史不再追溯」的尾差用的；本批是把历史补齐，再用校准就等于用另一层缓存去掩盖真相源，且会污染明细与统计口径。

#### Scenario: 锚点账户导入
- **GIVEN** 账户有未撤销对账锚点、期初 888.88 元、未撤销校准 delta=+100 分
- **WHEN** 预览并确认导入 2016-05-05 支出 9999.99 元
- **THEN** 预览显示锚点提示；导入后锚点两列原值不变、校准记录原值不变，账面 = 1088887 − 999999 + 100 + 原有流水，无新增校准

#### Scenario: 策略不静默切换
- **GIVEN** 实施前使用者未另行拍板
- **WHEN** 多次导入不同批次中行流水
- **THEN** 每次都按「覆盖」口径执行并给同样的预览提示，MUST NOT 某次自动改成差额调整
