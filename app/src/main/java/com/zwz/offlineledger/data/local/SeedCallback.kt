package com.zwz.offlineledger.data.local

import android.content.Context
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 只在**全新库**创建时执行。第 30 批起清单优先读随包 JSON，
 * 读不到或解析失败才退回 SeedData 同构 fallback。
 *
 * 第 121 批：老库补种清单新增项的入口在
 * 「设置 → 记账配置 → 补充预制分类」（PresetCategorySync，按 id 只补缺失），
 * MUST NOT 在这里之外自动重种，以免复活使用者主动归档 / 停用 / 改名的分类。
 */
class SeedCallback(private val context: Context) : RoomDatabase.Callback() {
    /**
     * 第 150 批：v0.2.125 双录页把成本支出硬编码 `excludeFromStats = 1`，
     * 本批成本回归「记一笔原页面的普通支出」。这条幂等修复只作用于
     * **确实被返款 INCOME 关联过的**成本支出，MUST NOT 误伤使用者主动
     * 排除的其它流水；无匹配行时零变化，重复执行零变化。
     * 零改表（DB version 仍 14）→ 可直接覆盖安装，无需卸载重装。
     */
    override fun onOpen(db: SupportSQLiteDatabase) {
        db.execSQL(
            "UPDATE records SET excludeFromStats = 0 " +
                "WHERE type = 'EXPENSE' AND excludeFromStats = 1 " +
                // 第 198 批：成本关联已收编进统一关联表，主表零关联列。
                "AND id IN (SELECT m.recordId FROM record_link_members m " +
                "JOIN record_link_groups g ON g.id = m.groupId " +
                "WHERE g.kind = 'PRIZE_RETURN' AND m.role = 'ORIGINAL')"
        )
    }

    override fun onCreate(db: SupportSQLiteDatabase) {
        val json = runCatching {
            context.assets.open("default_categories.json").bufferedReader().use { it.readText() }
        }.getOrNull()
        val statements = if (json.isNullOrBlank()) {
            SeedData.allInsertStatements()
        } else {
            runCatching { SeedCatalog.insertStatements(json) }
                .getOrElse { SeedData.allInsertStatements() }
        }
        statements.forEach { db.execSQL(it) }
        // 第 75 批：预置标签只在 onCreate（全新库）种入。
        // 「家用」与清单 v4 的 categories 行「家用」同名，分属两表，互不冲突。
        // 使用者归档过的标签 MUST NOT 在下次启动被复活 —— onCreate 不重复执行即保证。
        listOf("给老婆", "家用", "旅行").forEachIndexed { i, name ->
            db.execSQL(
                "INSERT OR IGNORE INTO tags (name, sortOrder, isArchived, createdAt) " +
                    "VALUES ('" + name + "', " + (i + 1) + ", 0, 0)"
            )
        }
    }
}
