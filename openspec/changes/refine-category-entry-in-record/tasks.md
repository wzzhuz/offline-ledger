# 任务清单：refine-category-entry-in-record

## 1. 阶段 0 对齐

- [x] 1.1 复述现状（第 52 批快捷栏 / 单行 7 枚 chips / `CategoryTile` 无 level）
- [x] 1.2 产出五项对齐结论并经使用者确认（Q4/Q5「按推荐来」）
- [x] 1.3 判定 2 个 change：清单拆分并入 `restructure-preset-categories`，
      字段同步并入 `add-preset-category-sync`，本 change 承接任务 2 + 3
- [x] 1.4 使用者「按推荐来」= 全流程执行（写 → 编码 → 推包 → 坚果云）

## 2. 记一笔 UI

- [x] 2.1 删 `FormRow("分类")` 与 `CategoryStrip` 定义
- [x] 2.2 `EntryChipBar` 加 `categories` / `categoryId` / `onCategory`，
      分类 chip 用中性圆 + 首字标识、点开 `AllCategoriesDialog`
- [x] 2.3 chips 改固定两行（第 1 行 账户/分类/备注，第 2 行 优惠/分期/标签/模板），
      转账态无账户 / 分类 chip，编辑态剔除模板
- [x] 2.4 两行各自按权重分配、每枚仍 `heightIn(min = 40.dp)`

## 3. 选择器一级分层

- [x] 3.1 `CategoryTile` 加 `isRoot: Boolean = false`
- [x] 3.2 `CategoryTileCell` 在 `isRoot` 时浅底 + `SemiBold` + 主色
- [x] 3.3 `CategorySelectSheet.tileOf()` 传 `c.level == 0`；其余 3 处调用点零回归
- [x] 3.4 弹层「当前：」行追加「浅底为一级」说明

## 4. 规格与文档

- [x] 4.1 `reporting-ui` 四处活约束 MODIFIED + 第 122 批 ADDED
- [x] 4.2 `category-stats` 追加两条 ADDED Requirement
- [x] 4.3 本 change 四件套 + delta spec 两份
- [x] 4.4 `project.md` 第 122 批、活文档 §7.102
- [x] 4.5 `record-category-picker-and-root-select` design 翻转留痕 + 7.1–7.10 重写
- [x] 4.6 `check_record_layout.py:69` 硬断言翻转

## 5. 版本与静态检查

- [x] 5.1 核实 `0.2.101` 未被 tag / release 占用
- [x] 5.2 `defaultVersionName` → `0.2.101`，18 个脚本硬编码版本号同步
- [x] 5.3 新增第 33 个静态脚本 `check_category_entry_refine.py`，接入 build.yml / release.yml
- [x] 5.4 本地跑全部静态检查

## 6. 推送与出包

- [ ] 6.1 单次 commit 推送（parent = 远端 main HEAD），按新 commit sha 逐文件比对 blob sha
- [ ] 6.2 push CI 全绿（静态检查 / 单测 / debug APK / release lintVital）
- [ ] 6.3 触发 release workflow（R8 / create_release / upload_nutstore），取 run id 与制品名
- [ ] 6.4 回填实测编号到 `project.md` 与本 tasks，第二个 commit
- [ ] 6.5 校验坚果云上传诊断与 Release 附件

## 7. 真机验收（沙盒不能验，CI 全绿不得替代）

- [ ] 7.1 卸载重装后记一笔首屏无「分类」表单行、无横向快捷栏
- [ ] 7.2 第 1 行「分类」chip 可见，点开全量选择器、选一级即回填并关闭
- [ ] 7.3 360dp 窄屏两行 chips 的账户名与分类名都不被截字
- [ ] 7.4 数字键盘与保存按钮仍在屏内（净高度算对）
- [ ] 7.5 分类未预填时点选次数不超过改造前；历史推断预填后 chip 显示正确
- [ ] 7.6 转账态无分类 chip、无账户 chip；编辑态无模板 chip
- [ ] 7.7 选择器「全部一级」视图 16 格全部浅底加粗
- [ ] 7.8 选中「养车」组时仅第一格浅底，其后 10 个二级常规样式
- [ ] 7.9 深色模式下浅底与字重对比度可辨
- [ ] 7.10 分类管理页 / 分类选择页 / 排序页三处网格视觉零回归
