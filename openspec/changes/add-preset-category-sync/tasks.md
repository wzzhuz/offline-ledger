# 任务清单：add-preset-category-sync

## 1. 阶段 0 对齐

- [x] 1.1 复述现状（onCreate 只跑一次 / 无下限 / 四处书面约束冲突）
- [x] 1.2 产出五项对齐结论并经使用者确认
- [x] 1.3 判定建 2 个 change：「家用」并入 `restructure-preset-categories`，同步能力独立建本 change
- [x] 1.4 使用者明确「写完直接编码推包，上传坚果云」，跳过写后 / 推前两道门禁

## 2. 纯 JVM 出口与数据层

- [x] 2.1 新增 `core/PresetCategorySync.kt`：`PresetCategoryRow` / 常量 / `nextManualId` / `missing` / `partition` / `PresetSyncOutcome`
- [x] 2.2 `CategoryDao.maxId()`
- [x] 2.3 `LedgerRepository.insertManualCategory` 统一分配下限 id
- [x] 2.4 `createCategory` 与 CSV / Firefly 两处自动建分类改走 2.3
- [x] 2.5 `missingPresetCategories` / `importPresetCategories`（后者单事务 + 二次校验 + 跳过提示）
- [x] 2.6 `PresetCategorySyncTest` 纯 JVM 单测

## 3. 入口与交互

- [x] 3.1 新增 `ui/settings/PresetCategorySyncScreen.kt`（Screen + ViewModel，读 assets）
- [x] 3.2 「记账配置」页新增「补充预制分类」卡，`LedgerApp` 加 `composable("preset-sync")`
- [x] 3.3 预览惰性列表 + 逐条勾选 + 二次确认 + 结果提示 + `DataRefreshBus.notifyChanged()`
- [x] 3.4 删除弹窗文案改指向新入口；`CategoryDeletionPolicy` 注释同步

## 4. 规格与文档

- [x] 4.1 `category-stats` 三份 Requirement MODIFIED / ADDED + 三份 ADDED
- [x] 4.2 `backup-restore` MODIFIED 收窄为「备份覆盖导入」
- [x] 4.3 `reporting-ui` ADDED「补充预制分类入口收进记账配置页」
- [x] 4.4 本 change 四件套 + delta spec 三份
- [x] 4.5 `project.md` 第 121 批（稳定版前口径保留 + 装包说明改写）、活文档 §7.101
- [x] 4.6 第 51 批 design「方案 C」显式翻转留痕

## 5. 版本与静态检查

- [x] 5.1 核实 `0.2.100` 未被 tag / release 占用
- [x] 5.2 `defaultVersionName` → `0.2.100`，18 个脚本的硬编码版本号同步
- [x] 5.3 新增第 32 个静态脚本 `check_preset_category_sync.py`，接入 build.yml / release.yml
- [x] 5.4 本地跑全部静态检查

## 6. 推送与出包

- [x] 6.1 单次 commit 推送（parent = 远端 main HEAD），按新 commit sha 逐文件比对 blob sha
- [x] 6.2 push CI 全绿（静态检查 / 单测 / debug APK / release lintVital）
- [x] 6.3 触发 release workflow（R8 / create_release / upload_nutstore），取 run id 与制品名
- [x] 6.4 回填实测编号到 `project.md` 与两份 tasks.md，第二个 commit
- [x] 6.5 校验坚果云上传诊断与 Release 附件

## 7. 真机验收（沙盒不能验，CI 全绿不得替代）

- [ ] 7.1 覆盖安装后「记账配置」可见「补充预制分类」且设置一级仍是 7 张卡
- [ ] 7.2 缺 11009 的老库预览恰好 1 条，勾选 + 二次确认后其它分类字段零变化
- [ ] 7.3 再点显示「无缺失」；改名 / 归档 / 停用的预制项不被复活
- [ ] 7.4 记一笔「日常 / 家用」→ 月报一级 / 二级占比都含该金额
- [ ] 7.5 手工新建分类后分类管理里不出现 id 冲突；统计 / CSV 往返零回归
- [ ] 7.6 导入旧加密备份后再补一次，确认与提示一致


### 实测回填

代码 `e82445959b984e8deb9d42f3b78535f574144717`（首推，55 改 + 10 新，按该 commit sha 回读 837 blob 逐文件比对 0 不一致）
→ 修复 `e24e2e864c4a774f0173bcdb1839ea0f388664e2`（HEAD，release 基于它）。

**首推 CI `47016251610` 失败**：新增的 `SeedCatalogTest` 用例被追加到 class 闭合括号之后，
变成顶层 `@Test`，Kotlin 编译报 top level declaration；沙盒无 Android SDK / Gradle，
CI 日志与 artifact 下载均 403，靠文件结构自查定位。修复 commit 后
push CI `47017152599` **全绿**（31 静态检查 / 单测 / debug APK / release lintVital / 签名核对）。

**出包**：`release.yml` 手动触发 run `47017893844` **success**（head `e24e2e86`）：
R8 混淆、单测、静态检查、签名核对、打 tag `v0.2.100`、建 GitHub Release、
坚果云上传步骤全部 success；构建指标制品名 `...-nsfalse` 证明坚果云未跳过
（`nutstore_skipped=false`）。GitHub Release 附件
`offline-ledger-v0.2.100-release-e24e2e86.apk` 3,706,480 B，
Actions 制品同名包 3,147,668 B（zip 二次压缩口径，非另一个变体）。
坚果云目标按 workflow 默认值为 `/my-apps/offline-ledger-releases/` 下同名文件；
确切路径以该 run 的 Job Summary「坚果云上传诊断」为准（日志 / artifact zip 在沙盒 403，未能直读）。

**未验**：真机入口可见性、勾选手感、补种后统计即时刷新、R8 包冷启动——
`restructure-preset-categories` 与 `add-preset-category-sync` 两份 tasks 的真机验收项保持 `[ ]`，
CI 全绿不得替代真机。本批能力是**提前具备**，不是「已上线稳定版验证通过」。
