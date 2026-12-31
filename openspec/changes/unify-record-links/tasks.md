# 统一记录关联层 任务清单

## 1. 关联表与注册表（DB 21）
- [x] 1.1 `record_link_groups` / `record_link_members` Entity + DAO；`groupKey` 唯一索引
- [x] 1.2 kind 注册表：5 种 kind 的 role 集合、基数、展示模板、是否参与余额/统计
- [x] 1.3 `AppDatabase` version 21，`Migrations.ALL` 仍空
- [x] 1.4 纯 JVM 单测：注册表基数校验 5 种组合

## 2. 主表收编
- [x] 2.1 删 `RecordEntity` / `TrashEntryEntity` 5 个关联列
- [x] 2.2 `RecordDao` 6 处关联查询改按关联表 JOIN + kind 分流
- [x] 2.3 `EditorEntityMerge` / `LedgerMappers` / `BocTransferMatcher` 改读关联表
- [x] 2.4 `LedgerRepository` 写路径：删除 / 回收站恢复时成员行不丢
- [x] 2.5 逐类等价性单测：`SettlementNet.balance`、`CostNet.deduction`、
      同组恰好两条、返款 LIMIT 1、SETTLEMENT 累计限额 ≤ 原金额

## 3. 迁移通道
- [x] 3.1 `FullCsvCodec` records 表头删 5 列，加 `LINK_GROUPS` / `LINK_MEMBERS`
- [x] 3.2 `FullCsvPlanner` 一处集中转换器：旧 5 列 → 组/成员；新两段直读
- [x] 3.3 `BackupPayload` 删 5 字段、加 `linkGroups` / `linkMembers`，转换器共用
- [x] 3.4 显式版本守卫：新版文件旧版拒绝读并给可读提示；新版能读旧版
- [x] 3.5 单测：旧 CSV / 旧备份导入 4 类完整还原；新 CSV / 新备份往返不丢

## 4. 既有 4 类详情页等价
- [x] 4.1 详情页按 `recordId` 查所属组、按 kind 选模板
- [x] 4.2 4 类既有文案 / 入口 / 净额展示与迁移前逐字等价
- [x] 4.3 编辑器 4 类关联入口改走关联表，删除「结算本金取该笔本金」误导文案

## 5. INVESTMENT_LOT 新能力
- [x] 5.1 注册 kind：BUY 1 条、EXIT N 条、status OPEN/CLOSED
- [x] 5.2 关联候选：时间严格更早（同日比 timestamp）、同投资账户、组未 CLOSED、
      未归档、不 firstOrNull、不自动挑、不整批拒
- [x] 5.3 「标记完全取回」开关 → `status = CLOSED`，候选立即消失
- [x] 5.4 详情页组汇总卡：累计投入 / 累计到账 / 已实现收益 / 持有天数 /
      简化年化（标注「首笔买入至末笔取回」）/ 组内角色明细
- [x] 5.5 三条守恒单测：Σ组收益 = 账户投资损益、Σprincipal = Σ投入、组卡零写库

## 6. 契约与版本
- [x] 6.1 反面锁：主表 / Trash / BackupPayload / CSV 表头不得出现 5 个旧关联字段
- [x] 6.2 注册表基数规则与 §9 边界文案进契约
- [x] 6.3 `check_transaction_annotations.py` 登记新写方法；`check_archive_state.py` 当期白名单
- [x] 6.4 `version_contract.py` / `build.gradle.kts` → v0.2.177；release body 复述 §7 步骤

## 7. 真机验收
- [ ] 7.1 按 design.md §7 完成导出双份 → 传出手机 → 卸载 → 安装 → 导入
- [ ] 7.2 逐类抽查一条旧数据（报销冲减 / 中奖返款 / 返红包 / 同笔支付 / 定期），
      月度结余与趋势与迁移前逐分一致
- [ ] 7.3 新能力：一对多关联、CLOSED 后候选消失、时间更早过滤、组卡收益与年化
- [ ] 7.4 删除→回收站恢复关联不丢；重复导入 0 写入
- [ ] 7.5 新版导出的文件旧版拒绝读（可读提示）；失败回退装回 v0.2.176 能恢复
- [ ] 7.6 详情页排版 / 关联 sheet 手感 / 候选空列表提示

## 第 198 批留痕（v0.2.177，DB 20→21，统一记录关联层）

- 方案（使用者确认）：5 个旧关联字段全收编（投资类型当前无关联数据，`linkedInvestmentId` 直接删、不迁移）；主表零关联列，改 `record_link_groups` / `record_link_members` 两表 + 纯 JVM kind 注册表；CSV 与加密备份双通道导出/导入，导入器一处集中转换旧 5 列；DB 21 一次卸载重装；导入预览不加关联入口，全部导完后再在详情页关联；只展示时间更早且未标记完全取回的买入行；组卡展示累计投入 / 到账 / 收益 / 持有天数 / 简化年化。
- 落地：① 两表 + `RecordLinkDao` + `RecordLinkRegistry`（5 种 kind 的 role 基数 / 展示模板 / 边界注释）；② 主表 / Trash / BackupRecord 删 5 列，6 处 DAO 关联查询改 JOIN + kind 分流，`EditorEntityMerge` / `LedgerMappers` / `BocTransferMatcher` / `SeedCallback` 同步；③ 4 类写路径改 `attachToLinkGroup` / `createPaymentSplitGroup`，导入导出补 `linkGroups` / `linkMembers`；④ `FullCsvCodec` VERSION=2 加两段表与旧包兼容，`FullCsvPlanner.buildLinks` 集中转换；`BackupSchema.CURRENT` 15 版本守卫；⑤ `InvestmentLotMath` 组卡 + 3 个纯 JVM 场景，详情页组卡与「关联买入」「标记完全取回」入口；⑥ `check_record_links.py` 新契约 + 13 个既有契约正面锁迁移 + WRITE_METHODS / 双 workflow / v0.2.177 同步。
- 修复链（每推一次等编译）：`281c3b0` KSP MissingType（新 Entity 未注册进 `@Database`）→ `4f666c1` 补注册 + 加密备份导出漏关联层 + 旧 CSV 额外列保留 → `becb706` LedgerMappers 删列遗留 4 处逗号 → `19735ff` 详情页宿主补 import → `50b6174` 单测口径同步（旧包转换器真覆盖）→ `4697494` 版本守卫漏掉 VERSION=1 旧包。`编译与校验` run 全绿（静态契约 / 单测 / Debug / Release lintVital / 签名核对 / 制品上传）。
- 发版 run `51244434487` 全步骤 success，含「上传到坚果云」；指标制品 `offline-ledger-metrics-v0.2.177-p-m-nsfalse` 证明真实上传。
- 坚果云：`/my-apps/offline-ledger-releases/offline-ledger-v0.2.177-release-46974943.apk`；SHA256 `69384c17449b42094185289cc97f131b17462037da0e4a66d37ac4de2ee3897e`（Release notes 校验信息）。
- 数值验证（与 `InvestmentLotMath` / 转换器等价的独立 Python 复现 4 组）：① 一笔买入 3 笔取回（投入 100000.00 / 到账 101000.00）→ 收益 **+1000.00**、持有 365 天、简化年化 1.00%；② 使用者实际数据（投入 500000.00 / 到账 500654.16）→ 收益 **+654.16**、持有 999 天、年化 0.048%，与成本池口径同源；③ 真实亏损清算 → 收益 −8000.00、年化 −8.00%，可展示；④ 旧 5 列集中转换器：报销冲减 / 中奖返款 / 返红包 / 同笔支付 → 4 组 9 成员（2 / 2 / 3 / 2），成员角色与基数规则一致。
- 真机待验：见 `docs/真机验收待确认清单.md` 第 198 批；CI 全绿不替代真机，尤其 4 类旧数据迁移后月度结余 / 趋势逐分一致这一条。

## 第 199 批补充留痕（v0.2.179，关联入口冷启动修复）

- 使用者真机反馈「定期的操作关联关系入口在哪，没找到」：候选查询只认已入组的 BUY，而第一组只能由该入口创建，形成冷启动死锁。
- 修复：候选改从 `records` 出发 LEFT JOIN 关联表（未入组买入行可建第一组）、`LinkBuyCandidateRow.groupId/groupKey` 可空、ViewModel 传 `selfId` 排除自身、候选为空给只读提示；`check_record_links.py` 加正反面锁，`v0.2.179` 版本与 release body 同步。
- 实现提交 `b19dee4` → push CI 全绿；发版 run `51717919704` success 含坚果云；SHA256 `3e2c08cb1a9c8f8d83b30760a118ac9858404d9e44ae0d5b6a4b1ca952945a53`。
- 入口：明细 → 点开「投资·收回」流水 → 详情页「关联买入（N 笔候选）」；第 7 组真机验收项仍留 `[ ]`，补充清单见 `docs/真机验收待确认清单.md` 第 199 批补充。

## 第 201 批留痕（v0.2.182，DB 22→23，投资展示语义与关联入口修复）

- 使用者真机反馈 5 条：① 投入 / 收回应像收支一样分色、已完全取回再给一色；② 定期账户底下冗余显示打结点 / 股票分析；③ 收益总结插在流水信息中间不好区分；④「标记完全取回」点后不变化、可重复点、返回键要按多次才能退，且没有撤销；⑤ 关联按钮与收益信息位置不合理、没显示关联了哪笔买入。
- 方案（使用者「按推荐来」）：投资三态色走 `InvestmentDisplay` 唯一出口、不借收支红绿；`investmentKind`（DEPOSIT / SECURITY）分流账户详情；详情页横线 + 标题 + 浅底卡三段；组卡补对应买入与可读取回行；toggle 撤销 + `detailRevision++` + 压栈去重；全部合并 v0.2.182 一次重装。
- 落地：① `investmentKind` 列走完 AccountEntity / BackupAccount / FullCsvCodec(VERSION 4) / FullCsvPlanner / LedgerMappers / LedgerRepository CSV 导出 / AccountDao / AssetsViewModel / 新建与编辑表单 / 账户详情分流；`BackupSchema.CURRENT` 17、`AppDatabase.version` 23。② `lotStatus` 只读派生列 5 处 DAO 查询 + RecordRow / RecordListRow；`InvestmentDisplay.accent(dir, lotStatus)` 三态色与 `closedBadge`，两套列表卡 + 详情页共用。③ `InvestmentLotMath` 加 `InvestmentLotBuyRow` / 取回日期；详情页「关联与收益」独立区块（含关联按钮、空态、撤销、状态色）。④ Host：`onToggleLotClose` 补 `detailRevision++`，`onOpenRelated` 压栈去重。
- 契约：新增 `check_investment_ui.py`（三态色 / 品种分流 / 分块 / 撤销 / 返回层级 / 双 workflow）；DB 23 / CURRENT 17 / VERSION 4 后顺延 31 个历史契约的版本守卫；`check_investment_ui.py` 挂双 workflow；`InvestmentDisplayTest` 4 场景。全契约 `FAILS=0`。
- 修复链：`d8dfed7` 首次推送 → `9dee9fc` 补 `RecordListRow.lotStatus` 派生列（RecordListRowCard 编译报 Unresolved reference）→ `编译与校验` run 全绿（静态契约 / 单测 / Debug / Release lintVital / 签名核对 / 制品上传）。
- 发版 run `52246082379` 全步骤 success，含「上传到坚果云」；指标制品 `offline-ledger-metrics-v0.2.182-p-m-nsfalse` 证明真实上传。
- 坚果云：`/my-apps/offline-ledger-releases/offline-ledger-v0.2.182-release-9dee9fcb.apk`；SHA256 `a13a37879fd2eea41e8cf9c13d594c34dd36a8f59f254f9f19e734706e7ef367`（Release notes 校验信息）。
- 数值验证（等价独立 Python 复现）：① 组卡「一笔买入 3 笔取回」→ 收益 +1000.00、持有 365 天、简化年化 1.00%，`buys` 明细 1 条 / `exits` 3 条；② 三态色互异（投入 / 收回 / CLOSED），徽标只在 CLOSED 出现；③ 迁移守卫VERSION=4 可读 1/2/3 旧包，缺 `investmentKind` 列按空串兼容；④ 详情页分块顺序：基础信息 →「关联与收益」→ 既有区块，组卡不参与余额与统计。
- 真机待验：见 `docs/真机验收待确认清单.md` 第 201 批；CI 全绿不替代真机，尤其升级后 4 类旧数据与关联组零回归这一条。

## 第 202 批留痕（v0.2.183，零改表，真机修正）

- 真机反馈两条：① 编辑账户里出现两处「投资账户品种」选择（第 201 批在识别配置块与账户类型块各插了一份）；② 从「对应买入」跳到买入记录后，组卡仍显示「对应买入」并列出可点跳的买入行（含自己）。
- 修复：① 品种 chips 只在「账户类型」下方保留一处，说明文案随之挪过去；`check_investment_ui.py` 加反面锁 `AssetFormSectionTitle("投资账户品种")` 计数必须为 1。② 组卡按 `fromBuySide = row.investmentDirection == 1` 分流：取回行看「对应买入 + 组内取回」，买入行标题标「（买入视角）」、改显示「关联取回」列表且不再列买入行；取回视角过滤本笔自身并标注「本笔取回已计入上方汇总」。累计投入 / 到账 / 收益 / 持有天数 / 简化年化两类视角完全一致。
- 词仍用已定会计口径「取回 / 收回」，不引入「卖出」新词；契约新增视角分流三锚点 + 自身过滤锁。
- 实现提交 `9478441`，`编译与校验` 全绿（静态契约 / 单测 / Debug / Release lintVital / 签名核对 / 制品上传）；全契约 `FAILS=0`。
- 发版 run `52253864886` 全步骤 success 含坚果云上传；指标制品 `offline-ledger-metrics-v0.2.183-p-m-nsfalse` 证明真实上传。
- 坚果云：`/my-apps/offline-ledger-releases/offline-ledger-v0.2.183-release-94784417.apk`；SHA256 `cecd84bb2e95dd3a3aae6ddd83f8dc96af14a2a33047c641065076f3c9219e59`。
- 零改表，可直接覆盖 v0.2.182，数据不丢。真机待验：编辑页品种只出现一次；取回 →「对应买入」→ 买入页显示「关联取回」且无自跳行；返回一次能退出。

## 第 203 批留痕（v0.2.184，零改表，账户表单规格驱动）

- 真机/评审三条：① 品种只有证券/定期不合理（零钱通、余额宝无处安放）；② 理财账户的「储蓄卡/信用卡/不设」卡种多余；③ 编辑账户页各种专项选项平铺、后续加需求更乱。
- 实现（提交 `4ff357c`，8 文件 +371/−92）：
  - `InvestmentKindRegistry` 纯 JVM 注册表，5 类 + `CUSTOM:` 自定义：`SECURITY` / `DEPOSIT` / `MONEY_FUND`（零钱通、余额宝）/ `WEALTH`（银行理财基金）/ `OTHER`。`investmentKind` 本就是 String? 列，**零改表**。
  - null 兜底改为「不显示任何专项区块」，不再按证券兜底；`AccountDetailScreen` 只按注册表决定是否显示打结点 / 股票分析。
  - 编辑页改 `AccountFormSpec` 配置驱动分区：识别配置（中行流水对方卡号尾 4 + 识别词、4 段说明）收进默认折叠的「专项设置」，标题行给「尾4 · N 个识别词」摘要；仅 `DEPOSIT` / `SECURITY` 可见并保存，其余品种不留残值。
  - 卡种只对 `ASSET` / `LIABILITY` 出现；`INVESTMENT` / `PREPAID` 隐藏且保存时清空；新建页同规格。
  - `InvestmentKindRegistryTest` 70 行；`check_investment_ui.py` 加注册表、null 兜底、卡种收敛、折叠摘要锁；`version_contract.py` / `build.gradle.kts` / `release.yml` 升 0.2.184。
- `AccountType` 4 类、余额规则、`StatRules` 唯一口径、关联层、成本池重算器、备份 / CSV / DB 版本全部不动。
- 实现提交 `4ff357c` 的 `编译与校验` 全绿；全契约 `FAILS=0`；本地/远端 tree 逐 blob 比对 0 不一致。
- 发版 run `52275479654` 全步骤 success 含坚果云上传；指标制品 `offline-ledger-metrics-v0.2.184-p-m-nsfalse`。
- 坚果云：`/my-apps/offline-ledger-releases/offline-ledger-v0.2.184-release-4ff357cd.apk`；SHA256 `6658f1f99a56aa57f1ac3cef42826b1f6ac425a91aa8eedc272b0c2aa861ee32`。
- 零改表，可直接覆盖 v0.2.183，数据不丢。真机待验：五个品种 + 自定义各建一次、零钱通详情页无证券区块、卡种切类型后清空、折叠摘要与状态回填、新建/编辑/保存/重开草稿不丢。

## 第 204 批留痕（v0.2.185，零改表，投资态账户选择器修正 + 发版基础设施）

- 真机反馈：中行导入 2 笔（一笔定期买入、一笔定期取回），买入行能改成投入；取回行被记为支出、改投资类型后「账户选了没反应」。
- 根因：`AccountPickerSheet` 的 `selectedId` / `onSelect` 只枚举 `TRANSFER` / `EXPENSE`，投资态（第 189/193 批才改成两张账户卡常驻）落到 `else -> onTo`，点转出卡却写转入侧；买入行正好要改转入侧所以能改，取回行要改转出侧故表现为无反应，且方向反了会静默造错账。
- 实现（提交 `05d663c`）：抽 `isTwoSided` 语义的 `targetSide = TRANSFER || INVESTMENT`，selectedId / onSelect / 标题统一按 `target` 分流；调用处 `lockTarget` 覆盖投资态，标题「选择转出账户 / 选择转入账户」。保存校验加「必须恰有一侧是投资理财账户」硬拦截；`investmentPrincipalCents == null` 时只读位改提示「请先指定投资账户」而非整行消失；`check_investment_ui.py` 加正反锚点锁。
- 发版基础设施修复（提交 `fca5a9a`）：release.yml 的「创建 tag 并发布 Release」`run: |` 块逐批堆历史说明，中文 UTF-8 字节越过 GitHub 单表达式 21000 上限，报 `Exceeded max expression length 21000`；workflow 名回退成文件路径、push 产生无 jobs 的 failure run、`workflow_dispatch` 返回 422。已把 body 生成外置为 `scripts/release_body.sh`（参数接 apk/size/sha/files，`RELEASE_KEYSTORE_B64` 由 step env 继承），workflow 只留一行调用；`check_initial_balance_date.py` / `check_record_links.py` 断言目标迁到新脚本，`check_workflow_syntax.py` 加「不得再把历史分支堆回 release.yml」反面锁。后续批次在 `scripts/release_body.sh` 加版本分支即可。
- `AccountType` 4 类、余额规则、成本池重算器、关联层、备份 / CSV / DB 版本全部不动；全契约 `FAILS=0`。
- 发版 run `52309992972` 全步骤 success 含坚果云上传；指标制品 `offline-ledger-metrics-v0.2.185-p-m-nsfalse`。
- 坚果云：`/my-apps/offline-ledger-releases/offline-ledger-v0.2.185-release-fca5a9ae.apk`；SHA256 `4e5b8fc82be5a79a3504ad326717b0a6c46ceb15edfdb9f5930bc61a962740f8`。
- 零改表，可直接覆盖 v0.2.184，数据不丢。真机待验：取回行改投资类型后点「转出账户」选定期一本通应立即回填、标题为「选择转出账户」；两侧都是普通账户时保存被拦；未指定投资账户时只读提示可见；重算投资本金后收益为正且投资账户归零。

## 第 205 批留痕（v0.2.186，零改表，编辑态本金回归成本池唯一真相）

- 真机反馈：把中行导入的定期取回行（原记为支出）改成投资类型后保存，被拦「转回金额需在 0 与投入本金之间」；但这笔定期有收益，到账本就高于投入。
- 根因：该校验是第 188/190 批「结算开关决定本金」时代的残留。第 195/196 批已把 `principalCents` 定成纯派生列、由 `InvestmentPool.recompute` 按时间正序全量覆盖；有收益的取回（`到账 >= 池余额`）正是**自动结算条件**而非异常。编辑器却仍用 `amount > before` 拦它，且编辑保存路径只跑 `rebuildAllBalancesInternal()`、不跑成本池重算，`derive()` 自己按账户当前余额算第二套本金。
- 实现（提交 `4f67060`，7 文件 +64/−40）：
  - 删除 `amount > before` 与 `before <= 0 无需结算` 两条过期校验；`principalCents <= 0` 放宽为只判 null（0 元归零结算仍合法）。
  - `derive()` 退化为只读安全默认（一律 = 金额），MUST NOT 再按结算开关 / 账户余额算第二套本金。
  - 编辑保存成功后，若最终或原类型是 INVESTMENT，自动 `rebuildInvestmentPrincipals(forced)` 跑成本池重算并 `DataRefreshBus.notifyChanged()`；`settleInvestment` 降级为本次保存的 forced 标记，编辑态不再由 `principal != amount` 反推勾选（避免旧结算行被误当 forced 写出负收益）。
  - `LedgerRepository.rebuildInvestmentPrincipals` 增加 `forcedSettlementIds` 参数，与导入预览的 forced 同构。
  - 结算 sheet 文案改为「有收益自动结算无需勾选，只有亏损清算才勾」；首屏只读位改为「本金（暂按金额）· 已实现损益 由保存后成本池重算确定」。
  - `check_investment.py` 加正反锁（不得再按 amount > before 拦取回行 / 编辑保存必须接重算），并同步 `settleInvestment = false` 锚点。
- `AccountType` 4 类、余额规则、关联层、备份 / CSV / DB 版本全部不动；全契约 `FAILS=0`。
- 实现提交 `4f67060` 的 `编译与校验` 全绿；发版 run `52321585086` 全步骤 success 含坚果云上传；指标制品 `offline-ledger-metrics-v0.2.186-p-m-nsfalse`。
- 坚果云：`/my-apps/offline-ledger-releases/offline-ledger-v0.2.186-release-4f67060e.apk`；SHA256 `7763a23a5e2f2dcc107d762f5611d0b787d92667e69d4ae8d19539bc3ec8b3d2`。
- 零改表，可直接覆盖 v0.2.185，数据不丢。真机待验：取回行进编辑改投资后保存不再被拦；统计页「含投资损益」等于手工核算的正数；投资账户余额归零；重复保存与手动重算结果稳定。

## 第 206 批留痕（v0.2.187，零改表，起始目录记忆 + 收入行认领为退款）

- 真机反馈：导出备份文件会记住目录，选择恢复文件 / 导入中行流水每次从系统选择器根起步；中行导入的退款被记为 INCOME，希望关联原支出后转换成退款以免统计口径失真。
- 查证：CreateDocument 带 EXTRA_TITLE，系统 picker 自己记住上次保存位置；OpenDocument 无此行为，且 App 未存路径、未传 EXTRA_INITIAL_URI。minSdk 26 起 DocumentsContract.EXTRA_INITIAL_URI 可用。
- 实现（提交 `1df5fea`、`2bcc54f`）：
  - `DocumentDirPrefs` 只存一个 content URI 字符串（导出 / 打开成功时 takePersistableUriPermission 后记住），`initialUri()` 在持久读权限仍有效时给出起步位置；`OpenDocumentWithInitial` 自定义 contract 把 EXTRA_INITIAL_URI 塞进 Intent；「从文件恢复」与「导入中行流水」都注入，入口页 / 数据页显示「上次：xxx」「上次目录：xxx」并可清除。原生 `ActivityResultContracts.OpenDocument()` 仍保留在其它导入项，第 143 批单文件容器契约不动。
  - `RefundClaimRules` 纯 JVM 校验（与 recordSettlement 同款三条 + 防重复认领）+ `RefundClaimRulesTest` 7 项；`claimRefundForIncome` 单事务**原地 UPDATE** 补齐 type=SETTLEMENT / 分类继承 / excludeFromStats 继承 / 币种 / 对方 / 备注 / 清空附加金额列，再 `attachToLinkGroup(SETTLEMENT_ORIGINAL)` + `rebuildAllBalancesInternal()`。不插入新行、不进回收站；行数 / 金额 / 时间 / 到账账户 / importSource / sourceId 全不变。
  - 收入行详情页新增「关联记录 · 退款」区块（横线 + 标题 + 浅底卡，与投资组卡同款），候选由 `refundCandidateRows` 粗筛（同币种、金额不小于本笔、支出账户未归档）再由 VM 按 `settlementTotalFor` 过滤剩余可报；不自动挑、不 firstOrNull。`WRITE_METHODS` 登记新写方法，`check_refund_claim.py` 正反锁挂双 workflow。
- 统计口径：认领后 StatRules 只认 EXPENSE/INCOME，收入少一笔虚增；3+3 条 SETTLEMENT 聚合按发生期冲减支出；`aggregateAccountDeltas` 不按 type 分支，账户余额与净资产零影响。
- 全契约 `FAILS=0`；发版 run `52430428595` 全绿含坚果云上传，指标制品 `offline-ledger-metrics-v0.2.187-p-m-nsfalse`。
- 坚果云：`/my-apps/offline-ledger-releases/offline-ledger-v0.2.187-release-2bcc54f5.apk`；SHA256 `451e23124b14446829fc28d217d1a4740d3c2710696f804b50d026098ca7786c`。零改表可直接覆盖 v0.2.186。
- 编译修复：`RefundCandidateRow` 顶层投影 MUST 在 `RecordDao` 接口外，第一次推送误插接口内导致 KSP 未解析（提交 `2bcc54f` 修正）。

## 第 207 批留痕（v0.2.188，零改表，撤销认领为退款）

- 真机反馈取舍：三个文件选择器仍共用同一个「上次目录」，导入流水不频繁、不值得为分槽带来额外开销；但「关联错了必须能撤销认领」是必要能力。
- 查证限制：第 206 批 `claimRefundForIncome` 原地 UPDATE 时把 `categoryId` / `rootCategoryId` / `excludeFromStats` / `currencyCode` / `counterparty` / `note` 覆盖成原支出的值，主表与关联表**都没有快照列**。零改表下无法逐字段还原原始收入行的描述信息；要做到需 DB 24 加快照表 + 再卸载重装，按使用者取舍不做。
- 实现（提交 `6f9779d`、编译修复 `5415fc6`）：
  - `undoRefundClaim(recordId)` 单事务：校验 `type=SETTLEMENT` + `importSource` 非空 + 在 `SETTLEMENT_ORIGINAL` 组里为 `ROLE_SETTLEMENT`，然后 `withResolvedRoot(withCurrency(...))` 原地改回 `INCOME`、`excludeFromStats=false`、`fromAccountId=null`，`recordLinkDao.removeRole(recordId, ROLE_SETTLEMENT)`，`rebuildAllBalancesInternal()`。不新增行、不删除行、不进回收站；币种按入账账户重算，rootCategoryId 按当前分类重算。
  - **空组（只剩 ORIGINAL）刻意不删**：`settlementTotalFor` / `settlementLinksFor` / `relatedRecordSummary` 都只取 `ROLE_SETTLEMENT`，空组天然无影响；留着还能让下次认领同一笔支出复用 `attachToLinkGroup` 的 existing 分支。
  - 判据与写方法同源：`DetailViewModel.canUndoRefundClaim` 只在导入流水认领来的 SETTLEMENT 行显示入口；由原支出详情页 `recordSettlement` 新插入的退款行不显示（它本来就能直接删除）。
  - 详情页「关联记录 · 退款」区块扩成双视角：INCOME 视角列候选，SETTLEMENT 视角显示「已认领为退款」+「撤销认领为收入」；宿主层二次确认弹窗，BackHandler 单一注册点消费系统返回，不叠加返回层级。
  - `WRITE_METHODS` 登记 `undoRefundClaim`；`check_refund_claim.py` 扩展撤销正反锁（MUST NOT insert / deleteById / toTrash），沿用既有挂点不新增脚本。
- 统计口径：撤销后收入重新计入 `StatRules`、3+3 条 SETTLEMENT 聚合少一行冲减，`aggregateAccountDeltas` 不按 type 分支 → 账户余额与净资产不变；`importSource` / `sourceId` 保持，重导同一份中行文件不会重复记账，可重新认领到正确支出。
- 限制如实说：分类 / 对方 / 备注沿用认领时补齐值，可在编辑态校正；`excludeFromStats` 固定恢复为 false（导入行默认值），若认领前被手工改过不会还原。
- 中途两处编译假红已修：候选回调需 `?.invoke`（条件复杂不智能转换）、`showUndoClaim` / `refundError` 状态须提升到宿主顶层供块外弹窗使用。
- 全契约 `FAILS=0`；发版 run `52438508664` 全绿含坚果云上传，指标制品 `offline-ledger-metrics-v0.2.188-p-m-nsfalse`。
- 坚果云：`/my-apps/offline-ledger-releases/offline-ledger-v0.2.188-release-5415fc6e.apk`；SHA256 `c0998d1d9970b03508022fad746b4cd0b2eb07263249c5b8d0bc0527dcc9a082`。零改表可直接覆盖 v0.2.187。

## 第 208 批留痕（v0.2.189，零改表，写后概览刷新 / 退款候选与编号关联）

真机反馈两条：① 明细页按月查看时日头「支出 · 收入」把标了「不计入收支」的流水仍统计进去；② 一笔 2023 年收入做退款认领，候选全是 2026 年（支出比收入晚）。使用者提出「每天流水有唯一 id，详情页展示出来，认领时按 id 关联」并询问方案是否可行。

- ① 根因：SQL 本身正确（`dailyTotals` / `dailyTotalsForCurrency` / `dailySettlements` 全带 `excludeFromStats = 0 AND type IN ('EXPENSE','INCOME')`），是**概览缓存没刷新**。`DetailViewModel.reload(f)` 只由 `_filter.collect` 触发；写操作走 `LedgerApp.onSaved → refreshTick → DetailScreen.LaunchedEffect(refreshTick) { pagingItems.refresh(); vm.refreshCounterparties() }`，第 180 批禁止 `bumpRevision()`（会写回 `_filter`、重建 Pager、列表回顶）时把概览刷新一并丢了。切月再切回即正确可复现。
  - 修法：`refreshOverviewOnly()` 读 `_filter.value` 调既有 `reload`，**不写回 `_filter`**；`LaunchedEffect(refreshTick)` 与下拉刷新块并列调用。`_filter.flatMapLatest` 的 Pager 架构、滚动锚点、`check_detail_scroll_on_write.py` 原四条纪律全不动，只加一条正面锁。
- ② 根因：`refundCandidateRows` 缺「支出时间不晚于收入」约束，又按 `localDate DESC` 取 `LIMIT 60` → 拿到全库最新 60 笔支出。第 195 批讨论过「买入日期 ≤ 收回日期」，第 206 批实现候选时漏落。
  - 修法：加 `(r.localDate < :localDate OR (r.localDate = :localDate AND r.timestamp <= :timestamp))`，VM 传收入的 `localDate` / `timestamp`；倒序 + LIMIT 60 在有了上界后语义变成「最接近退款日的一批」。
- ③ 使用者 id 方案判定**可行且推荐**：`RecordEntity.id` 是库内唯一主键，同库会话内抄号定位可靠；但**不是跨备份稳定键**（全量 CSV 用 `rowKey` 重建、`FullCsvPlanner` 把 id 从 1 重排，加密备份同理）。所以只作「轻量定位键」，关联层仍用 `groupKey + recordId`，一行不动。
  - 详情页新增「记录编号 #xxx」（基础信息区，与「不计入收支」「来源」同组，全类型显示）。
  - 「关联记录 · 退款」卡内 INCOME 视角新增「按记录编号关联」：数字输入 → `refundPreviewById` 只读预览「将关联到：#id · 日期 · 金额 · 描述」→「确认关联（仍走全额校验）」→ 同一个 `claimRefund`，`RefundClaimRules` 的类型 / 币种 / 累计限额 / 防重复一条不绕过。候选列表修好时间上界后保留，两者不是两套写路径。
- ④ 具体失败原因：`claimRefundForIncome` 由 `Boolean` 改 `String?`（null = 成功），`RefundClaimRules.validate` 的 err 不再被吞；VM `claimRefund` 同改，宿主显示「认领失败：具体原因」。写库语义、事务边界、原地 UPDATE 形态全不变。
- 实现提交 `c439f1f`，编译修复 `0965d95`（缺 `kotlinx.coroutines.launch` import）；全契约 `FAILS=0`；发版 run `52467903859` 全绿含坚果云上传，指标制品 `offline-ledger-metrics-v0.2.189-p-m-nsfalse`。
- 坚果云：`/my-apps/offline-ledger-releases/offline-ledger-v0.2.189-release-0965d952.apk`；SHA256 `c5527bb2ccf45f381c37139f5e1fbebf60ae73343ccf90c5ec6ae4eb8e2db61f`。零改表可直接覆盖 v0.2.188。
- 目录分槽仍按使用者取舍不做（导入流水非频繁操作，不值得额外开销）。

## 第 209 批留痕（v0.2.190，零改表，无分类文案统一）

真机反馈：明细列表里一笔无分类的支出被显示成「转账」，要求同步排查其他流水列表。

- 根因：`RecordRowCard.kt`（明细 Tab 唯一出口，第 106 批抽公共组件但第 168 批把明细 Tab 登记为「二期迁移、本批零改动」，两套行组件并存）写 `categoryName ?: "转账"`；主标题回退链 `描述 → 交易对方 → category` 落到「转账」，副行因 `primary == category` 被吞，整行文字像转账但箭头/金额色仍是支出红。
- 第 167 批早已在 `RecordListRowCard.kt` 定「无分类 MUST 显示未分类，MUST NOT 混成转账」，契约 `check_record_list_pages.py` 反面锁只扫 `card`（公共行），`detail_card` 在该脚本里只锁 `accountPairLabel` → 漏网。
- 同步排查结论：账户详情最近流水 / 账户全量 / 账单周期明细 / 统计分类下钻（4 处 `RecordListRowCard`）本来就正确；`ReviewDialog` 导入复核列表、`TrashViewModel` 回收站行、`RecordDetailHost` 删除确认弹窗三处同款 `?: "转账"` 误写；类型标签 / 类型筛选 / 类型选择里的「转账」是 `RecordType` 非分类，不动。
- 修法：四处回退统一 `?: "未分类"`；`check_record_list_pages.py` 新增 `code_no_doc()` 剥注释后扫两套行组件 + 三处弹窗/回收站的反面锁，两套行组件正面锁同用「未分类」；`check_uncategorized_drill.py` 口径不动避免重复维护。DAO 投影、分页 SQL、余额与统计口径、DB 版本全不动。
- 实现提交 `7dd5d6f`，编译首过；全契约 `FAILS=0`；发版 run `52885812801` 全绿含坚果云上传，指标制品 `offline-ledger-metrics-v0.2.190-p-m-nsfalse`。
- 坚果云：`/my-apps/offline-ledger-releases/offline-ledger-v0.2.190-release-7dd5d6fe.apk`；SHA256 `7c58ca80a482156bdb48ed4db83bde5f0615cc026567900bd3c738e43508fa22`。零改表可直接覆盖 v0.2.189。
