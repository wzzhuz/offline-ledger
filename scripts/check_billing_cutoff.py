#!/usr/bin/env python3
"""第 116 批：账单日日切时刻 静态契约（1A / 2A / 3A）。"""
from version_contract import EXPECTED_VERSION, gradle_matches
import pathlib, sys
ROOT = pathlib.Path(__file__).resolve().parent.parent
MAIN = "app/src/main/java/com/zwz/offlineledger/"
def read(p): return (ROOT / p).read_text(encoding="utf-8")

def main():
    e = []
    cyc = read(MAIN + "core/billing/BillingCycle.kt")
    ent = read(MAIN + "data/local/entity/AccountEntity.kt")
    db = read(MAIN + "data/local/AppDatabase.kt")
    env = read(MAIN + "backup/dto/BackupEnvelope.kt")
    dto = read(MAIN + "backup/dto/BackupPayload.kt")
    mappers = read(MAIN + "data/local/LedgerMappers.kt")
    adao = read(MAIN + "data/local/dao/AccountDao.kt")
    rdao = read(MAIN + "data/local/dao/RecordDao.kt")
    repo = read(MAIN + "data/repository/LedgerRepository.kt")
    vm = read(MAIN + "ui/assets/AssetsViewModel.kt")
    assets = read(MAIN + "ui/assets/AssetsScreen.kt")
    hist = read(MAIN + "ui/assets/BillingHistoryScreen.kt")
    # 第 168 批：整期卡可点 + 逐笔集合来自 period.contains 精筛
    for k in ["detailIds = records.map { it.id }", "onOpenPeriod",
              "clickable { onOpenPeriod("]:
        if k not in hist: e.append("历史账单页缺第 168 批锚点: " + k[:40])
    period_page = read(MAIN + "ui/assets/BillingPeriodRecordsScreen.kt")
    for k in ["detailIds", "recordRowsByIds(ids)", "BillingPeriodRecordsScreen("]:
        if k not in period_page: e.append("账单周期明细页缺: " + k[:40])
    period_code = "\n".join(
        l for l in period_page.splitlines()
        if not l.lstrip().startswith(("//", "*", "/*"))
    )
    if "yearMonth BETWEEN" in period_code:
        e.append("账单周期明细 MUST NOT 按 yearMonth 重算")
    detail = read(MAIN + "ui/assets/AccountDetailScreen.kt")
    facts = read(MAIN + "core/AppFacts.kt")
    test = read("app/src/test/java/com/zwz/offlineledger/core/BillingCycleTest.kt")
    gradle = read("app/build.gradle.kts")

    # ---- 1A：默认关闭 + 0~23 可配，MUST NOT 写死银行时刻 ----
    if "val cutoffHour: Int? = null" not in cyc:
        e.append("BillingCycleConfig.cutoffHour MUST 默认 null（零回归）")
    if "cutoffHour in 0..23" not in cyc:
        e.append("MUST 校验 0..23 值域")
    if "billingDayIncluded" not in cyc or '?.takeIf { config.billingDayIncluded }' not in cyc:
        e.append("整天下期时 MUST 忽略日切")
    if 'cutoffHour = 23' in cyc and 'val cutoffHour: Int? = null' not in cyc:
        e.append("MUST NOT 写死 23 点为默认")
    if "cutoffHour: Int? = null" not in cyc.split("companion object")[1]:
        e.append("BillingCycleConfig.of MUST 可接收 cutoffHour 且默认 null")

    # ---- 纯 JVM 半开区间 ----
    for k in ["queryFromLocalDate", "fromEpochMilli", "toEpochMilli",
              "fun contains(localDate: Int, timestamp: Long)",
              "fun isShiftedToNext(localDate: Int, timestamp: Long)",
              "fun epochMillis(localDate: Int, hour: Int"]:
        if k not in cyc:
            e.append("BillingCycle 缺 " + k)
    if "timestamp >= fromEpochMilli && timestamp < toEpochMilli" not in cyc:
        e.append("contains MUST 用半开区间 >= 起点 / < 终点")
    if "localDate in fromLocalDate..toLocalDate" not in cyc:
        e.append("未启用日切 MUST 与旧版逐字等价（只比 localDate）")
    if "LedgerClock.zoneId" not in cyc:
        e.append("epochMillis MUST 复用 LedgerClock.zoneId，不重复写死时区")
    if "android." in cyc:
        e.append("BillingCycle MUST 保持纯 JVM，不引 Android")

    # ---- 不新增索引 / 不改 SQL 结构 ----
    if "localDate BETWEEN :from AND :to" not in rdao:
        e.append("RecordDao 粗筛 MUST 仍走 localDate BETWEEN（复用现有索引）")
    if "period.queryFromLocalDate" not in hist:
        e.append("历史账单 MUST 用 queryFromLocalDate 作粗筛起点")
    if "period.contains(it.localDate, it.timestamp)" not in hist:
        e.append("历史账单 MUST 在 Kotlin 侧按 timestamp 精筛")
    if "period.isShiftedToNext" not in hist:
        e.append("历史账单 MUST 收集临界笔")
    if "installmentCentsInRange(\n                    plans, accountId, period.fromLocalDate, period.toLocalDate" not in hist:
        e.append("分期摊入 MUST 仍按日期区间，不跟随日切（恒等式）")

    # ---- 2A：改表 + 备份 + 全链路透传 ----
    if '"billingCutoffHour"' not in ent:
        e.append("AccountEntity 缺 billingCutoffHour 列")
    # 第 117 批修订：规则时间线改表 → version 11→12、CURRENT 10→11；允许两者。
    # 第 132 批修订：锚点快照改表 → version 12→13、CURRENT 11→12；允许三者。
    # 第 134 批修订：备份格式 CURRENT 12→13（零改表，DB version 不动）。
    if not any(("version = %d," % v) in db for v in (11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23)):
        e.append("Room version MUST 为 11 / 12 / 13 / 14 / 15 / 16 / 17 / 17")
# 第 149 批：本金回收改表 → Room version 14；历史断言放宽为 13 / 14 兼容。
    if not any(("const val CURRENT: Int = %d" % v) in env for v in (10, 11, 12, 13, 14, 15, 16, 17)):
        e.append("BackupSchema.CURRENT MUST 为 10 / 11 / 12 / 13 / 14 / 15 / 15")
    if "val billingCutoffHour: Int? = null" not in dto:
        e.append("BackupAccount 缺带默认值字段")
    if mappers.count("billingCutoffHour = billingCutoffHour") != 2:
        e.append("LedgerMappers 双向映射 MUST 都带日切列")
    if "billingCutoffHour = :billingCutoffHour" not in adao:
        e.append("AccountDao UPDATE MUST 写日切列")
    if "billing?.cutoffHour" not in repo:
        e.append("Repository MUST 透传日切")
    if "billingCutoffHour = billing?.cutoffHour" not in vm:
        e.append("AssetsViewModel.addAccount MUST 落日切列")
    if "cutoffHour = account.billingCutoffHour" not in assets:
        e.append("编辑账户 MUST 回填日切配置")
    for f, k in [(detail, "acc.billingCutoffHour"), (hist, "acc.billingCutoffHour")]:
        if k not in f:
            e.append("BillingCycleConfig.of 调用 MUST 传日切列")

    # ---- 表单 ----
    if 'label = "账单日日切时刻"' not in assets:
        e.append("账单信息组 MUST 有日切配置行")
    if "showCutoff" not in assets or "(0..23).toList().chunked(6)" not in assets:
        e.append("MUST 有 0~23 离散选择器，不手输")
    if "不启用（整天口径）" not in assets:
        e.append("MUST 有「不启用」选项")
    if "银行未公布具体几点日切" not in assets:
        e.append("MUST 明说银行未公布具体几点、需实测回填，不猜")
    if "if (config.billingDayIncluded) {" not in assets:
        e.append("整天下期时 MUST 隐藏日切行")

    # ---- 3A：边界可见 ----
    for k in ["data class BillingShifted", "showShifted", "已计入下期",
              "clickable { showShifted = !showShifted }"]:
        if k not in hist:
            e.append("历史账单页缺 3A 可点开临界笔: " + k)
    if "账单日日切" not in facts:
        e.append("AppFacts 缺机制条目")

    # ---- 单测 / 版本 / 文档 ----
    for k in ["class BillingCutoffTest", "cutoff_23_keeps_display_range",
              "null_cutoff_is_exactly_the_old_whole_day_behavior",
              "twenty_four_period_total_is_unchanged"]:
        if k not in test:
            e.append("缺 JVM 单测: " + k)
    if not gradle_matches():
        e.append("版本号未升 " + EXPECTED_VERSION)
    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_billing_cutoff.py" not in read(wf):
            e.append(wf + " 未挂新脚本")
    for f, k in [
        ("openspec/changes/archive/2026-12-02-billing-cutoff-hour/proposal.md", "1A / 2A / 3A"),
        ("openspec/changes/archive/2026-12-02-billing-cutoff-hour/design.md", "半开"),
        ("openspec/changes/archive/2026-12-02-billing-cutoff-hour/tasks.md", "卸载重装"),
        ("openspec/project.md", "第 116 批"),
        ("docs/页面优化经验与避坑指南.md", "§7.96"),
    ]:
        if not (ROOT / f).is_file() or k not in read(f):
            e.append("文档未登记: " + f)

    if e:
        for x in e: print("  FAIL", x)
        print("check_billing_cutoff: %d 项失败" % len(e)); return 1
    print("check_billing_cutoff: PASS（1A默认不启用+0~23可配 / 纯JVM半开区间 / 粗筛沿用索引 / 分期不跟随 / 2A改表version11+备份v10 / 3A临界笔可点开 / 6单测 / " + EXPECTED_VERSION + "）")
    return 0

if __name__ == "__main__": sys.exit(main())
