# Delta for backup-restore

## ADDED Requirements

### Requirement: 删除自定义图标文件 MUST 走引用计数单一出口

系统 SHALL 把 `AccountCustomIcons.delete` 降为 `private`，
只暴露 `suspend fun deleteIfUnused(context, ref, dao)` 作为删文件的唯一出口。
出口 SHALL 在落库成功之后读取 `accountDao().all()` 的全部 `iconRef`，
仅当 `IconRefPolicy.shouldDelete(ref, refs)` 为真（`custom:` 前缀且零引用）
时才真正删文件；`preset:` 引用 MUST NOT 触发任何文件删除。

三个调用点 SHALL 全部改走该出口：
账户编辑保存成功后的 `deletedIconRefs`、删除账户成功后的 `acc.iconRef`、
账户图标管理页的单删与「清理全部未使用」。
调用点 MUST NOT 再直接调用 `AccountCustomIcons.delete`。

**理由**：共享后无条件删文件会让其他账户图标变空白；
这是「加选择入口」必须先补的数据安全契约。

#### Scenario: 改掉一个共用账户不误删

- **GIVEN** A、B 两个账户都引用 `custom:u1`
- **WHEN** 编辑 A 把图标换成 `preset:icbc` 并保存成功
- **THEN** `u1.png` 仍在磁盘，B 的图标仍正常显示
- **AND** `pendingDeleteRefs` 里虽记录了 `custom:u1`，`shouldDelete` 为 false

#### Scenario: 删掉一个共用账户不误删

- **GIVEN** A、B 共用 `custom:u1`
- **WHEN** 删除账户 A 成功
- **THEN** `u1.png` 仍在磁盘，B 的图标仍正常显示

#### Scenario: 最后一个引用消失才删

- **GIVEN** 仅 A 引用 `custom:u1`
- **WHEN** 编辑 A 换成预置图标并保存成功
- **THEN** `dao.all()` 不再含 `u1`，`u1.png` 被删除
- **AND** 管理页「清理全部未使用」不再列出它

---

### Requirement: 归档账户仍算图标引用

`deleteIfUnused` SHALL 使用不带归档过滤的 `accountDao().all()`，
已归档账户的 `iconRef` SHALL 仍计入引用；
取消归档后该账户图标 MUST 仍可正常显示，MUST NOT 变空白。

**理由**：归档账户仍在 DB 里，图标是它的显示配置；
按「活跃账户」过滤会在取消归档时静默丢图标。使用者已明确该口径。

#### Scenario: 归档账户的图标不被回收

- **GIVEN** 账户 A 已归档且引用 `custom:u1`，无其他账户引用
- **WHEN** 在管理页点「清理全部未使用」
- **THEN** `u1.png` MUST NOT 被删除
- **AND** 取消归档 A 后图标仍显示

---

### Requirement: 共享不改变持久化与备份契约

本批 SHALL 零改表（DB version 14），`iconRef` 字段语义、
`custom:<uuid>` 文件命名、输出 `.png` 格式、
加密主备份 DTO 不携带图标、`.icons.zip` 可选伴随包、
全量 CSV 与恢复链路 SHALL 全部零改动。
多个账户指向同一 ref 的备份恢复 SHALL 与单账户一致。

**理由**：共享是引用层面的语义，不是存储格式变化；
把「加一个选择入口」做成「换一套持久化」会不必要地动备份链路。

#### Scenario: 共享后备份往返

- **GIVEN** A、B 共用 `custom:u1`，导出加密备份并勾选图标包
- **WHEN** 在另一设备恢复
- **THEN** A、B 都显示同一图标，且磁盘只有一份 `u1.png`
- **AND** 漏拷图标包仍只降级关联、不阻断数据恢复

## REMOVED Requirements

### Requirement: 换图标 / 删账户后无条件删除旧 custom 文件（第 111 批 3A）

移除原因：该口径建立在「一图标只属于一账户」的旧假设上，共享后会造成数据丢失。
改为 `deleteIfUnused` 引用计数出口；「落库成功才删」「取消 / 失败不删」
两条保护 MUST 保留。归档本 change 时 MUST NOT 把这条误合并进主 spec。
