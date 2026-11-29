package com.zwz.offlineledger.ui.settings

import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.zwz.offlineledger.ui.intake.TextIntakeActivity
import com.zwz.offlineledger.ui.theme.LedgerColors

/**
 * 第 4 批：设置页做成「一级入口 → 二级页」，4 Tab 结构不变。
 *
 * 第 96 批：撤掉第 95 批那 4 个分组小节标题（用户反馈「冗余信息更多了」），
 * 并把**层级本身**理顺——不再靠视觉分组掩饰混乱：
 *
 * - 一级只放「用户会主动找、且是完整独立功能域」的入口（6 张卡）
 * - 「怎么记一笔」的五项元数据（分类 / 标签 / 模板 / 规则 / 预算）
 *   收进二级 `记账配置`
 * - 「已删数据与诊断」（回收站 / 健康自检）从旧「账本」页迁进二级
 *   `数据与备份`
 * - 虚拟账本留一级：它是「怎么看一组账」，不是「怎么记一笔」
 *
 * MUST NOT 加组标题；层级由「哪张卡点进去」自己说明。
 * 所有 route 字符串逐字不变，只改调用点所在层级。
 */
@Composable
fun SettingsScreen(onOpen: (String) -> Unit) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(text = "设置", style = MaterialTheme.typography.headlineMedium)
        Text(
            text = "所有数据只存在本机；按入口进入各自页面。",
            style = MaterialTheme.typography.bodySmall,
            color = LedgerColors.Neutral
        )

        // 完整独立功能域：数据进出
        SettingGroupCard(
            title = "数据与备份",
            summary = "加密备份 / CSV / 账单导入 / Firefly III / 快照 / 回收站 / 健康自检"
        ) { onOpen("backup") }
        SettingGroupCard(
            title = "自动记账 / 文本诊断",
            summary = "规则增补 / 粘贴原文试解析 / 自动与仅草稿开关 / 结果摘要"
        ) {
            context.startActivity(
                Intent(context, TextIntakeActivity::class.java).apply {
                    action = TextIntakeActivity.ACTION_TEXT_INTAKE_DEBUG
                }
            )
        }

        // 二级聚合：五项「怎么记一笔」的元数据
        SettingGroupCard(
            title = "记账配置",
            summary = "分类 / 标签 / 模板与周期 / 规则 / 预算"
        ) { onOpen("ledger") }

        // 完整独立功能域：怎么看一组账
        SettingGroupCard(
            title = "虚拟账本",
            summary = "礼金 / 装修等专项台账 · 视图切换 / 不计入收支 / 按人看往来"
        ) { onOpen("virtual-book-settings") }

        // 全局配置
        SettingGroupCard(
            title = "偏好",
            summary = "对账阈值 / 配色 / 隐藏金额 / 默认币种 / 默认账户"
        ) { onOpen("prefs") }
        SettingGroupCard(
            title = "安全",
            summary = "应用锁 / PIN / 最近任务防泄露"
        ) { onOpen("security") }

        Text(
            text = "隐私基线：不声明 INTERNET 权限 · 关闭系统自动备份并排除数据库 · " +
                "本地库为明文（第 50 批起，自用可信设备）· " +
                "导出备份为口令加密，口令不落盘，由使用者自行保管。",
            style = MaterialTheme.typography.bodySmall,
            color = LedgerColors.Neutral,
            modifier = Modifier.padding(top = 20.dp, bottom = 12.dp)
        )
    }
}
