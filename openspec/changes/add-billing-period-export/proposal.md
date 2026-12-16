# 按账单周期查看：导出本期核对 CSV（取证用）

**Change ID**：`add-billing-period-export`
**批次**：第 173 批
**版本**：计划 `v0.2.152`（实施轮升，四件套轮不动版本号；由 `scripts/version_contract.py` 单一确认真相）
**状态**：四件套待过目。业务代码一行未动；未推远端、未归档、未出包。
**前置**：第 172 批 `add-billing-amount-breakdown`（v0.2.151 已发版）提供逐笔页诊断卡与 `BillingBreakdown`；第 168 批 `unify-record-list-pages` 提供逐笔独立页与 `detailIds` 精筛集合。
**归属**：新开 change，不并入第 172 批（理由见 `design.md` §2）。

## Why

使用者进一步收紧了症状边界：

- **资产页的全额余额和信用卡欠款对得上** → 账本真相源、`LedgerEngine` 余额算法、
  流水落库都没问题；第 172 批复述的「银行应还含非本期项」也被认可为**对的**。
- **逐笔流水与银行对得上** → 没有缺记录、没有重复、没有错金额。
- **按账单周期查看与银行对不上，而银行在该视图里给的是「实际对应期应还」** →
  差异只可能出在 App 的账单周期视图本身：哪几笔被判进这一期、区间怎么切、
  分期怎么摊、金额怎么合成，而不是数据层。

第 172 批把 `¥X` 摊成诊断卡并给「可能」成因候选，但那只是**把数字摊开**，
没有把「App 侧判定的完整依据」带出手机，沙盒侧无法用真实数据复算。
使用者明确要求：**提供一个导出功能，把流水给出来，再用真实银行账单算问题在哪**。

现有三类导出都不足以取证：

| 出口 | 为什么不适用 |
|---|---|
| 加密备份 / 自动快照 | 密文，且不带账单周期区间、日切、规则段、归期判定 |
| 全量 CSV 包（第 142/143 批） | 静态契约锁死「8 表 / 不含分期计划 / 规则不迁移」；而 `¥X = Σ amountCents + 分期摊入`，缺摊入明细算不出 |
| 旧 `CsvCodec.export`（16 列） | 第 143 批已明确 SHALL NOT 再暴露到 UI，且不带周期口径 |

因此需要一份**挂在「按账单周期查看」逐笔页、只导当前这一期**的核对 CSV：
UTF-8 BOM 单文件、SAF 写使用者自选位置、金额元两位小数、带 `currencyCode` 列
（`backup-restore`「CSV 格式约定」），把区间元信息、逐笔流水与归期标记、
分期摊入逐期、金额构成分解一次带全。

**本批不解决口径，只做取证通道**。真实数据到手后由沙盒侧对照银行账单复算，
再判定是「修 bug 恢复原本行为」还是「改变系统行为需另建 change」——
使用者已认可银行应还额包含非本期项，但「按账单周期查看」该显示什么，
须由真实数据说话，不由本批预设。

## 对齐结论（阶段 0，使用者 2026-12-16 逐项确认）

| # | 项 | 结论 |
|---|---|---|
| ① | 要解决什么 | 把 App 侧「按账单周期查看」的判定依据（区间/规则/日切 + 逐笔归属 + 分期摊入 + 分解金额）导出，与银行真实账单对照，定位错在哪一层 |
| ② | 改什么 / 不改什么 | 见下「范围」两节 |
| ③ | 关键约束 | 三条铁律；SAF 写使用者自选位置、明文由使用者掌控、零 `INTERNET`、零新增权限/依赖；导出只读 MUST NOT 写账本；文件名 ASCII；UTF-8 BOM / 元两位小数 / `currencyCode` 列；改 UI 前必读活文档；改完同步 spec + 挂静态契约 + 白名单登记第 173 批；沙盒无 Android SDK，走 GitHub + Actions |
| ④ | 验收标准 | 见下「验收标准」 |
| ⑤ | 被否决的方案及原因 | 结论：所有「改口径去凑银行」「把银行账单导进 App」「扩全量 CSV 包」「在 App 内解析银行账单」「塞进设置页」均被否决；逐条理由见 `design.md` §9 |

### 范围：改什么

- `BillingPeriodRecordsScreen`（逐笔页）诊断卡内加一行「导出本期核对 CSV」：
  `rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv"))`
  → `contentResolver.openOutputStream(uri)` 写出；文件名 ASCII
  `offline-ledger-billing-<YYYYMM>.csv`。**入口就在「按周期查看的流水页」**，
  使用者看着哪一期就导哪一期，无需选账户/期数、无需新路由、无需新参数。
- 新增纯 JVM `core/billing/BillingPeriodExportCodec.kt`：唯一编码出口，
  输入本期元信息 + 逐笔行 + 分期摊入逐期 + 分解行，输出 UTF-8 BOM 单文件 CSV 字节。
- 导出内容（使用者授权由本批决定，目的是把流水交给沙盒复算）：
  1. **本期元信息**（每行重复，便于按行过滤）：账单月、区间起止、粗筛起点、
     日切小时、规则标注、还款日、是否过渡期覆盖、账户名
  2. **逐笔流水**：id、日期、时刻、type、金额、优惠、手续费、币种、
     转出/转入账户、收款方、描述、备注、`excludeFromStats`，以及 **`rowKind` 归期标记**
     （计入本期 / 日切临界已计入下期 / 被剔除的分期全额 / 被排除的还款转账）
  3. **分期摊入逐期**：planId、recordId、期号、出账日、每期金额、`settled`
  4. **金额构成分解行**：key、label、金额、笔数、是否计入、id 列表
  5. **汇总 key/value**：`¥X`、笔数、分期摊入、银行应还额（若诊断卡填了）、Δ、
     分解恒等式校验结果、币种构成、导出时刻
- 银行应还额与 Δ 只在**使用者主动导出**时随 CSV 带出，MUST NOT 落盘
  （延续第 172 批「输入不落盘」口径，导出文件由使用者自己掌控去向）。
- 新增纯 JVM 单测 `BillingPeriodExportCodecTest` 与静态契约
  `scripts/check_billing_period_export.py`，挂 `build.yml` / `release.yml`；
  `check_archive_state.py` 白名单登记第 173 批当期。
- 版本 `v0.2.152`（实施轮），零改表（DB 17），从 `v0.2.151` 可直接覆盖安装。

### 范围：不改什么（硬边界）

- **不改 `¥X` 金额口径**：`Σ amountCents + 分期摊入` 与
  `BillingHistoryViewModel.load()` 的 `amountCents` / `detailIds` 语义零改动；
  不改全局统计与唯一统计口径、6 条收支聚合 SQL / `StatRules` / `SettlementNet` / `CostNet`。
- 不改 `BillingCycle` / `BillingCycleTimeline` 的周期生成、日切半开区间、规则时间线、
  过渡期覆盖、`period.contains` / `isShiftedToNext`；不改第 172 批诊断卡与归因器行为。
- 不改公共 `RecordListRowCard` / `RecordListRow` / `RecordDao` 投影 / 分页 /
  明细 Tab / 24 期历史账单卡片 / 路由 / 4 Tab 骨架。
- 不改旧 `CsvCodec.HEADER`（16 列）、全量 CSV 包 8 表口径与「不含分期计划」断言、
  加密备份信封四项头部、备份 DTO、全量 CSV 重建、账单导入、FF3 导入。
- 不改表结构（`AppDatabase.version = 17`、`Migrations.ALL` 仍空）、
  `LedgerEngine` 唯一余额算法；零新增 Gradle 依赖、零新增权限、零 `INTERNET`。
- **不**在 App 内解析银行账单、**不**把银行账单做成导入入口、
  **不**把银行应还额写进 `LedgerPrefs` / Room / 备份 / CSV 产品格式、
  **不**自动生成 `BalanceAdjustment`、**不**自动改账。
- **不做** `unify-record-list-pages` §9 已否决的「账单周期内联展开」；
  导出在逐笔页诊断卡内一行，不展开列表。

## 验收标准（可测）

- **GIVEN** 任一期的逐笔页，**WHEN** 点「导出本期核对 CSV」，
  **THEN** SAF 写出单文件 ASCII 名、UTF-8 BOM、金额元两位小数、带 `currencyCode` 列；
  账本零写入（Room / prefs / 备份 / 既有 CSV 格式全部不动）。
- **GIVEN** 导出文件，**WHEN** 沙盒侧解析，**THEN** 每行本期元信息与
  `BillingPeriod` 一致；`rowKind=IN_PERIOD` 的 id 集合恒等于 `detailIds`；
  分解行加总恒等于 `¥X`；分期摊入逐期金额加总恒等于 `installmentCents`。
- **GIVEN** 含日切临界笔、被剔除的分期全额、还款转账、优惠、退款、多币种标签的期，
  **WHEN** 导出，**THEN** 各笔以独立 `rowKind` 标注、币种列非空、金额列无分位丢失。
- **GIVEN** 备注/收款方含逗号、双引号、换行，**WHEN** 导出再解析，
  **THEN** 字段不串列、不截断（转义单测覆盖）。
- **GIVEN** 写出失败或使用者取消 SAF，**WHEN** 回到页面，
  **THEN** 给明确提示且不崩溃、账本零写入。
- **GIVEN** 24 期卡片、诊断卡、既有三类导出、旧备份 / 全量 CSV 往返，
  **WHEN** 装新包，**THEN** 零回归；从 `v0.2.151` 可直接覆盖安装。
- **GIVEN** 使用者把导出 CSV 与银行账单上传到会话，**WHEN** 沙盒侧复算，
  **THEN** 能给出差在哪几笔、是区间 / 摊入 / 符号 / 口径哪一层
  （此项在会话侧完成，不写进 App）。

## 影响范围

**触及的 spec 模块**：
- `specs/reporting-ui/` —— 新增逐笔页导出入口与导出内容 Requirement（ADDED）
- `specs/backup-restore/` —— 新增「账单周期核对 CSV 遵循 CSV 格式约定」Requirement（ADDED）
- `specs/build-and-ci/` —— 新增编码器单测与静态契约 Requirement（ADDED）

**触及的文档**：`docs/页面优化经验与避坑指南.md`（实施轮回填本批经验）、
`openspec/project.md`（实施轮发版留痕）、`scripts/check_archive_state.py`（白名单）、
`docs/真机验收待确认清单.md`（第 173 批真机项）。

**是否需要重新安装包**：否（零改表、同签名，直接覆盖安装）。
**是否会丢数据**：否。
**行为变化**：账单周期逐笔页多一个只读导出入口；账本金额真相源零改动。

## 与项目铁律是否冲突

对照 `openspec/project.md` 检查：

- [x] 不违反三条铁律（数据是你的 / 账要算得准 / 记账不能变慢）
- [x] 不涉及「已确认不做」清单中的功能
- [x] 无冲突

**补充说明**：导出文件由使用者用 SAF 自选位置、明文可接受（6c-1 使用者澄清，
红线是数据流向不是本地是否加密），App 不主动上传任何地方，符合「数据是你的」；
导出内容带恒等式与归期标记，服务「账要算得准」；只读页面零新增写路径，
不影响记账摩擦。CSV 明文导出已在 v1.1 分批计划里显式放行，本批是其**同类复用**，
不重新引入被砍功能。
