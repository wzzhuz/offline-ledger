# text-intake-diagnosis · Design（第 87 批修订）

## 决策

| # | 决策 | 理由 |
|---|---|---|
| 1 | 走**零电量文本入口**，无障碍整套搁置但不删除结论 | 用户对 2 年旧机电量敏感；HyperOS 全选已把整页文字交到系统层 |
| 2 | 同时注册 `ACTION_PROCESS_TEXT` 与 `ACTION_SEND`（text/plain） | 前者若对第三方开放可省 1 步；后者是用户已看到的一级菜单，作为保底 |
| 3 | 不注册剪贴板监听，不读后台剪贴板 | Android 10+ 只有默认输入法或前台持焦点应用能读；13+ 后台返回 null/空且不抛异常 |
| 4 | 主金额靠「状态锚点前最近独立负金额行」选，不靠候选唯一 | 6 笔里「订单金额/红包/立减金」与「商品说明 `6.00元`」两次证伪金额唯一 |
| 5 | 优惠靠 `原价 = 实付 + 优惠` 整数分算术校验，落 `discountCents` | 项目 `ExtraAmountRules` 已有唯一真相源语义；零浮点，能对上「差 1 分钱」铁律 |
| 6 | 严格充分条件才自动落库；失败降级预填草稿 | 支付宝格式是开放集，无法穷举；未知格式的代价必须是「少省一步」，不是静默记错账 |
| 7 | 规则覆盖层用 B 方案：AI 生成 1~3 行人读规则，用户粘贴 | 用户明确问「需要我自己生成吗」；默认规则随包，日常不碰；新格式当场可修，结构变化才发版 |
| 8 | 覆盖层只允许增补状态词 / 优惠词 / 噪声 / 分类映射 | MUST NOT 碰金额正则、主金额锚点、算术校验、落库门槛；坏规则最多让某笔降级草稿 |
| 9 | 设置页内部入口 + 粘贴原文试解析（不自动写库） | 样例给不齐时，只贴失败那一笔即可；`TextIntakeInspector` 纯 JVM，可试解析也可单测 |
| 10 | 「自动 / 仅草稿」总开关默认自动 | 万一真出现误记，一键全局降级，不用卸载 |
| 11 | 结果摘要留痕 + 一键撤销 | 留痕不含原文，只写时间/金额/来源尾号/结果；撤销走 `deleteRecord` 既有回收站事务 |
| 12 | 分类只预置 `餐饮美食 → 餐饮`，其余留空 | 预置一级没有「亲友代付 / 文化休闲 / 公共服务」，硬映射就是静默记错账 |
| 13 | 账户先剥卡种词、保留尾号，再走 `resolveAccount` | 支付宝是 `交通银行信用卡(2203)`；第 98 批已把 `parseAccountCell` 后缀正则改成 `\s*` 兼容无空格，可直接复用（原文保留修订见第 98 批注记） |
| 14 | change 保持活跃不归档 | 微信页后面几轮再验，避免新开 change |
| 15 | `extract()` MUST 读 `EXTRA_PROCESS_TEXT` / `EXTRA_TEXT` / `Intent.clipData` 三层 | 第 88 批真机反馈：HyperOS 分享可能只用 clipData，旧实现判成「未收到文本」，导致既不落库也不预填 |
| 16 | 入口标签改「离线账本 · 自动记账」，并写独立提示词文档 | 第 87 批已能记账，再叫「文本诊断」是误导；用户离开会话后需要一段可复制 Prompt |
| 17 | 写事务 MUST 在 Activity `lifecycleScope`，MUST NOT 在 `LaunchedEffect` / `rememberCoroutineScope` | 第 89 批真机「The coroutine scope left the composition」：effect key 自我变化导致取消 |
| 18 | `CancellationException` MUST 原样抛出 | 宽泛 `catch (Exception)` 会把取消伪装成「写入失败」，掩盖真实原因 |
| 19 | 页面三分区，结果条置顶常驻 | 单列堆叠时失败原因要找半天，第一屏看不到 |

## 考虑过的其他方案（被否决）

| 方案 | 否决理由 |
|---|---|
| 无障碍读节点树 + 摇一摇 / 长按音量键 | 系统级广泛授权、进程常驻内存、厂商可能省电关服务；对旧机不友好。搁置为备选 |
| 常驻自动识别 | 每次界面事件 dump 整棵树，耗电与隐私感最差 |
| 系统截屏 → 分享 → OCR | 进相册、要清理；OCR 依赖与金额误差风险 |
| 支付宝 / 微信导出 CSV | 不及时、导出麻烦 |
| 剪贴板后台监听 | 后台读不到，步数更多 |
| 金额候选唯一门槛 | 6 笔里 2 笔证伪 |
| 同行正则 / 机械取标签下一行 | 标签与值分行；`商家订单号` 后第一行是文案 |
| 枚举优惠标签 / 机构名 | 红包、立减金、拉卡拉、网联等持续变化 |
| 硬映射未对应分类 | `亲友代付 / 文化休闲 / 公共服务` 不对应任何一级，猜错即错账 |
| 大模型兜底覆盖 | 能降维护成本但不能保证可靠性；金额幻觉 + 0 次确认最危险 |
| 穷举所有支付宝格式 | 开放集，做不到；且用户不能保证样例齐全 |
| 未知格式静默落库 | 直接撞铁律 2 |
| 规则随包写死不可改 | 新状态词/优惠词一来就要等发版 |
| 规则覆盖层允许改正则/门槛 | 一段坏规则可能造成误记，违反「永不误记」 |

## 架构

```
系统文本选择 / 分享 / 设置页入口
        │
        ▼
TextIntakeActivity (@AndroidEntryPoint)
        ├── AppLockScreen / FLAG_SECURE / excludeFromRecents
        ├── LedgerPrefs：规则覆盖层、自动开关、结果摘要
        ├── TextIntakeRules.withPatch(人读文本)
        ├── TextIntakeInspector.from(source, rawText, rules)  ← 纯 JVM
        │       · 状态锚点选主金额
        │       · 标签精确等于 + 值格式双保险
        │       · 原价/优惠/实付算术一致性
        │       · 页面特征、订单号、账户、分类、收款方
        ├── 严格充分条件 + 自动开关 → LedgerRepository.commitTextIntake
        │       · countByImportSource 去重
        │       · ExtraAmountRules.validate
        │       · resolveAccount
        │       · withResolvedRoot + rebuildAllBalancesInternal
        └── 失败 / 仅草稿 → 预填草稿表单 → 手工保存
                └── 已落库 → App 内撤销条 → deleteRecord
```

## 严格充分条件

自动落库 MUST 全部满足：

- 原文未截断，页面特征数 ≥ 2（防止把微信/其他页面外推成支付宝）
- 状态锚点来自受控词表
- 主金额是状态锚点前最近独立负金额行，严格两位小数
- 支付时间严格 `yyyy-MM-dd HH:mm:ss`
- `订单号` 标签精确等于，且其后取得 `^\d{20,}$`
- 收款方来源明确
- 账户 `(纯名, 尾号)` 在 Repository 中复合匹配唯一
- 若有优惠：`原价 = 实付 + 优惠` 整数分成立，且过 `ExtraAmountRules`
- `check_text_intake.py` MUST 断言覆盖层不能修改上述条件

任一不满足 → 预填草稿并提示，MUST NOT 猜值补上。

## 规则覆盖层格式

只接受四种行：

```
状态词 += 自动扣款成功, 付款完成
优惠词 += 立减金
噪声 += 查看购物详情
分类 文化休闲 = 学习娱乐
```

- `#` 开头与空行忽略；非法行显示在「已忽略 N 行无效指令」
- 覆盖层存 `LedgerPrefs`，最多 4000 字符；「恢复默认」清空
- 结构变化（字段位置/金额区块改变）不能靠覆盖层解决，需改 `TextIntakeInspector` 并发版

## 隐私与备份

- 原文只在 `remember` 内存态，不用可保存状态容器
- 规则、开关、结果摘要不含原文；留痕只写时间 / 金额 / 来源尾号 / 结果
- `backup_rules.xml` 与 `data_extraction_rules.xml` 增加 `sharedpref/offline_ledger_prefs.xml` 排除
- 一键清空、一键清除留痕；Activity `excludeFromRecents=true`
- 零 `uses-permission`、零新增 Gradle 依赖、零 `INTERNET`、零后台组件

## 静态脚本影响

- `check_record_layout.py` 硬编码版本 0.2.65 → 0.2.66
- `check_text_intake.py` 增加：规则覆盖层、试解析、总开关、Repository 写路径、撤销、备份排除、设置入口、单测场景、零依赖与版本断言
- `check_manifest_privacy.py` 不改：精确匹配 `<uses-permission>`，新增 SharedPreferences 排除不触发

## 真机待验（全部 [ ]）

-1. **第 89 批首要项**：从系统「全选 → 分享 → 离线账本 · 自动记账」进入，
   是否真的写入流水且顶部显示「处理结果：INSERTED」，不再出现 `The coroutine scope left the composition`
0. **第 88 批项**：页面是否显示「已收到 N 字符」，而不是空白诊断页
1. 6 笔支付宝原文是否能自动落库，优惠两笔是否显示原价 / 优惠 / 实付
2. 同一笔分享两次是否只记一笔
3. 账户 2203 / 7375 是否归到正确卡片；账户不存在时是否降级草稿
4. 未知格式是否只形成草稿、不误记
5. 自动 / 仅草稿总开关是否即时生效
6. 规则增补框粘贴一行词后试解析是否即时生效；恢复默认是否回基线
7. 撤销后余额是否复原；结果摘要是否不含原文；退出后无残留文件
8. 设置页「自动记账 / 文本诊断」入口是否过应用锁
9. 微信支付成功页留后续轮，MUST NOT 外推
10. 从 v0.2.65 覆盖安装零回归、坚果云上传 success


---

## 第 88 批：入口链路与提示词

### 根因链

```
HyperOS 全选 → 分享
   └─ Intent.clipData 有文本，EXTRA_TEXT 为空
        └─ extract() 返回 ("empty", "")
             ├─ external = false（旧实现还额外枚举 action 字符串）
             ├─ LaunchedEffect 条件 initialRaw.isBlank() → return
             ├─ 不调用 commitTextIntake → 没有自动记录
             └─ preview 为空文本 → 预填草稿全是空字段 → 看起来「也不是预填」
```

同时 `strings.xml` 的标签仍是第 86 批的「离线账本 · 文本诊断」，
Manifest 注释还写着「本批还不能记账」，与第 87 批能力不符。

### 修正

- **读三层**：`EXTRA_PROCESS_TEXT` → `EXTRA_TEXT` → `clipData.getItemAt(0).text`；
  任何一层非空即返回 `("send"/"process_text", text)`
- **external 判定**：`initialRaw.isNotBlank() && source != ACTION_DEBUG`，
  不再枚举 action 字符串，未来 ROM 变体也不会漏
- **醒目状态条**：显示字符数 / 来源 / 是否自动写库；未收到文本时给出明确操作引导
- **标签**：`text_intake_label = 离线账本 · 自动记账`、
  `text_intake_process_label = 自动识别并记账`

### 提示词单一真相源

`TextIntakeActivity.RULE_PROMPT` 与 `docs/自动记账规则生成提示词.md` 是同一段文本，
`check_text_intake.py` 断言两边都含「状态词 +=」「优惠词 +=」「噪声 +=」「分类」「结构变化」「删掉订单号」关键句。
App 内「复制规则生成提示词」按钮直接复制常量，手机上即可用，不依赖 GitHub 文档。

### 隐私边界

贴给外部 AI 是**使用者主动、可控的一次导出**，不等于 App 默认回传；
但文档 MUST 提示先删订单号 / 商家订单号 / 卡号尾号。App 本体仍零 `INTERNET`、
不写原文到任何文件、不进备份。


---

## 第 89 批：协程隔离与三分区

### 故障链

```
LaunchedEffect(key = [..., autoAttempted, rulePatch, unlocked, ...])
  └─ 内部第一行 autoAttempted = true        ← 改的就是自己的 key
       └─ 重组 → 旧 effect coroutine 被 cancel
            └─ db.withTransaction 抛 CancellationException
                 ("The coroutine scope left the composition")
                 └─ catch (e: Exception) 吞掉
                      └─ Rejected("写入失败：...")  ← 看起来像 DB 失败
```

此外 `scope = rememberCoroutineScope()` 用于手工保存 / 撤销，同样会在 composition
离开时被取消；`unlocked` 在 ON_PAUSE 变 false 也会让 key 变化。

### 修正

| 层 | 之前 | 现在 |
|---|---|---|
| 自动落库 | `LaunchedEffect` 内 suspend | `onCreate` / `onUnlocked` → `lifecycleScope.launch` |
| 一次性标记 | `autoAttempted` 是 state，又是 effect key | 普通 `var autoCommitStarted` |
| 结果状态 | Compose `remember` state，由 effect 写 | Activity 级 `mutableStateOf`，Compose 只读订阅 |
| 手工保存 / 撤销 | `rememberCoroutineScope().launch` | Activity 方法 → `lifecycleScope.launch` |
| CancellationException | 被 `catch (Exception)` 吞 | `catch (CancellationException) { throw e }` 前置 |
| 规则编辑 | 改 `rulePatch` 会取消正在跑的事务 | 与写事务完全解耦，只影响试解析 |

`check_text_intake.py` 新增：禁止 `rememberCoroutineScope` / `scope.launch`；
扫描每个 `LaunchedEffect(` 块，块内出现 `commitTextIntake` 即 FAIL。

### 信息架构

```
TabRow
 ├─ 本次结果（外部入口默认）
 │    ├─ ResultBanner  ← 置顶常驻：处理结果 / 原因 / 字符数 / 来源
 │    ├─ 撤销（INSERTED 时）
 │    ├─ 本次识别摘要（金额 / 状态 / 时间 / 账户 / 收款方 / 分类 / 来源尾号）
 │    ├─ DraftForm（DRAFT / REJECTED / DUPLICATE / 未处理时可编辑手工保存）
 │    └─ 复制本次原文 / 一键清空 / 关闭
 ├─ 规则与试解析（设置页入口默认；不写库）
 │    ├─ 自动 / 仅草稿开关
 │    ├─ 规则增补 + 复制提示词 + 恢复默认
 │    └─ 粘贴原文试解析 + 只读预演
 └─ 记录
      ├─ 最近结果摘要 + 清除留痕
      └─ 原文全文（SelectionContainer 只读）
```

「本次结果」页 MUST NOT 渲染完整原文；完整订单号也不出现，只显示尾号 6 位。
失败时结果条用 `error` 色并置于第一屏，不用再往下翻。

---

## 第 97 批修订：分类历史推断 + 对方名称补全

### 决策 1：不建映射表，最近一笔优先

用户问「是否加映射表保留最近几笔关系」。拆成两件事：
**存储**不建表（`version 9→10` + 首次 Migration + 备份扩字段，且两份真相要同步维护），
**查询**取最近一笔（改一笔下笔立即自愈，SQL 最简）。
「保留最近几笔关系」其实只是 `LIMIT 1` 改 `LIMIT 5` 看分布，存储零差别，
以后换口径不用改表。补一道顺延护栏：分类归档/停用/类型不符就跳下一笔。

### 决策 2：全称才是标准名（推翻第 30 批旧语境）

第 30 批 `全称→简称` 是为 CSV/Firefly 导入设计的。现在主力是分享自动记账，
原文里的「收款方全称」最规范最稳定，继续收拢成短名等于主动丢信息。
改判据为：**标准名 = 有 `importSource` 的收款方全称；不规范 = 其真子串**。
匹配方向从「全称 contains 规则」翻成「标准名 contains 片段」，
全称永远不会被误判成不规范。

用户点破「历史多个名字来自 Firefly 手输偷懒」后，结论是**一次性数据清洗**而非
运行时归一规则：补全完不留规则，别名表可以一直是空的。
「改简称要刷历史」是上一轮的多余设计——把规范名当持久化主键才会得出它，
改成运行时计算键后整条删掉。

### 决策 3：短名不为 SQL 效率

`records` 没有 `counterparty` 索引，按对方查是几千行全扫 + `ORDER BY ... LIMIT 1`；
中文 20 字约 60B，单条比较差几十纳秒，整轮差不到 1ms。
真正 costly 的是**多写法**：分组会把片段和全称算成两个人，还得额外跑 `contains`。
统一成全称是为了分组正确性；显示嫌长是 UI 截断的事（`accountBaseLabel` 同款思路）。

### 决策 4：别名表全程不参与本批

`CounterpartyNormalizer` 保留但降级为可选兜底（零规则时零开销），
`counterparty_aliases` 不写入、不读来判标准、不改备份 DTO。
第 30 批「不引入对方管理页」的边界不破：本批引入的是**数据清洗页**，
不建外键、不引入对方 id。

### 决策 5：层级与自愈闭环

补全页放「数据与备份」二级（导入后清洗），沿用第 96 批判据。
结果页「改分类」+「补全对方名」把自愈从隐性变成一键。

### 一处自相矛盾的认账

上一轮待确认第 1 问标签写「记账配置（推荐）」、正文却写「我略偏后者
（数据与备份）」。用户回「按推荐来」后按**正文倾向**落地到数据与备份，
并在交付里明说，可一句话改回。标签笔误，不是用户口径变化。

### 本批不改

Room version 仍 9、备份 DTO、CSV、自动落库严格门槛、4 Tab、
虚拟账本预填语义、`TextIntakeInspector` 抽取逻辑、分类清单 v3。
零新增依赖 / 权限 / `INTERNET`，可直接覆盖 v0.2.75。

---

## 第 98 批修订：账户卡种词归一只做了半截，补齐

**先认账**：本 design 决策表第 13 行（第 87 批）白纸黑字写着
「账户先剥卡种词、保留尾号，再走 `resolveAccount`；支付宝是
`交通银行信用卡(2203)`，既有 `parseAccountCell` 要求括号前有空格，
不能直接复用」。实现时只做了**前半截**——`TextIntakeInspector`
把原文剥成「交通银行」+ 2203 后直接构造 `ParsedAccount`，
但三件配套都没落地：

1. `resolveAccount` 仍是精确等值比对：本机账户若命名为
   「交通银行信用卡」，外部导入的「交通银行」就判 Missing。
   用户实测「《交通银行信用卡》不识别，《交通银行》才识别」即此。
2. `parseAccountCell` 的 `CARD_SUFFIX` 仍要求 ` (xxxx)` **带空格**，
   第三方 CSV 里的「交通银行信用卡(1234)」拆不出尾号。
3. `AccountIconCatalog.iconKeyFor` 也是精确等值，本机账户名带卡种词
   时反查不到「交通银行」模板 → 退回中性圆图标。

另外 `ACCOUNT_LINE` 把卡种词写成**必需**（`(.+?(?:信用卡|储蓄卡|借记卡))`），
导致「不带对应字样」的付款方式行（如 `交通银行(2203)`）根本抽不到账户。
这与用户「不带对应字样也能正确关联」直接相悖，是第 87 批漏掉的反向用例。

**本批做法**（恢复 design 已承诺行为，不新建 change）：

- 新增 `core/AccountNameNormalizer.kt`（纯 JVM）：`stripCardKind` 剥尾部
  信用卡 / 储蓄卡 / 借记卡，结果为空时保留原名，MUST NOT 抹掉
  「信用卡」这种本身就是账户名的值。
- `resolveAccount` 双口径：**精确优先**（第 63 批零回归），无命中时双方都
  剥卡种词再比；仍有 `last4` 复合键消歧，归一后多条且无 last4 照旧报
  Ambiguous，MUST NOT 静默取第一条。归一只用于匹配，不改写 `accounts.name`。
- `parseAccountCell` 后缀正则改 `^(.*?)\s*\((\d{4})\)$`，兼容无空格。
- `ACCOUNT_LINE` 放宽为 `^(.+?)\((\d{4})\)$`，卡种词变可选；账户名复用
  同一份 `stripCardKind`，不再手写三个 `removeSuffix`。
- `iconKeyFor` 精确失败时归一后再反查一次，本机「交通银行信用卡」也能
  命中 `bocom` 图标。

**覆盖矩阵**：原文带词/不带词 × 本机带词/不带词 四种组合全通；
CSV、Firefly、自动记账三条导入路径共用 `resolveAccount`，一次修全受益。
不碰表结构（version 仍 9）、备份 DTO、CSV 列格式、自动落库门槛。


---

## 第 100 批：微信全选复制 → 剪贴板半自动草稿（仍不归档）

### 触发

用户真机确认：微信支付凭证页**没有分享入口**，且**金额是图片，系统全选复制不到**（账单详情页同样如此，之前挂的「5.1 采集微信原文」真机待验项据此闭环）。
所以「账单详情页能否拿到金额」不再留作待验：结论是拿不到，**微信永远只到草稿**。

新增 `ACTION_CLIPBOARD_INTAKE` 静态桌面 shortcut + 结果页「从剪贴板识别」兜底按钮。
`extract(context, intent)` 在该 action 下读 `ClipboardManager.primaryClip` 第一项文本；
MUST 用户显式触发、MUST NOT 注册 `OnPrimaryClipChangedListener`（Android 10+ 后台读不到、
13+ 返回 null 且不抛异常、常驻监听耗电）。零 `uses-permission`、零后台组件、零 `INTERNET`。

### 来源判定：按内容特征，不按 Intent action

`isWechatExpense` 要求同时命中 `商户全称` + `交易单号` + 中文秒级时间 + `支付成功`；
四个条件缺一即回落 `parseAlipay`，避免随便一段文字被当账单。
中文日期 `2026年11月1日 12:50:06` 月日不补零，用 `uuuu年M月d日 HH:mm:ss`（`yyyy` 是
year-of-era，无 era 会抛解析异常）；秒级正好接第 99 批 `RecordTimeText` 口径。

`isWechatTransfer` 覆盖 `已存入零钱 / 已收钱 / 对方已收钱` 与「只有 `转账单号`、无 `商户全称`」。
这类原文连商户全称和金额都没有，返回 **commitDraft = null**，只显示原文 + 提示；
MUST NOT 外推成收入（会虚增收入）、MUST NOT 外推成转账（没有对方账户）。

### 金额：唯一不可放宽的护栏

七笔实测（2 笔零钱通消费 + 2 笔银行卡/优惠消费 + 3 笔资金流转）全部没有实付金额。
`parseWechatExpense` 的 `readyForAutoCommit` **恒 false**，`missing` 必带「原文未给出实付金额」。
为覆盖渠道放宽门槛会直接撞铁律 2，不做。

第 2 类「原价 ￥30.00 + 优惠 ￥8.00」推导 22.00，填 `amountYuan/amountCents` 并置
`amountNeedsReview = true`，`warnings` 明写「由原价−优惠推导，是可改候选」。
**第 130 批翻转**：原写「`discountCents` 保持 null（算术不是原文实付校验）」——
该理由只适用于**候选实付**，不适用于原文明确给出的 `￥8.00`。
两者由 `原价 = 实付 + 优惠` 绑定，只要保留「改实付即清优惠」护栏即可同时成立。
现推导成立时填 `discountCents = dc`，草稿表单 MUST 在金额为空时也渲染
（第 88 批条件是 `amountYuan.isNotBlank()`，会吞掉微信全部草稿，本批移除）。

### 字段与复用

| 字段 | 规则 |
|---|---|
| 幂等 | `importSource=wechat` + `交易单号`/`转账单号` 后第一个 `^\d{20,}$`；`商户单号` MUST NOT 用（字母数字混合，已加单测） |
| 商户 | `商户全称` 值直接作标准名；全角括号不被账户正则误伤（单测锁住） |
| 账户 | `支付方式` 带 `(7375)` → 复用第 98 批 `stripCardKind`；`零钱通` 无尾号 → 纯名匹配，匹配不到留空由用户改 |
| 分类 | 微信无 `账单分类` → `categoryRoot=null`，由第 97 批 `inferCategoryId` 按对方推断 |
| 备注 | `商品` 值（停车/生活缴费/挂号）预填，方便核对 |
| 时间 | 三种标签 `支付时间 / 转账时间 / 收款时间` 取第一个有效值 |

### 被否决

后台剪贴板监听；为微信放宽金额门槛；把 `商户单号` 当幂等键；把资金流转外推成收入/转账；
用大模型补金额；新建「支付方式→账户」映射表；截图 OCR（用户已明确否决，系统截图进相册要清理）；
无障碍读屏（两年旧机电量约束）。

### 覆盖口径更正

检视报告里「自动落库覆盖窄」的结论本批后应改写为：**自动落库 1 个页面（支付宝账单详情）
+ 半自动草稿 1 个渠道（微信消费凭证）**，MUST NOT 写成「自动落库已覆盖微信」。


---

## 第 101 批：一点即达入口、剪贴板时序修复、草稿选择器（仍不归档）

### 触发：v0.2.79 真机三条反馈

1. 桌面「剪贴板记账」只能**长按主图标**唤出，长按不方便；
2. 从 shortcut 进来显示「未收到文本」，但点结果页「从剪贴板识别」却读得到；
3. 预填草稿里分类是**纯文本手输**、账户是「纯名 + 尾号」两个文本框，输错就 Rejected。

另外核查时挖出一个连带硬伤：`commitTextIntake:149` 无条件要求 `accountName` 与
`cardLast4` 都非空，而微信「零钱通」没有尾号 → 第 100 批说「匹配不到留空让用户改」
根本做不到，补完金额点保存必报「账户信息缺失」。**零钱通那类草稿一笔都存不进去。**

### 入口：三种启动统一识别

| 入口 | 实现 | 操作 |
|---|---|---|
| 独立桌面图标 | Manifest `activity-alias .ClipboardIntakeAlias` → `TextIntakeActivity`，自带 MAIN/LAUNCHER，label「剪贴板记账」 | **一点即达** |
| 桌面长按 shortcut | 保留 `clipboard_intake`，不删 | 长按（兼容旧习惯） |
| App 内按钮 | `TextIntakeActivity` 标题行常驻「从剪贴板识别（微信复制后用）」（三个 Tab 都可见）+ 记一笔页顶栏「剪贴板记账」 | App 内一步 |

`isClipboardLaunch(intent)` 统一判 `ACTION_CLIPBOARD_INTAKE` 或 `component.className == ALIAS_CLASS`，
MUST NOT 依赖 action 字符串区分来源。设置主菜单保持 6 张卡不新增（第 96 批口径）。

### 时序：读剪贴板 MUST 在窗口持焦点之后

根因不是 ROM 玄学：`extract()` 在 **`onCreate`** 里读 `primaryClip`，那一刻 Activity
还没 `onResume`、窗口没拿焦点；Android 10+ 只允许前台持焦点应用读，必返回 null/空。
用户手动点按钮时早已 resume，所以读得到。

- `extract()` 对剪贴板启动只返回 `"clipboard_pending" to ""`，**不再读**
- `onCreate` 置 `UiStatus("读取中", "正在读取剪贴板…")` 中间态，不再闪「未收到文本」
- `onResume()` → `window.decorView.post { maybeReadClipboard() }`（decorView.post 兜 ROM 差异）
- 应用锁：`lockCleared` Activity 级标记；`onUnlocked` 里触发，锁未解 MUST NOT 碰剪贴板
- `onNewIntent()`：Activity 已在前台再次被图标/按钮唤起时重置 `clipboardConsumed` 重读
- `maybeReadClipboard()` 一次性，`clipboardConsumed` 防记两笔
- `reloadClipboard()` 读空时给明确「剪贴板为空或不是文本」指引，不停在「读取中」

### 草稿页：保留轻表单，只换「手输」为「选择器」

**不换成 `RecordEditorDialog`**，三条硬约束：`RecordEditorViewModel:516` 保存走
`insertRecord(entity)` 不带 `importSource/sourceId`，换页会丢去重键；现有 preset 参数
只有 4 个，塞不下金额/时间/对方/备注/来源号/账户；轻路径会变重，撞铁律 3。

| 字段 | 之前 | 现在 |
|---|---|---|
| 分类 | 文本框手输一级名 | `CategorySelectDialog`（一级 + 二级），默认带出第 97 批按对方推断值，可改可清空 |
| 账户 | 纯名 + 尾号文本框 | `AccountSelectDialog`，带尾号唯一命中时预选，零钱通留空由用户选 |
| 来源号 | 可编辑 | `readOnly = true`，MUST NOT 改（幂等键） |
| 金额 / 对方 / 备注 | 文本框 | 保留 |

`TextIntakeCommitDraft` 加 `categoryId / categoryTouched / accountId` 三个带默认值字段。
`commitTextIntake`：有 `accountId` 时**直接用该 id**、跳过名称与尾号校验（零钱通靠它落库），
没选才回落 `resolveAccount`；分类新增最高优先分支 `categoryTouched -> categoryId`
（清空即留空，MUST NOT 再跑历史推断回填）；`withResolvedRoot` 仍统一重算 rootCategoryId。
Activity 的 DRAFT 分支用 `matchAccountId` + `inferCategoryId` 预填，用户改过才置 touched。

### 被否决

整个草稿换成记一笔页；`onCreate` 继续读剪贴板；后台 `OnPrimaryClipChangedListener`；
把来源号做成可编辑；为微信放宽金额门槛；无条件保留「账户信息缺失」校验；
再给设置一级加第 7 张卡。

### 口径不变

微信 `readyForAutoCommit` 仍恒 false；自动落库仍只 1 页（支付宝）+ 半自动草稿 1 渠道（微信）。
本批只修「入口好不好点、读不读得到、草稿能不能存」，**不改覆盖口径**。


---

## 第 102 批：四条真机反馈（仍不归档）

### 1. 金额强制小数

`MONEY_PARSE` 原为 `^(\d+)\.(\d{2})$`，草稿手输 `12` 直接报错。
改为 `^(\d+)(?:\.(\d{1,2}))?$`，`12` → 1200 分、`12.5` → 1250 分（右补零）。
**`MONEY_LINE`（原文抽取）仍严格两位小数**，MUST NOT 放宽：订单号、
「消费6.00元」、积分串都靠它挡在外面。手输与原文抽取是两条独立口径，
这次只动前者。

### 2. 已打开 App 时桌面图标点了没反应

根因是第 101 批给 `activity-alias` 加了 MAIN/LAUNCHER，但 `TextIntakeActivity`
仍是默认 `standard` + 与 `MainActivity` 同 `taskAffinity`。从桌面点 LAUNCHER，
系统只是把**已有主 task 切到前台**，既不新建 Activity，也不会回调 `onNewIntent`
（standard 下只有带 `SINGLE_TOP`/`CLEAR_TOP` 才触发）。于是第 101 批写的
`onNewIntent` 形同虚设。

修法：`TextIntakeActivity` 设 `launchMode="singleTask"` +
`taskAffinity="com.zwz.offlineledger.intake"`。桌面点图标会新建/切到独立 task，
已存在则清顶并走 `onNewIntent`。`onNewIntent` 同时补上**非剪贴板分支**
（第二次分享 / PROCESS_TEXT 要重新 `extract` + `triggerAutoCommit`），
否则修完图标又会冒出「第二次分享不刷新」。

### 3. 返回键直接退出，没有回 App 的入口

独立 task + `excludeFromRecents=true` 下，`finish()` 就是回桌面。
加两处：页面标题行常驻「← 返回主账本」按钮；`OnBackPressedDispatcher`
在**剪贴板/桌面图标启动**时 `startActivity(MainActivity)` + `finish()`，
在分享 / 文本选择菜单启动时保持 `finish()` 回原 App（不破坏原有返回语义）。
`lastLaunchWasClipboard` 由 `onCreate` 与 `onNewIntent` 共同维护。

### 4. 文本特征 → 分类可配规则

新增第五种指令 `文本分类 原文关键词 = 一级分类 > 二级分类`。
默认基线内置两条：`停车` 与伪关键词 `车牌号` → **养车 > 停车**
（清单 v3 里「停车」是养车下二级，id 3002，不是交通下）。
车牌用省份简称枚举 + `[A-Z][A-Z0-9]{5,6}` 匹配，命中 `苏A777XG`。
其余 key 走 `raw.contains(key)`，所以「停车场」直接被「停车」覆盖。

`TextIntakeInspector.from()` 统一把命中路径注入 `commitDraft.textCategoryLabel`，
不侵入支付宝 / 微信 / 资金流转三条分支；资金流转 `commitDraft=null` 自然跳过。
`LedgerRepository.resolveCategoryByPath` 把路径解析成 `(categoryId, rootCategoryId)`，
找不到 / 归档 / 类型不符返回 null，MUST NOT 猜。

**优先级**：`categoryTouched` > 文本特征规则 > 历史推断 > 账单分类映射 > 留空。
把文本规则放历史之前，是因为「停车 / 车牌」是本次内容强信号，
比「这家商户上次记成什么」更准；默认无命中时与第 97 批行为完全一致，零回归。
草稿页预填与自动落库共用同一解析函数。

**可配性**：同名 key 覆盖默认目标；写 `文本分类 停车 = 留空` 软禁用
（找不到该分类即跳过）；AI 只需回一行 `文本分类 话费 = 日常`。
提示词文档与 `RULE_PROMPT` 同步为「五种格式」。

### 被否决

放宽 `MONEY_LINE`（会把订单号当金额）；用大模型做文本分类（幻觉 + 不需要）；
把文本规则做成独立持久化映射表（第二份状态，规则覆盖层已够）；
把文本分类塞进自动落库门槛（新场景会降级，反而更烦）；
所有来源一律返回主账本（分享进来应回原 App）；用 `finish()` + 再启动主 App
但不加 `CLEAR_TOP`（会叠一层）。

### 口径不变

微信 `readyForAutoCommit` 仍恒 false；自动落库仍 1 页（支付宝）+ 半自动草稿
1 渠道（微信）。本批只修可达性、可放弃、可预填，不改覆盖口径。


## 12. 第 128 批：两处翻转与一个生命周期边界

### 12.1 来源号从只读改成可编辑

第 101 批把「来源号可编辑」列为被否决方案，理由是它是幂等键。
这个理由**现在不成立了**：可编辑不等于可随便填。
`commitTextIntake` 依旧拿 `importSource + sourceId` 做复合唯一键去重，
使用者改的是「用哪个键」，不是「要不要去重」。
真实场景是补齐复制内容里缺失的字段、以及支付宝 / 微信之外的来源
（京东 / 云闪付 / 现金票号）需要一个能自己登记的编号。
原文依旧只在内存，账本里只多两个短字符串。

**单一出口**：`RecordSourceRules.normalize()` 管「成对填写或成对留空」，
`RecordDao.countByImportSourceExcept()` 管编辑态排除自身查重。
MUST NOT 让 SQLite 唯一索引抛原始异常给使用者。

### 12.2 编辑保存抹掉来源元数据（真 bug，不是显示问题）

`RecordEditorViewModel.save()` 重新构造 `RecordEntity(...)` 却没带
`importSource` / `sourceId`，`EditorState` 里也压根没有这两列；
`load(recordId)` 读出 `r` 后同样没回填。
于是 `updateRecord()` 整行写回，两列被 Kotlin 默认值 `null` 覆盖。
详情页是 `if (row.importSource.isNotBlank())` 才显示来源，自然就「没了」。

结果页那颗「一键改分类」走 `updateRecordCategory()` 的 `r.copy(...)`，
**不会**丢来源 —— 丢的只有普通「编辑流水」路径。排查时差点被这个
「一半路径正常」的假象带偏。

### 12.3 第二次点桌面图标为什么识别不到

第 102 批加了 `singleTask + 独立 taskAffinity`，解决的是
「主 App 已打开时点图标没反应」。本轮是另一个边界：
**同一个 `TextIntakeActivity` 窗口仍在前台 / 被重新切前**。

两个叠加原因：

1. `onNewIntent` 里直接同步 `maybeReadClipboard()`。
   `onNewIntent` 早于窗口持焦点，读到空 → `source = "empty"`、
   `clipboardConsumed = true`、显示「未收到文本」。
   随后 `onResume` 因为 consumed 护栏直接 return，不再补读。
   这正是第 101 批已经修过一次的「onCreate 读必空」，
   第 102 批在 onNewIntent 又踩了一遍。
2. 部分 ROM 只把已有窗口切前，**不回调 `onNewIntent`**，
   `clipboardConsumed` 还停在 true，`onResume` 同样不读。

修法分三层：

| 层 | 做法 |
|---|---|
| 时机 | `onNewIntent` 不再同步读，改为 `window.decorView.post { maybeReadClipboard() }`；Activity 已在前台时系统不再回调 `onResume`，所以必须自己 post 一次 |
| 兜底 | `onPause` 递增 `foregroundSession`；`onResume` 按「armed / 首次 pending 未消费 / 新前台会话且已消费过」三种情况统一重读 |
| 护栏 | `maybeReadClipboard()` 的 `clipboardConsumed` 仍保证一次只读一次；`reloadClipboard()` 读完清 `clipboardPending` |

不注册 `OnPrimaryClipChangedListener`、不加权限、不后台监听；
只在用户显式点入口 / 切回本入口窗口时读。同一份原文重复读由复合唯一键挡住。

### 12.4 明确未动

`AppDatabase.version = 12` / `Migrations.ALL` / 备份 DTO 与信封 /
CSV 列定义 / `commitTextIntake` 写入口 / 统计口径 / 金额精度 /
4 Tab / 三条铁律 / 原文内存态口径 / `FLAG_SECURE` / 零新增依赖。


## 13. 第 128 批交付结果

单次提交 `cb0cd513`（39 文件，其中 3 个新增），
push CI `47079146031` 全绿，release `47080237440` 全绿，
tag `v0.2.107`，附件 3,722,896 B，坚果云 success。
无编译失败、无回滚、无二次修复。

**实现期三处值得记的修正**：

1. 静态脚本最初把 `'tagChip,\n                sourceChip'` 写成 Python 字符串里的
   真实换行，落盘后成未闭合字符串，语法错。改用 raw string 写脚本文件并
   统一用 `\\n` 字面量。
2. `check_record_source.py` 用 `'android.permission.INTERNET' in manifest` 判权限，
   但 Manifest 注释里本来就写着「不声明 INTERNET」，误报。
   改成与 `check_record_layout.py` 同款：正则只匹配真正的 `<uses-permission>` 行。
   **写「不得出现 X」的断言前，先确认 X 会不会作为说明文字合法出现。**
3. `onNewIntent` 的「MUST NOT 同步读」断言按缩进精确匹配
   `            maybeReadClipboard()`，避免把 `decorView.post { ... }` 里的
   同一调用误判成同步读。

另有一条设计上的取舍：快捷填入写 `alipay` / `wechat` **原值**而非中文
「支付宝 / 微信」。若写成中文，同一订单号会因来源名不同而绕过
`records(importSource, sourceId)` 复合唯一索引，重复分享就会记两笔。
**开放幂等键让用户编辑，前提是与既有落库值口径一致** —— 这是 §12.1
「可编辑不等于取消幂等」之外必须补的一条。


---

## 第 130 批：微信原文优惠不再被丢弃（v0.2.109，仍不归档）

### 触发

使用者贴出一笔微信话费充值原文（`原价 ￥15.00` / `优惠 中行财富节5元优惠￥5.00`），
反馈「从剪贴板复制没有自动填充优惠信息，金额也推断出来了」。
核查确认：识别成微信、金额 10.00 推导正确、原价与优惠**都抽到了**，
但优惠只被当成算实付的中间量，`parseWechatExpense` 里
`discountCents = null` 是硬编码的，于是草稿与落库都丢掉优惠。

### 为什么第 100 批的理由不再成立

| 对象 | 第 100 批判定 | 第 130 批判定 |
|---|---|---|
| 实付 10.00 | 由 `15 − 5` 推导，**候选**，必须人工核对 | 不变，仍是候选，微信仍永远只到草稿 |
| 优惠 5.00 | 一并置 null（「算术不是原文实付校验」） | **原文明确文本**，不是候选，应随草稿保留 |

第 100 批把「不能把候选实付当确认值」的护栏，误扩到了一个本来就是原文真值的字段。
`commitTextIntake` 本来就调 `ExtraAmountRules.validate`（第 129 批后只校验 `d > 0`），
`500` 直接放行 —— **落库路径一行不用改**，改的只是「草稿里带不带优惠」。

### 改 / 不改

| 改 | 不改 |
|---|---|
| `discountCents = dc` 随草稿保留 | 微信 `readyForAutoCommit = false`（金额是图片） |
| 结果页 InfoCard 三行术语对齐第 129 批 | 资金流转类 commitDraft = null |
| 草稿页只读三行摘要 + 单向「清除优惠」按钮 | `importSource=wechat` + `交易单号` 幂等键 |
| 改实付 / 点清除 → 丢弃优惠，保住恒等式 | 原文不入库、表结构 / `version 12` / `Migrations.ALL` |
| 两处单测断言翻转 + 新增真机原文单测 | 统计口径、第 129 批优惠校验、零新增依赖与权限 |

### 草稿页为什么不加输入框

第 129 批刚把「优惠」做成记一笔里的可编辑字段，但**自动记账草稿页的目标是核对，不是二次录入**。
再加一个金额输入框会让用户自己算 `原价 = 实付 + 优惠`，正是最容易出错的地方。
只读三行 + 单向清除，信息量与交互成本都最低：看着对就保存，不对就改实付（自动清优惠）或点清除。

### 被否决

为带优惠放宽微信自动落库门槛；把优惠塞进 `note`；草稿页加第二个金额输入框；
用原价当主金额（第 67 批已否决）；按新实付反推优惠（会篡改原文真值）。


---

## 13. 第 130 批交付结果与实现期修正

实现提交 `ffb317b3`（37 文件，0 新增），首推 CI `47105578704` **FAILED**，
修复提交 `790975f8` 后 push CI `47106311362` 全绿，
release `47107228478` 全绿，tag `v0.2.109`，附件 3,722,896 B，坚果云 success。
**无业务代码回滚，只有一次单测结构修复。**

### 13.1 首推失败：`initializationError` 是结构错误不是断言错误

`Task :app:testDebugUnitTest FAILED` / `WechatTextIntakeTestKt > initializationError`：
新增单测通过「追加到文件末尾」落盘，而 `WechatTextIntakeTest.kt` 末尾是
class 的闭合 `}`，于是 `@Test` 变成了 **top-level 函数**。
Kotlin 编译能过（top-level 函数合法），但 JUnit4 扫描时找不到
`WechatTextIntakeTestKt` 对应的测试类，直接抛 `initializationError`。

**教训**：往 `.kt` 文件 `A()` 追加内容前，MUST 先确认最后一个非空行是不是
class 闭合括号。批量续跑脚本的 `PRECHECK` 目前只验「锚点存在」，
不验「追加点结构」—— 下次加测试应把新函数插到闭合括号**之前**，
或追加后立刻做一次「大括号平衡 + `@Test` 是否都在 class 内」的自查。
本批修复后已补：`braces 19/19`、`@Test` 11 个、文件尾为 `}`。

### 13.2 版本号全局替换误伤了断言串

把所有 `scripts/*.py` 里的 `0.2.108` 批量换成 `0.2.109` 时，
刚写入 `check_text_intake.py` 的文档锚点 `"v0.2.108 真机回填"` 也被换成了
`"v0.2.109 真机回填"`，而文档里仍是 `v0.2.108` → 静态检查红一条。
改成不含版本号的 `"真机回填（2026-12-03）"` 后全绿。

**教训**：**断言里描述历史批次的字符串 MUST NOT 含当前版本号**，
否则每次升版本都会被全局替换误伤。第 129 批的教训是「替换前验锚点」，
本批补一条「替换后验语义」—— 两者不是一回事。

### 13.3 一次「护栏越界」的完整留痕

第 100 批 → 第 130 批的翻转已写进 §12、proposal、`reporting-ui` delta、
主 spec、提示词文档、`project.md`、活文档 §7.111、`check_text_intake.py`，
两处 `assertNull(d.discountCents)` 全部翻成 `assertEquals(...)`。
**没有悄悄改掉旧结论**：design 第 358–360 行保留了原文，
后面紧跟「第 130 批翻转」及「候选只指实付、真值应保留」的理由表。
