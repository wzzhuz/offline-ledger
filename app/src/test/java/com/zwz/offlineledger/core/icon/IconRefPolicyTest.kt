package com.zwz.offlineledger.core.icon

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 第 153 批：共享引用下的删除判定（唯一会丢数据的路径，MUST 纯 JVM 可测）。 */
class IconRefPolicyTest {

    @Test
    fun noRefAllowsDelete() {
        assertTrue(IconRefPolicy.shouldDelete("custom:u1", emptyList()))
        assertTrue(IconRefPolicy.shouldDelete(
            "custom:u1", listOf(null, "preset:icbc", "custom:u2")
        ))
    }

    @Test
    fun oneOrMoreRefsBlockDelete() {
        assertFalse(IconRefPolicy.shouldDelete("custom:u1", listOf("custom:u1")))
        assertFalse(IconRefPolicy.shouldDelete(
            "custom:u1", listOf("custom:u1", "custom:u1", null)
        ))
        assertTrue(IconRefPolicy.isReferenced("custom:u1", listOf("custom:u1", null)))
    }

    @Test
    fun presetIsNeverDeleted() {
        assertFalse(IconRefPolicy.shouldDelete("preset:icbc", emptyList()))
        assertFalse(IconRefPolicy.shouldDelete("unknown", emptyList()))
        assertFalse(IconRefPolicy.shouldDelete("", emptyList()))
    }

    /** 归档账户仍在 all() 里；取消归档后图标 MUST 不空白。 */
    @Test
    fun archivedAccountStillCountsAsReference() {
        val refs = listOf("custom:u1", null, "preset:icbc")
        assertFalse(IconRefPolicy.shouldDelete("custom:u1", refs))
    }

    /** 同一编辑会话里换走又换回：DB 里自己还在用，MUST NOT 误删。 */
    @Test
    fun swappedBackStillReferenced() {
        val refs = listOf("custom:u1")
        assertFalse(IconRefPolicy.shouldDelete("custom:u1", refs))
    }
}
