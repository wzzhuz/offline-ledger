package com.zwz.offlineledger.ui.settings

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zwz.offlineledger.core.DataRefreshBus
import com.zwz.offlineledger.core.PresetCategoryRow
import com.zwz.offlineledger.core.PresetCategorySync
import com.zwz.offlineledger.data.local.SeedCatalog
import com.zwz.offlineledger.data.repository.LedgerRepository
import com.zwz.offlineledger.ui.ledgerFactory
import com.zwz.offlineledger.ui.theme.LedgerColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 第 121 批：老库补种新增预制分类的显式入口。
 *
 * 单一语义：按 id 只补缺失行。不是备份恢复、不清库、不建账户。
 * 名称刻意不叫「导入」——「数据与备份」已有账单导入 / Firefly III / 从 CSV 重建，
 * 一个入口两种语义比没有入口更糟（活文档 §7.18）。
 */
data class PresetSyncUiState(
    val loading: Boolean = true,
    val catalog: List<PresetCategoryRow> = emptyList(),
    val missing: List<PresetCategoryRow> = emptyList(),
    val checkedIds: Set<Long> = emptySet(),
    val message: String = "",
    val error: String = ""
)

class PresetCategorySyncViewModel(
    private val repository: LedgerRepository,
    private val context: Context
) : ViewModel() {

    private val _state = MutableStateFlow(PresetSyncUiState())
    val state: StateFlow<PresetSyncUiState> = _state.asStateFlow()

    /** 随包 JSON 是清单唯一可替换来源；读不到 MUST 明确报错，不能静默显示「无缺失」。 */
    private fun catalogRows(): List<PresetCategoryRow> {
        val json = runCatching {
            context.assets.open("default_categories.json").bufferedReader().use { it.readText() }
        }.getOrNull()
        if (json.isNullOrBlank()) return emptyList()
        val rows = runCatching { SeedCatalog.parse(json) }.getOrDefault(emptyList())
        return rows.map { r ->
            PresetCategoryRow(
                id = r.id,
                name = r.name,
                type = r.type,
                parentId = r.parentId,
                level = r.level,
                iconName = r.iconName,
                sortOrder = r.sortOrder,
                enabled = r.enabled
            )
        }
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = "", message = "") }
            val rows = withContext(Dispatchers.IO) { catalogRows() }
            if (rows.isEmpty()) {
                _state.update {
                    it.copy(loading = false, catalog = emptyList(), missing = emptyList(),
                        checkedIds = emptySet(), error = "预制分类清单读取失败，请重装 App 后再试")
                }
                return@launch
            }
            val missing = withContext(Dispatchers.IO) {
                repository.missingPresetCategories(rows)
            }
            _state.update {
                it.copy(loading = false, catalog = rows, missing = missing,
                    checkedIds = missing.map { r -> r.id }.toSet())
            }
        }
    }

    fun toggle(id: Long) {
        _state.update { st ->
            val next = if (id in st.checkedIds) st.checkedIds - id else st.checkedIds + id
            st.copy(checkedIds = next)
        }
    }

    fun setAll(checked: Boolean) {
        _state.update { st ->
            st.copy(checkedIds = if (checked) st.missing.map { it.id }.toSet() else emptySet())
        }
    }

    fun confirm() {
        val snapshot = _state.value
        val chosen = snapshot.missing.filter { it.id in snapshot.checkedIds }
        if (chosen.isEmpty()) return
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                repository.importPresetCategories(chosen)
            }
            DataRefreshBus.notifyChanged()
            val text = "已补入 " + outcome.inserted + " 条" +
                if (outcome.skippedIds.isEmpty()) "" else
                    "；跳过 " + outcome.skippedIds.size + " 条（id 已被占用）"
            _state.update { it.copy(message = text, error = "") }
            load()
        }
    }

    fun displayName(row: PresetCategoryRow): String {
        val parent = _state.value.catalog.firstOrNull { it.id == row.parentId }?.name
        return if (parent == null) row.name else parent + " / " + row.name
    }
}

@Composable
fun PresetCategorySyncScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val vm: PresetCategorySyncViewModel = viewModel(
        factory = ledgerFactory(context) { ep ->
            PresetCategorySyncViewModel(ep.ledgerRepository(), context.applicationContext)
        }
    )
    val state by vm.state.collectAsState()
    LaunchedEffect(Unit) { vm.load() }
    var askConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        SettingsPageTopBar("补充预制分类", onBack)
        Text(
            text = "只按 id 比对：库里已有该 id（改名 / 停用 / 归档 / 调过排序都算）一律不补、不覆盖。" +
                "勾选后二次确认才写入，单事务完成，不会动其它分类。",
            style = MaterialTheme.typography.bodySmall,
            color = LedgerColors.Neutral
        )
        Text(
            text = "导入旧加密备份会整表覆盖分类表，导入后请再来补一次。" +
                "账户模板随 APK 升级即为最新，不在这里导入，也不会自动创建账户。",
            style = MaterialTheme.typography.labelSmall,
            color = LedgerColors.Neutral,
            modifier = Modifier.padding(top = 4.dp)
        )

        if (state.loading) {
            Text(
                text = "正在检查缺失项…",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(vertical = 16.dp)
            )
        } else if (state.missing.isEmpty()) {
            Text(
                text = if (state.error.isBlank()) "无缺失：当前预制分类已齐全。" else state.error,
                style = MaterialTheme.typography.bodyMedium,
                color = if (state.error.isBlank()) LedgerColors.Neutral else LedgerColors.ExpenseRed,
                modifier = Modifier.padding(vertical = 16.dp)
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "缺失 " + state.missing.size + " 条，已选 " + state.checkedIds.size + " 条",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { vm.setAll(state.checkedIds.size != state.missing.size) }) {
                    Text(if (state.checkedIds.size == state.missing.size) "全不选" else "全选")
                }
            }
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(state.missing, key = { it.id }) { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = row.id in state.checkedIds,
                            onCheckedChange = { vm.toggle(row.id) }
                        )
                        Text(
                            text = vm.displayName(row) + " · #" + row.id +
                                if (row.enabled) "" else "（默认停用）",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
            Button(
                onClick = { askConfirm = true },
                enabled = state.checkedIds.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            ) { Text("补充所选（" + state.checkedIds.size + "）") }
        }

        if (state.message.isNotBlank()) {
            Text(
                text = state.message,
                style = MaterialTheme.typography.bodySmall,
                color = LedgerColors.Neutral
            )
        }
    }

    if (askConfirm) {
        AlertDialog(
            onDismissRequest = { askConfirm = false },
            title = { Text("确认补充预制分类") },
            text = {
                Text("将补入 " + state.checkedIds.size + " 条缺失分类；" +
                    "已存在的不动，不覆盖任何已有分类，也不会清空分类表。")
            },
            confirmButton = {
                TextButton(onClick = { askConfirm = false; vm.confirm() }) { Text("确认补入") }
            },
            dismissButton = {
                TextButton(onClick = { askConfirm = false }) { Text("取消") }
            }
        )
    }
}
