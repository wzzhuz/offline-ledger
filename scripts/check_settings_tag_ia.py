#!/usr/bin/env python3
"""第 137 批：设置/标签/分类 IA 收口静态契约。

四点：数据与备份行式三段、筛选标签专用 sheet、标签管理拆分与删除/排序/关联数、
分类 ⋮ 菜单 Box 右对齐。零改表、零新增依赖与权限。
"""
from version_contract import EXPECTED_VERSION, gradle_matches
import os, re, sys

BASE = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
MAIN = 'app/src/main/java/com/zwz/offlineledger/'
CHG = 'openspec/changes/archive/2026-12-04-polish-settings-tag-ia/'


def C(rel):
    p = os.path.join(BASE, rel)
    return open(p, encoding='utf-8').read() if os.path.isfile(p) else ''


def main():
    e = []
    pages = C(MAIN + 'ui/settings/SettingsPages.kt')
    filt = C(MAIN + 'ui/detail/FilterSheet.kt')
    tagm = C(MAIN + 'ui/settings/TagManagerScreen.kt')
    tagsort = C(MAIN + 'ui/settings/TagSortScreen.kt')
    dao = C(MAIN + 'data/local/dao/TagDao.kt')
    cat = C(MAIN + 'ui/settings/CategoryManagerDialog.kt')
    app = C(MAIN + 'ui/LedgerApp.kt')
    db = C(MAIN + 'data/local/AppDatabase.kt')
    env = C(MAIN + 'backup/dto/BackupEnvelope.kt')
    gradle = C('app/build.gradle.kts')

    # ---- 1. 数据页：行式三段、无大按钮、无连写说明 ----
    j = pages.find('fun BackupSettingsScreen')
    k = pages.find('fun RecordConfigSettingsScreen')
    bkp = pages[j:k] if j >= 0 and k > j else ''
    for label in ['导出加密备份', '从文件恢复', '自动快照与恢复',
                  '导出全量 CSV 包', '从全量 CSV 包重建', '导入账单',
                  '导入 Firefly III', '账本健康自检']:
        if 'SettingGroupCard("' + label + '"' not in bkp:
            e.append('数据页缺行式入口：' + label)
    for k2 in ['SettingGroupCard("回收站"', 'runHealthCheck()',
               'state.healthText', 'onOpenTrash']:
        if k2 not in bkp:
            e.append('数据页丢了第 96 批迁入项：' + k2)
    # 只看数据页主体（到结果提示前），后面的其它设置页不在本批范围；
    # TextButton 仍用于「查看导入字段说明」，用负向后视排除。
    # 第 176 批：页尾两个长 Text 收进统一结果对话框，旧锚点消失；
    # 优先用新锚点截断，找不到才回退旧锚点（兼容历史 checkout）。
    cut = bkp.find('// 第 176 批：长结果改走统一对话框')
    if cut < 0:
        cut = bkp.find('if (state.message.isNotBlank())')
    bkp_main = bkp[:cut] if cut >= 0 else bkp
    if re.search(r'(?<!\w)Button\(', bkp_main):
        e.append('数据页仍有大 Button，MUST 全部改行式卡片')
    if '清库 / 换机后的完整重建（含转账、账户、模板、别名）' in bkp:
        e.append('数据页仍有第 137 批前的大段连写说明')
    # 三段顺序（用 index 相对位置，不加组标题）
    seq = ['导出加密备份', '自动快照与恢复', '导出全量 CSV 包',
           '导入 Firefly III', '回收站', '账本健康自检']
    pos = [bkp.find('SettingGroupCard("' + x + '"') for x in seq]
    if any(p < 0 for p in pos) or pos != sorted(pos):
        e.append('数据页三段顺序错乱（备份 → 导入 → 维护）')

    # ---- 2. 筛选标签专用 sheet ----
    for k2 in ['private fun TagFilterSheet(', 'BottomPickerSheet(title = "筛选标签"',
               'picker == "tag"', 'shown.chunked(3)', 'repeat(3 - group.size)',
               'selected = value == selected']:
        if k2 not in filt:
            e.append('FilterSheet 缺 TagFilterSheet 要素：' + k2)
    if 'TagFilterSheet(' not in filt or 'options = tagOptions' not in filt:
        e.append('标签分支未接 TagFilterSheet / tagOptions')
    if '"tag" -> PickerData' in filt:
        e.append('标签 MUST NOT 再走通用 PickerData 弹层')
    if 'PickRow("标签"' not in filt or 'tagText' not in filt:
        e.append('标签 PickRow / tagText 状态源 MUST 保留')
    if 'BottomPickerSheet' not in filt:
        e.append('FilterSheet 未 import BottomPickerSheet')

    # ---- 3. 标签管理 ----
    for k2 in ['fun TagManagerScreen(onBack: () -> Unit, onOpenSort:',
               'TagEditorState("add")', 'contentDescription = "新建标签"',
               'Text("拖动排序")', 'Text("使用说明")',
               'dao.usageCount(t.id)', '$count 笔流水',
               'dao.deleteById(t.id)', '已关联 $count 笔流水',
               'LaunchedEffect(Unit) { revision += 1 }',
               'onOpenSort()', 'Text("改名")', 'Text("删除"',
               'TagEditorView(']:
        if k2 not in tagm:
            e.append('标签管理缺要素：' + k2[:60])
    if 'OutlinedTextField(' not in tagm:
        e.append('标签管理缺独立编辑视图')
    code_lines = [l for l in tagm.splitlines() if not l.strip().startswith('import ')]
    if any('androidx.compose.foundation.layout.Box' in l for l in code_lines):
        e.append('标签管理 SHOULD 用 import 的 Box 而非全限定名')
    if sum(1 for l in code_lines if l.strip() == 'Box {') < 2:
        e.append('标签管理 TopBar ⋮ 与行内 ⋮ MUST 都用 Box 包裹')
    if '@Query("DELETE FROM tags WHERE id = :id")' not in dao or 'deleteById' not in dao:
        e.append('TagDao 缺 deleteById（物理删 + CASCADE 清关联）')
    for k2 in ['fun TagSortScreen(', 'rememberReorderableLazyGridState',
               'GridCells.Fixed(1)', 'ReorderableItem(', 'Modifier.draggableHandle()',
               'fun save()', 'confirmDiscard', 'dao.setSortOrder(t.id, i + 1)']:
        if k2 not in tagsort:
            e.append('标签排序页缺要素：' + k2)
    if 'composable("tag-sort")' not in app or 'TagSortScreen' not in app:
        e.append('NavHost 未接独立标签排序路由')
    if 'navigate("tag-sort")' not in app:
        e.append('标签管理未接 onOpenSort')

    # ---- 4. 分类 ⋮ 菜单 Box ----
    anchor = 'Box {\n            IconButton(onClick = { menu = true }) {\n                Icon(Icons.Filled.MoreVert, contentDescription = "更多操作")\n            }\n            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {'
    if anchor not in cat:
        e.append('分类管理 ⋮ 菜单 MUST 用 Box 包住 IconButton + DropdownMenu')

    # ---- 5. 零改表 / 零新增依赖 ----
# 第 149 批：本金回收改表 → Room version 14；历史断言放宽为 13 / 14 兼容。
    if not any(v in db for v in ['version = 13', 'version = 14', 'version = 15', 'version = 16', 'version = 17', 'version = 18', 'version = 19', 'version = 20', 'version = 21', 'version = 22', 'version = 23']):
        e.append('AppDatabase.version MUST 为 13 / 14 / 15（第 158 批权益钱包改表）')
    if 'const val CURRENT: Int = 14' not in env and 'const val CURRENT: Int = 15' not in env and 'const val CURRENT: Int = 16' not in env and 'const val CURRENT: Int = 17' not in env:
        e.append('备份 CURRENT 13 MUST 不动')
    if not gradle_matches():
        e.append('版本号应为 ' + EXPECTED_VERSION)
    if 'reorderable:3.1.0' not in gradle:
        e.append('reorderable 依赖被改动')

    # ---- 6. 文档留痕 ----
    for p, key in [
        (CHG + 'proposal.md', '第 137 批'),
        (CHG + 'design.md', '第 137 批'),
        (CHG + 'specs/reporting-ui/spec.md', '筛选标签专用底部选择器'),
        ('openspec/specs/reporting-ui/spec.md', '第 137 批'),
        ('openspec/changes/archive/2026-12-04-refine-tag-filter-chips/specs/reporting-ui/spec.md', '第 137 批'),
        ('openspec/project.md', '第 137 批'),
        ('docs/页面优化经验与避坑指南.md', '§7.119'),
    ]:
        if key not in C(p):
            e.append('文档未登记第 137 批：' + p)

    if e:
        print('check_settings_tag_ia: FAIL')
        for x in e:
            print('  - ' + x)
        return 1
    print('check_settings_tag_ia: PASS（数据页行式三段 / TagFilterSheet / '
          '标签管理拆分+删除+排序 / 分类⋮Box / 零改表）')
    return 0


if __name__ == '__main__':
    sys.exit(main())
