#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 175 批：收款方候选最近使用倒序 + 可手工隐藏，静态契约。

守护「本地查询排序 + 偏好只读过滤、不碰账本真相源」这条边界：
GROUP BY/MAX 排序、纯 JVM 唯一过滤出口、Prefs、长按对话框、
无时间窗 / 无删流水 / 无新表 / 无联网、双 workflow 挂载。
"""
import pathlib, sys
from version_contract import EXPECTED_VERSION, gradle_matches

ROOT = pathlib.Path(__file__).resolve().parent.parent
MAIN = ROOT / "app/src/main/java/com/zwz/offlineledger"
TEST = ROOT / "app/src/test/java/com/zwz/offlineledger/core"
CH = ROOT / "openspec/changes/add-recent-counterparty-candidates"


def read(p): return p.read_text(encoding="utf-8")


def main():
    e = []
    dao = MAIN / "data/local/dao/RecordDao.kt"
    vm = MAIN / "ui/record/RecordEditorViewModel.kt"
    page = MAIN / "ui/record/RecordEditorDialog.kt"
    prefs = MAIN / "core/prefs/LedgerPrefs.kt"
    cand = MAIN / "core/CounterpartyCandidates.kt"
    test = TEST / "CounterpartyCandidatesTest.kt"
    for p in (dao, vm, page, prefs, cand, test,
              CH / "specs/reporting-ui/spec.md",
              CH / "specs/privacy-security/spec.md",
              CH / "specs/build-and-ci/spec.md"):
        if not p.is_file(): e.append("缺文件: " + str(p.relative_to(ROOT)))
    if e:
        print("check_recent_counterparties: FAIL")
        for x in e: print("  FAIL", x)
        return 1
    d, v, pg, pr, cn, t = (read(x) for x in (dao, vm, page, prefs, cand, test))

    # ---- 正面：DAO 按最近使用倒序，无新增方法 ----
    if d.count("GROUP BY counterparty ORDER BY MAX(timestamp) DESC, counterparty ASC") < 2:
        e.append("两条候选 DAO MUST 都是 GROUP BY + ORDER BY MAX(timestamp) DESC")
    if "AND counterparty LIKE '%' || :q || '%'" not in d:
        e.append("联想 MUST 保留本地 LIKE 模糊匹配")
    for k in ["suspend fun distinctCounterparties()", "suspend fun searchCounterparties(q: String)",
              "suspend fun allCounterparties()", "fun observeAllCounterparties()",
              "suspend fun recentCategoryRows("]:
        if k not in d: e.append("DAO 既有方法 MUST 零改动: " + k[:60])
    if d.count("suspend fun ") < 5: e.append("DAO 方法异常")

    # ---- 正面：纯 JVM 唯一过滤出口 / Prefs / ViewModel ----
    for k in ["object CounterpartyCandidates", "fun applyHidden(items: List<String>, hidden: Set<String>)",
              "items.filter { it.trim() !in hidden }"]:
        if k not in cn: e.append("纯 JVM 出口缺: " + k[:60])
    for k in ["var hiddenCounterparties: Set<String>", "KEY_HIDDEN_COUNTERPARTIES",
              "putStringSet(", "?.toSet()"]:
        if k not in pr: e.append("Prefs 缺: " + k[:60])
    for k in ["CounterpartyCandidates.applyHidden", "_hiddenCounterparties",
              "fun hideCounterparty(", "fun unhideCounterparty(", "refreshCandidates()"]:
        if k not in v: e.append("ViewModel 缺: " + k[:60])
    if v.count("CounterpartyCandidates.applyHidden") < 3:
        e.append("常用 / 联想 / 刷新 MUST 共用唯一过滤出口")
    for k in ["distinctCounterparties()", "searchCounterparties(v.trim())",
              "prefs.hiddenCounterparties", "AccountQuickCandidates.promoteText"]:
        if k not in v: e.append("ViewModel 既有能力零回归: " + k[:60])

    # ---- 正面：UI 长按与同框恢复 ----
    for k in ["combinedClickable(", "onLongClick = { onLongPress(name) }",
              "onLongPress: (String) -> Unit", "AlertDialog(", "hidden.sorted().forEach",
              "vm.unhideCounterparty(h)", "vm.hideCounterparty(name)",
              "hideTarget", "QUICK_COUNT = 4", "CounterpartySuggestionRow("]:
        if k not in pg: e.append("逐笔页缺: " + k[:60])
    for k in ["(partyFocused || state.counterparty.isNotBlank())",
              "state.type != RecordType.TRANSFER", "heightIn(min = 40.dp)"]:
        if k not in pg: e.append("联想条既有形态 MUST 零回归: " + k[:60])

    # ---- 正面：单测 / delta / 白名单 / 双 workflow ----
    for k in ["class CounterpartyCandidatesTest", "hidden_name_is_removed_without_reordering",
              "dao_recency_order_is_never_resorted", "trim_boundary_and_exact_match",
              "hide_then_unhide_restores_order"]:
        if k not in t: e.append("单测缺: " + k[:60])
    for name, kind in (("reporting-ui", "MODIFIED"), ("privacy-security", "MODIFIED"),
                       ("build-and-ci", "ADDED")):
        s = read(CH / "specs" / name / "spec.md")
        if "## %s Requirements" % kind not in s or "### Requirement:" not in s or "#### Scenario:" not in s:
            e.append("delta 格式不全: " + name)
    if "add-recent-counterparty-candidates" not in read(ROOT / "scripts/check_archive_state.py"):
        e.append("活跃白名单 MUST 登记第 175 批当期")
    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_recent_counterparties.py" not in read(ROOT / wf):
            e.append("workflow 未挂新脚本: " + wf)

    # ---- 反面：不越界（限定到本批代码，避免扫到既有注释/SQL 造成误报）----
    candidate_sql = "\n".join(
        x for x in d.splitlines() if "@Query(" in x and "GROUP BY counterparty" in x
        and "MAX(timestamp)" in x
    )
    hidden_field = pr[pr.find("var hiddenCounterparties"):]
    hidden_field = hidden_field[:hidden_field.find("/** 第 6 批")] if "/** 第 6 批" in hidden_field else hidden_field
    for bad in ["ORDER BY counterparty ASC LIMIT 20", "ORDER BY counterparty ASC LIMIT 10"]:
        if bad in candidate_sql: e.append("候选 MUST NOT 退回名称字母序主排序: " + bad)
    for bad in ["localDate >=", "timestamp >=", "System.currentTimeMillis() -", "近 12 个月"]:
        if bad in candidate_sql or bad in cn or bad in v:
            e.append("MUST NOT 引入时间窗淘汰: " + bad)
    for bad in ["BackupPayload", "CsvCodec", "exportFullCsv", "rebuildAllBalances",
                "INSERT INTO", "DELETE FROM", "updateRecord("]:
        if bad in cn or bad in hidden_field:
            e.append("隐藏名单 MUST NOT 进账本 / 备份 / CSV: " + bad)
    manifest = read(ROOT / "app/src/main/AndroidManifest.xml")
    for line in manifest.splitlines():
        if "uses-permission" in line and "INTERNET" in line:
            e.append("MUST NOT 声明 INTERNET")
    if "datatable" in read(ROOT / "app/build.gradle.kts").lower():
        e.append("MUST NOT 新增依赖")
    if "check_billing_net_summary.py" not in read(ROOT / ".github/workflows/build.yml"):
        e.append("第 174 批契约 MUST 仍在双 workflow")

    if not gradle_matches():
        e.append("版本号未升 " + EXPECTED_VERSION)
    if e:
        print("check_recent_counterparties: FAIL")
        for x in e: print("  FAIL", x)
        print("check_recent_counterparties: %d 项失败" % len(e))
        return 1
    print("check_recent_counterparties: PASS（GROUP BY/MAX 最近使用倒序 / 唯一过滤出口 / "
          "Prefs 隐藏恢复 / long-press 对话框 / 零时间窗零删流水零新表 / 单测 / delta / "
          "双 workflow / " + EXPECTED_VERSION + "）")
    return 0


if __name__ == "__main__": sys.exit(main())
