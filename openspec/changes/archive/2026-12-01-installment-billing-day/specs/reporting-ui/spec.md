# reporting-ui Delta（第 104 批，已合并主 spec）

## MODIFIED Requirements

### Requirement: 记一笔保持低摩擦

底部选择器 SHALL 支持点击上部空白关闭，MUST NOT 要求用户按系统返回手势。
scrim 与内容区 SHALL 为不重叠的兄弟节点，MUST NOT 因点击穿透导致「点内容也关掉」。
选择器字段 SHALL 即时写入编辑状态，关闭 MUST NOT 回滚已输入内容；优惠 / 手续费
选择器 SHALL 另提供「不设置 / 清空」入口。

#### Scenario: 点空白关闭不丢输入

- **GIVEN** 用户点开优惠 sheet 并输入了金额
- **WHEN** 点击 sheet 上部的空白区域
- **THEN** sheet 关闭且该金额仍在，不弹二次确认
- **AND** 点击 sheet 内部控件 MUST NOT 触发关闭

### Requirement: 记一笔低频项由键盘上方芯片直达

「记一笔」chips 枚数 SHALL 随类型变化（第 104 批 2A）：
**支出态 6 枚**（账户 → 备注 → 优惠 → **分期** → 标签 → 模板，
权重 1.8 / 1.4 / 1.1 / 0.9 / 0.9 / 0.9）；
**收入态 5 枚**（2.2 / 1.7 / 1.3 / 0.9 / 0.9，零改动）；
**转账态 4 枚**（2.0 / 1.6 / 0.9 / 0.9）。

360dp 窄屏：支出态可用约 316dp，总权重 SHALL 压在 **7.0**，
最窄 0.9 ≈ 40.1dp，MUST NOT 让任何一枚跌破 40dp 点击区；
账户权重由 2.2 降到 1.8 让出宽度，MUST NOT 靠缩字号或压点击区腾空间。
「分期」chip SHALL 固定显示「分期」，已启用时右上角 6dp 小圆点提示，
MUST NOT 把「3 期 × 200」拼进 label；SHALL 只在支出态出现，
切到收入 / 转账时若分期 sheet 开着 SHALL 一并关闭，切回支出 MUST NOT 自动弹出。
「不计入收支」开关 SHALL 继续并入备注 sheet，MUST NOT 为它单独新增 chip。

#### Scenario: 支出态六枚含分期

- **GIVEN** 记一笔默认支出态、360dp 窄屏
- **WHEN** 查看键盘上方 chips 栏
- **THEN** 恰好 6 枚，顺序为账户 / 备注 / 优惠 / 分期 / 标签 / 模板，每枚点击区 ≥40dp
- **AND** 点「分期」弹出底部 sheet，主表单里 MUST NOT 出现平铺的分期输入区
- **AND** 已启用分期时「分期」chip 右上角有小圆点，文字仍是「分期」

#### Scenario: 收入 / 转账态零回归

- **GIVEN** 类型切到收入或转账
- **WHEN** 查看键盘上方
- **THEN** 分别是 5 枚 / 4 枚，顺序与权重同第 82 批，MUST NOT 出现「分期」chip

### Requirement: 分期消费一次性全额记账

信用卡分期消费 SHALL 在建立时记一笔 EXPENSE 全额，净资产 SHALL 一次性体现负债；
逐月还款 SHALL 走 TRANSFER，净资产 MUST 保持恒定。记一笔**支出态** SHALL 在
键盘上方 chips 栏提供「分期」chip，点一下 SHALL 弹出底部 sheet，
MUST NOT 把分期区块平铺在滚动表单里挤压首屏。
sheet 内 SHALL 含启用开关、每期金额 / 总期数 / 首期出账月 / 每月账单日，
金额与期数字段 SHALL 调起数字键盘，字段 SHALL 即时写入编辑状态，
关闭 sheet MUST NOT 回滚输入。首期出账月留空时 SHALL 按「消费日晚于账单日则次月」推断，
用户 MAY 填 YYYYMM 覆盖；每月账单日 SHALL 限 1~28。
每期金额 × 期数 MAY 不等于本笔金额，差额 SHALL 作手续费 / 尾差显式留存，
MUST NOT 拦截保存、MUST NOT 改写流水金额。

编辑历史流水 SHALL 按 `recordId` 回填并原地修改未结束的分期计划，
MUST NOT 新建重复计划；关闭分期、把支出改成收入或转账、或改了账户时
SHALL 同步或删除该计划，MUST NOT 留下悬空引用。

#### Scenario: 银行账单对账无需手算

- **GIVEN** 分期 1000 元（5 × 200）+ 其他消费 380，11/14 消费、每月 5 日出账
- **WHEN** 11 月查看资产页
- **THEN** 主行仍显示全额 -1380 元，另显示「本期对账 -380 元」（首期 12/5 未出账）
- **AND** 12/5 首期出账后该行变为 -580 元，与银行账单一致，MUST NOT 手工扣减未到期期数

#### Scenario: 编辑未结束的分期

- **GIVEN** 一笔 3 期分期、尚未结束
- **WHEN** 从明细或账户详情点开这笔流水，改每期金额或点「标记结清」
- **THEN** 资产页对账金额与新参数一致，计划条数不变、不产生重复记录

### Requirement: 分期对账金额只读展示

资产页与账户详情 SHALL 显示两行金额：主行是全额欠款（进净资产），
第二行是「本期对账 = 账户余额 + Σ 未到期分期金额」。第二行 SHALL 为只读推算值，
MUST NOT 写流水、MUST NOT 改余额、MUST NOT 进收支统计与预算。
已出期数 SHALL 按出账日（第 k 期出账日 <= 今天）逐期比较，MUST NOT 按月份粗算；
出账日 = 首期出账月逐月推移后的账单日，短月份 SHALL clamp 到当月最后一天。
隐藏金额开关 SHALL 同时遮蔽两行；结清后未到期金额 SHALL 归零。

资产卡片 SHALL 写清「已扣未到期 N 期（共 M 期 / P 笔）」；多笔分期
SHALL 在账户详情逐笔列出已出期数、剩余期数、未到期金额、首期出账日与每月账单日，
并 SHALL 提供「编辑」跳到对应流水。

#### Scenario: 统计口径零回归

- **GIVEN** 一笔带分期计划的 EXPENSE
- **WHEN** 查看月度支出 / 预算 / 趋势
- **THEN** 仍按那笔一次性 EXPENSE 计入，MUST NOT 出现逐期摊薄的重复支出
- **AND** 隐藏金额开启时全额行与对账行都显示遮罩

#### Scenario: 3 期与多笔都看得见

- **GIVEN** 一笔 3 期分期，首期已出账
- **WHEN** 查看资产卡片
- **THEN** 对账行写明「已扣未到期 2 期（共 3 期）」，MUST NOT 只写「不含未到期分期」
- **AND** 同卡另有第二笔分期时显示「/ 2 笔」，账户详情可逐笔查看并编辑

### Requirement: 分期计划随加密备份往返

分期计划 SHALL 写入 `BackupPayload.installmentPlans`（全部字段带默认值），
`BackupSchema.CURRENT` SHALL 为 7、`MIN_SUPPORTED` SHALL 保持 1。
导出加密备份 SHALL 带上计划；恢复 SHALL 在事务末尾整体写回 SharedPreferences，
卸载重装后 MUST NOT 要求用户重新录入分期信息。
v6 备份缺 `billingDayOfMonth` 时 SHALL 按每月 1 日解析，v1~v5 备份缺整个计划列表
SHALL 解析为空列表，历史流水零影响。

#### Scenario: 卸载重装后恢复

- **GIVEN** 用户已建立分期计划并导出加密备份
- **WHEN** 卸载重装 App 并恢复该备份
- **THEN** 资产页对账行与账户详情里的分期计划原样出现，MUST NOT 需要重新设置
- **AND** 恢复 v6 备份时旧计划按每月 1 日出账解析，不报错、不丢计划
