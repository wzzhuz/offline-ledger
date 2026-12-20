## MODIFIED Requirements

### Requirement: 中行导入预览 MUST 以当前库的账户状态为真相源

`readBocPlan` 与 `buildBocPlan` 读取账户列表时 MUST 使用
`withContext(Dispatchers.IO) { accountDao.all() }` 的当前结果，
MUST NOT 使用 `SettingsState.accounts` 的初始化快照。
`confirmBocImport` 成功写入后 MUST 在同一次状态更新中把账户列表刷新为当前库结果。

理由：导入会把 `initialBalanceCents` / `initialBalanceDate` 前移；
同一页面内连续导入多个年份时，若沿用旧快照，第三道起点自检会用旧期初算 `B₀`
并整批拒绝，而退出页面重进因 ViewModel 重建反而能成功。

#### Scenario: 同页连续导入相邻年份
- **GIVEN** 刚成功导入 2025 年流水，账户期初与起算日已前移
- **WHEN** 不离开「数据与备份」页，直接选 2024 年文件
- **THEN** 预览的 `B₀` 等于该文件首行反推余额、区间与当前起算日提示为最新值，确认后正常入库

#### Scenario: 成功后状态立即一致
- **GIVEN** 一次导入成功并弹出结果对话框
- **WHEN** 关闭结果对话框并立即打开账户下拉或下一份文件
- **THEN** 账户列表与期初状态与数据库一致，无需退出页面重进

#### Scenario: 起点自检不放宽
- **GIVEN** 文件区间确实跨过当前起算日或期初并非银行当日快照
- **WHEN** 打开预览
- **THEN** 仍整批拒绝且账本零改动，提示里给出 `--until` 裁剪建议
