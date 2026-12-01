package com.zwz.offlineledger.core.intake

/**
 * 第 107 批：「文本分类」规则的结构化配置层。
 *
 * 此前第五种指令只能把 `文本分类 停车场 = 养车 > 停车` 手写进规则增补框，
 * 而语法只藏在复制出去的 RULE_PROMPT 里，用户站在页面上根本找不到入口。
 * 本模块把这张映射表变成可点「+」增删的列表，单独存 LedgerPrefs，
 * 再生成同样格式的行追加到覆盖层末尾——**不碰 `TextIntakeRules.withPatch`**，
 * 金额正则 / 主金额锚点 / 算术校验 / 落库门槛全部零改动。
 *
 * 纯 JVM、无 Android / Room 依赖，便于单测锁死编解码与迁移。
 */
data class TextCategoryEntry(
    val key: String,
    /** 「一级」或「一级 > 二级」；等于 DISABLED 时表示软禁用（同名覆盖默认基线）。 */
    val path: String
)

object TextCategoryConfig {

    const val DISABLED = "留空"

    private const val ROW = '\u0001'
    private const val FIELD = '\u0002'

    /** 默认两条来自代码基线，首次进入时作为列表种子。 */
    fun defaults(): List<TextCategoryEntry> =
        TextIntakeRules.DEFAULT.textCategoryRules.map { (k, v) -> TextCategoryEntry(k, v) }

    fun isDefaultKey(key: String): Boolean =
        TextIntakeRules.DEFAULT.textCategoryRules.containsKey(key)

    fun isDisabled(entry: TextCategoryEntry): Boolean = entry.path == DISABLED

    /** key 里不许出现 `=` / 换行 / 控制符，否则生成的手写行会被引擎判为非法。 */
    fun sanitizeKey(raw: String): String? {
        val k = raw.trim()
            .replace("=", "")
            .replace(ROW.toString(), "")
            .replace(FIELD.toString(), "")
            .filter { it != '\n' && it != '\r' && it.code >= 32 }
            .trim()
        return k.takeIf { it.isNotEmpty() }
    }

    /** 「一级 / 二级」显示名 MUST NOT 直接当路径：resolveCategoryByPath 只认 `>`。 */
    fun buildPath(rootName: String?, leafName: String): String =
        if (rootName.isNullOrBlank()) leafName else rootName + " > " + leafName

    fun encode(list: List<TextCategoryEntry>): String = list
        .mapNotNull { e ->
            val k = sanitizeKey(e.key) ?: return@mapNotNull null
            val p = e.path.trim()
                .replace(ROW.toString(), "")
                .replace(FIELD.toString(), "")
                .replace("\n", " ")
            if (p.isEmpty()) null else k + FIELD + p
        }
        .joinToString(ROW.toString())

    fun decode(raw: String): List<TextCategoryEntry> {
        if (raw.isBlank()) return emptyList()
        val out = mutableListOf<TextCategoryEntry>()
        raw.split(ROW).forEach { row ->
            if (row.isBlank()) return@forEach
            val parts = row.split(FIELD)
            if (parts.size != 2) return@forEach
            val k = sanitizeKey(parts[0]) ?: return@forEach
            val p = parts[1].trim()
            if (p.isEmpty() || out.any { it.key == k }) return@forEach
            out += TextCategoryEntry(k, p)
        }
        return out
    }

    /** 列表 → 覆盖层行。结构化行追加在手写 patch 之后，同名 key 由结构化优先。 */
    fun toPatchLines(list: List<TextCategoryEntry>): String = list.joinToString("\n") { e ->
        "文本分类 " + e.key + " = " + e.path
    }

    /**
     * 一次性迁移：把旧手写 patch 里的「文本分类」行收进结构化列表并从 patch 剥离。
     * MUST NOT 动其余四种指令、注释与空行。
     */
    fun migrateFromPatch(patch: String): Pair<List<TextCategoryEntry>, String> {
        val entries = mutableListOf<TextCategoryEntry>()
        val kept = mutableListOf<String>()
        patch.lines().forEach { line ->
            val m = Regex("^\\s*文本分类\\s+(.+?)\\s*=\\s*(.+?)\\s*$").matchEntire(line)
            if (m != null) {
                val k = sanitizeKey(m.groupValues[1])
                val p = m.groupValues[2].trim()
                if (k != null && p.isNotEmpty() && entries.none { it.key == k }) {
                    entries += TextCategoryEntry(k, p)
                }
            } else {
                kept += line
            }
        }
        return entries to kept.joinToString("\n")
    }

    /** 新增或同名覆盖；保持原有顺序。 */
    fun upsert(list: List<TextCategoryEntry>, key: String, path: String): List<TextCategoryEntry> {
        val out = list.toMutableList()
        val idx = out.indexOfFirst { it.key == key }
        val e = TextCategoryEntry(key, path)
        if (idx >= 0) out[idx] = e else out.add(e)
        return out
    }

    /**
     * 改 key：旧 key 若是默认基线里的，MUST 留一条「= 留空」软禁用，
     * 否则直接删掉会让代码里的默认规则复活，用户以为删除生效其实没有。
     */
    fun replaceKey(
        list: List<TextCategoryEntry>,
        oldKey: String,
        newKey: String,
        path: String
    ): List<TextCategoryEntry> {
        val out = list.toMutableList()
        val idx = out.indexOfFirst { it.key == oldKey }
        if (idx < 0) return upsert(list, newKey, path)
        if (oldKey == newKey) {
            out[idx] = TextCategoryEntry(newKey, path)
            return out
        }
        if (isDefaultKey(oldKey)) out[idx] = TextCategoryEntry(oldKey, DISABLED)
        else out.removeAt(idx)
        val existing = out.indexOfFirst { it.key == newKey }
        if (existing >= 0) out[existing] = TextCategoryEntry(newKey, path)
        else out.add(TextCategoryEntry(newKey, path))
        return out
    }

    /** 删除：默认 key 转软禁用，其余真移除。 */
    fun removeOrDisable(list: List<TextCategoryEntry>, key: String): List<TextCategoryEntry> {
        val out = list.toMutableList()
        val idx = out.indexOfFirst { it.key == key }
        if (idx < 0) return list
        if (isDefaultKey(key)) out[idx] = TextCategoryEntry(key, DISABLED)
        else out.removeAt(idx)
        return out
    }

    /** 恢复已禁用项：默认 key 回到原目标，其余直接清掉。 */
    fun restore(list: List<TextCategoryEntry>, key: String): List<TextCategoryEntry> {
        val default = TextIntakeRules.DEFAULT.textCategoryRules[key]
        if (default != null) return upsert(list, key, default)
        return list.filterNot { it.key == key }
    }
}
