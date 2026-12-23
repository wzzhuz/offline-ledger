package com.zwz.offlineledger.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.zwz.offlineledger.core.time.LedgerClock
import com.zwz.offlineledger.core.DataRefreshBus
import com.zwz.offlineledger.data.model.RecordType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.zwz.offlineledger.ui.assets.AccountIconManageScreen
import com.zwz.offlineledger.ui.assets.AccountDetailScreen
import com.zwz.offlineledger.ui.assets.AccountRecordsScreen
import com.zwz.offlineledger.ui.assets.BillingPeriodRecordsScreen
import com.zwz.offlineledger.ui.assets.BillingHistoryViewModel
import com.zwz.offlineledger.ui.assets.BillingHistoryScreen
import com.zwz.offlineledger.ui.assets.BillingRuleHistoryScreen
import com.zwz.offlineledger.ui.assets.AccountQuickSortScreen
import com.zwz.offlineledger.ui.assets.AssetsScreen
import com.zwz.offlineledger.ui.budget.BudgetManagerScreen
import com.zwz.offlineledger.ui.detail.DetailScreen
import com.zwz.offlineledger.ui.detail.DetailViewModel
import com.zwz.offlineledger.ui.detail.RecordDetailHost
import com.zwz.offlineledger.ui.record.RecordEditorDialog
import com.zwz.offlineledger.ui.settings.BackupSettingsScreen
import com.zwz.offlineledger.ui.settings.CategoryManagerScreen
import com.zwz.offlineledger.ui.settings.CategoryPickerScreen
import com.zwz.offlineledger.ui.settings.CategorySortScreen
import com.zwz.offlineledger.ui.settings.FireflyImportScreen
import com.zwz.offlineledger.ui.settings.RecordConfigSettingsScreen
import com.zwz.offlineledger.ui.settings.PresetCategorySyncScreen
import com.zwz.offlineledger.ui.settings.CounterpartyCleanupScreen
import com.zwz.offlineledger.ui.settings.PreferenceSettingsScreen
import com.zwz.offlineledger.ui.settings.SecuritySettingsScreen
import com.zwz.offlineledger.ui.settings.AboutScreen
import com.zwz.offlineledger.ui.settings.AboutDetailScreen
import com.zwz.offlineledger.core.AppFacts
import com.zwz.offlineledger.core.prefs.LedgerPrefs
import com.zwz.offlineledger.BuildConfig
import com.zwz.offlineledger.ui.settings.SettingsScreen
import com.zwz.offlineledger.ui.settings.SnapshotSettingsScreen
import com.zwz.offlineledger.ui.settings.TagManagerScreen
import com.zwz.offlineledger.ui.settings.TagSortScreen
import com.zwz.offlineledger.ui.bulk.RuleListScreen
import com.zwz.offlineledger.ui.stats.StatsScreen
import com.zwz.offlineledger.ui.stats.StatsDrillScreen
import com.zwz.offlineledger.ui.stats.StatsViewModel
import com.zwz.offlineledger.ui.templates.TemplateManagerScreen
import com.zwz.offlineledger.ui.trash.TrashScreen
import com.zwz.offlineledger.core.prefs.VirtualBookStore
import com.zwz.offlineledger.ui.settings.VirtualBookSettingsScreen
import com.zwz.offlineledger.ui.settings.VirtualBookCreateScreen
import com.zwz.offlineledger.ui.virtual.VirtualBookScreen
import com.zwz.offlineledger.ui.virtual.VirtualBookSwitcherMenuItems

private data class TabSpec(val route: String, val label: String, val icon: ImageVector)

/** 第 91 批：仅虚拟台账录入使用的预填上下文；普通记一笔与自动记账一律 null。 */
private data class VirtualEditorPreset(
    val type: RecordType,
    val tagNames: List<String>,
    val excludeFromStats: Boolean,
    /** 第 94 批：由虚拟账本场景模板给出的默认分类 id。 */
    val categoryId: Long? = null
)

private val MAIN_ROUTES = setOf("detail", "assets", "stats", "settings")

/** 恰好 4 个 Tab + 中央记账按钮；设置不是第 5 个 Tab（reporting-ui spec）。 */
@Composable
fun LedgerApp(startWithRecordEntry: Boolean = false) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val tabs = listOf(
        TabSpec("detail", "明细", Icons.Filled.List),
        TabSpec("assets", "资产", Icons.Filled.Home),
        TabSpec("stats", "统计", Icons.Filled.Star),
        TabSpec("settings", "设置", Icons.Filled.Settings)
    )

    var showEditor by remember { mutableStateOf(startWithRecordEntry) }
    var editorRecordId by remember { mutableStateOf<Long?>(null) }
    var editorPreset by remember { mutableStateOf<VirtualEditorPreset?>(null) }
    var refreshTick by remember { mutableStateOf(0) }
    /** 第 166 批：顶层「交易详情」宿主，与 showEditor 同级，四处入口共用。 */
    var detailRecordId by remember { mutableStateOf<Long?>(null) }

    // 第 5 批：ViewModel 与滚动状态提升到 Activity 作用域。
    // 切到资产页核对再回来时，筛选条件与列表位置都保留，不用重设、不用重滚。
    val detailVm: DetailViewModel = viewModel(
        factory = ledgerFactory(context) { ep ->
            DetailViewModel(
                ep.recordDao(), ep.accountDao(), ep.categoryDao(), ep.ledgerRepository(),
                ep.recordLinkDao()
            )
        }
    )
    /** 第 167 批：提升到 Activity 作用域，统计页与分类流水独立页共享同一实例。 */
    val statsVm: StatsViewModel = viewModel(
        factory = ledgerFactory(context) { ep ->
            StatsViewModel(ep.recordDao(), ep.categoryDao(), ep.budgetDao(), ep.accountDao())
        }
    )
    /** 第 168 批：账单周期历史页与某期明细页共享同一实例，
     *  period 区间（含日切 / 时间线）MUST NOT 塞进路由串重算。 */
    val billingVm: BillingHistoryViewModel = viewModel(
        factory = ledgerFactory(context) { ep ->
            BillingHistoryViewModel(ep.accountDao(), ep.recordDao(), LedgerPrefs(context))
        }
    )
    val detailListState = rememberLazyListState()

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    // 第 23 批：导入 / 恢复发生在设置二级页，EventBus 让明细 / 资产 / 统计立即重查，
    // 不再需要「切月份再切回来」才触发刷新。
    LaunchedEffect(Unit) {
        DataRefreshBus.events.collect { refreshTick += 1 }
    }

    LaunchedEffect(Unit) {
        runCatching {
            val today = LedgerClock.fromEpochMilli(System.currentTimeMillis()).localDate
            val n = LedgerDi.entryPoint(context).ledgerRepository().applyDueRules(today)
            if (n > 0) refreshTick += 1
        }.onFailure {
            android.util.Log.w("RecurringRules", "周期补记失败", it)
        }
    }

    fun openEditor(recordId: Long?, preset: VirtualEditorPreset? = null) {
        editorRecordId = recordId
        editorPreset = preset
        showEditor = true
    }

    /** 第 166 批：点流水先进只读「交易详情」，编辑由详情页锁图标触发。 */
    fun openRecordDetail(id: Long) {
        detailRecordId = id
    }

    fun goBack() {
        navController.popBackStack()
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            // 第 93 批：切换器不再常驻 4 个主 Tab（真机反馈太占位置）。
            // 只保留一层与状态栏等高的背景薄层做 edge-to-edge 避让，
            // 内容区比第 91 批多回一整行；入口改为明细页标题行里的一枚图标按钮。
            if (currentRoute in MAIN_ROUTES) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .statusBarsPadding()
                )
            }
        },
        bottomBar = {
            // 第 4 批：二级页隐藏底栏，进入设置子页时更像「点开了一页」。
            if (currentRoute in MAIN_ROUTES) {
                NavigationBar {
                    val slots: List<TabSpec?> = listOf(tabs[0], tabs[1], null, tabs[2], tabs[3])
                    slots.forEach { tab ->
                        if (tab == null) {
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                FloatingActionButton(
                                    onClick = { openEditor(null) },
                                    modifier = Modifier.size(48.dp),
                                    containerColor = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = "记一笔")
                                }
                            }
                        } else {
                            NavigationBarItem(
                                selected = currentRoute == tab.route,
                                onClick = {
                                    navController.navigate(tab.route) { launchSingleTop = true }
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "detail",
            modifier = Modifier.padding(innerPadding)
        ) {
            composable("detail") {
                DetailScreen(
                    refreshTick = refreshTick,
                    vm = detailVm,
                    listState = detailListState,
                    onOpenRecord = { id -> openRecordDetail(id) },
                    virtualBookEntry = {
                        VirtualBookSwitcherMenuItems(
                            onOpen = { book -> navController.navigate("virtual-book/${book.id}") },
                            onManage = { navController.navigate("virtual-book-settings") }
                        )
                    }
                )
            }
            composable("assets") {
                AssetsScreen(
                    refreshTick = refreshTick,
                    onOpenQuickSort = { navController.navigate("account-quick-sort") },
                    onOpenDetail = { id -> navController.navigate("account-detail/$id") }
                )
            }
            // 第 105 批 3A：账户详情独立页，短按整卡直达，系统返回回资产页。
            composable("account-detail/{accountId}") { entry ->
                val id = entry.arguments?.getString("accountId")?.toLongOrNull() ?: 0L
                AccountDetailScreen(
                    accountId = id,
                    onBack = { goBack() },
                    onOpenRecord = { rid -> openRecordDetail(rid) },
                    onOpenAllRecords = { aid ->
                        // 第 168 批：独立页，MUST NOT 调 filterByAccount / navigate("detail")。
                        navController.navigate("account-records/$aid")
                    },
                    onChanged = { refreshTick += 1 },
                    onOpenBillingHistory = { aid -> navController.navigate("billing-history/$aid") },
                    onOpenBillingRules = { aid -> navController.navigate("billing-rules/$aid") }
                )
            }
            // 第 113 批 2A：独立历史账单页，按账单周期列金额，对齐银行 App 历史账单。
            composable("billing-history/{accountId}") { entry ->
                val id = entry.arguments?.getString("accountId")?.toLongOrNull() ?: 0L
                BillingHistoryScreen(
                    accountId = id,
                    vm = billingVm,
                    onBack = { goBack() },
                    onOpenBillingRules = { aid -> navController.navigate("billing-rules/$aid") },
                    onOpenPeriod = { ym ->
                        navController.navigate("billing-period-records/$id/$ym")
                    }
                )
            }
            // 第 168 批：账户全量流水独立页，与明细 Tab 解耦。
            composable("account-records/{accountId}") { entry ->
                val aid = entry.arguments?.getString("accountId")?.toLongOrNull() ?: 0L
                AccountRecordsScreen(
                    accountId = aid,
                    refreshTick = refreshTick,
                    onBack = { goBack() },
                    onOpenRecord = { rid -> openRecordDetail(rid) }
                )
            }
            // 第 168 批：账单周期某期逐笔明细，不在 MAIN_ROUTES。
            composable("billing-period-records/{accountId}/{yearMonth}") { entry ->
                val ym = entry.arguments?.getString("yearMonth")?.toIntOrNull() ?: 0
                BillingPeriodRecordsScreen(
                    vm = billingVm,
                    yearMonth = ym,
                    onBack = { goBack() },
                    onOpenRecord = { rid -> openRecordDetail(rid) }
                )
            }
            // 第 117 批 3A：账单规则时间线管理页（显式添加变更，不自动封存）。
            composable("billing-rules/{accountId}") { entry ->
                val id = entry.arguments?.getString("accountId")?.toLongOrNull() ?: 0L
                BillingRuleHistoryScreen(accountId = id, onBack = { goBack() })
            }
            // 第 60 批 Q4A：独立「全部账户排序」页，不改 4 Tab 结构。
            composable("account-icons") {
            AccountIconManageScreen(onBack = { goBack() })
        }
        composable("account-quick-sort") {
                AccountQuickSortScreen(onBack = { goBack() })
            }
            composable("stats") {
                // 第 69 批 Q6A：三个跨 Tab 回调全删，统计页不再向明细 VM 注入状态。
                // 第 167 批：分类流水改 NavHost 独立页，VM 由 Activity 作用域共享。
                // DetailViewModel 的 filterBy* 方法保留，供明细侧两个进行中 change 使用。
                StatsScreen(
                    vm = statsVm,
                    refreshTick = refreshTick,
                    onOpenDrill = { navController.navigate("stats-category-drill") }
                )
            }
            // 第 167 批：分类流水独立导航页。不在 MAIN_ROUTES → 底部 4 Tab 与
            // 中央记账按钮自动隐藏；关详情后 NavHost 仍停在本页，返回栈完整。
            composable("stats-category-drill") {
                StatsDrillScreen(
                    vm = statsVm,
                    refreshTick = refreshTick,
                    onBack = { statsVm.closeDrill(); goBack() },
                    onOpenRecord = { rid -> openRecordDetail(rid) }
                )
            }
            composable("settings") {
                SettingsScreen(onOpen = { route -> navController.navigate(route) })
            }
            // 第 151 批：关于页四块分区，整行可点进同一套详情页。
            composable("about") {
                AboutScreen(
                    onBack = { goBack() },
                    onOpenDetail = { group, index ->
                        navController.navigate("about-detail/$group/$index")
                    }
                )
            }
            composable("about-detail/{group}/{index}") { entry ->
                val group = entry.arguments?.getString("group") ?: AppFacts.GROUP_VERSION
                val index = entry.arguments?.getString("index")?.toIntOrNull() ?: 0
                AboutDetailScreen(
                    group = group,
                    index = index,
                    versionName = BuildConfig.VERSION_NAME,
                    onBack = { goBack() }
                )
            }
            composable("backup") {
                BackupSettingsScreen(
                    onBack = { goBack() },
                    onOpenFirefly = { navController.navigate("firefly") },
                    onOpenSnapshots = { navController.navigate("snapshots") },
                    // 第 96 批：回收站从「记账配置」迁到数据域。
                    onOpenTrash = { navController.navigate("trash") },
                    // 第 97 批：导入后的对方名称清洗。
                    onOpenCounterpartyCleanup = { navController.navigate("counterparty-cleanup") }
                )
            }
            composable("counterparty-cleanup") {
                CounterpartyCleanupScreen(onBack = { goBack() })
            }
            composable("firefly") {
                FireflyImportScreen(
                    onBack = { goBack() },
                    onGoDetail = { navController.navigate("detail") }
                )
            }
            composable("snapshots") { SnapshotSettingsScreen(onBack = { goBack() }) }
            composable("bulk") { RuleListScreen(onBack = { goBack() }) }
            composable("security") { SecuritySettingsScreen(onBack = { goBack() }) }
            composable("prefs") { PreferenceSettingsScreen(onBack = { goBack() }) }
            // 第 96 批：route 字符串刻意保持 "ledger" 不变，页面改为「记账配置」。
            composable("ledger") {
                RecordConfigSettingsScreen(
                    onBack = { goBack() },
                    onOpen = { route -> navController.navigate(route) }
                )
            }
            // 第 121 批：老库补种新增预制分类的显式入口，收在「记账配置」二级页。
            composable("preset-sync") {
                PresetCategorySyncScreen(onBack = { goBack() })
            }
            composable("categories") {
                CategoryManagerScreen(
                    onBack = { goBack() },
                    onOpenSort = { t -> navController.navigate("category-sort/" + t.name) },
                    onOpenPicker = { pid, t, m ->
                        navController.navigate(
                            "category-picker/${pid ?: -1L}/${t.name}/$m"
                        )
                    }
                )
            }
            composable("category-sort/{type}") { entry ->
                val t = runCatching {
                    RecordType.valueOf(entry.arguments?.getString("type") ?: "EXPENSE")
                }.getOrDefault(RecordType.EXPENSE)
                CategorySortScreen(type = t, onBack = { goBack() })
            }
            composable("category-picker/{parentId}/{type}/{mode}") { entry ->
                val pid = entry.arguments?.getString("parentId")
                    ?.toLongOrNull()?.takeIf { it > 0L }
                val t = runCatching {
                    RecordType.valueOf(entry.arguments?.getString("type") ?: "EXPENSE")
                }.getOrDefault(RecordType.EXPENSE)
                val m = entry.arguments?.getString("mode") ?: "add"
                CategoryPickerScreen(
                    parentId = pid, type = t, mode = m, onBack = { goBack() }
                )
            }
            composable("trash") {
                TrashScreen(onBack = { goBack() }, onChanged = { })
            }
            composable("templates") { TemplateManagerScreen(onBack = { goBack() }) }
            composable("budgets") { BudgetManagerScreen(onBack = { goBack() }) }
            // 第 75 批：独立标签管理页，二级页隐藏底栏。
            composable("tags") {
                TagManagerScreen(
                    onBack = { goBack() },
                    onOpenSort = { navController.navigate("tag-sort") }
                )
            }
            // 第 137 批：独立标签排序页，沿用第 55 批分类排序的独立路由惯例。
            composable("tag-sort") { TagSortScreen(onBack = { goBack() }) }
            // 第 91 批：虚拟账本 = 标签聚合视图 + 设置页，零账本维度、零改表。
            composable("virtual-book/{id}") { entry ->
                val id = entry.arguments?.getString("id").orEmpty()
                VirtualBookScreen(
                    bookId = id,
                    refreshTick = refreshTick,
                    onBack = { goBack() },
                    onRecord = { type, categoryId ->
                        val store = VirtualBookStore(context)
                        val b = store.byId(id)
                        if (b != null) {
                            openEditor(
                                null,
                                VirtualEditorPreset(
                                    type = type,
                                    tagNames = listOf(b.tagName),
                                    excludeFromStats = store.excludeByDefault,
                                    categoryId = categoryId
                                )
                            )
                        }
                    },
                    // 第 93 批：台账流水复用全屏记一笔编辑态，不带任何预填。
                    onOpenRecord = { recordId -> openRecordDetail(recordId) }
                )
            }
            composable("virtual-book-settings") {
                VirtualBookSettingsScreen(
                    onBack = { goBack() },
                    // 第 95 批：新建拆到独立页，不再和列表混在一屏。
                    onCreate = { navController.navigate("virtual-book-create") },
                    onOpenBook = { id -> navController.navigate("virtual-book/$id") }
                )
            }
            composable("virtual-book-create") {
                VirtualBookCreateScreen(
                    onBack = { goBack() },
                    onCreated = { goBack() }
                )
            }
        }
    }

    // 第 166 批：四处入口共用的只读详情页。不切 Tab、不新增 NavHost 路由，
    // 盖在 NavHost 之上；关闭回原页。打开编辑器前 MUST 先清 detailRecordId。
    if (detailRecordId != null) {
        RecordDetailHost(
            recordId = detailRecordId!!,
            vm = detailVm,
            refreshTick = refreshTick,
            onClose = { detailRecordId = null },
            onEdit = { id ->
                detailRecordId = null
                openEditor(id)
            },
            onChanged = { refreshTick += 1 }
        )
    }

    if (showEditor) {
        RecordEditorDialog(
            recordId = editorRecordId,
            templateQuickPick = editorRecordId == null,
            presetType = editorPreset?.type,
            presetTagNames = editorPreset?.tagNames ?: emptyList(),
            presetExcludeFromStats = editorPreset?.excludeFromStats ?: false,
            presetCategoryId = editorPreset?.categoryId,
            onDismiss = { showEditor = false },
            onSaved = {
                showEditor = false
                refreshTick += 1
            }
        )
    }
}
