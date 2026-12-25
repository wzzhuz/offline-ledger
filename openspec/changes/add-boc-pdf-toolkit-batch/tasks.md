# 实施清单：中行 PDF 工具包入库 + 全自动批量流水线

## 1. 工具包入库（四件套）

- [x] 1.1 解压并验明 zip：4 文件，无真实流水 / 密码 / 中间 CSV
- [x] 1.2 `tools/boc-pdf/` 落盘脚本 + README + 操作说明 + 命令速查
- [x] 1.3 README 补「工具入库供复用、不该上传的是提取后的银行流水」、年份 PDF + 任意名密码 txt 入口
- [x] 1.4 操作说明开头与 §5 隐私清单同步：工具入库、数据不入库、解密件默认保留、
      密码走 `--password-file` 不进命令行 / 日志 / 报告

## 2. 脚本全自动批量流水线（不改单份契约）

- [x] 2.1 新增 `ACCOUNT_DIR_RE` / `YEAR_PDF_RE` / `PWD_LINE_RE` / `UNTIL_LINE_RE` 四个约定解析锚点
- [x] 2.2 新增 `parse_password_file` / `find_password_file`：
      「年份␣␣密码」多行 + `# until=`，txt 名称不强制、多个符合显式报错、缺 D 显式报错
- [x] 2.3 新增 `discover_accounts`：扫 `--input-dir` 自身 + 一级子目录，
      目录名 = 账号尾 4 位，一个账户一个目录
- [x] 2.4 新增 `batch_plan`：年份降序，**只有 D 年份那份挂 `--until`**、
      年份更晚显式跳过、缺密码行显式失败、缺 PDF 年份给警告；
      解密件 `YYYY_d.pdf`、输出 `<尾4>_YYYY.csv`
- [x] 2.5 新增 `qpdf_decrypt`：`subprocess` 无 shell、密码走 0600 临时文件 + `--password-file`、
      用完即删、错误信息脱敏；本机 qpdf 10.6.3 实测含空格密码可解
- [x] 2.6 新增 `run_batch`：逐份解密 → 提表 → normalize → 写 CSV → 打印首行交易前余额，
      失败隔离、末尾汇总、任一失败/跳过退出码 1；`--clean-d` 才删解密件（默认保留）
- [x] 2.7 CLI 加 `--batch` / `--input-dir` / `--dry-run` / `--clean-d`，互斥校验齐全
- [x] 2.8 `--selftest` 增 `selftest_batch()`：临时目录 + 2 个账户 + 任意名 txt + 替身 qpdf，
      断言发现目录 / 自动挑裁剪份 / 解密件默认保留 / `--clean-d` 删除 /
      dry-run 不落盘 / 失败可见 / 逐份页眉重算；不依赖 qpdf、`pdfplumber`、真密码
- [x] 2.9 单份 `-i/-o/--until/--keep-pages` 与 `normalize` 等既有函数逻辑零改动，
      `sys.exit(main())` 让批量退出码生效
- [x] 2.10 本地实跑 `--selftest` 退出码 0；真实 qpdf 端到端演练通过；
      与入库前原脚本 `normalize` 三组输出逐行一致；`compile()` 不落盘语法自查

## 3. 说明文档同步

- [x] 3.1 操作说明 §1 摆目录 + 密码 txt、§2 一条命令跑完（自动解密 / 自动裁剪 / 解密件保留），
      §3.2 命名规范、§3.3 账户流程、§3.4 批量口径全部改为新流水线
- [x] 3.2 命令速查 §3 摆目录 + 密码文件、§4 一条命令、§5 单份老用法兼容、
      §7 翻车自查补 txt / until / 跳过三类、§8 隐私清单订正
- [x] 3.3 三份说明统一「转换可批量、导入必须一份一份」「工具入库、数据不入库」口径

## 4. 静态契约与 CI 挂载

- [x] 4.1 新增 `scripts/check_boc_pdf_toolkit.py`：四件套在位 / 全自动批量锚点 /
      `--password-file` 与密码边界 / 单份契约未回退 / 页眉重算 / 真实数据零入库 /
      反面锁 / 实跑 `--selftest` / CI 挂载检查
- [x] 4.2 `.github/workflows/build.yml` 静态检查块末尾挂
      `check_boc_pdf_toolkit.py` 与 `tools/boc-pdf/boc_pdf_to_csv.py --selftest`
- [x] 4.3 本地跑 `check_boc_pdf_toolkit.py` 零失败（待推送后由 CI 复核）
- [x] 4.4 实施期修正：首个 commit `66153dc` 的 CI 因 `check_archive_state.py`
      白名单不含新 change 判 FAIL；把 `add-boc-pdf-toolkit-batch` 登记为当期活跃，
      本地按 `build.yml` 全量复现 78 条静态检查零失败后再推

## 5. 推送与校验（步骤 3-4，需使用者确认后执行）

- [ ] 5.1 推送前回显目标仓库 `wzzhuz/offline-ledger` 与本地源目录，等使用者确认
- [ ] 5.2 推送 change 四件套 + `tools/boc-pdf/` + 检查脚本 + `build.yml`
- [ ] 5.3 推完列远端根目录 / tree 校验，按刚创建的 commit sha 逐文件比对 blob sha
- [ ] 5.4 查 Actions「编译与校验」结论与制品，给出可点开的 commit sha + run id

## 6. 同步规格 + 归档（步骤 5，等使用者明确指令）

- [ ] 6.1 把两份 delta 合并回 `openspec/specs/backup-restore/spec.md` 与
      `openspec/specs/build-and-ci/spec.md`
- [ ] 6.2 change 文件夹移到 `openspec/changes/archive/<日期>-add-boc-pdf-toolkit-batch/`
- [ ] 6.3 校验 specs 已反映新行为；CI 全绿不替代真机导入预览验收集
