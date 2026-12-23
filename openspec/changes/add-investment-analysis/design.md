# 技术设计：add-investment-analysis（第 199 批 / DB 22）

## 1. 现状

| 位置 | 现状 |
|---|---|
| `AppDatabase.kt` | `version = 21`，`@Database(entities = [...])` 含 16 张表（第 198 批关联层两表已入）；`Migrations.ALL` 仍 `emptyArray()` |
| `RecordEntity` / `TrashEntryEntity` | 已有 `principalCents: Long?`（第 186 批），第 195/196 批改纯派生列；`RecordType.INVESTMENT` 已存在；`AccountEntity.settlementTail4` 已存在 |
| `RecordDao` | 已有 `investmentGainByMonth` / `investmentGainByAccount` / `investmentRowsForPool` 等只读聚合出口；`aggregateAccountDeltas` 是余额权威算法之一 |
| `InvestmentGain.kt`（`engine`） | 纯 JVM，`gain = amountCents − (principalCents ?: amountCents)` 只派生不落库；`incomeDisplay` / `expenseDisplay` 供「含投资损益」整屏切换 |
| `core/InvestmentPool.kt` | 账户级未收回本金池，`recompute` / `endingPoolOf`；第 196 批负收益硬保护与只读诊断（累计收益率上限 20% + Σgain>0 + 期末池=0） |
| 第 198 批关联层 | `record_link_groups` / `record_link_members` + `RecordLinkRegistry`；`INVESTMENT_LOT` 组卡给累计投入 / 到账 / 已实现收益 / 持有天数 / **简化年化收益率**（标注「首笔买入至末笔取回」），关联只读 |
| `AccountDetailScreen.kt` / `AccountDetailViewModel.kt` | 账户详情页 `SectionCard` / `SectionTitle` / `MetricCell` 组合，内嵌最近 10 条流水、分期计划、校准记录等区块 |
| 备份 / CSV | `BackupSchema.CURRENT = 15`、`MIN_SUPPORTED = 1`；`FullCsvCodec.VERSION = 2`（`SCHEMAS` 表头集中定义，VERSION=1 旧包缺段按空列表兼容） |
| 静态契约 | `check_investment.py` / `check_full_csv.py` / `check_complete_backup_payload.py` / `check_archive_state.py` / `check_transaction_annotations.py`（`WRITE_METHODS`）/ `version_contract.py`，均在 `build.yml`「静态检查」步 |
| 版本 | `app/build.gradle.kts defaultVersionName` 与 `version_contract.EXPECTED_VERSION` 同为 `0.2.177` |

**结论**：主账本已有「账户级投入 / 到账 / 已实现收益」只读出口，但缺「某一时刻假设全部取回」的快照时间线，
以及「单股票粒度 + 未清仓市值」的分析维度。本 change 只用两张新表补这两块，
所有主账本查询只读复用，不新增第二套口径。

## 2. 数据模型（只新增两张表）

```
investment_knot_points
  id              Long, PK, autoGenerate
  accountId       Long            // 证券账户（AccountType.INVESTMENT），不建外键，沿用全库零外键惯例
  knotAt          Long            // epoch milli，打结点时刻
  remainingCents  Long            // 手填「当前证券账户剩余金额」，恒正分
  note            String = ""
  createdAt       Long
  index: (accountId, knotAt)

security_analysis
  id                Long, PK, autoGenerate
  accountId         Long          // 归属证券账户，用于与打结点对账
  name              String        // 股票名称 / 代码（自由文本，不建账户、不进 counterparty 别名表）
  buyAt             Long          // 买入时间 epoch milli
  sellAt            Long?         // 卖出 / 清仓时间；null = 未清仓
  buyAmountCents    Long          // 买入金额，恒正分
  clearAmountCents  Long?         // 最终清仓金额，恒正分；null = 未清仓
  feeCents          Long = 0      // 手续费合计，恒正分
  markValueCents    Long?         // 未清仓当前市值（手填），恒正分
  markAt            Long?         // 估值日；与打结点时刻不一致时给诊断提示
  note              String = ""
  createdAt         Long
  index: (accountId, buyAt)
```

**派生量一律不落列**（沿用 `InvestmentGain.gainCents` / `InvestmentPool` 先例）：

```
netIn(T)        = 只读主账本：截止 T 该账户累计转入 − 累计转出（按账户侧归集，逐分）
knotGain(T)     = remainingCents − netIn(T)                       // 可正可负
realizedGain    = clearAmountCents − buyAmountCents − feeCents      // 清仓，可正可负
unrealizedGain  = markValueCents − buyAmountCents − feeCents        // 未清仓，可正可负
stockGainTotal  = Σ realizedGain + Σ unrealizedGain
impliedCash     = remainingCents − Σ markValueCents(未清仓)          // 隐含现金，诊断项
```

**理由**：金额恒正 `Long` 分是项目铁律 2 的编码约定；盈亏与比率可正可负、且是同源派生，
落列会制造第二真相源，也会让两表看起来像「持仓 / 成本基准表」——与挂起 change 的边界冲突。
状态由字段可空性表达（`sellAt` / `clearAmountCents` / `markValueCents`），不新增枚举值。

## 3. 只读汇总口径（netIn）

新增 `InvestmentAnalysisDao` 的只读查询（不进 `StatRules`、不进 `aggregateAccountDeltas`）：

- 按 `accountId + knotAt` 截止，汇总该证券账户作为 `toAccountId` / `fromAccountId` 一侧的
  既有流水净变动；沿用 `investmentGainByAccount` 已验证的「哪一侧是 INVESTMENT 账户 JOIN 归户」写法，
  避免把活期卡侧误归户。
- 只认已落库主流水（含 TRANSFER 与 INVESTMENT 两类实际搬运），不读分析表、不读 trash。
- 结果为 `Long` 分，供 `knotGain` 与年化共用；**同一验证会话内只算一次**，避免每刷新重扫全表。

**理由**：使用者明确「证券账户转入和转出流水已有」；重建一份现金流会违反「银行 N 笔 = 账本 N 笔」
对账便利与唯一真相源。

## 4. 多口径年化（一次输入、同源派生、并列展示）

纯 JVM `InvestmentAnnualized.kt`（`engine` 包），输入「金额序列 + 起止时刻」，输出三种口径：

| 口径 | 公式 | 适用 / 标注 | 异常处理 |
|---|---|---|---|
| **简化单利年化** | `(收益 / 投入) × 365 / 持有天数` | 首笔买入 → 末笔取回或打结点，粗看资金效率；**必须与第 198 批组卡「简化年化（首笔买入至末笔取回）」同名同公式、同标注文案** | 分母 ≤ 0 或天数 ≤ 0 → 标「不适用」 |
| **CAGR 复合年化** | `(终值/初值)^(365/天数) − 1` | 一次性投入、末端全部取回——贴合「打结点假设全部取回」与「清仓金额」 | 初值 ≤ 0 / 终值 ≤ 0 / 多笔中途进出 → 标「不适用」并说明 |
| **XIRR 现金流年化** | 现金流序列折现和 = 0 求 IRR（二分 + 牛顿兜底，迭代上限固定） | 分批买入、中途转入转出；现金流直接取只读主账本转入转出 + 末期 `remaining(T)` | 无解 / 多解 / 不收敛 → 标「不适用」，降级展示前两种；**不猜值、不抛异常** |

- 打结点用 `netIn(T)` 现金流 + `remaining(T)` 末期值；单股票用买入 / 清仓 / 市值现金流 + 手续费。
- 三种口径**并列展示**、各自标注适用条件，不做单选、不做「最优口径」推荐。
- 比率计算允许 `Double` / `BigDecimal`（仅求比率与迭代），**MUST NOT 参与任何金额运算或落库**；
  金额始终是 `Long` 分整数。
- 打结点间对比：`Δremaining` / `ΔknotGain` / 区间净转入 / 本区间年化（分母固定 `netIn(T1)`，显式标注）。

**理由**：使用者「因为是一个实时分析的，直接提供多种计算方式是不是更好」——
口径差异本身就是信息；同时用「同名同公式」锁死与第 198 批组卡的重叠，
避免复发第 148 批「同一屏 500 / 30 / −500」事故。

## 5. 双线交叉验证与归因

验证结果**不建第三张表**，纯会话派生，UI 展示后立即丢弃：

| 线 | 比较式 | 差额含义 |
|---|---|---|
| 损益线 | `stockGainTotal` vs `knotGain(T)` | 两套口径算出的「到现在亏了还是赚了」是否一致 |
| 余额线 | `Σ markValueCents(未清仓) + impliedCash` vs `remainingCents` | 股票市值合计能否凑出打结点填的剩余金额 |

阈值（使用者按推荐收口，可配置）：

```
超阈值 ⇔ |差额| > max(fixedThresholdCents, relativeThreshold × basisCents)
basisCents = max(|netIn(T)|, 100)          // 100 分 = 1 元，防小额账户除零
默认 fixedThresholdCents = 10000           // 100.00 元
默认 relativeThreshold = 0.01              // 1%
```

超阈值时给「不一致」提示 + **固定归因清单**（只读，逐项带可复现的数值）：

1. 手续费口径（`feeCents` 是否含双边 / 是否已含在清仓金额里）
2. 未登记股票（该账户有交易但分析表无对应行）
3. 未填市值 / `markAt` 与打结点 `knotAt` 不一致
4. 账户内现金（`impliedCash` 反推值；为负或 > `netIn(T)` 给诊断）
5. 分红 / 利息未登记
6. 打结点时刻 ≠ 估值时刻（时刻错位）
7. 部分取回 / 部分清仓未记录

**零写库红线**：不生成 `records` / `trash` / `BalanceAdjustment`，不回写打结点或股票表，
不触发 `rebuildAllBalances` / `rebuildInvestmentPrincipals` / 任何 `db.withTransaction` 主账本写路径。

**理由**：使用者「如果两者相差过于离谱，对不上可以提示，不入库干扰主账本」；
双线比单一余额线更能定位差额来源（损益口径错 vs 市值漏填 / 时刻错位）；
双条件阈值避免小额账户被比例误判、大额账户被绝对额误判。

## 6. UI 改动清单

| 位置 | 改动 |
|---|---|
| `AccountDetailScreen` / `AccountDetailViewModel` | 仅 `AccountType.INVESTMENT` 账户下加三个 `SectionCard`：「打结点」（时间线 + 新增 / 编辑 / 删除 + 三口径年化 + 与上一个对比）、「股票分析」（逐行表单与派生收益 / 年化）、「交叉验证」（双线差额 + 阈值状态 + 归因清单） |
| 新增二级页 / 弹层 | 打结点表单、股票分析表单、未清仓市值填写（带估值日）、阈值设置（默认 100.00 元 / 1%） |
| 复用 | `SectionCard` / `SectionTitle` / `MetricCell`、既有日期与纯数字键盘写法、`AccountDetailViewModel` 的 `reload` 形态 |

**4 Tab 骨架、主导航不动**；新入口不改变「打开 → 点一级 → 金额 → 保存」默认记账路径（铁律 3）。
**改动前 MUST 先读 `docs/页面优化经验与避坑指南.md`**（活文档，AGENTS.md 硬性要求）。

## 7. 备份 / CSV / 版本 / 装包

- 新增 `BackupKnotPoint` / `BackupSecurityAnalysis` DTO（kotlinx.serialization，带默认值），
  `BackupPayload` 加两段；`BackupSchema.CURRENT` 15 → **16**，`MIN_SUPPORTED` 仍 1，
  v15 及更早备份缺段按空列表兼容；`LedgerMappers` 双向同步（含 `BackupCounts` 可不动，沿用既有兼容口径）。
- `FullCsvCodec.SCHEMAS` 加两段表头，`VERSION` 2 → **3**；新版 MUST 能读 VERSION=1/2 旧包
  （缺段按空列表兼容）；版本守卫沿用第 198 批「旧版读新包给可读提示」形态。
- `AppDatabase.version = 22`，`@Database(entities = [...])` 加两个 Entity，`Migrations.ALL` 仍 `emptyArray()`；
  `DatabaseModule` 不注册 Migration；版本注释补第 199 批留痕。
- `version_contract.EXPECTED_VERSION` 与 `app/build.gradle.kts defaultVersionName` 升 `0.2.178`
  （第 199 批）；Release body 写明卸载重装与导出步骤。
- 装包口径：装前 MUST 导出加密备份 + 全量 CSV 包各一份并传出手机；装后由备份 / CSV 恢复；
  旧版回退口径同第 198 批。

## 8. 静态契约与白名单同批同步

- 新增 `scripts/check_investment_analysis.py` 挂 `build.yml` / `release.yml`「静态检查」步：
  - 正面锁：两表名 / 两表 `entities` 登记 / DB 22 / 三口径年化与「同名同公式」锚点 /
    双线对账与双条件阈值 / `markAt` / 零写库断言 / 两表不进 `StatRules` 相关聚合 /
    备份 CURRENT 16 与 CSV VERSION 3 / 旧包缺段兼容；
  - 反面锁：分析表写 `records` / `trash` / `BalanceAdjustment`、调用 `rebuildAllBalances` /
    `rebuildInvestmentPrincipals`、收益或年化落库列、引 `INTERNET` / 行情源 / 自动市值重估、
    `RecordType` / `AccountType` 加值、TWR、第二套统计 SQL、并入挂起 change 的边界被改动。
- `scripts/check_transaction_annotations.py` 的 `WRITE_METHODS` 登记分析表自身写方法
  （如 `saveKnotPoint` / `deleteKnotPoint` / `saveSecurityAnalysis` / `deleteSecurityAnalysis`，
  各自 `db.withTransaction` 包裹，但事务内 MUST NOT 触碰主账本表）；
  与 `check_investment_analysis.py` 的零写库反面锁互为双保险。
- `scripts/check_archive_state.py` 的 `CURRENT_ACTIVE` 加
  `"add-investment-analysis": "第 199 批当期"`；**四件套与本白名单同批推送**，
  避免第 182 批「白名单未登记导致中间态假红」。
- `scripts/check_complete_backup_payload.py` / `check_full_csv.py` 按新两段同步（若能不改则只靠新契约覆盖）。
- 纯 JVM 单测：`InvestmentAnnualizedTest`（三口径 + XIRR 无解 / 多解降级 + 与组卡简化年化同值）、
  `InvestmentAnalysisTest`（`netIn` / 双线对账 / 阈值边界 / 归因 / 打结点间对比）、
  `InvestmentAnalysisZeroWriteTest`（主账本零写入断言）。

## 9. 真机未验（留白，组级确认由使用者给）

打结点表单手填剩余金额手感、三种年化并列不挤且标注可读、股票分析逐行表单与市值估值日入口、
交叉验证归因清单可读性、阈值设置可达性、两表随卸载重装 + 备份 / CSV 恢复、
账户详情页新区块不拖慢首屏、与「含投资损益」统计页切换并存时观感。
CI 全绿 MUST NOT 替代真机观感；未验项由 `docs/真机验收待确认清单.md` 第 199 批继承，
MUST NOT 提前勾选。

## 10. 考虑过的其他方案（对齐结论 ⑤ 流入）

| 方案 | 结论 | 原因 |
|---|---|---|
| ① 等完全清仓转回才结算 | ❌ 否决（使用者） | 正常股票基本不会完全转回，持有期永远看不到亏赚 |
| ② 打结点 / 股票入流水、参与统计 | ❌ 否决（使用者两轮澄清） | 制造虚拟流水、污染唯一统计口径；`StatRules` 与 12 条聚合 SQL 要改，重演双虚高 |
| ③ 交叉验证差额入库校准主账本 | ❌ 否决（使用者） | 只读提示、不入库干扰主账本；`BalanceAdjustment` 校准不进任何报表（铁律 2），语义滥用 |
| ④ 只给一种年化口径 | ❌ 否决（使用者「搞多种」） | 实时分析需要口径差异做信息；单口径在分批进出时不适用 |
| ⑤ TWR 时间加权收益率第一版 | ❌ 否决 | 需每次现金流时点的市值快照，目前只有打结点有，数据不足；留后续 |
| ⑥ 联网拉行情 / 自动市值重估 | ❌ 否决 | 本地离线无行情源；需铁律 1 显式授权写进 `project.md`；市值一律手填带估值日 |
| ⑦ 单一余额线对账 | ❌ 否决 | 无法区分「损益口径错」与「市值漏填 / 时刻错位」，改成损益线 + 余额线双线 |
| ⑧ 未清仓市值纯会话临时输入、不落表 | ❌ 否决 | 每次验证都要重填、无估值日留痕；落 `markValueCents` + `markAt` 更可复用（仍在独立分析表内） |
| ⑨ 强制填账户内现金 | ❌ 否决 | 增加输入摩擦；改为反推 `impliedCash` 当诊断项 |
| ⑩ 收益 / 年化落库列 | ❌ 否决 | 可负，违反「金额恒正 Long 分」；派生量落列制造第二真相源（design.md ⑩ 同款） |
| ⑪ 新建持仓 / 成本基准表承载主账本状态 | ❌ 否决 | 挂起 change 已否决；投资账户 `balanceCents` 已是当前投入本金，本方案两表只做分析、不承载账本状态 |
| ⑫ 给 `RecordType` / `AccountType` 加新值 | ❌ 否决 | 两表不进流水，不需要类型；`AccountType.INVESTMENT` 已覆盖 |
| ⑬ 并入仍活跃的 `add-investment-transactions` | ❌ 否决（使用者「按推荐来」） | 它剩 13 项未完成（含真机未验）、硬边界写「不新增表」，改边界会让归档与发版边界糊掉（design.md ⑰ 同款） |
| ⑭ 改表但注册 `Migration(21→22)` | ❌ 否决 | 稳定版前既定口径 `Migrations.ALL` 仍空、`project.md` 条件性暂缓；使用者明确接受卸载重装 |
| ⑮ 建第三张「验证结果」表 | ❌ 否决 | 验证是会话内派生，落表等于把只读诊断变成状态，违背「不入库干扰」 |
| ⑯ 两套现金流：分析表自己记一份转入转出 | ❌ 否决 | 使用者明确「证券账户转入和转出流水已有」；只读主账本汇总，避免银行 N 笔 ≠ 账本 N 笔 |

## 11. 取舍

- **牺牲**：市值靠手填（不实时）、TWR 不做、验证结果不留历史、三种年化可能在极端现金流下同时标「不适用」。
- **换取**：零改主账本、零改统计口径、零新增权限 / 依赖 / 网络、两表可随备份带走、
  与第 198 批「简化年化」及第 195/196 批「只读诊断」同源同形，规格腐烂面最小。
- 分析层写方法仍需 `db.withTransaction`（`WRITE_METHODS` 契约要求），但事务内只写两张分析表；
  「事务包裹」≠「写主账本」，由静态反面锁与单测双重守护。

## 12. 风险

| 风险 | 验证手段 |
|---|---|
| 简化年化与第 198 批组卡同名不同公式 → 同屏两个数 | 单测同输入同结果 + 静态契约锁同名同公式锚点 |
| `netIn` 归户错（把活期卡侧算进证券账户） | 沿用 `investmentGainByAccount` JOIN 归户写法，单测含 TRANSFER / INVESTMENT 双侧样例 |
| XIRR 不收敛被当成 0% 展示 | 标「不适用」并降级，单测锁无解 / 多解 / 迭代上限 |
| 分析表写路径越界写主账本 | `check_investment_analysis.py` 反面锁 + `InvestmentAnalysisZeroWriteTest` |
| 本地副本落后远端，推送整体覆盖（踩坑清单 4.5） | 实现前先 `git fetch` 对齐远端 HEAD，推送前回显目标仓库与本地源目录 |
| 白名单未登记中间态假红 | 四件套与 `check_archive_state.py` 同批推送 |
| CI 静默不跑 / 被误读成已通过（踩坑清单 2.1） | 用 API 查 run 结论，不用「声称完成」 |
| 误推到错误仓库（踩坑清单 4.7） | 推送脚本仓库名与本地路径做参数，推完列远端根目录校验 |
