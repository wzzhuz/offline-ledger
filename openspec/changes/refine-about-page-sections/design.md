# 技术设计（第 151 批）

## 1 现状核查（本地 HEAD `0bf5867`）

- `AboutScreen.kt`：`Card` 顶部放版本 + 离线说明 + `PRIVACY_BASELINE`；
  「机制速查」13 条与「常见问题」6 条都用私有 `ExpandableCard`
  （`TextButton` + `expanded` state + `bodySmall` 正文）。
- `AppFacts.kt`：纯 JVM；`CATEGORY_PRIORITY` / `PRIVACY_BASELINE` /
  `MECHANISMS`（14） / `FAQS`（6）。「余额调整怎么用」「中奖返款怎么记」
  是举例，却混在机制列表里。
- `LedgerApp.kt`：`composable("about") { AboutScreen(onBack = { goBack() }) }`，
  参数路由已有写法：`entry.arguments?.getString("type")`。
- `SettingsPageTopBar(title, onBack, onAdd?)` 是 7 个二级页共用壳。
- `check_about_and_launcher.py` 当前断言 `"机制速查"` 与 `"ExpandableCard"`；
  `AppFactsTest` 在 `MECHANISMS` 里找两条举例 —— 两者都要随边界翻转。
- `check_kotlin_strings.py` 逐行查奇数引号，文案 MUST 用转义 `\n`。

## 2 数据模型：`AppFacts` 拆案例、加单一解析出口

**不新增表、不新增依赖、保持纯 JVM。**

```kotlin
const val VERSION_NOTES = "纯本地离线记账，不依赖账号与云服务。\n" +
    "版本、权限与隐私基线都在这里。"      // 版本号由 UI 从 BuildConfig 读

val MECHANISMS: List<Pair<String, String>> = listOf(/* 11 条，文案零改动 */)
val CASE_STUDIES: List<Pair<String, String>> = listOf(
    "中奖返款怎么记" to ...,     // 从 MECHANISMS 平移
    "报销 / 退款怎么记" to ...,  // 新增
    "余额调整怎么用" to ...,     // 从 MECHANISMS 平移
)
val FAQS: List<Pair<String, String>> = listOf(/* 6 条，文案零改动 */)

const val GROUP_VERSION = "version"
const val GROUP_MECHANISM = "mechanism"
const val GROUP_CASE = "case"
const val GROUP_FAQ = "faq"

/** 关于页四块的唯一解析出口；越界 / 未知 group 返回 null。 */
fun resolve(group: String, index: Int): Pair<String, String>? = when (group) {
    GROUP_VERSION -> if (index == 0) "版本说明" to VERSION_NOTES else null
    GROUP_MECHANISM -> MECHANISMS.getOrNull(index)
    GROUP_CASE -> CASE_STUDIES.getOrNull(index)
    GROUP_FAQ -> FAQS.getOrNull(index)
    else -> null
}
```

**为什么用 `resolve` 而不是 UI 自己 `when`**：第 108 批的教训就是
「同一份口径散在 N 处会漂移」。关于页、详情页、静态脚本、单测都只认
`AppFacts`，新增条目只改一处。

**版本号不进 `AppFacts`**：它是编译期常量（`BuildConfig.VERSION_NAME`），
`AppFacts` MUST 保持纯 JVM。由 NavHost 把 `versionName` 传进详情页，
详情页在 group == version 时额外渲染一行「版本 x.x.x」。

## 3 路由与交互

```kotlin
composable("about-detail/{group}/{index}") { entry ->
    val group = entry.arguments?.getString("group") ?: AppFacts.GROUP_VERSION
    val index = entry.arguments?.getString("index")?.toIntOrNull() ?: 0
    AboutDetailScreen(
        group = group,
        index = index,
        versionName = BuildConfig.VERSION_NAME,
        onBack = { goBack() }
    )
}
```

- 路由只带两个短参数，MUST NOT 把正文塞进 URL（长文本 + 中文 + `\n`
  会踩编码与长度坑）。
- `AboutDetailScreen` 用 `AppFacts.resolve(group, index)` 取标题与正文；
  解析失败时显示「内容不存在」并可返回，MUST NOT 崩。
- 正文 `MaterialTheme.typography.bodyLarge`，单个 `Text(body)`，`\n` 自然换行；
  `lineHeight` 用排版默认值，MUST NOT 再缩字号。
- 版本说明详情页顶部先渲染「版本 `versionName`」，再渲染 `VERSION_NOTES`，
  最后渲染 `AppFacts.PRIVACY_BASELINE`（权限 / 隐私都收在这一页）。
- 关于页每行：`Row(Modifier.fillMaxWidth().clickable(onClick = ...)
  .padding(horizontal = 12.dp, vertical = 9.dp))`，右侧 `Icons.Filled.ChevronRight`
  只作视觉提示。MUST NOT 出现 `ExpandableCard` / `TextButton` / `"展开"` / `"收起"`
  / `mutableStateOf(false)` 展开态。

## 4 留白压缩（具体数值）

| 位置 | 现在 | 改后 |
|---|---|---|
| 顶部页面 padding | `horizontal=16, vertical=12` | `horizontal=16, vertical=8` |
| 区块标题 | `padding(top=16, bottom=4)` | `padding(top=10, bottom=2)` |
| 条目行 | Card 外 `vertical=3` + 内 `horizontal=14, vertical=6` + `TextButton` | 单行 `horizontal=12, vertical=9` |
| 区块间 | 卡片自带阴影间隔 | `HorizontalDivider`（`thickness=0.5.dp`） |
| 底部说明 | `padding(top=12, bottom=20)` | `padding(top=8, bottom=12)` |
| 版本说明区块 | 一张 `Card` 里 4 行文字 | 一行整行可点（同其他三块） |

行高从约 56dp 降到约 40dp；21 条条目累计省下约 350dp 纵向滚动。

## 5 案例文案（§7.114）

### 中奖返款怎么记（平移，文案零改动）

```
例：买彩票先付 10 元
记一笔正常记这笔支出
没中奖就结束，不用再管
中奖了进这笔的详情页
点「中奖返款」填到账 30
· 明细 2 条，和银行逐笔对
· 统计只认净收入 20，支出 0
中奖 10 记零收入，中奖 5 记支出 5
```

### 报销 / 退款怎么记（新增）

```
例：垫付 100 元，报销到账 100
记一笔正常记支出 100
进这笔详情页点「报销 / 退款」
到账账户可改成另一张卡
· 明细 2 条，和银行逐笔对
· 统计支出 0，收入不增加
只报 60 就填 60，剩余可报 40
```

词与 UI 逐词对齐：「报销 / 退款」「到账账户」「剩余可报」都是详情页原词；
「统计支出 0、收入不增加」与第 148 批退款净额口径一致；
100 / 60 / 40 一组数字同时讲清全额与部分报销。

### 余额调整怎么用（平移，文案零改动）

7 行，含 1,000.00 / 998.50 / -1.50 / 上次核对 / 撤销 / 彻底删除。

三条都锁「6~9 行、每行 ≤28 字」，MUST NOT 承载 `deduction` 阈值 / 快照字段
/ 备份兼容等设计口径。

## 6 静态契约整体翻转

`check_about_and_launcher.py` 关于页断言改写：

- 正面：`"版本说明"` / `"机制说明"` / `"案例"` / `"常见问题"` /
  `AboutDetailScreen(` / `AppFacts.resolve(` / `CASE_STUDIES` /
  `bodyLarge` / `.clickable(` / `BuildConfig.VERSION_NAME` /
  `composable("about-detail/{group}/{index}")` / `SettingsPageTopBar` /
  三条案例标题与关键数字 / `CHECK` 单测新断言名
- 反面：MUST NOT 出现 `ExpandableCard` / `"展开"` / `"收起"` /
  `"机制速查"`；`MECHANISMS` 里 MUST NOT 含「中奖返款怎么记」
  「余额调整怎么用」；`CASE_STUDIES.size` 断言 3
- 保留：图标、Manifest、`CATEGORY_PRIORITY` 单一真相、双 workflow 挂载、
  `gradle_matches()` 全部不动

**理由**：第 150 批的教训是「边界翻转时旧口径要同时进反面断言」，
否则「改了但没改干净」不会被 CI 拦下。

`AppFactsTest` 同步：两条举例的断言从 `MECHANISMS` 移到 `CASE_STUDIES`，
新增 `resolve` 四 group 与越界测试、三条案例短行测试。

## 7 版本与装包

- `defaultVersionName` 与 `version_contract.EXPECTED_VERSION` → `0.2.127`。
- 零改表（DB version 14）→ 直接覆盖安装；Release body 沿用
  「装前仍建议先导出加密备份或全量 CSV」，MUST NOT 再写「必须卸载重装」。
- 双 workflow 静态检查 + 单测 + Debug + lintVital + R8 Release 全绿后，
  打 `v0.2.127` tag、传坚果云 `/my-apps/offline-ledger-releases/`。
- `check_archive_state.py` 当期白名单加 `refine-about-page-sections`。

## 8 考虑过的其他方案

| 方案 | 为何否决 |
|---|---|
| 放大「展开」TextButton | 点区仍局限右侧一小块，正文仍 `bodySmall` 挤在 Card 里 |
| 展开区改全宽点击（不换页） | 长文受卡片宽度限制，8 行案例会挤成一团；字号仍不敢放大 |
| 每条目各建一个详情页 | 21 个 composable + 21 条路由，维护爆炸，且会复制文案 |
| 把正文放进路由参数 | 中文 + `\n` + 长文本的 URL 编码坑，且绕开单一真相 |
| 案例塞回机制列表 | 又混一起，正是使用者第 1 点要解决的 |
| 版本号写进 `AppFacts` | 破坏纯 JVM；`BuildConfig` 才是唯一来源，发版必漂 |

## 9 已知遗留（登记，不修）

- 详情页暂不做「上一条 / 下一条」翻页，返回列表再点下一条即可；
  使用者真机提了再做。
- 区块标题副文案（如「点开看详细说明」）仍是静态串，
  不抽进 `AppFacts`；它不涉及业务口径，不构成漂移风险。
