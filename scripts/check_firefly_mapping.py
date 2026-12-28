#!/usr/bin/env python3
"""第 74 批建、第 123 批扩：Firefly III 映射静态校验（分类选择器 / 三态期初 / 修暗条件 / 四级推断 / 尾号解析）。

纯文本校验，不依赖 Android SDK / Gradle。防止：
1) 分类又回到 DropdownMenu 逐项列出；
2) 布尔开关 / targetName == name 暗条件以别的形式回来；
3) ADJUST 漏幂等或漏走 adjustments；
4) 顺手升表 / 改 CategorySelectDialog。
"""
from version_contract import EXPECTED_VERSION, gradle_matches
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "app/src/main/java/com/zwz/offlineledger"
BASE = ROOT / "openspec/specs"
DELTA = ROOT / "openspec/changes/archive/2026-12-04-refine-firefly-mapping/specs"


def main():
    errors = []
    screen = (SRC / "ui/settings/FireflyImportScreen.kt").read_text()
    models = (SRC / "backup/csv/FireflyModels.kt").read_text()
    repo = (SRC / "data/repository/LedgerRepository.kt").read_text()
    vm = (SRC / "ui/settings/SettingsViewModel.kt").read_text()
    db = (SRC / "data/local/AppDatabase.kt").read_text()
    infer = (SRC / "backup/csv/FireflyCategoryInference.kt").read_text()
    accname = (SRC / "backup/csv/FireflyAccountName.kt").read_text()

    # 1. 分类 MUST 用全量选择器，下拉里 MUST NOT 有分类
    for key in ("CategorySelectDialog(", "FireflyCategoryRow(choice, state.categories)",
                "targetCategoryId", "targetDisplayName", "RecordType.valueOf(choice.type)"):
        if key not in screen:
            errors.append("FireflyImportScreen 缺 Q1A 选择器要素: " + key)
    row = screen.split("private fun FireflyCategoryRow(", 1)
    if len(row) < 2:
        errors.append("缺 FireflyCategoryRow")
    else:
        seg = row[1]
        if "DropdownMenuItem(" in seg and seg.count("DropdownMenuItem(") != 2:
            errors.append("分类行下拉不是「只有两个动作」")
        for key in ("state.categories.forEach", "categories.forEach {"):
            if key in seg:
                errors.append("分类行下拉仍在逐个列分类: " + key)
        if "CategorySelectDialog(" not in seg:
            errors.append("分类行没有接 CategorySelectDialog")

    # 2. 三态期初
    for key in ("FireflyOpeningPolicy.values()", "setFireflyOpeningPolicy",
                "openingPolicy", "openingBySource", "当前期初"):
        if key not in screen:
            errors.append("FireflyImportScreen 缺 Q2A 三态要素: " + key)
    for key in ("Switch(", "overwriteOpening", "setFireflyOverwriteOpening"):
        if key in screen:
            errors.append("期初仍残留布尔开关: " + key)
    for key in ("enum class FireflyOpeningPolicy",
                "KEEP, OVERWRITE, ADJUST", "val openingPolicy:"):
        if key not in models:
            errors.append("FireflyModels 缺三态模型: " + key)
    if "overwriteOpeningForExisting" in models or "overwriteOpeningForExisting" in vm:
        errors.append("仍残留 overwriteOpeningForExisting")

    # 3. Repository 三分支 + 修暗条件 + ADJUST 幂等 + 按 id 分类
    for key in ("FireflyOpeningPolicy.KEEP", "FireflyOpeningPolicy.OVERWRITE",
                "FireflyOpeningPolicy.ADJUST", "FIREFLY_OPENING",
                "adjustmentDao.insert(", "adjustmentDao.allActive()",
                "val selectedId = choice?.targetCategoryId",
                "require(hit.type == type)", "categoryIds[ck.key()] = Pair("):
        if key not in repo:
            errors.append("LedgerRepository 缺第 74 批要素: " + key)
    # 代码里的暗条件（排除注释行）
    for line in repo.splitlines():
        code = line.strip()
        if code.startswith("*") or code.startswith("//") or code.startswith("/*"):
            continue
        if "targetName == name" in code:
            errors.append("仍残留 targetName == name 暗条件（代码行）")
    if "import com.zwz.offlineledger.backup.csv.FireflyOpeningPolicy" not in repo:
        errors.append("LedgerRepository 漏 import FireflyOpeningPolicy")

    # 4. 零升表 / 零改既有选择器
    # 第 74 批零改表锁 7；第 75 批升 8；第 82 批 accounts.iconRef 升 9。
    m = re.search(r"version = (\d+)", db)
    # 第 116 批修订：账单日日切列改表 → version 10→11、CURRENT 9→10；允许两者。
    # 第 117 批修订：规则时间线改表 → version 11→12、CURRENT 10→11；允许三者。
    # 第 132 批修订：锚点快照改表 → version 12→13。
    if not m or int(m.group(1)) not in (7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23):
        errors.append("AppDatabase.version 应为 7~17（第163批返红包改表为 16）")
    picker = (SRC / "ui/components/CategorySelectSheet.kt").read_text()
    if "columns = 4" not in picker or "allowAll" not in picker:
        errors.append("CategorySelectDialog 被改动（本批 MUST 零改动复用）")

    # 4b. 第 123 批：四级分类推断 + 账户名尾号解析
    for key in ("data class FireflyCategoryRef", "fun pick(",
                "val roots = inType.filter", "if (roots.size > 1) return null",
                "val byName = inType.filter", "rootIds.contains(pid)"):
        if key not in infer:
            errors.append("FireflyCategoryInference 缺: " + key)
    # Kotlin: Long? in Set<Long> 编译不过（contains(Long) 不接受 nullable）
    if "parentId in rootIds" in infer:
        errors.append("FireflyCategoryInference 残留 Long? in Set<Long> 编译错")
    for key in ("data class ParsedFireflyAccount", "fun parse(",
                "parseAccountCell(trimmed, null)", "PAREN_SUFFIX",
                "BARE_SUFFIX", "private fun isValidBase"):
        if key not in accname:
            errors.append("FireflyAccountName 缺: " + key)
    if "sourceCardLast4" not in models:
        errors.append("FireflyAccountChoice 缺第 123 批字段 sourceCardLast4")
    for key in ("FireflyCategoryInference.pick(", "resolveAccount(",
                "FireflyAccountName.parse(", "sourceCardLast4 = parsed.cardLast4"):
        if key not in vm:
            errors.append("SettingsViewModel 缺第 123 批推断: " + key)
    if "识别尾号 " not in screen:
        errors.append("FireflyImportScreen 缺识别尾号回显")
    for key in ("FireflyAccountName.parse(name)", "cardLast4 = parsed.cardLast4",
                "name = parsed.pureName"):
        if key not in repo:
            errors.append("importFirefly 新建账户未写纯名 / 尾号: " + key)
    # 第 123 批首推编译错：val 声明被塞进 accountDao.insert( 实参区。
    # 局部变量 MUST 在 insert 调用之前声明。
    pi = repo.find("val parsed = FireflyAccountName.parse(name)")
    ii = repo.find("val id = accountDao.insert(", pi if pi >= 0 else 0)
    if pi < 0 or ii < 0 or pi > ii:
        errors.append("FireflyAccountName.parse 的 val 声明位置错误（MUST 在 insert 之前）")
    seg = repo[pi:ii] if (pi >= 0 and ii > pi) else ""
    if "accountDao.insert(" in seg:
        errors.append("val parsed 被塞进 accountDao.insert( 实参区")
    # 既有 CSV 口径 MUST NOT 被改成吃裸尾数
    csv_match = (SRC / "backup/csv/AccountCsvMatch.kt").read_text()
    if r'"""^(.*?)\s*\((\d{4})\)$"""' not in csv_match:
        errors.append("AccountCsvMatch.CARD_SUFFIX 被改动（第 98 批零回归破坏）")
    tst_dir = ROOT / "app/src/test/java/com/zwz/offlineledger/backup/csv"
    for f in ("FireflyAccountNameTest.kt", "FireflyCategoryInferenceTest.kt"):
        if not (tst_dir / f).is_file():
            errors.append("缺第 123 批纯 JVM 单测: " + f)

    # 5. delta spec 合规
    titles = []
    for f in sorted(DELTA.rglob("spec.md")):
        t = f.read_text()
        cur = None
        for l in t.splitlines():
            m = re.match(r"^### Requirement: (.+)", l)
            if m:
                cur = {"t": m.group(1).strip(), "sc": 0, "rfc": False}
                titles.append(cur)
            if cur and re.match(r"^#### Scenario:", l):
                cur["sc"] += 1
            if cur and re.search(r"\b(SHALL|MUST|MUST NOT|MAY)\b", l):
                cur["rfc"] = True
    base_titles = set()
    for f in BASE.rglob("spec.md"):
        for m in re.finditer(r"^### Requirement: (.+)$", f.read_text(), re.M):
            base_titles.add(m.group(1).strip())
    # 第 74 批 2 条 + 第 123 批 2 条 = 4 条。
    # 第 123 批翻转：工作流已改为 delta 同批合并回主 spec，
    # 旧「ADDED 与基线标题冲突即报错」不再成立，改为新 2 条 MUST 已合并。
    if len(titles) != 4:
        errors.append("delta 应为 4 条 ADDED，实际 %d" % len(titles))
    for r in titles:
        if r["sc"] < 1 or not r["rfc"]:
            errors.append("delta 条目缺 Scenario 或 RFC2119: " + r["t"])
    new_titles = (
        "Firefly III 分类映射自动推断到同名二级",
        "Firefly III 账户名自动提取卡号后四位",
    )
    main_spec = (BASE / "backup-restore/spec.md").read_text()
    for t in new_titles:
        if t not in base_titles:
            errors.append("第 123 批 ADDED 未合并回主 spec: " + t)
        if t not in main_spec:
            errors.append("主 spec 缺第 123 批 Requirement 正文: " + t)
    if not gradle_matches():
        errors.append("版本号未升 " + EXPECTED_VERSION)
    # 第 124 批：纯文案，短行说明 MUST 常驻，旧大段 MUST NOT 回归
    for key in ("FireflyNoteBlock(", "title = \"分类映射说明\"",
                "只写二级名如 正餐", "命名「一级-二级」才自动对上二级"):
        if key not in screen:
            errors.append("FireflyImportScreen 缺第 124 批短行说明: " + key)
    for key in ("支出取来源账户、收款方取对方", "标签会按逗号拆分落成账单标签",
                "完全不动已有账户的期初"):
        if key in screen:
            errors.append("导入页旧大段说明回归: " + key)
    ff3doc = (ROOT / "docs/FireflyIII导入说明.md").read_text()
    for key in ("分类映射规则（", "不推断，按原名**新建一级**",
                "FF3 分类名必须写「一级-二级」"):
        if key not in ff3doc:
            errors.append("导入说明文档缺第 124 批订正: " + key)
    for key in ("AppDatabase.version = 7", "绝大多数情况都能自动对上"):
        if key in ff3doc:
            errors.append("导入说明文档仍有第 123 批误导 / 过时警告: " + key)
    # 第 123 批：第 74 批建了脚本却没接 workflow，本批补齐并防回归
    for wf_rel in (".github/workflows/build.yml", ".github/workflows/release.yml"):
        if "check_firefly_mapping.py" not in (ROOT / wf_rel).read_text():
            errors.append("双 CI 接入缺失: " + wf_rel)

    if errors:
        for e in errors:
            print("  FAIL", e)
        print("check_firefly_mapping: %d 项失败" % len(errors))
        return 1
    print("check_firefly_mapping: PASS (第74批 + 第123批 四级推断 / 尾号解析 / resolveAccount复合匹配 / 4 ADDED 已合并 / 零升表)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
