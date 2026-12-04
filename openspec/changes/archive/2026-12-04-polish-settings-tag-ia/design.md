# 设计：设置 / 标签 / 分类 IA 收口（第 137 批）

## 1. 数据与备份页：行式三段，不加组标题

第 96 批撤掉小节标题的理由是「别靠视觉分组掩饰混乱，层级由哪张卡点进去自己说明」。
本批沿用：不新增组标题，只把 11 个入口按**顺序**分成三段（备份与恢复 →
明文与第三方导入 → 已删数据与维护），用 `SettingGroupCard` 的标题 + 一行短说明 +
右侧 › 自然形成节奏。

行式顺带治了两个老毛病：

- 短文案不再在全宽 Button 里居中，左右大片留白消失
- 长文案拆成「短标题 + 独立说明行」，不再 `maxLines = 1` 被截

底部原来的 6 句连写 + 展开 300 字压成 5 行 + 9 行短列表，**信息一条没删**
（加密 / 图标包明文 / CSV 明文不外传 / 导入账单 vs 从 CSV 重建 / 重建边界 /
清库换机走加密备份 / 11 列字段 / 整体校验 / 唯一键幂等 / 疑似匹配）。
与 FF3 导入页第 124 批、统计页第 125 批「大段文字会减少阅读意愿」同一口径。

`check_settings_menu.py` 锁的四个串（`SettingGroupCard("回收站"` /
`runHealthCheck()` / `state.healthText` / `onOpenTrash`）全部保留；
SAF launcher、密码弹窗、CSV 计划弹窗、备份选择弹窗一行未动。

## 2. 筛选标签：专用 `TagFilterSheet`，不复用多选组件

**契约刻意不复用 `TagPickerDialog`**：那个是记一笔的**多选 + 即时写 VM state +
可新建**；筛选是**单选 + 首项「全部标签」= null + 选中即回填关闭 + 不新建**。
复用会把两套真相源混在一起（第 128 批「来源字段只丢在普通编辑路径」同类坑）。

形态照 `TagPickerDialog`：`BottomPickerSheet`（一羽式底部 sheet）+
`CompactField` 搜索 + `chunked(3)` `FilterChip` 网格 + 末行 `Spacer(weight)`
补齐，T12 不用 FlowRow。`tagOptions` / `tagText` / `PickRow("标签")` /
`displayLabel` / 精确按名筛选全部零回归。

**书面翻转**：`refine-tag-filter-chips` 仍活跃，其 delta 第 1 条 Requirement
原本写「标签 SHALL 通过整行点击打开带搜索的全量单选弹层」。本批直接修订该
活跃 delta 的措辞与两个 Scenario 并留痕，新能力另用**新标题 ADDED Requirement**
（不复用 MODIFIED 标题），避免归档时两层 delta 打架。`check_filter_chips.py`
的 `'"tag" -> PickerData'` 断言同步换成 `'TagFilterSheet('`。

## 3. 标签管理：照分类管理收口

| 项 | 做法 |
|---|---|
| 新建 | 拆独立 `TagEditorView`，`TagEditorState(add/rename)`；TopBar 右上 `+` |
| 行内按钮 | 改名 / 归档 / 删除收进 ⋮（`Box` 包裹，锚到图标） |
| 关联数 | `produceState` 里逐条 `dao.usageCount(id)`，副标题「N 笔流水 / 已归档 · N 笔」 |
| 拖动排序 | **独立 `TagSortScreen` + route `tag-sort`**，沿用第 55 批「独立路由 + 草稿 + 保存 / 放弃」，不在列表页就地拖 |
| 删除 | `TagDao` 加一条 `DELETE FROM tags WHERE id = :id`（**零改表**）；二次确认写明「已关联 N 笔、删除后不再带该标签、回收站名字快照仍保留、不可撤销」 |
| 返回刷新 | `LaunchedEffect(Unit) { revision += 1 }`，与分类管理 `LaunchedEffect(Unit) { vm.loadCategories() }` 同构 |

`record_tags` 两个外键都是 `ForeignKey.CASCADE`，删标签自动清关联；
`TrashEntryEntity.tagNames` 是名字快照，不受影响。备份 payload 里 tags
仍全量往返，**导入旧备份会把旧标签定义整表覆盖回来**——写进「使用说明」。

`TagSortScreen` 用 `LazyVerticalGrid(Fixed(1))` 而非新引 `rememberReorderableLazyListState`：
复用项目里已验证的 `rememberReorderableLazyGridState` / `ReorderableItem` /
`draggableHandle`，**不引入任何新 API**。拖动手柄用文字「≡」而非 `DragHandle`
图标——项目刻意不拖 `material-icons-extended`（build.gradle:175）。

## 4. 分类 ⋮ 菜单：只补一个 `Box`

照 `AssetsScreen` / `VirtualBookSettingsScreen` 已验证写法，把 `IconButton`
与 `DropdownMenu` 包成同一 `Box`，菜单自然锚到图标右侧。
**不加 `offset` 硬编码**（换屏宽又会跑偏）、不改任何菜单项。
design 留痕：为什么全项目只有这一处漏包。

## 5. 考虑过的其他方案

| 方案 | 否决理由 |
|---|---|
| 数据页加显式组标题 | 第 96 批已撤，靠分组掩饰混乱 |
| 大段说明默认收起只留「查看说明」 | 等于没有，前几批已否决 |
| 筛选标签直接复用 `TagPickerDialog` | 多选/单选、即时写入/回填两套契约混一起 |
| 标签列表内就地拖动 | 第 55 批「就地拖拽移出列表页」书面结论，需翻转 |
| 为标签删除改表或写 Migration | `version 13` 稳定版前口径，且 CASCADE 已够 |
| 分类 ⋮ 菜单用 `offset` 硬推到右边 | 屏宽一变又跑偏，Box 才是根因解法 |


---

## 6. 第 137 批交付结果（12.4）

实现 `56ab7a2d`（44 文件 / 6 新增），push CI `47265304321` 全绿
（**单次提交、无修复**），release `47266126558` 全绿，tag `v0.2.116`，
附件 3,755,664 B，坚果云上传 success。

三个编译风险点都一次通过，说明「复用已验证 API 形状」是对的：

- `TagSortScreen` 用 `LazyVerticalGrid(Fixed(1))` 复用
  `rememberReorderableLazyGridState` / `ReorderableItem` /
  `draggableHandle`，没有冒险引 `rememberReorderableLazyListState`
- `TagFilterSheet` 放在 `FilterSheet.kt` 内并跨包引
  `ui.record.BottomPickerSheet`（public fun），无循环依赖问题
- `TagManagerScreen` 全量重写后 `scope.launch` 里用局部 `val ed = editor!!`
  捕获编辑态，没有在协程里再读可变 state，也没有用错 `return@` 标签

**顺带清理**：第 135 批因 `py_compile` 落盘误推的 6 个 `.pyc` 一直挂在
远端 tree 上，本批用 `ALLOW_DELETE_PATHS` 显式删除。之后语法自查一律用
不落盘 `compile(open(p).read(), p, 'exec')`，不再产生新垃圾。

**静态断言的两条写法教训**（写进活文档 §7.119）：
- 切片检查 MUST 收窄到目标函数主体，否则相邻函数的同名词会误报
- 检查「禁止全限定名」MUST 先剥掉 import 行，否则 import 自己会命中
