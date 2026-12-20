## ADDED Requirements

### Requirement: 中行流水导入 MUST 写入 CSV 的真实交易时间

`BocStatementCodec.parse()` SHALL 输出与 `rows` 同序的 `timestamps: List<Long>`，
由「记账时间」列按 `LocalDate.atTime(h, m, s).atZone(LedgerClock.zoneId)` 生成；
`BocImportPlan` SHALL 同序携带，跳过行时 SHALL 同步过滤；
`importBocStatement` SHALL 以该列表写 `RecordEntity.timestamp`，
并在入口校验 `timestamps.size == rows.size`，不一致 MUST 整批拒绝、账本零改动。
系统 MUST NOT 在中行导入路径使用 `RecurringSchedule.toEpochMilli(localDate)`
（固定 12:00）；`sourceId` 格式与 BOC 幂等键 MUST NOT 改变。

理由：现有解析已把 `HHmmss` 拼进 `sourceId` 供去重，却没有传到写库实体；
写库固定 12:00 使同日多笔按 `timestamp DESC` 排序退化为 `id DESC`，
与银行流水先后次序不符，违反第 99 批「同一天内按 timestamp 严格倒序」口径。

#### Scenario: 新导入保留具体时间
- **GIVEN** 中行 CSV 含 `2023-01-05,19:08:52` 一笔 POS退货 181.00
- **WHEN** 使用者确认导入
- **THEN** 该记录 `timestamp` 还原为 19:08:52（Asia/Shanghai），详情页显示 19:08
- **AND** `localDate` 仍为 20230105、`yearMonth` 仍为 202301

#### Scenario: 同日多笔按真实时间排序
- **GIVEN** 同日 `01:11:35` 支出 181.00 与 `19:08:52` 退款 181.00
- **WHEN** 导入后在明细页查看
- **THEN** 两行按 `timestamp DESC` 以 19:08 在前、01:11 在后，不再依赖 `id DESC` 兜底

#### Scenario: 时间列表与行列表不一致
- **GIVEN** 跳过行过滤后 `timestamps.size != rows.size`
- **WHEN** 确认导入
- **THEN** 整批拒绝且账本零改动，期初 / 起算日不被改写

#### Scenario: 缺列与非法格式不静默回落 12:00
- **GIVEN** CSV 缺「记账时间」列，或该列出现非 6 位 / 越界值
- **WHEN** 打开预览
- **THEN** 缺列给出明确 notices 并按 00:00 处理、`checks` 不谎报已带具体时间；
  非法值整批拒；MUST NOT 静默写入 12:00

#### Scenario: 既有去重与配对口径不变
- **GIVEN** 该文件已导入过，或其中一笔已因内部转账配对移入回收站
- **WHEN** 再次选同一份文件
- **THEN** 仍按 `BOC|卡尾4|日期时间|金额|余额|交易名称` 判已导入，0 写入

### Requirement: 时间写入 MUST 只在 BOC 专属路径生效

16 列 `CsvRow` 模板与 `CsvCodec.HEADER` SHALL 保持不变；
`RecurringSchedule.toEpochMilli` SHALL 保留其 12:00 兜底供周期补记 / 模板使用；
`pagedFiltered` 的 `ORDER BY r.localDate DESC, r.timestamp DESC, r.id DESC` 与
`RecordRowCard` 的时间渲染 SHALL 不变。

理由：为修一处专属路径扩散到通用导入 / 备份往返，回归面远大于收益。

#### Scenario: 通用导入零回归
- **GIVEN** 使用者走「导入账单」或 Firefly III 入口
- **WHEN** 预览与写入
- **THEN** 模板列数、时间兜底与排序口径与改动前一致
