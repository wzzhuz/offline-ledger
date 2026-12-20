## ADDED Requirements

### Requirement: 中行判重口径 MUST 有静态契约与纯 JVM 单测守护

`check_boc_duplicate_direction.py` MUST 挂 `build.yml` 与 `release.yml`，
并断言 `importBocStatement` 方法体内无 `countDuplicate`、
DAO 签名与 SQL 带 `type`、普通 `importRecords` 仍保留 `countDuplicate`。
`BocStatementCodecTest` MUST 含同日同额同渠道一进一出用例，断言两行方向、
备注相同但 `sourceKeys` 唯一、Δ 为 0。

#### Scenario: 四元组叠判回归即 CI 失败
- **GIVEN** 有人把 `countDuplicate` 加回 `importBocStatement`
- **WHEN** push 触发编译与校验
- **THEN** 静态检查失败，构建不通过

#### Scenario: 疑似匹配丢方向即 CI 失败
- **GIVEN** DAO 的 `AND type = :type` 被删除
- **WHEN** 静态检查执行
- **THEN** 报「疑似匹配 SQL 缺同收支方向条件」
