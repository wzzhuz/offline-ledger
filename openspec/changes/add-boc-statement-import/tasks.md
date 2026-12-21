# Tasks：中行流水导入与期初余额自动前移

> 状态：**四件套待过目**。业务代码一行未动、未归档、未推远端、未出包。
> 前置：`add-account-initial-balance-date`（DB 17 / 起算日）必须先归档。
> 实施前门禁：锚点策略需使用者补一次确认（见 `proposal.md`「实施前需补一次确认」）。

## 1. 前置归档（对齐 5A，推远端前执行）

- [x] 1.1 把 `add-account-initial-balance-date` 的 4 份 delta 合并回 `openspec/specs/`
- [x] 1.2 文件夹移到 `openspec/changes/archive/2026-12-10-add-account-initial-balance-date/`
- [x] 1.3 校验 `specs/` 已反映 DB 17 / `initialBalanceDate` 全链路
- [x] 1.4 其 tasks 5.1~5.6 真机未验项继承到 `docs/真机验收待确认清单.md`，不标已验证
- [x] 1.5 **实施前补确认**：对账锚点用「覆盖」还是「差额调整」

## 2. 纯 JVM 解析器与单测

- [x] 2.1 新增 `backup/csv/BocStatementCodec.kt`：按列名定位 12 列、CSV/TSV、BOM、脱敏占位读空
- [x] 2.2 跳多页重复表头与末页 `END`；解析页眉「行数 / 借方发生数 / 贷方发生数 / 交易区间」
- [x] 2.3 币别映射 `人民币 → CNY`，非 CNY 整批提示（不做汇率折算）
- [x] 2.4 金额恒正、去千分位、元两位 → `Long` 分；方向按余额链 diff + 交易名称兜底
- [x] 2.5 三道自检：余额链 / 借贷发生数汇总 / `B₀` 与首行反推 `prev` 一致；失败带行号整批拒
- [x] 2.6 派生 `BOC|<cardLast4>|YYYYMMDDHHmmss|<amountCents>|<balanceCents>|<交易名称>` 幂等键
- [x] 2.7 映射既有 16 列 `CsvRow`；`account` / `cardLast4` 由预览所选账户给出
- [x] 2.8 纯 JVM 单测：样例 1 笔（9999.99 / 888.88 → B₀=10888.87）、篡改余额、千分位、多页重复表头、TSV、BOM、非 CNY、空文件

## 3. 单事务写路径

- [x] 3.1 `LedgerRepository` 新增中行导入方法，`db.withTransaction` 单事务
- [x] 3.2 事务内先改 `accounts.initialBalanceCents` / `initialBalanceDate`，再逐行 `recordDao.insert(withResolvedRoot(...))`
- [x] 3.3 末尾一次 `rebuildAllBalancesInternal()`；`LedgerEngine` 零改动
- [x] 3.4 沿用 `countByImportSource` 去重 + `countDuplicate` 四元组；重复导入 0 写入且期初不再改
- [x] 3.5 账户按 `(name, cardLast4)` 复合匹配，歧义报错整批回滚，MUST NOT `firstOrNull`
- [x] 3.6 重叠流水复用 `findImportCandidates`（金额 + 账户 + ±1 天）逐笔勾选
- [x] 3.7 任一行非法 / 校验失败 → 期初、起算日、流水整体回滚
- [ ] 3.8 纯 JVM 层「终值守恒」公式已由 BocStatementCodecTest 覆盖；Repository 事务回滚 / 重复导入 / 锚点不生成校准由静态契约 + 真机验收覆盖（不伪称单测）

## 4. 设置页与预览

- [x] 4.1 「数据与备份」新增「导入中行流水」行，SAF `OpenDocument` 收 `text/csv` / `text/plain` / `*/*`
- [x] 4.2 预览显示：当前期初 B / 笔数 N / Δ_R / 新期初 B₀ / 新起算日 D₀ / 校验摘要
- [x] 4.3 预览提供目标账户选择（同名多卡按尾号精确落位）、一级分类默认「其他」可改
- [x] 4.4 疑似匹配逐笔「跳过 / 仍导入」勾选；二次确认前账本零改动
- [x] 4.5 锚点账户显式提示「已对账余额将随起点前移变化」
- [x] 4.6 结果摘要：写入 / 跳过 / 新期初 / 新起算日 / 校验结论
- [x] 4.7 错误可读：页号 / 行号 / 哪道自检失败；MUST NOT 暴露 PDF 原文或密码

## 5. 规格与静态契约

- [x] 5.1 7 份 delta 按 ADDED / MODIFIED 写完整文本（本轮已建，待过目）
- [x] 5.2 新增 `scripts/check_boc_import.py`，正面 / 反面断言按 `design.md` §8
- [x] 5.3 挂 `build.yml` + `release.yml`；`check_*.py` 全量零失败
- [x] 5.4 `check_docs_consistency.py` / `check_transaction_annotations.py` / `check_stat_rules.py` 零回归
- [x] 5.5 DB 白名单仍放行 17，`Migrations.ALL` 仍空；`FullCsvCodec` 表头与 `BackupPayload` 零改动
- [x] 5.6 `docs/FireflyIII导入说明.md` 与 `docs/页面优化经验与避坑指南.md` 按需补一条本批经验

## 6. 发版

- [x] 6.1 `versionName` 按 `scripts/version_contract.py` 单一真相源递增
- [x] 6.2 push → CI 静态 / 单测 / Debug APK / Release lintVital 全绿
- [x] 6.3 release R8 / 签名核对 / 建 tag / 坚果云上传 success
- [x] 6.4 回填 CI run id / 产物体积 / SHA256 / 坚果云留痕
- [x] 6.5 交付前给出真实 commit sha + run id，按该 sha 逐文件比对 blob sha

## 7. 真机（留白，组级确认由使用者给）

- [ ] 7.1 本机离线转出的文本能被 SAF 选中并解析
- [ ] 7.2 多页重复表头 / `END` / `**` / `----` 处理正确
- [ ] 7.3 预览数值与银行 PDF 逐分一致，锚点提示可读
- [ ] 7.4 导入后资产页 / 明细 / 统计 / 对账零回归
- [ ] 7.5 加密备份与全量 CSV 包往返后新期初与起算日不丢
- [ ] 7.6 旧 CSV / FF3 / 自动记账 / 回收站零回归


## 8. 修正 1：真实多页倒序流水（2026-12-10，未实施）

- [x] 8.1 `BocStatementCodec` 判序 + 数据行稳定反转（页眉/表头/END 不参与），保留并列行原序
- [x] 8.2 `ROWS_RE / DEBIT_RE / CREDIT_RE` 改 `findAll` 逐页求和，缺标注项跳过并给 notices
- [x] 8.3 首行方向改用**逐页借贷汇总反推**（望远镜恒等式订正），`directionFromName` 降为兜底；补「结息 / 报销 / 利息 / 代发」词
- [x] 8.4 纯 JVM 单测：两页 16 行倒序、同秒并列、逐页汇总 15+1、首行为结息、B₀ 与 opening 自洽
- [x] 8.5 预览显示「本批区间 / 当前起算日 / 是否重叠」，重叠给出可读原因，MUST NOT 自动截断
- [x] 8.6 本机转换脚本支持 `--until` 裁剪并同步重算页眉汇总（工具，不进仓库）
- [x] 8.7 `scripts/check_boc_import.py` 增补倒序/多页/词表断言，`check_*.py` 全量零失败
- [x] 8.8 真机新增待验项写入 `docs/真机验收待确认清单.md`（留白，不勾）


## 9. 多文件操作口径（2026-12-10，文档已交付，无需代码）

- [x] 9.1 `中行流水转CSV操作说明.md` 补「多账户 × 多年度矩阵」：命名、从近到远、链式公式、批量转换 shell 循环、三个硬约束、真机先单份验证
- [x] 9.2 `design.md` §14 + `fix1-real-data-review.md` §6 记录「不合并 / 不多选 / 不重排 / 不靠去重键去重叠」四项否决


## 10. 自动配对成 TRANSFER（对齐 A，与 §8 同批实现、同批发版，未实施）

- [x] 10.1 纯 JVM `BocTransferMatcher`：全库 BOC `EXPENSE/INCOME` 扫描，按金额分 + 日期窗口分桶；
      四条件强命中、其余降级人工确认；可重跑、不按批次
- [x] 10.2 对方卡号尾 4 归一化（去脱敏占位 / 取末 4）与账户 `cardLast4` 匹配；脱敏值 MUST NOT 命中
- [x] 10.3 设置页新增「识别内部转账」入口 + 配对预览：自动 K / 待确认 L / 缺对手流水 N，逐对可勾选
- [x] 10.4 单事务：保留侧 `existing.copy(...)` 改 TRANSFER + 另一侧 `toTrash()` + 末尾一次重算；
      MUST NOT 触碰期初 / 起算日 / 对账锚点
- [x] 10.5 `RecordDao` BOC 去重改 `records UNION ALL trash` 计数（零改表），`bocDuplicateCount` 与
      `importBocStatement` 共用；彻底清除回收站后失效写进操作说明
- [x] 10.6 纯 JVM 单测：强命中自动配、单账户「缺对手流水 N 笔」零改写、冲突组不自动配、
      重扫 0 改动、配对后余额逐分不变、配对后重复导入 0 写入
- [x] 10.7 `scripts/check_boc_import.py` 增补配对静态断言；`check_*.py` 全量零失败
- [x] 10.8 `docs/中行流水转CSV操作说明.md` 补「两者怎么用 / 单账户 / 双账户」操作时序
- [x] 10.9 真机新增待验项写入 `docs/真机验收待确认清单.md`（留白，不勾）：
      单账户提示可读、双账户配对预览、配对后统计 / 对账 / 回收站零回归、重扫零改动

## 11. 对齐 A 后的发版与真机（留白）

- [x] 11.1 §8 与 §10 同批 push CI 全绿 → release R8 出包 → 回填留痕与逐文件 blob 校验
- [ ] 11.2 真机项由使用者组级确认后，change 才归档

## 12. 分类推断（2026-12-21，使用者拍板 1A/2A/3A/4B，并入本 change，未实施）

> **流程归属**：使用者指出「分类推断属于中行导入未完成事务，用同一个 change 更合适」，
> 采纳。本 change §11.2 真机组级确认仍留 `[ ]`、未归档；§10 自动配对已有「增强并入
> 同一 change」先例。`check_archive_state.py` 白名单无需新增项。

- [x] 12.1 新建纯 JVM `BocCategoryHints`：交易名称优先、附言兜底，同序多命中取表内首条；
      内置「结息/利息 → 理财收益 > 利息」「工资/薪资/代发薪资 → 工资」及 4B 补充组
      （报销 → 其他收入 > 报销回款、奖金/绩效 → 奖金、兼职/劳务 → 兼职）；
      明确排除「退款 / 退货 / 冲正 / 返款」
- [x] 12.2 `BocStatementCodec` 保留与 rows 同序的 `memo`，`RawLine.note` 合并口径不变；
      行 `categoryRoot` / `category` 改由推断结果给出（未命中留空，由预览层填默认根）
- [x] 12.3 `buildBocPlan` 按本机分类表比对建议、逐行写 `categoryRoot` / `category`；
      命中不存在 → 回退默认根并进 `checks` / `notices`；`setBocRoot` 只改未命中行
- [x] 12.4 预览增「分类命中汇总」（各组 N 笔 → 一级 > 二级、交易名称/附言命中计数、
      未命中行数），不做逐行下拉；`state.boc?.let` 现有锚点不变
- [x] 12.5 `importBocStatement` 按 `row.category` 在 `parentId == root.id` 下找二级分类，
      命中用 child.id、否则回退 `root.id`；MUST NOT 抛异常破坏单事务
- [x] 12.6 `BocStatementCodecTest` 补 6 组纯 JVM 用例；`check_boc_import.py` 增补静态断言
- [x] 12.7 升 `0.2.161`，活文档 / 真机清单 / project.md 留痕；真机新增项保持 `[ ]`
- [ ] 12.8 push CI 全绿按 commit sha 逐文件比对 → release 出包 → 发版留痕回填
- [ ] 12.9 与 §7 / §11.2 真机组级确认合并后，change 才归档
