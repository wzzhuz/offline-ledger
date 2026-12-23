# backup-restore delta（unify-record-links）

## MODIFIED Requirements

### Requirement: 关联随备份与全量 CSV 往返
加密备份与全量 CSV SHALL 以 `LINK_GROUPS` / `LINK_MEMBERS` 两段、
用 `groupKey` + `rowKey` 承载关联，MUST NOT 依赖自增 id。

**理由**：导入后 id 会重排；行键映射是项目既有成熟机制。

**Scenario: 新格式往返**
- GIVEN 若干关联组与成员
- WHEN 导出新 CSV 再导入
- THEN MUST 组、成员、role、status 全部还原且不重复创建

### Requirement: 旧格式一次性自动转换
导入器 SHALL 在一处集中转换旧 5 个关联列为组与成员，用户 MUST NOT 手工改 CSV。

**理由**：这是 DB 21 卸载重装后的唯一迁移入口，必须可核查、可回退。

**Scenario: 旧 CSV 导入**
- GIVEN v0.2.176 导出的全量 CSV，records 段含旧 5 列
- WHEN 在 v0.2.177 导入
- THEN MUST 四类关联完整还原，且导入器此后只见关联表

**Scenario: 旧加密备份导入**
- GIVEN v0.2.176 导出的加密备份
- WHEN 在 v0.2.177 导入
- THEN 走同一转换器，结果与旧 CSV 通道一致

### Requirement: 显式版本守卫与回退
新版导出的文件 SHALL 带版本标记，旧版 App MUST 拒绝读并给可读提示；
新版 MUST 能读旧版文件。

**理由**：升级失败时可装回旧版用留存的旧格式备份恢复。

**Scenario: 旧版读新文件**
- GIVEN v0.2.177 导出的新格式备份
- WHEN 用 v0.2.176 打开
- THEN MUST 拒绝导入并显示可读提示，账本不被破坏

### Requirement: 删除与恢复不丢关联
删除记录时成员行 SHALL 保留，回收站恢复后关联 MUST 自动还原。

**理由**：现行 Trash 靠逐字段同步，收编后关联表是唯一真相，不应因删一条记录丢组关系。

**Scenario: 删除再恢复**
- GIVEN 一条 INVESTMENT_LOT 组内取回记录
- WHEN 删除后从回收站恢复
- THEN MUST 该记录仍在同一组且 role 与 sortOrder 不变
