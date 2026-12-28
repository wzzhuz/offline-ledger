package com.zwz.offlineledger.core.record

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 第 200 批：备注 5000 / 描述 200 的截断、计数与到限口径（纯 JVM）。 */
class FreeTextLimitsTest {

    @Test
    fun noteBoundary4999_5000_5001() {
        val s = "详".repeat(5001)
        assertEquals(4999, FreeTextLimits.clamp(s.take(4999), FreeTextLimits.NOTE_MAX).length)
        assertEquals(5000, FreeTextLimits.clamp(s.take(5000), FreeTextLimits.NOTE_MAX).length)
        assertEquals(5000, FreeTextLimits.clamp(s, FreeTextLimits.NOTE_MAX).length)
        assertEquals("详".repeat(5000), FreeTextLimits.clamp(s, FreeTextLimits.NOTE_MAX))
    }

    @Test
    fun descriptionBoundary199_200_201() {
        val s = "结".repeat(201)
        assertEquals(199, FreeTextLimits.clamp(s.take(199), FreeTextLimits.DESCRIPTION_MAX).length)
        assertEquals(200, FreeTextLimits.clamp(s.take(200), FreeTextLimits.DESCRIPTION_MAX).length)
        assertEquals(200, FreeTextLimits.clamp(s, FreeTextLimits.DESCRIPTION_MAX).length)
    }

    @Test
    fun clampKeepsNewlinesAndOtherCharacters() {
        val s = "第一行\n第二行\t尾巴"
        assertEquals(s, FreeTextLimits.clamp(s, FreeTextLimits.NOTE_MAX))
        assertEquals(s, FreeTextLimits.clamp(s, FreeTextLimits.DESCRIPTION_MAX))
    }

    @Test
    fun counterAndAtLimitShareSameTruth() {
        assertEquals("4999/5000", FreeTextLimits.counter(4999, FreeTextLimits.NOTE_MAX))
        assertEquals("5000/5000", FreeTextLimits.counter(5000, FreeTextLimits.NOTE_MAX))
        assertEquals("200/200", FreeTextLimits.counter(200, FreeTextLimits.DESCRIPTION_MAX))
        assertFalse(FreeTextLimits.atLimit(4999, FreeTextLimits.NOTE_MAX))
        assertTrue(FreeTextLimits.atLimit(5000, FreeTextLimits.NOTE_MAX))
        assertTrue(FreeTextLimits.atLimit(5001, FreeTextLimits.NOTE_MAX))
        assertFalse(FreeTextLimits.atLimit(199, FreeTextLimits.DESCRIPTION_MAX))
        assertTrue(FreeTextLimits.atLimit(200, FreeTextLimits.DESCRIPTION_MAX))
    }

    @Test
    fun lengthIsUtf16Units() {
        assertEquals(1, "中".length)
        assertEquals(1, "A".length)
        assertEquals(2, "😀".length)
        assertEquals("A😀", FreeTextLimits.clamp("A😀", 3))
        assertEquals("中A", FreeTextLimits.clamp("中A😀", 2))
    }

    @Test
    fun noteAndDescriptionLimitsAreLayered() {
        assertEquals(5000, FreeTextLimits.NOTE_MAX)
        assertEquals(200, FreeTextLimits.DESCRIPTION_MAX)
        assertTrue(FreeTextLimits.NOTE_MAX > FreeTextLimits.DESCRIPTION_MAX * 20)
    }
}
