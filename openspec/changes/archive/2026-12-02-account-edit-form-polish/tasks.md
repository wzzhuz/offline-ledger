# 任务（第 109 批）

- [x] `EditAccountDialog` 改近全屏 `Dialog` + `Surface(fillMaxSize)` + TopBar + 全页 `verticalScroll`
- [x] 五组分组标题与 `CardSurface` 圆角卡，复用 `AssetFormSectionTitle`
- [x] TopBar + 底部两处保存（52dp 拇指区），与新建页逐字一致
- [x] 币种改「当前值 + ›」行 + `BottomPickerSheet`（即时写 state / 点空白关闭）
- [x] 预置图标网格默认收起、去内层 180dp 滚动
- [x] 卡号 / 期初 / 信用额度数字键盘；类型与卡种 chip `weight(1f)` 均分
- [x] 版本 0.2.87 → 0.2.88（gradle + 6 个脚本断言同步）
- [x] 静态脚本 20 → 21，`build.yml` / `release.yml` 注册；四件套 / 主 spec / project.md / 活文档 §7.89
- [ ] 真机：360dp 窄屏五组不截字、键盘弹起能滚到信用额度、图标展开不压住保存
- [ ] 真机：币种 sheet 点空白关闭且值不回滚、系统返回键先关 sheet 再关表单
- [ ] 真机：资产页 ⋮ 与账户详情页 ⋮ 两个入口零回归，编辑后余额重算正确
- [ ] 真机：v0.2.87 覆盖安装零回归
