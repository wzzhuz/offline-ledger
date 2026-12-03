package com.zwz.offlineledger.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 第 128 批：来源字段四种组合的纯 JVM 契约。 */
class RecordSourceRulesTest {

    @Test
    fun bothBlankBecomesNullPair() {
        val n = RecordSourceRules.normalize("  ", "").getOrThrow()
        assertNull(n.importSource)
        assertNull(n.sourceId)
    }

    @Test
    fun bothFilledKeepsTrimmedValues() {
        val n = RecordSourceRules.normalize("  alipay  ", " 202612031234 ").getOrThrow()
        assertEquals("alipay", n.importSource)
        assertEquals("202612031234", n.sourceId)
    }

    @Test
    fun sourceOnlyIsRejected() {
        val r = RecordSourceRules.normalize("wechat", "")
        assertTrue(r.isFailure)
        assertEquals("来源与交易编号请同时填写或同时留空", r.exceptionOrNull()!!.message)
    }

    @Test
    fun idOnlyIsRejected() {
        val r = RecordSourceRules.normalize("", "202612031234")
        assertTrue(r.isFailure)
    }

    @Test
    fun customSourceIsAllowed() {
        val n = RecordSourceRules.normalize("京东", "JD-20261203-9").getOrThrow()
        assertEquals("京东", n.importSource)
        assertEquals("JD-20261203-9", n.sourceId)
    }
}
