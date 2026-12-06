# Delta for build-and-ci

## ADDED Requirements

### Requirement: 权益抵扣静态契约与改表闸门

`check_wallet_offset.py` SHALL 挂双 workflow，正面 MUST 锁：
`paymentGroupId` 在 Entity / Trash / BackupPayload / FullCsvCodec /
FullCsvPlanner 全链路、`AppDatabase.version = 15` 与
`Migrations.ALL` 保持空数组（实施期核查修正）、
`recordWalletOffset`、`AccountType.PREPAID`、预览三段文案、
详情页合成、案例第 5 条、`AppFactsTest` 案例数 5。
反面 MUST 主动拦：用 `linkedRecordId` / `costRecordId` 充当支付组、
`dropdown` / `DropdownMenu`、`min(...)` 缺失导致透支、
按实付记统计、修改 6 条收支聚合 SQL / `StatRules` / `SettlementNet` /
`CostNet`、漏登记 `WRITE_METHODS`、案例回到 `MECHANISMS`。

`check_version_single_source.py` SHALL 保持「其它脚本零 `0.2.x` 字面量」；
`check_archive_state.py` 当期白名单 SHALL 登记本 change。

**理由**：改表 + 新写方法 + 新 UI 的组合最容易「改了没改干净」，
尤其关联列漏进备份链路；沿用第 150/152/154 批的正反断言口径。

#### Scenario: 复用旧关联列被拦下

- **GIVEN** 有人把 `paymentGroupId` 换回 `linkedRecordId`
- **WHEN** 跑 `check_wallet_offset.py`
- **THEN** 返回非 0 并指出「一字段两义」

#### Scenario: 全量检查

- **GIVEN** 四件套与实现落地
- **WHEN** 跑本地全量 `scripts/check_*.py`
- **THEN** 零失败，push CI 静态检查 / 单测 / Debug / Release lintVital 全绿

---

### Requirement: 版本升 0.2.135 且 Release 写明改表

`defaultVersionName` 与 `version_contract.py` SHALL 同步为 `0.2.135`。
Release body SHALL 写明「本批改表（DB 14→15），装前 MUST 先导出加密备份；
覆盖安装开库失败时卸载重装再导入」，
MUST NOT 沿用「可直接覆盖安装」。
release workflow SHALL 产出 `v0.2.135` tag 与坚果云上传且 step 未跳过；
实现推到 main 后 SHALL 按 commit sha 用 Trees API 逐文件比对远端 blob 一致。

**理由**：稳定版前允许改表（`project.md`），但 MUST 把数据风险前置告知，
不能让使用者覆盖安装后开库失败才看到。

#### Scenario: 发版说明可辨别

- **GIVEN** release workflow 跑完
- **WHEN** 查看 Release body 与附件
- **THEN** 含改表与备份提示、附件名含 `v0.2.135`、坚果云 step 为 success
- **AND** 远端逐文件 blob 与本地 commit 一致
