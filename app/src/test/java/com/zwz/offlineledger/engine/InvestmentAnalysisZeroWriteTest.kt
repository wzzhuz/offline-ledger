package com.zwz.offlineledger.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 第 199 批：分析层「主账本零写入」的编译级断言。
 * 引擎 MUST 是纯 JVM（无 suspend、无 androidx.room 依赖），结果只含数据类。
 */
class InvestmentAnalysisZeroWriteTest {

    @Test fun engineHasNoSuspendOrRoomDependency() {
        val classes = listOf(
            InvestmentAnalysisEngine::class.java,
            InvestmentAnnualized::class.java
        )
        classes.forEach { c ->
            c.declaredMethods.forEach { m ->
                assertFalse("引擎方法 MUST NOT 是 suspend：" + m.name,
                    m.genericReturnType.typeName.contains("kotlin.coroutines"))
                m.parameterTypes.forEach { p ->
                    assertFalse("引擎参数 MUST NOT 依赖 Room：" + p.name,
                        p.name.startsWith("androidx.room") || p.name.startsWith("android.content"))
                }
            }
        }
    }

    @Test fun resultsArePureData() {
        // 用「股票累计盈亏 = 打结点收益」的一致场景，避免超阈值归因干扰断言。
        val closed = SecurityRow(1L, 9L, "股票", 0L, 900L, 10000000L, 10800000L,
            0L, null, null)
        val c = InvestmentAnalysisEngine.crossCheck(
            KnotPointRow(1L, 9L, 1000L, 10800000L), 10000000L, listOf(closed)
        )
        // 只读派生：结果类不含任何 DAO / withTransaction 句柄
        val names = CrossCheck::class.java.declaredFields.map { it.type.name }
        assertTrue(names.none { it.startsWith("androidx.room") })
        assertTrue(c.reasons.isEmpty())
    }
}
