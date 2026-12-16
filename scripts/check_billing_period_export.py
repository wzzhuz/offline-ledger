#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 173 批：按账单周期查看导出本期核对 CSV 静态契约。

守护「只读导出、不碰真相源」这条边界：纯 JVM 编码器、UTF-8 BOM 与固定表头、
currencyCode 列、4 类 section、SAF 入口在逐笔页诊断卡内、归期按既有集合打标、
恒等式、单测、3 份 delta、双 workflow。
"""
import pathlib, sys
from version_contract import EXPECTED_VERSION, gradle_matches

ROOT = pathlib.Path(__file__).resolve().parent.parent
MAIN = ROOT / "app/src/main/java/com/zwz/offlineledger"
TEST = ROOT / "app/src/test/java/com/zwz/offlineledger/core"
CH = ROOT / "openspec/changes/add-billing-period-export"


def read(p): return p.read_text(encoding="utf-8")


def main():
    e = []
    core = MAIN / "core/billing/BillingPeriodExportCodec.kt"
    bd = MAIN / "core/billing/BillingAmountBreakdown.kt"
    hist = MAIN / "ui/assets/BillingHistoryScreen.kt"
    page = MAIN / "ui/assets/BillingPeriodRecordsScreen.kt"
    test = TEST / "BillingPeriodExportCodecTest.kt"
    csvcodec = MAIN / "backup/csv/CsvCodec.kt"
    for p in (core, bd, hist, page, test, csvcodec,
              CH / "specs/reporting-ui/spec.md",
              CH / "specs/backup-restore/spec.md",
              CH / "specs/build-and-ci/spec.md"):
        if not p.is_file(): e.append("缺文件: " + str(p.relative_to(ROOT)))
    if e:
        print("check_billing_period_export: FAIL")
        for x in e: print("  FAIL", x)
        return 1
    c, b, h, pg, t, old = (read(core), read(bd), read(hist), read(page), read(test), read(csvcodec))

    # ---- 正面：纯 JVM 编码器 ----
    for k in ["object BillingPeriodExportCodec", "object BillingRowKind",
              "data class BillingExportModel(", "data class BillingExportRecord(",
              "data class BillingExportInstallment(", "val HEADER: List<String>",
              "fun encode(m: BillingExportModel): ByteArray", "private val BOM",
              "private fun yuan(", "private fun escape(", "identityOk",
              '"currencyCode"', '"rowKind"', '"section"',
              'base("META")', 'base("RECORD")', 'base("INSTALLMENT")',
              'base("BREAKDOWN")', "installmentLinesYuan", "breakdownSumYuan"]:
        if k not in c: e.append("编码器缺: " + k[:48])
    if '\\r\\n' not in c: e.append("编码器 MUST 用 CRLF 换行")
    if "0xEF.toByte()" not in c: e.append("编码器 MUST 带 UTF-8 BOM")

    # ---- 正面：币种映射是纯数据字段扩展 ----
    for k in ["val currencyByRecordId: Map<Long, String> = emptyMap()",
              "currencyByRecordId = coarse.associate { it.id to it.currencyCode }",
              "val totalCents", "object BillingGapAttributor"]:
        if k not in b: e.append("分解器缺/被改: " + k[:48])

    # ---- 正面：状态带出分期计划，金额口径一字未动 ----
    for k in ["val installmentPlans: List<InstallmentPlan> = emptyList()",
              "val accountId: Long = 0L",
              "_state.value = BillingHistoryState(name, cfg, rows, true, accountId, plans)",
              "amountCents = records.sumOf { it.amountCents } + installment",
              "detailIds = records.map { it.id }", "it.type != RecordType.TRANSFER"]:
        if k not in h: e.append("历史账单页缺/被改: " + k[:48])

    # ---- 正面：SAF 入口在逐笔页诊断卡内 ----
    for k in ['ActivityResultContracts.CreateDocument("text/csv")',
              "offline-ledger-billing-", "BillingPeriodExportCodec.encode(",
              "buildExportModel(", "导出本期核对 CSV", "openOutputStream",
              "exportIds", "recordRowsByIds(exportIds)", "currencyByRecordId",
              "state.installmentPlans", "InstallmentMath.periodBillingDate",
              "BillingAmountBreakdown.KEY_TRANSFER",
              "BillingRowKind.IN_PERIOD", "BillingRowKind.SHIFTED_NEXT",
              "BillingRowKind.EXCLUDED_INSTALLMENT", "BillingRowKind.TRANSFER_EXCLUDED",
              "已取消导出", "导出失败："]:
        if k not in pg: e.append("逐笔页缺: " + k[:48])
    # 第 172 批诊断卡与既有契约锚点 MUST 保留
    for k in ["BillingPeriodRecordsScreen(", "detailIds", "recordRowsByIds(ids)",
              "RecordListRowCard(", "LazyColumn(modifier = Modifier.weight(1f))",
              "金额构成", "breakdown.lines.forEach", "breakdown.totalCents == appCents",
              "BillingGapAttributor.attribute", "parseYuanToCents", "mutableStateOf",
              "填入银行本期应还额", "本页只读，不改账本", "focusKey",
              "返回全部逐笔", "KeyboardType.Decimal"]:
        if k not in pg: e.append("逐笔页既有锚点丢失: " + k[:48])

    # ---- 正面：单测与 3 份 delta ----
    for k in ["class BillingPeriodExportCodecTest", "bom_and_fixed_header_with_currency_column",
              "four_sections_present", "identity_ok_and_bank_due_delta",
              "escape_comma_quote_and_newline", "rowkind_four_sets_are_disjoint_and_currency_non_empty",
              "empty_state_still_emits_header_and_meta", "legacy_csv_header_untouched"]:
        if k not in t: e.append("单测缺: " + k[:48])
    for name in ("reporting-ui", "backup-restore", "build-and-ci"):
        d = read(CH / "specs" / name / "spec.md")
        if "## ADDED Requirements" not in d or "### Requirement:" not in d or "#### Scenario:" not in d:
            e.append("delta 格式不全: " + name)

    # ---- 正面：白名单与双 workflow ----
    if "add-billing-period-export" not in read(ROOT / "scripts/check_archive_state.py"):
        e.append("活跃白名单 MUST 登记第 173 批当期")
    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_billing_period_export.py" not in read(ROOT / wf):
            e.append("workflow 未挂新脚本: " + wf)

    # ---- 反面：纯 JVM / 旧 CSV 格式 / 只读不改账 ----
    for bad in ["import android.", "import androidx.", "org.json", "androidx.room"]:
        if bad in c: e.append("编码器 MUST 保持纯 JVM: " + bad)
    for label, txt in [("编码器", c), ("逐笔页", pg), ("历史账单页", h)]:
        for bad in ["yearMonth BETWEEN", "LIMIT 9999", "INSERT INTO",
                    "UPDATE records", "deleteById"]:
            if bad in txt: e.append(label + " MUST NOT 越界: " + bad)
    for bad in ["putString(", "putLong(", "SharedPreferences", "LedgerPrefs",
                "BalanceAdjustment", "recordSettlement(", "insert(",
                "updateAccountMeta", "balanceCents =", "数据与备份", "SettingsPages"]:
        if bad in pg: e.append("逐笔页 MUST NOT 落盘/写账/塞进设置页: " + bad)
    # 旧 16 列 CSV 模板与全量 CSV 包口径零改动
    if '"section"' in old or 'CsvCodec.HEADER' in c:
        e.append("MUST NOT 改旧 CsvCodec.HEADER 或复用它")
    if 'val HEADER: List<String> = listOf(' not in old:
        e.append("CsvCodec.HEADER 结构被改")
    if "不含分期计划" not in read(ROOT / "scripts/check_full_csv.py") and \
       "分期计划" in read(MAIN / "backup/csv/FullCsvModels.kt"):
        e.append("全量 CSV 包 MUST NOT 加分期计划表")

    if not gradle_matches():
        e.append("版本号未升 " + EXPECTED_VERSION)
    if e:
        print("check_billing_period_export: FAIL")
        for x in e: print("  FAIL", x)
        print("check_billing_period_export: %d 项失败" % len(e))
        return 1
    print("check_billing_period_export: PASS（纯 JVM 编码器 / BOM 固定表头 / currencyCode 列 / "
          "4 类 section / SAF 入口在逐笔页 / 归期按既有集合 / 恒等式 / 只读不改账 / "
          "单测 / 3 份 delta / 双 workflow / " + EXPECTED_VERSION + "）")
    return 0


if __name__ == "__main__": sys.exit(main())
