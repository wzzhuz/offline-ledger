#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 145 批：统计页时间标题复用公共年月浮层的静态契约。

防三类回归：
1) 又有人为统计页复制一份 picker / 抽第二个万能周期组件；
2) 把 ◀▶ 或 PeriodSwitcher / CurrencySwitcher 旧锚点删掉；
3) 选周期时误用 openYear() 静默把多年视图改成年度视图。
"""
import sys
from pathlib import Path
from version_contract import gradle_matches

BASE = Path(__file__).resolve().parents[1]
SRC = BASE / "app/src/main/java/com/zwz/offlineledger"
UI = SRC / "ui"


def main():
    e = []
    if not gradle_matches():
        e.append("gradle defaultVersionName 与 version_contract.EXPECTED_VERSION 不一致")

    stats = (SRC / "ui/stats/StatsScreen.kt").read_text(encoding="utf-8")
    vm = (SRC / "ui/stats/StatsViewModel.kt").read_text(encoding="utf-8")

    # ---- 1. 统计页 MUST 复用既有组件，且参数口径正确 ----
    for lit in [
        "YearMonthPickerDialog(",
        "showPeriodPicker",
        "vm.selectPeriod(it)",
        "monthCounts = emptyMap()",
        "disableEmptyMonths = false",
        "yearMode = state.mode != StatsMode.MONTH",
        "onYearShown = {}",
        "contentDescription = \"选择统计周期\"",
    ]:
        if lit not in stats:
            e.append("StatsScreen.kt 缺第 145 批要素：%s" % lit)

    # ---- 2. ◀▶ 与旧锚点 MUST 保留 ----
    for lit in ["vm.shift(-1)", "vm.shift(1)",
                "PeriodSwitcher(state, vm)", "CurrencySwitcher(state, vm)"]:
        if lit not in stats:
            e.append("StatsScreen.kt 旧锚点回归缺失：%s" % lit)

    # ---- 3. selectPeriod MUST 保持 mode，且 MUST NOT 复用 openYear ----
    m = vm.find("fun selectPeriod(yearMonth: Int)")
    if m < 0:
        e.append("StatsViewModel.kt 缺 selectPeriod(yearMonth: Int)")
    else:
        body = vm[m:m + 700]
        for lit in ["s.mode == StatsMode.MONTH", "yearMonth = yearMonth",
                    "drillRootId = null", "reload()"]:
            if lit not in body:
                e.append("selectPeriod 缺：%s" % lit)
        if "mode = StatsMode.YEAR" in body or "openYear(" in body:
            e.append("selectPeriod MUST NOT 改 mode / 复用 openYear")

    # ---- 4. 全仓恰一个 picker 组件、恰 4 个使用点 ----
    pickers = sorted(UI.rglob("*MonthPicker*.kt"))
    if [p.name for p in pickers] != ["YearMonthPicker.kt"]:
        e.append("出现第二个年月选择组件：%s" % [p.name for p in pickers])
    users = sorted(p.relative_to(UI).as_posix() for p in UI.rglob("*.kt")
                   if p.name != "YearMonthPicker.kt"
                   and "YearMonthPickerDialog(" in p.read_text(encoding="utf-8"))
    if len(users) != 4:
        e.append("YearMonthPickerDialog 使用点应为 4 处，实为 %d：%s" % (len(users), users))
    for want in ["stats/StatsScreen.kt", "detail/DetailScreen.kt",
                 "detail/FilterSheet.kt", "record/RecordEditorDialog.kt"]:
        if want not in users:
            e.append("缺使用点：%s" % want)

    # ---- 5. 契约文字在案（delta + 主 spec 双轨） ----
    delta = BASE / "openspec/changes/stats-period-picker/specs/reporting-ui/spec.md"
    archived = BASE / "openspec/changes/archive"
    dt = delta.read_text(encoding="utf-8") if delta.exists() else ""
    for p in sorted(archived.glob("*stats-period-picker/specs/reporting-ui/spec.md")):
        dt += p.read_text(encoding="utf-8")
    spec = (BASE / "openspec/specs/reporting-ui/spec.md").read_text(encoding="utf-8")
    if "统计页时间标题 SHALL 复用年月选择浮层" not in dt:
        e.append("delta 缺 ADDED Requirement")
    if "统计页时间标题 SHALL 复用年月选择浮层（第 145 批）" not in spec:
        e.append("主 spec 缺第 145 批 Requirement")

    # ---- 6. 第 146 批：多年跨度不再写死 5，收敛到单一真相 ----
    vm_src = vm
    range_src = (SRC / "ui/stats/StatsDrillRange.kt").read_text(encoding="utf-8")
    test_src = (BASE / "app/src/test/java/com/zwz/offlineledger/ui/stats/"
                "StatsDrillRangeTest.kt").read_text(encoding="utf-8")

    for lit in ["multiYearCount", "setMultiYearCount", "listOf(3, 5, 10, 15)",
                "KeyboardType.Number", "自定义…", "自定义年数",
                "averageDenominatorText(state.mode, state.multiYearCount)"]:
        if lit not in stats:
            e.append("StatsScreen.kt 缺第 146 批要素：%s" % lit)
    for lit in ["val multiYearCount: Int = 5", "fun setMultiYearCount(years: Int)",
                "coerceIn(2, 15)", "multiYearCount = n",
                "StatsMode.MULTI_YEAR -> s.multiYearCount",
                "StatsDrillRange.of(mode, yearMonth, year, multiYearCount)"]:
        if lit not in vm_src:
            e.append("StatsViewModel.kt 缺第 146 批要素：%s" % lit)
    for lit in ["multiYearCount: Int = 5", "coerceIn(2, 15)", "year - years + 1"]:
        if lit not in range_src:
            e.append("StatsDrillRange.kt 缺第 146 批要素：%s" % lit)

    # 5 不得以任何形式写死在多年链路里（防「图上 N 年、卡片仍按 5 年算」）
    banned = {
        "ui/stats/StatsScreen.kt": ["近 5 年 · 至", "近 5 年\" + metricLabel", "近 5 个自然年"],
        "ui/stats/StatsViewModel.kt": ["fillYearlySeries(s.year, 5", "MULTI_YEAR -> 5"],
        "ui/stats/StatsDrillRange.kt": ["year - 4"],
        "engine/ChartData.kt": ["固定「近 5 年」"],
    }
    for rel, lits in banned.items():
        body = (SRC / rel).read_text(encoding="utf-8")
        for lit in lits:
            if lit in body:
                e.append("%s 残留写死的 5 年：%s" % (rel, lit))
    if "custom multi year count changes the range" not in test_src:
        e.append("StatsDrillRangeTest 缺自定义年数单测")
    if "多年视图跨度 SHALL 可自定义（第 146 批）" not in spec:
        e.append("主 spec 缺第 146 批 Requirement")

    # ---- 7. 双 workflow 挂载 ----
    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_stats_period_picker.py" not in (BASE / wf).read_text(encoding="utf-8"):
            e.append("workflow 未挂守护脚本：" + wf)

    if e:
        print("check_stats_period_picker: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_stats_period_picker: PASS（复用 1 个组件 / 4 个使用点 / "
          "◀▶ 保留 / mode 不漂移 / 多年跨度单一真相 / delta+主 spec 在案 / 双 workflow）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
