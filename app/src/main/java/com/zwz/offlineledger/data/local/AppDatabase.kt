package com.zwz.offlineledger.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.zwz.offlineledger.data.local.dao.AccountDao
import com.zwz.offlineledger.data.local.dao.TagDao
import com.zwz.offlineledger.data.local.dao.BalanceAdjustmentDao
import com.zwz.offlineledger.data.local.dao.BudgetDao
import com.zwz.offlineledger.data.local.dao.CategoryDao
import com.zwz.offlineledger.data.local.dao.CounterpartyAliasDao
import com.zwz.offlineledger.data.local.dao.RecordDao
import com.zwz.offlineledger.data.local.dao.RecordLinkDao
import com.zwz.offlineledger.data.local.dao.RuleDao
import com.zwz.offlineledger.data.local.dao.RecurringRuleDao
import com.zwz.offlineledger.data.local.dao.TemplateDao
import com.zwz.offlineledger.data.local.dao.TrashDao
import com.zwz.offlineledger.data.local.dao.VirtualBookDao
import com.zwz.offlineledger.data.local.entity.AccountEntity
import com.zwz.offlineledger.data.local.entity.BalanceAdjustmentEntity
import com.zwz.offlineledger.data.local.entity.BudgetEntity
import com.zwz.offlineledger.data.local.entity.CategoryEntity
import com.zwz.offlineledger.data.local.entity.CounterpartyAliasEntity
import com.zwz.offlineledger.data.local.entity.RecordTagCrossRef
import com.zwz.offlineledger.data.local.entity.TagEntity
import com.zwz.offlineledger.data.local.entity.RecordEntity
import com.zwz.offlineledger.data.local.entity.RecordLinkGroupEntity
import com.zwz.offlineledger.data.local.entity.RecordLinkMemberEntity
import com.zwz.offlineledger.data.local.entity.InvestmentKnotPointEntity
import com.zwz.offlineledger.data.local.entity.SecurityAnalysisEntity
import com.zwz.offlineledger.data.local.dao.InvestmentAnalysisDao
import com.zwz.offlineledger.data.local.entity.RuleEntity
import com.zwz.offlineledger.data.local.entity.RuleGroupEntity
import com.zwz.offlineledger.data.local.entity.RecordTemplateEntity
import com.zwz.offlineledger.data.local.entity.RecurringRuleEntity
import com.zwz.offlineledger.data.local.entity.TrashEntryEntity

/**
 * 第 132 批：version 升到 13（balance_adjustments 加 anchorBeforeAt /
 * anchorBeforeBalanceCents / hasAnchorSnapshot 三列）。使用者明确
 * 「不需要考虑升级，还是测试数据」：仍不注册 Migration、ALL 保持 emptyArray()，
 * 覆盖安装会开库失败 → MUST 卸载重装；卸载前先导出加密备份。
 * 备份 DTO CURRENT 同步升 12，MIN_SUPPORTED 仍 1，旧备份缺键按「无快照」兼容。
 *
 * 第 75 批：version 升到 8（新增 tags / record_tags，trash 加 tagNames）。
 * 仍不注册 Migration，Migrations.ALL 保持 emptyArray()，
 * 测试数据 MUST 卸载重装；装之前先导出。
 *
 * 第 67 批：version 升到 7（records / trash 增加 discountCents / feeCents）。
 * 仍不注册 Migration，Migrations.ALL 保持 emptyArray()，
 * 测试数据 MUST 卸载重装；装之前先导出。
 * 第 60 批：version 升到 6（accounts 增加 quickOrder / cardKind）。
 * 使用者明确「现在都是测试数据，不需要考虑升级迁移」：
 * 仍不注册 Migration，Migrations.ALL 保持 emptyArray()，
 * MigrationContractTest 的 ALL.isEmpty() 断言零改动。
 * 测试期 MUST 卸载重装、装之前先导出；升版本只为让 Room 明确拒绝旧库，
 * 避免 identity 校验在 TableInfo 不一致处隐晦崩溃。
 * 第 43 批：version 升到 5（records / trash 增加 description 独立列）。
 * 仍不注册 Migration，测试期 MUST 卸载重装、装之前先导出。
 * 第 36 批：version 升到 4（rule_groups / rule_definitions，零外键）。
 * 仍不注册 Migration，测试期 MUST 卸载重装、装之前先导出。
 * 第 30 批：version 升到 3（categories.enabled / accounts.cardLast4 /
 * counterparty_aliases）。仍不注册 Migration，测试期覆盖安装会开库失败，
 * MUST 卸载重装；装之前先导出。第 23 批：version 升到 2，
 * records / trash 增加 importSource + sourceId 与复合唯一索引。
 * 仍不注册 Migration（ALL 为空），因此**必须卸载重装**，覆盖安装会开库失败。
 * 卸载前 MUST 先导出 CSV 或加密备份带走历史数据；重装后用「导入账单」重建。
 * 三段迁移 SQL 常量保留在 Migrations.kt 供历史追溯与测试。
 * exportSchema = false：CI 无模拟器跑不了 MigrationTestHelper。
 */
@Database(
    entities = [
        AccountEntity::class,
        CategoryEntity::class,
        RecordEntity::class,
        BalanceAdjustmentEntity::class,
        TrashEntryEntity::class,
        RecordTemplateEntity::class,
        RecurringRuleEntity::class,
        BudgetEntity::class,
        CounterpartyAliasEntity::class,
        RuleGroupEntity::class,
        RuleEntity::class,
        TagEntity::class,
        RecordTagCrossRef::class,
        // 第 198 批：统一记录关联层两表；不注册会让 KSP 报 MissingType。
        RecordLinkGroupEntity::class,
        RecordLinkMemberEntity::class,
        // 第 199 批：投资分析层两张独立表，不入流水、不参与统计。
        InvestmentKnotPointEntity::class,
        SecurityAnalysisEntity::class
    ],
    // 第 82 批：accounts 增 iconRef 列 → version 9。
    // 第 113 批 1B：accounts 增账单周期 5 列 → version 10。使用者明确「当前还在
    // 测试阶段，接受删除重装」，沿用项目既定口径：仍不注册 Migration，
    // Migrations.ALL 保持空数组、MigrationContractTest 的 ALL.isEmpty() 零改动；
    // 覆盖安装 v0.2.91 会开库失败，MUST 卸载重装，装之前先导出加密备份。
    // 第 116 批 2A：accounts 增 billingCutoffHour 列 → version 11。仍按 1B 口径
    // 不注册 Migration，覆盖安装 v0.2.94 会开库失败，MUST 卸载重装并恢复备份。
    // 第 117 批 2A：accounts 增 billingCycleTimelineRaw 列 → version 12。
    // Migrations.ALL 仍空，覆盖安装 v0.2.95 会开库失败，MUST 卸载重装并恢复备份。
    // 第 149 批：records / trash 增本金回收 4 列 → version 14。仍按稳定版前口径
    // 不注册 Migration（ALL 仍为空），覆盖安装会开库失败，MUST 卸载重装、装前先导出。
    // 第 158 批：records / trash 增 paymentGroupId（权益钱包同笔支付组）→ version 15。
    // 第 163 批：records / trash 增 giftRecordId（返红包关联原支出）→ version 16。
    // 沿用稳定版前既定口径：Migrations.ALL 仍为空、
    // MigrationContractTest.ALL.isEmpty() 零改动；覆盖安装会开库失败，
    // MUST 卸载重装再导入加密备份，装前先导出（Release body MUST 写明）。
    // 第 198 批：统一记录关联层两表 + 主表删 5 个关联列 → version 21。
    // Migrations.ALL 仍空，覆盖安装 v0.2.176 会开库失败，MUST 卸载重装并恢复备份。
    // 第 199 批：投资分析层两表 → version 22。Migrations.ALL 仍空，
    // 覆盖安装 v0.2.177 会开库失败，MUST 卸载重装并恢复备份。
    version = 22,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun recordDao(): RecordDao
    /** 第 198 批：统一记录关联层唯一真相。 */
    abstract fun recordLinkDao(): RecordLinkDao
    /** 第 199 批：投资分析层唯一 DAO（两表 + 只读 netIn）。 */
    abstract fun investmentAnalysisDao(): InvestmentAnalysisDao
    abstract fun balanceAdjustmentDao(): BalanceAdjustmentDao
    abstract fun trashDao(): TrashDao
    abstract fun templateDao(): TemplateDao
    abstract fun recurringRuleDao(): RecurringRuleDao
    abstract fun budgetDao(): BudgetDao
    abstract fun counterpartyAliasDao(): CounterpartyAliasDao
    abstract fun ruleDao(): RuleDao
    abstract fun tagDao(): TagDao
    /** 第 91 批：虚拟台账只读聚合，不新增表、不升 version。 */
    abstract fun virtualBookDao(): VirtualBookDao

    companion object {
        const val DATABASE_NAME = "offline_ledger.db"
    }
}
