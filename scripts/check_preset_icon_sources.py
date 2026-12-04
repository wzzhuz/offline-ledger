#!/usr/bin/env python3
"""第 112 批：预制图标授权源检索结论 + 导入/预制尺寸一致性 静态契约。

守两件事：
  1. 四个使用者点名的品牌（中国石化 / 京东 / 东兴证券 / 我的南京）
     在第 112 批检索四个明确授权源后**找不到**，按「找不到就跳过」
     MUST NOT 被临摹成占位符塞进预制库。
  2. 预制 104px 与导入 104px MUST 一致，MUST NOT 残留 56% 旧口径。
"""
from version_contract import EXPECTED_VERSION, gradle_matches
import pathlib, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
MAIN = "app/src/main/java/com/zwz/offlineledger/"
def read(p): return (ROOT / p).read_text(encoding="utf-8")

def main():
    e = []
    catalog = read(MAIN + "ui/assets/AccountIconCatalog.kt")
    templates = read(MAIN + "data/local/AccountTemplates.kt")
    custom = read(MAIN + "ui/assets/AccountCustomIcons.kt")
    notice = read("app/src/main/assets/NOTICE")
    manage = read(MAIN + "ui/assets/AccountIconManageScreen.kt")
    build = read("tools/build_account_icons.py")
    facts = read(MAIN + "core/AppFacts.kt")

    # ---- 1. 四个品牌 MUST NOT 被临摹进预制 ----
    for k in ["sinopec", "dongxing", "mynanjing", "ic_acct_sinopec",
              "ic_acct_dongxing", "ic_acct_mynanjing", "ic_acct_jd.png"]:
        if k in catalog or k in templates:
            e.append("第 112 批检索无授权源，MUST NOT 临摹塞进预制: " + k)
    pngs = list((ROOT / "app/src/main/res/drawable-nodpi").glob("ic_acct_*.png"))
    if len(pngs) != 26:
        e.append("预制 26 个 PNG MUST 零改动，当前 %d" % len(pngs))
    # 仍是 27 键位 / 26 文件
    if catalog.count("-> R.drawable.ic_acct_") != 27:
        e.append("drawableFor 27 个键位 MUST 不变")

    # ---- 2. 尺寸口径一致 ----
    import re
    if "val inner = 104" not in custom or "0.56f" in custom:
        e.append("导入 MUST 为 104px 且 MUST NOT 残留旧缩放常量")
    if not re.search(r"thumbnail\(\(104,\s*104\)", build):
        e.append("预制构建脚本 MUST 仍是 104px")
    if "56% 内缩" in notice:
        e.append("NOTICE MUST NOT 再写 56% 内缩（第 112 批已修订）")
    if "104px" not in notice or "104px" not in facts:
        e.append("NOTICE / AppFacts MUST 同步 104px 口径")

    # ---- 3. 检索结论与跳过口径 MUST 登记 ----
    for k in ["icongo/bank-logos", "Simple Icons", "Tabler", "gilbarbara/logos",
              "不随包分发", "自行准备透明底纯图形 PNG 导入"]:
        if k not in notice:
            e.append("NOTICE 缺授权源/跳过登记: " + k)
    # 第 139 批 P3-c：说明文案会改，改锁「自定义图标导入出口」结构锚点。
    if "AccountCustomIcons" not in manage or "AccountIconBox" not in manage:
        e.append("管理页 MUST 保留自定义图标导入 / 预览出口")
    for f, k in [
        ("openspec/changes/archive/2026-12-02-preset-icon-sources-and-import-scale/proposal.md", "104px"),
        ("openspec/changes/archive/2026-12-02-preset-icon-sources-and-import-scale/tasks.md", "跳过"),
        ("openspec/project.md", "第 112 批"),
        ("docs/页面优化经验与避坑指南.md", "§7.92"),
    ]:
        if not (ROOT / f).is_file() or k not in read(f):
            e.append("文档未登记: " + f)
    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_preset_icon_sources.py" not in read(wf):
            e.append(wf + " 未挂新脚本")
    if not gradle_matches():
        e.append("版本号未升 " + EXPECTED_VERSION)

    if e:
        for x in e: print("  FAIL", x)
        print("check_preset_icon_sources: %d 项失败" % len(e)); return 1
    print("check_preset_icon_sources: PASS（四品牌无授权源跳过 / 预制26零改动 / 导入与预制同为104px / " + EXPECTED_VERSION + "）")
    return 0

if __name__ == "__main__": sys.exit(main())
