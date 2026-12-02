# 任务（第 119 批 · 年粒度箭头 + 顶部 ⋮ 收口）

- [x] 核查：switchMonth 恒 shift(±1)；setTimeMode 强制归回 MONTH；TimeModeChips 文案固定「按月」
- [x] 1A：RecordFilter.switchStep() + VM 按粒度乘步长 + 箭头提示按粒度拼接
- [x] 1A：YearMonthPickerDialog 加 yearMode（年份网格直跳、不受空月禁用）
- [x] 2A：DetailTimeMode 枚举 + timeMode() / withTimeMode() 纯函数
- [x] 2A：ALL 保留 granularity；timeSummary 明写「按月 / 按年」
- [x] 3A：标题行删两套 chip 与独立图标，改 ‹ 标题▾ › ⋮
- [x] 3A：⋮ 收时间模式三态 / 虚拟账本菜单项 / 清空筛选
- [x] 3A：VirtualBookSwitcherMenuItems + LedgerApp 换接，避免菜单套菜单
- [x] 4A：筛选条件 chips 行删「清空」，保留逐枚 ✕
- [x] 新增 6 例 JVM 单测；修订上批脚本的箭头 / chip 断言
- [x] 第 30 个静态脚本 check_detail_top_ia.py，两 workflow 注册
- [x] 版本 0.2.97 → 0.2.98；关于页机制速查同步
- [x] 四件套 / project.md / 活文档 §7.99

- [ ] 真机：按年点 ‹ › 变 2025 年且列表跟着换、标题 ▾ 能跳任意年
- [ ] 真机：按年 → 全部 → 按年 不被打回按月，其它筛选条件仍在
- [ ] 真机：自定义范围态 ⋮ 三项不勾、提示可读，选模式后范围被清
- [ ] 真机：⋮ 里虚拟账本能切 / 能进管理页，清空筛选生效
- [ ] 真机：360dp 标题不截字；加 3 个筛选条件后顶部仍不炸
- [ ] 真机：v0.2.97 覆盖安装零回归
