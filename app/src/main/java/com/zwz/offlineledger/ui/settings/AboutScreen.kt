package com.zwz.offlineledger.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zwz.offlineledger.BuildConfig
import com.zwz.offlineledger.core.AppFacts
import com.zwz.offlineledger.ui.components.ListDivider
import com.zwz.offlineledger.ui.theme.LedgerColors

/**
 * 第 151 批：关于页四块分区。
 *
 * 版本说明 / 机制说明 / 案例 / 常见问题。版本与权限收进第一块，
 * 案例从机制里独立出来。所有条目**整行可点**进同一套详情页，
 * 不再有小按钮；行留白按使用者反馈压缩，但仍保底 40dp 触控高度。
 *
 * 文案 MUST 全部走 AppFacts 单一真相，版本号 MUST 从 BuildConfig 读。
 */
@Composable
fun AboutScreen(
    onBack: () -> Unit,
    onOpenDetail: (String, Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        SettingsPageTopBar("关于", onBack)

        SectionLabel("版本说明")
        AboutRow("版本 " + BuildConfig.VERSION_NAME) {
            onOpenDetail(AppFacts.GROUP_VERSION, 0)
        }
        ListDivider()

        SectionLabel("机制说明")
        AppFacts.MECHANISMS.forEachIndexed { i, (title, _) ->
            AboutRow(title) { onOpenDetail(AppFacts.GROUP_MECHANISM, i) }
        }
        ListDivider()

        SectionLabel("案例")
        AppFacts.CASE_STUDIES.forEachIndexed { i, (title, _) ->
            AboutRow(title) { onOpenDetail(AppFacts.GROUP_CASE, i) }
        }
        ListDivider()

        SectionLabel("常见问题")
        AppFacts.FAQS.forEachIndexed { i, (q, _) ->
            AboutRow(q) { onOpenDetail(AppFacts.GROUP_FAQ, i) }
        }

        Text(
            "说明文字与「自动记账 → 规则与试解析」页同源，避免两处口径不一致。",
            style = MaterialTheme.typography.labelSmall,
            color = LedgerColors.Neutral,
            modifier = Modifier.padding(top = 8.dp, bottom = 12.dp),
        )
    }
}

@Composable
private fun SectionLabel(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
    )
}

/** 整行都是点区；右侧箭头只作视觉提示，不承载点击。 */
@Composable
private fun AboutRow(title: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = LedgerColors.Neutral
        )
    }
}
