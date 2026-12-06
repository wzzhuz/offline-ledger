package com.zwz.offlineledger.ocr

import com.zwz.offlineledger.core.ocr.OcrEngineProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 第 156 批：封存切换点的纯 JVM 契约（不触碰 Android Context）。 */
class OcrEngineProviderTest {

    @Test
    fun implClassNameIsStable() {
        assertEquals(
            "com.zwz.offlineledger.core.ocr.PpOcrV6TinyEngine",
            OcrEngineProvider.IMPL_CLASS,
        )
    }

    @Test
    fun sealedMessageIsReadable() {
        assertTrue(OcrEngineProvider.SEALED_MESSAGE.contains("已封存"))
        assertTrue(OcrEngineProvider.SEALED_MESSAGE.contains("文本分享"))
    }
}
