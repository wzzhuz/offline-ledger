#!/usr/bin/env python3
"""第 118 批：明细筛选账户候选 + 时间模式显式化 静态契约（1A / 2A / 3A）。"""
from version_contract import EXPECTED_VERSION, gradle_matches
import pathlib, sys
ROOT = pathlib.Path(__file__).resolve().parent.parent
MAIN = "app/src/main/java/com/zwz/offlineledger/"
def read(p): return (ROOT / p).read_text(encoding="utf-8")

def main():
    e = []
    rf = read(MAIN + "data/paging/RecordFilter.kt")
    vm = read(MAIN + "ui/detail/DetailViewModel.kt")
    fs = read(MAIN + "ui/detail/FilterSheet.kt")
    acc = read(MAIN + "ui/components/AccountSelectSheet.kt")
    ds = read(MAIN + "ui/detail/DetailScreen.kt")
    adao = read(MAIN + "data/local/dao/AccountDao.kt")
    cdao = read(MAIN + "data/local/dao/CategoryDao.kt")
    rdao = read(MAIN + "data/local/dao/RecordDao.kt")
    gradle = read("app/build.gradle.kts")
    build = read(".github/workflows/build.yml")
    release = read(".github/workflows/release.yml")
    test = read("app/src/test/java/com/zwz/offlineledger/data/DetailTimeModeTest.kt")

    # ---- 1A：时间模式独立显式，不由其它条件裁决 ----
    if 'val allMonths: Boolean = false' not in rf:
        e.append("RecordFilter 字段默认值 MUST 为 false（与 currentMonth 工厂一致）")
    if 'fun resolveAllMonths(requested: Boolean): Boolean = requested' not in rf:
        e.append("resolveAllMonths MUST 收成恒等，MUST NOT 再由 activeCount 裁决")
    body = '\n'.join(rf.split('fun resolveAllMonths', 1)[1].splitlines()[:4])
    if 'activeCount()' in body:
        e.append("resolveAllMonths 函数体内 MUST NOT 再出现 activeCount()")
    if 'allMonths && fromDate == null && toDate == null -> "全部记录"' not in rf:
        e.append("顶部标题 MUST 在全部时间态如实显示「全部记录」")
    if 'val all = if (field == FilterField.RANGE) false else this.allMonths' not in rf:
        e.append("clearField MUST 保留用户选的时间模式（清 RANGE 回按月）")
    if 'resolveAllMonths(v.allMonths)' in vm:
        e.append("applyFilter MUST NOT 再调用 resolveAllMonths 隐式翻转")
    if 'fun setTimeMode(mode: DetailTimeMode)' not in vm:
        e.append("顶部切换 MUST 有 setTimeMode 且保留其它筛选条件")
    if 'onTimeMode = { vm.setTimeMode(it) }' not in ds:
        e.append("顶部 MUST 把时间模式接到 VM（⋮ 菜单形态）")
    if 'TimeModeChips(' in ds:
        e.append("第 119 批 MUST NOT 再常驻两套 chip（已收进 ⋮）")
    if 'fun withTimeMode(mode: DetailTimeMode)' not in rf:
        e.append("三态切换 MUST 下沉到 RecordFilter.withTimeMode 纯函数")
    if 'val navPrefix = if (allMonths) "定位到上一" else "上一"' not in ds:
        e.append("全部态箭头 MUST 标明只作定位（第 119 批改为按粒度拼接）")
    if 'class DetailTimeModeTest' not in test or test.count('@Test') < 6:
        e.append("新增 JVM 单测 MUST 覆盖 6 条时间模式契约")

    # ---- 3A：账户/分类/对方候选持续刷新 + 归档账户可查历史 ----
    for k in ['accountDao.observeAccounts().collect', 'categoryDao.observeAll().collect',
              'recordDao.observeAllCounterparties().collect']:
        if k not in vm:
            e.append("DetailViewModel MUST 持续观察候选：" + k)
    if 'fun observeAll(): Flow<List<CategoryEntity>>' not in cdao:
        e.append("CategoryDao MUST 提供 observeAll Flow")
    if 'fun observeAllCounterparties(): Flow<List<String>>' not in rdao:
        e.append("RecordDao MUST 提供 observeAllCounterparties Flow")
    if 'fun observeAccounts(): Flow<List<AccountEntity>>' not in adao:
        e.append("AccountDao observeAccounts Flow 不得被删")
    if 'accounts.filter { !it.isArchived }' in fs:
        e.append("筛选面板 MUST NOT 再排除归档账户")
    if '（已归档）' not in fs or 'showArchivedBadge = true' not in fs:
        e.append("归档账户 MUST 可见且带角标")
    if 'showArchivedBadge: Boolean = false' not in acc:
        e.append("通用账户选择器 MUST 保留默认 false，记一笔零影响")
    if 'a.name + if (showArchivedBadge && a.isArchived)' not in acc:
        e.append("账户 tile MUST 在开启角标时显示「（已归档）」")

    # ---- 交付契约 ----
    if not gradle_matches():
        e.append("版本号未升 " + EXPECTED_VERSION)
    for wf, name in [(build, 'build.yml'), (release, 'release.yml')]:
        if 'python3 scripts/check_detail_time_mode.py' not in wf:
            e.append(name + " 未注册第 29 个静态脚本")

    if e:
        for x in e: print(" -", x)
        print("check_detail_time_mode: FAIL (%d)" % len(e))
        return 1
    print("check_detail_time_mode: PASS（1A时间模式三态显式 / 顶部如实显示 / "
          "3A候选持续Flow+归档可查 / 6单测 / 第29脚本 / " + EXPECTED_VERSION + "）")
    return 0

if __name__ == "__main__":
    sys.exit(main())
