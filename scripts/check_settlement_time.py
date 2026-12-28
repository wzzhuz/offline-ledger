#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 157 批：报销 / 退款可指定日期时间 + 刷卡金返还案例 静态契约。

锁结构锚点，不锁整段文案（第 131 批教训）。
反面 MUST 先剥 Kotlin 注释：注释里写「MUST NOT 再传当前时刻」
是留痕说明，不是残留调用（第 155 批自误报教训）。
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
_SPEC_ACTIVE = BASE / "openspec/changes/allow-settlement-time-pick/specs"
_SPEC_ARCHIVED = BASE / "openspec/changes/archive/2026-12-07-allow-settlement-time-pick/specs"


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
    vm = C("app/src/main/java/com/zwz/offlineledger/ui/detail/DetailViewModel.kt")
    screen = C("app/src/main/java/com/zwz/offlineledger/ui/detail/RecordDetailHost.kt")
    facts = C("app/src/main/java/com/zwz/offlineledger/core/AppFacts.kt")
    test = C("app/src/test/java/com/zwz/offlineledger/core/AppFactsTest.kt")
    db = C("app/src/main/java/com/zwz/offlineledger/data/local/AppDatabase.kt")
    about = C("scripts/check_about_and_launcher.py")
    spec = spec_text("ledger-transactions/spec.md")
    wfs = [C(".github/workflows/build.yml"), C(".github/workflows/release.yml")]

    # ---- 正面：ViewModel 接出时间 ----
    for k in ["atEpochMilli: Long = System.currentTimeMillis()",
              "id, amountCents, atEpochMilli, toAccountId",
              "suspend fun settle("]:
        if k not in vm:
            e.append("DetailViewModel 缺时间参数锚点：" + k)

    # ---- 正面：退款对话框时间组件与互斥壳 ----
    for k in ["settleTimestamp", "showSettleDatePicker", "showSettleTimePicker",
              "DateTimeRow(", "LedgerDatePicker(", "LedgerClock.zoneId",
              "onToday = { settleTimestamp = System.currentTimeMillis() }",
              "!showSettleDatePicker && !showSettleTimePicker",
              "settleTarget.id, cents, settleToAccountId, settleTimestamp",
              "android.app.TimePickerDialog", "LocalContext.current"]:
        if k not in screen:
            e.append("DetailScreen 缺退款时间锚点：" + k)

    # ---- 第 159 批真机修复：时间弹窗层级 + 二级态返回栈 ----
    for k in ["detailRevision", "closeSettle", "LaunchedEffect(Unit)",
              "dialog.setOnDismissListener { showSettleTimePicker = false }",
              "dialog.show()", "val timeBase = settleTimestamp",
              "BackHandler(enabled = prizeReturnRow != null)",
              "BackHandler(enabled = settleTarget != null)",
              "showSettleDatePicker -> showSettleDatePicker = false",
              "null, target.id, refreshTick, detailRevision"]:
        if k not in screen:
            e.append("DetailScreen 缺第 159 批真机修复锚点：" + k)
    # 第 163 批：新增第 4 个 produceState（四类关联统一反向展示），
    # 四个摘要 MUST 都挂 detailRevision，MUST NOT 锁死 3。
    if screen.count("null, target.id, refreshTick, detailRevision") < 4:
        e.append("四个详情页摘要 produceState MUST 都挂 detailRevision")

    # ---- 正面：案例第 4 条与单测 ----
    for k in ["刷卡金返还怎么记", "应还款直接少了 0.18",
              "统计支出 17.82", "消费 18 元，返刷卡金 0.18"]:
        if k not in facts:
            e.append("AppFacts 缺刷卡金案例锚点：" + k)
    # 第 158 批已把案例数推到 5；这里只锁「第 4 条仍在」，MUST NOT 锁死总数。
    for k in ["creditCardRebateCaseIsShortAndConcrete",
              '"刷卡金返还怎么记"', "应还款直接少了 0.18"]:
        if k not in test:
            e.append("AppFactsTest 缺第 157 批断言：" + k)
    if "刷卡金返还怎么记" not in about:
        e.append("check_about_and_launcher.py 未同步案例锚点")
    if "atEpochMilli" not in spec or "刷卡金返还怎么记" not in spec_text(
            "reporting-ui/spec.md"):
        e.append("第 157 批 delta spec 缺时间或案例 Requirement")

    # ---- 正面：双 workflow 挂载、版本单一真相 ----
    for wf in wfs:
        if "check_settlement_time.py" not in wf:
            e.append("workflow 未挂 check_settlement_time.py")
    if not gradle_matches():
        e.append("gradle 版本号与 version_contract 不一致")

    # ---- 反面：写死时间 / 旧 3 参调用 / 案例回机制 / 改表 ----
    vm_clean = strip_comments(vm)
    if "id, amountCents, System.currentTimeMillis(), toAccountId" in vm_clean:
        e.append("recordSettlement 调用点仍写死当前时刻")
    screen_clean = strip_comments(screen)
    if "vm.settle(settleTarget.id, cents, settleToAccountId)" in screen_clean:
        e.append("退款仍用旧 3 参调用，未把选中时间传进写库")

    # 第 159 批反面：时间 picker 分支 MUST NOT 在重组里立即复位 state。
    # 剥注释后截取分支开头到 LaunchedEffect 之前，出现复位即会让 AlertDialog
    # 立刻重新出现、盖住平台 TimePickerDialog（真机「时间弹窗在下层」根因）。
    ti = screen_clean.find("if (settleTarget != null && showSettleTimePicker)")
    if ti < 0:
        e.append("时间 picker 分支丢失")
    else:
        head = screen_clean[ti:ti + 900].split("LaunchedEffect")[0]
        if "showSettleTimePicker = false" in head:
            e.append("时间 picker 仍在重组里立即复位 state，AlertDialog 会盖住弹窗")
    # 两个入口 MUST NOT 再把 actionRow 置 null（会让详情页让位回列表页、
    # 并丢掉详情页的 BackHandler，系统手势返回直接退出 App）。
    for marker, label, span in [
        ("onPrizeReturn = if", "中奖返款入口", 420),
        ("onSettle = if", "报销 / 退款入口", 520),
    ]:
        si = screen_clean.find(marker)
        if si >= 0 and "actionRow = null" in screen_clean[si:si + span]:
            e.append(label + " 仍置 actionRow = null，详情页会退回列表页")
    # 第 163 批：详情页 BackHandler 改为带关联栈弹回的 lambda 形式，
    # 仍 MUST 存在且 MUST 消费 relatedStack，MUST NOT 再锁死旧字面量。
    if "BackHandler(enabled = true)" not in screen_clean or "relatedStack" not in screen_clean:
        e.append("详情页自身 BackHandler 被删或关联栈缺失")
    mech = facts.split("val MECHANISMS", 1)[1].split("val CASE_STUDIES", 1)[0]
    if "刷卡金返还怎么记" in mech:
        e.append("案例 MUST NOT 混回 MECHANISMS")
    # 第 158 批权益钱包改表到 15 已获授权；本契约不再锁具体 version，
    # 只防「未登记地升到 24+」（第 201 批已登记 DB 23）。
    if "version = 24" in db:
        e.append("AppDatabase.version 出现未登记的后续改表")
    if "suspend fun recordSettlement(" not in C(
            "app/src/main/java/com/zwz/offlineledger/data/repository/LedgerRepository.kt"):
        e.append("recordSettlement 写方法被删或改名")

    if e:
        print("check_settlement_time: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_settlement_time: PASS（退款可选日期时间 / 时间传入写库 / "
          "第159批真机修复：时间弹窗层级+二级态返回栈 / 刷卡金案例第 4 条 / "
          "单测与双 workflow / 零改表 / 旧写死进反面）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
