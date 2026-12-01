#!/usr/bin/env python3
"""第 103 + 104 批：信用卡分期「一次性记账 + 只读对账金额 + 账单日精确推算 + 备份往返」静态校验。"""
import pathlib, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
MAIN = "app/src/main/java/com/zwz/offlineledger/"


def read(p):
    return (ROOT / p).read_text(encoding="utf-8")


def main():
    e = []
    payload = read(MAIN + "backup/dto/BackupPayload.kt")
    for k in ["data class BackupInstallmentPlan",
              "val installmentPlans: List<BackupInstallmentPlan> = emptyList()",
              "val feeOrTailCents: Long = 0L",
              "val billingDayOfMonth: Int = 1"]:
        if k not in payload:
            e.append("BackupPayload 缺: " + k)

    env = read(MAIN + "backup/dto/BackupEnvelope.kt")
    if "const val CURRENT: Int = 7" not in env:
        e.append("账单日字段进备份后 BackupSchema.CURRENT 必须升 7")
    if "const val MIN_SUPPORTED: Int = 1" not in env:
        e.append("MIN_SUPPORTED 必须保持 1（旧备份缺键按默认值兼容）")
    if "val installmentPlans: Int = 0" not in env:
        e.append("BackupCounts 未登记 installmentPlans")

    exp = read("app/src/main/java/com/zwz/offlineledger/backup/BackupExporter.kt")
    if "installmentPlans = snapshot.installmentPlans" not in exp:
        e.append("BackupExporter 未把分期计划写进 payload")

    repo = read(MAIN + "data/repository/LedgerRepository.kt")
    for k in ["private val prefs: LedgerPrefs",
              "installmentPlans = InstallmentCodec.decode(prefs.installmentPlansRaw)",
              "prefs.installmentPlansRaw = InstallmentCodec.encode("]:
        if k not in repo:
            e.append("Repository 备份闭环缺: " + k)

    di = read(MAIN + "data/di/DatabaseModule.kt")
    if "provideLedgerPrefs" not in di:
        e.append("Hilt 未提供 LedgerPrefs 绑定（第 91 批 MissingBinding 同类坑）")

    core = read(MAIN + "core/installment/InstallmentPlan.kt")
    if "import android" in core or "androidx.room" in core:
        e.append("分期核心 MUST 纯 JVM，不得引用 Android / Room")
    for k in ["object InstallmentMath", "fun elapsedPeriods", "fun unbilledCents",
              "fun reconcileCents", "fun remainingPeriods", "fun periodBillingDate",
              "fun inferFirstYearMonth", "fun addMonths", "fun clampDay",
              "feeOrTailCents", "billingDayOfMonth", "object InstallmentCodec",
              "currentLocalDate", "periodBillingDate(plan, k) <= currentLocalDate"]:
        if k not in core:
            e.append("分期核心缺: " + k)
    if "coerceIn(0, plan.totalPeriods)" in core and "monthsBetween(plan.firstYearMonth" in core:
        e.append("不得残留按月份粗算已出期数的旧口径")

    dao = read(MAIN + "data/local/dao/RecordDao.kt")
    if "installment" in dao.lower():
        e.append("RecordDao MUST NOT 出现分期逻辑（余额 / 统计口径零改动）")

    prefs = read(MAIN + "core/prefs/LedgerPrefs.kt")
    if "installmentPlansRaw" not in prefs:
        e.append("LedgerPrefs 未登记分期计划键")

    vm = read(MAIN + "ui/record/RecordEditorViewModel.kt")
    for k in ["val installmentEnabled: Boolean = false", "val installmentPerYuan: String",
              "val installmentFirstYm: String", "val installmentBillingDay: String",
              "val installmentSettled: Boolean = false",
              "fun setInstallmentEnabled", "fun setInstallmentBillingDay",
              "fun setInstallmentSettled",
              "InstallmentMath.inferFirstYearMonth(ld.localDate, day)",
              "feeOrTailCents = amountCents - perCents * periods",
              "prefs.installmentPlansRaw = InstallmentCodec.encode(",
              "firstOrNull { it.recordId == recordId }",
              "plans.filterNot { it.recordId == editingId }"]:
        if k not in vm:
            e.append("记一笔 VM 缺: " + k)
    if "&& editingId == null" in vm:
        e.append("分期校验 MUST NOT 只放行新建（编辑态要能改未结束的分期）")

    dlg = read(MAIN + "ui/record/RecordEditorDialog.kt")
    # 2A：分期 MUST 与优惠 / 标签 / 模板同构，走 chip → BottomPickerSheet。
    for k in ["分期", "每期金额", "总期数", "首期出账月 YYYYMM", "每月账单日",
              "setInstallmentEnabled", "InstallmentSheet(",
              "EntrySheet.INSTALLMENT", "onInstallment",
              'EntryChip("分期", 0.9f, state.installmentEnabled, onInstallment)',
              "KeyboardType.Decimal", "KeyboardType.Number", "KeyboardOptions(",
              "installmentSettled", "标记结清"]:
        if k not in dlg:
            e.append("记一笔分期 chip / sheet 缺: " + k)
    # 空间账：支出态 6 枚总权重压在 7.0，最窄 0.9 仍 ≥40dp；收入态保持 5 枚原权重。
    for k in ["EntryChip(accountLabel, 1.8f, false, onAccount)",
              "EntryChip(accountLabel, 2.2f, false, onAccount)",
              'EntryChip("模板", 0.9f, false, onTemplate)']:
        if k not in dlg:
            e.append("chips 权重未按 2A 重配: " + k)
    if "installmentExpanded" in dlg:
        e.append("2B 主表单折叠态残留，2A MUST 整块搬进 sheet")
    if "!state.isEditing && state.type" in dlg:
        e.append("分期区块 MUST NOT 再用 !state.isEditing 把编辑态整块挡掉")
    if "if (t != RecordType.EXPENSE && activeSheet == EntrySheet.INSTALLMENT)" not in dlg:
        e.append("切到收入 / 转账 MUST 关闭分期 sheet，否则切回支出会立刻弹出")
    # 3A：scrim 分区 + 即时写 state，不做「点完成才提交」
    for k in ["MutableInteractionSource", "indication = null",
              "Column(modifier = Modifier.fillMaxSize())", "不设置 / 清空"]:
        if k not in dlg:
            e.append("BottomPickerSheet 点空白关闭缺: " + k)
    if "Box(\n            modifier = Modifier.fillMaxSize(),\n            contentAlignment = Alignment.BottomCenter" in dlg:
        e.append("BottomPickerSheet 不得残留全屏 Box（点击会穿透到内容区）")

    avm = read(MAIN + "ui/assets/AssetsViewModel.kt")
    for k in ["unbilledByAccount", "installmentSummaryByAccount",
              "InstallmentMath.unbilledCents", "currentLocalDate",
              "InstallmentMath.remainingPeriods"]:
        if k not in avm:
            e.append("AssetsViewModel 缺: " + k)

    assets = read(MAIN + "ui/assets/AssetsScreen.kt")
    for k in ["本期对账", "unbilledByAccount[account.id]",
              "installmentSummaryByAccount[account.id]",
              "formatCents(account.balanceCents + unbilledCents)",
              "已扣未到期", "onEditRecord"]:
        if k not in assets:
            e.append("资产页缺: " + k)
    detail = read(MAIN + "ui/assets/AccountDetailDialog.kt")
    for k in ["本期对账", "标记结清", "已出 ", "剩余 ",
              "首期出账", "billingDayOfMonth", "onEditRecord",
              "InstallmentMath.periodBillingDate(p, 1)", "currentLocalDate"]:
        if k not in detail:
            e.append("账户详情缺: " + k)

    app = read(MAIN + "ui/LedgerApp.kt")
    if "onEditRecord = { id -> openEditor(id) }" not in app:
        e.append("LedgerApp 未把资产页分期编辑接到 openEditor")

    test = ROOT / "app/src/test/java/com/zwz/offlineledger/core/installment/InstallmentMathTest.kt"
    if not test.is_file():
        e.append("缺分期对账 JVM 单测")
    else:
        t = test.read_text(encoding="utf-8")
        for k in ["-58000L", "-38000L", "20261205", "codecRoundTripDirtyRowsAndLegacyElevenSegments",
                  "multiplePlansSum", "inferFirstYearMonthAndShortMonths"]:
            if k not in t:
                e.append("单测未覆盖: " + k)

    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_installment.py" not in read(wf):
            e.append(wf + " 未挂 check_installment.py")

    if 'defaultVersionName = "0.2.83"' not in read("app/build.gradle.kts"):
        e.append("版本号未升 0.2.83")
    if 'defaultVersionName = "0.2.83"' not in read("scripts/check_record_layout.py"):
        e.append("check_record_layout.py 版本断言未同步")

    spec = read("openspec/specs/reporting-ui/spec.md")
    for k in ["分期消费一次性全额记账", "分期对账金额只读展示", "分期计划随加密备份往返",
              "首期出账月", "每月账单日", "按出账日"]:
        if k not in spec:
            e.append("主 spec 缺: " + k)
    if "第 104 批" not in read("openspec/project.md"):
        e.append("project.md 未登记第 104 批")
    if "§7.84" not in read("docs/页面优化经验与避坑指南.md"):
        e.append("活文档未追加 §7.84")
    ch = ROOT / "openspec/changes/archive/2026-12-01-installment-billing-day"
    for f in ["proposal.md", "design.md", "tasks.md", "specs/reporting-ui/spec.md"]:
        if not (ch / f).is_file():
            e.append("缺归档四件套: " + f)

    if e:
        for x in e:
            print("  FAIL", x)
        print("check_installment: %d 项失败" % len(e))
        return 1
    print("check_installment: PASS（账单日精确推算 / 编辑态可改 / 数字键盘 / 点空白关闭 / 多笔摘要 / 备份 v7 / 版本 0.2.83）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
