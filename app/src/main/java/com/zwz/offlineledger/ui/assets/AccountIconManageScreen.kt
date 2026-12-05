package com.zwz.offlineledger.ui.assets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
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
import androidx.compose.ui.unit.dp
import com.zwz.offlineledger.data.local.entity.AccountEntity
import com.zwz.offlineledger.ui.LedgerDi
import com.zwz.offlineledger.ui.settings.SettingsPageTopBar
import com.zwz.offlineledger.ui.theme.LedgerColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 第 111 批：本机账户图标集中管理页。
 *
 * 入口按使用者意见放「记账配置」二级第六项：图标是低频调整的**账户显示配置**，
 * 不挂设置一级，一级 6 张卡零改动。严格按第 96 批判据它和「分类 / 标签 /
 * 模板 / 规则 / 预算」不算同一组（那些是记一笔元数据），和「数据与备份」
 * 也不算（那组是导入导出 / 回收 / 诊断）；取「二级 = 低频配置项」这条落位，
 * 张力登记在 design，不假装完全同类。
 *
 * 只列 `filesDir/account-icons/` 下的 custom 文件；26 个预制图标是 APK 内置，
 * 不在此列、也不需要清理。被账户引用的文件 MUST NOT 直接删，
 * 要先去账户编辑里换掉图标。
 */
@Composable
fun AccountIconManageScreen(onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = remember { LedgerDi.entryPoint(context).accountDao() }
    var tick by remember { mutableStateOf(0) }
    var refs by remember { mutableStateOf(emptyList<String>()) }
    var accounts by remember { mutableStateOf(emptyList<AccountEntity>()) }

    LaunchedEffect(tick) {
        withContext(Dispatchers.IO) {
            refs = AccountCustomIcons.listRefs(context)
            accounts = LedgerDi.entryPoint(context).accountDao().all()
        }
    }

    val usersOf: (String) -> List<String> = { ref ->
        accounts.filter { it.iconRef == ref }.map { it.name }
    }
    val unused = refs.filter { usersOf(it).isEmpty() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        SettingsPageTopBar("账户图标", onBack)
        Spacer(Modifier.height(8.dp))

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("本机导入图标", style = MaterialTheme.typography.titleSmall)
                Text(
                    "共 " + refs.size + " 个文件 · " + unused.size + " 个未使用。" +
                        "同一图标可给多个账户用，不会重复落盘；" +
                        "预制 26 个银行 / 平台图标随 APK 内置，不在此列。",
                    style = MaterialTheme.typography.bodySmall,
                    color = LedgerColors.Neutral
                )
                Text(
                    "导入图标保留原色、放大到与预制一致的 104px，只存本机、" +
                        "导出到文件夹时会另存可选图标包（明文不加密）；" +
                        "别自带白圆底。",
                    style = MaterialTheme.typography.bodySmall,
                    color = LedgerColors.Neutral
                )
                Text(
                    "预制库只收录有明确可随包分发授权的品牌；未收录的" +
                        "（如中国石化 / 京东 / 东兴证券 / 我的南京）请到账户详情 → ⋮ → 编辑导入。",
                    style = MaterialTheme.typography.bodySmall,
                    color = LedgerColors.Neutral
                )
                if (unused.isNotEmpty()) {
                    TextButton(onClick = {
                        // 第 153 批：统一出口，逐个按最新引用计数判定。
                        scope.launch {
                            unused.forEach { AccountCustomIcons.deleteIfUnused(context, it, dao) }
                            tick++
                        }
                    }) { Text("清理全部未使用（" + unused.size + "）", color = LedgerColors.ExpenseRed) }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        if (refs.isEmpty()) {
            Text(
                "还没有导入过本机图标。到账户详情 → ⋮ → 编辑 → 导入图片添加；" +
                    "已有图标可在其他账户的「本机」里直接选用。",
                style = MaterialTheme.typography.bodyMedium,
                color = LedgerColors.Neutral
            )
        } else {
            refs.forEach { ref ->
                val users = usersOf(ref)
                Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AccountIconBox(
                            name = "",
                            cardKind = null,
                            iconKey = null,
                            iconRef = ref,
                            size = 44
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                if (users.isEmpty()) "未使用" else users.joinToString("、"),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2
                            )
                            Text(
                                ref.removePrefix("custom:").take(8) + "…",
                                style = MaterialTheme.typography.labelSmall,
                                color = LedgerColors.Neutral
                            )
                        }
                        if (users.isEmpty()) {
                            TextButton(onClick = {
                                scope.launch {
                                    AccountCustomIcons.deleteIfUnused(context, ref, dao)
                                    tick++
                                }
                            }) { Text("删除", color = LedgerColors.ExpenseRed) }
                        } else {
                            Text(
                                "被 " + users.size + " 个账户使用",
                                style = MaterialTheme.typography.labelSmall,
                                color = LedgerColors.Neutral
                            )
                        }
                    }
                }
            }
        }

        Text(
            "换掉某个账户的图标不会删文件；最后一个账户也换掉后，" +
                "文件才会在「清理全部未使用」里出现。这里按当前引用计数判定，" +
                "不会留下悬空引用。",
            style = MaterialTheme.typography.labelSmall,
            color = LedgerColors.Neutral,
            modifier = Modifier.padding(top = 12.dp, bottom = 20.dp)
        )
    }
}
