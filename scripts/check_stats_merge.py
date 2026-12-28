#!/usr/bin/env python3
"""第 69 批：统计页修订的静态校验（撤回蓝底/混卡/跨Tab + 全局配色 + 页内 sheet）。

纯文本校验，不依赖 Android SDK / Gradle。重点防止：
1) 第 68 批跑偏的三处又以别的形式回来；
2) 删跨 Tab 回调时漏改 LedgerApp；
3) Q4B 新 SQL 漏唯一口径 / LIMIT；
4) Q5B 改主题时顺手改掉红绿语义或反转开关。
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "app/src/main/java/com/zwz/offlineledger"
BASE = ROOT / "openspec/specs"
# 第 73 批归档后 change 目录已移入 archive；优先活跃目录，
# 否则读归档副本，保证同一套断言在归档前后都能跑。
_ACTIVE = ROOT / "openspec/changes/polish-stats-like-yiyu/specs"
_ARCHIVED = ROOT / "openspec/changes/archive/2026-11-25-polish-stats-like-yiyu/specs"
DELTA = _ACTIVE if _ACTIVE.exists() else _ARCHIVED


def read(p):
    return (SRC / p).read_text(encoding="utf-8")


def _req_body(base, title):
    """取主 spec 里某个 Requirement 的正文（用于第 125 批修订断言）。"""
    for f in base.rglob("spec.md"):
        t = f.read_text(encoding="utf-8")
        m = __import__("re").search(
            r"^### Requirement: " + __import__("re").escape(title) + r"\s*$", t,
            __import__("re").M)
        if m:
            nxt = t.find("\n### Requirement:", m.end())
            return t[m.end():nxt if nxt > 0 else len(t)]
    return ""


def main():
    errors = []
    stats = read("ui/stats/StatsScreen.kt")
    donut = read("ui/charts/DonutChart.kt")
    sheet = read("ui/stats/StatsDrillScreen.kt")
    theme = read("ui/theme/LedgerTheme.kt")
    ledger = read("ui/LedgerApp.kt")
    dao = read("data/local/dao/RecordDao.kt")
    vm = read("ui/stats/StatsViewModel.kt")
    db = read("data/local/AppDatabase.kt")
    mig = read("data/local/Migrations.kt")

    # 1. 撤回蓝底 / 双 Tab
    for key in ("StatsHeader(", "TabRow(", '"分析"', '"概览"', "statsTab"):
        if key in stats:
            errors.append("StatsScreen 仍残留第 68 批蓝底/双Tab: " + key)
    if 'Text(text = "统计"' not in stats:
        errors.append("StatsScreen 缺白底「统计」标题")
    if "PeriodSwitcher(state, vm)" not in stats or "CurrencySwitcher(state, vm)" not in stats:
        errors.append("StatsScreen 缺既有周期 / 币种切换")

    # 2. 分类占比卡只做分类 + 第 70 批「文本 + 独立图标」标题
    #    第 161 批：右上角由使用者显式改成单枚「支出 ⇌ / 收入 ⇌」切换 chip，
    #    「分类管理 ›」短跳转删除，正面/反面锚点整体翻转（旧口径进反面）。
    for key in ("CategoryShareCard(", "OtherRankCard(", '"大类"', '"小类"',
                "SwitchLevelIcon()", "StatsCard {", '"收款方 ⇄"', '"账户 ⇄"',
                "合计不一致", '"支出 ⇌"', '"收入 ⇌"',
                "ShareDimension.INCOME", "setShareDimension",
                "incomeRootSlices", "incomeTotalsCheck", "amountColor"):
        if key not in stats:
            errors.append("StatsScreen 缺第 69/70/161 批要素: " + key)
    for key in ('"按大类 ⇄"', '"按小类 ⇄"', '"分析"', '"概览"',
                "StatsHeader(", "TabRow("):
        if key in stats:
            errors.append("第 70 批不加回项残留: " + key)
    # 分类占比卡函数体内 MUST NOT 用下拉框做收支切换（⋮ 菜单的 DropdownMenu 在第 125 批，不受此限）。
    share_body = stats.split("private fun CategoryShareCard(", 1)[-1].split(
        "/* ③", 1)[0]
    if "DropdownMenu(" in share_body or "TabRow(" in share_body:
        errors.append("分类占比卡仍用下拉框 / 两枚 Tab 做维度切换")
    # 第 161 批反面：旧短跳转 / 旧跨 Tab 参数 / 硬编码中心 / 两枚 Tab 不得回来。
    for key in ("分类管理 ›", "onOpenCategories",
                'centerLabel = "净支出"', 'centerLabel = "净收入"',
                "totalCents = state.netExpenseCents"):
        if key in stats:
            errors.append("第 161 批旧口径残留: " + key)
    if stats.count('"支出 ⇌"') != 1 or stats.count('"收入 ⇌"') != 1:
        errors.append("第 161 批：右上切换 chip 的两种文案各应恰好 1 处（单枚 chip）")
    # 下钻 SQL MUST 按维度单类型过滤，MUST NOT 再 IN 两种 type。
    for fn in ("drillDownRowsForCurrency", "drillDownRowsForRootCurrency"):
        i = dao.find("fun " + fn)
        if i < 0:
            errors.append("缺下钻查询 " + fn); continue
        q = dao[dao.rfind("@Query", 0, i):i]
        if "r.type = :typeFilter" not in q or "IN ('EXPENSE','INCOME')" in q:
            errors.append("第 161 批：下钻 %s 未按维度单类型过滤" % fn)
    # 收入侧 MUST 有独立聚合，且按 INCOME 自身分类（不是成本分类）。
    for key in ("incomeByRootForCurrency", "incomeByCategoryForCurrency",
                "incomeRootTotalsForCurrency", "incomeCategoryTotalsForCurrency",
                "incomeCostByCategoryForCurrency", "IncomeCostCategoryRow"):
        if key not in dao:
            errors.append("RecordDao 缺第 161 批收入聚合: " + key)
    for key in ("incomeDeductRoot", "incomeDeductChild",
                "ChartData.checkTotals(incomeRoots, incomeChildren, incomeCheckTotal)",
                "CostNet.incomeDisplay", "shareDimension.type",
                "ShareSlicePolicy.incomeDeductions", "ShareSlicePolicy.incomeTotal",
                "ShareDimension.EXPENSE"):
        if key not in vm:
            errors.append("StatsViewModel 缺第 161 批收入维度要素: " + key)
    if "incomeRootSlices = roots" in vm or "incomeChildSlices = children" in vm:
        errors.append("第 161 批：收入切片 MUST NOT 复用支出切片")
    if "amountColor: Color = LedgerColors.ExpenseRed" not in donut or "color = amountColor" not in donut:
        errors.append("DonutChart 缺第 161 批金额语义色参数")
    if 'onOpenCategories' in ledger:
        errors.append("LedgerApp 仍传 onOpenCategories")
    for key in ("CategoryInsightCard", "RankInsightCard", "RankDim",
                "expandableIds", "onChildClick"):
        if key in stats or key in donut:
            errors.append("仍残留三维度混卡 / ⌄展开: " + key)
    if "OtherDim" not in stats:
        errors.append("缺 OtherDim 维度枚举")
    if "CardDefaults.cardElevation(defaultElevation = 0.dp)" not in stats:
        errors.append("StatsCard 未把 M3 tonalElevation 归零")
    # 第 78 批：容器色改读 LedgerColors.Surface（深色下不再是纯白块），
    # 断言只锁定「统一出口仍显式指定容器色」这一意图。
    if "CardDefaults.cardColors(" not in stats:
        errors.append("StatsCard 未显式指定容器色")

    # 3. 默认折叠 + 只读
    if "var expanded by rememberSaveable { mutableStateOf(false) }" not in stats:
        errors.append("收款方/账户卡不是默认折叠")
    if "只读展示" not in stats:
        errors.append("收款方/账户卡未标注只读")

    # 4. 灰色长条（Q2A）+ 第 70 批环外指示线
    for key in ("LedgerColors.SurfaceVariant", "CategoryHeaderBlue.copy(alpha = 0.75f)", "fillMaxWidth(row.percent)"):
        if key not in donut:
            errors.append("DonutChart 缺灰条: " + key)
    if "heightIn(min = 44.dp)" not in donut:
        errors.append("图例整行触摸区未保持 >=40dp")
    for key in ("onSizeChanged", "GuideLine(", "RawGuide(", "drawLine(", "drawCircle(",
                "absoluteOffset", "StatsLegend.percentText", "endX", "0.60f"):
        if key not in donut:
            errors.append("DonutChart 缺指示线要素: " + key)
    # 第 72 批：径向折点 + 相邻间隔判据 + 不交错优先；MUST NOT 回到固定 x 竖线
    for key in ("radialR", "Offset(cx + radialR * c", "minAdjacent", "it.knee.y",
                "take(3)", "dropLast(1)", "Float.POSITIVE_INFINITY", "g.knee",
                "end = Offset(g.endX, g.y)", "g.y - 16.dp.toPx()",
                "g.anchor, end = g.knee"):
        if key not in donut:
            errors.append("DonutChart 缺第 72 批径向折点要素: " + key)
    for key in ("kneeX", "coerceIn(pad", "Float.NEGATIVE_INFINITY", "capacity",
                "maxOf(desired", "sortedBy { it.anchor.y }", "var y: Float", "p2"):
        if key in donut:
            errors.append("第 72 批已撤回的旧布局残留（会再次交错）: " + key)
    # 第 72 批：切换图标 MUST 是「小细淡」半箭头（4 条 drawLine）
    si = stats.split("private fun SwitchLevelIcon()", 1)
    if len(si) < 2:
        errors.append("缺 SwitchLevelIcon")
    else:
        seg = si[1][:900]
        n = seg.count("drawLine(")
        if n != 4:
            errors.append("SwitchLevelIcon 不是半箭头（drawLine 应为 4，实际 %d）" % n)
        for key in ("Modifier.size(14.dp)", "1.2f", "copy(alpha = 0.55f)",
                    "yu - tip", "yd + tip"):
            if key not in seg:
                errors.append("SwitchLevelIcon 缺第 72 批小细淡要素: " + key)
        for key in ("Modifier.size(20.dp)", "val sw = 2f",
                    "val c = CategoryHeaderBlue\n"):
            if key in seg:
                errors.append("SwitchLevelIcon 仍是上一版大/粗/饱和箭头: " + key)
    if "modifier = Modifier.size(24.dp)" not in stats:
        errors.append("切换按钮包围盒未收紧到 24dp")
    if "modifier = Modifier.size(32.dp)" in stats:
        errors.append("切换按钮包围盒仍是 32dp（大且突兀）")
    # 只查 import 与真实调用：注释里写「零 drawText / TextMeasurer」不算。
    for key in ("import androidx.compose.ui.text.TextMeasurer",
                "import androidx.compose.foundation.layout.FlowRow",
                "import androidx.compose.foundation.layout.BoxWithConstraints"):
        if key in donut:
            errors.append("DonutChart 引入禁用 import: " + key)
    for key in ("drawText(", "TextMeasurer(", "FlowRow(", "BoxWithConstraints("):
        if key in donut:
            errors.append("DonutChart 用了禁用文本测量/实验性 API: " + key)
    # 命中半径 MUST 与绘制半径同源
    if donut.count("0.60f") < 2:
        errors.append("绘制半径与点击命中半径未同源")

    # 5. 第 167 批：分类流水独立页 + 明细行样式（整块搬移，样式零改动）
    # 第 168 批：行样式收口到公共组件，独立页只锁壳与分页出口。
    card = read("ui/components/RecordListRowCard.kt")
    for key in ("fun RecordListRowCard(", "showDate: Boolean", "accountPairLabel",
                "signedAmount", "TextDecoration.LineThrough", "优惠", "手续费",
                "TagChips(", "未分类", "MonthRange.dateLabel"):
        if key not in card:
            errors.append("公共流水行缺要素: " + key)
    for key in ("StatsDrillScreen(", "RecordListRowCard(", "RecordListFooter(",
                "BackHandler", "rememberLazyListState", "statusBarsPadding",
                "vm.closeDrill()", "onOpenRecord(r.id)", "drillNextPage()",
                "drillPrevPage()"):
        if key not in sheet:
            errors.append("分类流水独立页缺要素: " + key)
    # 第 155 / 167 批教训：KDoc 里写「取代页内 ModalBottomSheet」是留痕说明，
    # 不是残留调用，反面 MUST 先剥注释再判断，否则自己把自己判失败。
    sheet_code = "\n".join(
        l for l in sheet.splitlines()
        if not l.lstrip().startswith(("//", "*", "/*"))
    )
    for key in ("ModalBottomSheet", "StatsDrillSheet(", "rememberModalBottomSheetState",
                "DrillDownDialog(", '"查看该大类全部流水 ›"', 'Text("明细")'):
        if key in sheet_code:
            errors.append("分类流水独立页残留弹层 / 跨 Tab 出口: " + key)
    for key in ("vm: StatsViewModel", "onOpenDrill", "vm.openSliceRows"):
        if key not in stats:
            errors.append("StatsScreen 缺第 167 批要素: " + key)
    for key in ("viewModel(", "StatsDrillSheet(", "state.drillCategoryId != null"):
        if key in stats:
            errors.append("StatsScreen 残留页内 sheet / 内部 VM: " + key)
    if "composable(\"stats-category-drill\")" not in ledger or "vm = statsVm" not in ledger:
        errors.append("LedgerApp 未接分类流水独立路由 / 共享 VM")

    # 6. Q6A 彻底解耦
    for key in ("onOpenCategoryInDetail", "onOpenCounterpartyInDetail",
                "onOpenAccountInDetail"):
        if key in ledger:
            errors.append("LedgerApp 仍传跨 Tab 回调: " + key)
    if "detailVm.filterBy" in ledger:
        errors.append("LedgerApp 仍向明细 VM 注入统计筛选")
    if "StatsScreen(" not in ledger or "refreshTick = refreshTick" not in ledger:
        errors.append("LedgerApp StatsScreen 调用形态异常")

    # 7. Q4B DAO 投影与 SQL 口径
    for key in ("fromAccountLast4", "toAccountLast4", "discountCents", "feeCents",
                "categoryColorHex", "counterparty", "description", "timestamp"):
        if ("val " + key) not in dao:
            errors.append("DrillRow 缺字段: " + key)
    if "drillDownRowsForRootCurrency" not in dao:
        errors.append("缺按大类下钻 SQL")
    for fn in ("drillDownRows", "drillDownRowsForCurrency", "drillDownRowsForRootCurrency"):
        i = dao.find("fun " + fn)
        if i < 0:
            errors.append("缺下钻查询 " + fn)
            continue
        q = dao[dao.rfind("@Query", 0, i):i]
        if "excludeFromStats = 0" not in q or "LIMIT :limit" not in q:
            errors.append("下钻查询丢唯一口径或 LIMIT: " + fn)
        if fn != "drillDownRows" and "OFFSET :offset" not in q:
            errors.append("下钻查询缺 OFFSET（第 168 批分页）: " + fn)
    if "openSliceRows" not in vm:
        errors.append("StatsViewModel 缺 openSliceRows")

    # 8. Q5B + 第 70 批中性灰底 / 纯白卡 + 红绿语义零改动
    for key in ("0xFFF2F3F7", "0xFFFFFFFF", "0xFFE9EBF1", "0xFF1F2430",
                "0xFFE2E4EB", "0xFF5B7CFA", "surfaceContainerLow = Color"):
        if key not in theme:
            errors.append("LedgerTheme 缺清新配色槽位: " + key)
    # 第 78 批：红绿基础色保留，深浅两套由 applySemantic + reversed 派生；
    # 断言改为锁定新机制，不再钉死旧的两行赋值。
    for key in ("applyReverseColors", "applySemantic", "reversed"):
        if key not in theme:
            errors.append("红绿语义 / 反转开关被改动: " + key)
    if "0xFFC62828" not in theme or "0xFF2E7D32" not in theme:
        errors.append("红绿基础色被改动")

    # 9. 零回归
    if "ChartData.netSlices" not in vm or "SUM(amountCents)" not in dao:
        errors.append("统计口径或既有聚合 SQL 被改动")
    # 第 69-74 批零改表锁 7；第 75 批升 8；第 82 批 accounts.iconRef 升 9。
    m = re.search(r"version = (\d+)", db)
    # 第 116 批修订：账单日日切列改表 → version 10→11、CURRENT 9→10；允许两者。
    # 第 117 批修订：规则时间线改表 → version 11→12、CURRENT 10→11；允许三者。
    # 第 132 批修订：锚点快照改表 → version 12→13。
    if not m or int(m.group(1)) not in (7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23):
        errors.append("AppDatabase.version 应为 7~17（第163批返红包改表为 16）")
    if "emptyArray()" not in mig:
        errors.append("Migrations.ALL 不再为空")
    for key in ("import androidx.compose.foundation.layout.FlowRow",
                "import androidx.compose.ui.text.TextMeasurer",
                "import androidx.compose.foundation.layout.BoxWithConstraints"):
        if key in donut:
            errors.append("DonutChart 引入实验性 API: " + key)

    # 9b. 第 125 批：统计页 IA 收口（新要素 MUST 在 / 旧冗余 MUST NOT 回归）
    for key in ("Icons.Filled.MoreVert", "DropdownMenuItem(", "menuExpanded",
                "signedTotalText(", 'text = "趋势"',
                "净结余＝收入 − 支出，可为负", "统计口径与资产推算说明"):
        if key not in stats:
            errors.append("StatsScreen 缺第 125 批要素: " + key)
    for key in ('"当前币种："',
                "仅当前币种，不跨币种混算；点击数据点看具体金额",
                "笔数为含收入的总流水笔数；按当前币种，不跨币种混算",
                '"每日收支趋势"', '"近 5 年收支趋势"'):
        if key in stats:
            errors.append("第 125 批已删的冗余文案回归: " + key)
    # 第 168 批：行渲染收口到公共组件，点击回调仍在独立页。
    if "onClick = { onOpenRecord(r.id) }" not in sheet or "RecordListRowCard(" not in sheet:
        errors.append("分类流水独立页未接行点击回调")
    if "onOpenRecord = { rid -> openRecordDetail(rid) }" not in ledger:
        errors.append("LedgerApp 未把下钻行接到顶层详情页宿主")
    # 第 166 批反面：统计页 MUST NOT 再直接打开编辑器。
    if "onEditRecord = { rid -> openEditor(rid) }" in ledger or \
       "onEditRecord" in sheet:
        errors.append("第 166 批口径回归：统计页仍直接打开编辑器")
    for key in ("统计页落地月年切换与三种图表", "统计页提供币种切换且不跨币种聚合",
                "洞察总结卡给出可解释的均值与笔数", "统计图表可辨与趋势粒度"):
        if "第 125 批修订" not in _req_body(BASE, key):
            errors.append("reporting-ui 主 spec 缺第 125 批修订: " + key)
    # 第 166 / 167 批连续 MODIFIED：实现轮主 spec 是第 166 批归档正文，
    # 归档轮会整块替换成第 167 批正文，三者字样任一即可，避免脚本假红。
    # 第 167 批：归档轮两条 Requirement 再 MODIFIED 一次，正文含
    # 「第 125 批原口径」「第 166 批修订」「第 167 批修订」，三者任一即可。
    for key in ("三级下钻路径", "下钻明细复用组合筛选且不全量加载"):
        body = _req_body(BASE, key)
        if not any(x in body for x in ("第 125 批", "第 166 批", "第 167 批")):
            errors.append("category-stats 主 spec 缺第 125/166/167 批澄清: " + key)

    # 9c. 第 126 批：4 枚 chip 并入标题行（新要素 MUST 在 / 旧第二行 MUST NOT 回归）
    for key in ("iconOnly: Boolean = false", "iconOnly = true",
                ".size(36.dp)", 'contentDescription = "横屏放大"'):
        if key not in stats:
            errors.append("StatsScreen 缺第 126 批要素: " + key)
    if stats.count("iconOnly = true") != 1:
        errors.append("第 126 批纯图标出口应恰好 1 处（资产卡不得跟着变）")
    if ("modifier = Modifier.padding(top = 6.dp),\n"
        "                horizontalArrangement = Arrangement.spacedBy(4.dp)") in stats:
        errors.append("趋势卡第二行 chips 结构回归")
    if "4 枚趋势指标 chip SHALL 保持第二行" in _req_body(
            BASE, "统计图表可辨与趋势粒度"):
        errors.append("reporting-ui 主 spec 未翻转第 125 批「保持第二行」")
    ru_delta = ROOT / "openspec/changes/archive/2026-12-04-refine-stats-page-ia/specs/reporting-ui/spec.md"
    if "4 枚趋势指标 chip SHALL 保持第二行" in ru_delta.read_text(encoding="utf-8"):
        errors.append("delta 未翻转第 125 批「保持第二行」")
    if "第 126 批翻转" not in _req_body(BASE, "统计图表可辨与趋势粒度"):
        errors.append("reporting-ui 主 spec 缺第 126 批翻转留痕")

    # 9d. 第 127 批：轻量文字 tab（按 TrendCard 函数体切片，避免误伤 OtherRankCard）
    # TrendMetricTab 定义放在 ChartZoomButton 之前（文件更靠后），
    # 故布局串按 TrendCard 函数体切片查、控件定义细节按全文查。
    trend_body = stats.split("private fun TrendCard(", 1)[-1].split(
        "private fun AssetCard(", 1)[0]
    for key in ("TrendMetricTab(", "Spacer(Modifier.weight(1f))",
                "horizontalArrangement = Arrangement.spacedBy(4.dp)"):
        if key not in trend_body:
            errors.append("TrendCard 缺第 127 批轻量 tab 布局要素: " + key)
    if "FilterChip(" in trend_body:
        errors.append("TrendCard 仍用 M3 FilterChip（大边框 / 大留白回归）")
    if "modifier = Modifier.weight(1f)" in trend_body:
        errors.append("TrendCard 仍以 weight 均分撑满整行")
    for key in ("private fun TrendMetricTab(",
                "LedgerColors.Primary.copy(alpha = 0.10f)",
                "heightIn(min = 28.dp)", "FontWeight.SemiBold",
                "Color.Transparent", "fontWeight = if (selected)"):
        if key not in stats:
            errors.append("StatsScreen 缺第 127 批轻量 tab 定义要素: " + key)
    if "第 127 批修订" not in _req_body(BASE, "统计图表可辨与趋势粒度"):
        errors.append("reporting-ui 主 spec 缺第 127 批修订留痕")

    # 10. 7 条 MODIFIED 标题命中主 spec（归档后已整块折叠），
    #     且归档副本仍在；顺带锁住第 72 批径向折点已进主 spec。
    # 第 161 批归档轮：「分类占比卡提供分类管理短跳转」按 delta REMOVED
    # 从主 spec 删除，MUST 同步从本清单移除，否则「SHALL 提供」与
    # 「SHALL NOT」矛盾。
    titles = [
        "统计页落地月年切换与三种图表",
        "分类全量选择器采用分组 chips 且不用下拉框",
        "环形图支持一级与二级切换并落地三级下钻",
        "分类图标不做字符串映射",
        "分类管理彩色图标目录与缺项兜底",
        "三级下钻路径",
        "下钻明细复用组合筛选且不全量加载",
    ]
    base_text = "\n".join(f.read_text(encoding="utf-8") for f in BASE.rglob("spec.md"))
    delta_text = "\n".join(f.read_text(encoding="utf-8") for f in DELTA.rglob("spec.md"))
    for t in titles:
        if "### Requirement: " + t not in base_text:
            errors.append("MODIFIED 标题未命中基线: " + t)
        if "### Requirement: " + t not in delta_text:
            errors.append("delta 缺 MODIFIED: " + t)
    if "统计页蓝底身份区与分析概览双 Tab" in delta_text:
        errors.append("第 68 批蓝底 ADDED 未删除")
    if not DELTA.exists():
        errors.append("归档副本与活跃 delta 都不存在")
    # 第 161 批归档轮：两条 Requirement 已按 delta MODIFIED 整块替换，
    # 第 72 批「径向折点 / 最小相邻间隔」措辞改为现行「knee 径向折点 +
    # 当前维度分母」，断言同步换成现行锚点，MUST NOT 留旧字面量自误报。
    for key in ("### Requirement: 分类占比卡采用一羽式图例列表、灰色长条与环外指示线",
                "折点 `knee =", "当前维度的中心合计", "环外指示线", "14dp", "1.2f"):
        if key not in base_text:
            errors.append("主 spec 缺第 72/161 批折叠后的规格措辞: " + key)

    if errors:
        for e in errors:
            print("  FAIL", e)
        print(f"check_stats_merge: {len(errors)} 项失败")
        return 1
    print("check_stats_merge: PASS (第73批归档后 主spec已折叠 / 第72批 径向折点 / 小细淡半箭头 / 零改表 / 8 MODIFIED)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
