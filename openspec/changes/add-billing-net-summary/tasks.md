# Tasks：第 174 批（零改表 DB 17）

> 使用者拍板：「做。按推荐来。」= 诊断卡表格化 + 新增「本期消费净额（含分期摊入）」
> （含 INCOME 一起减）、导出功能保留、新开 change。
> 使用者手工核算已查明根因：还上期账单转入多了，银行把多出部分在转入当天
> 直接归还本期已出账单，属银行侧结算行为；**复杂场景暂不考虑，口径不动**。
> 四件套 `57ec3e4` / 实施 `a767412`；push CI `49968837678`、release `49969803616`
> 均 success，坚果云已上传。真机 4 项仍留 `[ ]`，归档待使用者明确告知。

## 1. 四件套（本轮）

- [x] 1.1 `proposal.md` / `design.md` / 2 份 delta（reporting-ui、build-and-ci）/ `tasks.md`
- [x] 1.2 `check_archive_state.py` 当前活跃白名单登记第 174 批
- [x] 1.3 本地核查新目录被白名单接纳（不改业务脚本）

## 2. 纯 JVM 派生字段（实施轮）

- [x] 2.1 `BillingBreakdown` 增带 `netConsumptionCents` 只读 getter
      （`expense − income − settlement + installment`）
- [x] 2.2 单测验证等价式 `¥X − 2×(收入+退款) − 其它`、空态、`other` 不进净额
- [x] 2.3 不改 `lines` / `totalCents` / `detailIds` / `build()` 分区判定 / 归因器 / 导出结构

## 3. 诊断卡表格化与新行（实施轮）

- [x] 3.1 `breakdown.lines.forEach { Text }` 改为 `Row` + `weight` 自绘 4 列表格
      （项目 / 金额 / 笔数 / 计入），表头 + 行，诊断行 Neutral 色 +「仅诊断」
- [x] 3.2 行点击沿用 `focusKey` 筛 id 列表；金额沿用 `formatCents` 单一出口
- [x] 3.3 新增「本期消费净额（含分期摊入）」行与简化口径说明
      （不含上期应还 / 已还 / 利息年费手续费；不是银行本期应还额）
- [x] 3.4 恒等式行、台账/币种行、银行应还额输入、Δ 候选、导出入口全部保留原位置
- [x] 3.5 项目名 `maxLines = 2`；不动 `LazyColumn(weight(1f))` / 路由 / 公共组件
- [x] 3.6 零新增依赖、零权限、零 `INTERNET`

## 4. 静态契约与单测（实施轮）

- [x] 4.1 新增 `scripts/check_billing_net_summary.py` 挂 `build.yml` / `release.yml`
- [x] 4.2 正面锁派生公式 / 命名文案 / 4 列表头 / 诊断行 / `focusKey` / 单测 / 2 份 delta；
      反面拦「改 `¥X` 口径」「新数字进统计/余额/备份/CSV」「用『本期应还金额』指代」
      「引 DataTable」「动导出 4 类 section」
- [x] 4.3 新增纯 JVM `BillingNetSummaryTest`
- [x] 4.4 本地全量 `check_*.py` 零失败；既有 3 个 billing 脚本与导出契约零改动

## 5. 文档留痕（实施轮）

- [x] 5.1 活文档 §7.165 回填根因结论 + 命名坑 + 表格化取舍
- [x] 5.2 `openspec/project.md` 第 174 批概要与发版实测
- [x] 5.3 `docs/真机验收待确认清单.md` 第 174 批真机项

## 6. 发版（实施轮）

- [x] 6.1 `defaultVersionName` → `0.2.153`（`check_version_single_source.py` 单一真相）
- [x] 6.2 push CI 静态 / 单测 / Debug APK / Release lintVital 四步全绿
- [x] 6.3 release R8 / 签名核对 / 建 tag / 坚果云上传 全 success
- [x] 6.4 回填 CI / release / 包体 / SHA256 / 坚果云留痕；Release body 写「零改表可直接覆盖安装」

## 7. 真机（留白，组级确认由使用者给）

- [ ] 7.1 360dp 窄屏 4 列不截断不重叠、长项目名两行展示
- [ ] 7.2 表格行点击与输入键盘 / 列表滚动不抢手势，诊断行灰色对比度可读
- [ ] 7.3 净额行与分解行可互相验算，INCOME / SETTLEMENT 方向标注明确
- [ ] 7.4 24 期卡片、银行应还额输入与 Δ 候选、导出 CSV、旧备份 / 全量 CSV 往返零回归

## 8. 同步规格与归档（使用者明确告知后）

- [ ] 8.1 把 2 份 delta 合并回 `openspec/specs/`（只挪目录不合并是流程失误）
- [ ] 8.2 change 文件夹移入 `openspec/changes/archive/<日期>-add-billing-net-summary/`
- [ ] 8.3 校验 specs 已反映新行为；白名单移除本批登记
