#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第198批：统一记录关联层静态契约（主表零关联列 / 注册表 / 迁移 / 写方法）。"""
import os, sys
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MAIN = "app/src/main/java/com/zwz/offlineledger/"
def C(rel):
    p = os.path.join(ROOT, rel)
    return open(p, encoding="utf-8").read() if os.path.isfile(p) else ""

def main():
    e = []
    OLD = ["linkedRecordId", "costRecordId", "giftRecordId",
           "paymentGroupId", "linkedInvestmentId"]
    # ---- 反面锁：主表 / Trash / 备份 DTO / CSV 表头零关联列 ----
    for rel in [MAIN + "data/local/entity/RecordEntity.kt",
                MAIN + "data/local/entity/TrashEntryEntity.kt",
                MAIN + "backup/dto/BackupPayload.kt",
                MAIN + "backup/csv/FullCsvCodec.kt"]:
        txt = C(rel)
        # 只看非注释行
        code = "\n".join(l for l in txt.splitlines() if not l.strip().startswith(("*", "/*", "//")))
        for k in OLD:
            if ("@ColumnInfo(name = \"" + k + "\")" in code or
                ("val " + k + ":") in code or ('"' + k + '"' in code and rel.endswith("FullCsvCodec.kt")) or
                ("val " + k + "Cents") in code):
                e.append(rel.split("/")[-1] + " 残留主表关联列：" + k)
    # ---- 正面：两表 + 注册表 ----
    ent = C(MAIN + "data/local/entity/RecordLinkEntity.kt")
    for k in ["record_link_groups", "record_link_members", "groupKey", "status"]:
        if k not in ent: e.append("关联表缺结构锚点：" + k)
    reg = C(MAIN + "core/record/RecordLinkRegistry.kt")
    for k in ["SETTLEMENT_ORIGINAL", "PRIZE_RETURN", "GIFT_REBATE", "PAYMENT_SPLIT",
              "INVESTMENT_LOT", "fun validate(", "maxByRole",
              "一旦牵扯余额或统计真相源"]:
        if k not in reg: e.append("注册表缺锚点：" + k)
    dao = C(MAIN + "data/local/dao/RecordLinkDao.kt")
    for k in ["groupsOfRecord", "siblingsOf", "membersOfGroup", "linkBuyCandidates",
              "status = 'OPEN'", "r.timestamp < :timestamp", "FROM records r",
              "g.status IS NULL", "r.id <> :selfId"]:
        if k not in dao: e.append("关联 DAO 缺锚点：" + k)
    # 反面锁：候选查询段 MUST NOT 只从成员表出发（冷启动死锁根因）。
    seg = dao.split("形成冷启动死锁", 1)[-1]
    if "FROM record_link_members m" in seg:
        e.append("候选查询 MUST 从 records 出发，未入组买入行也要能建第一组")
    if "LEFT JOIN record_link_members" not in seg:
        e.append("候选查询缺 LEFT JOIN 关联成员（未入组买入行会丢）")
    # ---- 迁移通道 ----
    planner = C(MAIN + "backup/csv/FullCsvPlanner.kt")
    for k in ["buildLinks", "LINK_GROUPS", "LINK_MEMBERS", "byOriginal", "bySplit"]:
        if k not in planner: e.append("旧 5 列集中转换器缺锚点：" + k)
    codec = C(MAIN + "backup/csv/FullCsvCodec.kt")
    if "VERSION = 4" not in codec: e.append("全量 CSV 包版本守卫缺 VERSION = 4")
    if 'pkgVersion == "2"' not in codec: e.append("新版 MUST 能读 VERSION=2 旧包")
    if 'pkgVersion == "1"' not in codec: e.append("新版 MUST 能读 VERSION=1 旧包")
    env = C(MAIN + "backup/dto/BackupEnvelope.kt")
    if not any(v in env for v in ["CURRENT: Int = 15", "CURRENT: Int = 16",
                                  "CURRENT: Int = 17"]): e.append("备份格式版本守卫缺 CURRENT")
    # ---- 组卡 / 关联入口 ----
    math = C(MAIN + "core/record/InvestmentLotMath.kt")
    for k in ["fun summarize(", "annualRate", "首笔买入至末笔取回", "不把收益分摊"]:
        if k not in math: e.append("投资组卡计算缺锚点：" + k)
    page = C(MAIN + "ui/detail/RecordDetailPage.kt")
    for k in ["这笔定期 · 关联组", "关联买入（", "标记完全取回", "简化年化",
              "暂无可关联的买入行"]:
        if k not in page: e.append("详情页缺关联 / 组卡入口：" + k)
    repo = C(MAIN + "data/repository/LedgerRepository.kt")
    for k in ["attachInvestmentLot", "setInvestmentLotClosed", "attachToLinkGroup",
              "file.payload.linkGroups", "linkGroups = recordLinkDao.allGroups()"]:
        if k not in repo: e.append("Repository 缺关联层写 / 导入锚点：" + k)
    tx = C("scripts/check_transaction_annotations.py")
    for k in ["'attachInvestmentLot'", "'setInvestmentLotClosed'"]:
        if k not in tx: e.append("WRITE_METHODS 缺登记：" + k)
    # ---- 迁移步骤与装包口径 ----
    design = C("openspec/changes/unify-record-links/design.md")
    for k in ["导出两份", "传出手机", "卸载", "**安装", "导入", "逐类抽查"]:
        if k not in design: e.append("design.md 缺迁移步骤：" + k)
    # 第 204 批：Release body 外置到 scripts/release_body.sh（workflow 表达式长度上限）。
    body = C(".github/workflows/release.yml") + C("scripts/release_body.sh")
    if "DB 20→21" not in body or "MUST 卸载重装" not in body:
        e.append("release body 缺 DB 21 重装口径")
    # ---- 双 workflow ----
    for w in ["build.yml", "release.yml"]:
        if "check_record_links.py" not in C(".github/workflows/" + w):
            e.append("check_record_links.py MUST 挂 " + w)
    if e:
        print("check_record_links: FAIL")
        for x in e: print("  - " + x)
        return 1
    print("check_record_links: PASS（主表零关联列 / 注册表 / 双通道迁移 / 组卡 / 双 workflow）")
    return 0
if __name__ == "__main__": sys.exit(main())
