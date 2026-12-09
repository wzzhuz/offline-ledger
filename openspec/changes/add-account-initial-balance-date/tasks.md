# Tasks：第 169 批（改表 DB 16→17）

> 使用者拍板：第 4 条期初字段采用 **`initialBalanceDate: Int?`**（yyyyMMdd、可空）；
> 其余按推荐：拆两批 / 公共组件收口三处独立页且明细 Tab 二期迁移 /
> 页脚分页 / 账单周期点整期卡进独立页 / 两批各出包。
> **本轮停在过目门禁**：四件套写完推送，业务代码一行没动、没出包。
> 前置：第 168 批 `v0.2.146` 必须先落地。

## 1. 四件套

- [x] 1.1 `proposal.md`（含日期 vs 时间戳对比）/ `design.md` / 4 份 delta / `tasks.md`
- [x] 1.2 `check_archive_state.py` 当前活跃白名单登记第 168 / 169 两批
- [x] 1.3 本地全量 `check_*.py` 零失败（四件套阶段不改业务脚本）

## 2. 字段与全链路（实现轮，第 168 批出包后）

- [ ] 2.1 `AccountEntity` 加 `initialBalanceDate: Int? = null` + KDoc 语义边界
- [ ] 2.2 `AppDatabase.version = 17`；`Migrations.ALL` 保持空（零注册）
- [ ] 2.3 `LedgerAccount` / `LedgerMappers` 两处 / `BackupPayload` 同步
- [ ] 2.4 `FullCsvCodec` 表头 + `FullCsvPlanner` 缺列 → null
- [ ] 2.5 `LedgerRepository` 建 / 改账户签名、`SeedData` INSERT 列清单
- [ ] 2.6 `AssetsScreen` / `AssetsViewModel` 表单加日期选择（复用 `LedgerDatePicker`）
- [ ] 2.7 `AccountDetailScreen` 展示「期初 ¥X · 起算日 …」，null 显示「未指定」
- [ ] 2.8 `FireflyImportScreen` 保持 null，MUST NOT 猜日期
- [ ] 2.9 `LedgerEngine.computeBalances` / 统计 SQL / `SettlementNet` / `CostNet` **零改动**

## 3. 静态契约（实施轮）

- [ ] 3.1 A 类 18 个脚本范围集合加 17（含 `check_billing_cycle.EXPECTED_VERSION`）
- [ ] 3.2 B 类 7 个正面锁 16 改放行 17；`check_gift_rebate` 反面 15→16
- [ ] 3.3 C 类 2 个反面拦 17 改拦 18
- [ ] 3.4 三个分类清单脚本的 `version != 7` **MUST NOT 改**（误报陷阱）
- [ ] 3.5 新增 `check_initial_balance_date.py` 挂 `build.yml` + `release.yml`
- [ ] 3.6 本地全量 `check_*.py` 零失败

## 4. 发版（实施轮）

- [ ] 4.1 `versionName` → `0.2.147`
- [ ] 4.2 push CI 静态 / 单测 / Debug APK / Release lintVital 四步全绿
- [ ] 4.3 release R8 / 签名核对 / 建 tag / **坚果云上传** 全 success
- [ ] 4.4 回填 CI / release / 包体 / SHA256 / 坚果云留痕
- [ ] 4.5 Release body 写明「装前导出备份、卸载重装再导入，覆盖安装会开库失败」

## 5. 真机（留白，组级确认由使用者给）

- [ ] 5.1 新建账户设起算日 → 详情展示正确；不设显示「未指定」且余额不变
- [ ] 5.2 旧备份（无该列）导入后字段为 null、其它字段逐项一致
- [ ] 5.3 全量 CSV 往返起算日不丢
- [ ] 5.4 卸载重装导入后冷启动正常
- [ ] 5.5 日期选择器在表单里不挤、不与其它 picker 抢层级
- [ ] 5.6 第 168 批公共列表页零回归
