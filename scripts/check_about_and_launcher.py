#!/usr/bin/env python3
"""第 108 批：自有自适应图标；第 151 批：关于页四块分区 + 整行可点新页 静态契约。"""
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

    # ---- 第 151 批：案例独立成块、四块单一解析出口 ----
    for k in ["const val VERSION_NOTES", "const val GROUP_VERSION",
              "const val GROUP_MECHANISM", "const val GROUP_CASE",
              "const val GROUP_FAQ", "fun resolve(group: String, index: Int)",
              "val CASE_STUDIES", "MECHANISMS.getOrNull(index)",
              "CASE_STUDIES.getOrNull(index)", "FAQS.getOrNull(index)"]:
        if k not in facts:
            e.append("AppFacts 缺第 151 批锚点：" + k)
    # 两条举例 MUST 从机制移到案例；机制文案本身零改动
    mech = facts.split("val MECHANISMS", 1)[1].split("val CASE_STUDIES", 1)[0]
    for bad in ["中奖返款怎么记", "余额调整怎么用"]:
        if bad in mech:
            e.append("MECHANISMS MUST NOT 再混案例：" + bad)
    cases = facts.split("val CASE_STUDIES", 1)[1].split("val FAQS", 1)[0]
    for k in ["中奖返款怎么记", "报销 / 退款怎么记", "余额调整怎么用",
              "刷卡金返还怎么记", "应还款直接少了 0.18", "统计支出 17.82",
              "立减金怎么记", "统计车险开销 4000", "余额逐笔自动减",
              "买彩票先付 10 元", "没中奖就结束",
              "统计只认净收入 20，支出 0", "中奖 5 记支出 5",
              "垫付 100 元，报销到账 100", "剩余可报 40", "统计支出 0，收入不增加",
              "也叫余额校准", "1,000.00", "998.50", "-1.50", "上次核对",
              "撤销", "彻底删除",
              "定期一本通怎么记", "买定期 50000", "到期 50500",
              "编辑账户里填对方卡号尾 4", "银行两笔 = 账本两笔", "净资产 +500",
              "股票清仓怎么记", "已实现损益 +8000", "股票账户归 0",
              "历史转账改成投资", "本金自动推导，不用手填", "中行导入的投资行",
              "借款与还款怎么记", "台账:借款往来", "不建账户",
              "储值卡返红包怎么记", "可用 820", "统计支出 1020",
              "收入 20，结余 −1000", "返红包 / 赠送"]:
        if k not in cases:
            e.append("案例缺关键要素：" + k)
    if '"本金回收怎么记" to' in facts:
        e.append("旧双录页文案 MUST 清除")
    if facts.count("\\n") < 12:
        e.append("案例 MUST 拆成短行（转义换行），MUST NOT 堆成一大段")
    # MUST NOT 把完整设计口径搬进关于页（第 108 批单一真相约束）
    for bad in ["尾差阈值", "hasAnchorSnapshot", "deduction", "costRowKey"]:
        if bad in facts:
            e.append("关于页 MUST NOT 承载设计口径：" + bad)

    # ---- 第 151 批：关于页四块 + 整行可点 + 详情页 ----
    about = read(MAIN + "ui/settings/AboutScreen.kt")
    for k in ["BuildConfig.VERSION_NAME", "AppFacts.MECHANISMS",
              "AppFacts.CASE_STUDIES", "AppFacts.FAQS", "AppFacts.GROUP_VERSION",
              "AppFacts.GROUP_MECHANISM", "AppFacts.GROUP_CASE", "AppFacts.GROUP_FAQ",
              '"版本说明"', '"机制说明"', '"案例"', '"常见问题"',
              ".clickable(onClick = onClick)", "ListDivider()",
              "SettingsPageTopBar", "onOpenDetail: (String, Int) -> Unit"]:
        if k not in about:
            e.append("AboutScreen 缺: " + k)
    for bad in ["ExpandableCard", '"展开"', '"收起"', '"机制速查"',
                "mutableStateOf(false)"]:
        if bad in about:
            e.append("关于页 MUST NOT 残留旧交互：" + bad)
    if "0.2." in about:
        e.append("关于页 MUST NOT 硬编码版本号")

    detail = read(MAIN + "ui/settings/AboutDetailScreen.kt")
    for k in ["AppFacts.resolve(group, index)", "bodyLarge", "SettingsPageTopBar",
              '"内容不存在"', "AppFacts.PRIVACY_BASELINE",
              "versionName: String", '"版本 " + versionName']:
        if k not in detail:
            e.append("AboutDetailScreen 缺: " + k)
    app = read(MAIN + "ui/LedgerApp.kt")
    if 'composable("about-detail/{group}/{index}")' not in app:
        e.append("NavHost 缺 about-detail 路由")
    if "versionName = BuildConfig.VERSION_NAME" not in app:
        e.append("NavHost MUST 传 BuildConfig.VERSION_NAME 进详情页")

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
    if "机制速查" in settings:
        e.append("设置一级「关于」卡副文案 MUST 随四块分区更新")
    if "版本说明 / 机制说明 / 案例 / 常见问题" not in settings:
        e.append("设置一级「关于」卡副文案缺四块标题")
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
                  "balanceAdjustmentExampleIsShortAndConcrete",
                  "caseStudiesAreIndependentAndConcrete",
                  "creditCardRebateCaseIsShortAndConcrete",
                  "walletOffsetCaseIsShortAndConcrete",
                  "resolveCoversFourGroupsAndBounds"]:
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
    print("check_about_and_launcher: PASS（四块分区 / 整行可点新页 / 五条案例 / "
          "resolve 单一出口 / 口径单一真相 / 自适应矢量图标 / 版本 " + EXPECTED_VERSION + "）")
    return 0

if __name__ == "__main__":
    sys.exit(main())
