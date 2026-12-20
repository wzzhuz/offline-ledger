## ADDED Requirements

### Requirement: 中行流水写入 MUST 只以稳定流水号判幂等

`importBocStatement` 的逐行判重 MUST 只使用
`countByImportSourceAnywhere("BOC", sourceId)`，该 `sourceId` MUST 包含记账时间、
金额、交易后余额与交易名称。系统 MUST NOT 在该路径叠加
「账户 + 金额 + 日期 + 备注」四元组查重。

理由：同日同额同渠道的「消费 + POS退货」两行四元组完全相同、方向相反，
叠判会在同一事务内静默跳过后者，而新期初仍按整份 Δ 前移，造成账面少钱且自检全过。

#### Scenario: 同日同额同渠道一进一出两行都写入
- **GIVEN** 一份中行流水含 2023-01-05 支出 181.00 与同日同渠道退款 181.00
- **WHEN** 使用者确认导入
- **THEN** 两行均写入且方向分别为 EXPENSE / INCOME，账面与银行余额逐分一致

#### Scenario: 重复导入同一份文件
- **GIVEN** 该文件已导入过，其中一笔已因内部转账配对移入回收站
- **WHEN** 使用者再次选同一份文件
- **THEN** 预览提示已全部导入过，写入 0 行，期初与起算日不被再次改写

### Requirement: 导入疑似匹配 MUST 收支方向一致

`findImportCandidates` 传给 `RecordDao.importCandidates` 的查询 MUST 带 `row.type`，
SQL MUST 含 `AND type = :type`，并保留 `type IN ('EXPENSE','INCOME')` 白名单。

理由：补导 / 重导时「已有支出」不应给「同额退款行」报疑似匹配，
否则预览默认勾选跳过，又静默少一笔。

#### Scenario: 补导时同额反向记录不报候选
- **GIVEN** 库中已有 181.00 支出，待导入文件含同日 181.00 退款
- **WHEN** 打开导入预览
- **THEN** 退款行不出现在疑似匹配候选中，可正常导入

#### Scenario: 普通 CSV 导入判重口径不受影响
- **GIVEN** 使用者走「导入账单」入口
- **WHEN** 预览与写入
- **THEN** 原有 `countDuplicate` 四元组判重与候选口径不变
