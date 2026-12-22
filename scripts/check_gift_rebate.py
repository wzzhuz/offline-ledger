#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 163 批：储值卡返红包 / 赠送 静态契约。

正面锁：giftRecordId 全链路、纯 JVM 护栏、只新增一条 INCOME、
独立全屏页复用现成组件、四类关联反向展示、关于页第 6 条案例、DB 16。
反面（先剥 Kotlin 注释）：生成 SETTLEMENT / 写 costCents /
复用三类既有关联列 / DropdownMenu / 案例回机制 / 残留 version = 15。

沿用第 150/152/154/158 批教训：注释里写「MUST NOT 生成 SETTLEMENT」
是留痕说明，不是残留代码，MUST NOT 直接当字符串匹配。
"""
import sys
from pathlib import Path
from version_contract import gradle_matches

BASE = Path(__file__).resolve().parents[1]
SRC = BASE / "app/src/main/java/com/zwz/offlineledger"
TEST = BASE / "app/src/test/java/com/zwz/offlineledger"


def C(p, base=BASE):
    q = base / p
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
    dao = C("app/src/main/java/com/zwz/offlineledger/data/local/dao/RecordDao.kt")
    db = C("app/src/main/java/com/zwz/offlineledger/data/local/AppDatabase.kt")
    vm = C("app/src/main/java/com/zwz/offlineledger/ui/detail/DetailViewModel.kt")
    screen = C("app/src/main/java/com/zwz/offlineledger/ui/detail/RecordDetailHost.kt")
    page = C("app/src/main/java/com/zwz/offlineledger/ui/detail/RecordDetailPage.kt")
    gift = C("app/src/main/java/com/zwz/offlineledger/ui/record/GiftRebateScreen.kt")
    rules = C("app/src/main/java/com/zwz/offlineledger/engine/GiftRebateRules.kt")
    facts = C("app/src/main/java/com/zwz/offlineledger/core/AppFacts.kt")
    facts_test = C("app/src/test/java/com/zwz/offlineledger/core/AppFactsTest.kt")
    rules_test = C("app/src/test/java/com/zwz/offlineledger/engine/GiftRebateRulesTest.kt")
    tx = C("scripts/check_transaction_annotations.py")
    about = C("scripts/check_about_and_launcher.py")
    wallet = C("scripts/check_wallet_offset.py")
    wfs = [C(".github/workflows/build.yml"), C(".github/workflows/release.yml")]

    # ---- 正面：giftRecordId 全链路（CSV 用 giftRowKey 与 costRowKey 同构重映射）----
    for name, text, key in [
        ("RecordEntity", rec, '@ColumnInfo(name = "giftRecordId") val giftRecordId: Long?'),
        ("TrashEntryEntity", trash, '@ColumnInfo(name = "giftRecordId") val giftRecordId: Long?'),
        ("BackupRecord", dto, "val giftRecordId: Long? = null"),
        ("LedgerMappers", mappers, "giftRecordId = giftRecordId"),
        ("FullCsvCodec", codec, '"giftRowKey"'),
        ("FullCsvPlanner", planner, 'rowIds[r["giftRowKey"]]'),
        ("Repository CSV 写出", repo, '"giftRowKey" to (r.giftRecordId'),
        ("Repository exportSnapshot trash", repo, "giftRecordId = it.giftRecordId"),
    ]:
        if key not in text:
            e.append(name + " 缺 giftRecordId 链路锚点：" + key[:40])

    # ---- 正面：写方法与纯 JVM 护栏 ----
    for name, text, key in [
        ("Repository", repo, "suspend fun recordGiftRebate("),
        ("Repository", repo, "giftRecordId = originalId"),
        ("Repository", repo, "GiftRebateRules.validate("),
        ("WRITE_METHODS", tx, "'recordGiftRebate'"),
        ("GiftRebateRules", rules, "object GiftRebateRules"),
        ("GiftRebateRulesTest", rules_test, "class GiftRebateRulesTest"),
        ("RecordDao", dao, "suspend fun giftRebateLinksFor("),
        ("RecordDao", dao, "suspend fun recordRowById("),
    ]:
        if key not in text:
            e.append(name + " 缺写路径锚点：" + key[:40])

    # ---- 正面：独立全屏页复用现成组件，不用下拉框 ----
    for key in ["fun GiftRebateScreen(", "repo.recordGiftRebate(",
                '"返红包 / 赠送"', "AccountSelectDialog(", "CategorySelectDialog(",
                "TagPickerDialog(", "DateTimeRow(", "LedgerDatePicker(",
                "android.app.TimePickerDialog", "Cents.fromYuan"]:
        if key not in gift:
            e.append("GiftRebateScreen 缺现成组件锚点：" + key)

    # ---- 正面：详情页第三入口 + 四类关联反向展示 ----
    for name, text, keys in [
        ("DetailScreen", screen, ["GiftRebateScreen(", "giftRebateRow",
                                   "relatedStack", "vm.relatedRecordSummary("]),
        ("RecordDetailPage", page, ["onGiftRebate", "relatedRecords", '"关联记录"',
                                    '"返红包 / 赠送"', "clickable {",
                                    "heightIn(min = 40.dp)"]),
        ("DetailViewModel", vm, ["data class RelatedLinkRow",
                                 "data class RelatedRecordSummary",
                                 "fun relatedRecordSummary(", "fun rowById(",
                                 "giftRebateLinksFor("]),
    ]:
        for k in keys:
            if k not in text:
                e.append(name + " 缺第 163 批关联展示锚点：" + k)

    # ---- 正面：案例第 6 条与 DB 16 ----
    for name, text, key in [
        ("AppFacts", facts, '"储值卡返红包怎么记" to'),
        ("AppFacts", facts, "统计支出 1020"),
        ("AppFactsTest", facts_test, "assertEquals(10, AppFacts.CASE_STUDIES.size)"),
        ("AppFactsTest", facts_test, "giftRebateCaseIsShortAndConcrete"),
        ("check_about_and_launcher.py", about, '"储值卡返红包怎么记"'),
        ("check_wallet_offset.py", wallet, "assertEquals(10, AppFacts.CASE_STUDIES.size)"),
        ("AppDatabase", db, "version = 20,"),
    ]:
        if key not in text:
            e.append(name + " 缺案例 / 改表锚点：" + key[:40])
    for wf in wfs:
        if "check_gift_rebate.py" not in wf:
            e.append("workflow 未挂 check_gift_rebate.py")

    # ---- 反面：方法体内 MUST NOT 出现旧语义（先剥注释）----
    clean_repo = strip_comments(repo)
    start = clean_repo.find("suspend fun recordGiftRebate(")
    if start < 0:
        e.append("Repository 缺 recordGiftRebate 方法")
    else:
        body = clean_repo[start:]
        # 只扫本方法体，MUST NOT 伸到下一个 suspend fun（recordWalletOffset
        # 里有 paymentGroupId = groupId，会被误判成「复用旧关联列」）。
        nxt = body.find("\n    suspend fun ", 10)
        if nxt > 0:
            body = body[:nxt]
        for bad, why in [
            ("type = RecordType.SETTLEMENT", "生成 SETTLEMENT 会冲减支出"),
            ("costCents =", "写 costCents 会被 CostNet 二次抵扣"),
            ("costRecordId =", "复用 costRecordId 会被 prizeReturnFor 误判"),
            ("linkedRecordId =", "复用 linkedRecordId 方向相反"),
            ("paymentGroupId =", "复用 paymentGroupId 语义不同"),
            ("recordSettlement(", "红包 MUST NOT 走报销 / 退款写路径"),
        ]:
            if bad in body:
                e.append("recordGiftRebate 残留旧语义：" + why)
        if "type = RecordType.INCOME" not in body:
            e.append("recordGiftRebate MUST 只新增一条 INCOME")

    clean_gift = strip_comments(gift)
    for bad in ["DropdownMenu(", "AlertDialog(", "CostNet"]:
        if bad in clean_gift:
            e.append("GiftRebateScreen 残留禁用组件：" + bad)

    # 案例 MUST NOT 回机制说明
    if "val CASE_STUDIES" in facts:
        mech = facts.split("val MECHANISMS", 1)[1].split("val CASE_STUDIES", 1)[0]
        if "储值卡返红包怎么记" in mech:
            e.append("案例 MUST NOT 混回 MECHANISMS")
    # 统计单一真相 MUST NOT 被本批改动
    for f in ["engine/SettlementNet.kt", "engine/CostNet.kt"]:
        if "giftRecordId" in C("app/src/main/java/com/zwz/offlineledger/" + f):
            e.append("统计单一真相被本批污染：" + f)
    if "version = 16," in db:
        e.append("AppDatabase 残留 version = 16（第 169 批 MUST 为 17）")
    if not gradle_matches():
        e.append("版本号与 version_contract 单一真相不一致")

    if e:
        print("check_gift_rebate: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_gift_rebate: PASS（giftRecordId 全链路 / 纯 JVM 护栏 / 只新增一条 INCOME / "
          "四类关联反向展示 / 案例第 6 条 / DB 16 / 双 workflow）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
