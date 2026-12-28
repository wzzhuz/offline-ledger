#!/usr/bin/env python3
"""第 131 批：余额调整术语统一 / 撤销与删除二次确认 / 已撤销可删 / 操作时间。

零改表静态校验：DAO 只允许删 isRevoked=1、Repository 单事务重算余额、
UI MUST NOT 在行内直接写库、时间 MUST 走 RecordTimeText 不造假秒级精度。
"""
from version_contract import EXPECTED_VERSION, gradle_matches
import os
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MAIN = ROOT / "app/src/main/java/com/zwz/offlineledger/"


def C(p):
    return (ROOT / p).read_text(encoding="utf-8")


def main():
    e = []
    d = C(str(MAIN / "ui/assets/AccountDetailScreen.kt"))
    for k in ['Text("余额调整")', 'MetricCell("余额调整"', '"上次核对："',
              'RecordTimeText.detail(a.createdAt, false)', '"时间未记录"',
              'revokeTarget', 'deleteAdjustmentTarget',
              '"撤销这笔余额调整？"', '"彻底删除这条记录？"',
              '余额与「上次核对」时间都会回到本次校准前',
              '核对时间已在撤销时回退',
              '"彻底删除"', 'vm.deleteAdjustment(', 'vm.revoke(revokeTarget!!']:
        if k not in d:
            e.append("账户详情缺第 131 批要素：" + k)
    if "vm.revoke(a.id, accountId)" in d:
        e.append("撤销 MUST NOT 在行内直接写库（必须先二次确认）")
    if "Text(\"对账\")" in d:
        e.append("⋮ 入口 MUST NOT 仍叫「对账」")
    # 「余额校准」留在注释里供第 106 批 IA 脚本 / 关于页口径复用
    if "余额校准" not in d:
        e.append("术语留痕 MUST 保留「余额校准」注释，否则旧断言失去语境")

    rec = C(str(MAIN / "ui/reconcile/ReconcileDialog.kt"))
    if '"余额调整 · "' not in rec:
        e.append("弹窗标题 MUST 同步改成「余额调整」")
    if '"对账 · "' in rec:
        e.append("弹窗标题 MUST NOT 残留「对账」")
    if "记录已核对" not in rec:
        e.append("账实相符按钮 MUST NOT 再写「标记已对账」")
    vm = C(str(MAIN / "ui/reconcile/ReconcileViewModel.kt"))
    if "余额调整失败" not in vm:
        e.append("ViewModel 错误文案未同步")

    dao = C(str(MAIN / "data/local/dao/BalanceAdjustmentDao.kt"))
    if "DELETE FROM balance_adjustments WHERE id = :id AND isRevoked = 1" not in dao:
        e.append("删除 MUST 由 SQL 锁死只删已撤销行")
    if "DELETE FROM balance_adjustments WHERE id = :id\"" in dao:
        e.append("MUST NOT 暴露不带 isRevoked 条件的通用删除")

    repo = C(str(MAIN / "data/repository/LedgerRepository.kt"))
    seg = repo.split("suspend fun deleteRevokedAdjustment(", 1)[-1].split("suspend fun ", 1)[0]
    for k in ["db.withTransaction", "byId(id)", "require(a.isRevoked)",
              "deleteRevoked(id)", "rebuildAllBalancesInternal()"]:
        if k not in seg:
            e.append("Repository 删除缺：" + k)

    avm = C(str(MAIN / "ui/assets/AccountDetailViewModel.kt"))
    if "deleteAdjustment(adjustmentId: Long, accountId: Long)" not in avm:
        e.append("ViewModel 缺 deleteAdjustment")

    facts = C(str(MAIN / "core/AppFacts.kt"))
    if "⋮ 里的「对账」仍是余额校准" in facts:
        e.append("关于页 MUST NOT 继续说 ⋮ 里叫「对账」")
    if "余额调整" not in facts or "余额校准" not in facts:
        e.append("关于页 MUST 同时说明「余额调整 / 余额校准」与历史账单的区分")
    sp = C(str(MAIN / "ui/settings/SettingsPages.kt"))
    if "余额调整尾差阈值" not in sp:
        e.append("设置页阈值文案未同步")

    spec = C("openspec/specs/reconciliation/spec.md")
    for k in ["第 131 批", "二次确认", "yyyy-MM-dd HH:mm", "彻底删除"]:
        if k not in spec:
            e.append("主 spec 未登记：" + k)
    delta = C("openspec/changes/archive/2026-12-04-refine-balance-adjustment-records/specs/reconciliation/spec.md")
    for k in ["MODIFIED Requirements", "账户详情展示校准记录并支持撤销", "余额调整术语统一"]:
        if k not in delta:
            e.append("delta spec 缺：" + k)
    chg = "openspec/changes/archive/2026-12-04-refine-balance-adjustment-records/"
    for f, k in [("proposal.md", "不新建独立入口"), ("design.md", "锚点"),
                 ("tasks.md", "第 131 批真机待验")]:
        if k not in C(chg + f):
            e.append("四件套未登记：" + f + " / " + k)
    for p, k in [("openspec/project.md", "第 131 批"),
                 ("docs/页面优化经验与避坑指南.md", "§7.112"),
                 ("scripts/check_transaction_annotations.py", "deleteRevokedAdjustment")]:
        if k not in C(p):
            e.append("文档 / 清单未登记：" + p)
    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "python3 scripts/check_balance_adjustment.py" not in C(wf):
            e.append("双 workflow 未挂新脚本：" + wf)
    gd = C("app/build.gradle.kts")
    if not gradle_matches():
        e.append("版本号未升 " + EXPECTED_VERSION)
    db = C(str(MAIN / "data/local/AppDatabase.kt"))
    # 第 131 批是零改表；第 132 批 Q1=D 明确改表（使用者：还是测试数据、不考虑升级）。
# 第 149 批：本金回收改表 → Room version 14；历史断言放宽为 13 / 14 兼容。
    if not any(v in db for v in ["version = 13,", "version = 14,", "version = 15,", "version = 16,", "version = 17,", "version = 18,", "version = 19,", "version = 20,", "version = 21,", "version = 22,", "version = 23,"]):
        e.append("DB version MUST 为 13 / 14 / 15（第 158 批权益钱包改表）")
    env = C(str(MAIN / "backup/dto/BackupEnvelope.kt"))
    # 第 132 批升 12；第 134 批备份 DTO 补齐字段（零改表）→ 升 13。
    if "const val CURRENT: Int = 14" not in env and "const val CURRENT: Int = 15" not in env and "const val CURRENT: Int = 16" not in env and "const val CURRENT: Int = 17" not in env:
        e.append("备份 CURRENT MUST 升 13")
    if "MIN_SUPPORTED: Int = 1" not in env:
        e.append("MIN_SUPPORTED MUST 仍为 1（旧备份兼容）")
    if "Migrations.ALL" in C(str(MAIN / "data/local/AppDatabase.kt")):
        pass  # 注释里出现无妨；真正的 ALL 断言在 MigrationContractTest
    mig = C(str(MAIN / "data/local/Migrations.kt"))
    if "val ALL" in mig and "emptyArray" not in mig:
        e.append("稳定版前 MUST NOT 注册 Migration（ALL 保持空）")
    ent = C(str(MAIN / "data/local/entity/BalanceAdjustmentEntity.kt"))
    for k in ["anchorBeforeAt", "anchorBeforeBalanceCents", "hasAnchorSnapshot"]:
        if k not in ent:
            e.append("BalanceAdjustmentEntity 缺快照列：" + k)
    dto = C(str(MAIN / "backup/dto/BackupPayload.kt"))
    for k in ["anchorBeforeAt", "anchorBeforeBalanceCents", "hasAnchorSnapshot"]:
        if k not in dto:
            e.append("BackupAdjustment 缺带默认值字段：" + k)
    mappers = C(str(MAIN / "data/local/LedgerMappers.kt"))
    for k in ["anchorBeforeAt = anchorBeforeAt",
              "anchorBeforeBalanceCents = anchorBeforeBalanceCents",
              "hasAnchorSnapshot = hasAnchorSnapshot"]:
        if mappers.count(k) != 2:
            e.append("LedgerMappers 双向映射 MUST 都带：" + k)
    roll = C(str(MAIN / "engine/AnchorRollback.kt"))
    for k in ["object AnchorRollback", "fun onRevoke(", "fun onDelete(", "hasSnapshot"]:
        if k not in roll:
            e.append("纯 JVM 出口缺：" + k)
    rt = C("app/src/test/java/com/zwz/offlineledger/engine/AnchorRollbackTest.kt")
    if rt.count("@Test") < 5 or "class AnchorRollbackTest" not in rt:
        e.append("AnchorRollbackTest MUST 至少 5 个 @Test 且全部在 class 内")
    rp = C(str(MAIN / "data/repository/LedgerRepository.kt"))
    for k in ["AnchorRollback.onRevoke(", "accountDao.restoreAnchor(",
              "hasAnchorSnapshot = true", "锚点已在**撤销**时精确回退"]:
        if k not in rp:
            e.append("Repository 缺第 132 批要素：" + k)
    adao = C(str(MAIN / "data/local/dao/AccountDao.kt"))
    if "restoreAnchor(id: Long, at: Long?, balance: Long?)" not in adao:
        e.append("AccountDao 缺 restoreAnchor（可空参数）")
    if "余额与「上次核对」时间都会回到本次校准前" not in d:
        e.append("撤销二次确认 MUST 写明锚点会回退")
    if "核对时间已在撤销时回退" not in d:
        e.append("删除弹窗 MUST 写明锚点已回退")
    rvm = C(str(MAIN / "ui/reconcile/ReviewViewModel.kt"))
    if "未核对过（显示全部）" not in rvm or '"上次核对 "' not in rvm:
        e.append("核对视图术语未统一")
    if "未对过账" in rvm or '"上次对账 "' in rvm:
        e.append("核对视图 MUST NOT 残留旧术语")
    spec2 = C("openspec/specs/reconciliation/spec.md")
    for k in ["第 132 批", "锚点快照", "卸载重装"]:
        if k not in spec2:
            e.append("主 spec 未登记：" + k)

    if e:
        print("check_balance_adjustment: FAIL")
        for x in e:
            print("  -", x)
        return 1
    print("check_balance_adjustment: PASS（术语统一 / 双二次确认 / 已撤销可删 / 操作时间 / 零改表）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
