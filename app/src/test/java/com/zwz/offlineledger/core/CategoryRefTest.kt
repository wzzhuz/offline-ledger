package com.zwz.offlineledger.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 第 167 批：DAO 投影的 0 必须在边界一次性还原成领域真相 null。 */
class CategoryRefTest {

    @Test
    fun `room null projection is normalized back to null`() {
        assertNull(CategoryRef.fromRowId(0L))
    }

    @Test
    fun `real category ids pass through unchanged`() {
        assertEquals(1L, CategoryRef.fromRowId(1L))
        assertEquals(99L, CategoryRef.fromRowId(99L))
        assertEquals(Long.MAX_VALUE, CategoryRef.fromRowId(Long.MAX_VALUE))
    }
}
