# reporting-ui Delta（第 105 批，已合并主 spec）

## ADDED Requirements

### Requirement: 账户详情独立页与卡片直达

账户详情 SHALL 为**独立页**（route `account-detail/{accountId}`），MUST NOT 再是
居中弹窗；系统返回键与左上角返回 SHALL 回资产页，MUST NOT 改 4 Tab 主结构。
资产页 SHALL 支持**短按整张账户卡直达**详情页；整格长按 SHALL 仍由
`longPressDraggableHandle` 拖动排序，两种手势 MUST 共存。

详情页右上角 ⋮ SHALL 收口 5 项：对账 / 编辑账户 / 删除账户 /
归档或恢复 / 查看全部流水。「上移」「下移」MUST 砍掉；资产页卡片右侧 ⋮
与 7 项菜单 SHALL 撤掉。

详情页 SHALL 展示汇总（余额 / 本期对账 / 上次对账 / 关联笔数）、逐笔分期、
余额调整折叠与账户专属流水。页内 SHALL 保留最近 200 条内嵌列表，
另 SHALL 提供「查看全部流水」跳明细页按账户筛选、不限时间，
筛选 SHALL 走 `DetailFilterLauncher` 唯一出口。整页 SHALL 用一个
`LazyColumn`，MUST NOT 嵌套 `LazyColumn`。

#### Scenario: 点卡片进详情、返回回资产页

- **GIVEN** 资产页任意一张未归档账户卡
- **WHEN** 短按卡片、再按系统返回键
- **THEN** 进入独立详情页、返回回资产页，MUST NOT 退到桌面
- **AND** 长按同一张卡仍能拖动排序

#### Scenario: 右上角 ⋮ 五项可用

- **GIVEN** 已进入账户详情页
- **WHEN** 点右上角 ⋮
- **THEN** 恰好 5 项，MUST NOT 出现「上移」「下移」
- **AND** 点「查看全部流水」进入明细页并带该账户筛选，不限时间

## MODIFIED Requirements

### Requirement: 记一笔保持低摩擦

底部选择器 SHALL 支持点上部空白关闭，字段 SHALL 即时写 state、关闭不回滚。
第 105 批 1A：标签 SHALL 与其余五个入口同构，统一为**底部工作表**
（Modal Bottom Sheet / 一羽式底部 sheet），MUST NOT 再用居中 `AlertDialog`；
换壳 MUST 同时把提交时机改成即时写 state，MUST NOT 残留「点确定才提交」。
编辑态 SHALL 隐藏「模板」chip（模板不关联历史流水，是点了没反应的死入口），
编辑态枚数为支出 5 / 收入 4 / 转账 3。

#### Scenario: 标签选完点空白关闭不丢输入

- **GIVEN** 用户点开标签底部 sheet 并勾了两个标签
- **WHEN** 点击 sheet 上部空白区域
- **THEN** sheet 关闭且两个标签仍在，不弹二次确认
- **AND** 点「不设置 / 清空」后标签为空

### Requirement: 记一笔低频项由键盘上方芯片直达

新建态枚数 / 顺序 / 权重同第 104 批（支出 6 枚 1.8/1.4/1.1/0.9/0.9/0.9，
收入 5 枚、转账 4 枚）。**编辑态 SHALL 统一剔除「模板」chip**，
MUST NOT 用禁用态代替隐藏。

#### Scenario: 编辑态没有模板 chip

- **GIVEN** 从明细页点开一笔历史流水
- **WHEN** 查看键盘上方 chips
- **THEN** 没有「模板」chip，其余 chip 点击区 MUST NOT 缩小

### Requirement: 分期计划随加密备份往返

`BackupSchema.CURRENT` SHALL 为 8、`MIN_SUPPORTED` SHALL 保持 1。
第 105 批 2C：分期计划 MUST 随回收站生命周期搬移。删除流水时命中的计划
SHALL 从 active 移入 `installmentTrashRaw`（`payload.installmentTrashPlans`
与 `payload.trash` 并列），MUST NOT 物理删、MUST NOT 留在 active；
恢复 SHALL 原样搬回；彻底清除单条 / 全量覆盖导入 / 物理删账户 SHALL 同步清理。
回收站配套计划 SHALL 随加密备份往返；v7 及更早备份缺键按空列表兼容。

#### Scenario: 删除分期消费后对账不再虚高，恢复后计划回来

- **GIVEN** 一笔 5 期分期消费，未到期金额 1000 元
- **WHEN** 删除该流水
- **THEN** 资产页「本期对账」MUST NOT 再加上这 1000 元，分期笔数减 1
- **AND** 回收站里配套计划仍在（随加密备份往返）
- **WHEN** 从回收站恢复该流水
- **THEN** 分期计划与未到期金额原样回来，MUST NOT 要求重新设置

### Requirement: 分期消费一次性全额记账

沿用第 104 批 2A：支出态第 6 枚「分期」chip → 底部 sheet，编辑态可原地改计划。
补充：删除该流水时计划 SHALL 按上条随回收站搬移，MUST NOT 变成孤儿。
