# 技术设计：polish-transfer-pair-row-detail-and-layout（第 184 批）

## 1. 现状（核查结论）

| 位置 | 现状 |
|---|---|
| `DetailScreen.kt:5,241` | `import com.zwz.offlineledger.ui.components.RecordRowCard`；明细 Tab 调 `RecordRowCard(row = row, onClick = ...)`，由 `DayHeader` 供日期 |
| `RecordRowCard.kt` | 第 106 批「明细列表行单一渲染出口」；内联 `val account = accountLabel(row.fromAccountName, ...) ?: accountLabel(row.toAccountName, ...) ?: "-"`；第三行 `text = timeLabel + " · " + account`、`maxLines = 2` 无 overflow；金额列 `Modifier.width(92.dp)`；`category = row.categoryName ?: "转账"`；`ListDivider(Modifier.padding(horizontal = 16.dp))` |
| `RecordListRowCard.kt` | 第 168 批「唯一公共行出口」（服务统计独立页 / 账户内嵌速览 / 账户全量页 / 账单周期明细页）；第 183 批改为 `fromAccount` / `toAccount` + `type == RecordType.TRANSFER` 分叉；第三行 `text = (if (showDate) MonthRange.dateLabel(row.localDate) + " · " else "") + timeLabel + " · " + account`、`maxLines = 1` + Ellipsis；`category = row.categoryName ?: "未分类"` |
| `core/AccountLabel.kt` | 第 63 批「账户显示名唯一实现」：`accountLabel(name, last4)` 拼 ` (1122)` 且防旧库双后缀；`stripAccountCardSuffix` 互逆。纯 JVM、零依赖 |
| `MonthRange.dateLabel()` | 返回 `%04d-%02d-%02d` 全宽 10 位，如 `2026-12-21` |
| `CategoryDisplay.resolve()` | 「一级 / 二级」拼接只用于筛选 chip / 统计；DAO 列表投影的 `categoryName` 是叶子名 |
| `unify-record-list-pages/design.md` §6 / §9 | §6「明细 Tab 本批零改动」，§9 二期登记「明细 Tab 迁到 `RecordListRowCard(showDate = false)` + `DayHeader` 保持」，前置条件「公共组件稳定跑过一个版本、真机无回归后再迁」 |
| `check_record_list_pages.py:37,96` | 正面锚点含第 183 批加的 `" → "` / `type == RecordType.TRANSFER`；`:96` 锁 `RecordRowCard(row = row`（「明细 Tab 本批 MUST 零改动（二期迁移登记）」） |
| `check_transfer_pair_row.py` | 只读 `RecordListRowCard.kt`（变量 `card`），锁 `" → "` / `type == RecordType.TRANSFER` / `timeLabel + " · " + account` / `maxLines = 1`；**从不读 `RecordRowCard.kt`** —— 第 183 批漏检明细 Tab 的直接原因 |
| 第 183 批活跃 delta | `polish-filter-help-keyword-transfer-row/specs/reporting-ui/spec.md` 的 ADDED「转账流水行同时显示转出与转入账户」锁「第三行 SHALL 保持 `maxLines = 1` + Ellipsis 与 `showDate` 前缀口径」「MUST NOT 新增第四行、MUST NOT 塞进 secondary 行」 |
| 主 spec `:5512` | 第 183 批合并进来的同名 Requirement 正文（同上口径） |
| 活文档 §7.174 表格 | 写死「改第 168 批单一公共行出口一次，明细 Tab / 账户页 / 统计独立页 / 账单周期明细页一起生效」——**错误结论**，需翻转 |
| 第 183 批 `design.md` | §1 现状表只列 `RecordListRowCard`、§2.4 标题「公共出口改一次」、§5 真机边界未区分两处组件；属**范围核查不完整**，未写「明细 Tab 一起生效」这句话（留痕须如实，不得事后编造一句再改） |

活跃 16 个 change（含本批前置的第 183 批）的 delta Requirement 标题已比对：本批 3 条 ADDED 全用**新标题**，不与活跃 delta 撞名；但第 183 批活跃 delta 的同名 Requirement 措辞与本批结论**直接冲突**，按 §7.119 / §7.120 走「当场修订 + 翻转断言 + 留痕」。

## 2. 方案

### 2.1 共享账户组合出口（修「改一处等于没改」）

在 `core/AccountLabel.kt` 追加纯 Kotlin 函数，与 `accountLabel()` 同一文件同一真相源：

```kotlin
/** 第 184 批：流水行账户显示的唯一组合出口。两套行组件 MUST 共用。 */
fun accountPairLabel(
    isTransfer: Boolean,
    fromName: String?, fromLast4: String?,
    toName: String?, toLast4: String?
): String {
    val from = accountLabel(fromName, fromLast4)
    val to = accountLabel(toName, toLast4)
    return when {
        isTransfer && from != null && to != null -> "$from → $to"
        else -> from ?: to ?: "-"
    }
}
```

- 两组件都删掉内联 `val account = accountLabel(...) ?: accountLabel(...) ?: "-"`，改为
  `val account = accountPairLabel(type == RecordType.TRANSFER, row.fromAccountName, row.fromAccountLast4, row.toAccountName, row.toAccountLast4)`；
- 明细 Tab 继续用 `RecordRowCard`，`DetailScreen.kt` / Paging3 / `DayHeader` / 组合筛选 / 撤销与批量编辑零改动；`check_record_list_pages.py:96` 的「明细 Tab 本批 MUST 零改动」断言**保留不动**，正是「不做二期迁移」的静态证据；
- 纯 JVM 单测 `app/src/test/java/com/zwz/offlineledger/core/AccountPairLabelTest.kt` 覆盖：转账双账户带卡号、非转账只取转出、转账缺转入不出现 ` → -`、只有转入（收入）、两侧都无回退 `"-"`、旧库 name 已带后缀不重复拼。

> 为何放 `core` 而非 `ui/components`：纯 Kotlin 无 Compose 依赖，可直接纯 JVM 单测；与 `accountLabel` 同为「显示名单一下沉」的第 63 批口径，MUST NOT 在 UI 或 SQL 里再拼一遍。

### 2.2 行结构收敛（修「长名被裁」）

两套组件统一为「主标题 / 分类·对方·备注（secondary，不动）/ 时间行 / 账户行 / 标签」：

```
时间行：text = (if (showDate) MonthRange.dateLabel(row.localDate) + " · " else "") + timeLabel
        maxLines = 1, overflow = TextOverflow.Ellipsis, labelSmall, Neutral
账户行：text = account
        maxLines = 2, overflow = TextOverflow.Ellipsis, labelSmall, Neutral
```

- `RecordRowCard` 无 `showDate`，时间行就是 `timeLabel`；`RecordListRowCard` 保留 `showDate` 参数与日期前缀口径；
- 账户行用满中间列宽度（`RecordRowCard` ≈186dp、`RecordListRowCard` ≈237dp），不再和 `2026-12-21 · 19:08` 抢空间；`招行储蓄卡 (1122) → 花呗 (3344)` 约 24 字宽，2 行足够；
- `heightIn(min = 60.dp)`、`.clickable`、padding、≥40dp 可点区一律不动，只在长名时增高；净增约一行 `labelSmall`（≈16dp），这是「账户独占一行」的固有代价；
- **分类留在 `secondary` 行一字不动**：`category` 变量、`category.takeIf { primary != category }`、`listOfNotNull(...).joinToString(" · ")`、两套组件各自的「转账」/「未分类」回退都不改；时间行 MUST NOT 混入分类或账户；
- 主标题回退链、`partyTag`、`TagChips`、方向箭头 `←/→/⇄/↩`、accent、金额配色、`signedAmount` / `amountColor`、`LedgerType.AmountRow`、划线原价、优惠手续费标签、金额列 `width(92.dp)`、`ListDivider` 全部零回归。

### 2.3 「分类并进时间行」的评估结论（使用者追问）

| 维度 | 明细 Tab `RecordRowCard` | 独立页 `RecordListRowCard` |
|---|---|---|
| 中间列可用宽 | ≈186dp（右列固定 92dp） | ≈237dp（右列自适应） |
| 时间前缀 | `19:08` ≈45dp → 余 ≈141dp | `2026-12-21 · 19:08` ≈105dp → 余 ≈132dp |
| 常见叶子分类 2–4 字（22–44dp）+ 分隔符 | 宽松 | 宽松，但 6 字中文 + 分隔符 ≈81dp 时已接近临界 |

**会太挤吗**：独立页会——`labelSmall` 11sp 下长分类名与固定 10 位日期前缀共用 ≈132dp 余量，任一稍长即 Ellipsis；明细 Tab 不挤。同一改动两个页面一个宽松一个会裁，正是上批「只改了资产页」那种分叉的温床。

**是否合适**：不合适。① 分类与交易对方、备注同属"这笔钱是什么"，拎去跟时间绑会把 `secondary` 行拆散、等于把第 183 批刚治好的「元信息混排」换个位置再犯；② 转账态公共出口会冒出 `2026-12-21 · 19:08 · 未分类`，对账时最不需要的一行字还跟时间抢宽度（`RecordRowCard` 回退「转账」因 `primary` 同值不显示，两套口径又分叉）；③ 本批已要为「账户独占一行」翻第 183 批 delta 的 `maxLines` / `MUST NOT 新增第四行` 条款，分类再动就得连 `secondary` 结构一起翻，一个显示问题扩成跨两层重写。

### 2.4 当场修订第 183 批活跃 delta（§7.119 / §7.120 硬要求）

对 `polish-filter-help-keyword-transfer-row/specs/reporting-ui/spec.md`：
- 同名 ADDED Requirement「转账流水行同时显示转出与转入账户」正文改为：「两套流水行组件 SHALL 共用 `accountPairLabel` 单一出口，TRANSFER 且两账户都在时账户行给出 `转出 → 转入`」；把「第三行 SHALL 保持 `maxLines = 1` + Ellipsis 与 `showDate` 前缀口径、MUST NOT 新增第四行、MUST NOT 塞进 secondary 行、MUST NOT 撑高既有行高下限」翻转为「时间行与账户行分离：时间行 `maxLines = 1` 只承载 `showDate` 前缀 + `timeLabel`；账户行独占一行、`maxLines = 2` + Ellipsis；`heightIn(min)` 与可点区不变，MUST NOT 把账户并回时间行 / secondary 行」；
- 「转账行一眼见两账户」Scenario 的 THEN 从「第三行显示 `HH:mm · 招行储蓄卡 (1122) → 花呗`」改为「账户行显示 `招行储蓄卡 (1122) → 花呗`、时间行只 `HH:mm`（独立页 `2026-12-21 · 19:08`）」；「其它类型零回归」Scenario 的 THEN 同步把「第三行仍是 `HH:mm · 付款账户`」改为「时间行 `HH:mm`、账户行 `付款账户`」；
- delta 末尾加**「口径翻转留痕（第 184 批，2026-12-21）」段**，写明：第 183 批结论「改公共出口一次，明细 Tab 一起生效」是错的（漏检明细 Tab 仍用 `RecordRowCard`）、使用者反馈「只有资产页改了」「一行显示不全」、被翻转的旧结论、翻转后的单一真相入口 `accountPairLabel`、翻转后行结构、静态断言与活文档 §7.174 的同步翻转、依据 §7.119 / §7.120；
- 第 183 批 `design.md` 末尾补**范围核查留痕**：§1 现状表只列 `RecordListRowCard`、§2.4 与 §5 未区分两套组件，属核查不完整；如实写明 design 本身没有「明细 Tab 一起生效」这句（该句在活文档 §7.174 与当时的聊天答复里），MUST NOT 事后编造一句再改；
- **主 spec `openspec/specs/reporting-ui/spec.md:5512` 同名 Requirement 正文整块替换**，与修订后的活跃 delta 逐字一致 —— §7.120 教训：只在末尾补充说明、正文留旧契约，归档时会被当成现行契约写回去。

对活文档 §7.174 表格「底层已备好，只差呈现」一行：把「改第 168 批单一公共行出口一次，明细 Tab / 账户页 / 统计独立页 / 账单周期明细页一起生效」翻转为「两套行组件 MUST 共用 `accountPairLabel` 单一出口；明细 Tab 继续用 `RecordRowCard`，不做 §9 二期迁移」，并在 §7.175 记完整教训。

> 新 change 的 delta **不用**同名 MODIFIED，避免与活跃 delta 打架；新能力一律新标题 ADDED（§7.119 第 137 批实例）。

### 2.5 静态脚本翻转（步骤 4 落地）

- `check_transfer_pair_row.py` **翻转并加强**（原脚本只读 `RecordListRowCard`，是漏检根因）：同时读 `RecordListRowCard.kt`、`RecordRowCard.kt`、`core/AccountLabel.kt`；
  - 正面锁：两组件都 `accountPairLabel(`、时间行与账户行分离（`maxLines = 2` + `TextOverflow.Ellipsis`）、`MonthRange.dateLabel` 仍在公共出口、`secondary` 与 `TagChips` / 箭头 / 金额列 / `heightIn(min = 60.dp)` 保持、`RecordListRow` 与 `pagedFiltered` 投影零改动、第 183 批活跃 delta 与主 spec 有「口径翻转留痕（第 184 批）」、活文档 §7.174 表格已翻转、`AccountPairLabelTest` ≥5 个 `@Test`；
  - 反面锁：`timeLabel + " · " + account` 与 `val account = accountLabel(row.fromAccountName` 不得在任一组件、分类不得并进时间行（`timeLabel + " · " + category` 等）、` → -` 不得出现、不得把 `RecordRowCard(row = row` 从 `DetailScreen` 移除（二期迁移 MUST NOT 借本批做）、双 workflow 挂载与版本一致。
- `check_record_list_pages.py` 同步翻转第 183 批加的两个锚点：删正面列表里的 `" → "` / `type == RecordType.TRANSFER`（已下沉到共享函数），换锁 `RecordListRowCard` 与 `RecordRowCard` 都调 `accountPairLabel(`；`:96` 的「明细 Tab 本批 MUST 零改动」保留不动。**不放宽既有断言**。
- 两处脚本都不新增第三个脚本：本批改动都在同一模块（流水行呈现），按 §7.76 坑 6 不把断言寄存在不相干脚本，也不为「每批加一个脚本」制造腐化。

### 2.6 版本与文档（步骤 4 实施时落地）

- `check_archive_state.py` 的 `CURRENT_ACTIVE` 登记本 change 为「第 184 批当期（转账行双账户补齐明细 Tab + 账户独占一行，零改表）」，保留第 183 批条目（仍活跃未归档）；
- `version_contract.py` 与 `build.gradle.kts` → `0.2.163`；
- 活文档补 §7.175；`docs/真机验收待确认清单.md` 追加第 184 批待验项（留 `[ ]`）；`openspec/project.md` 补第 184 批段落与发版留痕。

## 3. 考虑过的其他方案

| 方案 | 优点 | 为什么没选 |
|---|---|---|
| ① 抽共享 `accountPairLabel` + 两组件同步、不做二期迁移（**采用**） | 结构上杜绝「改一处漏一处」，零迁移、零改投影 | — |
| ② 明细 Tab 直接迁到 `RecordListRowCard(showDate = false)` | 一次统一成一套组件 | 动 Paging3 / DayHeader / 筛选 / 批量编辑，违反 §9「真机无回归后再迁」的前置条件，为一个显示问题重写最重的页面 ❌ |
| ③ 两组件各自再写一遍双账户拼接 | 最快 | 同一事实两处实现，正是本批根因；静态断言也锁不住下次再漏 ❌ |
| ④ 账户独占一行、时间行只承载时间（**采用**） | 账户行用满宽度，长名 2 行足够；净增 ≈16dp，`heightIn(min)` 不变 | — |
| ⑤ 仅放宽到 `maxLines = 2`、不拆结构 | 改动最小 | 折行位置不可控，`→ 花呗 (3344)` 可能被拆到第二行中间；日期时间和账户仍混在一坨，没根治 ❌ |
| ⑥ 时间挪到右侧金额列下方 | 不新增行 | 右列已有金额 / 划线原价 / 优惠手续费，再塞日期时间会反过来撑高行，且与既有金额列口径不一致 ❌ |
| ⑦ 时间右对齐、账户行左对齐占满整行 | 时间行不空 | 新的对齐口径，收益为零，还会与既有 `labelSmall` 左对齐分叉 ❌ |
| ⑧ 分类并进时间行（使用者追问，已评估） | 利用时间行的空白 | 独立页会挤（≈132dp 余量）、拆散 secondary 同组语义、转账态冒 `· 未分类` 伪信息、连带翻 secondary 结构扩大翻转面 ❌ |
| ⑨ 分类留在 secondary 行（**采用**） | 语义归组清晰，两套组件分类口径零改动，翻转面最小 | — |
| ⑩ 砍掉卡号后四位以省宽度 | 一行就够 | 第 63 批 `accountLabel` 单一真相 + 第 60 批「多张同名银行卡全撞名」回归 ❌ |
| ⑪ 把双账户塞进 secondary 行 / 只在详情页显示 | 不加行 | 前者与分类 / 对方 / 备注挤成一坨；后者使用者上批明确要免掉「点进去详情」这一跳 ❌ |
| ⑫ 拆成两个 change | 各自独立 | 使用者明确「合一个」；同组真机反馈、同一条验证路径 ❌ |

## 4. 取舍

- **牺牲**：长列表每行净增约一行 `labelSmall`（≈16dp），长转账账户名时行高再增；`core/AccountLabel.kt` 多一个纯函数；两套行组件各自少一段内联逻辑。
- **换取**：明细 Tab 与四处独立页的转账行**同口径**一眼见双账户；带卡号的账户名不再被日期时间前缀挤到 Ellipsis 裁掉；共享组合出口让静态断言能一次锁住两处，杜绝再次「只改了资产页」；**零改表、零改 DAO 投影、零改 Paging、零改金额与统计口径、零改筛选条件**。

## 5. 风险与验证

| 风险 | 验证 / 防范 |
|---|---|
| 活跃 delta 撞 Requirement 未当场修订 | §2.4 逐项：措辞、两个 Scenario、翻转留痕段、第 183 批 design 范围核查留痕、主 spec 正文整块替换、活文档 §7.174 表格翻转；静态脚本正面锁留痕段存在（§7.119 / §7.120） |
| 再次漏掉 `RecordRowCard` | `check_transfer_pair_row.py` 改为同时读两组件 + 共享函数文件，正面锁两处都调 `accountPairLabel(`，反面锁内联 `accountLabel(from) ?: accountLabel(to)` 残留；`check_record_list_pages.py` 同步锚点 |
| 借本批做二期迁移 | `check_record_list_pages.py:96` 的「明细 Tab 本批 MUST 零改动」保留；`check_transfer_pair_row.py` 反面锁 `DetailScreen` 仍调 `RecordRowCard(row = row` |
| 账户行仍裁切 / 出现 ` → -` 伪账户 | `maxLines = 2` + Ellipsis + 用满中间列；共享函数只在两侧都在时拼 ` → `；纯 JVM 单测锁五种形态；真机待验长账户名 |
| 分类被顺手并进时间行 | 静态脚本反面锁 `timeLabel + " · " + category` 类写法；正面锁 `secondary` 组成不变；真机待验分类仍在 secondary |
| 卡号后四位被砍 / 双后缀 | 不动 `accountLabel()`；单测锁旧库 name 已带后缀不重复拼 |
| 脚本生成 Kotlin 时 `\n` 被转义 / CI 静默不跑 / 推送不校验 | 沿用前两批已验证的整文件写入、推完查 Actions 列表、按新 commit sha 逐文件比对 blob sha |
| 规格腐烂 | 主 spec 同名 Requirement **整块替换**，不追加 ADDED 造成两份行结构口径（§7.120 教训） |

## 6. 真机边界（CI 全绿不得替代）

明细 Tab / 资产页 / 账户全量页 / 统计独立页 / 账单周期明细页五处转账行都见 `转出账户 (xxxx) → 转入账户 (xxxx)`；长账户名两行不裁切、不出现 ` → -`；时间行只 `HH:mm`（独立页 `2026-12-21 · 19:08`）；分类仍在 secondary 行且与对方 / 备注同组；行高密度与滚动手感可接受、≥40dp 可点区不退化；深浅色、金额隐藏、旧 CSV / FF3 / 加密备份 / 全量 CSV 往返零回归 —— 全部列入 `docs/真机验收待确认清单.md` 第 184 批并留 `[ ]`。

**范围**：零改表（DB 仍 17）、零新增依赖 / 权限 / `INTERNET`、零改 DAO 投影与 Paging、零改写库逻辑与 CSV / 备份 / 快照格式、零改 4 Tab 与主导航，可直接覆盖安装。
