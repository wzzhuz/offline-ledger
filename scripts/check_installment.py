#!/usr/bin/env python3
"""第 103 批：信用卡分期「一次性记账 + 只读对账金额 + 计划随备份往返」静态校验。"""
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
              "val feeOrTailCents: Long = 0L"]:
        if k not in payload:
            e.append("BackupPayload 缺: " + k)

    env = read(MAIN + "backup/dto/BackupEnvelope.kt")
    if "const val CURRENT: Int = 6" not in env:
        e.append("分期计划进备份后 BackupSchema.CURRENT 必须升 6")
    if "const val MIN_SUPPORTED: Int = 1" not in env:
        e.append("MIN_SUPPORTED 必须保持 1（旧备份缺键按空列表兼容）")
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
              "fun reconcileCents", "feeOrTailCents", "object InstallmentCodec"]:
        if k not in core:
            e.append("分期核心缺: " + k)

    dao = read(MAIN + "data/local/dao/RecordDao.kt")
    if "installment" in dao.lower():
        e.append("RecordDao MUST NOT 出现分期逻辑（余额 / 统计口径零改动）")

    prefs = read(MAIN + "core/prefs/LedgerPrefs.kt")
    if "installmentPlansRaw" not in prefs:
        e.append("LedgerPrefs 未登记分期计划键")

    vm = read(MAIN + "ui/record/RecordEditorViewModel.kt")
    for k in ["val installmentEnabled: Boolean = false", "val installmentPerYuan: String",
              "fun setInstallmentEnabled", "feeOrTailCents = amountCents - perCents * periods",
              "prefs.installmentPlansRaw = InstallmentCodec.encode("]:
        if k not in vm:
            e.append("记一笔 VM 缺: " + k)

    dlg = read(MAIN + "ui/record/RecordEditorDialog.kt")
    for k in ["分期", "每期金额", "总期数", "setInstallmentEnabled"]:
        if k not in dlg:
            e.append("记一笔表单缺分期区块: " + k)

    avm = read(MAIN + "ui/assets/AssetsViewModel.kt")
    for k in ["unbilledByAccount", "InstallmentMath.unbilledCents"]:
        if k not in avm:
            e.append("AssetsViewModel 未计算未到期金额: " + k)

    assets = read(MAIN + "ui/assets/AssetsScreen.kt")
    for k in ["本期对账", "unbilledByAccount[account.id]",
              "formatCents(account.balanceCents + unbilledCents)", "不含未到期分期"]:
        if k not in assets:
            e.append("资产页双行显示缺: " + k)
    detail = read(MAIN + "ui/assets/AccountDetailDialog.kt")
    for k in ["本期对账", "标记结清"]:
        if k not in detail:
            e.append("账户详情缺分期对账 / 结清入口: " + k)

    test = ROOT / "app/src/test/java/com/zwz/offlineledger/core/installment/InstallmentMathTest.kt"
    if not test.is_file():
        e.append("缺分期对账 JVM 单测")
    else:
        t = test.read_text(encoding="utf-8")
        for k in ["-58000L", "-20000L", "codecRoundTripAndDirtyRowsSkipped"]:
            if k not in t:
                e.append("单测未覆盖真机例子 / 编解码: " + k)

    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_installment.py" not in read(wf):
            e.append(wf + " 未挂 check_installment.py")

    if 'defaultVersionName = "0.2.82"' not in read("app/build.gradle.kts"):
        e.append("版本号未升 0.2.82")
    if 'defaultVersionName = "0.2.82"' not in read("scripts/check_record_layout.py"):
        e.append("check_record_layout.py 版本断言未同步")

    spec = read("openspec/specs/reporting-ui/spec.md")
    for k in ["分期消费一次性全额记账", "分期对账金额只读展示", "分期计划随加密备份往返"]:
        if k not in spec:
            e.append("主 spec 未合并 Requirement: " + k)
    if "第 103 批" not in read("openspec/project.md"):
        e.append("project.md 未登记第 103 批")
    if "§7.83" not in read("docs/页面优化经验与避坑指南.md"):
        e.append("活文档未追加 §7.83")
    if "MUST NOT 出现分期逻辑" in read(".github/workflows/build.yml"):
        e.append("workflow 不应混入业务断言")

    if e:
        for x in e:
            print("  FAIL", x)
        print("check_installment: %d 项失败" % len(e))
        return 1
    print("check_installment: PASS（全额记账 / 只读对账 / 备份往返 / 零改余额统计 / 版本 0.2.82）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
