#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 183 批：转账流水行同时显示转出与转入账户 静态契约。

守四条：
1. TRANSFER 且两账户都在时第三行拼 `from → to`，两处均走 accountLabel 单一组合点
2. 其它类型 / 缺一侧走原回退链，方向与金额等既有视觉口径零回归
3. 只改 RecordListRowCard 单一公共出口，RecordListRow 字段与 pagedFiltered 投影零改动
4. 双 workflow 挂载、版本单一真相
"""
import pathlib
import sys

from version_contract import gradle_matches

BASE = pathlib.Path(__file__).resolve().parents[1]
MAIN = "app/src/main/java/com/zwz/offlineledger/"
WF = ".github/workflows/"


def C(rel):
    p = BASE / rel
    return p.read_text(encoding="utf-8") if p.is_file() else ""


def code(text):
    return "\n".join(
        l for l in text.splitlines()
        if not l.lstrip().startswith("*") and not l.lstrip().startswith("//")
    )


def main():
    e = []
    card = C(MAIN + "ui/components/RecordListRowCard.kt")
    cc = code(card)
    row = C(MAIN + "ui/components/RecordListRow.kt")
    dao = C(MAIN + "data/local/dao/RecordDao.kt")

    # ---- 1. 正面：转账态双账户 ----
    for k in ["val fromAccount = accountLabel(row.fromAccountName, row.fromAccountLast4)",
              "val toAccount = accountLabel(row.toAccountName, row.toAccountLast4)",
              "type == RecordType.TRANSFER && fromAccount != null && toAccount != null",
              '"$fromAccount → $toAccount"',
              "else -> fromAccount ?: toAccount ?: \"-\"",
              'timeLabel + " · " + account',
              "maxLines = 1"]:
        if k not in cc:
            e.append("转账行缺双账户拼接 / 回退链锚点：" + k)
    if cc.count("accountLabel(") != 2:
        e.append("两个账户 MUST 都走 accountLabel 单一组合点，且只各一次")

    # ---- 2. 反面：不许退回单账户 / 不许改既有视觉口径 ----
    if "val account = accountLabel(row.fromAccountName" in cc:
        e.append("MUST NOT 退回只取转出账户的单一 account 写法")
    if " → -" in cc or '"· 转入账户"' in cc:
        e.append("MUST NOT 显示伪账户或另造行标签")
    for k in ['RecordType.EXPENSE -> "←"', 'RecordType.INCOME -> "→"',
              'RecordType.TRANSFER -> "⇄"', 'RecordType.SETTLEMENT -> "↩"',
              '"转账"', "TagChips(row.tagNames)", "TextDecoration.LineThrough",
              "signedAmount(type, row.amountCents)"]:
        if k not in cc:
            e.append("方向箭头 / 金额 / 主标题 / 标签行 MUST 零回归：" + k)

    # ---- 3. 公共出口与投影零改动 ----
    for k in ["val toAccountName: String?", "val toAccountLast4: String?",
              "val fromAccountName: String?", "fun RecordRow.toListRow()",
              "fun DrillRow.toListRow()"]:
        if k not in row:
            e.append("RecordListRow 字段 / 边界转换 MUST NOT 改动：" + k)
    if "ta.name AS toAccountName" not in dao or "fa.name AS fromAccountName" not in dao:
        e.append("pagedFiltered 投影 MUST NOT 改动（两账户数据本就齐备）")
    if card.count("fun RecordListRowCard(") != 1:
        e.append("流水列表 MUST 仍只有一个公共行出口（第 168 批）")

    # ---- 4. 版本与双 workflow ----
    if not gradle_matches():
        e.append("gradle 与 version_contract 版本号不一致")
    for wf in ["build.yml", "release.yml"]:
        lines = C(WF + wf).splitlines()
        hit = [l for l in lines if "check_transfer_pair_row.py" in l]
        if not hit:
            e.append("workflow 未挂本脚本：" + wf)
        else:
            idx = lines.index(hit[0])
            near = [l for l in lines[max(0, idx - 3):idx + 3]
                    if "python3 scripts/check_" in l and "check_transfer_pair_row" not in l]
            indents = {len(l) - len(l.lstrip()) for l in near}
            if len(hit[0]) - len(hit[0].lstrip()) not in indents:
                e.append("挂载行缩进与相邻静态脚本不一致，YAML 会解析失败：" + wf)

    if e:
        print("check_transfer_pair_row: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_transfer_pair_row: PASS（转账行双账户 / 回退链与视觉口径零回归 / "
          "公共出口与投影零改动 / 双 workflow）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
