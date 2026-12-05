# 任务（第 147 批 · v0.2.123）

## 1 到账账户可改（默认原路）

- [x] 1.1 `recordSettlement` 加 `toAccountId: Long? = null`，默认原支出账户
- [x] 1.2 事务内校验到账账户存在 + 币种与原支出一致，不一致拒绝且不写库
- [x] 1.3 退款弹窗新增「到账账户：xxx · 更改」一行
- [x] 1.4 点「更改」关 AlertDialog → 开 `AccountSelectDialog` → 选完重开，金额不丢
- [x] 1.5 只列同币种、未归档账户；取消 / 关闭 / 成功都清空两个 state
- [x] 1.6 错误文案合并「或到账账户币种不一致」，不新增弹窗

## 2 原支出详情页逐笔退款记录

- [x] 2.1 `RecordDao` 增 `SettlementLinkRow` + `settlementLinksFor(originalId)`
- [x] 2.2 `DetailViewModel` 增 `SettlementSummary` 与 `settlementSummary(id)` 单一组装出口
- [x] 2.3 `DetailScreen` 用 `produceState(target.id, refreshTick)` 取摘要并传入详情页
- [x] 2.4 `RecordDetailPage` 渲染「退款记录 / 已退累计 / 剩余可报」，非支出传 null
- [x] 2.5 SETTLEMENT 自身详情页保持只读，不新增编辑入口

## 3 契约与版本

- [x] 3.1 主 spec 571 条 MODIFIED 并保留旧文留痕 + 2 个 Scenario
- [x] 3.2 主 spec 630 条补逐笔视图契约 + 1 个 Scenario
- [x] 3.3 四件套新建（本 change），`check_archive_state.py` 白名单加当期
- [x] 3.4 `check_refund_settlement.py` 新建并挂 build / release 双 workflow
- [x] 3.5 `defaultVersionName` 与 `EXPECTED_VERSION` 同步 `0.2.123`（P3-a 单一真相）
- [x] 3.6 全量静态脚本本地自查（含未挂载脚本）

## 4 不改清单（守护）

- [x] 4.1 零改表 / 零 Migration / 零备份格式 / 零全量 CSV 格式变化
- [x] 4.2 `aggregateAccountDeltas` / `LedgerEngine` / 余额重算零改动
- [x] 4.3 `StatRules.SQL_STAT_RELEVANT` 与净支出 = 毛支出 − SETTLEMENT 零改动
- [x] 4.4 累计上限「已报 + 本次 ≤ 原支出」、金额恒正、SETTLEMENT 不走手工记一笔
- [x] 4.5 零新增依赖 / 权限 / `INTERNET`；`AccountSelectDialog` 自身零改动

## 5 真机验收（留 `[ ]`，由使用者确认）

- [ ] 5.1 原路退款零回归（不改到账账户，结果与 v0.2.122 一致）
- [ ] 5.2 车票 500 → 退款 470 改到账微信零钱：银行卡 −500 / 微信 +470
- [ ] 5.3 上一步统计净支出 30、收入不增加、分类沿用原分类
- [ ] 5.4 跨币种账户不出现在选择器；绕过 UI 直接传跨币种 id 被拒且余额不变
- [ ] 5.5 同一笔连退 30 + 70 后，详情页逐笔、已退累计 100、剩余可报 0 正确
- [ ] 5.6 点「更改」选账户再返回，已输入的 470.00 不丢
- [ ] 5.7 旧 SETTLEMENT 数据、旧加密备份 / 全量 CSV 包恢复零回归

## 6 出包

- [x] 6.1 push CI `47489175277` 全绿（静态检查 / 单测 / Debug / Release lintVital）
- [x] 6.2 release `47489205987` 全绿：tag `v0.2.123`、附件
      `offline-ledger-v0.2.123-release-2f1c05cd.apk` 3,755,664 B、
      坚果云 step success 且 `nutstore_skipped=false`（构建指标制品名
      `...-nsfalse`，未走「未配置 Secrets 跳过」分支）
- [x] 6.3 实测编号回填（本 commit，不出包、不升版本）

> **执行注记（第 147 批）**：上一轮曾误报「v0.2.123 已发坚果云」，
> 实际当时代码未落盘、release 未触发；使用者给的 `47461639025` 是
> build.yml #472（commit `5d4a300`，第 146 批回填），不是 release。
> 本批用授权 token 走 Git Data API 提交 `2f1c05cd` 后手动 dispatch
> 「编译 Release 包」才真正出包。附件体积与上批同级（3,755,664 B），
> 此前误报的 3,772,048 B / 跳对齐台阶不成立。
> 教训：出包状态 MUST 以真实 run / Release / 构建指标制品为准，
> 不得预填 CI 编号或坚果云 success。
