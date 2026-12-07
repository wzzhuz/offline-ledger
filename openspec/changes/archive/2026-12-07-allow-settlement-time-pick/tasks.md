# 任务：第 157 批

## 1. ViewModel 与调用点

- [x] 1.1 `DetailViewModel.settle` 增加 `atEpochMilli: Long` 参数（默认当前时刻）
- [x] 1.2 调用点显式传 `settleTimestamp`，MUST NOT 再传 `System.currentTimeMillis()`
- [x] 1.3 `repository.recordSettlement` 签名与事务零改动

## 2. 退款对话框时间选择

- [x] 2.1 顶层新增 `settleTimestamp` / `showSettleDatePicker` / `showSettleTimePicker`
- [x] 2.2 `AlertDialog` 内「到账账户」下方加 `DateTimeRow`，复用中奖返款页参数
- [x] 2.3 三种 picker 与 `AlertDialog` 互斥收起/重开，金额与到账账户 state 不丢
- [x] 2.4 `LedgerDatePicker` + `TimePickerDialog` 时区换算与 `PrizeReturnScreen` 同构
- [x] 2.5 默认当前时刻，点「今天」回到当前时刻

## 3. 案例与单一真相

- [x] 3.1 `AppFacts.CASE_STUDIES` 追加第 4 条「刷卡金返还怎么记」（7 行短句）
- [x] 3.2 `AppFactsTest` 案例数 3→4、`titles` 列表追加、新增短行断言
- [x] 3.3 `check_about_and_launcher.py` 案例锚点追加本条关键句
- [x] 3.4 `check_kotlin_strings.py` PASS

## 4. 静态契约

- [x] 4.1 新增/扩展 `check_settlement_time.py`，挂双 workflow
- [x] 4.2 正面锁：`DateTimeRow` 出现在退款对话框、`atEpochMilli` 形参、
      案例第 4 条、`AppFactsTest` 新断言
- [x] 4.3 反面拦：调用点残留 `System.currentTimeMillis()`、
      退款对话框内嵌套第二个 dialog、案例塞回 `MECHANISMS`
- [x] 4.4 全量 `scripts/check_*.py` 零失败

## 5. 回归

- [x] 5.1 退款超额拒绝、跨币种拒绝、到账账户可改零回归
- [x] 5.2 「已退累计 / 剩余可报」刷新后正确
- [x] 5.3 统计支出按 `SettlementNet` 净额，跨月归集按到账月
- [x] 5.4 旧加密备份与全量 CSV 往返零回归
- [x] 5.5 关于页四块 / 整行可点 / 详情页字号零回归

## 6. 发版

- [x] 6.1 `defaultVersionName` / `version_contract.py` → `0.2.134`
- [x] 6.2 push CI 静态检查 / 单测 / Debug / Release lintVital 全绿
- [x] 6.3 release 出 `v0.2.134` tag + 坚果云上传（step 未跳过）
- [x] 6.4 按 commit sha 用 Trees API 逐文件比对远端 blob 一致

## 7. 真机验收（留白）

- [ ] 7.1 退款选 2026-12-01 12:14 后明细页显示该时间、与银行流水一致
- [ ] 7.2 三种 picker 弹出/返回后金额与到账账户不丢
- [ ] 7.3 案例第 4 条整行可点进新页、字号观感
- [ ] 7.4 覆盖安装后冷启动无异常、数据不丢

## 8. 不做（如实登记）

- 场景 1「立减金怎么记」案例 → 归 `add-wallet-priority-offset`
- 权益钱包抵扣能力本身 → 归 `add-wallet-priority-offset`
- 退款入口文案改名 → 既有 UI 原词，案例 MUST 逐词对齐，本批不动

## 9. 实施与发版留痕（2026-12-06）

- 实现 commit `8b5d515`：`DetailViewModel.settle` 增 `atEpochMilli` 并显式传参；
  退款 `AlertDialog` 加 `DateTimeRow` + 日期 / 时间 picker，三种 picker 与对话框
  互斥收起/重开，`settleAmount` / `settleToAccountId` / `settleTimestamp` 全在顶层
- `AppFacts.CASE_STUDIES` 3→4、「刷卡金返还怎么记」7 行短句；
  `AppFactsTest` 与 `check_about_and_launcher.py` 同步；新增
  `check_settlement_time.py` 挂双 workflow（正面锁传参、反面拦写死当前时间）
- 版本 `0.2.134`；push CI `47639376489` success；
  release `47639950438` success（静态 / 单测 / R8 / 建 tag / 坚果云五步全绿）
- 产物 `offline-ledger-v0.2.134-release-8b5d5157.apk`，**3.61 MiB**（零改表，
  可直接覆盖安装）；按 commit sha 用 Trees API 逐文件比对远端 blob 一致
- 真机 §7 四项仍 `[ ]`，待使用者按组级确认回填

## 10. 第 159 批真机回归修复（v0.2.136）

使用者真机反馈：① 报销 / 退款选时间时，时间弹窗在下层选不了；
② 进详情页点报销 / 退款后跑到明细列表页，选中奖返款不修改时
系统手势返回直接退出 App。判定为**实现偏离修正**，两批尚未归档，
不新建 change，随 `v0.2.136` 一起出包。

- [x] 10.1 时间 picker 去掉重组里立即 `showSettleTimePicker = false`，
      改 `LaunchedEffect(Unit)` 只 show 一次 + `setOnDismissListener` 复位
- [x] 10.2 「报销 / 退款」「中奖返款」入口不再置 `actionRow = null`，
      详情页留在底层，关闭后回详情页而非列表页
- [x] 10.3 两个二级态各挂 `BackHandler`；退款态 picker 展开时只关 picker
- [x] 10.4 退款关闭收敛为单一出口 `closeSettle()`
- [x] 10.5 退款成功 / 返款保存 `detailRevision++`，三个摘要
      `produceState` key 追加 `detailRevision`，避免保留详情页后摘要不刷新
- [x] 10.6 `check_settlement_time.py` 正面锁修复锚点、反面拦旧写法
- [x] 10.7 版本 `0.2.136`（相对 `v0.2.135` 零改表，可直接覆盖安装）
- [ ] 10.8 真机复验：时间弹窗可点、选完金额与到账账户不丢；
      两个入口系统手势返回回详情页而非退出 App

§7 真机四项因上述回归未实际验完，仍留 `[ ]`，MUST NOT 回填为通过。

### 10.9 发版留痕（2026-12-06）

- commit `b276c00`；push CI `47649604178` success（静态 / 单测 / Debug /
  Release lintVital 全绿）；release `47650083499` success
  （静态 / 单测 / R8 / 整理产物 / 建 tag / 坚果云六步全绿，上传未跳过）
- 产物 `offline-ledger-v0.2.136-release-b276c002.apk`，**3.61 MiB**
- SHA256 `7fafc09bc57040667b10a8c94e962eae858643c25e6a5516869b1c5152e4c299`
- 按 commit sha 用 Trees API 比对 993 个文件 blob 全一致
- 相对 `v0.2.135` 零改表、同签名，可直接覆盖安装；
  但**从 `v0.2.134`（DB 14）直接跳过 135 装 136 仍会开库失败**，
  MUST 先装 135 或卸载重装再导入备份（已在最终回复明确告知）
- 真机 §7 四项 + §10.8 一项仍 `[ ]`，待复验后按组级确认回填
