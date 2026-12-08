## ADDED Requirements

### Requirement: 跨入口记录查看统一先详情后编辑

明细 Tab / 统计页下钻 sheet / 账户详情页 / 虚拟账本页四个入口，
点任一流水 SHALL 统一打开**只读「交易详情」页**，
MUST NOT 直接打开 `RecordEditorDialog`。
编辑 SHALL 降级为详情页右上角 `Icons.Filled.Lock`
「解锁进入编辑」这一个显式动作，MUST NOT 改成文字按钮或再加一枚按钮。

详情页 SHALL 由 `LedgerApp` 顶层的单一 `RecordDetailHost` 承载
（`if (detailRecordId != null)`，与 `if (showEditor)` 同级），
复用 `RecordDetailPage` 与 `DetailViewModel` 既有全部状态；
MUST NOT 新增 NavHost 路由、MUST NOT 切 Tab、
MUST NOT 向 `DetailViewModel` 注入筛选状态、MUST NOT 新建第二个 VM、
MUST NOT 复制第二套详情页或另做轻量只读 Dialog。
MUST NOT 翻第 45 批「不新增路由、列表让位等价二级页」的架构取向。

`RecordDetailHost` SHALL 用 `vm.rowById(recordId)` 取流水
（第 163 批现成方法），MUST NOT 逐行查库、MUST NOT 改 `DrillRow` 投影。
以下既有语义 SHALL 原样保留：
第 159 批动作弹窗盖在详情页之上且系统返回先关弹窗 / picker、
第 163 批 `relatedStack` 关联跳转后返回先回上一个详情页、
第 157 批退款日期 / 时间 picker 与 `AlertDialog` 互斥壳、
第 164 批从详情页进编辑仍以 `existing.copy` 保留 8 列关联、
`detailRevision` 让三份摘要在保存后即时刷新。
打开编辑器时 SHALL 先置 `detailRecordId = null`，MUST NOT 两层全屏叠盖。

四个入口参数名 SHALL 由 `onEditRecord` 统一改为 `onOpenRecord`
（原名字面是「编辑」，现在打开只读页，继续沿用会把语义写糊）；
`RecordDetailPage.kt` SHALL **零改动**：标题「交易详情」、
锁图标 / 删除图标、「报销 / 退款」「中奖返款」「返红包 / 赠送」
三个并列入口、四类关联记录整行可点，全部原样。
详情关闭 SHALL 回原页，MUST NOT 落到明细 Tab。

**理由**：使用者真机发现统计页点流水直接进编辑器，看不到关联交易、
也没有退款等操作入口；核查发现账户页与虚拟账本页同样跳过详情页，
只有明细 Tab 是「列表 → 详情 → 锁图标进编辑」。
第 69/125 批把「不禁止打开单条记录」写成「调用 openEditor」，
本批用顶层宿主同时满足「先查看」与「不切 Tab」两个约束。

#### Scenario: 统计页点行进详情且能操作退款

- **GIVEN** 统计页分类下钻 sheet 打开，其中一行是带关联的支出
- **WHEN** 点该行
- **THEN** sheet 关闭、显示「交易详情」只读页；四类关联可见可点；
      「报销 / 退款」可选日期与时刻；点锁图标才进表单
- **AND** 保存退款后三份摘要即时刷新，关联记录仍在

#### Scenario: 不切 Tab 且关闭回原页

- **GIVEN** 从统计页 / 账户详情页 / 虚拟账本页任一点开流水
- **WHEN** 查看当前 Tab 与路由
- **THEN** MUST NOT 发生 `navigate("detail")`，Tab 不变
- **WHEN** 关闭详情页
- **THEN** 回到点开它的原页，筛选 / 周期 / 币种状态不变

#### Scenario: 明细 Tab 零回归与关联返回栈

- **GIVEN** 明细 Tab 列表点一行，再点「关联记录」跳到另一条
- **WHEN** 用系统返回手势
- **THEN** 先回上一个详情页，再按一次才回明细列表，
      MUST NOT 直接退出 App 或跳到别的 Tab
- **AND** 动作弹窗 / 日期时间 picker 展开时返回先关该层

---
