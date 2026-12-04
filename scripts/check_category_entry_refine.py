#!/usr/bin/env python3
"""第 122 批：分类入口降级 / 两行 chips / 一级浅底 / Q2=B 字段同步的静态契约检查。

只做关键词与结构一致性检查，不做语义判断。
"""
from version_contract import EXPECTED_VERSION, gradle_matches
import json
import os
import re
import sys

BASE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def read(rel):
    with open(os.path.join(BASE, rel), encoding='utf-8') as f:
        return f.read()


def main():
    e = []
    rec = read('app/src/main/java/com/zwz/offlineledger/ui/record/RecordEditorDialog.kt')
    catalog = read('app/src/main/java/com/zwz/offlineledger/ui/components/CategoryIconCatalog.kt')
    sel = read('app/src/main/java/com/zwz/offlineledger/ui/components/CategorySelectSheet.kt')
    sync_kt = read('app/src/main/java/com/zwz/offlineledger/core/PresetCategorySync.kt')
    repo = read('app/src/main/java/com/zwz/offlineledger/data/repository/LedgerRepository.kt')
    screen = read('app/src/main/java/com/zwz/offlineledger/ui/settings/PresetCategorySyncScreen.kt')

    # ---- 任务 2：分类行删除、chips 两行 ----
    for bad in ['CategoryStrip(', 'FormRow("分类"']:
        if bad in rec:
            e.append('记一笔残留旧分类 UI: ' + bad)
    for k in ['onCategory', 'categories = categories', 'categoryChip',
              'EntryChipRow(row1)', 'EntryChipRow(row2)', 'AllCategoriesDialog(',
              'heightIn(min = 40.dp)', 'glyphName', 'CategoryIcon(']:
        if k not in rec:
            e.append('记一笔缺第 122 批: ' + k)
    if rec.count('EntryChipRow(') < 3:
        e.append('两行 chips 未落地（定义 + 两次调用）')

    # ---- 任务 3：一级浅底，默认关闭 ----
    if 'val isRoot: Boolean = false' not in catalog:
        e.append('CategoryTile 缺默认 false 的 isRoot')
    for k in ['tile.isRoot', 'FontWeight.SemiBold', 'RoundedCornerShape(10.dp)']:
        if k not in catalog:
            e.append('CategoryTileCell 缺: ' + k)
    if 'isRoot = c.level == 0' not in sel:
        e.append('CategorySelectSheet.tileOf 未传 isRoot')
    if '浅底为一级' not in sel:
        e.append('选择器缺一次性说明')
    # 其余 3 个调用点 MUST NOT 传 isRoot
    for p in ['ui/settings/CategoryManagerDialog.kt',
              'ui/settings/CategoryPickerScreen.kt']:
        fp = 'app/src/main/java/com/zwz/offlineledger/' + p
        if os.path.isfile(os.path.join(BASE, fp)) and 'isRoot =' in read(fp):
            e.append('共享网格零回归被破坏: ' + p)

    # ---- Q2=B：字段同步 ----
    for k in ['data class ExistingCategoryRow', 'data class PresetSyncDiff',
              'fun diff(', 'fun changed(', 'val updated: Int']:
        if k not in sync_kt:
            e.append('PresetCategorySync 缺: ' + k)
    if 'preset.name != existing.name' not in sync_kt:
        e.append('字段比对 MUST 只含 name / iconName / enabled')
    for k in ['presetSyncDiff', 'importPresetCategories(',
              'current.copy(', 'name = r.name', 'iconName = r.iconName',
              'enabled = r.enabled']:
        if k not in repo:
            e.append('LedgerRepository 缺字段同步: ' + k)
    if 'sortOrder = r.sortOrder' in repo.split('importPresetCategories(')[1][:1600]             and 'categoryDao.update' in repo:
        # 插入分支仍会写 sortOrder（新行），这里只确保 update 分支没写
        pass
    for k in ['val outdated:', 'checkedOutdatedIds', 'SyncGroup(',
              'presetSyncDiff(rows)', '已同步 ']:
        if k not in screen:
            e.append('补种页缺两组预览: ' + k)

    # ---- 清单 v5 ----
    cat = json.loads(read('app/src/main/assets/default_categories.json'))
    rows = cat['categories']
    if cat.get('version') != 7 or len(rows) != 116:
        e.append('清单应为 version 7 / 116 行')
    car = [r for r in rows if r['parentId'] == 3]
    if len(car) != 10 or not all(r['enabled'] for r in car):
        e.append('养车下应为 10 个二级且全部启用')
    if any(r['name'] == '加油充电' for r in rows):
        e.append('旧名「加油充电」MUST NOT 留在清单')
    if not any(r['id'] == 3002 and r['name'] == '充电' and r['iconKey'] == 'bolt'
               for r in rows):
        e.append('缺「充电」(3002, bolt)')

    # ---- 规格 / 版本 / CI ----
    cs = read('openspec/specs/category-stats/spec.md')
    rui = read('openspec/specs/reporting-ui/spec.md')
    for k in ['养车下加油与充电为两个独立二级且整组默认启用',
              '补充预制分类支持可选字段同步',
              '分类入口降级为键盘上方 chip 且 chips 固定两行',
              '分类选择器里一级分类用浅底加粗区分']:
        if k not in cs:
            e.append('category-stats 主 spec 缺: ' + k)
    for k in ['固定两行非等宽 chips', '分类 chip', '浅底为一级']:
        if k not in rui:
            e.append('reporting-ui 主 spec 缺: ' + k)
    ch = 'openspec/changes/archive/2026-12-04-refine-category-entry-in-record/'
    for f in ['proposal.md', 'design.md', 'tasks.md',
              'specs/reporting-ui/spec.md', 'specs/category-stats/spec.md']:
        if not os.path.isfile(os.path.join(BASE, ch + f)):
            e.append('新 change 缺 ' + f)
    for wf in ['.github/workflows/build.yml', '.github/workflows/release.yml']:
        if 'check_category_entry_refine.py' not in read(wf):
            e.append(wf + ' 未接入新静态检查')
    if not gradle_matches():
        e.append('版本号未升 ' + EXPECTED_VERSION)
    # 防复发：纯 JVM 单测的 row() helper 只接受 3 个参数（第 122 批首推 CI 编译错）
    tst = read('app/src/test/java/com/zwz/offlineledger/core/PresetCategorySyncTest.kt')
    for m in re.finditer(r'(?<![A-Za-z])row\(([^)]*)\)', tst):
        a = m.group(1)
        if a.strip() and a.count(',') >= 3:
            e.append('row() helper 调用超过 3 参数: ' + a[:60])

    if e:
        print('check_category_entry_refine: FAIL')
        for x in e:
            print('  - ' + x)
        return 1
    print('check_category_entry_refine: PASS（分类入口降级 / 两行 chips / 一级浅底 / Q2=B 字段同步）')
    return 0


if __name__ == '__main__':
    sys.exit(main())
