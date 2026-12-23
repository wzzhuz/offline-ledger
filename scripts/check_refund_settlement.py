#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 147 批：退款到账账户可改 + 原支出详情页逐笔退款记录的静态契约。

锁的是结构锚点（函数签名 / SQL / 组件调用 / state 名），
不锁整段提示文案，避免第 131 批那种「改一句文案 → 脚本假红」。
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
    repo = src("data/repository/LedgerRepository.kt")
    dao = src("data/local/dao/RecordDao.kt")
    vm = src("ui/detail/DetailViewModel.kt")
    screen = src("ui/detail/RecordDetailHost.kt")
    page = src("ui/detail/RecordDetailPage.kt")
    spec = (BASE / "openspec/specs/ledger-transactions/spec.md").read_text(
        encoding="utf-8"
    )

    # ---- 1. Repository：到账账户可传入、事务内币种校验、旧写死不得回来 ----
    for k in ["toAccountId: Long? = null",
              "targetAccountId = toAccountId ?: original.fromAccountId",
              "toAccountId = targetAccountId",
              "targetAccount.currencyCode != original.currencyCode"]:
        if k not in repo:
            e.append("recordSettlement 缺结构锚点：%s" % k)
    if "toAccountId = original.fromAccountId" in repo:
        e.append("recordSettlement 退回到账账户写死（旧契约回归）")

    # ---- 2. DAO：按 linkedRecordId 列明细 ----
    for k in ["data class SettlementLinkRow", "settlementLinksFor(originalId: Long)",
              "g.kind = 'SETTLEMENT_ORIGINAL'", "a.cardLast4 AS toAccountLast4"]:
        if k not in dao:
            e.append("RecordDao 缺结构锚点：%s" % k)

    # ---- 3. ViewModel：单一组装出口 + settle 带到账账户 ----
    for k in ["data class SettlementSummary", "suspend fun settlementSummary(id: Long)",
              "recordDao.settlementLinksFor(id)",
              # 第 157 批：settle 改为多行签名以接出 atEpochMilli，
              # MUST NOT 再锁单行字面串（会自误报）。
              "suspend fun settle(", "toAccountId: Long? = null",
              "atEpochMilli: Long = System.currentTimeMillis()"]:
        if k not in vm:
            e.append("DetailViewModel 缺结构锚点：%s" % k)

    # ---- 4. DetailScreen：到账账户 state / 唯一账户选择器 / 摘要传参 ----
    for k in ["settleToAccountId", "showSettleAccountPicker",
              "AccountSelectDialog(", '"到账账户："',
              "vm.settlementSummary(target.id)",
              "settlementSummary = settlementSummary",
              "vm.settle(\n                            settleTarget.id, cents, settleToAccountId, settleTimestamp\n                        )"]:
        if k not in screen:
            e.append("DetailScreen 缺结构锚点：%s" % k)
    # 模态壳不嵌套：两个分支互斥
    if "!showSettleAccountPicker" not in screen:
        e.append("退款 AlertDialog 未与账户选择器互斥")

    # ---- 5. 详情页：逐笔 + 累计 + 剩余 ----
    for k in ['"退款记录"', '"已退累计"', '"剩余可报"',
              "settlementSummary: SettlementSummary?"]:
        if k not in page:
            e.append("RecordDetailPage 缺结构锚点：%s" % k)

    # ---- 6. 主 spec 契约 ----
    for k in ["退款到账账户", "逐笔展示关联退款", "第 147 批修订"]:
        if k not in spec:
            e.append("ledger-transactions 主 spec 缺契约：%s" % k)

    # ---- 7. 版本单一真相 + 双 workflow ----
    if not gradle_matches():
        e.append("gradle 版本号与 version_contract 不一致")
    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_refund_settlement.py" not in (BASE / wf).read_text(
            encoding="utf-8"
        ):
            e.append("workflow 未挂本脚本：" + wf)

    if e:
        print("check_refund_settlement: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_refund_settlement: PASS（到账账户 / 币种校验 / 关联退款视图 / 双 workflow）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
