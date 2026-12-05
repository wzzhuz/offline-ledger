#!/usr/bin/env python3
"""第 108 批：三段式关于页 + 自有自适应图标 静态契约。"""
from version_contract import EXPECTED_VERSION, gradle_matches
import pathlib, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
MAIN = "app/src/main/java/com/zwz/offlineledger/"

def read(p):
    return (ROOT / p).read_text(encoding="utf-8")

def main():
    e = []
    facts = read(MAIN + "core/AppFacts.kt")
    for k in ["object AppFacts", "const val CATEGORY_PRIORITY", "const val PRIVACY_BASELINE",
              "val MECHANISMS", "val FAQS", "草稿里手选 > 文本分类规则",
              "按交易对方的历史推断 > 账单分类映射",
              "余额调整怎么用"]:
        if k not in facts:
            e.append("AppFacts 缺: " + k)
    if "import android" in facts or "androidx" in facts:
        e.append("AppFacts MUST 纯 JVM")

    # 第 133 批：关于页 MUST 用一个具体数字例子讲清「校准之后怎么用」。
    # 第 149 批：本金回收举例（净收入 / 零收入 / 净亏损三种边界）
    if '"中奖返款怎么记" to' not in facts:
        e.append("机制速查 MUST 改为「中奖返款怎么记」举例")
    for k in ["买彩票先付 10 元", "没中奖就结束", "中奖了进这笔的详情页",
              "统计只认净收入 20，支出 0", "中奖 10 记零收入，中奖 5 记支出 5"]:
        if k not in facts:
            e.append("中奖返款举例缺关键要素：" + k)
    if '"本金回收怎么记" to' in facts:
        e.append("旧双录页文案 MUST 清除")
    if '"余额调整怎么用" to' not in facts:
        e.append("机制速查 MUST 新增「余额调整怎么用」举例")
    for k in ["也叫余额校准", "1,000.00", "998.50", "-1.50", "上次核对",
             "撤销", "彻底删除"]:
        if k not in facts:
            e.append("余额调整举例缺关键要素：" + k)
    if facts.count("\\n") < 6 and "余额调整怎么用" in facts:
        e.append("举例 MUST 拆成短行（转义换行），MUST NOT 堆成一大段")
    # MUST NOT 把完整设计口径搬进关于页（第 108 批单一真相约束）
    if "尾差阈值" in facts or "hasAnchorSnapshot" in facts:
        e.append("关于页 MUST NOT 承载阈值 / 快照字段等设计口径")

    about = read(MAIN + "ui/settings/AboutScreen.kt")
    for k in ["BuildConfig.VERSION_NAME", "AppFacts.PRIVACY_BASELINE",
              "AppFacts.MECHANISMS", "AppFacts.FAQS", "机制速查", "常见问题",
              "ExpandableCard", "SettingsPageTopBar"]:
        if k not in about:
            e.append("AboutScreen 缺: " + k)
    if "0.2." in about:
        e.append("关于页 MUST NOT 硬编码版本号")

    # 口径单一真相：规则页与提示词 MUST 引用常量，不得再写一份完整链
    act = read(MAIN + "ui/intake/TextIntakeActivity.kt")
    if '"优先级：" + AppFacts.CATEGORY_PRIORITY' not in act:
        e.append("规则页 MUST 引用 AppFacts.CATEGORY_PRIORITY")
    if "分类优先级：${AppFacts.CATEGORY_PRIORITY}" not in act:
        e.append("RULE_PROMPT MUST 引用 AppFacts.CATEGORY_PRIORITY")
    if "我在草稿里手选 > 文本分类规则" in act or "> 本列表 >" in act:
        e.append("旧口径字面串 MUST 清除，避免两处漂移")
    if "const val RULE_PROMPT" in act:
        e.append("RULE_PROMPT 用字符串模板后 MUST 改成 val（const 不支持模板）")
    doc = read("docs/自动记账规则生成提示词.md")
    if "我在草稿里手选 > 文本分类规则" in doc or "> 本列表 >" in doc:
        e.append("提示词文档 MUST 与 AppFacts.CATEGORY_PRIORITY 一致，旧字面串须清除")
    if "core/AppFacts.CATEGORY_PRIORITY" not in doc:
        e.append("提示词文档 MUST 注明优先级链同源出口")

    settings = read(MAIN + "ui/settings/SettingsScreen.kt")
    if 'title = "关于"' not in settings or 'onOpen("about")' not in settings:
        e.append("设置一级缺「关于」卡")
    if "隐私基线：不声明 INTERNET" in settings:
        e.append("隐私基线 MUST 搬进关于页，设置页不再重复")
    app = read(MAIN + "ui/LedgerApp.kt")
    if 'composable("about")' not in app or "AboutScreen(" not in app:
        e.append("NavHost 未接 about 路由")

    # ---- 图标 ----
    man = read("app/src/main/AndroidManifest.xml")
    for k in ['android:icon="@mipmap/ic_launcher"',
              'android:roundIcon="@mipmap/ic_launcher_round"',
              'android:icon="@mipmap/ic_launcher_clipboard"']:
        if k not in man:
            e.append("Manifest 图标未接: " + k)
    for bad in ["@android:drawable/sym_def_app_icon", "@android:drawable/ic_input_add"]:
        if bad in man:
            e.append("MUST NOT 再用系统默认图标: " + bad)

    mip = "app/src/main/res/mipmap-anydpi-v26/"
    for f in ["ic_launcher.xml", "ic_launcher_round.xml", "ic_launcher_clipboard.xml"]:
        if not (ROOT / mip / f).is_file():
            e.append("缺 adaptive icon: " + f)
        else:
            t = read(mip + f)
            for tag in ["<background", "<foreground", "<monochrome"]:
                if tag not in t:
                    e.append(f + " 缺 " + tag)
    dr = "app/src/main/res/drawable/"
    for f in ["ic_launcher_foreground.xml", "ic_launcher_background.xml",
              "ic_launcher_monochrome.xml", "ic_launcher_clipboard_foreground.xml",
              "ic_launcher_clipboard_background.xml", "ic_launcher_clipboard_monochrome.xml",
              "ic_shortcut_record.xml", "ic_shortcut_clipboard.xml"]:
        if not (ROOT / dr / f).is_file():
            e.append("缺矢量资源: " + f)
    sc = read("app/src/main/res/xml/shortcuts.xml")
    if "@android:drawable/ic_input_add" in sc:
        e.append("shortcuts MUST NOT 继续共用系统加号")
    if sc.count("ic_shortcut_record") != 1 or sc.count("ic_shortcut_clipboard") != 1:
        e.append("两个 shortcut MUST 用各自图标")

    gradle = read("app/build.gradle.kts")
    if "buildConfig = true" not in gradle:
        e.append("关于页读 BuildConfig.VERSION_NAME，MUST 开 buildConfig")
    if 'buildConfigField("String", "VERSION_NAME"' not in gradle:
        e.append("AGP 8 默认不再生成 VERSION_NAME，MUST 显式 buildConfigField")
    if not gradle_matches():
        e.append("版本号未升 " + EXPECTED_VERSION)

    test = ROOT / "app/src/test/java/com/zwz/offlineledger/core/AppFactsTest.kt"
    if not test.is_file():
        e.append("缺 AppFactsTest.kt")
    else:
        t = test.read_text(encoding="utf-8")
        for k in ["priorityChainIsSingleTruth", "mechanismsEmbedPriority", "noAndroidImport",
                  "balanceAdjustmentExampleIsShortAndConcrete"]:
            if k not in t:
                e.append("单测未覆盖: " + k)

    for f, k in [("openspec/project.md", "第 108 批"),
                 ("docs/页面优化经验与避坑指南.md", "§7.88"),
                 ("openspec/changes/archive/2026-12-01-about-page-and-launcher-icon/proposal.md", "三段式"),
                 ("openspec/specs/reporting-ui/spec.md", "关于页")]:
        if not (ROOT / f).is_file() or k not in read(f):
            e.append("文档未登记: " + f)

    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_about_and_launcher.py" not in read(wf):
            e.append(wf + " 未挂 check_about_and_launcher.py")

    if e:
        for x in e:
            print("  FAIL", x)
        print("check_about_and_launcher: %d 项失败" % len(e))
        return 1
    print("check_about_and_launcher: PASS（三段式关于页 / 口径单一真相 / 自适应矢量图标 / 双入口可区分 / 版本 " + EXPECTED_VERSION + "）")
    return 0

if __name__ == "__main__":
    sys.exit(main())
