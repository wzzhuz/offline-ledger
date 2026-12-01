# 账户详情独立页 / 分期计划随回收站 / 记一笔 chip 与标签一致性

## Why

v0.2.83 装机后四条反馈：

1. 交易记录修改里「模板」chip 点了没反应（编辑态 `when` 分支被 `recordId == null` 挡掉），修改场景也不需要 → 死入口，应隐藏。
2. 记一笔「标签」弹出的是居中对话框，和「优惠」「模板」等底部工作表不一致；想确认这种样式叫什么、能否统一。
3. **真 bug**：交易记录删除后，资产页里分期计划还在 —— `deleteRecord` 完全不碰 `prefs.installmentPlansRaw`，未到期金额仍被加进「本期对账」，对账金额凭空虚高。
4. 资产详情是居中弹窗、要点击卡片右侧 ⋮ 才能进；建议改成独立页 + 点条目直达 + 右上角 ⋮ 收口，并砍掉已有拖动排序覆盖的「上移 / 下移」。

## What Changes

- **1A**：标签从 `AlertDialog` 改成与其他五个入口同构的 `BottomPickerSheet`（Modal Bottom Sheet / 一羽式底部 sheet），并**即时写 state**（原「点确定才提交」与 3A 点空白关闭冲突，会丢刚选的标签）；补「不设置 / 清空」。
- **1 隐藏模板 chip**：`EntryChipBar` 按 `state.isEditing` 统一剔除模板 chip，编辑态枚数变支出 5 / 收入 4 / 转账 3。
- **2C（使用者确认：C 就是跟着回收站处理）**：分期计划随回收站生命周期搬移。`LedgerPrefs` 新增 `installmentTrashRaw`，删除流水时计划从 active 移入、恢复时搬回、彻底清除单条 / 全量覆盖导入 / 物理删账户时同步清理。`BackupPayload` 增 `installmentTrashPlans`（与 `trash` 并列），`BackupSchema.CURRENT` 7 → 8，`MIN_SUPPORTED` 仍 1。**零改 Room 表**（version 仍 9）。
- **3A**：新增 `AccountDetailScreen` 独立页与 `account-detail/{accountId}` route；资产页短按整卡直达、撤掉卡片 ⋮ 与 7 项菜单；详情页右上角 ⋮ 收口 5 项，砍上移下移；`EditAccountDialog` 改 public 复用。
- **4A**：详情页保留最近 200 条内嵌流水，另给「查看全部流水」走 `DetailFilterLauncher` 唯一出口跳明细页按账户筛选、不限时间。

## Capabilities

- `reporting-ui`：MODIFIED 四条（低摩擦 / chips / 分期备份往返 / 记一笔保持低摩擦），ADDED 一条「账户详情独立页与卡片直达」。

## Impact

零改表（Room version 仍 9）、零改余额引擎 / 统计 SQL / CSV、零新增依赖 / 权限 / `INTERNET`、4 Tab 主结构不变，可直接覆盖 v0.2.83。
v7 及更早备份缺 `installmentTrashPlans` 按空列表解析，回收站流水仍可恢复（只是没有配套分期）。
