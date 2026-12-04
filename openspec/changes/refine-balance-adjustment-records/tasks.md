# 任务：余额调整记录可用性收口（第 131 批 / v0.2.110）

## 实现

- [x] 1.1 ⋮ 入口「对账」→「余额调整」；`ReconcileDialog` 标题同步
- [x] 1.2 指标卡「余额校准」→「余额调整」；锚点展示「上次对账」→「上次核对」
- [x] 1.3 设置页阈值文案、ViewModel 错误文案、账实相符按钮文案同步
- [x] 1.4 `AppFacts.MECHANISMS` 关于页说明与 `check_billing_cycle.py` 4A 断言同步
- [x] 1.5 撤销补二次确认 `AlertDialog`（取消不动数据 / 确认后 revoke + 重算）
- [x] 1.6 `BalanceAdjustmentDao.deleteRevoked`（SQL 锁 `isRevoked = 1`）
- [x] 1.7 `LedgerRepository.deleteRevokedAdjustment` 单事务（校验 + 删 + 重算）
- [x] 1.8 `AccountDetailViewModel.deleteAdjustment` + 已撤销行「彻底删除」二次确认
- [x] 1.9 列表补 `RecordTimeText.detail(createdAt, false)`，`0` 显示「时间未记录」
- [x] 1.10 主 spec MODIFIED（Requirement + 3 Scenario + 第 131 批修订段落）
- [x] 1.11 delta / proposal / design / tasks 四件套；`check_transaction_annotations.py` 加写方法
- [x] 1.12 新建 `check_balance_adjustment.py` 并挂 build / release 双 workflow
- [x] 1.13 `project.md` 第 131 批段落、活文档 §7.112、版本号 `0.2.109` → `0.2.110`
- [x] 1.14 实现期：`check_installment.py` 第 169 行旧断言 `Text("对账")` 同步为
      `Text("余额调整")`（全量静态检查首跑唯一 FAIL，非业务代码问题）
- [x] 1.15 首推双 workflow YAML 解析失败（新脚本行缩进 4 空格，`run: |` 块需 10 空格）；
      修复提交 `1f3ca5f9` 后 push CI `47121484094` 全绿
- [x] 1.16 release `47122707329` 全绿（tag `v0.2.110`，附件 3,722,896 B，
      坚果云 success，实测编号已回填 `project.md`）

> §2 真机七项（第 140 批已回填 `[x]`；以下为当时记录）：取到包 ≠ 真机验过。零改表，可直接覆盖 v0.2.109。
> `v0.2.109` 的微信优惠真机六项、第 128 批五项按约定全部不动。

## 明确不做（零改表）

- 表结构 / `AppDatabase.version = 12` / `Migrations.ALL` / 备份 DTO
- `reconcile()` 三步事务 / 差额 0 不生成记录 / 尾差阈值 / 「先核对」流程
- 校准进 `records` 表或任何收支报表 / 统计与余额真相源
- 「撤销于 xx」所需 `revokedAt` 字段（需 version 13 + Migration）
- 锚点回退（本批只登记不修）
- 差额 0 留痕（维持现行设计）
- 零新增依赖 / 权限 / `INTERNET`

## 第 131 批真机待验（第 140 批已回填 `[x]`）

- [x] 2.1 ⋮ 里显示「余额调整」，弹窗标题、指标卡、设置页阈值文案一致
- [x] 2.2 点「撤销」弹二次确认；取消后记录与余额都不变
- [x] 2.3 确认撤销后余额回到未校准数值、行标「已撤销」、仍显示操作时间
- [x] 2.4 已撤销行点「彻底删除」→ 二次确认 → 行消失且余额不变
- [x] 2.5 每条记录显示 `yyyy-MM-dd HH:mm`，无伪造秒数
- [x] 2.6 大额校准「备注必填 + 二次确认」零回归；差额 0 仍只推进锚点
- [x] 2.7 资产页「本期对账」、历史账单「逐期对账」文案与功能零回归


---

## 第 132 批追加（v0.2.111 · Q1=D）

- [x] 3.1 `BalanceAdjustmentEntity` 加 `anchorBeforeAt` / `anchorBeforeBalanceCents` / `hasAnchorSnapshot` 三列
- [x] 3.2 `AppDatabase.version 12 → 13`（**不注册 Migration**，ALL 保持空，测试期卸载重装）
- [x] 3.3 `AccountDao.restoreAnchor(id, Long?, Long?)`
- [x] 3.4 纯 JVM 出口 `engine/AnchorRollback.kt` + 5 个单测（`@Test` 全部落在 class 内）
- [x] 3.5 `reconcile()` 插记录时写校准前快照；`revokeAdjustment()` 单事务内精确回退 + 重算
- [x] 3.6 `deleteRevokedAdjustment()` 明确不再改锚点（避免二次回退）
- [x] 3.7 备份 `CURRENT 11 → 12`、`MIN_SUPPORTED` 仍 1；`BackupAdjustment` 三字段带默认值；`LedgerMappers` 双向映射
- [x] 3.8 撤销 / 删除二次确认文案同步；不加 toast
- [x] 3.9 `ReviewViewModel`「上次对账 / 未对过账」→「上次核对 / 未核对过」
- [x] 3.10 主 spec 两条 Requirement MODIFIED + 3 个 Scenario + 第 132 批修订段落；delta 追加
- [x] 3.11 静态脚本 version 断言同步（IA / timeline / record_tags / balance_adjustment），全局版本号 `0.2.110 → 0.2.111`
- [x] 3.12 `project.md` 第 132 批段落 / 活文档 §7.113 / 四件套追加

> **装包口径**：改表且无 Migration → **v0.2.111 MUST 卸载重装**。
> 卸载前导出的测试备份不要导回（accounts 锚点会随备份回来）。
>
> **第 132 批真机待验（第 140 批已回填 `[x]`）**：
> - [x] 4.1 全新库做一条余额调整 → 撤销 → 「上次核对」整行消失
> - [x] 4.2 撤销后彻底删除记录 → 锚点不再变化、余额与统计零变化
> - [x] 4.3 两条校准逆序撤销 → 锚点逐条回到各自前一状态
> - [x] 4.4 打开余额调整弹窗「锚点后 N 条」按回退后的范围计算
> - [x] 4.5 导入 v11 旧备份 → 撤销老记录时锚点保持原值（零回归）
> - [x] 4.6 核对视图显示「上次核对 / 未核对过」；资产页「本期对账」零回归
> - [x] 4.7 差额 0「账实相符，记录已核对」仍只推进锚点、不生成记录
>
> 历史真机项按约定全部不动：v0.2.110 七项 / v0.2.109 六项 / 第 128 批五项。
>
> **第 132 批实测编号（已回填）**：实现 `1b8d2a13`（46 文件 / 2 新增）→
> push CI `47133258649` 全绿（单次提交，无修复）→ release `47134662742` 全绿 →
> tag `v0.2.111` / 附件 `offline-ledger-v0.2.111-release-1b8d2a13.apk` 3,722,896 B /
> 坚果云 success。**改表且无 Migration → MUST 卸载重装**。
> 全量静态检查首跑 10 个 FAIL 全为脚本版本断言与旧文案断言同步，
> 逐一修正后含未挂载脚本全量全绿，业务代码零回滚。


---

## 第 133 批追加（v0.2.112 · 关于页举例）

- [x] 5.1 `AppFacts.MECHANISMS` 新增「余额调整怎么用」7 行短例（1,000.00 / 998.50 / -1.50）
- [x] 5.2 正文首句「也叫余额校准」接住旧叫法；术语与弹窗 / 列表逐词对齐
- [x] 5.3 Kotlin 字符串用 `\n` 转义换行，不写源码真实换行；逐行偶数引号自查
- [x] 5.4 `AppFactsTest.balanceAdjustmentExampleIsShortAndConcrete`（6~8 行 / 每行 ≤ 28 字 / 关键数字）
- [x] 5.5 `check_about_and_launcher.py` 加条目 / 数字 / 别名 / 短行 / 不搬设计口径断言
- [x] 5.6 四件套追加第 133 批段落；`project.md` 段落 / 活文档 §7.114 / 版本号 `0.2.111 → 0.2.112`
- [x] 5.7 零改表：`version 13` / `CURRENT 12` / `Migrations.ALL` 全部不动

> **装包口径**：纯文案，v0.2.111 可直接覆盖 v0.2.112；
> 更早版本覆盖仍会因 `version 13` 开库失败（第 132 批改表），卸载重装最干净。
>
> **第 133 批真机待验（第 140 批已回填 `[x]`）**：
> - [x] 6.1 关于页「机制速查」可见「余额调整怎么用」
> - [x] 6.2 展开后 7 行短例正常换行、无截断、无乱码
> - [x] 6.3 「账单周期与历史账单」等旧条目与 FAQ 零回归
> - [x] 6.4 例子里的数字与 UI 弹窗文案一致
>
> 历史真机项按约定全部不动：v0.2.111 七项 / v0.2.110 七项 /
> v0.2.109 六项 / 第 128 批五项。
>
> **第 133 批实测编号（已回填）**：实现 `c02d555e`（32 文件 / 0 新增）→
> push CI `47144767330` 全绿（单次提交、无修复）→ release `47146147273` 全绿 →
> tag `v0.2.112` / 附件 `offline-ledger-v0.2.112-release-c02d555e.apk` 3,722,896 B /
> 坚果云 success。**零改表，v0.2.111 可直接覆盖**。


---

## 第 140 批回填（2026-12-04）

- 本 change 上述 **18 项**真机待验项按使用者整体确认回填为 `[x]`。
- 口径：**组级确认，非逐条点验**。使用者原话「已验证，除了 C 5.4 统计页没有标签卡，其他暂未发现问题」，随后对 C 5.4 完成复验并确认通过。
- 本轮**只回填**：不归档 change、不合入主 spec、不改代码、不改版本号、不出包。归档安排在下轮单独进行。
