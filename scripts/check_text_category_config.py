#!/usr/bin/env python3
"""第 107 批：「文本分类」结构化可配列表 静态校验。"""
from version_contract import EXPECTED_VERSION, gradle_matches
import pathlib, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
MAIN = "app/src/main/java/com/zwz/offlineledger/"

def read(p):
    return (ROOT / p).read_text(encoding="utf-8")

def main():
    e = []
    core = read(MAIN + "core/intake/TextCategoryConfig.kt")
    if "import android" in core or "androidx" in core:
        e.append("TextCategoryConfig MUST 纯 JVM，不得引用 Android / Compose")
    for k in ["data class TextCategoryEntry", "object TextCategoryConfig",
              "const val DISABLED", "fun defaults(", "fun sanitizeKey(",
              "fun buildPath(", "fun encode(", "fun decode(", "fun toPatchLines(",
              "fun migrateFromPatch(", "fun upsert(", "fun replaceKey(",
              "fun removeOrDisable(", "fun restore(", "isDefaultKey(oldKey)",
              'rootName + " > " + leafName']:
        if k not in core:
            e.append("TextCategoryConfig 缺: " + k)

    prefs = read(MAIN + "core/prefs/LedgerPrefs.kt")
    for k in ["textIntakeTextCategoryRules", "KEY_TEXT_INTAKE_TEXT_CATEGORY_RULES"]:
        if k not in prefs:
            e.append("LedgerPrefs 未登记: " + k)

    act = read(MAIN + "ui/intake/TextIntakeActivity.kt")
    for k in ["TextCategoryConfig", "TextCategoryEntry", "textCategoryEntries",
              "persistEntries", "effectivePatch", "handBudget", "structuredLines", "migrateFromPatch(prefs.textIntakeRulePatch)",
              "文本分类规则（按原文关键词预填分类）", "+ 添加", "已配置", "已禁用",
              "CategorySelectDialog(", "buildPath(rootName, c.tileName)",
              "tcShowCategorySheet", "其他规则增补（手写一行词）",
              "文本分类请用上面的列表", "第 107 批", "AlertDialog("]:
        if k not in act:
            e.append("TextIntakeActivity 缺: " + k)
    if "TextIntakeRules.withPatch(rulePatch)" in act:
        e.append("MUST 使用 effectivePatch，不能只吃手写 patch")
    if 'label = { Text("状态词 / 优惠词 / 噪声 / 分类映射") },' in act:
        e.append("规则增补 label MUST 改成账单分类映射并点明文本分类用列表")

    rules = read(MAIN + "core/intake/TextIntakeRules.kt")
    for k in ["TEXT_CATEGORY", "textCategoryRules", "fun withPatch(patch: String)"]:
        if k not in rules:
            e.append("TextIntakeRules.withPatch MUST 零改动: " + k)

    settings = read(MAIN + "ui/settings/SettingsScreen.kt")
    if 'title = "自动记账"' not in settings:
        e.append("设置一级菜单 MUST 去掉误导性的「/ 文本诊断」")
    if "文本分类规则" not in settings:
        e.append("设置一级菜单副标题 MUST 点明文本分类规则入口")

    test = ROOT / "app/src/test/java/com/zwz/offlineledger/core/intake/TextCategoryConfigTest.kt"
    if not test.is_file():
        e.append("缺 TextCategoryConfigTest.kt")
    else:
        t = test.read_text(encoding="utf-8")
        for k in ["defaultsAreTheTwoBuiltInParkingRules", "encodeDecodeRoundTripAndDirtyRows",
                  "migrateFromPatchStripsOnlyTextCategoryLines",
                  "removingDefaultKeyKeepsDisabledRowSoItCannotResurrect",
                  "buildPathUsesGreaterThanNotSlash"]:
            if k not in t:
                e.append("单测未覆盖: " + k)

    doc = read("docs/自动记账规则生成提示词.md")
    for k in ["文本分类规则", "点「+ 添加」", "第 107 批"]:
        if k not in doc:
            e.append("提示词文档未同步: " + k)
    for f, k in [("openspec/project.md", "第 107 批"),
                 ("docs/页面优化经验与避坑指南.md", "§7.87"),
                 ("openspec/changes/archive/2026-12-04-text-intake-diagnosis/tasks.md", "第 107 批"),
                 ("openspec/changes/archive/2026-12-04-text-intake-diagnosis/specs/reporting-ui/spec.md", "结构化")]:
        if k not in read(f):
            e.append("文档未登记: " + f)

    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_text_category_config.py" not in read(wf):
            e.append(wf + " 未挂 check_text_category_config.py")
    if not gradle_matches():
        e.append("版本号未升 " + EXPECTED_VERSION)

    if e:
        for x in e: print("  FAIL", x)
        print("check_text_category_config: %d 项失败" % len(e))
        return 1
    print("check_text_category_config: PASS（结构化列表 / 纯 JVM 编解码 / 一次性迁移 / 默认不复活 / 入口可见 / 版本 " + EXPECTED_VERSION + "）")
    return 0

if __name__ == "__main__":
    sys.exit(main())
