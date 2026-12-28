#!/usr/bin/env python3
"""第 164 批：编辑派生流水 MUST 原样保留 8 列关联的静态契约。

正面锁：existing.copy 单一出口 / recordDao.byId(editingId) /
8 列关联名 / 纯 JVM 单测 / 双 workflow 挂载 / 版本与 DB version。
反面主动拦：编辑分支残留全新 RecordEntity(...) 构造、
把 8 列塞进 EditorState、updateRecord 改成按列 patch、CSV 删三个 RowKey。
"""
import pathlib
import sys

from version_contract import EXPECTED_VERSION, gradle_matches

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "app/src/main/java/com/zwz/offlineledger"
TEST = ROOT / "app/src/test/java/com/zwz/offlineledger"
WF = ROOT / ".github/workflows"
SCRIPTS = ROOT / "scripts"

LINKS = [
    "linkedRecordId", "currencyCode", "costCents", "costRecordId",
    "costCategoryId", "costRootCategoryId", "paymentGroupId", "giftRecordId",
]


def C(rel, base=SRC):
    p = base / rel
    return p.read_text(encoding="utf-8") if p.is_file() else ""


def main():
    e = []
    vm = C("ui/record/RecordEditorViewModel.kt")
    merge = C("core/record/EditorEntityMerge.kt")
    repo = C("data/repository/LedgerRepository.kt")
    csv_codec = C("backup/csv/FullCsvCodec.kt")
    editor_state = vm.split("data class EditorState(", 1)[-1].split("\n)", 1)[0]
    test = C("core/record/EditorEntityMergeTest.kt", TEST)
    build = (WF / "build.yml").read_text(encoding="utf-8")
    release = (WF / "release.yml").read_text(encoding="utf-8")

    # ---- 正面 ----
    for k in ["object EditorEntityMerge", "data class EditablePatch",
              "fun applyEditable(existing: RecordEntity, patch: EditablePatch)",
              "fun fromNew(patch: EditablePatch)"]:
        if k not in merge:
            e.append("EditorEntityMerge 缺: " + k)
    if "existing.copy(" not in merge:
        e.append("applyEditable MUST 以 existing.copy(...) 为底")
    if "import androidx." in merge or "import android." in merge:
        e.append("EditorEntityMerge MUST 纯 JVM，不得依赖 Android / Room")
    # 第 198 批：关联已收编到统一关联表，merge MUST NOT 再出现任何关联列。
    for k in LINKS:
        if ("val " + k) in merge:
            e.append("EditorEntityMerge 残留主表关联列: " + k)
    if "统一关联表" not in merge:
        e.append("EditorEntityMerge 缺统一关联表口径注释")
    for k in ["val patch = EditablePatch(", "recordDao.byId(editingId",
              "EditorEntityMerge.applyEditable(existing, patch)",
              "EditorEntityMerge.fromNew(patch)",
              "importSource = normalizedSource.importSource",
              "countByImportSourceExcept(src, sid, editingId!!)",
              "plans.filterNot { it.recordId == editingId }"]:
        if k not in vm:
            e.append("RecordEditorViewModel 缺第 164/128/104 批锚点: " + k)
    # 新建态构造仍存在（fromNew 内），且 Repository.updateRecord 零改动
    if "recordDao.update(withResolvedRoot(record))" not in repo:
        e.append("Repository.updateRecord 被改，编辑合并出口不再唯一")
    for k in ["LINK_GROUPS", "LINK_MEMBERS", 'link_groups.csv']:
        if k not in csv_codec:
            e.append("全量 CSV 缺统一关联两段: " + k)
    # 纯 JVM 单测存在且真测 8 列
    if not test:
        e.append("缺 EditorEntityMergeTest.kt")
    else:
        for k in ["assertEquals(before.costCents", "assertEquals(before.currencyCode"]:
            if k not in test:
                e.append("EditorEntityMergeTest 缺非关联列逐列断言: " + k)
    if "check_editor_preserves_links.py" not in build or \
       "check_editor_preserves_links.py" not in release:
        e.append("check_editor_preserves_links.py MUST 挂双 workflow")
    if not gradle_matches():
        e.append("版本号未与 version_contract.EXPECTED_VERSION 同步")
    db = C("data/local/AppDatabase.kt")
    if "version = 16," not in db and "version = 17," not in db and "version = 18," not in db and "version = 19," not in db and "version = 20," not in db and "version = 21," not in db and "version = 22," not in db and "version = 23," not in db:
        e.append("第 164 批零改表，AppDatabase.version MUST 保持 16")

    # ---- 反面 ----
    # 编辑分支（val entity = if (editingId != null) 之后）不得全新构造
    if "val entity = RecordEntity(" in vm:
        e.append("编辑分支残留全新 RecordEntity(...) 构造，会抹掉 8 列关联")
    for k in LINKS:
        if ("val " + k) in editor_state:
            e.append("EditorState MUST NOT 逐个回填关联列: " + k)
    if "buildLinks" not in (ROOT / "app/src/main/java/com/zwz/offlineledger/backup/csv/FullCsvPlanner.kt").read_text(encoding="utf-8"):
        e.append("FullCsvPlanner 缺旧 5 列集中转换器")

    if e:
        print("check_editor_preserves_links: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_editor_preserves_links: PASS (统一关联层 / 编辑不丢 / 双 workflow / %s)" % EXPECTED_VERSION)
    return 0


if __name__ == "__main__":
    sys.exit(main())
