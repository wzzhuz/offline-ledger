# Delta for build-and-ci

## ADDED Requirements

### Requirement: 删除判定为纯 JVM 且单测覆盖共享边界

系统 SHALL 新增 `core/icon/IconRefPolicy`（纯 JVM、零 Android 依赖），
提供 `isReferenced(ref, allIconRefs)` 与 `shouldDelete(ref, allIconRefs)`；
`AccountCustomIcons` 的 `deleteIfUnused` SHALL 只通过该策略判定，
MUST NOT 自行复制一份引用计数逻辑。

`IconRefPolicyTest` SHALL 覆盖：0 / 1 / 2 个引用、
`preset:` 前缀永不删、列表中含 `null`、含已归档账户的 ref 算引用。

**理由**：`AccountCustomIcons` 依赖 `Context` 跑不了 JVM 单测；
删文件是唯一会丢数据的路径，判定逻辑 MUST 可机器验证。

#### Scenario: 两个引用时拒绝删除

- **GIVEN** `allIconRefs = ["custom:u1", "custom:u1", null]`
- **WHEN** 调 `shouldDelete("custom:u1", allIconRefs)`
- **THEN** 返回 false
- **AND** 即使其中一个账户已归档，结果仍为 false

---

### Requirement: 静态契约随删除边界整体翻转

系统 SHALL 新增 `scripts/check_custom_icon_reuse.py` 并挂到
`build.yml` 与 `release.yml` 两段静态检查：

- 正面锁：`showLocal` / 「本机」按钮 / `localRefs` / `listRefs(context)` /
  网格内 `AccountIconBox(` / `showPreset = false` 互斥 / `localRefs + it` /
  `IconRefPolicy` / `shouldDelete` / `deleteIfUnused(context` /
  `dao.all().map { it.iconRef }` / `IconRefPolicyTest` / 三处调用点 /
  双 workflow 挂载
- 反面主动拦：调用点出现 `AccountCustomIcons.delete(context, it)` 或
  `AccountCustomIcons.delete(context, ref)`；`fun delete(` 非 `private`；
  新增 `icon_library` 表 / `CREATE TABLE` / DB version 变更；
  网格内 `verticalScroll`；改 `custom:` 前缀 / `.png` 输出 / 11 参数签名

`check_account_icon_import.py` 的三处旧 `AccountCustomIcons.delete` 正面断言
SHALL 整体翻转为 `deleteIfUnused`，并补「调用点 MUST NOT 残留裸 delete」反面断言；
`onDismiss` 禁止删文件的断言 SHALL 扩展到 `deleteIfUnused`。

`check_account_edit_form.py` / `check_icon_formats.py` 的既有断言
（`if (showPreset) {`、`iconRef, pendingDeleteRefs`、11 参数、透明底等）
SHALL 零改动。

**理由**：第 150 / 152 批教训 —— 边界翻转时旧口径要同时进反面断言，
否则「改了但没改干净」不会被 CI 拦下。

#### Scenario: 裸删除回归被拦下

- **GIVEN** 有人把某调用点改回 `AccountCustomIcons.delete(context, ref)`
- **WHEN** 跑 `check_custom_icon_reuse.py` 与 `check_account_icon_import.py`
- **THEN** 两者都返回非 0 并指出具体文件

---

### Requirement: 版本单一真相升到 0.2.130 并出包

`defaultVersionName` 与 `EXPECTED_VERSION` SHALL 同步为 `0.2.130`，
其余脚本 MUST NOT 出现 `0.2.x` 字面量。
本批零改表（DB version 14），Release body SHALL 沿用
「可直接覆盖安装、装前仍建议先导出备份」，MUST NOT 写「必须卸载重装」。

系统 SHALL 保证 release workflow 产出 `v0.2.130` tag 与
坚果云 `/my-apps/offline-ledger-releases/` 上传且 step 未跳过。

#### Scenario: 发版产物可辨别新旧

- **GIVEN** 实现推到 main 并手动触发 release
- **WHEN** workflow 跑完
- **THEN** conclusion 为 success，附件名含 `v0.2.130`，坚果云 step 为 success

## REMOVED Requirements

### Requirement: check_account_icon_import.py 锁无条件 delete（第 111 批）

移除原因：三处正面断言会把正确的 `deleteIfUnused` 实现判成回归。
改锁引用计数出口，旧字面串进反面断言。
归档本 change 时 MUST NOT 把这条误合并进主 spec。

#### Scenario: 旧断言不再误判正确实现

- **GIVEN** 三处调用点已全部改为 `deleteIfUnused`
- **WHEN** 跑 `check_account_icon_import.py`
- **THEN** PASS，MUST NOT 因「缺 `AccountCustomIcons.delete`」而失败
- **AND** 旧字面串出现在调用点时 MUST 判失败
