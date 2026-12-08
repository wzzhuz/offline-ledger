package com.zwz.offlineledger.ui.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 第 167 批：下钻目标显式三态，MUST NOT 用 nullable id 兼任「未打开」。 */
class DrillTargetTest {

    @Test
    fun `none is closed while uncategorized is open`() {
        assertFalse(DrillTarget.None.isOpen)
        assertTrue(DrillTarget.Uncategorized.isOpen)
        assertTrue(DrillTarget.Category(7L).isOpen)
    }

    @Test
    fun `none and uncategorized are distinct states`() {
        assertNotEquals(DrillTarget.None, DrillTarget.Uncategorized)
        assertNotEquals(DrillTarget.None as DrillTarget, DrillTarget.Category(0L))
    }

    @Test
    fun `category keeps its id`() {
        assertEquals(7L, (DrillTarget.Category(7L) as DrillTarget.Category).id)
    }
}
