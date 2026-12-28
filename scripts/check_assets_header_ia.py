#!/usr/bin/env python3
"""第 110 批：资产页顶部信息层级 静态契约。

判据：参考一羽的「左净资产 / 右总资产·总负债 / 下面总结行」层级，
但 MUST NOT 借它的整块高饱和蓝底，也 MUST NOT 借跨币种单一总数。
"""
from version_contract import EXPECTED_VERSION, gradle_matches
import pathlib, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
MAIN = "app/src/main/java/com/zwz/offlineledger/"


def read(p):
    return (ROOT / p).read_text(encoding="utf-8")


def main():
    e = []
    a = read(MAIN + "ui/assets/AssetsScreen.kt")
    i = a.index("private fun AssetHeader(")
    j = a.index("/** 分组头：蓝色小竖条", i)
    seg = a[i:j]
    facts = read(MAIN + "core/AppFacts.kt")
    about = read(MAIN + "ui/settings/AboutScreen.kt")

    # ---- 1A：左净资产 / 右总资产·总负债 ----
    for k in ['" · 净资产"', 'formatCents(g.netCents)', 'headlineMedium',
              '"总资产  " + formatCents(g.assetsCents)',
              '"总负债  -" + formatCents(g.liabilitiesCents)',
              'LedgerColors.ExpenseRed']:
        if k not in seg:
            e.append("缺左/右金额布局: " + k)
    if 'Modifier.weight(1f)' not in seg:
        e.append("左侧净资产 MUST 用 weight 占主位")
    if 'horizontalAlignment = Alignment.End' not in seg:
        e.append("右侧两行 MUST 右对齐")

    # ---- 逐币种，MUST NOT 跨币种合并 ----
    if 'state.groups.forEach' not in seg:
        e.append("MUST 逐币种 groups.forEach，不许汇总成单一净资产总数")
    if 'state.groups.sumOf' in seg or 'groups.map { it.netCents }.sum()' in seg:
        e.append("MUST NOT 把各组 netCents 相加")
    spec = read("openspec/specs/reporting-ui/spec.md")
    if 'MUST NOT 显示把所有币种加在一起的单一「净资产」总数' not in spec:
        e.append("基线「按币种分组且移除单一净资产总数」被改动")

    # ---- 中性卡片，MUST NOT 整块高饱和蓝底 ----
    if 'LedgerColors.CardSurface, RoundedCornerShape(16.dp)' not in seg:
        e.append("MUST 用中性 CardSurface 圆角卡")
    if 'background(LedgerColors.Primary' in seg or 'background(MaterialTheme.colorScheme.primary,' in seg:
        e.append("MUST NOT 使用整块高饱和蓝底")

    # ---- 总结行在金额区下面 ----
    for k in ['ListDivider()', '" 个账户"', '" 个已归档"', '" · 未到期分期 "',
              'state.unbilledByAccount.values.sum()', 'formatCents(unbilledTotal)']:
        if k not in seg:
            e.append("缺总结行: " + k)
    if seg.index('state.groups.forEach') > seg.index('ListDivider()'):
        e.append("总结行 MUST 在金额区下面")

    # ---- 隐藏金额：全部金额走 formatCents 单一出口 ----
    if seg.count('formatCents(') < 4:
        e.append("净资产 / 总资产 / 总负债 / 未到期 MUST 全走 formatCents 同步遮蔽")
    if 'AmountMask.hidden' not in seg or 'prefs.hideAmounts = v' not in seg:
        e.append("⋮ 隐藏金额 MUST 同时写 prefs 与 AmountMask")
    if 'import com.zwz.offlineledger.ui.components.AmountMask' not in a:
        e.append("缺 AmountMask import")

    # ---- 2A（第 200 批翻转）：低频全收 ⋮、右下 FAB 撤销（挡列表末行） ----
    for k in ['Icons.Filled.MoreVert', 'DropdownMenu(', '"新增账户"',
              '"含已归档"', '"记一笔优先排序 ›"', '"隐藏金额"', 'onAddAccount']:
        if k not in seg:
            e.append("⋮ 菜单缺项: " + k)
    if '"+ 新增"' in a:
        e.append("头部 MUST NOT 再留「+ 新增」文字按钮")
    for k in ['FloatingActionButton(', 'Alignment.BottomEnd',
              'contentDescription = "新增账户"']:
        if k in a:
            e.append("第 200 批 MUST NOT 再渲染右下 FAB / 旧无障碍标签: " + k)
    if 'onAddAccount = { addError = null; showAdd = true }' not in a:
        e.append("AssetHeader 调用点 MUST 传 onAddAccount 且清掉新建错误")
    # 底栏中央「记一笔」FAB 零回归
    app = read(MAIN + "ui/LedgerApp.kt")
    if 'contentDescription = "记一笔"' not in app:
        e.append("全局记一笔 FAB 被改动")

    # ---- 3A：图标规格写进 AppFacts，关于页引用 ----
    # 第 134 批：图标改「同目录可选明文伴随包」，旧「不进加密备份」结论翻转。
    for k in ['"自定义账户图标规格"', '128×128', '透明底纯图形', '保留原色',
              '导入图标不进加密主备份']:
        if k not in facts:
            e.append("AppFacts 缺图标规格: " + k)
    if 'AppFacts.MECHANISMS' not in about:
        e.append("关于页 MUST 引用 AppFacts.MECHANISMS（单一真相）")
    if 'AccountCustomIcons' in facts:
        e.append("AppFacts MUST 保持纯 JVM，不许引 Android 类")
    custom = read(MAIN + "ui/assets/AccountCustomIcons.kt")
    if 'GLYPH_R' in custom:
        e.append("第 111 批 1A MUST NOT 再把自定义图标染成单一深灰")
    if 'SIZE = 128' not in custom or 'require(transparent > 0)' not in custom:
        e.append("同规格重绘与透明底校验 MUST 保持")
    if 'coverage >= 0.80' not in custom or 'whiteRatio >= 0.40' not in custom:
        e.append("第 111 批 2A 白圆底检测 MUST 在位")

    # ---- 版本与文档 ----
    if not gradle_matches():
        e.append("版本号未升 " + EXPECTED_VERSION)
    for f, k in [("openspec/project.md", "第 110 批"),
                 ("docs/页面优化经验与避坑指南.md", "§7.90"),
                 ("openspec/specs/reporting-ui/spec.md", "资产页顶部信息层级"),
                 ("openspec/changes/archive/2026-12-02-assets-header-ia/proposal.md", "左净资产")]:
        if not (ROOT / f).is_file() or k not in read(f):
            e.append("文档未登记: " + f)
    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_assets_header_ia.py" not in read(wf):
            e.append(wf + " 未挂新脚本")

    if e:
        for x in e:
            print("  FAIL", x)
        print("check_assets_header_ia: %d 项失败" % len(e))
        return 1
    print("check_assets_header_ia: PASS（左净资产/右总资产总负债 / 逐币种不合并 / 中性卡 / 总结行 / ⋮四项收口 / 无右下FAB / 图标规格单一真相 / " + EXPECTED_VERSION + "）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
