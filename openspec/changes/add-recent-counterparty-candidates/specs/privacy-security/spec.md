# Delta for privacy-security

## MODIFIED Requirements

### Requirement: 交易对方字段不扩大数据外泄面

系统 SHALL 把交易对方作为本地流水字段保存，MUST NOT 因联想功能引入网络请求、
MUST NOT 声明 `INTERNET`；联想 SHALL 由本地 Room SQL 去重聚合
（`GROUP BY` / `DISTINCT ... LIKE`）查询实现，MUST NOT 依赖任何服务端补全。
第 175 批的「不再推荐」隐藏名单 SHALL 只存本机 SharedPreferences（`LedgerPrefs`），
MUST NOT 进 Room / 备份 DTO / CSV 导出 / Migration，MUST NOT 触发余额重算或改写历史流水；
换设备后名单不迁移，由使用者重新设置。

**理由**：交易对方常含商户名，属敏感文本；隐私边界仍是「不上传第三方」。
原 Requirement 把实现形式写死为 `DISTINCT ... LIKE`，而「按最近使用倒序」需要
`GROUP BY counterparty + MAX(timestamp)`（SQLite 中 `DISTINCT ... ORDER BY MAX` 非法，
`DISTINCT` + 相关子查询在 2~5 万条量级下明显变慢）。两种写法语义等价、同为纯本地
SQL 去重聚合，故只扩实现表述、**红线一字不放宽**：零网络、零 `INTERNET`、
结果全部来自本机 Room。隐藏名单是偏好不是账本数据，沿用「偏好不进备份」既有口径，
不引入第二套真相源。

#### Scenario: 联想离线

- **GIVEN** 用户输入「盒」
- **WHEN** 联想列表出现「盒马」
- **THEN** 结果来自本地 Room 查询（`GROUP BY` + `LIKE`），应用未发起任何网络请求
- **AND** 应用仍未声明 `android.permission.INTERNET`

#### Scenario: 隐藏名单不外泄不落账本

- **GIVEN** 使用者长按候选把某商户标为「不再推荐」
- **WHEN** 查看导出文件与账本
- **THEN** 名单只在本机 SharedPreferences，加密备份 / 全量 CSV 包 / 核对 CSV 均无该名单
- **AND** 没有任何流水被删除或改写，余额与统计零变化
