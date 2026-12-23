# Delta for backup-restore（add-investment-analysis）

## ADDED Requirements

### Requirement: 两张分析表随加密备份往返
系统 SHALL 把 `investment_knot_points` 与 `security_analysis` 两段纳入 `BackupPayload`，
`BackupSchema.CURRENT` 升 **16**，`MIN_SUPPORTED` 仍为 **1**；
v15 及更早备份缺这两段时 SHALL 按空列表兼容，其余历史数据 MUST NOT 回归。
两段 DTO 与 Entity 分离并带默认值，双向映射 MUST 覆盖全部字段（含 `markAt` / `feeCents` / 备注）。

#### Scenario: 新备份往返
- **GIVEN** 已录入若干打结点与股票分析行（含未清仓市值与估值日）
- **WHEN** 导出加密备份后在同版本导入
- **THEN** 两表逐行逐字段还原，主账本与既有统计逐分不变

#### Scenario: 旧备份缺段
- **GIVEN** 一份 `schemaVersion ≤ 15` 的备份，不含两段分析数据
- **WHEN** 新版本导入
- **THEN** 两段按空列表解析，导入成功且历史流水 / 账户 / 关联层零回归
- **AND** MUST NOT 触发 `rebuildAllBalances` 之外的额外主账本写动作

**理由**：铁律 1「数据随时可带走」；分析数据是使用者手填的资产，重装后不该丢。

---

### Requirement: 两张分析表随全量 CSV 包往返
`FullCsvCodec.SCHEMAS` SHALL 增加两段表头，`VERSION` 升 **3**；
新版 MUST 能读 `VERSION=1` 与 `VERSION=2` 旧包，旧包缺段 SHALL 按空列表兼容。
旧版应用读 `VERSION=3` 包时 SHALL 给出「文件版本高于当前应用」可读提示（沿用第 198 批版本守卫形态）。

#### Scenario: 新包往返
- **GIVEN** 两表有数据
- **WHEN** 导出 `VERSION=3` 全量 CSV 包并重新导入
- **THEN** 两段逐行还原，且与加密备份通道结果一致

#### Scenario: 旧包兼容
- **GIVEN** 一份 `VERSION=2` 全量 CSV 包
- **WHEN** 新版本导入
- **THEN** 缺的两段按空列表兼容，其余表与关联两段零回归

#### Scenario: 版本守卫
- **GIVEN** 旧版应用读到 `VERSION=3` 包
- **WHEN** 导入解码
- **THEN** 给可读的版本过高提示，MUST NOT 静默丢段或半途写入

**理由**：CSV 通道与加密备份双通道等价（第 198 批同款口径）；版本守卫防「旧版读新包静默丢数据」。

---

### Requirement: 分析数据不参与导入重算
导入含两段分析数据的备份 / CSV 包时，系统 SHALL 只把两段写入两张独立分析表；
它们 MUST NOT 参与 `rebuildAllBalances`、`recomputeInvestmentPrincipalsInternal`、
`B₀ / D₀`、三道自检、幂等键去重或任何主账本重算。
导入完成后 `StatRules` 相关聚合与 `SUM(balance)` MUST 与导入前主账本数据逐分一致。

#### Scenario: 含分析段的导入
- **GIVEN** 备份含 3 个打结点与 5 条股票分析行
- **WHEN** 导入并结束事务
- **THEN** 两表写入 3 + 5 行，主账本流水条数、`balanceCents`、`principalCents` 与成本池结果全部不变

#### Scenario: 重复导入
- **GIVEN** 同一份含分析段的包重复导入
- **WHEN** 第二次导入结束
- **THEN** 主账本 0 写入，分析表按既有导入去重口径处理，MUST NOT 产生虚拟流水

**理由**：分析层是挂在账本旁边的只读维度，不能渗入「账要算得准」的权威重算链。
