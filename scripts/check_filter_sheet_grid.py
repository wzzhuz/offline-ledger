#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 182 批：筛选面板统一行壳与分段静态契约。

守四条：
1. 全部维度走 `FilterRowShell`（52dp 标签列 + ≥40dp 行高），输入为无外框单元
2. 段界用 `ListDivider(strong = true)`，段内行组件不再各自画细线
3. 月份 / 时间模式说明归位到时间快捷段块内，文案与筛选条件语义零改动
4. 双 workflow 挂载、版本单一真相
"""
import pathlib
import re
import sys

from version_contract import gradle_matches

BASE = pathlib.Path(__file__).resolve().parents[1]
MAIN = "app/src/main/java/com/zwz/offlineledger/"
WF = ".github/workflows/"


def C(rel):
    p = BASE / rel
    return p.read_text(encoding="utf-8") if p.is_file() else ""


def code(text):
    """只取代码行：注释里出现的结构名词不该被当成实现残留。"""
    return "\n".join(
        l for l in text.splitlines()
        if not l.lstrip().startswith("*") and not l.lstrip().startswith("//")
    )


def main():
    e = []
    fs = C(MAIN + "ui/detail/FilterSheet.kt")
    cf = code(fs)
    parts = C(MAIN + "ui/components/LedgerUiParts.kt")

    # ---- 1. 正面：单一行壳 + 无外框输入 ----
    for k in ["private fun FilterRowShell(", "content: @Composable RowScope.() -> Unit",
              "Modifier.width(52.dp)", "heightIn(min = 40.dp)",
              "private fun ChipRow(", "private fun PickRow(",
              "private fun DateRangeRow(", "private fun CompactField(",
              "BasicTextField(", "onFocusChanged { focused = it.isFocused }",
              "import com.zwz.offlineledger.ui.components.ListDivider"]:
        if k not in cf:
            e.append("筛选面板缺统一行壳 / 无外框输入锚点：" + k)
    if "fun ListDivider(modifier: Modifier = Modifier, strong: Boolean = false)" not in parts:
        e.append("全站分割线单一来源缺 strong 分级")
    if cf.count("FilterRowShell(") < 8:
        e.append("主体维度 MUST 全部经 FilterRowShell（含 ChipRow / PickRow / DateRangeRow）")

    # ---- 2. 反面：旧形态不许回来 ----
    for bad in ["ThinLine", "OutlinedTextField", "DecorationBox", "contentPadding",
                "androidx.compose.material3.OutlinedTextField"]:
        if bad in cf:
            e.append("筛选面板残留已证伪形态：" + bad)
    fixed = [v for v in re.findall(r"\.height\(\s*(\d+)\.dp\s*\)", cf) if v not in ("1", "2")]
    if fixed:
        e.append("输入框 MUST NOT 用固定 height（§3 T1 已证伪）：" + ",".join(fixed))
    if "height(56" in cf or "height(48" in cf:
        e.append("输入框 MUST NOT 回到官方 56dp / 48dp 固定高")

    # ---- 3. 分段：3 段 2 条组界、段内不画线 ----
    n_strong = cf.count("ListDivider(strong = true)")
    if n_strong != 2:
        e.append("时间 / 条件 / 文本三段应有 2 条组界粗线，实际 %d" % n_strong)
    if cf.count("ListDivider()") != 2:
        e.append("标题下细线与底部按钮行前细线应各 1 条")
    for comp in ["private fun ChipRow(", "private fun PickRow(", "private fun DateRangeRow("]:
        i = cf.find(comp)
        seg = cf[i:cf.find("\n}\n", i) + 3] if i >= 0 else ""
        if "ListDivider" in seg or "ThinLine" in seg:
            e.append("行组件内 MUST NOT 自己画分割线：" + comp)

    # ---- 4. 月份说明归位（文案一字不改）----
    for k in ["全部记录：跨月一屏到底，顶部月份条只作定位",
              "自定义范围：按起止日期过滤", "快捷段：按所选范围过滤",
              "按月：跟随顶部 ‹ › 切月，可与账户 / 分类 / 标签组合",
              "；时间模式独立于其它筛选条件，不会被自动改写"]:
        if k not in fs:
            e.append("时间模式说明文案 MUST NOT 改动：" + k)
    p_hint = cf.find("时间模式独立于其它筛选条件")
    p_preset = cf.find("timePreset(key, initial.yearMonth)")
    p_account = cf.find('PickRow("账户"')
    p_first_strong = cf.find("ListDivider(strong = true)")
    if not (0 <= p_preset < p_hint < p_first_strong < p_account):
        e.append("月份说明 MUST 收进时间快捷段块内作段末小字、后接组分隔")

    # ---- 5. 条件语义零改动锚点 ----
    for k in ['PickRow("标签"', 'PickRow("分类"', "TagFilterSheet(", "tagDao.active()",
              "produceState", "AccountSelectDialog(", "showArchivedBadge = true",
              "activeCount()", "timePreset(", "FilterValues(", "parseCents(minText)",
              "parseCents(maxText)", "categoryDisplayName = displayName",
              "tagText.trim()", "allMonths = allMonths", "toUtcMillis()",
              "toDateInt()"]:
        if k not in fs:
            e.append("筛选条件 / 回填 / 日期口径锚点被改：" + k)
    if not gradle_matches():
        e.append("gradle 与 version_contract 版本号不一致")

    # ---- 6. 双 workflow 挂载（缩进与相邻静态脚本一致）----
    for wf in ["build.yml", "release.yml"]:
        lines = C(WF + wf).splitlines()
        hit = [l for l in lines if "check_filter_sheet_grid.py" in l]
        if not hit:
            e.append("workflow 未挂本脚本：" + wf)
        else:
            idx = lines.index(hit[0])
            near = [l for l in lines[max(0, idx - 3):idx + 3]
                    if "python3 scripts/check_" in l and "check_filter_sheet_grid" not in l]
            indents = {len(l) - len(l.lstrip()) for l in near}
            if len(hit[0]) - len(hit[0].lstrip()) not in indents:
                e.append("挂载行缩进与相邻静态脚本不一致，YAML 会解析失败：" + wf)

    if e:
        print("check_filter_sheet_grid: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_filter_sheet_grid: PASS（统一行壳 / 无外框输入 / "
          "三段两组界 / 月份说明归位 / 条件语义零回归 / 双 workflow）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
