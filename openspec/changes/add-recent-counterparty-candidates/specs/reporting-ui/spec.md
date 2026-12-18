# Delta for reporting-ui

## MODIFIED Requirements

### Requirement: 记一笔提供收款方与常用收款方补全

「记一笔」SHALL 在首屏提供收款方**无边框内联**自由文本输入；
系统 SHALL 从既有流水按**最近一次使用时间倒序**去重出常用收款方
（`GROUP BY counterparty ORDER BY MAX(timestamp) DESC, counterparty ASC`，
名称升序仅作同刻稳定兜底），并 SHALL 在**收款方输入框正下方**
提供一条 40dp 内联联想条：输入框为空时 SHALL 显示常用、有输入时 SHALL 改为
模糊联想（`LIKE` 匹配，同样按最近使用倒序），两者互斥共用同一条，
点一下 SHALL 填入输入框。系统 SHALL 不新增 DAO 方法，
SHALL 不按名称字母序作为主排序键、SHALL 不设时间窗淘汰。
联想条 SHALL 仅在输入框聚焦或有内容时出现，MUST NOT 常驻首屏、
MUST NOT 塞进 chips 弹层或「更多」面板（脱离输入上下文）。
明细行 SHALL 展示收款方。收款方 MUST NOT 建成账户、MUST NOT 引入复式分录。

系统 SHALL 允许长按候选项把该名字标为「不再推荐」，
隐藏名单 SHALL 只存 `LedgerPrefs`（SharedPreferences），
MUST NOT 进 Room / 备份 DTO / CSV / Migration、MUST NOT 触发余额重算。
常用与联想两条候选流 SHALL 共用 `CounterpartyCandidates.applyHidden` 唯一过滤出口，
隐藏 SHALL 保序、不重排、不去重（DAO 已去重）。
长按弹出的对话框 SHALL 同时列出已隐藏名单并允许点名字恢复；
隐藏 MUST NOT 删除或修改任何历史流水，仍可手动完整输入该名字并正常保存。
保存带新对方的流水成功后 SHALL 刷新常用列表，让该对方按最近使用进入前列。

**理由**：旧口径是「全历史去重 + 名称字母序前 20」，无时间条件、无淘汰，
导致多年不用甚至已关门的商家永远出现在默认候选里（第 175 批使用者反馈）。
第 60 批已撤过隐式频次排序（账户 quickOrder 取舍），收款方没有对应的显式排序页，
故采用最直观的「最近一次使用时间」；时间窗会让「偶尔一年去一次的店」也消失，
改由使用者长按显式隐藏。隐藏名单属偏好而非账本数据，沿用
`LedgerPrefs`「不进 Room / 备份 DTO / Migration」既有口径，不产生第二套真相源。

#### Scenario: 输入时联想同屏可见

- **GIVEN** 账本里已有「盒马」「地铁」
- **WHEN** 点收款方输入框并输入「盒」
- **THEN** 输入框正下方立刻出现「盒马」联想条，点一下填入
- **AND** 联想条与输入框同屏，MUST NOT 需要上滑或打开任何面板
- **AND** 匹配项按最近使用倒序，仍走本地 `LIKE` 模糊匹配

#### Scenario: 未聚焦不占空间

- **GIVEN** 刚打开记一笔、收款方输入框未聚焦且为空
- **WHEN** 查看首屏
- **THEN** 收款方行下方无联想条，MUST NOT 常驻一行 40dp 区域

#### Scenario: 最近使用优先

- **GIVEN** 对方 A 的最后一笔在三年前、对方 B 的最后一笔在昨天
- **WHEN** 点收款方输入框（空输入）
- **THEN** 常用候选里 B 在 A 之前
- **AND** DAO 按 `MAX(timestamp) DESC` 排序，无时间窗淘汰

#### Scenario: 长按隐藏与同框恢复

- **GIVEN** 候选条里出现「某已关门商家」
- **WHEN** 长按该项并确认「不再推荐」
- **THEN** 该名字不再出现在常用与联想条，历史流水一字不动，仍可手动输入并保存
- **AND** 再次打开对话框列出已隐藏名单，点该名字即恢复，候选按最近使用重新出现

#### Scenario: 隐藏名单不扩散

- **GIVEN** 已隐藏若干对方
- **WHEN** 导出加密备份 / 全量 CSV 包 / 账单周期核对 CSV
- **THEN** 三类导出结构与内容零变化，隐藏名单不出现在任何导出文件
- **AND** 换设备后名单不迁移，重新设置即可

#### Scenario: 新对方进入前列

- **GIVEN** 刚保存一笔带新收款方的流水
- **WHEN** 再次打开记一笔并聚焦收款方输入框
- **THEN** 该对方出现在常用候选前列
