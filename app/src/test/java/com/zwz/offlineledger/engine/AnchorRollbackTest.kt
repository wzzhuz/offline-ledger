package com.zwz.offlineledger.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnchorRollbackTest {

    @Test
    fun `全新库测试记录撤销后锚点被清空`() {
        // 测试前从未核对过 → 快照两个 null，但 hasSnapshot=true
        val r = AnchorRollback.onRevoke(AnchorRollback.Snapshot(true, null, null))
        assertTrue(r.shouldRestore)
        assertNull(r.at)
        assertNull(r.balanceCents)
    }

    @Test
    fun `撤销精确回到本次校准前的锚点`() {
        val r = AnchorRollback.onRevoke(AnchorRollback.Snapshot(true, 1_700_000_000_000L, 12345L))
        assertTrue(r.shouldRestore)
        assertEquals(1_700_000_000_000L, r.at)
        assertEquals(12345L, r.balanceCents)
    }

    @Test
    fun `老数据无快照时不动锚点`() {
        val r = AnchorRollback.onRevoke(AnchorRollback.Snapshot(false, null, null))
        assertFalse(r.shouldRestore)
        assertNull(r.at)
        assertNull(r.balanceCents)
    }

    @Test
    fun `彻底删除已撤销行不再改锚点`() {
        val r = AnchorRollback.onDelete()
        assertFalse(r.shouldRestore)
        assertNull(r.at)
    }

    @Test
    fun `两条校准逆序撤销各自回到自己的前一状态`() {
        // A 先（校准前无锚点），B 后（校准前 = A 推进后的锚点）
        val a = AnchorRollback.Snapshot(true, null, null)
        val b = AnchorRollback.Snapshot(true, 1_700_000_100_000L, 1500L)
        val rb = AnchorRollback.onRevoke(b)
        assertEquals(1_700_000_100_000L, rb.at)
        val ra = AnchorRollback.onRevoke(a)
        assertTrue(ra.shouldRestore)
        assertNull(ra.at)
    }
}
