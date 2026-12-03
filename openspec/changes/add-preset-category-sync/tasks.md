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

- [ ] 6.1 单次 commit 推送（parent = 远端 main HEAD），按新 commit sha 逐文件比对 blob sha
- [ ] 6.2 push CI 全绿（静态检查 / 单测 / debug APK / release lintVital）
- [ ] 6.3 触发 release workflow（R8 / create_release / upload_nutstore），取 run id 与制品名
- [ ] 6.4 回填实测编号到 `project.md` 与两份 tasks.md，第二个 commit
- [ ] 6.5 校验坚果云上传诊断与 Release 附件

## 7. 真机验收（沙盒不能验，CI 全绿不得替代）

- [ ] 7.1 覆盖安装后「记账配置」可见「补充预制分类」且设置一级仍是 7 张卡
- [ ] 7.2 缺 11009 的老库预览恰好 1 条，勾选 + 二次确认后其它分类字段零变化
- [ ] 7.3 再点显示「无缺失」；改名 / 归档 / 停用的预制项不被复活
- [ ] 7.4 记一笔「日常 / 家用」→ 月报一级 / 二级占比都含该金额
- [ ] 7.5 手工新建分类后分类管理里不出现 id 冲突；统计 / CSV 往返零回归
- [ ] 7.6 导入旧加密备份后再补一次，确认与提示一致
