# 实施清单：投资类交易与形态账户（第 186 批 / v0.2.165）

> 阶段 0 对齐结论与验收标准见 `proposal.md`；技术取舍见 `design.md`。
> 逐项完成后勾选；被打断可从断点继续。**改完代码必须同步 spec**（delta 合并回 `openspec/specs/`）。

## 1. 数据层（DB 17 → 18）

- [x] 1.1 `RecordType` 末尾加 `INVESTMENT`（枚举按名落库，零改列定义）
- [x] 1.2 `RecordEntity` / `TrashEntryEntity` 加 `principalCents: Long? = null`，删→trash 快照随行
- [x] 1.3 `AccountEntity` 加 `settlementTail4: String? = null`（多值逗号分隔），仅 `AccountType.INVESTMENT` 用
- [x] 1.4 `AppDatabase.version = 18`，`Migrations.ALL` 仍 `emptyArray()`；版本注释补第 186 批留痕
- [x] 1.5 `DatabaseModule` / `Converters` 零改动核对（不注册 Migration、不新增类型转换器）

## 2. 余额算法（两处 MUST 同步）

- [x] 2.1 `RecordDao.aggregateAccountDeltas` 加 INVESTMENT 分支：from 侧扣 `COALESCE(principalCents, amountCents)`，to 侧仍 `+amountCents`
- [x] 2.2 `LedgerEngine.deltasFrom` 纯 JVM 等价实现同步
- [x] 2.3 单测 `LedgerEngineTest` 锁两处等价（含旧数据 null 兼容、gain 正负）
- [x] 2.4 核对 `SettlementNet` / `CostNet` / `ChartData` / 既有 12 条聚合 SQL 零改动

## 3. 统计口径与整屏切换

- [x] 3.1 新增独立只读聚合出口 `SUM(amountCents - COALESCE(principalCents, amountCents))`，按账户 / 年月 / 币种分组
- [x] 3.2 统计页「含投资损益」开关：默认不含、不跨启动记忆、标题标注「含投资损益」
- [ ] 3.3 整屏同源：顶部大数字 / 趋势双线 / 日均 / 排行分母 / 分类占比 / 明细概览 / 导出全按同一参数派生
- [x] 3.4 净资产与账户余额两态逐分相同（真相源 `SUM(balance)` 不受切换影响）
- [ ] 3.5 分类占比以显式「投资损益」图例项呈现（nullable 贯通），不硬塞二级、不新增三级
- [ ] 3.6 独立「投资损益」卡与账户详情「累计收益」接同一聚合出口

## 4. 中行导入链路

- [x] 4.1 纯 JVM 双证据识别器：`settlementTail4` 命中 + 证券关键词常量表；单命中 / 多绑定 / 已归档 → 人工确认，不自动挑、不整批拒
- [x] 4.2 `BocStatementCodec.deltaCents` 与 `BocImportPlan.deltaCents` 改为「按目标账户净变动求和」；`B₀ = B − Δ_R` / `D₀` / 三道自检守恒不变
- [x] 4.3 `BocImportPlan` 增 `investmentRowIndexes` 与每行本金建议（购买行 = amount；到期 / 清仓行 = 投资账户当前 `balanceCents`）
- [ ] 4.4 预览给「银行金额 / 本金 / 派生损益」三列 + 「按结算尾 4 命中 N 笔 → 账户 X」汇总，逐行可改 / 可取消
- [x] 4.5 `importBocStatement` 硬校验放宽到 INVESTMENT，按行设 `from/toAccountId` 与 `principalCents`；`timestamp` / `sourceId` / `importSource` / `description` / `counterparty` 全沿用
- [x] 4.6 核对单事务、末尾重算、幂等键、`records ∪ trash` 去重、§10 配对四条件零改动；`counterparty` 原文不 normalize 改写、别名表零记录

## 5. UI

- [x] 5.1 `RecordEditorViewModel` / `RecordEditorDialog`：记一笔加「投资」，`setType` / `save` 的 `when` 分支补齐，加「本金」数字键盘输入
- [x] 5.2 `from/to` 账户按「投资账户 ↔ 资金账户」校验同币种；INVESTMENT 不带 `categoryId`
- [x] 5.3 `RecordDetailPage` / `RecordListRowCard` / `RecordRowCard`：`signedAmount` / `amountColor` / 箭头 / 类型文案 / 「本金·已实现损益」补齐
- [x] 5.4 账户编辑页 `settlementTail4` 维护入口（仅 INVESTMENT 账户可见），`cardLast4` 仍只作证券号码显示
- [x] 5.5 4 Tab 骨架、主导航、虚拟账本切换器零改动核对

## 6. 备份 / CSV / 版本

- [x] 6.1 `BackupSchema.CURRENT` 升版，`BackupPayload` 两处 DTO 加字段，`LedgerMappers` 双向同步；旧备份缺键按 null 兼容
- [x] 6.2 `FullCsvCodec` accounts / records / trash 表头加列，旧 CSV 缺列按空串兼容
- [x] 6.3 `version_contract.py` 与 `build.gradle.kts` 升 `0.2.165`；`check_archive_state.py` 登记当期活跃白名单

## 7. 静态契约与单测

- [ ] 7.1 `check_boc_import.py` 的 `version = 17,` 翻转 18；`check_boc_duplicate_direction.py` 的 `type IN ('EXPENSE', 'INCOME')` 断言补 INVESTMENT 且保持同方向
- [x] 7.2 新增 `check_investment.py` 挂 `build.yml` / `release.yml`（正面 / 反面断言见 `design.md §7`）
- [x] 7.3 `check_transaction_annotations.py` 的 `WRITE_METHODS` 登记新写方法
- [ ] 7.4 `BocStatementCodecTest` 锁新 Δ_R；`InvestmentGainTest` 锁三类验算、整屏切换两态、旧数据 null 兼容
- [x] 7.5 **四件套与 `check_archive_state.py` 白名单同批推送**，避免中间态假红

## 8. 推送与出包

- [x] 8.1 步骤 3：回显目标仓库 `wzzhuz/offline-ledger` 与本地源目录 → 使用者确认 → 推送四件套 + 白名单 → 用 API 列远端根目录校验
- [x] 8.2 步骤 4：按本清单实现；每推一次等编译结果，不攒着一起推
- [ ] 8.3 步骤 5：实现后把 5 份 delta 合并回 `openspec/specs/`，校验规格反映新行为；归档由使用者明确指令触发
- [x] 8.4 Actions 出 v0.2.165；Release body MUST 写明「DB 18、覆盖安装会开库失败，装前先导出加密备份 → 卸载 → 安装 → 导入重建」

## 9. 真机验收（留 `[ ]`，组级确认由使用者给）

- [ ] 9.1 记一笔「投资」表单本金输入手感与同币种校验提示
- [ ] 9.2 统计页切换后整屏观感、标注可读性、默认回「不含」
- [ ] 9.3 中行导入预览三列汇总不挤、投资行标记 / 取消 / 改本金可用
- [ ] 9.4 结算尾 4 维护入口可达；投资账户余额与资产页持仓一致
- [ ] 9.5 卸载重装 + 加密备份恢复；覆盖安装失败提示如实
- [ ] 9.6 导出 CSV 含 / 不含两态与账面一致

> CI 全绿 MUST NOT 替代真机观感与性能；9.1~9.6 由
> `docs/真机验收待确认清单.md` 第 186 批继承，未回填不得勾选。


## 本批发版留痕（第 186 批 / v0.2.165）

- 实现提交：`178825c` → `6adf968` → `75be1b7`；`编译与校验` 全绿（单测 / Debug / Release lintVital / 签名核对 / 制品上传）。
- 发版 run：`workflow_dispatch` → `50800808411`（编译 Release 包），全部步骤 success；`create_release` 与 `upload_nutstore` 均开启。
- GitHub Release：`v0.2.165`，资产 `offline-ledger-v0.2.165-release-75be1b73.apk`（3.8M，SHA256 `88b6ba72580c264bf920d7184633e6eadfc9c06be6967d68651fdf0e5b7889b2`）；body 已写明 DB 17→18 覆盖安装失败与卸载重装步骤。
- 坚果云：`/my-apps/offline-ledger-releases/offline-ledger-v0.2.165-release-75be1b73.apk`；指标制品名 `nsfalse` 证明真实上传（非未配置 Secret 的跳过），上传后 HEAD 校验通过。

未勾选项说明（与上面 `[ ]` 对应）：3.3 的分类占比派生 / 3.5「投资损益」图例项、3.6 账户详情「累计收益」、4.4 逐行改本金（现为整体取消）、5.2 投资双方同币种校验、5.3 详情页「本金·已实现损益」、7.1 疑似匹配 SQL 断言补 INVESTMENT、7.4 BocStatementCodecTest 锁新 Δ_R、8.3 delta 合并回主 spec（归档由使用者明确指令触发）、9.1~9.6 真机验收。


## 第 187 批留痕（v0.2.166，零改表）

- 实现提交：`8083e3b` → `d74cdd5`；`编译与校验` 全绿（单测 / Debug / Release lintVital / 签名核对 / 制品上传）。中途因 `AppFactsTest` 案例数断言与两处历史契约未同步而假红一次，已同步为 10 条案例。
- 发版 run：`50822737931`（workflow_dispatch），全步骤 success，含「上传到坚果云」；指标制品 `nsfalse` 证明真实上传。
- 坚果云：`/my-apps/offline-ledger-releases/offline-ledger-v0.2.166-release-d74cdd55.apk`；SHA256 `e9f473a021cc090c7899e84bfe4ace7d64a392a18bc95a614df80a6aeaf04eff`。
- 本批三点：① 投资表单首屏写明「大数字＝银行实际扣款 / 到账」，本金框改「投入 / 收回本金」并实时显示派生损益；② 编辑态回填 `principalExpr`，类型切到「投资」自动带出本金（＝原转账金额）、不带分类、双方同币种校验，历史转账与中行导入的投资行均可改；③ 关于页案例由 6 条补到 10 条（定期一本通 / 股票清仓 / 历史转账改成投资 / 借款与还款）。
- 5.3 仍留 `[ ]`：列表主标题、类型文案、箭头与配色已补齐，详情页「本金·已实现损益」尚未展示（`RecordRow` 投影未带该列）。


## 第 188 批留痕（v0.2.167，DB 19 改表）

- 实现提交：`1b6633e` → `025ae06` → `ede90db` → `5abbe7f`；`编译与校验` 全绿（单测 / Debug / Release lintVital / 签名核对 / 制品上传）。中途因候选行 import、构造逗号、协程 import、案例锚点四处编译/单测假红，已逐一同步。
- 发版 run：`50843547232`（workflow_dispatch），全步骤 success，含「上传到坚果云」；指标制品 `nsfalse` 证明真实上传。
- 坚果云：`/my-apps/offline-ledger-releases/offline-ledger-v0.2.167-release-5abbe7f6.apk`；SHA256 `7c8994c09f7b8ad1e612da691846883845132cc47d40033ee414f6afea63a947`。
- 本批按讨论推荐落地：① 投资态记一笔改成「两张账户卡 + 金额硬标注 + 本金系统推导只读 + 到期/清仓结算开关 + 关联买入选择器」，去掉手填本金框；② `linkedInvestmentId` 显式互链（DB 18→19，含 trash / 备份 / 全量 CSV / 20 字段 EditablePatch），结算本金「关联买入优先、否则投资账户结算前余额」，LIFO / FIFO 交错顺序成立；③ 导入预览给唯一候选建议但默认不接受，人工确认才写库；④ 详情页显示本金 / 已实现损益 / 「这笔收益」与双向互链；⑤ 0 金额归零结算行开放；⑥ 资产页把投资账户余额说明为「当前投入本金」，关于页四条案例改新口径。
- 股票具体标的、二级账户、券商税费四列、批次表整层挂起（使用者后续考虑）；本批只做股票账户整体转入 / 转出 / 结算。
- 未勾选项：3.3 分类占比派生 / 3.5「投资损益」图例 / 3.6 账户详情累计收益、4.4 逐行改本金（现为整体取消 + 关联候选人工确认）、7.1 `check_boc_duplicate_direction.py` 断言补 INVESTMENT、7.4 BocStatementCodecTest 锁新 Δ_R、8.3 delta 合并回主 spec、9.1~9.6 真机验收。


## 第 189 批留痕（v0.2.168，DB 20 改表）

- 实现提交 `bfe7823`；`编译与校验` 全绿（单测 / Debug / Release lintVital / 签名核对 / 制品上传）。中途未出现编译假红。
- 发版 run `50967654654` 全步骤 success，含「上传到坚果云」；指标制品 `nsfalse` 证明真实上传。
- 坚果云：`/my-apps/offline-ledger-releases/offline-ledger-v0.2.168-release-bfe78235.apk`；SHA256 `400d658b13ff45229e1a541fde28a97f2286a1a075331d257cc235602fcb6750`。
- 使用者实测：证券行能命中、定期行未命中。诊断：中行定期交易名称为「清户转入」「转账收入」、对方账户名为本人真实姓名，原全局关键词表六词一个不沾；样例对方卡号 `525776371228` → 尾 4 `1228`，尾 4 证据成立但双证据不成立，落「人工确认」不自动标记。
- 落地：① 账户级 `investmentMatchWords`（DB 19→20，含备份 / 全量 CSV / 编辑表单 / 默认词预填）；识别条件改为「尾 4 唯一绑定 + 该账户任一识别词 OR 整串包含匹配（交易名称 / 对方账户名 / 对方卡号 / 对方开户行 / 附言）」，尾 4 唯一绑定仍是硬条件；默认词表 `证券,银证,基金,理财,清户转入,清户转出,转账收入,转账支出`，移除实际不出现的「定期」「存款管理」。② 编辑页尾 4 文案通用化为「对方虚拟卡号尾 4」，保存时只保留恰好 4 位数字分段，附长度说明。③ 导入改两级整页：入口页（目标账户下拉 / 识别配置概览 / 本次仅按尾 4 开关）→ 逐行预览页（命中原因、改类型、取消标记、指定关联买入、分类默认根、互链建议开关、确认导入）；逐行改动整体重算 Δ_R / B₀ / 三道自检。④ 跨批次关联 `investmentLinkRecordIds` 写库回写。⑤ 静态契约与版本同步。
- 真机待验：定期两行（100,130.83 清户转入 / 400,523.33 转账收入）应自动命中；入口页目标账户下拉、逐行改类型后 B₀ 重算、跨批次关联买入、DB 20 装卸流程。


## 第 190 批留痕（v0.2.169，零改表展示层）

- 实现提交 `8e8990e`；`编译与校验` 全绿（单测 / Debug / Release lintVital / 签名核对 / 制品上传）。
- 发版 run `50978170659` 全步骤 success，含「上传到坚果云」；指标制品 `nsfalse` 证明真实上传。
- 坚果云：`/my-apps/offline-ledger-releases/offline-ledger-v0.2.169-release-8e8990e2.apk`；SHA256 `7cd460356d0af8f883702acaa4f634df8f33165194c437744b722268b04f3622`。
- 使用者实查：投资态文案全为「投资」、列表沿用转账 ⇄ 图标、首屏结算开关拥挤。正规叫法核查：银行定期「存入 / 支取（清户）」、基金「申购 / 赎回」、证券「银证转入 / 转出（证转银）」，无一词通用，故取通用会计口径「投入 / 收回」；类型名「投资」不动。
- 落地：① `InvestmentDisplay` 唯一出口；`investmentDirection` 只读派生列（SQL JOIN 账户类型算出，1 投入 / -1 收回，MUST NOT 用 principal==amount 猜），5 处 RecordRow 投影 + 公共行映射同步，不落库 / 不进备份 CSV。② 两套列表卡主标题「投资·投入 / 投资·收回 / 投资·结算收回」、箭头 ⇒ / ⇐、独立投资色、副行收益 / 亏损；详情页加「方向」行。③ 结算开关 + 关联买入 + 0 元说明整块搬进 chip 栏「结算」底部 sheet（`EntrySheet.INVEST_SETTLE`），首屏只留只读「本金 · 已实现损益」；切类型自动收起。
- 真机待验：二手势下 chip 栏两行排版、投资圆标配色与白箭头对比、结算 sheet 开关即时回填、列表方向在账户详情 / 统计下钻 / 明细 Tab 三处一致。


## 第 191 批留痕（v0.2.170，零改表）

- 实现提交 `9a91935` → `03fcd0e`；`编译与校验` 全绿（单测 / Debug / Release lintVital / 签名核对 / 制品上传）。
- 发版 run `50989908082` 全步骤 success，含「上传到坚果云」；指标制品 `nsfalse` 证明真实上传。
- 坚果云：`/my-apps/offline-ledger-releases/offline-ledger-v0.2.170-release-03fcd0e6.apk`；SHA256 `55e33703b44aaf485387af4cbe7df7bfae210f7c68fdc5acf410510135246f27`。
- 使用者实测：导入中行流水入口页目标账户只显示账户名、无卡号，同名多卡分不清；且自建 `DropdownMenu`，未复用项目统一账户选择器。
- 落地：① 目标账户点击打开 `AccountSelectDialog`（全 App 统一，网格 tile 自带布局切换 / 「当前：」/ 尾号 / 卡种 / 币种），删掉自建下拉。② 显示名统一走 `accountBaseLabel`（纯名 + (尾号)），副行 `accountSecondaryLabel`；入口页投资账户识别配置、逐行预览「标记为投资 →」、命中账户名三处一并统一。③ 逐行预览页顶部新增「目标账户：xxx (尾号)」，确认导入前可再核对。④ `check_investment.py` 加契约锁：MUST 含统一选择器锚点、MUST NOT 出现账户 `DropdownMenu`、预览页 MUST 带目标账户展示。
- 真机待验：入口页点账户名弹网格选择器、同名两卡各自带尾号可区分、选完回填、预览页顶部账户与选中的一致。


## 第 192 批留痕（v0.2.171，零改表 bug 修复）

- 实现提交 `e39bdaf`；`编译与校验` 全绿（单测 / Debug / Release lintVital / 签名核对 / 制品上传）。
- 发版 run `50995998573` 全步骤 success，含「上传到坚果云」；指标制品 `nsfalse` 证明真实上传。
- 坚果云：`/my-apps/offline-ledger-releases/offline-ledger-v0.2.171-release-e39bdafd.apk`；SHA256 `6bb347de17a8a0df59b1a1caf586f2c8c9c29fd6c564e34bf5bf594e3d4fb40e`。
- 使用者实查：导入中行流水「选择中行流水文件 → 逐行预览」选完文件无反应，再点又重新选一次文件。
- 根因：`buildBocPlan` 解析成功只写 `boc = plan`，未关 `bocEntry`；而 `SettingsPages` 的 `if (state.bocEntry) { EntryScreen; return }` 判断在前，预览页永远被挡。同源问题：解析失败 / 起点自检拒绝写回 `error`，入口页却不显示，表现为「什么都没发生」。
- 落地：① 造 plan 的同一次 `_state.update` 加 `bocEntry = false`；② `cancelBocImport` 改为 `bocEntry = true` 让「← 返回」回到入口页（可改账户 / 重选文件），并清掉旧错误；③ 入口页显示 `error`（红字卡片）、`busy` 解析中提示、按钮忙态禁用；④ 预览页接收 `SettingsState` 并显示确认写库失败的 `error`；⑤ `check_investment.py` 加契约锁：造 plan 必须同批关 `bocEntry`、返回必须开 `bocEntry`、入口页必须有错误 / 忙态反馈。
- 真机待验：选完文件直接进逐行预览、故意选坏文件能看到错误原因、起点自检不通过有提示、预览页返回回入口页且目标账户保持、确认写库失败（如人为构造）错误可见。


## 第 193 批留痕（v0.2.172，零改表）

- 实现提交 `3d702bc`；`编译与校验` 全绿（单测 / Debug / Release lintVital / 签名核对 / 制品上传）。
- 发版 run `51005509714` 全步骤 success，含「上传到坚果云」；指标制品 `nsfalse` 证明真实上传。
- 坚果云：`/my-apps/offline-ledger-releases/offline-ledger-v0.2.172-release-3d702bc4.apk`；SHA256 `cc0dfc0266c2344683802b3cbd763167cdee08de9fdbcc4c64a479e30bd5fe52`。
- 使用者实查两问题：① 定期理财账户在导入预览提示「尾4未填」，但账户列表能看到尾号；② 投资行识别提示「自动命中 1 笔、待人工确认 14 笔」却没列出来，多笔命中识别词（个人名字、另一张储蓄卡）挤在很小滑动框里一条看不全，「改类型/标记」按钮进去不知道该行有没有被自动标记。
- 诊断 ①：不是识别 bug，是两个不同字段 —— `cardLast4`（卡号后四位，账户列表显示）与 `settlementTail4`（对方虚拟卡号尾 4，识别唯一使用）；`configSummary` 只说「尾4 未填」造成误解。诊断 ②：预览页叠了一个无 weight 的 `verticalScroll` 汇总区 + `LazyColumn(weight(1f))` 逐行区，前者吃掉几乎全屏，后者被挤成小滑动框；`manualReasons` 只在汇总里给一句「见下方」，且逐行覆盖后不更新。
- 落地：① `configSummary` 分别写「卡号后四位 / 对方虚拟卡号尾4（识别用）/ 识别词」，入口页配置块同步显示两字段 + 未填标红 + 明确「两者是不同字段」；`reason` 文案也点名是哪个尾 4，并注明「可能只是同名他卡」。② 汇总与逐行合并成**单个 LazyColumn**（`item(key="boc-summary")` + `items`），删掉双滚动区。③ 新增 `ManualConfirmList`：逐笔列出 `#行号 · 日期 · 金额 · 交易名称 · 原因`，默认展开可收起。④ 逐行卡片状态分五档（已设跳过 / ✓ 已自动识别为投资 / ✓ 已人工标记为投资 / ⚠ 待人工确认 / 普通收支行），「改类型 / 标记（当前：xxx）」按钮与下拉菜单顶部「当前状态：…」都显示当前态，原因单独一行。⑤ `manualReasons` 随逐行覆盖移除已处理行。⑥ 契约锁精确化：反面锁「不得用 cardLast4 认券商结算卡」剥掉 configSummary 展示函数体再判；双滚动区锁只作用于预览页区段。
- 真机待验：两个尾号字段在入口页与预览页显示一致、14 笔待确认能完整逐条读到、逐行卡片完整宽度不需横向滑、状态标签与按钮当前态一致、人工标记后该行从待确认清单消失。


## 第 194 批留痕（v0.2.173，零改表，纯文案口径统一）

- 使用者提问：一本通账户只有一个自己的虚拟卡号、没有券商结算卡，这种能否识别。结论：**能**，识别只取中行流水「对方卡号/账号」最长数字串末 4 位，不关心卡归谁；误导来自第 186 批按证券场景写的残留措辞。
- 实现提交 `ef0baa8` → `175e65a`（关于页案例短行数与 `AppFactsTest` 断言同步后转绿）；`编译与校验` run `51015968831` success。
- 发版 run `51020999742` 全步骤 success，含「上传到坚果云」；指标制品 `nsfalse` 证明真实上传。
- 坚果云：`/my-apps/offline-ledger-releases/offline-ledger-v0.2.173-release-175e65af.apk`；SHA256 `7d3fb3d4f4bcc18ed60cda75bac185499d1ccc04cc9c8d6ed48374e749cc4048`。
- 落地：① 编辑账户页说清两栏用途（「卡号后四位」仅显示用 / 「中行流水对方卡号尾 4」识别唯一依据），明确证券填券商结算卡尾 4、一本通填自己虚拟卡号尾 4、两栏同值属正常；② 新建投资账户后提示到编辑账户补填识别栏；③ 导入入口页、识别配置概览、未命中原因、关于页案例、`AccountEntity` / `BackupPayload` / `LedgerRepository` 注释、静态契约文案统一为「中行流水对方卡号尾 4」口径；④ `release.yml` v0.2.173 body 与 `version_contract.py` / `build.gradle.kts` 同步。**识别逻辑、字段、装包口径一行未动**。
- 真机待验（沿用第 193 批）：一本通 `settlementTail4` 填 1228 + 识别词只配交易名称 / 对方开户行（不配本人姓名，避免同名他卡涌进待确认），确认「清户转入 / 转账收入」两笔自动命中；编辑账户页两栏文案可读性。


## 第 195 批留痕（v0.2.174，零改表，成本池模型）

- 使用者实查：中行灵活定期「取回笔数 > 买入笔数」（支持预约提前部分取回），且银行流水按年份倒序、脚本转时间正序后买入与取回可跨年；导入算下来负收益、本金被打穿，且预览没有编辑入口。手工核算投入与取回后收益为正。
- 根因：`BocInvestmentHints.scan` 把每笔取回行 `principals[i] = a.balanceCents`（投资账户当前余额），多笔取回重复扣同一余额 → 负 gain + 余额规则 `from -= principal` 打穿账户；`suggestLinks` 只在本批找买入行、`investmentBuyCandidates` 只查已入库买入行，倒序跨年时候选为空，逐行「关联买入」下拉自然无可选；`countLinkedInvestment` 还写死「一笔买入最多一条到期关联」，与取回>买入天然冲突。
- 方案（使用者确认）：废弃逐笔配对用于本金推算，改**账户级未收回本金池**；导入当下取回行一律 `principal = amount` 作安全默认；导入末尾按全库成本池时间正序重算收敛；自动判定「到账 ≥ 池余额 → 结算」+ 预览/编辑态可覆盖；累计收益率上限（默认 20%）+ Σgain>0 + 期末池=0 作只读诊断；接受成本法「利息集中到结算行」的归属简化。
- 落地：① 新增纯 JVM `core/InvestmentPool.kt`（`recompute` / `endingPoolOf`）+ `InvestmentPoolTest` 8 场景；年份倒序中间态池<=0 时 MUST NOT 判结算、不扣池，避免巨额假收益与负池。② `RecordDao` 加 `investmentRowsForPool` / `updatePrincipalCents`；`investmentGainByAccount` 改按「哪一侧是 INVESTMENT 账户」JOIN 归户，修到期收益错归活期卡。③ `LedgerRepository` 加 `recomputeInvestmentPrincipalsInternal`（事务内共用）与公开 `rebuildInvestmentPrincipals`；导入末尾自动重算 + 新参数 `investmentFinalSettlementIndexes`；编辑态已确认结算行（`principal != amount`）作为强制结算保留。④ 识别侧本金安全默认，互链仅详情页展示、文案明确不影响本金与收益。⑤ 预览新增「投资成本池」只读推演卡（累计投入 / 到账 / 预计净收益 / 期末池 / 暂定值提示 / 警告）与逐行「部分取回 / 最终结算」覆盖；`BocRowOverride` 加 `finalSettlement`。⑥ 设置页新增「重算投资本金」幂等手动入口。⑦ 契约锁：`check_investment.py` 加成本池正反面锚点、`check_transaction_annotations.py` 登记新写方法、`check_boc_duplicate_direction.py` 单事务窗口同步放大（断言不变）。
- 实现提交 `fbeeb15` → `f0b8c99`（首轮单测抓到 `endingPoolOf` 与池<=0 保护不同构、期末算出负池，已修）；`编译与校验` 全绿（单测 / Debug / Release lintVital / 签名核对 / 制品上传）。
- 发版 run `51048275360` 全步骤 success，含「上传到坚果云」；指标制品 `nsfalse` 证明真实上传。
- 坚果云：`/my-apps/offline-ledger-releases/offline-ledger-v0.2.174-release-f0b8c99f.apk`；SHA256 `7cafccf5cfa074819626ab39a583beb691fc3e1473a0605f6abe4d9f224d9351`。
- 数值验证（与 InvestmentPool.recompute 等价独立复现）：① 买入 100000、分三次取回 30000/30000/41000 → 净收益 +1000.00、期末池 0、结算行本金 40000；② 使用者样例两笔买入 100000+400000 与两笔取回 100130.83+400523.33 → 净收益 **+654.16**、期末池 0；③ 只导最新年份取回行（倒序中间态）→ 净收益 0、期末池 0、提示「对应买入行尚未导入」，无假收益；④ 数据导全后自动收敛为 +654.16、期末池 0。
- 真机待验：装新版后到 设置 → 重算投资本金 先修已写坏批次，再看统计页「含投资损益」是否为正、投资账户余额归零；继续按年份倒序导入更旧年份文件，观察成本池推演卡从「暂定值」收敛；逐行「最终结算」覆盖与恢复自动判定；手动重算可重复执行且结果稳定。


## 第 195 批留痕（v0.2.174，零改表，成本池模型）

- 使用者实查：中行灵活定期「取回笔数 > 买入笔数」（支持预约提前部分取回），且银行流水按年份倒序、脚本转时间正序后买入与取回可跨年；导入算下来负收益、本金被打穿，且预览没有编辑入口。手工核算投入与取回后收益为正。
- 根因：`BocInvestmentHints.scan` 把每笔取回行 `principals[i] = a.balanceCents`（投资账户当前余额），多笔取回重复扣同一余额 → 负 gain + 余额规则 `from -= principal` 打穿账户；`suggestLinks` 只在本批找买入行、`investmentBuyCandidates` 只查已入库买入行，倒序跨年时候选为空，逐行「关联买入」下拉自然无可选；`countLinkedInvestment` 还写死「一笔买入最多一条到期关联」，与取回>买入天然冲突。
- 方案（使用者确认）：废弃逐笔配对用于本金推算，改**账户级未收回本金池**；导入当下取回行一律 `principal = amount` 作安全默认；导入末尾按全库成本池时间正序重算收敛；自动判定「到账 ≥ 池余额 → 结算」+ 预览/编辑态可覆盖；累计收益率上限（默认 20%）+ Σgain>0 + 期末池=0 作只读诊断；接受成本法「利息集中到结算行」的归属简化。
- 落地：① 新增纯 JVM `core/InvestmentPool.kt` + `InvestmentPoolTest` 8 场景；年份倒序中间态池<=0 时 MUST NOT 判结算、不扣池。② `RecordDao` 加 `investmentRowsForPool` / `updatePrincipalCents`；`investmentGainByAccount` 改按「哪一侧是 INVESTMENT 账户」JOIN 归户。③ `LedgerRepository` 加 `recomputeInvestmentPrincipalsInternal` 与公开 `rebuildInvestmentPrincipals`；导入末尾自动重算 + `investmentFinalSettlementIndexes`。④ 识别侧本金安全默认，互链仅详情页展示。⑤ 预览新增「投资成本池」只读推演卡与逐行「部分取回 / 最终结算」覆盖；`BocRowOverride` 加 `finalSettlement`。⑥ 设置页新增「重算投资本金」幂等手动入口。⑦ 契约锁与 WRITE_METHODS 登记。
- 实现提交 `fbeeb15` → `f0b8c99`（首轮单测抓到 `endingPoolOf` 与池<=0 保护不同构，已修）；`编译与校验` 全绿。发版 run `51048275360` success 含坚果云上传。
- 坚果云：`offline-ledger-v0.2.174-release-f0b8c99f.apk`，SHA256 `7cafccf5cfa074819626ab39a583beb691fc3e1473a0605f6abe4d9f224d9351`。

## 第 196 批留痕（v0.2.175，零改表，修复旧本金复活）

- 使用者实查：装 v0.2.174 后银行定期仍算出负数。根因是重算器里 `explicit = !isBuy && principalCents != amountCents` 把**旧版写坏的本金**（`a.balanceCents`）误判成「人工确认过的结算行」强制保留，重算后负 gain 复活；即第 195 批已指出的缺陷，上批未硬修而推荐恢复重导，使用者未恢复重导即暴露。
- 方案：`principalCents` 改为**纯派生列**，重算 MUST NOT 读旧值做判定；删 `explicit` 通道，只保留导入预览传来的 `forcedSettlementIds`。自动判定新增**负收益硬保护**：非人工标记且 `amount < 池` 时按无损益处理并警告（疑似亏损清算 / 买入行未导全），MUST NOT 把本金错误显示成亏钱；仅人工在预览标「最终结算」才允许真实亏损入账。手动重算文案改为「全量覆盖旧本金」。
- 落地：`InvestmentPool.recompute` 加自动判定负 gain 保护与警告；`LedgerRepository.recomputeInvestmentPrincipalsInternal` 删 explicit、纯派生；`InvestmentPoolTest` 补 2 场景（共 10 场景）；`check_investment.py` 加反面锁；版本 v0.2.175 与 release body 同步。
- 实现提交 `d3e8aaf`；`编译与校验` 全绿（单测 / Debug / Release lintVital / 签名核对 / 制品上传）。发版 run `51059442540` 全步骤 success，含「上传到坚果云」；指标制品 `nsfalse` 证明真实上传。
- 坚果云：`/my-apps/offline-ledger-releases/offline-ledger-v0.2.175-release-d3e8aaf7.apk`；SHA256 `9efb61f829f49179538bfe5c537e01838566a7a0a1f1c3c29e5a2838ba1e9df3`。
- 数值验证（与 InvestmentPool.recompute 等价独立复现）：① 使用者实际数据（买入 100000+400000、取回 100130.83+400523.33）→ 净收益 **+654.16**、期末池 0、结算行本金 399869.17；② 取回>买入分批取回 → +1000、期末池 0；③ 倒序中间态只有取回行 → 收益 0、期末池 0、提示未导全，无假收益；④ 人工标最终结算的真实亏损 −8000 仍可入账。
- 真机待验：装 v0.2.175 后点一次 设置 → 重算投资本金（无需恢复备份重导），看统计页「含投资损益」是否为正、投资账户余额归零；重复点重算结果稳定。

## 第 197 批留痕（v0.2.176，零改表，支付宝多项优惠按分合计）

- 使用者实查：青谷一屏「碰一下立减 -0.10」+「到店支付红包 -0.20」，订单金额 14.00 / 实付 -13.70 自动落库失败。根因是 `TextIntakeInspector.parseAlipay` 只取第一条优惠词后的第一个金额，-0.10 去校验 `14.00 = 13.70 + 0.10` 失败，触发「优惠算术未通过」降级草稿。
- 方案（使用者确认「直接实施，出包推坚果云」）：修 bug，不建 change。状态锚点后全部优惠词行收进同一优惠块，金额行按索引去重、窗口仍 4 行且只认负号独立两位小数金额行，整数分求和后 `discountYuan` / `discountCents` / 算术护栏同口径；多项给只读警告，不进 `missing`。金额正则 / 主金额锚点 / 页面特征 / 算术恒等式 / `ExtraAmountRules` / 覆盖层 / 微信分支一律未放宽。
- 落地：`TextIntakeInspector` 改为 `findFirstDiscountMoneyIndex` 收集 + `centsToYuanText(partCents.sum())`；`TextIntakeInspectorTest` 补 3 场景（真机多项 / 缺金额行反面 / 单优惠文本不变）；`check_text_intake.py` 加正反面锚点；版本 v0.2.176 与 release body 同步；`project.md` / 真机验收清单 / 规则生成提示词登记第 197 批。
- 实现提交 `6a2b6d9300c255ea42eceff8afd006b626b4393a`；`编译与校验` run `51214293723` success（静态契约 / 纯 JVM 单测 / Debug / Release lintVital / 签名核对 / 制品上传）。
- 发版 run `51215514235` 全步骤 success，含「上传到坚果云」；指标制品 `offline-ledger-metrics-v0.2.176-p-m-nsfalse` 证明真实上传。
- 坚果云：`/my-apps/offline-ledger-releases/offline-ledger-v0.2.176-release-6a2b6d93.apk`；SHA256 `8f2af2eed239b95d2a8c563233d2727e578f40041eaa8f4384a25858cea17b7d`（Release notes 校验信息，沙盒下载 release-assets 被 403 拦截未独立复算，不编造）。
- 数值验证（与 parseAlipay 等价的独立 Python 复现 4 组）：① 真机多项 → 1370 分 / 原价 14.00 / 优惠 -0.30（30 分）/ ready=true；② 单优惠 → 1560 / 15.90 / -0.30（30 分）；③ 无优惠 → 1200 分 / 优惠留空；④ 删掉 -0.20 行 → ready=false、discountCents=null、提示「优惠算术未通过」。恒等式 `14.00 = 13.70 + 0.30（0.10 + 0.20）`。
- 真机待验：装 v0.2.176 后分享该青谷原文，应直接「已记账 13.70 元」、原价 14.00 / 优惠 0.30 三处一致；单优惠与无优惠老样本零回归；删一项优惠行仍降级草稿不猜值。CI 全绿不替代真机观感。


## 第 200 批留痕（v0.2.180，零改表，资产页入口收 ⋮ + 备注/描述多行与计数）

- 使用者反馈：右下「新增账户」FAB 挡住账户列表末行（低频操作应收 ⋮）；备注 / 描述单行装不下长文本、无换行、无字数口径与提示。拍板备注 5000、计数常显、描述也多行（200）。
- 方案（走完整 change 流程）：change `polish-multiline-fields-and-assets-menu` 四件套，步骤 3 推送提交 `0ceec0f`（`编译与校验` `52207222974` success），随同登记 `check_archive_state.py` 当期白名单。
- 落地：`AssetsScreen` 删 FAB、⋮ 四项首项「新增账户」+ `onAddAccount`；新增纯 JVM `core/record/FreeTextLimits.kt`（5000 / 200 / clamp / counter / atLimit，UTF-16 口径）；`RecordEditorViewModel` 两 setter 走 clamp；`NoteSheet` 与首屏描述框 `singleLine=false` + `minLines=1` + `maxLines`（6 / 3），共享 `FreeTextCounterRow` 的 `supportingText` 左提示右常显 `n/上限`，到限 `ExpenseRed`，不弹 toast、不猜值。
- 契约：主 spec 两条 Requirement 整块替换、`check_assets_header_ia.py` FAB 正反面翻转、`check_record_layout.py` 按段锚点、`version_contract` / `build.gradle.kts` 顺延 0.2.180、`release.yml` 安装提示分支；新增 `FreeTextLimitsTest`（6 用例）与 `CsvCodecTest` 换行往返用例；`CsvCodec` 实现零改动。
- 实现提交 `f32be432de2e595bc34f499baed3a84a44702025`；`编译与校验` run `52208241357` success（78 个静态契约 / 纯 JVM 单测 / Debug / Release lintVital / 签名核对）。
- 发版 run `52209223835` 全步骤 success，含「上传到坚果云」（指标制品 `offline-ledger-metrics-v0.2.180-p-m-nsfalse`）；tag `v0.2.180` 指向实现提交；Release 附件 `offline-ledger-v0.2.180-release-f32be432.apk` 3,987,524 B，SHA256 `2d8e2717622acf9ed9d6e1e1679a990c0a962981ea142b403a112f5a7589a2e8`。
- 坚果云：`/my-apps/offline-ledger-releases/offline-ledger-v0.2.180-release-f32be432.apk`；签名沿用仓库内 `debug.keystore`，零改表可直接覆盖安装 v0.2.179。
- 数值验证（与 FreeTextLimits 等价的独立 Python 复现 4 组）：① 备注 4999 / 5000 / 5001 字 → 保存 4999 / 5000 / 5000，计数 `4999/5000` / `5000/5000`（到限警示）；② 描述 199 / 200 / 201 → 199 / 200 / 200，计数 `200/200`；③ `String.length` UTF-16 口径：中 1、英 1、emoji 2；④ CSV `note` / `description` 含 `\n` 经引号状态机往返完全一致（换行不丢字、列数仍 16）。
- 真机待验：装 v0.2.180 后 ⋮ 四项可达、无 FAB 遮挡；两框换行与计数截断；长备注时「不计入收支」开关可点、描述 supportingText 不挤 chips；覆盖安装数据不丢。CI 全绿不替代真机观感。


## 第 200 批真机修正留痕（v0.2.181，去掉输入框下左侧说明小字）

- 使用者装机反馈：「描述和备注输入框下面额外加了一行小字说明，没必要，去掉，留着还占空间」；确认只删「简短总结，详情放备注」「可换行，详细信息写这里」两句，`n/上限` 计数保留。
- 落地：`FreeTextCounterRow` 删 `hint` 参数、计数行改 `Arrangement.End` 单文本；两处调用点删传参；`check_record_layout.py` 把两句由正面锚点翻成反面锁；delta / design / tasks / release 安装提示 / 活文档 §7.200 / project 同步口径。
- 属文案与形态微调，按流程不新建 change；主 spec 两条 MODIFIED 不涉此文案，无需改动；78 个静态契约全 PASS。
- 实现提交 `7ad84cc7c020ccb300017ca8ff21b7a968356052`；`编译与校验` `52222400862` success；发版 `52223186008` 全步骤 success 含「上传到坚果云」（metrics `nsfalse`）；tag `v0.2.181` 指向实现提交；附件 `offline-ledger-v0.2.181-release-7ad84cc7.apk`，SHA256 `e6fee9c7f4ba4126ca2d57cda54e1f6a413a24d87bf9692719157e40ad08e210`。
- 零改表，可直接覆盖安装 v0.2.180；多行、备注 5000 / 描述 200、截断与警示色口径全部不变。真机 4 项仍留白。
