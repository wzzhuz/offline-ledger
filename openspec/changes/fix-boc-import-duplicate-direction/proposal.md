## 为什么

v0.2.156 真机导入 `2023.csv`（66 行，2023-01-04 ~ 12-30）后账面比银行**少 181.00 元**。
定位：2023-01-05 01:11:35「网上支付」支出 181.00（余额 47,493.37 → 47,312.37），
同日 19:08:52「POS退货」收入 181.00（回到 47,493.37）。两行的**账户 / 金额 / 日期 /
备注（渠道均为「网上银行」）完全相同、方向相反**。

`importBocStatement` 在写入时除 BOC 稳定流水号外，还叠了
`countDuplicate(accountId, amountCents, ld, note)` 四元组判重，且查的是同一事务内
已插入的记录。支出先写 → 退款被 `skipped` 静默跳过。而新期初 B₀ = B − Δ 用的是
**整份文件的 Δ**（含 +181），第三道起点自检与页眉汇总校验全过，不报错、不回滚，
于是 `B₀ + 实际写入流水` 比 `B₀ + Δ` 少 181 元。这是「账算得准」铁律的直接破坏。

CSV 本身正确（余额链 0 断点、逐页汇总一致），解析器方向判定也正确，问题只在写入判重。

## 改什么

- **BOC 写入判重收口**：`importBocStatement` 只以 `countByImportSourceAnywhere("BOC", sourceId)`
  判幂等，MUST NOT 叠四元组。BOC 的 `sourceId` 已含「日期时间 | 金额 | 余额 | 交易名称」，
  这两行天然不同，跨 `records ∪ trash` 的查重足以挡重复导入与配对后回收站里的键。
- **疑似匹配按方向收窄**：`RecordDao.importCandidates` 增加 `type: String` 参数并加
  `AND type = :type`，`findImportCandidates` 传 `row.type`。否则补导 / 重导时，
  「已有支出」会给「同额退款行」误报候选，预览默认勾成跳过，又静默少一笔。
- **静态契约 + 纯 JVM 单测**：新增 `check_boc_duplicate_direction.py` 挂双 workflow；
  `BocStatementCodecTest` 加「同日同额同渠道一进一出」用例，断言两行方向、
  备注相同但 `sourceKeys` 唯一、Δ = 0、首行交易前余额正确。

## 不做什么

不改解析器、余额链算法、页眉汇总、B₀ / D₀ 公式、单事务顺序、重建余额出口；
不改普通 CSV 导入的 `countDuplicate`（通用口径不动）；不改 FF3 / 加密备份 /
全量 CSV 格式；不生成校准记录、不直接写 `balanceCents`；不自动回填已导入账本
（由使用者重导同一份文件或恢复导入前备份）；零改表（DB 仍 17）、零新增依赖、
零 `INTERNET`、零权限。

## 影响

`ledger-transactions`（BOC 写入幂等口径）、`build-and-ci`（静态契约与单测）。
`money-precision`、`backup-restore`、`privacy-security`、`reporting-ui` 不动。
