package com.zwz.offlineledger.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zwz.offlineledger.BuildConfig
import com.zwz.offlineledger.core.AppFacts
import com.zwz.offlineledger.ui.theme.LedgerColors

/**
 * 第 108 批：三段式「关于」独立页。
 *
 * 不做纯 FAQ：CATEGORY_PRIORITY 是一条顺序链，写成问答会变成一段长文字，
 * 扫一眼抓不住。所以按「关于 / 机制速查 / FAQ」分三段，机制与排查各归其位。
 * 版本号 MUST 从 BuildConfig 读，MUST NOT 硬编码（每次发版都会漂）。
 * 所有文案来自 core/AppFacts，与规则页、提示词共用同一份常量。
 */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        SettingsPageTopBar("关于", onBack)

        // ── 段 1：关于 ──
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("离线账本", style = MaterialTheme.typography.titleMedium)
                Text(
                    "版本 " + BuildConfig.VERSION_NAME,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    "纯本地离线记账，不依赖账号与云服务。",
                    style = MaterialTheme.typography.bodySmall,
                    color = LedgerColors.Neutral,
                )
                Text(
                    AppFacts.PRIVACY_BASELINE,
                    style = MaterialTheme.typography.bodySmall,
                    color = LedgerColors.Neutral,
                )
            }
        }

        // ── 段 2：机制速查（默认收起，点开看注解）──
        SectionLabel("机制速查", "常用口径，一句话 + 可展开说明")
        AppFacts.MECHANISMS.forEach { (title, body) ->
            ExpandableCard(title, body)
        }

        // ── 段 3：FAQ（排查型）──
        SectionLabel("常见问题", "出问题了先看这里")
        AppFacts.FAQS.forEach { (q, a) ->
            ExpandableCard(q, a)
        }

        Text(
            "说明文字与「自动记账 → 规则与试解析」页同源，避免两处口径不一致。",
            style = MaterialTheme.typography.labelSmall,
            color = LedgerColors.Neutral,
            modifier = Modifier.padding(top = 12.dp, bottom = 20.dp),
        )
    }
}

@Composable
private fun SectionLabel(title: String, summary: String) {
    Column(modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(summary, style = MaterialTheme.typography.labelSmall, color = LedgerColors.Neutral)
    }
}

@Composable
private fun ExpandableCard(title: String, body: String) {
    var expanded by remember { mutableStateOf(false) }
    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) "收起" else "展开")
                }
            }
            if (expanded) {
                Text(
                    body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
        }
    }
}
