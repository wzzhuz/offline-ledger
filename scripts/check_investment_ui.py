#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第201批：投资展示语义 / 账户品种分流 / 详情页分块 / 关联入口修复静态契约。"""
import os, sys
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MAIN = "app/src/main/java/com/zwz/offlineledger/"
def C(rel):
    p = os.path.join(ROOT, rel)
    return open(p, encoding="utf-8").read() if os.path.isfile(p) else ""

def main():
    e = []
    disp = C(MAIN + "ui/components/InvestmentDisplay.kt")
    dao = C(MAIN + "data/local/dao/RecordDao.kt")
    page = C(MAIN + "ui/detail/RecordDetailPage.kt")
    host = C(MAIN + "ui/detail/RecordDetailHost.kt")
    math = C(MAIN + "core/record/InvestmentLotMath.kt")
    acc = C(MAIN + "ui/assets/AccountDetailScreen.kt")
    assets = C(MAIN + "ui/assets/AssetsScreen.kt")
    entity = C(MAIN + "data/local/entity/AccountEntity.kt")
    dto = C(MAIN + "backup/dto/BackupPayload.kt")
    codec = C(MAIN + "backup/csv/FullCsvCodec.kt")
    reg = C(MAIN + "core/account/InvestmentKindRegistry.kt")
    editor = C(MAIN + "ui/record/RecordEditorDialog.kt")
    evm = C(MAIN + "ui/record/RecordEditorViewModel.kt")

    # 第 204 批：投资态账户选择器 MUST 与转账态同款按 target 两侧分流。
    # 旧 else -> onTo 会让取回行点「转出账户」写入转入侧，表现为选了没反应。
    for k in ["val targetSide = type == RecordType.TRANSFER || type == RecordType.INVESTMENT",
              "targetSide -> if (target == 0) fromId else toId",
              "targetSide && lockTarget && target == 0 -> \"选择转出账户\"",
              "targetSide && target == 0 -> onFrom(id)",
              "lockTarget = state.type == RecordType.TRANSFER ||\n                state.type == RecordType.INVESTMENT",
              "请先指定投资账户"]:
        if k not in editor: e.append("投资态账户选择器缺第 204 批锚点：" + k)
    if "type == RecordType.TRANSFER && target == 0 -> onFrom(id)" in editor:
        e.append("账户选择器 MUST NOT 再按 TRANSFER 单独分流（投资态会落 else）")
    if "投资行必须恰有一侧是投资理财账户" not in evm:
        e.append("保存缺投资账户方向硬拦截")

    # 1 方向色 / CLOSED 态
    for k in ["fun accent(dir: Int", 'lotStatus == "CLOSED"', "INVEST_IN", "INVEST_OUT",
              "INVEST_CLOSED", "fun closedBadge("]:
        if k not in disp: e.append("投资展示唯一出口缺三态色锚点：" + k)
    if "LedgerColors.ExpenseRed" in disp or "LedgerColors.IncomeGreen" in disp:
        e.append("投资色 MUST NOT 借收支红绿（配色反转会误导）")
    for f in ["ui/components/RecordRowCard.kt", "ui/components/RecordListRowCard.kt"]:
        t = C(MAIN + f)
        if "InvestmentDisplay.accent(invDir, row.lotStatus)" not in t:
            e.append(f + " 缺三态色接线")
        if "InvestmentDisplay.closedBadge(row.lotStatus)" not in t:
            e.append(f + " 缺已结清徽标")
    if dao.count("AS lotStatus") < 5:
        e.append("RecordDao 缺 5 处 lotStatus 只读派生列")
    if "val lotStatus: String? = null" not in dao:
        e.append("RecordRow 缺 lotStatus 投影")

    # 2 账户品种分流
    for k in ["investmentKind", "DEPOSIT", "SECURITY"]:
        if k not in entity: e.append("AccountEntity 缺投资品种列")
    if "investmentKind" not in dto or '"investmentKind"' not in codec:
        e.append("备份 / CSV 缺 investmentKind 往返")
    if "投资账户品种" not in assets:
        e.append("账户表单缺品种选择")
    if "val isDeposit" not in acc or "定期关联组" not in acc:
        e.append("账户详情缺品种分流 / 定期区块")
    if "InvestmentAnalysisSection(accountId = accountId" not in acc:
        e.append("证券账户分析区块入口丢失")

    # 3 详情页三区块 / 只读派生标注
    for k in ["关联与收益", "只读派生 · 不参与余额与统计", "ListDivider(strong = true)",
              "这笔定期 · 关联组", "简化年化"]:
        if k not in page: e.append("详情页缺分块 / 组卡锚点：" + k)
    # 4 关联按钮与收益总结 MUST NOT 插在基础信息中间：区块标题必须晚于「交易对方」。
    if page.find("关联与收益") < page.find('if (row.counterparty.isNotBlank())'):
        e.append("关联与收益区块 MUST 在流水基础信息之后")
    if "点开取回 #" in page:
        e.append("详情页 MUST NOT 再出现裸「点开取回 #id」")
    if "对应买入 " not in page or "InvestmentLotBuyRow" not in math:
        e.append("组卡缺对应买入明细")
    if "撤销完全取回" not in page:
        e.append("缺撤销完全取回入口")
    if "onToggleLotClose" not in page or "onToggleLotClose" not in host:
        e.append("toggle 回调接线缺失")

    # 4b 返回层级修复
    i = host.find("onToggleLotClose =")
    if i < 0 or "detailRevision++" not in host[i:i+400]:
        e.append("toggle MUST 同款 detailRevision++（否则连点叠加返回层级）")
    if "relatedStack.lastOrNull()?.id != current.id" not in host:
        e.append("关联跳转 MUST 压栈去重")
    if "BackHandler(enabled = true)" not in host:
        e.append("详情页宿主缺单一返回处理")

    # 第 203 批：品种注册表 / 表单规格驱动 / 专项设置折叠 / 卡种收敛
    for k in ["DEPOSIT", "SECURITY", "MONEY_FUND", "WEALTH", "OTHER",
              "CUSTOM_PREFIX", "fun specOf(", "fun options(",
              "data class AccountFormSpec", "fun of(type: AccountType"]:
        if k not in reg: e.append("投资品种注册表缺锚点：" + k)
    if "未指定（不显示专项）" not in reg:
        e.append("null 兜底 MUST 为不显示专项")
    if "if (isInvestment && !isDeposit)" in acc:
        e.append("账户详情 MUST NOT 再用「非定期即证券」兜底（零钱通会误挂股票分析）")
    for k in ["kindSpec?.showsSecurityAnalysis == true", "kindSpec?.showsDepositLots == true"]:
        if k not in acc: e.append("账户详情缺注册表分流：" + k)
    for k in ["AccountFormSpec.of(type, investmentKind)", 'AssetFormSectionTitle("专项设置")',
              "中行流水识别", "showSpecial", "if (formSpec.showBankRecognition)",
              "if (formSpec.showCardKind)", "if (formSpec.showBilling)",
              "InvestmentKindRegistry\n                                    .options(investmentKind)",
              "cardKind.takeIf { formSpec.showCardKind }", "+ 自定义品种"]:
        if k not in assets: e.append("账户表单缺第 203 批配置驱动锚点：" + k)
    if '"未指定（按证券）"' in assets:
        e.append("表单 MUST NOT 再出现「未指定（按证券）」旧兜底")
    spec_test = C("app/src/test/java/com/zwz/offlineledger/core/account/InvestmentKindRegistryTest.kt")
    if spec_test.count("@Test") < 6:
        e.append("品种注册表 / 表单规格单测不足 6 项")

    # 双 workflow 挂载
    for w in ["build.yml", "release.yml"]:
        if "check_investment_ui.py" not in C(".github/workflows/" + w):
            e.append("check_investment_ui.py MUST 挂 " + w)
    if e:
        print("check_investment_ui: FAIL")
        for x in e: print("  - " + x)
        return 1
    print("check_investment_ui: PASS（三态色 / 品种分流 / 三区块 / 撤销 / 返回层级 / 双 workflow）")
    return 0
if __name__ == "__main__": sys.exit(main())
