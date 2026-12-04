#!/usr/bin/env python3
"""第 138 批：目录选择摩擦收口静态契约。

记住上次目录 / EXTRA_INITIAL_URI 落到那层 / 直接用此目录跳过系统选择器 /
快照页同步 / 主 spec 旧契约修正 / 零改表。
"""
from version_contract import EXPECTED_VERSION, gradle_matches
import os, sys

BASE = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
MAIN = 'app/src/main/java/com/zwz/offlineledger/'
CHG = 'openspec/changes/archive/2026-12-04-complete-backup-payload/'


def C(rel):
    p = os.path.join(BASE, rel)
    return open(p, encoding='utf-8').read() if os.path.isfile(p) else ''


def main():
    e = []
    prefs = C(MAIN + 'backup/folder/BackupFolderPrefs.kt')
    pages = C(MAIN + 'ui/settings/SettingsPages.kt')
    pwd = C(MAIN + 'ui/settings/BackupPasswordDialog.kt')
    sprefs = C(MAIN + 'backup/snapshot/SnapshotPrefs.kt')
    sscreen = C(MAIN + 'ui/settings/SnapshotSettingsScreen.kt')
    spec = C('openspec/specs/backup-restore/spec.md')
    delta = C(CHG + 'specs/backup-restore/spec.md')
    oldcheck = C('scripts/check_complete_backup_payload.py')
    gradle = C('app/build.gradle.kts')
    db = C(MAIN + 'data/local/AppDatabase.kt')
    env = C(MAIN + 'backup/dto/BackupEnvelope.kt')
    extras = C(MAIN + 'backup/dto/BackupExtras.kt')
    payload = C(MAIN + 'backup/dto/BackupPayload.kt')

    # ---- 1. BackupFolderPrefs ----
    for k in ['object BackupFolderPrefs', 'takePersistableUriPermission',
              'persistedUriPermissions', 'fun save(c: Context, uri: Uri)',
              'fun current(c: Context): Folder?', 'fun initialUri(c: Context): Uri?',
              'fun stale(c: Context): Boolean',
              'FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION',
              'DocumentsContract.buildDocumentUriUsingTree',
              'COLUMN_DISPLAY_NAME']:
        if k not in prefs:
            e.append('BackupFolderPrefs 缺要素：' + k[:65])
    if 'MUST NOT 进加密备份 payload' not in prefs:
        e.append('BackupFolderPrefs 未写明不进 payload 的理由')

    # ---- 2. 数据页：持久化 / 落到那层 / 快捷入口 ----
    if pages.count('BackupFolderPrefs.save(context, uri)') != 2:
        e.append('两个 launcher 回调 MUST 都持久化目录')
    if pages.count('BackupFolderPrefs.initialUri(context)') != 2:
        e.append('两张卡 MUST 都以 initialUri 落到上次那层')
    if 'exportLauncher.launch(null)' in pages or 'importLauncher.launch(null)' in pages:
        e.append('MUST NOT 再写死 launch(null)（第 138 批翻转）')
    for k in ['BackupFolderPrefs.current(context)',
              'BackupFolderPrefs.stale(context)',
              'private fun BackupFolderShortcut(',
              '直接用此目录导出', '直接用此目录恢复',
              'vm.scanBackups(context, f.uri)',
              'folderLabel = lastFolder?.label',
              'TextOverflow.Ellipsis']:
        if k not in pages:
            e.append('数据页缺要素：' + k[:60])
    if pages.count('BackupFolderShortcut(lastFolder,') != 2:
        e.append('两张卡下 MUST 各有一行快捷入口')

    # ---- 3. 口令框目标文件夹 ----
    for k in ['folderLabel: String? = null', '目标文件夹：']:
        if k not in pwd:
            e.append('BackupPasswordDialog 未显示目标文件夹：' + k)
    if '我明白将全量替换现有全部数据' not in pwd:
        e.append('恢复二次确认勾选 MUST 零回归')

    # ---- 4. 快照页同步 ----
    # takePersistableUriPermission 在 SnapshotSettingsScreen.setTree 里；
    # SnapshotPrefs 只负责校验 persistedUriPermissions，不含 FLAG 常量。
    for k in ['fun initialUri(c: Context): Uri?', 'persistedUriPermissions',
              'p.isReadPermission && p.isWritePermission']:
        if k not in sprefs:
            e.append('SnapshotPrefs 缺 initialUri 校验：' + k)
    if 'treeLauncher.launch(SnapshotPrefs.initialUri(context))' not in sscreen:
        e.append('快照页 tree launcher 未落到上次授权目录')

    # ---- 5. 主 spec 旧契约正式修正 ----
    if '导出 SHALL 通过 `ActivityResultContracts.CreateDocument`' in spec:
        e.append('主 spec 第 324 条仍写旧 CreateDocument 契约')
    if 'OpenDocumentTree' not in spec or 'EXTRA_INITIAL_URI' not in spec:
        e.append('主 spec 未写明选目录与 EXTRA_INITIAL_URI')
    if '放弃选择不再逐层退' not in spec or '目录授权失效' not in spec:
        e.append('主 spec 缺第 138 批两个 Scenario')
    if '备份目录记住与快捷复用' not in delta:
        e.append('活跃 delta 未追加第 138 批 ADDED Requirement')
    if 'MUST 以 null 起始目录启动' in oldcheck:
        e.append('check_complete_backup_payload.py 的 launch(null) 断言未翻转')
    if 'BackupFolderPrefs.initialUri' not in oldcheck:
        e.append('check_complete_backup_payload.py 未改查新契约')

    # ---- 6. 零改表 / payload 不夹带 ----
    if 'version = 13,' not in db:
        e.append('AppDatabase.version 13 MUST 不动')
    if 'const val CURRENT: Int = 13' not in env:
        e.append('备份 CURRENT 13 MUST 不动')
    for p in [payload, extras]:
        if 'tree_uri' in p or 'BackupFolderPrefs' in p:
            e.append('目录 Uri MUST NOT 进加密备份 payload：' + p[:40])
    if not gradle_matches():
        e.append('版本号应为 ' + EXPECTED_VERSION)

    # ---- 7. workflow / 文档 ----
    for wf in ['.github/workflows/build.yml', '.github/workflows/release.yml']:
        if 'check_backup_folder_shortcut.py' not in C(wf):
            e.append('workflow 未挂脚本：' + wf)
    for p, key in [
        (CHG + 'proposal.md', '第 138 批'),
        (CHG + 'design.md', '第 138 批'),
        (CHG + 'tasks.md', '第 138 批'),
        ('openspec/project.md', '第 138 批'),
        ('docs/页面优化经验与避坑指南.md', '§7.120'),
    ]:
        if key not in C(p):
            e.append('文档未登记第 138 批：' + p)

    if e:
        print('check_backup_folder_shortcut: FAIL')
        for x in e:
            print('  - ' + x)
        return 1
    print('check_backup_folder_shortcut: PASS（记住目录 / 落到那层 / '
          '跳过选择器 / 快照同步 / 主 spec 正式翻转 / 零改表）')
    return 0


if __name__ == '__main__':
    sys.exit(main())
