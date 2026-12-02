# 任务（第 115 批 · 共用组件）

- [x] 核查：第 109 批只统一壳，账户类型 / 卡种 / 余额字段仍是两份手写代码
- [x] 抽 `AccountType.formLabel()` 短名 + `AccountTypeChips`：一行 4 个 weight 均分 + 全称图例
- [x] 抽 `CardKindChips`：三枚 weight 均分，两页一致
- [x] 抽 `AccountBalanceFields`：两输入框 + 两个 Decimal 键盘；两页均用 CardSurface + spacedBy(8.dp) 包裹
- [x] 新建页余额组从裸铺改卡片，消掉「挤在一起」
- [x] 新建页卡号后四位补 Number 键盘，缩小两页差异
- [x] `check_account_edit_form.py` 断言改语义（共用组件调用，不再扫切片找键盘）
- [x] 新增第 26 个静态脚本 `check_account_form_parity.py`，两个 workflow 注册
- [x] 版本 0.2.93 → 0.2.94；四件套 / project.md / 活文档 §7.95
- [ ] 真机：两页账户类型都是一行 4 个、右侧无空白、短名不截字
- [ ] 真机：新建页余额与额度两框有间距，和编辑页视觉一致
- [ ] 真机：两页金额弹小数键盘、卡号弹数字键盘
- [ ] 真机：切到信用负债后额度框出现且不挤；分组头仍显示「充值 / 储值卡」全称
- [ ] 真机：v0.2.93 覆盖安装零回归；账单周期选择器与历史账单零回归
