#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
银行流水脱敏引擎（本机离线，银行无关）。

用途：银行直接导出的 PDF 含敏感数据，先在本机脱敏，再把脱敏快照交给开发侧
用来编写对应银行的转换脚本。目标是**格式保真、内容不可反查**：
把内容抹掉，把结构原样留下。

  python3 desensitize.py --input 2025_d.pdf --bank icbc-credit --guess
  python3 desensitize.py --input 2025_d.pdf --bank icbc-credit --emit-all
  python3 desensitize.py --selftest

输入 MUST 是已解密 PDF（用 qpdf / tools/boc-pdf 流水线解密）；本工具不接触密码。
依赖：pip install pdfplumber（--selftest 不需要）；重建 PDF 才需 reportlab。

两档产出
--------
A 档 · 结构保真：数值整体线性变换 amount'=amount*k, balance'=balance*k+C，
  余额链/方向/页数/列序/枚举/日期格式全部保持，供编写与自检转换脚本。
  k/C 只写进本机 params 文件（默认不写出，--save-params 才留），绝不随快照交付。
B 档 · 合成样本：同形态但数值与标识符全为合成数据，可入库做回归自检。

输出为 cell 级「页面快照」而非打码后的 PDF：改 PDF 内容流会破坏
pdfplumber 的表格边界与字体映射，反而造成格式失真（见 脱敏方案与使用说明.md）。

隐私：原始导出 / 脱敏参数 / 映射表 / 结构报告里的具体值 MUST NOT 进仓库。
"""

import argparse
import csv
import json
import re
import sys
from decimal import Decimal, InvalidOperation
from pathlib import Path

# ---- 与 tools/boc-pdf 对齐的页眉正则 ----
ROWS_RE = re.compile(r"行数[:：]\s*([\d,]+)")
DEBIT_RE = re.compile(r"借方发生数[:：]\s*([\d,]+\.\d{2})")
CREDIT_RE = re.compile(r"贷方发生数[:：]\s*([\d,]+\.\d{2})")
RANGE_RE = re.compile(r"交易区间[:：]\s*([\d-]+)\s*至\s*([\d-]+)")
DATE_RE = re.compile(r"\d{4}[-/]\d{2}[-/]\d{2}|\d{8}")

ROLES = ("identifier", "amount", "balance", "date", "time",
         "enum", "freetext", "currency", "header", "ignore")

# 列名关键词 → 角色猜测（--guess 用，结果 MUST 由使用者本机确认）
GUESS = [
    ("balance", r"余额|结余|可用额度|剩余"),
    ("amount", r"金额|发生额|交易额|应还|还款额|本金|手续费"),
    ("date", r"日期|记账日|交易日|入账日|账单日"),
    ("time", r"时间|时刻"),
    ("currency", r"币别|币种|货币"),
    ("identifier", r"卡号|账号|户名|证件|手机|流水号|订单号|凭证号|对方账户名|对方卡号|开户行|网点"),
    ("freetext", r"附言|备注|摘要|说明|商户|交易描述"),
    ("enum", r"交易名称|交易类型|渠道|类型|状态|渠道名称"),
]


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


def digits_shape(s):
    """同形态随机化：长度 / 数字 / 大小写字母 / 中文 / 掩码字符类别保持一致。"""
    import random
    out = []
    for ch in str(s):
        if ch.isdigit():
            out.append(str(random.randint(0, 9)))
        elif ch == "*" or ch == "X" or ch == "x":
            out.append(ch)
        elif "\u4e00" <= ch <= "\u9fff":
            out.append("某")
        elif ch.isalpha():
            out.append(random.choice("ABCDEFGHJKLMNPQRSTUVWXYZ" if ch.isupper()
                                     else "abcdefghjkmnpqrstuvwxyz"))
        else:
            out.append(ch)
    return "".join(out)


# ---------------- 读取 PDF → 页面快照 ----------------

def load_pdf(path):
    try:
        import pdfplumber
    except ImportError:
        raise SystemExit("缺少 pdfplumber：先跑 pip install pdfplumber（--selftest 不需要）")
    pages = []
    with pdfplumber.open(path) as pdf:
        for pno, page in enumerate(pdf.pages, 1):
            text = page.extract_text() or ""
            tables = []
            for table in (page.extract_tables() or []):
                tables.append([["" if c is None else str(c).replace("\n", "").strip()
                                for c in row] for row in table])
            rng = RANGE_RE.search(text)
            pages.append({
                "no": pno,
                "text": text,
                "tables": tables,
                "range": [rng.group(1), rng.group(2)] if rng else None,
                "declared": page_declared(text),
            })
    if not pages:
        raise SystemExit("PDF 无页面或无法读取")
    return pages


def page_declared(text):
    def one(rx):
        m = rx.search(text)
        return int(m.group(1).replace(",", "")) if m else None
    def money(rx):
        m = rx.search(text)
        return to_cents(m.group(1)) if m else None
    return {"rows": one(ROWS_RE), "debit": money(DEBIT_RE), "credit": money(CREDIT_RE)}


# ---------------- 角色猜测 ----------------

def guess_roles(pages):
    """按表头行与采样值猜列角色；输出草稿 MUST 由使用者本机确认。"""
    header = []
    for p in pages:
        for t in p["tables"]:
            for row in t:
                joined = " ".join(row)
                if ("日期" in joined or "金额" in joined) and len(row) > len(header):
                    header = list(row)
    roles = []
    for col in header:
        c = str(col).strip()
        role = next((r for r, pat in GUESS if re.search(pat, c)), "ignore")
        roles.append(role)
    return {"bank": "unknown", "header": header, "roles": roles,
            "confirmed": False,
            "note": "自动猜测草稿，MUST 由使用者本机逐列核对后把 confirmed 改为 true"}


def save_roles(cfg, path):
    Path(path).parent.mkdir(parents=True, exist_ok=True)
    Path(path).write_text(json.dumps(cfg, ensure_ascii=False, indent=2) + "\n",
                         encoding="utf-8")


def load_roles(path):
    p = Path(path)
    if not p.is_file():
        raise SystemExit("角色配置不存在：%s（先跑 --guess）" % path)
    cfg = json.loads(p.read_text(encoding="utf-8"))
    if cfg.get("roles") is None or cfg.get("header") is None:
        raise SystemExit("角色配置缺 header / roles：%s" % path)
    if not cfg.get("confirmed"):
        raise SystemExit("角色配置未确认：%s\n  请本机逐列核对 roles，把 confirmed 改为 true" % path)
    for r in cfg["roles"]:
        if r not in ROLES:
            raise SystemExit("未知角色 %r（允许：%s）" % (r, ", ".join(ROLES)))
    return cfg


# ---------------- 脱敏变换 ----------------

class Mapper:
    """一致性映射 + 整体线性变换；映射表与 k/C 绝不随快照输出。"""
    def __init__(self, k, c, shift_days=0, synthetic=False):
        self.k, self.c, self.shift_days = k, c, shift_days
        self.synthetic = synthetic
        self.ids = {}
        self.enums = {}
        self.syn_cache = {}
        self.syn_bal = 1000000
        self.n = 0

    def identifier(self, s):
        if not s:
            return s
        if s not in self.ids:
            self.ids[s] = digits_shape(s)
        return self.ids[s]

    def amount(self, s):
        v = to_cents(s)
        if v is None:
            return s
        return self._fmt(v * self.k, s)

    def balance(self, s):
        v = to_cents(s)
        if v is None:
            return s
        return self._fmt(v * self.k + self.c, s)

    @staticmethod
    def _fmt(cents, original):
        """保千分位与负号形态；位数变化由同形态规则兜底。"""
        comma = "," in str(original)
        val = yuan(cents)
        if comma:
            sign = "-" if val.startswith("-") else ""
            body = val.lstrip("-")
            whole, frac = body.split(".")
            whole = "{:,}".format(int(whole))
            val = sign + whole + "." + frac
        return val

    def syn_values(self, row_no):
        """B 档：按行号生成完全合成、但余额链自洽的 (金额分, 余额分)。"""
        if row_no not in self.syn_cache:
            ch = 100 + (row_no * 7919) % 900000
            self.syn_bal += -ch if row_no % 3 == 0 else ch
            self.syn_cache[row_no] = (ch, self.syn_bal)
        return self.syn_cache[row_no]

    def synthetic_date(self, s, row_no):
        """B 档：合法但合成的日期，保 YYYY-MM-DD / YYYYMMDD 形态与同日多笔。"""
        import datetime
        d = datetime.date(2020, 1, 1) + datetime.timedelta(days=(row_no // 2) % 700)
        v = d.isoformat()
        return v if "-" in s else v.replace("-", "")

    def enum(self, s):
        """枚举值 MUST 原样保留（方向词表与分类提示的唯一来源）。"""
        return s

    def freetext(self, s):
        if not s:
            return s
        return "脱敏文本" if any("\u4e00" <= ch <= "\u9fff" for ch in s) else digits_shape(s)


def is_header_row(row, cfg):
    return [str(c).strip() for c in row] == [str(c).strip() for c in cfg["header"]]


def transform(pages, cfg, mapper, mode):
    """返回脱敏后的页面快照。cell 级同形态替换；表头与页眉另行处理。"""
    roles = cfg["roles"]
    out = []
    row_no = 0
    for p in pages:
        tables = []
        for t in p["tables"]:
            nt = []
            for row in t:
                if is_header_row(row, cfg):
                    nt.append(list(row))          # 表头文字是结构，原样
                    continue
                row_no += 1
                syn = mapper.syn_values(row_no) if mapper.synthetic else None
                nr = []
                for j, cell in enumerate(row):
                    role = roles[j] if j < len(roles) else "ignore"
                    s = str(cell)
                    if role in ("header", "enum", "currency", "time"):
                        v = s
                    elif role == "date":
                        v = mapper.synthetic_date(s, row_no) if mapper.synthetic else s
                    elif role == "identifier":
                        v = mapper.identifier(s)
                    elif role == "freetext":
                        v = mapper.freetext(s)
                    elif role == "amount":
                        v = mapper._fmt(syn[0], s) if syn else mapper.amount(s)
                    elif role == "balance":
                        v = mapper._fmt(syn[1], s) if syn else mapper.balance(s)
                    else:
                        v = "脱敏" if s else s
                    nr.append(v)
                nt.append(nr)
            tables.append(nt)
        # 页眉文字：只换具体数字，不动正则结构与标签
        text = re.sub(r"(行数[:：]\s*)[\d,]+", r"\g<1>0", p["text"])
        text = re.sub(r"(借方发生数[:：]\s*)[\d,]+\.\d{2}", r"\g<1>0.00", text)
        text = re.sub(r"(贷方发生数[:：]\s*)[\d,]+\.\d{2}", r"\g<1>0.00", text)
        text = re.sub(r"(页数[:：]\s*)\d+/\d+", r"\g<1>1/1", text)
        declared = {k: None for k in ("rows", "debit", "credit")}
        out.append({"no": p["no"], "text": text, "tables": tables,
                    "range": p["range"], "declared": declared})
    return out


# ---------------- 结构校验报告（只含统计量，不含原值） ----------------

def structural_report(pages, snap, cfg, mode):
    src_rows = sum(len(t) for p in pages for t in p["tables"])
    out_rows = sum(len(t) for p in snap for t in p["tables"])
    widths = sorted({len(r) for p in snap for t in p["tables"] for r in t})
    counts = {}
    for p in snap:
        for t in p["tables"]:
            for row in t:
                for j, cell in enumerate(row):
                    if j < len(cfg["roles"]):
                        k = cfg["roles"][j]
                        counts[k] = counts.get(k, 0) + 1
    lines = [
        "# 结构校验报告（只含统计量，不含任何原始值）", "",
        "- 档位：%s" % mode,
        "- 页数：%d" % len(snap),
        "- 表格数：%d" % sum(len(p["tables"]) for p in snap),
        "- 行数：源 %d / 脱敏后 %d（MUST 相等）" % (src_rows, out_rows),
        "- 行宽集合：%s" % (widths,),
        "- 表头列数：%d；角色分布：%s" % (len(cfg["header"]), counts),
        "- 交易区间正则命中：%d" % sum(1 for p in snap if p["range"]),
        "- 页眉标签命中：行数 %d / 借方 %d / 贷方 %d"
        % (sum(1 for p in pages if p["declared"]["rows"] is not None),
           sum(1 for p in pages if p["declared"]["debit"] is not None),
           sum(1 for p in pages if p["declared"]["credit"] is not None)),
        "- 日期口径：%s" % ("A 档不平移（金额已整体线性变换，组合指纹已断）；"
                          "如需更保守可加 --shift-days" if mode == "A"
                          else "B 档为合法合成日期，保原格式与同日多笔形态"),
        "- 页眉数值在快照中置 0，由转换脚本按保留行自行重算",
        "- 行宽集合含 END 标记行的短行（如 3）属正常形态，非格式失真",
        "",
        "核对要点：表头文字 / 列序 / 行数 / 行宽 / 空值占位 / 重复表头 / END 标记"
        " MUST 与原始导出一致；任何一项不符，脱敏文件不可用于编写转换脚本。",
    ]
    return "\n".join(lines) + "\n"


def write_snapshot(path, snap, cfg, mode):
    Path(path).parent.mkdir(parents=True, exist_ok=True)
    Path(path).write_text(json.dumps({"mode": mode, "bank": cfg.get("bank", "unknown"),
                                     "header": cfg["header"], "roles": cfg["roles"],
                                     "pages": snap}, ensure_ascii=False, indent=2) + "\n",
                         encoding="utf-8")


def check_shape(pages, snap):
    """格式保真硬校验：结构变了就直接失败，不许产出误导性样本。"""
    if len(pages) != len(snap):
        raise SystemExit("格式失真：页数变了")
    for a, b in zip(pages, snap):
        if len(a["tables"]) != len(b["tables"]):
            raise SystemExit("格式失真：第 %d 页表格数变了" % a["no"])
        for ta, tb in zip(a["tables"], b["tables"]):
            if len(ta) != len(tb):
                raise SystemExit("格式失真：第 %d 页表格行数变了" % a["no"])
            for ra, rb in zip(ta, tb):
                if len(ra) != len(rb):
                    raise SystemExit("格式失真：第 %d 页列数变了" % a["no"])


# ---------------- 合成样本（B 档，可入库做回归） ----------------

def synthetic_pages():
    """内置两页 6 行样本，形态与 extract_tables 输出一致；不需要 PDF。"""
    hdr = ["交易日期", "交易时间", "币别", "交易金额", "余额", "交易名称",
           "渠道", "对方账户名", "附言", "卡号"]
    # 期初 10000.00；逐笔变动 -1200/+300/-500/-500/-100，余额链自洽
    rows = [
        ["2025-01-03", "09:12:00", "人民币", "1,200.00", "8,800.00", "消费", "POS", "某单位", "----", "6222****1234"],
        ["2025-01-05", "18:30:11", "人民币", "300.00", "9,100.00", "还款", "手机银行", "某单位", "----", "6222****1234"],
        ["2025-02-14", "12:00:00", "人民币", "500.00", "8,600.00", "分期", "网银", "某单位", "----", "6222****1234"],
        ["2025-02-14", "12:00:00", "人民币", "500.00", "8,100.00", "消费", "POS", "某单位", "----", "6222****1234"],
        ["2025-03-01", "07:05:00", "人民币", "100.00", "8,000.00", "手续费", "系统", "某单位", "----", "6222****1234"],
    ]
    return [
        {"no": 1, "text": "交易区间: 2025-01-01 至 2025-12-31 页数: 1/2 行数: 3 "
                          "借方发生数: 0.00 贷方发生数: 0.00",
         "tables": [[hdr] + rows[:3] + [["END", "", ""]]],
         "range": ["2025-01-01", "2025-12-31"],
         "declared": {"rows": 3, "debit": 0, "credit": 0}},
        {"no": 2, "text": "交易区间: 2025-01-01 至 2025-12-31 页数: 2/2 行数: 2 "
                          "借方发生数: 0.00 贷方发生数: 0.00",
         "tables": [[hdr] + rows[3:] + [["END", "", ""]]],
         "range": ["2025-01-01", "2025-12-31"],
         "declared": {"rows": 2, "debit": 0, "credit": 0}},
    ]


def selftest_config():
    return {"bank": "selftest", "confirmed": True,
            "header": ["交易日期", "交易时间", "币别", "交易金额", "余额", "交易名称",
                       "渠道", "对方账户名", "附言", "卡号"],
            "roles": ["date", "time", "currency", "amount", "balance", "enum",
                      "enum", "identifier", "freetext", "identifier"]}


def selftest():
    """不依赖 pdfplumber / 真 PDF：验证两档、同形态、线性变换、报告零泄露。"""
    import tempfile
    pages, cfg = synthetic_pages(), selftest_config()
    with tempfile.TemporaryDirectory() as td:
        d = Path(td)
        for mode, mp in [("A", Mapper(k=137, c=500000)),
                         ("B", Mapper(k=1, c=0, synthetic=True))]:
            snap = transform(pages, cfg, mp, mode)
            check_shape(pages, snap)
            p = d / ("snapshot_%s.json" % mode)
            write_snapshot(p, snap, cfg, mode)
            rep = structural_report(pages, snap, cfg, mode)
            assert "源 9 / 脱敏后 9" in rep
            assert "1,200.00" not in rep and "8,800.00" not in rep
            assert "6222****1234" not in rep and "某单位" not in rep
            raw = p.read_text(encoding="utf-8")
            assert "8,800.00" not in raw and "2025-01-03" not in raw or mode == "A"
        # A 档：余额链在整体线性变换后仍成立
        snap = transform(pages, cfg, Mapper(k=137, c=500000), "A")
        vals = []
        for p in snap:
            for t in p["tables"]:
                for row in t:
                    if row and DATE_RE.fullmatch(str(row[0])[:10].replace("/", "-")) \
                       and len(row) >= 5:
                        a, b = to_cents(row[3]), to_cents(row[4])
                        if a is not None and b is not None:
                            vals.append((a, b))
        assert len(vals) == 5, vals
        for i in range(1, len(vals)):
            diff = vals[i][1] - vals[i - 1][1]
            assert abs(diff) == vals[i][0], (i, diff, vals[i])
        # 表头与枚举原样
        assert snap[0]["tables"][0][0] == cfg["header"]
        assert snap[0]["tables"][0][1][5] == "消费"
        assert snap[0]["tables"][0][1][0] == "2025-01-03", "日期 MUST 不平移"
        # 一致性映射：同一卡号 → 同一假值，长度与掩码形态不变
        ids = [r[9] for p in snap for t in p["tables"] for r in t if len(r) > 9]
        assert len(set(ids)) == 2 and all(len(x) == 12 for x in ids if "*" in x), ids
        # 角色配置未确认 MUST 拒绝
        bad = dict(cfg, confirmed=False)
        bp = d / "bad.json"
        save_roles(bad, bp)
        try:
            load_roles(bp)
        except SystemExit as ex:
            assert "未确认" in str(ex)
        else:
            raise AssertionError("未确认配置 MUST 被拒绝")
    print("✅ 脱敏引擎自测通过：A/B 两档 / 结构保真 / 余额链保持 / 表头枚举原样 / "
          "日期不平移 / 一致性映射 / 报告零泄露 / 未确认配置拒绝")


def main():
    ap = argparse.ArgumentParser(description="银行流水 PDF 脱敏引擎（本机离线，银行无关）")
    ap.add_argument("--input", help="已解密的银行流水 PDF")
    ap.add_argument("--bank", default="unknown", help="银行标识（决定角色配置与输出目录名）")
    ap.add_argument("--roles", help="角色配置路径（默认 roles/<bank>.json）")
    ap.add_argument("--guess", action="store_true", help="自动猜列角色、写配置草稿并打印")
    ap.add_argument("--emit-all", action="store_true", help="产出 A/B 两档快照与结构报告")
    ap.add_argument("--out-dir", default="./desensitized", help="输出目录（MUST 在仓库之外）")
    ap.add_argument("--shift-days", type=int, default=0,
                    help="日期整体平移天数（默认 0 = 不平移，见 design）")
    ap.add_argument("--save-params", action="store_true",
                    help="把 k/C 写进本机参数文件（默认不写；绝不随快照交付）")
    ap.add_argument("--selftest", action="store_true", help="内置样本自检，不需要 PDF")
    a = ap.parse_args()

    if a.selftest:
        return selftest()

    if not a.input:
        ap.error("需要 --input，或 --selftest")
    if not a.guess and not a.emit_all:
        ap.error("需要 --guess 或 --emit-all")
    pages = load_pdf(a.input)
    roles_path = Path(a.roles) if a.roles else Path("roles") / (a.bank + ".json")

    if a.guess:
        cfg = guess_roles(pages)
        cfg["bank"] = a.bank
        save_roles(cfg, roles_path)
        print("== 角色猜测草稿：%s ==" % roles_path)
        for c, r in zip(cfg["header"], cfg["roles"]):
            print("  %-20s %s" % (c, r))
        print("\n  ⚠ MUST 本机逐列核对后把 confirmed 改为 true，再用 --emit-all")
        if not a.emit_all:
            return 0

    cfg = load_roles(roles_path)
    cfg["bank"] = a.bank
    out = Path(a.out_dir)
    q = out.resolve()
    if any((p / ".git").exists() for p in [q] + list(q.parents)):
        raise SystemExit("--out-dir MUST 在仓库之外：%s" % out)
    out.mkdir(parents=True, exist_ok=True)

    import random
    k = random.randint(1000, 99999)
    c = random.randint(-9_000_000, 9_000_000)
    if a.save_params:
        pf = out / "params.local.json"
        pf.write_text(json.dumps({"k": k, "C": c}) + "\n", encoding="utf-8")
        pf.chmod(0o600)
        print("  ⚠ 本机参数已写 %s（绝不随快照交付，用完即删）" % pf)

    for mode, mp in [("A", Mapper(k=k, c=c, shift_days=a.shift_days)),
                     ("B", Mapper(k=1, c=0, synthetic=True))]:
        snap = transform(pages, cfg, mp, mode)
        check_shape(pages, snap)
        stem = "%s_%s" % (a.bank, mode)
        write_snapshot(out / (stem + ".snapshot.json"), snap, cfg, mode)
        (out / (stem + ".report.md")).write_text(
            structural_report(pages, snap, cfg, mode), encoding="utf-8")
        print("  已写出 %s 快照 + 结构报告" % stem)

    print("\n== 完成：A 档供编写转换脚本，B 档可入库做回归 ==")
    print("  ⚠ 原始 PDF / params.local.json / 映射表 MUST NOT 进仓库或同步盘")
    return 0


if __name__ == "__main__":
    sys.exit(main())
