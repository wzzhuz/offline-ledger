# reporting-ui Delta — 第 96 批：设置菜单层级重排

> 本 change 已归档，下列 Requirement 正文已逐块合并进 `openspec/specs/reporting-ui/spec.md`。

## MODIFIED Requirements

### Requirement: 设置主菜单按功能分组

第 95 批曾用 4 个小节标题给 8 张平铺卡分组；第 96 批用户反馈「组标题是冗余信息」，
**小节标题全部撤销**，改为通过**层级**解决混乱，不再靠视觉分组掩饰。

判据（MUST 写进 design，避免凭感觉排）：

- **一级**只放「用户会主动找、且是完整独立功能域」的入口，**恰好 6 张卡**：
  数据与备份 / 自动记账·文本诊断 / 记账配置 / 虚拟账本 / 偏好 / 安全；
  「关于」保持纯文字，不做卡片。一级 MUST NOT 出现任何 `SectionTitle`。
- **二级「记账配置」**：分类 / 标签 / 模板与周期 / 规则 / 预算 五项平铺，
  都是「怎么记一笔」的元数据，低频调整。
- **二级「数据与备份」**：原有备份 / CSV / 导入 / Firefly III / 快照之外，
  迁入**回收站**与**账本健康自检**（二者管的是已删数据与诊断，不是记账配置）。
- **虚拟账本留一级**：它是「怎么看一组账」，与「怎么记一笔」不同域。

所有 route 字符串（含刻意为兼容保留的 `"ledger"`）MUST 逐字不变，
只改「谁在哪个层级调用」；MUST NOT 改 `TextIntakeActivity` 内部入口行为、
MUST NOT 动 4 Tab 骨架、MUST NOT 删任何二级页。

#### Scenario: 六张一级卡无组标题

- **GIVEN** 用户打开设置 Tab
- **WHEN** 看第一屏
- **THEN** 没有分组小节标题，只有 6 张入口卡 + 底部隐私基线文字
- **AND** 看不到「标签管理」「规则列表」「回收站」这些已收进二级的入口

#### Scenario: 同类入口归到同一层级

- **GIVEN** 用户点「记账配置」
- **WHEN** 二级页展开
- **THEN** 分类 / 标签 / 模板与周期 / 规则 / 预算 五项并列可达
- **WHEN** 点「数据与备份」
- **THEN** 除原有导出导入外，可进「回收站」、可跑「账本健康自检」

#### Scenario: 路由零回归

- **GIVEN** 第 96 批重排后
- **WHEN** 逐项点开 6 张一级卡与两个二级页的全部入口
- **THEN** 全部可达，NavHost 里 `ledger` / `tags` / `bulk` / `trash` /
  `templates` / `budgets` / `categories` / `backup` 八个 route 字符串与
  v0.2.74 一致
- **AND** 「关于」仍显示原隐私基线文案

---

## ADDED Requirements

### Requirement: 设置入口层级改动由静态脚本守住

第 96 批：新增 `scripts/check_settings_menu.py`，把第 95 批散落在
`check_virtual_books.py` 里的设置菜单断言统一收口。脚本 MUST：

- 断言一级 `SettingsScreen` 无 `SectionTitle`、含 6 张卡的 route 与标题
- 断言 `tags` / `bulk` / `trash` / `categories` / `templates` / `budgets`
  MUST NOT 直接出现在一级
- 断言 `RecordConfigSettingsScreen` 含五项元数据入口、MUST NOT 混入
  `runHealthCheck` / `settingsVm()`
- 断言 `BackupSettingsScreen` 含 `onOpenTrash` / 回收站卡片 / 健康自检
- 断言 `LedgerApp` 八个 route 字符串逐字仍在

脚本 MUST 注册进 `build.yml` 的静态检查步骤。第 95 批的旧断言
（4 个分组标题 + 8 个一级 route）MUST 从 `check_virtual_books.py` 移除，
否则会与第 96 批结论互相打架。

#### Scenario: 层级回退会被拦下

- **GIVEN** 有人把「标签管理」重新加回设置一级
- **WHEN** 跑 `check_settings_menu.py`
- **THEN** 报 `元数据/数据入口 MUST 收进二级` 并 FAIL
