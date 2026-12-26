# 实施清单：银行流水脱敏前置 + 多银行抽象

## 1. 工具包入库

- [x] 1.1 `tools/bank-statement/` 落盘 `desensitize.py`、README、完整方案说明、命令速查
- [x] 1.2 `roles/icbc-credit.json` 草稿模板（`confirmed: false`，列名仅占位示例）
- [x] 1.3 `samples/baseline_synthetic.json` B 档合成基线（通用样本，非任何真实银行数据）
- [x] 1.4 三份说明统一「工具入库、不该上传的是提取后的银行流水」口径

## 2. 脱敏引擎（银行无关）

- [x] 2.1 `load_pdf`：`pdfplumber` 提 `text` / `tables` / `range` / `declared`，
      字段与 `boc_pdf_to_csv.py:extract_pages()` 对齐
- [x] 2.2 `GUESS` 关键词表 + `guess_roles` / `save_roles` / `load_roles`；
      `confirmed` 未置 true 直接拒绝，防配置漂移
- [x] 2.3 `digits_shape` 同形态随机化（长度 / 数字 / 大小写 / 中文 / 掩码 `*`）
- [x] 2.4 `Mapper`：一致性映射、A 档整体线性变换 `amount×k` / `balance×k+C`、
      `_fmt` 保千分位与负号、B 档 `syn_values` 合成变动链与 `synthetic_date` 合法合成日期
- [x] 2.5 `transform`：表头行原样、cell 按 10 类角色替换、页眉数值置 0 且标签/正则结构不动
- [x] 2.6 `check_shape` 硬校验页数/表格数/行数/列数，任一变化即 `SystemExit`
- [x] 2.7 `structural_report` 只含统计量；按档位标注日期口径、END 短行说明、页眉重算说明
- [x] 2.8 `--out-dir` 检测 `.git` 祖先直接拒绝；`--save-params` 写 0600 本机文件
- [x] 2.9 CLI：`--input` / `--bank` / `--roles` / `--guess` / `--emit-all` / `--out-dir` /
      `--shift-days` / `--save-params` / `--selftest`
- [x] 2.10 `--selftest`：内置两页 6 行样本，不依赖 `pdfplumber`/真 PDF/真密码，
      断言两档、结构保真、余额链、表头枚举、日期不平移、一致性映射、报告零泄露、未确认拒绝
- [x] 2.11 本地实跑 `--selftest` 退出码 0；`compile()` 不落盘语法自查

## 3. 静态契约与 CI 挂载

- [x] 3.1 新增 `scripts/check_bank_desensitizer.py`：文件在位 / 两档与 guess 锚点 /
      结构保真与余额链 / 报告零泄露 / 参数零入库 / 归档白名单 / 反面锁 / 实跑自检 / CI 挂载
- [x] 3.2 `.github/workflows/build.yml` 静态检查块末尾挂
      `check_bank_desensitizer.py` 与 `tools/bank-statement/desensitize.py --selftest`
- [x] 3.3 **`scripts/check_archive_state.py` 白名单预登记本 change**（上一批 CI 失败教训）
- [x] 3.4 按 `build.yml` 静态检查块**全量复现**零失败后再推（不浪费 CI）

## 4. 推送与校验（步骤 3-4，使用者已确认「建 change 走推送」）

- [ ] 4.1 推送前回显目标仓库 `wzzhuz/offline-ledger` 与本地源目录
- [ ] 4.2 推送 change 四件套 + `tools/bank-statement/` + 检查脚本 + `build.yml` + 白名单
- [ ] 4.3 推完列远端根目录 / tree 校验，按刚创建的 commit sha 逐文件比对 blob sha
- [ ] 4.4 查 Actions「编译与校验」结论与制品，给出可点开的 commit sha + run id

## 5. 后续批次（**不在本批**）

- [ ] 5.1 使用者交付 `icbc-credit_A.snapshot.json` + `.report.md` 与边界形态清单
- [ ] 5.2 另起批次按真实格式写 `icbc_credit_to_csv.py`（归一化到 12 列）
- [ ] 5.3 若信用卡形态需动 App 解析器，单独建 change、单独走五项对齐

## 6. 同步规格 + 归档（步骤 5，等使用者明确指令）

- [ ] 6.1 把两份 delta 合并回 `openspec/specs/backup-restore/spec.md` 与
      `openspec/specs/build-and-ci/spec.md`
- [ ] 6.2 change 文件夹移到 `openspec/changes/archive/<日期>-add-bank-statement-desensitizer/`
- [ ] 6.3 校验 specs 已反映新行为；CI 全绿不替代真机导入预览验收集
