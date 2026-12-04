# Delta for reporting-ui

## ADDED Requirements

### Requirement: 补充预制分类入口收进记账配置页

设置页 SHALL 保持一级入口数量与层级不变；「补充预制分类」SHALL 作为
「记账配置」二级页的一张 `SettingGroupCard`（route `preset-sync`），
与「分类管理」相邻，MUST NOT 挂到「数据与备份」页。
入口名称 SHALL 为「补充预制分类」，MUST NOT 叫「导入」，
以免与「账单导入 / Firefly III / 从 CSV 重建」混淆
（活文档 §7.18：一个入口两种语义比没有入口更糟）。
页面 SHALL 用 `SettingsPageTopBar` + 惰性列表 + 紧凑行，
缺失预览 SHALL 逐条可勾选，写入前 SHALL 二次确认。

#### Scenario: 入口层级

- **GIVEN** 使用者打开设置
- **WHEN** 进入「记账配置」
- **THEN** 可见「补充预制分类」卡片且位于「分类管理」下方
- **AND** 设置一级页的 7 张卡数量与顺序不变

#### Scenario: 单个入口单一语义

- **GIVEN** 使用者打开「补充预制分类」
- **WHEN** 查看页面
- **THEN** 只提供「按 id 补缺失预制分类」一种动作
- **AND** 不提供清库、覆盖导入、备份恢复或账户模板导入

**理由**：补种是增量插行、备份是整表替换，两者语义相反，
放同一页或共用「导入」命名会让使用者以为会覆盖已有数据。
