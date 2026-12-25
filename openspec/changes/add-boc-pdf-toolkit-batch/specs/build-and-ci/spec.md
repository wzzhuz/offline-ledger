# Delta for build-and-ci

## ADDED Requirements

### Requirement: 中行工具包静态契约与内置自检接入 CI
`.github/workflows/build.yml` 的静态检查步骤 SHALL 挂载
`scripts/check_boc_pdf_toolkit.py` 与 `python3 tools/boc-pdf/boc_pdf_to_csv.py --selftest`；
检查脚本 SHALL 锁住工具包四件套在位、全自动批量流水线与单份契约锚点、页眉重算锚点、
`--password-file` 密码边界、真实数据 / 联网 / 密码进命令行零入库，
并 SHALL 实跑 `--selftest` 断言返回码 0 且覆盖批量流水线。

#### Scenario: 推送后检查真的跑
- **GIVEN** 一次向任意分支的推送
- **WHEN** Actions「编译与校验」执行静态检查步骤
- **THEN** 该步骤包含 `check_boc_pdf_toolkit.py` 与工具包 `--selftest` 两行且结论 success，
  MUST NOT 因挂载遗漏而静默不跑

#### Scenario: 删掉挂载即失败
- **GIVEN** `build.yml` 中删去 `check_boc_pdf_toolkit.py` 或 `--selftest` 任一挂载行
- **WHEN** 本地跑 `python3 scripts/check_boc_pdf_toolkit.py`
- **THEN** 报「build.yml 未挂 …」并返回非 0

#### Scenario: 语法自查不落盘
- **GIVEN** 检查脚本自查 `boc_pdf_to_csv.py` 语法
- **WHEN** 执行检查
- **THEN** 使用 `compile(source, path, 'exec')`，MUST NOT 用 `py_compile` 在仓库生成 pyc

**理由**：本 workflow 的静态检查清单是硬编码枚举，不挂就不会跑；
历史踩过「Actions 静默不跑被误读成已通过」与「py_compile 落盘 pyc 误推」两次坑。

### Requirement: 工具包自检覆盖单份与全自动批量两种编排
`boc_pdf_to_csv.py --selftest` SHALL 在不依赖 qpdf / `pdfplumber` / 真密码 / 真实 PDF 的前提下，
同时验证单份转换口径（16 行倒序 / 逐页汇总 / 裁剪 / 页眉重算 / 原样多页）
与批量流水线口径（账户目录发现 / 任意名 txt / 起算日自动挑裁剪份 / 晚于起算日年份显式跳过 /
解密件默认保留与 `--clean-d` 清理 / dry-run 不落盘 / 失败可见 / 逐份页眉重算），
批量部分 SHALL 用替身 qpdf 与内置样本，MUST NOT 需要真实查看密码。

#### Scenario: 无依赖自检
- **GIVEN** 干净环境仅装 Python 3.10+
- **WHEN** 运行 `--selftest`
- **THEN** 退出码 0，输出含「✅ 自测通过」与「✅ 批量自测通过」，
  临时文件只落在系统临时目录，仓库目录零新增文件

**理由**：CI 无 PDF 样本、不装 `pdfplumber`、更不能有真实密码，
自检必须自带样本且不落盘，否则「CI 全绿」不代表工具包可用。
