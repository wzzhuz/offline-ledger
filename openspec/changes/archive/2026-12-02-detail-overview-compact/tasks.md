# 任务（第 120 批 · 明细顶部概览区压缩）

- [x] 核查：showMonthOverview 要求 activeCount()==0，currencyCode 计入其中 → 币种行是死分支
- [x] 核查：概览态 timeSummary 与顶部标题重复；隐藏态 timeSummary 是唯一补充信息出口
- [x] 删概览态币种说明行与 timeSummary 行
- [x] 隐藏态保留一行 timeSummary，去掉其筛选按钮
- [x] 标题改 widthIn(max=160.dp) 自适应 + Spacer(weight(1f))，移除 TextAlign
- [x] 筛选按钮上挪到标题行，全局恰好一处；⋮ 仍在最右
- [x] 新增 OverviewAmount：一行三等分，labelSmall + titleSmall/SemiBold，走 formatCents
- [x] 新增 3 例 JVM 单测锁死「概览可见 ⇒ 币种必为 null」
- [x] 第 31 个静态脚本 check_detail_overview_compact.py，两 workflow 注册
- [x] 版本 0.2.98 → 0.2.99
- [x] 四件套 / project.md / 活文档 §7.100

- [ ] 真机：360dp 标题组、筛选按钮、⋮ 三者不截字不重叠
- [ ] 真机：三数一行金额不 ellipsis，隐藏金额时三数同步遮蔽
- [ ] 真机：自定义范围 / 统计下钻态隐藏态说明行仍可见且筛选按钮在标题行
- [ ] 真机：两种态标题行完全一致，顶部整体高度明显变矮
- [ ] 真机：v0.2.98 覆盖安装零回归
