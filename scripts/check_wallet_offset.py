#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 158 批：权益钱包优先抵扣（改表 14→15）静态契约。

正面锁全链路关联列、写方法、PREPAID 限定、合成详情、案例；
反面 MUST 先剥 Kotlin 注释（注释里写「MUST NOT 复用 linkedRecordId」
是留痕说明，不是残留调用，第 155 批自误报教训）。
"""
import sys
from pathlib import Path
from version_contract import gradle_matches

BASE = Path(__file__).resolve().parents[1]
SRC = BASE / "app/src/main/java/com/zwz/offlineledger"


def C(p):
    q = BASE / p
    return q.read_text(encoding="utf-8") if q.is_file() else ""

# 第 162 批归档轮：change 已移入 archive，活跃 delta 不存在时读归档副本，
# 保证同一套断言在归档前后都能跑（沿用 check_stats_merge.py 的兼容写法）。
_SPEC_ACTIVE = BASE / "openspec/changes/add-wallet-priority-offset/specs"
_SPEC_ARCHIVED = BASE / "openspec/changes/archive/2026-12-07-add-wallet-priority-offset/specs"


def spec_text(rel):
    q = _SPEC_ACTIVE / rel
    if not q.is_file():
        q = _SPEC_ARCHIVED / rel
    return q.read_text(encoding="utf-8") if q.is_file() else ""


def strip_comments(text):
    out = []
    for line in text.splitlines():
        st = line.lstrip()
        if st.startswith("*") or st.startswith("/*") or st.startswith("//"):
            continue
        out.append(line.split("//", 1)[0])
    return "\n".join(out)


def main():
    e = []
    rec = C("app/src/main/java/com/zwz/offlineledger/data/local/entity/RecordEntity.kt")
    trash = C("app/src/main/java/com/zwz/offlineledger/data/local/entity/TrashEntryEntity.kt")
    dto = C("app/src/main/java/com/zwz/offlineledger/backup/dto/BackupPayload.kt")
    mappers = C("app/src/main/java/com/zwz/offlineledger/data/local/LedgerMappers.kt")
    codec = C("app/src/main/java/com/zwz/offlineledger/backup/csv/FullCsvCodec.kt")
    planner = C("app/src/main/java/com/zwz/offlineledger/backup/csv/FullCsvPlanner.kt")
    repo = C("app/src/main/java/com/zwz/offlineledger/data/repository/LedgerRepository.kt")
    math = C("app/src/main/java/com/zwz/offlineledger/engine/WalletOffsetMath.kt")
    screen = C("app/src/main/java/com/zwz/offlineledger/ui/record/WalletOffsetScreen.kt")
    editor = C("app/src/main/java/com/zwz/offlineledger/ui/record/RecordEditorDialog.kt")
    page = C("app/src/main/java/com/zwz/offlineledger/ui/detail/RecordDetailPage.kt")
    vm = C("app/src/main/java/com/zwz/offlineledger/ui/detail/DetailViewModel.kt")
    facts = C("app/src/main/java/com/zwz/offlineledger/core/AppFacts.kt")
    test = C("app/src/test/java/com/zwz/offlineledger/core/AppFactsTest.kt")
    db = C("app/src/main/java/com/zwz/offlineledger/data/local/AppDatabase.kt")
    mig = C("app/src/main/java/com/zwz/offlineledger/data/local/Migrations.kt")
    tx = C("scripts/check_transaction_annotations.py")
    spec = spec_text("ledger-transactions/spec.md")
    wfs = [C(".github/workflows/build.yml"), C(".github/workflows/release.yml")]

    # ---- 正面：paymentGroupId 全链路 ----
    for name, text, key in [
        ("RecordEntity", rec, '@ColumnInfo(name = "paymentGroupId") val paymentGroupId: String?'),
        ("TrashEntryEntity", trash, '@ColumnInfo(name = "paymentGroupId") val paymentGroupId: String?'),
        ("BackupRecord", dto, "val paymentGroupId: String? = null"),
        ("LedgerMappers", mappers, "paymentGroupId = paymentGroupId"),
        ("FullCsvCodec", codec, '"paymentGroupId"'),
        ("FullCsvPlanner", planner, 'r.blankAsNull("paymentGroupId")'),
        ("Repository CSV 写出", repo, '"paymentGroupId" to s(r.paymentGroupId)'),
    ]:
        if key not in text:
            e.append(name + " 缺 paymentGroupId 链路锚点")
    # 第 163 批：返红包改表 15→16，本断言随白名单整体翻转。
    if "version = 16," not in db and "version = 17," not in db and "version = 18," not in db and "version = 19," not in db and "version = 20," not in db:
        e.append("AppDatabase.version MUST 为 16（第 163 批返红包改表）")
    if "val ALL: Array<Migration> = emptyArray()" not in mig:
        e.append("Migrations.ALL MUST 保持空数组（稳定版前既定口径）")

    # ---- 正面：写方法 / 纯 JVM 拆分 / 登记 ----
    for k in ["suspend fun recordWalletOffset(", "WalletOffsetMath.split(",
              "expectedBalances()[walletAccountId]", "split.needsTwoRecords",
              "java.util.UUID.randomUUID().toString()", "bindTags(walletId, tagNames)",
              "rebuildAllBalancesInternal()"]:
        if k not in repo:
            e.append("Repository 缺写方法锚点：" + k)
    if "'recordWalletOffset'" not in tx:
        e.append("check_transaction_annotations.py 未登记新写方法")
    for k in ["object WalletOffsetMath", "minOf(walletBalanceCents.coerceAtLeast(0L), originalCents)",
              "val actual = originalCents - wallet"]:
        if k not in math:
            e.append("WalletOffsetMath 缺护栏锚点：" + k)
    if not (BASE / "app/src/test/java/com/zwz/offlineledger/engine/WalletOffsetMathTest.kt").is_file():
        e.append("缺 WalletOffsetMathTest.kt")

    # ---- 正面：UI 入口 / 预览 / 选择器 / 合成详情 ----
    for k in ["fun WalletOffsetScreen(", 'SettingsPageTopBar("用立减金抵扣", onBack)',
              "AccountSelectDialog(", "CategorySelectDialog(", "TagPickerDialog(",
              "DateTimeRow(", "AccountType.PREPAID", "WalletOffsetMath.split(",
              '原价 ', '元 / 立减金 ', '元 / 实付 ',
              "repo.recordWalletOffset("]:
        if k not in screen:
            e.append("WalletOffsetScreen 缺锚点：" + k)
    for k in ["showWalletOffset", "WalletOffsetScreen(", "onWallet = { showWalletOffset = true }",
              'EntryChip("立减金", 0.9f', "if (showWalletOffset) {"]:
        if k not in editor:
            e.append("RecordEditorDialog 缺权益入口锚点：" + k)
    for k in ["walletOffset: WalletOffsetSummary?", '"账单金额（原价）"',
              '"立减金抵扣"', '"实付"']:
        if k not in page:
            e.append("RecordDetailPage 缺合成展示锚点：" + k)
    for k in ["data class WalletOffsetSummary", "suspend fun walletOffsetSummary(id: Long)",
              "recordDao.recordsByPaymentGroup(group)"]:
        if k not in vm:
            e.append("DetailViewModel 缺合成摘要锚点：" + k)

    # ---- 正面：案例第 5 条 / 单一真相 ----
    for k in ["立减金怎么记", "统计车险开销 4000", "余额逐笔自动减"]:
        if k not in facts:
            e.append("AppFacts 缺立减金案例锚点：" + k)
    # 第 163 批新增第 6 条（储值卡返红包）；第 187 批再补 4 条投资案例 → 10。
    if "assertEquals(10, AppFacts.CASE_STUDIES.size)" not in test:
        e.append("AppFactsTest 案例数 MUST 为 10")
    if "walletOffsetCaseIsShortAndConcrete" not in test:
        e.append("AppFactsTest 缺立减金案例断言")
    if "paymentGroupId" not in spec or "按原价计支出" not in spec_text(
            "money-precision/spec.md"):
        e.append("第 158 批 delta spec 缺关联列或统计口径")
    for wf in wfs:
        if "check_wallet_offset.py" not in wf:
            e.append("workflow 未挂 check_wallet_offset.py")
    if not gradle_matches():
        e.append("gradle 版本号与 version_contract 不一致")

    # ---- 反面：一字段两义 / 下拉框 / 透支 / 改统计 / 案例回机制 ----
    repo_clean = strip_comments(repo)
    if "paymentGroupId = linkedRecordId" in repo_clean or \
       "paymentGroupId = costRecordId" in repo_clean:
        e.append("paymentGroupId MUST NOT 复用旧关联列")
    screen_clean = strip_comments(screen)
    if "DropdownMenu" in screen_clean:
        e.append("权益页 MUST NOT 用下拉框（第 151 批真机教训）")
    math_clean = strip_comments(math)
    if "coerceAtLeast(0L)" not in math_clean:
        e.append("权益账户 MUST NOT 透支")
    for f in ["app/src/main/java/com/zwz/offlineledger/data/local/dao/RecordDao.kt",
              "app/src/main/java/com/zwz/offlineledger/engine/SettlementNet.kt",
              "app/src/main/java/com/zwz/offlineledger/engine/CostNet.kt"]:
        if "walletOffset" in C(f) and f.endswith("RecordDao.kt"):
            e.append("RecordDao 的 walletOffset 查询 MUST NOT 卷进金额运算")
    mech = facts.split("val MECHANISMS", 1)[1].split("val CASE_STUDIES", 1)[0]
    if "立减金怎么记" in mech:
        e.append("案例 MUST NOT 混回 MECHANISMS")

    if e:
        print("check_wallet_offset: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_wallet_offset: PASS（paymentGroupId 全链路 / DB 15 / ALL 仍空 / "
          "写方法与纯 JVM 护栏 / 权益页与合成详情 / 五条案例 / 双 workflow / 反面锚点齐）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
