package com.zwz.offlineledger.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zwz.offlineledger.core.AppFacts

/**
 * 第 151 批：关于页四块共用的详情页。
 *
 * 路由只带 group / index 两个短参数，正文由 AppFacts.resolve 单一出口取，
 * MUST NOT 把长文本塞进 URL。正文用 bodyLarge，长案例不再挤在小卡片里。
 */
@Composable
fun AboutDetailScreen(
    group: String,
    index: Int,
    versionName: String,
    onBack: () -> Unit
) {
    val item = AppFacts.resolve(group, index)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        SettingsPageTopBar(item?.first ?: "内容不存在", onBack)
        if (item == null) {
            Text("内容不存在", style = MaterialTheme.typography.bodyLarge)
        } else {
            if (group == AppFacts.GROUP_VERSION) {
                Text(
                    text = "版本 " + versionName,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(8.dp))
            }
            Text(text = item.second, style = MaterialTheme.typography.bodyLarge)
            if (group == AppFacts.GROUP_VERSION) {
                Spacer(Modifier.height(12.dp))
                Text(text = AppFacts.PRIVACY_BASELINE, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
