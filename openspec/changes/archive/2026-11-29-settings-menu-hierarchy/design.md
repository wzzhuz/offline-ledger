# 第 96 批 Design：设置菜单层级重排

## 决策 1：撤掉全部组标题，改用层级表达

第 95 批的 4 个 `SectionTitle` 全部删除，`private fun SectionTitle` 也删
（留着会有 lint unused warning）。一级页回到「标题 + 6 张卡 + 底部隐私文字」。

理由：用户原话「组标题是冗余信息更多了」。分组标题解决的是**同一层级里的
视觉节奏**，而这里的问题是**东西放错了层级**；加标题只是把割裂包装得整齐点，
信息量反而增加。

## 决策 2：一级 6 张卡，二级两个聚合页

按「是不是一个可独立管理的对象 + 改动频率」判据：

| 层级 | 内容 |
|---|---|
| 一级 | 数据与备份 / 自动记账·文本诊断 / 记账配置 / 虚拟账本 / 偏好 / 安全 |
| 二级·记账配置 | 分类 / 标签 / 模板与周期 / 规则 / 预算 |
| 二级·数据与备份 | 备份 / CSV / 导入 / Firefly / 快照 / 回收站 / 健康自检 |

**虚拟账本留一级**是关键边界：它回答「怎么看一组账」，和「怎么记一笔」
的元数据不是同一个域；而且它刚做完、有独立设置页与切换入口，
收进二级会多点一次且不好找。

`LedgerSettingsScreen` 改名 `RecordConfigSettingsScreen`，
TopBar 标题「记账配置」；**NavHost 的 route 字符串仍为 `"ledger"`**，
避免动 NavHost 图。旧页面 `settingsVm()` / 健康自检 / 回收站三块移除，
现在这一页是纯入口列表，无 ViewModel。

## 决策 3：回收站与健康自检迁到数据域

`BackupSettingsScreen` 本来就持有 `settingsVm()`，迁移成本极低：

- 加 `onOpenTrash: () -> Unit = {}` 参数 → `LedgerApp` 里
  `navController.navigate("trash")`
- 加一张 `SettingGroupCard("回收站", ...)`
- 加「账本健康自检」Button → `vm.runHealthCheck()` + `state.healthText` 显示

「回收站」管已删流水、「健康自检」是库诊断，都属于「数据」，
和分类/模板放一起才一直是违和感的来源。

## 决策 4：路由零改动

8 个 route 字符串全部保留：`ledger` / `tags` / `bulk` / `trash` /
`templates` / `budgets` / `categories` / `backup`。
改的只是**谁调用**——`tags` 和 `bulk` 从设置一级移到 `RecordConfigSettingsScreen`
内部，`trash` 从旧账本页移到 `BackupSettingsScreen` 内部。
`TextIntakeActivity.ACTION_TEXT_INTAKE_DEBUG` 内部入口逐字不动。

## 决策 5：静态断言收口到独立脚本

第 95 批把「设置主菜单 4 分组 / 8 个一级 route」断言塞在
`check_virtual_books.py` 里，语义不搭，且第 96 批会与之直接冲突。
本批：

- 从 `check_virtual_books.py` 移除那段
- 新增 `scripts/check_settings_menu.py`，集中断言：
  一级无 `SectionTitle`、6 张卡的 route 与标题、元数据入口 MUST NOT
  在一级、`RecordConfigSettingsScreen` 五项齐全且不混数据域、
  `BackupSettingsScreen` 含回收站与健康自检、`LedgerApp` 八个 route 仍在
- `build.yml` 静态检查步骤注册新脚本（**缩进 10 空格**，
  第 86 批因丢缩进把 YAML 块提前终止过）

## 考虑过的其他方案（否决）

| 方案 | 否决理由 |
|---|---|
| 保留组标题、只调顺序 | 用户明确说组标题冗余 |
| B 全平铺取消所有二级（11~12 张卡） | 低频项天天占首屏，一级变长；和铁律 3 的低摩擦观感相悖 |
| C 只把标签+规则并进旧「账本」页 | 「账本」筐名仍不准，预算/回收站/健康自检还是一锅粥 |
| 虚拟账本也收进二级 | 与「怎么记一笔」不同域，且刚做完的完整功能域，多点一次不好找 |
| 改 route 名 `ledger` → `record-config` | 会动 NavHost 图、动调用点、动静态脚本，零收益 |
| 给二级页再加小节标题 | 又回到「靠视觉分组」的老路 |

## 影响面核查

- `reporting-ui` 1 MODIFIED + 1 ADDED，逐块比对正文一致
- 静态脚本 14 → 15 个，全部 PASS；`check_workflow_syntax.py` 通过
- 版本号 0.2.74 → 0.2.75
- 零改表（version 仍 9）、零改备份 DTO / CSV / 预置分类清单、
  零新增依赖 / 权限 / `INTERNET`、可直接覆盖 v0.2.74
