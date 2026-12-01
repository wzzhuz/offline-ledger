# Tasks

- [x] 1A 活跃卡片（进度条 + 次级展开）+ 已完成紧凑表格式一行、默认折叠
- [x] 2A `RecordDao.recordBriefsByIds` 按 id 批量反查交易摘要
- [x] 2A `accountRecords` 改用完整 `RecordRow` 投影；`RecordRowCard` 抽共用
- [x] 2A 内嵌流水 200 → 10 条，「查看全部流水」置顶于汇总卡
- [x] 3A 汇总大卡（4 指标）+ 四模块独立 `SectionCard` + 小节标题
- [x] 4A 不加按账户月度聚合 SQL
- [x] 完成判定 `InstallmentMath.isCompleted = settled || remaining<=0`
- [x] 3A `InstallmentCodec.pruneCompleted` 纯 JVM 清理出口 + 二次确认弹窗
- [x] JVM 单测：完成判定 / 清理后对账不变 / 编码往返
- [x] 主 spec MODIFIED 1 条 + ADDED 1 条；归档四件套；project.md / 活文档 §7.86
- [x] 静态脚本 17 → 18，两个 workflow 注册 `check_account_detail_ia.py`
- [x] 版本 0.2.84 → 0.2.85（4 处断言 + build.gradle.kts 同步）
- [ ] 真机：5 笔分期含 3 笔完成，首屏不炸、已完成默认折叠
- [ ] 真机：活跃卡片显示交易名 + 日期 + 总额，展开后次级字段齐全
- [ ] 真机：一键清理已完成后对账不变、导出备份不再带这 3 笔
- [ ] 真机：最近 10 条流水与明细页同口径、点行进编辑、查看全部筛选正确
- [ ] 真机：隐藏金额时汇总卡两行同步遮蔽；360dp 四指标不截字
