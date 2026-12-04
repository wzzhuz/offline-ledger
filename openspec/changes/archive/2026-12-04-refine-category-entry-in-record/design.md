# 技术设计：refine-category-entry-in-record

## 现状

| 位置 | 行为 |
|---|---|
| 滚动表单区 L228–240 | `FormRow("分类", onRowClick = { showAllCategories = true }) { CategoryStrip(...) }` |
| `CategoryStrip` L436–513 | 横向 `horizontalScroll` 一级（中性圆 + 首字，24/28dp）+ 展开时 `WrapRow` 二级 `FilterChip` |
| 固定底部区 L311 | `EntryChipBar(...)` 单行非等宽 chips，支出 6 / 收入 5 / 转账 4，总权重 7.0 |
| L321 | `CalculatorKeypad { vm.onKey(it) }` → 保存 Button |
| `CategorySelectDialog` | 顶部搜索 + 左侧 80dp 一级导航 + 右侧 `CategoryIconGrid(columns=4)`；`navRootId == null` 时右侧全是一级，选中组时第一格是该一级 |
| `CategoryTile` | `id / name / iconName / colorHex / enabled / isAdd`，**无 level**；`CategoryTileCell` 的 `TopEnd` 已被停用红点占用 |

**根因 1**：分类已由自动记账文本规则 + `CategoryInference.pick()` 预填，
常驻快捷栏的价值被吃掉，剩下的只是「无图标、横向只露几个」的视觉负担。
**根因 2**：右侧两种状态都会出现一级，但 tile 完全一样，使用者分不出层级。

## 方案

### 1. 删分类行，分类入口进 chip

- 删 `FormRow("分类")` 整块与 `CategoryStrip` 定义；`showAllCategories` 保留，
  改由 `onCategory` 回调置 `true`，`AllCategoriesDialog` 一行不改。
- `EntryChipBar` 新增参数 `categories: List<CategoryEntity>`、`categoryId: Long?`、
  `onCategory: () -> Unit`；`EntryChip` 加 `glyphName: String? = null`。
- 分类 chip label = 当前分类裸名（未选为「分类」），`hasValue = categoryId != null`；
  左侧渲染 `CategoryIcon(name, colorHex, size = 18)` 中性圆 + 首字，
  MUST NOT 用 `CategoryGlyph` 彩色 Tabler。
- `CategoryQuickCandidates` / `selectRoot` / `selectCategory` 一字不动，
  ViewModel 仍吃预填结果；删掉的只是首屏 UI 承载。

### 2. chips 固定两行

`EntryChipBar` 由单 `Row` 改 `Column { Row(row1); Row(row2) }`，
两行复用同一套 `ChipBox` 渲染（含右上角 6dp 小圆点）。

| 类型 | 第 1 行 | 第 2 行 |
|---|---|---|
| 支出 新建 | 账户 1.8 / 分类 1.4 / 备注 1.4 | 优惠 1.1 / 分期 0.9 / 标签 0.9 / 模板 0.9 |
| 收入 新建 | 账户 2.2 / 分类 1.6 / 备注 1.7 | 优惠 1.3 / 标签 0.9 / 模板 0.9 |
| 转账 新建 | 备注 2.0 / 手续费 1.6 | 标签 0.9 / 模板 0.9 |
| 编辑态 | 同上 | 统一剔除「模板」 |

**空间账（360dp）**：每行左右 padding 24dp →
第 1 行 3 枚间隔 8dp 可用约 328dp；第 2 行 4 枚间隔 12dp 可用约 324dp。
行内各自算权重，最窄 0.9 约 76dp，远超 40dp 点击区。
删掉首屏分类行（约 60–80dp）> 两行 chips 增加的约 44dp，
`CalculatorKeypad` 与保存 Button 不被挤出。

**保留的静态断言**：`EntryChip(accountLabel, 2.2f`、`EntryChip("模板", 0.9f`、
`weight(chip.weight)`、`heightIn(min = 40.dp)` 全部仍成立，零改动。

### 3. 一级浅底加粗（默认关闭的可选标志）

```text
CategoryTile(..., val isRoot: Boolean = false)
CategoryTileCell:
  Column.background(if (tile.isRoot) primaryContainer.copy(alpha=0.10f) else Transparent,
                    RoundedCornerShape(10.dp))
  Text(fontWeight = if (tile.isRoot) FontWeight.SemiBold else null,
       color = if (tile.isRoot) MaterialTheme.colorScheme.primary else Unspecified)
tileOf(c) = CategoryTile(..., isRoot = c.level == 0)   // 仅 CategorySelectSheet
```

`CategoryIconGrid` 本体不改；分类管理页 / 分类选择页 / 排序页三处调用点
因默认 `false` 零回归。搜索结果一级 / 二级混排同样生效。
弹层「当前：」行追加「· 浅底为一级」一次性说明，不新开控件。

## 考虑过的其他方案

| 方案 | 优点 | 为什么没选 |
|---|---|---|
| 保留分类行，只把中性圆换彩色图标 | 改动最小 | 没解决「低频仍占一行」和「横向只露几个」；且违反第 55/56 批记一笔中性圆口径 |
| chips 继续单行，硬塞第 7 枚 | 不动布局 | 360dp 下每枚约 40dp 已贴着下限，账户名必被截（第 82 批原坑） |
| 分类做成底部 sheet | 与账户/备注同构 | 比 chip 多一层；分类弹层本就是全屏 Dialog，套两层浮层更重 |
| 一级用整圈细边框 | 直觉最像「框出来」 | 4 列每格约 57dp，边框挤占且和彩色圆底叠着显碎；「全部一级」16 格全是框等于没区分 |
| 一级用 `TopEnd`「一级」角标 | 语义直白 | 该位置已被停用红点占用，窄格塞不下 |
| 一级名称拼「一级 ·」或父级前缀 | 零新控件 | 违反第 57 批 Q3A「显示名一律裸名」，且 4 字名会被省略 |
| `CategoryIconGrid` 无条件改样式 | 一处搞定 | 4 个调用点连带改三页；必须用默认关闭的可选标志 |
| **第 52 批「分类快捷栏 MUST NOT 收进面板」** | —— | **本批显式翻转解禁**。当年依据是「点一级即记 ≤3 次交互」；自动记账 + `CategoryInference.pick()` 上线后分类由系统预填，前提消失。留痕在 `record-category-picker-and-root-select/design.md` |

## 取舍

**牺牲**：失去「点一级即记」的常驻快捷路径，改分类需多点一次 chip。
**换取**：首屏少一行、两行 chips 不截字、分类直接用更好用的彩色网格；
低摩擦改由预填承担，且分类未预填时点选次数不超过改造前。

## 风险

1. **净高度算错**：两行 chips 可能把键盘挤出小屏。缓解：先删首屏分类行再算；
   真机验收项明确「数字键盘与保存按钮仍在屏内」。
2. **共享网格回归**：`isRoot` 若忘设默认 `false`，会连带改三页。
   缓解：静态脚本断言默认值为 `false` 且仅 `CategorySelectSheet` 传 `c.level == 0`。
3. **分类 chip 被截**：长分类名在 1.4 权重下仍可能 ellipsis。
   缓解：label 用裸名、`maxLines=1` + `TextOverflow.Ellipsis` 与既有 chip 一致；
   完整名在弹层「当前：」行可见。
4. **历史推断与 chip 不同步**：预填后 chip 未刷新。
   缓解：chip 直接读 `state.categoryId` 与 `categories` Flow，随重组刷新；
   `DataRefreshBus` 既有通路不动。
5. **CI 全绿不替代真机**：两行 chips 的观感、净高度、浅底在深色模式下的对比度、
   分类 chip 点击手感，沙盒无法验证，列进 `tasks.md` 真机验收。
