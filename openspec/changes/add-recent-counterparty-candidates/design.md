# Design：收款方候选按最近使用倒序 + 可手工隐藏

## 1. 现状（已读 v0.2.153 代码）

```
data/local/dao/RecordDao.kt
  :852  distinctCounterparties():
        SELECT DISTINCT counterparty FROM records
        WHERE counterparty IS NOT NULL AND counterparty <> ''
        ORDER BY counterparty ASC LIMIT 20
  :871  searchCounterparties(q):
        SELECT DISTINCT counterparty FROM records
        WHERE ... AND counterparty LIKE '%' || :q || '%'
        ORDER BY counterparty ASC LIMIT 10
  :860  allCounterparties() / :864 observeAllCounterparties()   ← 筛选面板，本批不动
  :912  recentCategoryRows(type, keys, limit)                   ← 分类推断，ORDER BY timestamp DESC LIMIT 8
ui/record/RecordEditorViewModel.kt
  :88   _counterparties（注释写「常用交易对方」）
  :90   _counterpartySuggestions
  :166  load(): _counterparties.value = recordDao.distinctCounterparties()
  :176  load(): _counterpartySuggestions.value = emptyList()
  :251  编辑态 AccountQuickCandidates.promoteText（只改顺序）
  :412  setCounterparty(): searchCounterparties(v.trim()) → 结果不过滤
  :427  inferCategoryFor() → repository.inferCategoryId（另一套机制）
  :497  save(): 成功后不刷新 _counterparties
ui/record/RecordEditorDialog.kt
  :272  (partyFocused || state.counterparty.isNotBlank()) 才显示联想条
  :275  quick = if (blank) counterparties.take(4) else suggestions.take(4)
  :601  QUICK_COUNT = 4
  :1276 CounterpartySuggestionRow：Row + horizontalScroll，每项 Box + clickable
core/prefs/LedgerPrefs.kt  SharedPreferences，不进 Room / 备份 DTO / Migration
core/AccountQuickCandidates.kt:59  promoteText（编辑态当前对方置顶）
openspec/specs/reporting-ui/spec.md:755  「记一笔提供收款方与常用收款方补全」
openspec/specs/reporting-ui/spec.md:2123 「收款方联想条与输入框同屏」场景写
        「仍只有 distinctCounterparties() 与既有模糊联想，无新增 DAO 方法」
openspec/specs/privacy-security/spec.md:509 「交易对方字段不扩大数据外泄面」
        「联想 SHALL 由本地 `DISTINCT ... LIKE` 查询实现」
```

## 2. 归属：新开第 175 批

第 172/173/174 批均已发版收口（出包 + 坚果云 + 三处发版留痕）。
往已发版 change 里追加需求会让「第 N 批 = vN」留痕失去意义，
也让 design 从历史快照变成持续维护的活文档（踩坑清单 §4.3）。
本批自带独立产物（DAO 改写、纯 JVM 过滤出口、偏好字段、长按对话框、单测、
静态契约、2 份 MODIFIED + 1 份 ADDED delta、新版本），新开更干净。

## 3. 排序：DAO 用 `GROUP BY + MAX(timestamp)`

```sql
-- distinctCounterparties()
SELECT counterparty FROM records
WHERE counterparty IS NOT NULL AND counterparty <> ''
GROUP BY counterparty
ORDER BY MAX(timestamp) DESC, counterparty ASC
LIMIT 20

-- searchCounterparties(q)
SELECT counterparty FROM records
WHERE counterparty IS NOT NULL AND counterparty <> ''
  AND counterparty LIKE '%' || :q || '%'
GROUP BY counterparty
ORDER BY MAX(timestamp) DESC, counterparty ASC
LIMIT 10
```

**为什么 `GROUP BY` 而不是 `DISTINCT` + 相关子查询**：
`DISTINCT ... ORDER BY MAX(timestamp)` 在 SQLite 里非法；
写成 `ORDER BY (SELECT MAX(...) FROM records r2 WHERE ...)` 虽合法且字面仍是 DISTINCT，
但对 2~5 万条 × 20 个候选做相关子查询，与「记账不能变慢」的工程取向相悖。
`GROUP BY + MAX` 一次表扫描 + 排序，语义与 DISTICT 完全等价，且已有
`Index(localDate,id)` 之外不需要新索引（候选量受 LIKE 与 LIMIT 约束）。

**因此 `privacy-security` 那条 Requirement 需要 MODIFIED**：
把「联想 SHALL 由本地 `DISTINCT ... LIKE` 查询实现」改写为
「本地 SQL 去重聚合（`GROUP BY` / `DISTINCT ... LIKE`）」，
**红线不变**：零网络请求、零 `INTERNET`、纯本地 Room。
不改这条就硬套 DISTINCT 字面，是拿形式合规换性能与正确性（§7.110 同类坑）。

`counterparty ASC` 只作 `MAX(timestamp)` 相同时的稳定兜底，不再是主排序键。
`LIMIT 20` / `LIMIT 10` 与 `LIKE` 模糊匹配、**无新增 DAO 方法**全部保留，
第 168 批那条场景断言仍成立。

## 4. 隐藏名单：偏好 + 纯 JVM 过滤出口

`LedgerPrefs` 增带：

```kotlin
/** 第 175 批：长按候选「不再推荐」的名字集合。
 *  只存 SharedPreferences，不进 Room / 备份 DTO / CSV / Migration；
 *  换设备不迁移，重新设置即可。getStringSet 返回值 MUST copy 后再写回。 */
var hiddenCounterparties: Set<String>
    get() = sp.getStringSet(KEY_HIDDEN_COUNTERPARTIES, null)?.toSet() ?: emptySet()
    set(value) = sp.edit()
        .putStringSet(KEY_HIDDEN_COUNTERPARTIES, value.map { it.trim() }
            .filter { it.isNotEmpty() }.toSet()).apply()
```

新增纯 JVM `core/CounterpartyCandidates.kt`：

```kotlin
object CounterpartyCandidates {
    /** 唯一过滤出口：保序、不改顺序、不重排、不去重（DAO 已去重）。 */
    fun applyHidden(items: List<String>, hidden: Set<String>): List<String> =
        items.filter { it.trim() !in hidden }
}
```

**为什么抽纯 JVM 对象**：`getStringSet` / SharedPreferences 需要 Android Context，
纯 JVM 单测跑不了；把「过滤」这一唯一逻辑抽出来可单测，且强制 ViewModel 两条流
（常用 / 联想）共用同一出口，避免「常用过滤了、联想没过滤」这类半套行为。

ViewModel：

```kotlin
private val _hiddenCounterparties = MutableStateFlow<Set<String>>(emptySet())
val hiddenCounterparties: StateFlow<Set<String>> = _hiddenCounterparties.asStateFlow()

fun hideCounterparty(name: String) {
    val next = _hiddenCounterparties.value + name.trim()
    prefs.hiddenCounterparties = next
    _hiddenCounterparties.value = next
    refreshCandidates()                     // 立刻重算常用与联想
}
fun unhideCounterparty(name: String) { ...同上... }
```

- `load()` 先读 `prefs.hiddenCounterparties` 填 `_hiddenCounterparties`，
  `_counterparties` 与 `_counterpartySuggestions` 赋值前都过 `applyHidden`
- `setCounterparty()` 的联想结果过 `applyHidden`
- `save()` 返回 null（成功）后刷新 `distinctCounterparties()`，
  让新对方按最近使用进入前列；编辑态的 `promoteText` 置顶仍保留
- 隐藏/恢复 MUST NOT 触发 `rebuildAllBalances`、MUST NOT 写 Room、MUST NOT 改账本

## 5. UI：长按隐藏 + 同框恢复

`CounterpartySuggestionRow` 候选项由 `clickable` 改
`combinedClickable(onClick = { onPick(name) }, onLongClick = { onLongPress(name) })`
（Compose BOM 2026.06.00 起 `combinedClickable` 为稳定 API，无需 OptIn）。

长按弹 `AlertDialog`（项目内已有 20+ 处同款用法）：

```
标题：不再推荐「XXX」？
正文：只从记一笔的联想条里隐藏，不改任何历史流水；仍可手动输入。
      已隐藏（点名字恢复）：
      · 某某店   · 另一家
按钮：取消 / 不再推荐
```

一个对话框同时完成**隐藏**与**恢复**，不新增设置页、不新增路由、不改 40dp
内联条形态、不改 `QUICK_COUNT = 4`、不改「聚焦或有内容才出现」、
不改转账态隐藏对方行。`onLongPress` 只把 `name` 传进对话框状态，
ViewModel 的 `hideCounterparty` 只在点「不再推荐」后调用（零误触写入）。

## 6. 两个易混机制，design 里显式切开

| | 候选条（本批改） | 分类推断（本批不动） |
|---|---|---|
| 入口 | `distinctCounterparties` / `searchCounterparties` | `inferCategoryId` / `recentCategoryRows` |
| 排序 | 改为 `MAX(timestamp) DESC` | 本来就是 `ORDER BY timestamp DESC LIMIT 8` |
| 作用 | 填收款方输入框 | 自动选中的分类与展开一级 |
| 纯 JVM 出口 | `CounterpartyCandidates.applyHidden` | `CategoryInference` |

`CounterpartyNormalizer`（别名表）、「收款方清理」页（`replaceCounterparty`
一次性刷标准全称）也都**不**删停用某个商家，别把它们当成本批的现成解。

## 7. 静态契约与白名单（实施轮）

| 脚本 | 改动 |
|---|---|
| 新增 `check_recent_counterparties.py` | 挂 `build.yml` / `release.yml`：正面锁 DAO 两条 `GROUP BY` + `ORDER BY MAX(timestamp) DESC`、纯 JVM 过滤出口、`LedgerPrefs` key、ViewModel 隐藏/恢复与 save 后刷新、`combinedClickable` + AlertDialog 恢复列表、单测、3 份 delta；反面拦「`ORDER BY counterparty ASC` 主排序」「时间窗 / `localDate >=`」「隐藏名单进 Room / 备份 DTO / CSV」「删流水或建对方管理页」「新增 DAO 方法」「联网 / 新依赖」「改筛选面板 `observeAllCounterparties`」 |
| `check_archive_state.py` | `CURRENT_ACTIVE` 登记第 175 批当期 |
| `check_recent_*` 之外的既有脚本 | 零改动（既有正面锚点一字不动仍 PASS） |

新增纯 JVM 单测 `CounterpartyCandidatesTest`：保序过滤、隐藏/恢复、
空名单、全隐藏、DAO 结果不被二次排序、`trim` 边界、大小写敏感（不改数据只用精确匹配）。

## 8. spec MODIFIED 的写法

`reporting-ui`「记一笔提供收款方与常用收款方补全」整条改写：
保留「无边框内联 / 输入框正下方 40dp / 空输入常用、有输入联想互斥 / 聚焦或有内容才出现 /
不常驻 / 不塞 chip 弹层 / 明细行展示收款方 / 不建账户不引入复式分录」全部既有约束，
**新增**：候选按最近使用倒序、长按可隐藏、隐藏名单只存 SharedPreferences、
隐藏不改历史流水仍可手动输入、可恢复。

`privacy-security`「交易对方字段不扩大数据外泄面」整条改写：
只把 `DISTINCT ... LIKE` 扩为 `GROUP BY / DISTINCT ... LIKE` 的本地去重聚合表述，
其余「不引入网络请求 / 不声明 INTERNET / 敏感文本不上传」及「联想离线」Scenario 保留。

`build-and-ci` ADDED 新增静态契约与单测 Requirement。

## 9. 考虑过的其他方案（被否决）

| 方案 | 否决原因 |
|---|---|
| 维持名称字母序（现状） | 使用者反馈的根因；老商家/关门商家永不被淘汰 |
| 加时间窗（如 24 个月无记录不再默认出现） | 使用者「按推荐来」= 不做；会让「偶尔一年去一次的店」也消失 |
| 按近 12 个月使用频次倒序 | 推荐口径选「最近一次使用时间」更直观；频次口径第 60 批已撤过，复活隐式频次会与账户 quickOrder 取舍冲突 |
| 复活第 60 批撤掉的 30 天频次排序 | 那条是账户 quickOrder 的改动，收款方没有对应的显式排序页，隐式频次会盖掉使用者排序意图 |
| 删历史流水 / 归档某个商家 / 建对方管理页 | 改账本真相源、范围膨胀；`counterparty` 是自由文本，MUST NOT 为联想引入实体表 |
| 把隐藏名单写进 Room 新表或备份 DTO | 撞零改表（DB 17）与「偏好不进备份」既有口径；换设备迁移反而带来第二套真相源 |
| `DISTINCT` + 相关子查询排序 | 字面合规但 2~5 万条下慢，与「记账不能变慢」相悖；MODIFIED 一句 spec 更干净 |
| 只改常用、不改联想排序 | 半套行为：输入「盒」仍按字母序出老商家，使用者抱怨没真正解决 |
| 新增设置页「管理已隐藏收款方」/ 新路由 | 为少量名单新增页面与路由，与第 168 批「避免架构腐化」相悖；同框恢复即可 |
| 并入第 174 批 change | 见 §2：已发版收口 |

## 10. 零改表与兼容

DB 仍 17，`AppDatabase` / `Migrations.ALL` / Entity / 备份信封四项头部 /
`BackupPayload` / 全量 CSV 一行不动。计划 `v0.2.154`，同签名，
从 `v0.2.153` 可直接覆盖安装；DB 14 跳装提醒沿用既有 Release body。

## 11. 真机留白（沙盒验不了）

360dp 窄屏候选项点击填入与长按隐藏不互相误触、长按对话框在键盘弹出时的可读性、
隐藏后候选条是否出现「空一条」的观感、恢复后是否立刻回到前列，
出包后由使用者真机看。**CI 全绿不替代真机观感**。

## 12. 二期登记（本批 MUST NOT 做）

- 时间窗淘汰 / 按频次排序（使用者本批明确不做）
- 把隐藏名单纳入加密备份往返或跨设备迁移
- 收款方实体表与对方管理页
- 把 `CounterpartyNormalizer` 别名表与隐藏名单打通
