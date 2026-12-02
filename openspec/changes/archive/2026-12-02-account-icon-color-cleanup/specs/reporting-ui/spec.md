# Delta spec：自定义账户图标（第 111 批）

## MODIFIED Requirement: 自定义账户图标导入口径

`AccountCustomIcons.import` SHALL **保留原始颜色**，MUST NOT 再把
`a>0` 像素覆写成单一中性深灰。预制 26 个与自定义图标 SHALL 走相同的
`tint = Color.Unspecified` 渲染路径，观感一致。

导入 SHALL 只收透明底纯图形 PNG，`require(transparent > 0)` 保持不变；
SHALL 检测并**明确拒绝**自带白圆底 / 大面积白底的图片
（bbox 覆盖率 ≥ 0.80 且近白像素占比 ≥ 0.40），提示「别自带圆底，
App 会自动补 128×128 白圆底」。MUST NOT 静默自动抠白底。

> 修订注记：第 82 批「导入图形统一染成中性深灰单色剪影」与
> 第 110 批 3A「保持染灰、只补文档」两条口径，以本条为准。

#### Scenario: 白圆底输入被拒绝
- **GIVEN** 用户选一张 128×128 自带白圆底的彩色 PNG
- **WHEN** 确认导入
- **THEN** 不生成图标，显示可读提示要求透明底纯图形
- **AND** 原有图标引用不变

## ADDED Requirement: 本机图标删除与孤儿清理

编辑账户表单 SHALL 在 `iconRef` 为 `custom:` 时提供「移除本机图标」。
换图标 / 点自动 / 点预置 / 点移除 SHALL 只**收集**旧 ref，
MUST NOT 当场删文件；SHALL 在 `onConfirm` 成功后由调用方执行删除。
取消或保存失败 MUST NOT 留下「文件已删、iconRef 仍指向 custom」的悬空引用。

删除账户成功后 SHALL 同步清理该账户的 custom 图标文件。

## ADDED Requirement: 账户图标集中管理

「记账配置」二级页 SHALL 含第六项「账户图标」，打开独立页列出
`filesDir/account-icons/` 全部 custom 文件与其引用账户。
被账户引用的文件 MUST NOT 直接删（须先到账户编辑里换掉）；
未使用的 SHALL 可单条删或一键「清理全部未使用」。
预制 26 个 APK 内置图标 SHALL NOT 出现在该列表。

设置一级 6 张卡与 `ledger` route SHALL 零改动。
零改表（version 仍 9）、零改备份 DTO / CSV / 统计 SQL / 4 Tab，
可直接覆盖 v0.2.89。
