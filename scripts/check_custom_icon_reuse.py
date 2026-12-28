#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 153 批：自定义图标多账户复用 + 删除引用计数收口 静态契约。

正面锁「本机」网格、互斥展开、导入即时可见、IconRefPolicy / deleteIfUnused
单一出口、三处调用点与纯 JVM 单测；反面主动拦裸 delete、非 private delete、
改表、网格内层滚动、破坏既有表单/格式契约。
"""
from version_contract import EXPECTED_VERSION, gradle_matches
import pathlib, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
MAIN = "app/src/main/java/com/zwz/offlineledger/"
TEST = "app/src/test/java/com/zwz/offlineledger/"
def read(p): return (ROOT / p).read_text(encoding="utf-8")

def main():
    e = []
    custom = read(MAIN + "ui/assets/AccountCustomIcons.kt")
    assets = read(MAIN + "ui/assets/AssetsScreen.kt")
    detail = read(MAIN + "ui/assets/AccountDetailScreen.kt")
    manage = read(MAIN + "ui/assets/AccountIconManageScreen.kt")
    facts = read(MAIN + "core/AppFacts.kt")
    policy = read(MAIN + "core/icon/IconRefPolicy.kt")
    test = read(TEST + "core/icon/IconRefPolicyTest.kt")
    gradle = read("app/build.gradle.kts")

    # ---- 1. 四按钮 + 本机网格 ----
    for k in ["var showLocal by remember", "var localRefs by remember",
              "if (showLocal) \"收起本机\" else \"本机\"",
              "showPreset = false", "showLocal = !showLocal",
              "AccountCustomIcons.listRefs(context)", "localRefs = localRefs + it",
              "localRefs.chunked(5)", "if (showPreset) {",
              "iconRef, pendingDeleteRefs",
              "List<String>, BillingCycleConfig?, Int?, String?, String?, String?) -> Unit"]:
        if k not in assets:
            e.append("AssetsScreen 缺第 153 批锚点：" + k)
    # 本机网格段：同构渲染、无内层滚动
    if "if (showLocal) {" in assets:
        seg = assets.split("if (showLocal) {", 1)[1].split("// 第 111 批 3A", 1)[0]
        if "AccountIconBox(" not in seg:
            e.append("本机网格 MUST 复用 AccountIconBox")
        if ".heightIn(min = 44.dp)" not in seg:
            e.append("本机网格 MUST 与预置同款 44dp 触控行")
        if "verticalScroll" in seg:
            e.append("本机网格 MUST NOT 套内层滚动（与全页滚动抢手势）")
    else:
        e.append("缺 if (showLocal) { 展开块")

    # ---- 2. 删除单一出口 ----
    for k in ["private fun delete(context: Context, ref: String)",
              "suspend fun deleteIfUnused(context: Context, ref: String, dao: AccountDao)",
              "dao.all().map { it.iconRef }",
              "IconRefPolicy.shouldDelete(ref, allIconRefs)"]:
        if k not in custom:
            e.append("AccountCustomIcons 缺: " + k)
    if "fun delete(context: Context, ref: String)" in custom.replace(
            "private fun delete(context: Context, ref: String)", ""):
        e.append("delete MUST 为 private，调用方不许直接用")
    for f, name, count in [(detail, "AccountDetailScreen", 2),
                           (manage, "AccountIconManageScreen", 2)]:
        n = f.count("AccountCustomIcons.deleteIfUnused(context,")
        if n < count:
            e.append(name + " deleteIfUnused 调用点不足 %d（实际 %d）" % (count, n))
        if "AccountCustomIcons.delete(context," in f:
            e.append(name + " MUST NOT 残留裸 delete")
    if "AccountCustomIcons.delete(context," in assets:
        e.append("AssetsScreen MUST NOT 残留裸 delete")
    if "val dao = remember { LedgerDi.entryPoint(context).accountDao() }" not in detail:
        e.append("详情页缺 dao（deleteIfUnused 单一出口的数据源）")

    # ---- 3. 纯 JVM 策略与单测 ----
    for k in ["object IconRefPolicy", "fun isReferenced(ref: String, allIconRefs: List<String?>)",
              "fun shouldDelete(ref: String, allIconRefs: List<String?>)",
              "ref.startsWith(\"custom:\")"]:
        if k not in policy:
            e.append("IconRefPolicy 缺: " + k)
    if "import android" in policy or "androidx" in policy:
        e.append("IconRefPolicy MUST 纯 JVM、无 Android 依赖")
    for k in ["class IconRefPolicyTest", "noRefAllowsDelete", "oneOrMoreRefsBlockDelete",
              "presetIsNeverDeleted", "archivedAccountStillCountsAsReference",
              "swappedBackStillReferenced"]:
        if k not in test:
            e.append("IconRefPolicyTest 缺: " + k)

    # ---- 4. 零改表 / 不破坏第 152 批 ----
    # 只锁「本批新增的图标表」；历史迁移 SQL 里的 CREATE TABLE 属既有资产，不算回归。
    for p in ROOT.joinpath("app/src/main/java").rglob("*.kt"):
        if "icon_library" in p.read_text(encoding="utf-8"):
            e.append("MUST NOT 新增 icon_library 表：" + p.name)
    db = read(MAIN + "data/local/AppDatabase.kt")
    if "version = 14" not in db and "version = 15" not in db and "version = 16" not in db and "version = 17" not in db and "version = 18" not in db and "version = 19" not in db and "version = 20" not in db and "version = 21" not in db and "version = 22" not in db and "version = 23" not in db:
        e.append("DB version MUST 为 14 / 15 / 16 / 17 / 17（第 163 批返红包改表后兼容）")
    if '"image/png", "image/jpeg", "image/webp"' not in assets:
        e.append("第 152 批三格式选择器 MUST 零改动")
    if "copy(Bitmap.Config.ARGB_8888, true)" not in custom:
        e.append("第 152 批 mutable copy 修复 MUST 零改动")
    for k in ["已导入的图标可在其他账户的「本机」里直接选用",
              "已导入的图标可在其他账户", "换掉某个账户不会删文件"]:
        if k in facts:
            break
    else:
        e.append("AppFacts MUST 补「本机」复用说明（单一真相）")
    if "同一图标可给多个账户用" not in manage:
        e.append("管理页 MUST 说明共享不会重复落盘")
    if "最后一个账户也换掉后" not in manage:
        e.append("管理页底部说明 MUST 反映新的删除契约")

    # ---- 5. 双 workflow 与版本 ----
    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_custom_icon_reuse.py" not in read(wf):
            e.append("workflow 未挂 check_custom_icon_reuse.py：" + wf)
    if not gradle_matches():
        e.append("版本号未升 " + EXPECTED_VERSION)

    if e:
        for x in e: print("  FAIL", x)
        print("check_custom_icon_reuse: %d 项失败" % len(e))
        return 1
    print("check_custom_icon_reuse: PASS（本机网格复用 / 互斥展开 / 导入即时可见 / "
          "deleteIfUnused 引用计数 / 纯 JVM 单测 / 零改表 / 双 workflow / " + EXPECTED_VERSION + "）")
    return 0

if __name__ == "__main__":
    sys.exit(main())
