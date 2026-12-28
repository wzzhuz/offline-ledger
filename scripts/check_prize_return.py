#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 150 批：中奖返款（详情页并列入口 / 只新增一条 / 净结果抵扣）静态契约。

第 149 批的教训是「spec 写了复用现成组件，实现却用了下拉框」，
所以本脚本锁结构锚点，并主动把被推翻的旧口径全部列入反面断言。
"""
import re, sys
from pathlib import Path
from version_contract import gradle_matches

BASE = Path(__file__).resolve().parents[1]
SRC = BASE / "app/src/main/java/com/zwz/offlineledger"

def src(rel):
    return (SRC / rel).read_text(encoding="utf-8")

def strip_comments(text):
    """先剥注释再判断；说明性注释自己不能把自己判失败（项目既有教训）。"""
    clean = re.sub(r'/\*.*?\*/', '', text, flags=re.S)
    return '\n'.join(line.split('//')[0] for line in clean.splitlines())

def main():
    e = []
    page = src("ui/detail/RecordDetailPage.kt")
    screen = src("ui/detail/RecordDetailHost.kt")
    form = src("ui/record/PrizeReturnScreen.kt")
    editor = src("ui/record/RecordEditorDialog.kt")
    app = src("ui/LedgerApp.kt")
    settings = src("ui/settings/SettingsPages.kt")
    repo = src("data/repository/LedgerRepository.kt")
    dao = src("data/local/dao/RecordDao.kt")
    net = src("engine/CostNet.kt")
    seed = src("data/local/SeedCallback.kt")
    ent = src("data/local/entity/RecordEntity.kt")
    dto = src("backup/dto/BackupPayload.kt")
    mappers = src("data/local/LedgerMappers.kt")
    codec = src("backup/csv/FullCsvCodec.kt")
    facts = src("core/AppFacts.kt")
    dvm = src("ui/detail/DetailViewModel.kt")
    svm = src("ui/stats/StatsViewModel.kt")

    # ---- 1. 反面：被推翻的交互层 MUST 彻底清除 ----
    for label, text in [("LedgerApp", app), ("RecordEditorDialog", editor),
                        ("SettingsPages", settings)]:
        for bad in ["CostRecoveryScreen", "cost-recovery", "onOpenCostRecovery",
                    "本金回收"]:
            if bad in text:
                e.append("%s 残留被推翻的双录入口：%s" % (label, bad))
    if (SRC / "ui/record/CostRecoveryScreen.kt").exists():
        e.append("CostRecoveryScreen.kt MUST 删除")
    form_code = strip_comments(form)
    if "DropdownMenu" in form_code:
        e.append("返款页 MUST NOT 用 DropdownMenu 作账户 / 分类选择器")
    if "AlertDialog" in form_code:
        e.append("返款页 MUST 是独立全屏页，MUST NOT 用 AlertDialog 塞字段")

    # ---- 2. 正面：现成组件白名单 ----
    for k in ["AccountSelectDialog(", "CategorySelectDialog(", "TagPickerDialog(",
              "DateTimeRow(", "LedgerDatePicker(", "Cents.fromYuan",
              "counterparty", "description", "note", "tagNames"]:
        if k not in form:
            e.append("返款页缺现成组件/字段锚点：" + k)
    for k in ["internal fun DateTimeRow(", "internal fun LedgerDatePicker("]:
        if k not in editor:
            e.append("记一笔组件 MUST 开放为 internal 供返款页复用：" + k)

    # ---- 3. 并列入口 + 摘要 ----
    for k in ["onPrizeReturn", '"中奖返款"', "prizeReturn:",
              "PrizeReturnSummary", "horizontalArrangement"]:
        if k not in page:
            e.append("详情页缺并列入口 / 返款摘要锚点：" + k)
    for k in ["PrizeReturnScreen(", "prizeReturnSummary", "vm.prizeReturnSummary("]:
        if k not in screen:
            e.append("DetailScreen 未接返款页：" + k)
    if "onSettle != null || onPrizeReturn != null" not in page:
        e.append("两个入口 MUST 并列渲染，MUST NOT 合并成同一个选择器")

    # ---- 4. 写路径：只新增一条、四列快照、定义清晰 ----
    m = repo.find("suspend fun recordPrizeReturn")
    if m < 0:
        e.append("Repository 缺 recordPrizeReturn")
    else:
        seg = repo[m:m + 3000]
        if "db.withTransaction" not in seg:
            e.append("写方法未包在 db.withTransaction 内")
        if "rebuildAllBalancesInternal()" not in seg:
            e.append("写方法末尾未重算余额")
        if "recordDao.insert(" not in seg or seg.count("recordDao.insert(") != 1:
            e.append("写方法 MUST 恰好插入一条流水")
        if seg.count("RecordEntity(") != 1 or "RecordType.SETTLEMENT" in seg:
            e.append("写方法 MUST 只构造一个 INCOME 实体，MUST NOT 生成 SETTLEMENT / 第二条支出")
        if "RecordType.EXPENSE" not in seg:
            e.append("写方法 MUST 校验原支出是 EXPENSE")
        if "linkedRecordId" in seg:
            e.append("返款 INCOME MUST NOT 复用 linkedRecordId（SETTLEMENT 专用）")
        if "excludeFromStats" in seg:
            e.append("写方法 MUST NOT 改动成本支出的排除标记")
        if "require(incomeCents >= costCents)" in seg:
            e.append("写方法 MUST NOT 拒绝到账 < 成本")
        for k in ["costCents = original.amountCents", "RecordLinkRegistry.PRIZE_RETURN",
                  "costCategoryId = original.categoryId",
                  "costRootCategoryId = original.rootCategoryId",
                  "prizeReturnFor(originalId)", "bindTags(id, tagNames)"]:
            if k not in seg:
                e.append("写方法缺四列快照 / 唯一性 / 标签锚点：" + k)
    if "insertNetIncomeWithCost" in repo:
        e.append("旧双录写方法 MUST 删除")
    if "prizeReturnFor(" not in dao:
        e.append("RecordDao 缺 prizeReturnFor 唯一性查询")

    # ---- 5. 统计：deduction 单一量，成本不再减两次 ----
    for k in ["object CostNet", "fun deduction(", "fun incomeDisplay(",
              "fun expenseDisplay(", "fun expensePoint(", "minOf("]:
        if k not in net:
            e.append("CostNet 缺结构锚点：" + k)
    if "fun balance(" in net:
        e.append("CostNet.balance MUST 删除（成本已在毛支出里，MUST NOT 再减）")
    for label, text in [("DetailViewModel", dvm), ("StatsViewModel", svm)]:
        if "CostNet.balance(" in text:
            e.append(label + " 仍在结余里减成本（重复扣）")
        if "CostNet.expenseDisplay(" not in text or "CostNet.incomeDisplay(" not in text:
            e.append(label + " 未走 deduction 展示出口")
    if "merge(settleRoot, costRoot)" not in svm:
        e.append("分类切片 MUST 把成本抵扣并入退款抵扣表，避免重复计")
    if "CostNet.expensePoint(" not in svm:
        e.append("趋势点位 MUST 用不钳制的 expensePoint，跨月累计才等于到账减成本")

    # ---- 6. 零改表 + 幂等修复 ----
    if "onOpen(db: SupportSQLiteDatabase)" not in seed or \
       "UPDATE records SET excludeFromStats = 0" not in seed:
        e.append("SeedCallback 缺第 150 批幂等修复")
    # 第 198 批：costRecordId 收编进关联表，其余三列仍是返款净额快照。
    cols = ["costCents", "costCategoryId", "costRootCategoryId"]
    for label, text in [("RecordEntity", ent), ("BackupPayload", dto),
                        ("LedgerMappers", mappers)]:
        for c in cols:
            if c not in text:
                e.append("%s 本批零改表，四列 MUST 保留：%s" % (label, c))
    # 全量 CSV 用稳定键列名，与实体字段名不同（MUST NOT 写回数据库 id）
    for c in ["costCents", "costCategoryKey", "costRootKey", "LINK_GROUPS"]:
        if c not in codec:
            e.append("FullCsvCodec 本批零改表，CSV 四列 MUST 保留：" + c)
    if not any(v in src("data/local/AppDatabase.kt") for v in ["version = 14,", "version = 15,", "version = 16,", "version = 17,", "version = 18,", "version = 19,", "version = 20,", "version = 21,", "version = 22,", "version = 23,"]):
        e.append("DB version MUST 为 14 / 15 / 16 / 17 / 17（第 163 批返红包改表后兼容）")

    # ---- 7. 关于页文案 ----
    if '"中奖返款怎么记" to' not in facts or "没中奖就结束" not in facts:
        e.append("AppFacts MUST 改为新流程举例")
    if '"本金回收怎么记" to' in facts:
        e.append("AppFacts 旧双录文案 MUST 清除")

    # ---- 8. 单测 / 版本 / 双 workflow / 主 spec ----
    test = BASE / "app/src/test/java/com/zwz/offlineledger/engine/CostNetTest.kt"
    if not test.is_file() or "no win is a plain expense" not in test.read_text(encoding="utf-8"):
        e.append("CostNetTest 缺「没中奖是普通支出」回归场景")
    csv_test = BASE / "app/src/test/java/com/zwz/offlineledger/backup/csv/FullCsvPlannerTest.kt"
    if not csv_test.is_file() or "prize return four columns survive" not in csv_test.read_text(encoding="utf-8"):
        e.append("缺全量 CSV 四列往返回归单测")
    if not gradle_matches():
        e.append("gradle 版本号与 version_contract 不一致")
    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        t = (BASE / wf).read_text(encoding="utf-8")
        if "check_prize_return.py" not in t:
            e.append("workflow 未挂本脚本：" + wf)
        if "check_cost_recovery.py" in t:
            e.append("workflow 仍挂被推翻的旧脚本：" + wf)
    for mod in ["ledger-transactions", "money-precision", "category-stats",
                "reporting-ui", "backup-restore", "build-and-ci"]:
        p = BASE / ("openspec/specs/" + mod + "/spec.md")
        if not p.is_file() or "第 150 批" not in p.read_text(encoding="utf-8"):
            e.append("主 spec 缺第 150 批留痕：" + mod)

    if e:
        print("check_prize_return: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_prize_return: PASS（并列入口 / 现成组件 / 只新增一条 / "
          "deduction 不重复计 / 零改表 / 双 workflow）")
    return 0

if __name__ == "__main__":
    sys.exit(main())
