# Delta spec：预制图标授权口径与导入尺寸（第 112 批）

## ADDED Requirement: 预制图标只收明确可随包分发授权的品牌

预置账户图标库 SHALL 只收录有明确开源许可（MIT / CC0 等已逐项登记于
`assets/NOTICE`）的品牌图形。官方向量标志、品牌介绍页与无授权聚合站
MUST NOT 因「网上能下到」就随 APK 分发；MUST NOT 用原创文字徽记临摹
品牌充当预制。

第 112 批检索 `icongo/bank-logos`(MIT)、Simple Icons(CC0)、
Tabler(MIT v3.34.0)、`gilbarbara/logos`(CC0) 四个源后，
中国石化 / 京东 / 东兴证券 / 我的南京（南京医保）**全部跳过**，
检索范围与结论 SHALL 登记在 `assets/NOTICE`。
预制 SHALL 保持 27 键位 / 26 个 PNG 零改动。

#### Scenario: 使用者点名未收录品牌
- **GIVEN** 使用者要求补一个无授权源的品牌图标
- **WHEN** 检索四个明确授权源无命中
- **THEN** 跳过、不生成占位 PNG、不新增 `iconKey`
- **AND** 账户编辑与管理页提示可自行导入透明底纯图形 PNG

## MODIFIED Requirement: 自定义导入与预制尺寸一致

`AccountCustomIcons.import` SHALL 把 bbox 裁方后的图形放大到
**104px** 居中绘制到 128×128 白圆底，与
`tools/build_account_icons.py` 的 `thumbnail((104,104))` 一致。
MUST NOT 再使用 `SIZE * 0.56`（72px）缩放。

> 修订注记：第 82 批「56% 内缩」、第 64 批旧口径，以本条为准；
> 第 65 批已把预制放大到 104px，但当时未同步导入侧与文档。
> 「与预制同构」是运行时与构建脚本的双向契约，静态脚本 SHALL 断言
> 运行时无 `0.56`、构建脚本有 104、NOTICE / AppFacts 同步 104px。

#### Scenario: 导入图与预制并排
- **GIVEN** 一张 256–512px 透明底纯图形彩色 PNG
- **WHEN** 保存账户
- **THEN** 图标徽记与同列表预制银行 logo 同为 104/128，白边宽度一致
- **AND** 保留原色、不进备份

零改表（version 仍 9）、零改备份 DTO / CSV / 统计 SQL / 4 Tab，
可直接覆盖 v0.2.90。
