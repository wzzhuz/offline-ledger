# Delta for backup-restore

## ADDED Requirements

### Requirement: 图标导入格式扩展不改变备份与私有文件契约

尽管输入新增 JPG / WebP，本机自定义图标 SHALL 仍统一落盘为
`filesDir/account-icons/<uuid>.png`（`Bitmap.CompressFormat.PNG`）。
`AccountCustomIcons.listRefs` SHALL 仍只枚举 `.png`，
`load` / `delete`、导出到文件夹的可选 `.icons.zip` 明文伴随包、
以及孤儿文件清理 SHALL 零改动。

加密主备份 DTO SHALL 继续不携带图标文件；
漏拷图标包 SHALL 只降级关联、不阻断数据恢复（沿用第 134 批口径）。

**理由**：使用者第 4 点一贯强调「数据库架构定义清晰」；
输入格式是 UI 层变化，持久化格式与备份链路必须保持单一，
否则旧 `custom:` 引用与跨设备恢复会静默丢图标。

#### Scenario: 跨设备恢复旧图标包

- **GIVEN** 旧版本导出的加密备份 + 同目录 `.icons.zip`
- **WHEN** 在新版本恢复
- **THEN** 账户图标照常显示，MUST NOT 因新增输入格式而改变读取路径

#### Scenario: 新导入的 JPG 也能随包带走

- **GIVEN** 用 JPG 导入的图标
- **WHEN** 导出到文件夹并勾选图标包
- **THEN** 包内仍是 `.png` 文件，恢复后与预置图标并排观感一致

## MODIFIED Requirements

### Requirement: 图标为可选增强（第 134 批）

**变更**：仅补充「输入格式三选一、输出格式唯一」的说明，
第 134 批「不进加密主备份 / 可选伴随包 / 漏拷只降级」三条约不变。
MUST NOT 因本次扩展把图标塞回加密主 DTO。

#### Scenario: 主备份仍不含图标

- **GIVEN** 仅导出加密主备份（不勾图标包）
- **WHEN** 在另一设备恢复
- **THEN** 图标按账户名自动推断，MUST NOT 崩溃或空白
