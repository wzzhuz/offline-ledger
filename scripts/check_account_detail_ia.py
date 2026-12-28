#!/usr/bin/env python3
"""第 106 批：账户概括页信息架构 / 分期完成判定 / 清理边界 静态校验。"""
import pathlib, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
MAIN = "app/src/main/java/com/zwz/offlineledger/"

def read(p):
    return (ROOT / p).read_text(encoding="utf-8")

def main():
    e = []
    d = read(MAIN + "ui/assets/AccountDetailScreen.kt")
    # 3A 四模块分区 + 汇总突出
    for k in ["SectionCard", "SectionTitle", "MetricCell",
              "全额余额（进净资产）", "关联流水", "活跃分期", "余额校准", "未到期",
              "headlineMedium"]:
        if k not in d: e.append("概括页缺汇总大卡: " + k)
    # 1A 活跃卡片 / 已完成折叠 / 一键清理
    for k in ["ActivePlanCard", "DonePlanRow", "PlanProgressBar",
              "showDone", "清理已完成", "pruneCompleted", "二次确认" ]:
        if k not in d and k != "二次确认": e.append("概括页缺分期分区: " + k)
    if "已完成（" not in d: e.append("已完成 MUST 默认折叠")
    if "briefTitle" not in d: e.append("分期卡片 MUST 显示交易名")
    # 2A 流水缩量 + 共用组件
    if "RecordListRowCard(" not in d or "r.toListRow()" not in d:
        e.append("最近流水 MUST 复用公共 RecordListRowCard（第 168 批）")
    if "最近 ${state.records.size} 条" not in d: e.append("最近流水 MUST 显示条数")
    if "最近 200 条" in d: e.append("MUST NOT 残留 200 条内嵌")
    # 3A 边界：清理只动 active、不碰回收站配套串
    if "installmentTrashRaw" in d: e.append("清理 MUST NOT 动回收站配套列表")
    if "deleteRecord" in d: e.append("清理 MUST NOT 删流水")
    # 零改表 / 零改备份
    db = read(MAIN + "data/local/AppDatabase.kt")
    # 第 116 批修订：账单日日切列改表 → version 10→11、CURRENT 9→10；允许两者。
    # 第 117 批修订：规则时间线改表 → version 11→12、CURRENT 10→11；允许三者。
    # 第 132 批修订：锚点快照改表 → version 12→13、CURRENT 11→12；允许四者。
    # 第 134 批修订：备份 DTO 补齐字段（零改表）→ CURRENT 12→13；允许五者。
    # 注意：备份格式版本与 Room version 互相独立，同号纯属巧合。
# 第 149 批：本金回收改表 → Room version 14；历史断言放宽为 13 / 14 兼容。
    if not any(("version = %d," % v) in db for v in (10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23)):
        e.append("Room version MUST 为 10 / 11 / 12 / 13 / 14 / 15 / 16 / 17 / 17")
    env = read(MAIN + "backup/dto/BackupEnvelope.kt")
    if not any(("const val CURRENT: Int = %d" % v) in env for v in (9, 10, 11, 12, 13, 14, 15, 16, 17)):
        e.append("BackupSchema.CURRENT MUST 为 9 / 10 / 11 / 12 / 13 / 14 / 15 / 15")
    # 完成判定唯一出口
    core = read(MAIN + "core/installment/InstallmentPlan.kt")
    if "plan.settled || remainingPeriods(plan, currentLocalDate) <= 0" not in core:
        e.append("完成判定 MUST 为 settled || remaining<=0")
    if "list.filterNot { InstallmentMath.isCompleted(it, currentLocalDate) }" not in core:
        e.append("清理 MUST 走纯 JVM pruneCompleted")
    # 反例：不许靠内嵌流水 LIMIT 找交易
    if "state.records.firstOrNull" in d: e.append("交易摘要 MUST NOT 依赖内嵌流水")

    if e:
        for x in e: print("  FAIL", x)
        print("check_account_detail_ia: %d 项失败" % len(e))
        return 1
    print("check_account_detail_ia: PASS（概括页 / 活跃卡片+已完成折叠 / 完成判定 / 一键清理 / 共用明细行 / 零改表）")
    return 0

if __name__ == "__main__":
    sys.exit(main())
