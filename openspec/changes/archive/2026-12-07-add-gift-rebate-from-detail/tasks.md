# 任务：第 163 批

> 前置：第 162 批已归档 157 / 158 / 161 三批；活跃 change 3 个，本批不动。
> 本文件为四件套之一，实施项全部留 `[ ]`；真机验收与出包留白。

## 1. 数据模型与迁移

- [x] 1.1 `RecordEntity` / `TrashEntryEntity` 新增 `giftRecordId: Long? = null`
- [x] 1.2 `AppDatabase.version` 15→16；`Migrations.ALL` 保持空数组，
      不注册 Migration（沿用第 158 批实施期核查结论）
- [x] 1.3 `BackupPayload` DTO 带默认值 / `LedgerMappers` 双向映射 /
      `exportSnapshot` / `importBackup` / `SeedData` 默认值同步
- [x] 1.4 `FullCsvCodec` 表头与读写 / `FullCsvPlanner` 解析同步；
      UUID 类关联列原样透传约束不适用于本列（本列是 Long 外键）
- [x] 1.5 加密信封结构与全量 CSV 格式语义不变（只增一列）；
      旧 15 列备份可导入升级，缺失列按 null

## 2. 写路径

- [x] 2.1 `LedgerRepository.recordGiftRebate(...)`：`withTransaction` +
      末尾 `rebuildAllBalancesInternal()`，登记 `WRITE_METHODS`
- [x] 2.2 校验：金额 > 0、原流水存在且 `type == EXPENSE`、
      到账账户存在未归档且同币种；MUST NOT 设「累计 ≤ 原金额」上界
- [x] 2.3 插入恰好一条 `INCOME`，`giftRecordId = originalId`，
      `costCents` / `costRecordId` / 成本分类四列 / `discountCents` /
      `feeCents` 全为 null
- [x] 2.4 `timestamp` / `localDate` / `yearMonth` 由 `atEpochMilli` 派生；
      对方 / 描述 / 备注 / 标签默认继承原支出、表单可改
- [x] 2.5 纯 JVM 单测：正常 / 原支出非 EXPENSE / 跨币种 / 金额 ≤ 0 /
      事务回滚 / 恒等式（支出 1020、收入 20、结余 −1000）

## 3. 入口与表单

- [x] 3.1 支出详情页并列第 3 个 `TextButton`「返红包 / 赠送」
- [x] 3.2 独立全屏页（二级页壳）；账户 `AccountSelectDialog`、
      收入分类 `CategorySelectDialog`、标签 `TagPickerDialog`、
      时间 `DateTimeRow` + `LedgerDatePicker` + `TimePickerDialog`
- [x] 3.3 保留 `actionRow`、二级态挂 `BackHandler`、关闭回详情页、
      成功后 `detailRevision++`（沿用第 159 批修复口径）
- [x] 3.4 金额填毛额，MUST NOT 提供净额输入框；
      MUST NOT 出现 `DropdownMenu` 或另写时间/时区组件
- [x] 3.5 三个入口在点区与返回栈上互不干扰

## 4. 统一「关联记录」反向展示

- [x] 4.1 新增只读 DAO：按 `giftRecordId` 查原支出摘要、
      原支出页「返红包记录」列表（可多条，不带 `LIMIT 1`）
- [x] 4.2 四类关联统一区块「关联记录」：SETTLEMENT → `linkedRecordId`、
      中奖返款 → `costRecordId`、返红包 → `giftRecordId`、
      同组两条 → `paymentGroupId`（按 gid 且排除自身）
- [x] 4.3 整行 `clickable`、触控区 ≥40dp，点击换 `row` 不新开路由，
      系统返回回当前详情页
- [x] 4.4 与既有「退款记录」「中奖返款」「合成三段」并列独立，
      MUST NOT 混进三种既有 Summary
- [x] 4.5 纯只读：不改统计 / 余额 / 任何写路径

## 5. 关于页第 6 条案例

- [x] 5.1 `AppFacts.CASE_STUDIES` 5 → 6，标题「储值卡返红包怎么记」，
      8 行转义 `\n`、每行 ≤28 字、数字 1000/200/20/820/1020
- [x] 5.2 `AppFactsTest` 案例数 `assertEquals(5 → 6)` + 短行断言
- [x] 5.3 `check_about_and_launcher.py` 案例锚点清单追加关键句；
      `check_wallet_offset.py` 案例数断言 5→6
- [x] 5.4 跑 `check_kotlin_strings.py`；关于页四块结构 / 整行可点 /
      `bodyLarge` / `AppFacts.resolve()` 零改动

## 6. 静态契约整体翻转

- [x] 6.1 新增 `scripts/check_gift_rebate.py`，挂 `build.yml` 与 `release.yml`
- [x] 6.2 正面锁：新列全链路 / `recordGiftRebate` 登记 `WRITE_METHODS` /
      `costCents` 恒 null / `version = 16` / 入口名 / 四类反查 /
      案例第 6 条 / 纯 JVM 单测
- [x] 6.3 反面拦：生成 SETTLEMENT / 写 `costCents` / 复用三类既有关联列 /
      `DropdownMenu` / 改 `SettlementNet` `CostNet` 6 条 SQL /
      案例回 `MECHANISMS` / 残留 `version = 15`
- [x] 6.4 按 `design.md §8` 逐个翻转 12 个脚本的 DB version 白名单与
      两个「未登记升到 16」反面断言
- [x] 6.5 `check_archive_state.py` 白名单登记本 change（四件套轮已完成）
- [x] 6.6 全量 `scripts/check_*.py` 零失败

## 7. 主 spec（归档轮，实施轮不动）

- [ ] 7.1（归档轮）6 份 delta 的 ADDED 逐条以 `### Requirement:` 合入主 spec
- [ ] 7.2（归档轮）`check_archive_state.py` 移除本 change 白名单，
      新增 2026-12-07 归档目录与主 spec MUST 已合入断言
- [ ] 7.3（归档轮）实施期勘误以「归档附注」留痕

## 8. 发版

- [x] 8.1 `defaultVersionName` / `version_contract.py` → `0.2.139`
- [x] 8.2 push CI `47791093773`（修复后）/ `47793063402` / `47793098506` 全绿；
      静态检查 / 单测 / Debug / Release lintVital 四步 success
- [x] 8.3 release `47793098506` success：建 tag `v0.2.139`、
      「上传到坚果云」step success，附件 `offline-ledger-v0.2.139-release-526316dc.apk`
- [x] 8.4 Release body 已写「本批改表（DB 15→16）：装前 MUST 先导出加密备份；
      覆盖安装会开库失败，需卸载重装后再导入」与 DB 14 跳装提醒；
      `526316d` 专项提交，MUST NOT 写「可直接覆盖安装」
- [x] 8.5 按 HEAD `526316d` 用 Trees API 比对 **1017 个 blob 全一致**；
      本地全量 `scripts/check_*.py` 零失败

## 9. 真机验收（留白）

- [ ] 9.1 先导出备份再卸载重装导入；冷启动正常、旧数据零丢失
- [ ] 9.2 车险式 4 步走完：卡侧 4 条流水与中石化逐笔对齐
- [ ] 9.3 统计支出 1020 / 收入 20 / 结余 −1000；
      分类占比与趋势无 20 元重复抵扣
- [ ] 9.4 ③ 详情页「关联记录」可点回 ②；② 显示「返红包记录」
- [ ] 9.5 SETTLEMENT / 中奖返款 / 同组两条三类反向展示均可点
- [ ] 9.6 三个并列按钮不挤、时间选择器可选且不丢值、手势返回不退出 App
- [ ] 9.7 关于页第 6 条整行可点、新页字号与行距观感
- [ ] 9.8 加密备份导出 → 卸载重装 → 导入后关联不丢

## 10. 不做（如实登记）

- 红包发放但未充值进卡时记账 → 使用者拍板「不记」
- 改旧「报销 / 退款」文案或「剩余可报」标签 → 避免动 3 个活跃 change
- 改 `SettlementNet` / `CostNet` / 6 条收支聚合 SQL / `StatRules` → 零改动
- 改 `ExtraAmountRules` 优惠语义 / 中奖返款四列 / `paymentGroupId` → 零改动
- 新增 RecordType / 金额列 / 自动落库逻辑 / 红包余额同步 → 超出本批
- 收入侧「收款方 / 账户」排行切换 → 第 161 批已登记遗留，不借本批回潮
- 3 个活跃 change（`stats-period-picker` / `refund-settlement-detail` /
  `unify-settlement-net-display`）→ 本批不动

## 11. 实施期核查修正（2026-12-07）

- [x] 11.1 **§4.4 核查不实**：`design.md §8` 只列了 12 个 DB version 白名单脚本，
      实施后全量检查又挂了 8 个（`check_account_detail_ia.py` /
      `check_billing_cutoff.py` / `check_billing_cycle.py` /
      `check_billing_timeline.py` / `check_filter_chips.py` /
      `check_record_layout.py` / `check_record_tags.py` / `check_virtual_books.py`），
      实际共 **20 个**脚本已逐个放行 16；教训登记进 `design.md §11`
- [x] 11.2 `BackupRecord.toEntity()` 与 `exportSnapshot` 手写 trash DTO
      都漏了第 158 批的 `paymentGroupId`（加密备份恢复后同组两条会散开），
      本批顺带补齐，不与 `giftRecordId` 混为一谈
- [x] 11.3 全量 CSV 列名定为 `giftRowKey`，与 `costRowKey` 同构走 rowKey
      重映射（本列是 Long 外键，不是 UUID 原样透传）；`design.md §3`
      与 `backup-restore` delta 的「原样保留」措辞按此澄清
- [x] 11.4 `recordGiftRebate` 签名统一为与 `recordPrizeReturn` 同构
      （`giftCents` / `incomeCategoryId`），校验抽到纯 JVM `GiftRebateRules`，
      6 条分支有 `GiftRebateRulesTest` 覆盖
- [x] 11.5 详情页 BackHandler 改为 lambda + `relatedStack` 压栈弹回，
      `check_settlement_time.py` 的两处契约（三个摘要 / 旧 BackHandler 字面量）
      随边界翻转成「四个摘要 + 关联栈」，不是悄悄绕过
- [x] 11.6 本地全量 `scripts/check_*.py` 零失败；编译与单测以 push CI 为准


## 11. 发版留痕与实施期勘误（2026-12-07）

- [x] 11.1 包体：`offline-ledger-v0.2.139-release-526316dc.apk`，
      3,805,404 B（3.7M），SHA256
      `15ce4c5fa3356a37962fcefde6108d2e3d3d956806b6529fce3beb3606810b28`
- [x] 11.2 坚果云：`/my-apps/offline-ledger-releases/` 同名文件，
      release run 的「上传到坚果云」step 未跳过
- [x] 11.3 首次 CI 两次 failure（`47789822279` / `47789819925`）：
      `check_gift_rebate.py` 挂双 workflow 时缩进比相邻行少 2 空格，
      YAML 解析失败导致 run 无 jobs。`59535e90` 对齐缩进后复跑全绿，
      属 workflow 语法错误、非业务代码问题
- [x] 11.4 **CSV 外键重映射勘误**：`giftRecordId` 是 Long 外键 id
      （不是 `paymentGroupId` 那种 UUID 字符串），全量 CSV 导入后 id 会重分配，
      故实现按 `linkedRowKey` 同构引入 `giftRowKey` 表头，
      `FullCsvPlanner` 写 `giftRecordId = rowIds[r["giftRowKey"]]`。
      四件套 `backup-restore` delta 的「原样透传、MUST NOT 套 rowKey 重映射」
      措辞按本勘误订正为「按 rowKey 重映射到新 id」，
      `design.md §3 / tasks 1.4` 已预判本列是 Long 外键；
      关联不丢的目标不变，归档时按本节为准
- [x] 11.5 **顺带修复第 158 批既有遗漏**：
      `LedgerMappers.BackupRecord.toEntity()` 漏带 `paymentGroupId`，
      加密备份恢复后同组两条会散成互不相识的流水；本批补齐
      （代码注释已留痕），属既有 bug 修正、非新口径
- [x] 11.6 `GiftRebateScreen.kt` 的 `DropdownMenu` 仅出现在
      「MUST NOT 用 DropdownMenu」注释中，`check_gift_rebate.py`
      剥注释后反面断言不误报；表单实际复用
      `AccountSelectDialog` / `CategorySelectDialog` / `TagPickerDialog` /
      `DateTimeRow` 现成组件
- [x] 11.7 `recordGiftRebate` 不显式写 `costCents`（Entity 默认 null），
      故 `costTotalsForCurrency` 的 `costCents IS NOT NULL` 不会命中，
      原支出 200 一分不减；纯 JVM `GiftRebateRulesTest` 覆盖校验与恒等式


## 12. 真机回归修正（第 164 批，v0.2.140；实施项全留 `[ ]`）

> 使用者真机反馈「返红包的流水进入编辑会丢关联，改分类/时间后关系就没了」，
> 并要求同步核查退款 / 中奖返款、备份与全量 CSV。
> 判定：已实现功能的真机回归修正（同第 159 批 v0.2.136 口径），
> **不新建 change**，修订写进本批 delta / tasks；零改表、可直接覆盖安装。

- [x] 12.1 新增纯 JVM `core/record/EditorEntityMerge.kt`：
      `applyEditable(existing, patch)` 内部 `existing.copy(...)`，
      `EditablePatch` 只含 18 个可编辑字段、MUST NOT 含 8 列关联
- [x] 12.2 `RecordEditorViewModel.save()` 编辑分支改为
      `recordDao.byId(editingId)` + `EditorEntityMerge.applyEditable`；
      新建分支仍 `RecordEntity(...)`；第 128 批来源归一化两行原样保留
- [x] 12.3 8 列关联（`linkedRecordId` / `currencyCode` / `costCents` /
      `costRecordId` / `costCategoryId` / `costRootCategoryId` /
      `paymentGroupId` / `giftRecordId`）编辑后逐列不变；
      `Repository.updateRecord` / `withResolvedRoot` / 分期逻辑零改动
- [x] 12.4 纯 JVM `EditorEntityMergeTest`：构造带 8 列关联的
      `RecordEntity`，套用 patch 后逐列断言相等；另测
      `importSource` / `sourceId` 归一化仍生效、`id` 不变
- [x] 12.5 新增 `scripts/check_editor_preserves_links.py` 挂双 workflow，
      正反锚点按 `design.md §12.5`
- [x] 12.6 按 `design.md §12.5` 逐个复核 6 个既有脚本的 ViewModel 锚点，
      全量 `scripts/check_*.py` 零失败
- [x] 12.7 版本 `defaultVersionName` / `version_contract.py` → `0.2.140`；
      DB version 保持 16、`Migrations.ALL` 零改动
- [x] 12.8 push CI 与 release 全绿，出 `v0.2.140` tag + 坚果云上传，
      Release body 写「零改表、可直接覆盖安装」+ DB 14 跳装提醒
- [x] 12.9 按 commit sha 用 Trees API 逐文件比对远端 blob 一致；
      回填发版留痕与真机清单

### 不做（如实登记）

- 自动恢复真机上已丢的关联 / 「手动补关联」入口 → 使用者第 2 项拍板不要
- CSV 导出回收站表、改动 CSV 格式语义 → 使用者第 3 项拍板只登记边界
- 把 8 列关联塞进 `EditorState` 逐个回填 → 每加列改三处，正是漏因
- 改 `Repository.updateRecord` / `CostNet` / `SettlementNet` / 6 条聚合 SQL → 零改动
- 3 个活跃 change（`stats-period-picker` / `refund-settlement-detail` /
  `unify-settlement-net-display`）→ 本批不动


## 13. 发版留痕与实施期勘误（2026-12-07，v0.2.140）

- [x] 13.1 实现 `0443131`（编辑态 `existing.copy` 单一出口 +
      `EditorEntityMerge` + 纯 JVM 单测 + 静态契约双挂载 + 版本 `0.2.140`）
- [x] 13.2 **首次 push CI `47817049387` 挂在 `compileDebugKotlin`**：
      `editingId` 是 `var`，Kotlin 不做 smart cast，
      `recordDao.byId(editingId)` 报
      「Smart cast to 'Long' is impossible, because 'editingId' is a mutable property」。
      `39637ca` 改显式 `editingId!!`（分支内已判非空，安全），
      静态契约正面锚点由 `recordDao.byId(editingId)` 放宽为
      `recordDao.byId(editingId`；详见 `design.md §12.8`
- [x] 13.3 修复后 push CI `47818602952` 四步全绿
      （静态检查 / 单测 / Debug / Release lintVital）
- [x] 13.4 release `47819783497` success：静态 / 单测 / R8 /
      整理产物 / 签名核对 / 上传 Release APK / 建 tag `v0.2.140` /
      **上传到坚果云** 全部 success，step 未跳过
- [x] 13.5 包体 `offline-ledger-v0.2.140-release-39637ca9.apk`，
      **3,821,788 B**（3.7M），SHA256
      `4ad6ad389052c2fab7387c2e4928eb3b9b11ef0a6bbd4ae1d6d95257a0fd547f`；
      坚果云 `/my-apps/offline-ledger-releases/` 同名文件
- [x] 13.6 Release body 首版走 `else` 分支只写「零改表、可直接覆盖安装」，
      漏了 design §12.6 要求的「DB 14 跳装提醒」；回填轮改 `release.yml`
      的 else 分支补两条提醒，并同步更新已发布 `v0.2.140` 的 body
- [x] 13.7 零改表：`AppDatabase.version` 保持 16、`Migrations.ALL` 零改动；
      `SettlementNet` / `CostNet` / 6 条聚合 SQL / 备份与 CSV 格式语义全部零改动
- [x] 13.8 按最终 sha 用 Trees API 逐文件比对远端 blob 一致；
      本地全量 `scripts/check_*.py` 零失败
