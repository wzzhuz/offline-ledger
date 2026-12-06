# text-intake-diagnosis · Tasks

## 1. 四件套

- [x] 1.1 proposal.md（对齐结论、原始诉求、7 项拍板、6 笔样本范围）
- [x] 1.2 design.md（14 条决策、被否决方案、架构、严格充分条件、规则覆盖层、隐私与备份）
- [x] 1.3 tasks.md
- [x] 1.4 delta：`specs/privacy-security/spec.md`、`specs/reporting-ui/spec.md`

## 2. 第 86 批：零权限诊断入口

- [x] 2.1 Manifest 注册 `PROCESS_TEXT` / `ACTION_SEND`，`exported=true`、`excludeFromRecents=true`
- [x] 2.2 只读原文预览页、应用锁、内存态、一键清空
- [x] 2.3 v0.2.65 出包与真机入口验证
- [x] 2.4 回填：HyperOS 全选为节点聚合，原文质量足以做规则解析；6 笔均走 App 入口

## 3. 第 87 批：B 方案与自动落库

- [x] 3.1 `TextIntakeModels` / `TextIntakeRules` / `TextIntakeInspector`：规则集、覆盖层、状态机、字段抽取、算术校验
- [x] 3.2 6 笔原文 + 未知格式 + 规则覆盖层 + 金额解析 JVM 单测
- [x] 3.3 `LedgerRepository.commitTextIntake`：复用事务 / 去重 / 账户复合匹配 / ExtraAmountRules / 余额重算
- [x] 3.4 `TextIntakeActivity`：规则增补框、试解析、自动/仅草稿开关、预填草稿、手工保存、撤销、结果摘要
- [x] 3.5 `LedgerPrefs` 三个键；`backup_rules.xml` / `data_extraction_rules.xml` 排除 prefs
- [x] 3.6 `SettingsScreen` 内部入口「自动记账 / 文本诊断」
- [x] 3.7 版本号 0.2.65 → 0.2.66；`check_record_layout.py` / `check_text_intake.py` 同步
- [x] 3.8 `project.md` 第 87 批、活文档 §7.69、proposal/design/tasks/delta 同步
- [x] 3.9 13 个静态检查本地全 PASS

## 3b. 第 88 批：入口链路修复 + 提示词文档

- [x] 3b.1 `extract()` 增加 `Intent.clipData` 兜底；`external` 改为非空文本判定
- [x] 3b.2 入口标签改「离线账本 · 自动记账」；Manifest 过期注释同步
- [x] 3b.3 页面新增「本次入口状态」醒目卡片（字符数 / 来源 / 是否写库 / 空文本引导）
- [x] 3b.4 新增 `docs/自动记账规则生成提示词.md`：完整 Prompt、四种指令、步骤、结构变化判定、隐私提醒
- [x] 3b.5 App 内「复制规则生成提示词」按钮（`RULE_PROMPT` 常量）
- [x] 3b.6 delta / proposal / design / project.md / 活文档 §7.70 同步；版本号 0.2.67
- [x] 3b.7 `check_text_intake.py` 增加 clipData / 标签 / 提示词文档断言；13 个静态检查本地全 PASS

## 3c. 第 89 批：协程隔离 + 三分区重排

- [x] 3c.1 写事务从 `LaunchedEffect` 移到 Activity `lifecycleScope`；删除 `rememberCoroutineScope`
- [x] 3c.2 自动落库一次性触发改为普通 `var autoCommitStarted`；`onCreate` / `onUnlocked` 双入口
- [x] 3c.3 `CancellationException` 原样抛出，不再伪装成「写入失败」
- [x] 3c.4 结果 / 日志 / 草稿改 Activity 级 snapshot state，Compose 只读订阅
- [x] 3c.5 三页签：本次结果 / 规则与试解析 / 记录；入口来源决定默认页
- [x] 3c.6 `ResultBanner` 置顶常驻，失败原因第一屏可见；草稿表单紧随摘要
- [x] 3c.7 delta / proposal / design / project.md / 活文档 §7.71 / 提示词文档路径同步；版本号 0.2.68
- [x] 3c.8 `check_text_intake.py` 增加 lifecycleScope / CancellationException / TabRow / LaunchedEffect 块断言；13 个静态检查本地全 PASS

## 4. 出包

- [x] 4.1 编译与校验 CI 全绿（含 `testDebugUnitTest`）—— v0.2.65~v0.2.79 各批均已通过
- [x] 4.2 正式出包 CI 全绿、坚果云 job step success —— 各批均已通过
- [x] 4.3 fast-forward 合并 main —— main 与 tag 同 commit
- [x] 4.4 真机十项待验（见 design.md）回填

## 5. 后续轮（本 change 保持活跃，不归档）

- [x] 5.1 已采集 7 笔微信原文；确认无分享入口、金额是图片不可复制，改走剪贴板半自动草稿（第 100 批）
- [x] 5.2 真机反馈的失败样例：AI 给一行规则 → 用户粘贴覆盖层即时验，必要时合入默认基线
- [x] 5.3 全部真机项通过后，delta 合并回主 spec 并整体归档

## 流程登记

第 86 批与第 87 批均按阶段 0 五项对齐 → 使用者确认 → 推送 / 实现 / 同步 spec 执行。
第 87 批因「规则外置怎么用」追加了一轮范围澄清，用户选 B 后才动手，无跳流程。

## 第 97 批（活跃，仍不归档：微信支付成功页未验）

- [x] 新增 `core/intake/CategoryInference.kt`（纯 Kotlin）：`resolveKeys` / `completionTarget` / `fragmentCandidates` / `pick`（最近一笔 + 顺延护栏）。
- [x] `RecordDao` 加 `recentCategoryRows` / `autoIntakeCounterparties` / `replaceCounterparty`；新增 `CategoryHistoryRow` 投影。
- [x] `LedgerRepository` 加共用 `inferCategoryId`、结果页 `rootCategoriesForType` / `updateRecordCategory` / `completionTargetFor` / `completeCounterparty`；`commitTextIntake` 分类优先级改为 历史推断 > 原文映射 > 留空，并支持二级。
- [x] `RecordEditorViewModel.setCounterparty` 接推断；新增 `categoryTouchedByUser`，编辑态 / 手选 / 显式预填 MUST NOT 覆盖；`lastCategoryId` 降级为无对方兜底。
- [x] 新增「对方名称补全」页 + VM，挂「数据与备份」二级；一次性 UPDATE、别名表零记录、不自动合并。
- [x] 结果页加「改分类」「补全对方名」两个快捷入口。
- [x] `CategoryInferenceTest` 8 个 JVM 单测；`check_text_intake.py` 修 LaunchedEffect 分块误判（改花括号配平）并加第 97 批断言。
- [x] 版本号 0.2.75 → 0.2.76；`project.md` / 活文档 §7.77 / 提示词文档同步。
- [x] 真机：同商户第二笔直接带二级、改分类下笔自愈、新商户不误填、记一笔手选不被覆盖、补全后候选消失且推断仍通、备份往返、4 Tab 零回归。

## 第 98 批（活跃 change 内补任务，仍不归档：微信支付成功页未验）

- [x] 新增 `core/AccountNameNormalizer.kt`（纯 Kotlin）与 6 个 JVM 单测。
- [x] `resolveAccount` 双口径（精确优先 + 卡种词归一兜底），`last4` 复合键消歧不变。
- [x] `parseAccountCell` 兼容无空格 `(xxxx)` 后缀；`AccountCsvMatchTest` 扩 5 例。
- [x] `TextIntakeInspector.ACCOUNT_LINE` 放宽为卡种词可选，账户名复用 `stripCardKind`；`TextIntakeInspectorTest` 扩 2 例。
- [x] `AccountIconCatalog.iconKeyFor` 精确失败时归一再反查，图标不再退回中性圆。
- [x] 主 spec 两条 Requirement 补实现约束与 2 个 Scenario；`check_text_intake.py` 加第 98 批断言；版本号 0.2.76 → 0.2.77。
- [x] 真机：本机账户「交通银行信用卡」与「中国银行储蓄卡」分别分享 / 导入，是否归对账户且图标正确；纯名账户零回归；同名两卡无尾号仍报歧义。


## 第 100 批（活跃 change 内补任务，仍不归档）

- [x] `ACTION_CLIPBOARD_INTAKE` 静态桌面 shortcut + 结果页「从剪贴板识别」；`extract(context, intent)` 显式读 `primaryClip`，MUST NOT 后台监听。
- [x] `TextIntakeInspector` 加内容特征分派：微信消费 / 微信资金流转 / 支付宝三路；`parseAlipay` 保持原逻辑零改动。
- [x] 中文日期 `uuuu年M月d日 HH:mm:ss`、`￥` 前缀金额、`商户全称` / `支付方式` / `交易单号` / `商品` 抽取；`amountNeedsReview` 标注推导候选。
- [x] 草稿表单在金额为空时也渲染；结果摘要显示秒级时间与「需核对」标记。
- [x] `WechatTextIntakeTest` 10 个 JVM 单测（7 笔实测 + 支付宝回归 + 空输入）。
- [x] `check_text_intake.py` 加第 100 批断言；提示词文档 / RULE_PROMPT 同步微信口径；修正检视报告发现的 3 处文档腐化（决策表 13 行、RecurringSchedule 时区注释、清单 v4/15 项）。
- [x] 版本号 0.2.78 → 0.2.79；`project.md` / 活文档 §7.80 同步。
- [x] 真机：复制微信消费原文 → 桌面 shortcut → 能读到原文并带出 5 字段；转账类只显示原文；支付宝 6 笔零回归、覆盖安装零回归（v0.2.79 回填）
- [x] 真机（第 101 批修）：独立图标一点即达、不再闪「未收到文本」、零钱通补金额能保存、分类选择器可改可清空


## 第 101 批（活跃 change 内补任务，仍不归档）

- [x] Manifest 加 `activity-alias .ClipboardIntakeAlias`（MAIN/LAUNCHER，一点即达）；桌面长按 shortcut 保留不删。
- [x] `TextIntakeActivity` 标题行常驻「从剪贴板识别」；记一笔页顶栏加「剪贴板记账」；`isClipboardLaunch` 统一识别三种启动。
- [x] 修剪贴板时序：`extract` 返回 `clipboard_pending` 不读；`onResume` + `decorView.post` + `onUnlocked` 后读一次；`onNewIntent` 重置重读；「读取中」中间态；读空给明确指引。
- [x] `TextIntakeCommitDraft` 加 `categoryId / categoryTouched / accountId`；`TextIntakeDraftPickerTest` 4 个 JVM 单测。
- [x] `commitTextIntake`：有 `accountId` 时跳过名称/尾号校验（修零钱通存不进去）；分类加 `categoryTouched` 最高优先分支；`fromAccountId = resolvedAccountId`。
- [x] `LedgerRepository` 加 `categoriesForPicker` / `accountsForPicker` / `matchAccountId`；DRAFT 分支预填账户与历史推断分类。
- [x] `DraftForm` 换 `CategorySelectDialog` / `AccountSelectDialog`，来源号 `readOnly`，分类可清空。
- [x] `check_text_intake.py` 加第 101 批断言；版本号 0.2.79 → 0.2.80；`project.md` / 活文档 §7.81 同步。
- [x] 真机：独立图标一点即达且一次读到文本；App 内两枚按钮 100% 读到；零钱通选账户后补金额能保存；分类选择器带出历史推断值、清空后不被回填；同笔两次仍 DUPLICATE；支付宝 6 笔零回归。


## 第 102 批（活跃 change 内补任务，仍不归档）

- [x] `MONEY_PARSE` 支持整数 / 1 位小数；`MONEY_LINE` 保持严格两位小数；`yuanToCentsAbs` 与单测同步。
- [x] `TextIntakeActivity` 设 `singleTask` + 独立 `taskAffinity`；`onNewIntent` 补全非剪贴板分支。
- [x] 标题行「← 返回主账本」+ `OnBackPressedDispatcher` 按来源区分返回行为。
- [x] 第五种规则指令 `文本分类 A = B`；默认内置停车 / 车牌号 → 养车 > 停车；同名可覆盖、写「留空」可软禁用。
- [x] `TextIntakeCommitDraft.textCategoryLabel`；`Inspector.matchTextCategory`；`Repository.resolveCategoryByPath`；分类优先级插入文本规则；草稿预填共用。
- [x] `TextCategoryRulesTest` 9 个 JVM 单测；`check_text_intake.py` 加第 102 批断言；提示词文档 / `RULE_PROMPT` / delta spec 同步为五种格式。
- [x] 版本号 0.2.80 → 0.2.81；`project.md` / 活文档 §7.82 登记；修提示词文档里「长按图标」过期描述。
- [x] 真机：草稿输 `12` 能保存；主 App 打开时点桌面图标能进；返回键与「← 返回主账本」都回主账本；停车原文分类预填「养车 > 停车」且可改可清空；同名规则覆盖生效；第二次分享刷新；支付宝 6 笔零回归。

- [x] 第 107 批：纯 JVM `TextCategoryConfig`（编解码 / 迁移 / upsert / replaceKey / removeOrDisable / restore）
- [x] 第 107 批：`LedgerPrefs.textIntakeTextCategoryRules` 独立键 + 首次启动一次性迁移
- [x] 第 107 批：规则页「文本分类规则」卡（+ 添加 / 改 / 删 / 恢复 / 车牌号快捷）与两个并列 Dialog
- [x] 第 107 批：effectivePatch 追加结构化行，`withPatch` 零改动；设置一级菜单标题去掉「文本诊断」
- [x] 第 107 批：提示词文档 / `RULE_PROMPT` 补列表入口说明；delta spec / project.md / 活文档 §7.87
- [x] 第 107 批：`TextCategoryConfigTest` 7 个 JVM 单测；静态脚本 18 → 19；版本 0.2.85 → 0.2.86
- [x] 真机：点 + 添加「停车场」选养车 > 停车后试解析命中；删默认停车后不复活且可恢复；旧手写行迁移后 patch 干净；360dp 列表行不截字


## 第 128 批：草稿来源可编辑 + 前台会话重读（v0.2.107）

- [x] 22.1 `DraftForm` 来源名 / 来源号解锁，默认值可改，仍走既有去重
- [x] 22.2 `onNewIntent` 剪贴板分支改 armed + `decorView.post`，MUST NOT 同步读
- [x] 22.3 `onPause` 会话计数 + `onResume` 三条件统一重读
- [x] 22.4 `maybeReadClipboard` 清 armed / 记 session；`reloadClipboard` 清 pending
- [x] 22.5 delta 翻转「来源号只读」与「唯一依赖 onNewIntent」两处书面结论
- [x] 22.6 `check_text_intake.py` 移除只读断言、改查可编辑要素
- [x] 22.7 版本号 0.2.107
- [x] 22.8 push CI `47079146031` 全绿；release `47080237440` 全绿
      （tag `v0.2.107`，附件 3,722,896 B，坚果云 success，实测编号已回填 `project.md`）

> §23 真机五项（第 140 批已回填 `[x]`；以下为当时记录）：尤其「不关窗口再点桌面图标」需真机确认，
> 不同 ROM 的 `onNewIntent` 回调行为沙盒无法验证。

## 第 128 批真机待验（第 140 批已回填 `[x]`）

- [x] 23.1 记完一笔不关窗口、复制新文本再点桌面图标能重新识别
- [x] 23.2 同一份原文再点不重复落库
- [x] 23.3 应用锁开启时解锁后仍只读一次
- [x] 23.4 草稿页改来源名 / 编号后保存，去重按新键生效
- [x] 23.5 原文仍不进账本、不进备份、退出无残留


## 第 130 批：微信原文优惠随草稿保留（v0.2.109）

- [x] 24.1 `parseWechatExpense` 推导成立时填 `discountCents = dc`，删硬编码 null
- [x] 24.2 结果页 InfoCard 三行术语对齐第 129 批（账单金额（原价） / 优惠 / 实付）
- [x] 24.3 草稿页只读三行摘要 + 单向「清除优惠」按钮，不新增输入框
- [x] 24.4 改实付金额自动清优惠；保存路径 `clearDiscount = amountEdited || discountCleared`
- [x] 24.5 两处 `assertNull(d.discountCents)` 翻转 + 新增使用者话费充值原文单测
- [x] 24.6 design 第 100 批结论 / proposal / reporting-ui delta / 主 spec /
      提示词文档 / project.md / 活文档 §7.111 逐处写明翻转
- [x] 24.7 `check_text_intake.py` 补「MUST NOT 再硬编码 null」「微信仍只到草稿」等断言
- [x] 24.8 `add-discount-and-fee` §9 六项按使用者「验证 ok」一并回填
- [x] 24.9 版本号 `0.2.108` → `0.2.109`
- [x] 24.10 首推 CI `47105578704` FAILED（新增单测误落到 class 外，
      `WechatTextIntakeTestKt initializationError`，Kotlin 编译本身通过）；
      修复提交 `790975f8` 移回 class 内后 push CI `47106311362` 全绿
- [x] 24.11 release `47107228478` 全绿（tag `v0.2.109`，附件 3,722,896 B，
      坚果云 success，实测编号已回填 `project.md`）

> §25 真机六项（第 140 批已回填 `[x]`；以下为当时记录）：取到包 ≠ 真机验过。零改表，可直接覆盖 v0.2.108。
> 微信仍永远只到草稿，本批 MUST NOT 被理解为放宽金额门槛。

## 第 130 批真机待验（第 140 批已回填 `[x]`）

- [x] 25.1 使用者那段话费充值原文 → 草稿显示 15.00 / 5.00 / 10.00 三行
- [x] 25.2 不改金额手工保存 → 明细划线原价 15.00 + 蓝色优惠 5.00、详情三行齐全
- [x] 25.3 统计与余额仍只按实付 10.00 计（不是 15.00）
- [x] 25.4 把实付改成 12.00 → 优惠自动清除，不出现算术不成立
- [x] 25.5 点「清除优惠」→ 保存后无优惠；单向，不自动复活
- [x] 25.6 零钱通无优惠样本零回归；同一交易单号二次导入仍幂等


---

## 第 140 批回填（2026-12-04）

- 本 change 上述 **20 项**真机待验项按使用者整体确认回填为 `[x]`。
- 口径：**组级确认，非逐条点验**。使用者原话「已验证，除了 C 5.4 统计页没有标签卡，其他暂未发现问题」，随后对 C 5.4 完成复验并确认通过。
- 本轮**只回填**：不归档 change、不合入主 spec、不改代码、不改版本号、不出包。归档安排在下轮单独进行。

## 第 160 批真机回归回填（2026-12-06，v0.2.137）

支付宝生活缴费账单使用「创建时间」标签，旧解析器只认「支付时间」，
导致时间缺失、自动落库被「金额或时间缺失」拒绝。已把时间标签扩为
六项按优先级取首个合法秒级值，严格格式与落库门槛零改动；
两个真机样本进 `TextIntakeInspectorTest`。本 change 已归档，
此处仅留历史留痕，MUST NOT 读成新需求或重新打开 change。
