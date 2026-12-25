#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""中行 PDF 工具包入库 + 批量流水线静态契约。

正面锁：工具包四件套在位 / 全自动批量锚点 / 起算日自动挑裁剪份 / 单份契约未回退 /
        页眉按裁剪重算 / 内置自检能通过 / workflow 真挂本脚本与 --selftest。
反面锁：真实流水与密码入库 / 联网 / 密码进命令行或日志 / 合并多份成一个 CSV / CI 静默不跑。
"""
import subprocess
import sys
from pathlib import Path

BASE = Path(__file__).resolve().parents[1]
TOOL = BASE / "tools/boc-pdf"
SCRIPT = TOOL / "boc_pdf_to_csv.py"


def C(p):
    q = BASE / p
    return q.read_text(encoding="utf-8") if q.is_file() else ""


def main():
    e = []
    src = C("tools/boc-pdf/boc_pdf_to_csv.py")

    # ---- 1. 四件套在位 ----
    for p in ["tools/boc-pdf/boc_pdf_to_csv.py", "tools/boc-pdf/README.md",
              "tools/boc-pdf/中行流水转CSV操作说明.md", "tools/boc-pdf/命令速查.md"]:
        if not (BASE / p).is_file():
            e.append("工具包缺文件：" + p)
    readme = C("tools/boc-pdf/README.md")
    guide = C("tools/boc-pdf/中行流水转CSV操作说明.md")
    quick = C("tools/boc-pdf/命令速查.md")
    for name, t, anchor in [("README.md", readme, "tools/boc-pdf/"),
                            ("中行流水转CSV操作说明.md", guide, "# until="),
                            ("命令速查.md", quick, "--batch")]:
        if anchor not in t:
            e.append("%s 缺入库/新批量口径锚点 %s" % (name, anchor))

    # ---- 2. 语法不落盘自查 ----
    try:
        compile(src, str(SCRIPT), "exec")
    except SyntaxError as ex:
        e.append("boc_pdf_to_csv.py 语法错误：%s" % ex)

    # ---- 3. 全自动批量流水线锚点 ----
    for anchor in ["--batch", "--input-dir", "--dry-run", "--clean-d",
                   "ACCOUNT_DIR_RE", "YEAR_PDF_RE", "PWD_LINE_RE", "UNTIL_LINE_RE",
                   "parse_password_file(", "find_password_file(", "discover_accounts(",
                   "batch_plan(", "qpdf_decrypt(", "run_batch(", "selftest_batch(",
                   '"--password-file=" + pwfile', '"--decrypt"',
                   '(y + "_d.pdf")', '"%s_%s.csv" % (g["tag"], y)',
                   "y == uy", "y > uy", "item[\"until\"] = g[\"until\"]",
                   'normalize(pages, until=p["until"], keep_pages=keep_pages)',
                   'write_csv(p["output"], out)',
                   "os.chmod(pwfile, 0o600)", "os.unlink(pwfile)",
                   "capture_output=True, text=True", "err[-300:]"]:
        if anchor not in src:
            e.append("批量流水线缺锚点：%s" % anchor)

    # ---- 4. 单份契约未回退 / 页眉重算 ----
    for anchor in ['"-i", "--input"', '"-o", "--output"', '"--until"',
                   '"--keep-pages"', '"--selftest"', "def normalize(",
                   "def write_csv(", "def extract_pages(", "def selftest_pages(",
                   '"记账日期"', '"对方卡号/账号"', '"行数: %d" % n',
                   "seq = [r for r in seq if r[\"date\"] < u]"]:
        if anchor not in src:
            e.append("单份契约/页眉重算锚点回退：%s" % anchor)

    # ---- 5. 反面锁：不联网、密码不落命令行、真实数据不入库 ----
    for bad in ["import requests", "urllib.request", "import socket",
                "shell=True", '"--password="', "pikepdf.open(",
                "pdfplumber.open(path, password"]:
        if bad in src:
            e.append("工具脚本 MUST NOT 联网/密码进命令行/接触 PDF 密码：%s" % bad)
    if "glob.glob" in src:
        e.append("批量 MUST 用目录发现，不应散落 glob 直读")
    if TOOL.is_dir():
        for ext in ("*.pdf", "*.csv", "*.txt"):
            hits = [p.name for p in TOOL.glob(ext)]
            if hits:
                e.append("真实流水/密码/中间文件 MUST NOT 入库：%s" % hits)

    # ---- 6. CI 挂载（防 Actions 静默不跑）----
    wf = C(".github/workflows/build.yml")
    for anchor in ["check_boc_pdf_toolkit.py", "tools/boc-pdf/boc_pdf_to_csv.py --selftest"]:
        if anchor not in wf:
            e.append("build.yml 未挂：%s" % anchor)

    # ---- 7. 内置自检真的能跑（不依赖 qpdf / pdfplumber / 真密码）----
    if SCRIPT.is_file():
        r = subprocess.run([sys.executable, str(SCRIPT), "--selftest"],
                           capture_output=True, text=True)
        if r.returncode != 0:
            e.append("--selftest 未通过：%s" % (r.stderr or r.stdout)[-400:])
        if "批量自测通过" not in (r.stdout or ""):
            e.append("--selftest 未覆盖批量流水线")

    if e:
        print("check_boc_pdf_toolkit: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_boc_pdf_toolkit: PASS（工具包四件套 / 全自动批量 / 起算日自动挑年份 / "
          "单份兼容 / 页眉重算 / 零真实数据入库 / CI 挂载 / 内置自检）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
