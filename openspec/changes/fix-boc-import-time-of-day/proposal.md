## 为什么

真机反馈：「中行流水导入有个问题，时间都丢了，时间全部变成 12:00，导出的 csv 是有具体时间的」。

核查确认 CSV 与解析器都没丢时间：

- `BocStatementCodec` 读「记账时间」列，`RawLine.time = get(iTime).replace(":", "").ifBlank { "000000" }`，
  并拼进 `sourceId` 流水号（`日期8位+时间6位|金额|余额|交易名称`），例如
  `20230105190852|18100|4749337|POS退货`。
- 但 `time` **只服务于幂等键，从未传到写库实体**。
  `importBocStatement` 写的是 `timestamp = RecurringSchedule.toEpochMilli(ld)`，
  而该函数就是 `parse(ld).atTime(12, 0).atZone(LedgerClock.zoneId)` → **当天 12:00**。
- 明细行 `RecordRowCard` 的 `HH:mm` 来自 `row.timestamp`（`pagedFiltered` 有
  `r.timestamp AS timestamp`），所以写库改成真实时间后显示层无需改动。

后果：同日多笔按 `ORDER BY localDate DESC, timestamp DESC, id DESC` 排序时，
timestamp 全等 12:00，真实先后次序退化为 `id DESC` 兜底，与银行流水核对不上
（如 2023-01-05 的 01:11:35 支出与 19:08:52 POS退货）。这与第 99 批
「同一天内 MUST 按 timestamp 严格倒序」的口径冲突。

**范围收窄**：使用者已恢复到导入前备份，明确**不需要存量补正** ——
不做预览入口、不做扫库 repair、不从 `sourceId` 反推已导入记录的时间。
本批只修「从现在起重新导入时写入真实时间」，重新导入按既有从近到远顺序进行。

## 五项对齐结论

① **解决什么**：中行流水入库后交易时间全变 12:00，同日多笔次序失真。

② **改什么 / 不改什么**
- 改：`BocStatement` 增加与 `rows` 同序的 `timestamps: List<Long>`（纯 JVM，
  `LocalDate.atTime(h,m,s).atZone(LedgerClock.zoneId)`）；`BocImportPlan` 同序携带；
  `confirmBocImport` 按 `skipRowIndexes` 同步过滤时间列表；
  `importBocStatement` 签名加 `timestamps`，写 `timestamp = timestamps[i]`，
  并校验 size 一致否则整批拒（单事务回滚）。
  时间格式非法 / 缺列 → 整批拒或明确 notices 回退 00:00，MUST NOT 静默变 12:00。
  `checks` 增一行「时间列：N 行已带具体时间」便于预览核对。
- **不改**：`CsvRow` 的 16 列模板与 `CsvCodec.HEADER`、`RecordFilter`、
  `Pager` 与 `pagedFiltered` 排序、`RecurringSchedule.toEpochMilli`（其它入口仍用
  12:00 兜底）、`RecordRowCard` 时间渲染、编辑器与详情页事务、
  任何 CSV / 备份格式、4 Tab 与主导航；零改表（DB 仍 17）、零新增依赖、零 `INTERNET`。
- `sourceId` 格式与 BOC 幂等键 MUST NOT 变（时间本来就在流水号里），
  重导与去重口径不受影响。

③ **约束**：`localDate` / `yearMonth` 仍独立存 CSV 的 `date`，
  与 `LedgerClock.fromEpochMilli` 同一 `Asia/Shanghai` zone，真实 HH:mm:ss 不串日期；
  时间只在 BOC 路径生效，MUST NOT 改通用导入；静态契约锁「BOC 写入体内
  MUST NOT 出现 `toEpochMilli(ld)`」；刷新态只读；金额恒正 Long 分不变。

④ **验收（可测）**：新导入 `19:08:52` 一笔，详情页显示该时间；同日多笔按真实
  timestamp 倒序；`timestamps.size != rows.size` 整批拒且账本零改动；
  时间列缺失 / 非法有明确反馈，MUST NOT 静默回落 12:00；
  重复导入同一份仍 0 写入、`sourceId` 不变；「识别内部转账」配对、
  连续多年份导入、起点自检与 B₀ / D₀ 零回归；CI 静态 + 单测全绿；真机项留白。

⑤ **被否决方案**
- 给 16 列 CSV 模板加 `time` 列 → 动 `CsvCodec.HEADER` 与导出/导入/备份往返，回归面炸开 ❌
- 改 `RecurringSchedule.toEpochMilli` 让它带时间 → 周期补记 / 模板等入口全受影响 ❌
- 从 `sourceId` 扫库补正存量 / 加补正预览入口 → 使用者已恢复备份，明确不需要 ❌
- 让 `localDate` 从 timestamp 反推 → 与既有冗余列口径冲突，会串日期 ❌

## 影响

`ledger-transactions`（BOC 写入 timestamp 真相源）、`build-and-ci`（静态契约 + 单测）。
`reporting-ui` / `money-precision` / `backup-restore` / `privacy-security` 不动。
计划 `v0.2.159 → v0.2.160`，同签名覆盖安装。
