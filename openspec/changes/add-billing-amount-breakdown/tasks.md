# Tasks：第 172 批（零改表 DB 17）

> 使用者拍板：① 自动归因做；② 新开 change `add-billing-amount-breakdown`；
> ③ 银行应还额输入不落盘。
> **本轮停在过目门禁**：四件套写完待确认，业务代码一行没动、没推远端、没出包。

## 1. 四件套（本轮）

- [x] 1.1 `proposal.md` / `design.md` / 2 份 delta（reporting-ui、build-and-ci）/ `tasks.md`
- [x] 1.2 `check_archive_state.py` 当前活跃白名单登记第 172 批
- [x] 1.3 本地核查新目录被白名单接纳（不改业务脚本）

## 2. 纯 JVM 分解器与归因器（实施轮）

- [ ] 2.1 新建 `core/billing/BillingAmountBreakdown.kt`：`BillingBreakdown` + 唯一入口组装
- [ ] 2.2 复用 `coarse` / `period.contains` / `excluded` / `installmentCentsInRange`，
      MUST NOT 另写区间判定、MUST NOT 改 `sumOf`、MUST NOT 全表加载
- [ ] 2.3 `BillingGapAttributor.attribute()`：Δ 与只读候选，措辞用「可能」，零写路径
- [ ] 2.4 `BillingHistoryRow` 增带 `breakdown`；`amountCents` / `detailIds` 语义零改动
- [ ] 2.5 已结清分期剔除行显式标注「已结清，不摊入」，不改 `excludedRecordIds` 行为

## 3. 逐笔页诊断 UI（实施轮）

- [ ] 3.1 `BillingPeriodRecordsScreen` 顶部升级为可展开「金额构成」卡
- [ ] 3.2 分解行可点开看 id 列表，复用 `recordRowsByIds`，MUST NOT 按 yearMonth 重算
- [ ] 3.3 「填入银行本期应还额」输入为页面内 `remember` 临时状态，不落盘
- [ ] 3.4 只读展示 Δ 与候选成因，首屏文案明说「本页只读，不改账本 / 两个量不是同一个量」
- [ ] 3.5 沿用 `RecordListRowCard` / `detailIds` / `LazyColumn(weight(1f))`，公共组件与分页零改动
- [ ] 3.6 文案区分第 129 批「账单金额（原价）」与银行「本期应还金额」

## 4. 静态契约与单测（实施轮）

- [ ] 4.1 新增 `scripts/check_billing_breakdown.py` 挂 `build.yml` / `release.yml`
- [ ] 4.2 正面锁纯 JVM / 恒等式 / 候选只读 / 分解行不进统计；反面拦
      「TRANSFER 加回金额」「改 amountCents 语义」「银行额写进 Preferences / 备份」
      「按 yearMonth 重算」「自动改账」
- [ ] 4.3 新增纯 JVM `BillingBreakdownTest`：恒等式、各 Δ 形态、已结清分期、退款/优惠/
      临界/转账各落独立行、空态、币种标签不参与运算
- [ ] 4.4 本地全量 `check_*.py` 零失败；既有 3 个 billing 脚本与 `check_billing_cycle.py` 零改动

## 5. 发版（实施轮）

- [ ] 5.1 `defaultVersionName` → `0.2.151`（`check_version_single_source.py` 单一真相）
- [ ] 5.2 push CI 静态 / 单测 / Debug APK / Release lintVital 四步全绿
- [ ] 5.3 release R8 / 签名核对 / 建 tag / 坚果云上传 全 success
- [ ] 5.4 回填 CI / release / 包体 / SHA256 / 坚果云留痕；Release body 写「零改表可直接覆盖安装」
- [ ] 5.5 活文档回填本批经验，`openspec/project.md` 发版留痕

## 6. 真机（留白，组级确认由使用者给）

- [ ] 6.1 分解各行加总 = 卡片 `¥X`，子项 id 集合互不重叠且并集 = 当期命中集
- [ ] 6.2 填入银行应还额后 Δ 与候选只读展示、账本零写入、退出页面输入不残留
- [ ] 6.3 已结清分期不凭空消失；退款 / 优惠 / 日切临界 / 还款各落独立可核对行
- [ ] 6.4 24 期卡片、旧备份 / 全量 CSV 往返、`v0.2.150` 覆盖安装冷启动零回归
- [ ] 6.5 诊断卡展开手势、输入键盘与列表滚动、360dp 窄屏文案不截断
- [ ] 6.6 不用计算器即可读出差额构成与候选成因

## 7. 同步规格与归档（使用者明确告知后）

- [ ] 7.1 把 2 份 delta 合并回 `openspec/specs/`（只挪目录不合并是流程失误）
- [ ] 7.2 change 文件夹移入 `openspec/changes/archive/<日期>-add-billing-amount-breakdown/`
- [ ] 7.3 校验 specs 已反映新行为；白名单移除本批登记
