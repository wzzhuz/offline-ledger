#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 180 批：明细页写操作后刷新 MUST 保持滚动位置与筛选条件。

真实故障：筛选某账户全部记录后逐笔编辑，保存一次列表回顶一次。
根因是 LaunchedEffect(refreshTick) 调 vm.bumpRevision() 写回 _filter，
flatMapLatest 重建 Pager → 新 PagingSource 从 offset=0 加载、itemCount 归 0
→ LazyListState.firstVisibleItemIndex 被 clamp 到 0。
RecordPagingSource.getRefreshKey(anchorPosition) 只在同一个 PagingSource
被 invalidate 时生效，换整条 Flow 根本走不到它。

守四条：
1. refreshTick 的 effect 与 onRefresh 块内 MUST 有 pagingItems.refresh()、
   MUST NOT 有 bumpRevision()
2. DetailViewModel MUST 有只读 refreshCounterparties()，bumpRevision() 仍在
3. getRefreshKey / anchorPosition / 排序 SQL / rememberLazyListState 锚点保持
4. anchorMonth 的 LaunchedEffect 仍依赖 loadState.refresh
"""
import pathlib
import sys

from version_contract import gradle_matches

BASE = pathlib.Path(__file__).resolve().parents[1]
SCREEN = BASE / "app/src/main/java/com/zwz/offlineledger/ui/detail/DetailScreen.kt"
VM = BASE / "app/src/main/java/com/zwz/offlineledger/ui/detail/DetailViewModel.kt"
SOURCE = BASE / "app/src/main/java/com/zwz/offlineledger/data/paging/RecordPagingSource.kt"
DAO = BASE / "app/src/main/java/com/zwz/offlineledger/data/local/dao/RecordDao.kt"
APP = BASE / "app/src/main/java/com/zwz/offlineledger/ui/LedgerApp.kt"
WF = BASE / ".github/workflows"


def block(text, start_marker, end_marker):
    i = text.find(start_marker)
    if i < 0:
        return None
    j = text.find(end_marker, i)
    return text[i:j if j >= 0 else len(text)]


def main():
    e = []
    screen = SCREEN.read_text(encoding="utf-8")
    vm = VM.read_text(encoding="utf-8")
    source = SOURCE.read_text(encoding="utf-8")
    dao = DAO.read_text(encoding="utf-8")
    app = APP.read_text(encoding="utf-8")

    tick = block(screen, "LaunchedEffect(refreshTick)", "val anchorMonth")
    if tick is None:
        e.append("缺 LaunchedEffect(refreshTick) 块")
    else:
        if "pagingItems.refresh()" not in tick:
            e.append("refreshTick 块 MUST 调 pagingItems.refresh()")
        if "bumpRevision()" in tick:
            e.append("refreshTick 块 MUST NOT 调 bumpRevision()（会重建 Pager 回顶）")
        if "vm.refreshCounterparties()" not in tick:
            e.append("refreshTick 块 MUST 刷新交易对方联想候选")
        # 第 208 批：写后日头概览只读刷新，MUST NOT 靠写回 _filter 触发
        if "vm.refreshOverviewOnly()" not in tick:
            e.append("refreshTick 块 MUST 只读重算概览（日头 / 月度数字）")

    on_refresh = block(screen, "onRefresh = {", "modifier = Modifier.fillMaxSize()")
    if on_refresh is None:
        e.append("缺 PullToRefreshBox 的 onRefresh 块")
    else:
        if "pagingItems.refresh()" not in on_refresh:
            e.append("下拉刷新 MUST 与 refreshTick 同口径：pagingItems.refresh()")
        if "bumpRevision()" in on_refresh:
            e.append("下拉刷新 MUST NOT 调 bumpRevision()")
        if "vm.refreshOverviewOnly()" not in on_refresh:
            e.append("下拉刷新 MUST 与 refreshTick 同口径重算概览")
        for k in ["isRefreshing = true", "snackbarHostState.showSnackbar("]:
            if k not in on_refresh:
                e.append("下拉刷新反馈 / 转圈标志被改动：" + k)

    if "fun refreshOverviewOnly()" not in vm:
        e.append("DetailViewModel 缺只读概览刷新")
    ov = block(vm, "fun refreshOverviewOnly()", "fun refreshCounterparties()") or ""
    if "reload(_filter.value)" not in ov or "_filter.value =" in ov:
        e.append("refreshOverviewOnly MUST 只读 reload 且 MUST NOT 写回 _filter")
    if "fun refreshCounterparties()" not in vm:
        e.append("DetailViewModel 缺只读 refreshCounterparties()")
    if "fun bumpRevision()" not in vm:
        e.append("bumpRevision() 不应被误删（其它入口仍用）")
    if "val pagingData: Flow<PagingData<RecordRow>> = _filter" not in vm:
        e.append("Pager 仍 MUST 由 _filter.flatMapLatest 派生（本批不动架构）")

    for k in ["override fun getRefreshKey", "state.anchorPosition",
              "initialLoadSize / 2"]:
        if k not in source:
            e.append("RecordPagingSource 锚点被改动：" + k)
    if "ORDER BY r.localDate DESC, r.timestamp DESC, r.id DESC" not in dao:
        e.append("pagedFiltered 排序 SQL MUST NOT 改动")
    if "rememberLazyListState()" not in app:
        e.append("listState MUST 仍在 Activity 作用域")
    if "LaunchedEffect(anchorMonth, pagingItems.itemCount, pagingItems.loadState.refresh)" not in screen:
        e.append("anchorMonth 定位月份口径 MUST 保持")

    for wf in ["build.yml", "release.yml"]:
        if "check_detail_scroll_on_write.py" not in (WF / wf).read_text(encoding="utf-8"):
            e.append("workflow 未挂 check_detail_scroll_on_write.py：" + wf)
    if not gradle_matches():
        e.append("gradle 与 version_contract 版本号不一致")

    if e:
        print("check_detail_scroll_on_write: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_detail_scroll_on_write: PASS（refreshTick/下拉同走官方 refresh / "
          "候选刷新解耦 / 锚点与排序口径不动）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
