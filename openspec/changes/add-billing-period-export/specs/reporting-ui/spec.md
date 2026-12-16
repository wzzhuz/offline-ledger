# Delta for reporting-ui

## ADDED Requirements

### Requirement: 账单周期逐笔页导出本期核对 CSV（第 173 批）

账单周期某期逐笔页 SHALL 在「金额构成」诊断卡内提供「导出本期核对 CSV」入口，
使用者触发后 SHALL 经 `ActivityResultContracts.CreateDocument("text/csv")` 由 SAF
写出到使用者自选位置，文件名为 ASCII 的 `offline-ledger-billing-<YYYYMM>.csv`。
系统 SHALL 只导当前查看的这一期，MUST NOT 要求选账户或期数、MUST NOT 新增路由、
MUST NOT 在历史账单列表内联展开。导出 SHALL 为只读动作，MUST NOT 写 Room /
`LedgerPrefs` / 加密备份 / 既有 CSV 产品格式，MUST NOT 触发余额重算或统计聚合；
写出失败或取消选择 SHALL 给明确提示且不崩溃。

**理由**：资产页全额余额与信用卡欠款对得上、逐笔流水也与银行对得上，
差异只在「按账单周期查看」；把 App 侧判定依据带出手机才能用真实数据复算。
使用者看着哪一期就导哪一期，逐笔页已持有全部所需数据，改动面最小
（`unify-record-list-pages` §9 已否决列表内联展开）。

#### Scenario: 导出当前期且账本零写入

- **GIVEN** 打开 202612 期逐笔页，诊断卡已展开
- **WHEN** 点「导出本期核对 CSV」并在 SAF 选好位置
- **THEN** 写出 `offline-ledger-billing-202612.csv`，内容只含该期
- **AND** Room / `LedgerPrefs` / 备份 DTO / 既有 CSV 格式全部零写入，余额与统计零改动

#### Scenario: 取消或写出失败

- **GIVEN** 已点导出
- **WHEN** 使用者取消 SAF，或输出流打不开
- **THEN** 页面给出明确提示、保持原状、不崩溃
- **AND** 账本零写入

---

### Requirement: 导出内容足以复算本期金额（第 173 批）

核对 CSV SHALL 同时包含：① 本期元信息（账单月、区间起止、粗筛起点、日切小时、
规则标注、还款日、过渡期覆盖、账户名，并在每行重复）；② 逐笔流水（id、日期、
时刻、type、金额、优惠、手续费、币种、转出/转入账户、收款方、描述、备注、
`excludeFromStats`）与 `rowKind` 归期标记；③ 分期摊入逐期（planId、recordId、
期号、出账日、每期金额、`settled`）；④ 金额构成分解行（key、label、金额、笔数、
是否计入、id 列表）；⑤ 汇总 key/value（`¥X`、笔数、分期摊入、银行应还额与 Δ
若诊断卡填了、分解恒等式校验结果、币种构成、导出时刻）。
`rowKind` SHALL 由既有集合按 id 打标：`IN_PERIOD` 取自 `detailIds`、
`SHIFTED_NEXT` 取自 `breakdown.shiftedIds`、`EXCLUDED_INSTALLMENT` 取自
`breakdown.excludedIds`、`TRANSFER_EXCLUDED` 取自转账诊断行；
MUST NOT 另写区间判定、MUST NOT 按 `yearMonth BETWEEN` 重算、MUST NOT 全表加载。
分解行加总 SHALL 恒等于 `¥X`，分期摊入逐期加总 SHALL 恒等于 `installmentCents`，
`IN_PERIOD` 的 id 集合 SHALL 恒等于 `detailIds`。

**理由**：目的是把流水交给沙盒用真实银行账单复算，必须同时给银行侧对照锚点、
App 侧归期判定与金额合成链，才能区分差在「区间 / 摊入 / 符号 / 口径」哪一层。
沿用第 172 批已验证互不重叠的四集合，不引入第二套判定。

#### Scenario: 归期标记与恒等式

- **GIVEN** 某期含日切临界笔、被剔除的分期全额、还款转账与优惠
- **WHEN** 导出并解析 CSV
- **THEN** 每笔带唯一 `rowKind`，四集合互不重叠且并集为当期粗筛命中集
- **AND** `IN_PERIOD` 集合等于 `detailIds`，分解行加总等于 `¥X`，
  分期摊入逐期加总等于 `installmentCents`，恒等式校验结果为通过

#### Scenario: 银行应还额可选且仅随导出带出

- **GIVEN** 诊断卡内填了银行本期应还额
- **WHEN** 导出
- **THEN** 汇总 key/value 带出该值与 Δ，供会话侧对照
- **AND** 该值仍只源自页面内临时状态，MUST NOT 落盘、MUST NOT 写进任何账本真相源

#### Scenario: 不改金额真相源

- **GIVEN** 装上新包
- **WHEN** 打开历史账单与逐笔页
- **THEN** 24 期卡片 `¥X`、`detailIds`、诊断卡分解与既有三类导出全部零回归
- **AND** `Σ amountCents + 分期摊入` 口径与唯一统计口径一字未动

---

### Requirement: 账单周期核对 CSV 不复用旧 CSV 产品格式（第 173 批）

核对 CSV SHALL 由独立纯 JVM 编码器生成，MUST NOT 改动 `CsvCodec.HEADER`（16 列）
与 `CsvCodec.export()`（第 143 批已明确 SHALL NOT 再暴露到 UI），
MUST NOT 扩写全量 CSV 包的 8 表口径、「不含分期计划」与「规则不迁移」契约。
编码器 SHALL 位于 `core/billing/`，为纯 JVM、零 Android / Room / JSON 依赖，
自带输入值类，MUST NOT 依赖 `RecordRow` 投影。

**理由**：旧 16 列不带区间 / 日切 / 归期 / 摊入字段，全量 CSV 包被既有静态契约
锁死不含分期计划，而 `¥X` 依赖分期摊入，扩任一个都会撞既有断言或产品边界。

#### Scenario: 契约守住旧格式

- **GIVEN** 一次实现试图复用 `CsvCodec.export()` 或给全量 CSV 包加分期计划表
- **WHEN** 跑静态契约与单测
- **THEN** 断言 FAIL，改动 MUST NOT 进入 CI 绿灯

#### Scenario: 新编码器纯 JVM 可测

- **GIVEN** 构造含逗号、双引号、换行文本与多币种标签的导出模型
- **WHEN** 跑纯 JVM 单测
- **THEN** BOM / 固定表头 / 元两位小数 / `currencyCode` 非空 / 4 类 section /
  转义 / 空态 / 恒等式全部通过
