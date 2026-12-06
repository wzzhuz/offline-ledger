# Delta for reporting-ui

## ADDED Requirements

### Requirement: 截图识别为分享面板并列独立入口

系统 SHALL 在 `TextIntakeActivity` 新增第三个 `intent-filter`：
`android.intent.action.SEND` + `image/*`，
`android:label` SHALL 为「离线账本 · 截图识别」，
与既有「离线账本 · 自动记账」（`text/plain`）在系统分享面板中**并列**呈现。
两个入口 SHALL 通过 `intent.type` 区分，MUST NOT 把 `image/*` 塞进既有文本
filter，MUST NOT 复用同一个 label，MUST NOT 新增相册选图入口、
设置一级菜单项或桌面快捷方式。

系统 SHALL 只处理单张图片；MUST NOT 注册 `ACTION_SEND_MULTIPLE`。
OCR SHALL 在后台线程执行，页面 SHALL 显示「识别中 / 失败原因」明确状态，
MUST NOT 阻塞主线程、MUST NOT 静默失败。

**理由**：使用者明确要求「独立按钮」；两个入口的银行语义与失败模式不同
（文本入口可能自动落库，图片入口一律草稿），混在一起容易选错并绕过去重护栏。

#### Scenario: 图片分享出现并列入口

- **GIVEN** 使用者在银行 App 截图后点系统分享
- **WHEN** 分享面板展开
- **THEN** 出现「离线账本 · 截图识别」且不与「离线账本 · 自动记账」合并
- **AND** 点选后进入识别页并显示「识别中」

#### Scenario: 识别失败有可读原因

- **GIVEN** 一张全黑或过小无法识别的截图
- **WHEN** OCR 返回空文本或抛异常
- **THEN** 页面给出中文可读提示「识别不清，请手填或换一张图」
- **AND** 不显示英文系统异常、不生成空白草稿后静默关闭

#### Scenario: 多图入口被拦下

- **GIVEN** 有人注册 `ACTION_SEND_MULTIPLE` 或加相册选图按钮
- **WHEN** 跑 `check_screenshot_ocr.py`
- **THEN** 返回非 0 并指出「MUST NOT 超出单张图最小闭环」

---

### Requirement: 截图 OCR 源一律降级草稿且原文并列可见

`source = "ocr"` 的识别结果 SHALL 强制 `manualMode = true`，
并把 `autoCommitStarted` 置为已消费，**MUST NOT 调用 `triggerAutoCommit`**，
MUST NOT 调用 `LedgerRepository.commitTextIntake`。
即便 `TextIntakeInspector` 判定 `readyForAutoCommit = true`，
也 SHALL 只形成预填草稿，由使用者点保存后才写库。

草稿页 SHALL 并列展示「识别原文（可展开只读）」与「解析出的字段」，
使用者 MUST 能对照原文核对金额、日期、对方与账户。
金额 SHALL 由人在数字键盘确认；缺项 SHALL 留空并提示手填，
MUST NOT 猜值补齐。方向（收入 / 支出冲减）SHALL 由人在草稿页决定，
MUST NOT 由 OCR 原文里的负号自动推断。

**理由**：金额 OCR 存在小数点丢失、负号丢失、千分位混淆等差错率，
错一分钱就撞铁律 2「账要算得准」；使用者已明确「先做降级草稿，
后续根据实际使用情况再调整」。同类 App（一羽 / 一木 / 钱迹 / Veri Fin）
也全部停在草稿或确认页，没有一家静默落账。

#### Scenario: 奖励返还截图只到草稿

- **GIVEN** 一张「奖励返还 -¥0.18 / 2026-12-01 / 尾号2203」截图
- **WHEN** 分享进「离线账本 · 截图识别」并完成识别
- **THEN** 草稿带出金额 `0.18`、日期、尾号与时间，识别原文并列可见
- **AND** 页面显示「截图识别 · 仅草稿」，不写库、不自动判定收入方向
- **AND** 使用者确认金额与方向后才可保存

#### Scenario: 严格达标也不放行

- **GIVEN** OCR 文本恰好满足 `TextIntakeInspector` 的严格充分条件
- **WHEN** 结果页渲染
- **THEN** 仍只形成预填草稿
- **AND** 静态契约检出「OCR 源触发 triggerAutoCommit」即 FAIL

#### Scenario: 原文与解析值对照

- **GIVEN** OCR 把 `-¥0.18` 的负号识别丢失或小数点识别成 `018`
- **WHEN** 使用者展开识别原文
- **THEN** 能直接看到污染串并自行在数字键盘改正
- **AND** 系统未把 `018` 猜成 `0.18` 填入草稿

---

### Requirement: OCR 引擎适配层与上层解析解耦

系统 SHALL 提供 `core/ocr/OcrEngine` 接口，签名只吐
`OcrResult(text, boxes?)`，接口层 SHALL NOT 依赖 Android / ONNX / OpenCV 类型；
`PpOcrV6TinyEngine` SHALL 是唯一含 native 调用的实现类。
`TextIntakeActivity` SHALL 只消费 `String`，`OcrResult.boxes` 本批
SHALL 只透传、MUST NOT 用于坐标解析。
后续换引擎或升自动落库时，MUST NOT 改动 `TextIntakeRules`、
规则覆盖层、草稿页选择器、去重、撤销或统计 SQL。

**理由**：使用者要求「数据库架构设计要遵循架构合理、定义清晰」；
且明确后续可能按草稿质量升自动落库，把引擎与业务解析解耦，
换引擎时才不会污染既有文本入口回归。

#### Scenario: 换引擎不动上层

- **GIVEN** 未来决定把 `PpOcrV6TinyEngine` 换成另一实现
- **WHEN** 只替换 `core/ocr/` 下的实现类与依赖
- **THEN** 解析规则、草稿页、去重与统计零改动
- **AND** 既有 `text/plain` 分享入口回归全绿

## MODIFIED Requirements

### Requirement: 自动记账文本入口与原文预览页

系统 SHALL 提供 `TextIntakeActivity`，通过 `ACTION_PROCESS_TEXT` 与
`ACTION_SEND`（`text/plain`）两个 intent-filter 接收使用者主动提交的整页文本，
入口标签 SHALL 为「离线账本 · 自动记账」（第 88 批修订：第 86 批曾用
「离线账本 · 文本诊断」，会让使用者误以为该入口只诊断、不记账，MUST NOT 再用）。
**第 154 批新增第三个 `ACTION_SEND`（`image/*`）intent-filter，
标签为「离线账本 · 截图识别」，其链路单独由「截图识别为分享面板并列独立入口」
与「截图 OCR 源一律降级草稿且原文并列可见」界定，
MUST NOT 改变本条描述的文本入口行为。**
`ACTION_PROCESS_TEXT` 的菜单项标签 SHALL 为「自动识别并记账」。
Activity SHALL 同时读 `EXTRA_PROCESS_TEXT`、`EXTRA_TEXT` 与 `Intent.clipData` 第一项的文本，
MUST NOT 因 ROM 只把分享文本放进 `clipData` 而判定为「未收到文本」；
收到非空文本且非内部试解析时 SHALL 进入自动落库 / 预填草稿判定，
MUST NOT 停留在空诊断页。页面 SHALL 显式显示「本次入口状态」（字符数 / 来源 / 是否会写库）。
页面 SHALL 分为「本次结果 / 规则与试解析 / 记录」三个页签（第 89 批）。
从外部 Intent 进入 SHALL 默认落在「本次结果」页，从设置页内部入口进入 SHALL 默认落在
「规则与试解析」页；图片分享进入时 SHALL 默认落在「本次结果」页且标记「仅草稿」。
「本次结果」页 SHALL 置顶常驻结果条，第一屏即显示处理结果类型与原因（含
`REJECTED` 的失败文案）、本次收到的字符数与来源；
MUST NOT 把失败原因藏在长页面底部或与规则编辑、留痕、原文混在同一滚动列。
预填草稿表单 SHALL 紧随结果条与本次识别摘要之后，
`DRAFT` / `REJECTED` / `DUPLICATE` 状态下 SHALL 可编辑并手工保存。
「规则与试解析」页 SHALL 承载自动开关、规则增补、复制提示词与粘贴试解析，且 MUST NOT 写库。
「记录」页 SHALL 承载结果摘要与原文只读查看。
页面 SHALL 以只读方式显示来源、字符数与截断标记、**全部**疑似金额串、
主金额、页面特征数、方向 / 时间 / 收款方命中、严格门槛结论、
缺失项与提示；SHALL 提供一键复制、一键清空与关闭，并 SHALL 用
`SelectionContainer` 允许使用者长按选择原文贴回分析。
设置页 SHALL 提供「自动记账」内部入口（第 107 批起标题去掉「/ 文本诊断」）用于粘贴试解析，
该入口 MUST NOT 自动落库。

#### Scenario: 支付宝账单详情全选分享

- **GIVEN** 使用者在 HyperOS 3.0 的支付宝账单详情页用系统「全选」选中整页文字
- **WHEN** 点「分享」→「离线账本 · 自动记账」
- **THEN** 页面显示来源 `send`、原文全文、全部疑似金额串、主金额与四项命中结果
- **AND** 严格条件满足且自动开关开启时写事务落库，否则显示预填草稿
- **AND** 行为与第 130 批逐字一致

#### Scenario: 多个金额候选

- **GIVEN** 原文里同时出现 `-15.60`、`15.90`、`-0.30` 或商品说明里的 `6.00元`
- **WHEN** 页面渲染
- **THEN** 全部候选逐条列出，主金额由状态锚点选择，不折叠成「唯一候选」
- **AND** 系统不猜测哪个是真实金额

#### Scenario: 粘贴试解析

- **GIVEN** 使用者在设置页打开「自动记账」
- **WHEN** 粘贴一段原文并点「试解析」
- **THEN** 页面显示只读预演结果
- **AND** 不触发自动落库事务

**理由**：支付宝账单详情是开放集格式，页面必须把原文与命中情况摊开，
让使用者和 AI 能定位失败样例，而不是让规则错误静默进入账本。
第 154 批只增加一种输入类型，文本入口的既有口径逐字保留。

---

### Requirement: 自动落库、草稿、去重与撤销

严格条件达标时系统 SHALL 调用 `LedgerRepository.commitTextIntake` 写入
`EXPENSE` 流水，`amountCents` SHALL 存实付正整数分，
`discountCents` SHALL 仅存通过算术与 `ExtraAmountRules` 校验的优惠，
分类 SHALL 只预置 `餐饮美食 → 餐饮`，其余未映射 SHALL 留空，
备注 SHALL NOT 自动填商品说明。
去重复用既有 `importSource + sourceId` 口径，
MUST NOT 新开一条写余额分支；同一笔原文分享两次 SHALL 只记一笔。
落库后系统 SHALL 提供 App 内一键撤销，撤销 SHALL 走既有 `deleteRecord`
并触发余额重算，MUST NOT 发通知。
账户匹配不到本机卡片、分类一级不存在或 Repository 写入失败时
SHALL 降级为预填草稿，MUST NOT 静默落库。

**第 154 批追加**：`source = "ocr"` 的截图识别结果 SHALL 一律走预填草稿，
MUST NOT 进入 `commitTextIntake`；其 `sourceId` SHALL 由
「图片内容摘要 + 识别文本摘要」派生，MUST NOT 用时间戳
（同一张图重复分享时间戳不同会绕过去重）。
同一张截图分享两次 SHALL 只形成一份草稿，MUST NOT 产生两笔流水。
截图草稿的保存与撤销 SHALL 复用既有 `lifecycleScope` 与 Repository 事务，
MUST NOT 新开写路径。

#### Scenario: 同一笔全选分享两次

- **GIVEN** 订单号 `2026112623001455461446630585` 已自动落库
- **WHEN** 使用者再次分享同一张账单详情原文
- **THEN** `countByImportSource` 命中
- **AND** 不新增流水、不重复改变账户余额

#### Scenario: 同一张截图分享两次

- **GIVEN** 一张银行截图已生成一份 OCR 草稿
- **WHEN** 使用者再次分享同一张图
- **THEN** 内容摘要命中，只保留一份草稿
- **AND** 不新增流水、不改变账户余额

#### Scenario: 撤销

- **GIVEN** 一笔自动落库显示「已记账」
- **WHEN** 使用者点「撤销这笔」
- **THEN** `deleteRecord` 把流水移入回收站并重算余额
- **AND** 结果摘要追加「撤销」但不包含原文或原图

**理由**：0 次确认最需要保险丝；去重、撤销与既有事务共同把自动化的风险控制住。
截图识别本身已经是 1 次确认，但仍必须复用同一套去重与撤销，
不能因为「只到草稿」就另开一条轻量写路径。

## 实现口径修订（2026-12-06，使用者确认后）

`sourceId` 复用既有 `importSource + 文本订单号` 去重口径；「仅草稿」护栏实现为 `ocrForcedManual` + `OcrSourcePolicy.mayAutoCommit`，不改既有 `manualMode` 试解析开关。

本补充与上方 Requirement 冲突时，以本补充为准；详见 `design.md` §11 与 `tasks.md` §12。

## 主线封存修订（第 156 批，v0.2.133）

使用者真机确认 OCR 提升有限，主线封存能力：本 delta 描述的完整 OCR
行为**不再是 main 的现行行为**，仅作为存档分支
`archive/screenshot-ocr-full` 的设计档案保留。
main 现行契约 = `scripts/check_screenshot_ocr.py`（接口与护栏保留、
零 OCR 依赖）；启用步骤见 `docs/OCR封存与启用.md`。
本补充与上方 Requirement 冲突时，以本补充为准。
