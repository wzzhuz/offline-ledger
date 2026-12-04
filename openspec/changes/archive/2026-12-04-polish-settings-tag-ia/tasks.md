# 任务：polish-settings-tag-ia（第 137 批）

- [x] 1.1 数据与备份页 6 Button + 2 卡 → 11 张行式 `SettingGroupCard`，按三段排序、不加组标题
- [x] 1.2 顶部说明与底部 6 句连写 + 展开 300 字 → 5 行短要点 + 9 行短字段说明，信息不删
- [x] 1.3 `FilterSheet` 增加 `picker == "tag"` 专用分支，从 `PickerData` when 移除标签
- [x] 1.4 新增 `TagFilterSheet`：底部 sheet + 搜索 + `chunked(3)` chip 网格 + 末行 Spacer 补齐，单选契约不变
- [x] 1.5 `TagManagerScreen` 全量重写：独立 `TagEditorView`、TopBar 右上 `+`、⋮ 收三项、关联笔数、删除二次确认
- [x] 1.6 `TagDao.deleteById` 新增一条 query；`TagSortScreen` 新建（独立路由 + 草稿 + 保存 / 放弃）
- [x] 1.7 `LedgerApp` 加 `TagSortScreen` import、`composable("tag-sort")`、标签页传 `onOpenSort`
- [x] 1.8 `CategoryRootRow` 的 ⋮ 补 `Box` 包裹
- [x] 1.9 `refine-tag-filter-chips` 活跃 delta 措辞与 2 个 Scenario 显式翻转 + 留痕；`check_filter_chips.py` 断言同步
- [x] 1.10 新 `scripts/check_settings_tag_ia.py` 挂 build / release 双 workflow（10 空格 + `yaml.safe_load` 验证）
- [x] 1.11 主 spec 第 137 批修订段 / `project.md` / 活文档 §7.119 / 四件套 / 版本号 `0.2.115 → 0.2.116`
- [x] 1.12 零改表：`AppDatabase.version 13`、备份 `CURRENT 13`、信封四头、统计口径、既有 route 全部不动

> **第 137 批真机待验（第 140 批已回填 `[x]`）**：
> - [x] 2.1 360dp 下数据页无截断、无大片居中留白，三段顺序正确
> - [x] 2.2 数据页说明短行可读，展开字段说明信息齐全
> - [x] 2.3 筛选标签弹出底部 sheet，首项「全部标签」，12 个标签一屏可见不撑高面板
> - [x] 2.4 选中标签后回填、应用后精确筛选；再次打开仍显示该标签
> - [x] 2.5 标签管理右上 + 打开独立新建页；⋮ 内改名 / 归档 / 删除三项
> - [x] 2.6 每行显示关联笔数；删除二次确认写明 N 笔，删后流水不再带该标签、回收站名字快照仍在
> - [x] 2.7 拖动排序页长按可拖，保存后记一笔与筛选顺序一致；未保存返回有「放弃」确认
> - [x] 2.8 分类管理 ⋮ 菜单贴着图标右侧弹出，不再跑到最左边
> - [x] 2.9 v0.2.115 数据 / 备份 / 快照零回归
>
> 历史真机项按约定全部不动：第 136 批七项 / 第 135 批七项 / 第 134 批九项 /
> v0.2.112 四项 / v0.2.111 七项 / v0.2.110 七项 / v0.2.109 六项 / 第 128 批五项。


> **第 137 批实测编号（已回填）**：实现 `56ab7a2d`（44 文件 / 6 新增 /
> 显式删除 6 个误推 `.pyc`）→ push CI `47265304321` 全绿
> （**单次提交、无修复**）→ release `47266126558` 全绿（含坚果云 step 21
> success）→ tag `v0.2.116` / 附件
> `offline-ledger-v0.2.116-release-56ab7a2d.apk` 3,755,664 B。
> **零改表，v0.2.115 可直接覆盖**。
>
> 实现期四处修正都在本地自查阶段修掉：①静态脚本 `CHG` 未定义；
> ②数据页 Button 断言切片越界误伤相邻设置页；③全限定 Box 检查误伤
> import 行；④排序页 grid item key 与 ReorderableItem key 类型不一致
> （真隐患，统一为 String）。CI 本身一次全绿。


---

## 第 140 批回填（2026-12-04）

- 本 change 上述 **9 项**真机待验项按使用者整体确认回填为 `[x]`。
- 口径：**组级确认，非逐条点验**。使用者原话「已验证，除了 C 5.4 统计页没有标签卡，其他暂未发现问题」，随后对 C 5.4 完成复验并确认通过。
- 本轮**只回填**：不归档 change、不合入主 spec、不改代码、不改版本号、不出包。归档安排在下轮单独进行。
