#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 149 批：本金回收（两条银行对齐流水 + 净结果统计）静态契约。

锁结构锚点与边界语义，不锁整段中文展示文案；特别注意本批边界是
「到账 < 成本放行」，MUST NOT 把旧版 require(income >= cost) 锁成契约。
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
    ent = src("data/local/entity/RecordEntity.kt")
    trash = src("data/local/entity/TrashEntryEntity.kt")
    dto = src("backup/dto/BackupPayload.kt")
    mappers = src("data/local/LedgerMappers.kt")
    codec = src("backup/csv/FullCsvCodec.kt")
    planner = src("backup/csv/FullCsvPlanner.kt")
    repo = src("data/repository/LedgerRepository.kt")
    dao = src("data/local/dao/RecordDao.kt")
    net = src("engine/CostNet.kt")
    dvm = src("ui/detail/DetailViewModel.kt")
    svm = src("ui/stats/StatsViewModel.kt")
    facts = src("core/AppFacts.kt")
    app = src("ui/LedgerApp.kt")

    cols = ["costCents", "costRecordId", "costCategoryId", "costRootCategoryId"]
    for label, text in [("RecordEntity", ent), ("TrashEntryEntity", trash),
                        ("BackupPayload", dto), ("LedgerMappers", mappers),
                        ("FullCsvPlanner", planner)]:
        for c in cols:
            if c not in text:
                e.append("%s 缺列：%s" % (label, c))
    for c in ["costCents", "costRowKey", "costCategoryKey", "costRootKey"]:
        if c not in codec:
            e.append("全量 CSV 表头缺列：" + c)
    for c in ["costCents", "costRowKey", "costCategoryKey", "costRootKey"]:
        if c not in planner:
            e.append("全量 CSV Planner 缺列：" + c)

    # 写方法：单事务、两条流水、不生成 SETTLEMENT、不锁旧边界
    m = repo.find("suspend fun insertNetIncomeWithCost")
    if m < 0:
        e.append("Repository 缺 insertNetIncomeWithCost")
    else:
        seg = repo[m:m + 4200]
        if "db.withTransaction" not in seg:
            e.append("写方法未包在 db.withTransaction 内")
        if "rebuildAllBalancesInternal()" not in seg:
            e.append("写方法末尾未重算余额")
        if "RecordType.SETTLEMENT" in seg:
            e.append("写方法 MUST NOT 生成 SETTLEMENT 第三条流水")
        if "require(incomeCents >= costCents)" in seg or "到账需不小于成本" in seg:
            e.append("写方法 MUST NOT 拒绝到账 < 成本（本批边界已放行净亏损）")
        if "RecordType.EXPENSE" not in seg or "RecordType.INCOME" not in seg:
            e.append("写方法 MUST 写入恰好 支出 + 收入 两条流水")
        if "excludeFromStats = true" not in seg:
            e.append("成本支出 MUST 沿用不计入收支")

    # CostNet 单一真相
    for k in ["object CostNet", "fun netIncome(", "fun netExpense(",
              "fun incomeDisplay(", "fun expenseDisplay(", "fun balance("]:
        if k not in net:
            e.append("CostNet 缺结构锚点：" + k)
    for label, text in [("DetailViewModel", dvm), ("StatsViewModel", svm)]:
        if "CostNet." not in text:
            e.append(label + " 未接 CostNet 净结果出口")

    # DAO 只读聚合
    for k in ["costTotalsForCurrency(", "costTotalsInRange("]:
        if k not in dao:
            e.append("RecordDao 缺成本只读聚合：" + k)

    # 入口与关于页
    if '"本金回收怎么记" to' not in facts:
        e.append("AppFacts 缺本金回收举例")
    if 'composable("cost-recovery")' not in app:
        e.append("NavHost 未接 cost-recovery 路由")

    # 单测 / 版本 / 双 workflow / 主 spec 留痕
    test = BASE / "app/src/test/java/com/zwz/offlineledger/engine/CostNetTest.kt"
    if not test.is_file() or "gives net expense 5" not in test.read_text(encoding="utf-8"):
        e.append("CostNetTest 缺净亏损场景")
    if not gradle_matches():
        e.append("gradle 版本号与 version_contract 不一致")
    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_cost_recovery.py" not in (BASE / wf).read_text(encoding="utf-8"):
            e.append("workflow 未挂本脚本：" + wf)
    for mod in ["ledger-transactions", "money-precision", "category-stats",
                "reporting-ui", "backup-restore", "build-and-ci"]:
        p = BASE / ("openspec/specs/" + mod + "/spec.md")
        if not p.is_file() or "第 149 批" not in p.read_text(encoding="utf-8"):
            e.append("主 spec 缺第 149 批留痕：" + mod)

    if e:
        print("check_cost_recovery: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_cost_recovery: PASS（两条流水 / 净收入·零·净亏损 / 字段全链路 / 双 workflow）")
    return 0

if __name__ == "__main__":
    sys.exit(main())
