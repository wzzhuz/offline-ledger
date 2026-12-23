# 实施清单：投资分析层（第 199 批 / v0.2.178 / DB 21 → 22）

> 阶段 0 对齐结论与验收标准见 `proposal.md`；技术取舍见 `design.md`。
> 逐项完成后勾选；被打断可从断点继续。**改完代码必须同步 spec**（delta 合并回 `openspec/specs/`）。
> 本 change 与仍活跃的 `add-investment-transactions` 互不触碰；其 13 项未完成项不在本清单内。

## 1. 数据层（DB 21 → 22）

- [ ] 1.1 新增 `InvestmentKnotPointEntity`：`id / accountId / knotAt / remainingCents / note / createdAt`，`(accountId, knotAt)` 索引，金额恒正 `Long` 分
- [ ] 1.2 新增 `SecurityAnalysisEntity`：`id / accountId / name / buyAt / sellAt? / buyAmountCents / clearAmountCents? / feeCents / markValueCents? / markAt? / note / createdAt`，`(accountId, buyAt)` 索引
- [ ] 1.3 `AppDatabase.version = 22`，`entities` 登记两张表，`Migrations.ALL` 仍 `emptyArray()`；版本注释补第 199 批留痕
- [ ] 1.4 `DatabaseModule` / `Converters` 零改动核对（不注册 Migration、不新增类型转换器、不新增枚举值）
- [ ] 1.5 新增 `InvestmentAnalysisDao`：两表 CRUD + 只读 `netIn` 汇总查询（按账户侧 JOIN 归户，沿用 `investmentGainByAccount` 写法）；MUST NOT 改 `aggregateAccountDeltas`

## 2. 纯 JVM 分析引擎（同源派生、零写主账本）

- [ ] 2.1 `engine/InvestmentAnnualized.kt`：简化单利 / CAGR / XIRR 三口径并列输出，各自适用标注与「不适用」降级；`Double` 只求比率、不参与金额
- [ ] 2.2 简化年化与第 198 批 `INVESTMENT_LOT` 组卡**同名同公式同标注**（首笔买入至末笔取回），`InvestmentAnnualizedTest` 锁同输入同结果
- [ ] 2.3 XIRR 二分 + 牛顿兜底、迭代上限固定；无解 / 多解 / 不收敛标「不适用」并降级前两种，不猜值不抛异常
- [ ] 2.4 `knotGain = remainingCents − netIn(T)`；`realizedGain` / `unrealizedGain` / `stockGainTotal` / `impliedCash` 一律派生不落列
- [ ] 2.5 打结点间对比：`Δremaining` / `ΔknotGain` / 区间净转入 / 本区间年化（分母固定 `netIn(T1)` 并标注）
- [ ] 2.6 双线交叉验证：损益线 `stockGainTotal` vs `knotGain(T)`、余额线 `Σ市值 + impliedCash` vs `remainingCents`；超阈值双条件 `|差额| > max(固定阈值, 相对阈值 × max(|netIn(T)|, 100分))`，默认 100.00 元 / 1%，可配置
- [ ] 2.7 固定归因清单 7 项（手续费口径 / 未登记股票 / 未填市值或估值日不一致 / 账户内现金 / 分红利息 / 时刻不一致 / 部分取回未记录）；验证结果纯会话派生、不建第三张表
- [ ] 2.8 零写库红线自检：不写 `records` / `trash` / `BalanceAdjustment`，不触发 `rebuildAllBalances` / `rebuildInvestmentPrincipals`，不回写打结点或股票表
- [ ] 2.9 单测 `InvestmentAnnualizedTest` / `InvestmentAnalysisTest` / `InvestmentAnalysisZeroWriteTest` 覆盖三口径、双线对账、阈值边界、归因、主账本零写入断言

## 3. UI（资产 Tab → 投资账户详情下，只读区块）

- [ ] 3.1 改动前 MUST 先读 `docs/页面优化经验与避坑指南.md`（活文档）
- [ ] 3.2 仅 `AccountType.INVESTMENT` 账户下加三个 `SectionCard`：打结点 / 股票分析 / 交叉验证；复用 `SectionTitle` / `MetricCell` 与既有日期、纯数字键盘写法
- [ ] 3.3 打结点表单与编辑 / 删除：时刻、手填剩余金额、备注；展示三口径年化并列与适用标注、与上一个打结点对比
- [ ] 3.4 股票分析逐行表单：名称 / 买入时间 / 卖出时间 / 买入金额 / 清仓金额 / 手续费；未清仓填 `markValueCents` + `markAt` 估值日
- [ ] 3.5 交叉验证区：双线差额、阈值状态、归因清单只读展示；阈值设置入口（默认 100.00 元 / 1%）
- [ ] 3.6 4 Tab 骨架、主导航、默认记账路径零改动；新区块不给「打开 → 点一级 → 金额 → 保存」加步

## 4. 备份 / 全量 CSV / 版本

- [ ] 4.1 新增 `BackupKnotPoint` / `BackupSecurityAnalysis` DTO（带默认值），`BackupPayload` 加两段；`BackupSchema.CURRENT` 15 → 16，`MIN_SUPPORTED` 仍 1
- [ ] 4.2 `LedgerMappers` 双向同步；v15 及更早备份缺段按空列表兼容，其余历史数据零回归
- [ ] 4.3 `FullCsvCodec.SCHEMAS` 加两段表头，`VERSION` 2 → 3；新版 MUST 能读 VERSION=1/2 旧包（缺段按空列表兼容）
- [ ] 4.4 版本守卫沿用第 198 批形态：旧版读新包给「文件版本高于当前应用」可读提示
- [ ] 4.5 `version_contract.EXPECTED_VERSION` 与 `app/build.gradle.kts defaultVersionName` 升 `0.2.178`；Release body 写明卸载重装与导出步骤
- [ ] 4.6 加密备份与全量 CSV 往返不丢两表；旧备份 / 旧 CSV 缺段兼容有单测或契约锁

## 5. 静态契约与白名单（同批同步，避免中间态假红）

- [ ] 5.1 新增 `scripts/check_investment_analysis.py`，挂 `build.yml` / `release.yml`「静态检查」步；正面锁两表 / DB 22 / 三口径同名同公式 / 双线双条件 / `markAt` / 零写库 / 备份 16 / CSV 3 / 旧包兼容；反面锁写主账本 / 收益或年化落列 / `INTERNET` 行情源 / 枚举加值 / TWR / 第二套统计 SQL
- [ ] 5.2 `scripts/check_transaction_annotations.py` 的 `WRITE_METHODS` 登记分析表自身写方法（`saveKnotPoint` / `deleteKnotPoint` / `saveSecurityAnalysis` / `deleteSecurityAnalysis` 等），各自 `db.withTransaction` 包裹且事务内只写两表
- [ ] 5.3 `scripts/check_archive_state.py` 的 `CURRENT_ACTIVE` 加 `"add-investment-analysis": "第 199 批当期"`
- [ ] 5.4 `check_complete_backup_payload.py` / `check_full_csv.py` 按新两段同步核对（能不改则只靠新契约覆盖）
- [ ] 5.5 **四件套与当期活跃白名单同批推送**；`check_investment.py` / `check_stat_rules.py` / `check_transaction_annotations.py` / `check_version_single_source.py` 零回归

## 6. 推送与实现纪律（按工作流第五节）

- [ ] 6.1 实现前先 `git fetch` 对齐远端 HEAD，防本地副本落后远端整体覆盖（踩坑清单 4.5）
- [ ] 6.2 推送前回显「目标仓库 `wzzhuz/offline-ledger` + 本地源目录」并获确认；推送脚本仓库名与路径做参数、不硬编码
- [ ] 6.3 推完用 API 列远端根目录校验；用 API 查 Actions run 结论（不用「声称完成」），CI 静默不跑按踩坑清单 2.1 排查
- [ ] 6.4 实现只推源码到 GitHub 走 Actions 在线编译（沙盒无 Android SDK / Gradle / Java 编译器，不本地编译 APK）

## 7. 收尾：同步规格

- [ ] 7.1 实现后把 4 份 delta（`reporting-ui` / `backup-restore` / `money-precision` / `build-and-ci`）合并回 `openspec/specs/`，校验规格反映新行为
- [ ] 7.2 校验主 spec 无重复 Requirement 标题、每条 ≥1 Scenario 且含 RFC2119 强度词；`ledger-transactions` / `category-stats` 确认零改动
- [ ] 7.3 `project.md` / `docs/真机验收待确认清单.md` / 活文档按第 199 批留痕；归档由使用者明确指令触发，本清单不自行归档

## 8. 装包与真机未验（留白，组级确认由使用者给）

- [ ] 8.1 装前导出加密备份 + 全量 CSV 包各一份并传出手机；卸载重装后恢复两表与主账本；覆盖安装失败提示如实
- [ ] 8.2 打结点表单手填剩余金额手感、三口径年化并列不挤且标注可读
- [ ] 8.3 股票分析逐行表单、市值与估值日入口、清仓 / 未清仓两态切换
- [ ] 8.4 交叉验证归因清单可读性、阈值设置可达性、双线差额与账面一致
- [ ] 8.5 账户详情页新区块不拖慢首屏；与统计页「含投资损益」切换并存时观感
- [ ] 8.6 两表随卸载重装 + 备份 / CSV 恢复不丢；阈值改后重复验证结果稳定
- [ ] 8.7 CI 全绿 MUST NOT 替代真机观感；未验项由 `docs/真机验收待确认清单.md` 第 199 批继承，MUST NOT 提前勾选
