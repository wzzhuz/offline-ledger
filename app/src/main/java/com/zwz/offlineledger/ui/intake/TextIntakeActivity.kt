package com.zwz.offlineledger.ui.intake

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.net.Uri
import android.view.WindowManager
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import com.zwz.offlineledger.MainActivity
import com.zwz.offlineledger.core.AppFacts
import com.zwz.offlineledger.core.ocr.OcrImageInput
import com.zwz.offlineledger.core.ocr.OcrEngineProvider
import com.zwz.offlineledger.core.ocr.OcrEngine
import com.zwz.offlineledger.core.ocr.OcrResult
import com.zwz.offlineledger.core.ocr.OcrSourcePolicy
import com.zwz.offlineledger.core.intake.TextIntakeCommitDraft
import com.zwz.offlineledger.core.intake.TextIntakeCommitOutcome
import com.zwz.offlineledger.core.intake.TextIntakeInspector
import com.zwz.offlineledger.core.intake.TextIntakeRules
import com.zwz.offlineledger.core.intake.TextCategoryConfig
import com.zwz.offlineledger.core.intake.TextCategoryEntry
import com.zwz.offlineledger.core.prefs.LedgerPrefs
import com.zwz.offlineledger.data.local.entity.AccountEntity
import com.zwz.offlineledger.data.local.entity.CategoryEntity
import com.zwz.offlineledger.data.model.RecordType
import com.zwz.offlineledger.data.repository.LedgerRepository
import com.zwz.offlineledger.ui.assets.accountBaseLabel
import com.zwz.offlineledger.ui.components.AccountSelectDialog
import com.zwz.offlineledger.ui.components.AmountMask
import com.zwz.offlineledger.ui.components.CategorySelectChoice
import com.zwz.offlineledger.ui.components.CategorySelectDialog
import com.zwz.offlineledger.ui.lock.AppLockScreen
import com.zwz.offlineledger.ui.theme.LedgerColors
import com.zwz.offlineledger.ui.theme.LedgerTheme
import dagger.hilt.android.AndroidEntryPoint
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

private data class UiStatus(val kind: String, val message: String, val recordId: Long? = null)

/**
 * 第 89 批：系统文本选择菜单 / 分享选择器 / 设置页共用的自动记账页。
 *
 * 三条硬约束：
 * - 写事务 MUST 跑在 Activity 的 lifecycleScope，MUST NOT 跑在 LaunchedEffect /
 *   rememberCoroutineScope 里（composition 离开会 cancel，第 88 批「写入失败
 *   The coroutine scope left the composition」即此坑）。
 * - CancellationException MUST 原样抛出，MUST NOT 被包装成「写入失败」。
 * - 页面分三区：本次结果 / 规则与试解析 / 记录。外部入口默认落在「本次结果」，
 *   结果条置顶且常驻，失败原因第一屏可见。
 */
@AndroidEntryPoint
class TextIntakeActivity : FragmentActivity() {

    @Inject lateinit var repository: LedgerRepository

    private lateinit var prefs: LedgerPrefs
    private var source: String = ACTION_DEBUG
    private var initialRaw: String = ""
    private var autoCommitStarted = false
    /** 第 154 批：截图 OCR 来源一律仅草稿，永不自动落库。 */
    private var ocrForcedManual = false
    private var ocrPendingUri: Uri? = null
    private var ocrStarted = false
    private var ocrEngine: OcrEngine? = null
    private val ocrRawText = mutableStateOf("")
    private val ocrNotice = mutableStateOf("")

    /** Activity 级 snapshot state：由 lifecycleScope 写，Compose 只读订阅。 */
    private val intakeStatus = mutableStateOf<UiStatus?>(null)
    private val intakeLog = mutableStateOf("")
    private val activeDraft = mutableStateOf<TextIntakeCommitDraft?>(null)
    /** 第 100 批：Activity 级原文 state，兜底按钮可重新写入并触发处理。 */
    private val rawTextState = mutableStateOf("")
    /** 第 101 批：草稿页选择器数据源，Activity 级 state，Compose 只读订阅。 */
    private val pickerCategories = mutableStateOf(emptyList<CategoryEntity>())
    private val pickerAccounts = mutableStateOf(emptyList<AccountEntity>())
    /** 剪贴板启动 MUST 等窗口持焦点后再读，MUST NOT 在 onCreate 读。 */
    private var clipboardPending = false
    private var clipboardConsumed = false
    private var lockCleared = false
    /** 第 102 批：最近一次启动是否来自剪贴板/桌面图标，决定返回键是否回主账本。 */
    private var lastLaunchWasClipboard = false
    /** 第 128 批：onPause 递增的前台会话号，供 onResume 判断「是不是新的一次唤起」。 */
    private var foregroundSession = 0
    private var lastClipboardSession = -1
    /** 第 128 批：onNewIntent 只置位，MUST NOT 在窗口持焦点前同步读剪贴板。 */
    private var clipboardRelaunchArmed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = LedgerPrefs(this)
        val extracted = extract(this, intent)
        val sharedImage = imageUri(intent)
        if (sharedImage != null) {
            // 第 154 批：截图分享一律只到草稿，永不走自动落库。
            ocrForcedManual = true
            ocrPendingUri = sharedImage
            ocrStarted = false
            clipboardPending = false
            source = OcrSourcePolicy.SOURCE_OCR
            initialRaw = ""
            rawTextState.value = ""
            autoCommitStarted = true
            intakeStatus.value = UiStatus(
                "识别中",
                "正在本地识别截图，结果只作草稿，金额需人工确认。",
            )
        } else {
            clipboardPending = extracted.first == "clipboard_pending"
            source = if (clipboardPending) "clipboard" else extracted.first
            initialRaw = extracted.second
            rawTextState.value = initialRaw
        }
        intakeLog.value = prefs.textIntakeLog
        // 第 107 批：旧版把「文本分类」手写进 patch，首次启动一次性收进结构化列表，
        // 并从 patch 剥离。之后列表是唯一入口，MUST NOT 每次组合都重复迁移。
        if (prefs.textIntakeTextCategoryRules.isBlank()) {
            val (migrated, cleaned) = TextCategoryConfig.migrateFromPatch(prefs.textIntakeRulePatch)
            val seed = migrated.ifEmpty { TextCategoryConfig.defaults() }
            prefs.textIntakeTextCategoryRules = TextCategoryConfig.encode(seed)
            if (cleaned != prefs.textIntakeRulePatch) prefs.textIntakeRulePatch = cleaned
        }
        lockCleared = !prefs.appLockEnabled
        lastLaunchWasClipboard = clipboardPending || isClipboardLaunch(intent)
        // 第 102 批：从桌面图标/剪贴板进来时，系统返回键回主账本而不是直接退桌面；
        // 从分享 / PROCESS_TEXT 进来保持 finish，回到原 App。
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (lastLaunchWasClipboard) goBackToMain() else finish()
            }
        })

        LedgerColors.applyReverseColors(prefs.reverseColors)
        AmountMask.hidden = prefs.hideAmounts
        applyFlagSecure(prefs.flagSecureEnabled)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT

        if (sharedImage != null) {
            // 应用锁未开时立刻识别；开锁时由 AppLockScreen 的 onUnlocked 触发。
            // 锁屏期间 MUST NOT 发起 OCR 推理。
            if (!prefs.appLockEnabled) startOcr()
        } else if (clipboardPending) {
            // 中间态：别再闪一下「未收到文本」误导人。
            intakeStatus.value = UiStatus("读取中", "正在读取剪贴板…（拿到窗口焦点后自动识别）")
        } else if (!prefs.appLockEnabled) {
            // 未开应用锁时立刻触发；开锁时由 AppLockScreen 的 onUnlocked 触发。
            // 两者都只调一次，且完全不依赖 composition coroutine。
            triggerAutoCommit()
        }

        lifecycleScope.launch {
            pickerCategories.value = runCatching {
                repository.categoriesForPicker(RecordType.EXPENSE)
            }.getOrDefault(emptyList())
            pickerAccounts.value = runCatching {
                repository.accountsForPicker()
            }.getOrDefault(emptyList())
        }

        setContent {
            LedgerTheme {
                var unlocked by remember { mutableStateOf(!prefs.appLockEnabled) }
                var rawText by rawTextState
                var testInput by remember { mutableStateOf(initialRaw) }
                var manualMode by remember { mutableStateOf(source == ACTION_DEBUG) }
                var rulePatch by remember { mutableStateOf(prefs.textIntakeRulePatch.take(TextIntakeRules.MAX_PATCH_CHARS)) }
                var autoEnabled by remember { mutableStateOf(prefs.textIntakeAutoCommitEnabled) }
                var tab by remember { mutableStateOf(if (source == ACTION_DEBUG) 1 else 0) }
                // 第 107 批：结构化「文本分类」列表，点 + 增删，不再手打语法。
                var textCategoryEntries by remember {
                    mutableStateOf(TextCategoryConfig.decode(prefs.textIntakeTextCategoryRules))
                }
                /** null = 关闭；first = 被编辑的原 key（null 表示新增）；second = 初值。 */
                var tcDialog by remember { mutableStateOf<Pair<String?, TextCategoryEntry>?>(null) }
                var tcKeyword by remember { mutableStateOf("") }
                var tcPath by remember { mutableStateOf("") }
                var tcShowCategorySheet by remember { mutableStateOf(false) }
                var tcError by remember { mutableStateOf("") }
                /** 列表写回 LedgerPrefs 的唯一出口，MUST NOT 直接改 state 不落盘。 */
                val persistEntries: (List<TextCategoryEntry>) -> Unit = { next ->
                    textCategoryEntries = next
                    prefs.textIntakeTextCategoryRules = TextCategoryConfig.encode(next)
                }
                // 第 97 批：落库后一键改分类 / 补全对方名，不用跳明细编辑。
                var showCategoryEditor by remember { mutableStateOf(false) }
                var categoryOptions by remember { mutableStateOf(emptyList<Pair<Long, String>>()) }
                var shortcutMessage by remember { mutableStateOf("") }

                val lifecycleOwner = LocalLifecycleOwner.current
                // 结构化行追加在手写 patch 之后：同名 key 由列表优先，
                // 默认基线被删时生成的「= 留空」也能盖住代码里的默认规则。
                // withPatch 内部会 take(MAX_PATCH_CHARS)，MUST 给结构化行留足预算，
                // 否则手写规则写多了会把列表整体截掉、静默失效。
                val structuredLines = TextCategoryConfig.toPatchLines(textCategoryEntries)
                val handBudget = (TextIntakeRules.MAX_PATCH_CHARS - structuredLines.length - 1)
                    .coerceAtLeast(0)
                val effectivePatch = rulePatch.take(handBudget) + "\n" + structuredLines
                val patchResult = remember(rulePatch, textCategoryEntries) {
                    TextIntakeRules.withPatch(effectivePatch)
                }
                val rules = patchResult.rules
                val external = initialRaw.isNotBlank() && source != ACTION_DEBUG
                val previewSource = if (manualMode) ACTION_DEBUG else source
                val previewText = if (manualMode) testInput else rawText
                val preview = TextIntakeInspector.from(previewSource, previewText, rules)
                val status = intakeStatus.value
                val logText = intakeLog.value
                val draft = activeDraft.value ?: preview.commitDraft

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_PAUSE && prefs.appLockEnabled) {
                            unlocked = false
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                Surface(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
                        if (!unlocked) {
                            AppLockScreen(
                                prefs = prefs,
                                onUnlocked = {
                                    unlocked = true
                                    lockCleared = true
                                    if (clipboardPending) maybeReadClipboard()
                                    else if (ocrPendingUri != null) startOcr()
                                    else triggerAutoCommit()
                                },
                                onPrefsChanged = { applyFlagSecure(prefs.flagSecureEnabled) },
                            )
                        } else {
                            Column(modifier = Modifier.fillMaxSize()) {
                                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                    Text("自动记账", style = MaterialTheme.typography.headlineSmall)
                                    Row {
                                        TextButton(onClick = { this@TextIntakeActivity.goBackToMain() }) {
                                            Text("← 返回主账本")
                                        }
                                        TextButton(onClick = { reloadClipboard() }) {
                                            Text("从剪贴板识别")
                                        }
                                    }
                                    Text(
                                        "原文只在内存；规则与结果摘要不含原文，且已排除系统备份。",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                TabRow(selectedTabIndex = tab) {
                                    listOf("本次结果", "规则与试解析", "记录").forEachIndexed { i, title ->
                                        Tab(
                                            selected = tab == i,
                                            onClick = { tab = i },
                                            text = { Text(title, style = MaterialTheme.typography.labelMedium) },
                                        )
                                    }
                                }
                                val scroll = rememberScrollState()
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(16.dp)
                                        .verticalScroll(scroll),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    when (tab) {
                                        // ── 分区 1：本次结果（外部入口默认落这里） ──
                                        0 -> {
                                            ResultBanner(
                                                status = status,
                                                rawCount = rawText.length,
                                                sourceLabel = sourceText(source),
                                                external = external,
                                                autoEnabled = autoEnabled,
                                                manualMode = manualMode,
                                                ocrMode = source == OcrSourcePolicy.SOURCE_OCR,
                                            )
                                            if (source == OcrSourcePolicy.SOURCE_OCR) {
                                                OcrRawTextCard(
                                                    text = ocrRawText.value,
                                                    notice = ocrNotice.value,
                                                )
                                            }
                                            if (status?.kind == "INSERTED" && status.recordId != null) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Button(onClick = { undo(status.recordId!!) }) {
                                                        Text("撤销这笔")
                                                    }
                                                    TextButton(onClick = {
                                                        showCategoryEditor = !showCategoryEditor
                                                    }) { Text("改分类") }
                                                    TextButton(onClick = {
                                                        val id = status.recordId!!
                                                        lifecycleScope.launch {
                                                            val target = runCatching {
                                                                repository.completionTargetFor(
                                                                    draft?.counterparty.orEmpty()
                                                                )
                                                            }.getOrNull()
                                                            if (target == null) {
                                                                shortcutMessage = "已是标准名，或多个候选需人工确认（数据与备份 → 对方名称补全）"
                                                            } else {
                                                                val n = repository.completeCounterparty(
                                                                    draft?.counterparty.orEmpty(), target
                                                                )
                                                                shortcutMessage = "已把 $n 笔补全为「$target」"
                                                                intakeStatus.value =
                                                                    UiStatus("INSERTED", status.message, id)
                                                            }
                                                        }
                                                    }) { Text("补全对方名") }
                                                }
                                                if (showCategoryEditor) {
                                                    LaunchedEffect(showCategoryEditor) {
                                                        categoryOptions = runCatching {
                                                            repository.rootCategoriesForType(RecordType.EXPENSE)
                                                        }.getOrDefault(emptyList())
                                                    }
                                                    Text(
                                                        "改成（一级分类）：",
                                                        style = MaterialTheme.typography.labelMedium,
                                                    )
                                                    categoryOptions.chunked(3).forEach { group ->
                                                        Row {
                                                            group.forEach { (cid, name) ->
                                                                TextButton(onClick = {
                                                                    val id = status.recordId!!
                                                                    lifecycleScope.launch {
                                                                        val ok = runCatching {
                                                                            repository.updateRecordCategory(id, cid)
                                                                        }.getOrDefault(false)
                                                                        if (ok) {
                                                                            shortcutMessage = "分类已改为「$name」"
                                                                            showCategoryEditor = false
                                                                        } else {
                                                                            shortcutMessage = "改分类失败，请到明细里修改"
                                                                        }
                                                                    }
                                                                }) { Text(name) }
                                                            }
                                                        }
                                                    }
                                                }
                                                if (shortcutMessage.isNotBlank()) {
                                                    Text(
                                                        shortcutMessage,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            }
                                            if (draft != null &&
                                                (status == null || status.kind == "DRAFT" ||
                                                    status.kind == "REJECTED" || status.kind == "DUPLICATE")
                                            ) {
                                                InfoCard("本次识别摘要", listOf(
                                                    "实付" to (if (draft.amountYuan.isBlank()) "未给出，请在下方填"
                                                        else "${draft.amountYuan} 元" +
                                                            (if (draft.amountNeedsReview) "（由原价−优惠推导，需核对）" else "")),
                                                    "状态" to draft.statusWord.ifEmpty { "未找到" },
                                                    "时间" to (if (draft.timestamp > 0L)
                                                        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                                                            .format(Date(draft.timestamp))
                                                    else draft.localDate.toString()),
                                                    "账户" to (if (draft.cardLast4.isBlank())
                                                        draft.accountName.ifEmpty { "待选" }
                                                    else "${draft.accountName}(${draft.cardLast4})"),
                                                    "收款方" to draft.counterparty.ifEmpty { "未找到" },
                                                    "分类" to (draft.categoryRoot ?: "未映射，留空"),
                                                    "来源号尾号" to draft.sourceId.takeLast(6),
                                                ).let { rows ->
                                                    // 第 130 批：微信原文优惠不再丢，三行术语与第 129 批一致。
                                                    if (draft.discountCents != null && draft.discountYuan.isNotBlank()) rows +
                                                        listOf(
                                                            "账单金额（原价）" to "${draft.originalYuan} 元",
                                                            "优惠" to "${draft.discountYuan} 元",
                                                        )
                                                    else rows
                                                })
                                                DraftForm(
                                                    draft,
                                                    pickerCategories.value,
                                                    pickerAccounts.value,
                                                ) { edited -> saveManual(edited) }
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(onClick = { copyRaw(this@TextIntakeActivity, initialRaw) }) {
                                                    Text("复制本次原文")
                                                }
                                                TextButton(onClick = { reloadClipboard() }) { Text("从剪贴板识别") }
                                                OutlinedButton(onClick = {
                                                    rawText = ""
                                                    activeDraft.value = null
                                                    intakeStatus.value = null
                                                }) { Text("一键清空") }
                                                TextButton(onClick = { finish() }) { Text("关闭") }
                                            }
                                            Text(
                                                "原文全文与结果留痕在「记录」页；规则和试解析在第二个页签。",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }

                                        // ── 分区 2：规则与试解析（设置页内部入口默认落这里） ──
                                        1 -> {
                                            Card(modifier = Modifier.fillMaxWidth()) {
                                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Text("自动 / 仅草稿", style = MaterialTheme.typography.titleSmall)
                                                    Row(modifier = Modifier.fillMaxWidth()) {
                                                        Text(
                                                            "严格条件达标后自动落库",
                                                            modifier = Modifier.weight(1f),
                                                            style = MaterialTheme.typography.bodySmall,
                                                        )
                                                        Switch(
                                                            checked = autoEnabled,
                                                            onCheckedChange = {
                                                                autoEnabled = it
                                                                prefs.textIntakeAutoCommitEnabled = it
                                                            },
                                                        )
                                                    }
                                                    Text(
                                                        "关闭后所有文本只形成草稿；未知格式也只会降级草稿，不会误记。",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            }
                                            // ── 第 107 批：结构化「文本分类」列表，入口不再藏在提示词里 ──
                                            Card(modifier = Modifier.fillMaxWidth()) {
                                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Text("文本分类规则（按原文关键词预填分类）", style = MaterialTheme.typography.titleSmall)
                                                    Text(
                                                        "原文含关键词就自动带出分类；「车牌号」按车牌格式匹配。" +
                                                            "优先级：" + AppFacts.CATEGORY_PRIORITY + "。",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text(
                                                            "已配置 ${textCategoryEntries.size} 条",
                                                            modifier = Modifier.weight(1f),
                                                            style = MaterialTheme.typography.bodySmall,
                                                        )
                                                        TextButton(onClick = {
                                                            tcKeyword = ""
                                                            tcPath = ""
                                                            tcError = ""
                                                            tcDialog = null to TextCategoryEntry("", "")
                                                        }) { Text("+ 添加") }
                                                    }
                                                    if (textCategoryEntries.isEmpty()) {
                                                        Text(
                                                            "还没有规则。点「+ 添加」，例如关键词「停车场」→「养车 > 停车」。",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        )
                                                    }
                                                    textCategoryEntries.forEach { e ->
                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                            Column(modifier = Modifier.weight(1f)) {
                                                                Text(e.key, style = MaterialTheme.typography.bodyMedium)
                                                                Text(
                                                                    if (TextCategoryConfig.isDisabled(e)) "已禁用" else "→ " + e.path,
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = if (TextCategoryConfig.isDisabled(e)) LedgerColors.Neutral
                                                                    else MaterialTheme.colorScheme.primary,
                                                                )
                                                            }
                                                            if (TextCategoryConfig.isDisabled(e)) {
                                                                TextButton(onClick = {
                                                                    persistEntries(TextCategoryConfig.restore(textCategoryEntries, e.key))
                                                                }) { Text("恢复") }
                                                            } else {
                                                                TextButton(onClick = {
                                                                    tcKeyword = e.key
                                                                    tcPath = e.path
                                                                    tcError = ""
                                                                    tcDialog = e.key to e
                                                                }) { Text("改") }
                                                            }
                                                            TextButton(onClick = {
                                                                persistEntries(TextCategoryConfig.removeOrDisable(textCategoryEntries, e.key))
                                                            }) { Text("删除", color = LedgerColors.ExpenseRed) }
                                                        }
                                                    }
                                                }
                                            }

                                            // 添加 / 修改弹窗：关键词 + 现成的一级/二级分类选择器，MUST NOT 手打路径。
                                            if (tcDialog != null) {
                                                AlertDialog(
                                                    onDismissRequest = { tcDialog = null; tcShowCategorySheet = false },
                                                    title = {
                                                        Text(if (tcDialog!!.first == null) "添加文本分类规则" else "修改文本分类规则")
                                                    },
                                                    text = {
                                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                            OutlinedTextField(
                                                                value = tcKeyword,
                                                                onValueChange = { tcKeyword = it; tcError = "" },
                                                                label = { Text("原文关键词") },
                                                                singleLine = true,
                                                                modifier = Modifier.fillMaxWidth(),
                                                            )
                                                            TextButton(onClick = { tcKeyword = "车牌号"; tcError = "" }) {
                                                                Text("用「车牌号」")
                                                            }
                                                            TextButton(onClick = { tcShowCategorySheet = true }) {
                                                                Text("分类：" + tcPath.ifBlank { "未选择，点这里选" })
                                                            }
                                                            if (tcError.isNotEmpty()) {
                                                                Text(tcError, style = MaterialTheme.typography.labelSmall, color = LedgerColors.ExpenseRed)
                                                            }
                                                        }
                                                    },
                                                    confirmButton = {
                                                        TextButton(onClick = {
                                                            val key = TextCategoryConfig.sanitizeKey(tcKeyword)
                                                            if (key == null) { tcError = "关键词不能为空或含 = 号"; return@TextButton }
                                                            if (tcPath.isBlank() || tcPath == TextCategoryConfig.DISABLED) {
                                                                tcError = "请先点上面选一个一级 / 二级分类"; return@TextButton
                                                            }
                                                            val old = tcDialog!!.first
                                                            val next = if (old == null)
                                                                TextCategoryConfig.upsert(textCategoryEntries, key, tcPath)
                                                            else
                                                                TextCategoryConfig.replaceKey(textCategoryEntries, old, key, tcPath)
                                                            persistEntries(next)
                                                            tcDialog = null
                                                            tcShowCategorySheet = false
                                                        }) { Text("保存") }
                                                    },
                                                    dismissButton = {
                                                        TextButton(onClick = { tcDialog = null; tcShowCategorySheet = false }) { Text("取消") }
                                                    },
                                                )
                                            }
                                            if (tcShowCategorySheet) {
                                                CategorySelectDialog(
                                                    categories = pickerCategories.value,
                                                    type = RecordType.EXPENSE,
                                                    selectedId = null,
                                                    allowAll = false,
                                                    title = "选择分类",
                                                    onSelect = { c: CategorySelectChoice ->
                                                        // 第 29 批 displayLabel 是「一级 / 二级」，resolveCategoryByPath 只认 ">"，
                                                        // MUST 从实体重新拼「一级 > 二级」，不能直接用 displayLabel。
                                                        val rootName = if (c.level == 1)
                                                            pickerCategories.value.firstOrNull { it.id == c.rootId }?.name else null
                                                        tcPath = TextCategoryConfig.buildPath(rootName, c.tileName)
                                                        tcError = ""
                                                        tcShowCategorySheet = false
                                                    },
                                                    onDismiss = { tcShowCategorySheet = false },
                                                )
                                            }

                                            Card(modifier = Modifier.fillMaxWidth()) {
                                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Text("其他规则增补（手写一行词）", style = MaterialTheme.typography.titleSmall)
                                                    OutlinedTextField(
                                                        value = rulePatch,
                                                        onValueChange = {
                                                            val next = it.take(TextIntakeRules.MAX_PATCH_CHARS)
                                                            rulePatch = next
                                                            prefs.textIntakeRulePatch = next
                                                        },
                                                        modifier = Modifier.fillMaxWidth().heightIn(min = 88.dp),
                                                        label = { Text("状态词 / 优惠词 / 噪声 / 账单分类映射") },
                                                    )
                                                    Text(
                                                        "示例：状态词 += 付款完成　优惠词 += 立减金　噪声 += 查看购物详情　分类 文化休闲 = 学习娱乐\n文本分类请用上面的列表点「+ 添加」，不必再手写。",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                    if (patchResult.invalidLines.isNotEmpty()) {
                                                        Text(
                                                            "已忽略 ${patchResult.invalidLines.size} 行无效指令",
                                                            style = MaterialTheme.typography.bodySmall,
                                                        )
                                                    }
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        TextButton(onClick = {
                                                            copyRaw(this@TextIntakeActivity, RULE_PROMPT)
                                                        }) { Text("复制规则生成提示词") }
                                                        TextButton(onClick = {
                                                            rulePatch = ""
                                                            prefs.textIntakeRulePatch = ""
                                                        }) { Text("恢复默认规则") }
                                                    }
                                                }
                                            }
                                            Card(modifier = Modifier.fillMaxWidth()) {
                                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Text("粘贴原文试解析（不写库）", style = MaterialTheme.typography.titleSmall)
                                                    OutlinedTextField(
                                                        value = testInput,
                                                        onValueChange = { testInput = it; manualMode = true },
                                                        modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp),
                                                        label = { Text("把失败那一笔原文贴进来") },
                                                    )
                                                    Button(onClick = { manualMode = true }) { Text("试解析") }
                                                    InfoCard("试解析结果", listOf(
                                                        "来源" to sourceText(preview.source),
                                                        "字符数" to "${preview.rawText.length} / ${preview.originalCharCount}" +
                                                            if (preview.truncated) "（已截断）" else "",
                                                        "页面特征数" to "${preview.commitDraft?.pageMarkers ?: 0}",
                                                        "主金额" to preview.commitDraft?.amountYuan.orEmpty().ifEmpty { "未找到" },
                                                        "全部金额候选" to preview.amountCandidates
                                                            .ifEmpty { listOf("未找到") }.joinToString("、"),
                                                        "方向 / 时间 / 收款方" to
                                                            "${yesNo(preview.hasDirection)} / ${yesNo(preview.hasTime)} / ${yesNo(preview.hasCounterparty)}",
                                                        "严格门槛" to yesNo(preview.readyForAutoCommit),
                                                    ))
                                                    if (preview.missing.isNotEmpty()) {
                                                        Text(
                                                            "未达标：" + preview.missing.joinToString("；"),
                                                            style = MaterialTheme.typography.bodySmall,
                                                        )
                                                    }
                                                    if (preview.warnings.isNotEmpty()) {
                                                        Text(
                                                            "提示：" + preview.warnings.joinToString("；"),
                                                            style = MaterialTheme.typography.bodySmall,
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        // ── 分区 3：记录 ──
                                        else -> {
                                            Card(modifier = Modifier.fillMaxWidth()) {
                                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Text("最近结果摘要（不含原文）", style = MaterialTheme.typography.titleSmall)
                                                    Text(logText.ifBlank { "（暂无）" }, style = MaterialTheme.typography.bodySmall)
                                                    TextButton(onClick = {
                                                        intakeLog.value = ""
                                                        prefs.textIntakeLog = ""
                                                    }) { Text("清除留痕") }
                                                }
                                            }
                                            Card(modifier = Modifier.fillMaxWidth()) {
                                                Column(modifier = Modifier.padding(16.dp)) {
                                                    Text("本次收到的原文", style = MaterialTheme.typography.titleSmall)
                                                    Spacer(modifier = Modifier.height(8.dp))
                                                    SelectionContainer {
                                                        Text(
                                                            text = rawText.ifEmpty { "（已清空）" },
                                                            style = MaterialTheme.typography.bodySmall,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * 第 101 批：Android 10+ 只有前台持焦点应用能读剪贴板，
     * onCreate 阶段窗口还没 resume，读到的必然是 null/空。
     * 改到 onResume 之后（再叠 decorView.post 兜 ROM 差异）且应用锁解锁后读一次。
     */
    /** 第 128 批：窗口离开前台记一次会话，供 onResume 识别「又被唤起」。 */
    override fun onPause() {
        super.onPause()
        foregroundSession++
    }

    /**
     * 第 128 批：第二次点桌面「剪贴板记账」可能只把已有窗口切前、不回调
     * `onNewIntent`（第 102 批的 singleTask 只解决「主 App 打开时点了没反应」）。
     * 故 MUST NOT 唯一依赖 onNewIntent：这里按「显式 armed / 首次 pending 未消费 /
     * 新前台会话且已消费过」三种情况统一重读，consumed 护栏保证只读一次。
     */
    override fun onResume() {
        super.onResume()
        if (!lockCleared) return
        if (isClipboardLaunch(intent)) {
            val shouldRead = clipboardRelaunchArmed ||
                (clipboardPending && !clipboardConsumed) ||
                (clipboardConsumed && foregroundSession != lastClipboardSession)
            if (shouldRead) {
                clipboardPending = true
                clipboardConsumed = false
                autoCommitStarted = false
                activeDraft.value = null
                intakeStatus.value = UiStatus("读取中", "正在读取剪贴板…")
                window.decorView.post { maybeReadClipboard() }
            }
        } else if (clipboardPending && !clipboardConsumed) {
            window.decorView.post { maybeReadClipboard() }
        }
    }

    /**
     * 第 102 批：singleTask 下第二次点桌面图标 / 第二次分享都会走这里。
     * 之前只处理剪贴板启动，导致「主 App 已打开时点图标没反应」以及
     * 「第二次分享不刷新」；现在两类都重置状态并重新处理。
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        lastLaunchWasClipboard = isClipboardLaunch(intent)
        autoCommitStarted = false
        activeDraft.value = null
        if (isClipboardLaunch(intent)) {
            clipboardPending = true
            clipboardConsumed = false
            clipboardRelaunchArmed = true
            source = "clipboard"
            initialRaw = ""
            rawTextState.value = ""
            intakeStatus.value = UiStatus("读取中", "正在读取剪贴板…")
            // 第 128 批：MUST NOT 同步读。onNewIntent 早于窗口持焦点，读到空会把
            // 状态锁死在「未收到文本」；decorView.post 落到焦点之后。
            // Activity 已在前台时系统只回调 onNewIntent、不再回调 onResume，
            // 所以这里必须自己 post 一次；随后若 onResume 也来，consumed 挡住第二次。
            window.decorView.post { maybeReadClipboard() }
        } else {
            val sharedImage = imageUri(intent)
            if (sharedImage != null) {
                clipboardPending = false
                clipboardConsumed = false
                ocrForcedManual = true
                ocrPendingUri = sharedImage
                ocrStarted = false
                source = OcrSourcePolicy.SOURCE_OCR
                initialRaw = ""
                rawTextState.value = ""
                ocrRawText.value = ""
                activeDraft.value = null
                autoCommitStarted = true
                intakeStatus.value = UiStatus("识别中", "正在本地识别截图，结果只作草稿。")
                if (!prefs.appLockEnabled) startOcr()
            } else {
                ocrForcedManual = false
                ocrPendingUri = null
                ocrRawText.value = ""
                val ex = extract(this, intent)
                clipboardPending = false
                clipboardConsumed = false
                source = ex.first
                initialRaw = ex.second
                rawTextState.value = initialRaw
                intakeStatus.value = null
                if (!prefs.appLockEnabled) triggerAutoCommit()
            }
        }
    }

    private fun maybeReadClipboard() {
        if (!clipboardPending || clipboardConsumed) return
        clipboardConsumed = true
        clipboardRelaunchArmed = false
        lastClipboardSession = foregroundSession
        reloadClipboard()
    }

    /** 放弃本次识别并回到主账本；复用 MainActivity，不带任何账本切换状态。 */
    private fun goBackToMain() {
        startActivity(Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        })
        finish()
    }

    /** 第 100 批：显式点一下才读系统剪贴板；MUST NOT 后台监听。 */
    private fun reloadClipboard() {
        // 第 154 批：用户主动切回文本入口时解除 OCR 护栏，文本入口零回归。
        ocrForcedManual = false
        ocrPendingUri = null
        ocrRawText.value = ""
        ocrNotice.value = ""
        val t = readClipboard(this)
        initialRaw = t
        source = if (t.isBlank()) "empty" else "clipboard"
        rawTextState.value = t
        activeDraft.value = null
        autoCommitStarted = false
        // 第 128 批：读完清 pending，避免残留状态让后续 onResume 误判。
        clipboardPending = false
        if (t.isBlank()) {
            intakeStatus.value = UiStatus(
                "未收到文本",
                "剪贴板为空或不是文本。请先在微信 / 支付宝里「全选 → 复制」，再点本入口。",
            )
            return
        }
        intakeStatus.value = null
        triggerAutoCommit()
    }

    /** 第 154 批：单张分享图 → 内存 Bitmap → 本地 OCR → 预填草稿（MUST NOT 写库）。
     *  第 156 批：主线封存时实现不在包里，走 provider 拿到 null 即给明确中文提示，
     *  MUST NOT 抛英文异常、MUST NOT 假装识别成功。 */
    private fun startOcr(): Unit {
        val uri = ocrPendingUri ?: return
        if (ocrStarted) return
        ocrStarted = true
        val created = OcrEngineProvider.create(this)
        if (created == null) {
            intakeStatus.value = UiStatus("能力已封存", OcrEngineProvider.SEALED_MESSAGE)
            ocrNotice.value = OcrEngineProvider.SEALED_MESSAGE
            return
        }
        ocrNotice.value = "识别中"
        lifecycleScope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) {
                    OcrImageInput.read(this@TextIntakeActivity, uri)
                }
                val engine = ocrEngine ?: created.also { ocrEngine = it }
                val result: OcrResult = withContext(Dispatchers.IO) {
                    engine.recognize(bytes)
                }
                val text = result.text.take(TextIntakeInspector.MAX_CHARS)
                if (text.isBlank()) {
                    intakeStatus.value = UiStatus(
                        "识别失败",
                        OcrSourcePolicy.friendlyError(IllegalStateException("未识别出文字")),
                    )
                    ocrNotice.value = "识别不清，请手填或换一张图"
                    return@launch
                }
                initialRaw = text
                rawTextState.value = text
                ocrRawText.value = text
                source = OcrSourcePolicy.SOURCE_OCR
                ocrForcedManual = true
                autoCommitStarted = true
                activeDraft.value = null
                intakeStatus.value = null
                ocrNotice.value = "截图识别 · 仅草稿：请对照上方原文核对金额后手工保存"
                // OCR 源 MUST NOT 调用 triggerAutoCommit；草稿由 inspector 预览直接给出。
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                intakeStatus.value = UiStatus("识别失败", OcrSourcePolicy.friendlyError(e))
                ocrNotice.value = "识别失败"
            }
        }
    }

    /** 只在 Activity 级调用一次；写事务在 lifecycleScope，不受 composition 取消影响。 */
    private fun triggerAutoCommit() {
        // 第 154 批：OCR 来源一律仅草稿，绝不自动落库（纯 JVM 护栏，可单测）。
        if (!OcrSourcePolicy.mayAutoCommit(
                source = source,
                forcedManual = ocrForcedManual,
                started = autoCommitStarted,
                rawBlank = initialRaw.isBlank(),
                debug = source == ACTION_DEBUG,
                autoEnabled = prefs.textIntakeAutoCommitEnabled,
            )
        ) return
        autoCommitStarted = true
        lifecycleScope.launch {
            val rules = TextIntakeRules.withPatch(prefs.textIntakeRulePatch).rules
            val p = TextIntakeInspector.from(source, initialRaw, rules)
            if (p.readyForAutoCommit && p.commitDraft != null) {
                activeDraft.value = p.commitDraft
                applyOutcome(commitSafely(p.commitDraft!!), "自动", p.commitDraft!!)
            } else {
                // 第 101 批：草稿页预填「带尾号唯一命中的账户」与「按对方推断的分类」，
                // 用户仍可改可清空；零钱通无尾号 → accountId 留空由用户选。
                val d = p.commitDraft
                val enriched = if (d == null) null else {
                    val aid = runCatching {
                        repository.matchAccountId(d.accountName, d.cardLast4)
                    }.getOrNull()
                    val cid = runCatching {
                        // 第 102 批：文本特征规则（停车 / 车牌号）优先于对方历史。
                        repository.resolveCategoryByPath(d.textCategoryLabel)?.first
                            ?: repository.inferCategoryId(d.counterparty, RecordType.EXPENSE)?.first
                    }.getOrNull()
                    d.copy(accountId = aid, categoryId = cid)
                }
                activeDraft.value = enriched
                intakeStatus.value = UiStatus(
                    "DRAFT",
                    "未达严格充分条件，已降级草稿：" + p.missing.joinToString("；"),
                )
                appendLog("草稿", enriched, "未达严格门槛")
            }
        }
    }

    /** CancellationException MUST 原样抛出，绝不伪装成业务失败。 */
    private suspend fun commitSafely(draft: TextIntakeCommitDraft): TextIntakeCommitOutcome = try {
        repository.commitTextIntake(draft)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        TextIntakeCommitOutcome.Rejected("写入失败：" + (e.message ?: e.javaClass.simpleName))
    }

    private fun saveManual(draft: TextIntakeCommitDraft) {
        lifecycleScope.launch { applyOutcome(commitSafely(draft), "手工", draft) }
    }

    private fun undo(id: Long) {
        lifecycleScope.launch {
            try {
                repository.deleteRecord(id)
                intakeStatus.value = UiStatus("UNDONE", "已撤销，余额已重算")
                appendLog("撤销", activeDraft.value, "已撤销")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                intakeStatus.value = UiStatus("REJECTED", "撤销失败：" + (e.message ?: "未知错误"))
            }
        }
    }

    private fun applyOutcome(
        outcome: TextIntakeCommitOutcome,
        mode: String,
        draft: TextIntakeCommitDraft,
    ) {
        activeDraft.value = draft
        when (outcome) {
            is TextIntakeCommitOutcome.Inserted -> {
                intakeStatus.value = UiStatus("INSERTED", outcome.message, outcome.recordId)
                appendLog(mode, draft, "已记账")
            }
            is TextIntakeCommitOutcome.Duplicate -> {
                intakeStatus.value = UiStatus("DUPLICATE", outcome.message)
                appendLog(mode, draft, "已存在")
            }
            is TextIntakeCommitOutcome.Rejected -> {
                intakeStatus.value = UiStatus("REJECTED", outcome.reason)
                appendLog(mode, draft, "降级草稿")
            }
        }
    }

    private fun appendLog(kind: String, draft: TextIntakeCommitDraft?, reason: String) {
        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
        val amount = draft?.amountCents?.let { centsToYuan(it) } ?: "--"
        val sourceTail = draft?.sourceId?.takeLast(6) ?: "------"
        val line = "$ts | $kind | ${amount}元 | 来源尾号$sourceTail | $reason"
        val next = (intakeLog.value + "\n" + line)
            .lines().filter { it.isNotBlank() }.takeLast(20).joinToString("\n")
        prefs.textIntakeLog = next
        intakeLog.value = next
    }

    private fun applyFlagSecure(enabled: Boolean) {
        if (enabled) {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE,
            )
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    companion object {
        const val ACTION_TEXT_INTAKE_DEBUG = "com.zwz.offlineledger.ACTION_TEXT_INTAKE_DEBUG"
        const val ACTION_CLIPBOARD_INTAKE = "com.zwz.offlineledger.ACTION_CLIPBOARD_INTAKE"
        private const val ALIAS_CLASS = "com.zwz.offlineledger.ClipboardIntakeAlias"
        private const val ACTION_DEBUG = "debug"

        /** 只在用户显式点入口、且本 App 前台持焦点时读；空 / 非文本 / 异常一律返回空串。 */
        fun readClipboard(context: Context): String = try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = cm.primaryClip
            if (clip == null || clip.itemCount == 0) ""
            else clip.getItemAt(0).text?.toString().orEmpty().take(TextIntakeInspector.MAX_CHARS)
        } catch (_: Exception) {
            ""
        }

        /** 桌面 shortcut / 独立图标 / App 内按钮，三种启动统一识别。 */
        fun isClipboardLaunch(intent: Intent?): Boolean {
            if (intent == null) return false
            if (intent.action == ACTION_CLIPBOARD_INTAKE) return true
            return intent.component?.className == ALIAS_CLASS
        }

        /** 第 154 批：只收单张 ACTION_SEND 图片；多图与相册选图 MUST NOT 注册。 */
        @Suppress("DEPRECATION")
        fun imageUri(intent: Intent?): Uri? {
            if (intent == null || intent.action != Intent.ACTION_SEND) return null
            val type = intent.type ?: return null
            if (!type.startsWith("image/")) return null
            return try {
                intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            } catch (_: Exception) {
                null
            }
        }

        fun extract(context: Context, intent: Intent?): Pair<String, String> {
            if (intent == null) return ACTION_DEBUG to ""
            if (intent.action == ACTION_TEXT_INTAKE_DEBUG) return ACTION_DEBUG to ""
            // 第 101 批：onCreate 阶段窗口未持焦点，读剪贴板必空。
            // 只返回 pending，由 Activity 在 onResume / onUnlocked 后读一次。
            if (isClipboardLaunch(intent)) return "clipboard_pending" to ""
            val process = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
            if (!process.isNullOrEmpty()) return "process_text" to process
            val send = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
            if (!send.isNullOrEmpty()) return "send" to send
            // 第 88 批：HyperOS 等 ROM 的「全选 → 分享」可能只把文本放进 clipData，
            // EXTRA_TEXT 为空。不兜底会落到 "empty"，页面显示「未收到文本」，
            // 于是既不自动落库也不形成预填草稿。
            val clip = try {
                intent.clipData?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)?.text?.toString()
            } catch (_: Exception) {
                null
            }
            if (!clip.isNullOrEmpty()) return "send" to clip
            return "empty" to ""
        }

        fun copyRaw(context: Context, text: String) {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("账单原文", text))
        }

        /** 离开本会话后，复制这段给任意 AI，即可生成可粘贴的规则增补行。 */
        val RULE_PROMPT = """你是「离线账本」Android App 的自动记账规则助手。

我会贴一段从手机系统「全选 → 分享 / 复制」得到的账单原文（我会先手动删掉订单号、卡号尾号等敏感信息），以及 App 里显示的「未达标」提示。

说明：微信支付凭证的金额是图片，系统全选复制不到，所以微信原文永远只形成预填草稿，不会自动落库；不要为了让微信自动记账而输出放宽金额门槛的规则。「已存入零钱 / 已收钱 / 对方已收钱 / 转账单号」这类资金流转原文不进解析，只显示原文提示。

当前默认规则基线：
- 状态词：交易成功 / 自动扣款成功 / 支付成功 / 付款成功
- 优惠词：红包 / 立减 / 券 / 满减 / 折扣 / 优惠 / 减免
- 噪声：账单管理 / 支付奖励 / 收单机构 / 清算机构 / 标签 / 请选择 / 为您推荐 / 计入收支 / 备注 / 添加 / AA收款 / 查看往来记录 / 对此订单有疑问 / logo / arrow / extend-icon 等
- 分类映射：餐饮美食 = 餐饮
- 文本特征分类（默认）：停车 = 养车 > 停车；车牌号 = 养车 > 停车
- 本项目一级分类只有：餐饮 / 交通 / 养车 / 居住 / 日常 / 购物 / 医疗 / 学习娱乐 / 宠物 / 人情社交 / 其他

任务：判断这段原文为什么没有达到自动落库门槛，或哪类消费想固定预填某个分类，只输出需要增补的规则行。每行一条，不要解释、不要输出正则 / JSON / 代码 / 其他文字。

只允许这五种格式：
状态词 += 新状态词
优惠词 += 新优惠关键词
噪声 += 新噪声行
分类 支付宝账单分类 = 本项目一级分类名
文本分类 原文关键词 = 一级分类 > 二级分类

「文本分类」按原文任意位置是否包含关键词命中；关键词写「车牌号」时改为匹配车牌号格式（如 苏A777XG）。
可只写一级分类（如 `文本分类 话费 = 日常`），也可写「一级 > 二级」。
默认已内置停车与车牌号两条；用同名 key 可改目标分类，写「= 留空」可软禁用。
分类优先级：${AppFacts.CATEGORY_PRIORITY}。
第 107 批：App 内「规则与试解析」页已经提供「文本分类规则」列表，点「+ 添加」选一级 / 二级分类即可，用户不必手写这一行；下面的格式仍供复制提示词时兼容使用。

约束：
1. 只增补词表与分类映射，不要改金额规则、主金额位置、优惠算术校验或自动落库门槛。
2. 没有对应的一级分类就不要输出分类映射，留空让我自己配；不要硬猜。
3. 若失败原因是字段位置 / 区块结构变了，而不是某个词没覆盖，只输出一行：# 结构变化，需要改代码并发版
4. 最多 3 行；多个词可用中文逗号写在同一行。

示例输出：
状态词 += 自动扣款成功
文本分类 停车场 = 养车 > 停车
"""
    }
}

/** 置顶常驻的结果条：失败原因第一屏可见，不用在长页面里找。 */
@Composable
private fun ResultBanner(
    status: UiStatus?,
    rawCount: Int,
    sourceLabel: String,
    external: Boolean,
    autoEnabled: Boolean,
    manualMode: Boolean,
    ocrMode: Boolean = false,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("本次入口状态 / 处理结果", style = MaterialTheme.typography.titleSmall)
            val (kind, message) = when {
                status != null -> status.kind to status.message
                ocrMode -> "截图识别 · 仅草稿" to
                    "识别结果只作草稿：不会自动写库，请对照识别原文核对金额后手工保存。"
                manualMode -> "试解析" to "试解析模式：不会自动写库。"
                !external || rawCount == 0 ->
                    "未收到文本" to "未收到文本。请先在微信 / 支付宝里「全选 → 复制」，再点桌面「剪贴板记账」或本页「从剪贴板识别」；" +
                        "也可从系统「全选 → 分享 → 离线账本 · 自动记账」进入。若仍为空，把原文贴进「规则与试解析」页排查。"
                !autoEnabled -> "仅草稿" to "当前仅草稿模式：不会自动写库，可在下方改好后手工保存。"
                else -> "处理中" to "正在处理…"
            }
            Text(
                text = "处理结果：$kind",
                style = MaterialTheme.typography.titleMedium,
                color = when (kind) {
                    "INSERTED" -> MaterialTheme.colorScheme.primary
                    "REJECTED", "未收到文本" -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurface
                },
            )
            Text(message, style = MaterialTheme.typography.bodySmall)
            Text(
                text = "已收到 $rawCount 字符 · 来源：$sourceLabel",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun InfoCard(title: String, rows: List<Pair<String, String>>) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            rows.forEach { (label, value) -> InfoRow(label, value) }
        }
    }
}

@Composable
private fun DraftForm(
    initial: TextIntakeCommitDraft,
    categories: List<CategoryEntity>,
    accounts: List<AccountEntity>,
    onSave: (TextIntakeCommitDraft) -> Unit,
) {
    var amount by remember { mutableStateOf(initial.amountYuan) }
    /** 第 130 批：单向开关；点「清除优惠」或改实付后优惠不再落库。 */
    var discountCleared by remember { mutableStateOf(false) }
    /** 第 128 批：来源名与来源号都解锁；默认 alipay / wechat，允许自定义来源。 */
    var importSource by remember { mutableStateOf(initial.importSource) }
    var sourceId by remember { mutableStateOf(initial.sourceId) }
    var counterparty by remember { mutableStateOf(initial.counterparty) }
    var categoryId by remember { mutableStateOf(initial.categoryId) }
    var categoryTouched by remember { mutableStateOf(false) }
    var accountId by remember { mutableStateOf(initial.accountId) }
    var note by remember { mutableStateOf(initial.note) }
    var error by remember { mutableStateOf("") }
    var showCategoryPicker by remember { mutableStateOf(false) }
    var showAccountPicker by remember { mutableStateOf(false) }

    LaunchedEffect(initial.importSource, initial.sourceId, initial.amountYuan, initial.counterparty, initial.categoryId, initial.accountId) {
        amount = initial.amountYuan
        importSource = initial.importSource
        sourceId = initial.sourceId
        counterparty = initial.counterparty
        categoryId = initial.categoryId
        categoryTouched = false
        accountId = initial.accountId
        note = initial.note
        discountCleared = false
        error = ""
    }

    val categoryLabel = categories.firstOrNull { it.id == categoryId }?.name ?: "未选择（可留空）"
    val accountLabel = accounts.firstOrNull { it.id == accountId }
        ?.let { accountBaseLabel(it) } ?: "未选择账户，请点右侧选择"

    if (showCategoryPicker) {
        CategorySelectDialog(
            categories = categories,
            type = RecordType.EXPENSE,
            selectedId = categoryId,
            allowAll = false,
            title = "选择分类",
            onSelect = { c: CategorySelectChoice ->
                categoryId = c.categoryId
                categoryTouched = true
                showCategoryPicker = false
            },
            onDismiss = { showCategoryPicker = false },
        )
    }
    if (showAccountPicker) {
        AccountSelectDialog(
            accounts = accounts,
            selectedId = accountId,
            allowNone = false,
            title = "选择付款账户",
            onSelect = { id -> accountId = id; showAccountPicker = false },
            onDismiss = { showAccountPicker = false },
        )
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("预填草稿（未自动写库）", style = MaterialTheme.typography.titleSmall)
            // 第 129 批：草稿页实付金额也调数字键盘，与记一笔优惠输入框同款。
            OutlinedTextField(
                value = amount,
                onValueChange = { v ->
                    amount = v
                    // 第 130 批：原文优惠与推导实付由「原价 = 实付 + 优惠」绑定，
                    // 改了实付就必须清优惠，避免落一笔算术不成立的账。
                    if (v.trim().removePrefix("-") != initial.amountYuan) discountCleared = true
                },
                label = { Text("实付金额") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
            // 第 130 批：只读三行摘要，不新增输入框，避免把草稿页做重。
            if (initial.discountCents != null && !discountCleared) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    InfoRow("账单金额（原价）", "${initial.originalYuan} 元")
                    InfoRow("优惠", "${initial.discountYuan} 元")
                    InfoRow("实付（上方金额）", "$amount 元")
                    TextButton(onClick = { discountCleared = true }) { Text("清除优惠") }
                }
            }
            // 第 128 批翻转：来源名 / 来源号改为可编辑，仍走 commitTextIntake 的
            // importSource + sourceId 复合唯一键去重；原文依旧只留内存，绝不入库。
            OutlinedTextField(
                value = importSource,
                onValueChange = { importSource = it },
                label = { Text("来源名（可改，如 京东）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = sourceId,
                onValueChange = { sourceId = it },
                label = { Text("交易编号 / 订单号（可改）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(value = counterparty, onValueChange = { counterparty = it }, label = { Text("收款方") }, modifier = Modifier.fillMaxWidth())

            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                TextButton(onClick = { showAccountPicker = true }, modifier = Modifier.weight(1f)) {
                    Text("账户：$accountLabel")
                }
            }
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                TextButton(onClick = { showCategoryPicker = true }, modifier = Modifier.weight(1f)) {
                    Text("分类：$categoryLabel")
                }
                TextButton(onClick = { categoryId = null; categoryTouched = true }) { Text("清空") }
            }
            OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("备注（可留空）") }, modifier = Modifier.fillMaxWidth())
            if (error.isNotBlank()) Text(error, style = MaterialTheme.typography.bodySmall)
            Button(onClick = {
                val cents = TextIntakeInspector.yuanToCentsAbs(amount.trim())
                if (cents == null || cents <= 0L) {
                    error = "金额格式不对（支持 12 / 12.5 / 12.50）"
                } else if (importSource.isBlank()) {
                    error = "来源名不能为空"
                } else if (sourceId.isBlank()) {
                    error = "来源号不能为空"
                } else {
                    val amountEdited = amount.trim().removePrefix("-") != initial.amountYuan
                    // 第 130 批：改实付 / 手动清除，两条路径都丢弃优惠，保持恒等式。
                    val clearDiscount = amountEdited || discountCleared
                    val edited = initial.copy(
                        importSource = importSource.trim(),
                        sourceId = sourceId.trim(),
                        amountCents = cents,
                        amountYuan = amount.trim().removePrefix("-"),
                        discountCents = if (clearDiscount) null else initial.discountCents,
                        discountYuan = if (clearDiscount) "" else initial.discountYuan,
                        originalYuan = if (clearDiscount) "" else initial.originalYuan,
                        counterparty = counterparty.trim(),
                        categoryId = categoryId,
                        categoryTouched = categoryTouched,
                        accountId = accountId,
                        note = note,
                        warnings = initial.warnings + when {
                            amountEdited -> listOf("手工改金额后已清除优惠")
                            discountCleared -> listOf("已手动清除优惠")
                            else -> emptyList()
                        },
                    )
                    error = ""
                    onSave(edited)
                }
            }) { Text("手工保存这笔") }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(text = value, style = MaterialTheme.typography.bodySmall)
    }
}

private fun yesNo(hit: Boolean): String = if (hit) "✓" else "✗"

private fun sourceText(source: String): String = when (source) {
    "ocr" -> "截图识别（ACTION_SEND image/*）"
    "process_text" -> "文本选择菜单（PROCESS_TEXT）"
    "send" -> "系统分享（ACTION_SEND）"
    "clipboard" -> "系统剪贴板（显式读取）"
    "clipboard_pending" -> "系统剪贴板（等待窗口焦点）"
    "debug" -> "内部试解析"
    "empty" -> "入口已打开，但未收到文本"
    else -> "无 Intent"
}

private fun centsToYuan(cents: Long): String {
    val v = abs(cents)
    return (v / 100L).toString() + "." + (v % 100L).toString().padStart(2, '0')
}


/** 第 154 批：识别原文与解析字段并列，默认展开只读，金额 MUST 由人对照核对。 */
@Composable
private fun OcrRawTextCard(text: String, notice: String) {
    var expanded by remember { mutableStateOf(true) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "识别原文（只读）",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) "收起" else "展开")
                }
            }
            Text(
                notice.ifBlank { "截图识别 · 仅草稿" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (expanded && text.isNotBlank()) {
                SelectionContainer {
                    Text(text, style = MaterialTheme.typography.bodySmall)
                }
            }
            Text(
                "金额请对照原文在下方草稿里确认，系统不猜值、不自动判定收入方向。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
