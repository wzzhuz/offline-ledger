#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 172 批：账单周期金额构成分解与差额归因 静态契约。

守护「只读诊断不改账」这条边界：分解器纯 JVM、恒等式唯一出口、
金额口径零改动、银行应还额不落盘、候选不自动改账、双 workflow 挂载。
"""
import pathlib, sys
from version_contract import EXPECTED_VERSION, gradle_matches

ROOT = pathlib.Path(__file__).resolve().parent.parent
MAIN = ROOT / "app/src/main/java/com/zwz/offlineledger"
TEST = ROOT / "app/src/test/java/com/zwz/offlineledger/core"
CH = ROOT / "openspec/changes/add-billing-amount-breakdown"


def read(p): return p.read_text(encoding="utf-8")


def main():
    e = []
    core = MAIN / "core/billing/BillingAmountBreakdown.kt"
    hist = MAIN / "ui/assets/BillingHistoryScreen.kt"
    page = MAIN / "ui/assets/BillingPeriodRecordsScreen.kt"
    test = TEST / "BillingBreakdownTest.kt"
    for p in (core, hist, page, test,
              CH / "specs/reporting-ui/spec.md", CH / "specs/build-and-ci/spec.md"):
        if not p.is_file(): e.append("缺文件: " + str(p.relative_to(ROOT)))
    if e:
        print("check_billing_breakdown: FAIL")
        for x in e: print("  FAIL", x)
        return 1
    c, h, pg, t = read(core), read(hist), read(page), read(test)

    # ---- 正面：纯 JVM 分解器与唯一恒等式出口 ----
    for k in ["object BillingAmountBreakdown", "object BillingGapAttributor",
              "data class BillingBreakdown(", "data class BillingBreakdownLine(",
              "data class BillingBreakdownRecord(", "data class GapCandidate(",
              "val totalCents", "val detailIds", "fun attribute(",
              "period.contains", "period.isShiftedToNext",
              "BillingCycle.installmentCentsInRange", "BillingCycle.excludedRecordIds",
              "countsInTotal"]:
        if k not in c: e.append("分解器缺: " + k[:48])
    if "import kotlin.math.abs" not in c: e.append("归因器 MUST 用纯 JVM 算术")

    # ---- 正面：历史账单金额口径零改动，只增带分解 ----
    for k in ["val breakdown = BillingAmountBreakdown.build(",
              "BillingBreakdownRecord(", "breakdown = breakdown",
              "amountCents = records.sumOf { it.amountCents } + installment",
              "detailIds = records.map { it.id }",
              "it.type != RecordType.TRANSFER"]:
        if k not in h: e.append("历史账单页缺/被改: " + k[:48])

    # ---- 正面：逐笔页诊断卡、临时输入与候选只读 ----
    for k in ["BillingPeriodRecordsScreen(", "detailIds", "recordRowsByIds(ids)",
              "RecordListRowCard(", "LazyColumn(modifier = Modifier.weight(1f))",
              "金额构成", "breakdown.lines.forEach", "breakdown.totalCents == appCents",
              "BillingGapAttributor.attribute", "parseYuanToCents",
              "mutableStateOf", "填入银行本期应还额", "本页只读，不改账本",
              "focusKey", "返回全部逐笔", "KeyboardType.Decimal"]:
        if k not in pg: e.append("逐笔页缺: " + k[:48])

    # ---- 正面：单测与 delta ----
    for k in ["class BillingBreakdownTest", "identity_holds_and_lines_are_disjoint",
              "cutoff_shifted_record_is_visible_and_attributable",
              "attributor_never_claims_the_two_amounts_should_be_equal"]:
        if k not in t: e.append("单测缺: " + k[:48])
    for name in ("reporting-ui", "build-and-ci"):
        d = read(CH / "specs" / name / "spec.md")
        if "## ADDED Requirements" not in d or "### Requirement:" not in d:
            e.append("delta 格式不全: " + name)
        if "#### Scenario:" not in d: e.append("delta 缺 Scenario: " + name)

    # ---- 正面：白名单与双 workflow ----
    if "add-billing-amount-breakdown" not in read(ROOT / "scripts/check_archive_state.py"):
        e.append("活跃白名单 MUST 登记第 172 批当期")
    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_billing_breakdown.py" not in read(ROOT / wf):
            e.append("workflow 未挂新脚本: " + wf)

    # ---- 反面：纯 JVM 边界 / 区间口径 / 只读不改账 ----
    for bad in ["import android.", "import androidx.", "org.json",
                "androidx.room", "Room.databaseBuilder"]:
        if bad in c: e.append("分解器 MUST 保持纯 JVM: " + bad)
    for label, txt in [("分解器", c), ("逐笔页", pg), ("历史账单页", h)]:
        for bad in ["yearMonth BETWEEN", "LIMIT 9999", "INSERT INTO",
                    "UPDATE records", "deleteById"]:
            if bad in txt: e.append(label + " MUST NOT 越界: " + bad)
    for bad in ["putString(", "putLong(", "SharedPreferences", "LedgerPrefs",
                "BalanceAdjustment", "recordSettlement(", "insert(",
                "updateAccountMeta", "balanceCents ="]:
        if bad in pg: e.append("逐笔页 MUST NOT 落盘或写账: " + bad)
    for bad in ["BalanceAdjustment(", "recordSettlement(", "dao.", "repository."]:
        if bad in c: e.append("归因器 MUST NOT 触达写路径: " + bad)
    # 候选措辞恒为「可能」，且归因器不声称两量应相等。
    if '"可能："' not in c: e.append("候选措辞 MUST 用「可能」")
    if "应相等" in c.replace("MUST NOT 声称两者应相等", ""):
        e.append("归因器 MUST NOT 声称两量应相等")
    if "it.type != RecordType.TRANSFER" not in h:
        e.append("账单聚合 MUST 仍排除还款 TRANSFER")

    if not gradle_matches():
        e.append("版本号未升 " + EXPECTED_VERSION)
    if e:
        print("check_billing_breakdown: FAIL")
        for x in e: print("  FAIL", x)
        print("check_billing_breakdown: %d 项失败" % len(e))
        return 1
    print("check_billing_breakdown: PASS（纯 JVM 分解器 / 恒等式 / 只读归因 / 输入不落盘 / "
          "金额口径零改动 / 单测 / delta / 双 workflow / " + EXPECTED_VERSION + "）")
    return 0


if __name__ == "__main__": sys.exit(main())
