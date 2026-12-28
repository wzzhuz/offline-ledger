#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 186 批：投资类交易与形态账户静态契约。

正面锁：INVESTMENT / principalCents / settlementTail4 / 两处余额算法等价锚点 /
        独立损益聚合 / 展示层单一真相 / 双证据识别 / 双 workflow 挂载 / 版本单一真相。
反面锁：第二套统计 SQL / gain 落列 / 用 cardLast4 做投资行识别 /
        银行一笔拆两笔 / 注册 Migration / 破坏性迁移 / 改 StatRules 常量。
"""
import re
import sys
from pathlib import Path
from version_contract import gradle_matches

BASE = Path(__file__).resolve().parents[1]
M = BASE / "app/src/main/java/com/zwz/offlineledger"


def C(p):
    q = BASE / p
    return q.read_text(encoding="utf-8") if q.is_file() else ""


def main():
    e = []
    main_rel = "app/src/main/java/com/zwz/offlineledger/"
    types = C(main_rel + "data/model/LedgerTypes.kt")
    rec = C(main_rel + "data/local/entity/RecordEntity.kt")
    trash = C(main_rel + "data/local/entity/TrashEntryEntity.kt")
    acc = C(main_rel + "data/local/entity/AccountEntity.kt")
    db = C(main_rel + "data/local/AppDatabase.kt")
    mig = C(main_rel + "data/local/Migrations.kt")
    engine = C(main_rel + "engine/LedgerEngine.kt")
    gain = C(main_rel + "engine/InvestmentGain.kt")
    dao = C(main_rel + "data/local/dao/RecordDao.kt")
    rules = C(main_rel + "engine/StatRules.kt")
    dto = C(main_rel + "backup/dto/BackupPayload.kt")
    env = C(main_rel + "backup/dto/BackupEnvelope.kt")
    mappers = C(main_rel + "data/local/LedgerMappers.kt")
    csv = C(main_rel + "backup/csv/FullCsvCodec.kt")

    # ---- 正面：三处字段 + 互链列 / DB 19 ----
    for k, t, label in [
        ("INVESTMENT", types, "RecordType"),
        ('@ColumnInfo(name = "principalCents")', rec, "RecordEntity"),
        ('@ColumnInfo(name = "principalCents")', trash, "TrashEntryEntity"),
        ('@ColumnInfo(name = "settlementTail4")', acc, "AccountEntity"),
    ]:
        if k not in t:
            e.append("%s 缺 %s" % (label, k))
    if not any(v in db for v in ["version = 18,", "version = 19,", "version = 20,",
                                 "version = 21,", "version = 22,", "version = 23,"]):
        e.append("AppDatabase.version MUST 为 18 / 19 / 20 / 21 / 22 / 23")
    if "emptyArray()" not in mig:
        e.append("稳定版前 Migrations.ALL MUST 仍为空")
    if "fallbackToDestructiveMigration(" in db + mig:
        e.append("MUST NOT 注册破坏性迁移")

    # ---- 正面：两处余额算法等价锚点 ----
    for k in ["RecordType.INVESTMENT", "principalCents ?: r.amountCents"]:
        if k not in engine:
            e.append("LedgerEngine.deltasFrom 缺 INVESTMENT 等价锚点：" + k)
    if "type = 'INVESTMENT'" not in dao or "COALESCE(principalCents, amountCents)" not in dao:
        e.append("RecordDao.aggregateAccountDeltas 缺 INVESTMENT 分支")
    if 'SELECT yearMonth, currencyCode' not in dao or 'investmentGainByMonth' not in dao:
        e.append("缺独立只读损益聚合出口")
    if "type IN ('EXPENSE', 'INCOME') AND excludeFromStats = 0" not in rules:
        e.append("StatRules.SQL_STAT_RELEVANT 被改动（唯一口径铁律）")
    if "SQL_STAT_RELEVANT" in dao.split("investmentGainByMonth")[0][-800:] and \
       "INVESTMENT" in rules:
        e.append("INVESTMENT MUST NOT 混入 StatRules 唯一口径")

    # ---- 正面：展示层单一真相，gain 只派生 ----
    for k in ["object InvestmentGain", "fun incomeDisplay", "fun expenseDisplay",
              "fun of(r: LedgerRecord)"]:
        if k not in gain:
            e.append("InvestmentGain 缺展示层单一真相出口：" + k)
    if "gainCents" in rec or "gainCents" in dto:
        e.append("gainCents MUST NOT 落库列（只派生不落库）")

    # ---- 正面：备份 / CSV 往返 ----
    for k, t, label in [
        ("val principalCents: Long? = null", dto, "BackupRecord"),
        ("val settlementTail4: String? = null", dto, "BackupAccount"),
        ("principalCents = principalCents", mappers, "LedgerMappers"),
        ("settlementTail4 = settlementTail4", mappers, "LedgerMappers"),
        ('"principalCents"', csv, "FullCsvCodec.records 表头"),
        ('"settlementTail4"', csv, "FullCsvCodec.accounts 表头"),
    ]:
        if k not in t:
            e.append("%s 缺：" % label + k)
    if mappers.count("principalCents = principalCents") < 4:
        e.append("LedgerMappers MUST 双向映射 principalCents（含 trash 往返）")
    if not any(v in env for v in ["const val CURRENT: Int = 15",
                                  "const val CURRENT: Int = 16",
                                  "const val CURRENT: Int = 17"]):
        e.append("BackupSchema.CURRENT MUST 升 14")
    if "const val MIN_SUPPORTED: Int = 1" not in env:
        e.append("MIN_SUPPORTED MUST 仍为 1")

    # ---- 反面：拆两笔 / 结算卡误配 / 别名表映射 ----
    repo = C(main_rel + "data/repository/LedgerRepository.kt")
    if "中行导入只支持 EXPENSE / INCOME / INVESTMENT" not in repo:
        e.append("importBocStatement MUST 放宽到 INVESTMENT")
    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_investment.py" not in C(wf):
            e.append("未挂双 workflow：" + wf)

    # ---- 正面：双证据识别 / 整屏同源 / 预览 ----
    hints = C(main_rel + "backup/csv/BocInvestmentHints.kt")
    codec = C(main_rel + "backup/csv/BocStatementCodec.kt")
    svm = C(main_rel + "ui/settings/SettingsViewModel.kt")
    pages = C(main_rel + "ui/settings/SettingsPages.kt")
    statvm = C(main_rel + "ui/stats/StatsViewModel.kt")
    stats = C(main_rel + "ui/stats/StatsScreen.kt")
    for k in ["object BocInvestmentHints", "settlementTail4", "KEYWORDS",
              "manualRowIndexes"]:
        if k not in hints:
            e.append("双证据识别缺锚点：" + k)
    if "fun deltaCentsForInvestment" not in codec:
        e.append("缺 Δ_R 单一出口 deltaCentsForInvestment")
    # KDoc 里说明「cardLast4 是证券号码、不能拿来认结算卡」属留痕文字，
    # MUST 先剥注释再判断，否则自己把自己判失败（第 155 / 167 批同款教训）。
    hint_code = "\n".join(
        l for l in hints.splitlines()
        if not l.lstrip().startswith("*") and not l.lstrip().startswith("//")
    )
    # 第 193 批：configSummary 只是**展示**卡号后四位以区分同名卡，不是识别；
    # 反面锁只管识别逻辑，MUST 剥掉该函数体再判断，否则自己把自己判失败。
    _lines = hint_code.splitlines()
    _out, _skip = [], False
    for _l in _lines:
        if "fun configSummary(" in _l:
            _skip = True
            continue
        if _skip and (_l.startswith("    fun ") or _l.startswith("    /**")):
            _skip = False
        if not _skip:
            _out.append(_l)
    if "cardLast4" in "\n".join(_out):
        e.append("MUST NOT 用 cardLast4 做投资行识别")
    for k in ["BocInvestmentHints.scan", "investmentAccountIds", "investmentBuyIndexes",
              "setBocInvestmentEnabled"]:
        if k not in svm:
            e.append("中行预览缺投资行接线：" + k)
    for k in ["investmentSummary", "setBocInvestmentEnabled(false)"]:
        if k not in pages:
            e.append("预览 UI 缺投资汇总 / 取消入口：" + k)
    for k in ["includeInvestmentGain", "setIncludeInvestmentGain", "gainCents",
              "InvestmentGain.incomeDisplay", "InvestmentGain.expenseDisplay"]:
        if k not in statvm:
            e.append("统计整屏同源缺锚点：" + k)
    for k in ["含投资损益", "setIncludeInvestmentGain", "investmentGainCents"]:
        if k not in stats:
            e.append("统计页缺开关 / 标注 / 损益卡：" + k)
    # 记一笔「投资」与账户编辑结算尾号入口
    editor = C(main_rel + "ui/record/RecordEditorViewModel.kt")
    dialog = C(main_rel + "ui/record/RecordEditorDialog.kt")
    assets = C(main_rel + "ui/assets/AssetsScreen.kt")
    avm = C(main_rel + "ui/assets/AssetsViewModel.kt")
    merge = C(main_rel + "core/record/EditorEntityMerge.kt")
    for k in ["private fun derive(s: EditorState)", "settleInvestment",
              "setSettleInvestment", "investmentPrincipalCents"]:
        if k not in editor:
            e.append("记一笔缺本金推导接线：" + k)
    if "principalExpr" in editor:
        e.append("MUST NOT 再留手填本金框（第 188 批改为系统推导）")
    if '"投资" to RecordType.INVESTMENT' not in dialog:
        e.append("TypeTabs 缺「投资」入口")
    for k in ["金额＝银行实际扣款 / 到账金额（照银行流水抄）", "到期 / 清仓结算",
              "已实现损益 ", "state.type == RecordType.INVESTMENT) {",
              "investment = state.type == RecordType.INVESTMENT"]:
        if k not in dialog:
            e.append("投资态 UI 缺锚点：" + k)
    for k in ["investmentLot", "简化年化", "累计投入", "已实现收益"]:
        if k not in C(main_rel + "ui/detail/RecordDetailPage.kt"):
            e.append("详情页缺投资组卡展示：" + k)
    for k in ["suggestLinks", "BocInvestmentLinkScan"]:
        if k not in C(main_rel + "backup/csv/BocInvestmentHints.kt"):
            e.append("缺定期互链候选：" + k)
    for k in ["investmentLinkAccepted", "setBocInvestmentLinkAccepted"]:
        if k not in svm:
            e.append("导入预览缺关联建议人工确认：" + k)
    # 第 189 批：账户级识别词 + 两级预览页。
    for k in ["DEFAULT_WORDS", "investmentMatchWords", "fun words(", "fun configSummary("]:
        if k not in C(main_rel + "backup/csv/BocInvestmentHints.kt"):
            e.append("缺账户级识别词能力：" + k)
    # 第 194 批：编辑页 MUST 说清两个尾号字段的用途，避免以为只填卡号后四位。
    assets_text = C(main_rel + "ui/assets/AssetsScreen.kt")
    hints_text = C(main_rel + "backup/csv/BocInvestmentHints.kt")
    for k in ["中行流水对方卡号尾 4（识别用，多个逗号分隔）",
              "中行流水识别不读它", "定期一本通填自己的虚拟卡号尾 4",
              "上下两栏填同一个数字", "建好后请到"]:
        if k not in assets_text:
            e.append("编辑页缺两字段用途说明：" + k)
    if "中行流水对方卡号尾4" not in hints_text:
        e.append("识别配置提示应统一为「中行流水对方卡号尾4」")
    # 第 191 批：目标账户 MUST 走统一选择器，MUST NOT 自建账户下拉。
    boc_ui = C(main_rel + "ui/settings/BocImportScreens.kt")
    for k in ["AccountSelectDialog", "accountBaseLabel", "accountSecondaryLabel",
              "showAccountPicker", "选择导入目标账户"]:
        if k not in boc_ui:
            e.append("中行导入目标账户缺统一选择器锚点：" + k)
    if "DropdownMenu(expanded = accountMenu" in boc_ui:
        e.append("中行导入目标账户 MUST NOT 自建 DropdownMenu")
    if "目标账户：" not in boc_ui:
        e.append("逐行预览页缺目标账户尾号展示")
    # 第 192 批：选完文件 MUST 从入口页让位到预览页，MUST NOT 被 bocEntry 挡住。
    svm_text = C(main_rel + "ui/settings/SettingsViewModel.kt")
    i = svm_text.find("boc = BocImportPlan(")
    if i < 0 or "bocEntry = false" not in svm_text[max(0, i - 240):i]:
        e.append("中行导入造 plan 时 MUST 同一次 update 关掉 bocEntry，否则预览页被挡")
    j = svm_text.find("fun cancelBocImport()")
    if j < 0 or "bocEntry = true" not in svm_text[j:j + 260]:
        e.append("预览页返回 MUST 回到入口页（bocEntry = true）")
    for k in ["正在解析中行流水", "state.error.isNotBlank()", "enabled = !state.busy"]:
        if k not in boc_ui:
            e.append("入口页缺解析错误 / 忙态反馈：" + k)
    # 第 195 批：账户级成本池取代逐笔配对 / 导入当下推算本金。
    pool = C(main_rel + "core/InvestmentPool.kt")
    for k in ["object InvestmentPool", "fun recompute(", "endingPoolCents",
              "尚未导入", "DEFAULT_MAX_CUMULATIVE_RATE"]:
        if k not in pool:
            e.append("缺账户级成本池重算锚点：" + k)
    pool_test = C("app/src/test/java/com/zwz/offlineledger/core/InvestmentPoolTest.kt")
    # 第 196 批：旧错误本金不得经人工结算通道复活；自动判定不得写出负收益。
    if "finalSettlement = e.id in forcedSettlementIds || explicit" in repo:
        e.append("重算 MUST NOT 读旧 principalCents 做人工结算判定")
    if "e.id in forcedSettlementIds\n" not in repo and "e.id in forcedSettlementIds)" not in repo:
        e.append("重算缺 forced 集合接线")
    for k in ["自动判定 MUST NOT 写出负收益", "疑似亏损清算或买入行未导全"]:
        if k not in pool:
            e.append("成本池缺负收益硬保护：" + k)
    if "疑似亏损清算按无损益并给警告" not in pool_test:
        e.append("成本池单测缺负收益保护场景")
    for k in ["取回笔数大于买入笔数", "年份倒序中间态", "最终结算覆盖"]:
        if k not in pool_test:
            e.append("成本池单测缺场景：" + k)
    for k in ["investmentRowsForPool", "updatePrincipalCents"]:
        if k not in C(main_rel + "data/local/dao/RecordDao.kt"):
            e.append("DAO 缺成本池重算读写：" + k)
    for k in ["recomputeInvestmentPrincipalsInternal", "rebuildInvestmentPrincipals",
              "forcedSettlementIds", "investmentFinalSettlementIndexes"]:
        if k not in repo:
            e.append("Repository 缺成本池重算接线：" + k)
    # 反面锁：导入当下 MUST NOT 再取投资账户当前余额推算本金。
    hints_code_now = C(main_rel + "backup/csv/BocInvestmentHints.kt")
    if "principals[i] = if (buy) amount else a.balanceCents" in hints_code_now:
        e.append("MUST NOT 用投资账户当前余额推算到期行本金")
    if "linkScan.principals.toMutableMap()" in svm_text:
        e.append("本金 MUST NOT 来自互链建议")
    for k in ["poolSummary", "poolRowPrincipals", "finalSettlement",
              "recomputeInvestmentPrincipals"]:
        if k not in svm_text:
            e.append("设置页缺成本池预测卡 / 结算覆盖 / 手动重算：" + k)
    for k in ["投资成本池", "推演：", "结算判定：自动", "重算投资本金"]:
        if k not in boc_ui and k not in C(main_rel + "ui/settings/SettingsPages.kt"):
            e.append("预览 / 设置页缺成本池 UI 锚点：" + k)
    # 第 193 批：两个尾号字段、单列布局、待确认清单、逐行状态提示。
    hints_text = C(main_rel + "backup/csv/BocInvestmentHints.kt")
    for k in ["中行流水对方卡号尾4", "卡号后四位", "未填（识别用）"]:
        if k not in hints_text:
            e.append("识别配置提示 MUST 区分两个尾号字段：" + k)
    for k in ["ManualConfirmList", "item(key = \"boc-summary\")",
              "已自动识别为投资", "待人工确认", "当前状态："]:
        if k not in boc_ui:
            e.append("预览页缺单列布局 / 待确认清单 / 状态提示锚点：" + k)
    # 入口页的 verticalScroll 合法；只锁预览页区段。
    _pi = boc_ui.find("fun BocImportPreviewScreen(")
    if _pi >= 0 and "verticalScroll(rememberScrollState())" in boc_ui[_pi:]:
        e.append("预览页 MUST NOT 叠无 weight 的汇总滚动区（会挤掉逐行列表）")
    if "overrides.keys.forEach { remove(it) }" not in svm_text:
        e.append("待确认清单 MUST 跟随逐行覆盖移除已处理行")
    for k in ["BocImportEntryScreen", "BocImportPreviewScreen", "openBocEntry",
              "setBocTargetAccount", "setBocOnlyTail4", "setBocRowOverride",
              "manualReasons", "BocRowOverride"]:
        if k not in svm and k not in C(main_rel + "ui/settings/BocImportScreens.kt"):
            e.append("缺两级预览 / 逐行改锚点：" + k)
    for k in ["investmentMatchWords", "linkGroups"]:
        if k not in C(main_rel + "backup/dto/BackupPayload.kt") and \
           k not in C(main_rel + "backup/csv/FullCsvCodec.kt") and \
           k not in repo:
            e.append("备份 / CSV / 写库缺新列：" + k)
    for k in ["BackupLinkGroup", "BackupLinkMember", "LINK_GROUPS", "LINK_MEMBERS"]:
        if k not in C(main_rel + "backup/dto/BackupPayload.kt") and \
           k not in C(main_rel + "backup/csv/FullCsvCodec.kt"):
            e.append("备份 / CSV 缺统一关联层：" + k)
    for k in ["settlementTail4", "中行流水对方卡号尾 4"]:
        if k not in assets:
            e.append("账户编辑页缺 settlementTail4 维护入口：" + k)
    if "settlementTail4" not in avm or "principalCents" not in merge:
        e.append("落库 / 合并出口缺新列")


    # ---- 正面：第 187 批 歧义消除 / 历史转账改投资 / 关于页案例 ----
    editor = C(main_rel + "ui/record/RecordEditorViewModel.kt")
    dialog = C(main_rel + "ui/record/RecordEditorDialog.kt")
    facts = C(main_rel + "core/AppFacts.kt")
    for k in ["settleInvestment = false",
              "editingOriginalFromInvestment", "投资双方币种必须一致",
              "RecordType.INVESTMENT) null"]:
        if k not in editor:
            e.append("历史转账改投资缺接线：" + k)
    # 第 205 批：本金唯一真相是成本池重算，编辑器 MUST NOT 再拦有收益的取回行。
    if "转回金额需在 0 与当前投入本金之间" in editor:
        e.append("编辑器 MUST NOT 再用 amount > before 拦取回行（有收益本就是自动结算）")
    for k in ["rebuildInvestmentPrincipals(forced)", "originalWasInvestment",
              "DataRefreshBus.notifyChanged()"]:
        if k not in editor:
            e.append("编辑保存缺成本池重算接线：" + k)
    for k in ["金额必须大于 0", "归零结算", "principalCents = principalCents"]:
        if k not in editor:
            e.append("save 缺 0 金额 / 本金落库锚点：" + k)
    for k in ["定期一本通怎么记", "股票清仓怎么记", "历史转账改成投资",
              "借款与还款怎么记"]:
        if k not in facts:
            e.append("关于页缺投资案例：" + k)

    if not gradle_matches():
        e.append("gradle 与 version_contract 版本号不一致")

    if e:
        print("check_investment: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_investment: PASS（INVESTMENT / 两列 / DB18 / 两处等价 / 独立聚合 / "
          "展示层单一真相 / 备份 CSV 往返 / 双 workflow）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
