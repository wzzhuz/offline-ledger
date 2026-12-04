# polish-settings-tag-ia

## 为什么改（第 137 批）

使用者一次提了四点呈现层问题：

1. **数据与备份页**「几个大按钮堆在那边，没有把功能相近的放在一起，
   有的文本超长，有的两边留白很宽」。
2. **筛选的标签**是下拉框，「是否搞一个标签选择器，类似分类选择、账户选择，
   更紧凑、效果更好」。
3. **设置里标签管理**「参考分类管理优化一下，把新建页面和列表页面拆开，
   新建在右上角加号，支持拖动排序，把按钮往右边菜单收一收，
   另外提供删除功能、显示关联交易数量，方便把不需要的标签清理掉」。
4. **分类管理 ⋮ 菜单**「弹窗跑到最左边，是不是要在右边靠近 3 个点菜单效果好一些」。

## 逐点定性

| # | 根因 |
|---|---|
| 1 | 6 个 `Button`（两列 + 全宽）与 2 张 `SettingGroupCard` 混排；加密备份 / 第三方导入 / 数据维护三类全打散。长文案 `maxLines = 1` 在 360dp 两列必截；全宽 Button 里短文案居中造成两边大留白；底部 6 句连写 + 展开 300 字 |
| 2 | `FilterSheet` 里账户走 `AccountSelectDialog`、分类走 `CategorySelectDialog`，**只有标签**（连同 root/child/币种）走通用 `PickerData` → 居中 `Dialog` + 搜索 + 单选列表，看起来就是下拉框 |
| 3 | `TagManagerScreen` 仍是第 75 批的 134 行老形态：新建输入框与列表同 Column，每行并排两个 `TextButton`，无排序 / 无删除 / 无关联数。底层其实已备好：`TagDao.usageCount` 已有、`setSortOrder` 已有、`reorderable:3.1.0` 已在用、`record_tags` 两个外键都 CASCADE |
| 4 | `CategoryRootRow` 里 `IconButton` 与 `DropdownMenu` 是 **Row 的直接兄弟**，没包 `Box`；M3 把菜单锚到整行起点 → 弹到最左边。项目其余四处（`AssetsScreen` / `VirtualBookSettingsScreen` / `AccountDetailScreen` / `TemplateManagerDialog`）早已是 `Box` 写法，**只有这一处漏了** |

## 使用者拍板

Q1 行式三段不加组标题 / Q2 大段说明压短行信息不删 / Q3 底部 sheet + chip 网格 /
Q4 独立「标签排序」页沿用第 55 批惯例（保存 / 放弃）/ Q5 允许删有关联的标签并提示 N 笔 /
Q6 TopBar 右上 `+` / Q7 Box + 右对齐 / Q8 新建 change + `v0.2.116` 全流程。

## 不改

表结构 / `AppDatabase.version 13` / `Migrations.ALL` / 备份 `CURRENT 13` 与 payload /
加密与快照调度 / 统计口径 / `TagPickerDialog` 多选契约 / `TagChips` 只读标记 /
`TagDao` 既有方法 / 任何既有 route 字符串 / 4 Tab / 三条铁律。
**零改表 → v0.2.115 可直接覆盖 v0.2.116。**
