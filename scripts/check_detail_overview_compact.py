#!/usr/bin/env python3
"""第 120 批：明细顶部概览区压缩 静态契约（删冗余行 / 筛选上挪 / 三数成组）。"""
from version_contract import EXPECTED_VERSION, gradle_matches
import pathlib, sys
ROOT = pathlib.Path(__file__).resolve().parent.parent
MAIN = "app/src/main/java/com/zwz/offlineledger/"
def read(p): return (ROOT / p).read_text(encoding="utf-8")

def main():
    e = []
    ds = read(MAIN + "ui/detail/DetailScreen.kt")
    rf = read(MAIN + "data/paging/RecordFilter.kt")
    gradle = read("app/build.gradle.kts")
    build = read(".github/workflows/build.yml")
    release = read(".github/workflows/release.yml")
    test = read("app/src/test/java/com/zwz/offlineledger/data/DetailOverviewCurrencyTest.kt")

    # ---- 1：币种行整行删除（showOverview 要求 activeCount==0，是死分支） ----
    for s in ["全部币种（可在筛选中按币种查看）", "当前币种：", "不跨币种汇总"]:
        if s in ds:
            e.append("概览区 MUST NOT 再出现币种说明：" + s)
    if 'fun showMonthOverview(): Boolean' not in rf or 'activeCount() == 0' not in rf:
        e.append("showMonthOverview MUST 仍以 activeCount()==0 为前提（币种行删除的依据）")

    # ---- 2：概览态不再重复渲染 timeSummary（标题已体现时间） ----
    marker = "if (showOverview) {"
    if ds.count(marker) != 1:
        e.append("showOverview 分支不唯一，切片不可靠")
    else:
        overview_branch = ds.split(marker, 1)[1].split("} else {", 1)[0]
        if "text = timeSummary" in overview_branch:
            e.append("概览态 MUST NOT 再渲染 timeSummary（与顶部标题重复）")
        after = ds.split(marker, 1)[1]
        hidden_branch = after.split("} else {", 1)[1].split("\n    }\n    Box(", 1)[0]
        if "text = timeSummary" not in hidden_branch:
            e.append("隐藏态 MUST 保留 timeSummary 一行（承担范围/命中数/来自统计）")
        if "onFilter" in hidden_branch:
            e.append("隐藏态 MUST NOT 再放筛选按钮（已上挪标题行）")

    # ---- 3：标题自适应收窄 + 筛选按钮上挪 ----
    if ".widthIn(max = 160.dp)" not in ds:
        e.append("标题 MUST 改自适应宽度并设上限，不再 weight(1f) 撑满")
    if "Modifier.weight(1f).clickable(onClick = onPickMonth)" in ds:
        e.append("标题 MUST NOT 再 weight(1f)")
    if "import androidx.compose.ui.text.style.TextAlign" in ds:
        e.append("TextAlign import 应随居中标题一起移除")
    if ds.count("TextButton(onClick = onFilter)") != 1:
        e.append("筛选按钮 MUST 全局恰好一处（标题行），不能两态各一份")
    title = ds.split("var menuExpanded", 1)[1].split(marker, 1)[0]
    if "TextButton(onClick = onFilter)" not in title:
        e.append("筛选按钮 MUST 上挪到标题行")
    if "Spacer(Modifier.weight(1f))" not in title:
        e.append("标题组与右侧按钮之间 MUST 用 Spacer 撑开")

    # ---- 3：三数成组、稍突出但不撑大 ----
    if ds.count("OverviewAmount(") != 4:
        e.append("MUST 定义 1 个 OverviewAmount 并调用 3 次（支出/收入/结余）")
    for s in ["FontWeight.SemiBold", "MaterialTheme.typography.titleSmall",
              "formatCents(cents)", "Modifier.weight(1f)"]:
        if s not in ds:
            e.append("三数 MUST 用 titleSmall+SemiBold / formatCents / 等分：" + s)
    if "import androidx.compose.ui.text.font.FontWeight" not in ds:
        e.append("缺 FontWeight import")

    # ---- 交付契约 ----
    if not gradle_matches():
        e.append("版本号未升 " + EXPECTED_VERSION)
    if "class DetailOverviewCurrencyTest" not in test or test.count("@Test") < 3:
        e.append("新增 JVM 单测 MUST 锁死「概览可见时币种必为 null」")
    for wf, name in [(build, "build.yml"), (release, "release.yml")]:
        if "python3 scripts/check_detail_overview_compact.py" not in wf:
            e.append(name + " 未注册第 31 个静态脚本")

    if e:
        for x in e: print(" -", x)
        print("check_detail_overview_compact: FAIL (%d)" % len(e))
        return 1
    print("check_detail_overview_compact: PASS（删死分支币种行 / 概览态删重复时间行 / "
          "标题自适应+筛选上挪 / 三数一行成组 / 3单测 / 第31脚本 / " + EXPECTED_VERSION + "）")
    return 0

if __name__ == "__main__":
    sys.exit(main())
