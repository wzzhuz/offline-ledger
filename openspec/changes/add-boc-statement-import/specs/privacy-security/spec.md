## ADDED Requirements

### Requirement: 中行流水导入全程本地且密码不进 App

「导入中行流水」SHALL 只读取使用者本机离线转出的 UTF-8 文本；加密 PDF 的查看密码、PDF 原文、中间文本文件 MUST NOT 进入 App 进程、Room、`SharedPreferences`、日志、加密备份、自动快照、全量 CSV 包或任何导出 DTO。App SHALL NOT 提供密码输入 UI，SHALL NOT 内置 PDF 解密 / 解析库，SHALL NOT 新增 Gradle 依赖。

本 change SHALL NOT 声明 `android.permission.INTERNET`，SHALL NOT 新增任何 `<uses-permission>`，SHALL NOT 引入广告 / 统计埋点 / 崩溃上报 / 远程配置 / 账号体系 SDK。文件读取 SHALL 沿用既有 `ContentResolver.openInputStream` + SAF，MUST NOT 申请存储权限。

**理由**：银行流水是高度敏感数据；「数据是你的」红线是「不默认上传且用户可控」。把解密留在使用者本机、App 只吃文本，是改动面最小、边界最清楚的一条。

#### Scenario: 密码无处可落
- **GIVEN** 使用者在本机用查看密码解出明文文本并导入
- **WHEN** 导出加密备份、自动快照、全量 CSV 包并逐项检查
- **THEN** 三者均不含密码、PDF 原文、中间文本；`SharedPreferences` 与日志亦无残留

#### Scenario: 隐私门禁零回归
- **GIVEN** `scripts/check_manifest_privacy.py` 与依赖审计
- **WHEN** 本 change 合入后跑 CI
- **THEN** `INTERNET` 仍为零、无新增 `uses-permission`、无新增 Gradle 依赖、无网络 SDK
