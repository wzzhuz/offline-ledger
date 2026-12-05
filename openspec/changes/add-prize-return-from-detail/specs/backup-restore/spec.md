# Delta for backup-restore

## ADDED Requirements

### Requirement: 零改表且 v0.2.125 遗留数据幂等修复

本批 SHALL 零改表：`RecordEntity` / `TrashEntryEntity` / `BackupRecord` /
`LedgerMappers` / `FullCsvCodec` / `FullCsvPlanner` / DB version 14
全部 MUST NOT 改动。四列备份兼容由第 149 批已落地链路承担。

系统 SHALL 在开库时幂等执行一条修复，把 v0.2.125 期间由双录页生成的、
被返款关联过的成本支出重置为普通支出：

```sql
UPDATE records SET excludeFromStats = 0
WHERE type = 'EXPENSE' AND excludeFromStats = 1
  AND id IN (SELECT costRecordId FROM records
             WHERE type = 'INCOME' AND costRecordId IS NOT NULL)
```

该语句 SHALL 只作用于「确实被返款关联过的成本支出」，MUST NOT 误伤用户
主动排除的其它流水；重复执行 MUST 零变化。

**理由**：不改表即可覆盖安装；但 v0.2.125 若已录入数据，其成本支出带着
`excludeFromStats = 1`，与新口径不符。幂等修复让有无旧数据都安全。

#### Scenario: 覆盖安装不丢数据

- **GIVEN** 手机装着 v0.2.125 且已有流水
- **WHEN** 直接覆盖安装 v0.2.126
- **THEN** 开库成功、数据完整，MUST NOT 出现 Room identity 校验失败

#### Scenario: 主动排除的流水不被误伤

- **GIVEN** 用户手动把某笔无关支出勾了「不计入收支」
- **WHEN** 幂等修复执行
- **THEN** 该笔仍为 `excludeFromStats = 1`

---

### Requirement: 返款四列经备份与回收站往返不丢

带四列的返款 INCOME SHALL 经「加密备份 → 覆盖导入」与「全量 CSV 包 →
重建」后，四列与净结果 MUST 完整保留；删除 → 恢复 MUST NOT 丢关联。
系统 SHALL 提供回归单测覆盖该往返。

#### Scenario: 备份重建后净结果不变

- **GIVEN** 成本 10.00 / 中奖 5.00，统计支出 5.00 / 结余 −5.00
- **WHEN** 导出加密备份、清空、覆盖导入
- **THEN** 四列仍在，统计仍为 5.00 / −5.00，MUST NOT 变回 10.00

## REMOVED Requirements

### Requirement: v0.2.125 改表需卸载重装（第 149 批）

移除原因：本批零改表，DB version 保持 14，可直接覆盖安装。
Release body MUST 撤掉「必须卸载重装」并改为「装前仍建议导出备份」。
