package com.zwz.offlineledger.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.zwz.offlineledger.core.TagNameRules
import com.zwz.offlineledger.data.local.entity.TagEntity
import com.zwz.offlineledger.ui.LedgerDi
import com.zwz.offlineledger.ui.components.ListDivider
import com.zwz.offlineledger.ui.theme.LedgerColors
import kotlinx.coroutines.launch

/**
 * 第 137 批：照分类管理收口 —— 新建拆独立视图、TopBar 右上 +、
 * 行内按钮收进 ⋮、显示关联笔数、删除（带二次确认）、独立排序页。
 *
 * 仍默认「归档」优先；本批额外提供物理删除：record_tags 两个外键
 * 都是 CASCADE，删标签自动清关联；回收站 tagNames 是名字快照、不受影响。
 * 零改表：只给 TagDao 加一条 DELETE query。
 */
private data class TagEditorState(
    val mode: String,              // "add" | "rename"
    val targetId: Long? = null,
    val initialName: String = ""
)

@Composable
fun TagManagerScreen(onBack: () -> Unit, onOpenSort: () -> Unit = {}) {
    val context = LocalContext.current
    val dao = remember { LedgerDi.entryPoint(context).tagDao() }
    val scope = rememberCoroutineScope()
    var revision by remember { mutableStateOf(0) }
    // 与分类管理同构：从排序页 / 编辑视图返回即重查，sortOrder 与新名立即可见。
    LaunchedEffect(Unit) { revision += 1 }

    val rows by produceState(
        initialValue = emptyList<Pair<TagEntity, Int>>(), dao, revision
    ) {
        val list = runCatching { dao.all() }.getOrDefault(emptyList())
        value = list.map { t ->
            t to runCatching { dao.usageCount(t.id) }.getOrDefault(0)
        }
    }

    var editor by remember { mutableStateOf<TagEditorState?>(null) }
    var deleting by remember { mutableStateOf<Pair<TagEntity, Int>?>(null) }
    var help by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun refresh() { revision += 1 }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (editor != null) editor = null else onBack() }) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
            }
            Text(
                text = when {
                    editor == null -> "标签管理"
                    editor!!.mode == "rename" -> "改标签名"
                    else -> "新建标签"
                },
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f)
            )
            if (editor == null) {
                IconButton(onClick = { editor = TagEditorState("add") }) {
                    Icon(Icons.Filled.Add, contentDescription = "新建标签")
                }
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "更多操作")
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("拖动排序") },
                            onClick = { menu = false; onOpenSort() }
                        )
                        DropdownMenuItem(
                            text = { Text("使用说明") },
                            onClick = { menu = false; help = true }
                        )
                    }
                }
            }
        }

        if (editor == null) {
            Text(
                text = "分类一笔一个，标签一笔多个；标签把散在不同分类里的账打包回顾。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ListDivider(Modifier.padding(vertical = 8.dp))
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(rows, key = { it.first.id }) { (t, count) ->
                    TagRow(
                        tag = t,
                        count = count,
                        onRename = { editor = TagEditorState("rename", t.id, t.name) },
                        onToggleArchived = {
                            scope.launch { dao.setArchived(t.id, !t.isArchived); refresh() }
                        },
                        onDelete = { deleting = t to count }
                    )
                    ListDivider()
                }
            }
        } else {
            val ed = editor!!
            TagEditorView(
                editor = ed,
                onCancel = { editor = null; error = null },
                onSave = { name ->
                    val bad = TagNameRules.validate(name)
                    if (bad != null) {
                        error = bad
                    } else {
                        scope.launch {
                            if (ed.mode == "add") {
                                if (dao.idByName(name) != null) {
                                    error = "标签已存在"; return@launch
                                }
                                dao.insertTag(TagEntity(name = name, sortOrder = rows.size + 1))
                            } else {
                                // 改名沿用旧口径：只在目标名未被占用时写，避免静默失败。
                                if (dao.idByName(name) == null) dao.rename(ed.targetId!!, name)
                            }
                            editor = null; error = null; refresh()
                        }
                    }
                },
                error = error,
                onClearError = { error = null }
            )
        }
    }

    deleting?.let { (t, count) ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("删除「${t.name}」") },
            text = {
                Text(
                    "已关联 $count 笔流水。删除后这些流水不再带该标签，" +
                        "回收站里的名字快照仍保留。此操作不可撤销。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { dao.deleteById(t.id); deleting = null; refresh() }
                }) { Text("删除", color = LedgerColors.ExpenseRed) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("取消") } }
        )
    }

    if (help) {
        AlertDialog(
            onDismissRequest = { help = false },
            title = { Text("标签使用说明") },
            text = {
                Text(
                    "· 归档：不再出现在记一笔与筛选，历史关联保留\n" +
                        "· 删除：清掉所有关联，不可撤销\n" +
                        "· 拖动排序：决定记一笔与筛选里的显示顺序\n" +
                        "· 导入旧备份会把备份里的标签定义整表覆盖回来"
                )
            },
            confirmButton = { TextButton(onClick = { help = false }) { Text("知道了") } }
        )
    }
}

@Composable
private fun TagRow(
    tag: TagEntity,
    count: Int,
    onRename: () -> Unit,
    onToggleArchived: () -> Unit,
    onDelete: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = tag.name, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = (if (tag.isArchived) "已归档 · " else "") + "$count 笔流水",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        // Box 包裹：DropdownMenu 锚到图标右侧，不会从整行最左边弹出。
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Filled.MoreVert, contentDescription = "更多操作")
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("改名") },
                    onClick = { menu = false; onRename() }
                )
                DropdownMenuItem(
                    text = { Text(if (tag.isArchived) "启用" else "归档") },
                    onClick = { menu = false; onToggleArchived() }
                )
                DropdownMenuItem(
                    text = { Text("删除", color = LedgerColors.ExpenseRed) },
                    onClick = { menu = false; onDelete() }
                )
            }
        }
    }
}

@Composable
private fun TagEditorView(
    editor: TagEditorState,
    onCancel: () -> Unit,
    onSave: (String) -> Unit,
    error: String?,
    onClearError: () -> Unit
) {
    var text by remember(editor) { mutableStateOf(editor.initialName) }
    Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it; onClearError() },
            placeholder = { Text("标签名") },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.fillMaxWidth()
        )
        error?.let {
            Text(it, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error)
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 12.dp)
        ) {
            TextButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("取消") }
            Button(onClick = { onSave(text.trim()) }, modifier = Modifier.weight(1f)) {
                Text("保存")
            }
        }
    }
}
