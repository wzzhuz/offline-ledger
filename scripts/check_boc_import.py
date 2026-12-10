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
    if "version = 17," not in db or "emptyArray()" not in mig:
        e.append("本批零改表：DB 仍 17、Migrations.ALL 仍空")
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
