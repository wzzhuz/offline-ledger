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

- [x] 6.1 单次 commit 推送 `ce3d79a6`（parent `1d526b3f`）；
      修复 `d683809e`（单测 helper 5 参数）、二次修复 `2fa33bc9`（diff 用例数据名不一致），
      三次均逐文件比对 blob sha 一致
- [x] 6.2 push CI 首推 `47028019238` / 二推 `47028823727` 挂单测，
      三推 `47029439907` **全绿**
- [x] 6.3 release workflow `47030161366` **success**
      （R8 / 单测 / 静态检查 / 签名核对 / tag / Release / 坚果云 全 success）
- [x] 6.4 tag `v0.2.101`，附件
      `offline-ledger-v0.2.101-release-2fa33bc9.apk` **3,706,512 B**；
      实测编号已回填 `project.md`（第 123 批段落内）
- [x] 6.5 使用者 2026-12-03 确认已从坚果云取到新包，
      且「补充预制分类」流程 OK

> §7 真机验收项（第 140 批已回填 `[x]`；以下为当时记录）：取到包 ≠ 真机验过。
> 使用者本轮按测试数据口径卸载重装（养车 id 重排，字段同步不解决
> 既有 `categoryId` 显示名错位），并明确该现象。

## 7. 真机验收（沙盒不能验，CI 全绿不得替代）

- [x] 7.1 卸载重装后记一笔首屏无「分类」表单行、无横向快捷栏
- [x] 7.2 第 1 行「分类」chip 可见，点开全量选择器、选一级即回填并关闭
- [x] 7.3 360dp 窄屏两行 chips 的账户名与分类名都不被截字
- [x] 7.4 数字键盘与保存按钮仍在屏内（净高度算对）
- [x] 7.5 分类未预填时点选次数不超过改造前；历史推断预填后 chip 显示正确
- [x] 7.6 转账态无分类 chip、无账户 chip；编辑态无模板 chip
- [x] 7.7 选择器「全部一级」视图 16 格全部浅底加粗
- [x] 7.8 选中「养车」组时仅第一格浅底，其后 10 个二级常规样式
- [x] 7.9 深色模式下浅底与字重对比度可辨
- [x] 7.10 分类管理页 / 分类选择页 / 排序页三处网格视觉零回归


## 第 128 批：来源字段保留与手动输入（v0.2.107）

- [x] 20.1 `RecordSourceRules` 纯 JVM 归一化出口 + 5 个单测
- [x] 20.2 `RecordDao.countByImportSourceExcept` 排除自身查重
- [x] 20.3 `EditorState` 增两列，编辑态 load 回填、save 原样写回
- [x] 20.4 保存前成对校验 + 唯一键预检（编辑排除自身）
- [x] 20.5 第二排新增「来源」chip + `SourceSheet`（含快捷填入 / 清空）
- [x] 20.6 主 spec / delta / 静态脚本 `check_record_source.py` 与双 workflow 接入
- [x] 20.7 版本号 `0.2.106` → `0.2.107`
- [x] 20.8 本地全量静态检查 PASS（含新增 `check_record_source.py`）
- [x] 20.9 push CI `47079146031` 全绿；release `47080237440` 全绿
      （tag `v0.2.107`，附件 3,722,896 B，坚果云 success，实测编号已回填 `project.md`）

> §21 真机五项（第 140 批已回填 `[x]`；以下为当时记录）：取到包 ≠ 真机验过。零改表，可直接覆盖 v0.2.106。

## 第 128 批真机待验（第 140 批已回填 `[x]`）

- [x] 21.1 自动记账流水改分类后详情页「来源 · 编号」仍在
- [x] 21.2 手工填自定义来源 + 编号保存成功，重复编号被拦截
- [x] 21.3 编辑态不动来源直接保存不误判重复
- [x] 21.4 360dp 下第二排 5 枚 chips 不截字、点击区够大
- [x] 21.5 CSV 导出仍带 `importSource` / `sourceId` 两列


---

## 第 140 批回填（2026-12-04）

- 本 change 上述 **15 项**真机待验项按使用者整体确认回填为 `[x]`。
- 口径：**组级确认，非逐条点验**。使用者原话「已验证，除了 C 5.4 统计页没有标签卡，其他暂未发现问题」，随后对 C 5.4 完成复验并确认通过。
- 本轮**只回填**：不归档 change、不合入主 spec、不改代码、不改版本号、不出包。归档安排在下轮单独进行。
