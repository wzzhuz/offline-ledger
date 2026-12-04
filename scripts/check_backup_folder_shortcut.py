#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 143 批翻转：原守护「上次目录快捷行」，现守护「单文件容器 + 图标开关」。

文件名保留以留痕（第 138 批能力已整体作废）；workflow 挂载点不动。
"""
from version_contract import gradle_matches
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MAIN = ROOT / "app/src/main/java/com/zwz/offlineledger"


def C(p):
    return (ROOT / p).read_text(encoding="utf-8")


def main():
    e = []
    pages = C("app/src/main/java/com/zwz/offlineledger/ui/settings/SettingsPages.kt")
    svm = C("app/src/main/java/com/zwz/offlineledger/ui/settings/SettingsViewModel.kt")
    io = C("app/src/main/java/com/zwz/offlineledger/backup/folder/BackupFolderIo.kt")
    sw = C("app/src/main/java/com/zwz/offlineledger/backup/snapshot/SnapshotWriter.kt")
    sscreen = C("app/src/main/java/com/zwz/offlineledger/ui/settings/SnapshotSettingsScreen.kt")
    spec = C("openspec/specs/backup-restore/spec.md")

    for k in ['ActivityResultContracts.CreateDocument("application/octet-stream")',
              'ActivityResultContracts.OpenDocument()',
              'SettingSwitchRow(', '导出时包含自定义图标',
              'SettingGroupCard("从文件恢复"', 'SettingGroupCard("导出全量 CSV 包"']:
        if k not in pages:
            e.append("数据页缺单文件 / 图标开关要素：" + k)
    for bad in ["BackupFolderPrefs", "BackupFolderShortcut", "BackupChoiceDialog",
                "ActivityResultContracts.OpenDocumentTree()", "vm.scanBackups",
                "state.backupScan", "直接用此目录"]:
        if bad in pages:
            e.append("第 138 批目录快捷能力 MUST 已删除：" + bad)
    for bad in ["fun scanBackups(", "fun pickBackup(", "fun cancelBackupChoice(",
                "currentSelectedBackupName", "exportCsvTo("]:
        if bad in svm:
            e.append("SettingsViewModel 残留旧方法：" + bad)
    for k in ["fun readContainer(", "fun writeBackup(", "BackupContainerCodec.encode",
              "BackupContainerCodec.decode"]:
        if k not in io:
            e.append("BackupFolderIo 缺单文件容器读写：" + k)
    for bad in ["fun listBackups(", "fun readIconPack(", "fun writeIconPack(",
                "data class BackupCandidate", "iconsNameFor("]:
        if bad in io:
            e.append("BackupFolderIo 残留目录 / 伴随包代码：" + bad)
    if "BackupContainerCodec.encode(blob, icons)" not in sw:
        e.append("自动快照 MUST 写单文件容器")
    if "BackupFolderIo.readContainer(context, uri)" not in sscreen:
        e.append("快照恢复 MUST 读单文件容器")
    if "writeIconPack" in sw or "iconsNameFor" in sw:
        e.append("自动快照 MUST NOT 再写同目录图标伴随包")
    # 主 spec：旧文保留留痕，但 MUST 有第 143 批翻转章节
    if "第 143 批修订" not in spec or "单文件备份容器" not in spec:
        e.append("主 spec 缺第 143 批修订 Requirement")
    if "旧 16 列 CSV" not in spec:
        e.append("主 spec 缺旧 CSV 移除留痕")
    if not gradle_matches():
        e.append("gradle 版本号与 version_contract.EXPECTED_VERSION 不一致")
    if e:
        print("check_backup_folder_shortcut: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_backup_folder_shortcut: PASS（单文件容器 / 图标开关 / 目录逻辑净删 / "
          "快照同容器 / 主 spec 第 143 批翻转）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
