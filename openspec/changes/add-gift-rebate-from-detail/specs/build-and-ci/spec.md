# Delta for build-and-ci

## ADDED Requirements

### Requirement: 返红包静态契约与 DB 白名单整体翻转

`scripts/check_gift_rebate.py` SHALL 挂 `.github/workflows/build.yml`
与 `release.yml` 双 workflow。正面 MUST 锁：
`giftRecordId` 在 Entity / Trash / BackupPayload / Mapper /
FullCsvCodec / FullCsvPlanner 全链路、
`recordGiftRebate` 登记 `WRITE_METHODS`、
`costCents` 恒 null、`AppDatabase.version = 16`、
`Migrations.ALL` 保持空数组、入口名「返红包 / 赠送」、
四类关联反查、案例第 6 条、`AppFactsTest` 案例数 6、
纯 JVM 单测。
反面 MUST 主动拦：生成 SETTLEMENT、写 `costCents`、
复用 `linkedRecordId` / `costRecordId` / `paymentGroupId`、
`DropdownMenu`、修改 `SettlementNet` / `CostNet` /
6 条收支聚合 SQL / `StatRules`、案例回到 `MECHANISMS`、
残留 `version = 15`。

`design.md §8` 列出的 **12 个脚本** DB version 白名单 SHALL
整体翻转 15→16；其中 `check_screenshot_ocr.py` 与
`check_settlement_time.py` 的「未登记地升到 16」反面断言
SHALL 改为拦 `version = 17`。
`check_wallet_offset.py` 案例数断言 SHALL 5→6。
`check_archive_state.py` 当期白名单 SHALL 登记本 change。
`check_version_single_source.py` SHALL 保持
「其它脚本零 `0.2.x` 字面量」；`check_kotlin_strings.py`
SHALL 通过转义换行检查。

**理由**：改表 + 新写方法 + 新 UI + 案例的组合最容易「改了没改干净」；
沿用第 150/152/154/158/161 批的正反断言口径。
12 个脚本的 DB version 白名单是第 158 批改表时留下的，
不整体翻转会让 CI 在第一次推送就失败。

#### Scenario: 复用旧关联列被拦下

- **GIVEN** 有人把新关联写成 `costRecordId = originalId`
- **WHEN** 跑 `check_gift_rebate.py`
- **THEN** 返回非 0 并指出「一字段两义」

#### Scenario: 白名单漏改被拦下

- **GIVEN** 有人升了 `AppDatabase.version = 16` 但漏改某个白名单
- **WHEN** 跑本地全量 `scripts/check_*.py`
- **THEN** 至少一处返回非 0，MUST NOT 静默通过

#### Scenario: 全量检查

- **GIVEN** 四件套与实现落地
- **WHEN** 跑本地全量 `scripts/check_*.py`
- **THEN** 零失败，push CI 静态检查 / 单测 / Debug / Release lintVital 全绿

---

### Requirement: 版本升 0.2.139 且 Release 写明改表

`app/build.gradle.kts` 的 `defaultVersionName` 与
`scripts/version_contract.py` 的 `EXPECTED_VERSION` SHALL 同步为 `0.2.139`，
其余脚本 MUST NOT 出现 `0.2.x` 字面量。
Release body SHALL 写明「本批改表（DB 15→16），装前 MUST 先导出加密备份；
覆盖安装开库失败时卸载重装再导入」，
MUST NOT 沿用「可直接覆盖安装」；
从 `v0.2.134`（DB 14）跳装同样失败的提醒 SHALL 保留。
release workflow SHALL 产出 `v0.2.139` tag 与坚果云上传且 step 未跳过；
实现推到 main 后 SHALL 按 commit sha 用 Trees API 逐文件比对远端 blob 一致。

**理由**：稳定版前允许改表（`project.md`），但 MUST 把数据风险前置告知，
不能让使用者覆盖安装后开库失败才看到；
第 158 批已因实施期核查把「可直接覆盖安装」订正为卸载重装。

#### Scenario: 发版说明可辨别

- **GIVEN** release workflow 跑完
- **WHEN** 查看 Release body 与附件
- **THEN** 含改表与备份提示、附件名含 `v0.2.139`、坚果云 step 为 success
- **AND** 远端逐文件 blob 与本地 commit 一致
