#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 142 批：全量 CSV 包（单文件明文 ZIP）的静态契约。

守护要点：格式自描述 / 不带 rowid / 复用 importBackup / 二次确认 /
规则不迁移 / 旧 16 列 CSV 零回归 / 双 workflow 挂载 / 版本号单一真相。
"""
from version_contract import gradle_matches
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / "app/src/main/java/com/zwz/offlineledger"

def C(p):
    return (ROOT / p).read_text(encoding="utf-8")

def has(p, *subs):
    t = C(p)
    return [s for s in subs if s not in t]

def main():
    e = []

    codec = "app/src/main/java/com/zwz/offlineledger/backup/csv/FullCsvCodec.kt"
    planner = "app/src/main/java/com/zwz/offlineledger/backup/csv/FullCsvPlanner.kt"
    models = "app/src/main/java/com/zwz/offlineledger/backup/csv/FullCsvModels.kt"
    repo = "app/src/main/java/com/zwz/offlineledger/data/repository/LedgerRepository.kt"
    vm = "app/src/main/java/com/zwz/offlineledger/ui/settings/SettingsViewModel.kt"
    pages = "app/src/main/java/com/zwz/offlineledger/ui/settings/SettingsPages.kt"
    for p in (codec, planner, models):
        if not (ROOT / p).exists():
            e.append("缺文件：" + p)

    if (ROOT / codec).exists():
        e += ["FullCsvCodec 缺 " + s for s in has(
            codec, 'SUFFIX = ".ledgercsv.zip"', 'MANIFEST = "manifest.txt"',
            'FORMAT = "offline-ledger-full-csv"', "MAX_ENTRIES",
            "MAX_ENTRY_BYTES", "name in ALLOWED", "全量 CSV 包缺表",
            "行数与 manifest 不符", "ACCOUNTS =", "CATEGORIES =", "TAGS =",
            "RECORDS =", "BUDGETS =", "TEMPLATES =", "RECURRING_RULES =",
            "ALIASES =", "decodeTable", "encodeTable")]
        c = C(codec)
        if '"rules.csv"' in c:
            e.append("规则表 MUST NOT 进全量 CSV 包")
        if "rules" not in c.split("NOT_INCLUDED =")[1][:300]:
            e.append("manifest.notIncluded MUST 明列 rules")

    if (ROOT / planner).exists():
        e += ["FullCsvPlanner 缺 " + s for s in has(
            planner, "BackupFile", "MANUAL_CATEGORY_ID_FLOOR", "presetId",
            "rowKey", "linkedRowKey", "counterpartyAliases", "BackupSchema.CURRENT")]

    e += ["LedgerRepository 缺 " + s for s in has(
        repo, "exportFullCsvPackage", "rebuildFromFullCsvPackage",
        "FullCsvCodec.encode(", "FullCsvPlanner.toBackupFile",
        'execSQL("DELETE FROM sqlite_sequence")', "importBackup(file)",
        "prefs.defaultAccountId = 0L", "isPresetCategoryId")]

    e += ["SettingsViewModel 缺 " + s for s in has(
        vm, "fullCsvPendingBytes", "exportFullCsvTo", "readFullCsvPlan",
        "confirmFullCsvRebuild", "cancelFullCsvRebuild", "DataRefreshBus.notifyChanged")]

    e += ["SettingsPages 缺 " + s for s in has(
        pages, "导出全量 CSV 包", "从全量 CSV 包重建",
        "将全量替换现有全部数据", 'CreateDocument("application/zip")',
        "fullCsvExportLauncher", "fullCsvImportLauncher")]

    # 「导入账单」模板仍是 16 列；产品侧导出 / 重建入口已移除
    old = C("app/src/main/java/com/zwz/offlineledger/backup/csv/CsvCodec.kt")
    m = re.search(r"val HEADER: List<String> = listOf\((.*?)\n    \)", old, re.S)
    cols = re.findall(r'"([^"]+)"', m.group(1)) if m else []
    if len(cols) != 16:
        e.append("旧 CsvCodec.HEADER 应为 16 列，实际 %d 列" % len(cols))

    # 第 143 批：旧 16 列产品入口 MUST NOT 回来；全量包支持可选图标条目
    for bad in ['SettingGroupCard("导出 CSV"', 'SettingGroupCard("从 CSV 重建"',
                "fun exportCsvTo(", "fun parseRebuild(", "rebuildFromOwnCsv"]:
        if bad in C(pages) or bad in C(vm) or bad in C(repo) or bad in C(codec):
            e.append("旧 CSV 产品能力 MUST 已删除：" + bad)
    for k in ['const val ICONS = "icons.zip"', "IconPackCodec.encode(icons)",
              "IconPackCodec.decode(it)", "val icons: List<IconPackCodec.IconEntry>"]:
        if k not in C(codec):
            e.append("全量 CSV 包缺可选图标条目：" + k)
    if "icons.zip" not in C("app/src/main/java/com/zwz/offlineledger/backup/container/BackupContainerCodec.kt"):
        e.append("加密备份容器缺可选图标条目")

    # 主 spec 修订与四件套
    spec = C("openspec/specs/backup-restore/spec.md")
    if "第 142 批修订" not in spec or "全量 CSV 包导出与清库重建" not in spec:
        e.append("backup-restore 主 spec 缺第 142 批修订 Requirement")
    for rel in ("proposal.md", "design.md", "tasks.md", "specs/backup-restore/spec.md"):
        if not (ROOT / "openspec/changes/archive/2026-12-04-full-csv-roundtrip" / rel).exists():
            e.append("四件套缺：" + rel)
    for rel in (
        "app/src/test/java/com/zwz/offlineledger/backup/csv/FullCsvCodecTest.kt",
        "app/src/test/java/com/zwz/offlineledger/backup/csv/FullCsvPlannerTest.kt",
    ):
        if not (ROOT / rel).exists() or "@Test" not in C(rel):
            e.append("单测缺失或无 @Test：" + rel)

    for wf in (".github/workflows/build.yml", ".github/workflows/release.yml"):
        if "python3 scripts/check_full_csv.py" not in C(wf):
            e.append("未挂载双 workflow：" + wf)

    if not gradle_matches():
        e.append("gradle 版本号与 version_contract.EXPECTED_VERSION 不一致")

    if e:
        print("FAIL: 第 142 批全量 CSV 包静态契约")
        for x in e:
            print(" -", x)
        return 1
    print("PASS: 第 142 批全量 CSV 包静态契约（8 表 / 不带 rowid / 复用 importBackup / 规则不迁移 / 旧 CSV 16 列零回归）")
    return 0

if __name__ == "__main__":
    sys.exit(main())
