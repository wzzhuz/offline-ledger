#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 141 批：归档状态守护。

防的是「归档完又悄悄冒出活跃 change」「脚本路径改漏」「主 spec 重复标题」
这三类回归。历史批次号子串由各业务脚本自己守，这里不重复。
"""
import os, re, sys, glob
from pathlib import Path

BASE = Path(__file__).resolve().parents[1]
CH = BASE / "openspec/changes"
DATE = "2026-12-04"
ARCHIVED_20261205 = ["add-net-income-with-cost", "add-prize-return-from-detail",
                     "refine-about-page-sections"]
ARCHIVED_20261206 = ["extend-icon-import-formats", "reuse-custom-icon-refs",
                     "add-screenshot-ocr-draft"]
ARCHIVED_20261207 = ["allow-settlement-time-pick", "add-wallet-priority-offset",
                     "add-share-income-expense-switch",
                     "add-gift-rebate-from-detail",
                     "align-drill-sheet-skip-partially-expanded",
                     "open-record-detail-from-stats",
                     "stats-category-drill-as-page"]
NAMES = ["add-discount-and-fee", "add-preset-category-sync", "add-record-tags",
         "complete-backup-payload", "detail-filter-and-transfer-edit",
         "detail-scope-and-record-page", "ff3-description-field",
         "fix-auto-snapshot-schedule", "polish-settings-tag-ia",
         "record-category-picker-and-root-select",
         "refine-balance-adjustment-records", "refine-category-entry-in-record",
         "refine-firefly-mapping", "refine-stats-page-ia",
         "refine-tag-filter-chips", "restructure-preset-categories",
         "text-intake-diagnosis"]


def main():
    e = []

    # ---- 1. 归档后只允许「当期新建」的活跃 change（第 142 批翻转） ----
    # 第 141 批归档完成那一刻活跃必须为 0；但此后新开批次当然要新建活跃 change，
    # 把「0」写成永久断言会把正常开发流程判成回归（第 141 批 design 登记的
    # 「活跃期 vs 归档期语义相反」教训）。守护改为：只允许白名单当期批次，
    # 且四件套齐全；历史 17 个 change 回流一律报错。
    # 第 145 批 stats-period-picker；第 147 批 refund-settlement-detail；
    # 第 148 批 unify-settlement-net-display；
    # 第 149/150/151 批三个 change 已于 2026-12-05 归档，白名单移除；
    # 第 152/153 批两个 change 已于 2026-12-06 归档，白名单移除；
    # 第 154/155/156 批 add-screenshot-ocr-draft 亦已归档（真机验证后主线封存）。
    # 第 157/158/161 批三批已于 2026-12-07 归档，白名单移除。
    # 第 163/164 / 165 / 166 / 167 批均已于 2026-12-07 归档，白名单移除；
    # 第 168 批仍进行中；第 169 批 add-account-initial-balance-date
    # 已于 2026-12-10 归档（4 份 delta 合并回 specs，DB 17 生效）。
    # 第 170 批 add-boc-statement-import 为当期新建。
    # 第 172 批 add-billing-amount-breakdown 为当期新建（账单周期金额构成分解与差额归因，零改表）。
    # 第 173 批 add-billing-period-export 为当期新建（按账单周期查看导出本期核对 CSV，零改表）。
    # 第 174 批 add-billing-net-summary 为当期新建（诊断卡表格化 + 本期消费净额简化口径，零改表）。
    # 第 175 批 add-recent-counterparty-candidates 为当期新建（收款方候选最近使用倒序 + 可隐藏，零改表）。
    # 第 176 批 polish-import-result-feedback 为当期新建（结果反馈收口，零改表）。
    # 第 186 批 add-investment-transactions 为当期新建（投资类交易与形态账户，DB 18 改表）。
    # 第 198 批 unify-record-links 为当期新建（统一记录关联层，DB 21 改表）。
    # 第 199 批 add-investment-analysis 为当期新建（投资分析层，DB 22 改表）。
    # 工具包批次 add-boc-pdf-toolkit-batch 为当期新建
    # （中行 PDF 工具包与说明入库 + 全自动批量流水线，零改表、不发版）。
    # 脱敏批次 add-bank-statement-desensitizer 为当期新建
    # （银行流水脱敏前置 + 多银行列角色抽象，零改表、不发版）。
    # 第 200 批 polish-multiline-fields-and-assets-menu 为当期新建
    # （资产页新增入口收 ⋮ + 备注/描述多行输入与字符计数，零改表）。
    CURRENT_ACTIVE = {
        "stats-period-picker": "第 145 批当期",
        "refund-settlement-detail": "第 147 批当期",
        "unify-settlement-net-display": "第 148 批当期",
        "unify-record-list-pages":
            "第 168 批当期（流水列表公共化 + 分页 + 账户/账单周期独立页，零改表）",
        "add-boc-statement-import":
            "第 170 批当期（中行流水导入与期初余额自动前移，零改表）",
        "add-billing-amount-breakdown":
            "第 172 批当期（账单周期金额构成分解与银行应还额差额归因，零改表）",
        "add-billing-period-export":
            "第 173 批当期（按账单周期查看导出本期核对 CSV，零改表）",
        "add-billing-net-summary":
            "第 174 批当期（诊断卡表格化 + 本期消费净额简化口径，零改表）",
        "add-recent-counterparty-candidates":
            "第 175 批当期（收款方候选最近使用倒序 + 可手工隐藏，零改表）",
        "polish-import-result-feedback":
            "第 176 批当期（设置页操作结果统一对话框，零改表）",
        "fix-boc-import-duplicate-direction":
            "第 178 批当期（中行导入判重只认流水号 + 疑似匹配同方向，零改表）",
        "fix-boc-continuous-year-import":
            "第 179 批当期（连续导入多年份账户状态刷新，零改表）",
        "fix-detail-list-scroll-on-write":
            "第 180 批当期（明细写操作后刷新保持滚动位置，零改表）",
        "fix-boc-import-time-of-day":
            "第 181 批当期（中行导入写入真实交易时间，零改表）",
        "polish-settings-grouping-and-filter-sheet":
            "第 182 批当期（数据页分组线 + 筛选面板统一行壳，零改表）",
        "polish-filter-help-keyword-transfer-row":
            "第 183 批当期（时间说明归关于页 + 跨字段关键词 + 转账行双账户，零改表）",
        "polish-transfer-pair-row-detail-and-layout":
            "第 184 批当期（转账行双账户补齐明细 Tab + 账户独占一行，零改表）",
        "add-investment-transactions":
            "第 186 批当期（投资类交易与形态账户 + 含投资损益整屏切换，DB 18 改表）",
        "unify-record-links":
            "第 198 批当期（统一记录关联层 + 定期收益下钻，DB 21 改表）",
        "add-investment-analysis":
            "第 199 批当期（投资分析层：打结点 / 单股票 / 多口径年化 / 双线交叉验证，DB 22 改表）",
        "add-boc-pdf-toolkit-batch":
            "工具包批次当期（中行 PDF 工具包与说明入库 + 全自动批量流水线，零改表）",
        "add-bank-statement-desensitizer":
            "脱敏批次当期（银行流水脱敏前置 + 多银行列角色抽象，零改表）",
        "polish-multiline-fields-and-assets-menu":
            "第 200 批当期（资产页新增入口收 ⋮ + 备注/描述多行输入与字符计数，零改表）",
    }
    active = sorted([d.name for d in CH.iterdir()
                     if d.is_dir() and d.name != "archive"])
    for n in active:
        if n not in CURRENT_ACTIVE:
            e.append("非当期活跃 change 未归档：%s" % n)
            continue
        d = CH / n
        for f in ["proposal.md", "design.md", "tasks.md"]:
            if not (d / f).is_file():
                e.append("当期活跃 change 缺 %s：%s" % (f, n))
        if not (d / "specs").is_dir():
            e.append("当期活跃 change 缺 specs/：%s" % n)

    # ---- 2. 2026-12-04 归档的 17 个 change 四件套齐 ----
    for n in NAMES:
        d = CH / "archive" / (DATE + "-" + n)
        if not d.is_dir():
            e.append("缺归档目录：" + d.name)
            continue
        for f in ["proposal.md", "design.md", "tasks.md"]:
            if not (d / f).is_file():
                e.append("归档目录缺 %s：%s" % (f, d.name))
        if not (d / "specs").is_dir():
            e.append("归档目录缺 specs/：" + d.name)

    # ---- 2b. 第 150 批两个 change 归档目录四件套齐 ----
    for n in ARCHIVED_20261205:
        d = CH / "archive" / ("2026-12-05-" + n)
        if not d.is_dir():
            e.append("缺归档目录：" + d.name)
            continue
        for f in ["proposal.md", "design.md", "tasks.md"]:
            if not (d / f).is_file():
                e.append("归档目录缺 %s：%s" % (f, d.name))
        if not (d / "specs").is_dir():
            e.append("归档目录缺 specs/：" + d.name)

    # ---- 2b'. 2026-12-06 归档两个 change 四件套齐 ----
    for n in ARCHIVED_20261206:
        d = CH / "archive" / ("2026-12-06-" + n)
        if not d.is_dir():
            e.append("缺归档目录：" + d.name)
            continue
        for f in ["proposal.md", "design.md", "tasks.md"]:
            if not (d / f).is_file():
                e.append("归档目录缺 %s：%s" % (f, d.name))
        if not (d / "specs").is_dir():
            e.append("归档目录缺 specs/：" + d.name)

    # ---- 2b''. 2026-12-07 归档七个 change 四件套齐 ----
    for n in ARCHIVED_20261207:
        d = CH / "archive" / ("2026-12-07-" + n)
        if not d.is_dir():
            e.append("缺归档目录：" + d.name)
            continue
        for f in ["proposal.md", "design.md", "tasks.md"]:
            if not (d / f).is_file():
                e.append("归档目录缺 %s：%s" % (f, d.name))
        if not (d / "specs").is_dir():
            e.append("归档目录缺 specs/：" + d.name)

    # ---- 2c. 主 spec MUST 已反映第 150 批新行为（合并不只是挪目录） ----
    for mod, key in [
        ("ledger-transactions", "中奖返款由支出详情页发起并只新增一条流水"),
        ("money-precision", "净结果由 deduction 单一量派生且结余不再减成本"),
        ("category-stats", "分类维度按 deduction 抵扣，成本支出不重复计"),
        ("reporting-ui", "返款入口并列且表单 MUST 复用现成组件"),
        ("backup-restore", "零改表且 v0.2.125 遗留数据幂等修复"),
        ("build-and-ci", "静态契约随边界翻转并锁死实现偏离"),
    ]:
        s = (BASE / "openspec/specs" / mod / "spec.md").read_text(encoding="utf-8")
        if "## 第 150 批归档合并" not in s or key not in s:
            e.append("主 spec 未合入第 150 批契约：" + mod)

    # ---- 2d. 第 151 批 MUST 已合入主 spec（防只挪目录不合并） ----
    for mod, key in [
        ("reporting-ui", "关于页分为版本说明与三块条目区"),
        ("build-and-ci", "关于页静态契约随交互边界整体翻转"),
    ]:
        s = (BASE / "openspec/specs" / mod / "spec.md").read_text(encoding="utf-8")
        if "## 第 151 批归档合并" not in s or key not in s:
            e.append("主 spec 未合入第 151 批契约：" + mod)

    # ---- 2e. 第 152 / 153 批 MUST 已合入主 spec（防只挪目录不合并） ----
    for mod, key in [
        ("reporting-ui", "自定义图标导入收 PNG / JPG / WebP 三种格式"),
        ("backup-restore", "删除自定义图标文件 MUST 走引用计数单一出口"),
        ("build-and-ci", "图标格式静态契约与纯 JVM 单测"),
        ("reporting-ui", "账户编辑页提供「本机」已导入图标选择入口"),
        ("backup-restore", "归档账户仍算图标引用"),
        ("build-and-ci", "静态契约随删除边界整体翻转"),
    ]:
        s = (BASE / "openspec/specs" / mod / "spec.md").read_text(encoding="utf-8")
        if "## 第 152 批归档合并" not in s or "## 第 153 批归档合并" not in s or key not in s:
            e.append("主 spec 未合入第 152/153 批契约：" + mod + " / " + key[:20])

    # ---- 2f. 第 154/155/156 批 MUST 已合入主 spec（封存后现行口径）----
    # 这批特殊：完整 OCR 已封存到 archive/screenshot-ocr-full，
    # 主 spec 合入的是「接口 / 护栏 / 唯一切换点 / 零依赖」的现行契约，
    # MUST NOT 把完整 OCR 写成 main 的现行行为。
    OCR_HDR = "## 第 154/155/156 批归档合并（截图 OCR 能力，主线封存）"
    for mod, key in [
        ("privacy-security", "截图 OCR 入口在封存态下仍保持零权限与零落盘"),
        ("reporting-ui", "截图识别入口封存态给出中文提示且文本入口零回归"),
        ("money-precision", "主线封存不引入任何 OCR 金额路径且整数分口径零改动"),
        ("backup-restore", "主线封存后零改表与备份格式零变化"),
        ("build-and-ci", "封存契约脚本整体翻转且双 workflow 挂载"),
    ]:
        s = (BASE / "openspec/specs" / mod / "spec.md").read_text(encoding="utf-8")
        if OCR_HDR not in s or key not in s:
            e.append("主 spec 未合入第 154/155/156 批封存契约：" + mod)
        if "archive/screenshot-ocr-full" not in s:
            e.append("主 spec 未登记完整实现存档分支：" + mod)
    # 启用文档是封存能力的单一操作入口，MUST 存在且指向归档后的路径
    doc = (BASE / "docs/OCR封存与启用.md").read_text(encoding="utf-8")
    if "archive/screenshot-ocr-full" not in doc or "2026-12-06-add-screenshot-ocr-draft" not in doc:
        e.append("OCR 启用文档缺存档分支或归档路径")

    # ---- 2g. 第 157/158/161 批 MUST 已合入主 spec（防只挪目录不合并） ----
    HDR = "## 第 157/158/161 批归档合并"
    for mod, key in [
        ("ledger-transactions", "报销 / 退款流水时间 MUST 可由调用方指定"),
        ("ledger-transactions", "权益钱包优先抵扣且同笔支付组独立成列"),
        ("money-precision", "权益抵扣按原价计支出且净资产自洽"),
        ("money-precision", "收支切换的金额展示仍由整数分换算"),
        ("category-stats", "收入分类占比按净收入计算"),
        ("category-stats", "权益抵扣两条按原价归集且不新开统计分支"),
        ("reporting-ui", "分类占比卡提供支出与收入切换"),
        ("reporting-ui", "退款对话框提供日期与时间选择"),
        ("backup-restore", "同笔支付组列随全链路备份往返"),
        ("build-and-ci", "收支维度静态契约整体翻转"),
        ("build-and-ci", "权益抵扣静态契约与改表闸门"),
    ]:
        t = (BASE / "openspec/specs" / mod / "spec.md").read_text(encoding="utf-8")
        if HDR not in t or key not in t:
            e.append("主 spec 未合入第 157/158/161 批契约：" + mod + " / " + key[:18])
    ru = (BASE / "openspec/specs" / "reporting-ui" / "spec.md").read_text(encoding="utf-8")
    if "### Requirement: 分类占比卡提供分类管理短跳转" in ru:
        e.append("reporting-ui 主 spec 仍残留第 161 批 REMOVED 标题")
    cs = (BASE / "openspec/specs" / "category-stats" / "spec.md").read_text(encoding="utf-8")
    if "MUST NOT 新增右上「支出 ⇌」类按钮" in cs:
        e.append("category-stats 主 spec 仍残留第 70 批否决口径")

    # ---- 2h. 第 163/164 批 MUST 已合入主 spec（防只挪目录不合并） ----
    HDR163 = "## 第 163/164 批归档合并"
    for mod, key in [
        ("ledger-transactions", "返红包由支出详情页发起并只新增一条 INCOME"),
        ("ledger-transactions", "编辑派生流水 MUST 原样保留全部关联列"),
        ("ledger-transactions", "派生流水 MUST 展示关联的原支出"),
        ("money-precision", "返红包作为新增购买力计入收入且支出侧不冲减"),
        ("money-precision", "返红包 INCOME 的 costCents MUST 恒为 null"),
        ("category-stats", "返红包场景统计支出等于原价之和且结余与净资产自洽"),
        ("reporting-ui", "支出详情页并列第三入口且表单复用现成组件"),
        ("reporting-ui", "四类关联记录整行可点跳原流水"),
        ("reporting-ui", "关于页案例新增「储值卡返红包怎么记」"),
        ("backup-restore", "giftRecordId 随全链路备份往返且改表 15→16"),
        ("backup-restore", "加密备份与全量 CSV 的四类关联字段完整性"),
        ("build-and-ci", "返红包静态契约与 DB 白名单整体翻转"),
        ("build-and-ci", "编辑保留关联的静态契约"),
    ]:
        t = (BASE / "openspec/specs" / mod / "spec.md").read_text(encoding="utf-8")
        if HDR163 not in t or key not in t:
            e.append("主 spec 未合入第 163/164 批契约：" + mod + " / " + key[:18])
    arch163 = CH / "archive" / "2026-12-07-add-gift-rebate-from-detail"
    if not (arch163 / "design.md").is_file() or "12.8 实施期勘误" not in (arch163 / "design.md").read_text(encoding="utf-8"):
        e.append("第 164 批 smart cast 勘误未随归档目录保留")

    # ---- 2i. 第 165 批 MUST 已合入主 spec（防只挪目录不合并） ----
    HDR165 = "## 第 165 批归档合并"
    for mod, key in [
        ("reporting-ui", "全仓模态底部弹层 MUST 跳过半屏态"),
        ("reporting-ui", "系统返回键 / 侧滑返回手势 SHALL"),
        ("build-and-ci", "模态底部弹层静态契约遍历全仓调用点"),
        ("build-and-ci", "check_modal_sheet_dismiss.py"),
    ]:
        t = (BASE / "openspec/specs" / mod / "spec.md").read_text(encoding="utf-8")
        if HDR165 not in t or key not in t:
            e.append("主 spec 未合入第 165 批契约：" + mod + " / " + key[:20])
    # 第 167 批：统计页 sheet 改独立页，第 165 批那条 MODIFIED 已整体 REMOVED。
    # 原「该 ModalBottomSheet SHALL 传」锚点随之成为历史，不再作为现行断言；
    # 改为锁「REMOVED 标题不残留」+「第 165 批章节收窄附注仍在」。
    cs165 = (BASE / "openspec/specs/category-stats/spec.md").read_text(encoding="utf-8")
    if cs165.count("### Requirement: 分类流水页内底部 sheet 按明细行渲染") != 0:
        e.append("category-stats 仍残留第 167 批 REMOVED 的页内 sheet Requirement")
    ru165 = (BASE / "openspec/specs/reporting-ui/spec.md").read_text(encoding="utf-8")
    if "## 第 165 批归档合并" not in ru165 or "第 167 批收窄附注" not in ru165:
        e.append("reporting-ui 第 165 批章节未登记收窄附注（两 Scenario 历史留痕）")
    arch165 = CH / "archive" / "2026-12-07-align-drill-sheet-skip-partially-expanded"
    if not (arch165 / "design.md").is_file() or "## 9. 实施期勘误" not in (arch165 / "design.md").read_text(encoding="utf-8"):
        e.append("第 165 批实施期勘误未随归档目录保留")

    # ---- 2j. 第 166 批 MUST 已合入主 spec（防只挪目录不合并） ----
    HDR166 = "## 第 166 批归档合并"
    for mod, key in [
        ("reporting-ui", "跨入口记录查看统一先详情后编辑"),
        ("reporting-ui", "RecordDetailHost"),
        ("build-and-ci", "跨入口详情页静态契约整体翻转并锁死直接编辑"),
        ("build-and-ci", "check_record_detail_entry.py"),
    ]:
        t = (BASE / "openspec/specs" / mod / "spec.md").read_text(encoding="utf-8")
        if HDR166 not in t or key not in t:
            e.append("主 spec 未合入第 166 批契约：" + mod + " / " + key[:22])
    cs166 = (BASE / "openspec/specs/category-stats/spec.md").read_text(encoding="utf-8")
    if "第 166 批修订" not in cs166 or "onOpenRecord(recordId)" not in cs166:
        e.append("category-stats 两条 MODIFIED 未整块替换")
    arch166 = CH / "archive" / "2026-12-07-open-record-detail-from-stats"
    if not (arch166 / "design.md").is_file() or \
       "## 9. 实施期勘误" not in (arch166 / "design.md").read_text(encoding="utf-8"):
        e.append("第 166 批实施期勘误未随归档目录保留")

    # ---- 2k. 第 167 批 MUST 已合入主 spec（防只挪目录不合并） ----
    HDR167 = "## 第 167 批归档合并"
    for mod, key in [
        ("category-stats", "分类流水独立页按明细行渲染"),
        ("category-stats", "无分类流水在分类占比与下钻中 MUST 以 nullable 贯通"),
        ("category-stats", "第 167 批修订"),
        ("category-stats", "边界归一化"),
        ("reporting-ui", "统计分类流水为独立导航页且返回栈完整"),
        ("reporting-ui", "分类流水独立页随写操作刷新且支持下拉刷新"),
        ("reporting-ui", "未分类图例与分类流水行 MUST 显式标注"),
        ("reporting-ui", "第 167 批收窄适用范围"),
        ("build-and-ci", "check_uncategorized_drill.py"),
        ("build-and-ci", "未分类下钻的静态契约 MUST 锁「无哨兵」"),
    ]:
        t = (BASE / "openspec/specs" / mod / "spec.md").read_text(encoding="utf-8")
        if HDR167 not in t or key not in t:
            e.append("主 spec 未合入第 167 批契约：" + mod + " / " + key[:22])
    cs167 = (BASE / "openspec/specs/category-stats/spec.md").read_text(encoding="utf-8")
    if "### Requirement: 三级下钻路径" not in cs167 or \
       "### Requirement: 下钻明细复用组合筛选且不全量加载" not in cs167:
        e.append("category-stats 两条 MODIFIED 整块替换丢失")
    if cs167.count("### Requirement: 分类流水页内底部 sheet 按明细行渲染") != 0:
        e.append("category-stats REMOVED 标题仍残留")
    arch167 = CH / "archive" / "2026-12-07-stats-category-drill-as-page"
    if not (arch167 / "design.md").is_file() or \
       "## 11. 真机回归修正" not in (arch167 / "design.md").read_text(encoding="utf-8") or \
       "### 11.6 一轮通过" not in (arch167 / "design.md").read_text(encoding="utf-8"):
        e.append("第 167 批边界归一化 / 类型链整翻勘误未随归档目录保留")

    # ---- 3. 主 spec 无重复 Requirement 标题 ----
    import collections
    for p in sorted((BASE / "openspec/specs").glob("*/spec.md")):
        ts = re.findall(r"^### Requirement:\s*(.+?)\s*$",
                        p.read_text(encoding="utf-8"), re.M)
        dup = [k for k, v in collections.Counter(ts).items() if v > 1]
        if dup:
            e.append("%s 重复 Requirement 标题：%s" % (p.parent.name, dup))

    # ---- 4. 脚本不得残留活跃路径 ----
    # 豁免：`check_record_layout.py` / `check_stats_merge.py` 的 `_ACTIVE`
    # 指向更早归档的 `rethink-record-entry-layout` / `polish-stats-like-yiyu`，
    # 是「活跃不存在 → 回退 archive」的兼容写法，不是本批 17 个 change，
    # 也不该被改成新路径。这里只查 NAMES 里的 17 个。
    for p in sorted((BASE / "scripts").glob("*.py")):
        s = p.read_text(encoding="utf-8")
        for n in NAMES + ARCHIVED_20261205:
            bad = "openspec/changes/" + n
            # 只查非 archive 形式
            if bad in s and "openspec/changes/archive/" + DATE + "-" + n not in s:
                e.append("%s 残留活跃路径 %s" % (p.name, bad))
            for q in ['"', "'"]:
                if bad + q in s:
                    e.append("%s 残留活跃路径（无尾斜杠）%s" % (p.name, bad + q))
        for n in ARCHIVED_20261206:
            bad = "openspec/changes/" + n
            if bad in s and "openspec/changes/archive/2026-12-06-" + n not in s:
                e.append("%s 残留活跃路径 %s" % (p.name, bad))
            for q in ['"', "'"]:
                if bad + q in s:
                    e.append("%s 残留活跃路径（无尾斜杠）%s" % (p.name, bad + q))

        # 第 165 批：本循环原误置于 for p 之外（用遗留的最后一个 s 漏检），
        # 移进循环体，让 2026-12-07 四个归档项真正逐脚本扫描。
        for n in ARCHIVED_20261207:
            bad = "openspec/changes/" + n
            if bad in s and "openspec/changes/archive/2026-12-07-" + n not in s:
                e.append("%s 残留活跃路径 %s" % (p.name, bad))
            for q in ['"', "'"]:
                if bad + q in s:
                    e.append("%s 残留活跃路径（无尾斜杠）%s" % (p.name, bad + q))

    # ---- 5. 关键契约在主 spec ----
    cs = (BASE / "openspec/specs/category-stats/spec.md").read_text(encoding="utf-8")
    if "标签维度在无命中流水时不渲染" not in cs:
        e.append("category-stats 缺 C 5.4 零数据渲染契约")

    # ---- 6. 双 workflow 挂载 ----
    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_archive_state.py" not in (BASE / wf).read_text(encoding="utf-8"):
            e.append("workflow 未挂守护脚本：" + wf)

    if e:
        print("check_archive_state: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_archive_state: PASS（活跃仅当期 3 个 / 归档 17+3+3+7 / "
          "第150/151/152/153/154-156/157-158-161/163-164/165/166/167批已合入主 spec / "
          "封存契约与启用文档齐 / 主 spec 零重复标题 / 脚本零残留活跃路径 / "
          "C 5.4 契约在 / 双 workflow）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
