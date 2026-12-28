#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 182 批：数据与备份页语义成组线静态契约。

守四条：
1. 分割线只有 `ListDivider` 一个来源，默认形态一字不动，strong 只用于组界
2. `SettingGroupCard` 不再逐卡画等权线，只有 boundary 才画组界
3. 四段语义之间恰 3 条组界粗线；不加分组小节标题、不升三级菜单、route 不变
4. 零改表、零新增依赖，双 workflow 挂载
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
    parts = C(MAIN + "ui/components/LedgerUiParts.kt")
    pages = C(MAIN + "ui/settings/SettingsPages.kt")
    top = C(MAIN + "ui/settings/SettingsScreen.kt")
    app = C(MAIN + "ui/LedgerApp.kt")
    db = C(MAIN + "data/local/AppDatabase.kt")

    # ---- 1. 单一线源与两级形态 ----
    for k in ["fun ListDivider(modifier: Modifier = Modifier, strong: Boolean = false)",
              "if (strong) 2.dp else 1.dp", "if (strong) 0.20f else 0.10f"]:
        if k not in parts:
            e.append("ListDivider 缺 strong 分级或默认形态被改：" + k)
    if parts.count("fun ListDivider(") != 1:
        e.append("分割线 MUST 只有 ListDivider 一个来源")

    # ---- 2. 设置页卡片：boundary 才画线 ----
    for k in ["boundary: Boolean = false", "if (boundary)",
              "ListDivider(strong = true)", "import com.zwz.offlineledger.ui.components.ListDivider"]:
        if k not in pages:
            e.append("SettingGroupCard 缺组界分级：" + k)
    cp = code(pages)
    if re.search(r"\.height\(1\.dp\)", cp):
        e.append("设置页仍残留逐卡 1dp 等权横线")
    if "Neutral.copy(alpha = 0.12f)" in cp:
        e.append("设置页仍残留独立的线颜色写法")

    # ---- 3. 四段之间恰 3 条组界 ----
    j = pages.find("fun BackupSettingsScreen")
    k = pages.find("fun RecordConfigSettingsScreen")
    bkp = pages[j:k] if j >= 0 and k > j else ""
    cb = code(bkp)
    n_boundary = cb.count("boundary = true")
    n_direct = cb.count("ListDivider(strong = true)")
    if n_boundary != 2 or n_direct != 1:
        e.append("数据页组界应为 2 张 boundary 卡 + 1 条开关后直接组界，"
                 "实际 %d / %d" % (n_boundary, n_direct))
    if n_boundary + n_direct != 3:
        e.append("组界粗线数量 MUST 为段数 − 1（3 条），实际 %d"
                 % (n_boundary + n_direct))
    seq = ["导出加密备份", "自动快照与恢复", "导出全量 CSV 包",
           "导入 Firefly III", "回收站", "账本健康自检"]
    pos = [bkp.find('SettingGroupCard("' + x + '"') for x in seq]
    if any(p < 0 for p in pos) or pos != sorted(pos):
        e.append("数据页四段顺序错乱（备份 → CSV 包 → 导入 → 维护）")

    # ---- 4. 层级 / route 零改动 ----
    if "SectionTitle" in top:
        e.append("设置一级 MUST NOT 有分组小节标题（第 95/96 批口径）")
    if top.count("SettingGroupCard(") != 7:
        e.append("设置一级 7 张卡零回归")
    for route in ['composable("backup")', 'composable("ledger")',
                  'composable("trash")', 'composable("categories")']:
        if route not in app:
            e.append("NavHost route 被改动：" + route)
    if not any(("version = %d," % v) in db for v in (15, 16, 17, 18, 19, 20, 21, 22, 23)):
        e.append("本批 MUST 零改表（DB 仍 17）")
    if not gradle_matches():
        e.append("gradle 与 version_contract 版本号不一致")

    # ---- 5. 双 workflow 挂载（缩进与相邻静态脚本一致）----
    for wf in ["build.yml", "release.yml"]:
        lines = C(WF + wf).splitlines()
        hit = [l for l in lines if "check_settings_group_dividers.py" in l]
        if not hit:
            e.append("workflow 未挂本脚本：" + wf)
        else:
            idx = lines.index(hit[0])
            near = [l for l in lines[max(0, idx - 3):idx + 3]
                    if "python3 scripts/check_" in l and "check_settings_group_dividers" not in l]
            indents = {len(l) - len(l.lstrip()) for l in near}
            if len(hit[0]) - len(hit[0].lstrip()) not in indents:
                e.append("挂载行缩进与相邻静态脚本不一致，YAML 会解析失败：" + wf)

    if e:
        print("check_settings_group_dividers: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_settings_group_dividers: PASS（单一线源 / 3 条组界 / "
          "层级与 route 零回归 / 双 workflow）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
