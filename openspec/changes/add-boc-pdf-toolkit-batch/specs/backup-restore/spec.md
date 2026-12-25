# Delta for backup-restore

## ADDED Requirements

### Requirement: 中行流水转换工具包入库可复用
仓库 SHALL 在 `tools/boc-pdf/` 提供中行加密流水转换脚本与三份使用说明
（`boc_pdf_to_csv.py`、`README.md`、`中行流水转CSV操作说明.md`、`命令速查.md`），
且说明 MUST 标注入库位置与「clone 即用」的复用路径。
工具与说明 SHALL 入库供后续复用、也供其他人生成符合 App 12 列格式的 CSV；
**提取后的银行流水（加密 PDF、明文 PDF、中间 CSV、密码 txt、查看密码）MUST NOT 入库**。
工具包 SHALL 保持本机离线运行，MUST NOT 向 App 引入 PDF 解析依赖或 `INTERNET`。

#### Scenario: 换电脑后直接复用
- **GIVEN** 使用者在新电脑 clone `wzzhuz/offline-ledger`
- **WHEN** 运行 `python3 tools/boc-pdf/boc_pdf_to_csv.py --selftest`
- **THEN** 不依赖 qpdf / PDF / 密码 / `pdfplumber` 即通过自检，且 README 指向其余三份说明

#### Scenario: 工具包不承载真实数据
- **GIVEN** `offline-ledger` 是公开仓库
- **WHEN** 检查 `tools/boc-pdf/` 目录
- **THEN** MUST NOT 存在 `.pdf` / `.csv` / `.txt` 等真实流水或密码数据，仅脚本与说明入库

**理由**：历史约定是「工具不进仓库」，导致脚本与说明只存在本机 zip、后续导出流水无法复用；
工具必须入库，隐私红线是「不该上传的是提取后的银行流水」，数据流向仍由使用者控制。

### Requirement: 年份 PDF + 密码 txt 的全自动批量流水线
`boc_pdf_to_csv.py --batch` SHALL 以「一个账户一个目录」为输入契约：

- 目录名 = 账号尾 4 位；PDF 按年份命名 `YYYY.pdf`；输出 `<尾4>_YYYY.csv`；
  解密件 `YYYY_d.pdf` SHALL 默认保留供人工查看，仅 `--clean-d` 时删除。
- 目录下任一名称的 `.txt` 符合约定格式即 SHALL 被读取：
  多行「年份␣␣密码」（多个空格分隔，密码可含空格）+ 一行 `# until=YYYY-MM-DD`（该账户当前起算日 D）；
  文件名 MUST NOT 被强制，多个符合格式的 txt MUST 显式报错不猜。
- 脚本 SHALL 自动发现账户目录、自动调用本机 `qpdf --decrypt` 生成解密件、自动提取表格、
  自动输出 CSV；`--input-dir` 指向父目录时 SHALL 同时处理多个账户目录。
- `--dry-run` SHALL 只列计划，不调 qpdf、不读 PDF、不落盘。

#### Scenario: 一条命令转完 M×N 份
- **GIVEN** 父目录下 `6222/` 与 `1888/` 各含若干 `YYYY.pdf` 与任意名密码 txt，
  两份 txt 的 `# until=` 各填各账户的 D
- **WHEN** 跑 `--batch --input-dir <父目录>`
- **THEN** 每份 PDF 产出 `YYYY_d.pdf` 与 `<尾4>_YYYY.csv`，每份单独打印首行交易前余额，
  解密件默认保留；`--clean-d` 时解密件被删除

#### Scenario: 计划顺序与导入顺序一致
- **GIVEN** 多个账户目录、每账户多个年份
- **WHEN** 打印批量计划与报告
- **THEN** 按账户分组、组内年份从近到远排列，与多账户 × 多年度矩阵的导入顺序一致

**理由**：银行单次只能查一年，真实输入是 M×N 份；合并输出会丢掉跨 PDF 余额链校验，
分次转换 + 分次导入才能逐段验证、单事务回滚。使用者判定第一版「手工解密 + 规则文件 + shell 循环」太麻烦。

### Requirement: 起算日自动挑裁剪份
脚本 SHALL 按密码 txt 的 `# until=YYYY-MM-DD` 自动判定哪份需要裁剪：
**只有年份 == D 年份的那份** SHALL 挂 `--until D` 并同步重算页眉；
年份更早的份 SHALL 不裁剪；年份更晚的份 SHALL 显式列为「跳过，整份不该导入」。
每个账户各按自己的 D 判定，两卡 D MUST NOT 要求对齐。

#### Scenario: 只裁含起算日那份
- **GIVEN** `6222/` 有 `2019.pdf`/`2018.pdf`/`2017.pdf`，txt 写 `# until=2018-09-14`
- **WHEN** 跑 `--batch --dry-run`
- **THEN** 只有 2018 份标注 `--until 2018-09-14`，2017 份无裁剪，
  2019 份显式列「晚于起算日年份，整份都不该导入」，且退出码非 0

#### Scenario: 裁剪份页眉同步重算
- **GIVEN** 2018 份被 `--until` 裁掉部分行
- **WHEN** 写出 `6222_2018.csv`
- **THEN** 页眉「行数 / 借方发生数 / 贷方发生数」为裁剪后保留行的合计，
  MUST NOT 保留原 PDF 全年汇总

**理由**：D 是 App 内的账户状态，工具无通道读取，只能由 `# until=` 喂一次后按年份自动挑份；
页眉是 App 行数校验的输入，裁剪后不重算必然整批拒。

### Requirement: 批量失败可见且不静默跳过
批量编排 SHALL 对缺密码行、qpdf 解密失败、单份提取异常、年份晚于起算日、
多个符合格式的 txt、缺 `# until=` 等情况显式列出原因，隔离单份异常不打断其余份，
在末尾汇总成功 / 失败 / 跳过，且任一失败或跳过 MUST 令退出码非 0。
退出码非 0 SHALL 不撤销已成功生成的其它份 CSV。

#### Scenario: 缺密码行与解密失败
- **GIVEN** 某 `YYYY.pdf` 在 txt 中没有对应年份密码行
- **WHEN** 跑 `--batch --dry-run`
- **THEN** 显式列出「无对应密码行」，退出码 1，且不写任何文件

#### Scenario: 单份失败隔离
- **GIVEN** 批量中有 1 份 PDF 解密或提取失败
- **WHEN** 跑 `--batch`
- **THEN** 该份记入失败并打印原因，其余份继续转换写出，末尾汇总失败数且退出码 1

**理由**：漏裁或漏文件会让 App 第三道起点自检整批拒，静默跳过最难定位；「账要算得准」要求失败可见。

### Requirement: 工具侧密码边界（使用者显式授权）
脚本 MAY 读取使用者本机密码 txt 并调用 `qpdf` 解密，用途 SHALL 仅限本机离线流水转换；
密码 SHALL 通过 `qpdf --password-file` 的受限临时文件传入，
MUST NOT 出现在命令行、日志、转换报告或任何输出中，临时文件 MUST 用完即删。
App SHALL 仍不接触密码、不读 PDF、不联网、不上传。

#### Scenario: 密码不进命令行
- **GIVEN** 密码 txt 中某年份密码含空格
- **WHEN** 脚本解密该份 PDF
- **THEN** qpdf 通过 `--password-file=<临时文件>` 读取，密码不出现在命令参数与打印输出，
  临时文件在解密结束后被删除，且 `YYYY_d.pdf` 生成成功

#### Scenario: 解密失败信息脱敏
- **GIVEN** 密码错误导致 qpdf 返回非 0
- **WHEN** 脚本打印失败原因
- **THEN** 输出中出现 `***` 而非原密码，且该份记入失败列表

**理由**：使用者显式授权「脚本自动读取文件和密码文件、调用 qpdf」，
翻转了「工具不接触密码」的旧取舍；边界靠 `--password-file` + 脱敏 + 用完即删守住，
不触碰「数据是你的」这条铁律（数据流向仍由使用者控制）。

### Requirement: 单份模式与既有导入契约零回归
增强后的脚本 SHALL 保持 `-i` / `-o` / `--until` / `--keep-pages` / `--selftest` 语义不变，
`normalize` 的稳定反转、逐页汇总、`--until` 裁剪后同步重算页眉、首行交易前余额输出 MUST NOT 改变；
App 侧 `BocStatementCodec` 12 列解析、三道自检、起点校验、期初与起算日链式前移 MUST NOT 因本次改动变化。

#### Scenario: 老命令输出一致
- **GIVEN** 内置两页 16 行倒序样本
- **WHEN** 用增强前后脚本各跑一次 `normalize(pages, until="2018-09-14")`
- **THEN** 输出行逐行一致，页眉行数、借贷合计与首行交易前余额完全相同

**理由**：批量能力是外层编排，内核改动零收益、回归面大。
