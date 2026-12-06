# 任务：第 157 批

## 1. ViewModel 与调用点

- [ ] 1.1 `DetailViewModel.settle` 增加 `atEpochMilli: Long` 参数（默认当前时刻）
- [ ] 1.2 调用点显式传 `settleTimestamp`，MUST NOT 再传 `System.currentTimeMillis()`
- [ ] 1.3 `repository.recordSettlement` 签名与事务零改动

## 2. 退款对话框时间选择

- [ ] 2.1 顶层新增 `settleTimestamp` / `showSettleDatePicker` / `showSettleTimePicker`
- [ ] 2.2 `AlertDialog` 内「到账账户」下方加 `DateTimeRow`，复用中奖返款页参数
- [ ] 2.3 三种 picker 与 `AlertDialog` 互斥收起/重开，金额与到账账户 state 不丢
- [ ] 2.4 `LedgerDatePicker` + `TimePickerDialog` 时区换算与 `PrizeReturnScreen` 同构
- [ ] 2.5 默认当前时刻，点「今天」回到当前时刻

## 3. 案例与单一真相

- [ ] 3.1 `AppFacts.CASE_STUDIES` 追加第 4 条「刷卡金返还怎么记」（7 行短句）
- [ ] 3.2 `AppFactsTest` 案例数 3→4、`titles` 列表追加、新增短行断言
- [ ] 3.3 `check_about_and_launcher.py` 案例锚点追加本条关键句
- [ ] 3.4 `check_kotlin_strings.py` PASS

## 4. 静态契约

- [ ] 4.1 新增/扩展 `check_settlement_time.py`，挂双 workflow
- [ ] 4.2 正面锁：`DateTimeRow` 出现在退款对话框、`atEpochMilli` 形参、
      案例第 4 条、`AppFactsTest` 新断言
- [ ] 4.3 反面拦：调用点残留 `System.currentTimeMillis()`、
      退款对话框内嵌套第二个 dialog、案例塞回 `MECHANISMS`
- [ ] 4.4 全量 `scripts/check_*.py` 零失败

## 5. 回归

- [ ] 5.1 退款超额拒绝、跨币种拒绝、到账账户可改零回归
- [ ] 5.2 「已退累计 / 剩余可报」刷新后正确
- [ ] 5.3 统计支出按 `SettlementNet` 净额，跨月归集按到账月
- [ ] 5.4 旧加密备份与全量 CSV 往返零回归
- [ ] 5.5 关于页四块 / 整行可点 / 详情页字号零回归

## 6. 发版

- [ ] 6.1 `defaultVersionName` / `version_contract.py` → `0.2.134`
- [ ] 6.2 push CI 静态检查 / 单测 / Debug / Release lintVital 全绿
- [ ] 6.3 release 出 `v0.2.134` tag + 坚果云上传（step 未跳过）
- [ ] 6.4 按 commit sha 用 Trees API 逐文件比对远端 blob 一致

## 7. 真机验收（留白）

- [ ] 7.1 退款选 2026-12-01 12:14 后明细页显示该时间、与银行流水一致
- [ ] 7.2 三种 picker 弹出/返回后金额与到账账户不丢
- [ ] 7.3 案例第 4 条整行可点进新页、字号观感
- [ ] 7.4 覆盖安装后冷启动无异常、数据不丢

## 8. 不做（如实登记）

- 场景 1「立减金怎么记」案例 → 归 `add-wallet-priority-offset`
- 权益钱包抵扣能力本身 → 归 `add-wallet-priority-offset`
- 退款入口文案改名 → 既有 UI 原词，案例 MUST 逐词对齐，本批不动
