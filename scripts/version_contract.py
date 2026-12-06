#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 139 批 P3-a：版本号单一真相。

背景：此前 29 个静态脚本各自硬编码
`if 'defaultVersionName = "0.2.x"' not in gradle: ...`，每发一批都要
全量替换 29 个文件；漏改一个就 CI 红，第 131 批改表时 9 个脚本集体撞红
就是这么来的。打印串里也各存一份版本号，同样每批替换。

本模块是**唯一允许写具体版本号字面量的脚本**：
- `EXPECTED_VERSION`：本批目标版本
- `gradle_matches()`：gradle 里的 defaultVersionName 是否等于目标
- 另有 `check_version_single_source.py` 守护「gradle 与本模块一致 +
  其它脚本 MUST NOT 再出现 0.2.x 字面量」

于是每批升版本只需改两处：`app/build.gradle.kts` 与这里的
`EXPECTED_VERSION`。两者不一致会由守护脚本立刻拦下。
"""
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

EXPECTED_VERSION = "0.2.134"


def read_gradle_version():
    """从构建脚本读当前版本号；读不到返回 None（不猜）。"""
    p = ROOT / "app" / "build.gradle.kts"
    m = re.search(r'defaultVersionName\s*=\s*"([^"]+)"', p.read_text(encoding="utf-8"))
    return m.group(1) if m else None


def gradle_matches():
    """gradle 的版本号 MUST 与 EXPECTED_VERSION 一致。"""
    return read_gradle_version() == EXPECTED_VERSION
