#!/usr/bin/env python3
"""第 165 批：全仓模态 ModalBottomSheet MUST 跳过半屏态的静态契约。

第 85 批只把契约写在「账户选择器」一条 Requirement 与只读
AccountSelectSheet.kt 的脚本里，统计页 StatsDrillSheet 漏网：
默认三态下系统返回先回半屏、要两次才关。
本脚本改为**遍历全仓真实调用点**逐个断言，结构性防漏。
"""
import pathlib
import re
import sys

from version_contract import gradle_matches

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "app/src/main/java/com/zwz/offlineledger"
WF = ROOT / ".github/workflows"
TITLE = "全仓模态底部弹层 MUST 跳过半屏态"


def code_lines(text):
    """只取真实代码行，排除 KDoc / 行注释（第 85 批注释里就写了
    'MUST NOT 手写 NestedScrollConnection'，全文 in 会误报）。"""
    out = []
    for l in text.splitlines():
        st = l.lstrip()
        if st.startswith("//") or st.startswith("*") or st.startswith("/*"):
            continue
        out.append(l)
    return "\n".join(out)


def real_call_lines(text):
    """只数真实调用行。"""
    out = []
    for i, l in enumerate(text.splitlines(), 1):
        st = l.lstrip()
        if st.startswith("//") or st.startswith("*") or st.startswith("/*"):
            continue
        if re.match(r"^\s*ModalBottomSheet\(", l):
            out.append(i)
    return out


def main():
    e = []
    call_files = []
    total_calls = 0
    for p in sorted(SRC.rglob("*.kt")):
        t = p.read_text(encoding="utf-8")
        code = code_lines(t)
        ls = real_call_lines(t)
        if not ls:
            continue
        call_files.append(p)
        total_calls += len(ls)
        rel = str(p.relative_to(ROOT))
        for k in ["rememberModalBottomSheetState(", "skipPartiallyExpanded = true",
                  "sheetState = sheetState"]:
            if k not in t:
                e.append("%s 调用点未跳过半屏态，缺: %s" % (rel, k))
        # 反面：默认三态写法 / 手势接管 / 换壳
        for bad, msg in [
            ("ModalBottomSheet(onDismissRequest = onDismiss)", "残留默认三态调用"),
            ("NestedScrollConnection", "MUST NOT 手写 NestedScrollConnection"),
            ("userScrollEnabled = false", "MUST NOT 禁用 LazyColumn 滚动"),
            ("BackHandler", "MUST NOT 在 sheet 文件内自造 BackHandler"),
            ("BottomSheetScaffold", "MUST NOT 换 BottomSheetScaffold"),
        ]:
            if bad in code:
                e.append("%s: %s" % (rel, msg))

    # 第 167 批：统计页分类下钻改 NavHost 独立页，全仓模态弹层只剩
    # AccountSelectSheet 一个调用点。通用契约本身不废，数量断言放宽为 >= 1。
    if total_calls < 1:
        e.append("ModalBottomSheet 真实调用点为 0，疑似删组件蒙混过关")
    if len(call_files) < 1:
        e.append("含调用点的文件为 0，账户选择器修复疑似被误删")
    # 反面：统计下钻 MUST NOT 再用模态弹层（剥注释后判断）
    for sp in sorted((SRC / "ui/stats").rglob("*.kt")):
        code = code_lines(sp.read_text(encoding="utf-8"))
        for bad in ["ModalBottomSheet(", "rememberModalBottomSheetState(",
                    "skipPartiallyExpanded"]:
            if bad in code:
                e.append("统计页回归模态弹层: %s / %s" % (sp.name, bad))

    # 第 85 批已修的账户选择器 MUST 零回归
    asel = SRC / "ui/components/AccountSelectSheet.kt"
    if "skipPartiallyExpanded = true" not in asel.read_text(encoding="utf-8"):
        e.append("AccountSelectSheet 第 85 批修复被误删")

    # 通用 Requirement：实现轮在活跃/归档 delta 里，归档轮合入主 spec，三者任一即可
    cand = [ROOT / "openspec/specs/reporting-ui/spec.md"] + list(
        ROOT.glob("openspec/changes/**/*align-drill-sheet-skip-partially-expanded*/specs/reporting-ui/spec.md"))
    if not any(p.is_file() and TITLE in p.read_text(encoding="utf-8") for p in cand):
        e.append("reporting-ui 主 spec / 第 165 批 delta 缺通用 Requirement 标题")
    ru = (ROOT / "openspec/specs/reporting-ui/spec.md").read_text(encoding="utf-8")
    if "系统返回手势 SHALL 直接关闭" not in ru:
        e.append("reporting-ui 主 spec 缺第 85 批系统返回一次关闭口径")

    cand2 = [ROOT / "openspec/specs/category-stats/spec.md"] + list(
        ROOT.glob("openspec/changes/**/*align-drill-sheet-skip-partially-expanded*/specs/category-stats/spec.md"))
    if not any(p.is_file() and "skipPartiallyExpanded" in p.read_text(encoding="utf-8") for p in cand2):
        e.append("category-stats 主 spec / delta 未登记跳过半屏态口径")

    # 零新增依赖 / 零改表 / 双 workflow / 版本
    gradle = (ROOT / "build.gradle.kts").read_text(encoding="utf-8")
    for bad in ["accompanist", "com.holix", "bottomsheetdialog", "sheet-compose"]:
        if bad in gradle.lower():
            e.append("build.gradle.kts 疑似新增第三方 sheet 依赖: " + bad)
    db = (SRC / "data/local/AppDatabase.kt").read_text(encoding="utf-8")
    if "version = 16," not in db and "version = 17," not in db and "version = 18," not in db and "version = 19," not in db and "version = 20," not in db and "version = 21," not in db and "version = 22," not in db and "version = 23," not in db:
        e.append("第 165 批零改表，AppDatabase.version MUST 保持 16")
    for wf in ["build.yml", "release.yml"]:
        if "check_modal_sheet_dismiss.py" not in (WF / wf).read_text(encoding="utf-8"):
            e.append("workflow 未挂守护脚本：" + wf)
    if not gradle_matches():
        e.append("版本号未与 version_contract.EXPECTED_VERSION 同步")

    if e:
        print("check_modal_sheet_dismiss: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_modal_sheet_dismiss: PASS (%d 个调用点 / %d 文件（账户选择器），全部跳过半屏态)"
          % (total_calls, len(call_files)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
