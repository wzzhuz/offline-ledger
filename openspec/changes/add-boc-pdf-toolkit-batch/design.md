# 设计：中行 PDF 工具包入库 + 全自动批量流水线

## 1. 现状与证据

| 物件 | 入库前状态 |
|---|---|
| `boc_pdf_to_csv.py` | 仅在使用者本机 zip；`add-boc-statement-import/tasks.md` 8.6 标注「工具，不进仓库」 |
| `中行流水转CSV操作说明.md` | tasks 9.1 声称已交付，但 `tree API` 全库 1217 blob 无此文件 |
| `README.md` / `命令速查.md` | 同 zip 内，未入库 |
| 批量能力 | 操作说明 §3.4 的 shell 循环 + 手工单独重跑 `--until` 覆盖输出 |
| App 侧 | `BocStatementCodec.kt` 12 列解析、`BocImportScreens.kt`、导入三道自检均已上库，不受影响 |

zip 内容验明：4 个文件，无真实流水、无密码文件、无中间 CSV；脚本依赖仅 `pdfplumber`（`--selftest` 不需要），
解密原本由外部 `qpdf --decrypt` 手工完成，脚本不接触密码。

**为什么工具必须入库**：使用者明确「其他人要用，怎么生成符合格式的 csv」——
工具与说明是生成 12 列合规 CSV 的唯一入口，必须版本化复用；
**不该上传的是提取后的银行流水**，这条是公开仓库下的隐私红线。

## 2. 入库布局

```
tools/boc-pdf/
├── boc_pdf_to_csv.py              # 增强版：单份契约不变 + --batch 全自动流水线
├── README.md                      # 入口与边界
├── 中行流水转CSV操作说明.md         # 完整版，§1/§2/§3.4 改为新流水线
└── 命令速查.md                    # §3 摆目录 + 密码 txt，§4 一条命令
scripts/check_boc_pdf_toolkit.py   # 静态契约（正面锁 + 反面锁 + 跑 --selftest）
.github/workflows/build.yml        # 静态检查块末尾挂两行
```

**理由**：仓库已有 `tools/build_account_icons.py` 先例，本机工具归 `tools/`；
`scripts/check_*.py` 专用于 CI 静态契约，两者分开，避免职责混淆。

## 3. 使用者拍板的输入契约（5 条）

1. **一个账户一个目录，目录名 = 账号尾号（4 位）**；`--input-dir` 指向父目录时自动发现所有账户目录。
2. PDF 按年份命名：`2026.pdf` / `2025.pdf` / …；解密件 `YYYY_d.pdf` **默认不删除**，方便人工查看。
3. CSV 带目录名的卡尾 4 位：`6222_2025.csv`。
4. 密码文件**名称不强制**：目录下任一 `.txt` 符合约定格式即读；多个符合 MUST 显式报错，不猜。
5. 工具与说明入库；真实流水、加密 PDF、`_d.pdf`、CSV、密码 txt、查看密码一律不进仓库。

密码 txt 格式：

```
# until=2025-08-01        ← 该账户当前起算日 D，只写一行
2026  查看密码
2025  查看密码
2024  查看密码
```

- `PWD_LINE_RE = ^(\d{4})\s{2,}(.+)$`：首个 token 是 4 位年份，余下整段为密码（允许密码含空格）。
- `UNTIL_LINE_RE = ^#\s*until\s*=\s*(\d{4}-\d{2}-\d{2})\s*$`；缺 D 显式报错。
- 目录名校验 `ACCOUNT_DIR_RE = [A-Za-z0-9]{4}`；年份 PDF 校验 `YEAR_PDF_RE = ^(\d{4})\.pdf$`
  （自动排除 `*_d.pdf`）。

## 4. 全自动批量流水线（核心增强）

### 4.1 CLI

| 参数 | 语义 |
|---|---|
| `--batch` | 全自动流水线；与 `-i/-o/--until/--keep-pages` 互斥 |
| `--input-dir` | 账户目录的父目录，或单个账户目录；默认 `.` |
| `--dry-run` | 只列计划，不调 qpdf、不读 PDF、不落盘 |
| `--clean-d` | 转换后删除 `YYYY_d.pdf`（默认保留） |

### 4.2 流程

```
discover_accounts(input-dir)
  → 扫自身 + 一级子目录；名字 4 位且含符合格式 txt 的算账户组
  → find_password_file：扫 *.txt，任一符合即读，多个符合/缺 # until= 显式失败
batch_plan(groups)
  → 年份降序，每账户各自按 D 的年份判定：
        y == D年  → until = D（只有这一份）
        y <  D年  → 不裁剪
        y >  D年  → status=skip，显式「晚于起算日年份，整份都不该导入」
        缺密码行 → status=fail，显式列出
        密码行有但无 PDF / 含 D 年份无 PDF → 警告（确认该年无交易）
  → 命名：decrypted = YYYY_d.pdf；output = <目录名>_YYYY.csv
run_batch(plan, issues)
  → 逐份 qpdf_decrypt → extract_pages → normalize(until=...) → write_csv → print_report
  → 失败隔离 + 末尾汇总；任一失败/跳过 → 退出码 1（其余份 CSV 照常生成）
```

计划与报告顺序 = 账户分组 + 组内年份从近到远，与 §3.1「从近到远」导入顺序一致。

### 4.3 解密与密码边界（显式授权）

使用者显式授权：**工具读取本机密码 txt 并调用 qpdf 解密**。
用途仅限本机离线流水转换；App 不接触密码、不读 PDF、不联网、不上传，
「数据是你的」这条铁律仍由数据流向控制，不因工具侧改动而放松。

```python
r = subprocess.run(["qpdf", "--password-file=" + pwfile, "--decrypt",
                    str(item["input"]), str(item["decrypted"])],
                   capture_output=True, text=True)
```

- `pwfile` 由 `tempfile.mkstemp` 建在系统临时目录，`0600`，`finally` 删除；
  密码**不进命令行**（只有文件路径）、`shell=False`、不写日志、不进转换报告；
  错误信息输出前把密码替换成 `***`。
- 本机 qpdf 10.6.3 实测 `--password-file` 支持含空格密码；`--selftest` 用替身 qpdf，不依赖它。
- **解密件默认保留**（使用者第 2 条），`--clean-d` 才 `unlink`；
  这翻转了上一版 design「转完删掉明文 PDF」的取舍，操作说明 §5 同步订正。
- 密码 txt、`_d.pdf`、CSV 全部是个人电脑本地数据，建议整个数据目录放在仓库之外；
  检查脚本扫 `tools/boc-pdf/` 下 `.pdf` / `.csv` / `.txt` 即 FAIL。

### 4.4 与既有 `normalize` 的关系

不改 `normalize` / `row_to_cells` / `write_csv` / `extract_pages` / `selftest_pages` 任何一行逻辑，
批量只是外层编排，逐份调用同一 `normalize(pages, until=..., keep_pages=...)`。
由此单份结果与增强前逐行一致，三道自检依赖的页眉重算、首行交易前余额、稳定反转口径零漂移。

### 4.5 为什么 D 必须写在 txt 里

起算日 D 是 App 里的账户状态，工具读不到：App 离线、无网络、不导出数据给工具，两者无通道。
脚本看到 `2025.pdf` 与「交易区间 2025-01-01 至 2025-12-31」并不知道 D 是 2025-08-01 还是 2025-01-01，
而 `--until` 必须精确到日（裁掉 `记账日期 ≥ D` 的行）。
因此脚本能做的是**按 D 的年份自动挑份**，D 由 `# until=` 喂一次；两卡各填各的 D，MUST NOT 对齐（§14）。

## 5. 静态契约与 CI

`scripts/check_boc_pdf_toolkit.py` 锁：
- 正面：四件套在位、`--batch` 全自动流水线全组锚点、`--password-file` / `--decrypt` /
  `YYYY_d.pdf` 命名 / `<尾4>_YYYY.csv` 命名 / `y == uy` 自动裁剪 / 单份契约锚点 /
  页眉重算锚点、`build.yml` 挂检查与 `--selftest`、实跑 `--selftest` 返回 0 且含「批量自测通过」；
- 反面：联网 / `shell=True` / `--password=` / 密码进日志、`tools/boc-pdf/` 下真实数据文件、CI 漏挂。
- 语法自查用 `compile(src, path, 'exec')` 不落盘（`docs/静态契约卫生规范.md` §4，避开 pyc 入库坑）。

`build.yml` 静态检查 run 块末尾新增两行：
`python3 scripts/check_boc_pdf_toolkit.py` 与 `python3 tools/boc-pdf/boc_pdf_to_csv.py --selftest`。
**理由**：该 workflow 的检查清单是硬编码枚举，不挂就不会跑 ——
`踩坑清单.md` §2.1 的「Actions 静默不跑」与 §3「推送后不校验」两条高频坑。

## 6. 考虑过的其他方案

| 方案 | 结论 | 原因 |
|---|---|---|
| 第一版批量：`<账户>_<年>_plain.pdf` + 独立 `until.txt` 规则 + 手工 qpdf 解密 | ❌ 使用者否决 | 「批量这种太麻烦了」；要手工解密、手工命名、手工挑年份重跑覆盖 |
| 维持「工具不进仓库」，只在聊天留 zip | ❌ 否决 | 换电脑无法复用，其他人也无法生成合规 CSV |
| **工具不接触密码 / 解密由使用者手工做** | ✅ **翻转（显式授权）** | 使用者要求脚本自动读密码文件调 qpdf；改用 `--password-file` 守住边界 |
| **解密件用完即删** | ✅ **翻转** | 使用者要求个人电脑上默认保留 `YYYY_d.pdf` 供人工查看；`--clean-d` 可选清理 |
| 密码 txt 固定文件名 | ❌ 否决 | 使用者明确「名称不要强制要求」，扫任一符合格式的 txt |
| 脚本从年份自行推算 D | ❌ 否决 | D 是 App 内账户状态，工具无通道读取，无法精确到日 |
| 工具放 `scripts/` 与 check 脚本混放 | ❌ 否决 | 职责混淆，`tools/` 已有先例 |
| 批量 = 读多份 PDF 合并输出 | ❌ 否决 | §14 方案⑳：跨 PDF 余额链拼接处无校验、页眉需全量重算 |
| 批量模式内置 `pikepdf` / 手动传 `--password=` | ❌ 否决 | 密码进命令行/新增依赖，用 qpdf `--password-file` 更干净 |
| `--until` 全局套到所有份 | ❌ 否决 | 只有含 D 年份那份需要裁剪，全局会把更早年份整批裁空 |
| 年份晚于 D 的 PDF 静默忽略 / 规则未命中只警告 | ❌ 否决 | 漏裁或漏文件会让起点自检整批拒，失败可见才安全 |
| 批量输出按文件名升序 | ❌ 否决 | 与「从近到远」导入顺序相反；改分组 + 组内年份降序 |
| 改 App 支持多选 / 自动重排 | ❌ 否决 | §14 方案㉑㉒，且本次不动 App |
| 合并 delta 直接写进 `openspec/specs/` | ❌ 否决 | 归档时才合并，流程 §5；本 change 交付 delta |
| 用 `py_compile` 做语法自查 | ❌ 否决 | 会落盘 pyc，卫生规范 §4 明确禁止 |

## 7. 实施期修正

- 首个 commit `66153dc82b04d8dfa028c8b667b6326ec3e82564` 推送后，
  Actions「编译与校验」`51709491364` 的静态检查步骤 FAIL。
  本地按 `build.yml` 静态检查块全量复现 78 条，定位唯一失败：
  `check_archive_state.py` 的 `CURRENT_ACTIVE` 是白名单制，
  新建 change 未登记会被判「非当期活跃 change 未归档」。
  修法：把 `add-boc-pdf-toolkit-batch` 登记为当期活跃（含注释留痕），
  属 CI 守护脚本配置调整，不新建 change、不动 App、不动 spec 真理源。

## 8. 风险

- `.github/workflows/*.yml` 修改需要 PAT 的 Workflows 写权限，普通 Contents 权限推送可能 403；
  若权限不足，按 `元宝分组指令.md` §5 如实告知，不绕开。
- 工具现在会接触查看密码（本机、临时文件、用完即删）；若使用者把数据目录放进同步盘或仓库，
  密码与流水会外泄 —— 说明文档与检查脚本双重提醒，但**最终由使用者控制数据流向**。
- 批量是本机工具行为，CI 只能验证脚本自检与静态契约，**不能替代真机导入预览**；
  App 侧真机项继续按 `docs/真机验收待确认清单.md` 留白。
- 历史 `tasks.md` 8.6 的「不进仓库」标注保留为历史留痕，本 change 的 proposal 是现行口径；
  归档合并 delta 时，须在 `openspec/specs/` 明确「工具已入库、提取后的流水不入库」。
