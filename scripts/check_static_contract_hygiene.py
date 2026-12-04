#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 139 批：静态契约卫生防回归。

守三条：
1. 版本号单一真相（由 check_version_single_source.py 主查，这里复核）
2. 三处示范断言 MUST NOT 退回锁死中文展示文案
3. 生成的 pyc MUST NOT 进仓库；卫生规范与待确认清单 MUST 存在
"""
import os, re, sys
from pathlib import Path
from version_contract import EXPECTED_VERSION

BASE = Path(__file__).resolve().parents[1]
S = BASE / "scripts"


def C(p):
    q = BASE / p
    return q.read_text(encoding="utf-8") if q.is_file() else ""


def main():
    e = []

    # ---- 1. 三处示范：结构锚点在、旧文案锁不在 ----
    cases = [
        ("check_preset_category_sync.py", '"补充预制分类"',
         'onOpen("preset-sync")'),
        ("check_preset_icon_sources.py", '"未收录的"',
         "AccountCustomIcons"),
        ("check_billing_cycle.py", '"按账单周期查看"',
         "billingDay"),
    ]
    for f, bad, good in cases:
        t = C("scripts/" + f)
        if bad in t:
            e.append("%s 退回锁死中文展示文案 %s" % (f, bad))
        if good not in t:
            e.append("%s 缺结构锚点 %s" % (f, good))

    # ---- 2. 规范与清单 MUST 存在 ----
    for p, key in [("docs/静态契约卫生规范.md", "结构锚点"),
                   ("docs/真机验收待确认清单.md", "待确认"),
                   ("openspec/project.md", "第 139 批"),
                   ("docs/页面优化经验与避坑指南.md", "§7.121")]:
        if key not in C(p):
            e.append("文档缺第 139 批登记：" + p)

    # ---- 3. pyc 不进仓库 ----
    if "__pycache__" not in C(".gitignore"):
        e.append(".gitignore MUST 排除 __pycache__/ 与 *.pyc")

    # ---- 4. 单一真相仍生效 ----
    if EXPECTED_VERSION not in C("scripts/version_contract.py"):
        e.append("version_contract.py 缺 EXPECTED_VERSION")
    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        for s in ["check_version_single_source.py",
                  "check_static_contract_hygiene.py"]:
            if s not in C(wf):
                e.append("workflow 未挂 %s：%s" % (s, wf))

    if e:
        print("check_static_contract_hygiene: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_static_contract_hygiene: PASS（版本号单一真相 / "
          "3 处锚点示范 / pyc 排除 / 规范与清单齐备）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
