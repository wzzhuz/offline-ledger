# Tasks：第 180 批（零改表 DB 17）

> 使用者按推荐：① `pagingItems.refresh()`；② `refreshTick` 与下拉刷新统一口径；
> ③ 新开 change `fix-detail-list-scroll-on-write`。
> **本轮停在过目门禁**：四件套写完，业务代码一行没动、没出包。

## 1. 四件套

- [x] 1.1 `proposal.md` / `design.md` / 3 份 delta / `tasks.md`
- [x] 1.2 `check_archive_state.py` 当前活跃白名单登记第 180 批
- [x] 1.3 本地全量 `check_*.py` 零失败（四件套阶段不改业务脚本）

## 2. 明细节流口径（实现轮）

- [x] 2.1 `DetailViewModel` 新增只读 `refreshCounterparties()`，保留 `bumpRevision()`
- [x] 2.2 `DetailScreen` 的 `LaunchedEffect(refreshTick)` 改 `pagingItems.refresh()` + 候选刷新
- [x] 2.3 `PullToRefreshBox.onRefresh` 改 `pagingItems.refresh()`，延时与 Snackbar 不动
- [x] 2.4 静态契约 `check_detail_scroll_on_write.py` 挂双 workflow

## 3. 留痕与发版（实现轮）

- [x] 3.1 升 `0.2.159`，活文档 / 真机清单 / project.md 留痕
- [x] 3.2 push CI 全绿、按 commit sha 逐文件比对
- [x] 3.3 release 出包、发版留痕回填
