#!/usr/bin/env python3
"""第 96 批：设置菜单**层级**静态契约检查。

判据（写进 design，避免又变成凭感觉排）：
- 一级只放「用户会主动找、且是完整独立功能域」的入口（第 108 批起 7 张卡，无组标题）
- 「怎么记一笔」的五项元数据收进二级「记账配置」
- 「已删数据与诊断」收进二级「数据与备份」
- 所有 route 字符串逐字不变，只改调用点所在层级

第 95 批那套「4 个分组小节 + 8 张平铺卡」已被本批推翻，
旧断言从这里统一收口，不再散落在 check_virtual_books.py 里。
"""
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def read(rel):
    with open(os.path.join(ROOT, rel), encoding="utf-8") as f:
        return f.read()


def main():
    e = []
    top = read("app/src/main/java/com/zwz/offlineledger/ui/settings/SettingsScreen.kt")
    pages = read("app/src/main/java/com/zwz/offlineledger/ui/settings/SettingsPages.kt")
    app = read("app/src/main/java/com/zwz/offlineledger/ui/LedgerApp.kt")

    # ---- 一级：7 张卡（含「关于」），MUST NOT 有组标题 ----
    if "SectionTitle(" in top or "fun SectionTitle" in top:
        e.append("设置一级 MUST NOT 有分组小节标题（第 95 批已撤）")
    for card in ['onOpen("backup")', 'onOpen("ledger")',
                 'onOpen("virtual-book-settings")', 'onOpen("prefs")',
                 'onOpen("security")', 'onOpen("about")',
                 'TextIntakeActivity.ACTION_TEXT_INTAKE_DEBUG']:
        if card not in top:
            e.append("设置一级丢入口：" + card)
    for label in ['数据与备份', '自动记账', '记账配置',
                  '虚拟账本', '偏好', '安全', '关于']:
        if 'title = "%s"' % label not in top:
            e.append("设置一级缺卡片：" + label)
    # 五项元数据入口 MUST NOT 再直接挂一级
    for moved in ['onOpen("tags")', 'onOpen("bulk")', 'onOpen("trash")',
                  'onOpen("categories")', 'onOpen("templates")', 'onOpen("budgets")']:
        if moved in top:
            e.append("元数据/数据入口 MUST 收进二级，不应出现在设置一级：" + moved)

    # ---- 二级「记账配置」：五项平铺，无 vm / 无健康自检 ----
    i = pages.index("fun RecordConfigSettingsScreen")
    cfg = pages[i:]
    if 'SettingsPageTopBar("记账配置"' not in cfg:
        e.append("记账配置页标题不对")
    for route in ['onOpen("categories")', 'onOpen("preset-sync")', 'onOpen("tags")',
                  'onOpen("templates")', 'onOpen("bulk")', 'onOpen("budgets")']:
        if route not in cfg:
            e.append("记账配置页缺入口：" + route)
    for bad in ['onOpen("trash")', 'runHealthCheck', 'settingsVm()']:
        if bad in cfg:
            e.append("记账配置页 MUST NOT 混入数据域内容：" + bad)
    if 'LedgerSettingsScreen' in pages:
        e.append("旧 LedgerSettingsScreen 残留")

    # ---- 二级「数据与备份」：回收站 + 健康自检 ----
    j = pages.index("fun BackupSettingsScreen")
    bkp = pages[j:i]
    for k in ['onOpenTrash', 'SettingGroupCard("回收站"', 'runHealthCheck()',
              'state.healthText']:
        if k not in bkp:
            e.append("数据与备份页缺第 96 批迁入项：" + k)

    # ---- NavHost：route 字符串逐字不变，只改调用点 ----
    for route in ['composable("ledger")', 'composable("preset-sync")', 'composable("tags")', 'composable("bulk")',
                  'composable("trash")', 'composable("templates")',
                  'composable("budgets")', 'composable("categories")',
                  'composable("backup")']:
        if route not in app:
            e.append("NavHost route 被改动或丢失：" + route)
    if 'RecordConfigSettingsScreen(' not in app:
        e.append("LedgerApp 未接 RecordConfigSettingsScreen")
    if 'onOpenTrash = { navController.navigate("trash") }' not in app:
        e.append("BackupSettingsScreen 未接 onOpenTrash")

    if e:
        for x in e:
            print("FAIL:", x)
        print("设置菜单层级静态检查失败：%d 项" % len(e))
        return 1
    print("设置菜单层级静态检查通过")
    return 0


if __name__ == "__main__":
    sys.exit(main())
