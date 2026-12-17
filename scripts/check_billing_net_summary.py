#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 174 批：诊断卡表格化 + 本期消费净额（简化口径只读）静态契约。

守护「纯 UI 优化 + 只读派生、不碰真相源」这条边界：
派生公式、命名、4 列表格、零新增依赖、导出结构零回归、双 workflow 挂载。
"""
import pathlib, sys
from version_contract import EXPECTED_VERSION, gradle_matches

ROOT = pathlib.Path(__file__).resolve().parent.parent
MAIN = ROOT / "app/src/main/java/com/zwz/offlineledger"
TEST = ROOT / "app/src/test/java/com/zwz/offlineledger/core"
CH = ROOT / "openspec/changes/add-billing-net-summary"


def read(p): return p.read_text(encoding="utf-8")


def main():
    e = []
    core = MAIN / "core/billing/BillingAmountBreakdown.kt"
    page = MAIN / "ui/assets/BillingPeriodRecordsScreen.kt"
    hist = MAIN / "ui/assets/BillingHistoryScreen.kt"
    codec = MAIN / "core/billing/BillingPeriodExportCodec.kt"
    test = TEST / "BillingNetSummaryTest.kt"
    for p in (core, page, hist, codec, test,
              CH / "specs/reporting-ui/spec.md", CH / "specs/build-and-ci/spec.md"):
        if not p.is_file(): e.append("缺文件: " + str(p.relative_to(ROOT)))
    if e:
        print("check_billing_net_summary: FAIL")
        for x in e: print("  FAIL", x)
        return 1
    c, pg, h, ec, t = read(core), read(page), read(hist), read(codec), read(test)

    # ---- 正面：纯 JVM 只读派生与公式 ----
    for k in ["val netConsumptionCents",
              "get() = expenseCents - incomeCents - settlementCents + installmentCents",
              "val totalCents", "val detailIds", "data class BillingBreakdown("]:
        if k not in c: e.append("分解器缺: " + k[:60])
    for k in ["amountCents = records.sumOf { it.amountCents } + installment",
              "detailIds = records.map { it.id }"]:
        if k not in h: e.append("历史账单页金额口径 MUST 零改动: " + k[:60])

    # ---- 正面：命名与简化口径说明 ----
    for k in ["本期消费净额（含分期摊入）",
              "不含上期应还 / 已还 / 利息年费手续费",
              "与银行「本期应还金额」不是同一个量",
              "formatCents(breakdown.netConsumptionCents)"]:
        if k not in pg: e.append("逐笔页缺: " + k[:60])

    # ---- 正面：自绘 4 列表格与行点击零回归 ----
    for k in ["Row(", "HorizontalDivider()", "Text(\"项目\"", "Text(\"金额\"",
              "Text(\"笔数\"", "Text(\"计入\"", "\"仅诊断\"",
              "Modifier.weight(0.42f)", "Modifier.weight(0.26f)",
              "Modifier.weight(0.14f)", "Modifier.weight(0.18f)",
              "maxLines = 2", "formatCents(line.amountCents)",
              "focusKey = line.key", "breakdown.lines.forEach",
              "LazyColumn(modifier = Modifier.weight(1f))"]:
        if k not in pg: e.append("逐笔页表格缺: " + k[:60])

    # ---- 正面：既有能力保留 ----
    for k in ["填入银行本期应还额（元）", "BillingGapAttributor.attribute",
              "导出本期核对 CSV", "BillingPeriodExportCodec.encode",
              "本页只读，不改账本", "台账标记 "]:
        if k not in pg: e.append("逐笔页既有能力零回归: " + k[:60])
    for k in ["META", "RECORD", "INSTALLMENT", "BREAKDOWN", "currencyCode"]:
        if k not in ec: e.append("导出编码器结构 MUST 零回归: " + k[:60])

    # ---- 正面：单测 / delta / 白名单 / 双 workflow ----
    for k in ["class BillingNetSummaryTest", "net_matches_formula_and_equivalent_expression",
              "income_and_settlement_reduce_net_instead_of_adding",
              "installment_is_added_into_net", "empty_state_is_zero_and_no_side_effect",
              "total_and_detail_ids_are_untouched"]:
        if k not in t: e.append("单测缺: " + k[:60])
    for name in ("reporting-ui", "build-and-ci"):
        d = read(CH / "specs" / name / "spec.md")
        if "## ADDED Requirements" not in d or "### Requirement:" not in d or "#### Scenario:" not in d:
            e.append("delta 格式不全: " + name)
    if "add-billing-net-summary" not in read(ROOT / "scripts/check_archive_state.py"):
        e.append("活跃白名单 MUST 登记第 174 批当期")
    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_billing_net_summary.py" not in read(ROOT / wf):
            e.append("workflow 未挂新脚本: " + wf)

    # ---- 反面：只读派生不得越界 / 零新增依赖 / 命名不混同 ----
    for bad in ["StatRules", "LedgerEngine", "BackupPayload", "CsvCodec",
                "exportFullCsv", "putString(", "putLong(", "repository.", "dao."]:
        if bad in c: e.append("分解器 MUST 保持纯 JVM 只读: " + bad)
    for bad in ["DataTable", "androidx.compose.material3:material3-adaptive",
                "putString(", "putLong(", "LedgerPrefs", "BalanceAdjustment"]:
        if bad in pg: e.append("逐笔页 MUST NOT 越界: " + bad)
    if "本期应还金额（含分期摊入）" in pg:
        e.append("净额 MUST NOT 用银行「本期应还金额」命名")
    if "datatable" in read(ROOT / "app/build.gradle.kts").lower():
        e.append("MUST NOT 为表格引入第三方依赖")
    for bad in ["netConsumptionCents", "本期消费净额"]:
        if bad in ec: e.append("导出结构 MUST NOT 带新数字: " + bad)
    if "check_billing_breakdown.py" not in read(ROOT / ".github/workflows/build.yml"):
        e.append("第 172 批契约 MUST 仍在双 workflow")

    if not gradle_matches():
        e.append("版本号未升 " + EXPECTED_VERSION)
    if e:
        print("check_billing_net_summary: FAIL")
        for x in e: print("  FAIL", x)
        print("check_billing_net_summary: %d 项失败" % len(e))
        return 1
    print("check_billing_net_summary: PASS（净额只读派生 / 命名 / 4 列表格 / "
          "零新增依赖 / 口径与导出零回归 / 单测 / delta / 双 workflow / " + EXPECTED_VERSION + "）")
    return 0


if __name__ == "__main__": sys.exit(main())
