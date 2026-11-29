package com.zwz.offlineledger.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zwz.offlineledger.ui.ledgerFactory
import com.zwz.offlineledger.ui.theme.LedgerColors

/**
 * 第 97 批：放在「数据与备份」二级，因为它是导入后的数据清洗，
 * 不是「怎么记一笔」的配置。别名表全程不参与，页面可以一直是空的。
 */
@Composable
fun CounterpartyCleanupScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val vm: CounterpartyCleanupViewModel = viewModel(
        factory = ledgerFactory(context) { ep -> CounterpartyCleanupViewModel(ep.recordDao()) }
    )
    val ui by vm.ui.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        SettingsPageTopBar("对方名称补全", onBack)
        Text(
            text = "分享自动记账存的是收款方全称，作为标准名。以前从 Firefly III " +
                "手工记的常常只敲了几个字，这里把片段一次性补全成全称。\n" +
                "补全只改记录里的名称，不写别名规则、不留维护项；" +
                "多命中或没命中的要你自己填标准名，绝不自动合并。",
            style = MaterialTheme.typography.bodySmall,
            color = LedgerColors.Neutral,
        )
        Text(
            text = "标准名 ${ui.standardCount} 个 · 待确认 ${ui.rows.size} 个",
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(vertical = 10.dp),
        )
        if (ui.rows.isEmpty()) {
            Text(
                text = "当前对方名称已统一，无需维护。",
                style = MaterialTheme.typography.bodyMedium,
                color = LedgerColors.Neutral,
                modifier = Modifier.padding(vertical = 12.dp),
            )
        }
        ui.rows.forEach { row ->
            var target by remember(row.fragment, row.suggested) {
                mutableStateOf(row.suggested)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            ) {
                Text(
                    text = "片段：${row.fragment}" +
                        if (row.ambiguous) "（多个标准名含这段，请手动确认）" else "",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = target,
                    onValueChange = { target = it },
                    label = { Text("补全为（标准全称）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = { vm.complete(row.fragment, target) },
                        enabled = target.isNotBlank() && target != row.fragment,
                    ) { Text("补全") }
                }
            }
        }
        if (ui.message.isNotBlank()) {
            Text(
                text = ui.message,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}
