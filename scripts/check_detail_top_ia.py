#!/usr/bin/env python3
"""第 119 批：年粒度箭头 + 顶部 ⋮ 收口 静态契约（1A / 2A / 3A / 4A）。"""
from version_contract import EXPECTED_VERSION, gradle_matches
import pathlib, sys
ROOT = pathlib.Path(__file__).resolve().parent.parent
MAIN = "app/src/main/java/com/zwz/offlineledger/"
def read(p): return (ROOT / p).read_text(encoding="utf-8")

def main():
    e = []
    rf = read(MAIN + "data/paging/RecordFilter.kt")
    vm = read(MAIN + "ui/detail/DetailViewModel.kt")
    ds = read(MAIN + "ui/detail/DetailScreen.kt")
    picker = read(MAIN + "ui/components/YearMonthPicker.kt")
    virt = read(MAIN + "ui/virtual/VirtualBookSwitcher.kt")
    app = read(MAIN + "ui/LedgerApp.kt")
    facts = read(MAIN + "core/AppFacts.kt")
    gradle = read("app/build.gradle.kts")
    build = read(".github/workflows/build.yml")
    release = read(".github/workflows/release.yml")
    test = read("app/src/test/java/com/zwz/offlineledger/data/DetailTopIaTest.kt")

    # ---- 1A：年粒度左右箭头按年步进 ----
    if 'fun switchStep(): Int = if (granularity == DetailGranularity.YEAR) 12 else 1' not in rf:
        e.append("RecordFilter MUST 提供按年 12 月的 switchStep")
    if 'delta * f.switchStep()' not in vm:
        e.append("switchMonth MUST 按粒度乘步长，不能恒 shift(±1)")
    if 'yearMode = filter.granularity == DetailGranularity.YEAR' not in ds:
        e.append("按年时标题 ▾ MUST 打开年份网格")
    for k in ['yearMode: Boolean = false', 'mutableStateOf(yearMode)',
              'onConfirm(y * 100 + 1)', 'yearMode || !disableEmptyMonths || n > 0']:
        if k not in picker:
            e.append("YearMonthPickerDialog 年粒度分支缺：" + k)

    # ---- 2A：三态合并，不被打回按月 ----
    if 'enum class DetailTimeMode { MONTH, YEAR, ALL }' not in rf:
        e.append("MUST 定义单一时间模式枚举")
    if 'fun withTimeMode(mode: DetailTimeMode): RecordFilter' not in rf:
        e.append("切换 MUST 下沉到纯函数 withTimeMode")
    if 'DetailTimeMode.ALL -> granularity' not in rf:
        e.append("ALL MUST 保留 granularity，否则按年会被打回按月")
    if 'granularity = DetailGranularity.MONTH,\n            revision' in vm:
        e.append("VM MUST NOT 再残留把时间模式强制归回 MONTH 的旧逻辑")
    if 'fun setTimeMode(mode: DetailTimeMode)' not in vm or 'withTimeMode(mode)' not in vm:
        e.append("VM setTimeMode MUST 走 withTimeMode")
    if '"时间：按年 "' not in rf or '"时间：按月 "' not in rf:
        e.append("timeSummary MUST 明写「按月 / 按年」")
    if 'fun timeMode(): DetailTimeMode?' not in rf:
        e.append("⋮ 单选态 MUST 由 timeMode() 单一派生")

    # ---- 3A / 4A：顶部 ⋮ 收口 ----
    for k in ['Icons.Filled.MoreVert', 'DropdownMenu(', 'DropdownMenuItem(',
              'timeMode = filter.timeMode()', 'onClear = { vm.clearFilter() }',
              'virtualBookEntry()', 'DetailTimeMode.MONTH to "按月"',
              'DetailTimeMode.YEAR to "按年"', 'DetailTimeMode.ALL to "全部"']:
        if k not in ds:
            e.append("顶部 ⋮ 缺：" + k)
    if 'TimeModeChips(' in ds:
        e.append("MUST NOT 再常驻「按月 / 全部」chip")
    if 'onGranularity = { vm.setGranularity(it) }' in ds:
        e.append("MUST NOT 再常驻「月 / 年」chip")
    if 'TextButton(onClick = { vm.clearFilter() })' in ds:
        e.append("筛选 chips 行的「清空」MUST 收进 ⋮")
    if 'fun VirtualBookSwitcherMenuItems(' not in virt or 'DropdownMenuItem(' not in virt:
        e.append("虚拟账本 MUST 提供可平铺进 ⋮ 的菜单项形态")
    if 'VirtualBookSwitcherMenuItems(' not in app:
        e.append("LedgerApp MUST 接新的菜单项形态")

    # ---- 交付契约 ----
    if not gradle_matches():
        e.append("版本号未升 " + EXPECTED_VERSION)
    if 'class DetailTopIaTest' not in test or test.count('@Test') < 6:
        e.append("新增 JVM 单测 MUST 覆盖 6 条契约")
    if '"明细时间模式" to' not in facts or '右上角 ⋮' not in facts:
        e.append("关于页机制速查 MUST 同步 ⋮ 形态")
    for wf, name in [(build, 'build.yml'), (release, 'release.yml')]:
        if 'python3 scripts/check_detail_top_ia.py' not in wf:
            e.append(name + " 未注册第 30 个静态脚本")

    if e:
        for x in e: print(" -", x)
        print("check_detail_top_ia: FAIL (%d)" % len(e))
        return 1
    print("check_detail_top_ia: PASS（1A年箭头±12 / 年份网格 / 2A三态合并不打回 / "
          "3A⋮收口 / 4A清空入菜单 / 6单测 / 第30脚本 / " + EXPECTED_VERSION + "）")
    return 0

if __name__ == "__main__":
    sys.exit(main())
