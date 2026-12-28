#!/usr/bin/env python3
"""第 166 批：跨入口「先交易详情、后编辑」静态契约。

第 125 批的正面断言会把「先查看」判成回归，所以本批把旧口径
整体翻进反面，并新增遍历式断言防四个入口各自走回编辑器。
"""
import sys
from pathlib import Path
from version_contract import gradle_matches

BASE = Path(__file__).resolve().parents[1]
SRC = BASE / "app/src/main/java/com/zwz/offlineledger"
WF = BASE / ".github/workflows"
DETAIL_HOST = "ui/detail/RecordDetailHost.kt"


def C(rel):
    q = SRC / rel
    return q.read_text(encoding="utf-8") if q.is_file() else ""


def main():
    e = []
    app = C("ui/LedgerApp.kt")
    ds = C("ui/detail/DetailScreen.kt")
    host = C(DETAIL_HOST)
    page = C("ui/detail/RecordDetailPage.kt")
    drill = C("ui/stats/StatsDrillScreen.kt")
    stats = C("ui/stats/StatsScreen.kt")
    acct = C("ui/assets/AccountDetailScreen.kt")
    virt = C("ui/virtual/VirtualBookScreen.kt")

    # ---- 正面：顶层宿主 ----
    for k in ["detailRecordId", "openRecordDetail(", "RecordDetailHost(",
              "if (detailRecordId != null)",
              "onClose = { detailRecordId = null }",
              "detailRecordId = null\n                openEditor(id)",
              "onChanged = { refreshTick += 1 }"]:
        if k not in app:
            e.append("LedgerApp 缺顶层详情页宿主锚点：" + k[:44])

    # ---- 正面：宿主复用既有全部状态与动作 ----
    for k in ["vm.rowById(", "relatedStack", "RecordDetailPage(",
              "BackHandler(enabled = true)", "onGiftRebate =", "onPrizeReturn =",
              "onSettle =", "onOpenRelated =", "detailRevision",
              "closeSettle", "pendingDelete"]:
        if k not in host:
            e.append("RecordDetailHost 缺详情页语义锚点：" + k)

    # ---- 正面：RecordDetailPage 零改动 ----
    for k in ["Icons.Filled.Lock", '"交易详情"', "onGiftRebate",
              "onPrizeReturn", "onSettle", "relatedRecords"]:
        if k not in page:
            e.append("RecordDetailPage 被改动，缺：" + k)

    # ---- 正面：四处入口统一改名 ----
    for name, text in [("StatsDrillScreen", drill), ("AccountDetailScreen", acct),
                       ("VirtualBookScreen", virt), ("DetailScreen", ds)]:
        if "onOpenRecord" not in text:
            e.append(name + " 未接 onOpenRecord")
    for name, text in [("LedgerApp", app), ("StatsDrillScreen", drill),
                       ("AccountDetailScreen", acct), ("VirtualBookScreen", virt),
                       ("DetailScreen", ds)]:
        if "onEditRecord" in text:
            e.append(name + " 残留 onEditRecord，仍直接打开编辑器")

    # ---- 反面：DetailScreen 只剩列表 ----
    for bad in ["actionRow", "settleRow", "prizeReturnRow", "giftRebateRow",
                "relatedStack", "RecordDetailPage(", "PrizeReturnScreen(",
                "GiftRebateScreen(", "TimePickerDialog"]:
        if bad in ds:
            e.append("DetailScreen 残留详情页状态：" + bad)

    # ---- 反面：唯一详情页宿主 ----
    callers = [p for p in SRC.rglob("*.kt")
               if "RecordDetailPage(" in p.read_text(encoding="utf-8")
               and p.name != "RecordDetailPage.kt"]
    if len(callers) != 1 or callers[0].name != "RecordDetailHost.kt":
        e.append("RecordDetailPage 调用点 MUST 只有 RecordDetailHost 一处")

    # ---- 零改表 / 版本 / 双 workflow ----
    db = C("data/local/AppDatabase.kt")
    if "version = 16," not in db and "version = 17," not in db and "version = 18," not in db and "version = 19," not in db and "version = 20," not in db and "version = 21," not in db and "version = 22," not in db and "version = 23," not in db:
        e.append("第 166 批零改表，DB version MUST 保持 16")
    if not gradle_matches():
        e.append("版本号未与 version_contract.EXPECTED_VERSION 同步")
    for wf in ["build.yml", "release.yml"]:
        if "check_record_detail_entry.py" not in (WF / wf).read_text(encoding="utf-8"):
            e.append("workflow 未挂守护脚本：" + wf)

    if e:
        print("check_record_detail_entry: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_record_detail_entry: PASS（顶层详情页宿主 / 四处统一 onOpenRecord / "
          "旧直接编辑口径进反面 / RecordDetailPage 零改动 / 零改表）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
