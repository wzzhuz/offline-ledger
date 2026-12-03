package com.zwz.offlineledger.core

/**
 * 第 128 批：记录来源字段的**唯一**归一化出口。
 *
 * `records(importSource, sourceId)` 是数据库级复合唯一索引。
 * 手工开放这两个字段后，MUST NOT 允许「半个复合键」静默入库：
 * 它既不能稳定去重，详情页也会显示得含糊。
 *
 * 纯 JVM、零依赖，供单测直接覆盖四种组合；ViewModel 与静态脚本共用同一份口径。
 */
object RecordSourceRules {

    data class Normalized(
        val importSource: String?,
        val sourceId: String?,
    )

    fun normalize(source: String, id: String): Result<Normalized> {
        val s = source.trim()
        val i = id.trim()
        return when {
            s.isEmpty() && i.isEmpty() -> Result.success(Normalized(null, null))
            s.isEmpty() || i.isEmpty() -> Result.failure(
                IllegalArgumentException("来源与交易编号请同时填写或同时留空")
            )
            else -> Result.success(Normalized(s, i))
        }
    }
}
