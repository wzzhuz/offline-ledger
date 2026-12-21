# Delta for reporting-ui

## ADDED Requirements

### Requirement: 数据与备份页按语义成组呈现

设置页「数据与备份」二级页 SHALL 按四段语义组织既有入口，段与段之间 SHALL
由**组界粗线**分隔，组内 MUST NOT 再出现与组界同等权重的横线；
MUST NOT 新增分组小节标题、MUST NOT 新增或删除入口、MUST NOT 改变入口顺序、
route 字符串与导航层级。

- 四段 SHALL 依次为「备份与恢复（含导出图标开关）/ CSV 包 / 明文与第三方导入 /
  已删数据与维护」；
- 组界线 SHALL 由全站分割线单一来源 `ListDivider` 的 `strong` 形态提供
  （更粗 / 更深），组界线数量 SHALL 为段数 − 1（3 条），组内细线 SHALL 弱化或移除；
- `ListDivider` 默认形态 SHALL 保持 1dp / 中性色低透明度不变，
  全站既有调用点外观 MUST NOT 因本能力改变；
- 分割线分级 SHALL 由静态契约守护，MUST NOT 在页面内另画一遍 `Box(height(1.dp))`。

**理由**：使用者反馈「导出加密备份和从文件恢复是成组的，csv 也有成组的，现在每个条目直接用一条横线分割」。
代码注释早已按四段排序，缺的是视觉权重分级。第 95 批补组标题被判「冗余信息更多了」、第 96 批撤标题理层级，
本能力用线的层级表达成组，零新增文字、零导航深度、零 route 改动（§7.76 坑 1/坑 6）。

#### Scenario: 四段之间恰有三条组界粗线
- **GIVEN** 打开设置 Tab 的「数据与备份」二级页
- **WHEN** 自上而下查看 12 张行式卡与 1 个开关
- **THEN** 四段之间恰有 3 条组界粗线，组内不再出现同等权重的等权横线
- **AND** 卡片顺序、文案、入口数量、route 与返回路径一字不变

#### Scenario: 不加分组标题也不升三级菜单
- **GIVEN** 设置一级 7 张卡与 `check_settings_menu.py` 的既有断言
- **WHEN** 本能力落地后跑静态检查
- **THEN** 一级仍无 `SectionTitle`、7 张卡与全部 route 仍在
- **AND** 导航深度不增加，「数据与备份」仍是一级卡进入的二级页

#### Scenario: 深浅色与金额隐藏不受影响
- **GIVEN** 使用者已开启深色模式或金额隐藏
- **WHEN** 组界粗线与组内卡片渲染
- **THEN** 沿用既有中性色语义与排版 token，MUST NOT 新增强行配色或绕过金额隐藏口径

### Requirement: 筛选面板分段与月份说明归位

筛选面板 SHALL 按「时间 / 条件 / 文本」三段组织全部维度，段界 SHALL 用组界粗线、
段内 MUST NOT 行行画分割线；**面板 MUST NOT 承载时间模式说明小字**（第 183 批显式翻转
本条此前的措辞，见「口径翻转留痕」）。四枚快捷段的语义与「时间模式独立于其它筛选条件，
不会被自动改写」SHALL 由 `AppFacts.MECHANISMS` 的既有「明细时间模式」条目承载，
经「设置 → 关于 → 机制说明 → 明细时间模式」整行可点详情页以 `bodyLarge` 呈现。

- 分割线 SHALL 由 `ListDivider` 单一来源按 `strong` 分级提供，
  行组件 MUST NOT 各自调用自己的细线组件；标题下细线与底部按钮行 SHALL 保留；
- 当前时间模式 SHALL 由 `FilterChip.selected`、顶部 `displayPeriodLabel()` 的
  「全部记录」与 `DateRangeRow` 的起止值表达，MUST NOT 再塞任何说明文字；
- 三段 MUST NOT 改变筛选条件清单、`activeCount()` / `applyFilter` / `clearFilter`、
  面板回填、`FilterValues` 构造、时间快捷段语义与 `timePreset()`、
  picker / `TagFilterSheet` / 日期 UTC 锚点；MUST NOT 新增「更多」入口；
- `AppFacts` MUST 仍是文案单一真相，MUST NOT 新增关于页条目、分区或路由。

**理由**：使用者第 182 批反馈「不同输入框之间边缘线挤在一起，还掺杂着月份选择说明」。
根因是主体 4 条细线 + 三个行组件各自尾部细线 + 输入框自带边框叠加，
且说明文字没有归属段；当时把说明**归位**到时间快捷段末尾解决了「插队」。
第 183 批使用者进一步反馈「先搞懂怎么使用 app，后面也不需要每次看了……一坨小字没看懂」：
说明属于一次性学习信息而非每次操作的状态反馈，故搬进关于页已有机制条目，
第 41 批「默认值就是行为契约」要求删了 MUST 补，不能只删不补。

#### Scenario: 打开面板看分段
- **GIVEN** 6.73 寸竖屏、账户 10 个以上、二级分类 20 个
- **WHEN** 打开明细页组合筛选面板
- **THEN** 时间 / 条件 / 文本三段由组界粗线分开，段内无重复细线
- **AND** 全部维度一屏可见、边缘线不再与输入框边框贴在一起

#### Scenario: 说明不在面板、关于页可查（第 183 批修订）
- **GIVEN** 时间模式为「按月」「全部」或自定义范围
- **WHEN** 打开筛选面板，再进入设置 → 关于 → 机制说明 → 明细时间模式
- **THEN** 面板时间快捷段只有四枚 chip 与段界粗线，MUST NOT 出现模式说明小字
- **AND** 关于页详情页可读出四枚快捷段各自的语义、自定义范围态与
  「时间模式独立于其它筛选条件，不会被自动改写」，文案只来自 `AppFacts.MECHANISMS` 同一条目

#### Scenario: 条件语义零回归
- **GIVEN** 已设置金额区间 20–100 元与某标签
- **WHEN** 关闭面板后再次打开并点「应用」
- **THEN** 回填值与筛选结果不变
- **AND** 清空筛选 / 切月 / 时间快捷段行为与既有口径一致


---

## MODIFIED Requirements

### Requirement: 筛选面板统一网格与紧凑输入框

筛选面板 SHALL 用统一的「固定 52dp 标签列 + 值 + 指示器」**单一行壳**组织全部维度，
同区域 MUST NOT 混用 filled 与 outlined 输入框；文本输入 SHALL 为**无外框输入**放进同一行壳，
行内容高度 SHALL 落在同一量级，可点区域 SHALL ≥ 40dp。选项数量较多的维度
（账户 / 一级 / 二级分类 / 标签）SHALL 通过整行点击打开既有的带搜索全量单选弹层或专用浮层，
MUST NOT 用横向滚动或多列纵向排列把面板高度做成随选项数增长。
输入 SHALL 用 `placeholder` 而非浮动 `label`，placeholder 与输入文字 SHALL 同字号；
行壳高度 SHALL 用 `heightIn(min = 40.dp)` 调整，MUST NOT 用固定 `height` 导致占位文字被裁切，
MUST NOT 用 `BasicTextField + DecorationBox` 自绘紧凑输入框，
MUST NOT 给 `String` 版 `OutlinedTextField` 加 `contentPadding` 命名参数；
焦点可见性 SHALL 由行壳底线转语义色承担，清空 SHALL 复用既有 `clearIcon`。
日期条件 SHALL 通过日期选择器点选，MUST NOT 要求用户手工输入 `YYYYMMDD`；
日期读写 SHALL 用 UTC 锚点往返，MUST NOT 因设备时区串一天。

#### Scenario: 维度一屏可见
- **GIVEN** 6.73 寸竖屏、账户 10 个以上、二级分类 20 个
- **WHEN** 打开筛选面板
- **THEN** 全部维度一屏可见、无需上滑
- **AND** 各维度左边界对齐、行高量级一致、输入框与选择行无大小落差

#### Scenario: 输入框聚焦
- **GIVEN** 用户点击金额区间 / 备注 / 交易对方输入区
- **WHEN** 进入编辑态
- **THEN** 无外框撑高、placeholder 完整不裁切、行壳底线随焦点转语义色
- **AND** 字号与网格内其他文字一致、清空图标可用

#### Scenario: 长名称与日期
- **GIVEN** 账户名为「XX银行0101」且用户要选 2026-11-16
- **WHEN** 打开账户单选弹层与日期选择器
- **THEN** 账户名完整显示、日期选中后写入的 `localDate` 与显示日期是同一天

#### Scenario: 筛选值回填
- **GIVEN** 用户已设置金额区间 20–100 元
- **WHEN** 关闭面板后再次打开并点「应用」
- **THEN** 两个输入区仍显示 20.00 / 100.00
- **AND** 金额条件不被静默清空

**理由**：第 11 批已把「固定 `height` 裁字 / 浮动 label 撑高 / 横滚 / 多列纵排」
一次性收口，但当时 `CompactField` 仍是 `OutlinedTextField`（默认 56dp 带外框），
与 40dp 纯行形成「输入框很大、账户 / 分类 / 标签选择又比较小」的残留落差，
且边框与行细线叠加。本批按使用者确认的「输入去边框 + 统一行壳」改写完整文本，
沿用已验证的 `heightIn(min)` / placeholder-only / UTC 锚点口径，
不重试 §3 T1/T3 已证伪路径（第 137 批「复用已验证的 API 形状」）。

## 口径翻转留痕（第 183 批，2026-12-21）

本条活跃 delta 原写「时间模式说明 SHALL 收进时间快捷段块内作为段末一行小字」
「文案 MUST NOT 改动」，并配「月份说明归位」Scenario。第 183 批使用者反馈
「感觉不如放到关于里面去说明，先搞懂怎么使用 app，后面也不需要每次看了。
当前呈现的说明也不多，而且一坨小字在那边，我也没看懂」，结论翻转为
**面板不承载说明、语义由关于页机制速查承载**。

- 被翻转的旧结论：说明小字 MUST 留在筛选面板时间快捷段末尾且文案一字不改；
- 翻转后的单一真相入口：`AppFacts.MECHANISMS` 的「明细时间模式」条目 →
  `AboutScreen` 机制说明 → `AboutDetailScreen` 的 `bodyLarge`；
- 本条正文与 Scenario 已当场修订，`openspec/specs/reporting-ui/spec.md` 中
  第 182 批合并进来的同名 Requirement 正文整块替换，`check_filter_sheet_grid.py`
  的「锁说明文案一字不改」断言同步翻转为「锁面板无说明」；
- 本 change 的 `design.md` / `tasks.md` 亦补同一留痕。新能力一律用新标题 ADDED
  （见 `polish-filter-help-keyword-transfer-row`），MUST NOT 复用 MODIFIED 标题打架。
- 依据：活文档 §7.119「活跃 delta 撞 Requirement 必须当场修订 + 留痕」、
  §7.120「当场修订正文 + 翻转静态断言 + 留痕」。归档时本条即翻转后口径，
  MUST NOT 把主 spec 写回旧契约。
