# 设计：银行流水脱敏前置 + 多银行抽象

## 1. 问题与证据

| 事实 | 来源 |
|---|---|
| 工行信用卡流水待导入，需对应转换脚本 | 本轮需求 |
| 后续可能还有其他银行，各银行导出格式有差异 | 本轮需求 |
| 原始导出含敏感数据，不能直接交开发侧 | 本轮需求 |
| 目标格式由 `BocStatementCodec` 12 列决定；`tools/boc-pdf/` 已入库且 CI 全绿 | 远端 HEAD `456c0002` |
| 转换内核靠 `balance[i]−balance[i−1]` 判方向、按保留行重算页眉、打印首行交易前余额 | `boc_pdf_to_csv.py:normalize()` |
| 上一批 CI 因 `check_archive_state.py` 白名单未登记新 change 判 FAIL | `51709491364`，已由 `140fcb3` 修正留痕 |

核心矛盾：写准转换脚本必须看到真实格式和数值关系，这两样恰好都是敏感数据。
破解办法是**同形态替换 + 数值整体线性变换**，让脱敏快照对开发侧仍然「可编译」，
对外却不含可反查的真实信息。

## 2. 入库布局

```
tools/bank-statement/
├── desensitize.py                  # 通用脱敏引擎（银行无关）
├── README.md                       # 入口与边界
├── 脱敏方案与使用说明.md            # 完整版：字段策略 / 变换 / 保真 / 多银行 / 风险
├── 命令速查.md
├── roles/icbc-credit.json          # --guess 草稿模板（confirmed: false 占位）
└── samples/baseline_synthetic.json # B 档合成基线，入库做回归
scripts/check_bank_desensitizer.py  # 静态契约
.github/workflows/build.yml         # 静态检查块末尾挂两行
scripts/check_archive_state.py      # 白名单预登记本批 change
openspec/changes/add-bank-statement-desensitizer/  # 本 change 四件套
```

**理由**：沿用 `tools/` 放本机工具、`scripts/check_*.py` 放 CI 静态契约的既有分工；
角色配置描述**列角色**而非写死列名，新银行只加一份配置 + 一个转换脚本，引擎不改。

## 3. 使用者拍板的输入契约（4 条）

1. 银行导出是 **PDF**；输入 MUST 已解密（`qpdf` 或 `tools/boc-pdf` 流水线），本引擎不接触密码。
2. **A 档结构保真 + B 档合成样本，两档都要**。
3. 日期决策由开发侧定 → **A 档不平移**，详见 §4.2。
4. **建 change 走推送**。

## 4. 引擎设计

### 4.1 流程

```
load_pdf(path)                     # pdfplumber: text / tables / range / declared
  → guess_roles(pages)             # 按表头列名与采样值猜列角色，写草稿
  → [使用者本机逐列核对 confirmed: true]
  → transform(pages, cfg, mapper, mode)
       表头行原样；cell 按角色同形态替换；页眉数值置 0（标签与正则结构不动）
  → check_shape(pages, snap)       # 页数/表格数/行数/列数任一变化即 SystemExit
  → write_snapshot + structural_report
```

`--guess` 解决了「还没给样本、怎么写脱敏脚本」的鸡生蛋问题：
**脱敏引擎本身不需要预先知道工行格式**。

### 4.2 数值与日期（最关键）

转换内核靠余额链判方向、按保留行重算页眉、打印首行交易前余额。
金额与余额若各自随机化，链就断，开发侧写出的脚本**无法自检**。
故 A 档在整数分层面做整体线性变换：

```
amount'  = amount × k
balance' = balance × k + C
⇒ balance'[i] − balance'[i−1] = ±amount'[i]   （C 相消、k 同乘）
```

符号方向、两位小数、千分位形态、相对顺序、页眉可重算全部保持；
`k` 取 1000–99999 随机整数，`C` 随机整数，二者默认不落盘（`--save-params` 才写 0600 文件），
**绝不随快照交付**。`_fmt()` 保千分位与负号形态。

**残留风险**：仍保留「相对金额结构」（大额/小额比例、重复模式），属准标识符；
两档都要正是为此 —— A 档一次性交付、分析完删除，B 档入库长期留档。

B 档不用真实值派生：`Mapper.syn_values(row_no)` 按行号生成完全合成的变动链，
累加得余额（余额链自洽），`synthetic_date()` 生成合法合成日期保 `YYYY-MM-DD`/`YYYYMMDD`
形态与同日多笔，标识符一致性映射，枚举与表头原样。

**日期决策：A 档不平移**。金额已整体线性变换，「精确日期 + 真实金额」组合指纹已断；
平移反而破坏年份、自然年、交易区间、账单周期、起算日判定的保真度，写脚本更不准。
留 `--shift-days`（默认 0）供更保守场景；结构报告显式标注日期口径，让残留准标识符可见。

### 4.3 字段级策略

| 角色 | 处理 | 理由 |
|---|---|---|
| `header` / `enum` / `currency` / `time` | 原样 | 枚举是方向词表与 `BocCategoryHints` 的唯一来源，抹掉只能瞎猜方向 |
| `date` | A 不平移 / B 合法合成 | §4.2 |
| `amount` / `balance` | 整体线性变换 / 合成链 | 余额链 MUST 保 |
| `identifier` | 一致性映射到同形态随机值 | 卡号/账号/户名/流水号/对方信息/网点；`digits_shape()` 保长度、数字、掩码 `*`、中文/字母类别 |
| `freetext` | 占位或类别词 | 附言/备注/摘要/商户，自由文本风险最高 |
| `ignore` | 占位 | 无结构价值 |

一致性映射是双刃剑：同真实值→同假值，跨行关联还在（利于内部转账配对逻辑），
但会形成可关联指纹；故映射表每批随机重新生成、绝不随文件输出。

### 4.4 交付物为什么是快照 JSON 而非打码 PDF

PDF 不是结构化文本。改内容流做打码会破坏 `pdfplumber` 的 `extract_tables()`
单元格边界与字体映射，造成**格式失真** —— 开发侧按脱敏 PDF 写出的解析规则
对不上真实文件，上线就报「未提取到任何数据行」。

故交付 **cell 级页面快照 JSON**，字段与 `extract_pages()` 返回结构对齐
（`no` / `text` / `tables` / `range` / `declared`）。
真实转换脚本上线时仍读使用者本机的真实 PDF，快照与真实 PDF 的提取结果 MUST 同形态。

### 4.5 防格式失真与防泄露

- `digits_shape()` 保证所有替换同形态；`check_shape()` 硬校验结构，失败直接拒绝产出。
- `structural_report()` 只含统计量：页数/表格数/行数（源与脱敏后 MUST 相等）/行宽集合/
  表头列数与角色分布/交易区间正则命中/页眉标签命中/日期口径/END 短行说明，**不含任何原始值**。
- 页眉数值置 0、标签与正则结构不动，报告注明「由转换脚本按保留行自行重算」，
  沿用 `tools/boc-pdf` 的 `--until` 裁剪重算口径。
- 角色配置 `confirmed: false` 时 `load_roles()` 直接拒绝，防「金额列当标识符打码、
  卡号列当枚举保留」的配置漂移。
- `--out-dir` 检测 `.git` 祖先直接拒绝；`params.local.json` 0600 且不随快照交付。
- 交付前检查快照 `text`/`tables` 有无残留户名卡号；目录名、文件名、PDF 元数据、
  XLSX 隐藏 sheet/批注都是易漏泄露点，写进隐私清单。

### 4.6 内置自检

`--selftest` 用 `synthetic_pages()` 内置两页 6 行样本（含重复表头、END 短行、
同日同秒多笔、千分位、掩码卡号）与 `selftest_config()`，
不依赖 `pdfplumber` / 真 PDF / 真密码，断言：A/B 两档、结构保真、余额链保持、
表头与枚举原样、日期不平移、一致性映射同形态、报告零泄露、未确认配置拒绝。
CI 可无依赖跑通，延续上一批 `selftest_batch()` 用替身的思路。

## 5. 静态契约与 CI（含上一批教训）

`scripts/check_bank_desensitizer.py` 锁：
- 正面：工具包 6 文件在位、两档/guess/结构保真/余额链锚点、报告零泄露、
  `build.yml` 挂检查与 `--selftest`、**`check_archive_state.py` 白名单已登记本 change**、
  实跑 `--selftest` 返回 0；
- 反面：联网 / `shell=True` / `--password=` / `glob.glob`、工具目录下真实数据与
  `params*.json`、入库样本含 k/C/映射表、CI 漏挂。
- 语法自查用 `compile(src, path, 'exec')` 不落盘。

`build.yml` 静态检查块末尾新增：
`python3 scripts/check_bank_desensitizer.py` 与
`python3 tools/bank-statement/desensitize.py --selftest`。

**`scripts/check_archive_state.py` 的 `CURRENT_ACTIVE` 是白名单制**：
上一批首个 commit `66153dc` 因未登记新 change 判「非当期活跃 change 未归档」→
`51709491364` FAIL，修了 `140fcb3` 才绿。本批**推送前主动登记**，
并在本地按 `build.yml` 静态检查块全量复现后再推，不浪费 CI。

## 6. 考虑过的其他方案

| 方案 | 结论 | 原因 |
|---|---|---|
| 直接交原始导出 / 聊天里描述格式 | ❌ 否决 | 敏感数据外泄，或写不准脚本 |
| 改 PDF 内容流做**打码后的 PDF** | ❌ 否决 | 破坏 `extract_tables()` 边界与字体映射，格式失真 |
| 金额/余额**逐行随机化**或打码 | ❌ 否决 | 余额链断，脚本无法自检 |
| **日期整体平移**作为默认 | ❌ 否决（保留可选） | 破坏年份/自然年/账单周期保真度；金额已变换，组合指纹已断 |
| 抹掉交易名称/渠道等**枚举值** | ❌ 否决 | 方向词表与分类提示失去唯一来源 |
| 一银行一套硬编码脱敏脚本 | ❌ 否决 | 多银行扩展不可复用；改角色配置即可 |
| 把 `icbc_credit_to_csv.py` 塞进本批 | ❌ 否决 | 没拿到 A 档快照就写，必然是猜的；另起批次 |
| `--out-dir` 默认当前目录 / 未确认配置也能产出 | ❌ 否决 | 参数或配置漂移泄露 |
| 用 `py_compile` 做语法自查 | ❌ 否决 | 落盘 pyc，卫生规范 §4 明确禁止 |
| 工具接触查看密码、内置 qpdf 解密 | ❌ 否决 | 与上轮解密能力刻意分开，降低单次工具接触面 |

## 7. 风险与下一步

- **相对金额结构仍属准标识符**：A 档虽无可反查原值，但保留比例与重复模式，
  小 k 或大量重复金额可做频率推断；故一次性交付、分析完删除，长期留档只用 B 档。
- **配置漂移**：`--guess` 猜错角色未人工确认，会把金额列打码或把卡号列原样保留；
  靠 `confirmed` 闸门 + 结构报告的角色分布核对。
- **样本代表性**：只给「正常」流水会漏掉多页表头、倒序、同日多笔、退款/分期/还款、
  跨币种、空值占位、负号千分位等边界；说明 §4 给了边界形态清单。
- **信用卡特有形态**：还款、分期、账单周期、应还额若现有 12 列解析器吃不下，
  要么转换脚本归一化，要么动 App 代码 —— 后者按流程单独建 change、单独走五项对齐。
- **本批不产出工行转换脚本**：等使用者交来 `icbc-credit_A.snapshot.json` +
  `icbc-credit_A.report.md` 后另起批次，按真实格式写 `icbc_credit_to_csv.py`。
- CI 只能验证脚本自检与静态契约，**不能替代真机导入预览**；App 侧真机项继续留白。
- 归档（合并 delta 到 `openspec/specs/` 并移入 archive）等使用者明确指令。
