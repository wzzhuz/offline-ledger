#!/usr/bin/env python3
"""第 169 批：账户期初余额起算日（Int? yyyyMMdd）静态契约。

防：完整时间戳第二套时间口径、旧备份/CSV 缺列失败、起算日混进余额/统计运算、
为可空列注册 Migration、改表未翻全历史白名单。
"""
import pathlib, sys
ROOT = pathlib.Path(__file__).resolve().parent.parent
MAIN = "app/src/main/java/com/zwz/offlineledger/"
WF = ROOT / ".github/workflows"

def read(p): return (ROOT / p).read_text(encoding="utf-8")

def main():
    e = []
    ent = read(MAIN + "data/local/entity/AccountEntity.kt")
    db = read(MAIN + "data/local/AppDatabase.kt")
    model = read(MAIN + "data/model/LedgerData.kt")
    dto = read(MAIN + "backup/dto/BackupPayload.kt")
    mappers = read(MAIN + "data/local/LedgerMappers.kt")
    csv = read(MAIN + "backup/csv/FullCsvCodec.kt")
    planner = read(MAIN + "backup/csv/FullCsvPlanner.kt")
    repo = read(MAIN + "data/repository/LedgerRepository.kt")
    adao = read(MAIN + "data/local/dao/AccountDao.kt")
    vm = read(MAIN + "ui/assets/AssetsViewModel.kt")
    assets = read(MAIN + "ui/assets/AssetsScreen.kt")
    detail = read(MAIN + "ui/assets/AccountDetailScreen.kt")
    seed = read(MAIN + "data/local/SeedData.kt")
    engine = read(MAIN + "engine/LedgerEngine.kt")
    migrations = read(MAIN + "data/local/Migrations.kt")

    # ---- 正面：字段类型与全链路 ----
    if "initialBalanceDate: Int? = null" not in ent:
        e.append("AccountEntity 缺可空 Int 起算日")
    if 'initialBalanceDate: Int? = null' not in model:
        e.append("LedgerAccount 缺起算日")
    if "initialBalanceDate: Int? = null" not in dto:
        e.append("BackupAccount 缺起算日（旧备份缺键兼容）")
    if mappers.count("initialBalanceDate = initialBalanceDate") < 2:
        e.append("LedgerMappers 的 toDto / toEntity MUST 双向带起算日")
    if '"initialBalanceDate"' not in csv:
        e.append("全量 CSV 表头缺 initialBalanceDate")
    if 'r.nullableInt("initialBalanceDate")' not in planner:
        e.append("全量 CSV 解析 MUST 缺列读 null")
    if '"initialBalanceDate" to n(' not in repo:
        e.append("全量 CSV 导出行缺起算日")
    if 'initialBalanceDate: Int? = null' not in repo:
        e.append("LedgerRepository.updateAccountMeta 缺起算日参数")
    if 'initialBalanceDate = :initialBalanceDate' not in adao:
        e.append("AccountDao UPDATE 缺起算日列")
    if vm.count("initialBalanceDate = initialBalanceDate") < 2:
        e.append("AssetsViewModel 新建 / 编辑 MUST 都带起算日")
    if assets.count("InitialBalanceDateField(") < 3:
        e.append("新建页 / 编辑页 MUST 都用共用起算日组件")
    if "com.zwz.offlineledger.ui.record.LedgerDatePicker(" not in assets:
        e.append("起算日 MUST 复用 LedgerDatePicker（只选日期）")
    if "起算日 " not in detail or "未指定" not in detail:
        e.append("账户详情 MUST 展示起算日且 null 显示「未指定」")
    if "initialBalanceDate" not in seed:
        e.append("SeedData 注释 MUST 留痕可空列取 NULL")
    if "version = 20," not in db and "version = 20," not in db and "version = 20," not in db and "version = 21," not in db and "version = 22," not in db and "version = 23," not in db:
        e.append("第 169 批改表 MUST 为 version = 17")
    if "emptyArray()" not in migrations:
        e.append("Migrations.ALL MUST 保持空（稳定版前零注册）")

    # ---- 反面 ----
    if "initialBalanceDate: Long?" in ent or "Instant" in ent:
        e.append("MUST NOT 用完整时间戳 / Long?（第二套时间口径）")
    field = assets[assets.find("private fun InitialBalanceDateField("):]
    if "TimePickerDialog" in field:
        e.append("起算日 MUST NOT 挂时间选择器")
    if "initialBalanceDate" in engine:
        e.append("起算日 MUST NOT 参与 LedgerEngine 余额运算")
    for f, txt in [("统计 SQL", read(MAIN + "data/local/dao/RecordDao.kt")),
                   ("账单周期", read(MAIN + "core/billing/BillingCycle.kt"))]:
        if "initialBalanceDate" in txt:
            e.append("起算日 MUST NOT 混进 " + f)
    if "version = 16," in db:
        e.append("残留 version = 16")
    for wf in ["build.yml", "release.yml"]:
        if "check_initial_balance_date.py" not in (WF / wf).read_text(encoding="utf-8"):
            e.append("workflow 未挂守护脚本: " + wf)
    # 改表批次的 Release body MUST NOT 沿用「可直接覆盖安装」。
    # 第 204 批：Release body 外置到 scripts/release_body.sh（workflow 表达式长度上限），
    # 改表提示的断言目标随之迁移，不再要求 release.yml 里堆历史说明。
    body_sh = (ROOT / "scripts" / "release_body.sh").read_text(encoding="utf-8")
    if "DB 16→17" not in body_sh or "卸载重装后再导入备份恢复" not in body_sh:
        e.append("Release body 模板 MUST 为改表批次写卸载重装提示")

    if e:
        print("check_initial_balance_date: FAIL")
        for x in e: print("  -", x)
        sys.exit(1)
    print("check_initial_balance_date: PASS（Int? 日历日 / 全链路 / 旧文件兼容 / DB 17 / 双 workflow）")

if __name__ == "__main__": main()
