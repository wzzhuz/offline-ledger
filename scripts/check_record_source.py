#!/usr/bin/env python3
"""第 128 批：来源字段不丢 / 手动输入 / 剪贴板窗口复用重读的静态契约检查。"""
from version_contract import EXPECTED_VERSION, gradle_matches
import os
import re
import sys

BASE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def read(rel):
    with open(os.path.join(BASE, rel), encoding='utf-8') as f:
        return f.read()


def main():
    e = []
    S = 'app/src/main/java/com/zwz/offlineledger/'
    vm = read(S + 'ui/record/RecordEditorViewModel.kt')
    dlg = read(S + 'ui/record/RecordEditorDialog.kt')
    act = read(S + 'ui/intake/TextIntakeActivity.kt')
    dao = read(S + 'data/local/dao/RecordDao.kt')
    rules = read(S + 'core/RecordSourceRules.kt')
    test = 'app/src/test/java/com/zwz/offlineledger/core/RecordSourceRulesTest.kt'

    # --- 编辑态回填与写回：两列 MUST 同时出现在 load / save ---
    for k in ['val importSource: String = ""', 'val sourceId: String = ""',
              'importSource = r.importSource.orEmpty()',
              'sourceId = r.sourceId.orEmpty()',
              'countByImportSourceExcept(src, sid, editingId!!)',
              'importSource = normalizedSource.importSource',
              'sourceId = normalizedSource.sourceId',
              'fun setImportSource(', 'fun setSourceId(']:
        if k not in vm:
            e.append('RecordEditorViewModel 缺第 128 批来源字段: ' + k)
    if 'countByImportSourceExcept' not in dao:
        e.append('RecordDao 缺排除自身的来源查重')
    if 'id <> :excludeId' not in dao:
        e.append('排除自身查重 MUST 带 id <> :excludeId')
    for k in ['同时填写或同时留空', 'Result.success(Normalized(null, null))']:
        if k not in rules:
            e.append('RecordSourceRules 缺成对校验')
    if not os.path.isfile(os.path.join(BASE, test)):
        e.append('缺 RecordSourceRulesTest.kt')
    else:
        t = read(test)
        for k in ['sourceOnlyIsRejected', 'idOnlyIsRejected', 'customSourceIsAllowed']:
            if k not in t:
                e.append('来源单测缺场景: ' + k)

    # --- 记一笔：来源 chip 在第二排、sheet、新枚举 ---
    for k in ['EntrySheet.SOURCE', 'private fun SourceSheet(',
              '"来源与交易编号"', 'onSource = { activeSheet = EntrySheet.SOURCE }',
              'onSource("alipay")', 'onSource("wechat")',
              'val sourceChip = EntryChip(',
              'row2 = listOf(tagChip, sourceChip)',
              'row2 = listOf(extraChip, tagChip, sourceChip)',
              'tagChip,\n                sourceChip']:
        if k not in dlg:
            e.append('RecordEditorDialog 缺第 128 批来源入口: ' + k)
    # 主字段第一行 MUST NOT 被来源挤进去
    body = dlg.split('private fun EntryChipBar(', 1)[-1].split('private fun EntryChipRow(', 1)[0]
    # 第 188 批：投资态新增第 4 个分支（不带分类 / 账户 chip）。
    if body.count('row1 = listOf(') != 4:
        e.append('第一行 chips 结构被改动')
    for line in body.splitlines():
        if line.strip().startswith('row1 =') and 'sourceChip' in line:
            e.append('来源 chip MUST NOT 放第一行')

    # --- 自动记账：草稿可编辑 + 前台会话兜底 ---
    for k in ['override fun onPause()', 'foregroundSession',
              'clipboardRelaunchArmed', 'lastClipboardSession',
              'window.decorView.post { maybeReadClipboard() }',
              'clipboardPending = false',
              'importSource = importSource.trim()',
              '"来源名（可改，如 京东）"',
              '"交易编号 / 订单号（可改）"',
              'error = "来源名不能为空"']:
        if k not in act:
            e.append('TextIntakeActivity 缺第 128 批要素: ' + k)
    if 'readOnly = true' in act.split('private fun DraftForm(', 1)[-1]:
        e.append('草稿页来源号 MUST NOT 仍是只读')
    ni = act.split('override fun onNewIntent(', 1)[-1].split('private fun maybeReadClipboard(', 1)[0]
    if 'clipboardRelaunchArmed = true' not in ni:
        e.append('onNewIntent 剪贴板分支未置 armed')
    if 'window.decorView.post { maybeReadClipboard() }' not in ni:
        e.append('onNewIntent MUST 用 decorView.post 落到窗口持焦点之后')
    if '            maybeReadClipboard()' in ni:
        e.append('onNewIntent MUST NOT 同步读剪贴板')
    if 'OnPrimaryClipChangedListener' in act:
        e.append('MUST NOT 注册后台剪贴板监听')
    man = read('app/src/main/AndroidManifest.xml')
    # 注释里会提到「不声明 INTERNET」，只检查真正的 uses-permission 行。
    if re.search(r'<uses-permission[^>]*android\.permission\.INTERNET', man):
        e.append('MUST NOT 引入 INTERNET')

    # --- 文档与版本 ---
    for p, k in [('openspec/specs/ledger-transactions/spec.md', '第 128 批'),
                 ('openspec/specs/reporting-ui/spec.md', '第 128 批'),
                 ('openspec/changes/archive/2026-12-04-text-intake-diagnosis/specs/reporting-ui/spec.md', '第 128 批翻转'),
                 ('openspec/changes/archive/2026-12-04-refine-category-entry-in-record/specs/reporting-ui/spec.md', '第 128 批'),
                 ('openspec/project.md', '第 128 批'),
                 ('docs/页面优化经验与避坑指南.md', '§7.109')]:
        if k not in read(p):
            e.append('文档未登记: ' + p + ' / ' + k)
    if not gradle_matches():
        e.append('版本号未升 ' + EXPECTED_VERSION)
    for wf in ['.github/workflows/build.yml', '.github/workflows/release.yml']:
        if 'check_record_source.py' not in read(wf):
            e.append(wf + ' 未接入第 128 批静态检查')

    if e:
        print('check_record_source: FAIL')
        for x in e:
            print('  - ' + x)
        return 1
    print('check_record_source: PASS（来源不丢 / 成对校验 / 第二排 chip / 前台会话重读）')
    return 0


if __name__ == '__main__':
    sys.exit(main())
