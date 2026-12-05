# refine-about-page-sections（第 151 批 · v0.2.127）

## Why

使用者装到第 150 批的包后看关于页，提了四点：

1. 版本、权限等堆在顶部卡片，与机制 / FAQ 混在一起；希望收进「版本说明」，
   下面干净地分成三块：**机制说明 / 案例 / 常见问题**。
2. 现在每条是 `ExpandableCard`，只有右侧「展开」小按钮可点，**点区太小**；
   希望整行可点、详细说明进新页，字也不用被挤成 `bodySmall`。
3. 每行留白非常大（Card 外 3dp + 内 6dp + 标题上下 16/4dp），希望压缩。
4. 案例要具体，点名「彩票那种场景」「退款场景」。

`AppFacts` 里其实已经有「中奖返款怎么记」「余额调整怎么用」两条举例，
但它们混在 14 条机制速查里，读起来不像案例。退款场景则完全没有举例。

## 对齐结论（阶段 0 · 已经使用者确认）

| # | 项 | 结论 |
|---|---|---|
| 1 | 要解决什么 | 关于页信息分层不清、点区太小、行留白过大、案例缺位 |
| 2 | 改什么 / 不改什么 | 改 `AboutScreen` 结构与间距、新增通用详情页路由、`AppFacts` 拆出 `CASE_STUDIES` 与 `resolve` 单一出口、静态契约整体翻转、版本升 0.2.127；**不改** `AppFacts` 单一真相与纯 JVM 口径、不改版本号读取方式（`BuildConfig.VERSION_NAME`）、不动记一笔 / 明细 / 统计页、不改现有机制与 FAQ 的文字内容 |
| 3 | 关键约束 | 版本 / 权限 / 隐私收进「版本说明」；下面三块「机制说明 / 案例 / 常见问题」；**所有条目整行可点**进同一套详情页，MUST NOT 残留 `ExpandableCard` 或「展开 / 收起」按钮；详情页正文 MUST 用 `bodyLarge`；案例 3 条：中奖返款、报销 / 退款、余额调整；行高从约 56dp 压到约 40dp；版本说明也整行可点（四块统一交互） |
| 4 | 验收标准 | 关于页 4 个区块标题齐全；22 条条目整行可点、无展开按钮；详情页字号 ≥ `bodyLarge`、返回正常；案例含 10/30/20 与退款 100/60/40；静态契约检出「残留 ExpandableCard」；本地全量 `check_*.py` 零失败、push CI / release 全绿、`v0.2.127` 出包并传坚果云 |
| 5 | 被否决方案 | 只放大「展开」按钮（点区仍小、字还得挤）；展开区改全宽点击（不换页，长文仍受卡片宽度限制，8 行彩票案例挤成一团）；把案例塞回机制列表（又混一起，正是第 1 点要解决的）；给每个条目各建一个详情页（22 个 composable，维护爆炸） |

### 取舍说明（第 5 项展开）

四块共用**一套**详情页，靠 `AppFacts.resolve(group, index)` 取数据，
路由只带 `group` 与 `index` 两个短参数，MUST NOT 把长文本塞进路由。
这样新增条目只改 `AppFacts`，不碰 NavHost；也避免「UI 自己拼一份文案」
把第 108 批好不容易收口的单一真相再拆开。

## What Changes

### 1 结构：四块

- **版本说明**：1 行，整行可点。标题含 `BuildConfig.VERSION_NAME`；详情页显示
  版本号、纯本地离线定位、`AppFacts.PRIVACY_BASELINE`。
- **机制说明**：12 条（从原 14 条移走两条举例），标题由「机制速查」改名。
- **案例**：3 条 ——「中奖返款怎么记」（已有）、「报销 / 退款怎么记」（新增）、
  「余额调整怎么用」（从机制移入）。
- **常见问题**：6 条，文案零改动。

### 2 交互：整行可点 + 新页

删除 `ExpandableCard`。每个条目是一行 `Row(Modifier.fillMaxWidth().clickable { ... })`，
右侧仅一个 chevron 图标作视觉提示（不承载点击）。点任意位置进
`about-detail/{group}/{index}`，`AboutDetailScreen` 用 `SettingsPageTopBar`
二级页壳，正文 `bodyLarge`，`\n` 自然换行。

### 3 留白压缩

| 位置 | 现在 | 改后 |
|---|---|---|
| 条目行 | Card 外 `vertical=3` + 内 `vertical=6` + `TextButton` | 单行 `padding(horizontal=12, vertical=9)`，去掉 Card 与 TextButton |
| 区块标题 | `top=16, bottom=4` | `top=10, bottom=2` |
| 底部说明 | `top=12, bottom=20` | `top=8, bottom=12` |
| 区块之间 | 卡片自带间隔 | `HorizontalDivider` 细线，不再叠卡片阴影 |

### 4 案例文案

沿用 §7.114：一组具体数字、转义 `\n` 拆 6~8 行、每行 ≤28 字、
词与 UI 逐词对齐、MUST NOT 承载阈值 / 快照字段等设计口径。
新增「报销 / 退款怎么记」用 100 / 60 / 40 讲清「统计支出 0、收入不增加、
剩余可报」，与第 147 / 148 批退款净额口径一致。

### 5 不改

`AppFacts` 纯 JVM 无 Android 依赖；`CATEGORY_PRIORITY` 与规则页 / 提示词
同源；`BuildConfig.VERSION_NAME` 仍是版本号唯一来源；
`check_kotlin_strings.py` 的转义换行检查口径不变；
本批零改表，DB version 14 保持，可直接覆盖安装。

## 验收标准（可测）

- 关于页依次出现「版本说明 / 机制说明 / 案例 / 常见问题」四个区块
- `AppFacts.MECHANISMS.size == 12`、`CASE_STUDIES.size == 3`、`FAQS.size == 6`
- `AppFacts.resolve` 对四个 group 全部可解析，越界返回 null
- 静态契约主动拦截 `ExpandableCard` / `"展开"` / `"收起"` / `"机制速查"`
- 详情页 `bodyLarge`、`SettingsPageTopBar`、整行 `clickable` 均为机器可检锚点
- 案例三条各自 6~9 行、每行 ≤28 字，含规定数字
- 本地 `scripts/check_*.py` 全量零失败；`check_kotlin_strings.py` 无奇数引号
- push CI / release 全绿，`v0.2.127` tag + 坚果云上传 step 未跳过

## 真机验收（本轮不勾，实施后由使用者确认）

- [ ] 四块分层一眼能看清，版本 / 权限不再和机制混在一起
- [ ] 每条整行随便点哪都能进详情页，不再找小小的「展开」
- [ ] 详情页字号明显变大，彩票 8 行不挤、退款 7 行不挤
- [ ] 行距比上一版紧凑，但仍不误触
- [ ] 返回键 / 顶栏返回都回到关于页原位
- [ ] v0.2.127 覆盖安装 v0.2.126 不丢数据、不崩

## 备注

- 目标版本 `v0.2.127`；本批零改表，装前仍建议导出备份（沿用一贯习惯）。
- 批次号第 151 批；`check_archive_state.py` 当期白名单同步登记本 change。
