# Delta for ledger-transactions

## ADDED Requirements

### Requirement: 中奖返款由支出详情页发起并只新增一条流水

系统 SHALL 在支出流水的详情页提供与「报销 / 退款」**并列**的「中奖返款」入口。
支出本身 MUST 由既有「记一笔」原页面录入，是普通 `EXPENSE`，
`excludeFromStats` 由该页面决定，App MUST NOT 硬编码 `true`。

中奖时用户 SHALL 通过该入口提交**到账毛额**、到账账户、到账时间、收入分类，
系统 SHALL 在单个 `db.withTransaction` 内写入**恰好一条** `INCOME` 流水，
自动关联原支出，末尾 MUST 调用 `rebuildAllBalancesInternal()`。
没中奖时用户 MUST NOT 被要求进行任何后续操作。

系统 MUST NOT 生成 `SETTLEMENT` / `TRANSFER` 或任何第三条流水。
银行两笔流水 SHALL 与账本两笔流水逐笔一致。
新写方法 `recordPrizeReturn` SHALL 登记进
`scripts/check_transaction_annotations.py` 的 `WRITE_METHODS`。

**理由**：没中奖时 10 元是真实支出；v0.2.125 把成本支出写死为「不计入收支」
导致统计里这 10 元凭空消失，是本批必须修掉的 bug。

#### Scenario: 没中奖，零后续操作

- **GIVEN** 用户用记一笔原页面记了支出 10.00（对方 / 描述 / 备注 / 标签齐全）
- **WHEN** 本次未中奖，用户不再进入详情页
- **THEN** 明细恰好 1 条 EXPENSE，账户 −10.00，统计支出 10.00 / 结余 −10.00
- **AND** 该支出未被标记为「不计入收支」

#### Scenario: 中奖 30 元，两条流水逐笔对齐

- **GIVEN** 原支出 10.00 在 t1 从账户 B 扣款，中奖款 30.00 在 t2 入账户 A
- **WHEN** 用户在原支出详情页点「中奖返款」并填到账毛额 30.00
- **THEN** 明细恰好 2 条：t1 / B / 10.00 / EXPENSE、t2 / A / 30.00 / INCOME
- **AND** `B −10.00`、`A +30.00`，净资产 `+20.00`，无第三条流水

#### Scenario: 到账小于成本仍放行

- **GIVEN** 原支出 10.00
- **WHEN** 用户填到账 5.00 并保存
- **THEN** 两条流水均落库，净资产 −5.00，MUST NOT 被当作非法输入拒绝

---

### Requirement: 返款四列定义唯一且与 SETTLEMENT 语义隔离

系统 SHALL 在返款 `INCOME` 行上写入四个字段，其语义 MUST 唯一：

| 字段 | 定义 |
|---|---|
| `costCents` | 关联成本支出的金额**快照**，恒正 Long 分，MUST 可大于 `amountCents` |
| `costRecordId` | 指向成本 `EXPENSE` 的 id，**仅溯源**，MUST NOT 参与金额运算 |
| `costCategoryId` / `costRootCategoryId` | 成本支出的分类快照，净支出按它归类 |

`linkedRecordId` SHALL 保持 `null`：它是 `SETTLEMENT` 专用字段（指向被冲减的
原支出），与返款方向相反，两者 MUST NOT 复用或混用。
四列 SHALL 是历史快照：原支出后续被编辑 / 删除 MUST NOT 回写返款流水。

**理由**：使用者第 4 点明确「数据库架构要合理、定义清晰」。
四列自带金额与分类快照，使顶层与分类维度净结果都能单表 `SUM` 派生，
零 JOIN、零依赖原支出是否还在主表；复用 `linkedRecordId` 会逼统计层靠
`type` 猜方向，删除 / 恢复 / 备份重建都容易串味。

#### Scenario: 删除原支出后返款流水仍自洽

- **GIVEN** 返款 INCOME 已关联某成本支出
- **WHEN** 成本支出被删进回收站
- **THEN** 返款四列不变、净结果仍按快照派生，MUST NOT 因 JOIN 不到原支出而变 0

#### Scenario: 同一原支出只允许一条返款

- **GIVEN** 某支出已存在返款 INCOME
- **WHEN** 用户再次进入详情页
- **THEN** 入口 MUST 提示「已记录中奖返款」并跳查看，MUST NOT 再插入第二条

---

### Requirement: 返款字段默认继承原支出且可改

返款 INCOME 的交易对方 / 描述 / 备注 / 标签 SHALL 默认继承原支出的值，
用户 SHALL 可在返款表单中修改，落库 MUST 按修改后的值。
标签 SHALL 走既有 `setRecordTags` 绑定路径，与既有写入同一事务口径。

**理由**：彩票场景下对方（投注站 / 兑奖机构）通常不变，默认继承省一次输入；
可改是为了兼容「兑奖方与购买方不同名」的真实情况。

#### Scenario: 继承后改对方

- **GIVEN** 原支出对方为「体彩 3201 网点」
- **WHEN** 打开返款表单并把对方改为「省体彩中心」
- **THEN** 返款流水对方为「省体彩中心」，原支出对方不变，标签按改后值绑定

## REMOVED Requirements

### Requirement: 带成本净结果以两条银行对齐流水落库（第 149 批）

移除原因：该 Requirement 仅存在于 `add-net-income-with-cost` 的 delta 中，
尚未合并进主 spec。其「一次性双录页 + 同事务写两条 + 成本支出
`excludeFromStats = true`」整体被本批推翻：真机验证表单难用、缺字段、
没中奖也要双录，且成本排除会丢支出。其数据层四列由本批 ADDED 契约继承
并重新定义，MUST NOT 在归档旧 change 时把这条误合并进主 spec。
