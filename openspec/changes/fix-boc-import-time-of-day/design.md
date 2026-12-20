## 数据流

```
CSV「记账时间」列 (01:11:35)
  → BocStatementCodec: RawLine.time = "011135"（已实现，仅用于 sourceId）
  → 【本批】解析 h/m/s → LocalDate.atTime(...).atZone(LedgerClock.zoneId)
  → BocStatement.timestamps: List<Long>，与 rows 同序
  → BocImportPlan.timestamps（buildBocPlan 的 map 不改顺序）
  → confirmBocImport: 按 skipRowIndexes 同步过滤
  → importBocStatement(..., timestamps)
  → RecordEntity.timestamp = timestamps[i]
  → RecordRow.timestamp → RecordRowCard 的 HH:mm
```

关键点：**现有解析已经读了时间**，只是没有把它变成 `Long` 往下游传。
`sourceId` 里的 6 位时间是字符串证据，正好说明格式稳定为 `HHmmss`。

## 决策

**只在 BOC 专属路径传一组 `timestamps`，不动 16 列模板。**
`CsvRow` 是普通「导入账单」与 FF3 / 全量 CSV 共用的投影，加时间列会牵动
`CsvCodec.export` / `parseImport` / 备份往返；而 BOC 已经有自己的
`BocStatement` 与 `BocImportPlan` 数据结构，顺着它们加一列成本最低、边界最清楚。

**时区单一出口**：用 `LedgerClock.zoneId`（`Asia/Shanghai`），
与 `LedgerClock.fromEpochMilli`、`RecordRowCard`、`RecordTimeText` 完全一致。
`localDate` / `yearMonth` 保持由 CSV `date` 独立赋值，
MUST NOT 由 timestamp 反推（否则 `19:08:52` 与 `00:00:00` 在时区边界可能串日）。

**时间格式策略**：`time` 为 6 位数字且 `h<24, m<60, s<60` → 生成 timestamp；
缺「记账时间」列 → `notices` 明确提示「未找到记账时间列，按 00:00 处理」，
`checks` 不谎报「已带具体时间」；出现非 6 位 / 越界 → `errors` 整批拒，
MUST NOT 静默回落 12:00（`ifBlank { "000000" }` 保留作空单元格兜底）。

**size 一致是硬校验**：`skipRowIndexes` 过滤后时间列表必须与行列表等长；
`importBocStatement` 入口再校验一次，不一致抛异常 → 单事务整体回滚，
避免「部分行用了错误时间」这种最难查的中间态。

## 考虑过的其他方案

| 方案 | 否决原因 |
|---|---|
| `CsvRow` 加 `time` 字段并把 `HEADER` 扩到 17 列 | 通用导入 / FF3 / 全量 CSV 往返全要改，回归面远大于收益 |
| 在 `importBocStatement` 里从 `sourceId` 第三段解析时间 | 写入路径反解析幂等键，耦合两层真相源；且缺列时无从校验 |
| 改 `RecurringSchedule.toEpochMilli(localDate, time)` 复用 | 周期补记 / 模板等入口都在用，会扩散到非 BOC 路径 |
| 存量扫库 `repairBocTimestamps()` | 使用者已恢复到导入前备份，明确不需要；不做预览、不做额外入口 |

## 约束与验收

- `check_boc_import_time.py` MUST 挂双 workflow：断言 codec 有 `timestamps` /
  `LedgerClock` / `atTime`；`importBocStatement` 体内有 `timestamps[i]`、
  **无** `toEpochMilli(ld)`、有 size 校验；`SettingsViewModel` 传过滤后的时间列表；
  `CsvCodec.HEADER` 仍 16 列；`RecurringSchedule.toEpochMilli` 定义不变；
  既有事务 / 去重 / `sourceId` 锚点保持。
- 纯 JVM 单测覆盖：两笔同日不同时间 → `timestamps` 不同且还原成
  `01:11:35` / `19:08:52`；缺列 notices；非法时间整批拒。
- 本批不改 UI，故无 instrumentation 项；真机组级项留白。
- 版本号 `0.2.159 → 0.2.160`，零改表 DB 17，同签名覆盖安装。
