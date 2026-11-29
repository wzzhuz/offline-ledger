package com.zwz.offlineledger.core.intake

/**
 * 第 97 批：按交易对方从历史推断分类，以及「不规范片段 → 标准全称」的归一。
 *
 * 设计要点（写进 design，避免以后又走回别名规则表）：
 * - 标准名 = 分享自动记账原文里的收款方全称；片段 = Firefly 时期手输的部分字符。
 * - 推断键是**运行时计算**，不把规范名当持久化主键；改规则不刷历史。
 * - 不建「对方→分类」映射表，历史 records 本身就是映射，改一笔下笔自愈。
 * - 纯 Kotlin、零 Android 依赖，可直接 JVM 单测。
 */
object CategoryInference {

    data class HistoryRow(
        val categoryId: Long?,
        val rootCategoryId: Long?,
        val counterparty: String,
    )

    data class CategoryRef(
        val id: Long,
        val parentId: Long?,
        val level: Int,
        val type: String,
        val archived: Boolean,
    )

    data class Pick(val categoryId: Long, val rootCategoryId: Long)

    /** 单字不给一键补全；两字靠「唯一命中」保护（「南京」多命中即不猜）。 */
    const val MIN_FRAGMENT_CHARS = 2

    /**
     * 返回可用于查历史的名称集合：原样 + 唯一命中的标准全称。
     * 多命中时**不**自动归一名（返回集合里只有原样），交由人确认，绝不猜。
     */
    fun resolveKeys(raw: String, standards: Collection<String>): List<String> {
        val t = raw.trim()
        val keys = linkedSetOf<String>()
        if (t.isBlank()) return emptyList()
        keys += t
        if (t.length >= MIN_FRAGMENT_CHARS) {
            val hits = standards.filter { it != t && it.contains(t) }
            if (hits.size == 1) keys += hits[0]
        }
        return keys.toList()
    }

    /** 唯一命中的标准全称；无命中 / 多命中返回 null（待确认，不自动补全）。 */
    fun completionTarget(raw: String, standards: Collection<String>): String? {
        val keys = resolveKeys(raw, standards)
        return keys.getOrNull(1)
    }

    /** 列出所有「是某标准名真子串」的片段及命中；多命中仍列出来由人指定。 */
    fun fragmentCandidates(
        allNames: Collection<String>,
        standards: Collection<String>,
    ): List<Pair<String, List<String>>> = allNames
        .map { it.trim() }
        .filter { it.length >= MIN_FRAGMENT_CHARS && it !in standards }
        .distinct()
        .mapNotNull { frag ->
            val hits = standards.filter { it != frag && it.contains(frag) }
            if (hits.isEmpty()) null else frag to hits
        }

    /**
     * 最近一笔优先 + 顺延护栏：rows MUST 已按时间倒序。
     * 分类已归档 / 停用 / 收支类型不符 → 顺延下一笔；全不合法则留空。
     * 命中二级时同时返回父一级，供快捷栏展开态使用。
     */
    fun pick(
        rows: List<HistoryRow>,
        type: String,
        categories: List<CategoryRef>,
    ): Pick? {
        val byId = categories.associateBy { it.id }
        for (r in rows) {
            val id = r.categoryId ?: continue
            val c = byId[id] ?: continue
            if (c.archived || c.type != type) continue
            val root = c.parentId ?: c.id
            val rootRef = byId[root] ?: continue
            if (rootRef.archived || rootRef.type != type) continue
            return Pick(id, root)
        }
        return null
    }
}
