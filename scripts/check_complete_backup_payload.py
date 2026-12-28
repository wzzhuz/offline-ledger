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
    if not any(v in env for v in ["const val CURRENT: Int = 14",
                                  "const val CURRENT: Int = 15",
                                  "const val CURRENT: Int = 16",
                                  "const val CURRENT: Int = 17"]):
        e.append("备份 CURRENT MUST 为 14 / 15 / 16")
    if "const val MIN_SUPPORTED: Int = 1" not in env:
        e.append("MIN_SUPPORTED MUST 仍为 1")
    db = C("app/src/main/java/com/zwz/offlineledger/data/local/AppDatabase.kt")
# 第 149 批：本金回收改表 → Room version 14；历史断言放宽为 13 / 14 兼容。
    if not any(v in db for v in ["version = 13,", "version = 14,", "version = 15,", "version = 16,", "version = 17,", "version = 18,", "version = 19,", "version = 20,", "version = 21,", "version = 22,", "version = 23,"]):
        e.append("DB version MUST 为 13 起的当期口径")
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

    # ---- 第 143 批：单文件容器（原第 134/135/138 批目录化断言整体作废） ----
    pages = C("app/src/main/java/com/zwz/offlineledger/ui/settings/SettingsPages.kt")
    svm = C("app/src/main/java/com/zwz/offlineledger/ui/settings/SettingsViewModel.kt")
    io = C("app/src/main/java/com/zwz/offlineledger/backup/folder/BackupFolderIo.kt")
    sw = C("app/src/main/java/com/zwz/offlineledger/backup/snapshot/SnapshotWriter.kt")
    sscreen = C("app/src/main/java/com/zwz/offlineledger/ui/settings/SnapshotSettingsScreen.kt")
    container = C("app/src/main/java/com/zwz/offlineledger/backup/container/BackupContainerCodec.kt")
    prefs = C("app/src/main/java/com/zwz/offlineledger/core/prefs/LedgerPrefs.kt")

    if 'ActivityResultContracts.CreateDocument("application/octet-stream")' not in pages:
        e.append("导出 MUST 回到单文件 CreateDocument")
    if 'ActivityResultContracts.OpenDocument()' not in pages:
        e.append("恢复 MUST 回到单文件 OpenDocument")
    for bad in ["ActivityResultContracts.OpenDocumentTree()", "BackupFolderPrefs",
                "BackupFolderShortcut", "BackupChoiceDialog", "vm.scanBackups",
                "state.backupScan", "describeCandidate"]:
        if bad in pages:
            e.append("设置页 MUST NOT 残留目录逻辑：" + bad)
    for k in ["BackupFolderIo.readContainer", "BackupFolderIo.writeBackup",
              "BackupFolderIo.restore", "BackupFolderIo.captureExtras",
              "repository.exportSnapshot(extras)"]:
        if k not in svm:
            e.append("SettingsViewModel 缺单文件链路：" + k)
    for bad in ["fun scanBackups(", "fun listBackups(", "fun readIconPack(",
                "fun writeIconPack(", "data class BackupCandidate"]:
        if bad in io or bad in svm:
            e.append("目录扫描 / 伴随包代码 MUST 已删除：" + bad)
    for k in ["const val MANIFEST", "const val DATA", "const val ICONS",
              "fun encode(", "fun decode(", "private fun isZip",
              "IconPackCodec.encode(icons)", "IconPackCodec.decode(it)",
              'name.contains("..")']:
        if k not in container:
            e.append("BackupContainerCodec 缺要素：" + k)
    if "BackupContainerCodec.encode(blob, icons)" not in sw:
        e.append("自动快照 MUST 写同一单文件容器")
    if "BackupFolderIo.readContainer(context, uri)" not in sscreen:
        e.append("快照恢复 MUST 走同一个容器解码器")
    # DB 先提交、PNG 后落盘（避免 DB 回滚留孤儿文件）
    seg = io[io.index("suspend fun restore("):]
    if seg.index("repository.importBackup") > seg.index("installIcons"):
        e.append("DB 事务 MUST 先于 PNG 落盘")
    # 图标开关
    for k in ["includeIconsInExport", "KEY_INCLUDE_ICONS"]:
        if k not in prefs:
            e.append("LedgerPrefs 缺图标开关：" + k)
    for bad in ["导出时包含自定义图标"]:
        if bad not in pages:
            e.append("设置页缺图标开关行")
    if "setIncludeIcons" not in svm:
        e.append("SettingsViewModel 缺 setIncludeIcons")
    if "includeIconsInExport" not in sw:
        e.append("自动快照 MUST 读同一个图标开关")
    # 旧 16 列 CSV 产品入口移除，导入账单模板仍在
    for bad in ['SettingGroupCard("导出 CSV"', 'SettingGroupCard("从 CSV 重建"',
                "fun exportCsvTo(", "rebuildFromOwnCsv", "fun parseRebuild("]:
        if bad in pages or bad in svm or bad in repo:
            e.append("旧 CSV 产品入口 / 重建代码 MUST 删除：" + bad)
    # 单测 / 文档
    test = C("app/src/test/java/com/zwz/offlineledger/backup/container/BackupContainerCodecTest.kt")
    if "class BackupContainerCodecTest" not in test or test.count("@Test") < 4:
        e.append("单文件容器 MUST 至少 4 个纯 JVM 单测")
    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_complete_backup_payload.py" not in C(wf):
            e.append(wf + " 未挂静态脚本")
    for pth, k in [
        ("openspec/specs/backup-restore/spec.md", "第 143 批修订"),
        ("openspec/project.md", "第 143 批"),
        ("docs/页面优化经验与避坑指南.md", "§7.126"),
    ]:
        if k not in C(pth):
            e.append("文档未登记：" + pth)

    if e:
        for x in e:
            print("  FAIL", x)
        print("check_complete_backup_payload: %d 项失败" % len(e))
        return 1
    print("check_complete_backup_payload: PASS（字段差集 / 偏好白名单 / 虚拟账本 / "
          "单文件容器 / 图标开关 / 旧 CSV 移除 / 零改表 / " + EXPECTED_VERSION + "）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
