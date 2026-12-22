package com.zwz.offlineledger.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zwz.offlineledger.backup.BackupExporter
import com.zwz.offlineledger.backup.csv.CsvCodec
import com.zwz.offlineledger.backup.csv.CsvFormat
import com.zwz.offlineledger.backup.csv.CsvParseResult
import com.zwz.offlineledger.backup.csv.CsvRow
import com.zwz.offlineledger.backup.csv.BocParseResult
import com.zwz.offlineledger.backup.csv.BocStatement
import com.zwz.offlineledger.backup.csv.BocCategoryHint
import com.zwz.offlineledger.backup.csv.BocStatementCodec
import com.zwz.offlineledger.backup.csv.BocInvestmentHints
import com.zwz.offlineledger.backup.csv.BocTransferMatcher
import com.zwz.offlineledger.backup.csv.BocTransferPair
import com.zwz.offlineledger.backup.csv.BocTransferScan
import com.zwz.offlineledger.backup.csv.FullCsvCodec
import com.zwz.offlineledger.backup.icons.IconPackCodec
import com.zwz.offlineledger.backup.csv.ImportCandidate
import com.zwz.offlineledger.core.DataRefreshBus
import com.zwz.offlineledger.backup.csv.FireflyAccountChoice
import com.zwz.offlineledger.backup.csv.AccountMatch
import com.zwz.offlineledger.backup.csv.AccountRef
import com.zwz.offlineledger.backup.csv.FireflyAccountName
import com.zwz.offlineledger.backup.csv.FireflyCategoryInference
import com.zwz.offlineledger.backup.csv.FireflyCategoryRef
import com.zwz.offlineledger.backup.csv.ParsedAccount
import com.zwz.offlineledger.backup.csv.resolveAccount
import com.zwz.offlineledger.backup.csv.FireflyCategoryChoice
import com.zwz.offlineledger.backup.csv.FireflyCsvCodec
import com.zwz.offlineledger.core.money.Cents
import com.zwz.offlineledger.core.InvestmentPool
import com.zwz.offlineledger.core.InvestmentPoolRow
import com.zwz.offlineledger.backup.csv.FireflyKind
import com.zwz.offlineledger.backup.csv.FireflyOpeningPolicy
import com.zwz.offlineledger.backup.csv.FireflyImportOutcome
import com.zwz.offlineledger.backup.csv.FireflyMapping
import com.zwz.offlineledger.backup.csv.FireflyPlan
import com.zwz.offlineledger.backup.folder.BackupFolderIo
import com.zwz.offlineledger.backup.crypto.SecureBackupCodec
import com.zwz.offlineledger.core.currency.LedgerCurrency
import com.zwz.offlineledger.core.prefs.LedgerPrefs
import com.zwz.offlineledger.data.local.dao.AccountDao
import com.zwz.offlineledger.data.local.dao.CategoryDao
import com.zwz.offlineledger.data.local.dao.DrillRow
import com.zwz.offlineledger.data.local.dao.RecordDao
import com.zwz.offlineledger.data.local.entity.AccountEntity
import com.zwz.offlineledger.data.local.entity.CategoryEntity
import com.zwz.offlineledger.data.model.RecordType
import com.zwz.offlineledger.data.repository.LedgerRepository
import com.zwz.offlineledger.engine.CategoryManagementRules
import com.zwz.offlineledger.engine.InsightData
import com.zwz.offlineledger.engine.Reconciliation
import com.zwz.offlineledger.ui.theme.LedgerColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 导入前的确认计划：只有解析全通过才生成，进入此状态时不写任何数据。 */
data class CsvImportPlan(
    val rows: List<CsvRow>,
    /** 第 23 批：疑似匹配候选与逐笔勾选（勾选＝跳过该行不导入）。 */
    val candidates: List<ImportCandidate> = emptyList(),
    val skipRowIndexes: Set<Int> = emptySet(),
    /** 第 34 批：明确跳过但不属于错误的行说明，结果摘要要展示。 */
    val notices: List<String> = emptyList()
)

/**
 * 第 170 批：中行流水导入预览。进入此状态时账本 SHALL 零改动；
 * 二次确认后才在单事务内前移期初 / 起算日并写入流水。
 */
data class BocImportPlan(
    val statement: BocStatement,
    val rows: List<CsvRow>,
    /** 第 181 批：与 rows 同序的真实交易时刻，过滤跳过行时 MUST 同步过滤。 */
    val timestamps: List<Long>,
    /** 第 185 批：与 rows 同序的关键词分类建议（null = 未命中）。 */
    val hints: List<BocCategoryHint?>,
    /** 第 185 批：成功命中本机已有分类的行下标，切换默认根 MUST NOT 覆盖这些行。 */
    val hitRowIndexes: Set<Int>,
    /** 第 185 批：预览只读汇总，各组「N 笔 → 一级 > 二级」与未命中行数。 */
    val categorySummary: List<String>,
    val accounts: List<AccountEntity>,
    val accountId: Long,
    val accountLabel: String,
    val cardLast4: String,
    val currentInitialCents: Long,
    val currentInitialDate: Int?,
    val b0Cents: Long,
    val d0: Int,
    val deltaCents: Long,
    val hasAnchor: Boolean,
    val candidates: List<ImportCandidate>,
    val skipRowIndexes: Set<Int>,
    val checks: List<String>,
    val notices: List<String>,
    val expenseRoots: List<String>,
    val incomeRoots: List<String>,
    val expenseRoot: String,
    val incomeRoot: String,
    /** 第 186 批：投资行双证据识别结果（全部带默认值，旧构造点零改动）。 */
    val investmentAccountIds: Map<Int, Long> = emptyMap(),
    val investmentBuyIndexes: Set<Int> = emptySet(),
    val investmentPrincipals: Map<Int, Long> = emptyMap(),
    val investmentSummary: List<String> = emptyList(),
    val investmentEnabled: Boolean = true,
    /** 第 188 批：定期互链候选建议（到期行下标 → 买入行下标），默认不生效。 */
    val investmentLinkSuggestions: Map<Int, Int> = emptyMap(),
    val investmentLinkSummary: List<String> = emptyList(),
    /** 第 188 批：人工确认开关；MUST NOT 自动接受候选。 */
    val investmentLinkAccepted: Boolean = false,
    /** 第 188 批：真正传给写库的互链（本批次内行下标）；未确认时恒为空。 */
    val investmentLinkRowIndexes: Map<Int, Int> = emptyMap(),
    /** 第 189 批：逐行未自动命中的可读原因，供预览页逐行展示。 */
    val manualReasons: Map<Int, String> = emptyMap(),
    /** 第 189 批：账户级识别配置概览（只读文案）。 */
    val investmentConfigSummary: List<String> = emptyList(),
    /** 第 189 批：临时开关「本次仅按尾 4 识别」，MUST NOT 写回账户配置。 */
    val onlyTail4: Boolean = false,
    /** 第 189 批：逐行人工覆盖，改动后 MUST 重算 Δ_R / B₀ / 三道自检。 */
    val rowOverrides: Map<Int, BocRowOverride> = emptyMap(),
    /** 第 189 批：投资账户 id → 全库可关联的买入行候选。 */
    val buyCandidates: Map<Long, List<com.zwz.offlineledger.data.local.dao.InvestmentBuyCandidateRow>> = emptyMap(),
    /** 第 189 批：到期行下标 → 已存在买入记录 id（跨批次关联，仅详情页展示）。 */
    val investmentLinkRecordIds: Map<Int, Long> = emptyMap(),
    /** 第 195 批：成本池推演（只读，确认导入后由重算确定）。 */
    val poolSummary: List<String> = emptyList(),
    /** 本批行下标 → 推演本金（分），仅逐行展示，MUST NOT 直接写库。 */
    val poolRowPrincipals: Map<Int, Long> = emptyMap(),
    /** 推演判为最终结算的本批行下标。 */
    val poolRowSettlements: Set<Int> = emptySet()
)

/**
 * 修正 1 / 对齐 A：「识别内部转账」预览状态。
 * 进入此状态时账本 SHALL 零改动；确认后才在单事务内收敛成对记录。
 * [checked] 用 "$keepId|$removeId" 作稳定键，避免索引随重扫漂移。
 */
data class BocTransferPlan(
    val scan: BocTransferScan,
    val accountNames: Map<Long, String>,
    val checked: Set<String>
)

/** 第 189 批：逐行人工覆盖；null 值表示该维度沿用自动识别结果。 */
data class BocRowOverride(
    /** "INVESTMENT" / "EXPENSE" / "INCOME"；null = 不改类型。 */
    val type: String? = null,
    /** 强制 / 改绑的投资账户 id；type=INVESTMENT 时有效。 */
    val investmentAccountId: Long? = null,
    /** 到期行指定的关联买入「已存在记录 id」；null = 不改（仅详情页展示用）。 */
    val linkedBuyId: Long? = null,
    /** 第 195 批：人工标「最终结算 / 清户」；null = 由成本池自动判定。 */
    val finalSettlement: Boolean? = null
)

/** 第 22 批：Firefly III 导入预览状态，进入此状态时不写任何数据。 */
data class FireflyImportState(
    val plan: FireflyPlan,
    val accounts: List<FireflyAccountChoice>,
    val categories: List<FireflyCategoryChoice>,
    /** 第 74 批：已有账户期初策略（默认保持），取代原布尔开关。 */
    val openingPolicy: FireflyOpeningPolicy = FireflyOpeningPolicy.KEEP,
    /** FF3 期初按源账户名累加（分），与 repository 同一口径，供预览行回显。 */
    val openingBySource: Map<String, Long> = emptyMap()
)

data class SettingsState(
    val message: String = "",
    val error: String = "",
    val busy: Boolean = false,
    val categories: List<CategoryEntity> = emptyList(),
    val healthText: String = "",
    val thresholdYuan: String = "1.00",
    val reverseColors: Boolean = false,
    val flagSecure: Boolean = false,
    val appLockEnabled: Boolean = false,
    val hasPin: Boolean = false,
    val csvPlan: CsvImportPlan? = null,
    /** 第 170 批：中行流水导入预览，非 null 时账本未改动。 */
    val boc: BocImportPlan? = null,
    /** 第 189 批：第一级「导入中行流水」入口页开关。 */
    val bocEntry: Boolean = false,
    /** 第 189 批：入口页选的目标账户；null = 账户列表第一个（旧口径兜底）。 */
    val bocTargetAccountId: Long? = null,
    /** 第 189 批：入口页临时开关，不落库。 */
    val bocOnlyTail4: Boolean = false,
    /** 修正 1 / 对齐 A：内部转账扫描预览，非 null 时账本未改动。 */
    val bocTransfer: BocTransferPlan? = null,
    val firefly: FireflyImportState? = null,
    /** 第 23 批：导入完成后的结果摘要，独立于 message，页面内常驻可见。 */
    val fireflyResult: FireflyImportOutcome? = null,
    val defaultCurrency: String = LedgerCurrency.DEFAULT,
    val accounts: List<AccountEntity> = emptyList(),
    val defaultAccountId: Long = 0L,
    val hideAmounts: Boolean = false,
    /** 第 13 批：分类笔数（一级含二级）与分类详情下钻。 */
    val categoryCounts: Map<Long, Int> = emptyMap(),
    val categoryDetailName: String = "",
    val categoryDetail: List<DrillRow> = emptyList(),
    /** 第 55 批：排序页临时顺序，只活在内存，MUST NOT 逐次写库。 */
    val sortDraftRootIds: List<Long> = emptyList(),
    val sortDraftChildIds: Map<Long, List<Long>> = emptyMap(),
    val sortDirty: Boolean = false,
    /** 第 55 批：分类选择页的同父级重名提示。 */
    val pickerError: String = "",
    /** 第 143 批：导出时是否带自定义图标，默认开；三类导出共用。 */
    val includeIcons: Boolean = true,
    /** 第 142 批：全量 CSV 包待确认字节，只在内存，不落盘。 */
    val fullCsvPendingBytes: ByteArray? = null,
    val fullCsvSummary: String = "",
    val fullCsvIcons: List<IconPackCodec.IconEntry> = emptyList()
)

class SettingsViewModel(
    private val repository: LedgerRepository,
    private val categoryDao: CategoryDao,
    private val accountDao: AccountDao,
    private val recordDao: RecordDao,
    private val prefs: LedgerPrefs
) : ViewModel() {

    private val _state = MutableStateFlow(SettingsState())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    init {
        refreshPrefs()
        loadCategories()
        loadAccounts()
    }

    private fun loadAccounts() {
        viewModelScope.launch {
            _state.update { st -> st.copy(
                accounts = accountDao.all(),
                defaultAccountId = prefs.defaultAccountId
            ) }
        }
    }

    /** 第 6 批：默认账户只作记一笔与模板填充的兜底，不自动改已有流水。 */
    fun setDefaultAccountId(id: Long) {
        prefs.defaultAccountId = id
        _state.update { st -> st.copy(
            defaultAccountId = id,
            message = if (id == 0L) "已清除默认账户" else "默认账户已更新"
        ) }
    }

    fun refreshPrefs() {
        _state.update { st -> st.copy(
            thresholdYuan = yuan(prefs.reconcileThresholdCents),
            reverseColors = prefs.reverseColors,
            flagSecure = prefs.flagSecureEnabled,
            appLockEnabled = prefs.appLockEnabled,
            hasPin = prefs.hasPin(),
            defaultCurrency = prefs.defaultCurrency,
            hideAmounts = prefs.hideAmounts,
            includeIcons = prefs.includeIconsInExport
        ) }
    }

    /** 第 143 批：一个开关管加密备份、自动快照、全量 CSV 包三类导出。 */
    fun setIncludeIcons(on: Boolean) {
        prefs.includeIconsInExport = on
        _state.update { st -> st.copy(includeIcons = on) }
    }

    private fun yuan(cents: Long): String =
        java.math.BigDecimal.valueOf(cents, 2).toPlainString()

    fun message(text: String) {
        _state.update { st -> st.copy(message = text, error = "") }
    }

    fun fail(text: String) {
        _state.update { st -> st.copy(error = text, message = "") }
    }

    /**
     * 第 177 批：UI 层已把结果收进对话框与「最近结果」摘要后调用。
     * message / error 是**一次性事件**，消费即清，避免连续两次相同文案不弹、
     * 或退出页面重进把旧结果重放一遍。只改两个展示字符串，MUST NOT 写库 / 刷新 / 落盘。
     */
    fun consumeFeedback() {
        _state.update { st -> st.copy(message = "", error = "") }
    }

    /** 只改默认值，绝不自动改已有账户与流水。 */
    /** 第 13 批：只改显示状态，不写数据、不进备份。 */
    fun setHideAmounts(hidden: Boolean) {
        prefs.hideAmounts = hidden
        com.zwz.offlineledger.ui.components.AmountMask.hidden = hidden
        _state.update { st -> st.copy(hideAmounts = hidden) }
    }

    fun setDefaultCurrency(code: String) {
        require(code in LedgerCurrency.SUPPORTED) { "不支持的币种" }
        prefs.defaultCurrency = code
        _state.update { st -> st.copy(
            defaultCurrency = code,
            message = "默认币种已设为 $code，只影响之后新建的账户。"
        ) }
    }

    /** 显式批量统一：单事务改三张表标签并重算，金额一分不动。 */
    fun applyCurrencyToAll() {
        viewModelScope.launch {
            val code = prefs.defaultCurrency
            runCatching { repository.applyCurrencyToAll(code) }
                .onSuccess {
                    _state.update { st -> st.copy(
                        message = "已把现有账户、流水与回收站的币种标签统一为 $code（金额未变）。",
                        error = ""
                    ) }
                }
                .onFailure {
                    _state.update { st -> st.copy(
                        error = "统一币种失败：" + (it.message ?: it.javaClass.simpleName)
                    ) }
                }
        }
    }

    // ---------------------------------------------------------------
    // 第 22 批：Firefly III 6.6.x 导出迁移。
    // 解析与计划生成都在纯 JVM 层；确认前零写入，确认后单事务。
    fun readFireflyPlan(context: Context, uri: Uri) {
        viewModelScope.launch {
            _state.update { st -> st.copy(
                busy = true, message = "", error = "", firefly = null
            ) }
            try {
                val parsed = withContext(Dispatchers.IO) {
                    val bytes = context.contentResolver.openInputStream(uri)?.use {
                        it.readBytes()
                    } ?: throw IllegalStateException("无法打开所选文件")
                    FireflyCsvCodec.parse(bytes)
                }
                if (!parsed.ok) {
                    _state.update { st -> st.copy(
                        busy = false,
                        error = "Firefly III 导出文件有问题，账本未改动：" +
                            parsed.errors.take(12).joinToString("；")
                    ) }
                    return@launch
                }
                val plan = withContext(Dispatchers.Default) {
                    FireflyCsvCodec.buildPlan(parsed)
                }
                val existingAccounts = withContext(Dispatchers.IO) {
                    accountDao.all().filter { !it.isArchived }
                }
                val existingCategories = withContext(Dispatchers.IO) {
                    categoryDao.all().filter { !it.isArchived }
                }
                // 第 123 批：账户映射复用第 98 批 resolveAccount 的
                // 「(纯名, last4) 复合键 + 卡种词归一 + 同名多条报歧义」口径。
                // FF3 原始名先经 FireflyAccountName.parse 拆出裸尾数，
                // Unique 才自动映射；Missing / Ambiguous 一律 isNew，
                // MUST NOT 静默取同名第一张卡。
                val accountRefs = existingAccounts.map {
                    AccountRef(it.id, it.name, it.cardLast4)
                }
                val accountChoices = plan.accountNames.map { name ->
                    val parsed = FireflyAccountName.parse(name)
                    val match = resolveAccount(
                        accountRefs,
                        ParsedAccount(parsed.pureName, parsed.cardLast4)
                    )
                    val hit = (match as? AccountMatch.Unique)?.ref
                    val resolved = hit?.let { r ->
                        existingAccounts.firstOrNull { it.id == r.id }
                    }
                    FireflyAccountChoice(
                        sourceName = name,
                        targetName = resolved?.name ?: "",
                        targetCardLast4 = resolved?.cardLast4,
                        isNew = resolved == null,
                        type = resolved?.type?.name
                            ?: FireflyCsvCodec.inferAccountType(name),
                        sourceCardLast4 = parsed.cardLast4
                    )
                }
                // 第 123 批：四级分类推断（同父级二级 → 一级 → 全局唯一二级 → 原名新建）。
                // 推断放纯 JVM 出口，ViewModel 只负责把 id 与显示名写进 choice。
                val categoryRefs = existingCategories.map {
                    FireflyCategoryRef(it.id, it.name, it.type.name, it.parentId, it.level)
                }
                val categoryChoices = plan.categoryKeys.map { ck ->
                    val hit = FireflyCategoryInference.pick(
                        categoryRefs, ck.type, ck.root, ck.child
                    )
                    val display = hit?.let { h ->
                        if (h.level == 1) {
                            val parent = existingCategories.firstOrNull {
                                it.id == h.parentId
                            }?.name
                            (parent?.plus(" / ") ?: "") + h.name
                        } else h.name
                    } ?: ""
                    FireflyCategoryChoice(
                        key = ck.key(),
                        root = ck.root,
                        child = ck.child,
                        type = ck.type,
                        targetRoot = "",
                        skip = false,
                        targetCategoryId = hit?.id,
                        targetDisplayName = display
                    )
                }
                // 与 repository 的 openingBySource 完全同源：OPENING 行按源名累加分。
                val openingBySource = withContext(Dispatchers.Default) {
                    val m = HashMap<String, Long>()
                    plan.entries.filter { it.kind == FireflyKind.OPENING }.forEach { e ->
                        val c = Cents.fromYuan(e.amountYuan).value
                        m[e.accountName] = (m[e.accountName] ?: 0L) + c
                    }
                    m.toMap()
                }
                _state.update { st -> st.copy(
                    busy = false,
                    firefly = FireflyImportState(
                        plan, accountChoices, categoryChoices,
                        openingBySource = openingBySource
                    )
                ) }
            } catch (e: Exception) {
                _state.update { st -> st.copy(
                    busy = false,
                    error = "读取失败，账本未改动：" + (e.message ?: e.javaClass.simpleName)
                ) }
            }
        }
    }

    fun updateFireflyAccount(choice: FireflyAccountChoice) {
        val cur = _state.value.firefly ?: return
        _state.update { st -> st.copy(
            firefly = cur.copy(
                accounts = cur.accounts.map {
                    if (it.sourceName == choice.sourceName) choice else it
                }
            )
        ) }
    }

    fun updateFireflyCategory(choice: FireflyCategoryChoice) {
        val cur = _state.value.firefly ?: return
        _state.update { st -> st.copy(
            firefly = cur.copy(
                categories = cur.categories.map {
                    if (it.key == choice.key) choice else it
                }
            )
        ) }
    }

    fun setFireflyOpeningPolicy(value: FireflyOpeningPolicy) {
        val cur = _state.value.firefly ?: return
        _state.update { st -> st.copy(firefly = cur.copy(openingPolicy = value)) }
    }

    fun cancelFireflyImport() {
        _state.update { st -> st.copy(firefly = null) }
    }

    fun clearFireflyResult() {
        _state.update { st -> st.copy(fireflyResult = null) }
    }

    /**
     * 第 25 批：状态机单一出口。原实现先 launch loadCategories()/loadAccounts()，
     * 再用非原子的 `_state.value = _state.value.copy(...)` 写结果；并行 reload
     * 协程基于旧快照回写时会把 fireflyResult 覆盖回 null、busy 覆盖回 true，
     * 真机表现就是「只有正在导入动画」。现在全部状态写走 update（原子），
     * 结果只在成功分支赋一次，finally 只兜底复位 busy；失败同样出结果卡。
     */
    fun confirmFireflyImport() {
        val cur = _state.value.firefly ?: return
        val mapping = FireflyMapping(
            accounts = cur.accounts.associateBy { it.sourceName },
            categories = cur.categories.associateBy { it.key },
            openingPolicy = cur.openingPolicy
        )
        val totalRows = cur.plan.recordCount + cur.plan.openingCount + cur.plan.skippedCount
        viewModelScope.launch {
            val started = System.currentTimeMillis()
            _state.update {
                st -> st.copy(busy = true, message = "", error = "", fireflyResult = null)
            }
            try {
                val outcome = withContext(Dispatchers.IO) {
                    repository.importFirefly(cur.plan, mapping)
                }
                val result = outcome.copy(
                    success = true,
                    durationMs = System.currentTimeMillis() - started,
                    totalRows = totalRows
                )
                DataRefreshBus.notifyChanged()
                _state.update { st ->
                    st.copy(
                        busy = false, firefly = null, fireflyResult = result,
                        message = "Firefly III 迁移完成：写入 " + result.written +
                            " 条流水、跳过 " + result.skipped + " 条重复；余额已重算。"
                    )
                }
                loadCategories()
                loadAccounts()
            } catch (e: Exception) {
                val reason = e.message ?: e.javaClass.simpleName
                _state.update { st ->
                    st.copy(
                        busy = false,
                        fireflyResult = FireflyImportOutcome(
                            written = 0, skipped = 0, newAccounts = 0,
                            newCategories = 0, openingsApplied = 0, openingsSkipped = 0,
                            success = false, errorMessage = reason,
                            durationMs = System.currentTimeMillis() - started,
                            totalRows = totalRows
                        ),
                        error = "迁移失败，已整体回滚，账本未改动：" + reason
                    )
                }
            } finally {
                _state.update { st -> st.copy(busy = false) }
            }
        }
    }

    // ---------------------------------------------------------------
    fun setThresholdYuan(text: String) {
        _state.update { st -> st.copy(thresholdYuan = text) }
        val cents = try {
            com.zwz.offlineledger.core.money.Cents.fromYuan(text).value
        } catch (e: Exception) {
            null
        }
        if (cents != null && cents >= 0) prefs.reconcileThresholdCents = cents
    }

    fun setReverseColors(enabled: Boolean) {
        prefs.reverseColors = enabled
        LedgerColors.applyReverseColors(enabled)
        refreshPrefs()
    }

    fun setFlagSecure(enabled: Boolean) {
        prefs.flagSecureEnabled = enabled
        refreshPrefs()
        message("最近任务防泄露已" + (if (enabled) "开启" else "关闭") +
            "；重新进入应用后完全生效。")
    }

    fun setAppLock(enabled: Boolean) {
        if (enabled && !prefs.hasPin()) {
            fail("请先设置 PIN，否则生物识别不可用时无法进入账本")
            return
        }
        prefs.appLockEnabled = enabled
        refreshPrefs()
        message("应用锁已" + (if (enabled) "开启，下次冷启动 / 切回应用时生效" else "关闭"))
    }

    fun setPin(pin: String) {
        try {
            prefs.setPin(pin)
            refreshPrefs()
            message("PIN 已设置（加盐 hash 存储，不含明文）")
        } catch (e: IllegalArgumentException) {
            fail(e.message ?: "PIN 格式不合法")
        }
    }

    fun clearPin() {
        prefs.clearPin()
        refreshPrefs()
        message("PIN 已清除，应用锁同时关闭")
    }

    fun runHealthCheck() {
        viewModelScope.launch {
            try {
                val h = repository.checkAndRepair()
                val text = "账本自检：检查 ${h.checkedAccounts} 个账户，" +
                    "修复 ${h.repairedAccounts} 个，偏差合计 ${h.driftCents} 分。"
                _state.update { st -> st.copy(healthText = text, message = text, error = "") }
            } catch (e: Exception) {
                fail("自检失败：" + (e.message ?: e.javaClass.simpleName))
            }
        }
    }

    // ---------------------------------------------------------------
    fun loadCategories() {
        viewModelScope.launch {
            val all = withContext(Dispatchers.IO) { categoryDao.all() }
            // 第 13 批：一条 GROUP BY 拿全部笔数，再在纯 JVM 层把二级累加进一级。
            val direct = withContext(Dispatchers.IO) {
                recordDao.insightCategoryCounts().associate { it.categoryId to it.cnt }
            }
            val parentOf = all.associate { it.id to it.parentId }
            val counts = InsightData.rollupCounts(direct, parentOf)
            _state.update { st -> st.copy(categories = all, categoryCounts = counts) }
        }
    }

    /** 分类详情：带 LIMIT，MUST NOT 全量加载；一级能看到其下所有二级流水。 */
    fun openCategoryDetail(id: Long, name: String) {
        viewModelScope.launch {
            val rows = withContext(Dispatchers.IO) {
                recordDao.insightCategoryDetailRows(id, 30)
            }
            _state.update { st -> st.copy(
                categoryDetailName = name, categoryDetail = rows
            ) }
        }
    }

    fun closeCategoryDetail() {
        _state.update { st -> st.copy(categoryDetailName = "", categoryDetail = emptyList()) }
    }

    fun createCategory(name: String, type: RecordType, parentId: Long?) {
        viewModelScope.launch {
            try {
                val level = if (parentId == null) 0 else 1
                repository.createCategory(
                    CategoryEntity(
                        name = name.trim(), type = type, parentId = parentId, level = level
                    )
                )
                loadCategories()
                message("已新增分类「${name.trim()}」")
            } catch (e: IllegalArgumentException) {
                fail(e.message ?: "分类不合法")
            }
        }
    }

    fun renameCategory(id: Long, name: String) {
        viewModelScope.launch {
            try {
                repository.renameCategory(id, name)
                loadCategories()
            } catch (e: IllegalArgumentException) {
                fail(e.message ?: "改名失败")
            }
        }
    }

    fun archiveCategory(id: Long) {
        viewModelScope.launch {
            repository.archiveCategory(id)
            loadCategories()
            message("分类已归档；历史流水归属不变")
        }
    }

    /** 第三批：删除分类（有流水自动归档）与恢复归档分类。 */
    fun deleteCategory(id: Long) {
        viewModelScope.launch {
            try {
                repository.deleteCategory(id)
                loadCategories()
                message("分类已处理：无流水则删除，有流水则归档，历史流水归属不变")
            } catch (e: IllegalArgumentException) {
                fail(e.message ?: "删除失败")
            }
        }
    }

    fun restoreCategory(id: Long) {
        viewModelScope.launch {
            repository.restoreCategory(id)
            loadCategories()
            message("分类已恢复")
        }
    }

    /** 第 30 批：启用/停用只改标志，不删行、不改历史；统计与导出仍读全量。 */
    fun setCategoryEnabled(id: Long, enabled: Boolean) {
        viewModelScope.launch {
            categoryDao.setEnabled(id, enabled)
            loadCategories()
            message(if (enabled) "分类已启用，记一笔可选" else "分类已停用，历史仍计入统计")
        }
    }

    /** 排序作用域：支出/收入 + 一级/二级 + 所属父级。二级只在自己一级内排。 */
    private fun groupKey(c: CategoryEntity) =
        Triple<RecordType, Int, Long?>(c.type, c.level, c.parentId)

    /**
     * 第 15 批：修「排序点了没反应」的真 bug。
     * 原实现把全部未归档分类（一级+二级、支出+收入）当成一个数组交换相邻项，
     * UI 过滤出 roots / children 后常常什么都没变。
     * 现在按 (type, level, parentId) 分组：组内用新顺序，组间保持原 sortOrder 相对次序，
     * 拼成全量 id 列表一次性写入 0..n-1。DAO 与表结构一字不动。
     */
    private suspend fun persistWithGroup(
        newGroupIds: List<Long>,
        key: Triple<RecordType, Int, Long?>
    ) {
        val all = _state.value.categories
        val active = all.filter { !it.isArchived }.sortedBy { it.sortOrder }
        val rebuilt = mutableListOf<Long>()
        val seen = mutableSetOf<Triple<RecordType, Int, Long?>>()
        active.forEach { c ->
            val k = groupKey(c)
            if (k !in seen) {
                seen += k
                if (k == key) rebuilt.addAll(newGroupIds)
                else rebuilt.addAll(active.filter { groupKey(it) == k }.map { it.id })
            }
        }
        repository.reorderCategories(rebuilt + all.filter { it.isArchived }.map { it.id })
    }

    fun moveCategory(id: Long, delta: Int) {
        viewModelScope.launch {
            val cur = _state.value.categories.firstOrNull { it.id == id } ?: return@launch
            if (cur.isArchived) return@launch
            val key = groupKey(cur)
            val group = _state.value.categories
                .filter { !it.isArchived && groupKey(it) == key }
                .sortedBy { it.sortOrder }
            val idx = group.indexOfFirst { it.id == id }
            val target = idx + delta
            if (idx < 0 || target !in group.indices) return@launch
            val swapped = group.toMutableList().apply {
                val a = this[idx]; this[idx] = this[target]; this[target] = a
            }
            persistWithGroup(swapped.map { it.id }, key)
            loadCategories()
        }
    }

    /** 第 15 批：一级拖拽落库，只替换当前收支类型的一级组。 */
    fun commitRootOrder(orderedRootIds: List<Long>, type: RecordType) {
        viewModelScope.launch {
            val all = _state.value.categories
            val byId = all.associateBy { it.id }
            val key = Triple<RecordType, Int, Long?>(type, 0, null)
            val valid = orderedRootIds.mapNotNull { byId[it] }
                .filter { !it.isArchived && it.level == 0 && it.type == type }
                .map { it.id }
            val tail = all.filter { !it.isArchived && it.level == 0 && it.type == type }
                .map { it.id }.filter { it !in valid }
            persistWithGroup(valid + tail, key)
            loadCategories()
        }
    }

    /** 第 16 批：二级 chips 拖拽落库，只替换该父级下的二级组（作用域仍按三元组）。 */
    fun commitChildOrder(parentId: Long, orderedChildIds: List<Long>) {
        viewModelScope.launch {
            val all = _state.value.categories
            val parent = all.firstOrNull { it.id == parentId } ?: return@launch
            val byId = all.associateBy { it.id }
            val key = Triple<RecordType, Int, Long?>(parent.type, 1, parentId)
            val valid = orderedChildIds.mapNotNull { byId[it] }
                .filter { !it.isArchived && it.level == 1 && it.parentId == parentId }
                .map { it.id }
            val tail = all.filter { !it.isArchived && groupKey(it) == key }
                .map { it.id }.filter { it !in valid }
            persistWithGroup(valid + tail, key)
            loadCategories()
        }
    }

    // ---------------------------------------------------------------
    // 第 55 批：分类排序页的临时顺序（draft）与分类选择页的重名校验。
    // draft 与已落库 sortOrder 完全分离，拖动只改内存；
    // 点「保存」才一次性按 (type, level, parentId) 三元组写回。
    // ---------------------------------------------------------------
    fun beginSort(type: RecordType) {
        val active = _state.value.categories.filter { !it.isArchived }
        val roots = active.filter { it.level == 0 && it.type == type }
            .sortedBy { it.sortOrder }
            .map { it.id }
        val kids = roots.associateWith { rid ->
            active.filter { it.level == 1 && it.parentId == rid }
                .sortedBy { it.sortOrder }
                .map { it.id }
        }
        _state.update { st -> st.copy(
            sortDraftRootIds = roots,
            sortDraftChildIds = kids,
            sortDirty = false
        ) }
    }

    fun moveDraftRootByIndex(from: Int, to: Int) {
        _state.update { st ->
            val list = st.sortDraftRootIds.toMutableList()
            if (from in list.indices && to in list.indices) {
                list.add(to, list.removeAt(from))
                st.copy(sortDraftRootIds = list, sortDirty = true)
            } else {
                st
            }
        }
    }

    fun moveDraftChildByIndex(parentId: Long, from: Int, to: Int) {
        _state.update { st ->
            val list = st.sortDraftChildIds[parentId].orEmpty().toMutableList()
            if (from in list.indices && to in list.indices) {
                list.add(to, list.removeAt(from))
                st.copy(
                    sortDraftChildIds = st.sortDraftChildIds + (parentId to list),
                    sortDirty = true
                )
            } else {
                st
            }
        }
    }

    fun discardSort() {
        _state.update { st -> st.copy(
            sortDraftRootIds = emptyList(),
            sortDraftChildIds = emptyMap(),
            sortDirty = false
        ) }
    }

    /** 保存：一次写库后同步刷新 state，再回调返回，避免列表页读到旧顺序。 */
    fun saveSort(type: RecordType, onDone: () -> Unit) {
        viewModelScope.launch {
            val snapshot = _state.value
            val ordered = CategoryManagementRules.rebuildOrder(
                all = snapshot.categories.map { c ->
                    CategoryManagementRules.Item(
                        id = c.id,
                        type = c.type.name,
                        level = c.level,
                        parentId = c.parentId,
                        sortOrder = c.sortOrder,
                        archived = c.isArchived
                    )
                },
                type = type.name,
                draftRoots = snapshot.sortDraftRootIds,
                draftChildren = snapshot.sortDraftChildIds
            )
            repository.reorderCategories(ordered)
            val fresh = withContext(Dispatchers.IO) { categoryDao.all() }
            val direct = withContext(Dispatchers.IO) {
                recordDao.insightCategoryCounts().associate { it.categoryId to it.cnt }
            }
            val counts = InsightData.rollupCounts(
                direct, fresh.associate { it.id to it.parentId }
            )
            _state.update { st -> st.copy(
                categories = fresh,
                categoryCounts = counts,
                sortDraftRootIds = emptyList(),
                sortDraftChildIds = emptyMap(),
                sortDirty = false,
                message = "分类顺序已保存"
            ) }
            onDone()
        }
    }

    fun validatePickerName(name: String, type: RecordType, parentId: Long?): String? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return "请填名称"
        val level = if (parentId == null) 0 else 1
        val siblings = _state.value.categories
            .filter {
                !it.isArchived && it.type == type &&
                    it.level == level && it.parentId == parentId
            }
            .map { it.name }
        return if (CategoryManagementRules.isDuplicate(siblings, trimmed)) {
            "同一级下已有同名分类"
        } else null
    }

    fun clearPickerError() {
        _state.update { st ->
            if (st.pickerError.isEmpty()) st else st.copy(pickerError = "")
        }
    }

    /** 同步返回是否成功，UI 据此清空名称但保留父级 / 类型 / 焦点（继续添加）。 */
    fun submitPicker(name: String, type: RecordType, parentId: Long?): Boolean {
        val err = validatePickerName(name, type, parentId)
        if (err != null) {
            _state.update { st -> st.copy(pickerError = err) }
            return false
        }
        _state.update { st -> st.copy(pickerError = "") }
        createCategory(name.trim(), type, parentId)
        return true
    }

    /** 供 UI 显示默认阈值，避免有人把偏好写成非法值后界面一片空白。 */
    val defaultThresholdCents: Long = Reconciliation.TAIL_DIFFERENCE_THRESHOLD_CENTS


    // ---------------------------------------------------------------
    // 第 143 批：导出 / 恢复回到单文件容器，目录扫描与多份清单整块删除。
    // ---------------------------------------------------------------
    fun exportTo(context: Context, uri: Uri, passphrase: CharArray) {
        viewModelScope.launch {
            _state.update { st -> st.copy(busy = true, message = "", error = "") }
            try {
                val result = withContext(Dispatchers.IO) {
                    val extras = BackupFolderIo.captureExtras(context, prefs)
                    val snapshot = repository.exportSnapshot(extras)
                    val json = BackupExporter.encode(snapshot)
                    val blob = SecureBackupCodec.encode(json, passphrase)
                    val includeIcons = _state.value.includeIcons
                    val name = BackupFolderIo.writeBackup(context, uri, blob, includeIcons)
                    val iconCount = if (includeIcons) {
                        BackupFolderIo.collectLocalIcons(context).size
                    } else 0
                    "已导出加密备份（单文件 " + name + "，" + blob.size +
                        " 字节密文，" + snapshot.records.size + " 条流水）。" +
                        "数据由口令加密；图标为容器内可选的明文条目" +
                        (if (iconCount > 0) "，含 " + iconCount + " 张。" else "，本次未包含。")
                }
                _state.update { st -> st.copy(busy = false, message = result) }
            } catch (e: Exception) {
                _state.update { st -> st.copy(
                    busy = false,
                    error = "导出失败：" + (e.message ?: e.javaClass.simpleName)
                ) }
            }
        }
    }

    /** 读单文件容器：裸密文存量备份 / 新容器都行，图标缺失只降级。 */
    fun importFrom(context: Context, uri: Uri, passphrase: CharArray) {
        viewModelScope.launch {
            _state.update { st -> st.copy(busy = true, message = "", error = "") }
            try {
                val result = withContext(Dispatchers.IO) {
                    val container = BackupFolderIo.readContainer(context, uri)
                    val name = BackupFolderIo.displayNameOf(context, uri) ?: "加密备份"
                    BackupFolderIo.restore(
                        context, repository, container.data,
                        passphrase, container.icons, name
                    )
                }
                DataRefreshBus.notifyChanged()
                loadCategories()
                _state.update { st -> st.copy(busy = false, message = result) }
            } catch (e: Exception) {
                _state.update { st -> st.copy(
                    busy = false,
                    error = "导入失败，原账本未改动：" + (e.message ?: e.javaClass.simpleName)
                ) }
            }
        }
    }

    // ---------------------------------------------------------------
    // 「导入账单」：只吃第三方账单；旧 16 列自有 CSV 不再提供回灌。
    // ---------------------------------------------------------------
    fun readCsvPlan(context: Context, uri: Uri) {
        viewModelScope.launch {
            _state.update { st -> st.copy(busy = true, message = "", error = "", csvPlan = null) }
            try {
                val parsed = withContext(Dispatchers.IO) {
                    val bytes = context.contentResolver.openInputStream(uri)?.use {
                        it.readBytes()
                    } ?: throw IllegalStateException("无法打开所选文件")
                    if (CsvCodec.detectFormat(bytes) == CsvFormat.OWN) {
                        return@withContext CsvParseResult(
                            emptyList(),
                            listOf(
                                "这是本 App 旧版导出的 16 列 CSV，v0.2.120 起已不再提供回灌。" +
                                    "完整导出与重建请用「导出全量 CSV 包」；" +
                                    "「导入账单」仅用于支付宝 / 微信 / 银行等第三方账单。"
                            )
                        )
                    }
                    CsvCodec.parseImport(bytes)
                }
                if (!parsed.ok) {
                    _state.update { st -> st.copy(
                        busy = false,
                        error = "账单文件有问题，账本未改动：\n" + parsed.errors.joinToString("\n")
                    ) }
                } else {
                    val candidates = withContext(Dispatchers.IO) {
                        repository.findImportCandidates(parsed.rows)
                    }
                    _state.update { st -> st.copy(
                        busy = false,
                        csvPlan = CsvImportPlan(
                            rows = parsed.rows,
                            candidates = candidates,
                            skipRowIndexes = candidates.map { it.rowIndex }.toSet(),
                            notices = parsed.notices
                        )
                    ) }
                }
            } catch (e: Exception) {
                _state.update { st -> st.copy(
                    busy = false,
                    error = "读取失败，账本未改动：" + (e.message ?: e.javaClass.simpleName)
                ) }
            }
        }
    }

    fun cancelCsvImport() {
        _state.update { st -> st.copy(csvPlan = null) }
    }

    /** 第 23 批：逐笔切换「跳过该行 / 仍导入」，绝不自动合并或删除。 */
    fun toggleCsvCandidate(rowIndex: Int) {
        val plan = _state.value.csvPlan ?: return
        val next = plan.skipRowIndexes.toMutableSet()
        if (!next.add(rowIndex)) next.remove(rowIndex)
        _state.update { st -> st.copy(
            csvPlan = plan.copy(skipRowIndexes = next)
        ) }
    }

    /** 确认后单事务批量写入；任一步失败整体回滚（Repository 内保证）。 */
    fun confirmCsvImport() {
        val plan = _state.value.csvPlan ?: return
        val rows = plan.rows.filterIndexed { i, _ -> i !in plan.skipRowIndexes }
        val skippedByUser = plan.rows.size - rows.size
        viewModelScope.launch {
            _state.update { st -> st.copy(busy = true, message = "", error = "") }
            try {
                val outcome = withContext(Dispatchers.IO) {
                    repository.importRecords(rows)
                }
                DataRefreshBus.notifyChanged()
                _state.update { st -> st.copy(
                    busy = false, csvPlan = null,
                    message = "导入完成：写入 " + outcome.written + " 条、" +
                        "跳过 " + outcome.skipped + " 条重复；疑似匹配 " +
                        plan.candidates.size + " 项，按你的勾选跳过 " +
                        skippedByUser + " 行；余额已重算。" +
                        (if (plan.notices.isEmpty()) ""
                         else " 格式跳过 " + plan.notices.size + " 行：" +
                              plan.notices.take(3).joinToString("；") +
                              (if (plan.notices.size > 3) " 等" else ""))
                ) }
            } catch (e: Exception) {
                _state.update { st -> st.copy(
                    busy = false,
                    error = "导入失败：" + (e.message ?: e.javaClass.simpleName)
                ) }
            }
        }
    }

    // ---------------------------------------------------------------
    // 第 170 批：「导入中行流水」。
    // 本机转出的 UTF-8 文本 -> 纯 JVM 解析与三道自检 -> 预览二次确认
    // -> 单事务内前移期初 / 起算日并写流水。取消 / 失败账本零改动。
    // ---------------------------------------------------------------
    fun readBocPlan(context: Context, uri: Uri) {
        viewModelScope.launch {
            _state.update { st -> st.copy(
                busy = true, message = "", error = "", boc = null
            ) }
            try {
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use {
                        it.readBytes()
                    } ?: throw IllegalStateException("无法打开所选文件")
                }
                val parsed: BocParseResult = withContext(Dispatchers.IO) {
                    BocStatementCodec.parse(bytes)
                }
                if (!parsed.ok || parsed.statement == null) {
                    _state.update { st -> st.copy(
                        busy = false,
                        error = "中行流水文件有问题，账本未改动：\n" +
                            parsed.errors.joinToString("\n")
                    ) }
                    return@launch
                }
                // 第 179 批：账户列表 MUST 每次从 DAO 读，不能用 init 时的快照。
                // 连续导入多年份时，上一批已把 initialBalanceCents / initialBalanceDate
                // 前移，快照不刷新会让下一批的起点自检用旧期初算，必被拒。
                val accounts = withContext(Dispatchers.IO) {
                    accountDao.all()
                }.filter { !it.isArchived }
                if (accounts.isEmpty()) {
                    _state.update { st -> st.copy(
                        busy = false, error = "请先在资产页创建一个账户，再导入中行流水"
                    ) }
                    return@launch
                }
                val target = _state.value.bocTargetAccountId
                    ?.let { id -> accounts.firstOrNull { it.id == id }?.id }
                    ?: accounts.first().id
                buildBocPlan(parsed.statement, target, null, parsed.notices)
            } catch (e: Exception) {
                _state.update { st -> st.copy(
                    busy = false,
                    error = "读取失败，账本未改动：" + (e.message ?: e.javaClass.simpleName)
                ) }
            }
        }
    }

    /** 第三道自检在预览侧做：B₀ MUST 等于首行反推的交易前余额。 */
    private suspend fun buildBocPlan(
        st: BocStatement,
        accountId: Long,
        prev: BocImportPlan?,
        notices: List<String>
    ) {
        // 第 179 批：预览的账户状态 MUST 是「当前库里」的真相源。
        // initialBalanceCents / initialBalanceDate / cardLast4 / lastReconciledAt
        // 会随上一批导入前移；用 _state.value.accounts 快照会让连续导入多年份
        // 的第三道起点自检必拒（表现为必须退出设置页重进才导得进去）。
        val all = withContext(Dispatchers.IO) {
            accountDao.all()
        }.filter { !it.isArchived }
        val acc = all.firstOrNull { it.id == accountId }
        if (acc == null) {
            _state.update { s -> s.copy(busy = false, boc = null, error = "目标账户不存在") }
            return
        }
        val cardLast4 = acc.cardLast4 ?: ""
        // 第 189 批：逐行人工覆盖先落到「有效行列表」，再统一走识别 / Δ_R / 三道自检。
        // MUST NOT 在确认导入时临时拼类型，否则 B₀ 与余额链会和预览不一致。
        val overrides = prev?.rowOverrides ?: emptyMap()
        val onlyTail4 = prev?.onlyTail4 ?: _state.value.bocOnlyTail4
        val effRows = st.rows.mapIndexed { i, r ->
            val t = overrides[i]?.type
            // 强制标记投资却没指定账户时 MUST NOT 改写 type，否则写库会整批拒。
            if (t == "INVESTMENT" && overrides[i]?.investmentAccountId == null) r
            else if (t != null && t != r.type) r.copy(type = t) else r
        }
        val effStatement = st.copy(rows = effRows)
        val investAccounts = all.filter {
            !it.isArchived && it.type == com.zwz.offlineledger.data.model.AccountType.INVESTMENT
        }
        // 第 189 批：识别词是账户级 OR 整串匹配，尾 4 唯一绑定仍是硬条件。
        val invScan = BocInvestmentHints.scan(
            effRows, all, !(prev?.investmentEnabled ?: true), onlyTail4
        )
        val linkScan = BocInvestmentHints.suggestLinks(effRows, invScan)
        val linkAccepted = prev?.investmentLinkAccepted ?: false
        val invEnabled = prev?.investmentEnabled ?: true
        // 第 189 批：全库关联买入候选，按投资账户分组，供预览逐行指定。
        val buyCandidates = investAccounts.associateWith { a ->
            withContext(Dispatchers.IO) {
                recordDao.investmentBuyCandidates(a.id, null)
            }
        }.mapKeys { it.key.id }
        val candById = buyCandidates.values.flatten().associateBy { it.id }

        // 应用逐行覆盖到最终识别结果；四个集合是写库唯一真相。
        val effAccountIds = invScan.accountIds.toMutableMap()
        // 第 195 批：本金 MUST NOT 来自互链建议；一律沿用识别侧安全默认（amount）。
        val effPrincipals = invScan.principals.toMutableMap()
        val effBuy = invScan.buyIndexes.toMutableSet()
        val effLinks = (if (linkAccepted && invEnabled) linkScan.links else emptyMap()).toMutableMap()
        val effLinkRecordIds = LinkedHashMap<Int, Long>()
        overrides.forEach { (i, ov) ->
            val r = effRows[i]
            val amount = BocInvestmentHints.centsOf(r.amountYuan)
            when (ov.type) {
                "INVESTMENT" -> {
                    val aid = ov.investmentAccountId ?: effAccountIds[i]
                    if (aid != null) {
                        effAccountIds[i] = aid
                        if (r.type == "EXPENSE") {
                            effBuy += i
                            effPrincipals[i] = amount
                        } else {
                            effBuy -= i
                            val buyId = ov.linkedBuyId
                            val linked = buyId?.let { candById[it] }
                            val acc = investAccounts.firstOrNull { it.id == aid }
                            effPrincipals[i] = linked?.amountCents
                                ?: acc?.balanceCents ?: amount
                            if (buyId != null) effLinkRecordIds[i] = buyId
                        }
                    }
                }
                "EXPENSE", "INCOME" -> {
                    effAccountIds.remove(i)
                    effPrincipals.remove(i)
                    effBuy -= i
                    effLinks.remove(i)
                    effLinkRecordIds.remove(i)
                }
                else -> {
                    val buyId = ov.linkedBuyId
                    if (buyId != null && i in effAccountIds) {
                        effLinkRecordIds[i] = buyId
                        candById[buyId]?.let { effPrincipals[i] = it.amountCents }
                    }
                }
            }
        }
        // 第 188/189 批：Δ_R 与写库本金 MUST 同源，且用有效行列表重算。
        val invDelta = BocStatementCodec.deltaCentsForInvestment(
            effStatement, effBuy, effPrincipals
        )
        val dup = withContext(Dispatchers.IO) {
            repository.bocDuplicateCount(cardLast4, st.sourceKeys)
        }
        if (st.sourceKeys.isNotEmpty() && dup == st.sourceKeys.size) {
            _state.update { s -> s.copy(
                busy = false, boc = null,
                message = "这份中行流水已全部导入过（" + dup +
                    " 行），账本未改动，期初余额未再次改写。"
            ) }
            return
        }
        val earliest = st.earliestLocalDate
        val latest = st.rows.maxOf { it.date.replace("-", "").toInt() }
        val curDate = acc.initialBalanceDate
        val overlap = BocStatementCodec.overlapsInitialDate(latest, curDate)
        val rangeChecks = st.checks + listOf(
            "本批区间：$earliest ~ $latest",
            "账户当前起算日：${curDate ?: "未指定"}",
            if (overlap) "⚠️ 区间与起算日重叠：请在本机用 --until 裁剪后重试，App 不自动截断"
            else "区间早于起算日，无重叠"
        )

        val b0 = BocStatementCodec.newInitialBalanceCents(
            acc.initialBalanceCents, invDelta
        )
        if (b0 != effStatement.openingBeforeFirstCents) {
            _state.update { s -> s.copy(
                busy = false, boc = null,
                error = "起点校验不通过，整批未导入：当前期初 − 本批净变动 = " +
                    Cents(b0).toYuanString() + " 元，流水首行反推为 " +
                    Cents(st.openingBeforeFirstCents).toYuanString() +
                    " 元。可能选错账户、文件缺页、起算日填的不是银行当日快照，" +
                    "或导出区间跨过了当前起算日（请在本机用 --until 裁剪）。"
            ) }
            return
        }
        val categories = _state.value.categories
        val expenseRoots = categories.filter {
            it.level == 0 && !it.isArchived && it.type == RecordType.EXPENSE
        }.map { it.name }
        val incomeRoots = categories.filter {
            it.level == 0 && !it.isArchived && it.type == RecordType.INCOME
        }.map { it.name }
        val expenseRoot = prev?.expenseRoot
            ?: (expenseRoots.firstOrNull { it == "其他" } ?: expenseRoots.firstOrNull() ?: "其他")
        val incomeRoot = prev?.incomeRoot
            ?: (incomeRoots.firstOrNull { it == "其他收入" }
                ?: incomeRoots.firstOrNull() ?: "其他收入")
        // 第 185 批：逐行把关键词建议与本机分类表比对。
        // 命中目标被删 / 改名 / 归档 MUST 回退默认根并给可读提示，MUST NOT 整批拒。
        // categoryRoot 本来就是每行独立、写入层逐行查分类，所以不碰事务与公式。
        val hitRowIndexes = mutableSetOf<Int>()
        val categoryNotices = mutableListOf<String>()
        val rows = effRows.mapIndexed { i, r ->
            val hint = st.hints.getOrNull(i)
            val type = RecordType.valueOf(r.type)
            val rootEntity = hint?.let { h ->
                categories.firstOrNull {
                    it.level == 0 && !it.isArchived && it.type == type && it.name == h.root
                }
            }
            val childEntity = if (rootEntity != null && hint?.child != null) {
                categories.firstOrNull {
                    it.level == 1 && it.parentId == rootEntity.id &&
                        !it.isArchived && it.name == hint.child
                }
            } else null
            val defaultRoot = if (r.type == "EXPENSE") expenseRoot else incomeRoot
            val base = r.copy(accountName = acc.name, cardLast4 = cardLast4)
            when {
                rootEntity == null && hint != null -> {
                    categoryNotices += "第 ${i + 2} 行关键词命中「" + hint.root +
                        "」，但本机没有该分类，已回退默认根"
                    base.copy(categoryRoot = defaultRoot, category = "")
                }
                rootEntity != null -> {
                    hitRowIndexes += i
                    // child 不存在即只落一级，写入层会回退 root.id，MUST NOT 抛异常。
                    base.copy(
                        categoryRoot = rootEntity.name,
                        category = childEntity?.name ?: ""
                    )
                }
                else -> base.copy(categoryRoot = defaultRoot, category = "")
            }
        }
        val label = { r: com.zwz.offlineledger.backup.csv.CsvRow ->
            r.categoryRoot + if (r.category.isNotBlank()) " > " + r.category else ""
        }
        val categorySummary = mutableListOf<String>()
        val hitHints = hitRowIndexes.mapNotNull { st.hints.getOrNull(it) }
        categorySummary += "按银行关键词命中 " + hitRowIndexes.size + " 笔（交易名称 " +
            hitHints.count { it.source == "交易名称" } + " / 附言 " +
            hitHints.count { it.source == "附言" } + "），不受默认根切换影响"
        rows.mapIndexed { i, r -> i to r }
            .filter { it.first in hitRowIndexes }
            .groupBy { label(it.second) }
            .forEach { (k, list) -> categorySummary += list.size.toString() + " 笔 → " + k }
        categorySummary += (effRows.size - hitRowIndexes.size).toString() +
            " 笔未命中 → 当前默认根"

        val candidates = withContext(Dispatchers.IO) {
            repository.findImportCandidates(rows)
        }
        val skipped = candidates.map { it.rowIndex }.toSet()
        // 第 195 批：成本池只读推演 = 全库已有 INVESTMENT 行 + 本批有效投资行。
        // 年份倒序时买入行可能还没入库，故结果标注「暂定值」，写入值恒为安全默认。
        val investIds = investAccounts.map { it.id }.toSet()
        val dbPoolRows = withContext(Dispatchers.IO) { recordDao.investmentRowsForPool() }
            .map { e ->
                InvestmentPoolRow(
                    key = e.id, localDate = e.localDate, timestamp = e.timestamp,
                    amountCents = e.amountCents,
                    isBuy = e.toAccountId != null && e.toAccountId in investIds
                )
            }
        val batchPoolRows = effRows.mapIndexedNotNull { i, r ->
            if (i in skipped || effAccountIds[i] == null) return@mapIndexedNotNull null
            InvestmentPoolRow(
                key = -(i.toLong() + 1L),
                localDate = r.date.replace("-", "").toIntOrNull() ?: 0,
                timestamp = effStatement.timestamps.getOrElse(i) { 0L },
                amountCents = BocInvestmentHints.centsOf(r.amountYuan),
                isBuy = i in effBuy,
                finalSettlement = overrides[i]?.finalSettlement == true
            )
        }
        val pool = InvestmentPool.recompute(dbPoolRows + batchPoolRows)
        val poolRowPrincipals = pool.principals.mapNotNull { (k, v) ->
            if (k < 0L) (-k - 1L).toInt() to v else null
        }.toMap()
        val poolSettlementRow = pool.settlementKey?.let { k ->
            if (k < 0L) (-k - 1L).toInt() else null
        }
        val poolSummary = mutableListOf<String>()
        poolSummary += "成本池推演（只读，写入值恒为安全默认，确认导入后由重算确定）"
        poolSummary += "累计投入 " + Cents(pool.totalInvestedCents).toYuanString() +
            " 元 · 累计到账 " + Cents(pool.totalReturnedCents).toYuanString() +
            " 元 · 预计净收益 " + (if (pool.gainCents >= 0) "+" else "-") +
            Cents(kotlin.math.abs(pool.gainCents)).toYuanString() + " 元"
        poolSummary += "期末未收回本金 " + Cents(pool.endingPoolCents).toYuanString() +
            " 元（正常收敛后应为 0）"
        if (poolSettlementRow != null) {
            poolSummary += "推演最终结算行：第 " + (poolSettlementRow + 2) + " 行"
        }
        pool.warnings.forEach { poolSummary += "⚠️ " + it }
        poolSummary += "年份倒序导入时数据可能尚未导全，以上为暂定值；更旧年份导入后自动重算收敛"
        _state.update { s -> s.copy(
            busy = false,
            // 第 192 批：MUST 同一次 update 关掉入口页，否则 bocEntry 判断在前并 return，
            // 预览页永远被挡住（表现为「选完文件就没了，再点又重新选一次」）。
            bocEntry = false,
            boc = BocImportPlan(
                statement = effStatement,
                rows = rows,
                timestamps = effStatement.timestamps,
                hints = effStatement.hints,
                hitRowIndexes = hitRowIndexes,
                categorySummary = categorySummary,
                accounts = all,
                accountId = acc.id,
                accountLabel = acc.name +
                    (if (cardLast4.isBlank()) "" else "(" + cardLast4 + ")"),
                cardLast4 = cardLast4,
                currentInitialCents = acc.initialBalanceCents,
                currentInitialDate = acc.initialBalanceDate,
                b0Cents = b0,
                d0 = st.earliestLocalDate,
                deltaCents = invDelta,
                hasAnchor = acc.lastReconciledAt != null,
                candidates = candidates,
                skipRowIndexes = candidates.map { it.rowIndex }.toSet(),
                checks = rangeChecks,
                notices = notices + categoryNotices,
                expenseRoots = expenseRoots,
                incomeRoots = incomeRoots,
                expenseRoot = expenseRoot,
                incomeRoot = incomeRoot,
                investmentAccountIds = effAccountIds,
                investmentBuyIndexes = effBuy,
                investmentPrincipals = effPrincipals,
                investmentSummary = invScan.summary,
                investmentEnabled = invEnabled,
                investmentLinkSuggestions = linkScan.links,
                investmentLinkSummary = linkScan.summary,
                investmentLinkAccepted = linkAccepted,
                investmentLinkRowIndexes = effLinks,
                // 第 193 批：已被人工覆盖的行 MUST 从「待人工确认」清单里移除，
                // 否则标记完仍列在待确认里（使用者实查）。
                manualReasons = invScan.manualReasons.toMutableMap()
                    .apply { overrides.keys.forEach { remove(it) } },
                investmentConfigSummary = investAccounts.map {
                    BocInvestmentHints.configSummary(it)
                },
                onlyTail4 = onlyTail4,
                rowOverrides = overrides,
                buyCandidates = buyCandidates,
                investmentLinkRecordIds = effLinkRecordIds,
                poolSummary = poolSummary,
                poolRowPrincipals = poolRowPrincipals,
                poolRowSettlements = poolSettlementRow?.let { setOf(it) } ?: emptySet()
            )
        ) }
    }

    /**
     * 第 195 批：设置页手动「重算投资本金」。按全库成本池重算所有投资账户的
     * INVESTMENT 行 principalCents，幂等；用于修正早期批次写坏的本金，
     * 也给不继续导入旧年份文件的使用者一个收敛入口。
     */
    fun recomputeInvestmentPrincipals() {
        viewModelScope.launch {
            _state.update { it.copy(message = "", error = "") }
            try {
                val changed = withContext(Dispatchers.IO) {
                    repository.rebuildInvestmentPrincipals()
                }
                DataRefreshBus.notifyChanged()
                _state.update { it.copy(
                    message = "投资本金重算完成：更新 " + changed +
                        " 条（全量覆盖旧本金，成本池口径，余额已重算）"
                ) }
            } catch (e: Exception) {
                _state.update { it.copy(error = "重算失败（账本未改动）：" + (e.message ?: "")) }
            }
        }
    }

    /** 第 192 批：返回入口页（可改目标账户 / 重选文件），MUST NOT 掉回设置首页。 */
    fun cancelBocImport() {
        _state.update { st -> st.copy(boc = null, bocEntry = true, error = "", message = "") }
    }

    /**
     * 修正 1 / 对齐 A：扫描全库 BOC 的 EXPENSE/INCOME，找内部转账对。
     * 只读、可重跑、不按导入批次；单账户导入只会得到「缺对手流水」提示。
     */
    fun scanBocTransfers() {
        if (_state.value.busy) return
        _state.update { st -> st.copy(busy = true, message = "", error = "") }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val records = recordDao.all()
                val accounts = accountDao.all()
                val scan = BocTransferMatcher.scan(records, accounts)
                scan to accounts.associate { it.id to it.name }
            }
            val (scan, names) = result
            val autoKeys = scan.auto.map { "${it.keepId}|${it.removeId}" }.toSet()
            _state.update { st -> st.copy(
                busy = false,
                bocTransfer = BocTransferPlan(scan, names, autoKeys),
                message = if (scan.auto.isEmpty() && scan.manual.isEmpty() && scan.missingCounterpart > 0)
                    "检测到 " + scan.missingCounterpart +
                        " 笔疑似内部转账，对手账户流水尚未导入；账本零改动。"
                else ""
            ) }
        }
    }

    fun toggleBocTransfer(key: String) {
        val plan = _state.value.bocTransfer ?: return
        val next = if (key in plan.checked) plan.checked - key else plan.checked + key
        _state.update { st -> st.copy(bocTransfer = plan.copy(checked = next)) }
    }

    fun cancelBocTransfers() {
        _state.update { st -> st.copy(bocTransfer = null) }
    }

    /** 确认后才写库；单事务，取消与失败均账本零改动。 */
    fun confirmBocTransfers() {
        val plan = _state.value.bocTransfer ?: return
        val all = plan.scan.auto + plan.scan.manual
        val pairs: List<BocTransferPair> = all.filter {
            "${it.keepId}|${it.removeId}" in plan.checked
        }
        if (pairs.isEmpty()) {
            cancelBocTransfers()
            return
        }
        _state.update { st -> st.copy(busy = true, error = "") }
        viewModelScope.launch {
            try {
                val done = withContext(Dispatchers.IO) {
                    repository.pairBocTransfers(pairs)
                }
                DataRefreshBus.notifyChanged()
                _state.update { st -> st.copy(
                    busy = false, bocTransfer = null,
                    message = "内部转账配对完成：收敛 " + done +
                        " 对、移入回收站 " + done +
                        " 条；配对不改期初、不改余额，余额逐分不变。"
                ) }
            } catch (e: Exception) {
                _state.update { st -> st.copy(
                    busy = false, error = e.message ?: "配对失败，账本未改动"
                ) }
            }
        }
    }

    // 第 189 批：第一级入口页 + 逐行预览的只读 / 可改操作。
    fun openBocEntry() { _state.update { it.copy(bocEntry = true, error = "") } }
    fun closeBocEntry() { _state.update { it.copy(bocEntry = false) } }
    fun setBocTargetAccount(id: Long) {
        _state.update { it.copy(bocTargetAccountId = id) }
    }
    fun setBocOnlyTail4(v: Boolean) {
        _state.update { it.copy(bocOnlyTail4 = v) }
        val plan = _state.value.boc ?: return
        viewModelScope.launch {
            buildBocPlan(plan.statement, plan.accountId,
                plan.copy(onlyTail4 = v), plan.notices)
        }
    }
    /** 逐行覆盖 MUST 触发整体重算：Δ_R / B₀ / 三道自检 / 关联候选一起刷新。 */
    fun setBocRowOverride(index: Int, override: BocRowOverride?) {
        val plan = _state.value.boc ?: return
        val next = if (override == null) plan.rowOverrides - index
            else plan.rowOverrides + (index to override)
        viewModelScope.launch {
            buildBocPlan(plan.statement, plan.accountId,
                plan.copy(rowOverrides = next), plan.notices)
        }
    }

    /** 第 188 批：定期互链候选 MUST 人工确认；重算后 B₀ 与 Δ_R 同步刷新。 */
    fun setBocInvestmentLinkAccepted(accepted: Boolean) {
        val plan = _state.value.boc ?: return
        if (plan.investmentLinkAccepted == accepted) return
        viewModelScope.launch {
            buildBocPlan(
                plan.statement, plan.accountId,
                plan.copy(investmentLinkAccepted = accepted), plan.notices
            )
        }
    }

    /** 第 186 批：预览可整体取消投资标记；取消后 MUST 重算 Δ_R 与 B₀。 */
    fun setBocInvestmentEnabled(enabled: Boolean) {
        val plan = _state.value.boc ?: return
        if (plan.investmentEnabled == enabled) return
        viewModelScope.launch {
            buildBocPlan(
                plan.statement, plan.accountId,
                plan.copy(investmentEnabled = enabled), plan.notices
            )
        }
    }

    /** 切换目标账户后 MUST 重算新期初与疑似匹配，MUST NOT 沿用旧账户的 B₀。 */
    fun selectBocAccount(id: Long) {
        val plan = _state.value.boc ?: return
        if (plan.accountId == id) return
        viewModelScope.launch {
            buildBocPlan(plan.statement, id, plan, plan.notices)
        }
    }

    /** 预览可改一级分类：按收支类型分别套用，MUST NOT 把收入挂到支出一级。 */
    fun setBocRoot(type: RecordType, name: String) {
        val plan = _state.value.boc ?: return
        val next = plan.copy(
            expenseRoot = if (type == RecordType.EXPENSE) name else plan.expenseRoot,
            incomeRoot = if (type == RecordType.INCOME) name else plan.incomeRoot
        )
        // 第 185 批：默认根只作用于未命中行；已按关键词成功命中的建议行
        // MUST NOT 被覆盖（3A「用户手工改过的不覆盖」在本形态下的落地）。
        val rows = next.rows.mapIndexed { i, r ->
            if (i in next.hitRowIndexes) r
            else r.copy(
                categoryRoot = if (r.type == "EXPENSE") next.expenseRoot else next.incomeRoot
            )
        }
        _state.update { st -> st.copy(boc = next.copy(rows = rows)) }
    }

    fun toggleBocCandidate(rowIndex: Int) {
        val plan = _state.value.boc ?: return
        val next = plan.skipRowIndexes.toMutableSet()
        if (!next.add(rowIndex)) next.remove(rowIndex)
        _state.update { st -> st.copy(
            boc = plan.copy(skipRowIndexes = next)
        ) }
    }

    fun confirmBocImport() {
        val plan = _state.value.boc ?: return
        // 第 181 批：行与时间 MUST 用同一组保留下标过滤，避免错位写到别的记录上。
        val kept = plan.rows.indices.filter { it !in plan.skipRowIndexes }
        val timestamps = kept.map { plan.timestamps[it] }
        // 第 186 批：投资标记 MUST 与行、时间用同一组保留下标重映射，避免错位。
        val oldToNew = kept.mapIndexed { new, old -> old to new }.toMap()
        val invPrincipals = plan.investmentPrincipals.mapNotNull { (k, v) ->
            oldToNew[k]?.let { it to v }
        }.toMap()
        val invAccounts = plan.investmentAccountIds.mapNotNull { (k, v) ->
            oldToNew[k]?.let { it to v }
        }.toMap()
        val invBuy = plan.investmentBuyIndexes.mapNotNull { oldToNew[it] }.toSet()
        // 第 188 批：人工确认的定期互链按同一组保留下标重映射到新行下标。
        val invLinks = plan.investmentLinkRowIndexes.mapNotNull { (exit, buy) ->
            val e = oldToNew[exit]; val b = oldToNew[buy]
            if (e != null && b != null) e to b else null
        }.toMap()
        // 第 189 批：跨批次关联（到期行 → 全库已存在的买入记录 id）同组下标重映射。
        val invLinkRecordIds = plan.investmentLinkRecordIds.mapNotNull { (exit, buyId) ->
            oldToNew[exit]?.let { it to buyId }
        }.toMap()
        // 第 195 批：人工标的最终结算行按同一组保留下标重映射到写库行下标。
        val forcedSettlements = plan.rowOverrides
            .filterValues { it.finalSettlement == true }.keys
            .mapNotNull { oldToNew[it] }.toSet()
        // 标记命中的行改写成 INVESTMENT type（本金与账户由上面三个参数带过去）；
        // rows 仍与 kept / timestamps 严格同序，MUST NOT 另起一套行列表。
        val rows = kept.mapIndexed { i, old ->
            val r = plan.rows[old]
            if (i in invAccounts) r.copy(type = "INVESTMENT", categoryRoot = "", category = "") else r
        }
        val skippedByUser = plan.rows.size - rows.size
        viewModelScope.launch {
            if (rows.isEmpty()) {
                _state.update { st -> st.copy(
                    busy = false, boc = null, message = "全部行已跳过，账本未改动。"
                ) }
                return@launch
            }
            _state.update { st -> st.copy(busy = true, message = "", error = "") }
            try {
                val outcome = withContext(Dispatchers.IO) {
                    repository.importBocStatement(
                        plan.accountId, rows, timestamps,
                        plan.b0Cents, plan.d0, plan.cardLast4,
                        invPrincipals, invAccounts, invBuy, invLinks, invLinkRecordIds,
                        forcedSettlements
                    )
                }
                DataRefreshBus.notifyChanged()
                // 第 179 批：本批已改写账户期初 / 起算日，MUST 同一次 update 刷新
                // accounts 快照，否则页面内紧接着导下一年的预览与账户下拉仍是旧值。
                val freshAccounts = withContext(Dispatchers.IO) { accountDao.all() }
                _state.update { st -> st.copy(
                    busy = false, boc = null, bocEntry = false, accounts = freshAccounts,
                    message = "中行流水导入完成：写入 " + outcome.written +
                        " 条、跳过 " + (outcome.skipped + skippedByUser) +
                        " 条；新期初 " + Cents(plan.b0Cents).toYuanString() +
                        " 元，新起算日 " + plan.d0 +
                        "；余额已重算，终值逐分不变。"
                ) }
            } catch (e: Exception) {
                _state.update { st -> st.copy(
                    busy = false,
                    error = "导入失败（整体回滚，账本未改动）：" +
                        (e.message ?: e.javaClass.simpleName)
                ) }
            }
        }
    }

    // ---------------------------------------------------------------
    // 第 142/143 批：全量 CSV 包（单文件明文 ZIP，可选图标条目）。
    // ---------------------------------------------------------------
    fun exportFullCsvTo(context: Context, uri: Uri) {
        viewModelScope.launch {
            _state.update { st -> st.copy(busy = true, message = "", error = "") }
            try {
                val result = withContext(Dispatchers.IO) {
                    val icons = if (_state.value.includeIcons) {
                        BackupFolderIo.collectLocalIcons(context)
                    } else emptyList()
                    val bytes = repository.exportFullCsvPackage(icons)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(bytes)
                        out.flush()
                    } ?: throw IllegalStateException("无法打开所选位置的输出流")
                    "已导出全量 CSV 包（单文件明文 ZIP，" + bytes.size + " 字节）。" +
                        "不含规则 / 回收站 / 分期计划 / 偏好；图标 " +
                        (if (icons.isEmpty()) "本次未包含" else "含 " + icons.size + " 张") +
                        "，重建后请手工补未迁移项。"
                }
                _state.update { st -> st.copy(busy = false, message = result) }
            } catch (e: Exception) {
                _state.update { st -> st.copy(
                    busy = false,
                    error = "导出失败：" + (e.message ?: e.javaClass.simpleName)
                ) }
            }
        }
    }

    /** 只解析与预览，进入待确认状态时不写任何数据。 */
    fun readFullCsvPlan(context: Context, uri: Uri) {
        viewModelScope.launch {
            _state.update { st -> st.copy(
                busy = true, message = "", error = "",
                fullCsvPendingBytes = null, fullCsvSummary = "", fullCsvIcons = emptyList()
            ) }
            try {
                val triple = withContext(Dispatchers.IO) {
                    val data = context.contentResolver.openInputStream(uri)?.use {
                        it.readBytes()
                    } ?: throw IllegalStateException("无法打开所选文件")
                    val pkg = FullCsvCodec.decode(data)
                    val t = pkg.tables
                    val summary = "账户 " + (t[FullCsvCodec.ACCOUNTS]?.size ?: 0) +
                        " · 分类 " + (t[FullCsvCodec.CATEGORIES]?.size ?: 0) +
                        " · 流水 " + (t[FullCsvCodec.RECORDS]?.size ?: 0) +
                        " · 标签 " + (t[FullCsvCodec.TAGS]?.size ?: 0) +
                        " · 预算 " + (t[FullCsvCodec.BUDGETS]?.size ?: 0) +
                        " · 模板 " + (t[FullCsvCodec.TEMPLATES]?.size ?: 0) +
                        " · 周期规则 " + (t[FullCsvCodec.RECURRING_RULES]?.size ?: 0) +
                        " · 图标 " + pkg.icons.size + " 张"
                    Triple(data, summary, pkg.icons)
                }
                _state.update { st -> st.copy(
                    busy = false,
                    fullCsvPendingBytes = triple.first,
                    fullCsvSummary = triple.second,
                    fullCsvIcons = triple.third
                ) }
            } catch (e: Exception) {
                _state.update { st -> st.copy(
                    busy = false,
                    error = "全量 CSV 包校验失败：" + (e.message ?: e.javaClass.simpleName)
                ) }
            }
        }
    }

    fun cancelFullCsvRebuild() {
        _state.update { st -> st.copy(
            fullCsvPendingBytes = null, fullCsvSummary = "", fullCsvIcons = emptyList()
        ) }
    }

    /** 确认后单事务全量替换；图标在 DB 事务成功后才落盘。 */
    fun confirmFullCsvRebuild(context: Context) {
        val bytes = _state.value.fullCsvPendingBytes ?: return
        val icons = _state.value.fullCsvIcons
        viewModelScope.launch {
            _state.update { st -> st.copy(busy = true, message = "", error = "") }
            try {
                val outcome = withContext(Dispatchers.IO) {
                    val o = repository.rebuildFromFullCsvPackage(bytes)
                    val installed = BackupFolderIo.installIcons(context, icons)
                    val dropped = repository.retainCustomIcons(
                        BackupFolderIo.localIconIds(context) + installed
                    )
                    Triple(o, installed.size, dropped)
                }
                DataRefreshBus.notifyChanged()
                _state.update { st -> st.copy(
                    busy = false,
                    fullCsvPendingBytes = null,
                    fullCsvSummary = "",
                    fullCsvIcons = emptyList(),
                    message = "全量 CSV 包重建完成：账户 " + outcome.first.accounts +
                        " · 分类 " + outcome.first.categories + " · 流水 " + outcome.first.records +
                        " · 标签 " + outcome.first.tags + " · 预算 " + outcome.first.budgets +
                        " · 模板 " + outcome.first.templates + " · 周期规则 " + outcome.first.recurringRules +
                        " · 别名 " + outcome.first.aliases + "；主表 id 从 1 连续，余额已重算。" +
                        "规则 / 回收站 / 分期计划 / 偏好未迁移，请手工补。" +
                        (if (outcome.second > 0) " 图标恢复 " + outcome.second + " 张。" else "") +
                        (if (outcome.third > 0) " " + outcome.third + " 个图标关联已降级。" else "")
                ) }
            } catch (e: Exception) {
                _state.update { st -> st.copy(
                    busy = false,
                    error = "重建失败：" + (e.message ?: e.javaClass.simpleName)
                ) }
            }
        }
    }

}
