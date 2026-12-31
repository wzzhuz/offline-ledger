# 离线账本 · 项目约定

跨所有 change 生效的通用约束。写 spec 或改代码前先读这里。

## 产品定位

**不是理财平台，不是云账本，是一台只放在自己手机里的账本。**
知道自己的资产情况、每月哪类支出多、年终收入支出与曲线变化；数据不托管给第三方，
不依赖长期开机的服务器或 NAS。

### 原始场景（照录使用者诉求）

- 市面记账软件（钱迹 / 随手记 / 鲨鱼记账等）数据存在厂商服务器，部分功能收费；
  **资产数据是高度敏感数据，不信任第三方**
- Firefly III 没有官方安卓版本，且需要服务器或 NAS 长期开机；定时开机不方便随手记，
  **时间长了就没动力了**
- 在 Firefly III 出现过「与实际余额差 1 分钱，账单太多核算太费事，
  最后直接记一笔虚拟支出让余额一致」的情况
- 希望分类支持多级（如 食品 → 食材 / 正餐 / 水果），统计既能按一级也能按二级
- **6c-1 澄清**：「导出明文是可接受的，数据掌控在自己手里就可以，
  不可接受的是市场上 app 将数据保存在他们服务器上」

### 三条铁律（任何改动不得违反）

1. **数据是你的** —— **账本数据不得默认上传到厂商服务器 / 托管给第三方，
   数据流向 MUST 由使用者控制**；关闭系统自动备份并排除数据库，
   **应用锁与数据随时可带走由使用者自行决定启用**。
   **2026-11-22 使用者显式授权**：本地数据库改为明文 Room（去 SQLCipher）。
   理由：自用 App 装在个人可信手机，威胁模型不含设备丢失 / 取证 / 物理接触；
   实测加密开库链（so 加载 + Keystore + 密钥派生）导致冷启动 1~2s，去掉后基本无感。
   红线仍是数据流向，不是本地文件是否加密；**导出 JSON 备份的口令加密 MUST NOT 倒退**。
   **隐私边界（6c-1 与 2026-11-17 两次使用者澄清）**：红线是「**默认把数据传到厂商服务器、
   且用户无法控制**」——这正是弃用钱迹 / 随手记 / 鲨鱼记账的原因；
   **不是**「Manifest 里不能出现 `INTERNET`」或「不能新增 Gradle 依赖」这类形式禁令。
   自用 App 由使用者自己决定不主动往不可信三方上传，权限（控制权）在手里即可。
   本地导出的文件是明文还是加密由使用者自行决定，明文不构成违规；
   JSON 备份已实现口令加密，属于已交付能力而非禁令，MUST NOT 倒退成明文。
   **当前状态**：App 实际仍不声明 `INTERNET`、无任何网络请求，因为现有功能不需要；
   但这一条不再是「铁律级否决理由」。将来若使用者明确要联网能力，
   SHALL 在本文件写一条显式授权（用途 / 数据流向 / 用户如何控制）后放行，
   MUST NOT 再以「零网络权限 / 零新增依赖」为由否决，也 MUST NOT 未经授权悄悄引入。
   **始终禁止**：广告 / 统计埋点 / 崩溃上报 / 远程配置 / 账号体系等
   「默认回传且用户不可控」的 SDK。
2. **账要算得准** —— 整数分、统一带符号余额、净资产 = SUM(balance)、
   余额是可重建缓存、校准不污染任何报表、全局唯一统计口径
3. **记账不能变慢** —— 10 年 2–5 万条仍要两步记完一笔；
   明细分页 + SQL 聚合，多级分类不得增加记账摩擦

有人提议**在未经使用者显式授权的情况下**加云同步、账号体系、埋点、
或把 v1.1 功能悄悄塞进 v1 时，用这三条立刻拦住。

---

## 技术栈

| 项 | 选择 |
|---|---|
| 语言 | Kotlin |
| UI | Jetpack Compose + Material Design 3（禁止 XML 布局） |
| 架构 | MVVM + Clean Architecture（UI → ViewModel → Repository → Room DAO） |
| 本地库 | Room (SQLite)，平台默认 SQLiteOpenHelper（明文，第 50 批去 SQLCipher） |
| 异步 / DI | Coroutines + StateFlow / Hilt |
| 序列化 | kotlinx.serialization（备份 DTO 与 Entity 分离） |
| 分页 / 图表 | Paging 3 / 原生 Canvas 自绘（环形图、折线、分组柱） |
| 最低版本 | Android 8.0（API 26） |
| targetSdk | **不写死**，跟随开工当年官方最新要求，编码前复核 |
| 默认本地化 | `Asia/Shanghai`、默认币种 `CNY`（可在设置页改，只影响新建账户） |
| 账户类型 | `ASSET` 资产 / `LIABILITY` 信用负债 / `PREPAID` 充值储值卡 / `INVESTMENT` 投资理财；净资产只按 `includeInTotal` 汇总，不按类型分支 |
| 默认账户 | 偏好存账户 id（不进 Room、不进备份）；记一笔与模板未指定账户时兜底 |
| 包名 | 待阶段 0 确定（建议 `com.zwz.offlineledger`） |

**版本组合**：不在设计归档阶段猜 AGP / Kotlin / Compose BOM 的具体版本号。
本仓库无本地编译环境，GitHub Actions 是唯一试错场；
具体版本组合 SHALL 在阶段 0 的 change 中查证官方文档后锁定，并写入该 change 的 `design.md`。

**依赖取舍（2026-11-17 修订）**：判断标准是「是否会默认回传数据、用户是否可控」，
不是「依赖数量」。纯 UI / 本地能力库（如第 19 批的 `reorderable`）允许引入，
新增依赖 SHALL 记录坐标、许可证与传递依赖审计。
Vico 等第三方图表库仍不引入（Compose API 跨版本变动大，三种图自绘即可）；
Coil / Glide 仍不引入（本项目无远程图片加载需求）；
**任何广告 / 埋点 / 崩溃上报 / 远程配置 SDK 始终禁止**（默认回传且用户不可控）。

**关于 Hilt**：与 `lifelog` 刻意不用 DI 框架的取舍不同，本应用存在加密 OpenHelper、
Repository、备份序列化等多个构造依赖，引入 Hilt 的收益大于成本。

---

## 已确认不做

以下功能明确砍掉或推迟，提 change 时不要重新引入：

### v1.1 分批计划（闸门保留：未标注「本批实现」的项仍不得悄悄加回）

> v1 已收口。以下每一项要进入实现，MUST 先在本表把状态改成「本批实现」，
> 并在对应 change 的 `proposal.md` 写明范围；否则视为范围蔓延。
> 这正是 `reporting-ui`「v1 范围收敛」Scenario 要求的那一步——
> 清单不删除，只按批次显式放行，闸门机制因此继续有效。

| 项 | 批次 | 状态 |
|---|---|---|
| 模板记账 | 6a | **本批实现**（`add-quick-entry-and-templates`） |
| 周期记账（房租 / 工资 / 话费 / 订阅） | 6a | **本批实现**（冷启动按日补记，不用精确闹钟） |
| 桌面 App Shortcut 直达「记一笔」 | 6a | **本批实现** |
| 预算与超支提醒 | 6b | **本批实现**（`add-budgets-and-settlements`，应用内标记，不做通知） |
| 退款 / 报销成对模型（`linkedRecordId` + `RecordType.SETTLEMENT`） | 6b | **本批实现** |
| **多币种基础**（流水币种继承 / 资产页按币种分组 / 统计页币种筛选 / 同币种转账） | **6c-1** | **本批实现**（`add-multi-currency-basics`，严格不混算、不引入汇率） |
| 跨币种混算与汇率折算 | 6c-2 | **永久不做候选**（见下「口径澄清」，需单独决策；本批明确排除） |
| **CSV 明文导出**（UTF-8 BOM / 元两位小数 / `currencyCode` 列） | **6c-2** | **本批实现**（`add-csv-export-and-import`，通过 SAF 写入用户自选位置） |
| **账单导入**（自定义极简 CSV/TSV 模板 + 事务化批量写入 + 去重） | **6c-2** | **本批实现** |
| **明细页与统计页币种口径一致性** | **6c-2** | **本批实现**（`pagedFiltered` / 日合计加可选币种条件） |
| 自动记账 | 6c-2 | **进行中**（第 87 批：零权限文本入口 + 规则覆盖层 + 严格充分条件自动落库，`text-intake-diagnosis` change 保持活跃；微信页留后续轮） |
| 小组件、通知栏磁贴 | — | **移入「永久不做」**（通知需 `POST_NOTIFICATIONS`、小组件需 Glance/RemoteViews 依赖，与零新增权限/依赖基线冲突；使用者已推迟真机验证，手感无法验） |
| 三级及以上分类 | — | **移入「永久不做」**（两级 + `rootCategoryId` 冗余已够用） |

**分批**：6a / 6b / 6c-1 已归档 / **6c-2 本轮**。
每次开子阶段只把该批项目改为「本批实现」，其余状态原样保留。

> 6c-2 是 v1.1 分批计划的收口批次。做完 CSV 导出、账单导入与
> 明细/统计币种一致性后，v1.1 清单里只剩「永久不做」与「自动记账待决策」。

### 口径澄清（6c-1，使用者明确，优先级高于此前决策理由）

> 「导出明文是可接受的，数据掌控在自己手里就可以，
> 不可接受的是市场上 app 将数据保存在他们服务器上。」

- **阶段 5「v1 不做 CSV」的结论保留**（本批不做），但其**理由被正式推翻**：
  当时写的是「CSV 是明文导出，与导出文件默认加密张力最大」，
  现在明确隐私边界是「不上传第三方」，不是「文件必须加密」。
- 因此 `backup-restore`「CSV 格式约定」与 `privacy-security`「导出文件默认加密」
  两条 Requirement 在 6c-1 用 **MODIFIED** 改写：删除「默认关闭 / 强制二次确认 /
  明文文件勿放公共目录」等以明文风险为前提的约束，删除阶段版本号绑定，
  保留「JSON 备份已加密」这一已交付能力。
- **6c-2 若要做 CSV，只需按闸门放行 + 实现，不再需要隐私评审**；
  但仍 MUST 走一次显式决策，不能悄悄加回。
- **`reporting-ui`「v1 范围收敛」不改**：它描述 v1 的历史范围，至今成立。

## 稳定版前的版本策略（使用者 6c-2 前明确，条件性暂缓）

> 原话：「暂时不用考虑升级场景，在出一个满意的稳定版本之前不会立即使用，
> 只会使用测试数据，**数据结构完全不需要考虑升级迁移**，
> **除非我说明需要考虑升级迁移**。」

**当前状态 = 稳定版前**。使用者至今未装机、不会立即使用；
即使装也只用测试数据，**不存在需要保留的旧库**，
覆盖升级路径不是当前验收范围。因此：

- 数据结构 SHALL 可按功能需要自由调整：
  允许重置 `AppDatabase version`、不再逐段追加 `Migration`、
  不保证旧备份向后兼容、`BackupSchema.CURRENT` / `MIN_SUPPORTED`
  可随实现调整，无需为「兼容 v1/v2/v3」增加代码
- **已落地的三段 Migration 与备份兼容代码保留但冻结**：
  不删除（删除反而增加改动面），也不再作为后续阶段的验收条件
- `check_transaction_annotations.py` 里「逐段 Migration / 版本递增 /
  DEFAULT 校验」的门禁在稳定版前**不再使 CI 失败**；
  `check_stat_rules.py`、金额铁律、隐私门禁不受影响
- 真机验证清单里「三段 Migration 覆盖升级」一项**移除**
- **任何阶段 MUST NOT 以「会破坏升级 / 要写 Migration / 旧备份读不了」
  为由否决数据结构调整**

**恢复条件**：使用者明确说明「需要考虑升级迁移」时，
MUST 重新启用显式 `Migration`、`MIN_SUPPORTED` 向后兼容、
`fallbackToDestructiveMigration` 禁令，并把「从旧版覆盖升级数据完好」
加回真机验证清单。**在此之前本节优先级高于 specs 里同主题 Requirement。**

**暂缓执行清单**（历史决策保留不删；6c-2 已用 1 份 MODIFIED 收口顶层条目，
其余在本节统一声明暂缓，避免十几份 MODIFIED 与规格腐烂）：

- `ledger-transactions`「显式迁移且 seed 覆盖升级场景」、
  「Migration(1→2) 显式且无破坏性迁移」
- `backup-restore`「备份 DTO 与 Entity 分离并带版本号」（旧版兼容那半句）、
  「备份信封头部稳定且带版本号」、「对账锚点随备份往返且不改信封」、
  「备份 schemaVersion 升至 2 且兼容 v1」、「升至 3 且兼容 v1 与 v2」、
  6c-1 新增的「升至 4 且兼容 v1 至 v3」
- `build-and-ci`「写方法清单与迁移静态检查扩展」、
  「迁移静态检查覆盖两段 Migration 与 ALTER TABLE」、
  「阶段 6a / 6b / 6c-1 纯 JVM 单测覆盖迁移」

> 这不是永久废除，是**条件性暂缓**；措辞 MUST NOT 写成「永远不做升级」。

### 真机体验口径（优先级最高，覆盖历史表述）

> 使用者在中国大陆，已完成第一轮真机体验并提交 7 条反馈。
> 本节列出的现行口径**优先于**历史 spec 中与之相反的表述；
> 历史文本保留用于追溯，但新会话 MUST NOT 再按旧文本实现。

| 历史表述（不再执行） | 现行口径 |
|---|---|
| 默认币种 `HKD` / 时区 `Asia/Hong_Kong` | 默认 `CNY` / `Asia/Shanghai`；设置页可改默认币种 |
| 「内置计算器键盘」、`+ - × ÷ ( ) =` | 纯数字键盘（`0-9 . ⌫ C`） |
| 「中央悬浮大号 `+` FAB」 | 底栏**内嵌** `+`，不遮挡内容；Tab 仍恰好 4 个 |
| 记一笔一屏放不下需上滑 | 备注与收款方首屏可见，分类横向单行，「更多」折叠 |
| 日期只能前一天 / 后一天 | 日历可一次选任意日期 |
| 「CSV 明文有风险」 | 明文本地文件由使用者掌控，可接受；红线是数据不上传厂商服务器 |
| 「无 `INTERNET` / 零新增依赖」是铁律 | 2026-11-17 使用者澄清：红线是「默认回传厂商且用户不可控」，不是权限与依赖的形式禁令 |
| 三段 Migration 叠加是最大风险 | 稳定版前 `version = 1`、不注册迁移；已装机包需卸载重装 |

历史 Scenario 里出现的 `HKD`（如「HKD 占比不含 CNY」「v1 备份默认 HKD」）
是多币种测试示例与备份格式兼容语义，**不代表现行默认值**。

### 阶段计划补充

| 阶段 | 内容 |
|---|---|
| 7 | 真机体验打磨：默认币种 / 时区、账户编辑期初余额、日历、收款方、紧凑布局与纯数字键盘、底栏内嵌 `+`、模板分类修复、`counterparty` 全链路 |
| 8 | 第 6 批真机反馈：记一笔统一表单网格 + 三快捷区、账户类型扩 4 类、默认账户兜底、模板自由度与顺序调整（v0.1.3） |
| 9 | 第 7 批真机反馈：备注收进「更多」、输入框 label→placeholder、日期行去标签与箭头、转账放开备注（v0.1.4） |
| 10 | 第 8 批真机反馈：对方输入框收紧 + 一键清空、账户/模板选中态改底色、账户标签可点开全量、模板说明删除、展开区合并一行（v0.1.5） |
| 11 | 第 9 批真机反馈：修复 placeholder 裁切回默认高度 + 三处字号统一、模板 6 个改两行铺开 + 「模板 ›」整行入口（v0.1.6） |
| 12 | 第 10 批真机反馈：统一各表单行高度量级（输入框 `heightIn(min=40)` / 联想项 40dp 点击区 / 模板 chip 32dp 且行间无留白，v0.1.7） |
| 收口 | 使用者「记一笔页面基本满意」→ 10 批打磨全部合并进 `specs/` 并归档；经验与踩坑沉淀为 `docs/页面优化经验与避坑指南.md`，真机未验清单由该文档 §8 继承 |
| 13 | 第 11 批：筛选面板统一网格 / 日期选择器 / 交易对方联想 / 修金额区间回填（v0.1.8，`compact-filter-sheet` 已归档） |
| 14 | 第 12 批：设置 Tab 四个管理页「TopBar 固定新增 + 惰性列表 + 紧凑行」+ 全仓选中态与输入框写法统一（v0.1.9） |
| 15 | 第 13 批：吸收 BeeCount「一卡一结论」——洞察总结卡、Top5 排行、隐私模式、分类管理分段/笔数/详情下钻（v0.2.0） |
| 16 | 第 18 批：引入 `sh.calvin.reorderable:reorderable:3.1.0` 替换自研拖拽手势层；隐私口径按使用者 2026-11-17 声明改写（依赖兼容先由 CI 验证，再逐页替换实现） |
| 17 | 第 20 批：按已验证坐标逐页接入 reorderable 3.1.0（资产页改 `LazyColumn`、分类一级、模板），删除自研手势层；二级 chips 保留 `WrapRow` + ↑↓（v0.2.5） |
| 收口（二） | 使用者 v0.2.5 装机确认「拖动排序顺畅了，达到预期效果。页面打磨的差不多了」→ 第 13–20 批全部合并进 `specs/` 并归档 `build-insights-and-category-refine`；基线 227 Requirement / 408 Scenario，进行中 change 为无；下一阶段为 **Firefly III 历史数据迁移** |

### 永久不做
- 云同步、账号体系、多账本 / 成员 / 共享账套
  - **第 91 批界定**：虚拟台账视图不属此禁令——它只是「统一前缀标签 + 独立只读视图」，
    无 `bookId`、无互斥归属、无成员共享、切换器不携带录入归属，也不改变自动记账落库位置。
    被禁止的是给 12 张表加 scope 的真多账本及其配套的云同步 / 账号体系。
- 广告、统计埋点、崩溃上报、远程配置
- **未经使用者显式授权并写明数据流向**的云同步 / 账号体系 / 远程配置
  （当前不放行不是因为「无 INTERNET」是铁律，而是现有功能不需要且尚未授权）
- 物理删除有流水的账户 / 分类（改为 `isArchived` 归档）
- `fallbackToDestructiveMigration`（**稳定版前暂缓**：尚无真实账本；
  一旦开始录入真实数据 MUST 重新启用显式 `Migration`，见上节）
- 用「记一笔虚拟支出」做余额校准（改为独立 `BalanceAdjustment`）
- 「总资产 − 总负债」作为净资产计算式
- 三级及以上分类（两级 + `rootCategoryId` 冗余已覆盖统计与下钻需求）
- 小组件与通知栏磁贴（真机手感无法验；非权限否决理由，2026-11-17 口径修订）
- 跨币种混算与汇率折算（6c-1 明确排除；若将来要做 MUST 单独决策并写明汇率来源）

---

## 编码约定

- 金额一律 `Long` 分；`BigDecimal` 只用于输入 / 展示；禁止 `Float` / `Double` 参与金额
- 所有账户统一 `balance += delta`，不按 `ASSET` / `LIABILITY` 分支
- 流水新增 / 编辑 / 删除 / 恢复 MUST 包裹在 `@Transaction` 内，事务末尾重算余额
- `rebuildAllBalances()` 是余额的唯一权威写入路径；冷启动、导入后必跑自检
- 统计口径只认唯一常量 `isStatRelevant`；DAO 只暴露命名明确的查询出口，
  禁止各页面手写裸 SQL 各自过滤
- 流水冗余 `localDate` / `yearMonth` / `rootCategoryId`，避免在 SQL 中对 `timestamp` 做函数运算
- 明细 MUST 走 Paging 3 + 范围 SQL；面向用户的统计 MUST 走 SQL 聚合，
  MUST NOT 用 `records.size`（那是已加载数，会随加载跳变）
- 列表渲染 MUST NOT 出现「每行一次全表查找」的 O(n²) 写法
- Room 迁移 MUST 写显式 `Migration(from, to)`；`onCreate` 的 seed 只对全新库生效，
  升级场景要在 `migrate()` 里补预置数据
- `debug.keystore` 提交进仓库，保证 CI 每次编译签名一致（否则装不上、数据全丢）
- Release 构建会跑 `lintVital`，debug 不跑；早期就手动跑一次 release，别等发版才炸
- 用 Python 拼接 Kotlin 源码后 MUST 运行 `scripts/check_kotlin_strings.py`
  （`\n` 被提前转义成真实换行，已犯过两次）
- 改动涉及技术选型 / 功能增删时 MUST 运行 `scripts/check_docs_consistency.py`

---

## 构建与发布

- `build.yml`（push 全分支触发、六个静态检查、单测、debug APK + release lintVital）
  在阶段 0 建立；`release.yml`（手动触发、`workflow_dispatch`）在出包阶段建立
- 出包阶段 SHALL 默认开启 R8（`minify` 输入默认 `on`），
  Gradle 侧 `-PminifyRelease` 默认 `false`，日常 `build.yml` 行为不变
- 坚果云 WebDAV 上传发生在 GitHub runner 上，传的是**安装包**不是账本数据；
  App 当前不声明 `INTERNET`（无需），但不再作为铁律级否决理由，见三条铁律 1
- `build.yml` 的 push 触发 MUST 覆盖所有分支（`branches: ['**']`）。
  曾写成 `[main, master, 'feature/**']`，`fix/` 分支推送后 Actions 静默不跑，
  极易被误读成「已编译通过」
- 依赖源配阿里云 Maven 镜像 / 清华 Android SDK 镜像
- `permissions:` 块会覆盖全部默认值，只写 `contents: write` 会让 `actions` 变成 `none`，
  导致 `upload-artifact` 失败；需同时写 `actions: write`
- `upload-artifact@v4` 同名冲突，需显式 `overwrite: true`

---

## 分阶段计划（来自规格书 v2）

| 阶段 | 内容 |
|---|---|
| 0 | Gradle 依赖与包结构、Manifest 隐私基线、金额 / 日期 / 币种基础类型、备份 DTO 与 `schemaVersion` |
| 1 | Room 全部 Entity / DAO / Callback / 索引 / Migration、Repository 事务 + 重算 + 自检、两级分类解析、**最小 JSON 导出**、单元测试 |
| 2 | 计算器键盘「记一笔」、两级分类快选、明细首页 + Paging、搜索筛选、回收站恢复 |
| 3 | 净资产看板、账户详情、余额调整记录、对账流程（阈值 / 锚点 / 金额反查 / 疑似标记） |
| 4 | 一级 / 二级环形图 + 下钻、月度趋势、年度双线、合计一致性校验 |
| 5 | 完整备份与设置（加密导入导出、应用锁、分类管理、账本健康、偏好）；**CSV 当时按「明文风险」判 v1 不做，该理由已于 6c-1 被使用者推翻，结论保留但依据改为批次顺序** |
| 6a | 模板 + 周期记账 + 桌面快捷方式（本轮，首次 `Migration(1→2)`） |
| 6b | 预算与超支提醒、退款 / 报销成对模型（**本轮**，`Migration(2→3)`） |
| 6c-1 | 多币种基础（**已归档**，严格不混算） |
| 6c-2 | **CSV 明文导出 / 账单导入 / 明细与统计币种口径一致性（本轮）**；
| | **稳定版前不考虑升级迁移**（使用者明确，条件性暂缓） |

**v1（阶段 0–5）已全部完成并归档**；出包阶段单独提 change，不属于 v1 功能范围。
**阶段 6 按上表分 6a / 6b / 6c-1 / 6c-2 四批**，每批 MUST 先显式放行闸门再动代码。

**每阶段结束必须能编译运行并跑一遍导出备份**，禁止一次性摊开全部页面。

---

## 参考文档分工

| 内容 | 位置 | 是否会腐化 |
|---|---|---|
| 系统当前行为 | `openspec/specs/` | 会，但归档流程强制同步 |
| 某次变更为什么这么做 | `openspec/changes/archive/*/design.md` | **不会**，历史记录写完即定型 |
| 长期稳定约束 | 本文件 `openspec/project.md` | 低频变更 |
| 架构全貌（30 秒速览） | `README.md` | 会，但短，容易发现 |
| 设计规格书 v2 原文 | `docs/设计规格书_v2.md` | **历史快照，不维护**；冲突以 specs 为准 |
| 页面优化经验 / 避坑清单 / 检查清单 | `docs/页面优化经验与避坑指南.md` | **活文档，MUST 持续更新**；改页面前必读，见 `AGENTS.md` |

> 不在 `docs/` 写**技术决策 / 系统当前行为**（那是 `specs/` 的职责）。
> `docs/页面优化经验与避坑指南.md` 是唯一例外：它只放过程经验、症状→根因→解法、> 可复用检查清单与未验清单继承，不放「系统现在是什么样」，因此不构成双轨。
> 早期「spec + docs 双轨」曾出现
> 「文档写着不用 Room 而代码早已迁移」持续数个版本无人发现：
> 同一件事有两个地方可写，就没有任何机制保证同步。

## 阶段计划补录（第 22 批，2026-11-17）

- v0.2.6：新增 Firefly III 6.6.x `transactions.csv` 一次性迁移（CSV 路线，
  API 直连留作可选二期）。零表结构、零新增依赖、零权限，覆盖安装即可。
- 已归档 change 累计 15 个；本批新建 `import-firefly-iii-csv`（进行中）。
- 隐私红线按 2026-11-17 使用者声明：**默认把账本数据回传厂商服务器且用户无法控制**，
  判断标准是数据流向与用户控制方式，不是权限与依赖数量。


## 阶段计划补录（第 23 批，2026-11-18）

- v0.2.7（实测 commit `2e6b227cfd5f` / CI `44221209264` / release `44222024298`）：导入闭环 + 数据库级幂等（`importSource` / `sourceId` 复合唯一索引，
  `AppDatabase.version = 2`、无 Migration）+ 统计图表增强（净结余 / 多年 / 稳定色板 /
  横屏 insets）+ 跨来源疑似匹配预览。
- **本批必须卸载重装**：库内已有 Firefly III 真实迁移数据，覆盖安装会因无 Migration
  开库失败；卸载前 MUST 先导出 CSV 或加密备份，重装后用「导入账单」重建。
- `import-firefly-iii-csv` 仍进行中（第 22 + 23 批），未归档；基线 227 Req / 408 Scenario 不变。
- 隐私红线仍按 2026-11-17 声明：判断标准是「会不会默认回传、用户能否控制」，
  不是 Manifest 里有没有 `INTERNET` 或依赖数量。

| 26 | 第 26 批：归档 Firefly III 导入（第 22–25 批）；统计页分类下钻跳明细带筛选、年度趋势关键点简化值与图下汇总、导入备注原样 + 来源字段（v0.2.10） |


## 阶段计划补录（第 27 批，2026-11-18）

- v0.2.11：统计页分类下钻补齐「条件值 + 只读展示名 + 面板维度 + 三维入口」
  四层契约；环形图图例可点与色相分明的稳定色板；排行一级内联展开二级、
  分类 / 收款方 / 账户三维均可跳明细。零表结构（v2 不变）→ 覆盖安装即可。
- 第 26 批实测回填：`d9e9dc28d903` / CI `44253403111` / release `44254405887`；
  上批遗留 `diag.yml` / `diag/unit.log` 本批交付前清理。
- `polish-stats-and-import-metadata` 仍进行中（第 26+27 批），未归档；
  当前主 spec 基线 233 条 Requirement / 422 个 Scenario（第 22–25 批归档后），本 change 归档时再增 1 条 ADDED。

- 第 27 批实测：代码 `73e8a19818d0` / CI `44260916347` success / release `44261811015` success；
  制品 `release-v0.2.11` 12,320,054 B、`mapping-v0.2.11` 3,672,588 B、`metrics` 272 B。


## 第 30 批：预置数据与数据库版本 3（2026-11-18）

- `AppDatabase.version = 3`：新增 `categories.enabled`、`accounts.cardLast4`、`counterparty_aliases` 表。
  `Migrations.ALL` 仍为空；按使用者重申的测试阶段口径，**必须卸载重装，装前先导出**。
- 预制账户行删除，首启零账户；账户由只读快捷模板创建，月付类归信用负债。
- 分类清单唯一可替换来源是 `app/src/main/assets/default_categories.json`；`SeedData` 为同构 fallback，
  `SeedCatalogTest` 逐行断言一致。停用只在录入侧隐藏，统计与导出仍读全量。
- 商户别名归一只在导入落库前生效，不改 `records` 主表、不引入网络行为或新权限。
- 隐私口径不变：不默认回传、数据流向由使用者控制；本次没有新增网络权限或联网依赖。


## 第 36 批（v0.2.18）：规则 2.0 与分类迁移映射表

**根因**：一期「即时批量规整」只有 AND 条件、单一固定目标值、规则用完即弃，
无法表达「旧分类 A/B/C 或对方关键词散乱记录一次圈出」与「20 组旧分类一次映射到新分类」。
Firefly III 的规则是「条件组 + 动作组 + 规则组有序 + strict/非 strict + 对历史回溯应用」，
本批借其模型，不引触发器自动跑 / 表达式引擎 / 标签体系 / stop processing。

**实现取舍（与门禁描述的一处偏差，如实登记）**：门禁写「规则四表」，
实作收敛为 `rule_groups` + `rule_definitions` **两张表**，条件与动作序列化为 JSON 列、零外键。
理由：四种操作符各建表会把恢复链路的 FK 拓扑序再拉长一层，v0.2.16 刚修完 1811，
不为结构纯度再冒一次风险；能力范围（可保存、有序、AND/OR、取反、多动作、回溯）不缩水。

| 项 | 落地 |
|---|---|
| 纯 JVM 内核 | `RuleModels.kt` / `RuleEngine.kt`：ALL/ANY、negate、七种操作符（含正则、为空、不等于）、多动作、组内 sortOrder 有序、`changeset` 逐字段撤销 |
| 分类迁移 | `CategoryMigration` + `migrationReport`（每组命中数 / 冲突组 / 未命中）+ 首次命中优先，与规则组共用同一 `applyBulkTargets` 写路径 |
| 持久化 | `AppDatabase.version = 4`，两张表零外键；恢复按 groups → definitions 顺序插入，纳入 `defer_foreign_keys` / `foreign_key_check` 同一事务 |
| 备份 | `BackupPayload.ruleGroups` 带默认值，旧备份缺键解析为空列表；导出与自动快照自动带上规则 |
| UI | 设置页按钮文案精简为「从 CSV 重建」并给同排按钮 `maxLines = 1`；「批量规整」页新增「规则与分类迁移」弹层，预览 → 单事务 → 末尾重算 → 一键撤销 |
| 不做 | 导入后自动触发（触发器默认关）、规则组嵌套、表达式引擎、标签/预算联动、stop processing |

**测试**：`RuleEngineTest` 6 条（ANY/ALL/取反/组顺序/映射命中与冲突/撤销还原）、
`RuleBackupRoundTripTest` 2 条（规则随备份往返、旧备份缺键仍可解析）。
门禁里写的「恢复 androidTest」未做：CI 无模拟器不跑 androidTest，
改为纯 JVM 备份往返单测覆盖 DTO 层，恢复链路仍待真机「导出→清数据→重装恢复」复核。

**`version = 4` → 必须卸载重装、装之前先导出**；v0.2.17 覆盖安装会开库失败。

## 第 37 批（v0.2.19）：规则编辑器三段式

UI 从固定槽位表单改为动态行编辑器：字段 ▾ + 操作符 ▾ + 按类型分派的值控件
（分类 / 账户弹窗含停用归档、对方 / 备注走 DAO 限量联想），规则头带标题，
条件可增删并支持 ALL/ANY 与取反，动作可叠多个。独立「分类迁移映射表」入口
降级为编辑器内「批量录入」，一次生成 N 条普通规则，共用 `RuleEngine` 与
`applyBulkTargets` 的预览 → 单事务 → 末尾重算 → 撤销链路；删入口不删已存规则。

参照 Firefly III 截图时的取舍：不照抄「字段+操作符」超长单选与桌面四列表格；
FF3 `description` = 本项目「交易对方」、`notes` = 「备注」，因此零改表；
「设置目标账户」映射为「交易对方改为」。安全护栏：空关键词 / 空 ID / 空区间
直接不命中，保存前校验至少一条有效条件，避免默认空行清空全库分类。

**不做**：规则组嵌套、表达式引擎、标签 / 预算联动、stop processing、导入后自动触发。
**`AppDatabase.version = 4` 未变 → v0.2.18 上覆盖安装即可，不用卸载。**

## 第 43 批（v0.2.25）

- 使用者实测：从 Firefly III 导入的数据丢失 `description`（对方被写成「虚拟-不记录」，备注另有信息，结果不知道这笔干嘛）。
- 按 1-A / 2-A' / 3-A：加独立 `description` 列（`version = 5`），打通 FF3 导入、自有 CSV、加密备份/自动快照、记一笔、明细行主标题、筛选与规则字段；明细主标题动态回退（有描述用描述、空着用交易对方）。
- 先归档 `data-safety-and-bulk-rules` 与 `preset-data-and-counterparty`，再新建 `ff3-description-field`，决策史不混。

## 第 44 批（v0.2.26）

- 使用者实测：统计页跳转明细不带时间；转账编辑的冷门 / 归档账户显示不对。
- 按 1-A / 2-A / 3-A：新建 `detail-filter-and-transfer-edit`，`StatsDrillRange` 单一出口给三类共 7 个下钻入口带周期；账户快捷候选合并当前选中项、归档可见、已删除拦截。
- 零改表（`AppDatabase.version = 5` 未变）→ v0.2.25 上覆盖安装即可，不用卸载。
- `ff3-description-field` 保持进行中，待 description 真机验收后再归档。


## 第 45 批（v0.2.27）：默认周期视图 / 编辑态置顶 / 交易详情页

- 无筛选按当前月 / 年（顶部可切），有筛选无时间段看全部时间；统计下钻带周期不回退。
- 编辑态账户与交易对方当前值置顶，按 id 精确回填与已删除拦截不回退。
- 点击记录直接进只读详情页，锁切编辑、删除 / 报销一步到位，不新增 NavHost 路由。
- 零改表（`version = 5` 不变）→ 覆盖安装；change `detail-scope-and-record-page` 进行中。

### 第 45 批实测
commit `657ac195d74f` / CI `44661745120` / release `44662596613`（坚果云 success）/
制品 `offline-ledger-release-v0.2.27` 12,405,979 B。零改表 → 覆盖安装。

## 第 46 批（v0.2.28）：切月即刷新 / chip 同行 / 系统返回消费

- 使用者实测：切月后提示「该月记录尚未加载，继续下滑后再点一次」且列表不刷新；月 / 年切换独占一行；详情页不支持全面屏左滑返回，直接退出 App。
- 根因：`locateMonth()` 只写 `_anchorMonth` / `_overview`，漏写 `_filter.yearMonth` → `periodBounds()` 永远按初始月；详情页是 `actionRow` 二级页、没挂 `BackHandler`。
- 按 1-A / 2-A：切月写回 `yearMonth` + `revision` 触发 Pager 重查，锚点在分页数据到达后定位，删 Snackbar 兜底；月 / 年 `FilterChip` 并入标题 Row；`BackHandler` 消费系统返回，`closeDetail` 单一出口。
- 新增 `DetailMonthSwitchTest` 5 条纯 JVM 单测（月 / 年切月周期重算、跨月模式不夹击、显式范围优先、筛选条件不丢）；不新增 SQL 出口、不动统计口径。
- 零改表（`AppDatabase.version = 5` 未变）→ v0.2.27 上覆盖安装即可，不用卸载。
- 挂账未动：`ff3-description-field`、`detail-filter-and-transfer-edit`、`detail-scope-and-record-page` 三个 change 仍进行中；活文档 §1 事故登记仍待补齐全。

### 第 46 批实测
commit `8a10edf368b6` / push CI `44686081288` success 17/17 / release `44687082430` success（坚果云 success）/ 制品 `offline-ledger-release-v0.2.28` 12408292 B。并发 run `44687435727` 已 cancel，保留 `44687082430`。零改表 → 覆盖安装。

## 第 47 批（v0.2.29）：统计下钻后顶部月概览语义收敛

- 使用者实测：明细页停 11 月、统计页看 10 月下钻后列表是 10 月，但顶部支出 / 结余仍是 11 月，也不是筛选后统计。
- 按 1-A / 2-A：`RecordFilter.showMonthOverview()` 单一出口，仅「无筛选 + 月粒度 + 单月窄视图」显示月概览；年粒度 / 全部时间 / 显式范围 / 统计下钻 / 任意筛选条件一律隐藏数字，只留 `timeSummary()` 范围说明 + 筛选入口。
- 跨范围态日头不显示错月 / 0 值合计；不新增按范围聚合查询、不动统计口径唯一出口。
- 新增 `DetailOverviewVisibilityTest` 7 条纯 JVM 单测；spec 新增 Requirement、design 第 47 批、活文档 §7.29 / §8。
- 零改表（`AppDatabase.version = 5` 未变）→ v0.2.28 上覆盖安装即可，不用卸载。
- 挂账未动：`ff3-description-field`、`detail-filter-and-transfer-edit`、`detail-scope-and-record-page` 三个 change 仍进行中；活文档 §1 事故登记仍待补齐全。

### 第 47 批实测
首轮代码 `1f007364f2b4` / CI `44693391892` failure（单测构造顺序写错），修复 `d24c46e2ba8c` / push CI `44694256046` success 17/17 / release `44695050909` success（坚果云 success）/ 制品 `offline-ledger-release-v0.2.29` 12409171 B。并发 run `44695407402` 已 cancel，保留 `44695050909`。零改表 → 覆盖安装。

## 第 48 批（v0.2.30）：明细页单一周期源

- 使用者实测：统计页从 10 月跳转后表头 / 年月切换仍是 11 月；× 掉筛选后表头 11 月、列表 10 月结果。
- 按 1-A′ / 2-A：`RecordFilter` 新增 `displayYearMonth()` / `displayGranularity()` / `displayPeriodLabel()`，表头、年月选择器、左右箭头、`reload()`、`timeSummary()`、`showMonthOverview()` 全读单一派生；`relocateToMonth()` 下钻态切月换范围保留其余筛选，`cleared()` 清空回默认当前月并递增 revision 触发重查。
- 未隐藏年月选择：保留下钻态直接翻月能力；统计下钻月 / 年 / 多年三类周期表头同步。
- 新增 `DetailDisplayPeriodTest` 8 条纯 JVM 单测；spec 新增 Requirement、design 第 48 批、活文档 §7.30 / §8。
- 零改表（`AppDatabase.version = 5` 未变）→ v0.2.29 上覆盖安装即可，不用卸载。
- 挂账未动：`ff3-description-field`、`detail-filter-and-transfer-edit`、`detail-scope-and-record-page` 三个 change 仍进行中；活文档 §1 事故登记仍待补齐全。

### 第 48 批实测
代码 `2142fe15ad8f` / push CI `44701739996` **success** 17/17 / release `44703074178` **success**（坚果云 success）/ 制品 `offline-ledger-release-v0.2.30` 12410678 B。零改表 → 覆盖安装。

## 第 49 批（v0.2.31）：冷启动明细首屏感知优先

- 使用者实测：R8 0.2.30 / 约 2000 条测试数据 / 无应用锁，杀进程冷启动到明细列表出现 1~2s，**界面框架已出、列表空着**；切月份 / 统计页 / 资产页 / 记一笔均几乎无感；5 次杀进程冷启动「基本都是 1~2s」。
- 根因收敛：切页无感排除「SQL 聚合」与「SQLCipher 页级加解密」；5 次稳定排除「ART 自然攒 profile 下次变快」。嫌疑落在每次启动必付的串行链（so 加载 / Keystore / SQLCipher 开库派生 / Hilt 图 / Room open / 首屏 Paging），**加密项与非加密项未打点前不定案**。
- 按 1-A / 2-A / 3-A：新建 change `optimize-cold-start-first-frame`（**仍进行中，未归档**）。采用**感知优先、零破坏**：`noBackupFilesDir` 存一次性启动快照（最多 60 行）→ 冷启动先渲染 → 真实 Paging 并行 → `Loading→NotLoading` 后原子换源 → 换源即销毁并覆写；判废 / 失败 / 超 3s 回退骨架。
- 一致性：不查库校验、不做长期第二数据源；作废挂 `LedgerRepository` 的 Room `InvalidationTracker.Observer`（11 张表，覆盖全部写事务与元数据写），MUST NOT 只挂三个上层刷新出口；快照不进任何导出 / 快照 / CSV / 备份 DTO，不绕应用锁。
- 配套：五点 `StartupTrace`（release 默认关闭，测完再决定是否追加 Baseline Profile）、`applyDueRules` 挪到首屏换源后、去重 `refreshMonthCounts`、备份规则补 `domain="file"` 排除、检查脚本与 proguard 同步、11 条纯 JVM 单测。
- **铁律 1 重读结论**：红线是「数据不默认上传厂商服务器且用户不可控」，本地加密不是红线；但本批**保留 SQLCipher / Keystore 不动**，A（去加密）/ B（跳 KDF）本轮不实施。将来若调整须独立 change 改本文件 + 3 条 spec。
- 零改表（`AppDatabase.version = 5` 未变）→ v0.2.30 上**覆盖安装即可，不用卸载**；不丢数据。
- 挂账未动：`ff3-description-field`、`detail-filter-and-transfer-edit`、`detail-scope-and-record-page` 三个 change 仍进行中；本批新增第 4 个进行中 change。

### 第 49 批实测
代码 `f9fca48ea153` / push CI `44977573597` **success**（六静态检查 + 单测 + debug APK + release lintVital 全绿）/ release `44978260845` **success**（坚果云 success，已建 tag `v0.2.31`）/ 制品 `offline-ledger-release-v0.2.31` 12,421,988 B、`offline-ledger-mapping-v0.2.31` 3,843,271 B、metrics 269 B。
**CI 全绿 ≠ 真机通过**：首帧 < 200ms、换源无空帧、写后缓存退场、应用锁边界、R8 快照反序列化、五点打点分段结论全部列为真机待验（活文档 §8 第 49 批继承与新增待验）。

## 第 50 批（v0.2.33）：去 SQLCipher 明文库合入 main，废弃第 49 批缓存方案

- **实验定案**：分支 `experiment/plaintext-db`（从 v0.2.30 基线 `6f85c8318bda` 拉，只去加密、不带缓存、不带第 49 批任何改动，HEAD `227e1d2abf16`），R8 包 `offline-ledger-release-v0.2.31.1` 2,542,416 B。使用者真机实测「效果非常好，基本无感就加载出来了」，且顶部支出 / 结余 / 每日金额也一起立刻出来。
  → 1~2s 整段落在**加密开库链**（so 加载 + Keystore + SQLCipher 密钥派生），不是 Hilt / JIT / 查询；第 49 批「最可疑但未定案」至此定案。实验包比正式包小约 10 MB，即 SQLCipher 的 .so。
- **合入方式**：实验分支基线是 v0.2.30，main 已前进 3 个 commit，**不 merge**；在 main HEAD `b450d6f9c633` 上构造新 tree 单次 commit（parent 保持 main HEAD，历史全留）。内容 = v0.2.30 代码底 + 去加密 − 第 49 批全部改动 + 规格修订。
- **代码**：删 `sqlcipher-android:4.5.6@aar`、`System.loadLibrary`、`SupportOpenHelperFactory`、`DatabaseKeyManager.kt` 与 Keystore 取口令；Room 走平台默认 SQLiteOpenHelper。库名 `offline_ledger.db` 与 `version = 5` **不变**（改库名会让备份排除规则失效）。五点 `StartupTrace` 保留但 `ENABLED = false` 并适配明文链路；导出加密 `SecureBackupCodec`、应用锁、备份排除规则、`FLAG_SECURE` 全部不动。
- **缓存方案废弃**：删除 `data/startup/` 4 文件 + `StartupSnapshotTest.kt`；`DetailScreen` / `DetailViewModel` / `LedgerApp` / `LedgerRepository` / `AppDatabase` / `RecordPagingSource` / 两个备份规则 / `check_manifest_privacy.py` / proguard 全部回退到第 48 批状态；**整个 `openspec/changes/optimize-cold-start-first-frame/` 目录删除**（方案废弃、delta 从未合并，留着会误导「新会话只读这一份即可还原全貌」）。历史仍可由 git 追溯，第 49 批经验留在活文档 §7.31 作为留痕。
- **规格修订（正式采纳 A 方案）**：铁律 1 落地描述按使用者确认措辞改写并留显式授权；技术栈表本地库行改明文；`privacy-security/spec.md` 3 条加密 Requirement（「本地数据库加密」「数据库以 SQLCipher 加密打开」「数据库口令由 Android Keystore 保护」）改写为明文边界，L「FLAG_SECURE 与 PIN hash 边界明确」文案同步；保留「隐私边界是数据不离开设备而非文件必须加密」作为依据。**导出 JSON 备份口令加密 MUST NOT 倒退**。
- **破坏性**：旧 `offline_ledger.db` 是加密的，明文 Room 打不开 → **装前 MUST 先导出加密备份 → 卸载 → 安装 → 导入重建**，覆盖安装会崩。零改表、数据可完整重建。
- **版本号**：跳过 `0.2.32`（feature/quick-tile-screen-capture 分支已有同名制品 `offline-ledger-release-v0.2.32` 32,159,121 B，按活文档 §1「禁止同名覆盖」顺延），用 `0.2.33`。
- 挂账未动：`ff3-description-field`、`detail-filter-and-transfer-edit`、`detail-scope-and-record-page` 三个 change 仍进行中；本批不新建 change（取舍与威胁模型已在前两轮论证并实测验证）。

### 第 50 批实测
代码 `d5cb49cbd77e`（parent `b450d6f9c633`，main HEAD） / push CI `45016703228` **success**（六静态检查 + 单测 + debug APK + release lintVital 全绿）/ release `45016754039` **success**（坚果云 success，已建 tag `v0.2.33`）/ 制品 `offline-ledger-release-v0.2.33` 2,541,509 B、`offline-ledger-mapping-v0.2.33` 3,799,683 B、metrics 270 B。
实验分支 `experiment/plaintext-db` 保留供对照（HEAD `227e1d2abf16`），**未合并、未删除**。
**BREAKING 装包顺序 MUST 实测**：导出加密备份 → 卸载 → 安装 v0.2.33 → 导入重建；沙盒无法验证，CI 全绿不得替代（活文档 §1）。

## 第 51 批（v0.2.34）：预制分类 v2 重构（宽一级 / 细二级 / ID 显式规则）

- **起因**：使用者认为预制分类不合理——一级过细且维度混杂（三餐按内容、养车按对象、人情按用途），「三餐」更接近二级。取主流「一级看结构（6~9 个、少而稳）、二级看原因」原则 ；钱迹官方统计里「三餐」恰是一级，但本轮按其二级思路 + 主流宽一级原则，不照抄。
- **清单 v2**（`default_categories.json` version 4，106 行 = 一级 15 + 二级 91；启用 47 / 停用扩展 59）：支出一级 `餐饮 / 交通 / 养车 / 居住 / 购物 / 医疗 / 学习娱乐 / 宠物 / 人情社交 / 其他`，默认启用 7 个（含**养车**，使用者要求独立看成本）；收入一级 `工资 / 奖金 / 兼职 / 理财收益 / 其他收入`。「三餐」概念降为 `餐饮 / 正餐`，与外卖 / 聚餐 / 买菜做饭并列，不再往下挂层级。扩展二级（零食、水果、话费、美妆、长途交通等）`enabled=false`，在分类管理按需启用；停用一级下二级同步停用。

- **清单 v3（第 90 批）**：`default_categories.json` version 5，114 行 = 一级 16 + 二级 98（启用 61 / 停用 53）。新增支出一级「日常」(11)，收口「居住 = 房子成本 / 日常 = 人的周期性服务 / 购物 = 实物」三段边界；话费 4007→11002、保洁搬家 4011→11004「家政保洁」、家具家电 4009→5009；5004「家居」改名「家居家纺」；宠物(8)与 7 个二级改默认启用；补齐理发美容、快递邮寄、洗衣护理、上门维修、生活杂费、绿植鲜花、商业保险。Tabler 图标由 90 增至 92（新增 scissors / flower，同 v3.34.0 MIT）。**必须卸载重装、不导旧备份**：`SeedCallback.onCreate` 只对全新库生效，旧备份会整表覆盖回 v2 分类，且旧 `categoryId` 在 v3 无对应行。
- **ID 规则显式化**：一级支出 1..10、收入 30..34，预留 11..29 / 35..99；二级 = `parentId × 1000 + 序号(1..999)`（1001..34004）。ID 无语义、树关系只看 `parentId`，统计走 `rootCategoryId`。旧隐式规则「父×100」每父最多 99 个二级、父 1 第 101 个会撞父 2 第 1 个，已修。手工新建 / 导入新建走 AUTOINCREMENT 从 `max+1`，不按段位。
- **两个确认题的结论**：① ID 数值对查询效率零影响（主键 B-tree / HashMap / GROUP BY 均与数值无关），抬高 AUTOINCREMENT 起点无实质开销；② 备份自带完整分类表且 `importBackup` 整表替换，**ID 怎么编都不用重写备份代码**；「ID 不动」只适用于「已有数据的库上原地改清单」，使用者已定全新安装、测试数据舍弃，该约束消失。
- **ID 空洞与误删**（使用者追问后核实）：外部导入分类大多挂流水 → `deleteCategory` 只归档、几乎不产生空洞；AUTOINCREMENT「永不重用」正是引用不破的保证，**明确不回填并写进 spec**。误删预制分类确实不可逆（onCreate 只种一次、无恢复默认入口、restoreCategory 对已删行影响 0 行、弹窗无警告）→ 采用 B 方案：新增纯 JVM `CategoryDeletionPolicy.shouldArchive`，预制一律转归档；弹窗补警告；归档区显示改经 `CategoryDisplay.resolve` 带父级前缀。预制 id 集合取 `SeedData.presetIds`（由一致性单测保证与随包 JSON 同步），零 Context、零 DI、零表结构变更。
- **文档债顺手修**：`ledger-transactions` 的 `version SHALL 为 3` → 5；`category-stats` 的「预置资产账户」→ 零账户、停用 Scenario 示例养车 → 宠物、A 方案「人情」→「人情社交」；CSV 往返测试 `三餐,外卖` → `餐饮,外卖`。
- **登记未修**：归档列表平铺累积、重复导入会造同名重复项（导入查重排除了归档行），列为后续独立议题，本轮不动。
- **装包**：`SeedCallback.onCreate` 只对全新库生效 → **全新安装、测试数据重造、不导 v0.2.33 及更早备份**（导入旧备份会把旧分类表整表覆盖回来，新清单不生效）。零改表、`version=5` 不变、`Migrations.ALL` 仍为空。
- **挂账未动**：`ff3-description-field`、`detail-filter-and-transfer-edit`、`detail-scope-and-record-page` 三个 change 仍进行中。本批按「改变系统行为 + 改 spec」新建 change `restructure-preset-categories`。

### 第 51 批实测
代码 `ca4c80f0db29`（parent `85c7e0ce84a9`，main HEAD）→ push CI `45109206812` **六静态检查 / 单测 / debug APK 编译 / release lintVital 全部 success，仅「上传 Debug APK」失败**（attempt 1 与 rerun attempt 2 均如此）。该失败与本批改动无关：库内累积 209 个 Actions artifacts（单页约 1.26 GB），疑似存储配额耗尽，`build.yml` 该步骤已设 `overwrite: true`、`retention-days: 7`，仍上传失败。
release `45109513641` **success**（坚果云 success，已建 tag `v0.2.34`）/ GitHub Release 附件 `offline-ledger-v0.2.34-release-ca4c80f0.apk` 3,039,702 B；Actions artifacts 因同类上传失败未生成（该步骤 `continue-on-error`，不影响打 tag、Release 附件与坚果云）。
**装包**：全新安装、测试数据重造、**不导 v0.2.33 及更早备份**（导入旧备份会把旧分类表整表覆盖回来，新清单不生效）。沙盒无真机，分类候选 / 停用项启用 / 归档恢复 / 弹窗观感 MUST 真机验（§8），CI 全绿不得替代（§1）。
**后续运维**：给 `cleanup-artifacts.sh` 补 `offline-ledger-debug-apk` 的清理 pattern 或手工清理历史产物，否则 push CI 会持续红在 artifact 上传步骤；本批不擅自删仓库产物、不改 workflow。

## 第 52 批（v0.2.35）：停用语义收窄 + 分类全量选择器 + 一级直记

- **起因**：第 51 批把 59 个扩展项设为 `enabled=false`，但旧语义「停用 = 录入侧不可见」让 `RecordEditorViewModel.load()` 在数据源就 `filter { it.enabled }`，连「选择更多」都选不到。使用者要求：默认快捷栏只展示启用项，停用项可像「选择更多账户」那样点「分类」进入更多，**不要用下拉框**，尽可能方便选择；并指出「就按xx记」是多余确认、点一级本就该按一级记、选错二级再点一级应回到一级。
- **停用语义收窄（改 spec）**：从「录入侧不可见」改为「默认快捷栏不展示，全量选择器 / 筛选面板仍可选」。数据源改回全量 `categoryDao.all()`，过滤下沉到 UI；统计 / 排行 / 历史 / CSV / 加密备份读全量不变。筛选面板按使用者确认**同步修改**：三处分类选项去掉 `enabled` 过滤，停用项加「（停用）」角标，归档项仍不进选择器；因筛选面板第 27 批已有带搜索的全量弹层，不再新增「更多」按钮或 chip。
- **纯 JVM 出口** `core/CategoryQuickCandidates.kt`（7 个单测）：`visibleRoots / visibleChildren` 只列启用且未归档项，但**当前选中项所属一级与该二级 MUST 追加**——否则编辑引用停用分类的历史流水时一排候选没一个亮（`save()` 查全量校验其实保存不会失败，只是视觉误导）。`pickerGroups` 含停用一级 / 二级、不含归档；`searchHits` 跨组平铺，二级 label 带「一级 / 二级」全名。
- **「分类 ›」全量选择器（B 方案）**：`FormRow("分类", onRowClick=…)` 整行可点、label 带 `›`，与「账户 ›」同构，不新增 chip、不占首屏。弹层用 `Dialog + Surface`（不引入 ModalBottomSheet、不新增依赖，免依赖审计）：搜索框 + 按一级分组的 `WrapRow` chips + 460dp 上限滚动。组标题可点 = 按一级直记，chip 可点 = 选二级，**点任一项立即选中并关闭，无二次确认**。搜索跨组平铺；停用项带角标、归档项不出现。否决：Spinner / ExposedDropdown / DropdownMenu（使用者明确不要下拉框）、仿账户竖排 TextButton 长列表（106 行要长滚）、快捷栏尾部「更多」chip（挤占首屏，重蹈活文档 §7 模板翻车）。
- **一级直记**：新增 `selectRoot(rootId)`——点一级即 `categoryId = 一级`、首次展开二级 / 再点同一级收起；删「就按「xx」记」TextButton 与死代码 `setExpandedRoot` / `onKeepRoot`；一级选中态由文字换色升级为 `secondaryContainer` 底色。核查确认**保存逻辑本来就是对的**（点一级已把 categoryId 置为一级，`CategoryTree.resolveRootId` 对 level 0 返回自身），本批改的是误导文案与视觉，不是记账口径。默认一级与 `setType()` 重置补 `enabled && !isArchived`，避免落到停用扩展项。
- **铁律 3**：默认路径仍是「打开 → 点一级 → 金额 → 保存」≤3 次交互，且少一个确认按钮；选停用项是低频路径，弹层点选即关闭，不给默认路径加步。计算器键盘、账户 / 模板 / 对方 / 描述 / 备注交互一律不动。
- **非破坏性**：零改分类表数据、零改表结构、`version=5` 不变、`Migrations.ALL` 仍空 → **v0.2.34 直接覆盖安装生效**，不需要导出 / 卸载 / 导入。版本号 `0.2.35`（已核实未占用）。
- **挂账未动**：`ff3-description-field`、`detail-filter-and-transfer-edit`、`detail-scope-and-record-page` 三个 change 仍进行中；第 51 批的 ID 规则、删除策略、分类清单 v2 全部不动。本批按「改变系统行为 + 改 spec 语义」新建 change `record-category-picker-and-root-select`。

### 第 52 批实测
代码 `014f9da96bad`（parent `0639814b9613`，main HEAD）→ push CI `45125148563` **六静态检查 / 单测 / debug APK 编译 / release lintVital / 校验值全部 success，仅「上传 Debug APK」失败**（与第 51 批同因：库内累积 200+ 个 Actions artifacts，配额耗尽；`overwrite: true` + `retention-days: 7` 仍无法上传，与本批代码无关）。
release `45125186214` **success**（R8 编译 / 整理产物 / 上传 Release APK / 建 tag `v0.2.35` / 坚果云全部 success）→ GitHub Release 附件 `offline-ledger-v0.2.35-release-014f9da9.apk` **3,039,702 B**；Actions artifacts 因同类配额问题为 0（该步骤 `continue-on-error`），**包以 Release 附件与坚果云为准**。
**装包**：本批零改分类表数据、零改表结构、`version=5` 不变 → **v0.2.34 直接覆盖安装生效**，MUST NOT 再要求导出 / 卸载 / 导入（那是第 50/51 批的破坏性顺序）。
**CI 全绿不替代真机**：默认快捷栏 7 个启用一级、「分类 ›」分组 chips 与搜索、停用项角标、460dp 弹层高度、一级选中底色、再点一级收起、编辑停用分类历史流水、筛选面板停用项可选，十项列在 tasks §7 待验（§1）。
**后续运维**：`offline-ledger-debug-apk` 产物清理 pattern 仍缺失，push CI 会持续红在 artifact 上传；本批不擅自删仓库产物、不改 workflow，留待单独一轮处理。

## 第 53 批（运维）：清理 Actions 制品配额并解除清理死锁

- **起因**：第 51/52 批 push CI 连续两次「六静态检查 / 单测 / debug APK / lintVital 全绿，仅上传 Debug APK 失败」。使用者要求清理 debug 产物，避免下次再报错。
- **远端核查（2026-11-23）**：共 **208 个 artifacts / 2,208.6 MB**；其中 `offline-ledger-debug-apk` **81 个 / 1,931.4 MB（87%）**，第二大是 `offline-ledger-mapping-v*` 约 40 个 / 约 140 MB，其余为各版本 release / metrics。`overwrite: true` 在配额耗尽时同样被服务端拒绝，所以同名 debug 包一路累积到 81 个。
- **根因不是代码，是清理死锁**：`.github/scripts/cleanup-artifacts.sh` 本身是通用 `--pattern` 实现，**不需要改脚本**；缺的是调用方。
  - `build.yml` 的「上传 Debug APK」**从来没有任何清理步骤**，`retention-days: 7` 也没兜住（累积期每天多个 push）；
  - `release.yml` 虽有清理，但只清 `offline-ledger-release-v*`，且挂 `if: steps.upload_release_apk.outcome == 'success'` —— 配额满时上传失败 → 清理被跳过 → 越满越不清理。前两批文档写「给 cleanup-artifacts.sh 补 debug pattern」措辞不准，本批更正为「补调用方」。
  - 脚本注释早已写明「配额打满时 upload-artifact 会被服务端直接拒绝，表现为上传步骤 1 秒失败而前面编译全绿，错误信息不提配额」，与现象完全吻合。
- **立即清理**：按 `--keep 1` 语义保留最新 1 个（`14752329305`，2026-11-22T11:37:21Z，14.7 MB），**删除其余 80 个，释放 1,917.3 MB**，80/80 成功、0 失败。清理后总量 **128 个 / 334.2 MB**、debug 仅 1 个。
- **防复发（改 workflow，不改脚本）**：
  - `build.yml` 在上传**之前**新增 `- name: 清理历史 Debug 制品`，`if: always()` + `continue-on-error: true`，调 `--pattern 'offline-ledger-debug-apk' --keep 1`。「无条件 + 排在上传之前」是关键：配额满时上传失败不影响清理，且上传前已释放空间，本次就能成功；稳态恒定 1 个。
  - `release.yml` 清理步骤的 `if:` 从 `outcome == 'success'` 改为 `always()` + `continue-on-error: true`，并把 `offline-ledger-mapping-v*` 一并纳入 `--keep 5`。只清 debug 不够：mapping `retention-days: 90`，保留期内仍会堆到数百 MB 再次打满。
- **不改**：App 源码、分类逻辑、spec、`defaultVersionName`（仍 0.2.35）、`.github/scripts/cleanup-artifacts.sh`、签名与坚果云链路。**本批不出新包**，因为 App 代码零改动。
- **不建 change**：纯 CI 运维，不改变系统行为、不涉及 spec，按流程只记运维批次。
- **验证方式**：本批 push 自身会触发 build CI，直接观察「清理历史 Debug 制品」与「上传 Debug APK」两步是否都 success，比静态检查更有说服力。

### 第 53 批实测（含根因更正）

**重要更正**：本批起初判断「debug 制品堆积导致配额满」，清理后上传仍失败，深挖发现**配额是账号级、不是仓库级**。远端实测（2026-11-23）：

| 仓库 | artifacts | 占用 |
|---|---|---|
| `wzzhuz/dayscounter` | 132 个（71 debug + 61 release） | **1289.2 MB** |
| `wzzhuz/offline-ledger` | 127 个 | 277.2 MB |
| `wzzhuz/rice-cooker-schedule-android` | 32 个 | 90.7 MB |
| `lifelog` / `rice-cooker-schedule` | 6 个 | 8.4 MB |
| **账号合计** | **297 个** | **1.63 GB** |

GitHub Actions 存储与 Packages 共用账号级额度；`dayscounter` 一个仓库占 1.29 GB，本仓库从 2.21 GB 清到 277 MB 仍不足以腾出上传空间。验证链：删 80 个 debug（释放 1917 MB）→ push CI `45127506505` 清理步骤 success、上传仍 failure → 删最后 1 个同名 debug（debug 数归 0）→ rerun attempt 2 仍 failure → 全新 workflow_dispatch run `45129359205` 仍 failure。**排除同名 artifact 冲突、排除本仓库配额、排除 rerun 特有因素**。

因此「让上传真正成功」需要**账号侧**处理（清理 `dayscounter` 等其它仓库制品，或升级套餐），超出「清理 offline-ledger debug 产物」的授权范围，本批**不擅自删其它仓库**，交回使用者拍板。

仓库内可交付的兜底：`build.yml` 上传步骤加 `id: upload_debug_apk` + `continue-on-error: true`，并新增「Debug 制品上传失败告警」写 Summary。Debug APK 只是编译校验产物、不是交付物（正式包以 Release 附件 + 坚果云为准），上传失败 MUST NOT 把整条 CI 染红，也不静默。这与 release.yml 三个上传步骤的既有做法一致。

代码 `6c0816d998b7`（parent `747b50c2ae`）：清理 80 个 + 补无条件清理调用 + 解除 release 死锁；本批兜底改动待第二次 commit。清理后本仓库 **127 个 / 277.2 MB、debug 0 个**。

**兜底实测（如实区分 conclusion 与 outcome）**：兜底 commit `f3bd56bbec18`（parent `6c0816d998b7`）→ push CI `45130602117` **completed success**，六静态检查 / 单测 / debug APK / lintVital / 校验值 / 清理 / 上传 / 告警 / 摘要全部 success，**整条 CI 不再报红**。
但**上传并未真正成功**：该 run 的 artifacts 数为 **0**，账号内 `offline-ledger-debug-apk` 仍为 0 个、本仓库仍 127 个 / 277.2 MB。step 13 的 `conclusion: success` 是 `continue-on-error: true` 的染绿效果，真实 `outcome` 仍是 `failure` —— 旁证是 `if: steps.upload_debug_apk.outcome == 'failure'` 的告警步骤**确实执行了**（若 outcome 为 success 该步应 skipped）。这正是 §7.33 记过的 `continue-on-error` 坑，本批是**有意使用且配了 Summary 告警**，不静默、不假装产物存在。
**账号级根因未消除**：`dayscounter` 仍是 132 个 / 1289.2 MB，未动。要真正恢复上传需账号侧处理，超出本批授权范围，交回使用者拍板。
**结论**：用户诉求「避免下次还报错」已达成（CI 不红 + 明确告警）；「Debug APK 真的传到 Actions 制品」未达成，且它不是交付物（正式包以 v0.2.35 Release 附件与坚果云为准）。两者 MUST NOT 混为一谈。

## 第 54 批（运维）：账号级统一制品清理（debug 1 / release 3）

- **授权**：使用者 2026-11-23 明确授权「清理其他仓库，同步更新所有仓库的清理机制，debug 产物只保留最近一个，release 只保留最近 3 个」。
- **根因闭环**：第 53 批只清了 `offline-ledger` 本仓库，但 Actions 存储配额是**账号级**、与 Packages 共用。拉全 14 个仓库才发现 `wzzhuz/dayscounter` 一个仓库占 132 个 / 1289.2 MB（71 debug + 61 release，且它的 build.yml **从来没有任何清理步骤**），账号合计 297 个 / 1665.6 MB，所以本仓库清到 277 MB 上传仍失败。
- **立即清理（全账号 14 仓）**：按目标稳态删除 **274 个 / 1580.4 MB**，0 失败。

  | 仓库 | 清理前 | 清理后 | 构成 |
  |---|---|---|---|
  | `dayscounter` | 132 / 1289.2 MB | **4 / 35.1 MB** | debug 1 + release 3 |
  | `offline-ledger` | 127 / 277.2 MB | **6 / 20.3 MB** | release 3 + other 3 |
  | `rice-cooker-schedule-android` | 32 / 90.7 MB | **7 / 21.2 MB** | debug 1 + release 3 + other 3 |
  | `lifelog` | 4 / 7.6 MB | 4 / 7.6 MB | 已在稳态 |
  | `rice-cooker-schedule` | 2 / 0.8 MB | 2 / 0.8 MB | 已在稳态 |
  | **账号合计** | **297 / 1665.6 MB** | **23 / 85.1 MB** | |

- **统一机制（8 个自有仓库各一次 commit）**：`dayscounter` / `lifelog` / `my-app-workflow` / `offline-ledger` / `rice-cooker-schedule` / `rice-cooker-schedule-android` / `secrets-sync` / `wzzhuz.github.io`。
  - 新增 `.github/scripts/cleanup-artifacts.sh`：**自动分类模式**（无参数 = debug 留 1 / release 留 3 / 其它留 3），并保留旧 `--pattern/--keep` 显式模式，兼容既有调用。`category_of` 用大小写不敏感的 `case` glob：`*debug*` / `*release*`|`*-preview-*`|`*v*.apk` / 其它。按 `created_at` 倒序遍历 + 分类计数，等价于「各类别只留最近 N 个」。
  - 新增 `.github/workflows/artifact-cleanup.yml`：`push`（每次 CI 前后收敛）+ `schedule` 每天 + `workflow_dispatch`；显式 `permissions: actions: write`；`concurrency` 防堆积；`if: always()` 精神由「无条件 job」保证。
  - 已有内联清理统一口径：`offline-ledger/release.yml` 的 release / mapping `--keep 5` → **3**；`lifelog/release.yml` 的 `lifelog-v*` `--keep 5` → **3**；`lifelog/build.yml` 清理步骤的 `if: outcome == 'success'` → **`always()` + `continue-on-error: true`**（它原本和第 53 批踩的是同一个死锁）。
  - 版本号、签名、坚果云、应用源码一律未动，**本批不出新包**。
- **6 个 fork 不改代码**（`BeeCount` / `docker_image_pusher` / `HideCamera` / `interview_internal_reference` / `keepass2android` / `legado`）：它们 **0 个 artifacts**，workflow 属上游代码，`legado` 还有 `autoupdatefork.yml` 会自动同步覆盖，写入只会制造冲突。它们的 artifacts 仍纳入本次全账号清理范畴（当前为 0）。若使用者要求连 fork 一起加机制，需单独授权。
- **关键教训**：查配额 MUST 先确认作用域是账号级；`if: outcome == 'success'` 是死锁开关；`continue-on-error` 会把 `conclusion` 染绿但 `outcome` 仍为 failure，判断产物是否真在只能查 artifacts 列表。

### 第 54 批实测

**8 个自有仓库 commit**：`dayscounter c10449a7` / `lifelog 9634c914` / `my-app-workflow 54505feb` / `offline-ledger 51bd6341` / `rice-cooker-schedule 48250f41` / `rice-cooker-schedule-android fcf14c6c` / `secrets-sync 48215452` / `wzzhuz.github.io 975a4670`，逐 blob 校验通过、零删除。

**清理机制全部实测生效**：8 个仓库的 `artifact-cleanup.yml` 均由 push 触发并 **completed success**，一次验证了 YAML 语法、`gh`/`jq` 可用性、`actions: write` 权限、自动分类逻辑四处。

**上传真的恢复了（其它仓库）**：`dayscounter-debug`（09:35）、`生活手记-debug-apk`（09:34）、`rice-cooker-debug-apk`（09:35）均为清理后新建，证明账号级配额腾出后 `upload-artifact` 不再被服务端拒绝。这是第 53 批「清了 1.9 GB 仍失败」的反证闭环。

**一处如实登记**：`offline-ledger` 的 run `45147962536` 虽 completed success，但该 run 的 **artifacts 为 0**，且「Debug 制品上传失败告警」步骤 `conclusion=success`（执行了，而非 skipped）→ `upload_debug_apk.outcome` 仍为 failure，`continue-on-error` 染绿。**本仓库的 Debug APK 仍未真正上传成功**，与其它仓库表现不一致，原因未定（日志在 fine-grained token 下 403 不可读，疑似与同仓两个清理步骤并发 / 同名 artifact 状态有关）。CI 不报红 + 明确告警的兜底仍有效，正式包 v0.2.35 的 Release 附件与坚果云不受影响。此差异列为后续观察项，不包装成「全部修好」。

**账号级占用（验证后）**：清理完毕瞬时 23 个 / 85.1 MB；随后各仓 push CI 重新产出，回升到约 30 个 / 114.3 MB，仍在统一口径的稳态内（每个类别 ≤1 / ≤3）。

## 第 55 批（v0.2.36）：分类管理三页借鉴一羽布局与交互

- **起因**：使用者真机对照「我们的分类管理效果差一羽一大截」，并纠正本会话把「BeeCount 网格卡片留白大」外推成「等宽图标网格不能用」。撤回外推，按一羽组织方式重排三页；change `refine-category-management-pages`，四件套已推 `6e188f2` / 勾选回写 `0b1d00d`。
- **使用者显式放行的两条文档约束**（留痕，防止后续会话再拿旧口径拦）：
  1. **彩色图标**：原「中性单色圆 + 首字 / 彩色图标目录一律不进清单」收窄为**仅限分类管理三页**（列表 / 排序 / 分类选择）；记一笔、明细、账户详情、统计页口径不变。
  2. **二级布局**：原「MUST 用 `WrapRow` 自适应 chips、MUST NOT 等宽列」改为列表页 5 列等宽图标网格、排序页二级临时一维列表。
- **方案 A 已收口（使用者确认「按 Tabler 来」）**：图标采用 **Tabler Icons outline v3.34.0**（pin tag / MIT / `Copyright (c) 2018-2026 Tabler`），从 zipball 只取 90 个 SVG 转成 `res/drawable/ic_cat_*.xml`，覆盖**全部 106 个预置分类**；编译期 `when` 常量表 + `else` 回退中性圆 + 首字。零新增 Gradle 依赖、零 AAR、零运行时网络；MIT 全文与版权声明放 `assets/NOTICE` 随 APK 分发。MUST NOT 复制一羽视觉资产、MUST NOT 引 `material-icons-extended`。
- **图标配色**：纯 JVM `CategoryIconTints` 编译期常量表，**11 种低饱和领域色、按一级分组同组同色**，排序页降为中性灰；`colorHex` 一字未动、仍只管统计扇区。`default_categories.json` 只补 `iconKey` 一个可选字段，106 行数据语义逐字段零改动。
- **覆盖安装兜底（零改表承诺的落地）**：`SeedCatalog` 只在全新安装 `onCreate` 写 `iconName`，老库 106 行仍为空串；`CategoryGlyph` 在 `iconName` 为空时按 `CategoryIconKeys.keyOfPreset(id)` 纯内存回查，v0.2.35 覆盖安装也能立刻显示图标，零写库 / 零 Entity 变更 / 零备份 DTO 变更。
- **落地**：列表页蓝底 TopBar + 收支 Tab + 二级 5 列等宽网格 + 末格「添加子类」+ 停用小角标 + 底部胶囊「已归档 / 停用项管理」+ 大 `+` FAB；新增独立「分类排序」页（横排 5 列长按拖 / 二级点按拖 / 保存与放弃 / `draftOrder` 与 `sortOrder` 分离）；新增「分类选择」页（借一羽添加子类页版式：父级预填 + 分组导航 + 等宽网格 + 搜索 + 继续添加 + 重名校验），同版式用于停用项批量启用。
- **零回归**：不改记一笔 / 明细 / 统计页分类标识；不改 `colorHex`（仍参与 `ChartData` 扇区取色与 3 处 DAO 投影）；不改两级模型、ID 规则、启用/停用语义、备份整表替换、统计口径；上移 / 下移保留作 TalkBack 兜底；一级列表仍竖排 `LazyColumn`（横排只在排序页）。
- **零改表**：`AppDatabase.version = 5` 不变、`Migrations.ALL` 仍空 → **v0.2.35 直接覆盖安装生效**，不需要导出 / 卸载 / 导入。版本号 `0.2.36`（已核实未被 tag / release / artifact 占用）。
- **依赖**：无新增第三方库；`rememberReorderableLazyGridState` 已在 `sh.calvin.reorderable:reorderable:3.1.0` README 查证存在。等宽网格用稳定 `Row + weight(1f)`，MUST NOT 用 `LazyVerticalGrid` 嵌套或 `FlowRow`（T12）。
- **CI 全绿不替代真机**：活文档 §8 第 55 批新增 16 项真机待验（网格观感、长名省略、⋮ 菜单七项、排序手感与放弃零写库、连续添加、图标缺项兜底、记一笔零回归、横屏，以及 90 个 Tabler 图标在 40dp 圆底的辨识度、11 种领域色是否杂乱、浅底对比度、排序页灰阶、收入统一绿语义冲突、覆盖安装按 id 显示图标），§8 既有项整体继承。

## 第 56 批（v0.2.37）：排序页两态互斥 + 共享只读分类选择器

- **起因**：v0.2.36 真机体验「不符合预期」，使用者要求「排序页面直接参考一羽记账」「添加子类页面可以作为记一笔里面还有筛选里面分类选择页面的样式，只是把添加的输入框和按钮去除」；随后追问替代库与「拖一级时二级折叠、两级互不干涉、横排一个变横排 5 个」。
- **第 3 轮技术澄清（已推 `6b87ad0`）**：核查 `sh.calvin.reorderable:3.1.0` README，确认 `LazyVerticalGrid` 与 `rememberReorderableLazyGridState` 原生支持，收回上一轮「库只支持一维、二维 MUST 自写 `pointerInput`」的错误外推；一羽为闭源 App，实现查不到，只按截图与使用者观察推断为两态互斥。四件套按此改完并经使用者确认。
- **排序页**：`CategorySortScreen.kt` 完整重写为两态互斥。一级态单个 5 列 `LazyVerticalGrid` 可拖、二级区折叠不渲染、无 span / header；点一级进二级态，外层一级区改非惰性 `Column + Row(weight)` 静态冻结，白卡插在选中行之后，卡内第二套 `LazyVerticalGrid(Fixed(5))` 拖二级。两套 grid state 各管各段 `draftOrder`，`onMove` 由 ViewModel 同步 `_state.update`；上移 / 下移改为 `semantics.customActions` 的 TalkBack 兜底。
- **共享只读选择器**：新增 `ui/components/CategorySelectSheet.kt` 的 `CategorySelectDialog`（顶部搜索 + 左一级分组导航 + 右 5 列彩色图标格），无名称输入、无「继续添加」/ 保存按钮、无写库路径；记一笔 `AllCategoriesDialog` 与筛选 `PickRow("分类")` 接入同一组件，`CategoryPickerScreen` 零改动。停用项可选带角标、归档项不进、搜索跨组平铺、二级 label 经 `CategoryDisplay`，点选即刻关闭。
- **口径再放宽一次**：彩色 Tabler 图标扩到两个全量选择器；记一笔快捷栏 / 明细列表行 / 账户详情 / 统计页仍中性圆 + 首字，`colorHex` 一字不动。筛选层级区分由 `r:` / `c:` 字符串前缀改为 `CategorySelectChoice.level` 显式字段，spec / design / tasks 三处表述已同步回写，不留矛盾文本。
- **零改表 / 零回归**：`AppDatabase.version = 5`、`default_categories.json`、`colorHex`、三处 DAO 投影、备份整表替换一律未动；零新增 Gradle 依赖；`defaultVersionName` → `0.2.37`，v0.2.36 可直接覆盖安装。
- **CI 全绿不替代真机**：活文档 §8 第 56 批新增 13 项真机待验（两态折叠与互不干涉、拖拽手感与让位、draft 不丢、无闪烁、白卡限高与滚动边界、360dp 窄屏、两处选择器同组件、彩色与中性圆并存观感、停用项兜底与回填、原分类选择页零回归、覆盖安装 / 全新安装、记一笔零回归），§8 既有项整体继承。归档仍需使用者明确说「可以归档」（历史，第 66 批已归档）。

### 第 56 批实测（v0.2.37 出包）

- 代码 `2410a91c2c0d`（parent `6b87ad0bbc76`），11 文件逐 blob 校验 PASS；push CI `45211406554` 全绿。
- 出包 CI `45289759199` completed success；tag `v0.2.37` → `2410a91c`；Release 附件
  `offline-ledger-v0.2.37-release-2410a91c.apk`（3,137,307 B，
  SHA256 `a99320ac93c1bded6bc7109a6b392987191bacb678c10a58a6f7ac65a292db77`），
  API `state=uploaded` + `digest` 与 notes 一致。debug.keystore 签名，v0.2.36 可直接覆盖安装。
- **一处如实登记**：本批 Actions artifacts 仍为 0（三个上传步骤 outcome=failure 被
  `continue-on-error` 染绿，「制品上传失败告警」步骤实际执行可反证），`mapping.txt`
  未随制品留存；Release 附件与 tag 不受影响，按 §7.33/§7.35 只认 Release assets。
  坚果云落盘因 job logs 403 无法确认，不写成已上传。归档仍需使用者明确说「可以归档」（历史，第 66 批已归档）。

## 第 57 批（v0.2.38）：排序页整格拖动 + 选择器裸名显示

- **起因**：v0.2.37 装机后使用者提 5 条交互问题，拍板 Q1A / Q2A / Q3A「直接做完出包」。
- **核查补正**：v3.1.0 README「Use with Card」段明确给出 `clickable` 与 `draggableHandle` 共存的正式写法（共享 `MutableInteractionSource`），并确认 `onDragStarted` / `onDragStopped` 存在；上一轮 design 里「共存需额外处理」的半截结论补齐。
- **排序页**：一级 / 二级**整格**挂拖动手柄，删掉所有「≡」小手柄；一级短按展开与长按拖动共享 `MutableInteractionSource`。Q1A：二级态静态一级格 `detectTapGestures(onLongPress)` 长按即自动收起二级区，删「收起，排一级」按钮（左上返回键、再点已选中一级格仍可收起）。末行不足 5 列补 `weight(1f)` 空占位。Q2A：删白卡小字、顶部冻结说明、一级态两行引导、底部拖动提示，只留分组标题与「保存 / 放弃」；白卡底色 `0xFFEAF0FF`、二级格白底。
- **选择器 Q3A**：`CategorySelectChoice` 拆 `tileName`（网格 / 搜索结果显示裸名）与 `displayLabel`（回填筛选 `displayName` 仍经 `CategoryDisplay` 拼父级）；第 29 批四处共用显示名契约零改动，`CategoryDisplay` / `CategoryPickerScreen` 零改动。
- **零改表 / 零回归**：`AppDatabase.version = 5`、`default_categories.json`、`colorHex`、三处 DAO 投影、备份整表替换未动；零新增 Gradle 依赖；`defaultVersionName` → `0.2.38`，v0.2.37 直接覆盖安装。
- **CI 全绿不替代真机**：活文档 §8 第 57 批新增 6.24–6.28 五项真机待验（尤其删光提示后的可发现性、整格短按/长按共存手感），既有项整体继承。归档仍需使用者明确说「可以归档」（历史，第 66 批已归档）。

### 第 57 批实测（v0.2.38 出包）

- 代码 + 四件套 `ae8f1b3a013e`（parent `6783e847d148`），11 文件逐 blob 校验 PASS；push CI `45309157969` 全绿。
- 出包 CI `45309689913` completed success；tag `v0.2.38` → `ae8f1b3a`；Release 附件
  `offline-ledger-v0.2.38-release-ae8f1b3a.apk`（3,137,307 B，
  SHA256 `daa22436b525d7662cab8ff94cf2c60f90b96f2f7b9e944f49a709628b98f7d6`），
  API `state=uploaded` + `digest` 与 notes 一致。debug.keystore 签名，v0.2.37 可直接覆盖安装。
- **正向差异**：本批 Actions artifacts **3 个**（release / mapping / metrics），全步骤无染绿，
  `mapping.txt` 随制品留存；v0.2.37 那次为 0。坚果云落盘因 job logs 403 无法确认。
- 归档仍需使用者明确说「可以归档」（历史，第 66 批已归档）。

## 第 58 批（v0.2.39）：选择器 5→4 列 + 左右分区收窄

- **起因**：v0.2.38 装机后使用者提两条（4 字名在 5 列下只显示 2 字、左右留白大），拍板 1A 2B「直接做完出包」。
- **1A**：`CategorySelectSheet.kt` 右侧 `columns = 5 → 4`。360dp 下右侧原实得 208dp、5 列每格文字区 37.6dp（4 字需约 48dp）；改 4 列后 48dp。
- **2B**：Dialog 外 padding 12→8、Surface 内 padding 12→8、左导航 `width(96.dp) → 80.dp`、Spacer 8→4；右侧实得 244dp、4 列每格约 57dp，4 字名完整可见。左右水平缝隙本就只有 8dp，根因是累计 152dp 非内容宽度占屏 42%。
- **依据**：第 1 轮 design「风险与缓解」表早已登记「窄屏 5 列图标过小 → 降为 4 列」，代码未落地，本批补齐；原「分类选择」页 `CategoryPickerScreen` 本来就是 `columns = 4`。
- **范围锁定**：只改一份只读组件（5 处数值）。分类管理列表页 `columns = 5`、排序页两套 `GridCells.Fixed(5)`、`CategoryIconGrid` / `CategoryTileCell` 格高与行距（三页共用，2B 明确不含紧凑格高）、`CategoryDisplay`、记一笔快捷栏、明细列表行、统计页、`colorHex`、`default_categories.json`、`AppDatabase.version = 5` 全部零改动；零新增 Gradle 依赖；`defaultVersionName` → `0.2.39`，v0.2.38 直接覆盖安装。
- **边界**：7 字长名（赡养·代缴水电）在 57dp 下仍单行省略，MUST NOT 换行撑高格子；跨组搜索同名二级归属缺失仍沿用 Q3A 口径。
- **CI 全绿不替代真机**：活文档 §8 第 58 批新增 6.29 待验，既有项整体继承。归档仍需使用者明确说「可以归档」（历史，第 66 批已归档）。

### 第 58 批实测（v0.2.39 出包）

- 代码 + 四件套 `bd2e3d7cc71c`（parent `dbc7b256bfe9`），9 文件逐 blob 校验 PASS；push CI `45315914873` 全绿。
- 出包 CI `45316364221` completed success；tag `v0.2.39` → `bd2e3d7c`；Release 附件
  `offline-ledger-v0.2.39-release-bd2e3d7c.apk`（3,137,307 B，
  SHA256 `faf49588ddfeaa0416e253722c1d2e28015c93859671c77455f2da5f7ad9abc7`），
  API `state=uploaded` + `digest` 与 notes 一致。debug.keystore 签名，v0.2.38 可直接覆盖安装。
- Actions artifacts 3 个（release / mapping / metrics），全步骤无染绿，`mapping.txt` 随制品留存。
- **操作偏差**：dispatch 因工具层 502 被重放两次，第二个 run `45316726495` 排队 pending 时主动 cancel（202 →
  `completed cancelled`），未产生第二次 tag 重建或 Release 覆盖；资产 digest 单一。
  教训：204 空响应的触发请求超时后 MUST 先查 runs 列表再决定是否补发，MUST NOT 直接重发。
- 归档仍需使用者明确说「可以归档」（历史，第 66 批已归档）。

## 第 59 批（v0.2.40）：资产账户列表 + 新建账户页借鉴一羽

- **起因**：三张一羽截图（资产列表 / 添加资产账户 / 选择银行），使用者要求「账户列表和新建账户的 ui 也参考一羽记账优化一下」，拍板 Q1A Q2A Q3A。
- **纠错**：上一轮把参考图误当本 App 现状。核查 `AssetsScreen.kt` 后确认本 App 原为白底按币种小计 Card + `AlertDialog` 新建 + 12 个 `FilterChip` 模板，无账户图标 / 无银行 sheet / 无备注隐藏默认字段。本批以代码事实为准。
- **Q1A 列表**：蓝底顶部身份区（仍逐币种显示资产 / 负债 / 小计，MUST NOT 跨币种单一净资产）、分组标题蓝色小竖条 + 账户数、账户行改「`CategoryIcon` 中性圆 + 名称/卡号后四位 + 金额右对齐 + 信用负债『无欠款 / 可用 X』副文案」；5 个横排 `MiniAction` 删除、7 项操作收进单「⋮」；拖柄改整格长按、去掉「≡」；纯行 + `ListDivider()` 保留。
- **Q2A 新建**：`AddAccountDialog` 改近全屏 `Dialog`（蓝底 TopBar / 分组小竖条 / 图标名称小卡 / 底部大保存），字段与顺序、`onConfirm` 签名、`AssetsViewModel.addAccount` 零改动；不新增备注 / 隐藏 / 默认使用 / 图标字段，不升表、不加路由。
- **Q3A 模板 sheet**：新增只读 `AccountTemplateSheet`（按 `group` 分组 + 2 列图标格 + 「自定义名称」入口 + 纯 `onPick` 回填），取代主表单 chips；基线「快捷账户模板替代预制账户行」整块 MODIFIED，语义全保留。不引入 IconFont 在线 PNG（需 `project.md` 显式授权联网，本批不申请）/ 字母索引 / 银行 logo。
- **硬约束兼容**：`reporting-ui` 按币种分组且移除单一净资产总数、账户行纯行不用 Card、4 Tab 不变、`money-precision` 口径、无 `INTERNET` 权限、零表结构变更，逐条核对见 design.md。
- **零回归**：`AssetsViewModel` / `AccountEntity` / `AccountTemplates` / `LedgerApp` / `EditAccountDialog` / 记一笔 / 明细 / 统计 / 分类 / 对账零改动；零新增依赖；`defaultVersionName` → `0.2.40`，v0.2.39 直接覆盖安装。
- **CI 全绿不替代真机**：§8 第 59 批新增 6.30–6.34 待验，既有项整体继承。归档仍需使用者明确说「可以归档」（历史，第 66 批已归档）。

### 第 59 批实测（v0.2.40 出包）

- 代码 + 四件套 `7b4515fba3d5`（parent `9577ad6f4378`），10 文件逐 blob 校验 PASS；push CI `45329111449` 全绿。
- 出包 CI `45329663851` completed success；tag `v0.2.40` → `7b4515fba3d5`；Release 附件
  `offline-ledger-v0.2.40-release-7b4515fb.apk`（3,137,307 B，
  SHA256 `4c1474fbd2625adfd19258713ba1a9d70e69a77aeb9c8e71901df1d41166c9e1`），
  API `state=uploaded` + `digest` 与 notes 一致。debug.keystore 签名，v0.2.39 可直接覆盖安装。
- Actions artifacts 3 个（release / mapping / metrics），全步骤无染绿，`mapping.txt` 随制品留存。
- **操作偏差（第二次同类）**：工具层 502 重放整个触发调用，dispatch 发出两次，
  第二个 run `45329992971` pending 时主动 cancel（202 → `completed cancelled`），
  未产生第二次发布；资产 digest 单一。教训升级：触发与轮询 MUST 拆成独立调用，
  脚本内幂等不足以抵抗整体重放。
- 归档仍需使用者明确说「可以归档」（历史，第 66 批已归档）。

## 第 60 批（v0.2.41）：账户排序拆分、模板正规化与回归修复

- **起因**：v0.2.40 出包后 8 条真机反馈，拍板 Q1A / Q2A（没弹窗）/ Q3A / Q4A / Q5A / Q6A（小标志）/ Q7（IconFont）；确认时追加「现在都是测试数据，不需要考虑升级迁移」。
- **Q1A**：蓝底区逐币种组标「净资产」、负债红字负号（负号纯展示，`liabilitiesCents` 仍为绝对值）；账户行负余额红字负数不动。MUST NOT 出现跨币种单一总数。
- **Q2A**：删除确认加固（账户名 / 余额 / 红字警示 /「确认删除」）；`pendingDelete + LaunchedEffect(menu)` 把弹窗触发与 `DropdownMenu` dismiss 解耦，修真机「没弹窗」。
- **Q3A**：`name` 只存纯名、`cardLast4` 单一真相源，展示层组合一次并对旧库去重；`EditAccountDialog` 补卡号输入，打通 `vm.editAccount` → `repository.updateAccountMeta` → DAO `UPDATE` 四层写路径。
- **Q4A**：`AccountEntity` 加 `quickOrder` / `cardKind`，`AppDatabase version = 6`；`sortOrder` 只管资产页分组内、`quickOrder` 管记一笔优先；新增独立「全部账户排序」页（路由 `account-quick-sort`，reorderable + 保存/放弃 + `draftOrder` 分离）。`RecordEditorViewModel` 撤掉会盖掉用户排序的 30 天频次排序，主排序键改 `quickOrder`。
- **Q5A / Q6A**：模板扩到 21 家银行 × 2 卡种 + 支付余额 2 + 网络信用 4 = 48 条，四组不混排；`label`/`name` 改正规全称「工商银行」，卡种由 `cardKind` 表达，12dp 单字小角标叠在图标右下角、不占名称宽度。
- **Q7**：按使用者判断执行（用 Logo 指示账户归属、IconFont 来源），不再劝阻。本批只落地可插拔机制：`AccountIconCatalog` 编译期 `when(iconKey)` + `else` 回退中性圆首字 + `assets/NOTICE` 逐项登记模板。**资源目录为空，包里无 logo**；判断与公开权利声明的差异如实登记、由使用者决策并承担，不写成「无风险」结论。
- **升表口径**：使用者明确不考虑迁移 → `Migrations.ALL` 保持 `emptyArray()`、`MigrationContractTest` 零改动；但 `version = 6`、`SeedData` INSERT 补两列常量、备份 DTO 加带默认值字段并补齐 Mappers 仍 SHALL 做。测试期卸载重装、装前导出。
- **零回归**：`moveAccount` / `commitAccountOrderAll` / `AccountQuickCandidates.select` / `Migrations.ALL` / 4 Tab / 记一笔快捷语义 / 零新增依赖 / `INTERNET` 权限全部不动。
- **CI 全绿不替代真机**：§8 第 60 批新增待验，既有项整体继承；覆盖安装数据不丢不在验收范围。归档仍需使用者明确说「可以归档」（历史，第 66 批已归档）。

### 第 60 批实测（v0.2.41 出包）

- 28 文件 `cc3001ccf25d6934a4d394e1b73f0e7ea5f6abb7`（parent `fdb2b4277363`），逐 blob 校验 PASS；push CI `45349768835` 全绿。
- 出包 CI `45350453088` completed success；tag `v0.2.41` → `cc3001ccf25d`；
  Release 附件 `offline-ledger-v0.2.41-release-cc3001cc.apk`（3202803 B，
  SHA256 `9bad3782c6f2d09df0376afb8f5dc94cca3870b740bd0e84154e8e0dac7673f0`），API `state=uploaded` + `digest` 与 notes 一致。
- Actions artifacts 3 个，无染绿，`mapping.txt` 随制品留存；坚果云步骤 success 但
  job logs 403，落盘无法独立确认。
- **触发与轮询拆分生效**：dispatch 204 只注册 1 个 run，无重复、无 cancel、无二次发布。
- **Q7 资源未进包**，三页回退中性圆；`assets/` 无任何品牌图形。
- 归档仍需使用者明确说「可以归档」（历史，第 66 批已归档）。

## 第 61 批（v0.2.42）：记一笔卡号显示、图标密度、卡种可编辑

- **起因**：v0.2.41 真机三条反馈，均为缺陷级、无方向分歧，一次性做完出包。
- **① 卡号**：新增 `accountBaseLabel()` / `stripLegacyCardSuffix()` 唯一组合点
  （`ui.assets`，不进 core）。记一笔快捷候选 /「当前：」/ 全账户选择弹层 /
  弹层搜索键 / 独立排序页 / 资产页账户行统一复用；候选映射把组合名传进
  `AccountQuickItem.name`，纯 JVM 契约与单测零改动。多张同名银行卡可区分。
- **② 密度**：记一笔分类快捷栏 `CategoryIcon` 40/34 → **28/24dp**；
  `AccountKindBadge` 加 `size` 参数（默认 12），记一笔传 **10dp** + 6sp 字，
  Spacer 3→2dp，chip 文字单行省略。分类管理 5 列网格仍 40dp，不连带。
- **③ 卡种**：Add / Edit 两页补「不设 / 储蓄卡 / 信用卡」三态选择；
  **Edit 的 `onConfirm` 从写死 `account.cardKind` 改为传当前 `cardKind` 变量**
  （这是「编辑选不了」的真根因）；导入建账户补 `quickOrder` 与保守默认
  `cardKind`（`LIABILITY → CREDIT`，`ASSET` 不猜，避免误标微信零钱 / 支付宝）。
- change `refine-account-order-and-templates` 追加第 61 批：reporting-ui
  修订 1 条 + 新增 1 条 Requirement、ledger-transactions 修订卡号条文并加
  Scenario、proposal / design / tasks 同步。三个 change 仍未归档（历史，第 66 批已归档）。
- **零回归**：`AccountQuickCandidates` 契约、两套排序、`Migrations.ALL` 空、
  `MigrationContractTest` 零改动、48 条模板、4 Tab、Q7 资源仍待补、
  零新增依赖、`INTERNET` 权限全部不动。
- CI 全绿不替代真机，§8 第 61 批新增 6 项待验，既有项整体继承。

### 第 61 批实测（v0.2.42 出包）

- 14 文件 `74f64a9d7baa26bfeebbe2122a0bf40f72bfd997`（parent `35e1c468e65e`），逐 blob 校验 PASS；
  push CI `45361085551` 全绿。
- 出包 CI `45361837774` completed success；tag `v0.2.42` → `74f64a9d7baa`；
  Release 附件 `offline-ledger-v0.2.42-release-74f64a9d.apk`（3202803 B，
  SHA256 `64307618f015c75b919f2d05fbf8420830ffad6738282e4a1535c6544bc9e37f`），`state=uploaded` + `digest` 与 notes 一致。
- artifacts 3 个、无染绿、`mapping.txt` 留存；坚果云落盘 job logs 403 无法确认。
- **轮询超时只查状态、不重发触发**：新 run 仍只有 1 个，无重复发布。
- Q7 资源未进包；归档仍需使用者明确说「可以归档」（历史，第 66 批已归档）。

## 第 62 批（v0.2.43）：账户显示名全量排查

- **起因**：v0.2.42 真机反馈「筛选里面账户不显示卡号，统计页也是，全量排查一下」。
  第 61 批虽抽了 `accountBaseLabel()`，但只接上 6 处，仍有 **13 处漏点**。
- **唯一组合实现**：`accountLabel(name, last4)`，`accountBaseLabel(account)`
  只是 Entity 重载；`RecordRow` / `ReviewRow` 加 `fromAccountLast4` /
  `toAccountLast4`，两条 SQL 只补原值列，组合 MUST 在 UI 侧做，
  MUST NOT 在 SQL 里再拼一遍字符串。
- **覆盖 13 处**：筛选面板账户选项（picker 搜索键同步）、明细筛选 chip fallback、
  **统计页账户排行（连带修好下钻 chip）**、明细列表副行、流水详情页两行、
  删除确认弹窗、账户详情标题、默认账户设置、对账 / 核对标题、回收站转出 / 转入。
- **刻意不改**：加密备份 `BackupAccount` / Firefly 源账户列表 /
  ~~CSV 导出投影 / `CsvRow` / 导入按名匹配~~（**第 63 批已改**：带卡号 + 复合匹配）、
  模板回填与编辑框初始化、`AccountIconBox` 图标首字、所有分类维度。
- 新增 `AccountDisplayLabelTest` 5 用例锁住旧库后缀去重；
  change 四件套追加第 62 批（reporting-ui 新增 1 条、ledger-transactions 修订）。
- **零回归**：`Migrations.ALL` 空 + `MigrationContractTest` 零改动、两套排序、
  48 条模板、4 Tab、Q7 资源仍待补、零新增依赖、`INTERNET` 权限。
- CI 全绿不替代真机，§8 第 62 批新增 6 项待验，既有项整体继承。

### 第 62 批实测（v0.2.43 出包）

- 20 文件 `3496c6cd02f8658dbf62a1811bea53e889d52e1b`（parent `81e103162a26`），逐 blob 校验 PASS；
  push CI `45366356321` 全绿（含 Room 投影加列与新增 5 条单测）。
- 出包 CI `45367272605` completed success；tag `v0.2.43` → `3496c6cd02f8`；
  Release 附件 `offline-ledger-v0.2.43-release-3496c6cd.apk`（3202807 B，
  SHA256 `9030571bce9549bb13699e82344e4ae05566558437e84e7cf3c22204ef4b4ebc`），`state=uploaded` + `digest` 与 notes 一致。
- artifacts 3 个、无染绿、`mapping.txt` 留存；坚果云落盘 job logs 403 无法确认。
- 触发与轮询拆分 + 超时只查状态生效，无重复发布。
- Q7 资源未进包；归档仍需使用者明确说「可以归档」（历史，第 66 批已归档）。

## 第 63 批（v0.2.44）：CSV 导出带卡号 + 导入 `(name, cardLast4)` 复合匹配

- **起因**：第 62 批交付时如实登记的口径缺口 —— 账户表允许同名、
  唯一键是 `id`，CSV 导出只写纯名、导入 `firstOrNull { it.name == ... }`
  会静默命中第一张卡，卡号丢失、流水归错账户。
- **组合逻辑下沉**：`core/AccountLabel.kt`（`accountLabel` 唯一实现 +
  `stripAccountCardSuffix` 互逆），供 UI 层与 `backup.csv` 纯 JVM 层共用；
  `ui/assets/AccountDisplayLabel.kt` 只留 Entity 重载与转发。
- **CSV 13 列**（第 13 列 `cardLast4` 可选）：`account` 写展示名、
  `cardLast4` 写机器键；老 8~12 列文件缺列按空串兼容。
- **导入**：`AccountCsvMatch.parseAccountCell` + `resolveAccount` 复合匹配；
  同名且无卡号 MUST 报歧义并整批回滚，MUST NOT 静默取第一条。
  四个消费点 `findImportCandidates` / `importRecords` /
  `rebuildFromOwnCsv` / `importFirefly` 全部接入。
- **Firefly**：`FireflyAccountChoice.targetCardLast4`、下拉显示展示名、
  源名同名多条不自动映射。
- **刻意不改**：加密备份 `BackupAccount.name`（走 id 还原）、
  Room `accounts.name`（仍是纯名）、`CsvRow.duplicateKey()`、
  `Migrations.ALL` + `MigrationContractTest`、两套排序、48 条模板、
  4 Tab、Q7 资源仍待补、零新增依赖、`INTERNET` 权限。
- 逐处标注第 62 批「CSV 导出 MUST NOT 改」作废，不留矛盾文本；
  change 四件套追加第 63 批（新增 2 条 Requirement / 修订 1 条）。
- CI 全绿不替代真机，§8 第 63 批新增 7 项待验，既有项整体继承。

### 第 63 批实测（v0.2.44 出包）

- 最终代码 commit `fe77fc594a21`（首推 `12b33b0bb9a6`），
  逐 blob 双校验 PASS；`build.yml` 按原版 byte-for-byte 恢复、无诊断残留。
- push CI `45374828888` 全绿（329 项单测）；出包 CI `45375451757` 全绿；
  tag `v0.2.44` → `fe77fc594a21`；Release 附件
  `offline-ledger-v0.2.44-release-fe77fc59.apk`（3202803 B，
  SHA256 `65c03c226e2a7326200fa180691dc19c84babca63273186795332d5f7418db97`），`state=uploaded` + `digest` 与 notes 一致。
- **三次失败如实登记**：① `choice` 可空 + `FireflyImportScreen` 两个 import
  丢失（批量脚本改内存却没写回就重读文件）；② 编译通过后
  `CsvRebuildResolverTest` 因缺项报告格式被改成带前缀 reason 而失败，
  修为「缺失用纯名、歧义才附提示」。两次临时诊断（日志回写 commit
  comment）用完即撤销；两条诊断 comment 因 PAT 权限 404 未能删除，
  挂在中间 commit 上、不影响交付物。
- artifacts 3 个、无染绿、`mapping.txt` 留存；坚果云落盘 job logs 403 无法确认。
- Q7 资源未进包；归档仍需使用者明确说「可以归档」（历史，第 66 批已归档）。

## 第 64 批（v0.2.45）：账户品牌图标补齐 + 资源来源调研

- **起因**：连续 4 版 Q7 停在「机制已就位、资源后补」，使用者要求
  「账户的图标补齐一下，看下图标资源从哪获取」。
- **来源**：`icongo/bank-logos`（**MIT**，21 家中国银行 SVG，422 个 SVG 里全都有）
  + `Simple Icons`（**CC0-1.0**，微信 / 支付宝 / 美团 / TikTok）。
  **IconFont 未采用**：UGC 图标授权逐个不同、部分图库需打赏才商用、
  下载需登录态导出，平台聚合页不等于可随包分发；替换路径已写入
  `tools/account_icon_sources.md` 与 `assets/NOTICE` [A2]。
- **落地**：27 个 `iconKey` 全映射到本地图形，`res/drawable-nodpi/` 共
  **26 个 PNG**（`huabei` 复用 `alipay`）；统一裁透明边距 + 128×128 白圆底，
  圆底放资源层，**UI 代码零改动**；三页不再回退中性圆，自定义账户仍回退。
- 京东白条无 CC0 / 明确授权图形 → **本作品原创**红底白「白」字占位，
  MUST NOT 临摹商标；拿到授权直接替换同名 PNG。
- `assets/NOTICE` 追加第 64 批 [A]~[E]：来源、**27 行逐项登记**、MIT 全文、
  CC0 声明、商标口径如实并列（使用者判断 + 2026 修订《商标法》第 73 条第 3 款
  指示性使用 + MIT/CC0 不覆盖商标权 + 未取得逐家书面授权，
  MUST NOT 写成「无风险」）；第 60 批「资源目录为空」标注为历史。
- `tools/build_account_icons.py` 可复现转换（构建期工具，App 不执行）；
  `tools/account_icon_sources.md` 记录 slug 映射、IconFont 替换路径与备选源。
- `privacy-security` spec 修订 Q7 条文 + 新增 1 条 Requirement；
  change 四件套追加第 64 批。
- **零回归**：`Migrations.ALL` 空 + `MigrationContractTest` 零改动、两套排序、
  48 条模板、4 Tab、CSV 复合匹配、`accountLabel` 唯一实现、
  零 `INTERNET` 权限、零新增 Gradle 依赖、零表结构变更。
- CI 全绿不替代真机，§8 第 64 批新增 6 项待验，既有项整体继承。

### 第 64 批实测（v0.2.45 出包）

- 代码 + 资源 + 文档最终 commit `63e378cce2a4`，37 文件（含 26 个 PNG
  base64 blob）逐 blob 双校验 PASS；六静态检查全绿。
- push CI `45386038965` 全绿（329 项单测）；出包 CI `45386948136` 全绿；
  tag `v0.2.45` → `63e378cce2a4`；Release 附件
  `offline-ledger-v0.2.45-release-63e378cc.apk`（3362552 B，
  SHA256 `3bad8260338ff1c51cbc7d93d8ad500351fe80e92357eb432af117fa0e4f47f9`），`state=uploaded` + `digest` 与 notes 一致。
- **重复 dispatch 如实登记**：长轮询工具调用超时重放，release workflow
  出现两个 run；第二个 `45387413474` 在 26/28 步主动 cancel
  （最终 `completed/cancelled`），发布步骤前挡住，tag / Release 资产 id
  `786984464` / digest 均单一，无二次发布。教训：触发必须是独立极短调用，
  轮询只查状态，MUST NOT 合进同一个长调用。
- artifacts 3 个、无染绿、无失败步骤、`mapping.txt` 留存；
  坚果云落盘 job logs 403 无法确认。
- 三个 change 仍未归档，归档需使用者明确说「可以归档」（历史，第 66 批已归档）。

## 第 65 批（v0.2.46）：银行图标改用纯徽记（不带中文行名）

- **起因**：使用者反馈「带文字的反而看不清楚」。第 64 批用的是横版
  `xxx.svg`（徽记 + 中文/英文行名），34dp 下缩成细条；本批改用同一 MIT
  仓库的 `xxx-rect.svg` **方形纯徽记版**，21 家银行全部去掉行名文字。
- **关键修正**：`-rect.svg` 自带 1024 圆角纯白底 path，会让 `getbbox()`
  框住整张画布、徽记放大不了。MUST 先删该 path 再裁切 —— 这才是第 64 批
  「徽记偏小」的真正原因，本批不只是换源。
- `ceb` 按 `fill="#6B1785"` 剔除紫色 `ank` 字样，只留黄色 E 徽记；
  `pab` / `jdbaitiao` 官方无纯图形徽记 → 本作品原创纯几何符（零文字、
  不临摹商标），登记为原创/非官方。
- 4 个 Simple Icons 不变：满幅方块标而非横版细条；`alipay`「支」/
  `meituan`「美团」是官方方块文字标。范围按使用者原话限定为「银行 logo」，
  在 NOTICE [65-A]/[65-C] 明文写出该保留，MUST NOT 悄悄扩张。
- `AccountIconCatalog.kt` 与三页 UI **零改动**，27 键位 / 26 PNG 数量不变，
  `huabei` 仍复用 `alipay` —— 只替换 26 个 PNG 内容 + 构建脚本 + NOTICE + 文档。
- `privacy-security` spec 新增 1 条 Requirement；change 四件套追加第 65 批。
- **零回归**：`Migrations.ALL` 空 + `MigrationContractTest` 零改动、两套排序、
  48 条模板、4 Tab、CSV 复合匹配、`accountLabel` 唯一实现、
  零 `INTERNET` 权限、零新增 Gradle 依赖、零表结构变更。
- 授权与商标口径与第 64 批 [C] 完全一致，MUST NOT 写成「已解决授权」。
- CI 全绿不替代真机，§8 第 65 批新增 3 项待验，既有项整体继承。

### 第 65 批实测（v0.2.46 出包）

- 代码/资源/文档 commit `648a0f495de1`，32 文件（22 PNG base64 blob）
  逐 blob 双校验 PASS；六静态检查全绿；`AccountIconCatalog.kt` 零改动。
- push CI `45390863499` 全绿（329 项单测）；出包 CI `45391543168` 全绿；
  tag `v0.2.46` → `648a0f495de1`；Release 附件
  `offline-ledger-v0.2.46-release-648a0f49.apk`（3405640 B，
  SHA256 `98e6fa62a19c6a1c75ad5a070b2ff43f6f7836ca986a3382e8fb35b9bd0c08db`），`state=uploaded` + `digest` 与 notes 一致。
- **触发与轮询拆分生效**：轮询工具调用同样超时，但触发已在独立极短调用里
  完成，只注册 1 个 run，无重复 dispatch、无 cancel、无二次发布。
- artifacts 3 个、无染绿、无失败步骤、`mapping.txt` 留存；
  坚果云落盘 job logs 403 无法确认。
- 三个 change 仍未归档，归档需使用者明确说「可以归档」（历史，第 66 批已归档）。

## 第 66 批（2026-11-24）：三个 change 归档

- 使用者明确「可以归档」。归档 3 个本系列已完成 change：
  `refine-category-management-pages` / `refine-asset-account-pages` /
  `refine-account-order-and-templates`，目录移入
  `openspec/changes/archive/2026-11-24-<name>/`，delta 原文逐字节保留。
- **折叠 delta 到主 spec**：250 → **269 条 Requirement**（+19 ADDED，
  7 次 MODIFIED 整块替换），Scenario 525。归档不是只搬目录。
- 归档时发现并修正 5 处规格腐烂（R1 连续 MODIFIED 补回丢失约束、
  R2 小计→净资产、R3 「松手落库」加范围限定、
  R4 旧标题暂不更名以保护进行中 change 锚点、R5 清理 delta 痕迹）；
  详见 `openspec/归档报告.md` 与活文档 §7.48。
- **校验 PASS**：269 条标题唯一、19 条 ADDED 全部落地、
  本批 26 条每条 ≥1 Scenario + RFC2119；基线历史遗留 1 条无 Scenario
  （「预置数据来源与数据库版本」）如实登记、不擅自补。
- 另 5 个进行中 change **未动**（均有未完成项，不在本次授权范围）：
  `detail-filter-and-transfer-edit`、`detail-scope-and-record-page`、
  `ff3-description-field`、`record-category-picker-and-root-select`、
  `restructure-preset-categories`。其中 `record-category-picker-and-root-select`
  仍以「分类全量选择器采用分组 chips 且不用下拉框」旧标题作 ADDED 锚点，
  这是 R4 暂不更名的直接原因。
- **零回归 / 零交付物变化**：本批只动 openspec 文档，零代码、零资源、
  零表结构、零新增依赖、零 `INTERNET` 权限变化，**不出新包**，
  v0.2.46 仍是最新安装包；tag `v0.2.46` / Release 附件 / digest 全部不变。
- §8 第 45–65 批全部真机未验项整体继承，归档不消除任何 `[ ]`。

### 第 66 批归档验收复核（报告补建）

使用者「可以归档」后的归档动作已在 `71ba9357072d` 完成（parent
`0c0e1ad7`），本段是**独立复核收尾**，不重复执行归档：

- 复核 PASS：主 spec **269 条 Requirement / 525 Scenario**、重复标题 0、
  26 条 delta 全部命中（19 ADDED + 7 MODIFIED 整块替换）、本批 26 条
  每条 ≥1 Scenario + RFC2119。
- 本地 ↔ 远端 `71ba9357072d` **564 个 blob 完全一致**；六静态检查全 PASS；
  归档 CI `45396623048`「编译与校验」completed success。
- **补建 `openspec/归档报告.md`**：归档 commit 在 7 处文档引用了
  `归档报告.md` 但仓库中并无此文件（悬空引用）。报告已按复核数据写成，
  7 处引用统一改为仓库根相对路径 `openspec/归档报告.md`。
- 5 处「仍未归档」历史时点表述逐处标注「历史，第 66 批已归档」，
  不留两份相反状态。
- 遗留项如实登记：§8 真机未验 26 条 `[ ]` 整体继承；R4 旧标题待
  5 个进行中 change 收口后统一更名；基线历史 1 条无 Scenario 且
  `version SHALL 为 5` 已过时（实际 6），归档前即存在、不擅自改；
  第 63 批两条诊断 comment、坚果云 403。
- 零代码 / 零资源 / 零规格语义变化，**不出新包**，v0.2.46 仍是最新安装包。

- 收尾 commit CI：`45406816252`「编译与校验」completed/success（docs-only，未出包）。
- 报告数字订正：`archive/2026-11-24-*` 共 **16 个文件**（6+5+5），非 15。

## 第 67 批：优惠 / 手续费（change `add-discount-and-fee`，v0.2.47）

- **定位**：一羽官方口径「还原真实消费情况」；官方 CSV 手册定义
  「金额=实际金额」「优惠=正且 ≤ 账单金额」「手续费负数=转账优惠」
  「还款相当于转账」。**一羽没有累计省钱报表**，那是另一类产品思路。
- **真相源**：`amountCents` = 实付（TRANSFER 场景为转账面额），
  新增可空 `discountCents` / `feeCents`，`records` + `trash` 同步，
  `version 6 → 7`。原价由整数加法推导，30 多处 `SUM(amountCents)` 零改写。
- **余额**：仅 TRANSFER 的 from 侧加 fee，DAO SQL 与 `LedgerEngine.deltasFrom`
  双实现同步；`COALESCE` 兜可空。手续费不进收支统计，UI 明示。
- **Q3A 路径变更（如实）**：由「SETTLEMENT 自动冲减」改为
  「TRANSFER + 负 fee（转账优惠）」，依据官方「还款相当于转账」；
  账效等价、零新增流水、零 linkedRecordId 联动，spec Requirement 已同步改写。
  自动冲减本批**未实现**。
- **全链路**：Mappers 4 处、CSV 15 列（老 8~13 列兼容）、备份 DTO/快照、
  回收站、Repository 导出与两处导入换算、ViewModel 校验/回填/保存、
  记一笔折叠入口 + 三行金额、明细划线原价 + 蓝/灰标签、详情页三行。
- **验证**：新增 3 组纯 JVM 单测 + `scripts/check_extra_amount.py`；
  七个静态检查全 PASS。`duplicateKey()` 与账户复合匹配键零改动。
- **零回归**：`Migrations.ALL` 空 + MigrationContractTest 零改动、
  两套排序、48 条模板、CSV 复合匹配、`accountLabel` 唯一实现、
  零 `INTERNET`、零新增 Gradle 依赖。三个已归档 change 与 5 个进行中 change 未动。
- **边界**：筛选/规则按优惠查询等 `ff3-description-field` 收口；
  累计优惠统计、SETTLEMENT 自动冲减、「不计预算」开关均留待后续决策。
- 按「测试数据、不考虑升级迁移」：**先导出备份再卸载重装**。

### 第 67 批实测（v0.2.47 出包）

- 代码/资源/文档 `8aa71422`（30 文件，总 blob 577）→ 诊断 `f9dd486c`
  → 修复 `46785976`（tag 指向它）；`build.yml` 原版逐字节恢复、
  `scripts/_diag67.py` 删除、诊断 comment DELETE 204，**无残留**。
- 首轮 CI `45524636857` failure：纯 JVM `LedgerRecord` 无 `discountCents`
  （优惠不参与余额，模型只加 `feeCents` 正确）；日志被 403 拦截，
  临时回写 commit comment 拿到原文。修复 CI `45525450637` 全绿。
- 出包 CI `45526043408` 全绿；tag `v0.2.47` → `46785976`；
  Release 附件 `offline-ledger-v0.2.47-release-46785976.apk`
  （3422028 B，SHA256 `d307f0937c39136bf47406ea48607d5b0a79134c586c1dfa08bdae68c5b7fe9e`），
  `state=uploaded` + `digest` 与 notes 一致。
- artifacts 3 个、无染绿、无失败步骤、`mapping.txt` 留存；
  坚果云落盘 job logs 403 无法确认。
- 触发与轮询拆分生效，单次 dispatch、无重复发布。
- 三个已归档 change 与 5 个进行中 change 未动；`add-discount-and-fee`
  仍待使用者明确说「可以归档」（仍为进行中；第 73 批只归档了
  `polish-stats-like-yiyu`，未包含本 change）。

## 第 68 批：统计页参考一羽记账（change `polish-stats-like-yiyu`，v0.2.48）

- **触发**：5 张真机对照图；使用者「分类排行考虑合入分类占比」「其他页面参考一羽」；
  Q1A Q2A Q3A Q4A + 验收按我拟的。
- **Q1A 合体**：`CategoryInsightCard` 单卡承载环形图 + 一羽式图例列表
  （彩色图标 / 名称 / 百分比 / 金额，整行可点 ≥40dp），维度 chip
  「分类 / 收款方 / 账户」，分类维度保留「按大类 / 按小类」；
  删除独立 `RankInsightCard`。**6 条 MODIFIED 整块替换**基线
  「两卡不得合并」与「统计页 SHALL 中性圆」条文，撤回 §7.3 旧外推：
  一羽式是同卡上下排布，不是第 13 批的互斥切换 chip。
- **Q2A 彩色图标第三次放宽**：统计页分类占比图例用 `CategoryGlyph`
  （Tabler MIT，覆盖安装按预置 id 回查零写库，缺项回退中性圆）；
  记一笔快捷栏 / 明细列表行 / 账户详情仍中性圆 + 首字；
  `colorHex` 与 `ChartData.chartArgb` 扇区色板零改动。
- **Q3A 统计页内**：蓝底身份区（复用 `CategoryHeaderBlue`）+「分析 / 概览」
  两个真实 Tab；小结卡支出红进度条；趋势卡蓝色圆角气泡 +
  「笔数 / 日均 / 单日最高 / 峰值日」四项摘要（全部派生自既有 state，零新增 DAO）。
  不新增分类聚合页、不动底部 4 Tab、不引入收支类型切换。
- **口径零改动**：`StatsViewModel` / `ChartData` / `RecordDao` / `InsightData` /
  `StatsDrillRange` / `version = 7` / `Migrations.ALL` 全部不动；
  统计仍按 `SUM(amountCents)` 实付口径，净支出切片与三级下钻路径不变。
  新增纯 JVM `StatsLegend` + 7 条单测，新增 `check_stats_merge.py` 静态断言
  下钻契约四层与彩色图标范围。
- **明确未做（不假装完成）**：图例「(N条)」笔数（分类维度无 count，
  新增聚合会撞基线）；环外悬浮百分比（禁用 `drawText` / `TextMeasurer`，
  改由图例承载）；一羽「概览」页 1:1（未提供截图，按精简版分析等价实现）。
- **验证**：8 个静态检查全 PASS；spec delta 6 MODIFIED + 2 ADDED = 8 条 /
  32 Scenario，每条 ≥1 Scenario、含 RFC2119、标题唯一，6 条 MODIFIED 全部命中基线。
- **零回归**：CSV 复合匹配、账户显示名、两套排序、48 条模板、银行纯徽记、
  第 67 批优惠 / 手续费全链路、零改表 → **v0.2.47 直接覆盖安装**。
- `add-discount-and-fee` 与其余 5 个进行中 change 未动；本 change 仍需使用者
  明确说「可以归档」（历史，第 73 批已归档）。

### 第 68 批实测（v0.2.48 出包）

- 代码/四件套/文档 `0303ee3cbcf7`（13 文件，总 blob 585，parent `56142c4d`）；
  推送前 8 静态检查全绿、6 MODIFIED 全部命中基线。
- push CI `45539031571` **一次全绿**、无诊断无修复；出包 CI `45539747274` 全绿
  （28 步、无染绿）；tag `v0.2.48` → `0303ee3c`。
- Release 附件 `offline-ledger-v0.2.48-release-0303ee3c.apk`
  （3422028 B，SHA256 `e5b14617679a6b0e97862145d95ec56ec60acec62d3b2e744f007457e7f4ab48`），`state=uploaded` + `digest` 与 notes 一致。
- artifacts 3 个、`mapping.txt` 留存；坚果云落盘 job logs 403 无法确认。
- 触发与轮询拆分生效，单次 dispatch、无重复发布。
- 三个已归档 change 与 6 个进行中 change 未动；`polish-stats-like-yiyu`
  仍待使用者明确说「可以归档」（历史，第 73 批已归档）。

## 第 69 批：撤回第 68 批跑偏三处（change `polish-stats-like-yiyu` 修订，v0.2.49）

- **触发**：v0.2.48 真机「改完更丑了，理解存在偏差」+ 5 条纠正；
  Q1A Q2A Q3A **Q4B Q5B** Q6A + 验收按我拟的 + 直接做完出包。
- **撤回**：①蓝底 `StatsHeader` +「分析 / 概览」双 Tab 整块删除，
  回白底「统计」+ 既有月度 / 年度 / 多年 + 币种切换；
  ②分类 / 收款方 / 账户三维度混卡拆开；③一级「⌄」展开与
  三个 `navigate("detail")` 跨 Tab 回调全删。
  §7.51 追加方法论订正：借鉴竞品 MUST 先清点「我们已有什么」，
  MUST NOT 把对方有而我们没有的控件当成待办清单（本系列第四次同类外推）。
- **Q1A/Q2A**：分类占比卡只做分类，左上角单个「按大类 ⇄ / 按小类 ⇄」标签；
  环中心统一「净支出 ¥X」；图例每行彩色图标 + 名称 + 百分比 + ¥金额 +
  **灰色长条**（浅灰轨道 + 低饱和蓝，宽度 = 占比），承担 TopN。
- **Q3A**：收款方 / 账户退回独立**默认折叠只读卡**，左上角单个
  「收款方 ⇄ 账户」标签，展开列 Top5（中性圆 / 带卡号名称 / 金额 / 同款灰条），
  不跳 Tab、不写明细筛选。
- **Q4B**：`DrillRow` 扩 10 个带默认值字段，两条既有下钻 SQL 加
  `LEFT JOIN accounts` 且唯一口径与 `LIMIT :limit` 一字不动，
  新增同口径 `drillDownRowsForRootCurrency`；
  `StatsViewModel.openSliceRows(categoryId, isRoot, name)`；
  `DrillDownDialog.kt` 内容重写为 `StatsDrillSheet`（`ModalBottomSheet`），
  每行逐项对齐明细页 `RecordRowCard`（方向箭头 / 主标题 / 副行 /
  `accountLabel` 带卡号 / 红绿金额 / 划线原价与优惠标签 / 日期），
  删两个「去明细」按钮。复用第 28 批后一直闲置的组件，不重写数据层。
- **Q5B**：全局 M3 主题补浅蓝灰底 `F4F6FB` / 纯白卡 / 柔和深灰蓝文字 /
  清新蓝 `primary = 5B7CFA`（`LedgerColors.Primary` 同步）；
  红绿语义色与反转开关零改动；全 23 个含 Card / background 的文件观感变化
  如实登记并列真机待验。
- **Q6A**：`StatsScreen` 签名只剩 `onOpenCategories`，`LedgerApp` 删三块
  `detailVm.filterBy* + navigate("detail")`；`DetailViewModel` 三方法保留不删
  （两个活跃 change 正在改明细侧）。§7.26/§7.29/§7.30 那套跨 Tab 契约
  不再被统计侧触发。
- **口径零改动**：`ChartData` / `InsightData` / `StatsDrillRange` /
  `StatsLegend` / `RecordEntity` / `AppDatabase version = 7` /
  既有 6 条收支聚合 SQL 全部不动；零改表 → **v0.2.48 直接覆盖安装**。
- **验证**：8 个静态检查全 PASS（重写 `check_stats_merge.py` 断言撤回三处、
  只分类、灰条、折叠只读卡、页内 sheet、全局配色、零改表、8 条 MODIFIED）；
  `check_stat_rules.py` marker 加新查询；`StatsLegendTest` 补 2 条共 9 条。
  spec delta **8 MODIFIED + 4 ADDED = 12 条 / 42 Scenario**，
  每条 ≥1 Scenario、含 RFC2119、标题唯一，8 条 MODIFIED 全部命中基线，
  ADDED 与既有 284 条零冲突；删掉第 68 批 ADDED「蓝底身份区与双 Tab」。
- `polish-stats-like-yiyu` 仍待使用者明确说「可以归档」
  （历史，第 73 批已归档）；其余 6 个进行中 change 与 3 个已归档 change 未动
  （历史时点状态）。

### 第 69 批实测（v0.2.49 出包）

- 实现 `d4db6260c8c6`（18 文件 / blob 585）→ 诊断 `fef56373` →
  修复 `c8440eb34cb4`（2 文件，`build.yml` 逐字节恢复）。
- push CI：首轮 `45552642980` failure（KSP 缺列）→ 修复后
  `45553250628` **success**；出包 CI `45553797437` success（28 步无染绿）。
- tag `v0.2.49` → `c8440eb34cb4`；Release 附件
  `offline-ledger-v0.2.49-release-c8440eb3.apk`
  （3463448 B，SHA256 `9b72ee069c8e422646b3047d521bdcf9f0e4f785aedb33dfcf25d982f930daf4`），`state=uploaded` + `digest` 与 notes 一致。
- artifacts 3 个、`mapping.txt` 留存；坚果云落盘 job logs 403 无法确认。
- **唯一缺陷**：扩 `DrillRow` 漏了第 13 批 `insightCategoryDetailRows`
  同样返回该类型，Room 要求非空新列 MUST 出现在 SQL 结果里；
  已补齐 LEFT JOIN 与全部新列。诊断 comment 删除 404（PAT 权限不足），
  挂在中间 commit 上，内容仅 CI 日志，如实登记。
- 触发与轮询拆分生效，单次 dispatch、无重复发布。
- 三个已归档 change 与 6 个进行中 change 未动；`polish-stats-like-yiyu`
  仍待使用者明确说「可以归档」（历史，第 73 批已归档）。

## 第 70 批：分类图三条观感优化（change `polish-stats-like-yiyu` 再修订，v0.2.50）

- **触发**：3 张一羽真机分类占比截图 + 三条反馈；沿用已授权工作模式直接做完出包。
- **① 标题**：左上角改「蓝色竖条 + 粗体纯文本『大类』/『小类』 +
  **独立自绘 ⇄ 图标按钮**」，删 `FilterChip` 口径标签；
  **不加**截图右上「支出 ⇌」按钮、**不加回**蓝底 TopBar /「分析 / 概览」Tab。
- **② 配色根因**：`background` 从 `F4F6FB`（太浅偏蓝）改**中性浅灰** `F2F3F7`；
  新增 `StatsCard` 统一出口显式纯白 + **零 M3 tonalElevation** + 16dp 圆角，
  统计页 7 处 `Card(` 全量替换 —— M3 `Card` 默认 1.dp elevation 会把纯白染成
  淡蓝灰，这才是「主体不突出、边界糊」的根因。靠灰底/白卡/gap/圆角形成边界，
  不新增阴影或描边；`ExpenseRed` / `IncomeGreen` / 反转开关零改动。
- **③ 环外指示线**：撤回第 68/69 批两次「明确未做」；
  Canvas `drawLine`/`drawCircle` 画斜引线 + 水平折线 + 端点圆点，
  普通 `Text` + `onSizeChanged` + `absoluteOffset` 标「名称 百分比」，
  同色、同侧去重叠。零 `drawText` / `TextMeasurer` / `FlowRow` / 实验性 API。
  环半径 `0.78→0.60f`、图高 `210→250dp`，点击命中与绘制同源。
- **口径零改动**：`StatsViewModel` / `ChartData` / `RecordDao` / `InsightData` /
  `StatsLegend` / `StatsDrillRange` / `version = 7` 全部不动；
  图例灰条、折叠只读卡标签、页内 sheet 下钻、合计警告置顶全保留 →
  **v0.2.49 直接覆盖安装**。
- **验证**：delta 12 条 / 45 Scenario（2 条 ADDED 重写 + 1 条 MODIFIED 措辞），
  8 条 MODIFIED 命中基线、ADDED 与既有 284 条零冲突；
  八个静态检查全 PASS（新增断言新三要素与「不加回」项）。
- `polish-stats-like-yiyu` 仍待使用者明确说「可以归档」
  （历史，第 73 批已归档）；其余 6 个进行中 change 与 3 个已归档 change 未动
  （历史时点状态）。

### 第 70 批实测（v0.2.50 出包）

- 实现 `933f5fda0d63`（12 文件 / blob 585）→ 诊断 `864f5835` / `4ceace1a`
  → 修复 `2d0301e77122`（2 文件，`build.yml` 逐字节恢复）。
- push CI：首轮 `45557524260` failure（漏 `size` / `Offset` import）→
  修复后 `45558262022` **success**；出包 CI `45558932688` success（28 步无染绿）。
- tag `v0.2.50` → `2d0301e77122`；Release 附件
  `offline-ledger-v0.2.50-release-2d0301e7.apk`
  （3463448 B，SHA256 `4465783f01b712de8e232520276787528bbf869b1273b5cc5e0277c17ad58180`），`state=uploaded` + `digest` 与 notes 一致。
- artifacts 3 个、`mapping.txt` 留存；坚果云落盘 job logs 403 无法确认。
- **唯一缺陷**：新增自绘图标漏补两条 import，非设计问题；
  两个诊断 comment 删除 404（PAT 权限不足），挂在中间 commit 上，如实登记。
- 触发与轮询拆分生效，单次 dispatch、无重复发布。
- 三个已归档 change 与 6 个进行中 change 未动；`polish-stats-like-yiyu`
  仍待使用者明确说「可以归档」（历史，第 73 批已归档）。

## 第 71 批：半箭头切换图标 + 指示线不交错（change `polish-stats-like-yiyu` 再修订，v0.2.51）

- **触发**：真机两条——切换图标要一羽「上半尖 / 下半尖」造型；
  饼图连接线交错，「实在解决不了，连接线只连接 top3?」。
- **① 图标**：`SwitchLevelIcon` 从两条完整三角箭头（6 条 `drawLine`）
  改为半箭头 `⇌`（上尖只上半、下尖只下半，4 条 `drawLine`）；
  仍是 Canvas 自绘，按钮 / 标题三件套零改动。
- **② 交错根因**：第 70 批标签 y 下推后**折点 y 未同步**，
  「水平折线」实际是斜线；`last` 固定 10dp 无谓下推顶部标签、无上界 clamp。
  修法：每侧按 `anchor.y` **保序** → `maxOf` 最小间距（首项不推）→
  整体 `shift` + `coerceIn(pad, h-pad)` → 折点 x 固定且 `knee.y == y`，
  水平段严格水平、圆点与文字同 y；`GuideLine.y` 改回 `val`、`p1/p2` 改 `anchor/knee`。
- **Top3 兜底**：`capacity = (图表高 - 2*pad) / minGap + 1`（250dp 时单侧约 12），
  只在某侧标签数真的超过容量时按金额降序 `take(3)`；
  正常 4~6 类全量标注，环与图例始终全量，降级保留全局 index 不串色。
- **口径零改动**：`StatsViewModel` / `ChartData` / `RecordDao` / `InsightData` /
  `StatsLegend` / `StatsDrillRange` / `LedgerTheme` / `version = 7` 全部不动；
  标题三件套、灰底白卡零 elevation、图例灰条、折叠只读卡、页内 sheet 全保留 →
  **v0.2.50 直接覆盖安装**。
- **验证**：delta 12 条 / **48 Scenario**（1 条 MODIFIED + 1 条 ADDED 措辞），
  8 条 MODIFIED 命中基线、ADDED 与既有 284 条零冲突；
  八个静态检查全 PASS（新增半箭头 4 条 drawLine、严格水平段、保序、
  动态容量、`var y`/`p2` 残留列为 FAIL）。
- `polish-stats-like-yiyu` 仍待使用者明确说「可以归档」
  （历史，第 73 批已归档）；其余 6 个进行中 change 与 3 个已归档 change 未动
  （历史时点状态）。

### 第 71 批实测（v0.2.51 出包）

- 实现 `8e010830ec16`（10 文件 / blob 585），**一次成包**，无诊断 / 修复 commit。
- push CI `45562181037` **success**（19 步）、出包 CI `45562758315` success（28 步无染绿）；
  `build.yml` 全程零改动。
- tag `v0.2.51` → `8e010830ec16`；Release 附件
  `offline-ledger-v0.2.51-release-8e010830.apk`
  （3463448 B，SHA256 `13989c874dccfb4316423950a0871be6ab2f01065a32f6b68cd5720c1c04b482`），`state=uploaded` + `digest` 与 notes 一致。
- artifacts 3 个、`mapping.txt` 留存；坚果云落盘 job logs 403 无法确认。
- 三个已归档 change 与 6 个进行中 change 未动；`polish-stats-like-yiyu`
  仍待使用者明确说「可以归档」（历史，第 73 批已归档）。

## 第 72 批：径向折点 + 小细淡切换图标（change `polish-stats-like-yiyu` 再修订，v0.2.52）

- **触发**：4 张真机对比图（一羽小类 5/12 类 vs 我们的大类 7 / 小类 12 类）
  +「线还是存在交错」「切换箭头太大和丑了，很突兀」。
- **① 指示线（撤回第 71 批固定 x 竖线）**：定位到真因是
  `kneeX = cx ± (outer+lead)` 把同侧所有折点排到一条竖线，
  小扇区挤在窄角度时扇形汇聚成交错；且第 71 批按图表高度算 capacity
  没兜住图四。本批折点改为**每个扇区沿自身中点角的 `radialR` 径向点**，
  `anchor→knee` 是从圆心发散的径向短线（数学上永不相交），
  `knee→(endX, knee.y)` 严格水平、标签 `y = knee.y` 贴线之上 16dp，
  **取消一切标签 y 下推 / 整体平移 / pad clamp**。
  降级判据改用**实际最小相邻折点 y 间隔**（<18dp 才按金额 Top3，
  仍挤则继续减到不交错或只剩 1 条），环与图例始终全量。
- **② 图标**：半箭头形状不变，改 14dp / 1.2f 细线 /
  `CategoryHeaderBlue` 55% 浅蓝灰 / 24dp 按钮盒，紧贴文字、不再抢标题。
- **口径零改动**：`StatsViewModel` / `ChartData` / `RecordDao` / `InsightData` /
  `StatsLegend` / `StatsDrillRange` / `LedgerTheme` / `version = 7` 全部不动；
  环半径 0.60f、点击命中、标题三件套、灰底白卡零 elevation、图例灰条、
  折叠只读卡、页内 sheet 全保留 → **v0.2.51 直接覆盖安装**。
- **验证**：delta 12 条 / **51 Scenario**（1 条 MODIFIED + 1 条 ADDED 措辞），
  8 条 MODIFIED 命中基线、ADDED 与既有 284 条零冲突；
  八个静态检查全 PASS（新增径向折点、`minAdjacent`、`dropLast(1)` 断言，
  并把 `kneeX` / 高度 capacity / y 下推残留列为 FAIL）。
- `polish-stats-like-yiyu` 仍待使用者明确说「可以归档」
  （历史，第 73 批已归档）；其余 6 个进行中 change 与 3 个已归档 change 未动
  （历史时点状态）。

### 第 72 批实测（v0.2.52 出包）

- 实现 `41178b770198`（10 文件 / blob 585），**一次成包**，无诊断 / 修复 commit。
- push CI `45566149432` **success**（19 步）、出包 CI `45566884630` success（28 步无染绿）；
  `build.yml` 全程零改动。
- tag `v0.2.52` → `41178b770198`；Release 附件
  `offline-ledger-v0.2.52-release-41178b77.apk`
  （3463448 B，SHA256 `45f4a2fdfbd4f91d3620d5af81e280e3ba757e879a29a9ab521ffe45e2a57c47`），`state=uploaded` + `digest` 与 notes 一致。
- artifacts 3 个、`mapping.txt` 留存；坚果云落盘 job logs 403 无法确认。
- 三个已归档 change 与 6 个进行中 change 未动；`polish-stats-like-yiyu`
  仍待使用者明确说「可以归档」（历史，第 73 批已归档）。

## 第 73 批：`polish-stats-like-yiyu` 归档（2026-11-25）

- 使用者明确「可以归档」。只归档 `polish-stats-like-yiyu`（第 68–72 批，
  统计页参考一羽的 5 轮修订）；**其余 6 个进行中 change 未动**。
- **12 条 delta（8 MODIFIED + 4 ADDED）/ 51 Scenario** 全部折叠进主 spec：
  8 条按标题整块替换、4 条按标题追加，零缺失、零冲突。
  主 spec **269 → 273 条 Requirement / 525 → 551 个 Scenario**，
  标题唯一、每条 ≥1 Scenario + RFC2119。
- 四件套移入 `openspec/changes/archive/2026-11-25-polish-stats-like-yiyu/`。
- `check_stats_merge.py` 适配归档后状态（活跃目录优先、否则读归档副本），
  并新增断言主 spec 已含第 72 批径向折点措辞；8 个静态检查全 PASS。
- **零代码 / 零资源 / 零规格语义变化，不出新包**：v0.2.52 仍是最新安装包，
  tag / Release / digest 不变。§8 第 45–72 批真机待验项整体继承，归档不是验收。
- 归档 CI `45582635089` completed success（19 步，docs-only）；
  复核数据见 `openspec/归档报告.md` §7。

### 归档后待办：Firefly III 导入两条问题（历史，第 74 批已修）

- ① 分类映射下拉只有「按原名自动新建 / 不设分类」；
  数据模型 `FireflyCategoryChoice.targetRoot` 其实支持「复用一级」，
  `SettingsViewModel` 也只在同名一级分类时自动预填，使用者无法主动选
  预制或已有分类，也无法把 FF3 二级映射到已有二级分类。
- ② 账户映射到已有账户时，期初由 `overwriteOpeningForExisting` 开关控制
  （默认关闭 → 跳过）；开关开启时还有一个隐蔽前置条件
  `targetName == name`，改名映射会静默不覆盖。
  详见本轮分析回复，方案待使用者拍板。

## 第 74 批：Firefly III 映射补全（change `refine-firefly-mapping`，v0.2.53）

- **触发**：第 73 批归档后核查出两条 Firefly 导入问题 + 使用者
  Q1A / Q2A / Q3A / Q4A，追加硬约束「分类用分类选择器，不要下拉框一个个分类选」。
- **① 分类（Q1A）**：复用零改动的 `CategorySelectDialog`
  （搜索 + 左分组导航 + 右 4 列彩色网格、按 `RecordType` 过滤），
  按 `CategorySelectChoice.categoryId` **按 id** 写入
  `FireflyCategoryChoice.targetCategoryId` / `targetDisplayName`；
  可映射预制或已有的一级 / 二级。`⋯` 下拉只留两个动作，不含任何分类。
  `importFirefly` 按 id 命中后 MUST NOT 再按名字建/复用或挂新子类；
  类型不一致 / 目标不存在报错整批回滚。同名一级自动预填也改按 id。
- **② 期初（Q2A）**：`FireflyMapping` 布尔开关 →
  `FireflyOpeningPolicy { KEEP, OVERWRITE, ADJUST }`，默认 `KEEP`。
  `ADJUST` 不改 `initialBalanceCents`，按 `FF3期初 − 当前期初` 走
  `BalanceAdjustmentEntity(source = FIREFLY_OPENING)`，
  终值与覆盖一致但历史起点不变；插入前查同账户同 source 调整做幂等，
  防第二次导入重复累加。
- **③ 暗条件（Q3A）**：删掉 `targetName == name`，改名映射同样生效，
  预览页明示覆盖会平移历史余额。
- **④ 预览**：`FireflyImportState` 加 `openingBySource`（与 repository 同口径），
  账户行显示「当前期初 ¥X · FF3 期初 ¥Y / 无（不动）」，不加新 DAO 查询。
- **零升表**：映射模型只在内存，`AccountEntity` / `CategoryEntity` /
  所有 DAO / `version = 7` / `Migrations.ALL` / 备份 DTO /
  CSV 复合匹配键 / FF3 幂等键全不动 → **v0.2.52 直接覆盖安装**。
- **验证**：新建 change 四件套（2 条 ADDED / 15 Scenario），
  新增第 9 个静态脚本 `check_firefly_mapping.py`；
  `docs/FireflyIII导入说明.md` 同步三态与选择器口径，
  并把末尾过时的 `version = 2` 订正为现行 `version = 7`。
- 4 个已归档 change 与其余 6 个进行中 change 未动；
  `refine-firefly-mapping` 仍待使用者明确说「可以归档」。

### 第 74 批实测（v0.2.53 出包）

- 四件套 + 实现 `644546b906de`（13 文件 / blob 590）；首轮 push CI
  `45586904827` 挂在 `Unresolved reference 'Cents'` —— 包名误写
  `engine.Cents`，实际 `core.money.Cents`。日志 403，临时给 `build.yml`
  加日志回写 comment 诊断两次（第一次被 `--stacktrace` 淹没），
  用完**逐字节恢复官方原版**、总 blob 回到 590 无残留。
  两条诊断 comment 删除返回 404（PAT 权限不足），挂在中间 commit 上。
- 修复 `ab7d9f78d20a` → push CI `45588221397` **success**（19 步）；
  出包 CI `45589137394` success（28 步无染绿）。
- tag `v0.2.53` → `ab7d9f78d20a`；Release 附件
  `offline-ledger-v0.2.53-release-ab7d9f78.apk`
  （3463448 B，SHA256 `55b983cabeb26070eeeb597a3f2e3b6fe500589b98f30b86ec931f79c2502ee7`），`state=uploaded` + `digest` 与 notes 一致。
- artifacts 3 个、`mapping.txt` 留存；坚果云落盘 job logs 403 无法确认。
- 4 个已归档 change 与其余 6 个进行中 change 未动；
  `refine-firefly-mapping` 仍待使用者明确说「可以归档」。

## 第 75 批：账单多标签（change `add-record-tags`，阶段 0 对齐）

- **触发**：「预制分类加利息 / 转账给老婆怎么分类」→ 核查答「利息已预制在
  `收入 → 理财收益 → 利息`（id 33001）」、转账无分类字段；
  使用者追问标签与多标签是不是同类 App 标配。
- **核查**：一羽 v4.3.0 起支持 `#tag`（CSV 多标签逗号分隔、最多 8 个），
  Firefly III 把 tags 与 budgets / categories 并列且支持一笔多标签；
  「快捷标签写进备注靠搜索」是伪标签。分类互斥、标签交叉，
  多标签合计会超过总支出 → 标签维度 MUST NOT 硬算百分比。
- **五项对齐（使用者「按你拟的」全放行）**：Q1A 关联表多标签
  (`tags` + `record_tags`)；Q2A 全链路含 Firefly tags 落标签、统计标签维度、
  备份/CSV/Firefly/回收站四条往返；Q3A 独立标签管理页 + 预置
  「给老婆 / 家用 / 旅行」；Q4A `version = 8`、`Migrations.ALL` 仍空、
  **覆盖安装开库失败，必须先导出备份再卸载重装**；Q5A 利息不动、
  预制分类清单逐字段零改动。
- **规格**：新建 change `add-record-tags`，7 个文件，
  **9 条 Requirement（6 ADDED + 3 MODIFIED / 27 Scenario）**；
  3 条 MODIFIED 整块替换基线过时条文（`version SHALL 为 1 / 5 / 2` → 8）。
  新增第 10 个静态脚本 `check_record_tags.py`。
- **状态**：四件套与脚本落本地、10 个静态检查全 PASS、
  标题与 273 条基线零冲突；**停在推送门禁**，未推远端、未改 App 代码、
  `version` 仍是 7、包仍是 v0.2.53。
- 7 个进行中 change 与 4 个已归档 change 未动；
  `refine-firefly-mapping` 仍待使用者明确说「可以归档」。

### 第 75 批实现回填（v0.2.54）

四件套推 `01fe4e2a6b54` 后完成编码：新增 `TagEntity` / `RecordTagCrossRef` /
`TagDao` / `TagNames` / `TagPickerDialog` / `TagManagerScreen` / `TagChips`，
改 22 个既有文件（AppDatabase / SeedCallback / Trash / Mappers / Repository /
备份 DTO / CSV / Firefly / RecordDao / RecordFilter / PagingSource /
DetailViewModel / FilterSheet / Editor VM + Dialog / DetailScreen /
RecordDetailPage / StatsScreen / LedgerApp / LedgerDi / SettingsScreen /
FireflyImportScreen）。`version = 8`、版本号 `0.2.54`、`Migrations.ALL` 仍空。
实现偏差两处已在 design 登记：筛选改单值 `tagName`、筛选面板用输入框而非 chips。
预制分类清单逐字段零改动。10 个静态检查全 PASS。

### 第 75 批交付实测（v0.2.54）

push CI `45644673082`、出包 CI `45646127262` 双全绿，tag `v0.2.54 → fda2826a9053`。
APK `offline-ledger-v0.2.54-release-fda2826a.apk` / 3,496,216 B /
SHA256 `b3df463720d39f9d46a5b90ade25de84fed404a66ac0b82b365e1023c8010e46`，
Release body 已追加「version 8 覆盖安装不适用、先导出再卸载重装」警示。
三轮 CI 失败根因：可空 `formatCents`、漏 Hilt `provideTagDao`、单测 HEADER 15→16 断言；
均已修复并加静态断言 / 新增 `TagRoundTripTest` 8 场景。
`build.yml` 逐字节恢复、诊断 comment 删除返回 204。

### 第 76 批（v0.2.55）

新建 change `refine-tag-filter-chips`（1 MODIFIED + 3 ADDED / 10 Scenario）。
明细行标签轻量行内标记、筛选面板标签改整行选择器、顶部所有生效筛选条件统一为可独立清除的 chips；
`RecordFilter` 加 `FilterField` / `clearField()` 单一联动出口，`activeCount()` 补 `tagName`（顺带修真 bug）。
零改表（`version = 8` 不变）→ 覆盖安装。新增 `FilterChipClearTest` 10 个纯 JVM 场景、
静态脚本 `check_filter_chips.py`。预制分类、四条标签往返、统计口径全部零改动。

### 第 76 批交付实测（v0.2.55）

push CI `45741381026`、出包 CI `45741996379` 双全绿，tag `v0.2.55 → 403818878a8c`。
APK `offline-ledger-v0.2.55-release-40381887.apk` / 3,496,212 B /
SHA256 `be0372ea1add27df08814ed2f609f37ff0349ca5df56767db5336884dfb92340`。
零改表 → v0.2.54 可直接覆盖安装。一次成包、无诊断 commit、`build.yml` 无临时改动。
新增 `FilterChipClearTest` 10 场景与 `check_filter_chips.py`；11 个静态检查全 PASS。

### 第 77 批（v0.2.56）

新建 change `rethink-record-entry-layout`（7 MODIFIED + 3 ADDED / 20 Scenario）。
记一笔首屏分层：唯一「更多 ›」+ `MorePanel` 收纳模板/标签/优惠/备注/不计入/联想；
账户与模板改单按钮 + 既有全量弹层；对方与描述改无边框内联；分类快捷栏保留。
Q4B 全 App 上 API 31+ 动态色（可一行回退）+ edge-to-edge（根 safeDrawingPadding、
Scaffold insets=0、记一笔 Dialog 单独避让）。零改表 → 覆盖安装。
新增静态脚本 `check_record_layout.py`；动态色与一羽静态板并存的「两套蓝」代价已登记。

### 第 77 批交付实测（v0.2.56）

push CI `45746395557`、出包 CI `45747016651` 双全绿，tag `v0.2.56 → 7e68e83188c2`。
APK `offline-ledger-v0.2.56-release-7e68e831.apk` / 3,512,596 B /
SHA256 `58f5cf237e806adcaf15b060c0eb2c1f48fcd20e29b58f900873fbace455ec83`。
零改表 → 覆盖安装；一次成包、无诊断 commit、`build.yml` 无临时改动。
新增 `check_record_layout.py`；12 个静态检查全 PASS。出包轮询一次查询层超时，
短调用独立复查确认 success，未重发触发。


### 第 78 批（v0.2.57）：视觉规范适配试验分支

按视觉规范审阅结论落地三项真缺口 + 一套 token，**不推 main、单独分支出 debug 包供真机验证**。
新增 `ui/theme/LedgerDesignTokens.kt`（LedgerShapes / LedgerSpacing / LedgerType，金额样式统一 `tnum`）；
`LedgerTheme` 加 `darkTheme`（默认跟随系统）+ 深色静态板，`LedgerColors` 升为可观察调色板并在
`SideEffect` 同步当前 ColorScheme；`CategoryHeaderBlue` 改读可观察主色以收敛第 77 批登记的两套蓝。
统计页 / 明细 / 交易详情金额接 `LedgerType`；统计卡与 9 处硬编码浅底/白卡改读表面色。

**明确不做**：删分割线、明细与记一笔卡片化、彩色图标扩范围、`Icons.Rounded`、
CompositionLocal 替换语义色、缩放动画。零改表、零新增依赖、零 permission 变化。
既有 Requirement 的行为语义（分割线 / 纯行网格 / 4 Tab / 彩色图标范围 / 零改表）未删改；
归档时按 `AGENTS.md` §5 对 7 条被行为改动影响的 Requirement 做 MODIFIED、新增 3 条 ADDED，
见 `openspec/changes/archive/2026-11-26-add-visual-theme-tokens/`。
静态脚本断言随版本与主题机制同步更新（`check_record_layout.py` / `check_stats_merge.py`）。

### 第 79 批（v0.2.58）：v0.2.57 真机反馈修复

两条反馈均源于第 78 批自身：① 统计卡容器改读 `scheme.surface` 后与 Scaffold 的
`scheme.background` 在动态浅色下同色 → 卡片分界消失；② 6 处整块蓝底顶栏在新动态主色下更突兀。
修复：`LedgerColors` 拆出 `Background` / `CardSurface` / `OnSurface` 三个独立语义；
`dynamicWithNeutralSurface()` 让动态浅色只借用强调色，中性槽位套回第 70 批静态值；
统计卡容器固定纯白、间距回 16dp；6 处顶栏与资产页身份区改中性白卡 + `onSurface` 文字，
主色只保留小面积点缀（小竖条 / 进度条 / FAB / 选中态 12% 底）。

**范围不变**：分割线、纯行网格、4 Tab、彩色图标范围、记一笔首屏、零改表、
零新增依赖、零 permission 变化；既有 Requirement 的行为语义未删改，
归档时按流程做 MODIFIED / ADDED（见 §7.62 归档记录）。
真机反馈两条已修复并交付复验，change 已归档、试验分支已 fast-forward 合并进 main。

### 第 78 / 79 批归档（2026-11-26）

真机反馈修复后按 `my-app-workflow` 流程归档 change `add-visual-theme-tokens`：
delta 合并回 `openspec/specs/reporting-ui/spec.md`（ADDED 3 / MODIFIED 5）与
`openspec/specs/category-stats/spec.md`（MODIFIED 2），change 文件夹移入
`openspec/changes/archive/2026-11-26-add-visual-theme-tokens/`。
四件套含 `proposal.md`（五项对齐结论）/ `design.md`（考虑过的其他方案）/
`tasks.md`（如实标注「实施中途补写，属流程违规」）/ 两份 delta spec。

**流程合规**：第 78 / 79 批当时按「直接改，别走流程」执行，属
`my-app-workflow/踩坑清单.md` §4.1「跳流程」；归档时补齐四件套与 delta，
未粉饰为按部就班。归档前修正了 `project.md` 与活文档里
「既有 Requirement 一字未动 / 不 MODIFIED 主 spec」的过期表述，避免规格腐化（§4.3）。

**合并**：试验分支 `feature/visual-tokens-and-dark-theme` 相对 `main`
`ahead_by 2 / behind_by 0`，按 fast-forward 合并，`main` 不产生额外 merge commit。
tag `v0.2.57` / `v0.2.58` 均落在合并后的 main 历史上。

### 第 80 批（v0.2.59）：记一笔 chips 直达 + 与第 77 批 change 一并归档

真机对照一羽记账截图后，使用者确认：A 单行 5 枚 chips / 并进
`rethink-record-entry-layout` 同一个 change 一起归档 / 收款方联想放回输入框下方。

**改动**：撤掉第 77 批的「更多 › + MorePanel」层；键盘上方固定单行 5 枚 chips
（账户 / 模板 / 备注 / 标签 / 优惠或手续费），每枚 ≥40dp 点击区、编辑态带旧值摘要；
「不计入收支」并入备注 sheet。账户从首屏表单行移到 chips（默认账户预填、低频），
sheet 改两列网格 + 余额 + 搜索；模板改一羽式底部 sheet，点一项预填并关闭，
从 3～4 次点击压回 2 次。底部 sheet 统一复用 `Dialog + 底部对齐 Surface`，
不引实验性 API。收款方联想 / 常用回到输入框正下方一条 40dp 内联条，
仅聚焦或有内容时出现，常用与联想互斥共用一条，ViewModel 零改动。

**范围不变**：分类快捷栏、描述首屏可见、整数分键盘、金额真相源、模板「预填草稿」
语义、标签关联表、统计口径、备份/CSV/Firefly 往返、零改表（`version = 8`）、
零新增依赖、零 permission 变化、4 Tab 导航。一羽只借交互，不借报销 / 应付等
本项目没有的业务字段。

**流程**：本批按 `my-app-workflow` 走阶段 0 对齐（五项结论 + 三项确认）后才动文件，
与第 77 批 change 合并修订四件套与 delta 后一并归档：7 条 MODIFIED 整块改写最终形态，
ADDED 调整为「键盘上方芯片直达」「联想条与输入框同屏」「动态色」「edge-to-edge」，
并与 privacy-security ADDED 一起合并回 `openspec/specs/`。
归档目录 `openspec/changes/archive/2026-11-26-rethink-record-entry-layout/`。

**归档与合并实测**：实现 commit `47c2df67`（push CI `45789627485` / 出包 CI
`45789650969` 双全绿，Release `v0.2.59`）；随后按 `AGENTS.md` §5 把 delta 合并回
`openspec/specs/reporting-ui/spec.md`（7 MODIFIED + 4 ADDED）与
`openspec/specs/privacy-security/spec.md`（1 ADDED），change 移入 archive，
12 个静态检查全 PASS，逐块比对正文一致。试验分支 `feature/record-entry-chip-bar`
相对 `main` 零落后，按 fast-forward 合并，不产生 merge commit。

### 第 81 批（v0.2.60）：转账账户常驻 / 一键清空补齐 / 坚果云上传恢复

真机反馈两条：描述与备注框没有删除叉号；转账态转出/转入账户不该折叠。
按流程新开 change `polish-transfer-accounts-and-clear-fields`，阶段 0 五项对齐
+ 使用者三项确认（只改转账态 / 不做 ⇅ 互换 / 移除转账账户 chip）后才动文件。

**改动**：抽 `ClearFieldIcon` 统一交易对方 / 描述 / 备注 / 账户搜索四处一键清空
（36dp 容器、18dp Icon、有内容才显示、不撑高 40dp 行），补齐既有 spec
「三个输入框一键清空」的实现缺口，并 MODIFIED 掉同一条 Requirement 里残留的
「『更多』展开区」过期段落。转账态首屏新增两张中性卡片常驻（转出 / 转入），
点卡锁定 `AccountPickerSheet` 的 target、sheet 内不再显示分段；
转账态 chips 由 5 枚改为 4 枚（移除「转出/转入」），支出/收入态仍 5 枚。
零新增图标依赖、零改表、零新增依赖、零 permission 变化。

**坚果云上传回归排查（认账）**：`release.yml` 的 `upload_nutstore` 默认 `true`
且步骤只认该 input，workflow 与 secrets 均未坏；v0.2.57–59 三次出包步骤为
skipped，根因是本会话每次 `workflow_dispatch` 全量覆盖 inputs 时显式传了
`"upload_nutstore":"false"`。v0.2.56 及之前均 success。
本批 dispatch 恢复为 `true`，并在 `check_workflow_syntax.py` 加两条断言
（默认值必须为 true、步骤必须绑定该 input）作为可执行防范。

**归档与合并实测**：实现 commit `ac217e94`（push CI `45807437321` / 出包 CI
`45807462243` 双全绿，坚果云 job step `success`），Release `v0.2.60` 产物
3,512,600 B / SHA256 `2fbce018…`。归档时 delta 真的合并回
`openspec/specs/reporting-ui/spec.md`（5 MODIFIED + 1 ADDED），逐块比对正文一致；
12 个静态检查全 PASS。试验分支 `feature/transfer-account-cards` 相对 `main`
零落后，按 fast-forward 合并，不产生 merge commit。

### 第 82 批（v0.2.61）：chips 非等宽 / 账户图标接回 / 本机导入

真机反馈三条后，使用者五项拍板：① chips 不等宽（模板 / 标签窄、账户宽，
模板选中后文字不跟着变，标签只显示数量，窄项调顺序）；② 当前是测试数据、
**直接卸载重装**（允许升表）；③ 分类自定义图标暂不考虑，后续直接更新版本
追加 Tabler 预置；④ 导入按推荐（透明底 PNG → 单色剪影）；⑤ 不进备份。

**改动**：`EntryChipBar` 改 `EntryChip(label, weight, hasValue, onClick)` 非等宽，
收支态 账户→备注→优惠→标签→模板（2.2/1.7/1.3/0.9/0.9），转账 4 枚；
模板 / 备注 / 优惠固定短标签，标签只显示「标签 / #N」，有值改右上角小圆点，
完整值进 sheet。账户选择与转账两卡接回既有 `AccountIconBox`（44dp + 放大角标），
**删掉余额行**，卡号与卡种降为次要小字。

**升表**：`AccountEntity.iconRef` + `AppDatabase.version = 9`，
`Migrations.ALL` 保持空数组（使用者明确卸载重装，覆盖安装会开库失败）。
`iconRef` 支持 `null`/`auto` 按名推断、`preset:<key>`、`custom:<uuid>`；
编辑账户时随保存一次写回。备份 DTO **不扩字段**（不进备份，恢复后回退自动图标）。

**本机导入**：新增 `AccountCustomIcons`，复用既有 SAF + `contentResolver.openInputStream`，
只收透明底 PNG；裁方 → 单色剪影 → 128×128 白圆底 + 56% 内缩 PNG，
与第 64 批 26 个预置账户 PNG 同构，写进 `filesDir/account-icons/`。
账户编辑页提供「预置 / 导入 PNG / 自动」三入口与 26 项预制网格。
分类按第 3 项**不提供导入入口**，`CategoryIconCatalog` 与 90 个 Tabler 零改动。

**范围**：零新增 Gradle 依赖、零 `INTERNET`、零运行时权限、零 Coil/Glide /
SVG 解析库；4 Tab、分类快捷栏、联想条、聚合 SQL、CSV/Firefly 往返零改动。
`assets/NOTICE` 新增 [D] 段区分「本机导入」与「随包分发」授权口径。
6 个静态脚本的升表锁统一收到 9，12 个静态检查全 PASS。
**归档与合并实测**：实现 `3cc82d04` → 诊断 `5e7ddff` → 修复 `c2c1e852`
（首轮 CI 编译报错 `AssetsScreen.kt` 缺 `size` import，已补并还原临时诊断
workflow）；push CI `45819220312` / 出包 CI `45820077404` 双全绿，
坚果云 job step `success`。Release `v0.2.61` 产物 3,513,304 B /
SHA256 `2ace5477…`。归档时 delta 真的合并回 `reporting-ui`
（4 MODIFIED + 2 ADDED）与 `privacy-security`（1 ADDED），逐块比对正文一致；
12 个静态检查全 PASS。试验分支相对 `main` 零落后，fast-forward 合并。

### 第 83 批（v0.2.62）：账户选择器双布局 + 通用选择器收口

真机两条反馈后四项拍板：① 默认「全局排序」；② 分组 = `AccountType` 四组固定序
+ 组内 `sortOrder`、全局 = `quickOrder`，切换后同一卡位置不同属预期；
③ 布局选择跨启动持久化；④ 复用范围连明细筛选、统计筛选一起换。

**改动**：新增 `ui/components/AccountSelectSheet.kt` 作为账户选择唯一通用出口，
提供「全局排序 / 按类型分组」两种布局（`AccountPickerLayout`），
布局存 `LedgerPrefs.accountPickerLayout`（不进 Room / 备份 / Migration，
version 仍 9）。每格沿用第 82 批 44dp `AccountIconBox` + 次要小字、不显示余额；
搜索按 `accountBaseLabel`，搜索命中跨组平铺。
`accountSecondaryLabel` 上提为 `ui.components` public 唯一组合点。

**复用**：记一笔 `AccountPickerSheet` 改薄封装；模板与周期规则表单撤掉全仓最后一
份 `DropdownSelector`，分类接 `CategorySelectDialog`、转出/转入接
`AccountSelectDialog` 并补「不指定」；明细筛选 `"account"` 分支换通用选择器
（统计账户排行下钻走同一份 `FilterSheet`，自动覆盖）。`CategorySelectDialog`
本体零改动，活跃 change `record-category-picker-and-root-select` 不碰。

**范围**：零改表、零新增依赖、零 `INTERNET`、零运行时权限、零新图标资源；
4 Tab、分类快捷栏、转账两卡、聚合 SQL、CSV/Firefly 往返、备份 DTO 零改动。
`check_record_layout.py` 同步断言目标并加 14 条第 83 批校验，
12 个静态检查全 PASS。本批**没有升表**，可直接覆盖 v0.2.61。
**归档与合并实测**：实现 `3acc8ad8`，push CI `45831228592` 全绿。
首次出包 run `45832141371` 在「创建 tag 并发布 Release」step `exit 128`
（GitHub 侧瞬时 git push 故障，前 19 步全绿、tag/release 均 404，未改任何代码），
原样重跑 run `45833836043` 全绿，坚果云 job step `success`。
Release `v0.2.62` 产物 3,513,300 B / SHA256 `300ab0f9…`。
归档时 delta 真的合并回 `reporting-ui`（3 MODIFIED + 2 ADDED）与
`privacy-security`（1 ADDED），逐块比对正文一致；12 个静态检查全 PASS。
试验分支相对 `main` 零落后，fast-forward 合并。

### 第 84 批（v0.2.63）：账户弹层顶部压到一行 + T12 口径更正

真机反馈（截图 6 为一羽弹层，非本 App）：「账户切换用一个小图标就行，
没必要大量按钮占空间」「叉号与账户搜索应该都不需要」。

**清点更正**：`ModalBottomSheet` 自第 69 批 `StatsDrillSheet` 起已在本仓使用，
且写进 `category-stats` 主 spec、`check_stats_merge.py` 亦有断言；
第 77/80/83 批的「不用实验 API」只是**记一笔低频项 sheet**
（`BottomPickerSheet` / `TemplateQuickPick`）的局部惯例，非全仓禁令。
使用者选 1B 因此不是破例；sheet 自带点遮罩 / 下滑 / 系统返回，
省掉了「删叉号后必须自绘遮罩 clickable」这一必做项。

**改动**：`ui/components/AccountSelectSheet.kt` 壳改
`ModalBottomSheet(containerColor = CardSurface)`，内容改
`LazyColumn + chunked(2)`（与 `DrillDownDialog.kt` 同款滚动口径）；
顶部由 4 行压到 1 行——删 `Icons.Filled.Close` 叉号、
`OutlinedTextField` 搜索框、两枚 `FilterChip`，
改单枚 24dp 轮换图标（`Icons.Filled.List` ↔ `Canvas` 自绘 2×2 方块，
零新增 drawable）；「当前：xxx」按使用者要求保留；
「不指定 / 全部账户」由独立横幅改为同款 tile 收进网格第一格。

**规格收口**：删一个搜索框牵动 8 条 MODIFIED + 1 条 ADDED——
4 条 Requirement 里的「账户搜索 / 输入 3344 能搜到」全部改写为
「由 `尾号 xxxx` 显示区分」，`cardLast4` / `accountSecondaryLabel` /
`accountBaseLabel` / `FilterSheet.accountOptions` 全部保留；
`记一笔低频项收起…` 里的 T12 禁令精确化作用域而非删除。
版本号 0.2.63，`check_record_layout.py` 换第 84 批双向断言 +
归档态「delta 必须已合并」，12 个静态检查全 PASS。

**范围**：零改表（version 仍 9）、零新增依赖 / drawable / 权限 / `INTERNET`，
`BottomPickerSheet`、`TemplateQuickPick`、`CategorySelectDialog` 一字不动，
4 Tab / 转账两卡 / 聚合 SQL / CSV/Firefly 往返 / 备份 DTO 零改动。
**可直接覆盖 v0.2.62。**
**归档与合并实测**：实现 `b487d596`，push CI `45842501760` 一次全绿
（`ModalBottomSheet` + `LazyColumn` 两项版本风险均通过），
出包 run `45843267868` 一次全绿、坚果云 job step `success`
（dispatch 前已按第 83 批登记确认无残留 tag / Release）。
Release `v0.2.63` 产物 3,513,300 B / SHA256 `29d33076…`。
归档时 delta 真的合并回 `reporting-ui`（8 MODIFIED + 1 ADDED），
9 块正文逐块比对一致、12 个静态检查全 PASS；试验分支零落后，
fast-forward 合并 `main`。

### 第 85 批（v0.2.64）：修 bug — 账户弹层跳过半屏态

真机两条反馈「上滑展开后下滑收不起来、一上一下卡住」、
「全屏下系统返回只回半屏不关闭」，同一个根因：
`ModalBottomSheet` 默认三态的 `PartiallyExpanded` 中间态，
叠加内部 `LazyColumn` 嵌套滚动抢下滑事件。

**修复**：`AccountSelectSheet.kt` 显式
`rememberModalBottomSheetState(skipPartiallyExpanded = true)`
并传给 `ModalBottomSheet(sheetState = …)`。
打开即全展开；列表到顶后下滑直接 dismiss、系统返回直接 dismiss。
MUST NOT 手写 `NestedScrollConnection`（§7.7）、
MUST NOT 设 `userScrollEnabled = false`。
第 84 批 design 决策 1「不传自定义 sheetState」作废，
归档 design.md 已追加修订注记（保留原文）。

**流程口径更正**：`my-app-workflow` 步骤 1 明确
「修 bug（恢复原本行为）→ 不需要建 change，直接做」，
前几轮「已归档就得新开 change」的说法只适用于需求变更。
本批**未建 change 四件套**，但按「改完代码不更新 spec」禁令
同步了 `reporting-ui` 主 spec（实现约束 + 2 个回归 Scenario）、
`check_record_layout.py`（3 条必检串 + 修订字样校验）、
归档 design/tasks、活文档 §7.67、`project.md` 本段。

**范围**：版本号 0.2.63 → 0.2.64；零改表（version 仍 9）、
零新增依赖 / drawable / 权限 / `INTERNET`；4 个调用点、
`BottomPickerSheet`、`TemplateQuickPick`、`CategorySelectDialog`、
`LedgerPrefs`、`AppDatabase`、Manifest 全部一字未动。
12 个静态检查全 PASS，**可直接覆盖 v0.2.63**。
代价：不再有半屏态，弹层一打开即接近全屏。


---

## 第 86 批：自动记账转向零权限文本入口（诊断小包）

**使用者原始诉求**：「提高自动记账能力，目标是可以识屏自动填充内容，减少手工输入」
「最核心诉求是减少手输，减少人工操作」。

**逐条否决记录**：下拉磁贴（平台不能主动弹出，手感不尽人意）→
系统截屏分享（截图自动进相册、要定期清理）→ 支付宝定期导出 CSV（不及时、导出麻烦）→
无障碍读节点树 + 摇一摇（一次系统级广泛授权、进程常驻内存、厂商可能为省电主动关服务；
手机用了 2 年，**对电量敏感**）。

**转折**：真机（小米 HyperOS 3.0）反馈「系统全选可以整个页面内容选中」，
选中后有「复制 / 分享 / 网页搜索 / 朗读」与竖向三点的更多菜单
（百度地图 / 百度搜索 / 百度翻译 / 问AI / 问问DeepSeek / 浏览器搜索）。
这同时给出两个事实：**系统层做了整屏文字聚合**（绕过 App 自身是否
`textIsSelectable`、绕过支付宝 / 微信改版与 WebView / 自绘控件 L2 风险），
以及**「分享」是一级菜单项**。于是零电量文本入口成立：没有图片、没有文件、
没有后台、没有权限。此前按 AOSP 口径说「Android 没有全选整页文字」属
§7.51「凭印象外推」，在此更正。

**本批范围**：新增 `TextIntakeActivity`（`PROCESS_TEXT` + `ACTION_SEND` 两个
`text/plain` intent-filter）、`TextIntakeInspector` 纯函数 + JVM 单测、
只读原文预览页、`check_text_intake.py`；版本号 0.2.64 → 0.2.65。
**本批 MUST NOT 落库**：不写 Room、不调 `LedgerRepository`、不生成流水。
零 `uses-permission`、零新增 Gradle 依赖、零 `INTERNET`、零改表（version 仍 9）、
零后台组件，可直接覆盖 v0.2.64。

**隐私护栏**：原文只在 `remember` 内存态（刻意不用 `rememberSaveable`，
避免写进 savedInstanceState）、先过应用锁、`excludeFromRecents=true`、
20,000 字符截断标记、一键清空、默认不导出任何文件。入口标签是
「离线账本 · 文本诊断」，不叫「记一笔」。

**置信度门槛（后续批硬约束，本批只只读预演）**：金额精确匹配且候选唯一、
方向 / 时间 / 商户四项齐全才允许自动落库；缺项或多候选降级草稿、MUST NOT 猜值；
去重沿用 `importSource` + `sourceId` / 复合键。理由仍是原始场景里
「差 1 分钱、核算太费事、最后记一笔虚拟支出凑平」——0 次确认 +
不确定抽取会把这类事故自动化，撞铁律 2。

**流程**：按阶段 0 五项对齐 → 使用者确认 → 四件套 → 推送 → 实现 → 同步 spec。
本 change **刻意保持活跃不归档**，真机原文回来后在同一 change 里补规则表 +
自动落库再整体归档，避免跨批新开 change。


---

## 第 87 批：自动记账从「诊断」推进到「严格充分条件自动落库」

**用户确认**：B 方案——规则外置但由 AI 生成后粘贴，不需要自己写规则；维持自动落库；分类 / 备注 / 账户降级按推荐；微信页后面几轮再看。

**6 笔实测原文**：全部走 App 文本入口，覆盖 `交易成功` / `自动扣款成功`、有无优惠、红包 / 立减金、商品说明里混入 `6.00`、图标占位符 `logo` / `arrow` / `extend-icon`、亲友代付 / 文化休闲 / 公共服务等未映射分类、交行 2203 与中行 7375 两类账户、商家订单号 16/22/32 位与不同掩码前缀。

**关键修正**：
1. 「金额候选唯一」被两笔证伪，改为「状态锚点前最近独立负金额行」选主金额；
2. 优惠靠 `原价 = 实付 + 优惠` 整数分算术校验，落 `amountCents` + `discountCents`，复用 `ExtraAmountRules`；
3. 未知格式不追求全覆盖，严格充分条件全部满足才自动落库，否则降级预填草稿，MUST NOT 猜值；
4. 规则覆盖层只允许增补状态词 / 优惠词 / 噪声 / 分类映射，存 `LedgerPrefs`，不碰金额正则、主金额锚点、算术校验、落库门槛；
5. 新增 App 内「粘贴原文试解析」页、「自动 / 仅草稿」总开关、结果摘要留痕与一键撤销；留痕不含原文，SharedPreferences 已排除系统备份；
6. 分类只预置 `餐饮美食 → 餐饮`，其余默认留空；账户先剥「信用卡 / 储蓄卡」并保留尾号，再走既有 `resolveAccount` 复合匹配；匹配失败降级草稿。

**范围**：版本号 0.2.65 → 0.2.66；零改表（version 仍 9）、零新增 Gradle 依赖、零新增 `uses-permission`、零 `INTERNET`、零后台组件；`MainActivity`、`LedgerApp` 主导航、CSV/Firefly 写路径、备份 DTO 全部一字未动。`TextIntakeActivity` 注入 `LedgerRepository`，新增 `commitTextIntake` 仍走既有事务 / `withResolvedRoot` / `rebuildAllBalancesInternal`，MUST NOT 新开写余额分支。**可直接覆盖 v0.2.65**。

**change 状态**：`text-intake-diagnosis` 仍活跃不归档；微信支付成功页未验，MUST NOT 外推规则表。后续遇到失败那一笔，复制原文贴回 → AI 给一行规则 → 粘贴到规则增补框即时生效，或随下个版本合入默认基线。


---

## 第 88 批：分享入口链路修复 + 规则生成提示词文档

**使用者反馈**：从系统「全选 → 分享」进入的只有「离线账本 文本诊断」，没有自动记录，也不是预填；
并要求把「离开本会话后用什么提示词生成规则」写进文档。

**根因**：`extract()` 只读 `EXTRA_PROCESS_TEXT` / `EXTRA_TEXT`，没有 `Intent.clipData` 兜底。
HyperOS 的分享可能只把文本放进 `clipData`，于是判成「未收到文本」：
`LaunchedEffect` 直接 return，既不调用 `commitTextIntake`，预填草稿也全是空字段。
同时入口标签仍是第 86 批的「文本诊断」，Manifest 注释还写着「本批还不能记账」，属文档腐化。

**改动**：
- `extract()` 三层读取；`external = initialRaw.isNotBlank() && source != ACTION_DEBUG`
- `text_intake_label = 离线账本 · 自动记账`、`text_intake_process_label = 自动识别并记账`
- 页面新增「本次入口状态」卡片，显式显示字符数 / 来源 / 是否自动写库
- 新增 `docs/自动记账规则生成提示词.md`：完整可复制 Prompt、四种指令、使用步骤、
  结构变化判定、以及「贴给外部 AI 前先删订单号 / 卡号尾号」的隐私提醒
- App 内规则增补卡片新增「复制规则生成提示词」，手机上即可复制，不用翻文档
- 版本号 0.2.66 → 0.2.67；静态脚本增加 clipData / 标签 / 提示词一致性断言

**流程**：修 bug（恢复第 87 批已承诺行为）+ 文档补充，不新建 change；
同一 `text-intake-diagnosis` 补 tasks/design/delta，仍活跃不归档。
零改表、零新增依赖 / 权限 / `INTERNET`、零后台组件，**可直接覆盖 v0.2.66**。


---

## 第 89 批：自动落库协程隔离 + 页面三分区

**使用者反馈**：分享进来提示「REJECTED 写入失败 The coroutine scope left the composition」，没有入库；
并指出页面把规则、试解析、错误提示、手工保存、结果摘要全堆在一列，失败原因要找半天。

**根因**：自动落库写在 `LaunchedEffect` 里，而 effect 内部修改了作为 key 的 `autoAttempted` state，
触发自我取消；`db.withTransaction` 抛 `CancellationException` 后被
`catch (e: Exception)` 吞掉，包装成「写入失败」。应用锁解锁 / ON_PAUSE / 改规则同样会让 key 变化。
这是第 88 批引入的实现缺陷，不是数据库或 Repository 问题。

**改动**：
- 自动落库、手工保存、撤销全部移到 Activity `lifecycleScope`；结果改 Activity 级 `mutableStateOf`
- 一次性标记改普通 `var`，不再作 effect key；`CancellationException` MUST 原样抛出
- 页面拆「本次结果 / 规则与试解析 / 记录」三页签；外部入口默认结果页、设置入口默认试解析页
- 结果条置顶常驻，第一屏显示处理结果类型与失败原因；预填草稿紧随其后
- 静态脚本新增「LaunchedEffect 块内不得调用 commitTextIntake」扫描断言

**流程**：修 bug + 同一活跃 change 内信息架构重排，不新建 change；仍不归档。
零改表、零新增依赖 / 权限 / `INTERNET`、零后台组件，**可直接覆盖 v0.2.67**。


---

## 第 90 批：预制分类清单 v3（日常一级 / 宠物默认启用 / 居住边界收口）

**使用者诉求**：预制分类日常生成场景覆盖不足（点名「理发」），参考同类 App 补齐；
宠物改默认启用；家具家电应归购物；新增「日常」大类并把话费归过去。

**同类 App 参照**：一羽分类管理有「日常 / 生活居家 / 话费 / 日用品」；随手记模板把
「颜值管理（美容美发）」「居家生活（生活杂费 / 家政服务）」独立成一级；
常见分类体系把「通讯网络」「家政服务」放在住房下；国家记账指南把「理发 / 维修 /
快递费 / 自动续费」列为最易漏记项。**只借分类组织，不借数据口径**：钱迹把话费当
充值账户、与本项目的支出分类是两套模型，不抄。

**三段边界（写进 spec）**：
- 居住 = 绑在「房子」上：房租 / 水费 / 电费 / 燃气 / 物业 / 宽带 / 取暖费 / 房屋维修
- 日常 = 绑在「人 / 生活运转」上：话费 / 理发美容 / 快递邮寄 / 家政保洁 / 洗衣护理 / 上门维修 / 生活杂费 / 绿植鲜花
- 购物 = 买实物：日用百货 / 服饰 / 数码 / 家居家纺 / 家具家电 / 母婴用品 …

**改动范围**：清单三处（assets / test resources / SeedData fallback）、`CategoryIconKeys`、
2 个新 Tabler drawable + `CategoryIconCatalog` / `CategoryIconTints` / `NOTICE`、
`SeedCatalogTest` / `CategoryIconKeysTest`、主 spec `category-stats` / `reporting-ui`、
提示词文档与 `RULE_PROMPT` 一级清单、静态断言、活文档 §7.72。
**不改**：表结构（version 仍 9）、`Migrations.ALL`、备份 DTO、CSV/Firefly 写路径、
自动记账解析器、4 Tab、三条铁律。

**流程**：与活跃 `restructure-preset-categories`（第 51 批 v2，同源主题）合并收口，
不新开第二个分类 change；该 change 的 design「分类表（最终锁定）」更新为 v3，
仍保持活跃等真机验收，不提前归档。零新增依赖、零权限、零 `INTERNET`。


---

## 第 91 批：虚拟账本（视图级专项台账）

**使用者诉求**：结婚礼金属于人情往来、最后要还，不想记成收入让月度收入虚高；
希望有个「类似多账本」的独立空间集中记录与查看，入口像一羽左上角账本切换，
设置页可管理。明确「CSV 后面不会作为备份主力，先不补列」。

**场景归类（关键）**：礼金不是「项目」，是**往来 / 人情债**——双向、无期限、
按「人」而不是按「项目」组织。一羽把债务记录强制塞回默认账本、钱迹用户提 issue
「希望记住上次选的账本」，都说明切换式账本不适合往来类场景。

**方案（使用者按推荐确认）**：虚拟账本 = 统一前缀标签 `台账:<名称>` + 独立只读视图。
- 切换器**只切浏览范围，不携带录入归属**；默认永远回主账本、不跨启动记忆。
- 记一笔 FAB 与自动记账 MUST 永远落主账本（自动记账是 0 次确认，带切换会静默记错账）。
- 台账录入仅从台账页「记收礼 / 记还礼」进，自动带标签 + `excludeFromStats`。
- 台账聚合 SQL MUST NOT 过滤 `excludeFromStats`，MUST 分 INCOME / EXPENSE 求和并按人算待还。
- 定义存 `LedgerPrefs` 同口径的 SharedPreferences，零改表（version 仍 9）、可直接覆盖安装。
- 定义不进加密备份，但流水上的标签随 `BackupRecord.tagNames` 往返；重建同名视图即可恢复。

**被否决**：独立 app（资产账对不上、重复维护）；完整多账本（12 表加 scope、撞铁律 3）；
SETTLEMENT 配对（语义是冲减原 EXPENSE，方向反）；虚拟负债账户 + 转账（默认路径变绕）；
照搬一羽式录入归属跟随；本批补 CSV `excludeFromStats` 列。

**已知限制（登记不隐瞒）**：净资产仍如实增加（人情债不是法律负债，这是事实不是虚高）；
CSV 导出缺「不计入」列，导出去再导回会丢标志，台账数据以加密备份为准；
主账本明细默认排除台账标签记录，用户显式按标签筛选时恢复显示。


## 第 92 批：v0.2.70 两处回归修复（修 bug，不新建 change）

**真机反馈**：① 虚拟台账「记收礼 / 记还礼」创建的流水不在台账视图，只在主账本
明细显示；② 记一笔标签选择器里新建标签不生效（既有问题）。

**根因 ①**：`vm.load()` 内部是带多个 DAO suspend 的协程，第 91 批却在
Composable 里同步调 `vm.applyPreset()` 紧跟其后；协程随后整体赋值
`EditorState(...)`，把标签与不计入开关全部覆盖 → 流水不带 `台账:` 标签，
台账视图查不到、主账本明细排除条件也不命中。第 91 批 design 决策与代码注释
写「必须在 load 之后同一协程内」，实现恰好写反，属文档与实现背离。
修法：预填作为 `load()` 参数传入，在协程内构造完 state 后一次性合并；
连带修正 INCOME 预填的分类必须取 INCOME 启用一级，否则保存被类型校验拦截。

**根因 ②**：`TagPickerDialog` 把新建名加进 `picked`，但 chip 区只渲染数据库
已有 `tags`，点 + 后既无可见反馈也无从反选。修法：`addPickedTag` /
`visibleTagNames` 纯函数出口 + 合并渲染 + 「已选 N / 8」，落库仍走 `bindTags`。

**不改**：表结构（version 仍 9）、备份 DTO、CSV 格式、4 Tab、自动记账解析器、
虚拟账本「切换不带录入归属」口径。零改表，可直接覆盖 v0.2.70。


## 第 93 批：虚拟台账页重做与明细可见性收口（v0.2.72）

**真机反馈**：① 台账新增的记录在主账本明细看不到，台账里能看到但没有任何
编辑 / 删除入口；② 台账页新增按钮与列表混在一起、没有统计；③ 顶部账本切换框太占位置。

**处理**（用户拍板 1A / 2A / 3B）：

1. **撤回第 91 批的明细排除 SQL**：`pagedFiltered` 原样返回带 `台账:%` 标签的
   流水，靠 `excludeFromStats` 标记区分。统计 / 预算本就过滤该列，月度收入仍不虚高。
   第 91 批那层排除是过度隔离，叠加台账页没有编辑入口会让数据在全 App 失联。
2. **台账页重做五块**：标题行 / 总览卡（总收·总还·待还·笔数，页内求和，零新 SQL）/
   「往来汇总 | 流水」分段 / 按日期分组的流水段 / 底部固定录入区。流水行可点进
   全屏编辑态，行尾二次确认删除走既有 `LedgerRepository.deleteRecord`；删除事务跑
   LifecycleOwner 级 scope，不进 `LaunchedEffect`（第 89 批坑）。
3. **切换器压成明细页月份卡标题行里一枚 36dp 图标按钮**，资产 / 统计 / 设置
   三个 Tab 不常驻；topBar 只留状态栏等高薄层做 edge-to-edge 避让。说明文字
   收进设置页与台账总览卡。台账页标题行补 `statusBarsPadding()`。

**不改**：Room version 仍 9、备份 DTO、CSV 格式、4 Tab 骨架、统计模块（不新增
台账 scope）、自动记账落库位置、虚拟账本定义存储口径、「切换不带录入归属」与
「自动记账永远落主账本」两条核心口径。零改表，可直接覆盖 v0.2.71。

`reporting-ui` 4 条 MODIFIED + 1 条 ADDED；第 92 批 Requirement 里「主账本明细
默认不显示这笔」同步改为「可见且带不计入收支标记」，避免规格自相矛盾。


## 第 94 批：虚拟账本改通用容器 + 场景模板（v0.2.73）

**用户疑问**：虚拟账本是通用能力还是固定结婚礼金？通用却写死「记收礼 / 记还礼」太死；
固定又每笔要手选分类。核查确认是「通用容器 + 礼金专用皮肤」的夹生状态，且预填分类
取「该 type 下第一个启用一级」→ 记收礼预填**工资**、记还礼预填**餐饮**，每笔都得改。

**处理**（用户拍板 B + 三种模板）：

1. 新增纯 JVM `VirtualBookTemplate`：`人情往来`（双向，内置分类 34004 / 9001）、
   `专项支出`（仅「记支出」）、`自定义`（双向）。按钮数量与文案、总览措辞、分段名、
   按人卡方向词、预填分类全由模板给出，MUST NOT 再写死礼金专用 UI。
2. `VirtualBook` 加 `template` / `defaultCategoryId`，编码 5→7 段，**旧 5 段回退
   GIFT**，v0.2.72 老视图零回归。设置页新建选模板、已建视图可「配置」改模板，
   非礼金模板可**设一次默认分类**，之后每笔自动带入，不用逐笔手选。
3. **预填分类改按 id 精确命中**，只校验「存在 + 收支类型一致」，
   **不要求 `enabled`**；保存校验同样只查这两项，所以清单里默认停用的
   「人情社交 / 礼金」(9001)、「其他收入 / 红包收入」(34004) 可被自动预填并落库。
   命中二级时 `expandedRootId` 指父一级。
   → 这替代了原「随本批默认启用两条分类」的方案：`SeedCatalogTest` 硬断言停用一级
   = {学习娱乐, 人情社交}，启用会连带改清单 v3→v4 + 单测 + 卸载重装，代价远超收益。
4. 修第 93 批漏收口的三处腐化文案：设置页「主账本明细默认不显示」→「不计入主账本
   收支」、「从左上角切换器进入」→「从明细页标题行的账本图标进入」、codec/store 注释
   「据此排除台账记录」→「台账视图据此聚合」；脚本加硬断言防回退。

**不改**：Room version 仍 9、预置分类清单、备份 DTO、CSV、4 Tab 骨架、统计模块
（不新增台账 scope）、自动记账落库位置、虚拟账本定义存储口径、「切换不带录入归属」
与「自动记账永远落主账本」两条核心口径。零改表，可直接覆盖 v0.2.72。

`reporting-ui` 3 条 MODIFIED + 1 条 ADDED；`VirtualBookCodecTest` 扩 6 个 JVM 单测。


## 第 95 批：虚拟账本设置页 IA 整理 + 设置主菜单功能分组（v0.2.74）

**用户反馈**：① 新建和列表挤在一页；② 没有删除、配置/重命名等占两行，
应参考账户列表收进右侧三点；③ 设置主菜单规划乱。

**清点纠正**：上一轮影响分析写「设置主菜单是一条大 `LazyColumn` 全平铺」是错的。
`SettingsScreen` 第 4/15 批起就是 8 张 `SettingGroupCard`，且已有
`SectionTitle("关于")`。真正缺的是**其余 7 张卡无小节标题、顺序按频率交错**。
又一次 §7.51 外推前未清点。

**处理**（用户拍板 1A / 2A / 3 按推荐）：

1. 新建拆到独立 `VirtualBookCreateScreen`（路由 `virtual-book-create`），
   列表页右上角「+」进入；模板说明复用 `VirtualBookTemplate.hint`。
2. `VirtualBookCard` 七项操作（查看 / 配置 / 重命名 / 归档 / 上移 / 下移 / 删除）
   收进右侧「⋮」，两行压一行，与 `AssetsScreen.AccountCard` 同款。
   删除触发用 `pendingDelete + LaunchedEffect(menu)` 解耦（第 60 批 Q2A
   「点删除没弹窗」坑）。
3. `VirtualBookStore.remove(id)` **只删 prefs 里的视图定义**，
   MUST NOT 删流水 / 改标签 / 碰 DAO / 碰回收站。流水仍带 `台账:` 标签，
   主账本明细可见、余额不变；`tagFor(name)` 稳定派生，建同名视图即重新聚合。
   确认弹窗 MUST 明说这两句。
4. 设置主菜单补 4 个 `SectionTitle` 并重排：账本与分类 / 数据与自动记账 /
   偏好与安全 / 关于。**7 个 `onOpen` route 与 TextIntakeActivity 内部入口
   逐字不动**，8 张卡片一条不少；脚本逐条断言防丢项。
   「账户与资产」组未落地（账户管理在资产 Tab，设置页无此入口，硬凑是空组）。

**不改**：Room version 仍 9、备份 DTO、CSV、预置分类清单、4 Tab 骨架、
统计模块、自动记账落库位置、场景模板逻辑（第 94 批）、切换不带录入归属。
零改表，可直接覆盖 v0.2.73。

`reporting-ui` 1 条 MODIFIED + 2 条 ADDED；`VirtualBookCodecTest` 扩 2 个 JVM 单测。


## 第 96 批：设置菜单层级重排，撤掉组标题（v0.2.75）

**用户反馈**：第 95 批加的 4 个分组小节标题「冗余信息更多了」；原意是问
「分类 / 标签 / 模板 / 规则是不是该放一起」「哪些该在一级、哪些在二级」。

**认账**：上一批把「层级乱」理解成「缺视觉分组」，多加了 4 行字，
层级割裂一点没解决。组标题本批全部撤销。

**核查到的真实问题**：分类、模板被塞进「账本」二级筐，
标签、规则却平级挂在设置一级——四件同类东西两个层级；
「回收站」「账本健康自检」也混在「账本」页里，语义属数据域不是记账配置。
成因是第 4 / 38 / 75 / 86 / 91 批逐批往一级挂卡，没人回头收口。

**判据**：一级放「用户会主动找、且是完整独立功能域」的入口；
二级放「同属一个管理域、强相关、低频调整」的配置项。

**最终层级**（用户 1A / 2 推荐 / 3 推荐）：

```
设置一级（6 张卡，无组标题）
├─ 数据与备份        → 二级：备份/CSV/导入/Firefly/快照 + 回收站 + 健康自检
├─ 自动记账·文本诊断 → 独立 Activity
├─ 记账配置          → 二级：分类 / 标签 / 模板与周期 / 规则 / 预算
├─ 虚拟账本          → 独立页（「怎么看一组账」，不同域，留一级）
├─ 偏好 / 安全       → 独立页
└─ 关于（纯文字）
```

`LedgerSettingsScreen` 改名 `RecordConfigSettingsScreen`，
但 NavHost route 字符串 `"ledger"` 刻意保留；8 个 route 逐字不变，
只改调用点所在层级。`BackupSettingsScreen` 加 `onOpenTrash` +
回收站卡片 + 健康自检 Button（复用已有 `settingsVm()`）。

**静态断言收口**：第 95 批散在 `check_virtual_books.py` 的设置菜单断言
（4 分组 / 8 一级 route）移除；新增 `scripts/check_settings_menu.py`
统一守层级，`build.yml` 注册（15 个脚本）。

**不改**：Room version 仍 9、备份 DTO、CSV、预置分类清单、4 Tab 骨架、
统计模块、自动记账落库位置、二级页业务逻辑、`TextIntakeActivity` 入口。
零改表，可直接覆盖 v0.2.74。

`reporting-ui` 1 条 MODIFIED + 1 条 ADDED。


## 第 97 批：分类按历史推断 + 对方名称补全（v0.2.76，text-intake-diagnosis 仍活跃）

**用户反馈**：分享自动记账落库的分类没填充，还得进明细手动改；记一笔也用同样思路。

**清点**：`TextIntakeRules.DEFAULT.categoryMap` 只有 `餐饮美食→餐饮` 一条（第 94 批
明确其余 3 个不硬猜）；`commitTextIntake` 只落一级 `categoryId = root.id`，二级恒空；
分类不在自动落库严格门槛里，所以空分类仍 INSERTED。记一笔侧 `lastCategoryId`
是进程内全局记忆，不按对方、杀进程即丢。

**决策 1 不建映射表，最近一笔优先**：存储零建表（避免 version 9→10 + 首次
Migration + 备份扩字段 + 两份真相同步），查询取同对方同类型最近一笔带分类记录，
改一笔下笔自愈。「保留最近几笔关系」只是 `LIMIT 1` 改 `LIMIT 5` 看分布，
存储零差别。补顺延护栏：归档 / 停用 / 类型不符跳下一笔。

**决策 2 全称才是标准名**：第 30 批 `全称→简称` 是 CSV/Firefly 导入语境；
现在分享自动记账原文里的「收款方全称」最规范。判据翻成
**标准名 = 有 importSource 的收款方全称，片段 = 其真子串**，匹配方向
「标准名 contains 片段」，全称永不被误判为不规范。历史多个名字来自
Firefly 手输偷懒 → **一次性数据清洗**，补全完不留规则，别名表可以一直为空。
「改简称要刷历史」上一轮是多余设计，删掉。

**决策 3 短名不为 SQL 效率**：records 无 counterparty 索引，几千行全扫 +
`ORDER BY ... LIMIT 1`，中文 20 字约 60B，整轮差不到 1ms；真正的代价是
多写法导致分组散掉。统一成全称是为分组正确性，显示嫌长是 UI 截断的事。

**落地**：`CategoryInference`（纯 Kotlin，8 个 JVM 单测）、`RecordDao` 三条查询、
`LedgerRepository.inferCategoryId` 共用推断器（自动记账 + 手工保存 + 记一笔）、
`commitTextIntake` 支持二级、`RecordEditorViewModel.setCounterparty` 接推断
（编辑态/手选/显式预填不覆盖）、「对方名称补全」页挂数据与备份二级、
结果页「改分类 / 补全对方名」快捷入口。分类 MUST NOT 进自动落库门槛。

**不改**：Room version 仍 9、备份 DTO、CSV、自动落库严格门槛、4 Tab、
虚拟账本预填语义、分类清单 v3、`TextIntakeInspector` 抽取逻辑。
零新增依赖 / 权限 / `INTERNET`，可直接覆盖 v0.2.75。
`check_text_intake.py` 顺手修了「LaunchedEffect 分块按下一个 LaunchedEffect
切」的误判，改成花括号配平。

**层级笔误认账**：上一轮待确认第 1 问标签写「记账配置（推荐）」、正文
「我略偏后者（数据与备份）」，用户回「按推荐来」后按正文倾向落地，
已在交付里明说，可一句话改回。

微信支付成功页仍未验，本 change 继续活跃、不归档。

## 第 98 批：账户卡种词归一（v0.2.77，bug 修复直接做，未新建 change）

**用户反馈**：本机账户名带「信用卡 / 储蓄卡」时，支付宝账单
「交通银行信用卡(2203)」「中国银行储蓄卡(1122)」识别不了；改叫
「交通银行」「中国银行」才识别。要求带词、不带词都能正确识别并关联图标。

**清点**：`TextIntakeInspector` 第 87 批已把原文剥成纯名 + 尾号，
但 design 决策 13 承诺的三件配套只做了半截——`resolveAccount` 精确比对
（本机带词就 Missing）、`parseAccountCell` 要求括号前空格（第三方无空格拆不出
尾号）、`iconKeyFor` 精确反查（带词退回中性圆）。且 `ACCOUNT_LINE` 把卡种词
写成必需，纯银行名 `(尾号)` 行根本抽不到账户。

**做法**：新增纯 JVM `stripCardKind`（信用卡 / 储蓄卡 / 借记卡，空结果保留原名）；
`resolveAccount` 精确优先、无命中时双方归一再比，`last4` 复合键与 Ambiguous
语义不变；后缀正则兼容无空格；`ACCOUNT_LINE` 卡种词变可选；`iconKeyFor`
归一后再反查。四条链路（自动记账 / CSV 重建 / CSV 导入 / Firefly）共用同一份
`resolveAccount`，一次修全受益。归一只用于匹配计算，MUST NOT 改写 `accounts.name`。

**分级**：恢复第 87 批 design 已承诺但未实现的行为 → 修 bug，不建 change；
按「改完代码 MUST 同步 spec」补了 `ledger-transactions` /
`reporting-ui` 两条实现约束 + 2 个 Scenario、活跃 change design/tasks 修订注记、
静态脚本断言、活文档 §7.78。

不改：表结构（version 仍 9）、备份 DTO、CSV 列格式、自动落库门槛、4 Tab、
分类清单 v3。零新增依赖 / 权限 / `INTERNET`，可直接覆盖 v0.2.76。

## 第 99 批：明细严格时间倒序 + 详情秒级时间 + 按类型渲染（v0.2.78）

**用户反馈**：跨天倒序、同日正序，与同类 App 不符；问 `localDate` 是否冗余
（timestamp 已含日期）；问详情是否该显示到秒；问不适用字段是否该隐藏。

**清点**：`RecordDao` 9 处按日分组查询全用 `ORDER BY localDate DESC, id DESC`，
`id` 是自增录入顺序。`LedgerClock` 注释自认 `localDate` 是 timestamp 的
「冗余派生列」（固定 Asia/Shanghai）。`timestamp` 是毫秒 Long，支付宝
原文给到秒，但详情页只显示 `HH:mm`。详情页平铺两个账户行 + 写死
「转账（无分类）」占位。

**做法**：三级排序 `localDate DESC, timestamp DESC, id DESC`，`id` 降为同秒
tie-breaker；保留 localDate 第一键是索引前缀与日期头分组口径，不是逻辑必需。
新增纯 JVM `core/RecordTimeText`，按 `importSource` 非空决定 `HH:mm:ss`
（手动笔仍 `HH:mm`，不造假精度）。`RecordDetailPage` 按 EXPENSE / INCOME /
TRANSFER / SETTLEMENT 整块渲染，不适用字段连标签都不显示；隐藏规则
MUST NOT 带进编辑态。顺带修正 `LedgerDate.yearMonth` 注释的时区笔误。

不改：表结构（version 仍 9）、备份 DTO、CSV 列、时间选择器、编辑态、
列表副标题、自动记账抽取。零新增依赖 / 权限 / `INTERNET`，可直接覆盖 v0.2.77。
新增 `check_record_order.py`（共 16 个静态脚本）并注册 build.yml。


## 第 100 批：微信全选复制 → 剪贴板半自动草稿（v0.2.79）

**问题**：导入来源对比里微信是缺口；用户真机确认微信支付凭证页没有分享入口，
且**金额是图片，系统全选复制不到**，「账单详情页能否带金额」待验项据此闭环为否。

**做法**：静态桌面 shortcut「剪贴板记账」（`ACTION_CLIPBOARD_INTAKE`）+ 结果页
「从剪贴板识别」，显式读一次 `primaryClip`；零权限、零后台监听、零 `INTERNET`、
零新增依赖、零改表（version 仍 9），可直接覆盖 v0.2.78。
`TextIntakeInspector` 按内容特征分三路：微信消费 / 微信资金流转 / 支付宝（原逻辑零改动）。
中文日期 `uuuu年M月d日 HH:mm:ss`、`￥` 前缀金额、`商户全称`、`支付方式`、
`交易单号`、`商品` 抽取；幂等键 `importSource=wechat` + 交易单号，商户单号 MUST NOT 用。

**不可放宽的护栏**：微信消费 `readyForAutoCommit` 恒 false（金额拿不到），
只形成可编辑预填草稿；资金流转类连草稿都不生成，不外推成收入/转账；
`原价−优惠` 推导值只是可改候选并标注，MUST NOT 自动落库、MUST NOT 写 `discountCents`。

**顺带收口检视报告 3 处文档腐化**：decision 表第 13 行账户口径、
`RecurringSchedule` 时区注释、`restructure-preset-categories/tasks.md` 的 v4/15 项。
`text-intake-diagnosis` 仍活跃、不归档。


## 第 101 批：一点即达入口、剪贴板时序、草稿选择器（v0.2.80）

**问题**：v0.2.79 真机三条——桌面入口只能长按主图标不方便；shortcut 进来显示
「未收到文本」但点结果页按钮能识别；草稿分类靠手输、账户靠「纯名 + 尾号」文本框。
核查还发现 `commitTextIntake` 无条件要求尾号，导致「零钱通」草稿**一笔都存不进去**。

**做法**：Manifest 加 `activity-alias .ClipboardIntakeAlias`（独立桌面图标，一点即达），
桌面长按 shortcut 保留；`TextIntakeActivity` 标题行 + 记一笔页顶栏各加一枚
「从剪贴板识别」。`isClipboardLaunch` 统一识别三种启动。
时序改为 `extract` 只返回 `clipboard_pending`、在 `onResume` + `decorView.post` +
应用锁解锁后读一次，带「读取中」中间态与读空指引，`onNewIntent` 重置重读。

草稿保留轻表单，分类换 `CategorySelectDialog`（默认带出第 97 批历史推断、可改可清空）、
账户换 `AccountSelectDialog`、来源号只读。`TextIntakeCommitDraft` 加
`categoryId / categoryTouched / accountId`；`commitTextIntake` 有 `accountId` 时
跳过尾号校验、分类以 `categoryTouched` 为最高优先，修好零钱通落库。

零改表（version 仍 9）、零新增依赖 / 权限 / `INTERNET`，可直接覆盖 v0.2.79。
微信 `readyForAutoCommit` 仍恒 false，覆盖口径不变。`text-intake-diagnosis` 仍活跃、不归档。


## 第 102 批：整数金额 / 桌面图标可达 / 返回主账本 / 文本特征分类（v0.2.81）

**四条真机反馈**：草稿金额强制两位小数；主 App 已打开时点桌面「剪贴板记账」没反应；
识别页系统返回键直接退桌面、没有回 App 的入口；希望能按「停车场 / 车牌号」
这类原文特征自动预填分类。

**做法**：`MONEY_PARSE` 放宽到整数 / 1 位小数（原文 `MONEY_LINE` 仍严格两位小数）；
`TextIntakeActivity` 改 `singleTask` + 独立 `taskAffinity`，`onNewIntent` 同时处理
剪贴板与分享两类启动；标题行加「← 返回主账本」，`OnBackPressedDispatcher`
按来源决定回主账本还是回原 App。新增第五种规则指令
`文本分类 原文关键词 = 一级分类 > 二级分类`，默认内置停车 / 车牌号 → **养车 > 停车**，
分类优先级 `categoryTouched > 文本规则 > 历史推断 > 账单映射 > 留空`，
草稿与自动落库共用 `resolveCategoryByPath`。

零改表（version 仍 9）、零新增依赖 / 权限 / `INTERNET`，可直接覆盖 v0.2.80。
微信仍只到半自动草稿，`text-intake-diagnosis` 仍活跃、不归档。

---

## 第 103 批：信用卡分期一次性记账 + 只读对账金额（v0.2.82）

**真机口径**：分期 1000 元（5 × 200）+ 其他消费 380，银行账单只显示当期 -580；
一次性全额记账后信用卡显示 -1380，逐月对账都要手算扣未到期期数。

**做法**：消费仍一次性记全额 EXPENSE（净资产正确体现负债，统计口径零改动）；
记一笔新增「每期金额 / 总期数」，保存后登记分期计划到 SharedPreferences。
资产页卡片与账户详情显示第二行只读「本期对账 = 余额 + Σ 未到期金额」，
`InstallmentMath` 纯 JVM 按当前年月自动推算已出期数，结清后归零。
3B 允许「每期×期数」不等于本笔金额，差额存 `feeOrTailCents` 作手续费 / 尾差。

**换机口径（使用者强调）**：分期计划写入 `BackupPayload.installmentPlans`，
`BackupSchema.CURRENT` 升 6、MIN_SUPPORTED 保持 1；卸载重装后恢复加密备份
即无需重新设置分期信息。Hilt 补 `provideLedgerPrefs` 绑定（避免第 91 批同类
MissingBinding）。零改表（version 仍 9）、零改余额引擎 / 统计 SQL / CSV，
可直接覆盖 v0.2.81。

---

## 第 104 批：分期账单日精确推算 / 编辑态可改 / 点空白关闭（v0.2.83）

**五条真机反馈**：历史交易编辑看不到分期设置；每期金额 / 期数弹出全键盘；
分期摊在主表单挤压首屏、优惠与模板 sheet 不能点空白关闭；
3 期分期的对账行只写「不含未到期分期」，看不出剩余 2 期、多笔也看不出构成；
分期入账日和银行账单日不是同一天。

**做法**：① 编辑态按 `recordId` 回填并原地更新计划，关闭开关 / 改类型 / 改账户同步删除；
② 分期四个输入框走 `KeyboardType.Decimal` / `Number`；③ **2A** 分期与优惠 / 标签 /
模板同构，整块搬进支出态第 6 枚 chip + 底部 sheet，主表单零占用。chips 权重重配为
1.8 / 1.4 / 1.1 / 0.9 / 0.9 / 0.9，总权重仍 7.0 守住 360dp 窄屏 40dp 点击区，
收入 5 枚 / 转账 4 枚零改动，切类型时关掉分期 sheet；
**3A** `BottomPickerSheet` 改 Column 分区让 scrim 与 Surface 不重叠、点空白即关，
优惠与分期 sheet 都加「不设置 / 清空」；④ 卡片写「已扣未到期 N 期（共 M 期 / P 笔）」，
账户详情逐笔列已出 / 剩余 / 未到期金额 / 首期出账日 / 每月账单日，并接
`openEditor` 跳到那笔流水。

**使用者更正**：分期入口最初按 2B（主表单内折叠）实现，随后更正为 **2A（加 chip 弹 sheet）**；
本批按 2A 收口，主 spec「记一笔低频项由键盘上方芯片直达」同步 MODIFIED。

**口径修正（最重要）**：v0.2.82 按「当前年月 − 首期月 + 1」算已出期数，粒度是月。
11/14 消费、每月 5 日出账时，11 月账单里本就没有这一期，对账金额会差整整 200。
本批新增 `billingDayOfMonth`（1~28）与首期出账月（留空按「消费日晚于账单日 → 次月」
推断），改为按「第 k 期出账日 <= 今天」逐期比较；`BackupSchema.CURRENT` 升 7，
v6 备份缺字段按每月 1 日兼容，`MIN_SUPPORTED` 仍 1。

零改表（Room version 仍 9）、零改余额引擎 / 统计 SQL / CSV、零新增依赖 / 权限 /
`INTERNET`，可直接覆盖 v0.2.82。升级后旧计划按日重算，显示可能与旧版差 1 期，
属口径纠正；数据仍测试期、允许重装。


---

## 第 105 批：账户详情独立页 / 分期计划随回收站 / 记一笔一致性（v0.2.84）

**四条真机反馈**：编辑流水里「模板」chip 点了没反应；标签是居中对话框、与
优惠 / 模板等底部工作表不一致；**删掉交易记录后资产页分期计划还在**；
资产详情是居中弹窗且必须点卡片右侧 ⋮ 才能进。

**做法**：① 编辑态统一隐藏模板 chip；② 1A 标签改成 `BottomPickerSheet`
（Modal Bottom Sheet，项目内称「一羽式底部 sheet」）并**即时写 state**
—— 换壳不改提交时机会让点空白关闭把刚选的标签全丢；③ **2C** 分期计划随
回收站生命周期搬移：`LedgerPrefs.installmentTrashRaw` + `InstallmentTrash`
四个纯 JVM 出口，删除移入 / 恢复搬回 / purge 与物理删账户同步清理，
`BackupPayload.installmentTrashPlans` 与 `payload.trash` 并列往返，
`BackupSchema.CURRENT` 7 → 8，`MIN_SUPPORTED` 仍 1，**零改 Room 表**；
④ 3A 账户详情改独立页 `account-detail/{accountId}`，短按整卡直达、
撤掉卡片 ⋮ 与 7 项菜单，详情页右上角 ⋮ 收口 5 项并砍掉上移下移；
4A 保留最近 200 条内嵌流水 +「查看全部流水」走 `DetailFilterLauncher`
唯一出口跳明细按账户筛选（第 69 批锁住的 `detailVm.filterBy` 散落注入未回潮）。

**使用者确认**：第 2 条问「C 方案是跟着回收站处理吗？是的话选 C」——
确认 C 即「删除时计划一起进回收站、恢复时一起回来」，按 C 落地；
为守住零改表，用「与 trash 并列的第二串 prefs + 备份 DTO 新列表」实现，
不动 `TrashEntryEntity`、Room version 仍 9。

零改表、零改余额引擎 / 统计 SQL / CSV、零新增依赖 / 权限 / `INTERNET`、
4 Tab 主结构不变，可直接覆盖 v0.2.83。


## 第 106 批：账户概括页 / 分期完成判定与清理 / 共用明细行（v0.2.85）

第 105 批把弹窗平移进独立页后，四条真机反馈：分期逐笔文本堆砌、已完成永久占位、
流水行只有三列、模块无分界且汇总不突出。本批按 1A / 2A / 3A / 4A 重做信息架构：

① **3A** 顶部汇总大卡（大号全额余额 + 本期对账 + 关联流水 / 活跃分期 /
余额校准 / 未到期 4 个现成指标），四模块独立 `SectionCard` + 小节标题；
**4A** 不加按账户月度聚合 SQL。
② **1A** 活跃分期卡片（交易名 + 进度条 + 主信息，次级字段展开才显示），
已完成用紧凑表格式一行、默认折叠；完成判定收口到
`InstallmentMath.isCompleted = settled || remaining<=0`；折叠区给「清理已完成」
一键入口 + 二次确认，走纯 JVM `InstallmentCodec.pruneCompleted`。
③ **清理边界**：分期计划存 `SharedPreferences` 字符串（单笔约 80–100B），
**不占 Room 空间**；真正累积的是加密备份 payload 与每次 decode 的 O(n)。
清理只删计划、不删流水、不动 `installmentTrashRaw`、不影响对账金额；
恢复旧备份带回已完成计划是备份语义。不做自动定时清理。
④ **2A** `RecordDao.recordBriefsByIds` 按 `recordId` 批量反查交易摘要，
MUST NOT 依赖内嵌流水 LIMIT；`accountRecords` 改用与明细页同一份 `RecordRow`
完整投影；`RecordRowCard` 从 `DetailScreen.kt` 的 private fun 抽到
`ui/components` 作单一出口，明细页与账户详情共用；内嵌 200 → **10 条**，
「查看全部流水」置顶。

零改表（version 仍 9）、零改备份 DTO（CURRENT 仍 8）、零改 CSV / 统计 SQL /
4 Tab / ⋮ 五项，零新增依赖 / 权限 / `INTERNET`，可直接覆盖 v0.2.84。
静态脚本 17 → 18（新增 `check_account_detail_ia.py`）。


## 第 107 批：「文本分类」结构化可配列表（v0.2.86）

第 102 批加的第五种指令 `文本分类 A = B` 只活在「复制规则生成提示词」里，
规则框 label / 示例只列四种，设置一级菜单还叫「自动记账 / 文本诊断」，
用户站在页面上找不到入口。本批把这张映射表做成**结构化列表**：

① 新增纯 JVM `core/intake/TextCategoryConfig`：`TextCategoryEntry(key, path)`、
控制符编解码、`sanitizeKey`、`buildPath`、**一次性迁移** `migrateFromPatch`
（把旧手写 `文本分类` 行收进列表并从 patch 剥离）、`upsert / replaceKey /
removeOrDisable / restore`。单独存 `LedgerPrefs.textIntakeTextCategoryRules`，
与手写 patch 分开，避免互相漂移。
② 「规则与试解析」页最上方新增「文本分类规则」卡：点「+ 添加」输关键词、
点现成 `CategorySelectDialog` 选一级 / 二级，列表可改 / 删 / 恢复；
「车牌号」给快捷 chip。首次进入以代码基线两条（停车 / 车牌号 → 养车 > 停车）
作种子。设置一级菜单标题去掉「/ 文本诊断」，副标题点明新入口。
③ **零改解析引擎**：Activity 把列表生成 `文本分类 K = V` 行追加到手写 patch
之后，`TextIntakeRules.withPatch` 一字未动；结构化行在后 → 同名 key 由列表优先。
删除默认 key MUST 留一条 `= 留空` 软禁用，否则代码里的默认规则会复活。
④ 分类路径 MUST 用 `一级 > 二级`：第 29 批 `CategoryDisplay.resolve` 的显示名是
「一级 / 二级」，`resolveCategoryByPath` 只按 `>` 切，MUST 从实体重拼，
不能直接用 `displayLabel`。
⑤ 提示词 / `RULE_PROMPT` 五种格式保留（向后兼容外部 AI 流程），补一句
「App 内可用列表点 + 添加，不必手写」。规则增补框改叫「其他规则增补」，
label 改「账单分类映射」。

零改表（version 仍 9）、零改备份 DTO（CURRENT 仍 8）、零改 CSV / 统计 SQL /
4 Tab / 自动落库门槛，零新增依赖 / 权限 / `INTERNET`，可直接覆盖 v0.2.85。
静态脚本 18 → 19（新增 `check_text_category_config.py`）。


## 第 108 批：关于页与自有应用图标（v0.2.87）

**关于页（1A / 2A）**：设置一级 6 → 7 张卡，新增三段式独立页
「关于（版本 + 隐私基线）/ 机制速查（默认收起可展开）/ 常见问题（排查型）」。
不做纯 FAQ——分类生效顺序是一条顺序链，写成问答会变成一段长文字。
内容克制，只收常用机制 + 换机注意 + 隐私基线。版本号 MUST 从
`BuildConfig.VERSION_NAME` 读（AGP 8 需显式 `buildFeatures.buildConfig = true`），
MUST NOT 硬编码。底部那段隐私基线文字从设置页搬进关于页，不再两处重复。

**口径单一真相**：新增纯 JVM `core/AppFacts`，`CATEGORY_PRIORITY` 一处定义；
规则页说明、`RULE_PROMPT`（`const val` 改 `val` 后用模板 `${...}`）、
关于页机制速查三处引用同一常量。此前两处措辞已分叉（「本列表」vs
「我在草稿里手选 > 文本分类规则」），静态脚本断言旧字面串 MUST 清除。

**图标（3A / 4A）**：`minSdk 26` 全覆盖 Adaptive Icon，用纯矢量
`mipmap-anydpi-v26` + foreground / background / monochrome 三层，零 PNG、
零新增依赖。主 App 深墨蓝账本 + 勾；剪贴板记账同族前景 + 角标 + 墨绿底，
两个桌面入口一眼可分；长按 shortcut 也拆成两个图标，不再共用系统加号。
先出 3 版概念预览（A 账本+勾 / B 账本+小锁 / C 账本+断云，圆/方/完整画布）
供挑选，本批落地推荐版 A；改选 B/C 只需替换前景矢量与其 monochrome 副本。

零改表（version 仍 9）、零改备份 DTO / CSV / 统计 SQL / 4 Tab /
自动记账逻辑，零新增依赖 / 权限 / `INTERNET`，可直接覆盖 v0.2.86。
静态脚本 19 → 20（新增 `check_about_and_launcher.py`）。


## 第 109 批：编辑账户表单与添加账户同壳（v0.2.88）

**问题**：`AssetsScreen.kt` 里「添加账户」是第 59 批的近全屏分组表单，
「编辑账户」仍是第 3 批的 `AlertDialog`——13 个控件塞进一个**没有滚动**的
`Column`，键盘弹起 + 180dp 预置图标网格展开会把下半段挤没，且无分组、
无卡片边界，与同页新建表单两套语言。

**落地（1A / 2A / 3A）**：编辑账户改成同款近全屏 `Dialog` + TopBar +
全页 `verticalScroll` + 底部固定 52dp 保存；五组（账户信息 / 账户类型 /
卡种 / 余额与币种 / 账户图标）复用 `AssetFormSectionTitle` 与
`CardSurface` 圆角卡；TopBar 与底部**两处保存**与新建页逐字一致，
取消并入返回箭头与系统返回键。

**配套**：币种 10 项 `DropdownMenu` 改成「当前值 + ›」行 + 复用
`ui/record.BottomPickerSheet`（点上部空白关闭、即时写 state）；预置图标网格
默认收起并去掉内层 180dp 滚动（避免嵌套同向滚动抢手势）；卡号用
`KeyboardType.Number`、期初/信用额度用 `Decimal`；类型与卡种 chip
按 `weight(1f)` 均分。

**契约**：`onConfirm` 9 参数、`editAccount`、资产页与详情页两个调用点零改动；
`EditAccountDialog` 函数名与详情页 ⋮ 的 `Text("编辑账户")` 字面串保留
（`check_installment.py` 依赖）。两个 `Dialog` 并列调用而非嵌套，
系统返回键先关币种 sheet 再关表单。

零改表（version 仍 9）、零改备份 DTO / CSV / 统计 SQL / 4 Tab、
零新增依赖 / 权限 / `INTERNET`，可直接覆盖 v0.2.87。
静态脚本 20 → 21（新增 `check_account_edit_form.py`）。


## 第 110 批：资产页顶部信息层级 + 图标规格进关于页（v0.2.89）

**问题**：`AssetHeader` 把标题、含已归档、+ 新增、逐币种小计、排序入口
全挤进一张卡，净资产用 `titleMedium` 和操作按钮同层，没有主数字；
多币种时三组小字更散。

**落地（1A / 2A / 3A）**：参考一羽的**信息层级**——左侧大号净资产
（`headlineMedium`）、右侧上下两行总资产 / 总负债（负债红字负号）、
下面才是一行账户总结（账户数 / 已归档 / 未到期分期金额与笔数）。
**不借**整块高饱和蓝底（主 spec 1958 禁止）、**不借**跨币种单一总数
（`groups.forEach` 逐组各成一副左/右结构）。

⋮ 收口含已归档 / 记一笔优先排序 / 隐藏金额；「+ 新增」改右下 FAB，
与 `LedgerApp` 底栏中央全局「记一笔」位置不重叠。隐藏金额直接读
`AmountMask.hidden`（全局 mutableStateOf），点击同时写 prefs 与全局状态，
不维护第二份会漂的布尔。

自定义图标保持染灰剪影 + 透明底校验零改动，把规格（预制 128×128 白圆底
PNG / 导入只收透明底 PNG / 统一染中性深灰 / 不进加密备份）写进
`AppFacts.MECHANISMS`，关于页自动带出。

零改表（version 仍 9）、零改备份 DTO / CSV / 统计 SQL / 4 Tab、
零新增依赖 / 权限 / `INTERNET`，可直接覆盖 v0.2.88。
静态脚本 21 → 22（新增 `check_assets_header_ia.py`）。


## 第 111 批：自定义账户图标保留原色 + 白圆底拒绝 + 删除与孤儿清理（v0.2.90）

**问题**：自定义图标不是渲染时被灰度化，是 `import` 第 ③ 步把所有
`a>0` 像素 RGB 覆写成中性深灰——而 26 个预制银行 logo 是彩色 PNG，
两条路径都写 `tint = Color.Unspecified`，于是出现「彩色 + 灰剪影」拼盘。
上传 128×128 白圆底 PNG 更糟：白底被当成图形一起染灰，再叠一层新白圆底，
结果只剩一块没有细节的灰圆。另外 `AccountCustomIcons.delete()` 全仓 0 调用点，
换图标 / 点自动 / 删账户都留孤儿文件，用户也没有删除入口。

**落地（1A / 2A / 3A）**：删染色段保留原色；加白圆底检测
（bbox 覆盖率 ≥ 0.80 且近白占比 ≥ 0.40 才拒，不做自动抠白）；
编辑表单加「移除本机图标」+ `pendingDeleteRefs` 10 参数传出，
**保存成功才删**，取消 / 失败不留悬空；删账户成功后同步清文件。

**入口层级**：按使用者意见新增「记账配置 → 账户图标」第六项集中管理页，
列引用 / 清未使用 / 被引用不直删；设置一级 6 张卡零改动。
严格按第 96 批判据它和前五项不严格同类，张力登记在 design，不假装同类。

`AppFacts` 图标规格改为保留原色口径，关于页自动带出。
零改表（version 仍 9）、零改备份 DTO / CSV / 统计 SQL / 4 Tab、
预制 26 个 PNG 零改动、零新增依赖 / 权限 / `INTERNET`。
静态脚本 22 → 23（新增 `check_account_icon_import.py`）。


## 第 112 批：四个预制图标检索无授权源 → 跳过；修自定义导入 56%→104px（v0.2.92）

**使用者反馈**：v0.2.90 装完「有图标了，但自己导入的图标效果太差」，
要求把「中国石化 / 京东 / 东兴证券 / 我的南京（南京医保）」直接补进预制，
并明确「不要自己临摹，直接从网上找对应的 logo，找不到就跳过，找不到的我自己导入」。

**检索结论：四个全部跳过**。逐一查过项目既有与主流明确授权源：
`icongo/bank-logos`（MIT，611 文件，纯银行）、Simple Icons（CC0，develop
`slugs.md` 与 CDN `sinopec/jd/jdcom/dongxing` 全 404）、Tabler Icons
（MIT v3.34.0，402 个 `brand-*`）、`gilbarbara/logos`（CC0，2107 文件）——
四个目标全部无对应条目。网上有中国石化等**官方向量标志**与品牌介绍页，
但无可随包分发的明确授权；按第 64 批「IconFont UGC 授权逐个不同、
平台聚合页不等于可随包分发」的既定口径，MUST NOT 拿来充预制。
Wikimedia Commons 查询页被出口安全策略拦，未作为依据。

**顺带挖出「效果太差」的真因**：不是画质，是**尺寸口径腐化**。
第 65 批已把 26 个预制徽记放大到 104px（实测 bbox 104/128 = 81.2%），
但 `AccountCustomIcons.import` 仍按第 64 批旧口径写死 `SIZE * 0.56`
（72px）；所有注释、NOTICE、spec 都还写着「56% 内缩」，无人发现。
自己导入的图因此比预制小一圈、白边宽，视觉上就是「糊、不协调」。
本批统一到 **104px**，与 `tools/build_account_icons.py` 的
`thumbnail((104,104))` 对齐；静态脚本断言 `0.56` 缩放常量 MUST 清除。

管理页补一句「预置库只收明确可随包分发授权的品牌，未收录的请自行导入」，
避免下次再提同样的补图标需求时误解为「能找到但没做」。

零改表（version 仍 9）、零改备份 DTO / CSV / 统计 SQL / 4 Tab、
预制 26 个 PNG 零改动、零新增依赖 / 权限 / `INTERNET`。


## 第 113 批：信用账户账单周期 / 历史账单（1B 改表，v0.2.92）

**依据**：银行 App「历史账单」按年月列金额；一羽信用账户有出账日、还款日、
出账日算在本期、对账模式，且花呗等网络信用账户同样适用。

**拍板**：1B 改表（`AccountEntity` 加 5 列、`version 9 → 10`，测试期接受卸载重装）
/ 2A 详情页摘要 + 独立历史账单页 / 3A 分期按计划摊入、全额 EXPENSE 从聚合剔除
/ 4A 新功能叫「账单周期 / 历史账单」，⋮ 原「对账」仍是余额校准。

**关键冲突**：第 103 批起分期消费一次性记全额 EXPENSE（净资产正确），
银行账单每期只出 200。直接 SUM 周期内 EXPENSE 会冒出全额 1380，
正是使用者最早反对的「对账要手算扣」。解法是只读摊薄：剔除分期那笔全额、
按 `periodBillingDate` 把每期摊入对应周期，`|账单| == |reconcileCents|`
由 JVM 单测守住。不新增流水类型、不动统计 SQL。

**兼容**：`Migrations.ALL` 仍空、`MigrationContractTest` 零改动，
覆盖安装 v0.2.91 MUST 卸载重装；5 项配置随加密备份往返
（`BackupSchema.CURRENT 8 → 9`，`MIN_SUPPORTED` 仍 1），恢复后无需重填。
`AccountTemplates` 四个网络信用模板都是 `LIABILITY`，按 type 开放零特判。


## 第 114 批：账单日 / 还款日改成离散选择器（v0.2.93）

**使用者真机反馈**：两个大输入框没标题、还款日默认 8 删不掉、输不了 9，
问「是不是可以用日期选择器，避免手输」；并提醒「还款日通常会下个月，
数字比出账日小是正常的」。

**三个现象同源**：`value` 恒为数字 → placeholder（唯一标题）永不显示；
空串 `toIntOrNull()` 为 null → 不更新 state → 默认 8 回弹删不掉；
删不掉再按 9 拼成 `"89"` → `coerceIn(1,30)` → 钳成 30。

**改法**：不采用日历式日期选择器（它返回一次性日期，而账单周期是
每月重复的「第几日」规则，带年月反而误导），改复用现成
`BottomPickerSheet` 列 1~28 / 1~30 的 chip 网格；
两行改成「常驻标签 + 当前值 + ›」+ 行内 hint + 组总说明 +
当前周期实时预览。「还款日比出账日小合法、自动顺延次月」写进 sheet 说明，
并补一个 JVM 回归单测（出账 20 / 还款 9 → 次月 9 日）。

**计算逻辑零改动**：顺延次月在 `BillingCycle.periodFor` 里本来就是对的，
这次补的是文案与控件，不是算法。`BillingCycleConfig`、5 列改表、
备份 `CURRENT = 9`、历史账单聚合、分期摊入恒等式、`onConfirm` 11 参数
全部零改动；本批只重写 `BillingCycleSection` 一个 Composable。


## 第 115 批：新建/编辑账户页字段一致性（v0.2.94）

**使用者真机反馈**：账户类型两行两枚、右侧空白大；编辑页用 weight 撑大同样
显得空旷；新建页余额与额度两个输入框挤在一起，编辑页没这问题。

**根因**：第 109 批只统一了「壳」（近全屏 Dialog / 分组标题 / 两处保存 /
滚动），内部字段仍是两份手写代码——新建页 chip 无 weight、金额框裸铺无间距、
键盘走全键盘；编辑页都有 weight、包 `CardSurface` + `spacedBy(8.dp)`、
走数字键盘。

**改法**：抽三份 `private` 共用组件，两页各调一次，由代码结构保证一致：
`AccountTypeChips`（一行 4 个 weight 均分，表单内 2 字短名 + 全称图例，
`displayName()` 全称零改动）、`CardKindChips`（3 枚均分）、
`AccountBalanceFields`（两个 Decimal 输入框，调用方 MUST 包卡片 + 8dp 间距）。
新建页卡号后四位补 Number 键盘。

**防复发**：新增第 26 个静态脚本 `check_account_form_parity.py`，断言共用组件
唯一定义、MUST NOT 内联复制、两页各调用一次、MUST NOT 残留 `chunked(2)`、
两页余额组都有卡片与间距；`check_account_edit_form.py` 里「扫编辑页切片找
Decimal 键盘 / 数 weight 次数」改成「检查共用组件调用」，随代码上移同步改语义。

`onConfirm` 11 参数、ViewModel 签名、枚举、5 列改表、备份 `CURRENT = 9`、
账单周期选择器、历史账单页、分期摊入全部零改动；零改表（version 仍 10）。


## 第 116 批：账单日日切时刻（v0.2.95）

**使用者真机反馈**：账单日最后一天 22/23 点后的交易，银行会算到下一期，
当前方案按整天切会和银行账单差一笔；并明确「具体时间银行未说明」。

**根因**：`recordsForBillingCycle` 是 `WHERE localDate BETWEEN`，
`BillingPeriod` 只有日期没有时刻，`billingDayIncluded` 布尔只能表达整天归属。

**1A 默认关闭 + 每账户可配 0~23**，不猜银行时间：
`BillingCycleConfig.cutoffHour: Int?` 默认 null；用一笔账单日晚间交易
实测落在哪期再回填。整天下期时日切无意义，UI 隐藏 + 计算忽略。
启用后用半开区间 `[上期账单日 h:00, 本期账单日 h:00)` 精筛，
显示区间仍是 `11/02–12/01`，24 期加总不变。

**不用改 SQL**：粗筛起点改 `queryFromLocalDate`（多取账单日当天），
继续走 `Index(localDate,id)`；Kotlin 侧按 `timestamp` 半开区间精筛。
`epochMillis` 固定 `LedgerClock.zoneId`，纯 JVM。

**2A 改表**：`accounts` 加 `billingCutoffHour: Int?`、version 11、
备份 CURRENT 10（默认值兼容旧备份）。`Migrations.ALL` 仍空，
**v0.2.94 覆盖安装会开库失败，MUST 卸载重装并恢复备份**。

**3A 边界可见**：历史账单页当前周期卡「已计入下期 N 笔」可点开列时间/对方/金额。

分期摊入不跟随日切（无真实交易时刻），`|本期账单| = |全额余额 + 未到期|`
恒等式不变。新增第 27 个静态脚本 `check_billing_cutoff.py`、6 个 JVM 单测。


## 第 117 批：账单规则时间线（v0.2.96）

**使用者场景**：账单日和还款日做过调整，从某个日期开始变了。

**先认账**：不只是缺字段。`BillingCycle.history()` 把**当前一份 config 回推 24 期**，
哪怕只是修正过一次填写错误，全部历史期区间与还款日都会跟着变。

拆开：还款日只改 `dueLabel`、不影响金额；账单日改的是周期区间。
银行通知里的「自 9/10 起」是变更生效日、不是周期边界，过渡期各银行规则不同推不出来。

**1A 按账单月分段的时间线 + 跨段连续生成 + 逐期区间覆盖**：
纯 JVM `BillingCycleTimeline.kt`（控制字符编解码，零新增依赖）。
`configFor` 选段；`periodsFromTimeline` 正序生成，本期 `from` 恒 = 上期实际 `to + 1`
（**不是各段自己算 from**，否则换规则当月漏记或重叠）。
原 1 日 / 自 2026-09 账单起 12 日 → 8 月仍 `7/02–8/01`、
9 月自动拉长成 `8/02–9/12`、10 月 `9/13–10/12`，首尾天然相接。
无时间线时与 `history()` **整个 BillingPeriod 列表全字段相等**（单测守住）。

**2A 改表 1 列**：`accounts.billingCycleTimelineRaw`、version 12、
备份 CURRENT 11。现有 6 列仍是当前段唯一真相源；时间线走**独立 DAO**
`updateBillingTimeline`，编辑账户 11 参数签名零改动。

**3A 独立「账单规则变更」管理页**，显式添加、**MUST NOT 自动封存**
（避免把「填错了」误当成银行调整）。历史账单页标 `ruleLabel`，
相邻期不连续给红字提示 + 一键跳转。覆盖期只改区间、忽略日切、不改金额。

`Migrations.ALL` 仍空 → **v0.2.95 覆盖安装会开库失败，MUST 卸载重装并恢复备份**。
新增第 28 个静态脚本 `check_billing_timeline.py`、8 个 JVM 单测。


## 第 118 批：明细筛选账户候选 + 时间模式显式化（v0.2.97）

**根因一**：`DetailViewModel` 的账户 / 分类 / 交易对方候选在 `init` 里各查一次，
明细是主 Tab、进程启动即创建；恢复加密备份后筛选永远停在空快照，而记一笔
每次 `load()` 重查，于是「记一笔可以、筛选不行」。另外筛选面板与账户
picker 都写死排除归档账户 —— 可筛选恰恰是查历史流水。

**根因二**：`resolveAllMonths()` 在无显式范围时返回 `activeCount() > 0`，
加了账户 / 分类就被强制切成全部时间；`displayPeriodLabel()` 又不看
`allMonths`，顶部永远显示「2026年12月」，实际口径只藏在一行会被截断的小字里。

**1A 三态显式**：`resolveAllMonths` 收成恒等、`applyFilter` 直接尊重面板选择、
`clearField` 保留时间模式（显式清 RANGE 回按月）、字段默认值与工厂统一为
`false`。`displayPeriodLabel()` 改成三态单一出口。撤掉隐式裁决后
`relocateToMonth()` 在按月态本身就真按 `periodBounds()` 过滤，顶部 ‹ ›
自然恢复按月切换能力，无需改 SQL。

**2A 顶部切换**：「按月 / 全部」两枚 chip 放在 timeSummary 行，两态都可见；
全部态箭头只作定位提示。`setTimeMode` 清范围但保留其它全部条件。

**3A 候选**：新增 `CategoryDao.observeAll()` / `RecordDao.observeAllCounterparties()`
两条 Flow，三条 `collect` 替换一次性快照；通用 `AccountSelectDialog` 加默认
false 的 `showArchivedBadge`，仅明细筛选传 true。

新增第 29 个静态脚本 `check_detail_time_mode.py`、6 例 JVM 单测，
同步修订 4 份旧单测里依赖「由条件数量裁决」的断言。零改表、可直接覆盖 v0.2.96。


## 第 119 批：年粒度箭头 + 明细顶部 ⋮ 收口（v0.2.98）

**根因一**：`switchMonth(±1)` 恒按 1 个月 shift，年粒度下 `periodBounds()`
按 `yearMonth/100` 取整年、标题也只出年，于是点箭头三样全不动。
`YearMonthPickerDialog` 又是 12 格月份网格 + `disableEmptyMonths=true`，
按年想跳到没流水的年份根本点不进去。

**根因二**：顶部两套 chip 各说半句话 —— 标题行「月 / 年」+ 第二行
「按月 / 全部」，加独立虚拟账本图标共 6 个可点元素；`setTimeMode()` 还把
granularity 强制归回 MONTH，切全部再切按月会把按年悄悄打回按月。

**1A**：`RecordFilter.switchStep()`（MONTH=1 / YEAR=12）下沉纯 JVM，
VM 按粒度乘步长；`YearMonthPickerDialog` 加 `yearMode`，按年展开年份网格、
点年直接 `onConfirm(y*100+1)`、不受空月禁用。

**2A**：新增 `DetailTimeMode { MONTH, YEAR, ALL }`，`timeMode()` 是 ⋮ 单选态
唯一派生出口（自定义范围返回 null），`withTimeMode()` 是切换唯一纯函数出口
且 **ALL 保留 granularity**。`timeSummary()` 明写「按月 / 按年」。
VM `setTimeMode(mode)` 只调一行，撤掉强制归回 MONTH。

**3A/4A**：标题行降到 ‹ / 标题▾ / › / ⋮；⋮ 用资产页同款 DropdownMenu 收
时间模式三态、虚拟账本菜单项、清空筛选。新增 `VirtualBookSwitcherMenuItems`
输出可平铺菜单项，`LedgerApp` 换接避免菜单套菜单；筛选 chips 行删「清空」。

新增第 30 个静态脚本 `check_detail_top_ia.py`、6 例 JVM 单测；
上批脚本的箭头 / chip 断言同步。零改表，可直接覆盖 v0.2.97。


## 第 120 批：明细顶部概览区压缩（v0.2.99）

**核查出一个比「冗余」更彻底的事实**：`showMonthOverview()` 要求
`activeCount() == 0`，而 `currencyCode` 计入 `activeCount()` —— 概览可见时
`overview.currencyCode` 必为 null，「当前币种：xxx · 不跨币种汇总」是
**永远走不到的死分支**，整行恒定显示「全部币种（可在筛选中按币种查看）」。
删它零信息损失，并加 3 例 JVM 单测锁住这个前提。

「时间：按月 2026-11」与标题重复，概览态删除；隐藏态的 `timeSummary`
保留（它是「来自统计 / 当前定位 / 共 N 条命中 / 起止区间」唯一可见出口），
纯 JVM 逻辑一字未动。

**布局**：标题从 `weight(1f)` 撑满改 `widthIn(max = 160.dp)` 自适应 +
`Spacer(weight(1f))` 撑开，筛选按钮从下方两处上挪到标题行**恰好一处**，
两态标题行完全一致。支出 / 收入 / 结余从两行改成**一行三等分**
（`OverviewAmount`：labelSmall 标签 + titleSmall / SemiBold 金额），
更成组但只占一行，顶部从 5 行压到 2 行；三数统一走 `formatCents`。

新增第 31 个静态脚本 `check_detail_overview_compact.py`（精确切片断言
两态差异与筛选按钮唯一性）。零改表，可直接覆盖 v0.2.98。


## 第 121 批：「日常 / 家用」+ 补充预制分类能力（v0.2.100）

**使用者原话**：「转出即计入家庭开支」「挂「日常」新增二级」「文本能否精简成 2 个字」、
「后续如果还要新增预制分类，都必须卸载重装，体验太差，特别如果是用户已用一段时间。
能否这样搞，在设置页新增一个导入预制分类功能，和现有数据库对比，发现缺失的可以让用户导入」、
「当前还是属于稳定版前，趋近于稳定版。但是我们要考虑后续如果变稳定版，还有继续加预制分类，
能力必须提前具备，加预制分类是大概率会发生的」。

**口径**：转给配偶、用于家庭开支、资金已离开本账本 → 记 `EXPENSE`，进「日常 / 家用」(11009) 统计；
`TRANSFER` 口径、`StatRules.SQL_STAT_RELEVANT`、余额重算一字未改。
命名定为 2 字「家用」；与 `SeedCallback.onCreate` 预置标签「家用」同名但分属
`categories` / `tags` 两表，不冲突。图标复用 `heart-handshake`，不新增 drawable。

**根因**：卸载重装不是因为升表（`version` 稳定版前按口径冻结、零改表），
而是 `SeedCallback.onCreate` 只在全新库执行一次，清单改了老库看不到。
本批把「新增预制分类」从**装机动作**改成**一次显式点击**。

**落地**：清单升 v4（version 6 / 115 行 / 一级 16 / 二级 99 / 启用 62），
三处清单逐行一致；新增纯 JVM `core/PresetCategorySync.kt`（按 id 比对 + 占用跳过 +
`MANUAL_CATEGORY_ID_FLOOR = 100000`）；`CategoryDao.maxId()`；
`LedgerRepository.createCategory` 与 CSV / Firefly 新建分类统一走下限分配；
新增 `missingPresetCategories` / `importPresetCategories`（后者在单事务内二次校验 id）；
新增「记账配置 → 补充预制分类」页（预览缺失清单 + 逐条勾选 + 二次确认 + 结果提示）；
`DataRefreshBus.notifyChanged()` 让明细 / 统计立即重查。

**稳定版前口径保留**：本文件「至今未装机 / 只用测试数据 / 覆盖升级路径不是验收范围」
一段 MUST NOT 改写；本批是**种子数据同步能力**，不是 Migration，也不改备份向后兼容口径。
装包说明改为「覆盖安装后到设置 → 记账配置 → 补充预制分类点一次」，
并注明「导入旧加密备份后请再来补一次（备份会整表覆盖分类表）」。
能力提前具备，是为了转稳定版后继续加预制分类时不再要求用户清数据。

**文档负债清偿**：`category-stats` 的「分类导入必须整表替换」收窄为「备份覆盖导入」；
「AUTOINCREMENT 空洞不回填且删除策略可恢复」删除「没有恢复默认入口」的过期理由；
删除弹窗文案、第 51 批 design 的「方案 C 被否决」、第 90 批装包说明同步改写。
`backup-restore` MODIFIED 一份，`reporting-ui` ADDED 一份。

**明确不做**：账户模板同步（`AccountTemplates.ALL` 编译期只读、不入库，随 APK 升级即最新；
自动建账户会污染净资产）；按名称比对；`onCreate` 之外自动补种；
为覆盖安装写 Migration；改 TRANSFER 口径；新增一级「家庭开支」。

**零改表**：`AppDatabase.version`、`Migrations.ALL`、备份 DTO / 信封、
统计口径、4 Tab、三条铁律、零新增 Gradle 依赖 / 权限 / `INTERNET` 全部不动。
新增第 32 个静态脚本 `check_preset_category_sync.py` 与 `PresetCategorySyncTest`；
`restructure-preset-categories` 仍保持活跃（真机验收未回填），本批并入该 change 收口。
零改表，可直接覆盖 v0.2.99。


### 第 121 批实测回填

代码 `e82445959b984e8deb9d42f3b78535f574144717`（首推，55 改 + 10 新，按该 commit sha 回读 837 blob 逐文件比对 0 不一致）
→ 修复 `e24e2e864c4a774f0173bcdb1839ea0f388664e2`（HEAD，release 基于它）。

**首推 CI `47016251610` 失败**：新增的 `SeedCatalogTest` 用例被追加到 class 闭合括号之后，
变成顶层 `@Test`，Kotlin 编译报 top level declaration；沙盒无 Android SDK / Gradle，
CI 日志与 artifact 下载均 403，靠文件结构自查定位。修复 commit 后
push CI `47017152599` **全绿**（31 静态检查 / 单测 / debug APK / release lintVital / 签名核对）。

**出包**：`release.yml` 手动触发 run `47017893844` **success**（head `e24e2e86`）：
R8 混淆、单测、静态检查、签名核对、打 tag `v0.2.100`、建 GitHub Release、
坚果云上传步骤全部 success；构建指标制品名 `...-nsfalse` 证明坚果云未跳过
（`nutstore_skipped=false`）。GitHub Release 附件
`offline-ledger-v0.2.100-release-e24e2e86.apk` 3,706,480 B，
Actions 制品同名包 3,147,668 B（zip 二次压缩口径，非另一个变体）。
坚果云目标按 workflow 默认值为 `/my-apps/offline-ledger-releases/` 下同名文件；
确切路径以该 run 的 Job Summary「坚果云上传诊断」为准（日志 / artifact zip 在沙盒 403，未能直读）。

**未验**：真机入口可见性、勾选手感、补种后统计即时刷新、R8 包冷启动——
`restructure-preset-categories` 与 `add-preset-category-sync` 两份 tasks 的真机验收项保持 `[ ]`，
CI 全绿不得替代真机。本批能力是**提前具备**，不是「已上线稳定版验证通过」。


## 第 122 批：养车拆分 + 分类入口降级 + 字段同步能力（v0.2.101）

**使用者原话**：「养车下面的加油充电拆成两个，加油，充电。分类都改为默认启用」、
「当前是测试数据，卸载重装，加油和充电拆开后按顺序放，id 可以重新分配」、
「记一笔页面中分类已经变成一个低频操作了……不如分类选择器好用」、
「考虑移除分类哪一行，将分类放到数字键盘上面的 chip 里面……当前 chip 已经太多个了，
是不是改成两行」、「分类选择器里面右侧如果是一级分类的是不是用一个边框之类的框出来」。

**Q1/Q3 口径**：养车 (3) 下原 `3001 加油充电` 拆为「加油」(3001) 与「充电」(3002)，
其余顺序整体顺延到 `3001..3010` 共 **10 个二级全部默认启用**；
「充电」复用现有 `bolt`（与「居住 / 电费」同图标，92 个 drawable 零改动）。
因当前是测试数据、验收用卸载重装，id 允许重新分配——这正是稳定版前才有的自由度，
但**不能因此把「老库怎么跟上」留成空白**：Q2 选 B，把上批补种能力扩成
「缺失可补 + 字段不一致可同步」。

**Q2=B**：`PresetCategorySync` 新增纯 JVM `diff()`，按 id 分「缺失」与
「name / iconKey / enabled 不一致」两组；`LedgerRepository` 在单事务内
插入缺失（二次校验 id）、只更新三列（`name` / `iconName` / `enabled`），
MUST NOT 碰 `isArchived` / `sortOrder` / `type` / `parentId` / `colorHex`；
补种页两组各自逐条勾选 + 二次确认 + 结果提示。显式翻转第 121 批
「已存在一律不补」的一半：仍不复活归档、不覆盖排序，但清单改名 / 拆分 / 改启用态
可以被使用者主动同步。导入旧备份会整表覆盖分类表，页面仍提示「导入后请再来补一次」。

**任务 2**：删 `FormRow("分类")` 与 `CategoryStrip`（横向快捷栏无彩色图标、
一屏只露几个），分类降级为键盘上方第 1 行 chip，点开既有 `AllCategoriesDialog`。
`CategoryQuickCandidates` 纯 JVM 出口与 `selectRoot` / `selectCategory` 保留，
ViewModel 仍吃自动记账 + `CategoryInference.pick()` 的预填结果。
chips 由单行 7 枚挤 316dp 改**两行**：第 1 行 账户 / 分类 / 备注，
第 2 行 优惠 / 分期 / 标签 / 模板；转账态仍无账户 / 分类 chip。
删首屏分类行省下的高度大于两行增加的高度，键盘与保存按钮不被挤出。
分类 chip 标识沿用中性圆 + 首字，不引入彩色 Tabler。

**任务 3**：一级区分选**浅底 + 加粗**，否决边框（「全部一级」视图 16 格全是框等于没区分）、
角标（TopEnd 已被停用红点占用）、拼父级前缀（第 57 批 Q3A）。
`CategoryTile.isRoot` 默认 `false`，仅 `CategorySelectSheet.tileOf()` 传 `c.level == 0`，
`CategoryIconGrid` 其余 3 个调用点零回归。

**文档负债清偿**：`reporting-ui` 四处活约束（记一笔保持低摩擦 / 两级快选 /
统一表单网格 / 低频项 chips）就地 MODIFIED；`category-stats` 第 121 批的
清单计数 SHALL 同步为 v5；`check_record_layout.py:69` 的
「CategoryStrip 被误删即报错」硬断言翻转；`record-category-picker-and-root-select`
design 显式记翻转并重写 7.1–7.10；第 121 批两份 change 回填真机验收（使用者已确认 OK）。

**明确不做**：不改统计口径 / `TRANSFER` 逻辑 / 备份 DTO 与信封 / 表结构 /
`AppDatabase.version` / `Migrations.ALL` / 4 Tab / 三条铁律；
零新增 Gradle 依赖 / 权限 / `INTERNET`；账户模板仍不参与同步；
不新增 drawable、不新增一级分类、不新增 change 目录之外的入口。

**零改表**：清单升 v5（version 7 / 116 行 / 一级 16 / 二级 100 / 启用 66 / 停用 50），
三处清单 + `SeedData` + `CategoryIconKeys` + 两处单测 + 计数断言同步；
新增第 33 个静态脚本 `check_category_entry_refine.py`。可直接覆盖 v0.2.100，
本轮验收按使用者口径用**卸载重装**（测试数据），稳定版后靠 Q2=B 不再清库。


## 第 123 批：FF3 二级分类自动推断 + 账户名尾号提取（v0.2.102）

**使用者原话**：「现在从firefly iii导入数据分类映射有点弱，二级分类同名不会自动推断，
需要手动选择」、「不能从firefly iii账户名中提取卡号，需要导入后再手动编辑写卡号后四位」。

两条都是「能力有、没接上」：`readFireflyPlan` 的自动建议只查一级名
（`ck.child` 不参与），而 `importFirefly` 的按 id 分支一旦预填就 `return@forEach`，
把旧路径里「按 child 名复用同名二级」也短路了；
账户侧拿 FF3 原始名做精确等值匹配，没走 `AccountCsvMatch`，
且既有正则只认括号 `(1122)`，FF3 真实样本是裸尾数
（`交通银行信用卡2203` / `中国银行9565` / `中国石化加油卡-5663`）。

**做法**：并入活跃 change `refine-firefly-mapping`，不新建目录。
新增两个纯 JVM 出口：`FireflyCategoryInference.pick()` 四级优先级
（P1 同父级二级 → P2 一级 → P3 跨父级唯一二级 → P4 原名新建，多命中不猜）、
`FireflyAccountName.parse()`（复用 `parseAccountCell` + 全角括号 +
裸尾数 / 分隔尾数；末尾恰好 4 位、纯名 ≥2 字符且非纯数字）。
`FireflyAccountChoice` 加 `sourceCardLast4`；`readFireflyPlan` 账户改走
`resolveAccount` 复合匹配、分类改四级推断；`importFirefly` 新建账户写
`pureName` + `cardLast4`；预览行显示「识别尾号 xxxx」。
`inferAccountType` / `plan.accountNames` / `openingBySource` 一字不动。

**明确不做**：不改表结构 / `AppDatabase.version = 12` / `Migrations.ALL` /
备份 DTO / CSV 自有导出导入口径 / FF3 幂等键 / 三态期初 /
`CategorySelectDialog` / 统计口径 / 4 Tab / 三条铁律；零新增依赖 / 权限 /
`INTERNET`。`cardLast4` 列自第 30 批就在，可直接覆盖 v0.2.101。

**脚本翻转**：`check_firefly_mapping.py` 原断言「delta 恰好 2 条」→ 4 条；
原「ADDED 与基线标题冲突即报错」是第 74 批「delta 不合并」的旧假设，
第 122 批起 delta 同批合并回主 spec，改为「新 2 条 MUST 已在主 spec」正向断言。

---

### 第 122 批实测回填（使用者 2026-12-03 已从坚果云取到包）

- 代码 `ce3d79a6` → 修复 `d683809e`（`row()` helper 误传 5 参数）→
  二次修复 `2fa33bc9`（`existing(11L)` 写成「日常」而 `row()` 默认名是 `n11`，
  多出一条 outdated）。两次失败 run `47028019238` / `47028823727` 均挂在单测。
- push CI `47029439907` **success**；release `47030161366` **success**
  （head `2fa33bc9`，R8 混淆 / 单测 / 静态检查 / 签名核对 /
  打 tag / 建 Release / 坚果云上传 全部 success）。
- tag `v0.2.101`，附件 `offline-ledger-v0.2.101-release-2fa33bc9.apk`
  **3,706,512 B**。
- **使用者确认**：已从坚果云取到新包，并确认「补充预制分类」流程 OK；
  本批按测试数据口径建议卸载重装（养车 id 整体重排，字段同步救不了
  `categoryId` 错位）。三份 change 的真机验收项仍留 `[ ]`，不因取到包提前勾选。


### 第 123 批实测回填（2026-12-03）

- 代码链：`55521839`（主体）→ `cc17ee94`（修 `Long? in Set<Long>` 编译风险 +
  nullable `assertEquals` 重载风险）→ `0eb53fb5`（CI 诊断增强）→
  `70a3795e`（**真正根因**：`val parsed` 被插进 `accountDao.insert(` 的实参位置，
  Kotlin 不允许在函数实参区声明 `val`）。
- 失败 run：`47035585186` / `47036476182` / `47036903500`，均挂在「运行单元测试」
  的 `compileDebugKotlin`；前两次因日志端点 403 只能猜，第三次靠
  `::error::` annotation 一次定位到 `LedgerRepository.kt:1429`。
- push CI `47037372715` **success**；release `47038184659` **success**
  （head `70a3795e`，R8 混淆 / 单测 / 静态检查 / 签名核对 / tag /
  Release / 坚果云上传 全部 success）。
- tag `v0.2.102`，附件
  `offline-ledger-v0.2.102-release-70a3795e.apk` **3,706,512 B**。
- **诊断增强留痕**：`build.yml` / `release.yml` 的单测 step 现在会在失败时把
  Gradle 编译 / 断言错误行输出为 check-run annotation。沙盒取 job log 常被 403，
  以后定位 CI 失败不必再靠猜；门禁语义与退出码不变。
- **真机验收仍留 `[ ]`**：§9 九项（二级自动回填 / 同名不猜 / 尾号落位 /
  不误伤 / 幂等零回归等）待使用者在 R8 包上验，CI 全绿不替代真机。


## 第 124 批：FF3 导入页加分类映射说明 + 大段文案精简（v0.2.103）

**使用者原话**：「不改代码逻辑了，加一下说明，在导入firefly iii数据页下面
加一下分类映射说明。另外当前导入说明里面是大段文本，精简凝练一下，
让说明清晰简洁。大段文字会减少阅读意愿。」

v0.2.102 真机确认：FF3 扁平单级分类名 `正餐` 推断不到「餐饮 / 正餐」
（`child` 为空，P1/P3 都要求非空），会按原名新建一级「正餐」。
上一轮建议补一支 P3′ 改代码，**使用者明确否决**，选择自己去调整 FF3 命名，
只要求把规则讲清楚。

**做法**：并入活跃 change `refine-firefly-mapping`，不新建目录、不改任何 spec。
导入页三段连写大段 → 一句 + 「导入要点」4 短行 + 「分类映射说明」5 短行；
预览页「分类映射（N）」标题下加一行就地提示；期初三态 / 确认弹窗长句压短；
新增纯展示 `FireflyNoteBlock`。`docs/FireflyIII导入说明.md` 散文改表格 + 短要点，
**订正第 123 批「绝大多数情况都能自动对上」这句误导**（只在 FF3 写成
`一级-二级` 时成立），明写「`正餐` → 不推断，按原名新建一级」，
并删掉第 22 批遗留的 `version = 7` 覆盖安装警告。

**结论口径（页面与文档一致）**：想自动对上二级，FF3 分类名 **MUST** 写成
「一级-二级」（半角 `-`、一级名与本机逐字一致）；只写二级名会新建一级分类。

**明确不做**：`FireflyCategoryInference` / `FireflyCsvCodec` /
`FireflyAccountName` / `readFireflyPlan` / `importFirefly` 一字不动；
不改表结构 / `AppDatabase.version = 12` / 备份 DTO / 幂等键 / 统计口径；
零新增依赖 / 权限 / `INTERNET`。v0.2.102 可直接覆盖安装。


### 第 124 批实测回填（2026-12-03）

- 代码 `2d1830e9`（parent `96aeb6b`，单次提交 28 个文件、零新增文件）。
- push CI `47048367956` **success**；release `47049316442` **success**
  （head `2d1830e9`，R8 混淆 / 单测 / 静态检查 / 签名核对 /
  tag / Release / 坚果云上传 全部 success）。
- tag `v0.2.103`，附件
  `offline-ledger-v0.2.103-release-2d1830e9.apk` **3,722,896 B**。
- 本批 **推断 / 落库逻辑一字未动**，`FireflyCategoryInference.pick()`、
  `FireflyCsvCodec.buildPlan()`、`FireflyAccountName.parse()`、
  `readFireflyPlan`、`importFirefly` 全部保持 v0.2.102 行为；
  即 `正餐` 仍是「按原名新建一级」，只是页面与文档现在把这个规则写明。
- **真机验收仍留 `[ ]`**：§10 五项（短行可读 / 预览页就地提示 /
  期初短句无截断 / 推断行为零变化 / 覆盖安装不丢数据）待验。


## 第 125 批：统计页 IA 收口（v0.2.104）

使用者真机反馈 7 点，归成一句话：**统计页把「说明」和「控件」都摊在页面上，
重点被稀释**。顶部 4 行、总结卡 8 层字号穿插、趋势卡 3 处口径说明，
与上轮 FF3 导入页「大段文字会减少阅读意愿」是同一个问题。

**做法**：新建活跃 change `refine-stats-page-ia`（现有 12 个活跃 change 无统计页主题）。
参考明细页第 119/120 批，顶部从 4 行压成 1 行：
`统计 + ◀ 周期 ▶ + CNY 灰字 + ⋮`；⋮ 内三组（周期 ✓ / 币种 ✓ /
统计口径与资产推算说明），底部 ⓘ 常驻行删除但弹窗内容一字不动。
删「当前币种：X · 不跨币种汇总」整行与趋势卡两行常驻口径说明，
净结余态只留一句计算定义。总结卡删首行 `period · CNY`、重排成
「小标题 → 大数字 → 收入/结余两格 → 进度条 → 细线 → 脚注区」，
全卡只剩 3 级字号；均值 / 预算 / 进度条全部保留。
总支出 `-`、收入 `+`、趋势气泡支出 `-`，遮蔽态仍 `****`。
趋势卡标题简化「趋势」，`⛶ 横屏放大` 从卡底上移到标题行右侧，
4 枚 chip 保持第二行（**第 126 批已翻转，见下节**），横屏全屏页标题仍带完整粒度。

**下钻行可点**：`StatsDrillSheet` 加 `onEditRecord`，行 `.clickable`
→ `closeDrill()` → `openEditor(r.id)`，与明细页 / 账户页 / 虚拟账本页
共用同一条编辑路径。在 `category-stats` 两条 spec 里显式澄清：
第 69 批 Q6A 禁止的是「跳 Tab + 注入筛选状态」，不是「打开单条记录编辑器」；
MUST NOT 加「明细」按钮或跨 Tab 出口。

**明确不做**：统计口径、`drillDownRows*` SQL / `LIMIT 100` / `DrillRow` 投影、
`ChartData.netSlices`、合计一致性警告、环图径向折点、三级下钻范围、
跳明细 Tab / 注入 `DetailViewModel`、4 Tab、表结构、`AppDatabase.version = 12`、
`Migrations.ALL`、备份 DTO、`CategorySelectDialog`、`AmountMask` 语义、
`LedgerType`、红绿语义与反转开关；零新增依赖 / 权限 / `INTERNET`。
**零改表，v0.2.103 可直接覆盖安装。**

`reporting-ui` 4 条 MODIFIED + `category-stats` 2 条 MODIFIED，
主 spec 同步追加「第 125 批修订」段落；`check_stats_merge.py` 加防回归断言。


### 第 125 批实测回填（2026-12-03）

- 代码 `8be08d5b`（parent `e02ccbd6`，单次提交 34 个文件、新增 5 个：
  `refine-stats-page-ia` 四件套 + 2 份 delta）。
- push CI `47054570471` **success**（Kotlin 编译 / 全量静态检查 / 单测 全绿，
  单次提交无编译失败）。
- release `47055271046` **success**（head `8be08d5b`，R8 混淆 / 单测 /
  静态检查 / 签名核对 / tag / Release / 坚果云上传 全部 success）。
- tag `v0.2.104`，附件
  `offline-ledger-v0.2.104-release-8be08d5b.apk` **3,722,900 B**。
- Release 页：https://github.com/wzzhuz/offline-ledger/releases/tag/v0.2.104
- **零改表、零改统计口径**：`AppDatabase.version = 12` 与 `Migrations.ALL`
  一字未动，`drillDownRows*` / `LIMIT 100` / `ChartData.netSlices` /
  合计一致性警告 / 环图径向折点全部保持 v0.2.103 行为。
  v0.2.103 可直接覆盖安装，不需要卸载重装。
- **真机验收仍留 `[ ]`**：tasks §10 七项（顶部一行 / 冗余说明消失 /
  总结卡 3 级字号与负号 / 趋势卡标题行 / 下钻点行开编辑器 /
  图表零回归 / 覆盖安装不丢数据）待验。


## 第 126 批：趋势卡 4 枚 chip 并入标题行（v0.2.105）

**使用者真机反馈**：「趋势卡片里面『支出』『收入』『两者』『净结余』四个按钮
是否放到标题栏里面，和『趋势』标题同行，4 枚 chip 是否也在第一行更好」。
四个按钮与 4 枚 chip 是同一组（`TrendMetric` 四个枚举值），
第 125 批把它们留在第二行。使用者确认「改纯图标」。

**做法**：在活跃 change `refine-stats-page-ia` 内追加一批修订，**不新建 change**。
标题行合并为「趋势 + 4 枚 `weight(1f)` 均分 chip + 36dp ⛶ 纯图标」，
删除独立第二行；chip label 统一 `labelSmall` + `maxLines = 1`。
`ChartZoomButton` 加 `iconOnly: Boolean = false`，默认形态不动
（年度资产卡仍是「⛶ 横屏放大」文字按钮），趋势卡传 `true`；
两种形态共用同一段 launch 与 `ChartFullscreenActivity.intentFor`，
纯图标用 `semantics` 保留 `contentDescription = "横屏放大"`。

**第 125 批的结论被显式翻转**：「4 枚 × ~56dp 加标题必截字」只在
「chip 自然宽度 + ⛶ 带文字按钮」前提下成立；改成均分 + 纯图标后
360dp（可用 328dp）实测约 322dp 放得下。主 spec / delta / Scenario /
proposal / design 的「考虑过的其他方案」表 / 活文档 **逐处写明翻转及成立前提**，
`check_stats_merge.py` 加新要素与旧第二行防回归断言。
兜底（「净结余」→「净额」）**不提前启用**，留真机判。

**明确不做**：`TrendMetric` / `metricLabel()` / `setTrendMetric` /
`series`·`max`·`axis` 派生 / `LineChart` / 横屏全屏页标题 / 净结余计算定义 /
点数据点气泡 / 四项摘要 / 年度资产卡 / 统计口径 / SQL / 表结构 /
`AppDatabase.version = 12` / 4 Tab / 三条铁律 / 零新增依赖。
**零改表，v0.2.104 可直接覆盖安装。**


### 第 126 批实测回填（2026-12-03）

- 代码 `46e09090`（parent `e31f3433`，单次提交 30 个文件、零新增文件，
  在活跃 change `refine-stats-page-ia` 内追加修订）。
- push CI `47061144851` **success**（Kotlin 编译 / 全量静态检查 / 单测 全绿，
  单次提交无编译失败）。
- release `47062167438` **success**（head `46e09090`，R8 混淆 / 单测 /
  静态检查 / 签名核对 / tag / Release / 坚果云上传 全部 success）。
- tag `v0.2.105`，附件
  `offline-ledger-v0.2.105-release-46e09090.apk` **3,722,896 B**。
- Release 页：https://github.com/wzzhuz/offline-ledger/releases/tag/v0.2.105
- **零改表、零改统计口径**：`TrendMetric` / `metricLabel()` / `setTrendMetric` /
  `series`·`max`·`axis` 派生 / `LineChart` / `drillDownRows*` / `LIMIT 100` /
  `ChartData.netSlices` / `AppDatabase.version = 12` / `Migrations.ALL`
  全部保持 v0.2.104 行为。v0.2.104 可直接覆盖安装，不需要卸载重装。
- **真机验收仍留 `[ ]`**：tasks §13 六项（360dp 同行不截字 / 「净结余」完整 /
  ⛶ 可点且横屏页标题完整 / 资产卡文字按钮零回归 / 4 枚 chip 切换正常 /
  覆盖安装不丢数据）待验。


## 第 127 批：趋势卡指标改轻量文字 tab（v0.2.106）

**使用者真机反馈**：「4 个 chip 有一个大边框，和标题风格不搭。
另外 chip 留白比较大，4 个按钮占了大量空间」。

**诊断**：根因不是布局，是 M3 `FilterChip` 的默认装饰——
1dp outline、16dp 水平内边距、选中态图标槽、32dp minHeight、状态层，
再加第 126 批为防截字加的 `Modifier.weight(1f)` 均分（每枚硬占 63dp），
四层叠成「带框豆腐」，把整行撑满且和纯文本「趋势」不同族。

**做法**：在活跃 change `refine-stats-page-ia` 内追加一批修订，**不新建 change**。
复用项目既有 `CategorySelectSheet.SelectNavItem` 的视觉语言，
新增 `TrendMetricTab`：纯文字 + `Primary@10%` 极浅圆角底 + 无边框，
28dp 高、`horizontal = 8.dp / vertical = 4.dp`、`labelSmall`；
选中态「主色 + `SemiBold` + 浅底」，未选中态「中性灰 + 透明底」。
去掉 `weight(1f)` 均分，改为按内容宽度排布、整组靠右，
标题与 tab 组之间一个 `Spacer(Modifier.weight(1f))` 撑开：
4 枚合计从 252dp 降到约 163dp，总占用 326dp → 247dp，多出约 81dp 呼吸空间。

**不是推翻第 126 批**：上批均分是「能不能放同一行」的防截字工程手段，
本批是「放进去后好不好看」；换成轻量 tab 后文字本身窄 35%，
无需均分也放得下。主 spec / delta / Scenario / proposal / design §10 /
活文档 §7.108 逐处写明两个问题的区别，`check_stats_merge.py` 改成按
`TrendCard` 函数体精确切片断言（`OtherRankCard` 仍有自己的 FilterChip，
全局禁用会误伤）。`ChartZoomButton` 两种形态、横屏页标题、4 枚选中逻辑零改动。

**明确不做**：`TrendMetric` / `metricLabel()` / `setTrendMetric` /
`series`·`max`·`axis` 派生 / `LineChart` / `ChartZoomButton` / 横屏全屏页 /
净结余计算定义 / 点数据点气泡 / 四项摘要 / 年度资产卡 / `OtherRankCard` /
统计口径 / SQL / 表结构 / `AppDatabase.version = 12` / 4 Tab / 三条铁律 /
零新增依赖。**零改表，v0.2.105 可直接覆盖安装。**


### 第 127 批实测回填（2026-12-03）

- 代码 `e4485735`（parent `af0fc457`，单次提交 30 个文件、零新增文件，
  在活跃 change `refine-stats-page-ia` 内追加修订）。
- push CI `47068041163` **success**（Kotlin 编译 / 全量静态检查 / 单测 全绿，
  单次提交无编译失败）。
- release `47069095986` **success**（head `e4485735`，R8 混淆 / 单测 /
  静态检查 / 签名核对 / tag / Release / 坚果云上传 全部 success）。
- tag `v0.2.106`，附件
  `offline-ledger-v0.2.106-release-e4485735.apk` **3,722,896 B**。
- Release 页：https://github.com/wzzhuz/offline-ledger/releases/tag/v0.2.106
- **零改表、零改统计口径**：`TrendMetric` / `metricLabel()` / `setTrendMetric` /
  `series`·`max`·`axis` 派生 / `LineChart` / `ChartZoomButton` 两种形态 /
  `OtherRankCard` / `drillDownRows*` / `LIMIT 100` / `ChartData.netSlices` /
  `AppDatabase.version = 12` / `Migrations.ALL` 全部保持 v0.2.105 行为。
  v0.2.105 可直接覆盖安装，不需要卸载重装。
- **真机验收仍留 `[ ]`**：tasks §16 六项（无边框不截字 / 选中态可辨 /
  留白舒服 / 4 枚切换正常 / ⛶ 与资产卡零回归 / 覆盖安装不丢数据）待验。


## 第 128 批（v0.2.107）：来源字段不再被编辑抹掉 / 可手动填 / 剪贴板窗口复用重读

**使用者反馈两点**：① 通过分享或复制粘贴插入的记录，修改分类或补齐缺失字段后
「来源新信息」会丢；来源字段应开放手动输入（支付宝 / 微信之外的自定义来源
与交易编号），做成数字键盘上方第二排 chip。② 剪贴板记账记完一笔不关窗口，
桌面上再次点「剪贴板记账」识别不到文本。

**① 是真 bug，不是显示问题**：`RecordEditorViewModel.EditorState` 没有
`importSource` / `sourceId` 两列，`load()` 读出 `r` 未回填、`save()` 重新构造
`RecordEntity(...)` 也未带，`updateRecord()` 整行写回时被 Kotlin 默认值
`null` 覆盖。详情页 `if (row.importSource.isNotBlank())` 才显示来源，于是「没了」。
结果页「一键改分类」走 `updateRecordCategory()` 的 `r.copy(...)` 不丢来源，
丢的只有普通「编辑流水」路径 —— 这个「一半路径正常」的假象排查时要留意。

**做法（零改表）**：复用既有两列与 `records(importSource, sourceId)` 唯一索引。
新增 `core/RecordSourceRules`（纯 JVM 归一化：都空写 null、一空一非空拦截、
都有值保留）+ 5 个单测；`RecordDao.countByImportSourceExcept` 排除自身查重；
`EditorState` 增两列、load 回填、save 原样写回、保存前查重并给可读文案；
第二排 chips 新增「来源」chip + `SourceSheet`（来源名 / 交易编号两输入框、
支付宝 / 微信快捷填入、`清空来源`），第一行账户 / 分类 / 备注不变，
支出新建态第二排 5 枚按权重仍 ≥40dp 点击区。
快捷填入刻意写 `alipay` / `wechat` 原值而非中文，否则同一订单号会绕过
复合唯一索引造成重复记账。

**草稿页翻转第 101 批「来源号只读」**：改为来源名与来源号都可编辑，
默认 `alipay` / `wechat`，仍走 `commitTextIntake` 既有去重，原文绝不入库。
delta / design / `check_text_intake.py` 逐处写明翻转理由，
不悄悄改掉旧结论。

**② 根因是生命周期边界**：第 102 批 `singleTask` 解决的是「主 App 打开时
点图标没反应」；本轮是「同一个 `TextIntakeActivity` 窗口仍在前台被重新切前」。
`onNewIntent` 里同步读剪贴板早于窗口持焦点 → 读到空 → `clipboardConsumed=true`、
显示「未收到文本」，随后 `onResume` 被 consumed 护栏挡住；部分 ROM 甚至不回调
`onNewIntent`。修法：`onNewIntent` 只置 armed 并 `decorView.post` 读一次
（已在前台时系统不再回调 `onResume`，必须自己 post）；`onPause` 递增
`foregroundSession`；`onResume` 按「armed / 首次 pending 未消费 /
新前台会话且已消费过」三条件统一重读；读完清 `clipboardPending`。
不注册后台监听、不加权限、不无条件重读。

**change 拆分**：不新建 change，分别追加进活跃的
`refine-category-entry-in-record`（记一笔来源字段）与
`text-intake-diagnosis`（草稿页 + 剪贴板生命周期），避免两层 delta 同改
同一份 `RecordEditorDialog` / `TextIntakeActivity`。
新增 `scripts/check_record_source.py` 并挂进双 workflow。

**明确不做**：表结构 / `AppDatabase.version = 12` / `Migrations.ALL` /
备份 DTO 与信封 / CSV 列定义 / `commitTextIntake` 写入口 / 统计口径 /
金额精度 / 4 Tab / 三条铁律 / 原文落库 / 零新增依赖与权限。
**v0.2.106 可直接覆盖安装。**


### 第 128 批实测回填（2026-12-03）

- 代码 `cb0cd513`（parent `0d74a93d`，单次提交 **39 个文件、新增 3 个**：
  `core/RecordSourceRules.kt`、`RecordSourceRulesTest.kt`、
  `scripts/check_record_source.py`；其余 36 个为原地修订，
  分别追加进 `refine-category-entry-in-record` 与 `text-intake-diagnosis` 两个活跃 change，**未新建 change**）。
- push CI `47079146031` **success**（Kotlin 编译 / 全量静态检查 / 单测 全绿；
  新增的 `RecordSourceRulesTest` 5 个场景通过，单次提交无编译失败）。
- release `47080237440` **success**（head `cb0cd513`，R8 混淆 / 单测 /
  静态检查 / 签名核对 / tag / Release / 坚果云上传 全部 success）。
- tag `v0.2.107`，附件
  `offline-ledger-v0.2.107-release-cb0cd513.apk` **3,722,896 B**。
- Release 页：https://github.com/wzzhuz/offline-ledger/releases/tag/v0.2.107
- **零改表**：表结构 / `AppDatabase.version = 12` / `Migrations.ALL` /
  备份 DTO 与信封 / CSV 列定义 / `commitTextIntake` 写入口 / 统计口径 /
  金额精度 / 4 Tab / 三条铁律 / 原文内存态口径 全部保持 v0.2.106 行为。
  v0.2.106 可直接覆盖安装，不需要卸载重装。
- **真机验收仍留 `[ ]`**：`refine-category-entry-in-record` §21 五项、
  `text-intake-diagnosis` §23 五项，共十项待验。
- 第 126 / 127 批的真机项仍全部 `[ ]`（本轮使用者未回填具体项，按约定不动）。


## 第 129 批（v0.2.108）：优惠上界翻转 + 数字键盘 + 术语对齐

**使用者真机反馈两点**：① 记一笔「实付 5 元、优惠 10 元」保存失败，
提示「优惠金额不能超过账单金额」——实际账单不就是 15 元吗？
② 优惠金额默认调起的不是数字键盘。

**① 是第 67 批的口径误植，不是新需求**。
`ExtraAmountRules.validate` 里 `if (d > amountCents) return "优惠金额不能超过账单金额"`
把一羽 CSV 手册「优惠不能超过账单金额」照搬成了「优惠 ≤ 实付列」。
但同一份 proposal 第 11 行自己写着官方把「金额」定义为**实际的金额**（实付），
而本 App 的账单金额（原价）= `amountCents + discountCents`。
于是这句约束按原价读恒真、按实付读与官方定义自相矛盾 —— 是个假阳性。
正确做法是**先确认外部口径里每个名词映射到本 App 的哪一列**，
而不是看到「金额」二字就往 `amountCents` 上套。

**修法（零改表、零改统计口径）**：`validate()` 删上界、只留 `d > 0`；
`RecordEntity` 注释、单测 02 / 新增 08（实付 5 / 优惠 10 / 原价 15）、
proposal / design / tasks / 四份 delta / 活文档逐处写明「第 129 批翻转及理由」。
`amountCents` 仍是实付真相源，`originalCents()` 恒等式、
全部 `SUM(amountCents)`、CSV 列、`duplicateKey()`、备份 DTO、表结构零改动。
自动记账那道「原价 = 实付 + 优惠」算术护栏原封不动 —— 放宽上界**不等于**
放宽误记门槛；支付宝「订单金额 15 / 优惠 10 / 实付 5」原文反而能自动落库了
（此前会被这句打成 missing 降级草稿）。转账 `abs(fee) < amount` 不动：
那里 `amount + fee` 是实际扣款，为负是真该拦的。

**术语对齐**：记一笔三行预览与详情页从「原始金额 / 优惠 / 实际金额」
改为「**账单金额（原价） / 优惠 / 实付（上方金额）**」。
不新增任何说明长句，只把三个词换成使用者口径，
顺带让「上方大字是实付、15 元的是账单金额」一眼可分。

**② 优惠输入框确实没设 `keyboardOptions`**。
加 `KeyboardType.Decimal`（与同文件「每期金额」、详情页「金额（元）」同款，
两个 import 早已存在，零新增依赖）；并在 `setExtra()` 单一出口过滤为
「数字 + 至多一个小数点」，挡掉负号 / 字母 / 多小数点 ——
`KeyboardType.Decimal` 只是 hint，部分输入法仍可粘贴负号，
而 `Cents.fromYuan` 接受负号、校验又要求 `d > 0`，不过滤只会换来一句报错。
自动记账草稿页「实付金额」顺手同款。优惠 sheet 不自动聚焦，避开 ROM 闪动。

**CI 补债**：`scripts/check_extra_amount.py` 从 v0.2.47 起就没挂进过任何
workflow，本批首次挂进 build / release 双 workflow，并加两组新断言
（不得再出现上界拦截；优惠 / 草稿金额 MUST 带数字键盘 + 过滤）。
第 67 批的契约终于真正进 CI。

**change 拆分**：不新建 change，追加进仍活跃的 `add-discount-and-fee`
（同主题、同文件，拆新 change 会两层 delta 同改 `ExtraAmountRules.kt`）。
其余 12 个活跃 change 与第 126 / 127 / 128 批真机项一律不动。

**明确不做**：表结构 / `AppDatabase.version = 12` / `Migrations.ALL` /
`amountCents` 语义 / 统计与余额口径 / CSV 与备份格式 / 自动记账算术护栏 /
转账手续费范围 / 自定义键盘组件 / 零新增依赖与权限。
**v0.2.107 可直接覆盖安装。**


### 第 129 批实测回填（2026-12-03）

- 代码 `608cecbb`（parent `c50fcac33`，单次提交 **41 个文件、0 新增**：
  全部为原地修订，追加进仍活跃的 `add-discount-and-fee`，**未新建 change**）。
- push CI `47095335017` **success**（Kotlin 编译 / 全量静态检查 / 单测 全绿；
  `ExtraAmountRulesTest` 含新增 08「实付 5 / 优惠 10 / 原价 15」通过，
  单次提交无编译失败）。
- release `47096276599` **success**（head `608cecbb`，R8 混淆 / 单测 /
  静态检查 / 签名核对 / tag / Release / 坚果云上传 全部 success）。
- tag `v0.2.108`，附件
  `offline-ledger-v0.2.108-release-608cecbb.apk` **3,722,896 B**。
- Release 页：https://github.com/wzzhuz/offline-ledger/releases/tag/v0.2.108
- **零改表**：表结构 / `AppDatabase.version = 12` / `Migrations.ALL` /
  `amountCents` 实付真相源 / 所有 `SUM(amountCents)` 统计与余额联动 /
  CSV 列与 `duplicateKey()` / 备份 DTO / 自动记账算术护栏 /
  转账 `abs(fee) < amount` 全部保持 v0.2.107 行为。
  v0.2.107 可直接覆盖安装，不需要卸载重装。
- **首次进 CI 的契约**：`check_extra_amount.py` 自 v0.2.47 起从未挂进
  workflow，本批挂进 build / release 双流程，静态检查确实跑到了它。
- **真机验收仍留 `[ ]`**：`add-discount-and-fee` §9 六项，
  另有 §7 原五项仍未回填。第 126 / 127 / 128 批真机项按约定全部不动。


## 第 130 批（v0.2.109）：微信原文优惠不再被丢弃

**使用者反馈**：贴出一笔微信话费充值原文
（`原价 ￥15.00` / `优惠 中行财富节5元优惠￥5.00` / 实付图片不可复制），
「从剪贴板复制没有自动填充优惠信息，金额也推断出来了」。

核查结论：**不是解析失败**。识别成微信、单号 / 时间 / 商户 / 账户全中，
原价 15.00 与优惠 5.00 都抽到了，10.00 正是由两者推导。
但 `parseWechatExpense` 第 454 行 `discountCents = null` 是硬编码的 ——
优惠只被当成算实付的中间量，草稿与落库都丢掉，
结果页那行还因 `if (draft.discountCents != null)` 连文字都不显示。

**根因是第 100 批的护栏扩错了对象**。design 第 358–360 行写
「`discountCents` 保持 null（算术不是原文实付校验）」，
`WechatTextIntakeTest` 与 `TextIntakeDraftPickerTest` 两处 `assertNull` 把它锁死。
那条理由只适用于**候选实付**（金额是图片、`15 − 5` 必须人工核对），
不适用于原文白纸黑字给出的 `￥5.00`。为防一个风险牺牲一个已拿到的事实，
属于「护栏越界」——与第 129 批「把竞品手册的账单金额错安到实付列」是同一类坑。

**修法（零改表、零改统计口径）**：推导成立时填 `discountCents = dc`；
`commitTextIntake` 本来就会调 `ExtraAmountRules.validate`，第 129 批后只校验 `d > 0`，
500 直接放行，**落库路径一行不用改**。
结果页 InfoCard 与草稿页用第 129 批三行术语
「账单金额（原价） / 优惠 / 实付（上方金额）」；
草稿页加**只读三行摘要 + 单向「清除优惠」按钮**，不新增输入框
（目标是核对不是二次录入，让用户自己算 `原价 = 实付 + 优惠` 最容易出错）；
改实付金额自动清优惠，保住恒等式。

**明确不动**：微信 `readyForAutoCommit = false` 永远只到草稿（金额是图片，
`check_text_intake.py` 锁着）、资金流转不进解析、
`importSource=wechat + 交易单号` 幂等键、原文不入库、
表结构 / `version 12` / `Migrations.ALL`、全部 `SUM(amountCents)` 统计与余额联动、
第 129 批优惠校验、零新增依赖与权限。**v0.2.108 可直接覆盖安装。**

**change 拆分**：不新建 change，追加进仍活跃的 `text-intake-diagnosis`
（第 100 批微信草稿就在这儿，同文件同主题）。两处 `assertNull` 翻转 +
新增使用者原文单测（断言 `discountCents=500` / `amountCents=1000` /
`wechat` / 单号 / 仍不自动落库），design / proposal / tasks / reporting-ui delta /
主 spec / 提示词文档 / 活文档 §7.111 / `check_text_intake.py` 逐处写明翻转，不悄悄改。

**v0.2.108 真机回填**：使用者确认「验证 ok 了」，
`add-discount-and-fee` §9 六项按本轮 Q6 一并回填为 `[x]`。
第 126 / 127 / 128 批真机项仍按约定不动。


### 第 130 批实测回填（2026-12-03）

- 实现提交 `ffb317b3`（parent `1a05c432`，**37 个文件、0 新增**：
  全部原地修订，追加进仍活跃的 `text-intake-diagnosis`，**未新建 change**）。
- **首推 CI `47105578704` FAILED**：`Task :app:testDebugUnitTest FAILED` /
  `WechatTextIntakeTestKt > initializationError`。Kotlin 编译本身通过，
  失败在 JUnit 类扫描期 —— 新增单测用追加方式落到了
  `WechatTextIntakeTest` 的 class 闭合大括号**之外**，成了 top-level `@Test`，
  JUnit 找不到对应测试类。**不是断言失败、不是业务代码问题**。
- 修复提交 `790975f8`（单文件、1 个 blob）：把该测试移回 class 内、
  补回闭合大括号，其余一字未动。修复后 push CI `47106311362` **success**。
- release `47107228478` **success**（head `790975f8`，R8 混淆 / 单测 /
  静态检查 / 签名核对 / tag / Release / 坚果云上传 全部 success）。
- tag `v0.2.109`，附件
  `offline-ledger-v0.2.109-release-790975f8.apk` **3,722,896 B**。
- Release 页：https://github.com/wzzhuz/offline-ledger/releases/tag/v0.2.109
- **零改表**：表结构 / `AppDatabase.version = 12` / `Migrations.ALL` /
  `amountCents` 实付真相源 / 所有 `SUM(amountCents)` 统计与余额联动 /
  CSV 列与 `duplicateKey()` / 备份 DTO / 第 129 批优惠校验 /
  转账 `abs(fee) < amount` 全部保持 v0.2.108 行为。
  **v0.2.108 可直接覆盖安装，不需要卸载重装。**
- 微信 `readyForAutoCommit = false` **未放宽**：本批只为「原文优惠随草稿保留」，
  不为带优惠把微信变成自动落库；`check_text_intake.py` 第 130 批断言锁住。
- **v0.2.108 真机回填**：使用者确认「验证 ok 了」，
  `add-discount-and-fee` §9 六项按本轮 Q6 一并回填为 `[x]`。
- **真机验收仍留 `[ ]`**：`text-intake-diagnosis` §25 六项，
  另有 §23 第 128 批五项仍未回填。第 126 / 127 批真机项按约定全部不动。


## 第 131 批（v0.2.110）：余额调整记录可用性收口

**使用者三连反馈**：① 资产里 ⋮ 的「对账」怎么用、记得说过要改成「余额调整」、
改实际余额会产生什么动作；② 余额调整记录里撤销没有二次确认，撤销后记录还在，
却不能编辑、不能删除；③ 记录没有操作时间。

**答疑结论**：⋮「对账」在账户详情页（第 105 批 3A 收敛），输实际余额后
`reconcile()` 单事务三步 —— 插 `balance_adjustments`（不写 `records` 表）→
`rebuildAllBalancesInternal()` 全量重算 → 推进 `lastReconciledAt` 锚点（只用于缩小核对范围）。
差额 0 不生成记录仍推进锚点；`≤ 阈值`（默认 1.00 元）一键校准；
`> 阈值` 默认「先核对」+ 备注必填 + 二次确认。校准不进支出明细 / 分类统计 / 月报 / 年报。
**第 113 批确实说过「不改名」**：归档 change `credit-billing-cycle/proposal.md` 第 17、
21–23 行写「4A 新功能命名账单周期 / 历史账单，⋮ 原『对账』仍是余额校准、不改名、不合并」。
落地只改了一半 —— 列表叫「余额调整记录」、指标卡叫「余额校准」、入口仍叫「对账」、
设置页叫「对账尾差阈值」、关于页还得专门解释「两个对账不是一回事」。

**本批改动（零改表）**：

- **术语统一**：⋮ 入口 / 弹窗标题 / 指标卡 / 设置页阈值 / 错误文案 → 「余额调整」；
  锚点展示「上次对账」→「上次核对」；「对账」保留给银行账单口径
  （资产页「本期对账」、历史账单「逐期对账」）。`AppFacts` 与 `check_billing_cycle.py` 4A 断言同步。
  **显式翻转**第 113 批「不改名」结论，design / proposal / 主 spec 逐处留痕，不悄悄改。
- **撤销二次确认**：同文件「清理已完成分期」「删除账户」早有现成 `AlertDialog` 模式，
  这里漏用。文案写明「余额回到未校准数值、记录保留为已撤销」；取消不动数据。
- **已撤销行不再僵尸**：DAO 加 `deleteRevoked`（SQL 锁 `isRevoked = 1`），
  Repository 加 `deleteRevokedAdjustment` 单事务（byId 校验 + require + 删 + 重算），
  ViewModel / UI 各接一层，删除前再二次确认。已撤销行本就不参与余额计算，
  删除后余额不变 —— 弹窗写明。**不做编辑差额**（篡改真相源）、**不做恢复**（要重定义锚点）。
- **操作时间**：`createdAt` 字段与备份 DTO 一直有、`reconcile()` 也写了值，
  只是 UI 漏渲染；而主 spec 第 331 行本来就 SHALL「时间」，属明确 spec 违背。
  用 `RecordTimeText.detail(createdAt, false)` 显示 `yyyy-MM-dd HH:mm`，
  `0` 显示「时间未记录」，不造秒级假精度。

**明确不动**：表结构 / `AppDatabase.version = 12` / `Migrations.ALL` / 备份 DTO /
`reconcile()` 三步事务 / 差额 0 不生成记录 / 尾差阈值与「先核对」流程 /
校准不进 `records` 表与全部收支报表 / 统计与余额真相源 / `importSource` 幂等 /
4 Tab / 三条铁律 / 零新增依赖与权限。**v0.2.109 可直接覆盖安装。**

**已知但本批不修**：`revokeAdjustment()` 不回退锚点，撤销后「上次核对」仍停在旧时间、
`lastReconciledBalanceCents` 与当前余额不一致，`anchorAfterCount` 仍按旧锚点算；
锚点没有历史表、回退目标需单独定义，只登记不改代码。
「撤销于 xx」需要 `revokedAt` 新列 → `version 13` + Migration + 备份 DTO 升版，本批不做。

**change 拆分**：现有 13 个活跃 change 无对账主题，归档的 `credit-billing-cycle`
不该再塞新批次 → **新建 `refine-balance-adjustment-records`**（四件套 +
reconciliation 主 spec MODIFIED）。新建 `check_balance_adjustment.py`
挂 build / release 双 workflow；`check_transaction_annotations.py` 写方法清单加
`deleteRevokedAdjustment`。活文档 §7.112 记「spec 写了 SHALL 但 UI 漏渲染」这类债。


### 第 131 批实测回填（2026-12-03）

- 实现提交 `9fd3fc97`（parent `deae0e27`，**42 个文件、5 新增**：
  新建 change `refine-balance-adjustment-records` 四件套 + 新静态脚本 +
  双 workflow 挂载；其余原地修订）。
- **首推 CI 两个 workflow 直接 failure**（`47121110712` / `47121113579`，
  run 名显示为 `.github/workflows/build.yml` / `release.yml` 而非「编译与校验」，
  **根本没起编译 job**）：把 `check_balance_adjustment.py` 插进 `run: |` 块时
  用了 4 空格，而相邻命令是 10 空格 → YAML `scanning a simple key` 失败。
  与业务代码无关、与 Kotlin 编译无关。
- 修复提交 `1f3ca5f9`（2 文件、2 blob）：缩进改 10 空格，本地
  `yaml.safe_load` 两文件均 OK（jobs `build` / `release`）。
  修复后 push CI `47121484094` **success**（含全量静态检查 / 单测 / Debug 编译）。
- release `47122707329` **success**（head `1f3ca5f9`，R8 混淆 / 单测 /
  静态检查 / 签名核对 / tag / Release / 坚果云上传 全部 success）。
- tag `v0.2.110`，附件
  `offline-ledger-v0.2.110-release-1f3ca5f9.apk` **3,722,896 B**。
- Release 页：https://github.com/wzzhuz/offline-ledger/releases/tag/v0.2.110
- **零改表**：表结构 / `AppDatabase.version = 12` / `Migrations.ALL` /
  备份 DTO / `reconcile()` 三步事务 / 差额 0 不生成记录 /
  尾差阈值与「先核对」流程 / 校准不进 `records` 表与全部收支报表 /
  统计与余额真相源 全部保持 v0.2.109 行为。
  **v0.2.109 可直接覆盖安装，不需要卸载重装。**
- **已知未修**：`revokeAdjustment()` 不回退锚点，撤销后「上次核对」仍停旧时间、
  `lastReconciledBalanceCents` 与当前余额不一致；本批只在 design 登记。
- **真机验收仍留 `[ ]`**：`refine-balance-adjustment-records` §2 七项；
  `v0.2.109` 的 §25 六项、第 128 批 §23 五项仍按约定不动。


## 第 132 批（v0.2.111）：撤销余额调整时精确回退核对锚点（方案 D）

**触发**：使用者做完余额调整测试、撤销并「彻底删除」后，账户信息里仍显示
「上次核对 2026-12-03」，质疑「调整记录不是完全删除了吗」。

**答疑**：那个时间不在 `balance_adjustments`，而在 **`accounts` 表**的
`lastReconciledAt` / `lastReconciledBalanceCents`。`reconcile()` 第 3 步
`updateReconciliationAnchor()` 在 `if (delta != 0)` **外面、无条件执行**；
spec 还明写差额 0「账实相符」也推进锚点却不生成调整记录 ——
所以锚点从来不等价于调整记录，删 A 不会动 B。第 131 批 design 登记的
「已知但本批不修：锚点不回退」正是这一条，本批正式解决。

**使用者拍板 Q1 = D（精确回退，不是「删光即清空」）**，并明确
「**不需要考虑升级，还是测试数据**」；Q2 / Q3 / Q4 / Q5 按推荐。

| 项 | 落地 |
|---|---|
| 数据 | `balance_adjustments` 加 `anchorBeforeAt` / `anchorBeforeBalanceCents` / `hasAnchorSnapshot` 三列；`reconcile()` 推进锚点前把 accounts 旧值写进新行 |
| 行为 | 撤销 = 标记撤销 + 按快照精确回退锚点 + 重算余额（同一事务）；彻底删除已撤销行 **MUST NOT 再改锚点**（避免二次回退） |
| 纯 JVM | `engine/AnchorRollback.kt` + 5 单测；`hasAnchorSnapshot` 区分「校准前没锚点(null)」与「老数据没快照」，后者撤销 MUST NOT 动锚点 |
| 改表 | `version 12 → 13`、备份 `CURRENT 11 → 12`、`MIN_SUPPORTED` 仍 1、`LedgerMappers` 双向映射 |
| 升级 | **不注册 Migration**、`Migrations.ALL` 保持空、`MigrationContractTest.ALL.isEmpty()` 零改动 → **MUST 卸载重装** |
| 文案 | 撤销弹窗补「余额与上次核对时间都会回到本次校准前」；删除弹窗补「核对时间已在撤销时回退」，不加 toast |
| 术语 | `ReviewViewModel`「上次对账 / 未对过账」→「上次核对 / 未核对过」；资产页「本期对账」、历史账单「逐期对账」不动 |

**不改**：锚点 MUST NOT 参与余额计算（真相源仍是
`initialBalance + 流水聚合 + 未撤销校准`）/ 差额 0 仍只推进锚点不生成记录 /
`reconcile()` 三步事务结构 / 统计与余额真相源 / `records` 表 /
备份信封四项头部字段 / 4 Tab / 三条铁律 / 零新增依赖与权限。

**已知边界**：差额 0 的「账实相符，记录已核对」不生成调整行，其锚点没有快照、
也没有 UI 出口，撤销/删除路径碰不到；测试期只能卸载重装或由下一次校准覆盖。
刻意不建锚点历史表 —— 会制造一批没有删除入口的僵尸行（正是第 131 批刚修掉的病）。

**装包口径（必须说清）**：改表且无 Migration → **v0.2.111 MUST 卸载重装**。
卸载前若导出了含测试锚点的加密备份，重装后**不要导入** ——
`accounts.lastReconciledAt` 会随备份整表回来，「上次核对」会再出现。
（与预制分类「导入旧备份会整表覆盖」同一类。）

**静态脚本**：`check_account_detail_ia.py` / `check_billing_timeline.py` /
`check_record_tags.py` 的版本断言同步放行 13 / 12；
`check_balance_adjustment.py` 翻转第 131 批「零改表」断言并补齐
改表 / 快照 / 备份 / 映射 / 纯 JVM / 文案 / 术语要素断言；
全局版本号 `0.2.110 → 0.2.111`。不新建 change，追加进
`refine-balance-adjustment-records`。活文档 §7.113 记「两表各存一份状态」这类债。


### 第 132 批实测回填（2026-12-03）

- 实现提交 `1b8d2a13`（parent `0576a7f35`，**46 个文件、2 新增**：
  `engine/AnchorRollback.kt` 与 `AnchorRollbackTest.kt`）。
- push CI `47133258649` **全绿**（单次提交，Kotlin 编译 / Room 注解处理 /
  全量静态检查 / JVM 单测 / Debug 编译均通过，无修复提交）。
- release `47134662742` **success**（head `1b8d2a13`，R8 混淆 / 单测 /
  静态检查 / 签名核对 / tag / Release / 坚果云上传 全部 success）。
- tag `v0.2.111`，附件
  `offline-ledger-v0.2.111-release-1b8d2a13.apk` **3,722,896 B**。
- Release 页：https://github.com/wzzhuz/offline-ledger/releases/tag/v0.2.111
- **本批改表**：`AppDatabase.version 12 → 13`、备份 `CURRENT 11 → 12`、
  `MIN_SUPPORTED` 仍 1；**不注册 Migration**（使用者明确「不需要考虑升级，
  还是测试数据」），`Migrations.ALL` 保持空。
  → **v0.2.111 MUST 卸载重装**，覆盖安装会因 TableInfo 不一致开库失败。
  卸载前导出的测试备份**不要导回**（`accounts.lastReconciledAt` 会随备份回来）。
- 实现期如实登记：全量静态检查首跑 **10 个 FAIL**，9 个是各脚本硬编码的
  `version` / `CURRENT` 允许集合（改表 v13 / 备份 v12 后集体撞红：
  `check_billing_cutoff` / `check_billing_cycle` / `check_extra_amount` /
  `check_filter_chips` / `check_firefly_mapping` / `check_installment` /
  `check_record_layout` / `check_stats_merge` / `check_virtual_books`），
  1 个是 `check_balance_adjustment.py` 第 131 批脚本锁死旧弹窗文案；
  逐一同步后**含未挂载脚本全量全绿**，业务代码零回滚。
  教训已写进活文档 §7.113：改表 + 备份升版前先全局搜版本断言，
  别等 CI 红一条改一条。
- **真机验收仍留 `[ ]`**：`refine-balance-adjustment-records` §4 七项；
  v0.2.110 七项 / v0.2.109 六项 / 第 128 批五项按约定全部不动。


## 第 133 批（v0.2.112）：关于页举例说明「余额调整怎么用」

**触发**：使用者问「余额校准之后要怎么用，在关于里面举例说明一下呢」。

**答疑**：它不是一笔消费，是给账户钉「上次对到哪」的起点。
输完实际余额 → 余额变实除数、差额 ≠ 0 留一条调整记录、锚点推进显示「上次核对」；
之后以新余额继续记账，下次核对默认只查锚点之后的流水；
填错就在记录列表撤销（余额与「上次核对」一起回退）再彻底删除，
**不要去明细里找它改**（它不在 `records` 表）。

**落地（纯文案）**：`AppFacts.MECHANISMS` 在「账单周期与历史账单」之后新增一条
「余额调整怎么用」，7 行短例：
`也叫余额校准 / 例：账面余额 1,000.00，实际 998.50 / 账户详情 ⋮ → 余额调整，填 998.50 /
· 余额变 998.50，留一条 -1.50 差额记录 / · 月报 / 分类统计 / 预算一分不动 /
· 「上次核对」记今天，下次只查之后流水 / 填错点撤销：余额与核对时间一起回退，再彻底删除。`
每行 ≤ 28 字，用 Kotlin `\n` 转义换行（`ExpandableCard` 是单个 `Text`，
源码真实换行会触发 `check_kotlin_strings.py` 锁过的编译坑）。

- **位置**：机制速查，不是 FAQ（FAQ 只收排障）；插在「账单周期与历史账单」之后，
  那条正文刚写过「⋮ 里的『余额调整』是余额校准…两者不是一回事」，新条目紧接回答「怎么用」。
- **别名**：标题统一「余额调整」，正文首句「也叫余额校准」接住使用者的旧叫法。
- **例子**：用尾差 1,000.00 → 998.50，正好对应弹窗「小额尾差：可一键忽略并校准」；
  换大额会触发「先核对 + 备注必填」，要多写两行又变大段。
- **不搬设计口径**：阈值 / 差额 0 不留记录 / 锚点快照 / 备份兼容都不进关于页，
  第 108 批「常用机制的单一真相」明令禁止。

**配套**：`AppFactsTest` 加 `balanceAdjustmentExampleIsShortAndConcrete`
（6~8 行 / 每行 ≤ 28 字 / 关键数字与术语），`check_about_and_launcher.py`
加条目 / 数字 / 别名 / 短行 / 「MUST NOT 搬设计口径」断言。

**不改**：任何业务代码 / 表结构 `version 13` / 备份 `CURRENT 12` / `Migrations.ALL` /
`reconcile()` 事务 / 锚点回退 / 统计与余额真相源 / 关于页三段结构 /
`ExpandableCard` / FAQ 条目 / 其它 MECHANISMS 常量 / 4 Tab / 三条铁律 /
零新增依赖与权限。

**装包**：零改表 → **v0.2.111 可直接覆盖 v0.2.112**；
更早版本覆盖仍会因 `version 13` 开库失败（第 132 批改表），
按「还是测试数据」口径卸载重装最干净。

不新建 change，追加进 `refine-balance-adjustment-records`；
主 spec 无 Requirement 变更，只在 delta 记一段。活文档 §7.114 记
「单一真相页新增条目时，例子要与 UI 逐词对齐、文案换行必须是转义」。


### 第 133 批实测回填（2026-12-03）

- 实现提交 `c02d555e`（parent `659fdfdd1`，**32 个文件、0 新增**：
  纯文案 + 版本号断言串全局同步，无新文件、无业务代码）。
- push CI `47144767330` **全绿**（单次提交，Kotlin 编译 / Room 注解处理 /
  全量静态检查 / JVM 单测（含新增 `AppFactsTest` 断言）/ Debug 编译均通过，**无修复提交**）。
- release `47146147273` **success**（head `c02d555e`，R8 混淆 / 单测 /
  静态检查 / 签名核对 / tag / Release / 坚果云上传 全部 success）。
- tag `v0.2.112`，附件
  `offline-ledger-v0.2.112-release-c02d555e.apk` **3,722,896 B**。
- Release 页：https://github.com/wzzhuz/offline-ledger/releases/tag/v0.2.112
- **零改表**：`AppDatabase.version = 13` / `BackupSchema.CURRENT = 12` /
  `Migrations.ALL` / `reconcile()` 事务 / 锚点回退 / 统计与余额真相源
  全部保持 v0.2.111 行为。**v0.2.111 可直接覆盖安装 v0.2.112**；
  更早版本覆盖仍会因 `version 13` 开库失败（第 132 批改表），
  按「还是测试数据」口径卸载重装最干净。
- 实现期无回滚：本地先模拟验证举例 **7 行 / 最长 27 字 / `split("\n")` 与
  Kotlin 转义一致**，含未挂载脚本全量静态检查全绿后再推；
  未重蹈第 131 批 workflow 缩进、第 130 批 `@Test` 落在 class 外、
  第 132 批版本断言集体撞红三类坑。
- **真机验收仍留 `[ ]`**：`refine-balance-adjustment-records` §6 四项；
  v0.2.111 七项 / v0.2.110 七项 / v0.2.109 六项 / 第 128 批五项按约定全部不动。


## 第 134 批（v0.2.113）：备份内容补齐 + 图标可选伴随包

**触发**：使用者实测「账户关联预制图标，备份恢复后关系丢失」，问「还有哪些会丢，是否补齐」。

**盘点结论**（`exportSnapshot` / `importBackup` / `BackupPayload` 全量差集）：

| 类别 | 会丢什么 | 本批 |
|---|---|---|
| 字段级 | `accounts.iconRef`、trash `description`、trash 原 `deletedAt` | 补齐 |
| 偏好 | 文本分类规则 / 规则补丁 / 自动落库 / 尾差阈值 / 默认币种 / 默认账户 / 金额遮蔽 / 反色 / 选择器布局 | 白名单补齐 |
| 偏好（刻意排除） | PIN hash+salt、应用锁、防截屏、诊断日志、快照 Keystore 口令 | 不补 |
| 偏好 | 虚拟账本 `books` + `excludeByDefault` | P1 补齐，翻转第 91 批 |
| 文件 | `filesDir/account-icons/*.png` | P2-B 可选明文伴随包 |

**使用者拍板的产品判断**：「图标是可选增强、体积不是 Tabler 那种量级，
重点应该是数据」。据此 P2 选 **B 独立不加密压缩包 + 改选目录**，
否决把 PNG base64 塞进加密 payload 的 A 方案。

| 项 | 落地 |
|---|---|
| 入口 | 手动导出 / 恢复改 `OpenDocumentTree`（单文件 Uri 拿不到兄弟文件枚举权限） |
| 数据文件 | `offline-ledger-backup.olbk` 仍口令加密、单文件自包含 |
| 图标包 | 同 stem `.icons.zip`，**明文不加密**，`manifest.txt` + `account-icons/<uuid>.png`；无自定义图标则不生成 |
| 命名 | 从 SAF 返回的**实际** `COLUMN_DISPLAY_NAME` 派生，防 `(1)` 重名对不上 |
| 恢复顺序 | 扫描解码到内存 → DB 单事务替换 → 提交后写 PNG → `retainCustomIcons` 降级悬空 `custom:` → 写回虚拟账本 → 自检 |
| 失败语义 | 图标写失败只汇总提示、**不回滚账本**；DB 失败不留孤儿 PNG；损坏包忽略不阻断 |
| 安全 | 文件名白名单 / 禁路径穿越 / 条目与单文件上限 / PNG 头 / manifest 一致性；`java.util.zip` 纯 JVM 可测 |

**版本**：备份 `CURRENT 12 → 13`、`MIN_SUPPORTED` 仍 1；
与 Room `AppDatabase.version = 13` 互相独立、同号巧合。
**零改表** → v0.2.112 可直接覆盖 v0.2.113。

**文案**：导出结果、密码弹窗、图标管理页、`AppFacts` 关于页均如实写明
「同目录图标包明文不加密、可选」；虚拟账本「不进备份」四处旧结论逐处翻转。

新建 change `complete-backup-payload`（四件套 + `backup-restore` 主 spec
5 条 ADDED Requirement + 第 134 批修订段落），新增
`IconPackCodec.kt` / `BackupFolderIo.kt` / `BackupExtras.kt` 与
`IconPackCodecTest`（6 单测），新增 `check_complete_backup_payload.py` 挂双 workflow，
活文档 §7.115 记「DTO 与 Entity 是两套字段表、手工构造是漏带高发区」。


### 第 134 批实测回填（2026-12-04）

- 实现提交 `6d3f8939`（parent `d1e27c719`，**55 个文件、9 新增**：
  `IconPackCodec.kt` / `BackupFolderIo.kt` / `BackupExtras.kt` /
  `IconPackCodecTest.kt` / `check_complete_backup_payload.py` + 四件套 +
  `backup-restore` delta）。
- push CI `47235834295` **全绿**（**单次提交、无修复**：Kotlin 编译 /
  Room 注解处理 / 全量静态检查 / JVM 单测（含新增 `IconPackCodecTest` 6 项）/
  Debug 编译全部通过）。
- release `47236523999` **success**（head `6d3f8939`，R8 混淆 / 单测 /
  静态检查 / 签名核对 / tag / Release / 坚果云上传 全部 success）。
- tag `v0.2.113`，附件
  `offline-ledger-v0.2.113-release-6d3f8939.apk` **3,739,280 B**。
- Release 页：https://github.com/wzzhuz/offline-ledger/releases/tag/v0.2.113
- **零改表**：`AppDatabase.version = 13` / `Migrations.ALL` / 信封四头 /
  CSV 列 / 统计与余额真相源全部保持 v0.2.112 行为。
  **v0.2.112 可直接覆盖 v0.2.113**；更早版本覆盖仍因第 132 批 `version 13`
  开库失败，按「还是测试数据」口径卸载重装最干净。
- **实现期如实登记**（两处，均在本地自查阶段修掉、未进 CI）：
  1. 全量静态检查首跑 **8 个 FAIL**，全部是备份 `CURRENT 12 → 13` 与
     图标旧文案断言（IA / balance_adjustment / billing_cutoff / billing_cycle /
     billing_timeline / installment / account_icon_import / assets_header_ia），
     逐一同步后含未挂载脚本全量全绿；
  2. 一处字符串替换把 `exportSnapshot()` 的 trash 段写出**三行重复残留**
     （多了一个 `)` 与 `}`），本地括号自查报 `braces 279/280` 后定位删除，
     再跑全 Kotlin 文件括号自查 `BAD=0`。这印证了活文档 §7.115 的
     「手工构造 DTO 是漏带高发区」，也说明**改完必须做结构自查再推**。
- **真机验收仍留 `[ ]`**：`complete-backup-payload` §5 九项；
  v0.2.112 四项 / v0.2.111 七项 / v0.2.110 七项 / v0.2.109 六项 /
  第 128 批五项按约定全部不动。


## 第 135 批（v0.2.114）：目录里多份备份不再静默挑

**触发**：使用者看到 v0.2.113 新包后问「备份目录下有多个备份文件，
恢复时候也没让选择恢复哪个，会怎么选择」。

**第 134 批实况**：`BackupFolderIo.findBackup()` 有
`offline-ledger-backup.olbk` 就永远选它，否则按**文件名字典序倒序**取第一个；
页面不显示选了哪份、结果不写文件名。目录里多份通常来自手动复制/重命名、
或升级前旧版单文件导出攒下的 `.olbk`。把自动快照目录当备份目录选时反而
报「没找到」——因为快照是 `.ledgerbak`，过滤不认。

**使用者拍板**：Q1 = A（多个才列清单）、Q2 按修改时间倒序、
Q3 明确提示去自动快照页、Q4 照旧出包。

| 份数 | 行为 |
|---|---|
| 0 | 提示「没有 .olbk；自动快照是 .ledgerbak」+「去自动快照」按钮 |
| 1 | 直接进密码弹窗，显示「将恢复：xxx.olbk」 |
| ≥2 | `BackupChoiceDialog`：文件名 / 大小 / 修改时间 / 是否带图标包，按 `COLUMN_LAST_MODIFIED` 倒序（取不到退回文件名倒序），点选才恢复 |

新增 `BackupCandidate` / `listBackups()` / `backupUriByName()` /
`describeCandidate()`；删除 `findBackup`。
`SettingsViewModel` 加 `scanBackups / pickBackup / clearBackupScan /
cancelBackupChoice / currentSelectedBackupName`；`selectedBackupName` 放 state
而非 `remember`，避免密码弹窗 `onConfirm` 捕获过期 composition。
恢复结果补「恢复自 xxx」，快照恢复同款传名。

**零改表**：`AppDatabase.version 13` / 备份 `CURRENT 13` / 信封四头 /
加密编解码 / 图标包格式 / 导出同名覆盖语义 / 统计口径全部不动；
v0.2.113 可直接覆盖 v0.2.114。新断言加进已挂双 workflow 的
`check_complete_backup_payload.py`，**不插 workflow 行**（避开第 131 批缩进事故）。

四件套追加第 135 批段落、`backup-restore` 主 spec 修订段落、活文档
§7.116 记「全量替换类操作 MUST NOT 静默默认；单份也要显示文件名」。


### 第 135 批实测回填（2026-12-04）

- 实现提交 `339f6fba`（parent `d52a8d951`，**38 个文件**：
  `BackupFolderIo` / `SettingsViewModel` / `SettingsPages` /
  `BackupPasswordDialog` / `SnapshotSettingsScreen` + 文档 + 24 个脚本版本号串）。
  **不新建 change**，追加进仍活跃的 `complete-backup-payload`。
- push CI `47242776270` **全绿**（**单次提交、无修复**：Kotlin 编译 /
  Compose / Room 注解处理 / 全量静态检查 / JVM 单测 / Debug 编译全部通过）。
- release `47243636346` **全绿**（head `339f6fba`，R8 混淆 / 单测 /
  静态检查 / 签名核对 / tag / Release / 坚果云上传，`upload_nutstore=True`）。
- tag `v0.2.114`，附件
  `offline-ledger-v0.2.114-release-339f6fba.apk` **3,739,280 B**。
- Release 页：https://github.com/wzzhuz/offline-ledger/releases/tag/v0.2.114
- **零改表**：`AppDatabase.version = 13` / 备份 `CURRENT 13` / 信封四头 /
  导出同名覆盖语义 / 统计与余额真相源全部保持 v0.2.113 行为。
  **v0.2.113 可直接覆盖 v0.2.114**。

**两处实现期修正（都在本地自查阶段修掉，未浪费 CI）**：

1. 新静态断言里 `"append(" 恢复自 ")..."` 的引号拼接写成裸双引号 →
   全量静态检查直接 `SyntaxError: invalid syntax`。改成单引号包裹后
   `python3 -m py_compile` 通过、含未挂载脚本全量全绿。
2. 上一步的 `py_compile` 生成
   `scripts/__pycache__/check_complete_backup_payload.cpython-312.pyc`，
   被全量快照推送带到远端（实现 commit 里多出一个 `added` 二进制文件）。
   **本回填 commit 已删除**，仓库只留源码与文档。教训：本地自查用
   `python3 -c "compile(open(p).read(), p, 'exec')"` 这类不落盘方式，
   别用会写 `__pycache__` 的 `py_compile`。

**没重蹈的旧坑**：没插 workflow 行（新断言复用已挂双流程的脚本）、
没改导出语义、没动 `CURRENT`、没新增 Gradle 依赖、没注册 Migration。

**真机验收仍留 `[ ]`**：第 135 批 §7 七项；第 134 批九项 /
v0.2.112 四项 / v0.2.111 七项 / v0.2.110 七项 / v0.2.109 六项 /
第 128 批五项按约定全部不动。


## 第 136 批（v0.2.115）：自动快照改成每天 0 点 + 打开补写

**触发**：使用者问「自动备份开关打开，是什么时候会自动备份？每次应用打开吗？
实测应用打开没有自动备份」。查下来不是坏了：

| 现状 | 实际 |
|---|---|
| 打开开关 | 只注册 `setInexactRepeating(ELAPSED_REALTIME_WAKEUP, 开机时长+1天, 1天)` |
| 打开 App / 记一笔 | 完全不触发 |
| 首次触发 | 开关后约 24h，随开机时刻漂移 |
| **重启 / 强停** | 闹钟不持久但 `auto_enabled` 仍在 → **开关显示「开」却再也不触发** |
| 失败 | receiver 静默 return / 只 `Log.w`，页面看不到 |

**使用者拍板**：Q1 = P0 全做（重启重注册 / 打开补写 / 失败可见 / enable 不重置）；
Q2 Q3 按推荐；**Q4 改成每天 0 点固定触发 + 每次打开检查到漏了就补**，
理由「时间比较固定，也方便从恢复时间之后开始补录」。

**对 Q4 的一处收紧（已留痕）**：字面「超 24h 就补」与固定 0 点会一天两份
（补写后紧接 0 点又写），7 份保留只覆盖 3.5 天。改为
**「本自然日尚无成功快照」**：0 点没触发时当天首次打开就补、补完当天不再重复，
**每天最多一份**、7 份 = 7 个完整自然日，边界固定在 0 点。

落地：

- `SnapshotScheduler` 全量重写：`RTC_WAKEUP` + `setWindow(nextMidnight, 30min)`，
  `todayStart / nextMidnight / scheduleNext / prerequisite / ensure / runSnapshot`；
  receiver 触发先重排再检查，`AtomicBoolean` 防定时与打开补写并发
- `SnapshotPrefs` 加 `lastSuccessAt / lastFailureAt / lastFailureText / nextScheduledAt`
  与 `markSuccess / markFailure / clearSchedule`；**只存本机偏好，不进备份 payload**
- `MainActivity.onResume` 与快照页 `refresh` 各调 `ensure`（零新增 `BOOT_COMPLETED` 权限）
- 快照页三行短句「上次成功 / 下次预计 / 上次失败」+ 开关标签「每日 0 点自动快照」
  + 一句「打开应用时若当天还没成功快照，会补一份；每天最多一份。」

**不改 / 限制**：快照加密 / SHA-256 / 保留 7 份 / `.tmp→回读→rename` /
目录授权 / 恢复流程 / `CURRENT 13` / `AppDatabase.version 13` 全部不动；
`goAsync()` 约 10s 窗口对超大账本仍可能被掐，但打开补写走普通协程且会记失败原因，
形成兜底（design §5 登记，本批不修）。

新建 change `fix-auto-snapshot-schedule` 与静态脚本
`check_auto_snapshot_schedule.py`，挂进 build / release 双 workflow
（严格 10 空格插入、本地 `yaml.safe_load` 两文件验证，避开第 131 批缩进事故）。
主 spec 新增「自动快照触发时机」Requirement + 3 个 Scenario，活文档 §7.118。


### 第 136 批实测回填（2026-12-04）

- 实现提交 `b9887573`（parent `07e19df10`，**39 个文件 / 5 个新增**：
  `SnapshotScheduler` 全量重写、`SnapshotPrefs`、`SnapshotSettingsScreen`、
  `MainActivity`、双 workflow + 新建 change 四件套 + 新静态脚本）。
- push CI `47251062419` **全绿**（**单次提交、无修复**：Kotlin 编译 /
  Compose / Room 注解处理 / 全量静态检查 / JVM 单测 / Debug 编译全过）。
- release `47251764366` **全绿**（head `b9887573`；静态检查 / 单测 /
  R8 混淆 / 签名核对 / tag / Release / **坚果云上传 step 21 success**）。
- tag `v0.2.115`，附件
  `offline-ledger-v0.2.115-release-b9887573.apk` **3,739,280 B**。
- Release 页：https://github.com/wzzhuz/offline-ledger/releases/tag/v0.2.115
- **零改表**：`AppDatabase.version 13` / 备份 `CURRENT 13` / 信封四头 /
  快照加密与保留 7 份 / 统计与余额真相源全部保持 v0.2.114 行为。
  **v0.2.114 可直接覆盖 v0.2.115**。

**实现期四处修正（全部在本地自查阶段修掉，未浪费 CI）**：

| # | 问题 | 处理 |
|---|---|---|
| 1 | 快照页开关行锚点缩进写成 17 空格（实际 16），实现脚本预检失败 | 改 16 空格后重跑，PRECHECK OK (8 anchors) |
| 2 | 新静态脚本用了未定义的 `CHG` 常量 → `NameError` | 补常量定义，全量静态检查全绿 |
| 3 | `SnapshotScheduler` 类注释里字面写了旧实现禁用串，会被自己的静态断言误报 | 注释改成中文描述「开机时长基准的不精确重复闹钟」；**先剥注释再检查**的教训沿用 `check_workflow_syntax.py` 口径 |
| 4 | **真 bug**：`writeNow()` 手动生成走独立路径，成功后只 `refresh()` 不记 `markSuccess`；而本批 `refresh()` 会 `ensure()` → `lastSuccessAt = 0 < todayStart` → **立刻又补一份** | `writeNow` 成功 `markSuccess`、失败 `markFailure`，静态脚本加断言锁住。教训已写进 design §7：新增「按状态补写」逻辑时，MUST 把所有成功写入口收敛到同一个状态标记，与第 128 批「来源字段只丢在普通编辑路径」同类 |

**结构自查照旧全过**：全 Kotlin 文件括号平衡 `BAD = 0`、
脚本语法用不落盘 `compile()` 自查（**无新 `.pyc`**，避开第 135 批误推事故）、
双 workflow `yaml.safe_load` OK、旧调度字面串
（`setInexactRepeating` / `ELAPSED_REALTIME_WAKEUP` / `SystemClock.elapsedRealtime()`）
残留扫描全 clean、含未挂载脚本全量静态检查全绿。

**真机验收仍留 `[ ]`**：第 136 批 §2 七项；第 135 批七项 / 第 134 批九项 /
v0.2.112 四项 / v0.2.111 七项 / v0.2.110 七项 / v0.2.109 六项 /
第 128 批五项按约定全部不动。


## 第 137 批（v0.2.116）：设置 / 标签 / 分类 IA 收口

**触发**：使用者一次提四点，全部是呈现层 IA，零改表。

| # | 问题 | 根因 |
|---|---|---|
| 1 | 数据与备份页大按钮堆着、相近功能没放一起、文本超长、两边留白宽 | 6 `Button` + 2 卡混排；长文案 `maxLines=1` 在两列必截；全宽 Button 短文案居中；底部 6 句连写 + 展开 300 字 |
| 2 | 筛选标签是下拉框，想换成类似分类/账户的紧凑选择器 | 账户走 `AccountSelectDialog`、分类走 `CategorySelectDialog`，**只有标签**走通用 `PickerData` 居中单选弹层 |
| 3 | 标签管理要照分类管理拆新建页 / 右上 + / 拖动排序 / 收菜单 / 删除 / 显示关联数 | `TagManagerScreen` 仍是第 75 批 134 行老形态；底层 `usageCount` / `setSortOrder` / reorderable / CASCADE 外键其实都已备好 |
| 4 | 分类 ⋮ 菜单跑到最左边 | `IconButton` 与 `DropdownMenu` 是 `Row` 直接兄弟、没包 `Box`；项目其余四处早已正确 |

**使用者拍板**：Q1 行式三段不加组标题 / Q2 说明压短行信息不删 /
Q3 底部 sheet + chip 网格 / Q4 独立排序页沿用第 55 批惯例 /
Q5 允许删有关联标签并提示 N 笔 / Q6 TopBar 右上 `+` / Q7 Box 右对齐 /
Q8 新建 change + `v0.2.116` 全流程。

落地：

- `BackupSettingsScreen` 11 张 `SettingGroupCard`，三段顺序；底部说明 5 行 +
  展开 9 行短列表，加密 / 图标包明文 / CSV 明文 / 重建边界 / 11 列字段 /
  唯一键幂等 / 疑似匹配一条没删；四个静态锚点串与全部弹窗零回归。
- `FilterSheet` 新增 `picker == "tag"` 专用分支与 `TagFilterSheet`
  （`BottomPickerSheet` + `CompactField` 搜索 + `chunked(3)` `FilterChip` 网格 +
  末行 `Spacer(weight)` 补齐，T12 不用 FlowRow）。单选、首项「全部标签」、
  `tagText` 唯一状态源、精确按名筛选零回归。
- `TagManagerScreen` 全量重写：`TagEditorState(add/rename)` 独立 `TagEditorView`、
  TopBar 右上 `+`、⋮ 收改名 / 归档 / 删除、`produceState` 逐条
  `dao.usageCount` 显示「N 笔流水」、删除二次确认写明关联数与回收站快照、
  `LaunchedEffect(Unit) { revision += 1 }` 返回刷新。
- `TagDao` 加一条 `DELETE FROM tags WHERE id = :id`（**零改表**）；
  `TagSortScreen` 新建，用 `LazyVerticalGrid(Fixed(1))` 复用已验证的
  `rememberReorderableLazyGridState` / `ReorderableItem` / `draggableHandle`，
  **不引入新 API**；拖动手柄用文字「≡」避免拖入 `material-icons-extended`。
  `LedgerApp` 加 `composable("tag-sort")` 与 `onOpenSort`。
- `CategoryRootRow` ⋮ 补 `Box`，不加 offset 硬编码。

**一层 delta 打架的预防（重要）**：`refine-tag-filter-chips` 仍活跃，其 delta
第 1 条 Requirement 写着「标签 SHALL 通过整行点击打开带搜索的全量单选弹层」。
本批**直接修订该活跃 delta 的措辞与两个 Scenario 并留痕**，新能力另用
「筛选标签专用底部选择器」这个**新标题** ADDED Requirement，不复用 MODIFIED
标题；`check_filter_chips.py` 的 `'"tag" -> PickerData'` 断言同步换成
`'TagFilterSheet('`。否则归档时两层 delta 会把主 spec 写回旧口径。

新建 change `polish-settings-tag-ia` 与静态脚本 `check_settings_tag_ia.py`
挂进 build / release 双 workflow（严格 10 空格 + 本地 `yaml.safe_load`）。
活文档 §7.119 记「DropdownMenu 没包 Box 会锚到整行起点」与
「活跃 delta 与新批次撞同一 Requirement 时怎么留痕」。


### 第 137 批实测回填（2026-12-04）

- 实现提交 `56ab7a2d`（parent `0e1c40145`）：**44 个文件 / 6 新增**，
  同时用 `ALLOW_DELETE_PATHS` **显式删除第 135 批误推的 6 个
  `scripts/__pycache__/*.pyc`**（远端 blob 净变化 0，垃圾清干净）。
- push CI `47265304321` **全绿**（**单次提交、无修复**：Kotlin 编译 /
  Compose / Room 注解处理 / 全量静态检查 / JVM 单测 / Debug 编译全过）。
  新增 `TagSortScreen.kt` 复用 reorderable Grid API、新 `TagFilterSheet`
  跨包引 `BottomPickerSheet`、`TagManagerScreen` 全量重写，编译一次通过。
- release `47266126558` **全绿**（head `56ab7a2d`；静态检查 / 单测 /
  R8 混淆 / 签名核对 / tag / Release / **坚果云上传 step 21 success**）。
- tag `v0.2.116`，附件
  `offline-ledger-v0.2.116-release-56ab7a2d.apk` **3,755,664 B**。
- Release 页：https://github.com/wzzhuz/offline-ledger/releases/tag/v0.2.116
- **零改表**：`AppDatabase.version 13` / 备份 `CURRENT 13` / 信封四头 /
  统计与余额真相源 / 既有 route 全部保持 v0.2.115 行为。
  **v0.2.115 可直接覆盖 v0.2.116**。

**实现期四处修正（全在本地自查阶段修掉，未浪费 CI）**：

| # | 问题 | 处理 |
|---|---|---|
| 1 | 新静态脚本用了未定义的 `CHG` 常量 → `NameError`（与第 136 批同类） | 补常量定义，全量静态检查全绿 |
| 2 | 「数据页仍有大 Button」误报：`bkp` 切片越界，把相邻设置页的 `Button(onClick = { vm.applyCurrencyToAll` 算进来了 | 切片收窄到数据页主体（`if (state.message.isNotBlank())` 之前），并用 `(?<!\w)Button\(` 负向后视排除合法的 `TextButton` |
| 3 | 「全限定 Box」误报：检查命中了 `import androidx.compose.foundation.layout.Box` 这一行 | 先剥掉所有 import 行再检查，并补断言 `Box {` 至少出现 2 次（TopBar ⋮ + 行内 ⋮） |
| 4 | **真隐患**：`TagSortScreen` 的 `LazyGrid items(key = { it.id })` 返回 `Long`，而 `ReorderableItem(key = t.id.toString())` 是 `String`，两处 key 不一致会让拖动时重组态错乱 | 统一成 `it.id.toString()` / `t.id.toString()`，与分类排序页「两处共用同一个 key 变量」同口径 |

**结构自查照旧全过**：全 Kotlin 文件括号平衡 `BAD = 0`、
脚本语法用不落盘 `compile()` 自查（**无新 `.pyc`**）、
双 workflow `yaml.safe_load` OK、含未挂载脚本全量静态检查全绿。

**真机验收仍留 `[ ]`**：第 137 批 §2 九项；第 136 批七项 /
第 135 批七项 / 第 134 批九项 / v0.2.112 四项 / v0.2.111 七项 /
v0.2.110 七项 / v0.2.109 六项 / 第 128 批五项按约定全部不动。


## 第 138 批（v0.2.117）：目录选择摩擦收口

**使用者反馈**：「导出加密备份和从文件夹恢复，如果要放弃操作，用系统的返回
手势是一层层目录往上退，推到顶层才返回 app 界面，是之前一直这样没发现还是
引入的问题，感觉使用不方便。」

**定性（分两层，别混）**：

- **系统层改不了**：`ACTION_OPEN_DOCUMENT_TREE` 打开的是 Android 自己的
  DocumentsUI，不是 App 页面；返回键逐层退父目录、到根再按一次才 finish，
  应用无法拦截、也无法在系统界面上盖自定义取消按钮。所有用系统选目录的 App
  都一样。
- **我们这边有责任**：第 134 批之前导出走 `CreateDocument`、恢复走
  `OpenDocument`，基本不用往深层目录钻。使用者拍板「图标包独立文件 + 恢复时
  扫描同目录」后改成 `OpenDocumentTree`，**这才把人放进那棵需要一层层进、
  再一层层退的树**；且代码写死 `launch(null)` 每次从根起步，静态脚本甚至
  断言「MUST 以 null 起始目录启动」。第 135 批多份清单、第 137 批换卡片
  都没动 launcher。**不是一直没发现，是改版引入、之后没回头看。**

**使用者拍板**：P0 三步全做 / 导出直接用上次目录即进口令框并显示目录名 /
快照页一起收口 / 主 spec 旧 Requirement 正文修正 + 静态断言翻转留痕 /
追加进 `complete-backup-payload` + `v0.2.117`。

落地：

- 新建 `BackupFolderPrefs`（独立 SharedPreferences
  `offline_ledger_backup_folder`）：`save()` 做
  `takePersistableUriPermission(READ or WRITE)` 并取目录显示名；
  `current()` 用 `persistedUriPermissions` 校验读写权限都在，否则返回 null
  （**绝不返回半可用 Uri**）；`initialUri()` 供 `EXTRA_INITIAL_URI`；
  `stale()` 供失效提示。**MUST NOT 进加密备份 payload**（Uri 权限是本机
  授权，换机后本就失效），与 `SnapshotPrefs.treeUri` 两个独立偏好刻意不复用。
- `SettingsPages`：两个 launcher 回调持久化 + 刷新 `lastFolder`；两张卡点击
  改 `launch(BackupFolderPrefs.initialUri(context))`；各插一行
  `BackupFolderShortcut`（上次目录名 + 直接用此目录 + 更换）。
  **直接用**完全不进系统界面：导出直接进口令框、恢复直接
  `vm.scanBackups` 走既有 0/1/≥2 分支；恢复的二次确认勾选零回归。
  首次使用整行不显示，行为与旧版一致。
- `BackupPasswordDialog` 加 `folderLabel`，两模式显示「目标文件夹：xxx」，
  跳过系统选择器时仍能确认写到哪 / 读到哪。
- `SnapshotPrefs.initialUri` + 快照页 tree launcher 同步收口，避免
  「备份页记住了、快照页还从根起步」的新不一致。
- **两层书面漂移正式修正**：主 spec 第 324 条 Requirement 正文至今仍写
  「导出 SHALL 通过 `CreateDocument`、导入通过 `OpenDocument`」——
  第 134 批实现翻转时只在末尾加修订说明、没改正文，归档会把旧契约写回主
  spec。本批改写正文 + 加 2 个 Scenario；`check_complete_backup_payload.py`
  的 `launch(null)` 断言翻转成「MUST NOT 再写死」，改查新契约并留痕。
  与第 137 批处理活跃 delta 冲突同一套做法：**当场修订活跃结论 + 留痕，
  新能力用新标题 ADDED**。

新建 `check_backup_folder_shortcut.py` 挂 build / release 双 workflow
（严格 10 空格 + 本地 `yaml.safe_load`）。活文档 §7.120 记
「系统界面行为不可改时怎么绕」「改版引入的摩擦要回头看」「实现翻转后
主 spec Requirement 正文必须同步改」三条。

**不改**：系统选择器内部返回行为、单文件契约、备份 payload /
`CURRENT 13`、表结构 `version 13`、加密编解码、统计口径、既有 route。
**零改表 → v0.2.116 可直接覆盖 v0.2.117。**


### 第 138 批实测回填（2026-12-04）

- 实现提交 `cb88cfc8`（parent `27ef5bd42`）：**41 个文件 / 2 新增**
  （`BackupFolderPrefs.kt`、`check_backup_folder_shortcut.py`）。
- push CI 全绿（**单次提交、无修复**）：新 `BackupFolderPrefs` 的
  `DocumentsContract` / `persistedUriPermissions`、`SettingsPages` 跨包引用与
  新 `BackupFolderShortcut` composable、`SnapshotPrefs.initialUri` 一次编译通过。
- release `47273437574` **全绿**（head `cb88cfc8`；静态检查 / 单测 /
  R8 混淆 / 签名核对 / tag / Release / **坚果云上传 step 21 success**）。
- tag `v0.2.117`，附件
  `offline-ledger-v0.2.117-release-cb88cfc8.apk` **3,755,664 B**。
- Release 页：https://github.com/wzzhuz/offline-ledger/releases/tag/v0.2.117
- **零改表**：`AppDatabase.version 13` / 备份 `CURRENT 13` / 信封四头 /
  payload / 加密编解码 / 统计与余额真相源 / 既有 route 全部保持 v0.2.116 行为。
  **v0.2.116 可直接覆盖 v0.2.117**。

**实现期一处静态脚本误报（本地自查阶段修掉，未浪费 CI）**：新脚本把
`SnapshotPrefs` 当成必须含 `FLAG_GRANT_READ_URI_PERMISSION`；实际
`takePersistableUriPermission` 在 `SnapshotSettingsScreen.setTree()` 里，
`SnapshotPrefs` 只负责用 `persistedUriPermissions` 校验。改成检查
`p.isReadPermission && p.isWritePermission` 后，含未挂载脚本全量静态检查全绿。

**结构自查照旧全过**：全 Kotlin 文件括号平衡 `BAD = 0`、
脚本语法用不落盘 `compile()` 自查（**无新 `.pyc`**）、
双 workflow `yaml.safe_load` OK。

**真机验收仍留 `[ ]`**：第 138 批 §4 八项；第 137 批九项 /
第 136 批七项 / 第 135 批七项 / 第 134 批九项 / v0.2.112 四项 /
v0.2.111 七项 / v0.2.110 七项 / v0.2.109 六项 / 第 128 批五项
按约定全部不动。


## 第 139 批（v0.2.118）：契约卫生（不为减包）

**使用者判断**：「包大小是正常的，不应该为了减小包而去做重构，
我们目标应该是避免架构腐化，这种重构才是有价值的。」完全采纳，
把目标函数从「让代码整齐」换成「**降低下一批改错的概率**」。

### 做了什么

1. **P3-a 版本号单一真相（收益最高、风险最低）**。此前 29 个静态脚本
   各自硬编码 `defaultVersionName = "0.2.x"` 等值断言 + PASS 打印串，
   每批全量替换 29 个文件，漏一个就 CI 红；第 131 批改表时 9 个脚本
   集体撞红就是这么来的。新建 `scripts/version_contract.py` 作为唯一硬编码点
   （`EXPECTED_VERSION` + `gradle_matches()`），26 个脚本改为 import，
   清零全部当前版本号字面量；新增 `check_version_single_source.py` 守护
   「gradle 与单一真相一致 + 其它脚本不得再写等值断言 + 双 workflow 挂载」。
   每批升版本只改 gradle + version_contract 两处。
   **历史基线不误伤**：`v0.2.95`、`>= 0.2.55`、动态正则
   `defaultVersionName = "0\.2\.(\d+)"` 表达的是「版本不得低于基线」，
   是正确契约，刻意保留。
2. **P3-c 断言只锁结构锚点（小步）**。3 处示范：
   `check_preset_category_sync` 的 `"补充预制分类"` → `onOpen("preset-sync")`；
   `check_preset_icon_sources` 的 `"未收录的"` → `AccountCustomIcons` /
   `AccountIconBox`；`check_billing_cycle` 的 `"按账单周期查看"` →
   `billingDay` / `BillingCycleSection`。新增
   `check_static_contract_hygiene.py` 防回归 + `docs/静态契约卫生规范.md`。
   **存量 39 个脚本按童子军规则渐进迁移，不批量重写**——批量重写本身
   就是新腐化源。
3. **P0 收敛**：清 41 处未使用 import（17 个文件，保守下限：连注释都没提到）。
   `.gitignore` 补 `__pycache__/` / `*.pyc`，并重申语法自查用不落盘 `compile()`。
4. **P3-b 状态表**：新 `docs/真机验收待确认清单.md`，17 个活跃 change
   逐组列出未勾项。**不代勾任何 `[x]`、不归档任何 change**，等使用者
   逐组确认后下一批再回填。

### 一处重要纠正（上一轮判断错了）

审计时把 `engine/Calculator.kt` 与 `ui/theme/LedgerDesignTokens.kt` 的
`LedgerSpacing` 判为「孤儿代码、R8 会剥掉」，**复核后是错的**：

- `build-and-ci` 主 spec 有 Requirement「计算器单测独立于 UI」，
  `CalculatorTest.kt` 确实在 CI 跑；只是生产 UI 没调用。
- `reporting-ui` 主 spec 两条 Requirement 明写「卡片间距 SHALL 为
  `LedgerSpacing.CardGap = 16.dp`」「视觉 token 单一真相源」；
  只是 UI 里直接写 16.dp 没引用令牌。

两者都是 **「spec 说有、实现没接上」的漂移**，不是死代码。删掉会破坏
现行契约 + 让单测失效。故本批**不删**，登记进待确认清单交使用者拍板方向
（接回实现 / 改 spec / 保持现状）。

### 明确不做

- **不为减包动 R8 配置、删预制图标、引新库**。跨 84 版只 +23.6%，
  源码 +96.2% 而 APK 只 +23.6%，R8 固定底座 2.45 MiB 未变，增长健康。
- **P1 分层收口**：42 处跨层 import 里 40 处是 `data → backup` DTO 映射
  （本就合理），真违规只有 2 处；下次碰那两个文件时顺手挪，不单独发批。
- **P2 大文件拆分**：8 个 >800 行文件只在下次要改它们时按童子军规则收，
  「为拆而拆」不降低下一批改错概率，否决。
- 历史留痕（`第N批` 注释 / 主 spec / `project.md` / 活文档）不是债，不清理。
- **不新建 change**：本批不动任何主 spec Requirement、不改业务行为，
  再添一个活跃 delta 与「减少活跃 change」的目标相悖；留痕直接写在
  `project.md` + 活文档 §7.121 + 两份新规范文档。

**零改表**：`AppDatabase.version 13` / 备份 `CURRENT 13` / 信封四头 /
payload / 加密编解码 / 统计口径 / 既有 route 全部保持 v0.2.117 行为。
**v0.2.117 可直接覆盖 v0.2.118。**


### 第 139 批实测回填（2026-12-04）

- 实现提交 `5c21a385`（parent `97a7f420d`）：**54 个文件 / 5 新增**
  （`version_contract.py`、`check_version_single_source.py`、
  `check_static_contract_hygiene.py`、`docs/静态契约卫生规范.md`、
  `docs/真机验收待确认清单.md`）。远端 blob 878 → 883，**无 pyc 混入**。
- push CI 全绿（**单次提交、无修复**）：删 41 处未使用 import 后
  Kotlin/Compose 编译一次通过；26 个脚本跨目录 `import version_contract`
  在 CI 的 `python3 scripts/check_*.py` 下全部解析成功。
- release `47288295653` **全绿**（head `5c21a385`；静态检查 / 单测 /
  R8 混淆 / 签名核对 / tag / Release / **坚果云上传 step 21 success**）。
- tag `v0.2.118`，附件
  `offline-ledger-v0.2.118-release-5c21a385.apk` **3,755,668 B**。
  比 v0.2.117 的 3,755,664 B 只差 4 B（zip/签名元数据），
  **正好印证本批是纯脚本 / 文档卫生，业务代码产物未变**。
- Release 页：https://github.com/wzzhuz/offline-ledger/releases/tag/v0.2.118
- **零改表**：`AppDatabase.version 13` / 备份 `CURRENT 13` / 信封四头 /
  payload / 加密编解码 / 统计与余额真相源 / 既有 route 全部保持 v0.2.117。
  **v0.2.117 可直接覆盖 v0.2.118**。

**实现期三处修正（都在本地自查阶段，未浪费 CI）**：

1. 版本号字符串替换函数最初硬编码双引号拼接，遇到单引号串
   `e.append('版本号未升 0.2.117')` 会生成未闭合字符串 → 改成用原引号
   类型闭合（`q + a + q + " + EXPECTED_VERSION"`）。
2. `check_installment.py` 那条「检查另一个脚本也同步了版本号」是两行结构，
   替换 if 后旧 body 行残留造成 `IndentationError` → 改成单行完整 if +
   吞掉下一行，并换成「检查它是否接入 version_contract」。
3. `check_version_single_source.py` 初版把历史基线当残留误报
   （`v0.2.95` / `>= 0.2.55` / 注释里的 `0.2.54`）→ 收敛为只禁
   **当前版本号字面量**与**具体三段号等值断言**，动态版本正则与历史
   基线放行。教训写进 `docs/静态契约卫生规范.md` 第 1 节。

**结构自查全过**：含未挂载脚本全量静态检查全绿、全 Kotlin 括号平衡
`BAD = 0`、脚本语法用不落盘 `compile()` 自查（**无新 `.pyc`**，
`.gitignore` 已补 `__pycache__/`）、双 workflow `yaml.safe_load` OK。

**本批不代勾、不归档**：`docs/真机验收待确认清单.md` 里 17 组
（A~Q）186 个带编号未勾项全部原样保留，等使用者逐组确认后下一批回填。
第 138 批八项 / 第 137 批九项 / 第 136 批七项 / 第 135 批七项 /
第 134 批九项 / v0.2.112 四项 / v0.2.111 七项 / v0.2.110 七项 /
v0.2.109 六项 / 第 128 批五项按约定全部不动。


## 第 140 批（2026-12-04）：真机验收整体回填，只回填不出包

使用者确认：「**已验证，除了 C 5.4 统计页没有标签卡，其他暂未发现问题**」；
对 C 5.4 复验后确认「确实是当期记录没有标签不显示，有记录的没问题，
按验收通过来」。指令：「**本轮只回填，下轮归档，不需要出包**」。

### 做了什么

- 17 份活跃 `tasks.md` 共 **222 项**真机待验项全部回填为 `[x]`：
  186 项带编号 + 36 项无编号「真机复核」项（E 5 / F 24 / G 1 / Q 6）。
- **口径如实标注**：每份 tasks.md 追加统一注记「组级确认，**非逐条点验**」，
  并写明「本轮只回填：不归档 change、不合入主 spec、不改代码、不改版本号、
  不出包」。不把一次整体确认包装成 222 次逐条点验。
- 元说明里「全部 `[ ]`」「留 [ ] 给使用者」「真机验收未回填前不归档」
  等会变成假话的字样改成「第 140 批已回填」，**保留各静态脚本锁定的
  批次号子串**（`第 131 批真机待验` / `第 138 批` / `第 130 批` 等），
  避免勾完撞断言。
- `docs/真机验收待确认清单.md` 状态段同步为「已全部确认」，正文明细
  保留作追溯记录。

### C 5.4 的真相（又一个「契约说有、可发现性为零」）

不是功能没做，是零数据整卡不渲染：

| 位置 | 事实 |
|---|---|
| `StatsScreen.kt:222` | `TagRankCard(state, refreshTick)` 已在主卡片列表调用 |
| `TagDao.kt:60-77` | `tagStats` SQL 完整：周期 / 币种 / `EXPENSE,INCOME` / `excludeFromStats=0` 全过滤 |
| `StatsScreen.kt:1190` | `if (rows.isEmpty()) return` —— 当期无带标签流水就整卡不画 |

记一笔带未归档标签的 EXPENSE 后卡片正常出现（标题「标签」+ 口径说明 +
金额 / 笔数 / 相对条形、无百分比）。与上一轮的 `Calculator` / `LedgerSpacing`
同属**「spec 说有、实现可发现性为零」**漂移家族，只是这次被真机直接撞上。

**本轮不改 Requirement**：用户只授权回填。下轮归档时把
「无带标签流水时 SHALL 不渲染标签卡」写进 `category-stats` 主 spec，
把触发条件变成明示契约。

### 为什么归档要单独一轮

17 份 delta 要逐条合进 9 份主 spec，其中既有 ADDED 也有 MODIFIED，
第 137 批还处理过「活跃 delta 措辞与新能力冲突」（当时直接修订了
`refine-tag-filter-chips` 的 Requirement 正文）。另有多个静态脚本锁着
`openspec/changes/...` 路径断言。整块覆盖会把旧 Requirement 写回去——
正是第 137/138 批连撞两次的坑。混在回填里做，风险远大于收益。

### 本轮明确不做

不归档、不合入主 spec、不改业务代码、不改表结构、不改备份
`CURRENT 13`、不改统计口径、**不改版本号**（仍 `0.2.118`）、不新建 change、
不触发 release workflow、不建 tag、不上传坚果云。
只推一个回填 commit，push CI 验证全绿即止。

> 顺带验证了第 139 批 P3-a：本次不升版本，26 个脚本的
> `gradle_matches()` 与 `EXPECTED_VERSION` 仍一致，无需改任何脚本——
> 「每批全量替换 29 处」的问题确实消失了。


**实现期一处修正（本地自查阶段）**：首版回填脚本的正则只认
`^\s*[-*]\s*\[ \]\s+`，漏掉了 `complete-backup-payload` /
`fix-auto-snapshot-schedule` / `polish-settings-tag-ia` /
`refine-balance-adjustment-records` 里 **51 项引用块形式**的
`> - [ ] 5.1 ...`，首跑只勾了 171 项。改成
`^(\s*(?:>\s*)?[-*]\s*)\[ \]\s+` 后一次勾满 **222 项**
（186 带编号 + 36 无编号复核）。教训写进活文档 §7.122：
**勾 `[x]` 前先确认清单里有没有引用块 / 缩进变体**，
否则「全勾了」是假象。


## 第 141 批（2026-12-04）：17 个活跃 change 全部归档

使用者指令：「**归档**」。承接第 140 批「本轮只回填，下轮归档，不需要出包」。
**活跃 change 从 17 → 0**，`openspec/changes/` 下只剩 `archive/`。
**不升版本、不出包**（仍 `v0.2.118`）。

### 合并策略：保守，不覆盖（关键决策）

侦察发现主 spec 是**每批落地时直接维护的累积真相**：
`category-stats/预置分类清单可替换且支持启用开关` 主 spec 687 字含
第 52/90 批修订，而两份 delta 只有 403 / 276 字、最晚到第 51 批；
`ledger-transactions/预置数据来源与数据库版本` 的三份文本分别写着
`version 5`（主 spec）/ `8` / `5`，实际早已是 13。

若按 openspec 常规做法「MODIFIED delta 整块替换主 spec 同标题块」，
**会把旧正文写回去** —— 第 137/138 批连撞两次的坑。故定死：

| 情况 | 处理 |
|---|---|
| delta 标题已在主 spec | 保留主 spec 原文，**零覆盖** |
| 标题不在、正文特征句已在主 spec 出现 | 跳过 |
| 其余原创新能力 Requirement | 追加到主 spec 末尾「第 141 批归档补入」章节 |

结果：**追加 61 条 / 同名跳过 46 条 / 内容已存在跳过 7 条**；
9 份主 spec 追加后零重复 Requirement 标题。
非标准格式 `## ADDED Requirement:`（`fix-auto-snapshot-schedule`）与
`##### Scenario:` 归一化后追加。

### 其余动作

- **C 5.4 契约补齐**：`category-stats` 新增 Requirement
  「标签维度在无命中流水时不渲染」+ 2 个 Scenario，把第 140 批真机复验
  的触发条件写成明示契约。
- **17 个目录移入** `archive/2026-12-04-<name>/`，四件套与 delta 全文完整保留。
- **静态脚本路径迁移**：`openspec/changes/<name>/` →
  `openspec/changes/archive/2026-12-04-<name>/`，含无尾斜杠形式。
  刻意不动 `check_record_layout.py` / `check_stats_merge.py` 的 `_ACTIVE`
  fallback（指向更早归档的 change，本就是兼容写法）。
- 新增 `check_archive_state.py` 守护（活跃数 0 / 四件套齐 / 主 spec
  零重复标题 / 脚本零残留活跃路径 / C 5.4 契约在 / 双 workflow）。
- `docs/归档报告-第141批.md`：逐模块合并明细 + 跳过明细折叠 + 已知文档债。

### 已知文档债（登记，不擅自重写）

`ledger-transactions/预置数据来源与数据库版本` 主 spec 仍写死
`AppDatabase.version SHALL 为 5`（第 51 批），实际已是 13。
它是历史批次的事实陈述，改数值会抹掉留痕；若后续要改，
应单独一批把措辞换成「以构建脚本为准」。本批只登记。

### 两项漂移按 C 保持登记

`Calculator` / `LedgerSpacing` 是「spec 说有、实现没接上」的漂移。
使用者本轮只说「归档」，未指定 A 接回实现 / B 改 spec / C 保持登记，
故按最保守的 **C：零改 spec、零改代码**，决策点转移到归档报告，
等明确指令再动。

### 明确不做

不覆盖任何主 spec 原有 Requirement、不改业务代码、不改表结构
`version 13` / 备份 `CURRENT 13` / 统计口径、不升版本号、不新建 change、
不触发 release workflow、不建 tag、不上传坚果云。
只推一个归档 commit，push CI 全绿即止。


**实现期一处修正（本地自查阶段）**：归档后全量静态检查报 9 个 FAIL ——
`check_filter_chips.py` / `check_record_tags.py` 仍用活跃期语义
「ADDED 标题 MUST NOT 出现在主 spec 基线」（`in base` 即报「ADDED 冲突」），
而本批刚把这些 ADDED 合进主 spec，语义正好反转。改成
`not in base` 报「ADDED 未合入主 spec」并各加一行注释，全量转绿。
`check_record_layout.py:40` 有同款旧断言但刻意不动（它读的是更早归档的
`rethink-record-entry-layout`，其 ADDED 标题本就不在主 spec，翻转会假红）。
教训写进归档报告与活文档：**归档时除了改路径，还要翻转「活跃期 vs 归档期」
语义相反的断言**，否则 delta 合进主 spec 的那一刻就是 CI 假红。


## 第 142 批：全量 CSV 包（v0.2.119）

新增单文件明文 ZIP 全量包（manifest + 8 张表），不带 rowid，支持清库后紧凑重建；
复用 `importBackup` 事务，不新开写库路径。规则 / 回收站 / 分期计划 / 偏好 /
自定义图标不迁移并在 manifest 明列。旧 16 列 CSV 与加密备份零回归，零改表、零新增依赖与权限。


第 142 批实测：push CI `47373153154` 全绿，release `47374470969` 全绿（含坚果云上传），
tag `v0.2.119`，附件 3,755,664 B；实现 commit `23e8cc8b`。


## 第 143 批：单文件备份容器与旧 CSV 收口（v0.2.120）

加密备份 / 自动快照 / 全量 CSV 包统一为「单文件 ZIP + 可选 icons.zip 条目」，
删除选目录、多份清单、上次目录快捷行与图标伴随包一整套逻辑；新增
「导出时包含自定义图标」开关（默认开）。旧 16 列 CSV 产品导出与重建整体移除，
导入账单零回归。裸密文存量备份嗅探兼容。零改表、零改密文口径、零新增依赖与权限。


### 第 143 批出包（v0.2.120）

`3c9217e` push CI `47396589059` 全绿；release `47448642551` 全绿，
tag `v0.2.120`，附件 `offline-ledger-v0.2.120-release-3c9217e3.apk` 3,755,664 B，
坚果云 step 21 success。实现期两处编译错误（重复 import / 函数体用 context 但签名没带）
与一次 pyc 误推均已在本地自查补记，最终 HEAD 单次全绿。真机七项留 `[ ]`。


## 第 144 批：归档 full-csv-roundtrip（v0.2.120 不变）

使用者「验证 ok，可以归档了」。活跃 change 1 → 0；delta 5 条 Requirement
全部已在主 spec 第 142/143 批章节落地，零覆盖零追加；四件套移入
`archive/2026-12-04-full-csv-roundtrip/`；`check_full_csv.py` 路径迁移、
`check_archive_state.py` 白名单翻转回活跃 0 且 NAMES 扩到 18 个。
真机七项组级回填 `[x]`。不出包、不升版本，最新仍是 `v0.2.120`。


## 第 145 批：统计页接回公共年月浮层（v0.2.121）

使用者「统计页只能 ◀▶、明细页能选年月，能不能 / 应不应该做成公共组件」。
核查结论：**组件早就有了**——`YearMonthPickerDialog` 是第 41 批公共浮层，
统计页是第 125 批压标题行时摘掉的。本批只把它接回，不新建第二套抽象。

`9aad2f22` push CI `47454162304` 全绿；release `47455004087` 全绿，
tag `v0.2.121`，附件 `offline-ledger-v0.2.121-release-9aad2f22.apk` 3,755,664 B，
坚果云 step 21 success。新建 change `stats-period-picker`，真机七项留 `[ ]`。
零改表、零改统计口径、`v0.2.120` 可直接覆盖。


## 第 146 批：多年视图跨度可自定义（v0.2.122）

`stats-period-picker` 追加一批；第 145 批真机 5.1–5.7 按使用者「其他没问题」
组级回填 `[x]`。多年视图 5 年从 6 处写死收敛为 `StatsUiState.multiYearCount`
单一真相，`StatsDrillRange.of` 为区间唯一出口；⋮ 加「跨度」段
（3/5/10/15 预设 + 自定义 2–15）。零改表、零改备份格式、`CURRENT` 不动。


### 第 146 批出包实测

`d3988a31` push CI `47459721090` 全绿；release `47460481450` 全绿，
tag `v0.2.122`，附件 `offline-ledger-v0.2.122-release-d3988a31.apk` 3,755,664 B，
坚果云 step 21 success。单次提交零修复。
第 145 批真机 5.1–5.7 组级回填 `[x]`；第 146 批真机 7.1–7.5 留 `[ ]`。
零改表、零改备份格式、`v0.2.121` 可直接覆盖。


## 第 149 批登记（本金回收 / v0.2.125）

- 银行两条流水 MUST 对应账本两条流水；统计口径只认净结果（净收入 / 零收入 / 净支出），
  与账户余额真相源 SUM(amountCents) 分离，靠 CostNet 在展示层派生。
- 稳定版前改表口径不变：records / trash 增四列，不注册 Migration，装前先导出、卸载重装。
- 三条铁律不变：数据不上传、账要算得准、两步记完一笔（本批一次保存压过三步）。


## 第 150 批登记（中奖返款 / v0.2.126）

- 支出照常走记一笔原页面；中奖才进详情页并列入口补一条关联 INCOME，
  没中奖零后续操作。银行两笔 = 账本两笔，成本支出是普通支出。
- 推翻交互层，但数据层四列快照按「架构合理、定义清晰」保留：
  `linkedRecordId` 归 SETTLEMENT，`costRecordId` 归返款，方向相反不复用。
- 净结果收敛为 `deduction = min(到账, 成本)`；结余不再减成本。
- 零改表（DB version 14）→ 可直接覆盖安装；`onOpen` 幂等修复旧数据。
- 教训登记：spec 写了「复用现成组件」不等于实现会做，必须升级成静态断言。


## 归档登记（2026-12-05 · 第 149 / 150 批）

- 使用者组级确认「可以归档」（口径同第 140 批：组级确认，非逐条点验）。
- `add-net-income-with-cost`（v0.2.125 双录页）与 `add-prize-return-from-detail`
  （v0.2.126 中奖返款）移入 `openspec/changes/archive/2026-12-05-*/`。
- 第 149 批 delta **不合入主 spec**（交互层与旧统计口径已被推翻）；仍有效的
  四列快照 / DB version 14 / 备份 CSV 四列兼容由第 150 批正式 Requirement 继承。
- 第 150 批 11 条 ADDED Requirement / 21 个 Scenario 逐条合入 6 个主 spec，
  5 条 REMOVED 不进；6 份第 149 批留痕改写为「历史留痕（已推翻）」。
- `check_archive_state.py` 新增「主 spec MUST 已合入」断言，防「只挪目录不合并」。
- 本轮只归档与合并 spec：不出包、不升版本、不改代码。


## 第 151 批登记（关于页四块分区 / v0.2.127）

- 版本说明 / 机制说明 / 案例 / 常见问题四块；版本与权限收进第一块。
- 所有条目整行可点进同一套 `AboutDetailScreen`，`ExpandableCard` 与小按钮作废。
- `AppFacts` 拆出 `CASE_STUDIES`（中奖返款 / 报销退款 / 余额调整）与
  `resolve(group, index)` 四块单一出口；纯 JVM 口径不变。
- 行留白压缩但触控高度保底 40dp；静态契约整体翻转并锁住副文案。
- 零改表（DB version 14）→ 可直接覆盖安装。


## 归档登记（2026-12-05 · 第 151 批）

- 使用者组级确认「151批可以归档」；`refine-about-page-sections` 移入
  `openspec/changes/archive/2026-12-05-refine-about-page-sections/`。
- 8 条 ADDED Requirement / 11 个 Scenario 逐条合入 2 个主 spec；
  2 条 REMOVED 不进；留痕改写为正式「归档合并」章节。
- `check_archive_state.py` 新增第 151 批「主 spec MUST 已合入」断言。
- 本轮只归档与合并 spec：不出包、不升版本、不改业务代码。


## 第 152 批登记（图标导入格式扩展 / v0.2.128）

- 文件选择器收 PNG / JPG / WebP；按 magic bytes 识别，单次读字节上限 12MB。
- 有 alpha 走原管道零改动；完全不透明只允许纯色背景，抠成透明 + 颜色反混合
  去白边；复杂背景明确拒绝（使用者已确认该能力边界）。
- EXIF Orientation 由纯 JVM 手写解析，零新增 Gradle 依赖；白圆底检测只保留
  在有 alpha 路径，避免误拒「白底彩色 logo」。
- 输出仍是 `uuid.png` / 128×128 / 104px；预制、渲染、备份、孤儿清理零改动。
- 新增 `check_icon_formats.py`（双 workflow）与纯 JVM `IconImagePolicyTest`。
- 零改表（DB version 14）→ 可直接覆盖安装。


## 第 152 批真机修复（v0.2.129）

- 使用者反馈「除 iconfont 透明底 PNG 外全部导入失败、无失败原因、png 也不行」。
- 根因 `copy(ARGB_8888, false)` 不可变 bitmap + 新增 `setPixels`；
  三张验证图实测为 JPEG 内容 / `.png` 后缀 / 无 alpha / 带 EXIF。
- 修复：mutable copy、中文异常兜底、失败弹 Toast；静态契约正反断言锁死。
- 本轮只修 bug、不扩需求边界、不建 change；零改表可直接覆盖安装。


## 第 153 批登记（图标多账户复用 / v0.2.130）

- 账户编辑图标区扩为「预置 / 本机 / 导入图片 / 自动」4 按钮，两个网格互斥；
  「本机」点选直接复用 `custom:<uuid>`，不生成新文件。
- 删文件收口到 `suspend deleteIfUnused(context, ref, dao)`：
  `AccountCustomIcons.delete` 降为 private，三个调用点全改走出口；
  落库成功后按 `dao.all()` 引用计数判定，归档账户算引用。
- 新增纯 JVM `IconRefPolicy` / `IconRefPolicyTest` 与
  `check_custom_icon_reuse.py`（双 workflow）；
  `check_account_icon_import.py` 三处 delete 断言整体翻转。
- 已存在的重复文件不自动合并，由管理页「清理全部未使用」手动清。
- 零改表（DB version 14）→ 可直接覆盖安装。


## 归档登记（2026-12-06 · 第 152 / 153 批）

- 使用者组级确认「可以归档」；`extend-icon-import-formats` 与
  `reuse-custom-icon-refs` 移入 `openspec/changes/archive/2026-12-06-*`。
- 第 152 批 7 条 ADDED + 3 条 MODIFIED（10 条 / 15 个 Scenario）、
  第 153 批 11 条 ADDED + 1 条 MODIFIED（12 条 / 14 个 Scenario）逐条合入
  `reporting-ui` / `backup-restore` / `build-and-ci` 三个主 spec；
  共 22 条 Requirement / 29 个 Scenario 合入，2 条 REMOVED 不进。
- 两批「修订留痕」改写为「归档合并」正式章节；第 152 批 v0.2.129
  immutable bitmap 真机修复小节保留为历史补充。
- `check_archive_state.py` 白名单移除两项，新增 12-06 归档目录校验与
  「主 spec MUST 已合入第 152/153 批」断言。
- 本轮只归档与合并 spec：不出包、不升版本、不改业务代码。
- 真机按组级确认回填，非逐条点验；装到手机后的观感仍由使用者持续观察。


## 第 154 批登记（2026-12-06）

截图分享 OCR 补充：选 PP-OCRv6 tiny + 运行库裁剪，分享面板并列
「离线账本 · 截图识别」，一律降级草稿 + 人工确认。
使用者确认两条实现口径：模型由 CI 构建期 pinned URL 下载 + SHA 校验（不进 git），
算子级裁剪降级为二期。新增依赖均为纯本地推理库，零网络客户端、零新增权限。
官方 ppocr-android SDK 源码（Apache-2.0）vendor 进仓库，审计见
`docs/第三方依赖审计.md`。零改表，`v0.2.131` 可直接覆盖安装。

第 155 批（v0.2.132）：修第 154 批真机「OpenCV 本地库不可用」。
改为显式按依赖顺序加载 native 库、错误带完整 cause、OpenCV 收敛
`4.5.3.0`、构建期诊断 NEEDED / LOAD 对齐。零新增依赖与权限，零改表。
根因尚未证实，详见 `tasks.md` §14。

第 156 批（v0.2.133）：使用者真机确认截图 OCR 可提取文本，但账单信息
有限、支付宝文本分享已够用，提升有限。主线封存 OCR 能力：接口、护栏、
分享入口与唯一切换点 `OcrEngineProvider` 保留；运行库依赖、vendor SDK、
实现文件与模型下载步骤移出 main，完整版存 `archive/screenshot-ocr-full`。
包体回到基线量级。零改表、零新增权限、文本入口零回归。
启用步骤见 `docs/OCR封存与启用.md`，本 change 未归档。

第 156 批归档（2026-12-06）：使用者确认可以归档，`add-screenshot-ocr-draft`
移入 `changes/archive/2026-12-06-*`，5 份 delta 按封存后现行口径合入主 spec；
两个老实验分支 `experiment/plaintext-db` 与
`feature/quick-tile-screen-capture` 一并清理。远端只剩 `main` 与
`archive/screenshot-ocr-full` 两个分支。

第 157 / 158 批（2026-12-06，v0.2.134 / v0.2.135）：退款流水时间改为
可由调用方指定（修复写死当前时刻、与银行独立流水对不上的真 bug），
关于页案例增至 5 条（刷卡金返还 / 立减金）。新增权益钱包优先抵扣：
PREPAID 账户按 `min(余额, 原价)` 优先抵扣，100% 抵扣只挂权益账户一条支出，
余额不足拆两条共享 `paymentGroupId` 普通 EXPENSE，详情页合成展示；
统计按原价之和，6 条聚合 SQL / `SettlementNet` / `CostNet` 零改动。
DB 14→15，沿用稳定版前不注册 Migration 口径，装前导出备份、卸载重装再导入。
两批均出包传坚果云，push CI 与 release 全绿；真机逐项仍留白，
第 162 批（2026-12-07）按组级确认归档。

第 159 批真机回归修复（2026-12-06，v0.2.136）：第 157 / 158 批归档前，
使用者反馈两处真机问题 —— 退款时间弹窗被 AlertDialog 盖住（时间 picker
分支在重组里立即复位 state）、点报销 / 退款或中奖返款后详情页让位回列表
且系统手势返回退出 App（两个入口置 `actionRow = null` + 二级态无
`BackHandler`）。判定为实现偏离修正，不新建 change：时间 picker 改
`LaunchedEffect` + dismiss 复位，两个入口保留 `actionRow`，二级态各挂
`BackHandler`，退款关闭收敛为 `closeSettle()`，新增 `detailRevision`
让详情页摘要刷新。相对 `v0.2.135` 零改表，可直接覆盖安装。
两批真机逐项仍留白，待复验后一起归档。

第 160 批（2026-12-06，v0.2.137）：使用者真机反馈支付宝「生活缴费 /
充值缴费」类账单（水费 -219.92、燃气费 -24.24）自动记账失败，
原因是 `TextIntakeInspector.parseAlipay` 只认「支付时间」标签，
而这类账单用「创建时间」。时间标签扩为六项按优先级取第一个合法秒级值，
与 `parseWechatExpense` 多标签写法同构；`DATE_TIME_LINE` 严格到秒零放宽，
严格充分条件 / 金额锚点 / 算术校验 / 落库门槛全部零改动。
两个真机样本与两条护栏进 `TextIntakeInspectorTest`，
`check_text_intake.py` 正反断言锁住。相对 `v0.2.136` 零改表，可直接覆盖安装。

第 160 批发版（2026-12-06）：`dd2fc5a`，push CI `47654194311` 与
release `47654847045` 全绿，产物 `v0.2.137` 3.61 MiB 已传坚果云。

第 161 批（2026-12-07，v0.2.138）：使用者真机对照一羽后，把统计页
分类占比卡右上角「分类管理 ›」短跳转换成单枚「支出 ⇌ / 收入 ⇌」切换 chip，
默认支出；功能由设置页既有「分类管理」一级卡承担。收入侧新增 5 条只读聚合
（4 条收入分类 + 1 条按 INCOME 自身分类的带成本聚合），抵扣规则收口到纯 JVM
`engine/ShareSlicePolicy`，环中心仍走 `CostNet.incomeDisplay` 单一真相；
两套切片各跑 `ChartData.checkTotals`，SETTLEMENT 抵扣 MUST NOT 进收入侧。
下钻 SQL 改 `r.type = :typeFilter` 按维度单类型收口，`LIMIT 100` 与页内 sheet 零改动。
既有 6 条收支聚合 SQL / `StatRules` / `SettlementNet` / `CostNet` /
`ChartData.netSlices` / 表结构 / 备份与 CSV 格式 / 4 Tab 全部零改动；
`check_stats_merge.py` 正反锚点整体翻转，新增 `check_share_dimension.py` 挂双 workflow。
零改表（DB 15）同签名，`v0.2.137` 及之后可直接覆盖安装；
从 `v0.2.134`（DB 14）跳装会开库失败，Release body MUST 写明。

第 161 批发版（2026-12-07）：四件套 `26ed071`（push CI `47735382577`）、
实现 `a9a17e6`（push CI `47741775317`）全绿，release `47750920616` success；
产物 `offline-ledger-v0.2.138-release-a9a17e6b.apk` 3.63 MiB、
SHA256 `ce520fa62283f24e0f568dddef13f070c3f39ab23c7c51a4ba0b925ceaa89db7`，
tag `v0.2.138` 与坚果云上传均完成（step 未跳过）。真机 7 项仍留白。


## 第 162 批（2026-12-07）：第 157 / 158 / 161 批归档

使用者明确「157 / 158 / 161 可以归档」。三批 change 移入
`openspec/changes/archive/2026-12-07-*`；7 份 delta 的 22 条 ADDED /
3 条 MODIFIED / 1 条 REMOVED 处理如下：

- **ADDED**：逐条以 `### Requirement:` 合入 6 个主 spec 的
  `## 第 157/158/161 批归档合并` 段（backup-restore / build-and-ci /
  category-stats / ledger-transactions / money-precision / reporting-ui）
- **MODIFIED**：`category-stats` 两条含「MUST NOT 右上支出 ⇌」的
  Requirement 整块替换成第 161 批现行口径；另两条（报销退款净额展示、
  金额恒正 Long 分）在主 spec 无独立标题，随归档段作为现行口径 Requirement 追加
- **REMOVED**：`reporting-ui`「分类占比卡提供分类管理短跳转」整块删除；
  `check_stats_merge.py` 第 10 节标题清单由 8 条改 7 条、锚点同步翻转
- **修订留痕**：第 159 批 v0.2.136 真机修复、第 161 批实施期勘误
  （INCOME 自身分类树 / 自绘胶囊 / 归档轮合并时机 / checkTotals 同构 drift）
  以「归档附注」形式保留
- **守护**：`check_archive_state.py` 白名单 6→3，新增 2026-12-07 归档目录校验、
  主 spec MUST 已合入断言、REMOVED 标题 MUST 消失断言；
  `check_settlement_time.py` / `check_wallet_offset.py` 的 delta 读取改为
  「活跃不存在 → 回退归档副本」

**组级确认口径**：按第 140/150/151 批惯例，一句「可以归档」记为组级确认，
非逐条点验。`v0.2.138` 的 7 项真机清单仍留 `[ ]`，CI 全绿不替代真机观感。
归档后活跃 change 只剩 3 个（第 145 / 147 / 148 批），本批未动它们。


## 第 163 批（2026-12-07）：储值卡返红包专用入口（v0.2.139）

使用者确认「B 方案」：红包是商家额外送的购买力，不是「这笔消费少花了」。
旧「报销 / 退款」走 `SETTLEMENT`，`SettlementNet.netExpense` 把加油 200
冲成 180，卡花完时统计支出变 1000 而非实际的 1020。

- 支出详情页并列第 3 个入口「返红包 / 赠送」→ 独立全屏页 →
  `recordGiftRebate` 单事务**只新增一条 INCOME**（毛额、到账账户可选、
  时间可选、对方/描述/备注/标签默认继承可改，复用现成选择器）
- 新增独立关联列 `giftRecordId: Long?`（返红包 INCOME → 原成本支出），
  `costCents` / `costRecordId` / 成本分类四列恒 null，
  故 `costTotalsForCurrency` 的 `IS NOT NULL` 自动跳过，
  原支出一分不减；统计支出 = 原价之和
- 四类关联统一「关联记录」只读区块：SETTLEMENT / 中奖返款 /
  返红包 / 同组两条，整行可点跳原流水，系统返回按栈弹回
- 关于页第 6 条案例「储值卡返红包怎么记」（1000/200/20/820/1020）
- 纯 JVM `GiftRebateRules` + 单测；`check_gift_rebate.py` 挂双 workflow
- **改表 15→16**，稳定版前不注册 Migration → 装前 MUST 导出加密备份、
  卸载重装再导入，Release body 写明

实施期核查修正见 `changes/add-gift-rebate-from-detail/design.md §11`：
DB version 白名单实际 20 个脚本（§8 漏数 8 个）、CSV 列定为
`giftRowKey` 走 rowKey 重映射、顺带补齐第 158 批 `toEntity` 与
`exportSnapshot` 漏掉的 `paymentGroupId`、写方法签名收敛、
详情页返回栈契约翻转。真机 8 项留白，CI 全绿不替代真机。


## 第 163 批（2026-12-07，v0.2.139）：储值卡返红包 + 四类关联反向展示

使用者真机发现「报销 / 退款」记红包会把 200 冲成 180，
储值卡花完时统计支出变 1000 而非实际的 1020。
根因是语义方向：红包是**商家额外送的购买力**（净资产 +20），
不是「这笔油少花了 20」。四件套 `79fb22f`（第 163 批），实现 `a44157f`：

- 支出详情页并列第 3 个「返红包 / 赠送」→ `recordGiftRebate`
  单事务生成**一条 INCOME**（毛额、到账账户可选、时间可选、
  对方/描述/备注/标签默认继承可改），复用现成选择器
- 新增 `giftRecordId: Long?` 独立关联列、`AppDatabase.version` 15→16；
  `costCents` 恒 null 故不进 `CostNet.deduction`，原支出 200 一分不减；
  `SettlementNet` / `CostNet` / 6 条收支聚合 SQL / `StatRules` 零改动
- 恒等式（纯 JVM 实跑）：支出 1020 / 收入 20 / 结余 −1000 = 净资产 −1000；
  卡侧 `+1000 −200 +20 −820 = 0`
- 统一「关联记录」区块覆盖四类：SETTLEMENT → `linkedRecordId`、
  中奖返款 → `costRecordId`、返红包 → `giftRecordId`、
  同组两条 → `paymentGroupId`；整行可点跳原流水，纯只读
- 关于页第 6 条案例「储值卡返红包怎么记」（8 行、每行 ≤19 字、
  数字 1000/200/20/820/1020）；`AppFactsTest` 案例数 5→6
- 新增 `check_gift_rebate.py` 挂双 workflow；**12 个脚本** DB version
  白名单整体翻转 15→16，两个「拦 16」反面断言改拦 17

**实施期勘误（见 design §11）**：① 全量 CSV 按 `linkedRowKey` 同构引入
`giftRowKey` 重映射（Long 外键 id，非 UUID 原样透传）；
② 顺带补齐第 158 批 `BackupRecord.toEntity()` 漏带的 `paymentGroupId`；
③ 首次双 workflow 挂载缩进错误导致两个 run 无 jobs，`59535e90` 修复。

**发版**：`526316d` Release body 写明改表 / 卸载重装 / DB 14 跳装提醒；
push CI `47791093773` / `47793063402`、release `47793098506` 全绿，
坚果云上传 success；按 `526316d` 比对 1017 个 blob 全一致。
本批**改表**，装前 MUST 导出加密备份、卸载重装再导入，
包仍用仓库内 debug 密钥签名、勿对外分发。

真机 8 项仍留 `[ ]`（`docs/真机验收待确认清单.md` 第 163 批）；
`add-gift-rebate-from-detail` 尚未归档，三批 157/158/161 已于第 162 批归档，
另 3 个活跃 change 未动。


## 第 164 批（2026-12-07，v0.2.140）：编辑派生流水不再丢关联

使用者真机反馈「返红包的流水进入编辑会丢失关联关系」，并要求同步核查
退款 / 中奖返款、备份与全量 CSV 完整性。核查远端 `8051fde`：

- `RecordEditorViewModel.save()` 编辑态全新构造 `RecordEntity`，
  25 字段只传 18；`recordDao.update` 全字段覆盖 → **8 列一起丢**：
  `linkedRecordId`（退款累计限额归零）、成本四列（`CostNet` 统计漂移）、
  `paymentGroupId`（权益合成三段消失）、`giftRecordId`（返红包关联消失）、
  `currencyCode`（非 CNY 重置为 CNY）。第 128 批同型修复的漏网。
- 加密备份 `.ledgerbak` 信息齐全；全量 CSV 四类关联也齐，两个既有边界
  （不导出回收站、关联原支出在回收站时 RowKey 判空）按使用者拍板只登记。

**修订**（不新建 change，写进第 163 批 delta / tasks，同第 159 批口径）：

- 新增纯 JVM `core/record/EditorEntityMerge.kt` + `EditablePatch`（18 可编辑字段），
  编辑态 `recordDao.byId(editingId!!)` → `applyEditable(existing, patch)`
  内部 `existing.copy(...)`；新建态 `fromNew(patch)` 仍走 `RecordEntity(...)`
- 8 列关联由原实体自动保留，以后 Entity 新增列也无需改这里；
  `EditorState` MUST NOT 逐个回填关联列（每加列改三处正是漏因）
- 纯 JVM `EditorEntityMergeTest` 6 个用例逐列断言 8 列不变；
  `check_editor_preserves_links.py` 挂双 workflow，正反锚点锁住
  `existing.copy` / 禁编辑分支全新构造 / 禁 `EditorState` 塞关联列
- 已丢关联 MUST NOT 猜值恢复（违反「账要算得准」），真机上编辑过的那笔重录

**实施期勘误**：首次 CI 挂在 Kotlin smart cast（`editingId` 是 `var`），
改显式 `!!` 后全绿。Release body 首版漏 DB 14 跳装提醒，回填轮补
`release.yml` else 分支并同步更新已发布 Release。

**发版**：`0443131` 实现 / `39637ca` smart cast 修复 /
回填本提交；push CI `47818602952`、release `47819783497` 全绿，
坚果云上传 success。包 `offline-ledger-v0.2.140-release-39637ca9.apk`，
SHA256 `4ad6ad389052c2fab7387c2e4928eb3b9b11ef0a6bbd4ae1d6d95257a0fd547f`。
**零改表（DB 仍 16），从 `v0.2.139` 可直接覆盖安装**；
从 `v0.2.134`（DB 14）跳装仍会开库失败。包仍 debug 密钥签名，勿对外分发。

真机 8 项仍留 `[ ]`（`docs/真机验收待确认清单.md` 第 164 批）；
`add-gift-rebate-from-detail` 尚未归档，另 3 个活跃 change 未动。


## 第 165 批前置：第 163 / 164 批归档（2026-12-07）

`add-gift-rebate-from-detail` 移入
`openspec/changes/archive/2026-12-07-add-gift-rebate-from-detail/`。
**15 条 Requirement / 34 个 Scenario** 逐条合入 6 个主 spec
（`ledger-transactions` 4 / `money-precision` 2 / `category-stats` 1 /
`reporting-ui` 3 / `backup-restore` 2 / `build-and-ci` 3），
章节 `## 第 163/164 批归档合并`；无 REMOVED 标题。
首版 `v0.2.139`（改表 15→16）与修正版 `v0.2.140`（零改表）两条版本
Requirement 按批次留痕，现行版本以 `scripts/version_contract.py` 单一真相为准；
第 164 批 smart cast 勘误（design §12.8）、CSV 外键重映射、
第 158 批 `paymentGroupId` 漏带补齐均随归档目录保留。

`check_archive_state.py`：活跃白名单移除 `add-gift-rebate-from-detail`、
新增第 165 批当期；ARCHIVED_20261207 增至 4 个；新增 2h 断言
「主 spec MUST 已合入第 163/164 批契约」；**顺带修了第 4 节的缩进缺陷**
——原先 2026-12-07 归档项的「脚本残留活跃路径」循环误置于
`for p in scripts` 之外，用的是遗留的最后一个 `s`，导致逐脚本扫描形同虚设，
现移进循环体真正生效。

真机 16 项按使用者「可以归档」做**组级确认**回填（非逐条点验），
回填在 `docs/真机验收待确认清单.md`。归档后活跃 change 3 个
（`stats-period-picker` / `refund-settlement-detail` /
`unify-settlement-net-display`）+ 第 165 批新建 1 个。

同步开启第 165 批：统计页分类下钻 `StatsDrillSheet` 的
`ModalBottomSheet` 未传 `skipPartiallyExpanded`，系统返回手势先回半屏、
要两次才关 —— 与第 85 批账户选择器是**同一组件同一 bug**，
当时只把契约写在「账户选择器」Requirement 与
`check_record_layout.py`（只读 `AccountSelectSheet.kt`），统计页漏网。
本批按使用者拍板抽成「全仓所有模态 `ModalBottomSheet` MUST 跳过半屏态」
通用契约 + 脚本遍历断言，零新增依赖（material3 已在用）、零改表（DB 16）。


## 第 165 批（2026-12-07，v0.2.141）：全仓 ModalBottomSheet 跳过半屏态

使用者真机反馈：统计页分类 TOP / 扇区下钻弹层，上划展开后系统返回手势
**只退回半屏，要两次才关**。核查 `ui/stats/DrillDownDialog.kt:61`：

```kotlin
ModalBottomSheet(onDismissRequest = onDismiss)   // 未传 sheetState
```

壳是官方 `androidx.compose.material3.ModalBottomSheet`（Compose BOM
2026.06.00，项目已在用），**不是自造组件、不需要任何新增实现库**。
默认三态 `Hidden / PartiallyExpanded / Expanded` 下，展开后系统返回
先 `partialExpand()`，第二次才 `hide()`；`StatsScreen.kt` 无 `BackHandler`。

**同一组件同一 bug 本仓库修过一次**：第 85 批（v0.2.64）给
`AccountSelectSheet.kt` 加了 `skipPartiallyExpanded = true`，并把
「系统返回手势 SHALL 直接关闭」写进 `reporting-ui:2487–2547`。
但那条 Requirement 作用域是「**账户选择器**」，`check_record_layout.py`
只读 `AccountSelectSheet.kt`，`check_stats_merge.py` 只数「有 ModalBottomSheet 字样」，
`category-stats:1215` 只要求「作唯一落点」——全仓 2 个调用点里统计页漏网。

**按使用者 4 项拍板**：
① `StatsDrillSheet` 传
`sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)`
（实现改动仅两行）；② 抽成 `reporting-ui` **全仓通用 Requirement**
「所有模态 ModalBottomSheet MUST 跳过半屏态」，`category-stats:1215`
MODIFIED 补一句遵守通用契约；③ 全仓审计写进遍历式静态契约
`check_modal_sheet_dismiss.py`（逐个真实调用点断言，防第三个 sheet 再漏）；
④ 出 `v0.2.141` 传坚果云。

**不改**：`AccountSelectSheet.kt`（第 85 批已正确）、`StatsScreen.kt` 调用点、
第 69 批「关闭」按钮、第 125 批点行编辑、第 161 批收支维度与下钻收口、
统计口径 / 6 条聚合 SQL、4 Tab、表结构（DB 16）、备份 DTO / 全量 CSV、
3 个既有活跃 change；零新增依赖 / 权限 / drawable / INTERNET。

**行为变化**：弹层打开即接近全屏，「上划展开」这一步消失，不再有半屏预览
（第 85 批在账户选择器上已接受同样代价）。

**实施期两处勘误**（`design.md §9`）：通用 Requirement 实现轮只在 delta 里，
脚本改为查「主 spec 或第 165 批 delta（活跃 / 归档任一）」；
第 85 批 KDoc 注释里写了「MUST NOT 手写 NestedScrollConnection」，
反面锚点改为只扫代码行避免误报。

**发版**：[`f6aa4cf`](https://github.com/wzzhuz/offline-ledger/commit/f6aa4cf)
（归档 + 四件套，CI 47972949254 全绿、1026 blob 一致）→
[`38b1b38`](https://github.com/wzzhuz/offline-ledger/commit/38b1b38) 实现
（push CI 47974692577 四步全绿）→ release 47975273899 全绿、坚果云上传 success。
包 `offline-ledger-v0.2.141-release-38b1b381.apk`，3,821,788 B，
SHA256 `37328d810a9bbfd6252e979209fa5eff676a7f401ed9951e8f8e8dd60b10e19b`。
**零改表（DB 16），从 `v0.2.140` 可直接覆盖安装**；从 `v0.2.134`（DB 14）
跳装仍会开库失败。包仍 debug 密钥签名，勿对外分发。

真机 7 项仍留 `[ ]`；`align-drill-sheet-skip-partially-expanded` 尚未归档，
验完说「可以归档」再把 3 份 delta 合入主 spec 并移入归档目录。


## 第 165 批归档（2026-12-07）

`align-drill-sheet-skip-partially-expanded` 移入
`openspec/changes/archive/2026-12-07-align-drill-sheet-skip-partially-expanded/`。
**2 条 ADDED + 1 条 MODIFIED / 6 个 Scenario** 合入 3 个主 spec：

- `reporting-ui` 新增「全仓模态底部弹层 MUST 跳过半屏态」通用 Requirement
- `build-and-ci` 新增「模态底部弹层静态契约遍历全仓调用点」
- `category-stats`「分类流水页内底部 sheet 按明细行渲染」**原位整块替换**
  （MODIFIED 补第 165 批一句，不新增同名 Requirement、不删第 69 批既有行）

`check_archive_state.py`：ARCHIVED_20261207 增至 5 个、活跃白名单移除
第 165 批并登记第 166 批当期；新增 2i 断言「主 spec MUST 已合入第 165 批契约」
（含 MODIFIED 整块替换校验与 design §9 实施期勘误留痕）。
`check_modal_sheet_dismiss.py` 的 delta glob 用 `**/*` 通配，
归档后仍能匹配 archive 路径，且主 spec 已有通用 Requirement，断言不退化。

真机 7 项按「验证了，没发现问题」做**组级确认**回填，非逐条点验。

同步开启第 166 批：使用者真机发现统计页下钻点流水**直接打开编辑器**，
看不到第 163 批刚补的四类关联、也没有「报销 / 退款」等动作入口。
核查发现账户详情页 / 虚拟账本页同样跳过详情页，只有明细 Tab 走
「列表 → 交易详情 → 锁图标进编辑」。第 69/125 批主 spec 与
`check_stats_merge.py` 正面锁死 `onEditRecord = { rid -> openEditor(rid) }`，
所以本批是**既有口径整体翻转**，按使用者拍板走
「顶层 `RecordDetailHost` 复用、不切 Tab、三处一起收口」，
计划 `v0.2.142`，零改表（DB 16）。


## 第 166 批（2026-12-07，v0.2.142）：跨入口先查看再编辑

使用者真机发现统计页下钻点流水直接打开编辑器，看不到第 163 批四类关联、
也没有「报销 / 退款」等动作入口。核查发现账户详情页 / 虚拟账本页同样跳过详情页，
只有明细 Tab 是「列表 → 交易详情 → 锁图标进编辑」。第 69/125 批主 spec 与
`check_stats_merge.py` 正面锁死 `onEditRecord = { rid -> openEditor(rid) }`，
本批为**既有口径整体翻转**。

**按使用者 5 项拍板**：① 顶层 `RecordDetailHost`（不切 Tab、不新增 NavHost 路由、
不注入 `DetailViewModel` 筛选状态，与 `if (showEditor)` 同级）；
② 明细 Tab / 统计页 / 账户详情页 / 虚拟账本页四处统一 `onOpenRecord`；
③ 保留右上角 `Icons.Filled.Lock`；④ 详情关闭回原页；
⑤ 第 165 批先归档 + 出 `v0.2.142`。

**实现**：新建 `ui/detail/RecordDetailHost.kt`（423 行，搬入 4 份摘要 / 三个动作弹窗 /
`relatedStack` / `detailRevision` / 退款 picker 互斥壳 / 删除确认框），
`DetailScreen.kt` 992 → 642 行只留列表，`RecordDetailPage.kt` **零改动**。
`vm.rowById(recordId)` 作唯一取数出口，MUST NOT 逐行查库。

**实施期勘误（`design.md §9`）**：四件套只按「参数改名」推演影响面，
漏了 4 个按文件读结构锚点的历史脚本，只改其 `screen` 路径到
`RecordDetailHost.kt`、断言一字不动；关联跳转改为换 `currentId` 由
`produceState` 统一重查；删除确认框层级与 `RecordDetailPage.kt:67` 过时 KDoc
均登记为已知变化，未擅自改动已验证 UI。

**校验**：归档 + 四件套 `4c936dd`（CI 47986812883 全绿、1033 blob 一致）；
实现 `2eca94a`（push CI 47991690059 静态 / 单测 / Debug / lintVital 四步全绿，
**Kotlin 真编译通过**）；release 47992649898 全绿、坚果云上传 success。
包 `offline-ledger-v0.2.142-release-2eca94a4.apk`，3,821,792 B，
SHA256 `de4a1d327ec996a5c834e8e05d2f26734266900472a24a4a502b0b6a731d0317`。
**零改表（DB 16），从 `v0.2.141` 可直接覆盖安装**；从 `v0.2.134`（DB 14）
跳装仍会开库失败。包仍 debug 密钥签名，勿对外分发。

真机 9 项仍留 `[ ]`；`open-record-detail-from-stats` 尚未归档，
验完说「可以归档」再把 3 份 delta 合入主 spec 并移入归档目录。


## 第 166 批归档 + 第 167 批开启（2026-12-07）

`open-record-detail-from-stats` 移入
`openspec/changes/archive/2026-12-07-open-record-detail-from-stats/`。
**2 条 MODIFIED（原位整块替换）+ 2 条 ADDED / 9 个 Scenario** 合入 3 个主 spec，
章节 `## 第 166 批归档合并`；`check_archive_state.py` 新增 2j 断言、
ARCHIVED_20261207 增至 6 个、活跃白名单换为第 167 批。
真机**未做组级确认**：只确认「分类流水 → 交易详情」通路成立，
其余 8 项留白。

使用者随即发现：**从分类流水点进详情后按返回，直接回统计页，不回分类列表**。
根因两层：① `StatsDrillSheet` 是 `ModalBottomSheet`、不在 NavHost 返回栈里
（第 69 批「页内 sheet 唯一落点 / MUST NOT 跳明细 Tab」）；② 点行时
`onDismiss()` → `vm.closeDrill()` 把 `drillCategoryId` / `drillRows` 清空
（第 125 批口径）。顶层 `RecordDetailHost` 关闭只置 `detailRecordId = null`，
NavHost 一直停在 `stats`，所以回统计页是对的——缺的是「列表」这一层路由。

按使用者拍板第 167 批：`StatsViewModel` 提升到 Activity 作用域，
新增 NavHost 路由 `stats-category-drill`（不在 `MAIN_ROUTES`，底部 Tab 与
中央记账按钮自动隐藏），删掉统计页 `ModalBottomSheet` 壳改独立全屏页，
点行 MUST NOT `closeDrill()`，返回栈变 `统计 → 分类流水 → 详情`。
计划 `v0.2.143`，零改表（DB 16）。


## 第 167 批（2026-12-07，v0.2.143）：分类流水改独立导航页

使用者真机发现：从统计页分类流水的交易详情按返回，**直接回统计页、
不回分类列表**。根因两层 —— ① `StatsDrillSheet` 是 `ModalBottomSheet`、
不在 NavHost 返回栈（第 69 批「页内 sheet 唯一落点」）；② 点行时
`onDismiss()` → `vm.closeDrill()` 清空 `drillCategoryId` / `drillRows`
（第 125 批口径）。顶层 `RecordDetailHost` 关闭只置 `detailRecordId = null`，
NavHost 一直停在 `stats`，所以回统计页并非详情页做错，缺的是「列表」这一层路由。

**按使用者 5 项拍板**：① `StatsViewModel` 提升到 Activity 作用域
（`statsVm`，与 `composable("stats")` / `composable("stats-category-drill")`
共享同一实例，两条 `LIMIT 100` SQL 零改动）；② 新路由不在 `MAIN_ROUTES`，
底部 4 Tab 与中央记账按钮自动隐藏；③ 点行 MUST NOT `closeDrill()`，
返回列表仍在；④ 先归档第 166 批再写第 167 批四件套；⑤ 出 `v0.2.143`。
特别指令「写完四件套之后直接继续后续任务，不用停下来」——本批跳过过目门禁，
连续执行到出包与回填。

**实现**：新建 `ui/stats/StatsDrillScreen.kt`（独立页 +
`DrillRecordRow` **整块搬入、函数体 0 行改动**），删 `DrillDownDialog.kt`；
`StatsScreen` 改接收 `vm` / `onOpenDrill`、删内部 VM 与 sheet 挂载；
`LedgerApp` 提升 `statsVm`、新增路由。
返回栈由 `RecordDetailHost`（LIFO 优先）→ 独立页 `BackHandler` →
NavHost pop 三层承担，`RecordDetailHost` / `RecordDetailPage.kt` **零改动**。

**契约整体翻转 12 处**：`check_stats_merge.py` §5/§9b、
`check_modal_sheet_dismiss.py` 调用点 `>=2`→`>=1` 并加统计页反面、
`check_record_detail_entry.py` 读取路径改到新文件、
`check_archive_state.py` 新增 2k、新增 `check_stats_drill_page.py` 挂双 workflow、
3 份 delta（1 REMOVED + 4 ADDED/MODIFIED）、双 workflow。
第 165 批通用契约**不废**，适用范围收窄为账户选择器；
主 spec 按流程归档轮才合入，本轮仍是第 165/166 批原文。

**校验**：合并提交 `205cb2e` 首轮 CI `48005752841` 真编译失败
（`CategoryShareCard` 漏传 `onOpenDrill`），`fbfb511` 修复后
`48006351334` 静态 / 单测 / Debug APK / Release lintVital 四步全绿；
release `48006969461` 全绿、坚果云上传 success。
包 `offline-ledger-v0.2.143-release-fbfb5116.apk`，3,821,788 B，
SHA256 `b42b7456474269ff9c9bc86f52ebc2426b99cfbba7685f69a3443122e5e3286d`。
**零改表（DB 16），从 `v0.2.142` 可直接覆盖安装**；从 `v0.2.134`（DB 14）
跳装仍会开库失败。包仍 debug 密钥签名，勿对外分发。

第 166 批归档时**未做组级确认**（只确认「分类流水 → 交易详情」通路成立），
真机 8 项 + 第 166 批另 8 项全部留白。`stats-category-drill-as-page`
尚未归档，验完说「可以归档」再合 3 份 delta 并移入归档目录。


## 第 167 批真机回归修正（2026-12-07，v0.2.144）

使用者装 `v0.2.143` 后发现：统计分类独立流水页 → 交易详情 → 编辑 → 返回，
列表**仍是旧信息**，要退回统计卡片重新点扇区才更新；独立页也没有下拉刷新。

根因：`drillRows` 是 `openSliceRows()` 的一次性快照，`refreshTick` 变化只让
`StatsScreen` 的 `LaunchedEffect` 调 `reload()` 重算聚合，不查列表；
且切到独立页时 `stats` destination 的 composition 被 dispose，
那个 `LaunchedEffect` 在独立页期间并不存活。

修法（`design §10`）：`StatsUiState` 增 `drillIsRoot`；
`reload()` 在 `s.copy(...)` 之后**同一 coroutine 串行**调
`private suspend fun reloadDrillRows()`（另起 `viewModelScope` 会被旧
`drillRows` 竞态覆盖），按大类/小类选原两条 `LIMIT 100` SQL，
写回前校验 `drillCategoryId` 防列表复活。
独立页接 `refreshTick` + `LaunchedEffect` 自动刷新，
并加官方 `PullToRefreshBox` 下拉手势，`isRefreshing` 直接绑
`state.loading` 单一真相。`check_stats_drill_page.py` 扩展正反锚点，
不新建脚本、不动双 workflow。版本 `0.2.144`，零改表（DB 16），
从 `v0.2.143` 可直接覆盖安装。

`RecordDetailHost` / `RecordDetailPage.kt` / `RecordEditorDialog` /
两条下钻 SQL / `DrillRow` 投影 / 6 条聚合 SQL 全部零改动。
已知边界：编辑后某行不再属于当前分类/周期/币种时会从列表消失，
这是 SQL 唯一口径的正确结果，不做「保留旧行」兜底。


**`v0.2.144` 发版留痕**：实现 `f2049aa`，push CI `48016642834`
四步全绿（Kotlin 真编译通过）；release `48017899035` 全绿、
坚果云上传 success。包 `offline-ledger-v0.2.144-release-f2049aae.apk`，
3,821,788 B，SHA256
`3a47091eccf50994482b20a42944d1df492926bc362bd93296ff16191f20b688`。
零改表（DB 16），从 `v0.2.143` 可直接覆盖安装。
真机复验 2 项留白，`stats-category-drill-as-page` 仍未归档。


## 第 167 批真机回归修正 · `v0.2.145`（2026-12-07）：未分类扇区空列表

使用者真机发现统计页「未分类」扇区点进去看不到流水，但库里确有一条
`categoryId IS NULL` 的支出。根因是同一概念有四套表示：
存储层 `Long? = null` → `CategoryTotalRow.categoryId: Long` 非空投影被 Room
`Cursor.getLong()` 隐式兜成 `0` → `ChartSlice.id` 收到 `0L` →
下钻 SQL 写死 `WHERE r.categoryId = :categoryId` 查 `= 0` 永远 0 行。
`DonutChart` 的 `if (cid != null)` 分支因此从未被触发，
`StatsViewModel` / `ShareSlicePolicy` 还各有一处主动写的 `?: 0L` 哨兵。

使用者问「从架构和技术角度，为了避免架构腐化应该选哪种方案」，
明确改选**边界归一化 + 显式三态**，否决「引入 `UncategorizedPolicy.ID = 0L`」
的哨兵快速修 —— 后者等于把框架隐式行为升格成正式契约，
以后每个新消费方都得记得特判 0，正是第 128/164/165 批同型复发路径。

**落地**：`core/CategoryRef.fromRowId()` 作为唯一消解点（纯 JVM）；
`StatsViewModel` 用 `toCategorySums()` / `toCategorySumMap()` 把全部聚合行
在 DAO → VM 边界统一转成 `Long?` 键；`ChartData.netSlices` 与
`ShareSlicePolicy.incomeDeductions` 改 `Map<Long?, Long>`；
`ui/stats/DrillTarget` 密封三态 `None` / `Category(id)` / `Uncategorized`
替换一字段两义的 `drillCategoryId: Long?`；两条下钻 SQL 加 `IS NULL` 分支；
`openAt` 不再吞掉 null；明细行 `?: "转账"` → `?: "未分类"`。
统计数字逐项不变（修前 0/0 能命中抵扣，修后 null/null 同样命中）。
6 条收支聚合 SQL / `StatRules` / `SettlementNet` / `CostNet` /
第 161 批收支维度 / 返回栈与刷新机制 / 表结构（DB 16）全部零改动。

`v0.2.144` 的「验证了，有刷新，未发现问题」按**组级确认**回填（非逐条点验）。
第 167 批（含 `v0.2.143` / `v0.2.144` / `v0.2.145`）**仍未归档**，
验完说「可以归档」再合 3 份 delta 并移入归档目录，
届时会同步处理第 165 批通用契约与 2i 断言的收窄。


**`v0.2.145` 发版留痕**：实现 `0b0724d` 一轮通过（无 CI 修复），
push CI `48042516811` 四步全绿（Kotlin 真编译）、
release `48043727079` 全绿且坚果云上传 success。
包 `offline-ledger-v0.2.145-release-0b0724df.apk`，3,821,792 B，
SHA256 `478f51db150c6bcfe28f36fee6a51e35fe37610b2a1f57830e5772ffab4d4546`。
零改表（DB 16），从 `v0.2.144` 可直接覆盖安装；
从 `v0.2.134`（DB 14）跳装仍会开库失败。包仍 debug 密钥签名，勿对外分发。
真机 3 项（未分类可见 / 编辑后仍在 / 有分类下钻零回归）留白。


## 第 167 批归档（2026-12-08）：分类流水独立页 + 刷新 + 未分类可点开

使用者 `v0.2.145` 真机「验证了，没发现问题」+「可以归档」后，
`stats-category-drill-as-page` 移入
`openspec/changes/archive/2026-12-07-stats-category-drill-as-page/`，
成为 2026-12-07 第 7 个归档 change。

**合并口径**（7 ADDED / 3 MODIFIED / 1 REMOVED → 3 个主 spec）：
`category-stats` 2 ADDED + 2 MODIFIED + 1 REMOVED（页内 sheet 那条整块删除）、
`reporting-ui` 3 ADDED + 1 MODIFIED（模态弹层契约收窄）、
`build-and-ci` 2 ADDED。两条「三级下钻路径」「下钻明细复用组合筛选且不全量加载」
是连续第二次 MODIFIED，按「先归档第 166 批再写第 167 批」顺序落地，
未叠加未合并 delta。

**第 165 批通用契约同步收窄**：统计页分类下钻已改独立导航页，
不再属于「全仓模态 `ModalBottomSheet` MUST 跳过半屏态」适用范围；
`reporting-ui` 第 165 批章节两个 Scenario 改列为历史留痕，
当前唯一模态调用点为 `AccountSelectSheet.kt`，
`check_modal_sheet_dismiss.py` 数量断言 `>= 1` 但遍历式逐个断言结构保留。
这是刚归档就收窄口径，按实际行为登记，不包装成「顺带优化」。

**`v0.2.145` 架构口径修正随归档保留**：使用者问「从架构和技术角度避免腐化
应该选哪种」，明确改选「边界归一化 + 显式三态」，否决把 Room 隐式兜底的 `0`
升格成 `UncategorizedPolicy.ID` 常量。设计 §11 根因分析、
§11.6「类型变更要整条链一起翻」勘误、3 个纯 JVM 单测、
`check_uncategorized_drill.py` 反面拦 0 哨兵，全部随归档目录保留。

真机按**组级确认**回填（非逐条点验）；第 166 批另 8 项、第 167 批原 8 项仍留白。
归档后活跃 change 仅 3 个，12-07 归档目录 7 个。
`check_archive_state.py` 白名单移除、新增 2k「主 spec MUST 已合入第 167 批」10 条锚点、
2i 由「页内 sheet 补充」翻成「REMOVED 不残留 + 收窄附注」。
本轮不出包、不升版本，坚果云最新仍是 `v0.2.145`。

## 第 168 批（v0.2.146）流水列表公共化 / 分页 / 账户与账单周期独立页

使用者一段时间真机后提 5 条易用性问题，核查确认是同一架构缺口：
流水列表能力散在 4 处、两套 DAO 投影（`RecordRow` / `DrillRow`）、
两套渲染（`RecordRowCard` / `DrillRecordRow`）、只有明细 Tab 有分页。

本批抽 `RecordListRow` + `RecordListRowCard(showDate)` 单一渲染出口，
**不合并两套 DAO 投影**（边界处 `toListRow()` 一次性转换，与第 167 批
边界归一化同构）；收口统计独立页、账户内嵌 10 条、账户全量独立页、
账单周期某期明细页，明细 Tab 零改动（二期迁移登记）。
两条下钻 SQL 加 `OFFSET :offset` + `COUNT(*)`，页脚「第 x/y 页 · 共 N 条」；
环图 / 中心合计 / 两套 `checkTotals` 仍走全量聚合 SQL，零改动。
账户「查看全部」改 `account-records/{id}` 独立页，MUST NOT 再
`filterByAccount` / `navigate("detail")`；账单周期整期卡可点，
逐笔集合来自 `load()` 已按 `period.contains` 精筛的 `detailIds`，
MUST NOT 按自然月区间重算。

零改表（DB 16），`v0.2.146` 从 `v0.2.145` 可直接覆盖安装。
push CI `48228252317`、release `48228920779` 全绿，坚果云上传未跳过，
APK 3,838,172 B / SHA256 `40627d6b15851815b639b029704d35484950adebc596f4ce01b21e03610007b5`。
真机 8 项留白，第 168 批仍未归档；第 169 批（改表 16→17，账户期初余额起算日）
单独出 `v0.2.147`，装前 MUST 导出备份、卸载重装再导入。

## 第 169 批（v0.2.147）发版留痕 + 第 168 批真机回归

`v0.2.147` 已发出：push CI `48231438784` 四步全绿，第一次 release
`48240841494` 在「创建 tag 并发布 Release」步骤失败（tag 未建、坚果云 skipped），
修好 `release.yml` 安装提示模板后重跑 `48242247505` 全绿。
APK `offline-ledger-v0.2.147-release-e2177320.apk` 3,838,176 B /
SHA256 `4862e0f05c4827f83a6d67118e4ebe6afd72018d142e1d46edfe5d26f4165363`，
坚果云已上传。改表 DB 16→17，装前 MUST 导出加密备份、卸载重装再导入。

**第 168 批真机反馈（组级，非逐条）**：账户页跳转的流水有分页，
统计页跳转的流水底部没有分页跳转。根因不是 COUNT / OFFSET 失效，
而是 `StatsDrillScreen` 的 `LazyColumn` 在 `Column` 里漏了
`Modifier.weight(1f)`，吃满剩余高度把 `RecordListFooter` 挤出屏幕；
另两个独立页都带 weight，故三处表现不一致。已补 weight、翻页回顶，
并在 `check_stats_drill_page.py` / `check_record_list_pages.py` 加断言锁死。
纯 UI 修正、零改表，两批真机项仍按组级确认留白，修正待新包重验。

使用者另提「一屏约 10 条、滑动时要盯着防止划过头」的滚动定位体验问题，
属交互选型，先给方案待确认，未擅自改口径。

## 第 168 批真机回归修正发版（v0.2.148）

`v0.2.148` 已发出：版本 commit `ae6036a`，push CI
`48269602924` 四步全绿；release `48270819173` 静态 / 单测 / R8 /
签名核对 / 建 tag / 坚果云上传全 success，一次通过。
APK `offline-ledger-v0.2.148-release-ae6036a9.apk` 3,838,172 B /
SHA256 `ed8486d5ce20a5e4db273d092715b5cba073a128710d2ce9726cceb8cf992b4d`。
零改表（DB 17），从 `v0.2.147` 可直接覆盖安装。

**重要订正**：`v0.2.147` 的 APK 不含统计分类流水页的分页页脚修复
（修复代码 `d7ebc57` 在该包发出之后才提交），要重验分页必须装
`v0.2.148`。两处 `tasks.md` 已同步订正。

滚动定位方案（吸顶 / 位置浮标 / 快速滚动条 / 回到顶部按钮）经使用者
评估后全部撤下，不引入新组件、新依赖、新口径。第 168 批 8.2 与
第 169 批 5.1~5.6 真机项仍留白，等组级确认后才归档。


## 第 170 批（v0.2.149）：中行流水导入与期初余额自动前移（零改表）

- 起因：账户从某天起记账填了期初余额与起算日，后来补录更早的中行流水；
  直接导入会把已含在期初快照里的交易再算一遍，账单对不上。
- 范围：新增纯 JVM `BocStatementCodec`（12 列按列名定位 / 跳重复表头与 END /
  金额恒正由「交易后余额」链判方向 / 页眉借方·贷方发生数与行数交叉校验）、
  设置页「导入中行流水」入口与预览、`LedgerRepository.importBocStatement` 单事务写路径。
- 公式：`B₀ = B − Δ_R`，新起算日 = 导入区间最早交易日；预览第三道自检要求
  `B₀` 等于首行反推的交易前余额，不一致整批拒。导入后账面余额逐分不变。
- 边界：`initialBalanceDate` 仍纯标注、不进 `LedgerEngine` / 统计 SQL；DB 仍 17、
  `Migrations.ALL` 仍空；加密备份 / 全量 CSV 格式语义零改动；零新增依赖、零 `INTERNET`；
  查看密码与加密 PDF 原文不进 App，解密与转文本由使用者在本机离线完成。
- 归档：本批实施前先归档 `add-account-initial-balance-date`（4 份 delta 合并回 specs），
  change `add-boc-statement-import` 仍进行中。
- 真机未验：见 `docs/真机验收待确认清单.md` 第 170 批 6 项；CI 全绿不替代真机观感。

### 第 170 批实测（v0.2.149）

代码 `2581fa1433cae26ab25aedfb80b29f3680a6034c` / push CI `48480217200` success /
release `48484868632` success（R8 / 签名核对 / tag `v0.2.149` / 坚果云 `nsfalse`）。
包 `offline-ledger-v0.2.149-release-2581fa14.apk` 3,854,560 B，
SHA256 `e6b55bda7b0fd676c9c6c39e97a2766b223fbbd9ea3b2f73ba7dac8084a1b84b`。
按该 commit sha 逐文件比对 tree `3546189fd83cbe31d24a9af3f5558e8c243050e9`、
1081 个 blob 全部一致。零改表，从 `v0.2.147` 及之后可覆盖安装。
**真机未验**：`docs/真机验收待确认清单.md` 第 170 批 6 项仍留 `[ ]`，CI 全绿不替代。


### 第 171 批：中行多页倒序解析修正 + 内部转账自动配对（v0.2.150）

- 触发：真实两页流水为**倒序（新→旧）+ 逐页页眉汇总**，样例预览是单页单行正序；
  真实「对方卡号/账号」非空（样例全 0 只是样例图脱敏）。v0.2.149 会把合法整年流水整批拒。
- 修正 1：`BocStatementCodec` 判序后对数据行**稳定反转**（同日同秒并列行保序）、
  页眉 `findAll` 逐页求和（15+1=16）、首行方向改用**逐页借贷汇总反推**（词表兜底，
  补「结息 / 报销 / 利息 / 代发」）。数学订正：`b_n − b_1 = Σ_{i=2..n} diff_i`
  是望远镜恒等式，与首行方向无关，故「第二行余额差反推首行」不成立。
- 对齐 A（使用者拍板一起做）：新增纯 JVM `BocTransferMatcher` + 设置页「识别内部转账」独立入口，
  扫描全库 BOC 普通收支、跨文件跨年份找对；强命中（两笔都在库 + 金额分相同 +
  方向相反 + 日期差 ≤1 天 + 账户不同 + 币种一致 + 对方卡号尾 4 命中 + 窗口唯一）自动配，
  其余逐对人工确认；**只导一个账户只提示「缺对手流水 N 笔」，不配、不改写、不删**。
- 写库：`pairBocTransfers` 单事务 `existing.copy` 改 TRANSFER + 另一侧 `toTrash` + 末尾一次重算；
  MUST NOT 触碰期初 / 起算日 / 对账锚点。BOC 去重改 `records UNION ALL trash`（零改表）。
- 重叠：预览显示「本批区间 / 当前起算日 / 是否重叠」，App 保持整批拒，
  裁剪与页眉重算仍在本机转换脚本 `--until` 侧。
- 边界不变：DB 仍 17、`Migrations.ALL` 仍空、加密备份 / 全量 CSV 格式语义零改动、
  `importBocStatement` 仍只写 EXPENSE/INCOME、零新增依赖、零 `INTERNET`、密码不进 App。

### 第 171 批实测（v0.2.150）

代码 `70b6e0ed7eef8ccd515a12268138e32a0376dd84` / push CI `48539306805` success /
release `48540390643` success（R8 / 签名核对 / tag `v0.2.150` / 坚果云 `nsfalse`）。
首个实现 commit `850d8e4` 的 CI `48538315679` 因 2 个单测断言回归失败，修文案与用例后转绿。
包 `offline-ledger-v0.2.150-release-70b6e0ed.apk` 3,854,556 B，
SHA256 `bcdc81ae0c31cadee936e6bb76902366b04823ea56b43e040753188652a00783`。
按该 commit sha 逐文件比对 tree `9a8fcdc3c465fba9cb235aeaa96ea77ed200aba8`、
1084 个 blob 全部一致。零改表，与历次包同签名可覆盖安装。
**真机未验**：`docs/真机验收待确认清单.md` 第 171 批 7 项仍留 `[ ]`，CI 全绿不替代。
change `add-boc-statement-import` 仍进行中，真机组级确认后才归档。


## 第 172 批（v0.2.151）：账单周期金额构成分解与银行应还额差额归因（零改表）

- 起因：使用者发现信用卡按账单周期查看的金额与银行「本期应还金额」对不上，
  逐笔比对却不缺流水，且记录太多无法手工一笔笔加总。
- 核查结论：不是缺记录，是两个量本就不同 + App 只给了一个压扁的 `¥X`。
  银行应还额是账户结算量（含上期结转 / 还款 / 利息年费手续费），
  App 账单周期金额是 `Σ amountCents + 分期摊入` 的本期消费合计；
  静态契约此前只锁「排除 TRANSFER」「不过滤 excludeFromStats」「分期摊入/剔除」，
  没有一条守卫符号方向或分解可核对，差额在 CI 里永远不会暴露。
- 范围：新增纯 JVM `core/billing/BillingAmountBreakdown.kt`（分解器 + 差额归因器）；
  `BillingHistoryRow` 增带只读 `breakdown`；`BillingPeriodRecordsScreen` 顶部
  可展开「金额构成」诊断卡（分解行可点开看 id）、「填入银行本期应还额」临时输入、
  Δ 与「可能」成因候选；新增 `BillingBreakdownTest` 与
  `scripts/check_billing_breakdown.py`（挂双 workflow、白名单登记第 172 批）。
- 硬边界：不改 `sumOf` 金额口径 / 唯一统计口径 / 24 期卡片 / 公共列表组件 / 分页 /
  明细 Tab / 周期生成 / 日切 / 时间线 / 表结构（DB 17）/ 备份与 CSV / 余额算法；
  银行应还额只存页面内 `remember` 临时状态，MUST NOT 落盘、MUST NOT 写账本；
  候选措辞恒为「可能」，首屏明说「本页只读，不改账本；银行应还额与账单周期消费合计不是同一个量」；
  零新增依赖、零 `INTERNET`。
- 归属：新开 change `add-billing-amount-breakdown`（第 168 批已发版收口、
  主题不同、产物独立），不并入任何活跃 change。
- 真机未验：见 `docs/真机验收待确认清单.md` 第 172 批 6 项；CI 全绿不替代真机观感。

### 第 172 批实测（v0.2.151）

代码 `2f468d5d1bcdcecc04069b15f42c475fadf4cad9` / push CI `49830586206` success /
release `49831881574` success（静态 / 单测 / R8 / 签名核对 / 建 tag `v0.2.151` /
Release 附件 / 坚果云上传步骤 success，metrics `nsfalse`）。
首个实现 commit `5c02c6c` 的 CI `49829874579` 因 Kotlin 编译错误
（`BillingBreakdown.detailIds` 里未加限定地引用 `KEY_INSTALLMENT`）失败，
改为 `BillingAmountBreakdown.KEY_INSTALLMENT` 后转绿，无业务口径改动。
包 `offline-ledger-v0.2.151-release-2f468d5d.apk` **3,870,940 B**，
SHA256 `0eb47fd7e87fc87b74a48eae23a107554831c30d1db6f46e879dbea2610ccc3f`；
坚果云 `/my-apps/offline-ledger-releases/` 下同名文件。
零改表，从 `v0.2.150` 可直接覆盖安装；⚠️ 仍停留在 v0.2.134（DB 14）勿直接跳装。
**真机未验**：`docs/真机验收待确认清单.md` 第 172 批 6 项仍留 `[ ]`，CI 全绿不替代。
change `add-billing-amount-breakdown` 仍进行中，真机组级确认后才归档。


## 第 173 批（v0.2.152）：按账单周期查看导出本期核对 CSV（零改表）

- 起因：使用者进一步收紧症状边界——**资产页全额余额与信用卡欠款对得上、
  逐笔流水也与银行对得上**，银行的「按账单周期查看」给的是**实际对应期应还**，
  只有 App 的「按账单周期查看」对不上。第 172 批的分解+归因只把数字摊开，
  没把 App 侧判定依据带出手机，沙盒侧无法用真实数据复算。
- 范围：新增纯 JVM `core/billing/BillingPeriodExportCodec.kt`（唯一编码出口，
  UTF-8 BOM / 元两位小数 / `currencyCode` 列 / 4 类 section）；
  `BillingPeriodRecordsScreen` 诊断卡内加「导出本期核对 CSV」，
  `CreateDocument("text/csv")` + SAF 写使用者自选位置，ASCII 名
  `offline-ledger-billing-<YYYYMM>.csv`，只导当前查看的这一期；
  `BillingBreakdown` 增带 `currencyByRecordId`（纯数据字段）；
  `BillingHistoryState` 增带 `accountId` / `installmentPlans`（load 已按账户过滤）；
  新增 `BillingPeriodExportCodecTest` 与 `scripts/check_billing_period_export.py`
  （挂双 workflow、白名单登记第 173 批）。
- 导出内容：本期元信息（区间/粗筛起点/日切/规则/还款日/过渡期，每行重复）、
  逐笔全字段 + `rowKind` 四集合归期标记（IN_PERIOD / SHIFTED_NEXT /
  EXCLUDED_INSTALLMENT / TRANSFER_EXCLUDED）、分期摊入逐期、金额构成分解行、
  汇总（¥X / 分期 / 银行应还额与 Δ 若填 / 分解恒等式 / 币种构成 / 导出时刻）。
- 硬边界：不改 `Σ amountCents + 分期摊入` 与唯一统计口径 / 24 期卡片 /
  `BillingCycle` 周期生成与时间线 / 第 172 批诊断卡行为 / 公共列表组件 /
  明细 Tab / 表结构（DB 17）/ 加密备份 / 全量 CSV 包 8 表口径 /
  `CsvCodec.HEADER` 16 列；导出只读、MUST NOT 写账本；
  银行应还额仅主动导出时随文件带出，仍不落盘；零新增依赖 / 权限 / `INTERNET`。
- 归属：新开 change `add-billing-period-export`（第 172 批已发版收口、
  产物独立），不并入。
- **本批不改口径、不预设结论**：真实数据到手后由会话侧对照银行账单复算，
  再判定是「修 bug 恢复原本行为」还是「应显示实际对应期应还，需另建 change」。
- 真机未验：见 `docs/真机验收待确认清单.md` 第 173 批 6 项；CI 全绿不替代真机观感。


## 第 174 批（v0.2.153）：诊断卡表格化 + 本期消费净额（简化口径，零改表）

- **根因结论（使用者手工核算，MUST NOT 据此改口径）**：还上一期账单时转入金额转多了，
  银行把多出的部分在转入当天直接归还了本期已出账单，于是银行「按账单周期查看」的金额变小。
  属银行侧结算行为（还款溢缴冲减本期已出账单），App 把还款 TRANSFER 排除在账单周期之外本身没错。
  使用者明确「这种复杂场景暂时不考虑，实现太复杂了」；`¥X` 口径、周期生成、时间线、日切、
  余额算法、唯一统计口径全部零改动。第 172/173 批诊断与取证通道保留有效。
- 范围：`BillingBreakdown` 增带纯 JVM 只读派生 `netConsumptionCents`
  （`支出实付 − (收入+退款) + 分期摊入` ≡ `¥X − 2×(收入+退款) − 其它`）；
  `BillingPeriodRecordsScreen` 诊断卡分解行由连续文本改为自绘 4 列表格
  （项目 / 金额 / 笔数 / 计入），新增「本期消费净额（含分期摊入）」与简化口径说明；
  新增 `BillingNetSummaryTest` 与 `scripts/check_billing_net_summary.py`（挂双 workflow、
  白名单登记第 174 批）。
- 命名：银行那一栏也叫「本期应还金额」（整期结算量），新数字 MUST 显式区分
  （活文档 §7.110 / §7.164 一词两义坑），并明说「不含上期应还 / 已还 / 利息年费手续费」。
  `INCOME` 返红包与 `SETTLEMENT` 退款在银行侧同为冲减项，一起减。
- 硬边界：新数字是展示用第三个只读量，MUST NOT 进统计 SQL / `LedgerEngine` /
  备份 DTO / `CsvCodec` 16 列 / 全量 CSV 包 / 第 173 批核对 CSV 结构；
  不改导出 4 类 section 与固定表头；自绘 `Row` + `weight` 零新增依赖 / 权限 / `INTERNET`；
  诊断行 Neutral 色 +「仅诊断」、行点击沿用 `focusKey`；DB 仍 17、同签名可直接覆盖安装。
- 归属：新开 change `add-billing-net-summary`（第 172/173 批均已发版收口）。
- 真机未验：见 `docs/真机验收待确认清单.md` 第 174 批 4 项；CI 全绿不替代真机观感。

### 第 174 批实测（v0.2.153）

代码 `a767412b88127d2176792fe1507d34f78e17b28f` / push CI `49968837678` success /
release `49969803616` success（静态 / 单测 / R8 / 签名核对 / 建 tag `v0.2.153` /
Release 附件 / 坚果云上传步骤 success，metrics `nsfalse`）。本批一次转绿，无修正 commit。
包 `offline-ledger-v0.2.153-release-a767412b.apk` **3,870,940 B**，
SHA256 `e197db9eeca09db1527a236e296959752ef85503d3424e66b36ef91579086276`；
坚果云 `/my-apps/offline-ledger-releases/` 下同名文件。
零改表，从 `v0.2.152` 可直接覆盖安装；⚠️ 仍停留在 v0.2.134（DB 14）勿直接跳装。
**真机未验**：`docs/真机验收待确认清单.md` 第 174 批 4 项仍留 `[ ]`，CI 全绿不替代。
change `add-billing-net-summary` 仍进行中，真机组级确认后才归档。


## 第 175 批（v0.2.154）：收款方候选最近使用倒序 + 可手工隐藏（零改表）

- **反馈与根因**：记一笔收款方下面默认出来的「记忆信息」有些是很久之前的、甚至商家关门了。
  核查：候选 = 全历史 `DISTINCT counterparty` + `ORDER BY counterparty ASC LIMIT 20`
  → UI `take(QUICK_COUNT=4)`；联想同样按名称字母序。无时间条件、无频次/最近使用排序、
  无淘汰/归档/停用概念、无账户/类型范围。`_counterparties` 名叫「常用」，实为字母序前 20。
  第 60 批撤掉的 30 天频次排序只管账户 quickOrder，收款方没有对应显式排序页。
- 使用者「按推荐来」= **按最近一次使用时间倒序 + 可手工隐藏、不做时间窗**。
- 范围：两条 DAO 候选改 `GROUP BY counterparty ORDER BY MAX(timestamp) DESC, counterparty ASC`
  （保留 `LIMIT 20`/`LIMIT 10` 与 `LIKE`，**无新增 DAO 方法**）；
  新增纯 JVM `core/CounterpartyCandidates.applyHidden` 唯一保序过滤出口；
  `LedgerPrefs.hiddenCounterparties: Set<String>`（getStringSet + copy）；
  ViewModel 增隐藏/恢复/刷新、`load`/`setCounterparty` 两条流都过滤、`save()` 成功后刷新常用；
  `CounterpartySuggestionRow` 改 `combinedClickable`（点击填入 / 长按弹 `AlertDialog`
  确认隐藏并同框列出已隐藏名单可点恢复）。
- **硬边界**：隐藏名单只存 SharedPreferences，MUST NOT 进 Room / 备份 DTO / CSV / Migration、
  MUST NOT 触发余额重算、MUST NOT 删改任何历史流水（仍可手动完整输入并保存）；
  不做时间窗淘汰（会让「偶尔一年去一次的店」也消失）；不改 `CounterpartyNormalizer` /
  别名表 /「收款方清理」/ `inferCategoryId` 分类推断 / 筛选面板 `observeAllCounterparties`；
  联想条 40dp / 聚焦或有内容才出现 / `QUICK_COUNT = 4` / 转账态隐藏对方行 / 编辑态置顶零回归；
  DB 仍 17、零新增依赖 / 权限 / `INTERNET`、同签名可直接覆盖安装。
- **spec 同步**：`reporting-ui`「记一笔提供收款方与常用收款方补全」与
  `privacy-security`「交易对方字段不扩大数据外泄面」两条 MODIFIED
  （后者只把 `DISTINCT ... LIKE` 扩为 `GROUP BY / DISTINCT ... LIKE` 的本地去重聚合表述，
  零网络红线一字不放宽）；`build-and-ci` ADDED 静态契约 Requirement。
- 新脚本 `scripts/check_recent_counterparties.py` 挂双 workflow、纯 JVM 单测
  `CounterpartyCandidatesTest`、白名单登记第 175 批。
- 真机未验：见 `docs/真机验收待确认清单.md` 第 175 批 4 项；CI 全绿不替代真机观感。

### 第 175 批实测（v0.2.154）

代码 `030f5589552cfa14b4f89fb5dd688b24a0600dc1` / push CI `50323807273` success /
release `50325205231` success（静态 / 单测 / R8 / 签名核对 / 建 tag `v0.2.154` /
Release 附件 / 坚果云上传步骤 success，metrics `nsfalse`）。**一次转绿，无修正 commit**
（`combinedClickable` 在当前 Compose BOM 下为稳定 API，无需 OptIn）。
包 `offline-ledger-v0.2.154-release-030f5589.apk` **3,870,940 B**，
SHA256 `d00c311f2597b24223ce5cf10c0b4e04552b4a95e8de0dfc0bf73f14a3372722`；
坚果云 `/my-apps/offline-ledger-releases/` 下同名文件。
零改表，从 `v0.2.153` 可直接覆盖安装；⚠️ 仍停留在 v0.2.134（DB 14）勿直接跳装。
**真机未验**：`docs/真机验收待确认清单.md` 第 175 批 4 项仍留 `[ ]`，CI 全绿不替代。
change `add-recent-counterparty-candidates` 仍进行中，真机组级确认后才归档。

## 第 176 批（v0.2.155）：设置页操作结果反馈统一收口（零改表）

- **反馈与根因**：中行 29 行流水导入成功却「没有提示」；解析失败的十几行错误「塞进数据与备份页」。
  核查是同一处结构病：`BackupSettingsScreen` 为 `Column(.verticalScroll(...))`，
  页尾只有 `Text(state.message)` / `Text(state.error)` 两个长文本，落在滚动列表最底部；
  长错误还把页面撑长。20+ 个出口（中行 / 配对 / CSV / FF3 / 备份 / 自检 / 币种统一）共用此出口。
- 使用者「按推荐来」= 统一结果对话框 + 页内一行最近结果摘要，只收口设置页，新开 change
  `polish-import-result-feedback`（不并入仍进行中的 `add-boc-statement-import`）。
- 范围：UI 层派生 `SettingsResult` 只读展示态 + `LaunchedEffect(state.message, state.error)`，
  **零改 `message`/`error` 字段名与 20+ 写入点**；`AlertDialog` 成功「操作完成」/ 失败
  「账本未改动」，错误按换行拆全量 `details` 走 `LazyColumn(heightIn(max=200.dp))`；
  页内 `maxLines=1` 单行「最近结果」可点重开；关闭只置 `showResult=false`。
  新脚本 `scripts/check_import_result_feedback.py` 挂双 workflow，锁「结果态块内零写库」、
  「页尾不残留长错误」、「dismiss 不清状态」、「挂载行缩进一致」。
- **硬边界**：结果态只读，MUST NOT 写 Room / 进备份 / CSV / 快照 / 日志 / 通知；
  不动任何写库分支、解析器、期初公式、CSV/备份格式、4 Tab 与主导航；
  DB 仍 17、`Migrations.ALL` 仍空、零新增依赖 / 权限 / `INTERNET`、同签名可直接覆盖安装。
- **旧脚本适配**：`check_settings_tag_ia.py` 截断锚点改为优先新注释行、回退旧锚点
  （旧锚点消失后 `find` 返回 -1 会误判后面弹窗的裸 `Button(`）；
  `check_archive_state.py` 的 `CURRENT_ACTIVE` 登记本批为当期新建。
- **spec 同步**：`reporting-ui` ADDED 两条（统一结果对话框 / 单行最近结果摘要）、
  `build-and-ci` ADDED 静态契约、`privacy-security` ADDED 结果态只读；四件套 4 条
  Requirement / 9 Scenario 全留在 `changes/`，待真机组级确认后合并回 `specs/` 并归档。
- 真机未验：见 `docs/真机验收待确认清单.md` 第 176 批 6 项；CI 全绿不替代真机观感。

### 第 176 批实测（v0.2.155）

首个实现 commit `db47cc5e575601605504fc27be9e37244834ceea` 的 push CI `50604107312`
与误触发的 `release.yml` run `50604108375` 均 **failure**：挂载行缩进只有 2 空格，
YAML 块被拆断，整份 workflow 解析失败、无 jobs。修正 commit
`a2d2930a3b8685fa8358b96672520238d96bffb9` 补缩进 + 缩进一致性静态断言 →
push CI `50604280762` **success**（静态 67 个脚本 / 纯 JVM 单测 / Debug APK / Release lintVital）；
release `50604783345` **success**（静态 / 单测 / R8 / 签名核对 / 建 tag `v0.2.155` /
Release 附件 / 坚果云上传步骤 success，metrics `nsfalse`）。
包 `offline-ledger-v0.2.155-release-a2d2930a.apk` **3,870,940 B**，
SHA256 `d9e1bb7d68974e6d0eee793fc2b1794b6903801e997006f97c2090a1503509d4`；
mapping 制品 4,720,051 B、release 制品 3,312,103 B（actions zip 压缩后口径）；
坚果云 `/my-apps/offline-ledger-releases/` 下同名文件。
按 commit `a2d2930a3b` 用 Trees API 逐文件比对：远端 1124 个 blob 与本地工作副本
**全部一致**（本地唯一多出的 `__pycache__` pyc 已被 `.gitignore` 排除）。
零改表，从 `v0.2.154` 可直接覆盖安装；⚠️ 仍停留在 v0.2.134（DB 14）勿直接跳装。
**真机未验**：`docs/真机验收待确认清单.md` 第 176 批 6 项仍留 `[ ]`，CI 全绿不替代。
change `polish-import-result-feedback` 仍进行中，真机组级确认后才归档。

## 第 177 批（v0.2.156）：结果态从「粘性状态」改为「一次性事件」（零改表）

- **反馈与根因**：v0.2.155 真机「中行流水不能连续导入，必须退出去重新进数据与备份」。
  `LaunchedEffect(state.message, state.error)` 以字符串为 key、弹窗不清 `message`/`error`：
  连续两份同文案时第二次不重启（表现为无反应），而 `busy=true` 期间写入结果会被
  `!state.busy` 守卫吃掉；退出重进只是 composition 重建后把 VM 里的旧结果重放一遍。
- 范围：`state.busy` 纳入 key 兜住完成沿；`SettingsViewModel.consumeFeedback()` 唯一消费出口
  只清两个展示字符串；UI 消费后结果缓存在 composition 的 `result` 供单行摘要回看。
  **零改 20+ 个 message/error 写入点**、零改任何写库分支与解析 / 期初公式。
- `check_import_result_feedback.py` 加断言：消费出口存在、结果态块内调用、
  旧 `LaunchedEffect(state.message, state.error)` 写法 MUST NOT 回归；全量 67 脚本零失败。
- 活文档 §7.168 记通用规则：**同一句提示能否连续出现两次**，用来判断该用事件还是状态。
- 真机未验：见 `docs/真机验收待确认清单.md` 第 177 批 6 项；CI 全绿不替代真机观感。
### 第 177 批实测（v0.2.156）

代码 `fca9d92` / push CI success（静态 67 个脚本 / 纯 JVM 单测 / Debug APK / Release lintVital）；
release `50608718265` **success**（静态 / 单测 / R8 / 签名核对 / 建 tag `v0.2.156` /
Release 附件 / 坚果云上传步骤 success，metrics `nsfalse`），一次转绿无修正 commit。
包 `offline-ledger-v0.2.156-release-fca9d925.apk` **3,887,324 B**，
SHA256 `30971d94164ee58b4921bf512e0ad7816eeae314c9cb89b778672ee75d7d62f4`；
mapping 制品 4,720,305 B、release 制品 3,313,769 B（actions zip 压缩后口径）；
坚果云 `/my-apps/offline-ledger-releases/` 下同名文件。
零改表，从 `v0.2.155` 可直接覆盖安装；⚠️ 仍停留在 v0.2.134（DB 14）勿直接跳装。
**真机未验**：`docs/真机验收待确认清单.md` 第 177 批 6 项仍留 `[ ]`，CI 全绿不替代。
change `polish-import-result-feedback` 仍进行中，真机组级确认后才归档。

## 第 178 批（v0.2.157）：中行导入判重只认稳定流水号 + 疑似匹配同方向（零改表）

- **反馈与根因**：导入 `2023.csv`（66 行）后账面比银行少 **181.00 元**、无任何报错。
  2023-01-05 01:11:35「网上支付」支出 181.00 与 19:08:52「POS退货」收入 181.00，
  账户 / 金额 / 日期 / 备注（渠道均「网上银行」）四元组完全相同、方向相反；
  `importBocStatement` 在同一事务内叠判 `countDuplicate`，把后写的退款静默 `skipped`。
  B₀ 仍按整份 Δ（36,199.97）前移，实际写入净变动只有 36,018.97 → 差 181.00 元。
  CSV（余额链 0 断点 / 逐页汇总一致）与解析器方向判定均正确，问题只在写入判重。
- 范围：`importBocStatement` 只以 `countByImportSourceAnywhere("BOC", sourceId)` 判幂等
  （`sourceId` 含日期时间 / 金额 / 余额 / 交易名称，天然区分一进一出）；
  `RecordDao.importCandidates` 加 `type: String` 与 `AND type = :type`、
  `findImportCandidates` 传 `row.type`，避免补导时同额反向记录误报候选、默认勾跳过；
  **普通 CSV 导入的 `countDuplicate` 口径不动**。
- `check_boc_duplicate_direction.py` 挂双 workflow，静态锁「BOC 写入体内无 countDuplicate /
  DAO 签名与 SQL 带 type / 通用导入口径仍在」；`BocStatementCodecTest` 加
  「同日同额同渠道一进一出」纯 JVM 用例；新 change `fix-boc-import-duplicate-direction`。
- 活文档 §7.169 记通用教训：**带稳定流水号的来源别叠四元组判重**；
  **自检算的是解析出的全部行、写入却按别的口径跳行时，自检全过也会账不平**。
- 真机未验：见 `docs/真机验收待确认清单.md` 第 178 批 6 项；CI 全绿不替代真机观感。
### 第 178 批实测（v0.2.157）

- 实现 `56fe402d66` 的 push CI `50611552427` **failure**（单元测试步骤）；
  初次修正 `cfe0b452` 的 `50612069011` 仍 **failure** ——
  根因是新单测把 JUnit4 的 `assertTrue` 写成 `(boolean, String)`，
  正确签名是 `(String message, boolean condition)`，属编译错误；
  另有一处「首行交易前余额」分值换算笔误（47,493.37 元应为 4,749,337 分）。
  修正 `a7a9c5a2e2d7c9989a89ab18f44f3c0cbc5408a8` → push CI `50612489690` **success**
  （静态 68 个脚本 / 纯 JVM 单测含新增用例 / Debug APK / Release lintVital）。
  已把「参数顺序 MUST NOT 写反」「分值断言」写进静态契约防回归，并记入活文档 §7.169。
- release `50613058408` **success**（静态 / 单测 / R8 / 签名核对 / 建 tag `v0.2.157` /
  Release 附件 / 坚果云上传步骤 success，metrics `nsfalse`）。
- 包 `offline-ledger-v0.2.157-release-a7a9c5a2.apk` **3,887,324 B**，
  SHA256 `53094625a62fe7943e4a136d37552429f94d09e8edfa3d10e5879d984f9c8d8f`；
  mapping 制品 4,720,200 B、release 制品 3,313,994 B（actions zip 压缩后口径）；
  坚果云 `/my-apps/offline-ledger-releases/` 下同名文件。
- 零改表（DB 仍 17），从 `v0.2.156` 可直接覆盖安装；⚠️ 仍停留在 v0.2.134（DB 14）勿直接跳装。
  **真机未验**：`docs/真机验收待确认清单.md` 第 178 批 6 项仍留 `[ ]`，CI 全绿不替代。
  change `fix-boc-import-duplicate-direction` 仍进行中，真机组级确认后才归档。

## 第 179 批（v0.2.158）：连续导入多年份的账户状态刷新（零改表）

- **反馈与根因**：用户澄清 v0.2.156 修的不是他报的「连续导入」——
  他指**同页内导完一年接着导下一年份**，必须退到设置页再进入。
  真机数值 `180219.53 − 83718.19 = 96501.34` 恰为 2025 批净变动 Δ，
  证明 DB 期初已前移到 98,543.38，而 `SettingsViewModel.accounts` 仍是 init 快照
  195,044.72：`confirmBocImport` 只发 `DataRefreshBus.notifyChanged()`，设置页未订阅。
  退出重进 → ViewModel 重建 → `loadAccounts()` 重拉，才是「重进就好了」的真相。
- 范围：`readBocPlan` / `buildBocPlan` 账户列表改每次 `accountDao.all()` 读当前库；
  `confirmBocImport` 成功分支同一次 `_state.update` 写回 `freshAccounts`；
  **不订阅全局刷新事件**（会冲掉进行中的 csvPlan / firefly / boc 预览态）。
- `check_boc_accounts_refresh.py` 挂双 workflow，静态锁「两个方法体含 accountDao.all()、
  不含 _state.value.accounts」「成功分支含 accounts = freshAccounts」及既有自检/事务锚点；
  新 change `fix-boc-continuous-year-import`。本批不新增纯 JVM 单测（需 instrumentation，
  以静态契约 + 数值验算 + 真机项覆盖，不假装已验）。
- 活文档 §7.170 记通用教训：**「退出重进就好」先怀疑只读快照与 DB 不一致**；
  **写库成功后本 ViewModel 自己的只读快照也要刷新**。
- 真机未验：见 `docs/真机验收待确认清单.md` 第 179 批 6 项；CI 全绿不替代真机观感。
### 第 179 批实测（v0.2.158）

代码 `093b71959e072eea5cf03b2f2bdea03729022701` / push CI `50617291817` **success**
（静态 69 个脚本 / 纯 JVM 单测 / Debug APK / Release lintVital），一次转绿无修正 commit；
release `50617895458` **success**（静态 / 单测 / R8 / 签名核对 / 建 tag `v0.2.158` /
Release 附件 / 坚果云上传步骤 success，metrics `nsfalse`）。
包 `offline-ledger-v0.2.158-release-093b7195.apk` **3,887,328 B**，
SHA256 `116075cdf75153839aacf25aa62450a5a151c7a4a88122d853d208cd6db00cd3`；
mapping 制品 4,720,463 B、release 制品 3,313,656 B（actions zip 压缩后口径）；
坚果云 `/my-apps/offline-ledger-releases/` 下同名文件。
零改表（DB 仍 17），从 `v0.2.157` 可直接覆盖安装；⚠️ 仍停留在 v0.2.134（DB 14）勿直接跳装。
**真机未验**：`docs/真机验收待确认清单.md` 第 179 批 6 项仍留 `[ ]`，CI 全绿不替代。
change `fix-boc-continuous-year-import` 仍进行中，真机组级确认后才归档。

## 第 180 批（v0.2.159）：明细写操作后刷新保持滚动位置（零改表）

- **反馈与根因**：筛选某账户全部记录逐笔编辑，保存一次列表回顶一次。
  非记录重排，是 `LaunchedEffect(refreshTick) { vm.bumpRevision() }` 写回
  `_filter` → `pagingData` 的 `flatMapLatest` 重建 Pager → 新 PagingSource
  从 offset=0 加载、`itemCount` 归 0 → `LazyListState` 被 clamp 回顶部。
  `getRefreshKey(anchorPosition)` 只在同一个 PagingSource 被 invalidate 时生效，
  换整条 Flow 走不到；既有 `backup-restore` Scenario「导入后不切月份」早已要求
  「滚动位置不因刷新被清空」，是规格承诺与实现口径不一致。
- 范围：`refreshTick` 与 `PullToRefreshBox.onRefresh` 统一改 `pagingItems.refresh()`；
  `DetailViewModel` 新增只读 `refreshCounterparties()` 承接联想候选刷新副作用，
  `bumpRevision()` 保留供其它入口；**不动** `_filter` / `RecordFilter`、`Pager` 配置、
  `RecordPagingSource`、`pagedFiltered` 排序、`listState` 作用域、`anchorMonth` 定位、
  编辑器与详情页事务、CSV / 备份格式、4 Tab 与主导航。
- `check_detail_scroll_on_write.py` 挂双 workflow，静态锁两个刷新块内
  「有 pagingItems.refresh() / 无 bumpRevision()」及锚点保持；
  新 change `fix-detail-list-scroll-on-write`。本批不新增纯 JVM 单测（需 instrumentation，
  以静态契约 + 真机组级项覆盖，不假装已验）。
- 活文档 §7.171 记通用教训：**别让刷新去动 Pager 的输入 Flow**；
  刷新 MUST 走官方 invalidation 才能让 `anchorPosition` 生效。
- 真机未验：见 `docs/真机验收待确认清单.md` 第 180 批 6 项；CI 全绿不替代真机观感。
### 第 180 批实测（v0.2.159）

代码 `c69b6ed4d459b9c4966046ebe04c70d83cdf048c` / push CI `50630438683` **success**
（静态 70 个脚本 / 纯 JVM 单测 / Debug APK / Release lintVital），一次转绿无修正 commit；
release `50630919357` **success**（静态 / 单测 / R8 / 签名核对 / 建 tag `v0.2.159` /
Release 附件 / 坚果云上传步骤 success，metrics `nsfalse`）。
包 `offline-ledger-v0.2.159-release-c69b6ed4.apk` **3,887,324 B**，
SHA256 `f2ffb86a17cd9802f0a864940f442e9e0bcd3c3685ede49843b5cb498c8ada34`；
mapping 制品 4,721,131 B、release 制品 3,313,478 B（actions zip 压缩后口径）；
坚果云 `/my-apps/offline-ledger-releases/` 下同名文件。
零改表（DB 仍 17），从 `v0.2.158` 可直接覆盖安装；⚠️ 仍停留在 v0.2.134（DB 14）勿直接跳装。
**真机未验**：`docs/真机验收待确认清单.md` 第 180 批 6 项仍留 `[ ]`，CI 全绿不替代。
change `fix-detail-list-scroll-on-write` 仍进行中，真机组级确认后才归档。

## 第 181 批（v0.2.160）：中行导入写入真实交易时间（零改表）

- **反馈与根因**：导入后时间全部变 12:00。CSV 与解析器都没丢时间——
  `BocStatementCodec` 已把 `HHmmss` 拼进 `sourceId` 供去重，但 `time` 未传到写库实体；
  `importBocStatement` 固定用 `RecurringSchedule.toEpochMilli(ld)`（`atTime(12, 0)`）。
  同日多笔排序退化为 `id DESC`，与第 99 批「按 timestamp 严格倒序」冲突。
- 范围（**使用者已恢复到导入前备份，明确不做存量补正**）：
  `BocStatement` 增与 rows 同序的 `timestamps: List<Long>`（`LocalDate.atTime` +
  `LedgerClock.zoneId`）；`BocImportPlan` 同序携带、`confirmBocImport` 用同一组
  `kept` 下标过滤；`importBocStatement` 写 `timestamps[index]` 并校验 size 一致否则整批拒；
  缺列给 notices 按 00:00、非法整批拒，MUST NOT 静默回落 12:00。
  **不动** 16 列 `CsvRow` 模板、`CsvCodec.HEADER`、`RecurringSchedule.toEpochMilli`、
  `pagedFiltered` 排序、`RecordRowCard` 渲染、`sourceId` 格式与去重口径、
  编辑器与详情页事务、CSV / 备份格式、4 Tab 与主导航。
- `check_boc_import_time.py` 挂双 workflow，静态锁「写入用 timestamps[index] /
  有 size 硬校验 / 无 toEpochMilli(ld)」及通用模板不动；`BocStatementCodecTest`
  补同日两笔时间还原 / 缺列 notices / 非法整批拒三个纯 JVM 用例。
  新 change `fix-boc-import-time-of-day`。
- 活文档 §7.172 记通用教训：**解析读了字段 ≠ 写库用了字段**；
  同序列表 MUST 同组下标过滤、时区走单一出口。
- 真机未验：见 `docs/真机验收待确认清单.md` 第 181 批 6 项；CI 全绿不替代真机观感。
### 第 181 批实测（v0.2.160）

代码 `297f3f845a0708bf6fc202d891a75ea3c1d42972` / push CI `50635871685` **success**
（静态 71 个脚本 / 纯 JVM 单测含三个新增时间用例 / Debug APK / Release lintVital），
一次转绿无修正 commit；release `50636522918` **success**（静态 / 单测 / R8 /
签名核对 / 建 tag `v0.2.160` / Release 附件 / 坚果云上传步骤 success，metrics `nsfalse`）。
包 `offline-ledger-v0.2.160-release-297f3f84.apk` **3,887,320 B**，
SHA256 `1e448b28641a8d0f1555c955ac06964b772217da15a944cc14010caa4c951f0f`；
mapping 制品 4,721,554 B、release 制品 3,314,568 B（actions zip 压缩后口径）；
坚果云 `/my-apps/offline-ledger-releases/` 下同名文件。
零改表（DB 仍 17），从 `v0.2.159` 可直接覆盖安装；⚠️ 仍停留在 v0.2.134（DB 14）勿直接跳装。
**真机未验**：`docs/真机验收待确认清单.md` 第 181 批 6 项仍留 `[ ]`，CI 全绿不替代。
change `fix-boc-import-time-of-day` 仍进行中，真机组级确认后才归档。

## 第 182 批（v0.2.161）：数据与备份页语义成组 + 筛选面板统一行壳（纯 UI 调优，零改表）

- **反馈与根因**：二级页 12 张行式卡每张尾部一条等权 1dp 线，四段语义看不出成组；
  筛选面板 `CompactField` 是 56dp 带外框 `OutlinedTextField`，`PickRow` / `ChipRow` /
  `DateRangeRow` 是 40dp 纯行且各自尾部再画细线，时间模式说明又夹在段与段之间。
- 范围（使用者拍板「按推荐来 / 接受 / 合一个 change，都是 ui 调优」）：
  `ListDivider` 加 `strong` 形态（默认 1dp / 0.10 一字不动），`SettingGroupCard` 加
  `boundary` 参数，数据页四段之间恰 3 条组界粗线、组内不再画线；
  `FilterSheet` 新增 `FilterRowShell` 单一行壳（52dp 标签列 + `heightIn(min=40.dp)`），
  文本输入改无外框 `BasicTextField`（无 `DecorationBox`、无 `contentPadding`），
  按「时间 / 条件 / 文本」三段组织、段界用 `strong`、月份说明收进时间快捷段块内。
  **不动** route / 入口数量与层级 / 4 Tab、筛选条件清单与 `activeCount` / `applyFilter` /
  `clearFilter` / 回填 / UTC 日期锚点、picker 与 `TagFilterSheet`、任何写库逻辑、
  CSV / 备份 / 快照格式、表结构（DB 仍 17）。
- `check_settings_group_dividers.py` 与 `check_filter_sheet_grid.py` 挂双 workflow，
  正/反面锁死分级与形态；`check_archive_state.py` 登记当期、`version_contract.py`
  与 `build.gradle.kts` 升 `0.2.161`；两份 delta 合并回 `specs/reporting-ui/` 与
  `specs/build-and-ci/`（1 份 MODIFIED 整块替换 + 3 条 ADDED）。新 change
  `polish-settings-grouping-and-filter-sheet`；活文档 §7.173 记通用教训。
- 真机未验：见 `docs/真机验收待确认清单.md` 第 182 批 6 项；CI 全绿不替代真机观感。

### 第 182 批实测（v0.2.161）

- 实现 `b0693e183ea2fc0726dd7b99608552714b415845` / push CI `50720508469` **success**
  （静态 72 个脚本含本批 2 个新契约 / 纯 JVM 单测 / Debug APK / Release lintVital），
  一次转绿无修正 commit
- release `50721192783` **success**：静态 / 单测 / R8 / 签名核对 / 建 tag `v0.2.161` /
  Release 附件 / 坚果云上传（metrics `nsfalse`）全 success
- 包 `offline-ledger-v0.2.161-release-b0693e18.apk` **3,887,320 B**（Release 附件口径）；
  release 制品 3,315,870 B、mapping 制品 4,724,381 B（actions zip 压缩后口径）
- 坚果云 `/my-apps/offline-ledger-releases/` 下同名 APK；
  零改表，从 `v0.2.160` 可直接覆盖安装；⚠️ 仍停留在 v0.2.134（DB 14）勿直接跳装
- SHA256 本轮未取到：沙盒下载 release asset 与 Actions 日志均 403（网络策略限制），
  MUST NOT 编造；包体积以 Release 附件 API 为准
- 注：步骤 3 先推 change 四件套的 `a438e552` 那次 CI `50719109554` 为 **failure**
  ——当期活跃白名单尚未登记本 change，属中间态假红；实现提交 `b0693e18` 同批
  登记 `CURRENT_ACTIVE` 后转绿，未影响出包

## 第 183 批（v0.2.162）：时间说明归关于页 + 跨字段关键词 + 转账行双账户（零改表）

- **反馈与根因**：① 筛选里的时间说明「每次都要看且一坨小字没看懂」——第 182 批把它归位到
  时间快捷段解决了「插队」但没解决重复出现；② 关键词不知道填在对方 / 备注 / 描述哪个框——
  三条单字段 LIKE 都在，缺一条跨字段 OR 出口；③ 转账行只显示转出——`RecordListRow` 与
  `pagedFiltered` 投影早带 `toAccountName` / `toAccountLast4`，被 `RecordListRowCard` 的
  `from ?: to` 回退链吞掉。
- 范围（使用者「按推荐来」）：删 `FilterSheet` 时间快捷段末尾说明小字；四枚快捷段语义与
  「时间模式独立于其它筛选条件」补进 `AppFacts.MECHANISMS` 既有「明细时间模式」条目，
  经关于页机制说明详情页呈现；新增独立「关键词」行 + `keywordQuery`，`pagedFiltered`
  同一条 SQL 加一组三字段 OR LIKE（`COALESCE`），`activeCount` / `applyFilter` /
  `clearField` / `buildFilterChips` / 面板回填五处同步，chip 可独立 ✕；
  `RecordListRowCard` 在 TRANSFER 时拼 `转出账户 → 转入账户`，其它类型走原回退链。
  **不动** route / 4 Tab / 表结构（DB 仍 17）/ 备份 CSV 快照格式 / 任何写库逻辑 /
  时间快捷段语义与 `timePreset()` / UTC 日期锚点 / 三单字段筛选能力 / 金额与统计口径。
- **活跃 delta 当场翻转**：第 182 批 change 仍活跃，其 `specs/reporting-ui/spec.md`
  的「筛选面板分段与月份说明归位」措辞与 Scenario 已修订、加「口径翻转留痕（第 183 批）」段，
  `design.md` / `tasks.md` 补同一留痕；主 spec 同名 Requirement 正文整块替换，
  `check_filter_sheet_grid.py` 由「锁文案一字不改」翻转为「锁面板无说明」，
  `check_record_list_pages.py` 补转账双账户锚点。依据活文档 §7.119 / §7.120，
  归档时 MUST NOT 把主 spec 写回旧契约。
- `check_filter_keyword_and_help.py` 与 `check_transfer_pair_row.py` 挂双 workflow；
  `check_archive_state.py` 登记当期、`version_contract.py` 与 `build.gradle.kts` 升 `0.2.162`；
  `RecordFilterKeywordTest` 纯 JVM 单测锁关键词计数 / 独立清除 / 清空筛选零回归；
  新 change `polish-filter-help-keyword-transfer-row`，活文档 §7.174 记通用教训。
- 真机未验：见 `docs/真机验收待确认清单.md` 第 183 批 6 项；CI 全绿不替代真机观感。

### 第 183 批实测（v0.2.162）

- 实现 `7a0d0e9ba3ec718f0b17e3dc8b4559432200fd74` / push CI `50731818641` **success**
  （静态 74 个脚本含本批 2 个新契约 / 纯 JVM 单测含 `RecordFilterKeywordTest` /
  Debug APK / Release lintVital），一次转绿无修正 commit
- release `50732688371` **success**：静态 / 单测 / R8 / 签名核对 / 建 tag `v0.2.162` /
  Release 附件 / 坚果云上传（metrics `nsfalse`）全 success
- 包 `offline-ledger-v0.2.162-release-7a0d0e9b.apk` **3,887,324 B**（Release 附件口径）；
  release 制品 3,315,671 B、mapping 制品 4,724,634 B（actions zip 压缩后口径）
- 坚果云 `/my-apps/offline-ledger-releases/` 下同名 APK；
  零改表，从 `v0.2.161` 可直接覆盖安装；⚠️ 仍停留在 v0.2.134（DB 14）勿直接跳装
- SHA256 本轮未取到：沙盒下载 release asset 与 Actions 日志均 403（网络策略限制），
  MUST NOT 编造；包体积以 Release 附件 API 为准
- 步骤 3 提案提交 `3b733187832a55963a48e6373d26cf69893086ce` 的 CI `50731182829` 亦
  **success**：本批把当期活跃白名单与四件套同批推送，避免了第 182 批出现过的
  「白名单未登记导致中间态假红」

## 第 184 批（v0.2.163）：转账行双账户补齐明细 Tab + 账户独占一行（零改表）

- **反馈与根因**：「转账那个只有资产页改了，明细页的没有」——明细 Tab
  （`DetailScreen.kt:241`）用第 106 批 `RecordRowCard`，第 183 批只改了第 168 批
  `RecordListRowCard`，`check_transfer_pair_row.py` 也只读后者，属同一事实两处实现 +
  静态脚本覆盖面不全；「账户名称加上卡号比较长，前面又是日期和时间，一行显示不全」——
  `MonthRange.dateLabel()` 全宽 10 位 + `accountLabel()` 卡号后缀 + `maxLines = 1`
  Ellipsis 恰好裁掉转入账户。
- 范围（使用者「按推荐来」）：`core/AccountLabel.kt` 新增纯 Kotlin `accountPairLabel`，
  两套行组件共用、删各自内联组合；行结构统一为「主标题 / secondary（分类·对方·备注，
  一字不动）/ 时间行（`showDate` 前缀 + `timeLabel`，`maxLines = 1`）/ 账户行
  （独占一行，`maxLines = 2` + Ellipsis）/ 标签」，`heightIn(min = 60.dp)` 不变。
  **不做**第 168 批 §9 二期迁移，明细 Tab 继续用 `RecordRowCard`；
  **不动** `RecordRow` / `DrillRow` / `RecordListRow` 投影、`pagedFiltered` SQL、
  `accountLabel()` 与卡号后四位、金额与方向箭头口径、表结构（DB 仍 17）、
  备份 / CSV / 快照格式、4 Tab 与主导航。使用者追问「分类改为和时间同一行呢」，
  评估后否决（独立页会挤 / 拆散 secondary 同组语义 / 转账态冒 `· 未分类`），
  分类留在 secondary。
- **活跃 delta 当场翻转**：第 183 批 change 仍活跃，其 `specs/reporting-ui/spec.md`
  的「转账流水行同时显示转出与转入账户」正文与两个 Scenario 已修订、加
  「口径翻转留痕（第 184 批）」段，`design.md` 末尾补范围核查留痕（如实写明 design
  本身未写「一起生效」那句）；主 spec 同名 Requirement 正文整块替换并加第 184 批
  归档合并留痕段；活文档 §7.174 表格翻转；`check_transfer_pair_row.py` 由「只读公共
  出口」翻转为「同时读两组件 + 共享函数文件」、`check_record_list_pages.py` 的第 183 批
  锚点同步翻转且明细 Tab 零改动断言保留。依据 §7.119 / §7.120，归档时 MUST NOT
  把主 spec 写回旧契约。
- `AccountPairLabelTest` 纯 JVM 单测锁七种组合形态；`check_archive_state.py` 登记
  第 184 批当期（保留第 183 批）、`version_contract.py` 与 `build.gradle.kts` 升 `0.2.163`；
  新 change `polish-transfer-pair-row-detail-and-layout`，活文档 §7.175 记通用教训。
- 真机未验：见 `docs/真机验收待确认清单.md` 第 184 批 6 项；CI 全绿不替代真机观感。

### 第 184 批实测（v0.2.163）

- 实现 `98b84ee31c9b948f2df3dc21fe6c78a65a4641ec` / push CI `50745889178` **success**
  （静态 74 个脚本含翻转后的 2 个契约 / 纯 JVM 单测含 `AccountPairLabelTest` /
  Debug APK / Release lintVital），一次转绿无修正 commit
- release `50746651118` **success**：静态 / 单测 / R8 / 签名核对 / 建 tag `v0.2.163` /
  Release 附件 / 坚果云上传（metrics `nsfalse`）全 success
- 包 `offline-ledger-v0.2.163-release-98b84ee3.apk` **3,887,324 B**（Release 附件口径）；
  release 制品 3,316,471 B、mapping 制品 4,724,747 B（actions zip 压缩后口径）
- 坚果云 `/my-apps/offline-ledger-releases/` 下同名 APK；
  零改表，从 `v0.2.162` 可直接覆盖安装；⚠️ 仍停留在 v0.2.134（DB 14）勿直接跳装
- SHA256 本轮未取到：沙盒下载 release asset 与 Actions 日志均 403（网络策略限制），
  MUST NOT 编造；包体积以 Release 附件 API 为准
- 步骤 3 提案提交 `c3029f5c4cbf54a35cb30b0bb9a0a4d6ab014189` 的 CI `50745278459` 为
  **cancelled**：实现提交紧随其后推送，被 workflow concurrency 取消，属中间态；
  最终以实现提交 CI 与 release 两次 success 为准，如实留痕不包装成 success
## 第 185 批（v0.2.164）：中行导入按银行关键词推断分类（零改表）

- **反馈与根因**：「结息」应归「利息」、附言「工资」应归「工资」，
  现在全是「其他收入」，要逐条手工编辑。字段全在，只是 codec 硬编码默认根、
  `buildBocPlan` 再覆盖一次、写入层忽略 `row.category`。
- 拍板与流程：1A 精确到二级 / 2A 内置纯 JVM 映射表 + 预览命中汇总可整体改默认根 /
  3A 交易名称优先、附言兜底、切默认根不覆盖命中行 / 4B 补报销、奖金、兼职组并排除退款类 /
  **并入仍进行中的 `add-boc-statement-import` §12**（使用者判断「属未完成事务」，采纳；
  白名单零改动，§11.2 真机组级确认仍留白）。
- 范围：新建纯 JVM `BocCategoryHints`；codec 保留同序 `memos` 与 `hints`、
  `categoryRoot` / `category` 改由建议给出；`buildBocPlan` 逐行比对分类表并生成
  `hitRowIndexes` / `categorySummary`，命中不存在回退默认根并提示；
  `importBocStatement` 找 `parentId == root.id` 子类、命中用 child.id、否则回退 root.id
  且 MUST NOT 抛异常；预览加只读汇总。
  **不动**三道自检、B₀ / D₀、单事务与去重口径、`sourceId`、第 181 批时间写入、
  明细排序、§10 配对、CSV / 备份格式、4 Tab 与主导航；不做存量补正。
- `check_boc_import.py` 增补分类推断静态断言，`BocStatementCodecTest` 补 6 组纯 JVM 用例；
  活文档 §7.176 记「分类推断是字段贯穿问题」「精确到二级 ≠ 每行都塞子分类」
  「命中不存在要回退不要整批拒」。
- 真机未验：见 `docs/真机验收待确认清单.md` 第 185 批 6 项；CI 全绿不替代真机观感。
### 第 185 批实测（v0.2.164，并入 `add-boc-statement-import` §12）

代码 `f56be86d792a1ccafed4a0e877eb6a5829fd92eb` / push CI `50755818193` **success**
（静态契约 + 含 6 组新增分类推断用例的纯 JVM 单测 / Debug APK / Release lintVital），
一次转绿无修正 commit；release `50756624875` **success**（静态 / 单测 / R8 /
签名核对 / 建 tag `v0.2.164` / Release 附件 / 坚果云上传步骤 success，metrics `nsfalse`）。
包 `offline-ledger-v0.2.164-release-f56be86d.apk` **3,887,324 B**，
SHA256 `e4073f0e6de05c3da04b0fd6d5a94a2b02a9de98546f2c4469a84a2a88e86679`；
mapping 制品 4,728,428 B、release 制品 3,319,280 B（actions zip 压缩后口径）；
坚果云 `/my-apps/offline-ledger-releases/` 下同名文件。
基线说明：本批基于远端 `4db44db`（v0.2.163，第 184 批）三方合并，未覆盖第 182~184 批实现；
版本顺延 0.2.164、批次号顺延第 185 批（远端第 182 批已被「数据页组界分级」占用）。
零改表（DB 仍 17），从 `v0.2.163` 可直接覆盖安装；⚠️ 仍停留在 v0.2.134（DB 14）勿直接跳装。
**真机未验**：`docs/真机验收待确认清单.md` 第 185 批 6 项仍留 `[ ]`，CI 全绿不替代。
`add-boc-statement-import` 仍进行中，§11.2 / §12.9 组级确认后才归档。

### 第 197 批实测（v0.2.176，零改表，支付宝多项优惠按分合计）

- 使用者实查：青谷一屏同时出现「碰一下立减 -0.10」与「到店支付红包 -0.20」，
  订单金额 14.00、实付 -13.70，恒等式成立却自动落库失败、只到草稿。
- 根因：`TextIntakeInspector.parseAlipay` 只取第一条优惠词行后的第一个金额，
  用 0.10 去校验 `14.00 = 13.70 + 0.10` 失败，触发「优惠算术未通过」降级。
- 修复：状态锚点后的所有优惠词行收进同一优惠块，金额行按索引去重、
  窗口仍为 4 行且只认负号独立两位小数金额行，按整数分求和后
  `discountYuan` / `discountCents` / 算术护栏三者口径一致；
  多项合计给一条只读警告，仍不进 `missing`。
- 护栏一条未放宽：金额正则、主金额锚点、页面特征门槛、算术恒等式、
  `ExtraAmountRules`、覆盖层五种指令、微信恒只到草稿，均保持原样。
- 属修 bug（恢复规格已有行为），按流程不建 change；`check_text_intake.py`
  增补正反面锚点，`TextIntakeInspectorTest` 补 3 个纯 JVM 场景。
- 真机未验：见 `docs/真机验收待确认清单.md` 第 197 批；CI 全绿不替代真机观感。


### 第 198 批实测（v0.2.177，DB 20→21，统一记录关联层）

- 使用者诉求：把 4 类既有关联字段与新增「定期买入↔取回」关联一起做成通用能力，主表不再随关联类型膨胀；CSV 往返收编后零冗余字段；卸载重装可接受；导入预览不做关联入口。
- 落地：主表 / Trash / 备份 DTO 删 5 个关联列，改 `record_link_groups` / `record_link_members` 两表 + `RecordLinkRegistry`（5 种 kind 的 role 基数 / 展示模板 / 边界）；CSV 包 VERSION=2 加两段表、`FullCsvPlanner.buildLinks` 一处集中转换旧 5 列，加密备份 `BackupSchema.CURRENT` 15 双通道同款兼容。
- 新能力：详情页手动「关联买入」（时间严格更早、同投资账户、组未 CLOSED、不自动挑），组卡展示累计投入 / 累计到账 / 已实现收益 / 持有天数 / 简化年化（首笔买入至末笔取回），「标记完全取回」后置 CLOSED 候选消失；关联只读，不参与本金推算、余额与统计。
- 基数规则后续可调整：新增 kind / 放宽基数只改注册表，不改表不重装；收紧基数需存量豁免策略；触及净额模型即越出关联层、属统计口径变更。
- 迁移清单见 `openspec/changes/unify-record-links/design.md` §7；装前 MUST 导出全量 CSV 包 + 加密备份各一份并传出手机，装回 v0.2.176 可用旧格式备份回退。
- 真机未验：见 `docs/真机验收待确认清单.md` 第 198 批；CI 全绿不替代真机观感。

### 第 199 批实测（v0.2.178，DB 21→22，投资分析层）

- 使用者诉求：正常股票不会「完全转回」，要打结点手填当前剩余金额、假设全部取回收益与年化、多个打结点对比；单股票清仓金额与手续费也生成年化；两条口径相差过远只提示、不入库干扰主账本。
- 落地：两张独立分析表 `investment_knot_points` / `security_analysis`，纯 JVM 只读引擎（简化单利与第 198 批组卡同名同公式 / CAGR / XIRR 无解降级、损益线 + 余额线双线对账、双条件阈值 100.00 元 / 1%、7 项归因）；投资账户详情下三个只读区块，4 Tab 骨架零改动。
- 零写库红线：两表不入流水、不参与统计，验证结果纯会话派生；`StatRules` / 余额算法 / 12 条聚合 SQL / 成本池 / 关联层全部零改动。
- 双通道：`BackupSchema.CURRENT` 16、`FullCsvCodec.VERSION` 3 加两段稳定键表头；v15 备份 / VERSION=1/2 旧包缺段按空列表兼容；29 个历史静态契约的 DB / 备份版本白名单同批同步，新增 `check_investment_analysis.py` 挂双 workflow。
- 装前 MUST 导出全量 CSV 包 + 加密备份各一份并传出手机；`Migrations.ALL` 仍空，覆盖安装 v0.2.177 会开库失败，MUST 卸载重装。
- 真机未验：见 `docs/真机验收待确认清单.md` 第 199 批；CI 全绿不替代真机观感。
- 发版：release `51293747504` success → tag `v0.2.178` / 附件 `offline-ledger-v0.2.178-release-a7a0ccf2.apk`（3,971,140 B）/ 坚果云 `/my-apps/offline-ledger-releases/`；发版前补 `release.yml` 的 v0.2.178 安装提示分支，避免把改表版写成可覆盖安装。真机 7 项仍留白。

### 第 199 批补充（v0.2.179，零改表，修复关联入口冷启动）

- 使用者实查：装 v0.2.178 后在详情页找不到「定期的操作关联关系」入口。
- 根因：`RecordLinkDao.linkBuyCandidates` 从 `record_link_members` 出发、只认已在 OPEN 组里当 `BUY` 的买入行；而第一个组只能靠详情页「关联买入」按钮经 `attachInvestmentLot` 创建，且第 198 批迁移不迁移 `linkedInvestmentId`、导入预览按确认不做关联入口 → 没有组就没有候选、没有候选按钮就不显示、组永远建不起来（冷启动死锁）。
- 修复：候选查询改从 `records` 出发 `LEFT JOIN` 关联表，未入组的买入行也列候选（`groupId` / `groupKey` 可空，选中后由 `attachInvestmentLot` 建第一组并写 BUY）；保留时间严格更早、同投资账户、账户未归档、组未 CLOSED、排除自身等全部护栏；候选为空时详情页给只读提示「暂无可关联的买入行（需更早、同投资账户、未标记完全取回）」，入口不再隐形。
- 入口位置（真机）：明细列表点开一条「投资·收回」流水 → 详情页「本金 / 已实现损益」下方、「交易对方」上方的「关联买入（N 笔候选）」按钮；已关联则显示「这笔定期 · 关联组」卡片与「标记完全取回」。设置页 / 导入预览 / 编辑器均无此入口（导入预览不做关联入口是第 198 批已确认口径）。
- 契约：`check_record_links.py` 加候选 SQL 正反面锁与空态提示锚点；顺手把 `check_record_links.py`（CSV VERSION 3 / 能读 VERSION=2）与 `check_stats_merge.py`（DB 22）同步到第 199 批现状，消除两处历史契约腐烂。
- 零改表：可直接覆盖安装 v0.2.178，数据不丢；组卡 / 关联层 / 成本池 / 统计口径全部零改动，关联仍只读。
- 发版：release `51717919704` success，tag `v0.2.179`，附件 `offline-ledger-v0.2.179-release-b19dee4c.apk`，SHA256 `3e2c08cb1a9c8f8d83b30760a118ac9858404d9e44ae0d5b6a4b1ca952945a53`；坚果云上传 success（metrics `nsfalse`）。
- 真机未验：见 `docs/真机验收待确认清单.md` 第 199 批补充；CI 全绿不替代真机观感。


### 第 200 批实测（v0.2.180，零改表，资产页入口收 ⋮ + 备注/描述多行与计数）

- 使用者实查：右下「新增账户」FAB 挡住账户列表末行；备注 / 描述单行装不下长文本、无换行、无字数口径与提示。
- 落地：`AssetsScreen` 删 FAB、⋮ 加第 4 项「新增账户」并回收 `onAddAccount`；新增纯 JVM `core/record/FreeTextLimits.kt`（备注 5000 / 描述 200，UTF-16 计数），`RecordEditorViewModel` 的 setter 走 `clamp`；备注 sheet 与首屏描述框 `singleLine=false` + `minLines=1` + `maxLines`（6 / 3），`supportingText` 左提示右常显 `n/上限`，到上限 `ExpenseRed` 警示色，不弹 toast、不猜值。
- 标准口径：M3「多行随输入纵向增长」「有长度限制才显示计数器」「supporting text 与 counter 始终可见」；Compose 基于值 `OutlinedTextField` 原 API 足够，不升级实验性 `TextFieldState`。四条紧凑护栏（`bodyMedium` / `heightIn(min = 40.dp)` / `ClearFieldIcon` / 无固定 `height`、`contentPadding`）一字未放宽。
- 兼容：`CsvCodec` 引号状态机本就支持引号内换行（实现零改动，只补 `note` / `description` 含 `\n` 的往返用例）；历史超长文本编辑态完整显示、保存才截断并给计数警示；明细副行仍 `maxLines=1`，详情页看全。
- 契约：change `polish-multiline-fields-and-assets-menu` 四件套；主 spec 两条 Requirement 整块替换、`check_assets_header_ia.py`（FAB 正反面翻转）、`check_record_layout.py`（按段正面锚点）、`check_archive_state.py` 当期白名单同批同步；新增 `FreeTextLimitsTest` 纯 JVM 单测与 CSV 换行往返用例。
- 零改表：可直接覆盖安装 v0.2.179，数据不丢；4 Tab、全局「记一笔」FAB、备份格式与统计口径零改动。
- 发版：release `52209223835` success → tag `v0.2.180` / 附件 `offline-ledger-v0.2.180-release-f32be432.apk`（3,987,524 B）/ 坚果云 `/my-apps/offline-ledger-releases/`；实现 CI `52208241357` success；真机 4 项仍留白。
- 真机修正（v0.2.181）：去掉备注/描述输入框下左侧说明小字，只留右对齐常显 `n/上限` 计数；多行、上限、截断、警示色口径不变，零改表可覆盖安装 v0.2.180。
- 修正发版：release `52223186008` success → tag `v0.2.181` / 附件 `offline-ledger-v0.2.181-release-7ad84cc7.apk` / 坚果云 `/my-apps/offline-ledger-releases/`；实现 CI `52222400862` success。
- 真机未验：见 `docs/真机验收待确认清单.md` 第 200 批；CI 全绿不替代真机观感。

### 第 201 批实测（v0.2.182，DB 22→23，投资展示语义与关联入口修复）

- 使用者真机 5 条反馈：投资方向分色与「完全取回」态、定期账户不显示证券分析、收益总结要与流水基础信息分块、标记可撤销且不再叠加返回层级、关联按钮与收益位置且要显示关联了哪笔买入。
- 落地：投资账户加 `investmentKind`（DEPOSIT / SECURITY），账户详情按品种分流；`InvestmentDisplay` 三态色（投入 / 收回 / CLOSED）+「已结清」徽标，`lotStatus` 只读派生；详情页「关联与收益」独立浅底卡，组卡补 `buys` 明细与可读取回行；toggle 撤销 + `detailRevision++` + 压栈去重修掉返回层级叠加。
- 改表口径：DB 23、`BackupSchema.CURRENT` 17、CSV `VERSION` 4；覆盖安装 v0.2.181 会开库失败，MUST 卸载重装，装前导出全量 CSV 包 + 加密备份各一份并传出手机；新版能读 1/2/3 旧包，缺列按空串兼容，旧版拒绝读新版文件。
- 静态契约新增 `check_investment_ui.py`，并顺延 31 个历史契约的版本守卫；`InvestmentDisplayTest` 4 场景。发版 run `52246082379` 全绿含坚果云上传。
- 真机未验：见 `docs/真机验收待确认清单.md` 第 201 批；CI 全绿不替代真机观感。

### 第 202 批实测（v0.2.183，零改表，组卡视角修正）

- 真机反馈：编辑账户「投资账户品种」两处重复；跳到买入记录后组卡仍显示「对应买入」。
- 修复：品种选择只在账户类型下方一处（契约锁计数 = 1）；组卡按当前流水方向分流视角——取回行「对应买入」，买入行「（买入视角）」+「关联取回」，取回视角过滤本笔自身并标注已计入汇总。组级汇总数值两视角一致。
- 发版 run `52253864886` 全绿含坚果云；零改表可直接覆盖 v0.2.182。真机验收项见 `docs/真机验收待确认清单.md`。

### 第 203 批（v0.2.184，零改表，账户表单规格驱动）

- 新增 `InvestmentKindRegistry`：证券 / 定期一本通 / 货币基金 / 银行理财基金 / 其它投资 + `CUSTOM:` 自定义；null 兜底改为「不显示任何专项区块」，不再按证券兜底，零钱通等第三方现金管理不再误挂股票分析。
- 编辑账户改 `AccountFormSpec` 配置驱动：识别配置收进默认折叠的「专项设置」并给摘要行；卡种只对资产账户 / 信用负债出现，投资理财与充值储值卡隐藏并在保存时清空；新建页同规格。
- `AccountType` 4 类、余额与统计口径、关联层、备份 / CSV / DB 版本不变；零改表可直接覆盖 v0.2.183。发版 run `52275479654` 全绿含坚果云。

### 第 204 批（v0.2.185，零改表，投资态账户选择器 + 发版 body 外置）

- 修投资态账户选择器：`targetSide = TRANSFER || INVESTMENT` 按目标侧分流，修复取回行点转出卡写入转入侧（表现为选了没反应）；保存硬拦截「必须恰有一侧是投资理财账户」，防止方向反了静默造错账。
- Release body 生成外置到 `scripts/release_body.sh`：release.yml 历史说明累积越过 GitHub 单表达式 21000 上限，导致 workflow 不注册、dispatch 422。后续批次改在脚本里加版本分支，不再堆 workflow。
- 发版 run `52309992972` 全绿含坚果云；零改表可直接覆盖 v0.2.184。

### 第 205 批（v0.2.186，零改表，编辑态本金唯一真相）

- 修复「转账金额需在 0 与投入本金之间」过期校验拦住有收益的定期取回行：成本池模型下 `到账 >= 池余额` 本就是自动结算条件。
- 编辑保存与导入路径同口径，成功后自动跑成本池重算；`derive()` 退化为只读安全默认，结算开关降级为仅本次保存生效的 forced 标记，不再按账户当前余额算第二套本金。
- 发版 run `52321585086` 全绿含坚果云；零改表可直接覆盖 v0.2.185。

### 第 206 批（v0.2.187，零改表，起始目录记忆 + 收入行认领退款）

- `DocumentDirPrefs` + `OpenDocumentWithInitial`：`EXTRA_INITIAL_URI` 让「从文件恢复」「导入中行流水」落到上次文件目录，显示「上次：xxx」可清除；导出备份成功后自动记住，权限失效回退系统根目录。
- 收入详情页「关联记录 · 退款」：选原支出后 `claimRefundForIncome` 原地改 SETTLEMENT 并补齐分类 / 口径 / 关联组，不新增行、不进回收站；既有退款聚合冲减支出，账户余额与净资产不变。`RefundClaimRules` 纯 JVM 单测 7 项 + `check_refund_claim.py` 双 workflow 守护。
- 发版 run `52430428595` 全绿含坚果云；可直接覆盖 v0.2.186。

### 第 207 批（v0.2.188，零改表，撤销认领为退款）

- 第 206 批认领能力补上反向操作：`undoRefundClaim` 单事务原地改回 INCOME + 移除关联角色，二次确认入口在 SETTLEMENT 详情页「关联记录 · 退款」区块；可重新认领到正确支出，导入去重幂等与银行逐笔对账保持。
- 零改表无快照列，分类 / 对方 / 备注沿用认领时补齐值（可在编辑态校正），不做 DB 24 加快照表；三处文件选择器仍共用「上次目录」，按使用者取舍不分槽。
- 发版 run `52438508664` 全绿含坚果云；可直接覆盖 v0.2.187。

### 第 208 批（v0.2.189，零改表）

- 写操作后新增只读 `refreshOverviewOnly()`，修「不计入收支」标记后明细页日头不刷新；不写回 `_filter`、不回顶。
- 退款候选加时间上界（同日比真实到秒时间戳）；详情页显示「记录编号」，支持按编号精确认领并先预览再确认；认领失败显示 `RefundClaimRules` 的具体原因。
- 记录编号仅当前库内有效，备份重建会重排，关联层仍用稳定 `groupKey`；三个文件选择器仍共用「上次目录」不分槽。
- 发版 run `52467903859` 全绿含坚果云；可直接覆盖 v0.2.188。

### 第 209 批（v0.2.190，零改表）

- 无分类文案统一「未分类」：明细 Tab 行组件、导入复核列表、回收站行、删除确认弹窗四处同款 `?: "转账"` 一并修正；两套行组件与三处弹窗/回收站纳入 `check_record_list_pages.py` 反面锁（剥注释判断）。
- 第 167 批口径第一次覆盖到明细 Tab；类型标签/筛选里的「转账」是 `RecordType`，不变。DAO、分页 SQL、余额与统计口径、DB 版本全不动。
- 发版 run `52885812801` 全绿含坚果云；可直接覆盖 v0.2.189。
