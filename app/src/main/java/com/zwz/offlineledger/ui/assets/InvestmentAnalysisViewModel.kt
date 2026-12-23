package com.zwz.offlineledger.ui.assets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zwz.offlineledger.core.money.Cents
import com.zwz.offlineledger.data.local.dao.InvestmentAnalysisDao
import com.zwz.offlineledger.data.local.entity.InvestmentKnotPointEntity
import com.zwz.offlineledger.data.local.entity.SecurityAnalysisEntity
import com.zwz.offlineledger.data.repository.LedgerRepository
import com.zwz.offlineledger.engine.AnalysisConfig
import com.zwz.offlineledger.engine.CrossCheck
import com.zwz.offlineledger.engine.InvestmentAnalysisEngine
import com.zwz.offlineledger.engine.KnotAnalysis
import com.zwz.offlineledger.engine.KnotPointRow
import com.zwz.offlineledger.engine.SecurityRow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 第 199 批：投资分析层只读状态；写路径全部走 LedgerRepository 的 4 个事务方法。 */
data class InvestmentAnalysisState(
    val accountId: Long = 0L,
    val knots: List<KnotPointRow> = emptyList(),
    val securities: List<SecurityRow> = emptyList(),
    val timeline: List<KnotAnalysis> = emptyList(),
    val check: CrossCheck? = null,
    val config: AnalysisConfig = AnalysisConfig(),
    val loaded: Boolean = false
)

class InvestmentAnalysisViewModel(
    private val dao: InvestmentAnalysisDao,
    private val repository: LedgerRepository
) : ViewModel() {

    private val _state = MutableStateFlow(InvestmentAnalysisState())
    val state: StateFlow<InvestmentAnalysisState> = _state.asStateFlow()

    fun load(accountId: Long) {
        viewModelScope.launch { reload(accountId, _state.value.config) }
    }

    private suspend fun reload(accountId: Long, cfg: AnalysisConfig) {
        val knots = dao.knotsOf(accountId).map {
            KnotPointRow(it.id, it.accountId, it.knotAt, it.remainingCents, it.note, it.createdAt)
        }
        val securities = dao.securitiesOf(accountId).map {
            SecurityRow(
                it.id, it.accountId, it.name, it.buyAt, it.sellAt, it.buyAmountCents,
                it.clearAmountCents, it.feeCents, it.markValueCents, it.markAt,
                it.note, it.createdAt
            )
        }
        // netIn / 现金流由只读 DAO 注入纯 JVM 引擎，一次会话只算一次。
        val netIns = HashMap<Long, Long>()
        val flows = HashMap<Long, List<Pair<Long, Long>>>()
        knots.forEach { k ->
            netIns[k.id] = dao.netInCents(accountId, k.knotAt)
            flows[k.id] = dao.cashFlows(accountId, k.knotAt).map { it.at to it.deltaCents }
        }
        val timeline = InvestmentAnalysisEngine.knotTimeline(
            knots,
            netInOf = { netIns[it.id] ?: 0L },
            flowsOf = { flows[it.id] ?: emptyList() }
        )
        val last = knots.lastOrNull()
        val check = last?.let {
            InvestmentAnalysisEngine.crossCheck(it, netIns[it.id] ?: 0L, securities, cfg)
        }
        _state.value = InvestmentAnalysisState(
            accountId = accountId, knots = knots, securities = securities,
            timeline = timeline, check = check, config = cfg, loaded = true
        )
    }

    fun saveKnot(
        accountId: Long, id: Long, knotAt: Long, remainingCents: Long, note: String
    ) {
        viewModelScope.launch {
            repository.saveKnotPoint(
                InvestmentKnotPointEntity(
                    id = id, accountId = accountId, knotAt = knotAt,
                    remainingCents = remainingCents, note = note,
                    createdAt = if (id == 0L) System.currentTimeMillis() else 0L
                )
            )
            reload(accountId, _state.value.config)
        }
    }

    fun deleteKnot(accountId: Long, id: Long) {
        viewModelScope.launch {
            repository.deleteKnotPoint(id)
            reload(accountId, _state.value.config)
        }
    }

    fun saveSecurity(
        accountId: Long, s: SecurityAnalysisEntity
    ) {
        viewModelScope.launch {
            repository.saveSecurityAnalysis(s)
            reload(accountId, _state.value.config)
        }
    }

    fun deleteSecurity(accountId: Long, id: Long) {
        viewModelScope.launch {
            repository.deleteSecurityAnalysis(id)
            reload(accountId, _state.value.config)
        }
    }

    /** 未清仓市值与估值日：仍落在独立分析表内，不入流水、不写主账本。 */
    fun markValue(accountId: Long, row: SecurityRow, markCents: Long, at: Long) {
        saveSecurity(
            accountId,
            SecurityAnalysisEntity(
                row.id, row.accountId, row.name, row.buyAt, row.sellAt,
                row.buyAmountCents, row.clearAmountCents, row.feeCents,
                markCents, at, row.note, row.createdAt
            )
        )
    }

    fun setConfig(accountId: Long, fixedYuan: String, relativePercent: String) {
        val fixed = runCatching { Cents.fromYuan(fixedYuan).value }.getOrDefault(10000L)
        val rel = relativePercent.trim().toDoubleOrNull()?.div(100.0) ?: 0.01
        viewModelScope.launch {
            reload(accountId, AnalysisConfig(fixed.coerceAtLeast(0L), rel.coerceIn(0.0, 1.0)))
        }
    }
}
