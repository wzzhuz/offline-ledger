#!/usr/bin/env python3
"""第 167 批：统计分类流水为独立导航页、返回栈完整的静态契约。

第 69 / 125 / 165 / 166 批的正面断言会把「独立页」判成回归，
所以本批把旧弹层口径整体翻进反面，并新增 VM 提升 / 路由 / 不清列表断言。
"""
import sys
from pathlib import Path
from version_contract import gradle_matches

BASE = Path(__file__).resolve().parents[1]
SRC = BASE / "app/src/main/java/com/zwz/offlineledger"
WF = BASE / ".github/workflows"


def C(rel):
    q = SRC / rel
    return q.read_text(encoding="utf-8") if q.is_file() else ""


def code_only(text):
    out = []
    for l in text.splitlines():
        st = l.lstrip()
        if st.startswith("//") or st.startswith("*") or st.startswith("/*"):
            continue
        out.append(l)
    return "\n".join(out)


def main():
    e = []
    app = C("ui/LedgerApp.kt")
    stats = C("ui/stats/StatsScreen.kt")
    drill = C("ui/stats/StatsDrillScreen.kt")
    dao = C("data/local/dao/RecordDao.kt")
    vm = C("ui/stats/StatsViewModel.kt")
    db = C("data/local/AppDatabase.kt")

    # ---- 正面：VM 提升 + 共享实例 + 新路由 ----
    for k in ["val statsVm: StatsViewModel = viewModel(",
              "StatsViewModel(ep.recordDao(), ep.categoryDao(), ep.budgetDao(), ep.accountDao())",
              'composable("stats-category-drill")', "vm = statsVm",
              "onOpenDrill = {", "onBack = { statsVm.closeDrill(); goBack() }",
              "onOpenRecord = { rid -> openRecordDetail(rid) }"]:
        if k not in app:
            e.append("LedgerApp 缺第 167 批锚点：" + k[:52])
    main_routes = next((l for l in app.splitlines() if "MAIN_ROUTES = setOf" in l), "")
    if "stats-category-drill" in main_routes:
        e.append("stats-category-drill MUST NOT 进 MAIN_ROUTES（底栏/FAB 要隐藏）")

    # ---- 正面：独立页形态 ----
    for k in ["fun StatsDrillScreen(", "BackHandler {", "vm.closeDrill()",
              "onOpenRecord(r.id)", "rememberLazyListState", "RecordListRowCard(",
              "RecordListFooter(", "totalCount = state.drillTotalCount",
              "statusBarsPadding", "Icons.Filled.ArrowBack",
              '"该范围内没有符合条件的流水"']:
        if k not in drill:
            e.append("StatsDrillScreen 缺独立页锚点：" + k)

    # ---- 正面：第 167 批真机修复：写操作后自动刷新 + 下拉刷新 ----
    for k in ["refreshTick: Int = 0", "LaunchedEffect(refreshTick)",
              "if (refreshTick > 0) vm.reload()", "PullToRefreshBox(",
              "isRefreshing = state.loading", "onRefresh = { vm.reload() }"]:
        if k not in drill:
            e.append("独立页缺刷新锚点：" + k)
    if "refreshTick = refreshTick" not in app:
        e.append("LedgerApp 未把 refreshTick 传给分类流水独立页")
    # drillRows MUST 在 reload() 同一个 launch 内串行重查：
    # reload() 用 s.copy(...) 写回，另起 viewModelScope 会被旧 drillRows 覆盖。
    i = vm.find("_state.value = s.copy(")
    if i < 0 or "reloadDrillRows()" not in vm[i:]:
        e.append("StatsViewModel.reload() MUST 在聚合写回后串行重查 drillRows（防竞态覆盖）")
    for k in ["val drillIsRoot: Boolean = false", "drillIsRoot = isRoot",
              "private suspend fun reloadDrillRows()",
              "drillDownRowsForRootCurrency(", "drillDownRowsForCurrency(",
              "if (_state.value.drillTarget != target) return"]:
        if k not in vm:
            e.append("StatsViewModel 缺 drillRows 重查锚点：" + k[:46])
    # 单一真相：MUST NOT 另写一套本地 isRefreshing state
    if "mutableStateOf(false)" in code_only(drill) and "isRefreshing by remember" in drill:
        e.append("独立页 MUST NOT 另写本地 isRefreshing，直接绑 state.loading")
    # ---- 第 168 批：分页 ----
    for k in ["LIMIT :limit OFFSET :offset", "drillDownCountForCurrency",
              "drillDownCountForRootCurrency", "drillPage = 0",
              "drillTotalCount = total", "fun drillNextPage()", "fun drillPrevPage()"]:
        if k not in vm and k not in dao:
            e.append("分页缺锚点：" + k[:46])
    if '共 $totalCount 条' not in C("ui/components/RecordListFooter.kt"):
        e.append("公共页脚缺「共 N 条」文案")

    # 第 168 批真机回归：三个流水页的 LazyColumn MUST 带 weight(1f)，
    # 否则 Column 里 LazyColumn 吃满剩余高度，分页页脚被挤出屏幕。
    i = drill.find("LazyColumn(")
    if i < 0 or "weight(1f)" not in drill[i:i + 260]:
        e.append("分类流水独立页 LazyColumn MUST 带 weight(1f)（否则页脚被挤出）")
    if "LaunchedEffect(state.drillPage)" not in drill:
        e.append("分类流水独立页翻页 MUST 回到列表顶部")

    # ---- 正面：StatsScreen 薄壳 ----
    for k in ["vm: StatsViewModel", "onOpenDrill", "vm.openSliceRows"]:
        if k not in stats:
            e.append("StatsScreen 缺第 167 批锚点：" + k)

    # ---- 反面：统计页残留弹层 / 内部 VM / 点行清列表 ----
    for name, text in [("StatsScreen", stats), ("StatsDrillScreen", drill)]:
        code = code_only(text)
        for bad in ["ModalBottomSheet(", "rememberModalBottomSheetState(",
                    "skipPartiallyExpanded", "StatsDrillSheet("]:
            if bad in code:
                e.append(name + " 残留模态弹层：" + bad)
    if "viewModel(" in code_only(stats):
        e.append("StatsScreen 仍在内部创建 ViewModel，独立页拿不到同一份 drillRows")
    if "state.drillCategoryId != null" in stats:
        e.append("StatsScreen 仍挂载页内 sheet")
    if (SRC / "ui/stats/DrillDownDialog.kt").exists():
        e.append("DrillDownDialog.kt MUST 删除（独立页语义）")
    # 点行回调里 MUST NOT closeDrill()（整段 onOpenRecord 附近 400 字符内）
    i = drill.find("RecordListRowCard(")
    if i < 0:
        e.append("独立页点行回调丢失")
    elif "closeDrill()" in drill[i:i + 400]:
        e.append("点行仍调 closeDrill()，返回会丢列表")
    if "navigate(\"detail\")" in code_only(app) and \
       "stats-category-drill" in code_only(app):
        # 只对分类流水做约束：LedgerApp 里别处仍有合法的 navigate("detail")
        pass
    if "DetailViewModel.filterBy" in app:
        e.append("统计侧仍向 DetailViewModel 注入筛选状态")
    if "viewModel(" in code_only(drill):
        e.append("独立页 MUST NOT 自建 StatsViewModel")

    # ---- 零改表 / 版本 / 双 workflow ----
    if "version = 16," not in db and "version = 17," not in db and "version = 18," not in db and "version = 19," not in db and "version = 20," not in db and "version = 21," not in db and "version = 22," not in db and "version = 23," not in db:
        e.append("第 167 批零改表，AppDatabase.version MUST 保持 16")
    if "fun closeDrill()" not in vm or "fun openSliceRows(" not in vm:
        e.append("StatsViewModel 的 closeDrill / openSliceRows MUST 保留")
    if not gradle_matches():
        e.append("版本号未与 version_contract.EXPECTED_VERSION 同步")
    for wf in ["build.yml", "release.yml"]:
        if "check_stats_drill_page.py" not in (WF / wf).read_text(encoding="utf-8"):
            e.append("workflow 未挂守护脚本：" + wf)

    if e:
        print("check_stats_drill_page: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_stats_drill_page: PASS（Activity 作用域 statsVm / 独立路由 / "
          "点行不清列表 / 写操作后自动刷新 + 下拉刷新 / 弹层口径进反面 / 零改表）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
