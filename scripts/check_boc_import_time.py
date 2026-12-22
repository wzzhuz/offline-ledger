#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 181 批：中行导入 MUST 写 CSV 的真实交易时间。

真实故障：导入后时间全部变 12:00。根因不是解析器丢时间——
BocStatementCodec 已把 HHmmss 拼进 sourceId 供去重，
只是 importBocStatement 固定写 RecurringSchedule.toEpochMilli(ld)
（= atTime(12, 0)）。同日多笔按 timestamp DESC 排序退化为 id DESC 兜底。

守六条：
1. codec MUST 输出与 rows 同序的 timestamps（LedgerClock.zoneId + atTime）
2. importBocStatement MUST 写 timestamps[index] 且有 size 硬校验，
   MUST NOT 再用 toEpochMilli(ld)
3. BocImportPlan / confirmBocImport MUST 同序携带并同步过滤
4. 16 列 CsvRow 模板与 RecurringSchedule.toEpochMilli 定义不动
5. 纯 JVM 单测覆盖真实值还原 / 缺列 notices / 非法整批拒
6. 双 workflow 挂载
"""
import pathlib
import sys

from version_contract import gradle_matches

BASE = pathlib.Path(__file__).resolve().parents[1]
CODEC = BASE / "app/src/main/java/com/zwz/offlineledger/backup/csv/BocStatementCodec.kt"
REPO = BASE / "app/src/main/java/com/zwz/offlineledger/data/repository/LedgerRepository.kt"
VM = BASE / "app/src/main/java/com/zwz/offlineledger/ui/settings/SettingsViewModel.kt"
CSVCODEC = BASE / "app/src/main/java/com/zwz/offlineledger/backup/csv/CsvCodec.kt"
SCHED = BASE / "app/src/main/java/com/zwz/offlineledger/engine/RecurringSchedule.kt"
TEST = BASE / "app/src/test/java/com/zwz/offlineledger/backup/BocStatementCodecTest.kt"
WF = BASE / ".github/workflows"


def method_body(text, name):
    i = text.find("fun " + name + "(")
    if i < 0:
        return None
    j = text.find("{", i)
    depth, k = 0, j
    while k < len(text):
        if text[k] == "{":
            depth += 1
        elif text[k] == "}":
            depth -= 1
            if depth == 0:
                return text[j + 1:k]
        k += 1
    return None


def main():
    e = []
    codec = CODEC.read_text(encoding="utf-8")
    repo = REPO.read_text(encoding="utf-8")
    vm = VM.read_text(encoding="utf-8")
    csvcodec = CSVCODEC.read_text(encoding="utf-8")
    sched = SCHED.read_text(encoding="utf-8")
    test = TEST.read_text(encoding="utf-8")

    # 1. codec
    for k in ["val timestamps: List<Long>", "LedgerClock", "atTime(h, m, s)",
              "hasTimeColumn", "记账时间格式非法", "记账时间越界",
              "时间列：${rows.size} 行已带具体时间",
              "toEpochMillis(r.date, r.time", "timestamps = timestamps"]:
        if k not in codec:
            e.append("BocStatementCodec 缺时间写入锚点：" + k)
    for bad in ["import android", "import androidx"]:
        if bad in codec:
            e.append("解析器 MUST 仍为纯 JVM：" + bad)

    # 2. 写入路径
    body = method_body(repo, "importBocStatement")
    if body is None:
        e.append("缺 Repository.importBocStatement")
    else:
        if "timestamps[index]" not in body:
            e.append("BOC 写入 MUST 用 timestamps[index]")
        if "timestamps.size != rows.size" not in body:
            e.append("BOC 写入缺时间列表 size 硬校验")
        if "toEpochMilli(ld)" in body:
            e.append("BOC 写入 MUST NOT 再用 toEpochMilli(ld)（固定 12:00）")
        for k in ["countByImportSourceAnywhere", "updateInitialBalance",
                  "rebuildAllBalancesInternal()"]:
            if k not in body:
                e.append("BOC 写入既有锚点被改动：" + k)

    # 3. 预览传递
    for k in ["val timestamps: List<Long>", "timestamps = effStatement.timestamps",
              "kept.map { plan.timestamps[it] }"]:
        if k not in vm:
            e.append("SettingsViewModel 缺时间同序传递锚点：" + k)
    confirm = method_body(vm, "confirmBocImport") or ""
    if "plan.accountId, rows, timestamps," not in confirm:
        e.append("confirmBocImport MUST 把过滤后的 timestamps 传给写入方法")

    # 4. 既有格式不动
    header = csvcodec[csvcodec.find("val HEADER"):]
    header = header[:header.find(")\n")]
    if header.count('"') // 2 != 16:
        e.append("16 列 CsvRow 模板 MUST NOT 为修时间而扩列")
    if "atTime(12, 0)" not in sched:
        e.append("RecurringSchedule.toEpochMilli 的 12:00 兜底 MUST 保留")

    # 5. 单测
    for k in ["same_day_two_times_are_restored_from_csv",
              "missing_time_column_gives_notice_and_uses_midnight",
              "invalid_time_rejects_whole_batch",
              "LocalTime.of(1, 11, 35)", "LocalTime.of(19, 8, 52)"]:
        if k not in test:
            e.append("纯 JVM 单测缺时间用例 / 断言：" + k)

    for wf in ["build.yml", "release.yml"]:
        if "check_boc_import_time.py" not in (WF / wf).read_text(encoding="utf-8"):
            e.append("workflow 未挂 check_boc_import_time.py：" + wf)
    if not gradle_matches():
        e.append("gradle 与 version_contract 版本号不一致")

    if e:
        print("check_boc_import_time: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_boc_import_time: PASS（真实时间写入 / size 硬校验 / 同序传递 / "
          "通用模板不动 / 单测覆盖）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
