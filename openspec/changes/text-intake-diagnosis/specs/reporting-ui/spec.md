# Delta for reporting-ui

## ADDED Requirements

### Requirement: 自动记账文本入口与原文预览页

系统 SHALL 提供 `TextIntakeActivity`，通过 `ACTION_PROCESS_TEXT` 与
`ACTION_SEND`（`text/plain`）两个 intent-filter 接收使用者主动提交的整页文本，
入口标签 SHALL 为「离线账本 · 自动记账」（第 88 批修订：第 86 批曾用
「离线账本 · 文本诊断」，会让使用者误以为该入口只诊断、不记账，MUST NOT 再用）。
`ACTION_PROCESS_TEXT` 的菜单项标签 SHALL 为「自动识别并记账」。
Activity SHALL 同时读 `EXTRA_PROCESS_TEXT`、`EXTRA_TEXT` 与 `Intent.clipData` 第一项的文本，
MUST NOT 因 ROM 只把分享文本放进 `clipData` 而判定为「未收到文本」；
收到非空文本且非内部试解析时 SHALL 进入自动落库 / 预填草稿判定，
MUST NOT 停留在空诊断页。页面 SHALL 显式显示「本次入口状态」（字符数 / 来源 / 是否会写库）。
页面 SHALL 分为「本次结果 / 规则与试解析 / 记录」三个页签（第 89 批）。
从外部 Intent 进入 SHALL 默认落在「本次结果」页，从设置页内部入口进入 SHALL 默认落在
「规则与试解析」页。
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

---

### Requirement: 文本规则覆盖层与试解析页

系统 SHALL 提供默认规则集随 APK 打包，并 SHALL 提供 App 内「规则增补」文本框。
覆盖层 SHALL 只解析五种人读指令：`状态词 +=`、`优惠词 +=`、`噪声 +=`、
`分类 源分类 = 目标一级分类`、`文本分类 原文关键词 = 一级分类 > 二级分类`；
非法行 SHALL 被忽略并显示数量。
覆盖层 MAY 由 AI 生成后粘贴，使用者 MUST NOT 被要求自己编写正则或 JSON。
覆盖层 SHALL 存 `LedgerPrefs`，系统 SHALL 提供「恢复默认规则」。
覆盖层 MUST NOT 修改金额正则、状态锚点选主金额、优惠算术校验、
页面特征门槛、`ExtraAmountRules` 或自动落库充分条件。
`check_text_intake.py` MUST 断言上述护栏。

#### Scenario: AI 给一行规则后即时修复

- **GIVEN** 使用者贴回一笔因新状态词而降级的原文
- **WHEN** AI 返回 `状态词 += 付款完成`，使用者粘贴到规则增补框并点「试解析」
- **THEN** 该笔状态锚点命中，若其余严格条件也满足则显示可达到自动落库门槛
- **AND** 不需要等新版本

#### Scenario: 坏规则不能放宽门槛

- **GIVEN** 覆盖层文本里试图写正则或改金额规则
- **WHEN** 规则解析运行
- **THEN** 该行作为非法行被忽略
- **AND** 主金额锚点、金额正则、算术校验与落库门槛保持默认

**理由**：B 方案的价值是「AI 生成一行词当场生效」，但一段坏文本最多允许造成降级草稿，
绝不能造成「不确定却落库」。

---

### Requirement: 自动落库置信度门槛与严格充分条件

系统 SHALL 仅在**全部**严格充分条件满足且「自动 / 仅草稿」总开关开启时自动落库：
原文未截断；页面特征数 ≥ 2；状态锚点来自受控词表；
主金额为状态锚点前最近独立负金额行且严格两位小数；
支付时间严格 `yyyy-MM-dd HH:mm:ss`；
`订单号` 标签精确等于且其后取得 `^\d{20,}$`；
收款方来源明确；账户 `(纯名, 尾号)` 在本机复合匹配唯一；
若有优惠则 `原价 = 实付 + 优惠` 整数分成立并过 `ExtraAmountRules`。
系统 SHALL 提供「自动 / 仅草稿」总开关，默认自动；关闭时所有入口只形成预填草稿。
任一条件不满足 SHALL 降级为预填草稿并提示缺失项，MUST NOT 猜值补上。
未知页面 SHALL NOT 被外推为支付宝账单详情。

#### Scenario: 六笔实测原文

- **GIVEN** 6 笔支付宝账单详情原文（含优惠、代付、商品说明混入金额、图标占位符、未映射分类）
- **WHEN** 通过 App 文本入口进入识别页
- **THEN** 每笔均能由状态锚点选出主金额，并命中订单号、时间、账户与收款方
- **AND** 两笔优惠通过整数分算术校验
- **AND** 严格充分条件满足时可自动落库

#### Scenario: 未知格式

- **GIVEN** 一段只有微信支付成功文案与 `-8.00` 的原文
- **WHEN** 识别链路运行
- **THEN** 因页面特征不足降级为草稿
- **AND** 数据库流水条数不变、账户余额不变

**理由**：开放集格式无法穷举；严格充分条件把未知格式的代价限制为「少省一步」，
守住铁律 2「账要算得准」。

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

#### Scenario: 同一笔全选分享两次

- **GIVEN** 订单号 `2026112623001455461446630585` 已自动落库
- **WHEN** 使用者再次分享同一张账单详情原文
- **THEN** `countByImportSource` 命中
- **AND** 不新增流水、不重复改变账户余额

#### Scenario: 撤销

- **GIVEN** 一笔自动落库显示「已记账」
- **WHEN** 使用者点「撤销这笔」
- **THEN** `deleteRecord` 把流水移入回收站并重算余额
- **AND** 结果摘要追加「撤销」但不包含原文

**理由**：0 次确认最需要保险丝；去重、撤销与既有事务共同把自动化的风险控制住。


---

## ADDED Requirements（第 89 批）

### Requirement: 写事务与 composition 协程隔离

自动落库、手工保存与撤销 SHALL 运行在 Activity 的 `lifecycleScope`，
MUST NOT 运行在 `LaunchedEffect` 或 `rememberCoroutineScope()` 的协程中。
结果状态 SHALL 由 Activity 级 snapshot state 持有，Compose SHALL 只读订阅。
自动落库流程 MUST 只触发一次（普通标记位，MUST NOT 用会触发重组的 state 作 effect key）。
`CancellationException` SHALL 原样抛出，MUST NOT 被 `catch (e: Exception)`
包装成「写入失败」等文案。
`check_text_intake.py` MUST 断言 LaunchedEffect 块内不得出现 `commitTextIntake`。

#### Scenario: 从系统分享进入并自动落库

- **GIVEN** 使用者开启自动开关且未开应用锁
- **WHEN** 从「全选 → 分享 → 离线账本 · 自动记账」进入
- **THEN** `lifecycleScope` 执行 `commitTextIntake` 并写入流水
- **AND** 「本次结果」页顶部显示「处理结果：INSERTED」
- **AND** 不出现 `The coroutine scope left the composition`

#### Scenario: 重组或页面切换期间写入

- **GIVEN** 自动落库事务正在执行
- **WHEN** 使用者切换页签或 Compose 发生重组
- **THEN** 事务不被取消、结果仍回写到「本次结果」页
- **AND** 不会重复触发第二次自动落库

**理由**：第 88 批把写事务放在 `LaunchedEffect` 内，并在 effect 里修改作为 key 的 state，
导致 effect 自我取消；宽泛 catch 又把 `CancellationException` 伪装成业务失败。
这是「没有入库」的直接根因。

## ADDED Requirements（第 97 批）

### Requirement: 分类按交易对方从历史推断

自动记账落库与记一笔新建态 SHALL 共用一个「按交易对方查最近分类」推断器：
同对方、同收支类型、非转账、有分类的**最近一笔**，带二级 id 与父一级展开态。
不建「对方→分类」映射表，历史 `records` 本身就是映射——用户改过一笔分类，
下笔自动跟随，零第二份状态、零同步写路径。

优先级 MUST 为：显式预填（台账模板 / 规则）> 历史推断 > 原文规则映射 > 留空。

- 推断键 MUST 先过 `CategoryInference.resolveKeys`（原样 + 唯一命中的标准全称），
  MUST NOT 把规范名当持久化主键；改规则 MUST NOT 刷历史。
- 最近一笔分类若已归档 / 停用 / 收支类型不符，MUST 顺延下一笔，全不合法才留空。
- 分类 MUST NOT 进入自动落库严格门槛：推断不到仍照常 INSERTED，不降级草稿。
- 记一笔侧 MUST NOT 覆盖编辑态、用户已手选的分类、台账模板显式预填；
  `lastCategoryId` 保留作「无对方时」兜底，不再盖过按对方推断。
- `commitTextIntake` SHALL 支持二级分类（`categoryId` 指向二级），
  不再恒等于一级 id。

#### Scenario: 同商户第二笔直接带二级

- **GIVEN** 用户把「南京福宝潮玩」那笔改成「购物 > 家具家电」
- **WHEN** 再分享同一商户的一笔支付宝原文
- **THEN** 自动落库的流水直接带该二级分类，不需进明细编辑

#### Scenario: 新商户不误填

- **GIVEN** 一笔从未记过的商户
- **WHEN** 分享原文自动落库
- **THEN** 分类留空但流水仍记上（不降级草稿），且不带任何猜测分类

#### Scenario: 记一笔手选不被覆盖

- **GIVEN** 用户在记一笔里手选了「医疗」
- **WHEN** 随后输入交易对方
- **THEN** 分类仍是「医疗」；编辑历史记录时分类完全不变

### Requirement: 对方名称补全页保持别名表零记录

分享自动记账入库的「收款方全称」SHALL 作为标准名；Firefly III 时期手输的
部分字符（标准名的真子串）SHALL 视为待补全片段。

- 新增「对方名称补全」页，挂在「数据与备份」二级（导入后的数据清洗，
  不是「怎么记一笔」的配置）。
- 补全 SHALL 是一次性 `UPDATE records SET counterparty = 标准全称`，
  **不写 `counterparty_aliases`、不留规则**；别名表可以一直是空表，
  `CounterpartyNormalizer` 降级为可选兜底，零规则时零开销。
- 片段 ≥2 字且唯一命中才预填一键补全；多命中或零命中 MUST 列出由人填标准名，
  MUST NOT 自动合并。代付人等非商户名不判标准也不判片段。
- 改别名规则 MUST NOT 刷历史；「补全」与「改规则」是两件事，不得混为一谈。
- 结果页 SHALL 提供「改分类」（一级列表直接改这笔）与「补全对方名」
  两个快捷入口，不用跳明细编辑。

#### Scenario: 补全后候选消失

- **GIVEN** 库里有 3 笔「青谷」和 1 笔「南京青谷酒店管理有限公司」
- **WHEN** 在补全页点「补全」
- **THEN** 3 笔名称改为全称、候选行消失、别名表仍为空
- **AND** 下次按该全称查历史分类推断正常

#### Scenario: 自动记账结果页一键自愈

- **GIVEN** 一笔已自动落库但分类不对
- **WHEN** 结果页点「改分类」选一级
- **THEN** 该笔分类更新，且成为该商户最近一笔，下笔推断跟随新分类



### Requirement: 微信剪贴板文本入口与半自动草稿

系统 SHALL 提供静态桌面 shortcut「剪贴板记账」（`ACTION_CLIPBOARD_INTAKE`）与
结果页「从剪贴板识别」兜底入口，使用者显式触发后 SHALL 读一次系统剪贴板文本；
MUST NOT 注册 `OnPrimaryClipChangedListener` 或任何后台剪贴板监听，
MUST NOT 为此声明任何 `uses-permission`、无障碍服务、前台服务或 `INTERNET`。
来源 SHALL 由文本内容特征判定，MUST NOT 依赖 Intent action；
含 `商户全称` + `交易单号` + 中文秒级时间 + `支付成功` 的消费凭证 SHALL 走微信消费分支，
`已存入零钱` / `已收钱` / `对方已收钱` / 仅有 `转账单号` 的资金流转原文 SHALL 只显示原文与提示、
MUST NOT 生成草稿、MUST NOT 外推为收入或转账。

微信支付凭证的金额是图片，系统全选复制不到，因此微信消费分支
`readyForAutoCommit` SHALL 恒为 `false`，MUST NOT 为覆盖渠道放宽金额门槛；
SHALL 产出可编辑预填草稿，自动带出秒级时间、商户全称、支付方式、交易单号与商品备注，
金额留空由使用者补。若原文同时给出 `原价 ￥X` 与 `优惠 ￥Y`，
SHALL 以整数分推导一个可改候选并显式标注「由原价−优惠推导，需核对」，
MUST NOT 据此自动落库、MUST NOT 写入 `discountCents`。
幂等键 SHALL 只取 `交易单号` / `转账单号` 后的纯长数字，MUST NOT 使用 `商户单号`。
分类 SHALL 沿用按交易对方从历史推断；不带尾号的支付方式 SHALL 按纯名匹配账户，
匹配不到时留空由使用者在草稿里改，MUST NOT 猜账户。
预填草稿表单 SHALL 在金额为空时仍渲染，MUST NOT 因 `amountYuan` 为空而隐藏。

#### Scenario: 微信支付凭证复制后走剪贴板入口

- **GIVEN** 使用者在微信账单详情页「全选 → 复制」，金额是图片不在可选文本中
- **WHEN** 长按 App 图标点「剪贴板记账」
- **THEN** 先过应用锁，再读一次剪贴板；页面显示来源「系统剪贴板（显式读取）」与字符数
- **AND** 形成预填草稿，带出商户全称 / 秒级时间 / 支付方式 / 交易单号 / 商品备注，金额留空
- **AND** 结果为 `DRAFT`，不写库；使用者补金额点保存后才落库

#### Scenario: 带原价与优惠但没有实付

- **GIVEN** 原文含 `原价 ￥30.00`、`优惠 支付超给利8元优惠￥8.00`，无实付金额
- **WHEN** 走剪贴板入口
- **THEN** 草稿金额显示 `22.00 元（由原价−优惠推导，需核对）`，`discountCents` 为空
- **AND** `readyForAutoCommit` 仍为 `false`，必须手工保存

#### Scenario: 资金流转原文不进解析

- **GIVEN** 原文状态为 `已存入零钱` 或 `对方已收钱`，只有 `转账单号`
- **WHEN** 走剪贴板入口
- **THEN** 不生成草稿，只显示原文与「疑似微信资金流转，不预填收支方向」提示
- **AND** 不写库、不记收入、不记转账


### Requirement: 剪贴板入口可用性与预填草稿选择器

系统 SHALL 提供独立桌面图标「剪贴板记账」（`activity-alias` 指向 `TextIntakeActivity`，
自带 `MAIN/LAUNCHER`），使用者一点即达，MUST NOT 只依赖长按主图标的静态 shortcut；
SHALL 同时在 `TextIntakeActivity` 标题行与记一笔页顶栏提供「从剪贴板识别」按钮。
三种启动 SHALL 由 `isClipboardLaunch` 统一识别，MUST NOT 依赖 Intent action 字符串区分来源。

剪贴板读取 MUST 在 Activity `onResume` 之后且应用锁解锁后执行，
`extract()` MUST NOT 在 `onCreate` 阶段读 `primaryClip`（窗口无焦点时必为空）；
SHALL 先显示「读取中」中间态，MUST NOT 闪一下「未收到文本」误导使用者；
读空时 SHALL 给出「剪贴板为空或不是文本」的明确指引。
**第 128 批翻转**：Activity 已在前台再次被唤起时 MUST NOT 唯一依赖
`onNewIntent`（部分 ROM 只把已有 `singleTask` 窗口切前，不回调它）。
`onNewIntent` 剪贴板分支 SHALL 只置 armed 状态并用 `decorView.post` 读一次，
MUST NOT 同步读剪贴板（早于窗口持焦点会读到空，把状态锁死在「未收到文本」）；
`onResume` SHALL 按「显式 armed / 首次 pending 未消费 / 新前台会话且已消费过」
三种情况统一重读，`onPause` SHALL 递增前台会话号。
一次性标记 MUST 防止同一笔被处理两次；读完 SHALL 清 `clipboardPending`。
MUST NOT 注册后台剪贴板监听、MUST NOT 每次 `onResume` 无条件重读。

预填草稿 SHALL 保留轻量表单，MUST NOT 换成完整记一笔页（会丢 `importSource + sourceId`
去重键且拖长路径）。分类 SHALL 用 `CategorySelectDialog`（含二级），
默认值 SHALL 为按交易对方从历史推断的分类，使用者可改可清空；
账户 SHALL 用 `AccountSelectDialog`，带尾号且唯一命中时预选，
不带尾号的支付方式 SHALL 留空由使用者选择，MUST NOT 猜账户。
**第 128 批翻转**：来源名与来源号 SHALL **可编辑**（原「只读」已作废）。
默认值为识别出的 `alipay` / `wechat`，允许改为自定义来源名与交易编号；
保存 SHALL 仍走 `commitTextIntake` 的 `importSource + sourceId` 去重，
MUST NOT 把整段原文写入账本。翻转理由：使用者需要补齐复制内容里缺失的字段，
以及为支付宝 / 微信之外的来源手工登记编号，而不是被只读框挡住。
`commitTextIntake` 在草稿给出明确 `accountId` 时 SHALL 直接使用该账户，
MUST NOT 再以「账户信息缺失」拦下无尾号账户；
使用者操作过分类时 SHALL 以选择器结果为准（清空即留空），
MUST NOT 再跑历史推断把清空值回填。

#### Scenario: 独立桌面图标一点即达

- **GIVEN** 使用者已在微信「全选 → 复制」
- **WHEN** 点桌面「剪贴板记账」图标（不是长按主图标）
- **THEN** 页面显示「读取中」后一次读到原文，不再出现「未收到文本」
- **AND** 形成可编辑预填草稿，不写库

#### Scenario: 零钱通无尾号账户能保存

- **GIVEN** 微信草稿的支付方式为「零钱通」，无尾号，`accountId` 初始为空
- **WHEN** 使用者补金额、点账户选择器选一张卡、点手工保存
- **THEN** 落库成功，不返回「账户信息缺失」，余额如实重算

#### Scenario: 清空分类不被推断回填

- **GIVEN** 草稿预填了按对方推断的分类
- **WHEN** 使用者点「清空」后保存
- **THEN** 该笔 `categoryId` 为空，MUST NOT 被历史推断重新填上


### Requirement: 文本特征分类、整数金额与入口可达性

系统 SHALL 在默认规则集中内置文本特征分类映射（`停车`、`车牌号` → `养车 > 停车`），
并 SHALL 允许覆盖层用 `文本分类 A = B` 增补或同名覆盖。
普通关键词 SHALL 按原文包含匹配；伪关键词「车牌号」SHALL 按车牌格式匹配
（省份简称 + 大写字母 + 5~6 位字母数字，如 `苏A777XG`）。
分类路径 SHALL 支持「一级」与「一级 > 二级」两种写法；
找不到 / 已归档 / 收支类型不符时 SHALL 跳过该规则，MUST NOT 猜近似分类。
分类优先级 SHALL 为：草稿页用户手选 > 文本特征规则 > 按交易对方历史推断 >
账单分类映射 > 留空。文本特征规则 MUST NOT 进入自动落库充分条件，
MUST NOT 放宽金额门槛，MUST NOT 修改原文金额正则 `MONEY_LINE`。

预填草稿的金额输入框 SHALL 接受整数（`12`）、一位小数（`12.5`）与两位小数（`12.50`），
MUST NOT 再强制两位小数；原文金额抽取正则 MUST 保持严格两位小数。

当主 App 已在前台时，从桌面独立图标「剪贴板记账」SHALL 仍能进入识别页。
`TextIntakeActivity` SHALL 使用 `singleTask` + 独立 `taskAffinity`，
并在 `onNewIntent` 中同时处理剪贴板启动与分享 / `PROCESS_TEXT` 启动，
MUST NOT 出现「点了没反应」或「第二次分享不刷新」。
从剪贴板 / 桌面图标进入时，系统返回键与页面上的「← 返回主账本」按钮
SHALL 回到主账本；从分享 / 文本选择菜单进入时 SHALL 保持 `finish()` 回原 App。

#### Scenario: 停车原文自动预填分类

- **GIVEN** 微信停车原文含 `苏A777XG-南京国际博览中心P1停车场`
- **WHEN** 使用者复制后点「剪贴板记账」
- **THEN** 草稿的分类选择器预填「养车 > 停车」（清单 v3 二级 id 3002）
- **AND** 使用者仍可点选择器改分类或点「清空」留空
- **AND** 该页仍是半自动草稿，不会自动写库

#### Scenario: 主 App 已打开时点桌面图标

- **GIVEN** 使用者正在主账本明细页
- **WHEN** 切到桌面点独立图标「剪贴板记账」
- **THEN** 进入识别页并显示「读取中」后读到剪贴板原文
- **AND** 点「← 返回主账本」或按系统返回键回到主账本，而不是退到桌面

#### Scenario: 整数金额可保存

- **GIVEN** 微信草稿金额留空
- **WHEN** 使用者输入 `12` 并点手工保存
- **THEN** 落库 `amountCents = 1200`，不返回「金额必须严格为两位小数」


---

### Requirement: 文本分类规则的结构化配置（第 107 批 ADDED）

第 102 批的 `文本分类 A = B` 只能手写进规则增补框，而语法只出现在复制出去的
提示词里，用户找不到入口。App SHALL 在「规则与试解析」页提供**结构化列表**：

- 列表每行 SHALL 显示关键词与目标分类路径（或「已禁用」），SHALL 支持
  **点「+ 添加」输关键词 + 用现成一级/二级分类选择器选目标**、修改、删除、恢复；
  「车牌号」SHALL 有快捷填入。列表 MUST 排在规则增补框**之前**且标题可识别。
- 配置 SHALL 单独存 `LedgerPrefs.textIntakeTextCategoryRules`，MUST NOT 与
  手写 patch 混在同一字符串。首次启动 SHALL 把旧 patch 里的「文本分类」行
  一次性收进列表并从 patch 剥离；无旧行时 SHALL 以代码基线两条为种子。
- 生效方式 SHALL 是把列表生成 `文本分类 K = V` 行追加到手写 patch 之后，
  `TextIntakeRules.withPatch` MUST 零改动；同名 key 由列表优先。
- 删除默认基线里的 key SHALL 生成 `= 留空` 软禁用并保留在列表里，
  MUST NOT 让代码默认规则复活；改掉默认 key 时同理。
- 分类路径 SHALL 为「一级 > 二级」或「一级」，MUST NOT 用第 29 批的
  「一级 / 二级」显示名（解析只按 `>` 切）。
- 设置一级菜单标题 MUST NOT 再含「文本诊断」，副标题 SHALL 点明
  「文本分类规则」入口。提示词与 `RULE_PROMPT` 五种格式保留，SHALL 补一句
  App 内可用列表添加。

零改表、零改备份 DTO、零改 CSV / 统计 SQL / 自动落库门槛，
可直接覆盖 v0.2.85。

#### Scenario: 点 + 添加一条停车场规则

- **GIVEN** 设置 → 自动记账 → 规则与试解析
- **WHEN** 点「+ 添加」，输「停车场」，在分类选择器里选「养车 > 停车」，点保存
- **THEN** 列表多一行「停车场 → 养车 > 停车」，无需手打任何规则语法
- **AND** 粘贴含「停车场」的原文试解析时分类预填命中该路径

#### Scenario: 删掉默认停车规则后不会复活

- **GIVEN** 列表里有默认「停车 → 养车 > 停车」
- **WHEN** 点该行「删除」
- **THEN** 该行变成「停车 · 已禁用」，覆盖层里生成 `文本分类 停车 = 留空`
- **AND** 含「停车」的原文 MUST NOT 再被默认规则预填成停车分类
- **AND** 点「恢复」后回到原目标

#### Scenario: 旧手写行一次性迁移

- **GIVEN** 升级前 patch 里写有 `文本分类 停车场 = 养车 > 停车` 及一行状态词增补
- **WHEN** 首次启动自动记账页
- **THEN** 该行收进结构化列表，patch 里只剩状态词增补与注释，MUST NOT 重复迁移
- **AND** 规则增补框不再出现「文本分类」字样


#### Scenario: 不关窗口再次点桌面图标（第 128 批）

- **GIVEN** 自动记账窗口仍在前台，第一笔已识别完，使用者复制了**新**文本
- **WHEN** 回到桌面再点一次「剪贴板记账」
- **THEN** 无论系统是否回调 `onNewIntent`，都 SHALL 重新读到新文本并重新识别
- **AND** 不会因 `clipboardConsumed` 残留而停在上一笔结果或「未收到文本」
- **AND** 同一份原文再点一次仍被复合唯一键去重，不重复落库

#### Scenario: 草稿页补齐自定义来源

- **GIVEN** 一段未自动落库的原文形成预填草稿
- **WHEN** 把来源名改成「京东」、补上交易编号后手工保存
- **THEN** 落库成功且带上新来源名与编号，原文仍不入库


---

### Requirement: 微信凭证原文优惠随草稿保留（第 130 批）

微信消费凭证原文同时给出「原价」与「优惠」时，系统 SHALL 以
`原价 − 优惠` 推导实付作为**可改候选**，同时 SHALL 把原文明确给出的优惠
填入 `discountCents` 随草稿保留，MUST NOT 再把 `discountCents` 硬编码为 null。
`readyForAutoCommit` SHALL 恒为 `false`（金额是图片），本条 MUST NOT 被解释为
放宽自动落库门槛。结果页与预填草稿页 SHALL 以
「账单金额（原价） / 优惠 / 实付」三行口径只读展示（第 129 批术语），
草稿页 SHALL 提供单向「清除优惠」入口，MUST NOT 新增第二个金额输入框。
使用者修改实付金额或点「清除优惠」时，系统 SHALL 丢弃 `discountCents` /
`discountYuan` / `originalYuan`，以保住 `原价 = 实付 + 优惠` 恒等式，
MUST NOT 按新实付反推优惠。落库 SHALL 仍过 `ExtraAmountRules.validate`
（第 129 批后只校验 `d > 0`），MUST NOT 改写统计口径与表结构。

#### Scenario: 话费充值带「中行财富节5元优惠」

- **GIVEN** 微信原文含 `原价 ￥15.00`、`优惠 中行财富节5元优惠￥5.00`、
  `商户全称`、`交易单号`、中文秒级时间、`支付成功`
- **WHEN** 从剪贴板进入识别页
- **THEN** 结果页与草稿页显示「账单金额（原价）15.00 / 优惠 5.00 / 实付 10.00」
- **AND** `importSource = wechat`、`discountCents = 500`、仍只到草稿
- **AND** 不改金额手工保存后，明细划线 15.00、详情页三行齐全、统计按 1000 分计
