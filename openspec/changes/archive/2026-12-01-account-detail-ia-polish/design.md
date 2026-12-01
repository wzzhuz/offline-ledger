# Design · 第 106 批

## 决策表

| # | 决策 | 理由 / 被否决 |
|---|---|---|
| 1 | 活跃卡片 + 已完成紧凑表格式一行、默认折叠 | 360dp 下 6 列真表格会 ellipsis；项目无表格组件，从零造不划算。两种密度各归其位 |
| 2 | 完成判定 `settled \|\| remaining<=0` | 只看 settled 会让自然走完的计划永久占位 |
| 3 | 清理 = 折叠区一键 + 二次确认，**不自动定时** | 离线 App 无后台；保留多久偏好差异大，一键更透明 |
| 4 | 清理只删计划，不删流水 | 流水 / 金额 / 分类全在 `records`；计划只是对账辅助元数据 |
| 5 | 按 `recordId` 批量反查交易摘要 | 内嵌流水 LIMIT 10，老分期消费排不进来会显示「未知交易」 |
| 6 | `RecordRowCard` 抽到 `ui/components` | 明细页与详情页共用单一出口，避免两套渲染 |
| 7 | 内嵌 200 → 10 条 + 查看全部置顶 | 信息变多、总长度反而变短 |
| 8 | 只用现成 4 指标 | 月度流入 / 流出要扩 DAO 聚合，本批不夹带 |
| 9 | 进度条用 `Row + Box(weight)` | 不引实验性 API；weight MUST `coerceAtLeast(0.001f)` |
| 10 | 不改备份 DTO | v0.2.84 刚升 CURRENT 8，本批别再动 |

## 被否决方案

- 全表格 6 列（窄屏挤爆）
- 用 `state.records` 匹配交易名（LIMIT 会漏）
- 自动定时清理（无后台、偏好差异）
- 只折叠不给清理入口（备份里永远带无用元数据）
- 完成的计划物理删除（历史查不到）；本批改为**用户显式一键**且只删辅助计划
- 为本批加按账户月度聚合 SQL
- 把明细行组件复制第二份到详情页

## 数据口径

- 分期计划：`LedgerPrefs.installmentPlansRaw`，控制字符分隔，单笔 12 段约 80–100B，
  **不进 Room**；`installmentTrashRaw` 由回收站生命周期管，两处不混。
- 清理后资产页 `unbilledByAccount` 不变：已完成计划 `unbilledCents` 恒为 0。
- 恢复旧加密备份会把已完成计划带回来（旧 payload 里还有），属备份语义。
- 隐藏金额：汇总卡两行都走 `formatCents` 单一出口。

## 一处实现记录

抽取 `RecordRowCard` 时按注释文本 `index()` 定位，误命中上方日期头函数的注释，
把 `color = ...` 截断；`git checkout HEAD -- DetailScreen.kt` 恢复基线后
按行号（549–701）精确切块重做。静态脚本 `check_extra_amount.py` 的
「明细行缺划线原价」断言同步指向 `ui/components/RecordRowCard.kt`。
