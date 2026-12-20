# Delta for privacy-security

## ADDED Requirements

### Requirement: 操作结果态只读且不外带数据

设置页结果态（对话框内容、单行摘要、`details` 清单）SHALL 为纯展示态：
MUST NOT 写入 Room、MUST NOT 进加密备份 / 全量 CSV / 自动快照 / 日志落盘，
MUST NOT 触发通知、MUST NOT 申请 `POST_NOTIFICATIONS`，MUST NOT 新增 `INTERNET`。

关闭 / 取消 / 重开结果对话框 SHALL NOT 触发任何数据库写、`DataRefreshBus` 事件或
账户期初 / 起算日改写；`message` / `error` 仍是内存中的 ViewModel 字符串。

**理由**：本批是「反馈怎么显示」的收口，不是新数据源；错误清单里可能含账户名、
卡号尾号与金额，只应在当前屏幕上给用户看一遍，不该变成第二份可导出副本。
零改表（DB 仍 17、`Migrations.ALL` 仍空）、零新增依赖与权限。

#### Scenario: 反复开关对话框账本零改动
- **GIVEN** 结果对话框显示 14 行错误明细
- **WHEN** 反复关闭、从「最近结果」重开、再返回设置页
- **THEN** 账本零改动、期初与起算日不变、无新增备份 / 快照 / 日志文件、无通知、无网络请求
