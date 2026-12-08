#!/usr/bin/env python3
"""第 103~105 批：分期对账 / 账单日 / 回收站搬移 / 记一笔 chip / 账户详情独立页 静态校验。"""
from version_contract import EXPECTED_VERSION, gradle_matches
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
              "val installmentTrashPlans: List<BackupInstallmentPlan> = emptyList()",
              "val feeOrTailCents: Long = 0L",
              "val billingDayOfMonth: Int = 1"]:
        if k not in payload:
            e.append("BackupPayload 缺: " + k)

    env = read(MAIN + "backup/dto/BackupEnvelope.kt")
    # 第 116 批修订：账单日日切列改表 → version 10→11、CURRENT 9→10；允许两者。
    # 第 117 批修订：规则时间线改表 → version 11→12、CURRENT 10→11；允许三者。
    # 第 132 批修订：锚点快照改表 → version 12→13、CURRENT 11→12；允许四者。
    # 第 134 批修订：备份格式 CURRENT 12→13（零改表）；允许五者。
    if not any(("const val CURRENT: Int = %d" % v) in env for v in (9, 10, 11, 12, 13)):
        e.append("BackupSchema.CURRENT MUST 为 9 / 10 / 11 / 12 / 13")
    if "const val MIN_SUPPORTED: Int = 1" not in env:
        e.append("MIN_SUPPORTED 必须保持 1（旧备份缺键按默认值兼容）")
    for k in ["val installmentPlans: Int = 0", "val installmentTrashPlans: Int = 0"]:
        if k not in env:
            e.append("BackupCounts 未登记: " + k)

    exp = read("app/src/main/java/com/zwz/offlineledger/backup/BackupExporter.kt")
    for k in ["installmentPlans = snapshot.installmentPlans",
              "installmentTrashPlans = snapshot.installmentTrashPlans"]:
        if k not in exp:
            e.append("BackupExporter 未导出: " + k)

    repo = read(MAIN + "data/repository/LedgerRepository.kt")
    for k in ["private val prefs: LedgerPrefs",
              "import com.zwz.offlineledger.core.installment.InstallmentTrash",
              "installmentPlans = InstallmentCodec.decode(prefs.installmentPlansRaw)",
              "installmentTrashPlans = InstallmentCodec.decode(prefs.installmentTrashRaw)",
              "prefs.installmentTrashRaw = InstallmentCodec.encode(",
              "moveInstallmentToTrash(id)", "restoreInstallmentFromTrash(originalId)",
              "suspend fun purgeTrashRecord(originalId: Long)",
              "InstallmentTrash.dropByAccount("]:
        if k not in repo:
            e.append("Repository 回收站分期闭环缺: " + k)

    trash_vm = read(MAIN + "ui/trash/TrashViewModel.kt")
    if "repository.purgeTrashRecord(originalId)" not in trash_vm:
        e.append("回收站单条彻底清除 MUST 走 Repository 事务（配套计划一并丢弃）")
    if "trashDao.deleteByOriginalId(originalId)" in trash_vm:
        e.append("TrashViewModel MUST NOT 绕过 Repository 直接删 trash 行")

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
              "object InstallmentTrash", "fun moveToTrash", "fun restoreFromTrash",
              "fun purge(", "fun dropByAccount", "currentLocalDate",
              "periodBillingDate(plan, k) <= currentLocalDate"]:
        if k not in core:
            e.append("分期核心缺: " + k)
    if "coerceIn(0, plan.totalPeriods)" in core and "monthsBetween(plan.firstYearMonth" in core:
        e.append("不得残留按月份粗算已出期数的旧口径")

    dao = read(MAIN + "data/local/dao/RecordDao.kt")
    if "installment" in dao.lower():
        e.append("RecordDao MUST NOT 出现分期逻辑（余额 / 统计口径零改动）")

    prefs = read(MAIN + "core/prefs/LedgerPrefs.kt")
    for k in ["installmentPlansRaw", "installmentTrashRaw",
              "KEY_INSTALLMENT_TRASH_PLANS"]:
        if k not in prefs:
            e.append("LedgerPrefs 未登记: " + k)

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
    for k in ["分期", "每期金额", "总期数", "首期出账月 YYYYMM", "每月账单日",
              "setInstallmentEnabled", "InstallmentSheet(",
              "EntrySheet.INSTALLMENT", "onInstallment",
              'EntryChip("分期", 0.9f, state.installmentEnabled, onInstallment)',
              "KeyboardType.Decimal", "KeyboardType.Number", "KeyboardOptions(",
              "installmentSettled", "标记结清", "onTagsChange = { vm.setTags(it) }"]:
        if k not in dlg:
            e.append("记一笔分期 chip / sheet 缺: " + k)
    for k in ["EntryChip(accountLabel, 1.8f, false, onAccount)",
              "EntryChip(accountLabel, 2.2f, false, onAccount)",
              'EntryChip("模板", 0.9f, false, onTemplate)']:
        if k not in dlg:
            e.append("chips 权重未按 2A 重配: " + k)
    # 第 105 批：编辑态模板是死入口，MUST 隐藏
    if "val templateChips = if (state.isEditing) emptyList()" not in dlg:
        e.append("编辑态 MUST 隐藏模板 chip（点了什么都不弹的死入口）")
    if ") + templateChips" not in dlg:
        e.append("三种类型分支 MUST 统一追加 templateChips")
    if "installmentExpanded" in dlg:
        e.append("2B 主表单折叠态残留，2A MUST 整块搬进 sheet")
    if "!state.isEditing && state.type" in dlg:
        e.append("分期区块 MUST NOT 再用 !state.isEditing 把编辑态整块挡掉")
    if "if (t != RecordType.EXPENSE && activeSheet == EntrySheet.INSTALLMENT)" not in dlg:
        e.append("切到收入 / 转账 MUST 关闭分期 sheet，否则切回支出会立刻弹出")
    for k in ["MutableInteractionSource", "indication = null",
              "Column(modifier = Modifier.fillMaxSize())", "不设置 / 清空"]:
        if k not in dlg:
            e.append("BottomPickerSheet 点空白关闭缺: " + k)

    tag = read(MAIN + "ui/record/TagPickerDialog.kt")
    for k in ["BottomPickerSheet(title = \"选择标签\"", "onTagsChange",
              "val update: (List<String>) -> Unit", "onTagsChange(v)",
              "不设置 / 清空"]:
        if k not in tag:
            e.append("标签未统一为底部 sheet / 即时写 state: " + k)
    if "AlertDialog(" in tag or "confirmButton" in tag or "onConfirm = {" in tag:
        e.append("标签 MUST NOT 残留居中 AlertDialog 或「点确定才提交」（点空白会丢输入）")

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
              "已扣未到期", "onOpenDetail", ".clickable(onClick = onClick)",
              "fun EditAccountDialog("]:
        if k not in assets:
            e.append("资产页缺: " + k)
    # 3A：卡片 ⋮ 与上下移 MUST 砍掉
    for k in ['Text("上移")', 'Text("下移")', "onDelete = { deleting = account }",
              "detailId = account.id", "AccountDetailDialog("]:
        if k in assets:
            e.append("资产页残留已砍入口: " + k)

    detail = read(MAIN + "ui/assets/AccountDetailScreen.kt")
    for k in ["本期对账", "标记结清", "已出 ", "剩余 ",
              "首期出账", "billingDayOfMonth", "onOpenRecord",
              "InstallmentMath.periodBillingDate(plan, 1)", "currentLocalDate",
              "账户专属流水", "查看全部流水", "DropdownMenu(",
              "Text(\"余额调整\")", "Text(\"编辑账户\")", "Text(\"删除账户\"",
              "onViewAllRecords", "ReconcileDialog(",
              "SectionCard", "SectionTitle", "ActivePlanCard", "DonePlanRow",
              "PlanProgressBar", "pruneCompleted", "isCompleted", "清理已完成",
              "已完成（", "loadPlanBriefs", "RecordRowCard"]:
        if k not in detail:
            e.append("账户详情页缺: " + k)
    for k in ['Text("上移")', 'Text("下移")', "DialogProperties(",
              "AccountDetailDialog(", "Card(modifier = Modifier.fillMaxWidth()",
              "账户专属流水（最近 200 条）"]:
        if k in detail:
            e.append("账户详情页残留弹窗/旧入口: " + k)

    # ---- 第 106 批：概括页 / 完成判定 / 清理 / 交易摘要 ----
    vm106 = read(MAIN + "ui/assets/AccountDetailViewModel.kt")
    for k in ["List<RecordRow>", "planBriefs", "loadPlanBriefs",
              "recordBriefsByIds", "accountRecords(accountId, 10)"]:
        if k not in vm106:
            e.append("AccountDetailViewModel 缺: " + k)
    dao106 = read(MAIN + "data/local/dao/RecordDao.kt")
    for k in ["data class RecordBriefRow", "recordBriefsByIds",
              "): List<RecordRow>"]:
        if k not in dao106:
            e.append("RecordDao 缺: " + k)
    if "installment" in dao106.lower():
        e.append("RecordDao MUST NOT 出现分期逻辑（余额 / 统计口径零改动）")
    core106 = read(MAIN + "core/installment/InstallmentPlan.kt")
    for k in ["fun isCompleted(", "fun pruneCompleted("]:
        if k not in core106:
            e.append("分期核心缺: " + k)
    shared = read(MAIN + "ui/components/RecordRowCard.kt")
    if "fun RecordRowCard(row: RecordRow" not in shared:
        e.append("共用 RecordRowCard 缺 public 单一出口")
    dscreen = read(MAIN + "ui/detail/DetailScreen.kt")
    if "private fun RecordRowCard(" in dscreen:
        e.append("DetailScreen MUST NOT 残留私有 RecordRowCard 副本")
    if "import com.zwz.offlineledger.ui.components.RecordRowCard" not in dscreen:
        e.append("DetailScreen 未改用共用 RecordRowCard")
    t106 = (ROOT / "app/src/test/java/com/zwz/offlineledger/core/installment/InstallmentMathTest.kt").read_text(encoding="utf-8")
    for k in ["isCompletedTreatsSettledAndRunOut", "pruneCompletedKeepsActive"]:
        if k not in t106:
            e.append("单测未覆盖: " + k)
    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_account_detail_ia.py" not in read(wf):
            e.append(wf + " 未挂 check_account_detail_ia.py")

    app = read(MAIN + "ui/LedgerApp.kt")
    for k in ["composable(\"account-detail/{accountId}\")", "AccountDetailScreen(",
              "onOpenDetail = { id -> navController.navigate(\"account-detail/$id\") }",
              "onViewAllRecords = { aid, name, currency ->",
              "DetailFilterLauncher.forAccount(detailVm, aid, name, currency)"]:
        if k not in app:
            e.append("LedgerApp 缺: " + k)
    launcher = read(MAIN + "ui/detail/DetailFilterLauncher.kt")
    for k in ["object DetailFilterLauncher", "vm.filterByAccount(",
              "fromDate = 19000101", "toDate = 99991231"]:
        if k not in launcher:
            e.append("明细筛选单一出口缺: " + k)

    test = ROOT / "app/src/test/java/com/zwz/offlineledger/core/installment/InstallmentMathTest.kt"
    if not test.is_file():
        e.append("缺分期对账 JVM 单测")
    else:
        t = test.read_text(encoding="utf-8")
        for k in ["-58000L", "-38000L", "20261205",
                  "codecRoundTripDirtyRowsAndLegacyElevenSegments",
                  "multiplePlansSum", "inferFirstYearMonthAndShortMonths",
                  "installmentTrashMoveRestoreAndPurge"]:
            if k not in t:
                e.append("单测未覆盖: " + k)

    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_installment.py" not in read(wf):
            e.append(wf + " 未挂 check_installment.py")

    if not gradle_matches():
        e.append("版本号未升 " + EXPECTED_VERSION)
    if "version_contract" not in read("scripts/check_record_layout.py"): e.append("check_record_layout.py 未接入版本号单一真相")

    spec = read("openspec/specs/reporting-ui/spec.md")
    for k in ["分期消费一次性全额记账", "分期对账金额只读展示", "分期计划随加密备份往返",
              "首期出账月", "每月账单日", "按出账日", "回收站",
              "账户详情独立页", "编辑态", "底部工作表",
              "账户概括页", "已完成分期", "清理已完成", "最近 10 条"]:
        if k not in spec:
            e.append("主 spec 缺: " + k)
    if "第 106 批" not in read("openspec/project.md"):
        e.append("project.md 未登记第 106 批")
    if "§7.86" not in read("docs/页面优化经验与避坑指南.md"):
        e.append("活文档未追加 §7.86")
    ch = ROOT / "openspec/changes/archive/2026-12-01-account-detail-ia-polish"
    for f in ["proposal.md", "design.md", "tasks.md", "specs/reporting-ui/spec.md"]:
        if not (ch / f).is_file():
            e.append("缺归档四件套: " + f)

    if e:
        for x in e:
            print("  FAIL", x)
        print("check_installment: %d 项失败" % len(e))
        return 1
    print("check_installment: PASS（账单日精确推算 / 回收站搬移 v9 / 概括页 / 完成判定与清理 / 共用明细行 / 版本 " + EXPECTED_VERSION + "）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
