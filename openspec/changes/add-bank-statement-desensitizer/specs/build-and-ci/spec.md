# Delta for build-and-ci

## ADDED Requirements

### Requirement: 脱敏工具静态契约与内置自检接入 CI
`.github/workflows/build.yml` 的静态检查步骤 SHALL 挂载
`scripts/check_bank_desensitizer.py` 与
`python3 tools/bank-statement/desensitize.py --selftest`；
检查脚本 SHALL 锁住工具包文件在位、两档与 guess 锚点、结构保真与余额链锚点、
报告零泄露、脱敏参数与真实数据零入库、**归档状态白名单已登记本批 change**，
并 SHALL 实跑 `--selftest` 断言返回码 0。

#### Scenario: 推送后检查真的跑
- **GIVEN** 一次向任意分支的推送
- **WHEN** Actions「编译与校验」执行静态检查步骤
- **THEN** 该步骤包含 `check_bank_desensitizer.py` 与脱敏工具 `--selftest` 两行且结论 success，
  MUST NOT 因挂载遗漏而静默不跑

#### Scenario: 归档白名单漏登记即本地失败
- **GIVEN** 推送前本地按 `build.yml` 静态检查块全量复现
- **WHEN** `check_archive_state.py` 的 `CURRENT_ACTIVE` 未含 `add-bank-statement-desensitizer`
- **THEN** 本地报「非当期活跃 change 未归档」并失败，不得推送浪费 CI

**理由**：上一批首个 commit `66153dc` 的 `51709491364` 就因白名单未登记判 FAIL，
`140fcb3` 才修正；本批推送前主动登记并全量复现。

#### Scenario: 语法自查不落盘
- **GIVEN** 检查脚本自查 `desensitize.py` 语法
- **WHEN** 执行检查
- **THEN** 使用 `compile(source, path, 'exec')`，MUST NOT 用 `py_compile` 在仓库生成 pyc

**理由**：本 workflow 检查清单是硬编码枚举，不挂就不会跑；
历史踩过「Actions 静默不跑」与「py_compile 落盘 pyc 误推」两次坑。

### Requirement: 脱敏引擎自检覆盖两档与结构保真
`desensitize.py --selftest` SHALL 在不依赖 `pdfplumber` / 真 PDF / 真密码的前提下，
用内置两页 6 行样本验证：A/B 两档产出、`check_shape` 格式保真、
A 档线性变换后余额链保持、表头与枚举原样、日期不平移、一致性映射同形态、
结构报告零泄露、未确认角色配置拒绝。

#### Scenario: 无依赖自检
- **GIVEN** 干净环境仅装 Python 3.10+
- **WHEN** 运行 `--selftest`
- **THEN** 退出码 0，输出含「✅ 脱敏引擎自测通过」，仓库目录零新增文件

**理由**：CI 无 PDF 样本、不装 `pdfplumber`、更不能有真实流水，
自检必须自带合成样本且不落盘，否则「CI 全绿」不代表工具包可用。
