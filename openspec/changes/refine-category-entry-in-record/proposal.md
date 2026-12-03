# 记一笔分类入口降级为 chip、chips 改两行、选择器一级分层

> **本文件是 change 的上下文入口。**
> 新会话只读这一份文件，就应当能还原本次改动的全貌，无需重新讨论。

## 为什么改

**背景**：`RecordEditorDialog` 第 52 批起在滚动表单区常驻 `FormRow("分类")`
+ 横向 `CategoryStrip` 快捷栏（中性圆 + 中文首字的一级，点开展开二级 chips）。
当时把「点一级即记」当作低摩擦的核心，并写进硬约束
「分类快捷栏 MUST NOT 收进面板」「分类快捷栏 SHALL 保留（低摩擦优点）」。

**使用者原话**：「因为我们现在做了自动记账和分类根据历史记录推断。
记一笔页面中分类已经变成一个低频操作了，而且记一笔中当前分类哪一行呈现的效果不好，
没有图标，只能展示有限的分类，还不如分类选择器好用。
考虑移除分类哪一行，将分类放到数字键盘上面的 chip 里面是不是更好，
当然当前 chip 已经太多个了，是不是改成两行」、
「分类选择器里面右侧如果是一级分类的是不是用一个边框之类的框出来，
方便和二级分类做出区分，不一定用边框，看下哪种方式合适」。

**问题本质**：分类由 `CategoryInference.pick()`（第 97 批按交易对方从历史推断）
与自动记账文本规则预填，已从高频变低频；常驻一行反而占首屏、无彩色图标、
横向滚动一屏只露几个。而 `CategorySelectDialog` 是彩色 4 列网格 + 左侧分组导航，
比快捷栏好用。第二件事是共享网格里 `CategoryTile` 没有 level 字段，
右侧在「全部一级」与「选中某组」两种状态下都会出现一级，与二级渲染完全一致。

## 做什么

1. 删 `FormRow("分类")` 与 `CategoryStrip`；分类降级为**键盘上方第 1 行 chip**，
   点开既有 `AllCategoriesDialog`，选中即回填关闭。转账态不出现分类 chip。
2. chips 由单行 7 枚挤 316dp 改**固定两行**：第 1 行 账户 / 分类 / 备注，
   第 2 行 优惠 / 分期 / 标签 / 模板；每行各自按权重分配，转账态仍是 4 枚。
3. `CategorySelectDialog` 右侧网格里一级用**极浅底色 + 名称 SemiBold/主色**区分；
   `CategoryTile` 加默认 `false` 的 `isRoot`，仅 `CategorySelectSheet.tileOf()` 传 `c.level == 0`，
   其余 3 个 `CategoryIconGrid` 调用点零回归。
4. 翻转第 52 批两条书面决策并留痕；`reporting-ui` 四处活约束 MODIFIED，
   `category-stats` 追加两条 Requirement；`check_record_layout.py:69` 硬断言翻转；
   新增第 33 个静态脚本 `check_category_entry_refine.py`。

## 不做什么

- ❌ 不改 `CategorySelectDialog` 的只读契约（点选即回填 / 无输入框 / 无保存按钮 / 无写库路径）、
  `columns = 4`、`allowAll`、搜索跨组平铺、第 57 批 Q3A 的裸名口径。
- ❌ 不改 `CategoryQuickCandidates` 纯 JVM 出口、ViewModel 的 `selectRoot` / `selectCategory`、
  自动记账与历史推断的预填逻辑。
- ❌ 不给分类 chip 用彩色 Tabler（沿用第 55/56 批「记一笔中性圆 + 首字」），
  不用边框 / 角标 / 父级前缀做一级区分。
- ❌ 不动账户模板、备份 DTO / 信封、表结构、`AppDatabase.version` / `Migrations.ALL`、
  统计口径、`TRANSFER` 逻辑、4 Tab、三条铁律、设置一级 7 张卡。
- ❌ 零新增 Gradle 依赖 / 权限 / `INTERNET`；零改表。

## 对齐结论（阶段 0 已确认）

> 五项齐全才进入写作；Q4/Q5 使用者答「按推荐来」。

1. **要解决什么**：分类从常驻一行降为低频 chip 入口，两行 chips 不再截字；
   选择器里一级可一眼和二级区分。
2. **范围边界**：改 `ui/record/RecordEditorDialog.kt`、
   `ui/components/CategoryIconCatalog.kt`、`ui/components/CategorySelectSheet.kt`、
   1 条硬断言 + 1 个新静态脚本、两份主 spec、本 change 四件套；
   不改预填逻辑、共享网格默认行为、其它三处调用点、统计与备份。
3. **关键约束**：分类 chip 点一下直接开弹层，MUST NOT 新增第三层入口；
   转账态无分类 chip；每枚 ≥40dp 点击区；两行各自算权重；
   删首屏分类行省下的高度 MUST 大于两行 chips 增加的高度；
   `isRoot` 默认 `false` 保证零回归；稳定版前口径保持不动；CI 全绿不替代真机。
4. **验收标准**：全新库记一笔无分类行、分类 chip 能开选择器并回填；
   360dp 窄屏两行 chips 账户与分类都不截字、键盘与保存按钮在屏内；
   分类未预填时点选次数不超过改造前；选择器「全部一级」16 格全浅底加粗、
   选中某组仅第一格浅底；其余 3 处网格视觉零回归；静态脚本 + CI 全绿 + 真机。
5. **被否决方案**：保留分类行只换图标（没解决低频与横向只露几个）、
   chips 继续单行挤 7 枚、分类做成底部 sheet（多一层）、
   一级用整圈边框 / TopEnd 角标 / 父级前缀、共享网格无条件改样式。
   一句话结论：**所有会覆盖用户既有交互次数或在共享组件上无条件生效的方案均被否决**，
   完整表格见 `design.md`。

## 影响范围

**触及的 spec 模块**：`reporting-ui`（4 份 MODIFIED + 1 份 ADDED）、
`category-stats`（2 份 ADDED；清单 v5 与字段同步由另两个 change 承接）。

**是否需要重新安装包**：否（零改表，可直接覆盖 v0.2.100）。
本轮使用者明确按测试数据口径用卸载重装验收，但代码本身不要求清库。

**是否会丢数据**：否。只改 UI 呈现与一个默认关闭的渲染标志。

**行为变化**：分类不再常驻首屏；需要改分类时点第 1 行 chip。

## 与项目铁律是否冲突

对照 `openspec/project.md` 检查：
- [x] 不违反三条铁律（数据是你的 / 账要算得准 / 记账不能变慢）
- [x] 不涉及「已确认不做」清单中的功能
- [x] 无冲突

**补充说明**：本批显式翻转第 52 批「分类快捷栏 MUST NOT 收进面板」，
理由是前提（分类是高频操作）已变；翻转记录写在
`record-category-picker-and-root-select/design.md` 与本 change `design.md`，
不静默改代码。
