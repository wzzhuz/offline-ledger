# Tasks：第 181 批（零改表 DB 17）

> 使用者已恢复到导入前备份，明确**不需要存量补正**；范围收窄为
> 「重新导入时写入真实时间」。流程按推荐 A 新开 change。
> **本轮停在过目门禁**：四件套写完，业务代码一行没动、没出包。

## 1. 四件套

- [x] 1.1 `proposal.md` / `design.md` / 2 份 delta / `tasks.md`
- [x] 1.2 `check_archive_state.py` 当前活跃白名单登记第 181 批
- [x] 1.3 本地全量 `check_*.py` 零失败（四件套阶段不改业务脚本）

## 2. 时间写入链（实现轮）

- [x] 2.1 `BocStatementCodec` 生成与 `rows` 同序的 `timestamps: List<Long>`，
      时间格式校验 / 缺列 notices，`checks` 增「时间列」一行
- [x] 2.2 `BocStatement` / `BocImportPlan` 携带 `timestamps`
- [x] 2.3 `confirmBocImport` 按 `skipRowIndexes` 同步过滤并传入
- [x] 2.4 `importBocStatement` 写 `timestamp = timestamps[i]` + size 硬校验

## 3. 守护与留痕（实现轮）

- [x] 3.1 静态契约 `check_boc_import_time.py` 挂双 workflow
- [x] 3.2 `BocStatementCodecTest` 补时间用例
- [x] 3.3 升 `0.2.160`，活文档 / 真机清单 / project.md 留痕
- [ ] 3.4 push CI 全绿、按 commit sha 逐文件比对
- [ ] 3.5 release 出包、发版留痕回填
