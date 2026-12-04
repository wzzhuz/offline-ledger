#!/usr/bin/env python3
"""第 121 批：补充预制分类入口 / 按 id 比对 / ID 下限的静态契约检查。

只做关键词与结构一致性检查，不做语义判断。
"""
from version_contract import EXPECTED_VERSION, gradle_matches
import json
import os
import sys

BASE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(BASE, 'app', 'src', 'main', 'java', 'com', 'zwz', 'offlineledger')


def read(rel):
    with open(os.path.join(BASE, rel), encoding='utf-8') as f:
        return f.read()


def main():
    e = []
    sync = read('app/src/main/java/com/zwz/offlineledger/core/PresetCategorySync.kt')
    repo = read('app/src/main/java/com/zwz/offlineledger/data/repository/LedgerRepository.kt')
    dao = read('app/src/main/java/com/zwz/offlineledger/data/local/dao/CategoryDao.kt')
    pages = read('app/src/main/java/com/zwz/offlineledger/ui/settings/SettingsPages.kt')
    app = read('app/src/main/java/com/zwz/offlineledger/ui/LedgerApp.kt')
    screen_path = os.path.join(
        SRC, 'ui', 'settings', 'PresetCategorySyncScreen.kt')
    if not os.path.isfile(screen_path):
        e.append('缺 PresetCategorySyncScreen.kt')
    screen = open(screen_path, encoding='utf-8').read() if os.path.isfile(screen_path) else ''
    dlg = read('app/src/main/java/com/zwz/offlineledger/ui/settings/CategoryManagerDialog.kt')

    for k in ['MANUAL_CATEGORY_ID_FLOOR = 100_000L', 'PRESET_ID_CEILING = 99_999L',
              'fun nextManualId', 'fun missing', 'fun partition']:
        if k not in sync:
            e.append('PresetCategorySync 缺 ' + k)
    if 'it.id !in existingIds' not in sync:
        e.append('比对 MUST 只按 id，命中即已存在')
    if 'chosen.partition' not in sync:
        e.append('事务内 MUST 二次校验并跳过占用 id')

    for k in ['insertManualCategory', 'missingPresetCategories',
              'importPresetCategories', 'db.withTransaction']:
        if k not in repo:
            e.append('LedgerRepository 缺 ' + k)
    if 'categoryDao.insert(c.copy(id = id))' not in repo:
        e.append('手工分类 MUST 经下限分配后插入')
    if 'SELECT COALESCE(MAX(id), 0) FROM categories' not in dao:
        e.append('CategoryDao 缺 maxId()')

    # 第 139 批 P3-c：呈现文案不锁死，改锁 route / 页面结构锚点。
    # 入口名字由 AppFacts + 真机验收覆盖；静态断言只管「能力有没有接上」。
    if 'SettingGroupCard(' not in pages or 'onOpen("preset-sync")' not in pages:
        e.append('记账配置页缺补种入口（route preset-sync）')
    if 'onOpen("preset-sync")' not in pages:
        e.append('入口未接 route preset-sync')
    if 'composable("preset-sync")' not in app:
        e.append('NavHost 未注册 preset-sync')
    if 'PresetCategorySyncScreen(' not in app:
        e.append('LedgerApp 未接补种页')
    if '"导入"' in screen and '不叫「导入」' not in screen:
        e.append('入口语义说明缺失')
    for k in ['Checkbox', 'AlertDialog', 'DataRefreshBus.notifyChanged()',
              'default_categories.json', 'LazyColumn']:
        if k not in screen:
            e.append('补种页缺 ' + k)
    if '恢复标准清单需全新安装' in dlg:
        e.append('删除弹窗仍是过期文案')

    cat = json.loads(read('app/src/main/assets/default_categories.json'))
    if cat.get('version') != 7 or len(cat['categories']) != 116:
        e.append('清单应为 version 7 / 116 行')
    if not any(r['id'] == 11009 and r['name'] == '家用' and r['enabled']
               and r['parentId'] == 11 for r in cat['categories']):
        e.append('清单缺「日常 / 家用」(11009)')

    cs = read('openspec/specs/category-stats/spec.md')
    brs = read('openspec/specs/backup-restore/spec.md')
    rui = read('openspec/specs/reporting-ui/spec.md')
    for k in ['补充预制分类按 id 增量补种', '手工与导入新建分类 ID 下限',
              '账户模板不参与补种', '备份覆盖导入路径']:
        if k not in cs:
            e.append('category-stats 主 spec 缺 ' + k)
    if '备份覆盖导入（含快照恢复）' not in brs:
        e.append('backup-restore 主 spec 未收窄为备份覆盖导入')
    if '补充预制分类入口收进记账配置页' not in rui:
        e.append('reporting-ui 主 spec 缺入口 Requirement')

    for wf in ['.github/workflows/build.yml', '.github/workflows/release.yml']:
        if 'check_preset_category_sync.py' not in read(wf):
            e.append(wf + ' 未接入新静态检查')
    if not gradle_matches():
        e.append('版本号未升 ' + EXPECTED_VERSION)

    if e:
        print('check_preset_category_sync: FAIL')
        for x in e:
            print('  - ' + x)
        return 1
    print('check_preset_category_sync: PASS（按 id 补种 / ID 下限 / 入口层级 / 规格同步）')
    return 0


if __name__ == '__main__':
    sys.exit(main())
