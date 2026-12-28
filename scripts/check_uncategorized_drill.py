#!/usr/bin/env python3
"""第 167 批真机回归修正：未分类分类流水 MUST 可见，且用显式三态 + nullable 贯通。

架构约束（防腐化）：
- DAO 投影的非空 Long 把 NULL 兜成 0，MUST 在 DAO → VM 边界一次性还原成 null；
- MUST NOT 把 0 升格成「未分类常量」写进契约（技术债固化）；
- 下钻目标 MUST 显式三态，MUST NOT 用 nullable id 兼任「未打开」；
- 下钻 SQL MUST 用 IS NULL 分支，MUST NOT 用 `= 0` 查真实 NULL 数据。
"""
import sys
from pathlib import Path
from version_contract import gradle_matches

BASE = Path(__file__).resolve().parents[1]
SRC = BASE / "app/src/main/java/com/zwz/offlineledger"
WF = BASE / ".github/workflows"


def C(rel):
    q = SRC / rel
    return q.read_text(encoding="utf-8") if q.is_file() else ""


def code_only(text):
    # 第 155 / 167 批教训：KDoc 里的「MUST NOT」是留痕，不是残留调用。
    out = []
    for l in text.splitlines():
        st = l.lstrip()
        if st.startswith(("//", "*", "/*")):
            continue
        out.append(l)
    return "\n".join(out)


def main():
    e = []
    ref = C("core/CategoryRef.kt")
    target = C("ui/stats/DrillTarget.kt")
    vm = C("ui/stats/StatsViewModel.kt")
    stats = C("ui/stats/StatsScreen.kt")
    drill = C("ui/stats/StatsDrillScreen.kt")
    charts = C("engine/ChartData.kt")
    policy = C("engine/ShareSlicePolicy.kt")
    dao = C("data/local/dao/RecordDao.kt")
    donut = C("ui/charts/DonutChart.kt")
    db = C("data/local/AppDatabase.kt")

    # ---- 正面：唯一边界归一化出口 ----
    for k in ["object CategoryRef", "fun fromRowId(id: Long): Long?",
              "id.takeIf { it != 0L }"]:
        if k not in ref:
            e.append("CategoryRef 缺边界归一化锚点：" + k)

    # ---- 正面：显式三态 ----
    for k in ["sealed interface DrillTarget", "data object None",
              "data class Category(val id: Long)", "data object Uncategorized"]:
        if k not in target:
            e.append("DrillTarget 缺三态分支：" + k)

    # ---- 正面：nullable 贯通 ----
    for k in ["val drillTarget: DrillTarget = DrillTarget.None",
              "fun openSliceRows(categoryId: Long?",
              "DrillTarget.Uncategorized",
              "CategoryRef.fromRowId(it.categoryId)",
              ".toCategorySums()", ".toCategorySumMap()",
              "Map<Long?, Long>", "val target = s.drillTarget",
              "is DrillTarget.Category -> target.id",
              "DrillTarget.Uncategorized -> null",
              "DrillTarget.None -> return",
              "if (_state.value.drillTarget != target) return"]:
        if k not in vm:
            e.append("StatsViewModel 缺 nullable 贯通锚点：" + k[:54])
    for k in ["settlements: Map<Long?, Long>", "settlements[s.id]"]:
        if k not in charts:
            e.append("ChartData.netSlices 缺 null 键抵扣锚点：" + k)
    for k in ["Map<Long?, Long>", "fun incomeDeductions("]:
        if k not in policy:
            e.append("ShareSlicePolicy 缺 nullable 键锚点：" + k)

    # ---- 正面：下钻 SQL 的 IS NULL 分支与可空形参 ----
    for k in [":categoryId IS NULL AND r.categoryId IS NULL",
              ":rootId IS NULL AND r.rootCategoryId IS NULL",
              "categoryId: Long?, limit: Int", "rootId: Long?, limit: Int",
              "r.type = :typeFilter", "LIMIT :limit", "excludeFromStats = 0"]:
        if k not in dao:
            e.append("RecordDao 下钻 SQL 缺锚点：" + k)

    # ---- 正面：点扇区不再吞掉 null；明细行文案；图例 null 分支保留 ----
    if "vm.openSliceRows(sl.id, isRoot, sl.name)" not in stats:
        e.append("StatsScreen 未把 null 当合法未分类目标传下去")
    card = C("ui/components/RecordListRowCard.kt")
    if '?: "未分类"' not in card:
        e.append("公共流水行未把无分类显示成「未分类」（第 168 批收口）")
    if "if (cid != null)" not in donut:
        e.append("DonutChart 图例的 nullable 分支被破坏")

    # ---- 反面：哨兵 / 一字段两义 / 假修（全部剥注释后判断） ----
    for name, text in [("StatsViewModel", vm), ("StatsScreen", stats),
                       ("StatsDrillScreen", drill), ("DrillTarget", target),
                       ("CategoryRef", ref)]:
        code = code_only(text)
        if "drillCategoryId" in code:
            e.append(name + " 残留一字段两义的 drillCategoryId")
        for bad in ["UNCATEGORIZED_ID", "ID = 0L", "ChartSlice(0L",
                    "key(it) ?: 0L", "key ?: 0L"]:
            if bad in code:
                e.append(name + " 残留 0 哨兵 / 未分类常量：" + bad)
    if "?: 0L" in code_only(policy):
        e.append("ShareSlicePolicy 仍把空 key 折成 0L 哨兵")
    if "val id = sl.id ?: return" in code_only(stats):
        e.append("StatsScreen 仍把未分类扇区点击吞掉")
    if '?: "转账"' in code_only(drill):
        e.append("分类流水独立页仍把无分类显示成「转账」")
    for bad in ["AND r.categoryId = :categoryId AND",
                "AND r.rootCategoryId = :rootId AND"]:
        if bad in dao:
            e.append("下钻 SQL 仍是旧的等值单分支：" + bad[:40])

    # ---- 零改表 / 版本 / 双 workflow ----
    if "LIMIT :limit OFFSET :offset" not in dao:
        e.append("第 168 批：两条下钻 SQL MUST 加 OFFSET :offset")
    if "version = 16," not in db and "version = 17," not in db and "version = 18," not in db and "version = 19," not in db and "version = 20," not in db and "version = 21," not in db and "version = 22," not in db and "version = 23," not in db:
        e.append("本批零改表，AppDatabase.version MUST 保持 16")
    if not gradle_matches():
        e.append("版本号未与 version_contract.EXPECTED_VERSION 同步")
    for wf in ["build.yml", "release.yml"]:
        if "check_uncategorized_drill.py" not in (WF / wf).read_text(encoding="utf-8"):
            e.append("workflow 未挂守护脚本：" + wf)

    if e:
        print("check_uncategorized_drill: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_uncategorized_drill: PASS（边界归一化 / 三态 / IS NULL 分支 / "
          "无 0 哨兵 / nullable 抵扣键）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
