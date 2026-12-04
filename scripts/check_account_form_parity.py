#!/usr/bin/env python3
"""第 115 批：新建账户页与编辑账户页 MUST 共用同一份字段组件。"""
from version_contract import EXPECTED_VERSION, gradle_matches
import pathlib, sys
ROOT = pathlib.Path(__file__).resolve().parent.parent
MAIN = "app/src/main/java/com/zwz/offlineledger/"
def read(p): return (ROOT / p).read_text(encoding="utf-8")

def main():
    e = []
    a = read(MAIN + "ui/assets/AssetsScreen.kt")
    add = a[a.index("private fun AddAccountDialog("):a.index("fun EditAccountDialog(")]
    edit = a[a.index("fun EditAccountDialog("):]
    shared = a[:a.index("private fun AddAccountDialog(")]

    # 1. 共用组件存在且只定义一次
    for fn in ["private fun AccountType.formLabel()",
               "private fun AccountTypeChips(",
               "private fun CardKindChips(",
               "private fun AccountBalanceFields("]:
        if shared.count(fn) != 1:
            e.append("共用组件 MUST 唯一定义: " + fn)
        if fn in add or fn in edit:
            e.append("共用组件 MUST NOT 内联复制进任一表单: " + fn)

    # 2. 两页 MUST 各调用一次，杜绝再漂移
    for call in ["AccountTypeChips(type)", "CardKindChips(cardKind)",
                 "AccountBalanceFields("]:
        if add.count(call) != 1:
            e.append("新建页 MUST 调用一次: " + call)
        if edit.count(call) != 1:
            e.append("编辑页 MUST 调用一次: " + call)

    # 3. 账户类型：一行 4 个均分，MUST NOT 再两行
    # 4 枚 chip 由 entries.forEach 循环渲染，代码里 weight(1f) 只出现一次，
    # 故断言「有 weight + 遍历全部枚举」，不是数 literal 出现次数。
    labels = shared[shared.index("private fun AccountType.formLabel()"):shared.index("private fun AccountTypeChips(")]
    at = shared[shared.index("private fun AccountTypeChips("):shared.index("private fun CardKindChips(")]
    ck = shared[shared.index("private fun CardKindChips("):shared.index("private fun AccountBalanceFields(")]
    if "AccountType.entries.chunked(2)" in a:
        e.append("账户类型 MUST NOT 再 chunked(2) 分两行")
    if "Modifier.weight(1f)" not in at or "AccountType.entries.forEach" not in at:
        e.append("账户类型 MUST 在单个 Row 里遍历全部 4 个枚举并 weight 均分")
    if "maxLines = 1" not in at:
        e.append("短名 MUST maxLines=1 防 360dp 截断")
    if "资产账户 / 信用负债 / 充值·储值卡 / 投资理财" not in at:
        e.append("MUST 给全称图例，避免短名看不懂")
    for short in ['"资产"', '"信用"', '"储值"', '"理财"']:
        if short not in labels:
            e.append("缺短名 " + short)
    # 全称仍保留给分组头 / 账户选择器
    lt = read(MAIN + "data/model/LedgerTypes.kt")
    if '"充值 / 储值卡"' not in lt or '"投资理财"' not in lt:
        e.append("displayName() 全称 MUST NOT 被短名覆盖")
    if "Modifier.weight(1f)" not in ck or ck.count(' to "') < 3:
        e.append("卡种 MUST 3 枚 weight 均分")

    # 4. 余额与额度：两页 MUST 都包卡片 + spacedBy，MUST NOT 裸铺
    bf = shared[shared.index("private fun AccountBalanceFields("):shared.index("/**\n * 第 113 批")]
    if bf.count("KeyboardType.Decimal") < 2:
        e.append("期初余额 / 信用额度 MUST 都走小数键盘")
    add_balance = add[add.index('AssetFormSectionTitle("余额")'):add.index("if (type == AccountType.LIABILITY) {\n                            BillingCycleSection")]
    if "OutlinedTextField" in add_balance:
        e.append("新建页余额区 MUST NOT 再内联输入框（两框挤在一起的旧写法）")
    if "AccountBalanceFields(" not in add_balance:
        e.append("新建页余额区 MUST 调用共用组件")
    for name, seg, title in [("新建页", add, '"余额"'), ("编辑页", edit, '"余额与币种"')]:
        i = seg.index("AssetFormSectionTitle(" + title + ")")
        block = seg[i:i + 900]
        if "Arrangement.spacedBy(8.dp)" not in block:
            e.append(name + " 余额组 MUST 有 spacedBy(8.dp)")
        if "RoundedCornerShape(16.dp)" not in block:
            e.append(name + " 余额组 MUST 包 CardSurface 圆角卡")
    # 新建页卡号补数字键盘
    if "KeyboardType.Number" not in add:
        e.append("新建页卡号后四位 MUST 走数字键盘")

    # 5. 版本与文档
    if not gradle_matches():
        e.append("版本号未升 " + EXPECTED_VERSION)
    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_account_form_parity.py" not in read(wf):
            e.append(wf + " 未挂新脚本")
    for f, k in [
        ("openspec/changes/archive/2026-12-02-account-form-parity/proposal.md", "第 115 批"),
        ("openspec/changes/archive/2026-12-02-account-form-parity/tasks.md", "共用"),
        ("openspec/project.md", "第 115 批"),
        ("docs/页面优化经验与避坑指南.md", "§7.95"),
    ]:
        if not (ROOT / f).is_file() or k not in read(f):
            e.append("文档未登记: " + f)

    if e:
        for x in e: print("  FAIL", x)
        print("check_account_form_parity: %d 项失败" % len(e)); return 1
    print("check_account_form_parity: PASS（账户类型一行4个均分+短名 / 卡种均分 / 两页共用余额组件+卡片间距 / 数字键盘 / " + EXPECTED_VERSION + "）")
    return 0

if __name__ == "__main__": sys.exit(main())
