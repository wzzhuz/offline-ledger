# 任务

- [x] 9 处 `ORDER BY` 统一 `localDate DESC, timestamp DESC, id DESC`
- [x] 新增 `core/time/RecordTimeText.kt`（纯 JVM）+ `RecordTimeTextTest` 3 例
- [x] `RecordDetailPage` 按类型整块渲染；时间走 `RecordTimeText`；清理未用 import
- [x] 附加金额三行按类型收紧；通用字段改为有值才显示
- [x] 新增 `scripts/check_record_order.py` 并注册 `build.yml`（10 空格缩进）
- [x] 主 spec 2 条 Requirement + 4 Scenario；`project.md`、活文档 §7.79
- [x] 版本号 0.2.77 → 0.2.78；15+1 静态检查本地全绿
- [ ] 真机：同日三笔按时间从晚到早、补记不靠 id 猜时间、账户/分类/标签明细顺序一致
- [ ] 真机：自动记账笔显示 `17:45:47`、手动笔仍 `17:45`；支出详情无转入账户行、
      转账详情两账户都在、编辑态改类型字段完整
