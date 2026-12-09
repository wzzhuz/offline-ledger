package com.zwz.offlineledger.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zwz.offlineledger.ui.theme.LedgerColors

/**
 * 第 168 批：流水列表**统一页脚**。
 * 分页只影响「看多少行」，环图 / 中心合计 / checkTotals 仍走全量聚合 SQL。
 */
@Composable
fun RecordListFooter(
    page: Int,
    pageSize: Int,
    totalCount: Long,
    onPrev: () -> Unit,
    onNext: () -> Unit
) {
    val totalPages = if (totalCount <= 0L) 1
    else ((totalCount - 1) / pageSize + 1).toInt()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextButton(onClick = onPrev, enabled = page > 0) { Text("上一页") }
        Text(
            text = "第 ${page + 1}/$totalPages 页 · 共 $totalCount 条 · 按日期倒序",
            style = MaterialTheme.typography.labelSmall,
            color = LedgerColors.Neutral,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onNext, enabled = page + 1 < totalPages) { Text("下一页") }
    }
}
