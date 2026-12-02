# 任务（第 118 批 · 明细筛选账户候选 + 时间模式显式化）

- [x] 核查：DetailViewModel 三份候选只在 init 查一次；记一笔每次 load 重查
- [x] 核查：resolveAllMonths 用 activeCount 隐式裁决；displayPeriodLabel 不看 allMonths
- [x] 1A：RecordFilter 默认值 false、resolveAllMonths 收成恒等、displayPeriodLabel 三态
- [x] 1A：applyFilter 直接尊重面板选择；clearField 保留时间模式（清 RANGE 回按月）
- [x] 1A：setTimeMode 保留其它筛选条件并递增 revision
- [x] 2A：顶部两枚「按月 / 全部」chip、全部态箭头改定位提示、标题如实显示
- [x] 3A：CategoryDao.observeAll / RecordDao.observeAllCounterparties Flow
- [x] 3A：DetailViewModel 三条 collect 替换一次性快照
- [x] 3A：筛选面板归档账户可见带角标；通用选择器 showArchivedBadge 默认 false
- [x] 3A：清范围回按月；面板时间说明按预设分化并写明模式独立
- [x] 新增 6 例 JVM 单测；修订 4 份旧单测的隐式裁决断言
- [x] 第 29 个静态脚本 check_detail_time_mode.py，两 workflow 注册
- [x] 版本 0.2.96 → 0.2.97；版本断言脚本全量同步
- [x] 四件套 / project.md / 活文档 §7.98 / 关于页机制速查

- [ ] 真机：恢复加密备份后不重启也能在筛选里选到账户
- [ ] 真机：归档账户可选且带「（已归档）」角标
- [ ] 真机：账户 + 按月组合生效，顶部 ‹ › 真换月且条件不丢
- [ ] 真机：切「全部」后标题显示「全部记录」、列表确实跨月，箭头只定位
- [ ] 真机：切回「按月」后范围被清、其它筛选条件仍在
- [ ] 真机：360dp 下两枚 chip 与筛选按钮不截字；v0.2.96 覆盖安装零回归
