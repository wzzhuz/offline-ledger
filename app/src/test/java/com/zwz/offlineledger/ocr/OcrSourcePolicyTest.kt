package com.zwz.offlineledger.ocr

import com.zwz.offlineledger.core.ocr.OcrSourcePolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrSourcePolicyTest {

    @Test
    fun ocrSourceNeverAutoCommits() {
        assertFalse(OcrSourcePolicy.mayAutoCommit("ocr", true, false, false, false, true))
        assertFalse(OcrSourcePolicy.mayAutoCommit("send", true, false, false, false, true))
        assertFalse(OcrSourcePolicy.mayAutoCommit("ocr", false, false, false, false, true))
    }

    @Test
    fun textSourceStillAutoCommits() {
        assertTrue(OcrSourcePolicy.mayAutoCommit("send", false, false, false, false, true))
        assertTrue(OcrSourcePolicy.mayAutoCommit("process_text", false, false, false, false, true))
    }

    @Test
    fun existingGuardsStillApply() {
        assertFalse(OcrSourcePolicy.mayAutoCommit("send", false, true, false, false, true))
        assertFalse(OcrSourcePolicy.mayAutoCommit("send", false, false, true, false, true))
        assertFalse(OcrSourcePolicy.mayAutoCommit("send", false, false, false, true, true))
        assertFalse(OcrSourcePolicy.mayAutoCommit("send", false, false, false, false, false))
    }

    @Test
    fun friendlyErrorIsReadable() {
        assertTrue(OcrSourcePolicy.friendlyError(IllegalStateException("boom")).contains("手填"))
        assertTrue(OcrSourcePolicy.friendlyError(IllegalStateException("")).contains("本地识别未完成"))
        val linker = "dlopen failed: library \"libc++_shared.so\" not found"
        assertTrue(OcrSourcePolicy.friendlyError(IllegalStateException("加载 opencv_java4 失败：" + linker))
            .contains(linker))
    }
}
