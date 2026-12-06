# Delta for reporting-ui

## ADDED Requirements

### Requirement: 账户编辑页提供「本机」已导入图标选择入口

账户编辑页的图标区 SHALL 提供 4 个并列按钮：
「预置」「本机」「导入」「自动」。
「本机」SHALL 展开 `AccountCustomIcons.listRefs(context)` 返回的已导入图标网格，
选中后 SHALL 直接复用该 `custom:<uuid>` 引用，MUST NOT 生成新文件。

「预置」与「本机」的展开态 SHALL 互斥，点开一个 MUST 关闭另一个。
本机网格 SHALL 与预置网格同构：`chunked(5)` 排列、`AccountIconBox` 渲染、
选中态用主色 12% 底色、单行最小高度 44dp；
MUST NOT 套内层 `verticalScroll`（外层全页滚动已能带到）。

导入成功后新 ref SHALL 立刻追加进本机网格，不需重开编辑对话框。

**理由**：使用者反馈「导入的图片要给多个账户使用，每个都要自己导入，造成重复」；
数据模型本就允许多账户共用同一 ref，缺的只是选择入口。

#### Scenario: 第二个账户复用同一图标

- **GIVEN** 账户 A 已导入并关联 `custom:u1`，账户 B 正在编辑
- **WHEN** 点「本机」并在网格里选中 `u1` 的缩略图，保存
- **THEN** B 的 `iconRef` 为 `custom:u1`，与 A 指向同一文件
- **AND** `filesDir/account-icons/` 下 MUST NOT 新增第二个 PNG 文件

#### Scenario: 互斥与即时可见

- **GIVEN** 「预置」网格已展开
- **WHEN** 点「本机」
- **THEN** 预置网格收起、本机网格展开，两个网格 MUST NOT 同时显示
- **AND** 刚导入的新图标无需重开对话框就能在本机网格里看到

---

### Requirement: 管理页文案如实反映共享与删除契约

「记账配置 → 账户图标」页 SHALL 保留「被 N 个账户使用」标签，
SHALL 在空态与统计卡说明「已有图标可在其他账户的『本机』里直接选用、
同一图标可给多个账户用、不会重复落盘」。

底部说明 SHALL 改为「换掉某个账户的图标不会删文件；最后一个账户也换掉后，
文件才会在『清理全部未使用』里出现」，
MUST NOT 继续写「被使用的图标请到对应账户换掉、保存后文件会自动清理」。

**理由**：删除契约变了，说明文字不跟着改会把使用者引导去逐个换图标，
正是这次要消除的重复劳动。

#### Scenario: 共享后的管理页

- **GIVEN** 两个账户共用 `custom:u1`
- **WHEN** 打开账户图标管理页
- **THEN** 该图标显示「被 2 个账户使用」，且不出现在「清理全部未使用」计数里
- **AND** 页面文案说明可在其他账户直接选用

---

### Requirement: 单一真相说明可复用

`AppFacts`「自定义账户图标规格」SHALL 补一句
「已导入的图标可在其他账户的『本机』里直接选用，不会重复存文件」，
并保留 128×128 白圆底、104px 徽记、保留原色、PNG / JPG / WebP 三格式、
复杂背景拒绝、不进加密主备份、可清理未使用文件等既有口径。
MUST NOT 在别处另写一份图标规格说明。

#### Scenario: 关于页说法与真机一致

- **GIVEN** 打开关于 → 机制说明 → 自定义账户图标规格
- **WHEN** 阅读正文
- **THEN** 出现「本机」复用说明
- **AND** 关于页仍通过 `AppFacts.MECHANISMS` 取数据，无第二份文案

## MODIFIED Requirements

### Requirement: 账户图标关联与编辑表单（第 82 / 111 / 113 批）

**变更**：仅新增「本机」入口与互斥展开态。
`collectOldCustom` / `pendingDeleteRefs`、`EditAccountDialog` 11 参数签名、
`onConfirm` 传出 `iconRef` 与待删引用、设置一级 7 个入口 SHALL 全部零改动。
「自动」按钮仍把 `iconRef` 置空并回退按名称推断。

**理由**：共享不需要改数据契约，只补 UI；把签名与收集逻辑一起动会 unnecessarily
扩大回归面，违反第 113 批已经稳定的表单契约。

#### Scenario: 编辑表单零回归

- **GIVEN** 编辑任一账户
- **WHEN** 查看 `onConfirm` 参数与保存链路
- **THEN** 仍是 11 参数、`pendingDeleteRefs` 仍只记录不删
- **AND** 「自动」仍能回退到按名称推断图标

## REMOVED Requirements

### Requirement: 图标区仅三按钮且本机图标只能逐账户导入（第 82 批隐含口径）

移除原因：使用者明确要求「已导入图标可给多个账户复用」。
三按钮布局与「每个账户自己导入」的隐含假设整体作废。
归档本 change 时 MUST NOT 把这条误合并为「本机图标仍须逐账户导入」。
