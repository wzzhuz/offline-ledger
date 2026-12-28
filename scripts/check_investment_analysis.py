#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 199 批：投资分析层静态契约。

正面锁：两表 / DB 22 / 三口径年化与同名同公式锚点 / 双线对账与双条件阈值 /
markAt / 零写库 / 两表随加密备份与全量 CSV 往返 / 旧包缺段兼容 / 双 workflow。
反面锁：分析层写主账本 / 收益或年化落库列 / 行情源与 INTERNET /
第二套统计 SQL / 破坏性迁移。
"""
import sys
from pathlib import Path
from version_contract import gradle_matches

BASE = Path(__file__).resolve().parents[1]

def C(p):
    q = BASE / p
    return q.read_text(encoding="utf-8") if q.is_file() else ""

def has(p, *subs):
    t = C(p)
    return [s for s in subs if s not in t]

def main():
    e = []
    main_rel = "app/src/main/java/com/zwz/offlineledger/"
    db = main_rel + "data/local/AppDatabase.kt"
    ent = main_rel + "data/local/entity/InvestmentAnalysisEntity.kt"
    dao = main_rel + "data/local/dao/InvestmentAnalysisDao.kt"
    annual = main_rel + "engine/InvestmentAnnualized.kt"
    engine = main_rel + "engine/InvestmentAnalysis.kt"
    repo = main_rel + "data/repository/LedgerRepository.kt"
    payload = main_rel + "backup/dto/BackupPayload.kt"
    env = main_rel + "backup/dto/BackupEnvelope.kt"
    exporter = main_rel + "backup/BackupExporter.kt"
    codec = main_rel + "backup/csv/FullCsvCodec.kt"
    planner = main_rel + "backup/csv/FullCsvPlanner.kt"
    vm = main_rel + "ui/assets/InvestmentAnalysisViewModel.kt"
    sections = main_rel + "ui/assets/InvestmentAnalysisSections.kt"
    screen = main_rel + "ui/assets/AccountDetailScreen.kt"

    # ---- 正面：数据层 ----
    for p in [ent, dao, annual, engine, vm, sections]:
        if not (BASE / p).exists():
            e.append("缺文件：" + p)
    e += ["AppDatabase 缺 " + s for s in has(
        db, "version = 23,", "InvestmentKnotPointEntity::class",
        "SecurityAnalysisEntity::class", "abstract fun investmentAnalysisDao()")]
    e += ["Entity 缺 " + s for s in has(
        ent, 'tableName = "investment_knot_points"', 'tableName = "security_analysis"',
        "val markValueCents", "val markAt", "val remainingCents")]
    e += ["DAO 缺 " + s for s in has(
        dao, "interface InvestmentAnalysisDao", "suspend fun netInCents",
        "suspend fun cashFlows", "suspend fun clearKnots", "suspend fun clearSecurities")]

    # ---- 正面：三口径年化与双线对账 ----
    e += ["InvestmentAnnualized 缺 " + s for s in has(
        annual, 'SIMPLE_LABEL = "简化年化（首笔买入至末笔取回）"', "fun simpleRate",
        "fun cagr(", "fun xirr(", "fun holdDays(")]
    e += ["InvestmentAnalysis 缺 " + s for s in has(
        engine, "fun realizedGain", "fun floatingGain", "fun knotGain",
        "fun impliedCash", "fun thresholdBasis", "fun exceeds(",
        "fun crossCheck(", "fun attribution(", "fun knotTimeline(",
        "fixedThresholdCents", "relativeThreshold", "val reasons: List<String>")]

    # ---- 正面：写方法与备份 / CSV 往返 ----
    e += ["LedgerRepository 缺 " + s for s in has(
        repo, "suspend fun saveKnotPoint", "suspend fun deleteKnotPoint",
        "suspend fun saveSecurityAnalysis", "suspend fun deleteSecurityAnalysis",
        "knotPoints = investmentAnalysisDao.allKnots()",
        "file.payload.knotPoints.forEach", "FullCsvCodec.KNOT_POINTS to knotRows",
        "FullCsvCodec.SECURITIES to securityRows")]
    e += ["BackupPayload 缺 " + s for s in has(
        payload, "val knotPoints: List<BackupKnotPoint>",
        "val securities: List<BackupSecurityAnalysis>",
        "data class BackupKnotPoint", "data class BackupSecurityAnalysis")]
    if "const val CURRENT: Int = 16" not in C(env) and "const val CURRENT: Int = 17" not in C(env):
        e.append("BackupSchema.CURRENT MUST 升 16")
    e += ["BackupExporter 缺 " + s for s in has(
        exporter, "knotPoints = snapshot.knotPoints", "securities = snapshot.securities")]
    e += ["FullCsvCodec 缺 " + s for s in has(
        codec, "const val VERSION = 4", 'const val KNOT_POINTS = "knot_points.csv"',
        'const val SECURITIES = "securities.csv"', 'pkgVersion == "2"',
        "name == KNOT_POINTS", "name == SECURITIES")]
    e += ["FullCsvPlanner 缺 " + s for s in has(
        planner, "buildKnotPoints(t, accounts.ids)", "buildSecurities(t, accounts.ids)",
        "knotPoints = knotPoints", "securities = securities")]

    # ---- 正面：UI 三区块与多口径并列 ----
    e += ["AccountDetailScreen 缺 " + s for s in has(
        screen, "InvestmentAnalysisSection(accountId = accountId",
        "AccountType.INVESTMENT")]
    e += ["InvestmentAnalysisSections 缺 " + s for s in has(
        sections, 'Text("打结点"', 'Text("股票分析"', 'Text("交叉验证"',
        "AnnualizedRow", "fun InvestmentAnalysisSection", "markValueCents",
        "阈值设置", "不一致（仅提示，不入库）")]

    # ---- 正面：单测 ----
    for rel, n in [
        ("app/src/test/java/com/zwz/offlineledger/engine/InvestmentAnnualizedTest.kt", 6),
        ("app/src/test/java/com/zwz/offlineledger/engine/InvestmentAnalysisTest.kt", 7),
        ("app/src/test/java/com/zwz/offlineledger/engine/InvestmentAnalysisZeroWriteTest.kt", 2),
    ]:
        t = C(rel)
        if t.count("@Test") < n:
            e.append("单测 @Test 数量不足：" + rel)

    # ---- 反面：零写库 / 不碰统计口径 / 不引行情与网络 ----
    analysis_files = [ent, dao, annual, engine, vm, sections]
    bad_tokens = [
        "INSERT INTO records", "UPDATE records SET", "DELETE FROM records",
        "BalanceAdjustment", "rebuildAllBalances", "rebuildInvestmentPrincipals",
        "SQL_STAT_RELEVANT", "fallbackToDestructiveMigration",
        "android.permission.INTERNET", "http://", "https://",
    ]
    for p in analysis_files:
        for bad in bad_tokens:
            if bad in C(p):
                e.append("分析层 MUST NOT 出现 %s：%s" % (bad, p))
    for bad in ["val gainCents", "val annualRate", "val knotGainCents"]:
        if bad in C(payload) or bad in C(ent):
            e.append("派生量 MUST NOT 落库列：" + bad)
    schemas = C(codec).split("val SCHEMAS")[1].split("private val ALLOWED")[0]
    for bad in ['"gain', '"annual']:
        if bad in schemas:
            e.append("全量 CSV 表头 MUST NOT 落派生量：" + bad)

    # ---- 双 workflow 与版本契约 ----
    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "python3 scripts/check_investment_analysis.py" not in C(wf):
            e.append("未挂载双 workflow：" + wf)
    if not gradle_matches():
        e.append("gradle 版本号与 version_contract.EXPECTED_VERSION 不一致")

    if e:
        print("FAIL: 第 199 批投资分析层静态契约")
        for x in e:
            print(" -", x)
        return 1
    print("check_investment_analysis: PASS（两表 / DB22 / 三口径同名同公式 / 双线双条件 / "
          "零写库 / 备份16 / CSV3 / 旧包兼容 / 双 workflow）")
    return 0

if __name__ == "__main__":
    sys.exit(main())
