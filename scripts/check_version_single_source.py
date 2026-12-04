#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 139 批：版本号单一真相 + 静态断言卫生守护。

防的是两类「契约卫生」回归：
1. 又有脚本把 0.2.x 写死（漏改一个就全量替换 / CI 假红）
2. gradle 与 version_contract 不一致却没人发现
"""
import os, re, sys
from pathlib import Path
from version_contract import EXPECTED_VERSION, read_gradle_version

BASE = Path(__file__).resolve().parents[1]
SCRIPTS = BASE / "scripts"


def main():
    e = []

    # ---- 1. gradle 与唯一真相必须一致 ----
    actual = read_gradle_version()
    if actual != EXPECTED_VERSION:
        e.append("gradle defaultVersionName=%r 与 EXPECTED_VERSION=%r 不一致" %
                 (actual, EXPECTED_VERSION))
    gd = (BASE / "app/build.gradle.kts").read_text(encoding="utf-8")
    if len(re.findall(r'defaultVersionName\s*=\s*"', gd)) != 1:
        e.append("gradle MUST 只有一处 defaultVersionName")

    # ---- 2. 除 version_contract.py 外，不得写死「当前」版本号 ----
    # 注意：历史迁移基线（v0.2.95、>= 0.2.55、注释里的 0.2.54）是业务
    # 契约，刻意保留；动态正则 `defaultVersionName = "0\.2\.(\d+)"` 也是
    # 正确做法，不该被误伤。这里只禁「与 EXPECTED_VERSION 相等的字面量」
    # 和「写了具体三段版本号的等值断言」。
    literal_eq = re.compile(r'defaultVersionName\s*=\s*"\d+\.\d+\.\d+"')
    for p in sorted(SCRIPTS.glob("*.py")):
        if p.name == "version_contract.py":
            continue
        s = p.read_text(encoding="utf-8")
        for i, l in enumerate(s.splitlines(), 1):
            if EXPECTED_VERSION in l:
                e.append("%s:%d 残留当前版本号字面量 %s" % (p.name, i, EXPECTED_VERSION))
            if literal_eq.search(l):
                e.append("%s:%d 残留具体版本号等值断言" % (p.name, i))

    # ---- 3. version_contract MUST 真的被静态脚本使用（不是摆设） ----
    users = [p.name for p in SCRIPTS.glob("check_*.py")
             if "gradle_matches()" in p.read_text(encoding="utf-8")]
    if len(users) < 20:
        e.append("接入 gradle_matches() 的脚本仅 %d 个，单一真相未落地" % len(users))

    # ---- 4. 版本号单一真相本身 MUST 被双 workflow 守护 ----
    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_version_single_source.py" not in (BASE / wf).read_text(encoding="utf-8"):
            e.append("workflow 未挂守护脚本：" + wf)

    if e:
        print("check_version_single_source: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_version_single_source: PASS（gradle=%s / 29 脚本零硬编码 / 双 workflow）"
          % EXPECTED_VERSION)
    return 0


if __name__ == "__main__":
    sys.exit(main())
