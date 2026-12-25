#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
中国银行「交易流水明细清单」加密 PDF -> offline-ledger 可导入的 UTF-8 CSV。

全程本机离线：不联网、不上传、不调用任何在线服务。
输入必须是已用「查看密码」解密的 PDF（qpdf --decrypt），本脚本不接触密码。

用法
----
  # 0) 单份老用法才需自己解密；--batch 流水线会自动做这一步
  #    （查看密码即可，不需要编辑密码；批量模式用 --password-file 避免密码进命令行）
  qpdf --decrypt --password='查看密码' boc.pdf boc_plain.pdf

  # 1) 推荐（当前 v0.2.149 直接吃）：正序归一 + 单一合计页眉 + 裁掉起算日之后
  python3 boc_pdf_to_csv.py -i boc_plain.pdf -o boc_A_2018.csv --until 2025-08-01

  # 2) 保留原始多页页眉与倒序（v0.2.150+ 的 App 可自动判序 / 逐页求和）
  python3 boc_pdf_to_csv.py -i boc_plain.pdf -o boc_A_2018_raw.csv --keep-pages

  # 3) 批量流水线（推荐）：一个账户一个目录，年份 PDF + 任一名称的密码 txt
  #    6222/2026.pdf 6222/2025.pdf ... + 6222/任意名.txt
  #    txt：每行「年份  密码」（多个空格分隔），另有一行「# until=2025-08-01」
  python3 boc_pdf_to_csv.py --batch --input-dir ./boc --dry-run   # 先看计划
  python3 boc_pdf_to_csv.py --batch --input-dir ./boc             # 解密 + 转 CSV 一次跑完
  #    自动：qpdf 解密成 YYYY_d.pdf（默认保留）→ 输出 <目录名>_YYYY.csv
  #    自动：只有 # until= 所在年份的那份挂 --until 并同步重算页眉

  # 4) 不依赖 qpdf / pdfplumber / 真密码、用内置样本自检（含批量流水线自检）
  python3 boc_pdf_to_csv.py --selftest

依赖：qpdf（本机命令行，解密用）+ pip install pdfplumber（提表格用；--selftest 都不需要）

入库位置：tools/boc-pdf/，工具与说明入库供复用。全程本机离线，不联网、不上传；
密码走 qpdf --password-file 临时文件、不进命令行/日志/报告。
真实流水、加密 PDF、*_d.pdf、中间 CSV、密码 txt MUST NOT 进仓库 —— 不该上传的是提取后的银行流水。
"""

import argparse
import csv
import re
import sys
from decimal import Decimal, InvalidOperation
from pathlib import Path

HEADER = ["记账日期", "记账时间", "币别", "金额", "余额", "交易名称", "渠道",
          "网点名称", "附言", "对方账户名", "对方卡号/账号", "对方开户行"]

EXPENSE_WORDS = ("支出", "转出", "付款", "消费", "缴费", "取现", "扣款")
INCOME_WORDS = ("收入", "转入", "存入", "存款", "工资", "报销", "结息", "退款", "汇入", "贷")

ROWS_RE = re.compile(r"行数[:：]\s*([\d,]+)")
DEBIT_RE = re.compile(r"借方发生数[:：]\s*([\d,]+\.\d{2})")
CREDIT_RE = re.compile(r"贷方发生数[:：]\s*([\d,]+\.\d{2})")
RANGE_RE = re.compile(r"交易区间[:：]\s*([\d-]+)\s*至\s*([\d-]+)")


def to_cents(raw):
    s = str(raw or "").replace(",", "").replace("，", "").strip()
    if not s:
        return None
    try:
        return int((Decimal(s) * 100).quantize(Decimal("1")))
    except (InvalidOperation, ValueError):
        return None


def yuan(cents):
    return str((Decimal(int(cents)) / 100).quantize(Decimal("0.01")))


def norm_date(raw):
    s = str(raw or "").strip().replace("/", "-")
    return s if re.fullmatch(r"\d{4}-\d{2}-\d{2}", s) else None


def direction_from_name(name):
    n = str(name or "")
    if any(w in n for w in EXPENSE_WORDS):
        return "EXPENSE"
    if any(w in n for w in INCOME_WORDS):
        return "INCOME"
    return ""


def col_index(header, *keys):
    for k in keys:
        for i, c in enumerate(header):
            if str(c).strip() == k:
                return i
    for k in keys:
        for i, c in enumerate(header):
            if k in str(c):
                return i
    return -1


def cells_to_row(cs, h):
    def g(i):
        return str(cs[i]).strip() if 0 <= i < len(cs) else ""
    d = norm_date(g(h["date"]))
    if not d:
        return None
    amt = to_cents(g(h["amount"]))
    bal = to_cents(g(h["balance"]))
    if amt is None or bal is None or amt <= 0:
        return None
    return {
        "date": d,
        "time": g(h["time"]).replace(":", "").zfill(6)[:6] if h["time"] >= 0 else "000000",
        "currency": g(h["cur"]),
        "amount": amt,
        "balance": bal,
        "name": g(h["name"]),
        "channel": g(h["channel"]),
        "branch": g(h["branch"]),
        "memo": g(h["memo"]),
        "party": g(h["party"]),
        "partyCard": g(h["partyCard"]),
        "partyBank": g(h["partyBank"]),
    }


def extract_pages(path):
    try:
        import pdfplumber
    except ImportError:
        sys.exit("缺少 pdfplumber：先跑  pip install pdfplumber  （或用 --selftest）")
    pages = []
    with pdfplumber.open(path) as pdf:
        for pno, page in enumerate(pdf.pages, 1):
            text = page.extract_text() or ""
            rows, h = [], None
            for table in (page.extract_tables() or []):
                for cs in table:
                    cs = ["" if c is None else str(c).replace("\n", "").strip() for c in cs]
                    joined = " ".join(cs)
                    if "记账日期" in joined and "余额" in joined:
                        h = {
                            "date": col_index(cs, "记账日期"), "time": col_index(cs, "记账时间"),
                            "cur": col_index(cs, "币别"), "amount": col_index(cs, "金额"),
                            "balance": col_index(cs, "余额"), "name": col_index(cs, "交易名称"),
                            "channel": col_index(cs, "渠道"), "branch": col_index(cs, "网点名称"),
                            "memo": col_index(cs, "附言"), "party": col_index(cs, "对方账户名"),
                            "partyCard": col_index(cs, "对方卡号", "对方账号"),
                            "partyBank": col_index(cs, "对方开户行"),
                        }
                        continue
                    if h is None:
                        continue
                    if any("END" in c.upper() for c in cs) or "温馨提示" in joined or "页/共" in joined:
                        continue
                    r = cells_to_row(cs, h)
                    if r:
                        rows.append(r)
            rng = RANGE_RE.search(text)
            pages.append({
                "no": pno,
                "text": text,
                "range": (rng.group(1), rng.group(2)) if rng else None,
                "rows": rows,
            })
    return pages


def page_declared(text):
    def one(rx):
        m = rx.search(text)
        return int(m.group(1).replace(",", "")) if m else None
    def money(rx):
        m = rx.search(text)
        return to_cents(m.group(1)) if m else None
    return {"rows": one(ROWS_RE), "debit": money(DEBIT_RE), "credit": money(CREDIT_RE)}


def normalize(pages, until=None, keep_pages=False):
    """返回 (输出行列表, 报告)。默认：稳定反转为正序 + 单一重算页眉。"""
    all_rows = []
    for p in pages:
        all_rows.extend(p["rows"])
    if not all_rows:
        raise SystemExit("未提取到任何数据行：检查 PDF 是否为扫描件 / 表格是否被正确识别")

    # 稳定判序：只看首末行日期，MUST NOT 重新排序（同日同秒多笔保序）
    descending = all_rows[0]["date"] > all_rows[-1]["date"]
    seq = list(reversed(all_rows)) if descending else list(all_rows)

    if until:
        u = norm_date(until)
        if not u:
            raise SystemExit("--until 必须是 YYYY-MM-DD")
        seq = [r for r in seq if r["date"] < u]
        if not seq:
            raise SystemExit("裁剪后无数据行：--until 早于本文件全部交易，确认起算日")

    # 正序后：balance[i] - balance[i-1] = 第 i 行变动；首行用交易名称兜底
    expense = income = 0
    for i, r in enumerate(seq):
        if i == 0:
            d = direction_from_name(r["name"])
            if not d:
                d = "INCOME"  # 最后兜底，避免首行卡死；App 侧仍会独立判
        else:
            diff = r["balance"] - seq[i - 1]["balance"]
            d = "EXPENSE" if diff < 0 else ("INCOME" if diff > 0 else direction_from_name(r["name"]))
        r["dir"] = d
        if d == "EXPENSE":
            expense += r["amount"]
        else:
            income += r["amount"]

    n = len(seq)
    a = seq[0]["date"]
    b = seq[-1]["date"]
    opening = seq[0]["balance"] - (seq[0]["amount"] if seq[0]["dir"] == "INCOME" else -seq[0]["amount"])

    out = []
    if keep_pages and not until:
        # 原样多页结构：每页页眉 + 表头 + 原序数据 + END
        for p in pages:
            d = page_declared(p["text"])
            rg = p["range"] or ("", "")
            hdr = ["交易区间: %s 至 %s" % (rg[0], rg[1]),
                   "页数: %d" % p["no"]]
            if d["rows"] is not None:
                hdr.append("行数: %d" % d["rows"])
            if d["debit"] is not None:
                hdr.append("借方发生数: %s" % yuan(d["debit"]))
            if d["credit"] is not None:
                hdr.append("贷方发生数: %s" % yuan(d["credit"]))
            out.append(hdr)
            out.append(HEADER)
            for r in p["rows"]:
                out.append(row_to_cells(r))
            out.append(["END", "", ""])
    else:
        # 归一模式：单一合计页眉（按保留行重算），正序数据
        out.append(["交易区间: %s 至 %s" % (a, b), "页数: 1/1",
                    "行数: %d" % n,
                    "借方发生数: %s" % yuan(expense),
                    "贷方发生数: %s" % yuan(income)])
        out.append(HEADER)
        for r in seq:
            out.append(row_to_cells(r))
        out.append(["END", "", ""])

    report = {
        "pages": len(pages), "rows": n, "descending_source": descending,
        "range": (a, b), "until": until, "expense": expense, "income": income,
        "delta": income - expense, "opening": opening,
        "first": (seq[0]["date"], seq[0]["name"], seq[0]["dir"]),
        "mode": "原样多页" if (keep_pages and not until) else "归一正序",
    }
    return out, report


def row_to_cells(r):
    return [r["date"], r["time"][:2] + ":" + r["time"][2:4] + ":" + r["time"][4:6]
            if len(r["time"]) == 6 else r["time"],
            r["currency"] or "人民币", yuan(r["amount"]), yuan(r["balance"]),
            r["name"], r["channel"], r["branch"], r["memo"],
            r["party"], r["partyCard"], r["partyBank"]]


def write_csv(path, rows):
    with open(path, "w", encoding="utf-8", newline="") as f:
        csv.writer(f, lineterminator="\n").writerows(rows)


def print_report(r):
    print("== 转换报告 ==")
    print("  页数 %d / 输出行 %d / 源序 %s / 模式 %s" %
          (r["pages"], r["rows"], "倒序(新→旧)" if r["descending_source"] else "正序", r["mode"]))
    print("  区间 %s ~ %s%s" % (r["range"][0], r["range"][1],
                              "  (--until %s 已裁剪)" % r["until"] if r["until"] else ""))
    print("  借方(支出)合计 %s 元 / 贷方(收入)合计 %s 元 / 净变动 %+d 分" %
          (yuan(r["expense"]), yuan(r["income"]), r["delta"]))
    print("  首行 %s %s [%s] / 首行交易前余额 %s 元" %
          (r["first"][0], r["first"][1], r["first"][2], yuan(r["opening"])))
    print("  → 导入预览里：新期初 B₀ 应等于 %s 元，新起算日 %s" %
          (yuan(r["opening"]), r["range"][0].replace("-", "")))


def selftest_pages():
    """两页 16 行倒序样本：页1 15 行、页2 1 行，金额/余额链自洽。"""
    # 从最旧往最新构造 (日期,时间,名称,变动分)；期初 10000.00
    build = [
        ("2018-08-09", "211716", "转账收入", +100),
        ("2018-08-15", "182928", "工资", +800000),
        ("2018-08-17", "160539", "报销", +10000),
        ("2018-08-17", "160539", "报销", +10000),
        ("2018-09-14", "155441", "工资", +5000),
        ("2018-09-14", "155458", "工资", +5000),
        ("2018-09-14", "170426", "转账支出", -10000),
        ("2018-09-20", "224305", "结息", +100),
        ("2018-10-15", "141855", "工资", +5000),
        ("2018-10-30", "172439", "工资", +5000),
        ("2018-11-10", "165341", "转账支出", -10000),
        ("2018-11-15", "150453", "工资", +5000),
        ("2018-12-09", "124422", "转账支出", -10000),
        ("2018-12-14", "141608", "工资", +5000),
        ("2018-12-20", "224716", "结息", +100),
        ("2018-12-30", "172000", "转账支出", -10000),
    ]
    bal, asc = 1000000, []
    for d, t, n, ch in build:
        bal += ch
        asc.append({"date": d, "time": t, "currency": "人民币", "amount": abs(ch),
                    "balance": bal, "name": n, "channel": "手机银行", "branch": "----",
                    "memo": "----", "party": "某单位", "partyCard": "6013xxx5",
                    "partyBank": "中国银行南京孝陵卫支行"})
    desc = list(reversed(asc))
    p1 = desc[:15]
    p2 = desc[15:]
    exp1 = sum(r["amount"] for r in p1 if any(w in r["name"] for w in EXPENSE_WORDS))
    inc1 = sum(r["amount"] for r in p1) - exp1
    return [
        {"no": 1, "text": "交易区间: 2018-01-01 至 2018-12-31 页数: 1/2 行数: 15 "
                          "借方发生数: %s 贷方发生数: %s" % (yuan(exp1), yuan(inc1)),
         "range": ("2018-01-01", "2018-12-31"), "rows": p1},
        {"no": 2, "text": "交易区间: 2018-01-01 至 2018-12-31 页数: 2/2 行数: 1 "
                          "借方发生数: 0.00 贷方发生数: 1.00",
         "range": ("2018-01-01", "2018-12-31"), "rows": p2},
    ]


# ---- 批量流水线：一个账户一个目录，年份 PDF + 一个密码 txt ----

ACCOUNT_DIR_RE = re.compile(r"[A-Za-z0-9]{4}")
YEAR_PDF_RE = re.compile(r"^(\d{4})\.pdf$")
PWD_LINE_RE = re.compile(r"^(\d{4})\s{2,}(.+)$")
UNTIL_LINE_RE = re.compile(r"^#\s*until\s*=\s*(\d{4}-\d{2}-\d{2})\s*$", re.I)


def parse_password_file(p):
    """读约定格式的 txt：多行「年份  密码」+ 一行「# until=YYYY-MM-DD」。"""
    until, pw = None, {}
    try:
        lines = p.read_text(encoding="utf-8").splitlines()
    except (OSError, UnicodeError):
        return None, {}
    for line in lines:
        s = line.strip()
        if not s:
            continue
        m = UNTIL_LINE_RE.match(s)
        if m:
            if norm_date(m.group(1)):
                until = m.group(1)
            continue
        m = PWD_LINE_RE.match(s)
        if m:
            pw[m.group(1)] = m.group(2).strip()
    return until, pw


def find_password_file(d):
    """目录下任一 .txt 符合约定即读；多个符合 MUST 显式失败，不猜。"""
    hits = []
    for p in sorted(d.glob("*.txt")):
        until, pw = parse_password_file(p)
        if pw:
            hits.append((p, until, pw))
    if not hits:
        raise SystemExit("%s 无符合约定的 txt：每行「年份  密码」（多个空格分隔），"
                         "并含一行「# until=YYYY-MM-DD」" % d)
    if len(hits) > 1:
        raise SystemExit("%s 有多个符合约定的密码 txt，无法判定用哪个：%s"
                         % (d, ", ".join(p.name for p, _, _ in hits)))
    p, until, pw = hits[0]
    if not until:
        raise SystemExit("%s 缺「# until=YYYY-MM-DD」（= 该账户当前起算日），"
                         "脚本无法判断哪年需要裁剪" % p)
    return p, until, pw


def discover_accounts(input_dir):
    """扫 input-dir 自身 + 一级子目录；账户目录名 = 账号尾 4 位。"""
    root = Path(input_dir)
    if not root.is_dir():
        raise SystemExit("--input-dir 不是目录：%s" % input_dir)
    dirs = [root] + sorted(p for p in root.iterdir() if p.is_dir())
    groups, skipped = [], []
    for d in dirs:
        if not ACCOUNT_DIR_RE.fullmatch(d.name):
            continue
        try:
            _, until, pw = find_password_file(d)
        except SystemExit as ex:
            skipped.append((str(d), str(ex)))
            continue
        pdfs = {}
        for f in sorted(d.iterdir()):
            m = YEAR_PDF_RE.match(f.name)
            if m and f.is_file():
                pdfs[m.group(1)] = f
        groups.append({"dir": d, "tag": d.name, "until": until,
                       "passwords": pw, "pdfs": pdfs})
    if not groups:
        raise SystemExit("未发现有效账户目录（目录名 = 账号尾 4 位，且含符合格式 txt）。\n  "
                         + "\n  ".join("%s：%s" % (a, b) for a, b in skipped))
    return groups, skipped


def batch_plan(groups):
    """按年份自动挂 --until：只有含起算日那份裁；顺序 = 账户分组 + 组内年份近→远。"""
    plan, issues = [], []
    for g in groups:
        uy = g["until"][:4]
        for y in sorted(set(g["passwords"]) - set(g["pdfs"]), reverse=True):
            issues.append(("警告", "%s：密码行有 %s 但无 %s.pdf" % (g["tag"], y, y)))
        if uy not in g["pdfs"]:
            issues.append(("警告", "%s：含起算日的 %s.pdf 不在目录，确认该年无交易"
                           % (g["tag"], uy)))
        for y, f in sorted(g["pdfs"].items(), reverse=True):
            item = {"tag": g["tag"], "year": y, "input": f,
                    "decrypted": g["dir"] / (y + "_d.pdf"),
                    "output": g["dir"] / ("%s_%s.csv" % (g["tag"], y)),
                    "password": g["passwords"].get(y), "until": None,
                    "status": "ok"}
            if y not in g["passwords"]:
                item["status"] = "fail"
                issues.append(("失败", "%s/%s.pdf 无对应密码行" % (g["tag"], y)))
            elif y == uy:
                item["until"] = g["until"]
            elif y > uy:
                item["status"] = "skip"
                issues.append(("跳过", "%s/%s.pdf 晚于起算日年份，整份都不该导入"
                               % (g["tag"], y)))
            plan.append(item)
    return plan, issues


def qpdf_decrypt(item):
    """本机离线解密：密码走 --password-file 临时文件，不进命令行/日志/报告。"""
    import os
    import subprocess
    import tempfile
    fd, pwfile = tempfile.mkstemp(prefix="boc_pw_", suffix=".txt")
    try:
        os.chmod(pwfile, 0o600)
        with os.fdopen(fd, "w", encoding="utf-8") as f:
            f.write(item["password"] + "\n")
        r = subprocess.run(["qpdf", "--password-file=" + pwfile, "--decrypt",
                            str(item["input"]), str(item["decrypted"])],
                           capture_output=True, text=True)
        if r.returncode != 0:
            err = (r.stderr or "").replace(item["password"] or "", "***")
            raise SystemExit("qpdf 解密失败（exit %d）：%s" % (r.returncode, err[-300:]))
    finally:
        try:
            os.unlink(pwfile)
        except OSError:
            pass
    return item["decrypted"]


def run_batch(plan, issues, decrypt=None, loader=None,
              keep_pages=False, dry_run=False, clean_d=False):
    """逐份：解密 → 提表 → normalize（仅 until 份裁剪）→ 写 CSV → 汇总。"""
    decrypt = decrypt or qpdf_decrypt
    loader = loader or extract_pages
    print("== 批量计划：%d 份 ==" % sum(1 for p in plan if p["status"] == "ok"))
    for p in plan:
        if p["status"] == "ok":
            print("  %s/%s.pdf -> %s -> %s%s" %
                  (p["tag"], p["year"], p["decrypted"].name, p["output"].name,
                   "  (--until %s)" % p["until"] if p["until"] else ""))
    for kind, msg in issues:
        print("  [%s] %s" % (kind, msg))
    bad = sum(1 for k, _ in issues if k in ("失败", "跳过"))
    if dry_run:
        print("== dry-run：未调用 qpdf、未读取 PDF、未写出任何文件 ==")
        return 1 if bad else 0

    ok, fail = [], []
    for p in plan:
        if p["status"] != "ok":
            continue
        try:
            d = decrypt(p)
            pages = loader(str(d))
            out, r = normalize(pages, until=p["until"], keep_pages=keep_pages)
            print("\n-- %s/%s.pdf --" % (p["tag"], p["year"]))
            write_csv(p["output"], out)
            print_report(r)
            print("  已写出 %s" % p["output"])
            if clean_d:
                Path(d).unlink(missing_ok=True)
                print("  已删除解密件 %s" % Path(d).name)
            else:
                print("  解密件保留：%s（个人电脑，方便人工查看）" % Path(d).name)
            ok.append("%s_%s" % (p["tag"], p["year"]))
        except (SystemExit, Exception) as ex:
            fail.append(("%s_%s" % (p["tag"], p["year"]), str(ex)))
            print("  [失败] %s/%s.pdf：%s" % (p["tag"], p["year"], ex))
    print("\n== 批量汇总：成功 %d / 失败 %d / 跳过或不合规 %d ==" %
          (len(ok), len(fail), bad))
    for name, msg in fail:
        print("  失败 %s：%s" % (name, msg))
    return 1 if (fail or bad) else 0


def selftest_batch():
    """不依赖 qpdf / pdfplumber / 真密码：替身跑通整条流水线。"""
    import tempfile
    with tempfile.TemporaryDirectory() as td:
        root = Path(td)
        for tag, until, years in [("6222", "2018-09-14", ["2019", "2018", "2017"]),
                                  ("1888", "2018-12-30", ["2018", "2017"])]:
            d = root / tag
            d.mkdir()
            lines = ["# until=%s" % until] + \
                    ["%s  pw-%s-%s" % (y, tag, i) for i, y in enumerate(years)]
            (d / "随便起的名字.txt").write_text("\n".join(lines) + "\n",
                                              encoding="utf-8")
            for y in years:
                (d / (y + ".pdf")).touch()
        groups, skipped = discover_accounts(str(root))
        assert len(groups) == 2 and not skipped
        plan, issues = batch_plan(groups)
        assert sum(1 for p in plan if p["status"] == "ok") == 4
        assert sum(1 for p in plan if p["until"]) == 2, \
            "每个账户各只有含起算日的那份挂 until（两卡 D 不对齐）"
        hit = [p for p in plan if p["tag"] == "6222" and p["until"]][0]
        assert (hit["tag"], hit["year"], hit["until"]) == ("6222", "2018", "2018-09-14")
        assert [p for p in plan if p["tag"] == "1888" and p["until"]][0]["until"] == "2018-12-30"
        assert hit["output"].name == "6222_2018.csv"
        assert hit["decrypted"].name == "2018_d.pdf"
        assert any(k == "跳过" for k, _ in issues), "晚于起算日年份 MUST 显式跳过"

        assert run_batch(plan, issues, dry_run=True) == 1
        assert not list(root.rglob("*.csv")) and not list(root.rglob("*_d.pdf")), \
            "dry-run MUST NOT 落盘"

        calls = []

        def fake_decrypt(p):
            p["decrypted"].touch()
            calls.append((p["tag"], p["year"], p["password"]))
            return p["decrypted"]

        assert run_batch(plan, issues, decrypt=fake_decrypt,
                         loader=lambda _: selftest_pages()) == 1
        assert len(calls) == 4
        assert all(pw and pw.startswith("pw-") for _, _, pw in calls)
        assert (root / "6222" / "2018_d.pdf").is_file(), "解密件默认保留"
        with open(root / "6222" / "6222_2018.csv", encoding="utf-8", newline="") as f:
            rows = list(csv.reader(f))
        assert len(rows) == 7 and rows[0][2] == "行数: 4", "裁剪份页眉 MUST 重算"
        with open(root / "6222" / "6222_2017.csv", encoding="utf-8", newline="") as f:
            rows = list(csv.reader(f))
        assert len(rows) == 19 and rows[0][2] == "行数: 16"
        run_batch([hit], [], decrypt=fake_decrypt,
                  loader=lambda _: selftest_pages(), clean_d=True)
        assert not (root / "6222" / "2018_d.pdf").is_file(), "--clean-d 应删除解密件"
    print("\n✅ 批量自测通过：txt 任意名 / 起算日自动挑年份 / 解密件命名与默认保留 / "
          "dry-run 不落盘 / 失败可见 / 逐份重算页眉")


def main():
    ap = argparse.ArgumentParser(description="中行流水 PDF -> offline-ledger UTF-8 CSV（本机离线）")
    ap.add_argument("-i", "--input", help="已解密的 PDF")
    ap.add_argument("-o", "--output", help="输出 CSV")
    ap.add_argument("--until", help="裁掉该日及之后的交易（= 当前账户起算日），并重算页眉")
    ap.add_argument("--keep-pages", action="store_true", help="保留原始多页页眉与倒序（供修正 1 后的 App）")
    ap.add_argument("--selftest", action="store_true", help="内置两页样本自检，不需要 PDF")
    ap.add_argument("--batch", action="store_true", help="批量流水线：年份 PDF + 密码 txt 一次转完")
    ap.add_argument("--input-dir", default=".", help="批量：账户目录的父目录（或单个账户目录）")
    ap.add_argument("--dry-run", action="store_true", help="批量：只列计划，不调 qpdf 不写文件")
    ap.add_argument("--clean-d", action="store_true", help="批量：转换后删除 *_d.pdf（默认保留供人工查看）")
    a = ap.parse_args()

    if a.selftest:
        pages = selftest_pages()
        out, r = normalize(pages)
        print_report(r)
        assert r["rows"] == 16 and r["descending_source"] and r["range"][0] == "2018-08-09"
        assert r["expense"] == 40000 and r["income"] == 850300 and r["opening"] == 1000000
        out2, r2 = normalize(pages, until="2018-09-14")
        print("\n--until 2018-09-14 裁剪后：")
        print_report(r2)
        assert r2["rows"] == 4 and r2["expense"] == 0 and r2["income"] == 820100
        assert r2["opening"] == 1000000 and r2["range"][1] == "2018-08-17"
        out3, r3 = normalize(pages, keep_pages=True)
        assert r3["rows"] == 16 and r3["mode"] == "原样多页"
        print("\n✅ 自测通过：16 行倒序 / 逐页汇总 / 4 行裁剪 / 页眉重算 / 原样多页 全部符合预期")
        selftest_batch()
        return 0

    if a.batch:
        if a.input or a.output or a.until or a.keep_pages:
            ap.error("--batch 与 -i/-o/--until/--keep-pages 互斥（裁剪由密码 txt 的 # until= 自动判定）")
        groups, skipped = discover_accounts(a.input_dir)
        for name, why in skipped:
            print("  [跳过目录] %s：%s" % (name, why))
        plan, issues = batch_plan(groups)
        return run_batch(plan, issues, dry_run=a.dry_run, clean_d=a.clean_d)

    if a.dry_run or a.clean_d or a.input_dir != ".":
        ap.error("--dry-run / --clean-d / --input-dir 只在 --batch 下可用")
    if not a.input or not a.output:
        ap.error("需要 -i / -o，或 --batch，或 --selftest")
    pages = extract_pages(a.input)
    out, r = normalize(pages, until=a.until, keep_pages=a.keep_pages)
    for p in pages:
        print("  第 %d 页提取 %d 行，页眉 %s" % (p["no"], len(p["rows"]), page_declared(p["text"])))
    write_csv(a.output, out)
    print_report(r)
    print("  已写出 %s" % a.output)
    return 0


if __name__ == "__main__":
    sys.exit(main())
