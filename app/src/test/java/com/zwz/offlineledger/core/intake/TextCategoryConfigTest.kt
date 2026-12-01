package com.zwz.offlineledger.core.intake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 第 107 批：「文本分类」结构化配置层的纯 JVM 契约。
 * 重点锁三件事：编解码往返、旧手写 patch 一次性迁移、默认基线被删时不复活。
 */
class TextCategoryConfigTest {

    @Test
    fun defaultsAreTheTwoBuiltInParkingRules() {
        val d = TextCategoryConfig.defaults()
        assertEquals(2, d.size)
        assertEquals("养车 > 停车", d.first { it.key == "停车" }.path)
        assertEquals("养车 > 停车", d.first { it.key == "车牌号" }.path)
        assertTrue(TextCategoryConfig.isDefaultKey("停车"))
        assertFalse(TextCategoryConfig.isDefaultKey("停车场"))
    }

    @Test
    fun encodeDecodeRoundTripAndDirtyRows() {
        val list = listOf(
            TextCategoryEntry("停车场", "养车 > 停车"),
            TextCategoryEntry("苏A777XG", "交通 > 打车"),
            TextCategoryEntry("停车", TextCategoryConfig.DISABLED)
        )
        val decoded = TextCategoryConfig.decode(TextCategoryConfig.encode(list))
        assertEquals(list, decoded)
        // 脏行 / 重复 key / 空行 MUST 被丢弃而不是抛异常
        val dirty = TextCategoryConfig.encode(list) +
            "\u0001bad-row-without-field\u0001停车场\u0002购物\u0001\u0001"
        assertEquals(list, TextCategoryConfig.decode(dirty))
        assertEquals(emptyList<TextCategoryEntry>(), TextCategoryConfig.decode(""))
    }

    @Test
    fun sanitizeKeyRejectsEqualsAndControlChars() {
        assertEquals("话费", TextCategoryConfig.sanitizeKey("  话费  "))
        assertEquals("话费充值", TextCategoryConfig.sanitizeKey("话费=充值"))
        assertNull(TextCategoryConfig.sanitizeKey("   "))
        assertNull(TextCategoryConfig.sanitizeKey("="))
    }

    /** 第 29 批显示名用 " / "，resolveCategoryByPath 只认 ">"，MUST 拼成 "一级 > 二级"。 */
    @Test
    fun buildPathUsesGreaterThanNotSlash() {
        assertEquals("养车 > 停车", TextCategoryConfig.buildPath("养车", "停车"))
        assertEquals("日常", TextCategoryConfig.buildPath(null, "日常"))
        assertFalse(TextCategoryConfig.buildPath("养车", "停车").contains(" / "))
    }

    @Test
    fun toPatchLinesAreParsedByRulesAndOverrideDefaults() {
        val list = listOf(
            TextCategoryEntry("停车场", "交通 > 停车费"),
            TextCategoryEntry("停车", TextCategoryConfig.DISABLED)
        )
        val lines = TextCategoryConfig.toPatchLines(list)
        assertTrue(lines.contains("文本分类 停车场 = 交通 > 停车费"))
        // 结构化行追加在手写 patch 之后 → 同名 key 由列表优先
        val result = TextIntakeRules.withPatch("# 旧注释\n" + lines)
        assertEquals(emptyList<String>(), result.invalidLines)
        assertEquals("交通 > 停车费", result.rules.textCategoryRules["停车场"])
        assertEquals(TextCategoryConfig.DISABLED, result.rules.textCategoryRules["停车"])
    }

    @Test
    fun migrateFromPatchStripsOnlyTextCategoryLines() {
        val patch = listOf(
            "状态词 += 付款完成",
            "文本分类 停车场 = 养车 > 停车",
            "# 这是一行注释",
            "分类 文化休闲 = 学习娱乐",
            "文本分类 车牌号 = 留空"
        ).joinToString("\n")
        val (entries, cleaned) = TextCategoryConfig.migrateFromPatch(patch)
        assertEquals(2, entries.size)
        assertEquals("养车 > 停车", entries.first { it.key == "停车场" }.path)
        assertEquals(TextCategoryConfig.DISABLED, entries.first { it.key == "车牌号" }.path)
        assertTrue(cleaned.contains("状态词 += 付款完成"))
        assertTrue(cleaned.contains("# 这是一行注释"))
        assertTrue(cleaned.contains("分类 文化休闲 = 学习娱乐"))
        assertFalse(cleaned.contains("文本分类"))
        // 剥离后的 patch MUST 仍是合法覆盖层
        assertEquals(emptyList<String>(), TextIntakeRules.withPatch(cleaned).invalidLines)
    }

    @Test
    fun removingDefaultKeyKeepsDisabledRowSoItCannotResurrect() {
        val start = TextCategoryConfig.defaults()
        val afterDelete = TextCategoryConfig.removeOrDisable(start, "停车")
        assertEquals(2, afterDelete.size)
        assertTrue(TextCategoryConfig.isDisabled(afterDelete.first { it.key == "停车" }))
        // 这一行写回覆盖层后，默认基线里的「停车」MUST 被软禁用盖住
        val result = TextIntakeRules.withPatch(TextCategoryConfig.toPatchLines(afterDelete))
        assertEquals(TextCategoryConfig.DISABLED, result.rules.textCategoryRules["停车"])
        // 非默认 key 是真正移除
        val withCustom = TextCategoryConfig.upsert(start, "话费", "日常")
        assertFalse(TextCategoryConfig.removeOrDisable(withCustom, "话费").any { it.key == "话费" })
    }

    @Test
    fun restoreAndReplaceKey() {
        val disabled = TextCategoryConfig.removeOrDisable(TextCategoryConfig.defaults(), "停车")
        val restored = TextCategoryConfig.restore(disabled, "停车")
        assertEquals("养车 > 停车", restored.first { it.key == "停车" }.path)
        // 改 key：旧默认 key 必须留下「= 留空」，否则代码默认会复活
        val changed = TextCategoryConfig.replaceKey(restored, "停车", "停车场", "交通 > 停车费")
        assertTrue(TextCategoryConfig.isDisabled(changed.first { it.key == "停车" }))
        assertEquals("交通 > 停车费", changed.first { it.key == "停车场" }.path)
    }
}
