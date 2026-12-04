#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 134 批：备份内容补齐 / 目录化 / 可选图标包的静态契约。"""
from version_contract import EXPECTED_VERSION, gradle_matches
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MAIN = ROOT / "app/src/main/java/com/zwz/offlineledger"


def C(p):
    return (ROOT / p).read_text(encoding="utf-8")


def main():
    e = []
    dto = C("app/src/main/java/com/zwz/offlineledger/backup/dto/BackupPayload.kt")
    extras = C("app/src/main/java/com/zwz/offlineledger/backup/dto/BackupExtras.kt")

    # ---- P0：字段差集（第 82 批 iconRef 漏带的直接防护） ----
    ent = C("app/src/main/java/com/zwz/offlineledger/data/local/entity/AccountEntity.kt")
    m = re.search(r"data class AccountEntity\s*\((.*?)\n\)", ent, re.S)
    entity_fields = set(re.findall(r"\b(?:val|var)\s+(\w+)\s*:", m.group(1))) if m else set()
    ma = re.search(r"data class BackupAccount\s*\((.*?)\n\)", dto, re.S)
    dto_fields = set(re.findall(r"\b(?:val|var)\s+(\w+)\s*:", ma.group(1))) if ma else set()
    missing = sorted(entity_fields - dto_fields)
    if missing:
        e.append("BackupAccount 缺 Entity 字段：" + ", ".join(missing))
    if "iconRef = iconRef" not in C(
        "app/src/main/java/com/zwz/offlineledger/data/local/LedgerMappers.kt"
    ):
        e.append("LedgerMappers 未映射 iconRef")
    lm = C("app/src/main/java/com/zwz/offlineledger/data/local/LedgerMappers.kt")
    if lm.count("iconRef = iconRef") != 2:
        e.append("iconRef MUST 双向映射（toDto / toEntity 各一处）")

    for k in ["val deletedAt: Long? = null", "val description: String = \"\""]:
        if k not in dto:
            e.append("BackupRecord 缺：" + k)
    repo = C("app/src/main/java/com/zwz/offlineledger/data/repository/LedgerRepository.kt")
    for k in ["description = it.description", "deletedAt = it.deletedAt",
              "it.deletedAt ?: System.currentTimeMillis()"]:
        if k not in repo:
            e.append("回收站导出/导入缺：" + k)

    # ---- P0：偏好白名单与安全类排除 ----
    for k in ["textIntakeTextCategoryRules", "textIntakeRulePatch",
              "textIntakeAutoCommitEnabled", "reconcileThresholdCents",
              "defaultAccountId", "accountPickerLayout", "hideAmounts",
              "reverseColors", "defaultCurrency"]:
        if k not in extras:
            e.append("BackupPreferences 缺白名单项：" + k)
    for bad in ["pinHash", "pinSalt", "appLockEnabled", "flagSecureEnabled",
                "textIntakeLog", "installmentPlansRaw", "snapshotPassphrase"]:
        if bad in extras:
            e.append("安全类 / 诊断类偏好 MUST NOT 进白名单：" + bad)
    if "accountDao.byId(p.defaultAccountId)" not in repo:
        e.append("默认账户 id 恢复后 MUST 校验存在性")
    if "prefs.textIntakeTextCategoryRules = p.textIntakeTextCategoryRules" not in repo:
        e.append("偏好 MUST 在 importBackup 事务尾部写回")

    # ---- P0：版本 ----
    env = C("app/src/main/java/com/zwz/offlineledger/backup/dto/BackupEnvelope.kt")
    if "const val CURRENT: Int = 13" not in env:
        e.append("备份 CURRENT MUST 为 13")
    if "const val MIN_SUPPORTED: Int = 1" not in env:
        e.append("MIN_SUPPORTED MUST 仍为 1")
    db = C("app/src/main/java/com/zwz/offlineledger/data/local/AppDatabase.kt")
    if "version = 13," not in db:
        e.append("本批零改表：DB version MUST 仍为 13")
    mig = C("app/src/main/java/com/zwz/offlineledger/data/local/Migrations.kt")
    if "emptyArray" not in mig:
        e.append("稳定版前 MUST NOT 注册 Migration")
    exporter = C("app/src/main/java/com/zwz/offlineledger/backup/BackupExporter.kt")
    if "preferences = snapshot.preferences" not in exporter or \
       "virtualBooks = snapshot.virtualBooks" not in exporter:
        e.append("BackupExporter MUST 透传新增字段")
    if "BackupRestoreOutcome" not in repo or "retainCustomIcons" not in repo:
        e.append("缺少恢复结果 / custom 引用降级出口")
    adao = C("app/src/main/java/com/zwz/offlineledger/data/local/dao/AccountDao.kt")
    if "UPDATE accounts SET iconRef = NULL WHERE iconRef = :ref" not in adao:
        e.append("AccountDao 缺 clearIconRef（MUST 只清 custom 引用）")

    # ---- P1：虚拟账本翻转 ----
    for k in ["data class BackupVirtualBooks", "booksRaw", "excludeByDefault"]:
        if k not in extras:
            e.append("BackupVirtualBooks 缺：" + k)
    for p, bad in [
        ("app/src/main/java/com/zwz/offlineledger/core/prefs/VirtualBookStore.kt",
         "不进备份 DTO"),
        ("app/src/main/java/com/zwz/offlineledger/ui/settings/VirtualBookSettingsScreen.kt",
         "不随加密备份恢复"),
        ("app/src/main/java/com/zwz/offlineledger/core/AppFacts.kt",
         "虚拟账本定义也不进备份"),
    ]:
        if bad in C(p):
            e.append("第 91 批旧结论未翻转：" + p.split("/")[-1])
    facts = C("app/src/main/java/com/zwz/offlineledger/core/AppFacts.kt")
    if "定义随加密备份往返" not in facts:
        e.append("关于页 MUST 写明虚拟账本定义随备份往返")

    # ---- P2-B：目录化 + 图标包 ----
    pages = C("app/src/main/java/com/zwz/offlineledger/ui/settings/SettingsPages.kt")
    if pages.count("ActivityResultContracts.OpenDocumentTree()") < 2:
        e.append("导出 / 恢复 MUST 都改成选目录")
    if 'ActivityResultContracts.CreateDocument("application/octet-stream")' in pages:
        e.append("MUST NOT 残留单文件 CreateDocument")
    # 第 138 批翻转：不再写死 null 从根起步（每次放弃要逐层退，体感差）。
    # 改为记住上次目录并以 EXTRA_INITIAL_URI 落到那一层 + 快捷直接复用。
    for k in ["BackupFolderPrefs.initialUri(context)",
              "BackupFolderPrefs.save(context, uri)",
              "BackupFolderPrefs.stale(context)",
              "直接用此目录导出", "直接用此目录恢复"]:
        if k not in pages:
            e.append("第 138 批目录快捷复用缺要素：" + k)
    if "exportLauncher.launch(null)" in pages or "importLauncher.launch(null)" in pages:
        e.append("MUST NOT 再写死 launch(null)（第 138 批已翻转）")
    svm = C("app/src/main/java/com/zwz/offlineledger/ui/settings/SettingsViewModel.kt")
    for k in ["BackupFolderIo.captureExtras", "repository.exportSnapshot(extras)",
              "BackupFolderIo.backupUriByName", "BackupFolderIo.readIconPack",
              "BackupFolderIo.restore"]:
        if k not in svm:
            e.append("SettingsViewModel 缺目录化要素：" + k)
    io = C("app/src/main/java/com/zwz/offlineledger/backup/folder/BackupFolderIo.kt")
    for k in ["const val BACKUP_NAME = \"offline-ledger-backup.olbk\"",
              "displayNameOf(context, uri)", "restore(", "installIcons(",
              "applyExtras(", "retainCustomIcons("]:
        if k not in io:
            e.append("BackupFolderIo 缺：" + k)
    # DB 先提交、文件后落盘
    i_restore = io.index("suspend fun restore(")
    seg = io[i_restore:]
    if seg.index("repository.importBackup") > seg.index("installIcons"):
        e.append("DB 事务 MUST 先于 PNG 落盘，避免 DB 失败留孤儿文件")
    codec = C("app/src/main/java/com/zwz/offlineledger/backup/icons/IconPackCodec.kt")
    for k in ["SUFFIX = \".icons.zip\"", "iconsNameFor(", "MAX_ENTRIES",
              "MAX_ENTRY_BYTES", "hasPngHeader", "name.contains(\"..\")",
              "isSafeFileName", "manifest"]:
        if k not in codec:
            e.append("IconPackCodec 缺安全 / 命名要素：" + k)
    dlg = C("app/src/main/java/com/zwz/offlineledger/ui/settings/BackupPasswordDialog.kt")
    if "明文不加密" not in dlg:
        e.append("密码弹窗 MUST 如实告知图标包不加密")
    if "明文不加密" not in svm:
        e.append("导出结果 MUST 如实告知图标包不加密")
    sw = C("app/src/main/java/com/zwz/offlineledger/backup/snapshot/SnapshotWriter.kt")
    if "BackupFolderIo.writeIconPack" not in sw or "IconPackCodec.SUFFIX" not in sw:
        e.append("自动快照 MUST 同套图标包与清理规则")

    # ---- 单测 / 脚本 / 文档 ----
    test = C("app/src/test/java/com/zwz/offlineledger/backup/IconPackCodecTest.kt")
    if "class IconPackCodecTest" not in test or test.count("@Test") < 6:
        e.append("IconPackCodec MUST 至少 6 个纯 JVM 单测且 @Test 在 class 内")
    if "路径穿越" not in test:
        e.append("单测 MUST 覆盖恶意 entry")
    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_complete_backup_payload.py" not in C(wf):
            e.append(wf + " 未挂第 134 批静态脚本")
    for p, k in [
        ("openspec/specs/backup-restore/spec.md", "第 134 批修订"),
        ("openspec/project.md", "第 134 批"),
        ("docs/页面优化经验与避坑指南.md", "§7.115"),
        ("openspec/changes/archive/2026-12-04-complete-backup-payload/proposal.md", "P2-B"),
    ]:
        if k not in C(p):
            e.append("文档未登记：" + p)

    # ---- 第 135 批：多份备份 MUST 列清单，MUST NOT 静默挑 ----
    svm2 = C("app/src/main/java/com/zwz/offlineledger/ui/settings/SettingsViewModel.kt")
    pages2 = C("app/src/main/java/com/zwz/offlineledger/ui/settings/SettingsPages.kt")
    io2 = C("app/src/main/java/com/zwz/offlineledger/backup/folder/BackupFolderIo.kt")
    for k in ["data class BackupCandidate", "fun listBackups(",
              "fun backupUriByName(", "describeCandidate(",
              "COLUMN_LAST_MODIFIED", "hasIconPack"]:
        if k not in io2:
            e.append("BackupFolderIo 缺候选清单要素：" + k)
    if "fun findBackup(" in io2 or "BackupFolderIo.findBackup" in svm2:
        e.append("第 134 批静默挑选 MUST 删除：findBackup")
    if "rows.sortedByDescending { it.name }" not in io2:
        e.append("provider 不给修改时间时 MUST 退回文件名倒序")
    for k in ["fun scanBackups(", "fun pickBackup(", "fun cancelBackupChoice(",
              "selectedBackupName = if (list.size == 1)",
              "fun importFrom(context: Context, uri: Uri, backupName: String"]:
        if k not in svm2:
            e.append("SettingsViewModel 缺第 135 批要素：" + k)
    if "list.size == 1" not in svm2 or "list.size >= 2" in svm2:
        e.append("扫描只应在唯一一份时自动确定，多份 MUST 留 UI")
    for k in ["vm.scanBackups(context, uri)", "state.backupScan?.let",
              "scan.isEmpty()", "scan.size >= 2", "BackupChoiceDialog(",
              "此文件夹没有备份", "自动快照", "将恢复",
              "vm.currentSelectedBackupName()"]:
        # 「将恢复」在弹窗文件里，单独查
        target = C("app/src/main/java/com/zwz/offlineledger/ui/settings/BackupPasswordDialog.kt") if k == "将恢复" else pages2
        if k not in target:
            e.append("SettingsPages / 弹窗缺第 135 批要素：" + k)
    if "onCancel = { vm.cancelBackupChoice(); pendingUri = null }" not in pages2:
        e.append("取消选择 MUST NOT 触发写操作")
    if "BackupFolderIo.restore(context, repository, blob, pass, icons)" in C(
        "app/src/main/java/com/zwz/offlineledger/ui/settings/SnapshotSettingsScreen.kt"
    ):
        e.append("快照恢复 MUST 传文件名")
    if 'append(" 恢复自 ").append(backupName)' not in io2:
        e.append("恢复结果 MUST 写明恢复自哪一份")
    # 导出覆盖语义与零改表没被本批带偏
    if "const val BACKUP_NAME = \"offline-ledger-backup.olbk\"" not in io2:
        e.append("导出 MUST 仍是同名覆盖，不改成时间戳留历史")
    if "const val CURRENT: Int = 13" not in env:
        e.append("本批 MUST NOT 动备份格式版本")
    for p, k in [
        ("openspec/changes/archive/2026-12-04-complete-backup-payload/design.md", "第 135 批"),
        ("openspec/specs/backup-restore/spec.md", "第 135 批修订"),
        ("openspec/project.md", "第 135 批"),
        ("docs/页面优化经验与避坑指南.md", "§7.116"),
    ]:
        if k not in C(p):
            e.append("文档未登记第 135 批：" + p)

    if e:
        for x in e:
            print("  FAIL", x)
        print("check_complete_backup_payload: %d 项失败" % len(e))
        return 1
    print("check_complete_backup_payload: PASS（字段差集 / 偏好白名单 / 虚拟账本翻转 / "
          "目录化 / 可选明文图标包 / 零改表 / " + EXPECTED_VERSION + "）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
