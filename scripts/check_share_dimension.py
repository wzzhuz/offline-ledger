#!/usr/bin/env python3
"""第 161 批：分类占比卡收支维度切换的静态契约。

正面锁：单枚 chip / 默认支出 / 收入侧独立聚合与两套合计 / 下钻单类型 /
金额语义色 / 双 workflow 挂载。
反面主动拦：旧「分类管理 ›」短跳转、收入切片复用支出查询、
收入侧减 SETTLEMENT、下钻仍 IN 两种 type、蓝底双 Tab / 下拉框、
改动既有 6 条收支聚合 SQL。
"""
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "app/src/main/java/com/zwz/offlineledger"
TEST = ROOT / "app/src/test/java/com/zwz/offlineledger"
WF = ROOT / ".github/workflows"


def C(rel, base=SRC):
    p = base / rel
    return p.read_text(encoding="utf-8") if p.is_file() else ""


def main():
    e = []
    stats = C("ui/stats/StatsScreen.kt")
    vm = C("ui/stats/StatsViewModel.kt")
    dao = C("data/local/dao/RecordDao.kt")
    donut = C("ui/charts/DonutChart.kt")
    ledger = C("ui/LedgerApp.kt")
    dim = C("ui/stats/ShareDimension.kt")
    policy = C("engine/ShareSlicePolicy.kt")

    # 1. 枚举与纯 JVM 护栏
    for k in ["enum class ShareDimension", 'EXPENSE("EXPENSE")', 'INCOME("INCOME")',
              "val toggled", "ShareDimension.EXPENSE"]:
        if k not in dim and k not in vm:
            e.append("ShareDimension 枚举缺: " + k)
    for k in ["object ShareSlicePolicy", "data class IncomeCostRow",
              "fun incomeDeductions(", "fun incomeTotal(", "CostNet.incomeDisplay",
              "INCOME 自身分类"]:
        if k not in policy:
            e.append("ShareSlicePolicy 缺: " + k)
    if "import androidx." in policy or "import androidx." in dim:
        e.append("维度枚举与抵扣护栏 MUST 纯 JVM，不得依赖 Android / Room")

    # 2. 默认支出 + 单枚 chip + 两套切片按维度取
    for k in ['"支出 ⇌"', '"收入 ⇌"', "ShareDimension.INCOME",
              "state.shareDimension.toggled", "incomeRootSlices",
              "incomeChildSlices", "incomeTotalsCheck",
              'if (isIncome) "净收入" else "净支出"',
              "if (isIncome) LedgerColors.IncomeGreen else LedgerColors.ExpenseRed"]:
        if k not in stats:
            e.append("StatsScreen 缺第 161 批要素: " + k)
    if stats.count('"支出 ⇌"') != 1 or stats.count('"收入 ⇌"') != 1:
        e.append("右上角 MUST 是单枚 chip 的两种文案，各恰好 1 处")
    for k in ["shareDimension: ShareDimension = ShareDimension.EXPENSE",
              "fun setShareDimension(", "incomeRootSlices = incomeRoots",
              "incomeChildSlices = incomeChildren",
              "ChartData.checkTotals(incomeRoots, incomeChildren, incomeCheckTotal)",
              "ShareSlicePolicy.incomeDeductions", "shareDimension.type"]:
        if k not in vm:
            e.append("StatsViewModel 缺第 161 批要素: " + k)
    # 切换维度 MUST NOT 重置其它查看态（只 copy 维度 + 关下钻）。
    seg = vm.split("fun setShareDimension(", 1)[-1].split("fun ", 1)[0]
    for k in ["shareDimension = dimension", "drillTarget = DrillTarget.None"]:
        if k not in seg:
            e.append("setShareDimension 缺: " + k)
    for k in ["sliceLevel =", "currencyCode =", "yearMonth =", "mode =", "trendMetric ="]:
        if k in seg:
            e.append("setShareDimension MUST NOT 重置查看态: " + k)

    # 3. 收入侧 5 条独立只读聚合（条件与支出侧同构）
    for k in ["incomeByRootForCurrency", "incomeByCategoryForCurrency",
              "incomeRootTotalsForCurrency", "incomeCategoryTotalsForCurrency",
              "incomeCostByCategoryForCurrency", "data class IncomeCostCategoryRow",
              "SUM(costCents) AS costCents"]:
        if k not in dao:
            e.append("RecordDao 缺第 161 批收入聚合: " + k)
    for fn in ["incomeByRootForCurrency", "incomeByCategoryForCurrency",
               "incomeRootTotalsForCurrency", "incomeCategoryTotalsForCurrency"]:
        i = dao.find("fun " + fn)
        if i < 0:
            e.append("缺收入查询 " + fn); continue
        q = dao[dao.rfind("@Query", 0, i):i]
        for needle in ["type = 'INCOME'", "excludeFromStats = 0",
                       "currencyCode = :currencyCode", "ORDER BY totalCents DESC"]:
            if needle not in q:
                e.append("收入查询 %s 缺 %s" % (fn, needle))
    # 收入侧抵扣查询按 INCOME 自身分类，MUST NOT 按 costCategoryId 分组。
    i = dao.find("fun incomeCostByCategoryForCurrency")
    q = dao[dao.rfind("@Query", 0, i):i] if i >= 0 else ""
    if "GROUP BY categoryId, rootCategoryId" not in q or "costCategoryId" in q:
        e.append("收入侧抵扣 MUST 按 INCOME 自身分类分组，MUST NOT 用成本分类")
    if "type = 'INCOME'" not in q or "costCents IS NOT NULL" not in q:
        e.append("收入侧抵扣查询缺单类型 / 非空成本条件")

    # 4. 下钻按维度单类型收口
    for fn in ["drillDownRowsForCurrency", "drillDownRowsForRootCurrency"]:
        i = dao.find("fun " + fn)
        qq = dao[dao.rfind("@Query", 0, i):i] if i >= 0 else ""
        if "r.type = :typeFilter" not in qq:
            e.append("下钻 %s 缺 typeFilter" % fn)
        if "IN ('EXPENSE','INCOME')" in qq:
            e.append("下钻 %s 仍 IN 两种 type" % fn)
        if "LIMIT :limit" not in qq or "excludeFromStats = 0" not in qq:
            e.append("下钻 %s 丢 LIMIT / 唯一口径" % fn)
        if "OFFSET :offset" not in qq:
            e.append("下钻 %s 缺 OFFSET（第 168 批分页）" % fn)
    if "typeFilter: String" not in dao:
        e.append("下钻 DAO 缺 typeFilter 形参")
    for k in ["s.shareDimension.type"]:
        if k not in vm:
            e.append("ViewModel 未把维度传给下钻")

    # 5. 图表金额语义色（传参，不硬编码）
    if "amountColor: Color = LedgerColors.ExpenseRed" not in donut:
        e.append("DonutChart 缺 amountColor 参数（默认红）")
    if "color = amountColor" not in donut:
        e.append("DonutChart 图例金额未用 amountColor")
    if "color = LedgerColors.ExpenseRed" in donut:
        e.append("DonutChart 图例金额仍硬编码红")

    # 6. 反面：旧短跳转 / 参数 / 蓝底双 Tab / 下拉框 / 假切换
    for k in ["分类管理 ›", "onOpenCategories", 'centerLabel = "净支出"',
              'centerLabel = "净收入"', "totalCents = state.netExpenseCents"]:
        if k in stats:
            e.append("StatsScreen 残留旧口径: " + k)
    if "onOpenCategories" in ledger:
        e.append("LedgerApp 仍传 onOpenCategories")
    share_body = stats.split("private fun CategoryShareCard(", 1)[-1].split("/* ③", 1)[0]
    for k in ["DropdownMenu(", "TabRow(", "StatsHeader(", "FilterChip("]:
        if k in share_body:
            e.append("分类占比卡仍用下拉框 / Tab / FilterChip 做维度切换: " + k)
    if "incomeRootSlices = roots" in vm or "incomeChildSlices = children" in vm:
        e.append("收入切片 MUST NOT 复用支出切片")
    if "settleRoot" in vm.split("val incomeDeductRoot", 1)[-1].split("val incomeCheck", 1)[0]:
        e.append("收入侧 MUST NOT 减 SETTLEMENT 抵扣")
    # 既有 6 条收支聚合 SQL MUST 零改动。
    legacy = {
        "totalExpenseForCurrency": "EXPENSE", "totalIncomeForCurrency": "INCOME",
        "expenseByRootForCurrency": "EXPENSE", "expenseByCategoryForCurrency": "EXPENSE",
        "rootTotalsForCurrency": "EXPENSE", "categoryTotalsForCurrency": "EXPENSE",
    }
    for fn, typ in legacy.items():
        i = dao.find("fun " + fn)
        qq = dao[dao.rfind("@Query", 0, i):i] if i >= 0 else ""
        if "type = '" + typ + "'" not in qq or "excludeFromStats = 0" not in qq:
            e.append("既有收支聚合 SQL 被改动: " + fn)

    # 7. 单测与双 workflow
    t = C("engine/ShareSlicePolicyTest.kt", TEST)
    for k in ["dimension defaults to expense and toggles both ways",
              "deduction is grouped by income own category not cost category",
              "income slices are clamped at zero and never negative",
              "two dimensions keep independent totals checks",
              "null category keys fall into the unclassified bucket"]:
        if k not in t:
            e.append("单测缺场景: " + k)
    for w in ["build.yml", "release.yml"]:
        if "python3 scripts/check_share_dimension.py" not in (WF / w).read_text(encoding="utf-8"):
            e.append("workflow 未挂 check_share_dimension.py: " + w)

    if e:
        for x in e:
            print("  FAIL", x)
        print("check_share_dimension: %d 项失败" % len(e))
        return 1
    print("check_share_dimension: PASS（单枚 chip / 默认支出 / 收入侧独立聚合 / "
          "下钻单类型 / 语义色 / 双 workflow）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
