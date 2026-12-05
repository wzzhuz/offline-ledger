# 任务（第 148 批 · v0.2.124）

## 1 净额口径单一真相

- [x] 1.1 新增 `engine/SettlementNet.kt`：`netExpense` / `balance` / `netPoint`
- [x] 1.2 新增 `SettlementNetTest.kt` 5 个纯 JVM 单测（同月 / 跨月 / 超额 / 无退款 / 收入不动）
- [x] 1.3 MUST NOT 把 `balance` 写成 `收入 − netExpense`（跨月 +470 会被抹平）

## 2 明细页

- [x] 2.1 `MonthOverview` 改存 `grossExpenseCents` / `settlementCents`，展示值派生
- [x] 2.2 `refreshOverview` 复用既有月退款合计 + 新增按日退款聚合，日头按日扣
- [x] 2.3 纯退款日补一行，日头数字不缺失
- [x] 2.4 `DetailScreen` 读 `expenseCents` / `balanceCents` 零改动

## 3 统计页

- [x] 3.1 `StatsUiState` 加 `grossExpenseCents` / `balanceCents`
- [x] 3.2 `totalExpenseCents` 与 `netExpenseCents` 统一为净额；日均 / 进度条 / 排行分母跟着对齐
- [x] 3.3 脚注改三数「毛支出 · 已退 · 净支出」
- [x] 3.4 `StatsScreen` 结余改读 `state.balanceCents`
- [x] 3.5 日线 / 月线 / 年线支出值与净结余线按 `netPoint` 扣退款
- [x] 3.6 `ChartData.netSlices` / `checkTotals` / 预算 `mNetTotal` 一行不动

## 4 Q5 与 DAO

- [x] 4.1 `recordSettlement` 的 `excludeFromStats` 继承原支出
- [x] 4.2 新增 `DaySettlementRow` / `MonthSettlementRow` 与 3 条只读聚合，全部带 `excludeFromStats = 0`
- [x] 4.3 既有 6 条收支 SQL / 3+3 条 SETTLEMENT SQL / `StatRules` 零改动

## 5 契约与版本

- [x] 5.1 主 spec `reporting-ui` / `ledger-transactions` / `category-stats` 追加第 148 批修订章节，旧文不删
- [x] 5.2 四件套新建（本 change），`check_archive_state.py` 白名单加当期
- [x] 5.3 `check_settlement_net_display.py` 新建并挂 build / release 双 workflow
- [x] 5.4 `defaultVersionName` 与 `EXPECTED_VERSION` 同步 `0.2.124`（P3-a 单一真相）
- [x] 5.5 全量静态脚本本地自查（含未挂载脚本）

## 6 不改清单（守护）

- [x] 6.1 零改表 / 零 Migration / 零备份格式 / 零全量 CSV 格式变化
- [x] 6.2 余额聚合 / `LedgerEngine` / 余额重算 / 统计口径常量零改动
- [x] 6.3 金额恒正、累计上限、同币种校验、4 Tab、三条铁律
- [x] 6.4 零新增依赖 / 权限 / `INTERNET`

## 7 真机验收（留 `[ ]`，由使用者确认）

- [ ] 7.1 车票 500 → 退 470：明细页 `支出 30 / 结余 −30`
- [ ] 7.2 统计页大数字 `30`、结余 `−30`、脚注三数 `500 / 470 / 30`
- [ ] 7.3 银行卡 −500 / 微信 +470 余额不变，分类占比 / 预算仍按净支出
- [ ] 7.4 跨月退款：退款发生月结余体现 +470，不出现负支出
- [ ] 7.5 原支出勾「不计入收支」后退款：结余不凭空增加
- [ ] 7.6 趋势卡月/年/多年支出线与净结余线扣退款；旧数据零回归
- [ ] 7.7 旧加密备份 / 全量 CSV 包恢复零回归

## 8 出包

- [x] 8.1 push CI `47493348389` 全绿（本地全量静态脚本 46 PASS / 0 FAIL，
      单测含新增 5 个 `SettlementNetTest`，Debug 与 Release lintVital 全过）
- [x] 8.2 release `47493826091` 全绿：静态检查 / 单测 / R8 / 签名 /
      「创建 tag 并发布 Release」/「上传到坚果云」全部 success；
      tag `v0.2.124`，附件
      `offline-ledger-v0.2.124-release-33f98f9b.apk` 3,755,664 B；
      构建指标制品名 `offline-ledger-metrics-v0.2.124-p-m-nsfalse`
      证实 `nutstore_skipped=false`，未走「未配置 Secrets 跳过」分支
- [x] 8.3 实测编号回填（本 commit，不出包、不升版本）

> 实现提交 `33f98f9b`（20 文件），零实现期 FAIL、零回滚。
