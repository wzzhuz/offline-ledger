#!/usr/bin/env python3
"""第 99 批：明细严格时间倒序 + 详情秒级时间 + 按类型渲染字段。"""
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parent.parent
errors = []

def C(rel):
    p = ROOT / rel
    return p.read_text(encoding="utf-8") if p.exists() else ""

dao = C("app/src/main/java/com/zwz/offlineledger/data/local/dao/RecordDao.kt")
# 按日分组的列表 MUST NOT 再用 id 当同日排序键
if "ORDER BY localDate DESC, id DESC" in dao:
    errors.append("RecordDao 仍有 'ORDER BY localDate DESC, id DESC'（同日按录入顺序）")
if "ORDER BY r.localDate DESC, r.id DESC" in dao:
    errors.append("RecordDao 仍有 'ORDER BY r.localDate DESC, r.id DESC'")
if dao.count("timestamp DESC, r.id DESC") < 3:
    errors.append("RecordDao 三级排序键覆盖不足：需 r.localDate DESC, r.timestamp DESC, r.id DESC")
if dao.count("ORDER BY localDate DESC, timestamp DESC, id DESC") < 2:
    errors.append("简写 @Query 未补 timestamp DESC")

t = C("app/src/main/java/com/zwz/offlineledger/core/time/RecordTimeText.kt")
for k in ["fun detail(", "withSeconds", "LedgerClock.zoneId", "%02d:%02d:%02d"]:
    if k not in t: errors.append("RecordTimeText 缺：" + k)

page = C("app/src/main/java/com/zwz/offlineledger/ui/detail/RecordDetailPage.kt")
if "RecordTimeText.detail(row.timestamp, row.importSource.isNotBlank())" not in page:
    errors.append("详情页未按 importSource 决定秒级显示")
if '"收入 / 转入账户"' in page or '"支出 / 转出账户"' in page:
    errors.append("详情页仍平铺两个账户行，未按类型整块渲染")
for k in ['"付款账户"','"入账账户"','"转出账户"','"转入账户"','when (type)']:
    if k not in page: errors.append("详情页缺按类型字段：" + k)
if '"转账（无分类）"' in page:
    errors.append("转账详情仍写死无分类占位")

for tp in ["app/src/test/java/com/zwz/offlineledger/core/time/RecordTimeTextTest.kt"]:
    if not (ROOT/tp).exists(): errors.append("缺单测：" + tp)

if errors:
    print("FAIL check_record_order.py")
    for e in errors: print("  -", e)
    sys.exit(1)
print("PASS check_record_order.py")
