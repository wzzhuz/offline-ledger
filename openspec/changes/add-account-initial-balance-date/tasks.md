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

- [x] 2.1 `AccountEntity` 加 `initialBalanceDate: Int? = null` + KDoc 语义边界
- [x] 2.2 `AppDatabase.version = 17`；`Migrations.ALL` 保持空（零注册）
- [x] 2.3 `LedgerAccount` / `LedgerMappers` 两处 / `BackupPayload` 同步
- [x] 2.4 `FullCsvCodec` 表头 + `FullCsvPlanner` 缺列 → null
- [x] 2.5 `LedgerRepository` 建 / 改账户签名、`SeedData` INSERT 列清单
- [x] 2.6 `AssetsScreen` / `AssetsViewModel` 表单加日期选择（复用 `LedgerDatePicker`）
- [x] 2.7 `AccountDetailScreen` 展示「期初 ¥X · 起算日 …」，null 显示「未指定」
- [x] 2.8 `FireflyImportScreen` 保持 null，MUST NOT 猜日期
- [x] 2.9 `LedgerEngine.computeBalances` / 统计 SQL / `SettlementNet` / `CostNet` **零改动**

## 3. 静态契约（实施轮）

- [x] 3.1 A 类 18 个脚本范围集合加 17（含 `check_billing_cycle.EXPECTED_VERSION`）
- [x] 3.2 B 类 7 个正面锁 16 改放行 17；`check_gift_rebate` 反面 15→16
- [x] 3.3 C 类 2 个反面拦 17 改拦 18
- [x] 3.4 三个分类清单脚本的 `version != 7` **MUST NOT 改**（误报陷阱）
- [x] 3.5 新增 `check_initial_balance_date.py` 挂 `build.yml` + `release.yml`
- [x] 3.6 本地全量 `check_*.py` 零失败

## 4. 发版（实施轮）

- [x] 4.1 `versionName` → `0.2.147`
- [x] 4.2 push CI 静态 / 单测 / Debug APK / Release lintVital 四步全绿
- [x] 4.3 release R8 / 签名核对 / 建 tag / **坚果云上传** 全 success
- [x] 4.4 回填 CI / release / 包体 / SHA256 / 坚果云留痕
- [x] 4.5 Release body 写明「装前导出备份、卸载重装再导入，覆盖安装会开库失败」

## 5. 真机（留白，组级确认由使用者给）

- [ ] 5.1 新建账户设起算日 → 详情展示正确；不设显示「未指定」且余额不变
- [ ] 5.2 旧备份（无该列）导入后字段为 null、其它字段逐项一致
- [ ] 5.3 全量 CSV 往返起算日不丢
- [ ] 5.4 卸载重装导入后冷启动正常
- [ ] 5.5 日期选择器在表单里不挤、不与其它 picker 抢层级
- [ ] 5.6 第 168 批公共列表页零回归

## 6. 发版留痕（v0.2.147，改表 DB 16→17）

- push CI [`48231438784`](https://github.com/wzzhuz/offline-ledger/actions/runs/48231438784)
  静态 / 单测 / Debug APK / Release lintVital 四步 success（Kotlin 真编译通过）
- **第一次 release [`48240841494`](https://github.com/wzzhuz/offline-ledger/actions/runs/48240841494)
  失败**：静态 / 单测 / Release APK 全 success，但「创建 tag 并发布 Release」步骤
  failure → tag 未生成、坚果云 skipped、Release 未创建。发布步骤问题，非代码回归。
- 同轮修正：`release.yml` 安装提示模板原来只认 `v0.2.135 / 0.2.139 / 0.2.138`，
  `v0.2.147` 会落进 else 写成「可直接覆盖安装」——改表批次这么写会导致
  真机覆盖后开库失败。已补 DB 16→17 分支（装前导出备份 / 卸载重装再导入），
  并加进 `check_initial_balance_date.py` 守护断言。
- 重跑 release [`48242247505`](https://github.com/wzzhuz/offline-ledger/actions/runs/48242247505)
  基于修正后 HEAD `e217732`，静态 / 单测 / R8 / 签名核对 / 建 tag / **坚果云上传** 全 success。
- 产物 `offline-ledger-v0.2.147-release-e2177320.apk`，**3,838,176 B**
- SHA256 `4862e0f05c4827f83a6d67118e4ebe6afd72018d142e1d46edfe5d26f4165363`
- 坚果云 `/my-apps/offline-ledger-releases/` 同名文件
- Release body 已正确写明改表卸载重装提示（复核通过，无需 PATCH）。
- **真机 5.1~5.6 仍留 `[ ]`**：使用者本轮给的是第 168 批流水页反馈，
  起算日字段与旧备份 / CSV 往返尚未逐项确认。

## 7. 第 168 批真机回归修正（**单独出 v0.2.148**，不在 v0.2.147 包内）

统计分类流水独立页页脚被 `LazyColumn` 挤出屏幕，详见
`openspec/changes/unify-record-list-pages/tasks.md` §10 / §11。
**订正**：该修正的代码在 `v0.2.147` 发版之后才提交（`d7ebc57`），
因此 `v0.2.147` 的 APK **不含**分页页脚修复；使用者拿 `v0.2.147` 重验
仍会看到统计页没有分页。修正单独升 `v0.2.148` 发出，零改表、DB 仍 17。
本批同时补了翻页回顶与两条守护断言；真机 5.1~5.6 仍留 `[ ]`。
