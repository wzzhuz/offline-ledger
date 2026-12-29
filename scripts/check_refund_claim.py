#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第206批：文件选择器起始目录记忆 + 收入行认领为退款 静态契约。"""
import sys
from pathlib import Path
from version_contract import gradle_matches, EXPECTED_VERSION

BASE = Path(__file__).resolve().parents[1]
MAIN = "app/src/main/java/com/zwz/offlineledger/"

def C(p):
    q = BASE / p
    return q.read_text(encoding="utf-8") if q.is_file() else ""

def main():
    e = []
    pages = C(MAIN + "ui/settings/SettingsPages.kt")
    boc = C(MAIN + "ui/settings/BocImportScreens.kt")
    contract = C(MAIN + "ui/settings/OpenDocumentWithInitial.kt")
    prefs = C(MAIN + "core/prefs/DocumentDirPrefs.kt")
    repo = C(MAIN + "data/repository/LedgerRepository.kt")
    dao = C(MAIN + "data/local/dao/RecordDao.kt")
    vm = C(MAIN + "ui/detail/DetailViewModel.kt")
    page = C(MAIN + "ui/detail/RecordDetailPage.kt")
    host = C(MAIN + "ui/detail/RecordDetailHost.kt")
    rules = C(MAIN + "core/record/RefundClaimRules.kt")
    test = C("app/src/test/java/com/zwz/offlineledger/core/record/RefundClaimRulesTest.kt")
    ann = C("scripts/check_transaction_annotations.py")
    body = C("scripts/release_body.sh")
    undo_contract = "undoRefundClaim"

    # 1 起始目录记忆
    for k in ["DocumentsContract.EXTRA_INITIAL_URI", "Intent.ACTION_OPEN_DOCUMENT",
              "class OpenDocumentWithInitial", "data class OpenDocSpec"]:
        if k not in contract: e.append("自定义 OpenDocument contract 缺锚点：" + k)
    for k in ["fun initialUri(", "fun remember(", "fun clear(", "fun label(",
              "takePersistableUriPermission", "persistedUriPermissions"]:
        if k not in prefs: e.append("DocumentDirPrefs 缺锚点：" + k)
    for k in ["OpenDocumentWithInitial()", "launch(\n                    OpenDocSpec(",
              "OpenDocSpec(\n                    arrayOf", "DocumentDirPrefs\n                .remember",
              "上次：", "\"清除\""]:
        if k not in pages: e.append("数据与备份页缺起始目录接线：" + k)
    if "ActivityResultContracts.OpenDocument()" not in pages:
        e.append("第 143 批单文件容器契约要求保留一个原生 OpenDocument")
    for k in ["上次目录：", "DocumentDirPrefs.clear(context)"]:
        if k not in boc: e.append("中行导入入口页缺上次目录行：" + k)

    # 2 认领为退款：原地 UPDATE，不插入、不回收站
    for k in ["suspend fun claimRefundForIncome(", "RefundClaimRules.validate(",
              "type = RecordType.SETTLEMENT", "attachToLinkGroup(",
              "rebuildAllBalancesInternal()", "recordDao.update("]:
        if k not in repo: e.append("Repository 缺认领写路径：" + k)
    ci = repo.find("suspend fun claimRefundForIncome(")
    block = repo[ci:ci + 2600] if ci >= 0 else ""
    for bad in ["recordDao.insert(", "toTrash", "deleteById("]:
        if bad in block: e.append("认领 MUST NOT 新增行 / 进回收站：" + bad)
    for k in ["data class RefundCandidateRow", "refundCandidateRows("]:
        if k not in dao: e.append("DAO 缺退款候选投影 / 查询：" + k)
    for k in ["suspend fun refundCandidates(", "suspend fun claimRefund("]:
        if k not in vm: e.append("DetailViewModel 缺认领接线：" + k)
    for k in ["关联记录 · 退款", "选择关联记录（退款", "onClaimRefund", "refundError"]:
        if k not in page: e.append("详情页缺认领入口：" + k)
    for k in ["refundCandidates = refundCandidates", "refundError = refundError",
              "onClaimRefund ="]:
        if k not in host: e.append("详情页宿主缺认领接线：" + k)
    for k in ["object RefundClaimRules", "累计退款超过原支出金额",
              "到账账户币种与原支出不一致"]:
        if k not in rules: e.append("纯 JVM 认领规则缺锚点：" + k)
    if test.count("@Test") < 6:
        e.append("认领规则单测不足 6 项")
    if "'claimRefundForIncome'" not in ann:
        e.append("check_transaction_annotations 未登记新写方法")
    if "sql_stat" in rules.lower():
        e.append("认领规则 MUST NOT 自行拼统计口径")

    # 3 第 207 批：撤销认领正反锁
    if "suspend fun undoRefundClaim(" not in repo:
        e.append("Repository 缺撤销认领写方法")
    ui = repo.find("suspend fun undoRefundClaim(")
    ublock = repo[ui:ui + 2200] if ui >= 0 else ""
    for k in ["RecordType.INCOME", "removeRole(", "rebuildAllBalancesInternal()",
              "importSource.isNullOrBlank()"]:
        if k not in ublock: e.append("撤销写方法缺锚点：" + k)
    for bad in ["recordDao.insert(", "recordDao.deleteById(", "toTrash"]:
        if bad in ublock: e.append("撤销 MUST NOT 新增 / 删除行：" + bad)
    for k in ["canUndoRefundClaim(", "suspend fun undoRefundClaim("]:
        if k not in vm: e.append("DetailViewModel 缺撤销接线：" + k)
    for k in ["撤销认领为收入", "canUndoClaimRefund", "onUndoClaimRefund"]:
        if k not in page: e.append("详情页缺撤销入口：" + k)
    for k in ["showUndoClaim", "vm.undoRefundClaim(currentId)", "canUndoClaimRefund ="]:
        if k not in host: e.append("详情页宿主缺撤销接线：" + k)
    if "'undoRefundClaim'" not in ann:
        e.append("check_transaction_annotations 未登记撤销写方法")

    # 3 交付契约
    if not gradle_matches():
        e.append("版本号未升到 EXPECTED_VERSION")
    # 4 第 208 批：候选时间上界 / 记录编号 / 具体失败原因 / 概览刷新
    q = dao.find("suspend fun refundCandidateRows(")
    ql = dao[dao.rfind("@Query", 0, q):q + 300] if q >= 0 else ""
    for k in ["r.localDate < :localDate", "r.timestamp <= :timestamp",
              "localDate: Int", "timestamp: Long"]:
        if k not in ql: e.append("退款候选 SQL 缺时间上界锚点：" + k)
    if "income.localDate, income.timestamp" not in vm:
        e.append("VM 未把收入时间传给候选查询")
    for k in ["记录编号", "按记录编号关联", "onPreviewRefundById", "确认关联"]:
        if k not in page: e.append("详情页缺按编号关联入口：" + k)
    for k in ["refundPreviewById", "suspend fun claimRefund("]:
        if k not in vm: e.append("VM 缺按编号预览 / 认领接线：" + k)
    for k in ["onPreviewRefundById =", "认领失败：\" + err"]:
        if k not in host: e.append("宿主缺预览接线 / 具体失败原因：" + k)
    if "suspend fun claimRefundForIncome(incomeId: Long, originalId: Long): String?" not in repo:
        e.append("Repository 认领 MUST 返回具体原因串（null = 成功）")
    if "return@withTransaction err" not in repo:
        e.append("Repository MUST NOT 吞掉 RefundClaimRules 的具体原因")
    if "fun refreshOverviewOnly()" not in vm:
        e.append("写操作后日头概览 MUST 只读刷新")
    if "按记录编号" not in body:
        e.append("release_body.sh 缺本批按编号关联说明")
    if ('if [ "$TAG" = "v' + EXPECTED_VERSION + '" ]; then') not in body:
        e.append("release_body.sh 缺本批版本分支")
    if "撤销认领为收入" not in body:
        e.append("release_body.sh 缺本批撤销说明")
    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_refund_claim.py" not in C(wf):
            e.append("check_refund_claim.py MUST 挂 " + wf)

    if e:
        print("check_refund_claim: FAIL")
        for x in e: print("  - " + x)
        return 1
    print("check_refund_claim: PASS（起始目录记忆 / 原地认领与撤销 / 纯规则单测 / 双 workflow）")
    return 0

if __name__ == "__main__":
    sys.exit(main())
