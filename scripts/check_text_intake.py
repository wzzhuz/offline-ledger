#!/usr/bin/env python3
"""第 87 批：把「零权限自动记账 + 规则覆盖层 + 永不误记」变成可执行断言。"""
from version_contract import EXPECTED_VERSION, gradle_matches
import pathlib, re, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
C = lambda p: ROOT.joinpath(p).read_text(encoding='utf-8')
CH = ROOT / "openspec/changes/archive/2026-12-04-text-intake-diagnosis"


def main():
    e = []
    for f in ["proposal.md", "design.md", "tasks.md",
              "specs/privacy-security/spec.md", "specs/reporting-ui/spec.md"]:
        if not (CH / f).is_file():
            e.append("缺活跃 change 四件套: " + f)

    man = C("app/src/main/AndroidManifest.xml")
    for k in ["android.intent.action.PROCESS_TEXT", "android.intent.action.SEND",
              'android:name=".ui.intake.TextIntakeActivity"',
              'android:exported="true"', 'android:excludeFromRecents="true"',
              'android:mimeType="text/plain"', "android.intent.category.DEFAULT"]:
        if k not in man:
            e.append("Manifest 缺: " + k)
    declared = re.findall(r'<uses-permission[^>]*android:name="([^"]+)"',
                          re.sub(r'<!--.*?-->', '', man, flags=re.S))
    if declared != ["android.permission.USE_BIOMETRIC"]:
        e.append("新增了 uses-permission: " + repr(declared))
    if "BIND_ACCESSIBILITY_SERVICE" in man or "NotificationListenerService" in man:
        e.append("不得注册无障碍 / 通知监听服务")

    act = C("app/src/main/java/com/zwz/offlineledger/ui/intake/TextIntakeActivity.kt")
    for k in ["@AndroidEntryPoint", "@Inject lateinit var repository",
              "AppLockScreen", "TextIntakeRules.withPatch", "TextIntakeInspector.from",
              "repository.commitTextIntake", "repository.deleteRecord",
              "textIntakeAutoCommitEnabled", "textIntakeRulePatch", "textIntakeLog",
              "SelectionContainer", "EXTRA_PROCESS_TEXT", "EXTRA_TEXT",
              "ACTION_TEXT_INTAKE_DEBUG", "takeLast(6)",
              "intent.clipData", "initialRaw.isNotBlank()", "本次入口状态",
              "RULE_PROMPT", "复制规则生成提示词", "未收到文本",
              # 第 89 批：写事务 MUST 在 Activity scope，页面 MUST 三分区
              "lifecycleScope.launch", "CancellationException", "commitSafely",
              "TabRow", "ResultBanner", "本次结果", "规则与试解析", "记录",
              "未达严格充分条件"]:
        if k not in act:
            e.append("Activity 缺: " + k)
    # 剥注释后再判禁止项：KDoc 里写「MUST NOT 用 rememberCoroutineScope」不该自误报
    act_code = "\n".join(
        line for line in act.splitlines()
        if not line.lstrip().startswith("//")
        and not line.lstrip().startswith("*")
        and not line.lstrip().startswith("/*")
    )
    for k in ["rememberSaveable", "openOutputStream", "startForeground",
              "registerListener", "withTransaction", "Room", "openFileOutput",
              "rememberCoroutineScope", "scope.launch"]:
        if k in act_code:
            e.append("Activity 不得出现: " + k)
    # 写事务不得落在 LaunchedEffect 块里。
    # 第 97 批修：原实现把「本个 LaunchedEffect 到下一个 LaunchedEffect 之间」
    # 当成块，页面里多一个只读 LaunchedEffect 就会把后面整段误判；
    # 改成按花括号配平精确界定块尾。
    for _m in re.finditer(r"LaunchedEffect\(", act_code):
        _brace = act_code.find("{", _m.end())
        if _brace < 0:
            continue
        _depth = 0
        _end = len(act_code)
        for _i in range(_brace, len(act_code)):
            if act_code[_i] == "{":
                _depth += 1
            elif act_code[_i] == "}":
                _depth -= 1
                if _depth == 0:
                    _end = _i + 1
                    break
        _block = act_code[_m.start():_end]
        if "commitTextIntake" in _block or "repository.deleteRecord" in _block:
            e.append("LaunchedEffect 块内不得调用写事务")

    rules = C("app/src/main/java/com/zwz/offlineledger/core/intake/TextIntakeRules.kt")
    for k in ["MAX_PATCH_CHARS", "状态词", "优惠词", "噪声", "分类", "val invalid"]:
        if k not in rules:
            e.append("TextIntakeRules 缺: " + k)
    insp = C("app/src/main/java/com/zwz/offlineledger/core/intake/TextIntakeInspector.kt")
    for k in ["MAX_CHARS = 20_000", "readyForAutoCommit", "页面特征不足",
              "原价 / 优惠 / 实付算术不成立", "ExtraAmountRules.validate"]:
        if k not in insp:
            e.append("Inspector 缺: " + k)
    if "import android." in insp:
        e.append("Inspector 不得依赖 Android 类（须可纯 JVM 单测）")

    repo = C("app/src/main/java/com/zwz/offlineledger/data/repository/LedgerRepository.kt")
    for k in ["commitTextIntake(draft: TextIntakeCommitDraft)", "countByImportSource",
              "ExtraAmountRules.validate", "withResolvedRoot(entity)", "rebuildAllBalancesInternal()",
              "ParsedAccount(draft.accountName, draft.cardLast4)"]:
        if k not in repo:
            e.append("Repository 缺: " + k)

    prefs = C("app/src/main/java/com/zwz/offlineledger/core/prefs/LedgerPrefs.kt")
    for k in ["textIntakeRulePatch", "textIntakeAutoCommitEnabled", "textIntakeLog",
              "KEY_TEXT_INTAKE_RULE_PATCH", "KEY_TEXT_INTAKE_AUTO_COMMIT", "KEY_TEXT_INTAKE_LOG"]:
        if k not in prefs:
            e.append("LedgerPrefs 缺: " + k)

    settings = C("app/src/main/java/com/zwz/offlineledger/ui/settings/SettingsScreen.kt")
    for k in ["自动记账", "TextIntakeActivity.ACTION_TEXT_INTAKE_DEBUG"]:
        if k not in settings:
            e.append("SettingsScreen 缺内部入口: " + k)

    strings = C("app/src/main/res/values/strings.xml")
    if "离线账本 · 自动记账" not in strings or "离线账本 · 文本诊断" in strings:
        e.append("入口标签未改为「离线账本 · 自动记账」")
    if "自动识别并记账" not in strings:
        e.append("PROCESS_TEXT 菜单标签未改")
    if "本批还不能记账" in C("app/src/main/AndroidManifest.xml"):
        e.append("Manifest 仍有过期注释「本批还不能记账」")

    prompt_doc = ROOT / "docs/自动记账规则生成提示词.md"
    if not prompt_doc.is_file():
        e.append("缺 docs/自动记账规则生成提示词.md")
    else:
        d = prompt_doc.read_text(encoding='utf-8')
        for k in ["状态词 +=", "优惠词 +=", "噪声 +=", "分类 支付宝账单分类",
                  "结构变化", "删掉订单号", "隐私提醒", "可复制的完整提示词"]:
            if k not in d:
                e.append("提示词文档缺: " + k)
    for k in ["状态词 +=", "优惠词 +=", "噪声 +=", "结构变化", "删掉订单号"]:
        if k not in act:
            e.append("RULE_PROMPT 常量缺关键句: " + k)

    for p in ["app/src/main/res/xml/backup_rules.xml", "app/src/main/res/xml/data_extraction_rules.xml"]:
        s = C(p)
        if 'domain="sharedpref" path="offline_ledger_prefs.xml"' not in s:
            e.append("未排除 prefs: " + p)

    test = ROOT / "app/src/test/java/com/zwz/offlineledger/core/intake/TextIntakeInspectorTest.kt"
    if not test.is_file():
        e.append("缺 TextIntakeInspectorTest.kt")
    else:
        t = test.read_text(encoding='utf-8')
        for k in ["all six alipay samples", "unknown page degrades", "rule patch only adds"]:
            if k not in t:
                e.append("单测缺场景: " + k)

    gd_raw = C("app/build.gradle.kts")
    gd = "\n".join(line.split("//")[0] for line in gd_raw.splitlines()).lower()
    if not gradle_matches():
        e.append("版本号未升 " + EXPECTED_VERSION)
    for dep in ["mlkit", "text-recognition", "coil", "glide", "okhttp", "retrofit"]:
        if dep in gd:
            e.append("不得新增依赖: " + dep)
    if "check_text_intake.py" not in C(".github/workflows/build.yml"):
        e.append("build.yml 未挂 check_text_intake.py")
    for p, k in [("docs/页面优化经验与避坑指南.md", "§7.71"),
                 ("openspec/project.md", "第 89 批"),
                 ("openspec/changes/archive/2026-12-04-text-intake-diagnosis/proposal.md", "第 89 批修正")]:
        if k not in C(p):
            e.append("文档未登记: " + p)

    # ---- 第 97 批：分类历史推断 + 对方名称补全 ----
    inf = C("app/src/main/java/com/zwz/offlineledger/core/intake/CategoryInference.kt")
    for k in ["fun resolveKeys(", "fun completionTarget(", "fun fragmentCandidates(",
              "fun pick(", "MIN_FRAGMENT_CHARS"]:
        if k not in inf:
            e.append("CategoryInference 缺：" + k)
    dao = C("app/src/main/java/com/zwz/offlineledger/data/local/dao/RecordDao.kt")
    for k in ["recentCategoryRows", "autoIntakeCounterparties", "replaceCounterparty"]:
        if k not in dao:
            e.append("RecordDao 缺第 97 批查询：" + k)
    repo2 = C("app/src/main/java/com/zwz/offlineledger/data/repository/LedgerRepository.kt")
    for k in ["suspend fun inferCategoryId(", "inferCategoryId(normalizedCounterparty",
              "completionTargetFor(", "completeCounterparty(", "updateRecordCategory("]:
        if k not in repo2:
            e.append("LedgerRepository 缺第 97 批能力：" + k)
    vm = C("app/src/main/java/com/zwz/offlineledger/ui/record/RecordEditorViewModel.kt")
    for k in ["categoryTouchedByUser", "inferCategoryFor(", "repository.inferCategoryId"]:
        if k not in vm:
            e.append("RecordEditorViewModel 未接分类推断：" + k)
    cleanup = ROOT / "app/src/main/java/com/zwz/offlineledger/ui/settings/CounterpartyCleanupScreen.kt"
    if not cleanup.exists():
        e.append("缺对方名称补全页")
    app = C("app/src/main/java/com/zwz/offlineledger/ui/LedgerApp.kt")
    if 'composable("counterparty-cleanup")' not in app:
        e.append("LedgerApp 未注册 counterparty-cleanup")
    pages = C("app/src/main/java/com/zwz/offlineledger/ui/settings/SettingsPages.kt")
    if "onOpenCounterpartyCleanup" not in pages:
        e.append("数据与备份页未接对方名称补全入口")
    if "replaceCounterparty" in inf:
        e.append("推断器 MUST NOT 直接刷库（补全是一次性事务，不是运行时归一）")

    # ---- 第 98 批：账户卡种词归一（外部导入 + 图标反查） ----
    norm = ROOT / "app/src/main/java/com/zwz/offlineledger/core/AccountNameNormalizer.kt"
    if not norm.exists():
        e.append("缺 AccountNameNormalizer")
    else:
        n = norm.read_text(encoding="utf-8")
        for k in ["信用卡", "储蓄卡", "借记卡", "fun stripCardKind(", "MUST NOT 改写落库名称"]:
            if k not in n:
                e.append("AccountNameNormalizer 缺：" + k)
    acm = C("app/src/main/java/com/zwz/offlineledger/backup/csv/AccountCsvMatch.kt")
    for k in ["stripCardKind", "exactHits", r"\s*\((\d{4})\)$"]:
        if k not in acm:
            e.append("AccountCsvMatch 缺第 98 批双口径：" + k)
    insp2 = C("app/src/main/java/com/zwz/offlineledger/core/intake/TextIntakeInspector.kt")
    if "?:信用卡" in insp2:
        e.append("ACCOUNT_LINE MUST NOT 把卡种词写成必需")
    if "let(::stripCardKind)" not in insp2:
        e.append("Inspector 未复用 stripCardKind")
    icon = C("app/src/main/java/com/zwz/offlineledger/ui/assets/AccountIconCatalog.kt")
    if "stripCardKind" not in icon:
        e.append("AccountIconCatalog.iconKeyFor 未接卡种词归一")
    for tp in ["app/src/test/java/com/zwz/offlineledger/core/AccountNameNormalizerTest.kt",
               "app/src/test/java/com/zwz/offlineledger/backup/csv/AccountCsvMatchTest.kt"]:
        if not (ROOT / tp).exists():
            e.append("缺单测：" + tp)
        elif "第 98 批" not in (ROOT / tp).read_text(encoding="utf-8") and tp.endswith("AccountCsvMatchTest.kt"):
            e.append("AccountCsvMatchTest 缺第 98 批用例")

    # ---- 第 100 批：微信剪贴板半自动草稿 ----
    insp3 = C("app/src/main/java/com/zwz/offlineledger/core/intake/TextIntakeInspector.kt")
    for k in ["isWechatExpense(", "isWechatTransfer(", "parseWechatExpense(",
              "wechatTransferPreview(", '"wechat"', "YUAN_MONEY",
              "uuuu年M月d日 HH:mm:ss", "WECHAT_TRANSFER_STATUS",
              "findWechatOrderId(", "amountNeedsReview"]:
        if k not in insp3:
            e.append("Inspector 缺第 100 批能力：" + k)
    wx = insp3.split("private fun parseWechatExpense(")[-1].split("private fun ")[0]
    if "readyForAutoCommit = false" not in wx:
        e.append("微信消费 MUST NOT 自动落库（金额是图片，永远只到草稿）")
    wxid = insp3.split("private fun findWechatOrderId(")[-1].split("private fun ")[0]
    if "商户单号" in wxid:
        e.append("幂等键 MUST NOT 取商户单号")
    act3 = C("app/src/main/java/com/zwz/offlineledger/ui/intake/TextIntakeActivity.kt")
    for k in ["ACTION_CLIPBOARD_INTAKE", "readClipboard(", "reloadClipboard(",
              '"clipboard"', "从剪贴板识别", "primaryClip"]:
        if k not in act3:
            e.append("Activity 缺第 100 批剪贴板入口：" + k)
    if "OnPrimaryClipChangedListener" in act3 or "OnPrimaryClipChangedListener" in insp3:
        e.append("MUST NOT 注册后台剪贴板监听")
    sh = C("app/src/main/res/xml/shortcuts.xml")
    if "clipboard_intake" not in sh or "ACTION_CLIPBOARD_INTAKE" not in sh:
        e.append("缺桌面「剪贴板记账」静态 shortcut")
    st = C("app/src/main/res/values/strings.xml")
    if "shortcut_clipboard_short" not in st:
        e.append("缺剪贴板 shortcut 标签")
    wxtest = ROOT / "app/src/test/java/com/zwz/offlineledger/core/intake/WechatTextIntakeTest.kt"
    if not wxtest.is_file():
        e.append("缺 WechatTextIntakeTest.kt")
    else:
        wt = wxtest.read_text(encoding="utf-8")
        for k in ["all four wechat expense", "merchant order number", "transfer and receive",
                  "discount arithmetic", "alipay path is untouched", "第 100 批"]:
            if k not in wt:
                e.append("微信单测缺场景：" + k)
    pd = C("docs/自动记账规则生成提示词.md")
    for k in ["微信", "剪贴板", "金额是图片", "资金流转"]:
        if k not in pd:
            e.append("提示词文档未登记微信剪贴板口径：" + k)
    for p2, k2 in [("openspec/project.md", "第 100 批"),
                   ("docs/页面优化经验与避坑指南.md", "§7.80"),
                   ("openspec/changes/archive/2026-12-04-text-intake-diagnosis/tasks.md", "第 100 批")]:
        if k2 not in C(p2):
            e.append("文档未登记：" + p2)

    # ---- 第 101 批：一点即达入口 + 剪贴板时序 + 草稿选择器 ----
    man2 = C("app/src/main/AndroidManifest.xml")
    for k in ["activity-alias", ".ClipboardIntakeAlias",
              'android:targetActivity=".ui.intake.TextIntakeActivity"',
              "android.intent.action.MAIN", "android.intent.category.LAUNCHER"]:
        if k not in man2:
            e.append("Manifest 缺第 101 批独立桌面图标：" + k)
    act4 = C("app/src/main/java/com/zwz/offlineledger/ui/intake/TextIntakeActivity.kt")
    for k in ["override fun onResume()", "override fun onNewIntent(", "maybeReadClipboard(",
              "clipboardPending", "clipboardConsumed", "lockCleared", '"clipboard_pending"',
              '"读取中"', "isClipboardLaunch(", "ALIAS_CLASS",
              "从剪贴板识别", "CategorySelectDialog(", "AccountSelectDialog(",
              "categoryTouched", "importSource = importSource.trim()", "categoriesForPicker(", "accountsForPicker(",
              "matchAccountId(", "inferCategoryId(d.counterparty"]:
        if k not in act4:
            e.append("Activity 缺第 101 批能力：" + k)
    # 剪贴板 MUST NOT 在 extract() 里同步读（onCreate 阶段窗口无焦点，必空）
    ex = act4.split("fun extract(context: Context")[1].split("fun copyRaw(")[0]
    if "readClipboard(context)" in ex:
        e.append("extract() MUST NOT 在 onCreate 阶段读剪贴板；必须返回 clipboard_pending")
    if "OnPrimaryClipChangedListener" in act4:
        e.append("MUST NOT 注册后台剪贴板监听")
    models = C("app/src/main/java/com/zwz/offlineledger/core/intake/TextIntakeModels.kt")
    for k in ["val categoryId: Long? = null", "val categoryTouched: Boolean = false",
              "val accountId: Long? = null"]:
        if k not in models:
            e.append("TextIntakeCommitDraft 缺第 101 批字段：" + k)
    repo3 = C("app/src/main/java/com/zwz/offlineledger/data/repository/LedgerRepository.kt")
    for k in ["suspend fun categoriesForPicker(", "suspend fun accountsForPicker(",
              "suspend fun matchAccountId(", "resolvedAccountId", "draft.accountId != null",
              "draft.categoryTouched ->", "fromAccountId = resolvedAccountId"]:
        if k not in repo3:
            e.append("Repository 缺第 101 批能力：" + k)
    # 账户校验 MUST 移进「无 accountId」分支，不能无条件拦死零钱通
    guard = repo3.split("suspend fun commitTextIntake(")[1].split("val resolvedAccountId")[0]
    guard_code = "\\n".join(
        line for line in guard.splitlines()
        if not line.lstrip().startswith("//") and not line.lstrip().startswith("*")
    )
    if "账户信息缺失" in guard_code:
        e.append("「账户信息缺失」校验 MUST 只在无 accountId 时生效")
    ed = C("app/src/main/java/com/zwz/offlineledger/ui/record/RecordEditorDialog.kt")
    for k in ["剪贴板记账", "TextIntakeActivity.ACTION_CLIPBOARD_INTAKE"]:
        if k not in ed:
            e.append("记一笔页顶部缺剪贴板入口：" + k)
    dp = ROOT / "app/src/test/java/com/zwz/offlineledger/core/intake/TextIntakeDraftPickerTest.kt"
    if not dp.is_file():
        e.append("缺 TextIntakeDraftPickerTest.kt")
    else:
        dt = dp.read_text(encoding="utf-8")
        for k in ["inspector keeps picker fields empty", "clearing category is distinguishable",
                  "copy carries explicit account", "第 101 批"]:
            if k not in dt:
                e.append("草稿选择器单测缺场景：" + k)
    for p3, k3 in [("openspec/project.md", "第 101 批"),
                   ("docs/页面优化经验与避坑指南.md", "§7.81"),
                   ("openspec/changes/archive/2026-12-04-text-intake-diagnosis/tasks.md", "第 101 批")]:
        if k3 not in C(p3):
            e.append("文档未登记：" + p3)

        # ---- 第 107 批：文本分类结构化可配列表 ----
    act107 = C("app/src/main/java/com/zwz/offlineledger/ui/intake/TextIntakeActivity.kt")
    for k in ["TextCategoryConfig.migrateFromPatch", "textCategoryEntries",
              "effectivePatch", "handBudget", "文本分类规则（按原文关键词预填分类）",
              "+ 添加", "buildPath(rootName, c.tileName)", "其他规则增补（手写一行词）"]:
        if k not in act107:
            e.append("Activity 缺第 107 批结构化规则能力：" + k)
    if "TextIntakeRules.withPatch(rulePatch)" in act107:
        e.append("第 107 批 MUST 用 effectivePatch，不能只吃手写 patch")
    set107 = C("app/src/main/java/com/zwz/offlineledger/ui/settings/SettingsScreen.kt")
    if 'title = "自动记账"' not in set107:
        e.append("第 107 批设置一级菜单 MUST 去掉「/ 文本诊断」")
# ---- 第 128 批：草稿来源可编辑 / 前台会话重读（MUST NOT 唯一依赖 onNewIntent） ----
    act128 = C("app/src/main/java/com/zwz/offlineledger/ui/intake/TextIntakeActivity.kt")
    for k in ["override fun onPause()", "foregroundSession",
              "clipboardRelaunchArmed", "lastClipboardSession",
              "clipboardPending = false", "importSource = importSource.trim()",
              '来源名（可改，如 京东）', '交易编号 / 订单号（可改）',
              '来源名不能为空']:
        if k not in act128:
            e.append("Activity 缺第 128 批能力：" + k)
    draft = act128.split("private fun DraftForm(", 1)[-1]
    if "readOnly = true" in draft:
        e.append("第 128 批草稿页来源号 MUST NOT 仍是只读")
    if "importSource = importSource.trim()" not in draft:
        e.append("草稿保存 MUST 写回改过的来源名")
    ni = act128.split("override fun onNewIntent(", 1)[-1].split(
        "private fun maybeReadClipboard(", 1)[0]
    if "clipboardRelaunchArmed = true" not in ni:
        e.append("onNewIntent 剪贴板分支未置 armed")
    if "window.decorView.post { maybeReadClipboard() }" not in ni:
        e.append("onNewIntent MUST 用 decorView.post 落到窗口持焦点之后")
    if "            maybeReadClipboard()" in ni:
        e.append("onNewIntent MUST NOT 同步读剪贴板")

# ---- 第 102 批：整数金额 / 桌面图标可进 / 返回主账本 / 文本特征分类 ----
    man5 = C("app/src/main/AndroidManifest.xml")
    for k in ['android:launchMode="singleTask"',
              'android:taskAffinity="com.zwz.offlineledger.intake"']:
        if k not in man5:
            e.append("Manifest 缺第 102 批启动配置：" + k)
    act5 = C("app/src/main/java/com/zwz/offlineledger/ui/intake/TextIntakeActivity.kt")
    for k in ["OnBackPressedCallback", "goBackToMain()", "← 返回主账本",
              "lastLaunchWasClipboard", "resolveCategoryByPath(d.textCategoryLabel)",
              'error = "金额格式不对（支持 12 / 12.5 / 12.50）"',
              "文本分类 原文关键词 = 一级分类 > 二级分类", "只允许这五种格式",
              "文本特征分类（默认）", "override fun onNewIntent"]:
        if k not in act5:
            e.append("Activity 缺第 102 批能力：" + k)
    if 'val ex = extract(this, intent)' not in act5:
        e.append("onNewIntent MUST 同时处理非剪贴板启动（第二次分享）")
    ins3 = C("app/src/main/java/com/zwz/offlineledger/core/intake/TextIntakeInspector.kt")
    for k in ["private val MONEY_PARSE", "private val PLATE", "fun matchTextCategory(",
              'frac.length == 1', "textCategoryLabel = hit"]:
        if k not in ins3:
            e.append("Inspector 缺第 102 批能力：" + k)
    # 用行级片段判，避免本脚本源码与 Kotlin 源码之间的双重反斜杠转义。
    parse_line = next((l for l in ins3.splitlines() if "private val MONEY_PARSE" in l), "")
    money_line = next((l for l in ins3.splitlines() if "private val MONEY_LINE" in l), "")
    if "d{1,2}" not in parse_line or "(?:" not in parse_line:
        e.append("MONEY_PARSE 必须支持整数与 1 位小数（手输口径）")
    # 原文金额抽取 MUST 仍严格两位小数，不能跟着放宽
    if "d{2}" not in money_line or "d{1,2}" in money_line or "-?" not in money_line:
        e.append("MONEY_LINE MUST NOT 放宽（原文金额护栏）")
    rules3 = C("app/src/main/java/com/zwz/offlineledger/core/intake/TextIntakeRules.kt")
    for k in ["TEXT_CATEGORY", "textCategoryRules", "TextIntakeRuleSet(status, discount, noise, category, textCategory)",
              '"停车" to "养车 > 停车"', '"车牌号" to "养车 > 停车"']:
        if k not in rules3:
            e.append("规则集缺第 102 批能力：" + k)
    models3 = C("app/src/main/java/com/zwz/offlineledger/core/intake/TextIntakeModels.kt")
    for k in ["val textCategoryRules: Map<String, String>", "val textCategoryLabel: String?"]:
        if k not in models3:
            e.append("Model 缺第 102 批字段：" + k)
    repo5 = C("app/src/main/java/com/zwz/offlineledger/data/repository/LedgerRepository.kt")
    for k in ["suspend fun resolveCategoryByPath(", "val textCategory = resolveCategoryByPath(",
              "textCategory != null ->"]:
        if k not in repo5:
            e.append("Repository 缺第 102 批能力：" + k)
    doc5 = C("docs/自动记账规则生成提示词.md")
    for k in ["文本分类 原文关键词 = 一级分类 > 二级分类", "五种格式", "五种指令",
              "车牌号", "文本分类 停车场 = 养车 > 停车", "独立桌面图标「剪贴板记账」"]:
        if k not in doc5:
            e.append("提示词文档未同步第 102 批：" + k)
    spec5 = C("openspec/changes/archive/2026-12-04-text-intake-diagnosis/specs/reporting-ui/spec.md")
    for k in ["五种人读指令", "文本特征分类"]:
        if k not in spec5:
            e.append("delta spec 未同步第 102 批：" + k)
    tc = ROOT / "app/src/test/java/com/zwz/offlineledger/core/intake/TextCategoryRulesTest.kt"
    if not tc.is_file():
        e.append("缺 TextCategoryRulesTest.kt")
    else:
        tt = tc.read_text(encoding='utf-8')
        for k in ["default rules hit parking keyword", "same key overrides default",
                  "manual amount accepts integer", "from injects text category",
                  "第 102 批"]:
            if k not in tt:
                e.append("文本分类单测缺场景：" + k)
    for p5, k5 in [("openspec/project.md", "第 102 批"),
                   ("docs/页面优化经验与避坑指南.md", "§7.82"),
                   ("openspec/changes/archive/2026-12-04-text-intake-diagnosis/tasks.md", "第 102 批")]:
        if k5 not in C(p5):
            e.append("文档未登记：" + p5)

    # ---- 第 130 批：微信原文优惠随草稿保留（MUST NOT 再硬编码 null） ----
    ins130 = C("app/src/main/java/com/zwz/offlineledger/core/intake/TextIntakeInspector.kt")
    wx130 = ins130.split("private fun parseWechatExpense(")[-1].split("private fun ")[0]
    if "discountCents = null," in wx130:
        e.append("第 130 批：微信优惠 MUST NOT 再被硬编码丢弃")
    for k in ("var discountCents: Long? = null", "discountCents = dc",
              "discountCents = discountCents,"):
        if k not in wx130:
            e.append("Inspector 缺第 130 批优惠保留：" + k)
    # 微信仍永远只到草稿：本批 MUST NOT 放宽金额门槛
    if "readyForAutoCommit = false" not in wx130:
        e.append("微信 MUST 仍永远只到草稿（金额是图片）")
    act130 = C("app/src/main/java/com/zwz/offlineledger/ui/intake/TextIntakeActivity.kt")
    for k in ("账单金额（原价）", "实付（上方金额）", "清除优惠",
              "discountCleared", "clearDiscount", '"实付" to'):
        if k not in act130:
            e.append("Activity 缺第 130 批要素：" + k)
    model130 = C("app/src/main/java/com/zwz/offlineledger/core/intake/TextIntakeModels.kt")
    if "第 130 批" not in model130:
        e.append("TextIntakeModels 未登记第 130 批口径")
    wxt130 = ROOT / "app/src/test/java/com/zwz/offlineledger/core/intake/WechatTextIntakeTest.kt"
    wt130 = wxt130.read_text(encoding="utf-8")
    for k in ("assertEquals(800L, d.discountCents)",
              "wechat discount text with mixed words keeps discountCents",
              "assertEquals(500L, d.discountCents)",
              "中行财富节5元优惠￥5.00"):
        if k not in wt130:
            e.append("微信单测缺第 130 批场景：" + k)
    dpt130 = ROOT / "app/src/test/java/com/zwz/offlineledger/core/intake/TextIntakeDraftPickerTest.kt"
    if "assertEquals(800L, d.discountCents)" not in dpt130.read_text(encoding="utf-8"):
        e.append("TextIntakeDraftPickerTest 未翻转第 100 批断言")
    if "assertNull(d.discountCents)" in wt130 or "assertNull(d.discountCents)" in dpt130.read_text(encoding="utf-8"):
        e.append("第 100 批 assertNull(d.discountCents) 仍残留")
    spec130 = C("openspec/changes/archive/2026-12-04-text-intake-diagnosis/specs/reporting-ui/spec.md")
    if "第 130 批" not in spec130 or "单向「清除优惠」" not in spec130:
        e.append("reporting-ui delta 未登记第 130 批")
    for p130, k130 in [("openspec/project.md", "第 130 批"),
                       ("docs/页面优化经验与避坑指南.md", "§7.111"),
                       ("docs/自动记账规则生成提示词.md", "第 130 批"),
                       ("openspec/changes/archive/2026-12-04-text-intake-diagnosis/tasks.md", "第 130 批"),
                       ("openspec/changes/archive/2026-12-04-add-discount-and-fee/tasks.md", "真机回填（2026-12-03）")]:
        if k130 not in C(p130):
            e.append("文档未登记第 130 批：" + p130)
    if not gradle_matches():
        e.append("版本号未升 " + EXPECTED_VERSION)

    # ---- 第 160 批：支付宝生活缴费「创建时间」多标签（真机样本回归） ----
    ins160 = C("app/src/main/java/com/zwz/offlineledger/core/intake/TextIntakeInspector.kt")
    for k in ['"支付时间", "创建时间", "交易时间", "付款时间", "扣款时间", "完成时间"',
              "DATE_TIME_LINE.matches(it)", "firstOrNull { it.isNotBlank() }.orEmpty()"]:
        if k not in ins160:
            e.append("Inspector 缺第 160 批多时间标签锚点：" + k)
    # 严格秒级格式 MUST NOT 放宽：剥注释后取定义行锁死。
    dt_line = next((l for l in ins160.splitlines()
                    if "private val DATE_TIME_LINE" in l and not l.lstrip().startswith("*")), "")
    if dt_line.count("d{2}") < 5 or not dt_line.rstrip().endswith('$\")'):
        e.append("DATE_TIME_LINE MUST 仍严格到秒且锚定行尾")
    # 反面：旧单标签直接赋值 MUST 清除（注释里的留痕不算）。
    def strip_kotlin_comments(text):
        out = []
        for line in text.splitlines():
            st = line.lstrip()
            if st.startswith("*") or st.startswith("/*") or st.startswith("//"):
                continue
            out.append(line.split("//", 1)[0])
        return "\n".join(out)
    if 'val dtText = findValueAfterLabel(clean, "支付时间", 5)' in strip_kotlin_comments(ins160):
        e.append("第 160 批：dtText MUST NOT 仍只认「支付时间」单标签")
    t160 = C("app/src/test/java/com/zwz/offlineledger/core/intake/TextIntakeInspectorTest.kt")
    for k in ["creation time label is accepted for water utility bill",
              "creation time label is accepted for gas utility bill",
              "payment time wins when both labels exist",
              "strict datetime format is not relaxed by order id",
              "2026120600003001460009635492", "2026120600003001460009639088"]:
        if k not in t160:
            e.append("单测缺第 160 批真机样本/护栏：" + k)
    for p160, k160 in [("openspec/project.md", "第 160 批"),
                       ("docs/真机验收待确认清单.md", "第 160 批")]:
        if k160 not in C(p160):
            e.append("文档未登记第 160 批：" + p160)

    # ---- 第 197 批：支付宝一屏多项优惠按整数分合计（真机样本回归） ----
    ins197 = C("app/src/main/java/com/zwz/offlineledger/core/intake/TextIntakeInspector.kt")
    for k in ["findFirstDiscountMoneyIndex", "usedMoneyIdx", "discountPartCount",
              "discountIdxs", 'centsToYuanText(partCents.sum())',
              "检测到多项优惠", "MONEY_LINE.matches(l) && l.startsWith(\"-\")"]:
        if k not in ins197:
            e.append("Inspector 缺第 197 批多项优惠锚点：" + k)
    # 旧「只取第一条优惠词后的第一个金额」通道 MUST NOT 复活；
    # 算术护栏、主金额锚点、落入 ExtraAmountRules 的规则一条不放宽。
    if "findFirstMoneyAfter" in ins197:
        e.append("第 197 批：单条优惠抽取 findFirstMoneyAfter MUST NOT 复活")
    for k in ["原价 / 优惠 / 实付算术不成立", "ExtraAmountRules.validate",
              "未找到负号主金额", "readyForAutoCommit = ready"]:
        if k not in ins197:
            e.append("第 197 批护栏被放宽：" + k)
    t197 = C("app/src/test/java/com/zwz/offlineledger/core/intake/TextIntakeInspectorTest.kt")
    for k in ["multi discount block sums to discountCents and stays strict ready",
              "multi discount with missing amount still degrades to draft",
              "single discount keeps original negative amount text",
              "2026122222001455461411136942", "assertEquals(30L, d.discountCents)"]:
        if k not in t197:
            e.append("单测缺第 197 批真机样本/护栏：" + k)
    for p197, k197 in [("openspec/project.md", "第 197 批"),
                       ("docs/真机验收待确认清单.md", "第 197 批"),
                       ("docs/自动记账规则生成提示词.md", "多项优惠")]:
        if k197 not in C(p197):
            e.append("文档未登记第 197 批：" + p197)

    if e:
        print("check_text_intake: FAIL")
        for x in e:
            print("  -", x)
        return 1
    print("check_text_intake: PASS（B 方案 / 严格充分条件 / 规则覆盖层 / 自动落库 / "
          "撤销 / 去重 / 留痕 / 文档 / 第160批创建时间多标签 / 第197批多项优惠合计）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
