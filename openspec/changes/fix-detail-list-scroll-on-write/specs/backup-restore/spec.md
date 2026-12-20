## MODIFIED Requirements

### Requirement: 导入结果反馈与当前页刷新

所有导入 / 备份恢复成功后，系统 SHALL 在对应页面给出整页结果视图
（写入 / 跳过 / 新建账户 / 新建分类 / 期初应用 / 期初跳过，附耗时与文件总行数）
并附一次 Snackbar 反馈，MUST NOT 只用一行容易被挤出屏幕的 message，
也 MUST NOT 在写入完成后自动返回。写入失败 SHALL 同样显示结果视图并给出失败原因，
MUST NOT 停留在运行中动画。
写入期间 SHALL 显示「正在写入 N 条」与进度指示，MUST NOT 只把确认按钮置灰。
Firefly III 结果视图 SHALL 提供「去看明细」（成功时）与「完成」入口。
结果状态 MUST 由 `MutableStateFlow.update` 原子更新，MUST NOT 被并行的
分类 / 账户 reload 协程基于旧快照覆盖回运行中态；长耗时写操作的状态机
SHALL 有单一出口，MUST NOT 在多个分支分别赋值结果。
写操作成功后 SHALL 发一次进程内数据变更事件，明细 / 资产 / 统计 MUST
在**当前月份 / 当前币种**立即重查，使用者 MUST NOT 靠「切月份再切回来」触发刷新。
明细页接到该事件 SHALL 以 `LazyPagingItems.refresh()` 失效当前 `PagingSource`，
MUST NOT 写回 `RecordFilter.revision` 重建 `Pager`；
**列表滚动位置与筛选条件 MUST NOT 因任何写操作后的刷新被清空**。
明细页与资产页 SHALL 各自使用官方 `PullToRefreshBox` 提供下拉刷新：
手势只在可滚动内容已到顶部、不能继续上划时接管，超过阈值松手触发，
刷新完成 SHALL 给出结果反馈；两页刷新标志 MUST 相互分离且与首屏加载分离。
MUST NOT 用教手势的常驻小字、MUST NOT 自造拖动动画、MUST NOT 额外增加
TopAppBar 无障碍刷新按钮（使用者明确要求不增加业务按钮）。

#### Scenario: 导入后不切月份

- **GIVEN** 使用者在明细页当前月份，从设置页完成一次 Firefly III 导入
- **WHEN** 回到明细页
- **THEN** 当前月份立即出现新流水，月度合计与日头同步更新
- **AND** 列表滚动位置与筛选条件不因刷新而被清空

#### Scenario: 写入结果的原子性

- **GIVEN** 一次 1916 行 Firefly III 导入，写入期间同时触发分类与账户列表重载
- **WHEN** 事务提交、结果状态与两个重载先后完成
- **THEN** 页面显示整页结果视图（含写入 / 跳过 / 耗时 / 总行数）
- **AND** MUST NOT 被任一重载协程覆盖回「正在写入」或回到选文件说明

#### Scenario: 资产页下拉刷新

- **GIVEN** 资产页账户列表已滚到顶部
- **WHEN** 使用者向下拉超过阈值并松手
- **THEN** 账户与按币种小计重查，显示 Snackbar 反馈，且不出现双转圈

#### Scenario: 写操作后逐笔编辑不回顶

- **GIVEN** 明细页筛选某账户全部记录并滑到中段
- **WHEN** 编辑其中一条并保存，触发一次进程内数据变更事件
- **THEN** 该行内容更新、列表仍停在中段、筛选条件不变
- **AND** MUST NOT 通过重建 `Pager` 让 `anchorPosition` 失效
