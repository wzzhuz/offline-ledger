package com.zwz.offlineledger.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.zwz.offlineledger.data.local.entity.TagEntity
import com.zwz.offlineledger.ui.LedgerDi
import com.zwz.offlineledger.ui.theme.LedgerColors
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState

/**
 * 第 137 批：独立「标签排序」页，沿用第 55 批分类排序的
 * 「独立路由 + 草稿 + 保存 / 放弃」惯例，不在列表页就地拖。
 *
 * 标签是一维短列表，故用 `LazyVerticalGrid(Fixed(1))` 而非两级 Grid：
 * 复用项目里已验证的 `rememberReorderableLazyGridState` / `ReorderableItem` /
 * `draggableHandle`，不引入任何新 API 或新依赖（reorderable 3.1.0 已在用）。
 */
@Composable
fun TagSortScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val dao = remember { LedgerDi.entryPoint(context).tagDao() }
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf<List<TagEntity>>(emptyList()) }
    var dirty by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        draft = runCatching { dao.all().filter { !it.isArchived } }.getOrDefault(emptyList())
    }

    val gridState = rememberLazyGridState()
    val reorder = rememberReorderableLazyGridState(gridState) { from, to ->
        draft = draft.toMutableList().apply { add(to.index, removeAt(from.index)) }
        dirty = true
    }

    fun save() {
        scope.launch {
            draft.forEachIndexed { i, t -> dao.setSortOrder(t.id, i + 1) }
            onBack()
        }
    }
    fun back() {
        if (dirty) confirmDiscard = true else onBack()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            IconButton(onClick = { back() }) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
            }
            Text(
                "标签排序",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { save() }, enabled = draft.isNotEmpty()) { Text("保存") }
        }
        Text(
            text = "长按拖动调整顺序；记一笔与筛选里的标签按此顺序显示。",
            style = MaterialTheme.typography.bodySmall,
            color = LedgerColors.Neutral,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(1),
            state = gridState,
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // grid item key 与 ReorderableItem key MUST 同为 String，
            // 否则拖动时重组态会错乱（分类排序页两处也是同一个 key 变量）。
            items(draft, key = { it.id.toString() }) { t ->
                ReorderableItem(reorder, key = t.id.toString()) { _ ->
                    val dragModifier = with(this) { Modifier.draggableHandle() }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .background(
                                LedgerColors.CardSurface,
                                RoundedCornerShape(10.dp)
                            )
                            .then(dragModifier)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        // material-icons-core 不含 DragHandle，用文字手柄避免新增依赖。
                        Text("≡", style = MaterialTheme.typography.titleMedium,
                            color = LedgerColors.Neutral)
                        Spacer(Modifier.width(12.dp))
                        Text(t.name, style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("放弃排序？") },
            text = { Text("尚未保存，返回后顺序不变。") },
            confirmButton = {
                TextButton(onClick = { confirmDiscard = false; onBack() }) { Text("放弃") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text("继续编辑") }
            }
        )
    }
}
