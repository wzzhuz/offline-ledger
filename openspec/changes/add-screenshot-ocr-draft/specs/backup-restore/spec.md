# Delta for backup-restore

## ADDED Requirements

### Requirement: 截图原图与 OCR 中间产物不进任何备份

截图 OCR 链路中的原图 Bitmap、降采样副本、ONNX 会话中间数组、
识别文本与 `OcrResult.boxes` SHALL NOT 进入加密备份信封、
`.icons.zip` 伴随包、全量 CSV、`LedgerPrefs` 持久化项或 SAF 导出。
`importSource` 与 `sourceId` 仍 SHALL 按既有口径随流水落库，
MUST NOT 因截图来源新增备份 DTO 字段、全量 CSV 列或表结构变更。
识别文本若需展示，SHALL 沿用「自动记账原文只在内存」口径，
退出 Activity 后 MUST NOT 可从备份或文件中恢复。

本批零改表（`AppDatabase.version = 14`）、零改备份 DTO、
零改全量 CSV 表头、零改恢复链路；`v0.2.131` SHALL 可直接覆盖安装。
既有加密备份与全量 CSV 往返 MUST 零回归。

**理由**：截图比纯文本携带更多个人信息（卡号尾号、商户全称、余额），
且 OCR 中间产物体积大、无长期价值；把它们排除在备份之外，
同时避免为了存图去改备份格式，是隐私与架构双重最小改动。

#### Scenario: 覆盖安装与备份往返

- **GIVEN** `v0.2.130` 上已有账本、自定义图标与文本规则
- **WHEN** 覆盖安装 `v0.2.131` 并导出加密备份再恢复
- **THEN** 流水、图标引用、规则覆盖层逐项一致
- **AND** 备份信封里不含任何截图文件或 OCR 原文

#### Scenario: 备份格式零变化

- **GIVEN** 实现轮加入 OCR 依赖
- **WHEN** 核对 `BackupPayload`、全量 CSV 表头与 `schemaVersion`
- **THEN** 与 `v0.2.130` 逐字节一致
- **AND** `check_full_csv.py` / `check_complete_backup_payload.py` PASS

#### Scenario: 误把原图写进私有目录并备份

- **GIVEN** 有人把截图存进 `filesDir` 并加进备份伴随包
- **WHEN** 跑 `check_screenshot_ocr.py`
- **THEN** 返回非 0 并指出「MUST NOT 产生用户可见缓存文件或备份副本」

## 实现口径修订（2026-12-06，使用者确认后）

模型与 SDK 源码随包，零改表（DB version 14）、零改备份 DTO / 全量 CSV；`v0.2.131` 可直接覆盖安装。

本补充与上方 Requirement 冲突时，以本补充为准；详见 `design.md` §11 与 `tasks.md` §12。

## 主线封存修订（第 156 批，v0.2.133）

使用者真机确认 OCR 提升有限，主线封存能力：本 delta 描述的完整 OCR
行为**不再是 main 的现行行为**，仅作为存档分支
`archive/screenshot-ocr-full` 的设计档案保留。
main 现行契约 = `scripts/check_screenshot_ocr.py`（接口与护栏保留、
零 OCR 依赖）；启用步骤见 `docs/OCR封存与启用.md`。
本补充与上方 Requirement 冲突时，以本补充为准。
