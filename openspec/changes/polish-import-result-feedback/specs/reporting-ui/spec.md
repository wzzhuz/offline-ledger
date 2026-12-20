# Delta for reporting-ui

## ADDED Requirements

### Requirement: 设置页操作结果由统一对话框呈现

设置页「数据与备份」的全部操作出口（中行流水导入、识别内部转账、导入账单、
Firefly III 迁移、全量 CSV 包重建、加密备份导入导出、账本健康自检、批量统一币种等）
SHALL 共用**同一个结果对话框**反馈成功与失败，MUST NOT 再把结果文本直接塞进主页
可滚动 `Column` 的末尾，MUST NOT 只给某一个入口单独加提示。

- 对话框 SHALL 为 `AlertDialog`，标题按结果区分「操作完成」与「账本未改动」；
- 成功 SHALL 显示完整摘要文案（含写入/跳过条数、新期初 B₀、新起算日等关键数字）；
- 失败 SHALL 显示**全量**错误清单，清单 MUST NOT 截断，SHALL 用
  `LazyColumn(heightIn(max = 200.dp))` 限高可滚动，复用既有预览弹窗同款形态；
- 结果态 SHALL 由 `SettingsState.message` / `SettingsState.error` 单向派生，
  `error` 按换行拆成明细；MUST NOT 改这两个状态字段名，MUST NOT 逐个改其 20+ 个写入点；
- 结果态 SHALL 只活在 composition（只读展示态），MUST NOT 进 ViewModel 状态机、
  MUST NOT 进备份 / CSV / 快照 / 落盘。

**理由**：真机反馈「导入完成没有提示、错误信息塞进数据与备份页」；根因是页尾两个
`Text` 落在滚动列表最底部且被十几行错误撑长。活文档 §7.24「结果视图要独立于 message」、
§7.71「结果 / 错误条 MUST 置顶常驻且默认页第一屏可见」、§7.154「列表里的错误文字
可能根本没被看到」三条既有教训在设置页的补做。窗口层对话框天然置顶，且零改写入点即
让全部出口口径一致。

#### Scenario: 中行流水导入成功弹出结果
- **GIVEN** 29 行中行 CSV 已通过预览三道自检并点「确认导入」
- **WHEN** `confirmBocImport` 写入成功摘要到 `message`
- **THEN** 弹出「操作完成」对话框，显示写入条数、跳过条数、新期初 B₀、新起算日与
  「终值逐分不变」；数字与预览逐分一致；账本仅由既有单事务写入一次

#### Scenario: 14 行错误清单可滚动看全
- **GIVEN** 解析失败产生 14 行「余额链不自洽」错误
- **WHEN** 结果对话框在失败态弹出
- **THEN** 标题为「账本未改动」，首行作摘要，其余 13 行在限高 200dp 的 `LazyColumn`
  内可滚动看全；主页不再出现撑长页面的红字块；账本零改动

#### Scenario: 已全部导入过也走同一出口
- **GIVEN** 重复选择同一份中行 CSV
- **WHEN** `readBocPlan` 写入「这份中行流水已全部导入过，账本未改动」到 `message`
- **THEN** 同一结果对话框以成功/中性态弹出，MUST NOT 静默无反馈

#### Scenario: busy 期间不重复弹
- **GIVEN** 某个写操作进行中，`busy = true`，`message`/`error` 已清空
- **WHEN** 结果状态变化
- **THEN** 由 `!state.busy` 守卫，MUST NOT 弹出空结果或重复弹出；结果赋值后只弹一次

### Requirement: 页内保留一行最近结果摘要

移除页尾两个长 `Text` 后，设置页 SHALL 保留**一行**「最近结果」摘要：
`maxLines = 1` 单行省略，成功用中性色、失败用 `LedgerColors.ExpenseRed`，
点击 SHALL 重开同一结果对话框查看全量内容。

- 摘要 SHALL 不撑高页面、MUST NOT 内联长错误清单；
- 关闭对话框 SHALL 只隐藏窗口，MUST NOT 清 `message` / `error`（否则摘要消失），
  MUST NOT 触发任何写库或刷新；
- `dismiss` SHALL 由同一个 `onDismiss` 处理，与既有弹窗口径一致。

**理由**：对话框是一次性窗口，关掉后仍需一个低噪声的回看入口；单行省略既保留可发现性，
又不会回到「长文本把页面撑爆」的老病。结果态只读，杜绝「关个弹窗改了账」这类新故障。

#### Scenario: 关闭后可回看
- **GIVEN** 结果对话框已关闭，页内显示单行「最近结果」摘要
- **WHEN** 点击该摘要
- **THEN** 重开同一对话框且内容不变；`message`/`error` 未被清空；账本零改动

#### Scenario: 深浅色与金额隐藏偏好不受影响
- **GIVEN** 使用者已开启深色模式或金额隐藏
- **WHEN** 结果对话框与单行摘要渲染
- **THEN** 沿用既有语义色与排版 token，MUST NOT 新增强行配色或绕过金额隐藏口径
