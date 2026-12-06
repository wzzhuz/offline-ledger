package com.zwz.offlineledger.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 第 158 批：权益优先、最后一笔混合、不透支、整数分零误差。 */
class WalletOffsetMathTest {

    @Test
    fun fullWalletOffsetWritesOneRecord() {
        val s = WalletOffsetMath.split(100_000L, 20_000L)!!
        assertEquals(20_000L, s.walletCents)
        assertEquals(0L, s.actualCents)
        assertFalse(s.needsTwoRecords)
    }

    @Test
    fun lastPurchaseSplitsTwoRecords() {
        val s = WalletOffsetMath.split(3_000L, 20_000L)!!
        assertEquals(3_000L, s.walletCents)
        assertEquals(17_000L, s.actualCents)
        assertTrue(s.needsTwoRecords)
        assertEquals(20_000L, s.walletCents + s.actualCents)
    }

    @Test
    fun neverOverdrawsWallet() {
        val s = WalletOffsetMath.split(-5_000L, 20_000L)
        assertNull(s)
        assertNull(WalletOffsetMath.split(0L, 20_000L))
    }

    @Test
    fun rejectsNonPositiveOriginal() {
        assertNull(WalletOffsetMath.split(100_000L, 0L))
        assertNull(WalletOffsetMath.split(100_000L, -1L))
    }

    @Test
    fun integerCentsHasNoRounding() {
        val s = WalletOffsetMath.split(5L, 18L)!!
        assertEquals(5L, s.walletCents)
        assertEquals(13L, s.actualCents)
        assertEquals(18L, s.walletCents + s.actualCents)
    }
}
