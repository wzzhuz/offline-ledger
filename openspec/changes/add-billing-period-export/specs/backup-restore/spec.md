# Delta for backup-restore

## ADDED Requirements

### Requirement: 账单周期核对 CSV 遵循 CSV 格式约定（第 173 批）

按账单周期查看逐笔页新提供的核对 CSV SHALL 遵循 `backup-restore`「CSV 格式约定」：
UTF-8 with BOM、金额列以「元」为单位保留两位小数、SHALL 注明 `currencyCode` 列，
并以 `\r\n` 换行、固定表头、逗号 / 双引号 / 换行按 CSV 规则转义。
该导出 SHALL 为本地明文单文件、由使用者经 SAF 自选位置，
App MUST NOT 主动上传到任何服务器、MUST NOT 为此申请存储权限；
本地导出文件为明文不构成隐私基线违规（6c-1 使用者澄清）。
本条 MUST NOT 改写「CSV 格式约定」既有 Requirement、加密备份口令加密、
全量 CSV 包 8 表口径与「不含分期计划 / 规则不迁移」契约、
`CsvCodec.HEADER` 16 列与 `CsvCodec.export()` 的 SHALL NOT 暴露到 UI 结论。

**理由**：账单周期核对 CSV 是 CSV 明文导出的同类复用（v1.1 分批计划已显式放行），
沿用既有格式约定可让使用者直接用 Excel 打开、也让沙盒侧解析无歧义；
另起独立格式会引入第二套 CSV 口径（`踩坑清单` §4.3 两份真相必然不同步）。

#### Scenario: 格式可解析且中文不乱码

- **GIVEN** 导出一份含中文账户名、收款方与带逗号备注的本期核对 CSV
- **WHEN** 用文本编辑器 / Excel 打开，或沙盒侧按 UTF-8 解析
- **THEN** 以 BOM 开头、中文不乱码、金额两位小数、`currencyCode` 列非空、
  带逗号与引号的字段不串列

#### Scenario: 数据流向由使用者控制

- **GIVEN** 使用者点导出并自选保存位置
- **WHEN** 写出完成
- **THEN** 文件只在该位置，App 无网络请求、未申请存储权限、未写公共目录
- **AND** 加密备份仍为口令加密，JSON 备份 MUST NOT 倒退成明文

#### Scenario: 旧 CSV 与全量包零回归

- **GIVEN** 装上新包
- **WHEN** 跑既有 CSV 模板样本、全量 CSV 包导出与重建、旧加密备份往返
- **THEN** 16 列表头、8 表口径、不含分期计划与规则不迁移契约全部零改动
