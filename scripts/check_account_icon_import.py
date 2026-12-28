#!/usr/bin/env python3
"""第 111 批：自定义账户图标颜色 / 白圆底 / 删除与孤儿清理 静态契约。"""
from version_contract import EXPECTED_VERSION, gradle_matches
import pathlib, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
MAIN = "app/src/main/java/com/zwz/offlineledger/"
def read(p): return (ROOT / p).read_text(encoding="utf-8")

def main():
    e = []
    custom = read(MAIN + "ui/assets/AccountCustomIcons.kt")
    assets = read(MAIN + "ui/assets/AssetsScreen.kt")
    detail = read(MAIN + "ui/assets/AccountDetailScreen.kt")
    facts = read(MAIN + "core/AppFacts.kt")
    settings = read(MAIN + "ui/settings/SettingsPages.kt")
    app = read(MAIN + "ui/LedgerApp.kt")
    manage = ROOT / (MAIN + "ui/assets/AccountIconManageScreen.kt")

    # ---- 1A：保留原色，MUST NOT 再染灰 ----
    if "GLYPH_R" in custom or "GLYPH_G" in custom or "GLYPH_B" in custom:
        e.append("MUST NOT 存在单色剪影常量")
    if "argb(a, GLYPH" in custom or "统一换成中性深灰" in custom:
        e.append("MUST NOT 把 a>0 像素覆写成单一深灰")
    if "保留原色" not in custom:
        e.append("类注释 MUST 说明保留原色")
    catalog = read(MAIN + "ui/assets/AccountIconCatalog.kt")
    if catalog.count("tint = Color.Unspecified") < 2:
        e.append("预制与自定义 MUST 都走 Color.Unspecified 渲染")
    if "Color.Unspecified" not in custom and "tint" in custom:
        e.append("import 侧不应自带 tint")

    # ---- 第 112 批：导入尺寸 MUST 与预制 104px 一致 ----
    if "val inner = 104" not in custom:
        e.append("导入 MUST 放大到 104px（与第 65 批预制同尺寸）")
    if "0.56f" in custom or "SIZE * 0.56" in custom or "56% 内缩" in custom:
        e.append("MUST NOT 残留第 64 批旧缩放口径")
    import re
    if not re.search(r"thumbnail\(\(104,\s*104\)", read("tools/build_account_icons.py")):
        e.append("构建脚本 MUST 仍是 104px 预制口径")

    # ---- 2A：白圆底明确拒绝，不做自动抠白 ----
    for k in ["nearWhite", "coverage >= 0.80", "whiteRatio >= 0.40",
              "检测到白圆底", "别自带圆底", "require(transparent > 0)"]:
        if k not in custom:
            e.append("白圆底检测缺: " + k)
    if "自动抠白" in custom and "不做自动抠白" not in custom:
        e.append("MUST NOT 静默自动抠白底")

    # ---- 3A：删除入口 + 取消保护 ----
    for k in ["pendingDeleteRefs", "fun collectOldCustom", "移除本机图标（回退自动识别）",
              "iconRef, pendingDeleteRefs", "List<String>, BillingCycleConfig?, Int?, String?, String?, String?) -> Unit"]:
        if k not in assets:
            e.append("编辑表单缺: " + k)
    # 第 153 批：删除边界整体翻转 —— 共享后 MUST 走引用计数出口。
    if "AccountCustomIcons.deleteIfUnused(context, it, dao)" not in detail:
        e.append("详情页 MUST 在保存成功后走 deleteIfUnused")
    if "deletedIconRefs.forEach" not in detail:
        e.append("MUST 遍历待删引用；取消 / 失败 MUST NOT 悬空")
    if "acc.iconRef?.let { AccountCustomIcons.deleteIfUnused(context, it, dao) }" not in detail:
        e.append("删账户 MUST 走 deleteIfUnused")
    for f, name in [(detail, "AccountDetailScreen"), (assets, "AssetsScreen")]:
        if "AccountCustomIcons.delete(context," in f:
            e.append(name + " MUST NOT 残留裸 delete（共享会误删其他账户图标）")
    # 取消路径绝不裸删（两种写法都拦）
    seg = assets[assets.index("fun EditAccountDialog("):assets.index("fun AddAccountDialog(")] if "fun AddAccountDialog(" in assets else assets[assets.index("fun EditAccountDialog("):]
    for bad in ["onDismiss = { AccountCustomIcons.delete",
                "onDismiss = { AccountCustomIcons.deleteIfUnused"]:
        if bad in seg:
            e.append("onDismiss MUST NOT 删文件")

    # ---- 集中管理页与层级 ----
    if not manage.is_file():
        e.append("缺 AccountIconManageScreen.kt")
    else:
        m = manage.read_text(encoding="utf-8")
        for k in ["fun AccountIconManageScreen(", "listRefs(context)", "accountDao().all()",
                  "被 \" + users.size", "清理全部未使用", "AccountCustomIcons.deleteIfUnused(context, ref, dao)"]:
            if k not in m:
                e.append("管理页缺: " + k)
        if "users.isEmpty()" not in m:
            e.append("被引用文件 MUST NOT 直接删")
        if "AccountCustomIcons.delete(context," in m:
            e.append("管理页 MUST NOT 残留裸 delete")
    if '"账户图标"' not in settings or 'onOpen("account-icons")' not in settings:
        e.append("记账配置 MUST 有第六项「账户图标」")
    if 'composable("account-icons")' not in app:
        e.append("NavHost 缺 account-icons 路由")
    # 设置一级 6 张卡零回归
    ss = read(MAIN + "ui/settings/SettingsScreen.kt")
    if ss.count("SettingGroupCard(") != 7:
        e.append("设置一级 6 张卡 + 关于 = 7 个入口，零回归")

    # ---- 规格单一真相 ----
    # 第 134 批：图标改「同目录可选明文伴随包」，旧「不进加密备份」结论翻转。
    for k in ['"自定义账户图标规格"', "保留原色", "别自带白圆底", "导入图标不进加密主备份",
              "账户图标"]:
        if k not in facts:
            e.append("AppFacts 口径未同步: " + k)
    if "染成中性深灰" in facts or "统一染成" in facts:
        e.append("AppFacts MUST NOT 再写染灰")
    about = read(MAIN + "ui/settings/AboutScreen.kt")
    if "AppFacts.MECHANISMS" not in about:
        e.append("关于页 MUST 引用 MECHANISMS")

    # ---- 版本 / 文档 / workflow ----
    if not gradle_matches():
        e.append("版本号未升 " + EXPECTED_VERSION)
    for f, k in [("openspec/project.md", "第 111 批"),
                 ("docs/页面优化经验与避坑指南.md", "§7.91"),
                 ("openspec/changes/archive/2026-12-02-account-icon-color-cleanup/proposal.md", "保留原色"),
        ("openspec/changes/archive/2026-12-02-preset-icon-sources-and-import-scale/proposal.md", "104px")]:
        if not (ROOT / f).is_file() or k not in read(f):
            e.append("文档未登记: " + f)
    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_account_icon_import.py" not in read(wf):
            e.append(wf + " 未挂新脚本")

    if e:
        for x in e: print("  FAIL", x)
        print("check_account_icon_import: %d 项失败" % len(e))
        return 1
    print("check_account_icon_import: PASS（保留原色 / 白圆底拒绝 / deleteIfUnused 引用计数 / "
          "取消保护 / 孤儿清理 / 记账配置第六项 / " + EXPECTED_VERSION + "）")
    return 0

if __name__ == "__main__":
    sys.exit(main())
