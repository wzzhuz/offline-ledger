# Delta for backup-restore

## ADDED Requirements

### Requirement: 银行流水脱敏工具包入库可复用
仓库 SHALL 在 `tools/bank-statement/` 提供银行无关的脱敏引擎与说明
（`desensitize.py`、`README.md`、`脱敏方案与使用说明.md`、`命令速查.md`、
`roles/`、`samples/`），且 SHALL 支持通过「列角色配置」扩展新银行而无需改引擎。
工具与说明 SHALL 入库供复用；**提取后的银行流水（原始导出、脱敏参数、映射表、
A 档快照、真实样本）MUST NOT 入库**，仅 B 档合成样本可入库留档。
脱敏 SHALL 全程本机离线，输入 MUST 是已解密 PDF，引擎 MUST NOT 接触查看密码。

#### Scenario: 新银行只加配置
- **GIVEN** 新银行导出 PDF 已解密
- **WHEN** 运行 `python3 desensitize.py --input <pdf> --bank <name> --guess`
- **THEN** 产出 `roles/<name>.json` 草稿并打印「列名 → 角色」对照，不改动引擎代码

#### Scenario: 工具包不承载真实数据
- **GIVEN** 公开仓库的 `tools/bank-statement/`
- **WHEN** 扫描目录
- **THEN** MUST NOT 存在 `.pdf` / `.csv` / `params*.json`；
  入库的 `samples/baseline_synthetic.json` MUST NOT 含 `k` / `C` / 映射表

**理由**：各银行导出格式有差异，一银行一套硬编码不可复用；
工具必须入库，隐私红线是「不该上传的是提取后的银行流水」。

### Requirement: 脱敏产出 A/B 两档且结构保真
`desensitize.py` SHALL 同时产出：
- **A 档 · 结构保真**：数值整体线性变换 `amount'=amount×k`、`balance'=balance×k+C`，
  使 `balance'[i] − balance'[i−1] = ±amount'[i]` 成立；标识符一致性映射到同形态随机值；
  表头文字与 `enum` 有限枚举 MUST 原样；页眉数值置 0 且标签与正则结构不动。
- **B 档 · 合成样本**：数值/日期/标识符全合成，但余额链自洽、格式与同日多笔形态保持。

两档 SHALL 产出 cell 级页面快照 JSON（字段与 `extract_pages()` 对齐）与结构校验报告；
交付物 MUST NOT 是打码后的 PDF。

#### Scenario: 余额链在 A 档变换后仍成立
- **GIVEN** 内置两页样本，余额链自洽
- **WHEN** 以 `Mapper(k=137, c=500000)` 产出 A 档
- **THEN** 每行 `|balance'[i] − balance'[i−1]| == amount'[i]`，
  表头与枚举值逐字一致，日期不平移

#### Scenario: 格式失真直接拒绝
- **GIVEN** 变换过程中页数 / 表格数 / 表格行数 / 列数任一发生变化
- **WHEN** 调用 `check_shape(pages, snap)`
- **THEN** 直接 `SystemExit`，MUST NOT 产出误导性快照

**理由**：转换内核靠余额链判方向、按保留行重算页眉、打印首行交易前余额；
逐行随机化会断链，脚本无法自检。改 PDF 内容流会破坏 `pdfplumber` 表格边界，造成格式失真。

### Requirement: 角色配置 MUST 本机确认
`guess_roles()` SHALL 按表头列名与采样值产出 10 类角色草稿
（`header / enum / currency / time / date / amount / balance / identifier / freetext / ignore`）；
配置 `confirmed` 未置 `true` 时 `load_roles()` MUST 拒绝，MUST NOT 产出快照。
`digits_shape()` 等替换 SHALL 同形态：长度、字符集、数字位数、中文/ASCII 类别保持一致。

#### Scenario: 未确认配置被拒
- **GIVEN** `roles/icbc-credit.json` 中 `confirmed: false`
- **WHEN** 跑 `--emit-all`
- **THEN** 报「角色配置未确认」并退出，不写任何快照

**理由**：猜错角色会把金额列当标识符打码、或把卡号列当枚举原样保留，属最危险的配置漂移。

### Requirement: 结构校验报告零泄露与输出目录隔离
结构校验报告 SHALL 只含统计量（页数 / 表格数 / 源与脱敏后行数 / 行宽集合 /
表头列数与角色分布 / 交易区间正则命中 / 页眉标签命中 / 日期口径 / END 短行说明），
MUST NOT 含任何原始值。`k / C` 与一致性映射表 MUST NOT 随快照交付、默认不落盘；
`--save-params` 才写 0600 本机文件。`--out-dir` 检测到 `.git` 祖先 MUST 直接拒绝。

#### Scenario: 报告不含原值
- **GIVEN** 内置样本含 `1,200.00` / `8,800.00` / `6222****1234`
- **WHEN** 生成 A/B 两档报告
- **THEN** 报告中不出现上述任何值，且标注「源 9 / 脱敏后 9」

#### Scenario: 输出目录在仓库内
- **GIVEN** `--out-dir` 落在含 `.git` 的路径下
- **WHEN** 跑 `--emit-all`
- **THEN** 报「--out-dir MUST 在仓库之外」并退出，不写任何文件

**理由**：原始值、参数、映射表任一随快照输出即等同没脱敏；输出落进仓库会被误提交。

### Requirement: 脱敏参数边界（使用者显式授权）
脚本 MAY 接触使用者本机原始银行导出 PDF 做脱敏，用途 SHALL 仅限本机离线脱敏产出快照。
App SHALL 仍不接触密码、不读 PDF、不联网、不上传；数据流向由使用者控制
（脱敏文件由使用者主动交出）。引擎 MUST NOT 含联网调用、MUST NOT 把密码写进命令行。

#### Scenario: 参数不随快照输出
- **GIVEN** 一次 `--emit-all`
- **WHEN** 检查产出目录
- **THEN** 默认只有快照与报告；`params.local.json` 仅在 `--save-params` 下存在且权限 0600，
  快照 JSON 内 MUST NOT 含 `k` / `C` / 映射表

**理由**：使用者显式授权「银行导出的流水先脱敏，再把脱敏文件交开发侧」，
翻转了「工具不接触原始流水」的旧取舍；边界靠本机运行、参数隔离、报告零泄露守住，
不触碰「数据是你的」这条铁律。

### Requirement: 既有导入契约零回归
本批 SHALL NOT 改 App 任何 Kotlin 代码、`BocStatementCodec` 12 列契约、三道自检与起点校验、
导入口径、期初与起算日语义、`tools/boc-pdf/` 既有工具包、加密备份与全量 CSV 格式。
**本批 MUST NOT 产出任何银行的转换脚本**（工行信用卡转换脚本等 A 档快照到位后另起批次）。

#### Scenario: 交付边界
- **GIVEN** 本批推送完成
- **WHEN** 检查仓库
- **THEN** 无 `icbc_credit_to_csv.py` 等转换脚本，App 源码与 `tools/boc-pdf/` 零改动

**理由**：没拿到 A 档快照就写转换脚本必然是猜的；纯工具侧改动不应扩大回归面。
