#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 148 批：支出 / 结余统一按退款净额的静态契约。

锁结构锚点（对象 / 函数 / 字段 / 调用），不锁整段提示文案。
"""
import sys
from pathlib import Path
from version_contract import gradle_matches

BASE = Path(__file__).resolve().parents[1]
SRC = BASE / "app/src/main/java/com/zwz/offlineledger"


def src(rel):
    return (SRC / rel).read_text(encoding="utf-8")


def main():
    e = []
    net = src("engine/SettlementNet.kt")
    dao = src("data/local/dao/RecordDao.kt")
    repo = src("data/repository/LedgerRepository.kt")
    dvm = src("ui/detail/DetailViewModel.kt")
    svm = src("ui/stats/StatsViewModel.kt")
    screen = src("ui/stats/StatsScreen.kt")
    spec = (BASE / "openspec/specs/reporting-ui/spec.md").read_text(
        encoding="utf-8"
    )

    # ---- 1. 单一真相存在且三个函数语义正确 ----
    for k in ["object SettlementNet", "fun netExpense(", "fun balance(",
              "fun netPoint(", "coerceAtLeast(0L)",
              "incomeCents - grossExpenseCents + settlementCents"]:
        if k not in net:
            e.append("SettlementNet 缺结构锚点：%s" % k)

    # ---- 2. 新增只读聚合，既有口径不动 ----
    for k in ["data class DaySettlementRow", "data class MonthSettlementRow",
              "dailySettlements(", "dailySettlementsForCurrency(",
              "monthlySettlementsForCurrency("]:
        if k not in dao:
            e.append("RecordDao 缺结构锚点：%s" % k)
    if dao.count("type = 'SETTLEMENT' AND excludeFromStats = 0") < 6:
        e.append("SETTLEMENT 聚合未保持 excludeFromStats = 0 口径")

    # ---- 3. Q5：继承排除标记 ----
    if "excludeFromStats = original.excludeFromStats" not in repo:
        e.append("recordSettlement 未继承原支出 excludeFromStats")
    if "excludeFromStats = false," in repo:
        # 允许其它方法仍有该写法，只在 recordSettlement 段内检查
        i = repo.find("suspend fun recordSettlement")
        j = repo.find("private fun validateBudget", i)
        if "excludeFromStats = false," in repo[i:j]:
            e.append("recordSettlement 仍硬编码 excludeFromStats = false")

    # ---- 4. 明细页：毛/退款存储 + 派生 + 日头抵扣 ----
    for k in ["grossExpenseCents", "settlementCents",
              "SettlementNet.netExpense(grossExpenseCents, settlementCents)",
              "SettlementNet.balance(incomeCents, grossExpenseCents, settlementCents)",
              "dailySettlements("]:
        if k not in dvm:
            e.append("DetailViewModel 缺结构锚点：%s" % k)

    # ---- 5. 统计页：净额赋值 + 结余单一出口 + 趋势抵扣 ----
    for k in ["grossExpenseCents", "balanceCents",
              "SettlementNet.netExpense(totalExpense, settleTotal)",
              "SettlementNet.balance(totalIncome, totalExpense, settleTotal)",
              "SettlementNet.netPoint(", "dailySettlementsForCurrency(",
              "monthlySettlementsForCurrency(",
              "averageCents(netTotal, units)"]:
        if k not in svm:
            e.append("StatsViewModel 缺结构锚点：%s" % k)
    if "totalExpenseCents = totalExpense," in svm:
        e.append("统计页仍把毛支出直接赋给 totalExpenseCents")

    # ---- 6. UI：结余读单一出口 + 脚注三数 ----
    if "val balance = state.balanceCents" not in screen:
        e.append("StatsScreen 结余未读 state.balanceCents")
    for k in ['"毛支出 "', '" · 已退 "', '" · 净支出 "']:
        if k not in screen:
            e.append("StatsScreen 脚注缺三数锚点：%s" % k)
    if "val balance = state.totalIncomeCents - state.totalExpenseCents" in screen:
        e.append("StatsScreen 仍自行用毛值算结余")

    # ---- 7. 主 spec 留痕 ----
    for k in ["第 148 批", "退款净额", "SettlementNet"]:
        if k not in spec:
            e.append("reporting-ui 主 spec 缺第 148 批修订：%s" % k)

    # ---- 8. 版本单一真相 + 双 workflow ----
    if not gradle_matches():
        e.append("gradle 版本号与 version_contract 不一致")
    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_settlement_net_display.py" not in (BASE / wf).read_text(
            encoding="utf-8"
        ):
            e.append("workflow 未挂本脚本：" + wf)

    # ---- 9. 纯 JVM 单测存在 ----
    test = (BASE / "app/src/test/java/com/zwz/offlineledger/engine"
            / "SettlementNetTest.kt")
    if not test.is_file() or "crossMonthPureRefundKeepsPositiveCashFlow" \
            not in test.read_text(encoding="utf-8"):
        e.append("SettlementNet 单测缺跨月纯退款场景")

    if e:
        print("check_settlement_net_display: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_settlement_net_display: PASS（净额单一真相 / 两页统一 / "
          "Q5 继承 / 双 workflow）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
