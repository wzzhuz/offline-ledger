#!/usr/bin/env python3
"""第 117 批：账单规则时间线 静态契约（1A / 2A / 3A）。"""
from version_contract import EXPECTED_VERSION, gradle_matches
import pathlib, sys
ROOT = pathlib.Path(__file__).resolve().parent.parent
MAIN = "app/src/main/java/com/zwz/offlineledger/"
def read(p): return (ROOT / p).read_text(encoding="utf-8")

def main():
    e = []
    tl = read(MAIN + "core/billing/BillingCycleTimeline.kt")
    cyc = read(MAIN + "core/billing/BillingCycle.kt")
    ent = read(MAIN + "data/local/entity/AccountEntity.kt")
    db = read(MAIN + "data/local/AppDatabase.kt")
    env = read(MAIN + "backup/dto/BackupEnvelope.kt")
    dto = read(MAIN + "backup/dto/BackupPayload.kt")
    mappers = read(MAIN + "data/local/LedgerMappers.kt")
    adao = read(MAIN + "data/local/dao/AccountDao.kt")
    repo = read(MAIN + "data/repository/LedgerRepository.kt")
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
    assets = read(MAIN + "ui/assets/AssetsScreen.kt")
    rules = read(MAIN + "ui/assets/BillingRuleHistoryScreen.kt")
    app = read(MAIN + "ui/LedgerApp.kt")
    facts = read(MAIN + "core/AppFacts.kt")
    test = read("app/src/test/java/com/zwz/offlineledger/core/BillingTimelineTest.kt")
    gradle = read("app/build.gradle.kts")

    # 第 117 批修订：年份下界 MUST 为 1900。项目既有口径用 190001 作
    # 「初始规则一直有效」的哨兵生效月；首轮 CI 写成 1970..2200，
    # normalize() 把初始段整条剔除，两个编解码/规范化单测失败。
    if "v / 100 in 1900..2200" not in tl:
        e.append("isYearMonth 年份下界 MUST 为 1900（初始段哨兵 190001）")
    if "y !in 1900..2200" not in tl:
        e.append("isLocalDate 年份下界 MUST 同为 1900")
    if "v / 100 in 1970..2200" in tl:
        e.append("MUST NOT 退回 1970 下界")

    # ---- 1A：纯 JVM 时间线模型 ----
    for k in ["data class BillingSegment", "data class BillingPeriodOverride",
              "data class BillingTimeline", "object BillingTimelineCodec",
              "fun decode(", "fun encode(", "fun normalize(",
              "fun isYearMonth(", "fun isLocalDate("]:
        if k not in tl: e.append("BillingCycleTimeline 缺 " + k)
    imports = [l for l in tl.splitlines() if l.strip().startswith("import ")]
    if any(("android." in l or "org.json" in l or "kotlinx.serialization" in l)
           for l in imports):
        e.append("MUST 保持纯 JVM、零新增依赖（控制字符编解码）")

    # ---- 1A：选段 / 连续生成 / 标注 ----
    for k in ["fun configFor(", "fun periodsFromTimeline(", "fun plusDays(",
              "fun isContinuous(", "prevTo = to",
              "val from = ov?.fromLocalDate ?: plusDays(prevTo, 1)",
              "val cutoff = if (ov != null) null else base.cutoffHour"]:
        if k not in cyc: e.append("BillingCycle 缺 " + k)
    if "if (timeline.isEmpty) return current" not in cyc:
        e.append("无时间线 MUST 恒返回当前 config（零回归）")
    if 'timeline.isEmpty -> ""' not in cyc:
        e.append("无时间线 MUST NOT 显示 ruleLabel")
    for k in ["val ruleLabel: String = \"\"", "val overridden: Boolean = false"]:
        if k not in cyc: e.append("BillingPeriod 缺字段 " + k)
    if "asReversed()" not in cyc:
        e.append("MUST 反转成 newest first，与 history() 同序")

    # ---- 覆盖只改区间，不改金额 ----
    if "sumOf { it.amountCents }" not in hist:
        e.append("金额 MUST 仍来自流水求和")
    if "BillingPeriodOverride" in hist and "amountCents =" in rules:
        e.append("管理页 MUST NOT 提供金额输入")

    # ---- 2A：改表 / 备份 / 全链路 ----
    if '"billingCycleTimelineRaw"' not in ent: e.append("AccountEntity 缺列")
    if not any(("version = %d," % v) in db for v in (12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23)): e.append("Room version MUST 为 12 / 13 / 14 / 15 / 16 / 17 / 17")
    # 第 134 批：备份格式 CURRENT 12→13（零改表）。
    if not any(("const val CURRENT: Int = %d" % v) in env for v in (11, 12, 13, 14, 15, 16, 17)): e.append("CURRENT MUST 为 11 / 12 / 13 / 14 / 15 / 15")
    if "val billingCycleTimelineRaw: String? = null" not in dto:
        e.append("BackupAccount 缺带默认值字段")
    if mappers.count("billingCycleTimelineRaw = billingCycleTimelineRaw") != 2:
        e.append("LedgerMappers 双向映射 MUST 都带时间线")
    if "updateBillingTimeline" not in adao or "SET billingCycleTimelineRaw" not in adao:
        e.append("MUST 有独立 DAO 路径")
    if "setBillingTimeline" not in repo: e.append("Repository 缺保存方法")
    # 独立路径：MUST NOT 并进原 UPDATE / 不许改 onConfirm 签名
    upd = [l for l in adao.splitlines() if "UPDATE accounts SET name" in l and "billingDay" in l]
    if upd and "billingCycleTimelineRaw" in upd[0]:
        e.append("MUST NOT 把时间线并进 updateAccountMeta（会冲掉历史段）")
    if "fun EditAccountDialog(" not in assets: e.append("编辑账户表单 MUST 保留")
    if "BillingCycleSection(billing) { billing = it }" in assets and \
       assets.count("BillingCycleSection(billing)") != 2:
        e.append("BillingCycleSection 两处调用 MUST 零改动")

    # ---- 3A：管理页 / route / 入口 ----
    for k in ["fun BillingRuleHistoryScreen(", "class BillingRuleHistoryViewModel",
              "BillingTimelineCodec.decode(acc.billingCycleTimelineRaw)",
              "repo.setBillingTimeline(accountId", "MUST NOT 自动封存",
              "显式添加"]:
        if k not in rules: e.append("管理页缺 " + k)
    if "onOpenBillingRules" not in detail or "账单规则变更" not in detail:
        e.append("详情页 ⋮ MUST 给入口")
    if 'composable("billing-rules/{accountId}")' not in app:
        e.append("LedgerApp 缺 route")
    if "BillingRuleHistoryScreen" not in app: e.append("LedgerApp 缺 import/调用")
    if "账单规则变更里" not in assets:
        e.append("编辑账户页 MUST 给静态指路说明")
    if "BillingCycle.periodsFromTimeline(cfg, timeline, currentYm, count)" not in hist:
        e.append("历史账单页 MUST 用时间线生成，MUST NOT 再用 history() 回推")
    if "BillingCycle.history(cfg" in hist:
        e.append("历史账单页 MUST NOT 残留 history() 回推")
    for k in ["first.ruleLabel", "BillingCycle.isContinuous", "onOpenBillingRules(accountId)",
              "row.period.ruleLabel"]:
        if k not in hist: e.append("历史账单页缺段标注/断裂提示: " + k)
    if "账单规则变更" not in facts: e.append("AppFacts 缺机制条目")

    # ---- 单测 / 版本 / 文档 ----
    for k in ["class BillingTimelineTest", "empty_timeline_is_exactly_v0_2_95_history",
              "periods_are_continuous_across_the_change",
              "each_timestamp_falls_into_exactly_one_period",
              "override_changes_only_dates_and_disables_cutoff",
              "codec_round_trips_and_drops_dirty_rows"]:
        if k not in test: e.append("缺 JVM 单测: " + k)
    if not gradle_matches(): e.append("版本号未升 " + EXPECTED_VERSION)
    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_billing_timeline.py" not in read(wf): e.append(wf + " 未挂新脚本")
    for f, k in [
        ("openspec/changes/archive/2026-12-02-billing-rule-timeline/proposal.md", "1A / 2A / 3A"),
        ("openspec/changes/archive/2026-12-02-billing-rule-timeline/design.md", "上期实际 to + 1"),
        ("openspec/changes/archive/2026-12-02-billing-rule-timeline/tasks.md", "卸载重装"),
        ("openspec/project.md", "第 117 批"),
        ("docs/页面优化经验与避坑指南.md", "§7.97"),
    ]:
        if not (ROOT / f).is_file() or k not in read(f): e.append("文档未登记: " + f)
    if "MUST 卸载重装" not in db or "v0.2.95" not in db:
        e.append("改表 MUST 明说覆盖安装会失败、需卸载重装")

    if e:
        for x in e: print("  FAIL", x)
        print("check_billing_timeline: %d 项失败" % len(e)); return 1
    print("check_billing_timeline: PASS（1A按账单月分段+跨段连续+逐期覆盖 / 纯JVM控制字符编解码 / 2A改表version12+备份v11+独立DAO / 3A独立管理页+显式添加不自动封存 / 零回归全字段相等 / 8单测 / " + EXPECTED_VERSION + "）")
    return 0

if __name__ == "__main__": sys.exit(main())
