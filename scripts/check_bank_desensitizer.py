#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""银行流水脱敏工具包入库 + 两档产出静态契约。

正面锁：工具包文件在位 / 两档与角色猜测锚点 / 结构保真与余额链锚点 /
        报告零泄露 / 内置自检通过 / workflow 真挂本脚本与 --selftest /
        check_archive_state 白名单已登记本批 change。
反面锁：真实流水与脱敏参数入库 / 联网 / k,C 随快照输出 / 密码进命令行 / CI 静默不跑。
"""
import subprocess
import sys
from pathlib import Path

BASE = Path(__file__).resolve().parents[1]
TOOL = BASE / "tools/bank-statement"
SCRIPT = TOOL / "desensitize.py"
CHANGE = "add-bank-statement-desensitizer"


def C(p):
    q = BASE / p
    return q.read_text(encoding="utf-8") if q.is_file() else ""


def main():
    e = []
    src = C("tools/bank-statement/desensitize.py")

    # ---- 1. 工具包文件在位 ----
    for p in ["tools/bank-statement/desensitize.py",
              "tools/bank-statement/README.md",
              "tools/bank-statement/脱敏方案与使用说明.md",
              "tools/bank-statement/命令速查.md",
              "tools/bank-statement/roles/icbc-credit.json",
              "tools/bank-statement/samples/baseline_synthetic.json"]:
        if not (BASE / p).is_file():
            e.append("脱敏工具包缺文件：" + p)
    for name, anchor in [("README.md", "不该上传的是提取后的银行流水"),
                         ("脱敏方案与使用说明.md", "整体线性变换"),
                         ("命令速查.md", "--emit-all")]:
        if anchor not in C("tools/bank-statement/" + name):
            e.append("%s 缺口径锚点 %s" % (name, anchor))

    # ---- 2. 语法不落盘自查 ----
    try:
        compile(src, str(SCRIPT), "exec")
    except SyntaxError as ex:
        e.append("desensitize.py 语法错误：%s" % ex)

    # ---- 3. 两档 / 猜测 / 结构保真锚点 ----
    for anchor in ["--guess", "--emit-all", "--out-dir", "--shift-days",
                   "--save-params", "--selftest",
                   "GUESS = [", "ROLES = (", "def guess_roles(", "def load_roles(",
                   "def load_pdf(", "def transform(", "def check_shape(",
                   "def structural_report(", "def write_snapshot(",
                   "def synthetic_pages(", "def selftest_config(", "def selftest(",
                   "class Mapper", "def identifier(", "def amount(", "def balance(",
                   "def syn_values(", "def synthetic_date(", "def digits_shape(",
                   "v * self.k + self.c", "mapper._fmt(syn[0], s)", "mapper._fmt(syn[1], s)",
                   "角色配置未确认",
                   "Mapper(k=k, c=c", "Mapper(k=1, c=0, synthetic=True)",
                   "check_shape(pages, snap)", "is_header_row(row, cfg)",
                   "0o600", "raise SystemExit(\"--out-dir MUST 在仓库之外"]:
        if anchor not in src:
            e.append("脱敏引擎缺锚点：%s" % anchor)

    # ---- 4. 反面锁：不联网 / 不接触密码 / 参数不随快照输出 ----
    for bad in ["import requests", "urllib.request", "import socket",
                "shell=True", '"--password="', "pikepdf.open(",
                "pdfplumber.open(path, password"]:
        if bad in src:
            e.append("脱敏脚本 MUST NOT 联网/密码进命令行：%s" % bad)
    if "glob.glob" in src:
        e.append("脱敏 MUST 用 pdfplumber 页面提取，不应散落 glob 直读")
    if TOOL.is_dir():
        for ext in ("*.pdf", "*.csv", "*.local.json", "params*.json"):
            hits = [p.name for p in TOOL.rglob(ext)]
            if hits:
                e.append("真实流水/脱敏参数 MUST NOT 入库：%s" % hits)
        for p in TOOL.rglob("*.txt"):
            if "密码" in p.read_text(encoding="utf-8"):
                e.append("疑似密码文件入库：%s" % p.name)
    # 快照 MUST NOT 含 k/C 或映射表
    sample = C("tools/bank-statement/samples/baseline_synthetic.json")
    for bad in ['"k"', '"C"', '"ids"', '"syn_cache"', '"params"']:
        if bad in sample:
            e.append("入库样本 MUST NOT 含脱敏参数/映射表：%s" % bad)

    # ---- 5. change 四件套与归档白名单 ----
    for p in ["proposal.md", "design.md", "tasks.md",
              "specs/backup-restore/spec.md", "specs/build-and-ci/spec.md"]:
        if not (BASE / "openspec/changes" / CHANGE / p).is_file():
            e.append("change 缺文件：" + p)
    arch = C("scripts/check_archive_state.py")
    if '"%s"' % CHANGE not in arch:
        e.append("check_archive_state.py 白名单未登记当期 change：%s" % CHANGE)

    # ---- 6. CI 挂载（防 Actions 静默不跑）----
    wf = C(".github/workflows/build.yml")
    for anchor in ["check_bank_desensitizer.py",
                   "tools/bank-statement/desensitize.py --selftest"]:
        if anchor not in wf:
            e.append("build.yml 未挂：%s" % anchor)

    # ---- 7. 内置自检真的能跑（不依赖 pdfplumber / 真 PDF）----
    if SCRIPT.is_file():
        r = subprocess.run([sys.executable, str(SCRIPT), "--selftest"],
                           capture_output=True, text=True)
        if r.returncode != 0:
            e.append("--selftest 未通过：%s" % (r.stderr or r.stdout)[-400:])
        if "脱敏引擎自测通过" not in (r.stdout or ""):
            e.append("--selftest 未覆盖两档与结构保真")

    if e:
        print("check_bank_desensitizer: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_bank_desensitizer: PASS（工具包齐 / 两档与 guess / 结构保真与余额链 / "
          "报告零泄露 / 参数零入库 / 归档白名单 / CI 挂载 / 内置自检）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
