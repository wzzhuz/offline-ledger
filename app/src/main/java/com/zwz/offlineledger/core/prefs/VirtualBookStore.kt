package com.zwz.offlineledger.core.prefs

import android.content.Context

/**
 * 第 91 批：虚拟账本定义与开关走 SharedPreferences，和 accountPickerLayout 同口径。
 *
 * 不进 Room / 不触发 Migration。
 * 第 134 批翻转第 91 批结论：定义与 excludeByDefault **随加密备份往返**
 * （BackupVirtualBooks，直接携带 VirtualBookCodec 原始串），换机不再需要按原名重建。
 * 流水上的「台账:」标签仍随备份往返；v12 及更早备份缺该键时不改本机现状。
 */
class VirtualBookStore(context: Context) {

    private val sp = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun all(): List<VirtualBook> =
        VirtualBookCodec.normalize(VirtualBookCodec.decode(sp.getString(KEY_BOOKS, null).orEmpty()))

    fun active(): List<VirtualBook> = all().filter { !it.archived }

    fun byId(id: String): VirtualBook? = all().firstOrNull { it.id == id }

    fun save(list: List<VirtualBook>) {
        sp.edit().putString(KEY_BOOKS, VirtualBookCodec.encode(VirtualBookCodec.normalize(list))).apply()
    }

    /** 第 94 批：新建时 MUST 带场景模板；缺省按礼金模板，兼容旧调用。 */
    fun add(name: String, template: VirtualBookTemplate = VirtualBookTemplate.GIFT): VirtualBook? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        val current = all().toMutableList()
        if (current.any { it.name == trimmed }) return null
        val book = VirtualBook(
            id = VirtualBookCodec.newId(),
            name = trimmed,
            tagName = VirtualBookCodec.tagFor(trimmed),
            sortOrder = current.size,
            template = template.id
        )
        current += book
        save(current)
        return book
    }

    /**
     * 第 95 批：只删**视图定义**，MUST NOT 动流水。
     * 流水仍带 `台账:<name>` 标签躺在 records 表，主账本明细照常可见；
     * 在设置页新建同名视图即可重新聚合回来（tagFor(name) 由名字派生，稳定）。
     * 删除确认弹窗 MUST 把这两句写清楚，避免误以为「删了=钱没了」。
     */
    fun remove(id: String) {
        save(all().filterNot { it.id == id })
    }

    fun rename(id: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        save(all().map { if (it.id == id) it.copy(name = trimmed) else it })
    }

    fun setArchived(id: String, archived: Boolean) {
        save(all().map { if (it.id == id) it.copy(archived = archived) else it })
    }

    /** 第 94 批：改场景模板；切到礼金时清掉自定义默认分类，避免两套口径并存。 */
    fun setTemplate(id: String, template: VirtualBookTemplate) {
        save(all().map {
            if (it.id != id) it else it.copy(
                template = template.id,
                defaultCategoryId = if (template == VirtualBookTemplate.GIFT) null
                else it.defaultCategoryId
            )
        })
    }

    /** 第 94 批：专项支出 / 自定义模板的默认分类，设一次后每笔自动预填。 */
    fun setDefaultCategory(id: String, categoryId: Long?) {
        save(all().map { if (it.id == id) it.copy(defaultCategoryId = categoryId) else it })
    }

    fun move(id: String, delta: Int) {
        val list = all().toMutableList()
        val i = list.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j < 0 || j >= list.size) return
        val tmp = list[i]
        list[i] = list[j]
        list[j] = tmp
        save(list)
    }

    /**
     * 台账录入默认勾「不计入收支」，主账本月度收入/支出因此零污染。
     * 关掉时设置页会提示「会让月度收入虚高」，由使用者自行承担口径。
     */
    var excludeByDefault: Boolean
        get() = sp.getBoolean(KEY_EXCLUDE_BY_DEFAULT, true)
        set(value) = sp.edit().putBoolean(KEY_EXCLUDE_BY_DEFAULT, value).apply()

    /** 台账标签统一前缀，供台账视图聚合与静态断言共用（第 93 批起不再用于明细排除）。 */
    val tagPrefix: String get() = VirtualBookCodec.TAG_PREFIX

    private companion object {
        const val PREFS_NAME = "virtual_books"
        const val KEY_BOOKS = "books"
        const val KEY_EXCLUDE_BY_DEFAULT = "exclude_by_default"
    }
}
