#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 183 批建、第 184 批翻转：转账流水行双账户 / 账户行布局 静态契约。

第 183 批只读 RecordListRowCard，是「明细 Tab 没改」没被 CI 拦住的直接原因。
第 184 批按 §7.119 / §7.120 翻转为同时读两套行组件 + 共享函数文件。

守五条：
1. 两组件都调 accountPairLabel 单一出口，组合逻辑只在 core/AccountLabel.kt
2. 时间行与账户行分离：时间行 maxLines=1 只承载 showDate 前缀 + timeLabel，
   账户行独占一行 maxLines=2 + Ellipsis；分类 MUST 留在 secondary，不并进时间行
3. 明细 Tab 继续用 RecordRowCard，MUST NOT 借本批做第 168 批 §9 二期迁移
4. 第 183 批活跃 delta / 主 spec / 活文档 §7.174 已按本批翻转留痕
5. 纯 JVM 单测、双 workflow 挂载、版本单一真相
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
    """只取代码行：注释里出现的结构名词不该被当成实现残留。"""
    return "\n".join(
        l for l in text.splitlines()
        if not l.lstrip().startswith(("*", "//", "/*"))
    )


def main():
    e = []
    shared = C(MAIN + "ui/components/RecordListRowCard.kt")
    detail = C(MAIN + "ui/components/RecordRowCard.kt")
    cs, cd = code(shared), code(detail)
    labels = C(MAIN + "core/AccountLabel.kt")
    cl = code(labels)
    row = C(MAIN + "ui/components/RecordListRow.kt")
    dao = C(MAIN + "data/local/dao/RecordDao.kt")
    screen = C(MAIN + "ui/detail/DetailScreen.kt")
    master = C("openspec/specs/reporting-ui/spec.md")
    delta = C("openspec/changes/polish-filter-help-keyword-transfer-row/"
              "specs/reporting-ui/spec.md")
    guide = C("docs/页面优化经验与避坑指南.md")
    guard = C("scripts/check_record_list_pages.py")
    test = C("app/src/test/java/com/zwz/offlineledger/core/AccountPairLabelTest.kt")

    # ---- 1. 正面：单一组合出口 ----
    if "fun accountPairLabel(" not in cl:
        e.append("core/AccountLabel.kt 缺共享账户组合出口")
    for k in ["isTransfer: Boolean", "fromName: String?, fromLast4: String?",
              "toName: String?, toLast4: String?",
              "isTransfer && from != null && to != null -> \"$from → $to\"",
              "else -> from ?: to ?: \"-\""]:
        if k not in cl:
            e.append("accountPairLabel 缺组合口径：" + k)
    for name, txt in [("RecordListRowCard", cs), ("RecordRowCard", cd)]:
        if "accountPairLabel(" not in txt:
            e.append(name + " MUST 调用共享账户组合出口")
        if "type == RecordType.TRANSFER" not in txt:
            e.append(name + " 缺转账类型分叉传参")
    for k in ["val from = accountLabel(fromName, fromLast4)",
              "val to = accountLabel(toName, toLast4)"]:
        if k not in cl:
            e.append("两账户 MUST 都走 accountLabel 单一组合点：" + k)
    if "fun accountLabel(name: String?, last4: String?)" not in cl:
        e.append("accountLabel 实现 MUST NOT 改动（卡号后四位单一真相）")

    # ---- 2. 正面：时间行与账户行分离 ----
    for name, txt in [("RecordListRowCard", cs), ("RecordRowCard", cd)]:
        for k in ["text = account", "maxLines = 2", "overflow = TextOverflow.Ellipsis",
                  "maxLines = 1", "heightIn(min = 60.dp)", "TagChips(row.tagNames)"]:
            if k not in txt:
                e.append(name + " 缺行结构锚点：" + k)
        if txt.count("maxLines = 2") < 1:
            e.append(name + " 账户行 MUST maxLines = 2")
    if "MonthRange.dateLabel(row.localDate)" not in cs:
        e.append("公共出口时间行 MUST 保留 showDate 日期前缀")
    if 'text = (if (showDate) MonthRange.dateLabel(row.localDate) + " · " else "") +' not in cs:
        e.append("公共出口时间行 MUST 只承载 showDate 前缀 + timeLabel")
    # 分类仍在 secondary，且时间行不混入分类
    for name, txt in [("RecordListRowCard", cs), ("RecordRowCard", cd)]:
        if "listOfNotNull(" not in txt or 'joinToString(" · ")' not in txt:
            e.append(name + " secondary 组成 MUST NOT 改动")
        if "category.takeIf { primary != category }" not in txt:
            e.append(name + " 分类 MUST 留在 secondary 行")
    for name, txt in [("RecordListRowCard", cs), ("RecordRowCard", cd)]:
        for bad in ['timeLabel + " · " + category', 'timeLabel + " · " + account',
                    'accountLabel(row.fromAccountName', '" → -"']:
            if bad in txt:
                e.append(name + " 残留旧行结构 / 伪账户写法：" + bad)
    # 既有视觉口径零回归
    for k in ['RecordType.EXPENSE -> "←"', 'RecordType.INCOME -> "→"',
              'RecordType.TRANSFER -> "⇄"', 'RecordType.SETTLEMENT -> "↩"',
              'RecordType.TRANSFER -> "转账"', "TextDecoration.LineThrough",
              "signedAmount(type, row.amountCents)"]:
        if k not in cs:
            e.append("公共出口方向箭头 / 金额 / 主标题口径被改：" + k)
    for k in ["fun RecordRowCard(row: RecordRow", 'Modifier.width(92.dp)',
              'RecordType.TRANSFER -> "⇄"', "amountColor(type)",
              "LedgerType.AmountRow", "ListDivider(Modifier.padding(horizontal = 16.dp))"]:
        if k not in cd:
            e.append("明细行组件既有口径被改：" + k)

    # ---- 3. 不做二期迁移、投影零改动 ----
    if "RecordRowCard(row = row" not in code(screen):
        e.append("明细 Tab MUST 继续用 RecordRowCard(row = row（§9 二期迁移前置条件不成立）")
    if "明细 Tab 本批 MUST 零改动（二期迁移登记）" not in guard:
        e.append("check_record_list_pages.py 的明细 Tab 零改动断言 MUST 保留")
    for k in ["val toAccountName: String?", "val toAccountLast4: String?",
              "val fromAccountName: String?", "fun RecordRow.toListRow()",
              "fun DrillRow.toListRow()"]:
        if k not in row:
            e.append("RecordListRow 字段 / 边界转换 MUST NOT 改动：" + k)
    if "ta.name AS toAccountName" not in dao or "fa.name AS fromAccountName" not in dao:
        e.append("pagedFiltered 投影 MUST NOT 改动（两账户数据本就齐备）")
    if cs.count("fun RecordListRowCard(") != 1:
        e.append("流水列表 MUST 仍只有一个公共行出口（第 168 批）")

    # ---- 4. 活跃 delta / 主 spec / 活文档翻转留痕 ----
    for k in ["口径翻转留痕（第 184 批", "账户行 SHALL 独占一行",
              "第 184 批修订"]:
        if k not in delta:
            e.append("第 183 批活跃 delta 未当场修订 / 缺翻转留痕：" + k)
    contract = delta.split("## 口径翻转留痕", 1)[0]
    for bad in ["第三行 SHALL 保持 `maxLines = 1` + `TextOverflow.Ellipsis` 与 `showDate` 前缀口径",
                "本能力 SHALL 只改 `RecordListRowCard` 单一公共出口"]:
        if bad in contract:
            e.append("第 183 批活跃 delta 契约区仍留旧结论：" + bad[:40])
    for k in ["口径翻转留痕（第 184 批", "账户行 SHALL 独占一行"]:
        if k not in master:
            e.append("主 spec 未整块替换 / 缺第 184 批翻转留痕：" + k)
    if "第三行 SHALL 保持 `maxLines = 1` + `TextOverflow.Ellipsis` 与 `showDate` 前缀口径" in master:
        e.append("主 spec 仍留旧行结构契约")
    if "第 184 批翻转" not in guide:
        e.append("活文档 §7.174 表格未翻转")
    for k in ["accountPairLabel("]:
        if k not in guard:
            e.append("check_record_list_pages.py 未同步翻转共享出口锚点")
    for bad in ['" → "', "type == RecordType.TRANSFER"]:
        if bad in guard.split("# ---- 正面：单一公共组件 ----",1)[-1].split("# ---- 正面：路由与区间口径 ----",1)[0] and bad in ['" → "']:
            e.append("check_record_list_pages.py 仍锁第 183 批旧锚点")

    # ---- 5. 单测、版本、双 workflow ----
    if "class AccountPairLabelTest" not in test or test.count("@Test") < 5:
        e.append("AccountPairLabelTest MUST ≥5 个 @Test 覆盖组合形态")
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
    print("check_transfer_pair_row: PASS（两组件共享出口 / 时间行与账户行分离 / "
          "不做二期迁移 / 第 184 批翻转留痕 / 双 workflow）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
