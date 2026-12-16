# Tasks：第 173 批（零改表 DB 17）

> 使用者拍板：① 导出对应期数，入口放在「按周期查看的流水页」；
> ② 导出内容由本批决定，目的是把流水交给沙盒复算；
> ③ UTF-8 BOM 单文件 CSV 走 SAF；④ 真实银行账单到时候上传会话。
> 补充事实：资产页全额余额与信用卡欠款对得上、逐笔流水也对得上，
> 银行的「按账单周期查看」给的是**实际对应期应还** —— 问题只在按账单周期查看。
> **本轮停在过目门禁**：四件套写完待确认，业务代码一行没动、没推远端、没出包。

## 1. 四件套（本轮）

- [x] 1.1 `proposal.md` / `design.md` / 3 份 delta（reporting-ui、backup-restore、build-and-ci）/ `tasks.md`
- [x] 1.2 `check_archive_state.py` 当前活跃白名单登记第 173 批
- [x] 1.3 本地核查新目录被白名单接纳（不改业务脚本）

## 2. 纯 JVM 编码器（实施轮）

- [ ] 2.1 新建 `core/billing/BillingPeriodExportCodec.kt`：自带输入模型 + 唯一 `encode()` 出口
- [ ] 2.2 固定表头含 `currencyCode` 列、UTF-8 BOM、`\r\n`、金额元两位小数
- [ ] 2.3 4 类 section（META / RECORD / INSTALLMENT / BREAKDOWN），本期元信息每行重复
- [ ] 2.4 `escape()` 自理逗号 / 双引号 / 换行；MUST NOT 改 `CsvCodec.HEADER`（16 列）与 `CsvCodec.export()`
- [ ] 2.5 `BillingBreakdown` 增带 `currencyByRecordId: Map<Long,String>`（纯数据字段扩展，
      build() 从已有 coarse 组装），不改 `amountCents` / `detailIds` / `lines` 语义

## 3. 逐笔页导出入口（实施轮）

- [ ] 3.1 `BillingPeriodRecordsScreen` 诊断卡内加一行「导出本期核对 CSV」
- [ ] 3.2 `CreateDocument("text/csv")` + ASCII 文件名 `offline-ledger-billing-<YYYYMM>.csv`
- [ ] 3.3 `contentResolver.openOutputStream(uri)?.use { out.write(bytes) }`，沿用现有导出同款
- [ ] 3.4 UI 层把 `details` / `breakdown` / `period` / `bankText` 组装成 `BillingExportModel`，
      按 `rowKind` 四集合（IN_PERIOD / SHIFTED_NEXT / EXCLUDED_INSTALLMENT / TRANSFER_EXCLUDED）打标
- [ ] 3.5 写出失败或取消 SAF 给明确提示、不崩溃、账本零写入
- [ ] 3.6 银行应还额与 Δ 仅主动导出时随文件带出，MUST NOT 落盘
- [ ] 3.7 沿用诊断卡 / `RecordListRowCard` / `LazyColumn(weight(1f))` / 路由，零结构改动

## 4. 静态契约与单测（实施轮）

- [ ] 4.1 新增 `scripts/check_billing_period_export.py` 挂 `build.yml` / `release.yml`
- [ ] 4.2 正面锁纯 JVM / 固定表头 / `currencyCode` 列 / 4 类 section / SAF 入口 / 恒等式 /
      单测 / 3 份 delta；反面拦「改 `amountCents` 口径」「按 yearMonth 重算」「落盘/写账」
      「塞进设置页」「改 `CsvCodec.HEADER`」「全量 CSV 包加分期计划」
- [ ] 4.3 新增纯 JVM `BillingPeriodExportCodecTest`：BOM / 表头 / 两位小数 / 币种非空 /
      4 类 section / 恒等式 / 空态 / 转义 / rowKind 四集合互不重叠 / 银行应还额可选
- [ ] 4.4 本地全量 `check_*.py` 零失败；既有 billing 与 full_csv 脚本零改动

## 5. 发版（实施轮）

- [ ] 5.1 `defaultVersionName` → `0.2.152`（`check_version_single_source.py` 单一真相）
- [ ] 5.2 push CI 静态 / 单测 / Debug APK / Release lintVital 四步全绿
- [ ] 5.3 release R8 / 签名核对 / 建 tag / 坚果云上传 全 success
- [ ] 5.4 回填 CI / release / 包体 / SHA256 / 坚果云留痕；Release body 写「零改表可直接覆盖安装」
- [ ] 5.5 活文档回填本批经验，`openspec/project.md` 发版留痕

## 6. 真机（留白，组级确认由使用者给）

- [ ] 6.1 逐笔页点导出能 SAF 选位置、写出 ASCII 名 UTF-8 BOM CSV、手机上打开不乱码
- [ ] 6.2 导出后账本零写入，诊断卡内按钮与输入键盘 / 列表滚动不抢手势
- [ ] 6.3 含日切临界 / 剔除分期 / 还款转账 / 优惠 / 退款 / 多币种的期，rowKind 标注正确
- [ ] 6.4 24 期卡片、诊断卡、既有三类导出、旧备份 / 全量 CSV 往返零回归
- [ ] 6.5 取消 SAF 与写出失败提示可读、不崩溃
- [ ] 6.6 360dp 窄屏按钮文案不截断

## 7. 会话侧复算（使用者上传 CSV + 银行账单后，不写进 App）

- [ ] 7.1 解析导出 CSV，核对每行元信息、rowKind 集合、分解恒等式、分期摊入加总
- [ ] 7.2 与银行逐笔对齐（日期 + 金额 + 方向），定位差在哪几笔
- [ ] 7.3 判定落在区间 / 摊入 / 符号 / 口径哪一层，给结论
- [ ] 7.4 按判定分流：实现与规格不符 → 修 bug；应显示「实际对应期应还」→ 另建 change

## 8. 同步规格与归档（使用者明确告知后）

- [ ] 8.1 把 3 份 delta 合并回 `openspec/specs/`（只挪目录不合并是流程失误）
- [ ] 8.2 change 文件夹移入 `openspec/changes/archive/<日期>-add-billing-period-export/`
- [ ] 8.3 校验 specs 已反映新行为；白名单移除本批登记
