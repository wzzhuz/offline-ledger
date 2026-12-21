package com.zwz.offlineledger.data

import com.zwz.offlineledger.data.paging.FilterField
import com.zwz.offlineledger.data.paging.RecordFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 第 183 批：跨字段关键词条件的纯 JVM 语义锁（DAO 查询由真机待验项覆盖）。 */
class RecordFilterKeywordTest {

    /** 关键词计入条件数，且不与三个单字段条件互相顶替。 */
    @Test
    fun `keyword counts as one active condition`() {
        val f = RecordFilter(202611, keywordQuery = "星巴克")
        assertEquals(1, f.activeCount())
        assertEquals("星巴克", f.keywordQuery)
        val withFields = f.copy(counterpartyQuery = "便利蜂", noteQuery = "报销")
        assertEquals(3, withFields.activeCount())
        assertEquals("星巴克", withFields.keywordQuery)
    }

    /** chip 的 ✕ 只清关键词，不动其它条件与时间模式。 */
    @Test
    fun `clearField KEYWORD only clears keyword`() {
        val f = RecordFilter(
            202611, keywordQuery = "星巴克", counterpartyQuery = "便利蜂",
            accountId = 7L, allMonths = true, granularity =
                com.zwz.offlineledger.data.paging.DetailGranularity.YEAR
        )
        val next = f.clearField(FilterField.KEYWORD)
        assertNull(next.keywordQuery)
        assertEquals("便利蜂", next.counterpartyQuery)
        assertEquals(7L, next.accountId)
        assertEquals(true, next.allMonths)
        assertEquals(f.revision + 1, next.revision)
    }

    /** 清空筛选回到默认当前月窄视图，关键词 MUST NOT 残留。 */
    @Test
    fun `cleared drops keyword and returns to month view`() {
        val f = RecordFilter(
            202611, keywordQuery = "星巴克", allMonths = true, fromDate = 20261001
        )
        val c = f.cleared()
        assertNull(c.keywordQuery)
        assertEquals(false, c.allMonths)
        assertEquals(0, c.activeCount())
        assertEquals(f.revision + 1, c.revision)
    }
}
