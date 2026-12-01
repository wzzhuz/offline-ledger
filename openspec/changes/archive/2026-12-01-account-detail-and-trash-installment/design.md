# 设计：回收站搬移、样式统一与独立页

## 1. 为什么不能物理删分期计划

`deleteRecord` 原本只做「写 trash 快照 → `recordDao.deleteById` → 重算余额」。
计划按 `recordId` 存在 `prefs.installmentPlansRaw`，删流水后仍在：
`AssetsViewModel` 的 `unbilledByAccount` 继续把未到期金额加进「本期对账」，
删掉 1380 的分期消费后对账金额凭空多出 1000；账户详情也还挂着 1 笔分期。

三条路里 A（显示侧过滤孤儿）能修显示但计划会一直留在 prefs 并进备份；
B（物理删）会让「从回收站恢复」后必须重填 —— 使用者明确在意「重装 / 恢复
之后还得重新设置分期信息」，否决。**选 C：跟着回收站走**。

## 2. C 的落地：不动 Room 表

`trash` 是 Room 表，改 `TrashEntryEntity` 加列要升表到 10，代价大且违背
「零改表可直接覆盖」。改成**与 trash 并列的第二串 SharedPreferences**：

| 动作 | `installmentPlansRaw` | `installmentTrashRaw` |
|---|---|---|
| 删除流水 | 去掉该 `recordId` | 收进该 `recordId` 的计划 |
| 回收站恢复 | 搬回原计划 | 去掉该 `recordId` |
| 彻底清除单条 | 不变 | 去掉该 `recordId` |
| 全量覆盖导入 | 从 payload 恢复 | 从 payload 恢复 |
| 物理删账户 | 去掉该 `accountId` | 去掉该 `accountId` |

`InstallmentTrash`（纯 JVM）提供 `moveToTrash / restoreFromTrash / purge /
dropByAccount` 四个成对出口，Repository 只负责把两串写回 prefs。
`BackupPayload.installmentTrashPlans` 与 `payload.trash` 一起导出 / 恢复，
`BackupSchema.CURRENT = 8`，`MIN_SUPPORTED = 1`。
`TrashViewModel.purge` 改走 `repository.purgeTrashRecord(originalId)` 事务，
MUST NOT 绕过 Repository 直接删 trash 行（否则计划残留）。

## 3. 样式名与「换壳必须换提交时机」

优惠 / 模板 / 备注 / 分期 / 账户走自绘 `BottomPickerSheet` = **底部工作表**
（Material Design 叫 Modal Bottom Sheet，项目内「一羽式底部 sheet」）；
标签原来走 Material3 `AlertDialog` = **居中模态对话框**。二者连关闭方式都不同。

统一成底部 sheet 时**真正的坑不是壳**：`TagPickerDialog` 原实现是点「确定」
才 `onConfirm(picked)`，而 3A「点上部空白关闭不丢输入」的前提是字段即时写
state。只换壳不改时机，点空白就把刚选的标签全丢了。故每次勾选 / 新建 /
清空都走 `update(next)` → `vm.setTags`，「完成」只负责关面板。

## 4. 编辑态模板 chip

`EntrySheet.TEMPLATE -> if (recordId == null) { ... }` 让编辑态 chip 点了什么都不弹。
模板不关联历史流水，编辑场景本来就不需要 → 直接隐藏，不做禁用态。
三分支统一 `+ templateChips`，编辑态总权重从 7.0 降到 6.1，点击区更宽，
MUST NOT 反过来缩字号或压 `heightIn(min = 40.dp)`。

## 5. 独立页

旧 `AccountDetailDialog` 是 `Dialog + Card`，塞了汇总 / 分期 / 上次对账 /
归档 / 余额调整折叠 / 200 条内嵌 `LazyColumn`，长列表与弹窗滚动打架，
且只能点「关闭」、没有系统返回语义。

新页 `AccountDetailScreen`：
- 手绘顶栏（项目独立页惯例，不引 `ExperimentalMaterial3Api.TopAppBar`），
  左上角返回 + 右上角 ⋮；route `account-detail/{accountId}`，`goBack()` 回资产页。
- 短按整卡进详情，长按仍由 `longPressDraggableHandle` 拖动。Compose 的
  `clickable` 与长按拖动是不同手势，真机仍待验「想拖动结果进了详情页」。
- ⋮ 五项：对账 / 编辑账户 / 删除账户 / 归档或恢复 / 查看全部流水。
  **上移下移砍掉**（整格拖动已覆盖）；归档 / 恢复不能漏，它原来在弹窗正文里当红色按钮。
- 编辑 / 删除 / 对账三个弹窗平移进独立页，`EditAccountDialog` 由 `private` 改 public 复用，
  `ReconcileDialog` 本就是独立文件。写操作后 `onChanged()` → `refreshTick + 1`。
- 整页用**一个 `LazyColumn`**（每块 `item` / `items`），MUST NOT 在 `Column` 里
  嵌套 `LazyColumn`（无限高度 + 内嵌滚动冲突）。

## 6. 查看全部流水与第 69 批约束

`check_stats_merge.py` 锁住 `LedgerApp` 里不得出现 `detailVm.filterBy`，
那是第 69 批 Q6A 拆掉的「统计页 → 三组回调 → 明细 VM」散落注入。
本批是账户详情页主动跳转，故收敛到 `DetailFilterLauncher.forAccount(...)`
单一出口：调用方只传账户三元组，周期 `19000101~99991231`（不限时间）
与唯一 `filterByAccount` 都在出口内，MUST NOT 把筛选逻辑散回 LedgerApp lambda。

## 7. 真机待验（留 `[ ]`）

- [ ] 编辑流水时没有「模板」chip；新建支出态仍是 6 枚且 360dp 不截字
- [ ] 标签从底部滑出，选完点上部空白关闭标签仍在；「不设置 / 清空」可用
- [ ] 删掉分期消费后资产页对账金额不再虚高、账户详情分期笔数减 1
- [ ] 回收站恢复该流水后分期计划原样回来；加密备份卸载重装恢复后同样
- [ ] 短按卡片进独立详情页、系统返回回资产页；长按仍能拖动排序
- [ ] 详情页 ⋮ 恰好 5 项、无上移下移；「查看全部流水」跳明细带账户筛选
