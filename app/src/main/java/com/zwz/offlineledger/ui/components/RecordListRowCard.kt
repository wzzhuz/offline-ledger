package com.zwz.offlineledger.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zwz.offlineledger.core.accountPairLabel
import com.zwz.offlineledger.core.time.LedgerClock
import com.zwz.offlineledger.core.time.MonthRange
import com.zwz.offlineledger.data.model.RecordType
import com.zwz.offlineledger.ui.theme.LedgerColors

/**
 * 第 168 批：流水列表行的**唯一渲染出口**。
 *
 * 合并第 106 批 `RecordRowCard` 与第 167 批 `StatsDrillScreen.DrillRecordRow`
 * 约 120 行重复逻辑。`showDate = true` 时第三行带日期 + 时刻（账户内嵌速览、
 * 统计独立页、账户全量页、账单周期明细页）；`false` 时保持 `HH:mm + 账户`
 * （明细 Tab 由 `DayHeader` 供日期，二期迁移）。
 *
 * MUST NOT 在独立页各自自绘第二套行；MUST NOT 借机改方向箭头 / 主标题回退链 /
 * 划线原价 / 优惠手续费标签 / 金额配色等既有视觉口径。
 */
@Composable
fun RecordListRowCard(
    row: RecordListRow,
    showDate: Boolean,
    onClick: () -> Unit
) {
    val type = try {
        RecordType.valueOf(row.type)
    } catch (e: IllegalArgumentException) {
        RecordType.TRANSFER
    }
    val timeLabel = remember(row.timestamp) {
        val z = java.time.Instant.ofEpochMilli(row.timestamp).atZone(LedgerClock.zoneId)
        "%02d:%02d".format(z.hour, z.minute)
    }
    // 第 184 批：两套行组件共用 accountPairLabel 单一出口；转账态一眼见两个账户。
    val account = accountPairLabel(
        type == RecordType.TRANSFER,
        row.fromAccountName, row.fromAccountLast4,
        row.toAccountName, row.toAccountLast4
    )
    // 第 167 批：无分类 MUST 显示「未分类」，MUST NOT 混成「转账」。
    val category = row.categoryName ?: "未分类"
    val party = row.counterparty.takeIf { it.isNotBlank() }
    val desc = row.description.takeIf { it.isNotBlank() }
    val invDir = row.investmentDirection
    val invGain = row.principalCents?.let { row.amountCents - it }
    val primary = when {
        type == RecordType.TRANSFER -> "转账"
        type == RecordType.INVESTMENT -> InvestmentDisplay.label(invDir, invGain)
        desc != null -> desc
        party != null -> party
        else -> category
    }
    val secondary = listOfNotNull(
        if (type == RecordType.INVESTMENT) InvestmentDisplay.closedBadge(row.lotStatus) else null,
        if (type == RecordType.INVESTMENT)
            InvestmentDisplay.gainText(row.amountCents, row.principalCents) else null,
        category.takeIf { primary != category },
        party.takeIf { desc != null && it != primary },
        row.note.takeIf { it.isNotBlank() && it != primary }
    ).joinToString(" · ")
    val accent = when (type) {
        RecordType.EXPENSE -> LedgerColors.ExpenseRed
        RecordType.INCOME -> LedgerColors.IncomeGreen
        RecordType.TRANSFER -> MaterialTheme.colorScheme.primary
        RecordType.SETTLEMENT -> LedgerColors.IncomeGreen
        RecordType.INVESTMENT -> InvestmentDisplay.accent(invDir, row.lotStatus)
    }
    val arrow = when (type) {
        RecordType.EXPENSE -> "←"
        RecordType.INCOME -> "→"
        RecordType.TRANSFER -> "⇄"
        RecordType.SETTLEMENT -> "↩"
        RecordType.INVESTMENT -> InvestmentDisplay.arrow(invDir)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .background(accent, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = arrow,
                color = Color.White,
                style = MaterialTheme.typography.labelLarge
            )
        }
        Column(modifier = Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(
                text = primary,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (secondary.isNotBlank()) {
                Text(
                    text = secondary,
                    style = MaterialTheme.typography.labelSmall,
                    color = LedgerColors.Neutral,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            // 第 184 批：时间行与账户行分离。账户带卡号后四位较长，前面再压
            // 10 位日期 + 时刻会被单行 Ellipsis 裁掉最想看的转入账户。
            Text(
                text = (if (showDate) MonthRange.dateLabel(row.localDate) + " · " else "") +
                    timeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = LedgerColors.Neutral,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = account,
                style = MaterialTheme.typography.labelSmall,
                color = LedgerColors.Neutral,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            TagChips(row.tagNames)
        }
        Column(horizontalAlignment = Alignment.End) {
            val discount = row.discountCents ?: 0L
            val fee = row.feeCents ?: 0L
            if (discount > 0L || fee != 0L) {
                Text(
                    text = formatCents(row.amountCents + discount + kotlin.math.abs(fee)),
                    style = MaterialTheme.typography.labelSmall,
                    color = LedgerColors.Neutral,
                    textDecoration = TextDecoration.LineThrough
                )
            }
            Text(
                text = signedAmount(type, row.amountCents),
                style = MaterialTheme.typography.bodyMedium,
                color = accent
            )
            if (discount > 0L) {
                Text(
                    text = "优惠 " + formatCents(discount),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (fee != 0L) {
                Text(
                    text = (if (fee < 0L) "转账优惠 " else "手续费 ") +
                        formatCents(kotlin.math.abs(fee)),
                    style = MaterialTheme.typography.labelSmall,
                    color = LedgerColors.Neutral
                )
            }
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .padding(horizontal = 4.dp)
            .background(LedgerColors.Neutral.copy(alpha = 0.10f))
    )
}
