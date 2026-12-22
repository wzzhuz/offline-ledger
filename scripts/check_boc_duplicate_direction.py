#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 178 批：中行导入判重口径的静态契约。

防的是 2023-01-05 唯品会 181 元「消费 + POS退货」被静默跳过：
两行账户 / 金额 / 日期 / 备注（渠道）完全相同、方向相反，
四元组判重命中先写入的支出，退款被 skipped，而 B₀ 仍按整份 Δ 前移，
三道自检却全过、没有任何报错。

守四条：
1. importBocStatement MUST 只以 BOC 稳定流水号判幂等，MUST NOT 叠四元组
2. 疑似匹配 DAO MUST 带 type 参数并收支方向一致（补导 / 重导不误报候选）
3. 纯 JVM 单测必须覆盖「同日同额同渠道一进一出」
4. 普通 CSV 导入的 countDuplicate 不受影响（不改通用导入口径）
"""
import pathlib
import sys

from version_contract import gradle_matches

BASE = pathlib.Path(__file__).resolve().parents[1]
REPO = BASE / "app/src/main/java/com/zwz/offlineledger/data/repository/LedgerRepository.kt"
DAO = BASE / "app/src/main/java/com/zwz/offlineledger/data/local/dao/RecordDao.kt"
TEST = BASE / "app/src/test/java/com/zwz/offlineledger/backup/BocStatementCodecTest.kt"
WF = BASE / ".github/workflows"


def method_body(text, name):
    i = text.find("fun " + name + "(")
    if i < 0:
        return None
    j = text.find("{", i)
    depth, k = 0, j
    while k < len(text):
        if text[k] == "{":
            depth += 1
        elif text[k] == "}":
            depth -= 1
            if depth == 0:
                return text[j + 1:k]
        k += 1
    return None


def main():
    e = []
    repo = REPO.read_text(encoding="utf-8")
    dao = DAO.read_text(encoding="utf-8")
    test = TEST.read_text(encoding="utf-8")

    body = method_body(repo, "importBocStatement")
    if body is None:
        e.append("缺 Repository.importBocStatement")
    else:
        if "countByImportSourceAnywhere" not in body:
            e.append("BOC 写入 MUST 以跨表稳定流水号判幂等")
        if "countDuplicate" in body:
            e.append("BOC 写入 MUST NOT 叠四元组判重（会静默跳过同额反向退款）")
        for k in ["updateInitialBalance", "rebuildAllBalancesInternal()"]:
            if k not in body:
                e.append("BOC 写入事务锚点丢失：" + k)
        sig = repo[repo.find("fun importBocStatement"):]
        # 第 195 批：签名新增 finalSettlement 参数注释后略变长，窗口放宽到 1600；
        # 断言本身不变（BOC 写入 MUST 仍是单事务）。
        if "= db.withTransaction {" not in sig[:1600]:
            e.append("BOC 写入 MUST 仍是单事务")

    # 疑似匹配：DAO 签名与 SQL 都带方向
    sig = dao[dao.find("suspend fun importCandidates"):]
    sig = sig[:sig.find("): List<ImportCandidateRow>") + 1]
    if "type: String" not in sig:
        e.append("importCandidates 缺 type 参数")
    sql = dao[dao.find("SELECT id, localDate, amountCents"):dao.find("suspend fun importCandidates")]
    if "AND type = :type" not in sql:
        e.append("疑似匹配 SQL 缺同收支方向条件")
    if "AND type IN ('EXPENSE', 'INCOME')" not in sql:
        e.append("疑似匹配 SQL 的方向白名单 MUST 保留")
    fc = method_body(repo, "findImportCandidates")
    if fc is None or "row.type" not in fc:
        e.append("findImportCandidates MUST 把 row.type 传给 DAO")

    # 普通 CSV 导入口径不动
    ir = method_body(repo, "importRecords")
    if ir is None or "countDuplicate" not in ir:
        e.append("普通 CSV 导入的 countDuplicate 不应被改动")

    # 纯 JVM 单测覆盖
    if "same_day_same_amount_same_channel_expense_and_refund_keep_distinct_keys" not in test:
        e.append("缺同日同额同渠道一进一出单测")
    if 'assertTrue(res.ok,' in test:
        e.append("JUnit4 assertTrue MUST 为 (String message, boolean condition)，参数写反会编译失败")
    for k in ['assertEquals(2, s.sourceKeys.toSet().size)',
              'assertEquals(listOf("EXPENSE", "INCOME")',
              'assertEquals(4749337L, s.openingBeforeFirstCents)',
              'assertEquals(0L, s.deltaCents)']:
        if k not in test:
            e.append("单测缺方向 / 流水号唯一性断言：" + k)

    for wf in ["build.yml", "release.yml"]:
        if "check_boc_duplicate_direction.py" not in (WF / wf).read_text(encoding="utf-8"):
            e.append("workflow 未挂 check_boc_duplicate_direction.py：" + wf)
    if not gradle_matches():
        e.append("gradle 与 version_contract 版本号不一致")

    if e:
        print("check_boc_duplicate_direction: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_boc_duplicate_direction: PASS（BOC 只认流水号 / 疑似匹配同方向 / "
          "单测覆盖 / 通用 CSV 口径不动）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
