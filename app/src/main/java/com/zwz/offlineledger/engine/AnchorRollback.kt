package com.zwz.offlineledger.engine

/**
 * 第 132 批 D：撤销余额调整时「核对锚点」怎么回退的唯一计算出口（纯 JVM，可单测）。
 *
 * 锚点存在 accounts 表（lastReconciledAt / lastReconciledBalanceCents），
 * 与 balance_adjustments 是两张表。上一批删光调整记录后「上次核对」仍在，
 * 根因就是删除路径完全没碰 accounts。本批给每条调整记录存「校准前快照」，
 * 撤销时精确回退；彻底删除已撤销行时**不再改锚点**（撤销时已经回退好了）。
 *
 * 刻意不建锚点历史表：差额为 0 的「账实相符」按 spec 不生成调整记录，
 * 没有可挂靠的行，建历史表只会制造一批没有 UI 出口的僵尸数据。
 */
object AnchorRollback {

    /** hasSnapshot=false 表示 v0.2.110 及更早的老数据（或导入的旧备份）。 */
    data class Snapshot(
        val hasSnapshot: Boolean,
        val beforeAt: Long?,
        val beforeBalanceCents: Long?
    )

    data class Result(
        val shouldRestore: Boolean,
        val at: Long?,
        val balanceCents: Long?
    )

    /**
     * 撤销：带快照就回退到校准前（哪怕值是 null，即把锚点清空）；
     * 老数据没有快照 → MUST NOT 动锚点，零回归、不误清用户已有的核对记录。
     */
    fun onRevoke(snapshot: Snapshot): Result =
        if (!snapshot.hasSnapshot) Result(false, null, null)
        else Result(true, snapshot.beforeAt, snapshot.beforeBalanceCents)

    /** 彻底删除已撤销行：锚点已在撤销时回退，这里 MUST NOT 再改。 */
    fun onDelete(): Result = Result(false, null, null)
}
