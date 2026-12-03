# 设计：余额调整记录可用性收口（第 131 批）

## 触发与现状盘点

| 位置 | 改前 | 改后 |
|---|---|---|
| 账户详情 ⋮ | 对账 | **余额调整** |
| `ReconcileDialog` 标题 | 对账 · 账户名 | **余额调整 · 账户名** |
| 指标卡 | 余额校准 N 笔 | **余额调整 N 笔** |
| 折叠列表 | 余额调整记录 | 不变 |
| 设置页阈值 | 对账尾差阈值 | **余额调整尾差阈值** |
| 锚点展示 | 上次对账 | **上次核对** |
| 关于页 | ⋮ 里的「对账」仍是余额校准 | ⋮ 里的「余额调整」是余额校准 |
| 资产页「本期对账」/ 历史账单「逐期对账」 | 银行账单口径 | **保留**，不是本功能 |

**显式翻转留痕**：归档 change `2026-12-02-credit-billing-cycle/proposal.md` 第 17、
21–23 行写「4A 新功能命名『账单周期 / 历史账单』，⋮ 原『对账』仍是余额校准 /
4A 把两者分开命名，不改名、不合并」。当时是为了避开一羽「对账模式」把**新功能**
改名，原入口保留；结果一名三态，还得靠关于页专门解释。本批把功能侧全部统一为
「余额调整」，银行账单侧继续用「对账」，两边不再互相借词。

**不新建独立入口**：仍是账户详情 ⋮ 里同一项、同一个 `ReconcileDialog`，
零 route、零菜单增删，避免第 105 批 3A「全部收敛到详情页 ⋮」被推翻。

## 改实际余额会发生什么（答疑口径，写进文档）

`LedgerRepository.reconcile()` 一个事务三步：

1. `delta = 实际 − 账面`；`delta != 0` 时往 `balance_adjustments` 插一条
   （`deltaCents / memo / source / createdAt=now / isRevoked=false`）——
   **不写 `records` 表**；
2. `rebuildAllBalancesInternal()` 全量重算，真相源 =
   `期初余额 + 流水聚合 + 未撤销校准`，结果正好等于输入的实际余额；
3. `updateReconciliationAnchor(accountId, now, actual)` 推进锚点，
   **只用于缩小核对范围与展示，MUST NOT 参与余额计算**。

差额 0 → 不生成记录、仍推进锚点；`≤ 阈值`（默认 1.00 元，设置页可配）→ 一键校准；
`> 阈值` → 默认「先核对」进 `ReviewDialog` 反查锚点后流水，「仍要校准」需备注必填
+ 二次确认。校准不进支出明细 / 分类统计 / 月报 / 年报，只叠加到账户余额。

## 撤销：漏做的二次确认 + 设计留痕没给出口

改前行内是裸 `TextButton` → `vm.revoke()` → `UPDATE isRevoked=1` + 重算，
中间没有任何确认；而同文件「清理已完成分期」「删除账户」都有标准 `AlertDialog`。
`reload()` 取 `byAccountId()`（不过滤 `isRevoked`），所以行还在、加一行「已撤销」；
`if (!a.isRevoked)` 让按钮消失；DAO 只有 `insert / allActive / all / revoke / clear /
byAccountId / byId`，**没有 update、没有按 id 删除** —— 于是既不能编辑、
不能删、也不能恢复。

留痕不能简单删掉：`reconciliation/spec.md` 第 335–340 行 Scenario 明确
「THEN 该记录标记为已撤销 / AND 余额回到校准前数值」，第 349 行理由写
「语义要可追溯、可回退」。所以本批：

- 撤销补二次确认，文案写明「余额回到未校准数值、记录保留为已撤销」；
- 已撤销行补「彻底删除」+ 二次确认，`DELETE ... WHERE id = :id AND isRevoked = 1`，
  Repository 事务内 `byId` 校验 + `require(a.isRevoked)` + 删除 + 重算余额；
- 已撤销行本就不参与余额计算，删除后余额不变，弹窗写明这一点；
- **不做「编辑差额」**（会篡改历史真相源）、**不做「恢复」**（要重定义余额与锚点）。

## 操作时间：字段早有，UI 漏渲染

`BalanceAdjustmentEntity.createdAt` 与 `BackupAdjustment.createdAt` 一直存在，
`reconcile()` 也写了 `System.currentTimeMillis()`，但列表只渲染
「`+差额 元 · source`」与「备注 · 已撤销」。第 331 行 spec 原文就要求
「差额 / 备注 / 时间 / 是否已撤销」——这是 spec 违背，不是新功能。

用 `RecordTimeText.detail(createdAt, false)` 显示到分钟（与详情页同款纯 JVM 出口），
`createdAt <= 0` 显示「时间未记录」。**不造秒级假精度**。
若以后要「撤销于 xx」，实体只有 `createdAt + isRevoked`，需 `version 13` +
Migration + 备份 DTO 升版 + 兼容测试，本批明确不做。

## 已知但本批不修：锚点不回退

`revokeAdjustment()` 只做 revoke + 重算，**不回退** `lastReconciledAt` /
`lastReconciledBalanceCents`。撤销后「上次核对」仍停在旧时间、
`lastReconciledBalanceCents` 还停在校准后的值，与当前余额对不上；
下次打开「余额调整」，`anchorAfterCount` 仍按旧锚点算。锚点没有历史表，
「回退到哪」需要单独定义（回上一条校准时间 / 清空 / 保留展示但标注已撤销）。
本批只在 design 与 project.md 登记，不改代码，避免范围扩散。

## 被否决方案

| 方案 | 否决理由 |
|---|---|
| 撤销即硬删、列表消失 | 需翻转 spec「标记为已撤销」Scenario，语义丢失 |
| 把校准塞回 `records` 表当一笔流水 | 第 349 行理由已否决：不能在支出明细里伪装成消费 |
| 已撤销行加「编辑差额」 | 篡改历史真相源，重算结果不可追溯 |
| 已撤销行加「恢复」 | 余额与锚点都要重定义，超出本批 |
| 为显示时间新增表字段 | 现有 `createdAt` 零改表即可，改表无收益 |
| 术语只改一半（只改入口） | 正是本批要修的病 |
| 给「余额调整」另建一级菜单 / 独立页面 | 推翻第 105 批 3A 收敛结论 |


---

## 第 131 批交付结果与实现期修正（12.1 / 12.2）

实现提交 `9fd3fc97`（42 文件，5 新增），首推两个 workflow 直接 failure，
修复提交 `1f3ca5f9` 后 push CI `47121484094` 全绿，
release `47122707329` 全绿，tag `v0.2.110`，附件 3,722,896 B，坚果云 success。
**无业务代码回滚，只有一次 workflow 缩进修复 + 一处旧静态断言同步。**

### 12.1 旧断言锁死了改名

全量静态检查首跑唯一 FAIL 来自 `check_installment.py` 第 169 行：
`for k in [..., "Text(\"对账\")", "Text(\"编辑账户\")", ...]`
—— 第 105 批把 ⋮ 菜单项写进了静态清单。改术语时 MUST 连
`check_installment.py` / `check_billing_cycle.py` 的 4A 断言一起改，
否则「跑通 CI」和「术语统一」会互相打架。
**判据**：改任何 UI 字面串前，先在 `scripts/` 里搜该串是否出现在断言里。

### 12.2 `run: |` 块缩进：第四类「插入点结构」坑

把 `python3 scripts/check_balance_adjustment.py` 插到
`.github/workflows/build.yml` / `release.yml` 的静态检查 `run: |` 块时，
用了脚本里顺手的 4 空格，而相邻命令是 **10 空格**。
GitHub 直接判定 workflow YAML 解析失败，两个 run 名字退化成
`.github/workflows/build.yml` / `release.yml`，**根本没起编译 job**——
这类失败在 annotations 里只有 Node.js 20 弃用提示，看不出真实原因，
必须回到本地 `yaml.safe_load` 才能定位。

修复后本地校验：两文件 `safe_load` 均 OK（jobs `build` / `release`），
插入行与上一行缩进完全一致。

把三批教训排在一起，是同一类病的不同面：

| 批次 | 插入 / 替换对象 | 必须先验的「结构」 |
|---|---|---|
| 第 129 批 | 精确替换锚点 | 锚点串是否存在、缩进是否逐字一致 |
| 第 130 批 | 往 `.kt` 追加新 `@Test` | 文件末尾是不是 class 闭合 `}` |
| 第 130 批 | 全局升版本号 | 断言里描述历史批次的串 MUST NOT 含当前版本号 |
| **第 131 批** | 往 workflow `run: |` 插命令 | **相邻行的实际缩进** |

**写进流程**：今后凡是用脚本往结构化文件（YAML / Kotlin / Markdown 表格）
插行，PRECHECK 不只要验「锚点存在」，还要验「锚点所在块的缩进 / 层级」。
本批新脚本 `check_balance_adjustment.py` 已断言双 workflow 都挂了脚本，
但**没有**断言缩进——下一批可补一条 `yaml.safe_load` 级的 workflow 语法校验
（现有 `check_workflow_syntax.py` 只查脚本清单，不解析 YAML）。


---

## 第 132 批（方案 D）：为什么选「记录存快照」而不是「清空 / 历史表」

### 四种方案回头看

| 方案 | 判断 |
|---|---|
| A 删光记录即清空锚点 | 能解决测试场景，但「清空」是粗暴近似：中间若做过一次账实相符核对就一起丢了 |
| B 只藏展示 | `anchorAfterCount` / Review 默认下界仍按旧锚点算，误导更隐蔽，否决 |
| C 加「清除锚点」入口 | 语义干净，但多一个入口，使用者前面明确不喜欢入口泛滥 |
| **D 记录存校准前快照（拍板）** | 每条调整知道自己把锚点从哪推到哪，逆序撤销可逐条精确回退；无需历史表、无需新 UI |

### 关键设计：`hasAnchorSnapshot` 为什么不能省

`anchorBeforeAt` / `anchorBeforeBalanceCents` 都是 `Long?`。
「校准前从未核对过」也是两个 `null`，和「v0.2.110 老数据没有这两列」
在 SQL 里**长得一模一样**。若只凭 `beforeAt == null` 决定回退，
就会把「老数据撤销」误判成「清空锚点」，静默抹掉用户已有的核对记录。
所以必须有一个 `Boolean` 显式区分「有快照、值就是 null」与「没快照」。

### 为什么回退放在「撤销」而不是「彻底删除」

- 撤销的语义本来就是「回到校准前」：余额回去、锚点也该回去，
  两者由同一次 `withTransaction` 保证原子性。
- 删除只是清理一条**已撤销**的留痕行，它不参与余额计算，
  再改锚点等于二次回退，会覆盖「撤销之后又做的新校准」。
- 逆序撤销多条时完全自洽：B 回到「A 推进后」，A 回到「测试前」；
  `AnchorRollbackTest` 第 5 个用例锁住这条。

### 为什么不做锚点历史表

spec 第 230、240–245 行：**差额 0「账实相符」也推进锚点、不生成调整记录**。
若建 `reconciliation_anchors` 历史表，这类核对会产出一批
「列表里看不到、没有删除入口」的行 —— 正是第 131 批刚修掉的僵尸行，
换个表再犯一次。所以快照挂在 adjustment 行上，天然随行的生命周期走。

### 改表 / 备份 / 升级口径

| 项 | 值 |
|---|---|
| `AppDatabase.version` | `12 → 13` |
| `Migrations.ALL` | **保持 emptyArray()**，不注册（使用者：还是测试数据、不考虑升级） |
| `MigrationContractTest` | `ALL.isEmpty()` 断言零改动 |
| `BackupSchema.CURRENT` | `11 → 12`，`MIN_SUPPORTED` 仍 `1` |
| 新 DTO 字段 | 全部带默认值，v11 及更早备份缺键 → `hasAnchorSnapshot=false` → 撤销不动锚点 |
| 装包 | **MUST 卸载重装**；覆盖安装会因 TableInfo 不一致开库失败 |

沿用第 30 / 43 / 60 / 67 / 75 / 82 批稳定版前口径：升 version 只为让 Room
明确拒绝旧库，避免 identity 校验在 TableInfo 处隐晦崩溃。

**备份往返的一个反直觉点**：`accounts` 表里带 `lastReconciledAt`，
所以「卸载前导出测试库 → 重装后导入」会把测试锚点又带回来。
想要干净账本就别导这份备份，这和预制分类「导入旧备份会整表覆盖」是同一类。

### 被否决的其它写法

| 写法 | 否决理由 |
|---|---|
| 每次删除都按「当前是否还有记录」重算锚点 | 撤销之后又做新校准时会被误清 |
| 用 `createdAt` 当锚点时间反推 | 锚点是 `reconcile()` 的 `now`，差额 0 的核对根本没有 createdAt 可推 |
| 把锚点改成从 `balance_adjustments` 派生 | 推翻「账实相符也推进锚点」与 ReviewViewModel 的 SQL 下界设计 |
| 为回退写 12→13 Migration | 使用者明确不考虑升级；且稳定版前冻结 ALL，写了也不执行 |


---

## 第 132 批交付结果（12.3）

实现提交 `1b8d2a13`（46 文件、2 新增），push CI `47133258649` 全绿
（**单次提交、无修复**），release `47134662742` 全绿，tag `v0.2.111`，
附件 3,722,896 B，坚果云 success。

对比第 131 批的首推 YAML 缩进失败，本批没有重蹈：新静态脚本
`check_balance_adjustment.py` 早在第 131 批就挂进双 workflow，本批只改它
的内容、**不再往 workflow 插任何行**，因此不存在「插入点缩进」风险。
新增的 Kotlin 文件是独立文件（`AnchorRollback.kt` / `AnchorRollbackTest.kt`），
不往已有 `.kt` 尾部追加 `@Test`，也绕开了第 130 批 class 闭合位置那类坑。

**唯一一批实现期修正**是 10 个静态断言 FAIL，全部属于「版本允许集合 /
旧文案」的同步成本，与业务代码无关：

| 类别 | 数量 | 涉及脚本 |
|---|---|---|
| `version = N` 允许集合 | 9 | cutoff / cycle / extra_amount / filter_chips / firefly_mapping / installment / record_layout / stats_merge / virtual_books（另加 apply 主脚本已提前改的 IA / timeline / record_tags） |
| 第 131 批旧弹窗文案断言 | 1 | `check_balance_adjustment.py` |

已写进活文档 §7.113：**改表 + 备份升版时，静态脚本里的版本断言往往是
最大的一批改动**，升版前先全局搜 `version = ` / `CURRENT`，别等 CI 红一条改一条。
另有一条更小的：把断言串从「完整整句」换成「半句」时，
MUST 检查半句末尾在源码里是否紧邻引号（本批第一次修正就因为
源码是 `…校准前，记录保留为…` 而 `前"` 匹配不上，白跑一轮）。
