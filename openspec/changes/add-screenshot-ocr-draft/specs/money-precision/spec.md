# Delta for money-precision

## ADDED Requirements

### Requirement: 截图 OCR 金额污染不猜值且按整数分校验

截图 OCR 产出的文本 SHALL 先经既有 `TextIntakeInspector` / `TextIntakeRules`
解析，再交给 `ExtraAmountRules` 做整数分校验；系统 MUST NOT 因 OCR 来源
而新增一套金额正则、放宽 `MONEY_LINE` 或用浮点运算。
OCR 常见污染（小数点丢失 `0.18` → `018`、负号丢失 `-¥0.18` → `¥0.18`、
千分位 / 句点混淆、`¥` 吞并数字、订单号被当金额）SHALL 一律表现为
「候选缺失或异常」，系统 MUST NOT 猜值补齐、MUST NOT 自动四舍五入、
MUST NOT 把异常候选静默写进 `amountCents`。

草稿页 SHALL 让使用者在数字键盘上确认金额；未确认前 `amountCents`
SHALL 为空或明确标为待核对，MUST NOT 以 OCR 原值预填为已确认值。
优惠 / 手续费字段若来自 OCR 文本，SHALL 同样过
「原价 = 实付 + 优惠」整数分算术校验，不通过 SHALL 留空。

**理由**：金融文档 OCR 后处理实测里小数点丢失约 1.8%、负号丢失约 1.2%、
逗号与句点混淆约 3.2%；每 100 个金额字段约 3 个错。
项目金额恒正 Long 分、差一分钱都不允许，OCR 只能提供候选，
真相必须由人确认（第 129 批优惠校验口径）。

#### Scenario: 小数点被吃掉

- **GIVEN** OCR 把 `-¥0.18` 识别成 `-¥018`
- **WHEN** 解析器处理该候选
- **THEN** 不生成 `amountCents = 1800` 的已确认金额
- **AND** 草稿页标为待核对，使用者可对照识别原文改正为 `0.18`

#### Scenario: 负号丢失不改变方向判定

- **GIVEN** OCR 把 `-¥0.18` 识别成 `¥0.18`
- **WHEN** 生成草稿
- **THEN** 系统不因负号丢失自动判为支出或收入
- **AND** 方向由使用者在草稿页选择

#### Scenario: 优惠算术不通过

- **GIVEN** OCR 文本里原价与优惠被识别错，整数分算术校验不通过
- **WHEN** 渲染草稿
- **THEN** `discountCents` 留空并提示
- **AND** 不写入任何推导出的原价

#### Scenario: 不新增金额规则

- **GIVEN** 有人为 OCR 单独加一套金额正则或改用浮点
- **WHEN** 跑 `check_screenshot_ocr.py` 与 `check_extra_amount.py`
- **THEN** 返回非 0 并指出「MUST 复用既有整数分口径」

## 实现口径修订（2026-12-06，使用者确认后）

识别原文默认展开只读展示，金额 MUST 由人确认；OCR 污染一律表现为候选缺失，MUST NOT 猜值补齐。

本补充与上方 Requirement 冲突时，以本补充为准；详见 `design.md` §11 与 `tasks.md` §12。

## 主线封存修订（第 156 批，v0.2.133）

使用者真机确认 OCR 提升有限，主线封存能力：本 delta 描述的完整 OCR
行为**不再是 main 的现行行为**，仅作为存档分支
`archive/screenshot-ocr-full` 的设计档案保留。
main 现行契约 = `scripts/check_screenshot_ocr.py`（接口与护栏保留、
零 OCR 依赖）；启用步骤见 `docs/OCR封存与启用.md`。
本补充与上方 Requirement 冲突时，以本补充为准。
