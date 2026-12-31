#!/usr/bin/env python3
"""第 168 批：流水列表公共组件 / 分页 / 三个独立页 静态契约。

纯文本校验，不依赖 Android SDK。防止：
1) 独立页又各自自绘一套流水行（第 106/167 批单一出口名存实亡）；
2) 分页结果集被误当统计口径（环图 / 中心合计漂移）；
3) 账户「查看全部」退回跳明细 Tab；
4) 账单周期明细按自然月重算，丢掉日切 / 时间线区间。
"""
import pathlib, sys
ROOT = pathlib.Path(__file__).resolve().parent.parent
MAIN = "app/src/main/java/com/zwz/offlineledger/"
WF = ROOT / ".github/workflows"

def read(p): return (ROOT / p).read_text(encoding="utf-8")

def main():
    e = []
    row = read(MAIN + "ui/components/RecordListRow.kt")
    card = read(MAIN + "ui/components/RecordListRowCard.kt")
    footer = read(MAIN + "ui/components/RecordListFooter.kt")
    drill = read(MAIN + "ui/stats/StatsDrillScreen.kt")
    acct = read(MAIN + "ui/assets/AccountDetailScreen.kt")
    allp = read(MAIN + "ui/assets/AccountRecordsScreen.kt")
    hist = read(MAIN + "ui/assets/BillingHistoryScreen.kt")
    period = read(MAIN + "ui/assets/BillingPeriodRecordsScreen.kt")
    app = read(MAIN + "ui/LedgerApp.kt")
    dao = read(MAIN + "data/local/dao/RecordDao.kt")
    vm = read(MAIN + "ui/stats/StatsViewModel.kt")
    db = read(MAIN + "data/local/AppDatabase.kt")
    detail = read(MAIN + "ui/detail/DetailScreen.kt")
    detail_card = read(MAIN + "ui/components/RecordRowCard.kt")
    review = read(MAIN + "ui/reconcile/ReviewDialog.kt")
    trash = read(MAIN + "ui/trash/TrashViewModel.kt")
    host = read(MAIN + "ui/detail/RecordDetailHost.kt")

    # ---- 正面：单一公共组件 ----
    for k in ["data class RecordListRow(", "fun RecordRow.toListRow()",
              "fun DrillRow.toListRow()", "tagNames: String? = null"]:
        if k not in row: e.append("RecordListRow 缺: " + k[:44])
    for k in ["fun RecordListRowCard(", "showDate: Boolean",
              "MonthRange.dateLabel", "TagChips(", "未分类",
              "TextDecoration.LineThrough", "优惠 ", "手续费 ",
              "accountPairLabel("]:
        if k not in card: e.append("RecordListRowCard 缺: " + k[:44])
    for k in ["fun RecordListFooter(", "共 $totalCount 条",
              "上一页", "下一页", "pageSize"]:
        if k not in footer: e.append("RecordListFooter 缺: " + k[:44])
    for k in ["RecordListRowCard(", "RecordListFooter(",
              "totalCount = state.drillTotalCount",
              "onNext = { vm.drillNextPage() }", "onPrev = { vm.drillPrevPage() }"]:
        if k not in drill: e.append("统计独立页未收口公共组件: " + k[:44])
    for k in ["RecordListRowCard(", "r.toListRow()", "showDate = true",
              "onOpenAllRecords"]:
        if k not in acct: e.append("账户详情未收口公共组件: " + k[:44])
    for k in ["AccountRecordsScreen(", "accountRecordsPaged(",
              "accountRecordsCount(", "RecordListFooter("]:
        if k not in allp: e.append("账户全量独立页缺: " + k[:44])
    for k in ["BillingPeriodRecordsScreen(", "detailIds",
              "recordRowsByIds(ids)", "RecordListRowCard("]:
        if k not in period: e.append("账单周期明细页缺: " + k[:44])

    # 第 168 批真机回归：列表 MUST 让出高度给页脚，MUST NOT 把页脚挤出屏幕。
    for name, txt in [("统计独立页", drill), ("账户全量页", allp), ("账单周期明细页", period)]:
        i = txt.find("LazyColumn(")
        if i < 0 or "weight(1f)" not in txt[i:i + 260]:
            e.append(name + " LazyColumn MUST 带 weight(1f)（页脚被挤出的回归）")
    if "LaunchedEffect(state.drillPage)" not in drill:
        e.append("统计独立页翻页 MUST 回到列表顶部")
    if "LaunchedEffect(page)" not in allp:
        e.append("账户全量页翻页 MUST 回到列表顶部")

    # ---- 正面：路由与区间口径 ----
    for k in ['composable("account-records/{accountId}")',
              'composable("billing-period-records/{accountId}/{yearMonth}")',
              "onOpenAllRecords = { aid ->", "vm = billingVm"]:
        if k not in app: e.append("LedgerApp 缺第 168 批路由: " + k[:48])
    for k in ["detailIds = records.map { it.id }", "onOpenPeriod",
              "clickable { onOpenPeriod("]:
        if k not in hist: e.append("历史账单整期卡不可点: " + k[:44])
    period_code = "\n".join(
        l for l in period.splitlines()
        if not l.lstrip().startswith(("//", "*", "/*"))
    )
    if "yearMonth BETWEEN" in period_code:
        e.append("账单周期明细 MUST NOT 按 yearMonth 重算（丢日切 / 时间线）")

    # ---- 正面：分页 SQL 与状态 ----
    for k in ["LIMIT :limit OFFSET :offset", "drillDownCountForCurrency",
              "drillDownCountForRootCurrency", "accountRecordsPaged",
              "accountRecordsCount", "recordRowsByIds"]:
        if k not in dao: e.append("RecordDao 缺分页查询: " + k[:44])
    for k in ["val drillPage: Int = 0", "val drillTotalCount: Long = 0L",
              "fun drillNextPage()", "fun drillPrevPage()",
              "drillPage = 0, drillTotalCount = total"]:
        if k not in vm: e.append("StatsViewModel 缺分页状态: " + k[:44])
    if "version = 16," not in db and "version = 17," not in db and "version = 18," not in db and "version = 19," not in db and "version = 20," not in db and "version = 21," not in db and "version = 22," not in db and "version = 23," not in db:
        e.append("第 168 批零改表，AppDatabase.version MUST 保持 16")
    if "RecordRowCard(row = row" not in detail:
        e.append("明细 Tab 本批 MUST 零改动（二期迁移登记）")

    # ---- 反面 ----
    if "private fun DrillRecordRow(" in drill:
        e.append("统计独立页残留自绘行")
    for bad in ["onViewAllRecords", "DetailFilterLauncher.forAccount"]:
        if bad in app: e.append("LedgerApp 仍跳明细 Tab / 注入筛选: " + bad)
    for f in [drill, allp, period]:
        if "LIMIT 9999" in f: e.append("MUST NOT 全量加载")
    if "categoryName ?: \"转账\"" in card:
        e.append("无分类 MUST 显示「未分类」（第 167 批口径）")
    # 第 184 批翻转：两套行组件 MUST 共用 accountPairLabel（§7.119 当场修订 + 留痕）。
    if "val account = accountLabel(row.fromAccountName" in card or \
            "val account = accountLabel(row.fromAccountName" in detail_card:
        e.append("行组件 MUST NOT 退回内联账户组合（共享出口单一真相）")
    if "accountPairLabel(" not in detail_card:
        e.append("RecordRowCard（明细 Tab）MUST 同步调用共享账户组合出口")
    # ---- 第 209 批：无分类文案统一「未分类」，覆盖所有展示出口 ----
    # KDoc 里的「MUST NOT 混成转账」是留痕，剥掉注释与文档行再判。
    def code_no_doc(text):
        return "\n".join(l for l in text.splitlines()
                         if not l.lstrip().startswith(("//", "*", "/*")))
    for name, txt in [("RecordListRowCard", card), ("RecordRowCard", detail_card),
                      ("ReviewDialog", review), ("TrashViewModel", trash),
                      ("RecordDetailHost", host)]:
        c = code_no_doc(txt)
        if 'categoryName ?: "转账"' in c or 'root ?: "转账"' in c:
            e.append(name + " 仍把无分类显示成「转账」（第 209 批统一）")
    for name, txt in [("RecordListRowCard", card), ("RecordRowCard", detail_card)]:
        if '?: "未分类"' not in txt:
            e.append(name + " 缺「未分类」回退（两套行组件 MUST 同口径）")
    for name, txt in [("ReviewDialog", review), ("TrashViewModel", trash),
                      ("RecordDetailHost", host)]:
        if "未分类" not in txt:
            e.append(name + " 缺「未分类」回退")
    for wf in ["build.yml", "release.yml"]:
        if "check_record_list_pages.py" not in (WF / wf).read_text(encoding="utf-8"):
            e.append("workflow 未挂守护脚本: " + wf)

    if e:
        print("check_record_list_pages: FAIL")
        for x in e: print("  -", x)
        sys.exit(1)
    print("check_record_list_pages: PASS（公共组件 / 分页 / 三独立页 / 无分类统一 / 零改表 / 双 workflow）")

if __name__ == "__main__": main()
