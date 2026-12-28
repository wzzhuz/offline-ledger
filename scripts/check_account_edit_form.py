#!/usr/bin/env python3
"""第 109 批：编辑账户表单与「添加资产账户」同构 静态契约。

判据（写进 design）：同域表单 MUST 同壳。旧实现是 AlertDialog 小弹窗 +
无滚动 Column，13 个控件挤在一起，且和同文件第 59 批的新建页两套语言。
"""
from version_contract import EXPECTED_VERSION, gradle_matches
import pathlib, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
MAIN = "app/src/main/java/com/zwz/offlineledger/"


def read(p):
    return (ROOT / p).read_text(encoding="utf-8")


def main():
    e = []
    assets = read(MAIN + "ui/assets/AssetsScreen.kt")
    detail = read(MAIN + "ui/assets/AccountDetailScreen.kt")
    editor = read(MAIN + "ui/record/RecordEditorDialog.kt")

    # ---- 同壳：近全屏 Dialog，MUST NOT 再用 AlertDialog ----
    if "fun EditAccountDialog(" not in assets:
        e.append("EditAccountDialog 函数丢失（check_installment 也依赖此字面串）")
    i = assets.index("fun EditAccountDialog(")
    seg = assets[i:]
    for k in ["Dialog(", "DialogProperties(usePlatformDefaultWidth = false)",
              "Surface(\n            modifier = Modifier.fillMaxSize()",
              "verticalScroll(rememberScrollState())",
              ".weight(1f)\n                        .fillMaxWidth()"]:
        if k not in seg:
            e.append("编辑账户缺近全屏/滚动结构: " + k[:60])
    if "AlertDialog(" in seg:
        e.append("编辑账户 MUST NOT 再用 AlertDialog 小弹窗")
    if "DropdownMenu(" in seg:
        e.append("币种 MUST NOT 再用内联 DropdownMenu")

    # ---- 2A：五组分组标题，复用 AssetFormSectionTitle ----
    for label in ["账户信息", "账户类型", "卡种（可选）", "余额与币种", "账户图标"]:
        if 'AssetFormSectionTitle("%s")' % label not in seg:
            e.append("缺分组标题: " + label)
    if "fun AssetFormSectionTitle" not in assets:
        e.append("MUST 复用新建页的 AssetFormSectionTitle，不许另画一套")
    if seg.count("RoundedCornerShape(16.dp)") < 3:
        e.append("分组卡片 MUST 用 CardSurface 圆角容器")

    # ---- 3A：TopBar + 底部两处保存，与新建页逐字一致 ----
    add = assets[assets.index("private fun AddAccountDialog("):i]
    for k in ['text = "编辑账户"', 'TextButton(onClick = save) { Text("保存"',
              'Text("保存")']:
        if k not in seg:
            e.append("缺两处保存 / TopBar 标题: " + k)
    if seg.count('Text("保存"') != 2:
        e.append("TopBar + 底部 MUST 恰好两处保存")
    if '.heightIn(min = 52.dp)' not in seg:
        e.append("底部固定保存 MUST 守住 52dp 拇指区")
    if 'text = "添加资产账户"' not in add:
        e.append("新建页基线被改动，无法判定同构")

    # ---- 币种 BottomPickerSheet（点空白关闭 / 即时写 state）----
    if "BottomPickerSheet(" not in seg or "LedgerCurrency.SUPPORTED" not in seg:
        e.append("币种 MUST 走 BottomPickerSheet 列出 SUPPORTED")
    if "currency = code; showCurrencySheet = false" not in seg:
        e.append("币种 MUST 即时写 state（关闭不回滚）")
    if "fun BottomPickerSheet(" not in editor or "private fun BottomPickerSheet" in editor:
        e.append("BottomPickerSheet MUST 保持 public 供跨包复用")
    if "import com.zwz.offlineledger.ui.record.BottomPickerSheet" not in assets:
        e.append("缺 BottomPickerSheet import")

    # ---- 第 115 批：金额/卡号键盘与 chip 均分已上移到共用组件 ----
    # 编辑页切片里只剩卡号数字键盘；Decimal 与均分由共用组件保证，
    # 由 check_account_form_parity.py 逐项锁死，本脚本不再重复扫切片。
    if "KeyboardOptions(keyboardType = KeyboardType.Number)" not in seg:
        e.append("卡号 MUST 走数字键盘")
    for k in ["AccountTypeChips(type)", "CardKindChips(cardKind)",
              "AccountBalanceFields("]:
        if k not in seg:
            e.append("编辑页 MUST 调用第 115 批共用字段组件: " + k)
    if "var showPreset by remember { mutableStateOf(false) }" not in seg:
        e.append("预置图标网格 MUST 默认收起")
    if "if (showPreset) {" not in seg:
        e.append("缺展开态")
    if ".heightIn(max = 180.dp)" in seg or ".verticalScroll(rememberScrollState())" in seg.split("if (showPreset) {")[1]:
        e.append("展开网格 MUST NOT 再带 180dp 内层滚动（与全页滚动抢手势）")

    # ---- 契约零改动 ----
    # 第 113 批 11 参数；第 169 批末尾加 initialBalanceDate → 12 参数。
    if "iconRef, pendingDeleteRefs" not in seg or "List<String>, BillingCycleConfig?, Int?, String?, String?, String?) -> Unit" not in seg:
        e.append("onConfirm MUST 为 15 参数（含 initialBalanceDate / settlementTail4 / investmentMatchWords）且把 billing 传出")
    if "onConfirm(name, type, initial, limit, currency, include, last4, cardKind, iconRef)" in seg:
        e.append("旧 9 参数调用 MUST 清除")
    if "fun editAccount(" not in read(MAIN + "ui/assets/AssetsViewModel.kt"):
        e.append("editAccount 丢失")
    if "EditAccountDialog(" not in detail:
        e.append("账户详情页 ⋮ 调用点丢失")
    if 'Text("编辑账户")' not in detail:
        e.append("详情页 ⋮ 菜单项字面串被改动（check_installment 依赖）")

    # ---- 版本与文档 ----
    gradle = read("app/build.gradle.kts")
    if not gradle_matches():
        e.append("版本号未升 " + EXPECTED_VERSION)
    for f, k in [("openspec/project.md", "第 109 批"),
                 ("docs/页面优化经验与避坑指南.md", "§7.89"),
                 ("openspec/specs/reporting-ui/spec.md", "编辑账户表单"),
                 ("openspec/changes/archive/2026-12-02-account-edit-form-polish/proposal.md", "五组")]:
        if not (ROOT / f).is_file() or k not in read(f):
            e.append("文档未登记: " + f)
    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_account_edit_form.py" not in read(wf):
            e.append(wf + " 未挂新脚本")

    if e:
        for x in e:
            print("  FAIL", x)
        print("check_account_edit_form: %d 项失败" % len(e))
        return 1
    print("check_account_edit_form: PASS（近全屏同壳 / 五组分组 / 两处保存 / 币种 sheet / 数字键盘 / chip 均分 / 网格收起 / 契约零改动 / " + EXPECTED_VERSION + "）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
