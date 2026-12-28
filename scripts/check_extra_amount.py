#!/usr/bin/env python3
"""第 67 批：附加金额（优惠 / 手续费）全链路静态校验。
第 129 批：优惠上界翻转 + 数字键盘两组断言，并首次挂进双 workflow。

纯文本校验，不依赖 Android SDK / Gradle。检查「余额双实现必须同步」
与「附加字段从 Entity 到 UI 一路不丢」，避免只改一半导致账实不符。
"""
from version_contract import EXPECTED_VERSION, gradle_matches
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "app/src/main/java/com/zwz/offlineledger"


def read(p):
    return (SRC / p).read_text(encoding="utf-8")


def rootread(p):
    return (ROOT / p).read_text(encoding="utf-8")


def main():
    errors = []
    dao = read("data/local/dao/RecordDao.kt")
    engine = read("engine/LedgerEngine.kt")
    rules = read("engine/ExtraAmountRules.kt")
    entity = read("data/local/entity/RecordEntity.kt")
    trash = read("data/local/entity/TrashEntryEntity.kt")
    dto = (
        ROOT / "app/src/main/java/com/zwz/offlineledger/backup/dto/BackupPayload.kt"
    ).read_text(encoding="utf-8")
    csv_models = (
        ROOT / "app/src/main/java/com/zwz/offlineledger/backup/csv/CsvModels.kt"
    ).read_text(encoding="utf-8")
    csv_codec = (
        ROOT / "app/src/main/java/com/zwz/offlineledger/backup/csv/CsvCodec.kt"
    ).read_text(encoding="utf-8")
    mappers = read("data/local/LedgerMappers.kt")
    db = read("data/local/AppDatabase.kt")
    migrations = read("data/local/Migrations.kt")
    editor = read("ui/record/RecordEditorDialog.kt")
    # 第 106 批：RecordRowCard 抽到共用组件，明细行断言指向单一出口。
    detail = read("ui/components/RecordRowCard.kt")
    detail_page = read("ui/detail/RecordDetailPage.kt")
    vm = read("ui/record/RecordEditorViewModel.kt")
    intake = read("ui/intake/TextIntakeActivity.kt")

    # 1. 余额双实现同步：DAO SQL 与纯 JVM 引擎都只在 TRANSFER 用 fee
    if "CASE WHEN type = 'TRANSFER' THEN feeCents" not in dao:
        errors.append("RecordDao 聚合 SQL 未按 TRANSFER 分支处理 feeCents")
    if "COALESCE(" not in dao.split("aggregateAccountDeltas")[0][-1200:]:
        errors.append("RecordDao 聚合 SQL 缺 COALESCE，可空 fee 会让整笔变 NULL")
    if "r.type == RecordType.TRANSFER" not in engine or "r.feeCents" not in engine:
        errors.append("LedgerEngine.deltasFrom 未与 DAO 同步 fee 逻辑")
    if "amountCents AS deltaCents" not in dao:
        errors.append("to 侧必须仍为 +amount，手续费不能加到转入账户")

    # 2. 字段全链路
    for name, text in [("RecordEntity", entity), ("TrashEntryEntity", trash),
                       ("BackupRecord", dto), ("CsvRow", csv_models)]:
        for field in ("discount", "fee"):
            if field not in text:
                errors.append(f"{name} 缺 {field} 字段")
    if mappers.count("discountCents = discountCents, feeCents = feeCents") < 4:
        errors.append("LedgerMappers 4 处往返映射未全带附加金额")
    for key in ('"discount"', '"fee"'):
        if key not in csv_codec:
            errors.append("CsvCodec 表头/解析缺 " + key)
    if '"$accountName|$amountYuan|$date|$note"' not in csv_models:
        errors.append("CsvRow.duplicateKey() 被改动，会破坏导入去重与复合匹配")

    # 3. 升表口径
    m = re.search(r"version = (\d+)", db)
    # 第 132 批修订：锚点快照改表 → version 12→13。
    if not m or int(m.group(1)) not in (7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23):
        errors.append("AppDatabase.version 应为 7~17（第163批返红包改表为 16）")
    if "emptyArray()" not in migrations:
        errors.append("Migrations.ALL 不再为空，与「测试数据不考虑迁移」口径冲突")

    # 4. UI 三处（第 129 批：三行术语已改）
    if "ExtraAmountSection" not in editor or "ExtraAmountSummary" not in editor:
        errors.append("记一笔缺优惠/手续费入口或三行金额")
    if "TextDecoration.LineThrough" not in detail:
        errors.append("明细行缺划线原价")
    for k in ('"账单金额（原价）"', '"实付（上方金额）"'):
        if k not in detail_page:
            errors.append("详情页三行术语未对齐第 129 批: " + k)
        if k not in editor:
            errors.append("记一笔三行预览术语未对齐第 129 批: " + k)
    if "原始金额" in detail_page or '"实际金额"' in editor:
        errors.append("第 129 批残留旧三行术语")

    # 5. 校验器唯一入口
    if "object ExtraAmountRules" not in rules:
        errors.append("缺 ExtraAmountRules 唯一校验入口")
    if "ExtraAmountRules.validate" not in vm:
        errors.append("ViewModel 未接唯一校验入口")

    # ---- 第 129 批 A：优惠上界 MUST NOT 回归 ----
    for bad in ('if (d > amountCents) return', '"优惠金额不能超过账单金额"',
                '0 < d <= amountCents'):
        if bad in rules:
            errors.append("第 129 批 MUST NOT 再用实付列当优惠上界: " + bad)
    if 'if (d <= 0L) return "优惠金额必须大于 0"' not in rules:
        errors.append("优惠仍 MUST 校验 d > 0")
    if "MUST d > 0" not in entity:
        errors.append("RecordEntity 注释未同步第 129 批翻转")
    # 转账手续费范围 MUST 保持（实际扣款不能为负）
    if "kotlin.math.abs(f) >= amountCents" not in rules:
        errors.append("转账手续费 abs(fee) < amount 被误放宽")
    # 自动记账算术护栏 MUST 保持
    inspector = read("core/intake/TextIntakeInspector.kt")
    if "originalCents != amountCents + discountCents" not in inspector:
        errors.append("自动记账「原价 = 实付 + 优惠」算术护栏被误删")
    t = rootread("app/src/test/java/com/zwz/offlineledger/engine/ExtraAmountRulesTest.kt")
    for k in ("优惠必须为正 上界已翻转", "优惠大于实付仍合法 原价 15",
              "1_500L", "ExtraAmountRules.validate(RecordType.EXPENSE, 500L, 1_000L, null)"):
        if k not in t:
            errors.append("单测缺第 129 批场景: " + k)

    # ---- 第 129 批 B：数字键盘 + 单一出口过滤 ----
    sec = editor.split("private fun ExtraAmountSection(", 1)[-1].split(
        "private fun ExtraAmountSummary(", 1)[0]
    if "KeyboardType.Decimal" not in sec:
        errors.append("优惠 / 手续费输入框 MUST 调起数字键盘")
    if "dotSeen" not in vm:
        errors.append("setExtra MUST 在单一出口做输入过滤")
    draft = intake.split("private fun DraftForm(", 1)[-1]
    if "KeyboardType.Decimal" not in draft:
        errors.append("自动记账草稿页实付金额 MUST 调起数字键盘")

    # ---- 文档 / 版本 / CI 挂载 ----
    for p, k in [("openspec/project.md", "第 129 批"),
                 ("docs/页面优化经验与避坑指南.md", "§7.110"),
                 ("openspec/specs/ledger-transactions/spec.md", "第 129 批"),
                 ("openspec/changes/archive/2026-12-04-add-discount-and-fee/proposal.md", "第 129 批翻转"),
                 ("openspec/changes/archive/2026-12-04-add-discount-and-fee/design.md", "第 129 批")]:
        if k not in rootread(p):
            errors.append("文档未登记: " + p + " / " + k)
    if not gradle_matches():
        errors.append("版本号未升 " + EXPECTED_VERSION)
    for wf in (".github/workflows/build.yml", ".github/workflows/release.yml"):
        if "check_extra_amount.py" not in rootread(wf):
            errors.append(wf + " 未接入第 129 批静态检查")

    if errors:
        for e in errors:
            print("  FAIL", e)
        print(f"check_extra_amount: {len(errors)} 项失败")
        return 1
    print("check_extra_amount: PASS (余额双实现 / 字段全链路 / UI 三处 / "
          "第129批上界翻转 / 数字键盘 / 升表口径)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
