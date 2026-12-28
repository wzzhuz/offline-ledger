#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 170 批：中行流水导入与期初余额自动前移静态契约。

正面锁：纯 JVM 解析器 / 三道自检 / 单事务前移 / 双 workflow / 零改表 / 纯 JVM 单测。
反面锁：起算日混进余额或统计、直接写 balanceCents、生成校准、引 PDF 库或 INTERNET、
        改既有 CSV / 备份格式、密码落盘。
"""
import re
import sys
from pathlib import Path
from version_contract import gradle_matches

BASE = Path(__file__).resolve().parents[1]
MAIN = BASE / "app/src/main/java/com/zwz/offlineledger/"
TEST = BASE / "app/src/test/java/com/zwz/offlineledger/backup/"
WF = BASE / ".github/workflows"


def read(p):
    q = BASE / p
    return q.read_text(encoding="utf-8") if q.is_file() else ""


def repo_method(name):
    """取 Repository 单个写方法体，避免宽泛子串自误报。"""
    s = read("app/src/main/java/com/zwz/offlineledger/data/repository/LedgerRepository.kt")
    m = re.search(r"suspend fun " + name + r"\b", s)
    if not m:
        return ""
    nxt = re.search(r"\n    (?:private )?suspend fun ", s[m.end():])
    return s[m.end(): m.end() + (nxt.start() if nxt else len(s))]


def main():
    e = []
    codec = read("app/src/main/java/com/zwz/offlineledger/backup/csv/BocStatementCodec.kt")
    repo = read("app/src/main/java/com/zwz/offlineledger/data/repository/LedgerRepository.kt")
    adao = read("app/src/main/java/com/zwz/offlineledger/data/local/dao/AccountDao.kt")
    vm = read("app/src/main/java/com/zwz/offlineledger/ui/settings/SettingsViewModel.kt")
    pages = read("app/src/main/java/com/zwz/offlineledger/ui/settings/SettingsPages.kt")
    db = read("app/src/main/java/com/zwz/offlineledger/data/local/AppDatabase.kt")
    mig = read("app/src/main/java/com/zwz/offlineledger/data/local/Migrations.kt")
    gradle = read("app/build.gradle.kts")
    manifest = read("app/src/main/AndroidManifest.xml")
    tests = read("app/src/test/java/com/zwz/offlineledger/backup/BocStatementCodecTest.kt")

    # ---- 正面：解析器 ----
    if "object BocStatementCodec" not in codec or \
       "fun parse(bytes: ByteArray): BocParseResult" not in codec:
        e.append("缺纯 JVM 中行解析器 BocStatementCodec.parse")
    for k in ["余额链不自洽", "借方发生数", "贷方发生数", "行数",
              "openingBeforeFirstCents", "deltaCents", "sourceKeys",
              "newInitialBalanceCents", "人民币", r"\uFEFF"]:
        if k not in codec:
            e.append("解析器缺关键锚点：" + k)
    for bad in ["import android", "import androidx", "PdfRenderer", "PdfBox", "iText"]:
        if bad in codec:
            e.append("解析器 MUST 为纯 JVM 且不读 PDF：" + bad)

    # ---- 正面：单事务写路径 ----
    body = repo_method("importBocStatement")
    if not body:
        e.append("缺 Repository.importBocStatement 写方法")
    for k in ["db.withTransaction", "accountDao.updateInitialBalance",
              "rebuildAllBalancesInternal()", '"BOC"', "withResolvedRoot"]:
        if k not in body:
            e.append("importBocStatement 缺单事务锚点：" + k)
    if "updateInitialBalance(" not in adao or \
       "initialBalanceDate = :initialBalanceDate" not in adao:
        e.append("AccountDao 缺期初 / 起算日专用 UPDATE")
    if "bocDuplicateCount" not in repo:
        e.append("缺重复导入前置检测 bocDuplicateCount")

    # ---- 正面：预览与可取消 ----
    for k in ["readBocPlan", "confirmBocImport", "cancelBocImport",
              "selectBocAccount", "setBocRoot", "toggleBocCandidate",
              "BocImportPlan"]:
        if k not in vm:
            e.append("SettingsViewModel 缺中行导入预览能力：" + k)
    if "val boc: BocImportPlan? = null" not in vm:
        e.append("SettingsState 缺 boc 预览状态")
    for k in ["导入中行流水", "state.boc?.let", "bocImportLauncher",
              "新期初 B₀", "三道自检", "确认导入"]:
        if k not in pages:
            e.append("数据与备份页缺中行导入 UI 锚点：" + k)
    if "起点校验不通过" not in vm:
        e.append("预览 MUST 做第三道起点自检")

    # ---- 正面：零改表 / 版本 / 双 workflow / 单测 ----
    if "version = 22," not in db and "version = 23," not in db or "emptyArray()" not in mig:
        e.append("本批改表：DB 应为 20、Migrations.ALL 仍空")
    if not gradle_matches():
        e.append("gradle 与 version_contract 版本号不一致")
    for wf in ["build.yml", "release.yml"]:
        if "check_boc_import.py" not in (WF / wf).read_text(encoding="utf-8"):
            e.append("workflow 未挂 check_boc_import.py：" + wf)
    if "WRITE_METHODS" not in read("scripts/check_transaction_annotations.py") or \
       "importBocStatement" not in read("scripts/check_transaction_annotations.py"):
        e.append("事务守护 WRITE_METHODS 未登记 importBocStatement")
    for k in ["sample_one_transaction_recomputes_opening", "1088887L",
              "tampered_balance_chain_rejects_whole_batch", "tsv_with_bom",
              "new_initial_balance_keeps_final_balance_unchanged"]:
        if k not in tests:
            e.append("纯 JVM 单测缺中行样例 / 余额链 / TSV 断言：" + k)

    # ---- 反面：起算日不进算法 / 不写缓存 / 不生成校准 ----
    for f in ["engine/LedgerEngine.kt", "data/local/dao/RecordDao.kt",
              "engine/SettlementNet.kt", "engine/CostNet.kt",
              "core/billing/BillingCycle.kt"]:
        if "initialBalanceDate" in read("app/src/main/java/com/zwz/offlineledger/" + f):
            e.append("起算日 MUST NOT 混进余额 / 统计 / 账单周期：" + f)
    if re.search(r"balanceCents\s*=", body):
        e.append("importBocStatement MUST NOT 直接写 balanceCents 缓存")
    if "BalanceAdjustment" in body or "addAdjustment" in body:
        e.append("中行导入 MUST NOT 生成校准记录或虚拟支出")
    if "updateAccountMeta(" in body:
        e.append("期初前移 MUST 走专用 updateInitialBalance，不复用账户编辑表单")

    # ---- 反面：隐私与既有格式零改动 ----
    # Manifest 注释里「当前不声明 android.permission.INTERNET」是合规说明，
    # 只锁真正的 uses-permission 声明，避免把注释判成回归。
    manifest_code = re.sub(r"<!--.*?-->", "", manifest, flags=re.S)
    if 'uses-permission android:name="android.permission.INTERNET"' in manifest_code:
        e.append("MUST NOT 声明 INTERNET")
    for bad in ["pdfbox", "itext", "pdfium", "PdfRenderer"]:
        if bad.lower() in gradle.lower():
            e.append("MUST NOT 引入 PDF 解析依赖：" + bad)
    # 注释里说明「不接收查看密码」是合规的；只锁代码里真的出现 password。
    codec_code = re.sub(r"/\*.*?\*/", "", codec, flags=re.S)
    codec_code = "\n".join(l.split("//")[0] for l in codec_code.splitlines())
    if re.search(r"\bpassword\b", codec_code, re.I) or "SharedPreferences" in codec_code:
        e.append("查看密码 MUST NOT 进解析器 / App，且 MUST NOT 落盘")
    csv = read("app/src/main/java/com/zwz/offlineledger/backup/csv/CsvCodec.kt")
    full = read("app/src/main/java/com/zwz/offlineledger/backup/csv/FullCsvCodec.kt")
    payload = read("app/src/main/java/com/zwz/offlineledger/backup/dto/BackupPayload.kt")
    if '"tags"' not in csv or "val HEADER" not in csv:
        e.append("既有 16 列 CSV 表头被改动")
    if '"initialBalanceDate"' not in full or "initialBalanceDate" not in payload:
        e.append("全量 CSV / 备份 DTO 的起算日往返被改动")
    if "BocStatementCodec" in full or "BOC" in payload:
        e.append("既有备份格式 MUST NOT 混入中行解析语义")

    # ---- 修正 1 / 对齐 A：多页倒序 + 自动配对 + 跨表去重 ----
    for k in ["findAll", "asReversed", "overlapsInitialDate",
              "sumMoneyPages", "sumIntPages", "结息", "稳定反转"]:
        if k not in codec:
            e.append("解析器缺修正 1 锚点：" + k)
    matcher = read("app/src/main/java/com/zwz/offlineledger/backup/csv/BocTransferMatcher.kt")
    if "object BocTransferMatcher" not in matcher or "fun scan(" not in matcher:
        e.append("缺纯 JVM 内部转账配对器 BocTransferMatcher.scan")
    for bad in ["import android", "import androidx", "PdfRenderer"]:
        if bad in matcher:
            e.append("配对器 MUST 为纯 JVM：" + bad)
    for k in ["missingCounterpart", "cardLast4", "tail4", "dayDiff", "strong"]:
        if k not in matcher:
            e.append("配对器缺强命中/单账户边界锚点：" + k)
    rdao = read("app/src/main/java/com/zwz/offlineledger/data/local/dao/RecordDao.kt")
    if "countByImportSourceAnywhere" not in rdao or "UNION ALL" not in rdao:
        e.append("BOC 去重 MUST 跨 records 与 trash（零改表）")
    if "countByImportSourceAnywhere" not in repo:
        e.append("Repository 未使用跨表 BOC 去重")
    if "中行导入只支持 EXPENSE / INCOME" not in repo:
        e.append("导入事务 MUST 仍只写 EXPENSE/INCOME，配对 MUST NOT 混进导入")
    pair_body = repo_method("pairBocTransfers")
    if not pair_body:
        e.append("缺 Repository.pairBocTransfers 单事务写方法")
    for k in ["db.withTransaction", "toTrash(", "deleteById(",
              "rebuildAllBalancesInternal()", "RecordType.TRANSFER"]:
        if k not in pair_body:
            e.append("pairBocTransfers 缺单事务锚点：" + k)
    if "updateInitialBalance" in pair_body or "BalanceAdjustment" in pair_body:
        e.append("配对 MUST NOT 触碰期初 / 起算日 / 生成校准")
    if "pairBocTransfers" not in read("scripts/check_transaction_annotations.py"):
        e.append("事务守护 WRITE_METHODS 未登记 pairBocTransfers")
    for k in ["scanBocTransfers", "confirmBocTransfers", "cancelBocTransfers",
              "toggleBocTransfer", "overlapsInitialDate", "本批区间"]:
        if k not in vm:
            e.append("SettingsViewModel 缺配对入口 / 重叠提示：" + k)
    for k in ["识别内部转账", "缺对手流水", "配对不改期初", "state.bocTransfer?.let"]:
        if k not in pages:
            e.append("数据与备份页缺配对 UI 锚点：" + k)
    matcher_test = read("app/src/test/java/com/zwz/offlineledger/backup/BocTransferMatcherTest.kt")
    for k in ["two_accounts_imported_strong_match_goes_auto",
              "only_one_account_imported_reports_missing_counterpart",
              "conflict_group_and_masked_card_are_manual_only",
              "rescan_after_pairing_is_idempotent"]:
        if k not in matcher_test:
            e.append("配对器单测缺用例：" + k)
    for k in ["two_pages_descending_with_per_page_totals_parses",
              "first_row_jiexi_without_page_totals_uses_word_fallback",
              "overlap_with_initial_date_is_pure_jvm"]:
        if k not in tests:
            e.append("解析修正单测缺用例：" + k)

    # ---- 第 185 批：分类推断（纯 JVM 常量表 / 同序 memo / 逐行落二级 / 汇总可核对） ----
    hints_kt = read("app/src/main/java/com/zwz/offlineledger/backup/csv/BocCategoryHints.kt")
    for k in ["object BocCategoryHints", "data class BocCategoryHint",
              "EXCLUDED_WORDS", "理财收益", "利息", "工资", "报销回款",
              "奖金", "兼职", "fun hint(tradeName: String, memo: String)"]:
        if k not in hints_kt:
            e.append("分类推断常量表缺锚点：" + k)
    for bad in ["import android", "import androidx", "RuleEngine"]:
        if bad in hints_kt:
            e.append("分类推断 MUST 为纯 JVM 常量表：" + bad)
    for k in ["val memos: List<String>", "val hints: List<BocCategoryHint?>",
              "memo = get(iMemo)", "BocCategoryHints.hint(r.tradeName, r.memo)",
              "分类建议："]:
        if k not in codec:
            e.append("codec 缺同序附言 / 分类建议锚点：" + k)
    if 'categoryRoot = if (types[i] == "EXPENSE") "其他" else "其他收入"' in codec:
        e.append("codec MUST NOT 再硬编码「其他 / 其他收入」默认根")
    for k in ["val hitRowIndexes: Set<Int>", "val categorySummary: List<String>",
              "i in next.hitRowIndexes", "categoryNotices +="]:
        if k not in vm:
            e.append("SettingsViewModel 缺命中行 / 汇总 / 不覆盖锚点：" + k)
    if "分类命中汇总（按银行关键词）" not in pages:
        e.append("中行导入预览缺分类命中汇总")
    if "child?.id ?: root.id" not in repo or "第 185 批：关键词建议精确到二级" not in repo:
        e.append("写入层缺二级分类解析与回退")
    for k in ["jiexi_trade_name_hints_wealth_interest", "memo_salary_hints_wage_root",
              "unmatched_and_excluded_rows_keep_no_hint",
              "hint_table_priority_name_before_memo_and_first_rule_wins",
              "memos_are_same_order_as_rows",
              "hinted_rows_are_distinguishable_for_default_root_switch"]:
        if k not in tests:
            e.append("纯 JVM 单测缺分类推断用例：" + k)

    if e:
        print("check_boc_import: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_boc_import: PASS（纯 JVM 解析 / 三道自检 / 单事务前移 / "
          "可预览可取消 / 零改表 / 双 workflow / 隐私与旧格式零回归）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
