package com.zwz.offlineledger.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zwz.offlineledger.core.accountPairLabel
import com.zwz.offlineledger.core.money.Cents
import com.zwz.offlineledger.core.time.LedgerClock
import com.zwz.offlineledger.data.local.dao.RecordRow
import com.zwz.offlineledger.data.model.RecordType
import com.zwz.offlineledger.ui.theme.LedgerColors
import com.zwz.offlineledger.ui.theme.LedgerType

/**
 * 第 106 批：明细列表行的**单一渲染出口**。
 * 从第 5 批起一直在 `DetailScreen.kt` 里作为 private fun，本批抽到 components，
 * 让账户详情页「最近流水」与明细页共用同一份主标题优先级 / 副行 / 金额口径，
 * MUST NOT 在两处各画一遍。第 5 批：按真机对账习惯重排——收款方/来源为主行，
 * 分类降为小字；左侧方向箭头区分支出 / 收入 / 转账；账户名不再被 64dp 截断。
 */
@Composable
fun RecordRowCard(row: RecordRow, onClick: () -> Unit) {
    val type = try {
        RecordType.valueOf(row.type)
    } catch (e: IllegalArgumentException) {
        RecordType.TRANSFER
    }
    val timeLabel = remember(row.timestamp) {
        val z = java.time.Instant.ofEpochMilli(row.timestamp).atZone(LedgerClock.zoneId)
        "%02d:%02d".format(z.hour, z.minute)
    }
    // 第 184 批：与独立页共用 accountPairLabel 单一出口，明细 Tab 零迁移
    // （第 168 批 §9 二期前置条件「真机无回归」当前不成立）。
    val account = accountPairLabel(
        type == RecordType.TRANSFER,
        row.fromAccountName, row.fromAccountLast4,
        row.toAccountName, row.toAccountLast4
    )
    // 第 209 批：与 RecordListRowCard 同口径（第 167 批），
    // 无分类 MUST 显示「未分类」，MUST NOT 混成「转账」。
    val category = row.categoryName ?: "未分类"
    val party = row.counterparty.takeIf { it.isNotBlank() }
    val desc = row.description.takeIf { it.isNotBlank() }
    // 第 43 批 2-A'：描述有值用描述做主标题，空着回退交易对方。
    // 超市可写「牛奶鸡蛋」，餐饮只看「肯德基」零额外输入，FF3 占位对方退到副行。
    val invDir = row.investmentDirection
    val invGain = row.principalCents?.let { row.amountCents - it }
    val primary = when {
        type == RecordType.TRANSFER -> "转账"
        type == RecordType.INVESTMENT -> InvestmentDisplay.label(invDir, invGain)
        desc != null -> desc
        party != null -> party
        else -> category
    }
    val partyTag = when {
        type == RecordType.TRANSFER -> null
        desc != null -> null
        party == null -> null
        type == RecordType.INCOME -> "来源"
        else -> "收款方"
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
            .padding(horizontal = 16.dp, vertical = 8.dp),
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = primary,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (partyTag != null) {
                    Text(
                        text = " " + partyTag,
                        style = MaterialTheme.typography.labelSmall,
                        color = LedgerColors.Neutral
                    )
                }
            }
            if (secondary.isNotEmpty()) {
                Text(
                    text = secondary,
                    style = MaterialTheme.typography.labelSmall,
                    color = LedgerColors.Neutral,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            // 第 184 批：时间行只承载时刻，账户独占一行、两行省略。
            Text(
                text = timeLabel,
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
            // 第 75 批：标签 chips，与详情页共用同一份渲染。
            TagChips(row.tagNames)
        }
        // 第 67 批：带附加金额时给划线原价与小标签，主金额仍是实付真相源。
        val d = row.discountCents
        val f = row.feeCents
        val extraLabel = when {
            d != null && d > 0L -> "优惠 " + Cents(d).toYuanString()
            f != null && f > 0L -> "手续费 " + Cents(f).toYuanString()
            f != null && f < 0L -> "转账优惠 " + Cents(-f).toYuanString()
            else -> null
        }
        val originalCents = d?.takeIf { it > 0L }?.let { row.amountCents + it }
        val positiveExtra = d != null || (f ?: 0L) < 0L
        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier.width(92.dp)
        ) {
            if (originalCents != null) {
                Text(
                    text = Cents(originalCents).toYuanString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = LedgerColors.Neutral,
                    textDecoration = TextDecoration.LineThrough,
                    maxLines = 1
                )
            }
            if (extraLabel != null) {
                Text(
                    text = extraLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (positiveExtra) MaterialTheme.colorScheme.primary
                    else LedgerColors.Neutral,
                    maxLines = 1
                )
            }
            Text(
                text = signedAmount(type, row.amountCents),
                color = amountColor(type),
                style = LedgerType.AmountRow,
                textAlign = TextAlign.End,
                maxLines = 1
            )
        }
    }
    ListDivider(Modifier.padding(horizontal = 16.dp))
}
