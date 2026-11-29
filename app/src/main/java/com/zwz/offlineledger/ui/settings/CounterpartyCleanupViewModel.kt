package com.zwz.offlineledger.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zwz.offlineledger.core.intake.CategoryInference
import com.zwz.offlineledger.data.local.dao.RecordDao
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 第 97 批：Firefly 时期手输的对方片段一次性清洗。
 *
 * 标准名 = 分享自动记账入库的收款方全称（有稳定来源号）；片段 = 其真子串。
 * 补全 = 一次性 UPDATE records，不写别名表、不留规则、不刷历史其他字段。
 * 不自动合并：多命中 / 零命中都列出来，由人填标准名再点补全。
 */
class CounterpartyCleanupViewModel(
    private val recordDao: RecordDao
) : ViewModel() {

    data class Row(
        val fragment: String,
        val suggested: String,
        val ambiguous: Boolean,
    )

    data class Ui(
        val rows: List<Row> = emptyList(),
        val standardCount: Int = 0,
        val message: String = "",
    )

    private val _ui = MutableStateFlow(Ui())
    val ui: StateFlow<Ui> = _ui.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            val (rows, standards) = compute()
            _ui.value = Ui(rows, standards, "")
        }
    }

    fun complete(fragment: String, standard: String) {
        val target = standard.trim()
        if (target.isBlank() || target == fragment) return
        viewModelScope.launch {
            val n = recordDao.replaceCounterparty(fragment, target)
            val (rows, standards) = compute()
            _ui.value = Ui(rows, standards, "已把 $n 笔「$fragment」补全为「$target」")
        }
    }

    private suspend fun compute(): Pair<List<Row>, Int> {
        val all = recordDao.allCounterparties().map { it.trim() }.filter { it.isNotBlank() }
        val standards = recordDao.autoIntakeCounterparties()
            .map { it.trim() }.filter { it.isNotBlank() }.distinct()
        val rows = CategoryInference.fragmentCandidates(all, standards).map { (frag, hits) ->
            Row(
                fragment = frag,
                suggested = if (hits.size == 1) hits[0] else "",
                ambiguous = hits.size > 1,
            )
        }
        return rows to standards.size
    }
}
