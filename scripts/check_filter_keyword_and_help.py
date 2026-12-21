#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 183 批：时间说明归关于页 + 跨字段关键词 静态契约。

守四条：
1. 面板 MUST NOT 再承载时间模式说明小字，语义由 AppFacts 单一真相经关于页呈现；
   第 182 批活跃 delta / 主 spec 正文 / check_filter_sheet_grid.py 均已按 §7.119 翻转留痕
2. keywordQuery 五处同步（activeCount / applyFilter / clearField / chips / 面板回填）
   + FilterField.KEYWORD / FilterValues / RecordPagingSource 传参
3. 跨字段关键词走 pagedFiltered 同一条 SQL 的三字段 OR LIKE，零新增 SQL 出口 / FTS / 前端 filter
4. 纯 JVM 单测 + 双 workflow 挂载、版本单一真相
"""
import pathlib
import re
import sys

from version_contract import gradle_matches

BASE = pathlib.Path(__file__).resolve().parents[1]
MAIN = "app/src/main/java/com/zwz/offlineledger/"
WF = ".github/workflows/"
ACTIVE_DELTA = ("openspec/changes/polish-settings-grouping-and-filter-sheet/"
                "specs/reporting-ui/spec.md")


def C(rel):
    p = BASE / rel
    return p.read_text(encoding="utf-8") if p.is_file() else ""


def code(text):
    """只取代码行：注释里的结构名词不该被当成实现残留。"""
    return "\n".join(
        l for l in text.splitlines()
        if not l.lstrip().startswith(("*", "//", "/*"))
    )


def main():
    e = []
    fs = C(MAIN + "ui/detail/FilterSheet.kt")
    cf = code(fs)
    facts = C(MAIN + "core/AppFacts.kt")
    rf = C(MAIN + "data/paging/RecordFilter.kt")
    dao = C(MAIN + "data/local/dao/RecordDao.kt")
    paging = C(MAIN + "data/paging/RecordPagingSource.kt")
    vm = C(MAIN + "ui/detail/DetailViewModel.kt")
    screen = C(MAIN + "ui/detail/DetailScreen.kt")
    master = C("openspec/specs/reporting-ui/spec.md")
    delta = C(ACTIVE_DELTA)
    old_guard = C("scripts/check_filter_sheet_grid.py")
    test = C("app/src/test/java/com/zwz/offlineledger/data/RecordFilterKeywordTest.kt")

    # ---- 1. 说明归关于页（第 183 批翻转）----
    fstart = facts.find('"明细时间模式" to ')
    seg = facts[fstart:]
    nxt = seg.find('\n        "')
    seg = seg[:nxt] if nxt >= 0 else seg[:600]
    for k in ["筛选面板的时间快捷段四枚", "当前月跟随顶部", "近3月与今年",
              "全部跨月一屏到底", "自定义起止范围是独立一态",
              "时间模式独立于其它筛选条件，不会被自动改写"]:
        if k not in seg:
            e.append("AppFacts 明细时间模式缺快捷段语义：" + k)
    if facts.count('"明细时间模式" to ') != 1:
        e.append("关于页机制速查 MUST 只有一份『明细时间模式』文案")
    for bad in ["时间模式独立于其它筛选条件", "全部记录：跨月一屏到底",
                "自定义范围：按起止日期过滤", "快捷段：按所选范围过滤",
                "按月：跟随顶部 ‹ › 切月"]:
        if bad in cf:
            e.append("筛选面板 MUST NOT 再承载时间模式说明小字：" + bad)
    for k in ["口径翻转留痕（第 183 批", "面板 MUST NOT 承载时间模式说明小字",
              "说明不在面板、关于页可查（第 183 批修订）"]:
        if k not in delta:
            e.append("第 182 批活跃 delta 未当场修订 / 缺翻转留痕：" + k)
    # 契约区 = 留痕段之前；留痕段里引用旧结论是允许的，不算留旧契约。
    contract = delta.split("## 口径翻转留痕", 1)[0]
    if "时间模式说明 SHALL 收进时间快捷段块内作为段末一行小字" in contract:
        e.append("第 182 批活跃 delta 契约区仍留旧结论")
    if "面板 MUST NOT 承载时间模式说明小字" not in master:
        e.append("主 spec 同名 Requirement 正文 MUST 整块替换（§7.120）")
    if "时间模式说明 SHALL 收进时间快捷段块内作为段末一行小字" in master:
        e.append("主 spec 仍留旧说明归属契约")
    for k in ["第 183 批翻转", "锁面板无说明"]:
        if k not in old_guard:
            e.append("check_filter_sheet_grid.py 缺翻转留痕：" + k)
    for bad in ["；时间模式独立于其它筛选条件，不会被自动改写",
                "月份说明 MUST 收进时间快捷段块内作段末小字"]:
        if bad in old_guard:
            e.append("check_filter_sheet_grid.py 仍锁旧说明文案：" + bad)

    # ---- 2. keywordQuery 五处同步 ----
    sync = [
        ("RecordFilter.activeCount", rf, "counterpartyQuery, descriptionQuery, tagName, keywordQuery"),
        ("RecordFilter.clearField", rf, "FilterField.KEYWORD -> copy(keywordQuery = null)"),
        ("FilterField 枚举", rf, "RANGE, PERIOD, KEYWORD"),
        ("FilterValues", vm, "val keywordQuery: String? = null"),
        ("applyFilter", vm, "keywordQuery = v.keywordQuery"),
        ("RecordPagingSource", paging, "keywordQuery = filter.keywordQuery"),
        ("面板回填", fs, "mutableStateOf(initial.keywordQuery ?: \"\")"),
        ("FilterValues 构造", fs, "keywordQuery = keywordText.trim()"),
        ("buildFilterChips", screen, 'FilterChipInfo(FilterField.KEYWORD, "关键词：$it")'),
    ]
    for label, txt, anchor in sync:
        if anchor not in txt:
            e.append("关键词漏改一处（%s）：%s" % (label, anchor))
    if 'FilterRowShell("关键词")' not in cf:
        e.append("筛选面板缺独立关键词行")
    if 'hint = "对方 / 备注 / 描述"' not in cf:
        e.append("关键词行 hint 应提示覆盖三字段")
    if cf.count("FilterRowShell(") < 9:
        e.append("文本段应在三行单字段输入之前加一行关键词（行壳总数 ≥9）")

    # ---- 3. SQL 单一出口与三字段 OR ----
    for k in ["(:keywordQuery IS NULL OR (",
              "COALESCE(r.counterparty, '') LIKE '%' || :keywordQuery || '%'",
              "COALESCE(r.note, '')        LIKE '%' || :keywordQuery || '%'",
              "COALESCE(r.description, '') LIKE '%' || :keywordQuery || '%'",
              "tagName: String?, keywordQuery: String?"]:
        if k not in dao:
            e.append("pagedFiltered 缺跨字段关键词短路 / 参数：" + k)
    if dao.count("suspend fun pagedFiltered(") != 1:
        e.append("MUST NOT 新增第二条 SQL 出口")
    cdao = code(dao)
    for bad in ["FTS", "fts4", "fts5", "MATCH(", "keywordSuggestions"]:
        if bad in cdao or bad in cf:
            e.append("MUST NOT 引入 FTS / 关键词联想：" + bad)
    if re.search(r"rows\.filter\s*\{", cf):
        e.append("MUST NOT 在前端对已加载分页结果做 filter（踩坑清单 §3.2）")

    # ---- 4. 单测、版本、双 workflow ----
    if "class RecordFilterKeywordTest" not in test or test.count("@Test") < 3:
        e.append("RecordFilter 纯 JVM 单测 MUST 覆盖关键词计数 / 独立清除 / 清空筛选零回归")
    if not gradle_matches():
        e.append("gradle 与 version_contract 版本号不一致")
    for wf in ["build.yml", "release.yml"]:
        lines = C(WF + wf).splitlines()
        hit = [l for l in lines if "check_filter_keyword_and_help.py" in l]
        if not hit:
            e.append("workflow 未挂本脚本：" + wf)
        else:
            idx = lines.index(hit[0])
            near = [l for l in lines[max(0, idx - 3):idx + 3]
                    if "python3 scripts/check_" in l and "check_filter_keyword_and_help" not in l]
            indents = {len(l) - len(l.lstrip()) for l in near}
            if len(hit[0]) - len(hit[0].lstrip()) not in indents:
                e.append("挂载行缩进与相邻静态脚本不一致，YAML 会解析失败：" + wf)

    if e:
        print("check_filter_keyword_and_help: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_filter_keyword_and_help: PASS（说明归关于页 + 活跃 delta 翻转留痕 / "
          "关键词五处同步 / 单条 SQL 三字段 OR / 纯 JVM 单测 / 双 workflow）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
