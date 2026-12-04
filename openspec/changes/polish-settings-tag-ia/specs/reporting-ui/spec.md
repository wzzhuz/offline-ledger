# reporting-ui · delta（第 137 批）

## ADDED Requirements

### Requirement: 筛选标签专用底部选择器

筛选面板的「标签」维度 SHALL 由专用 `TagFilterSheet` 承载，
MUST NOT 再走通用 `PickerData` 居中单选弹层。
该 sheet SHALL 采用与记一笔 `TagPickerDialog` 同构的一羽式底部工作表，
SHALL 以 `chunked(3)` chip 网格呈现现有启用标签并带名称搜索，
末行不足三枚时 SHALL 用 `Spacer(weight)` 补齐，MUST NOT 用 `FlowRow` 等实验性 API。

契约 MUST 保持**单选**：首项 SHALL 为「全部标签」且值为 `null`，
选中任意项 SHALL 立即回填 `tagText` 并关闭；
MUST NOT 提供多选、新建标签或即时写入 VM state 的能力（那是记一笔 `TagPickerDialog` 的契约）。
`PickRow("标签")` 整行入口、`displayLabel` 展示、按名精确筛选、`activeCount()` 计入 `tagName`
SHALL 全部零回归。

**理由**：账户与分类已分别走 `AccountSelectDialog` / `CategorySelectDialog`，
只有标签留在通用单选列表里，视觉与交互都不紧凑。
本条显式翻转 `refine-tag-filter-chips` 第 1 条 Requirement 对标签的
「带搜索的全量单选弹层」措辞；该活跃 delta 已同步修订并留痕，
避免两层 delta 归档时打架。

#### Scenario: 标签维度紧凑可见

- **GIVEN** 账本里有 12 个启用标签
- **WHEN** 打开筛选面板点「标签」行
- **THEN** 弹出底部 sheet，标签以 3 列 chip 网格一屏可见，面板高度不随标签数增长
- **AND** 顶部有搜索框，输入「家」只显示含「家」的标签

#### Scenario: 单选回填与精确筛选

- **GIVEN** 标签「家用」「给老婆」「旅行」
- **WHEN** 点选「家用」
- **THEN** sheet 关闭、该行显示「家用」、应用后仅按该标签精确筛选
- **AND** 再次打开 sheet 时「家用」为选中态，点「全部标签」可清空条件
- **AND** 不产生任何新标签，也不改动任何流水

## MODIFIED Requirements

### Requirement: 数据与备份页按语义行式归组

「数据与备份」二级页 SHALL 把全部入口改为 `SettingGroupCard` 行式
（短标题 + 一行说明 + 右侧 ›），MUST NOT 使用 filled `Button` 堆叠，
也 MUST NOT 新增小节标题（第 96 批撤标题口径不破）。
入口 SHALL 按「备份与恢复 → 明文与第三方导入 → 已删数据与维护」三段顺序排列。
说明文字 SHALL 压成短行列表，MUST NOT 出现连写大段；
原有信息（加密 / 图标包明文 / CSV 明文不外传 / 导入账单与从 CSV 重建的区别 /
重建边界与幂等 / 11 列字段 / 疑似匹配）SHALL NOT 因精简而丢失。
`SettingGroupCard("回收站"`、`runHealthCheck()`、`state.healthText`、`onOpenTrash`
与全部 SAF launcher / 弹窗 SHALL 零回归。

#### Scenario: 360dp 不截断不留白

- **GIVEN** 6.73 寸竖屏打开数据与备份页
- **WHEN** 浏览全部入口
- **THEN** 标题与说明均完整显示，无 `maxLines = 1` 截断，无短文案居中造成的大片留白
- **AND** 加密备份三项在最前、维护三项在最后

### Requirement: 标签管理拆分编辑视图并提供删除与排序

「标签管理」SHALL 把新建 / 改名拆成独立编辑视图，入口 SHALL 放在
TopBar 右上角 `+`；每行操作 SHALL 收进右侧 ⋮ 菜单（改名 / 归档 / 删除），
MUST NOT 并排常驻多个 `TextButton`。
每行 SHALL 显示该标签关联的流水笔数（`TagDao.usageCount`）。
系统 SHALL 提供物理删除，删除前 SHALL 二次确认并写明关联笔数、
说明删除后流水不再带该标签、回收站里的名字快照仍保留、操作不可撤销；
`record_tags` 的 CASCADE 外键 SHALL 负责清关联，MUST NOT 为此改表或写 Migration。
拖动排序 SHALL 由独立「标签排序」页承载（独立路由 + 草稿 + 保存 / 放弃），
MUST NOT 在列表页就地拖（第 55 批口径）。

#### Scenario: 清理不再需要的标签

- **GIVEN** 某标签关联 7 笔流水
- **WHEN** 在该行 ⋮ 点「删除」并确认
- **THEN** 弹窗显示「已关联 7 笔流水」，确认后标签消失、这 7 笔流水不再带该标签
- **AND** 回收站里的流水名字快照仍含该标签名，账本余额与统计零变化

#### Scenario: 排序保存与放弃

- **GIVEN** 标签排序页把「旅行」拖到首位
- **WHEN** 点「保存」
- **THEN** `sortOrder` 落库，返回列表后顺序立即可见，记一笔与筛选里的标签顺序一致
- **AND** 未保存直接返回时弹「放弃排序？」确认，确认后顺序不变

### Requirement: 分类管理行内菜单锚定到操作图标

分类管理一级行的 ⋮ 菜单 SHALL 用 `Box` 把 `IconButton` 与 `DropdownMenu`
包成同一锚点，MUST NOT 让两者成为 `Row` 的直接兄弟。
菜单 SHALL 出现在 ⋮ 图标旁（右侧），MUST NOT 从整行最左边弹出；
MUST NOT 用硬编码 `offset` 实现（换屏宽会跑偏）。
菜单项 SHALL 全部零回归。

#### Scenario: 三点菜单不再跑到最左

- **GIVEN** 360dp 竖屏的分类管理列表
- **WHEN** 点任意一级行右侧 ⋮
- **THEN** 菜单右边缘贴近 ⋮ 图标弹出
- **AND** 七个菜单项与点击行为完全不变
