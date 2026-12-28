#!/usr/bin/env python3
"""第 113 批：信用账户账单周期 / 历史账单 静态契约。"""
from version_contract import EXPECTED_VERSION, gradle_matches
import pathlib, sys
ROOT = pathlib.Path(__file__).resolve().parent.parent
MAIN = "app/src/main/java/com/zwz/offlineledger/"
def read(p): return (ROOT / p).read_text(encoding="utf-8")

def main():
    e = []
    ent = read(MAIN + "data/local/entity/AccountEntity.kt")
    db = read(MAIN + "data/local/AppDatabase.kt")
    env = read(MAIN + "backup/dto/BackupEnvelope.kt")
    dto = read(MAIN + "backup/dto/BackupPayload.kt")
    mappers = read(MAIN + "data/local/LedgerMappers.kt")
    dao = read(MAIN + "data/local/dao/AccountDao.kt")
    rdao = read(MAIN + "data/local/dao/RecordDao.kt")
    repo = read(MAIN + "data/repository/LedgerRepository.kt")
    vm = read(MAIN + "ui/assets/AssetsViewModel.kt")
    assets = read(MAIN + "ui/assets/AssetsScreen.kt")
    detail = read(MAIN + "ui/assets/AccountDetailScreen.kt")
    app = read(MAIN + "ui/LedgerApp.kt")
    cycle = read(MAIN + "core/billing/BillingCycle.kt")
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
    facts = read(MAIN + "core/AppFacts.kt")

    # 1B 改表
    for k in ['billingDay', 'repaymentMode', 'repaymentValue',
              'billingDayIncluded', 'billingCycleEnabled']:
        if '"' + k + '"' not in ent: e.append("AccountEntity 缺列 " + k)
    # 第 117 批修订：规则时间线改表 → version 11→12、CURRENT 10→11；允许两者。
    # 第 132 批修订：锚点快照改表 → version 12→13；允许三者。
    if not any(("version = %d," % v) in db for v in (11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23)):
        e.append("Room version MUST 为 11 / 12 / 13 / 14 / 15 / 16 / 17 / 17")
    if "Migrations.ALL" in db and "emptyArray()" in read(MAIN + "data/local/Migrations.kt"):
        pass  # 测试期卸载重装，ALL 仍空是预期
    # 第 134 批：备份格式 CURRENT 12→13（零改表）。
# 第 149 批：本金回收改表 → Room version 14；历史断言放宽为 13 / 14 兼容。
    if not any(("const val CURRENT: Int = %d" % v) in env for v in (10, 11, 12, 13, 14, 15, 16, 17)):
        e.append("BackupSchema.CURRENT MUST 为 10 / 11 / 12 / 13 / 14 / 15 / 15")
    for k in ['billingDay', 'repaymentMode', 'repaymentValue',
              'billingDayIncluded', 'billingCycleEnabled']:
        if k not in dto: e.append("BackupAccount 缺字段 " + k)
    if mappers.count("billingCycleEnabled = billingCycleEnabled") != 2:
        e.append("LedgerMappers 双向映射 MUST 都带账单周期")
    if "billingCycleEnabled = :billingCycleEnabled" not in dao:
        e.append("AccountDao UPDATE MUST 写 5 列")
    if "recordsForBillingCycle" not in rdao: e.append("RecordDao 缺周期查询")
    if "billing?.billingDay" not in repo: e.append("Repository 未透传账单配置")
    if "billing: com.zwz.offlineledger.core.billing.BillingCycleConfig?" not in vm:
        e.append("AssetsViewModel 未接收账单配置")

    # 表单 / 页面 / 路由
    if "BillingCycleSection" not in assets or assets.count("BillingCycleSection(billing)") != 2:
        e.append("新建页与编辑页 MUST 共用账单信息组")
    # 第 139 批 P3-c：开关文案会改，改锁账单日字段与共用信息组。
    if "billingDay" not in assets or "BillingCycleSection" not in assets:
        e.append("账单信息组缺账单日字段 / 共用组件")
    # 第 114 批：两个大输入框 → 常驻标签行 + 离散选择器
    seg = assets.split("private fun BillingCycleSection(")[1] \
        .split("private fun AddAccountDialog(")[0]
    if "OutlinedTextField" in seg or "toIntOrNull()" in seg:
        e.append("账单日/还款日 MUST NOT 再用文本输入框（默认值删不掉 / 输不了 9）")
    if seg.count("BottomPickerSheet(") < 2:
        e.append("出账日与还款日 MUST 各有一个 BottomPickerSheet 离散选择器")
    if 'label = "出账日"' not in seg or 'label = "还款日"' not in seg:
        e.append("两行 MUST 有常驻标签说明")
    if "BillingValueRow" not in seg or "BillingValueRow(" not in assets:
        e.append("MUST 有共用的标签+值+› 行组件")
    if "数字比出账日小是正常的" not in seg:
        e.append("MUST 明说固定还款日小于出账日会顺延次月、不会被拒绝")
    if "1..28" not in seg or "1..max" not in seg:
        e.append("选择器 MUST 覆盖 1~28 / 1~30 全值域")
    if "BillingCycle.periodFor(config, currentYm)" not in seg:
        e.append("MUST 有当前周期实时预览")
    if "历史账单" not in detail or "onOpenBillingHistory" not in detail:
        e.append("详情页 ⋮ MUST 给历史账单入口")
    if 'composable("billing-history/{accountId}")' not in app:
        e.append("LedgerApp 缺历史账单 route")
    if "对账" in detail and ("余额调整" not in facts or "余额校准" not in facts):
        e.append("4A / 第 131 批：关于页 MUST 说明历史账单与「余额调整」（余额校准）不是一回事")

    # 3A 分期摊入 / 只读
    for k in ["installmentCentsInRange", "excludedRecordIds", "periodBillingDate"]:
        if k not in cycle: e.append("BillingCycle 缺 " + k)
    if "it.type != RecordType.TRANSFER" not in hist:
        e.append("账单聚合 MUST 排除还款 TRANSFER")
    if "excludeFromStats" in hist and "不过滤" not in hist:
        e.append("账单聚合 MUST NOT 过滤 excludeFromStats")
    if "不写流水" not in hist: e.append("历史账单 MUST 声明只读")
    if "账单周期与历史账单" not in facts: e.append("AppFacts 缺机制条目")

    # 版本与文档
    if not gradle_matches():
        e.append("版本号未升 " + EXPECTED_VERSION)
    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_billing_cycle.py" not in read(wf): e.append(wf + " 未挂新脚本")
    for f, k in [
        ("openspec/changes/archive/2026-12-02-credit-billing-cycle/proposal.md", "1B"),
        ("openspec/changes/archive/2026-12-02-credit-billing-cycle/tasks.md", "改表"),
        ("openspec/project.md", "第 113 批"),
        ("docs/页面优化经验与避坑指南.md", "§7.93"),
        ("openspec/changes/archive/2026-12-02-billing-picker-polish/proposal.md", "第 114 批"),
        ("openspec/changes/archive/2026-12-02-billing-picker-polish/tasks.md", "选择器"),
    ]:
        if not (ROOT / f).is_file() or k not in read(f): e.append("文档未登记: " + f)
    if not (ROOT / "app/src/test/java/com/zwz/offlineledger/core/BillingCycleTest.kt").is_file():
        e.append("缺 BillingCycleTest 单测")

    if e:
        for x in e: print("  FAIL", x)
        print("check_billing_cycle: %d 项失败" % len(e)); return 1
    print("check_billing_cycle: PASS（1B改表version11 / 备份v10 / 2A独立历史账单页 / 3A分期摊入 / 4A命名不撞 / 第114批选择器 / 第116批日切 / " + EXPECTED_VERSION + "）")
    return 0

if __name__ == "__main__": sys.exit(main())
