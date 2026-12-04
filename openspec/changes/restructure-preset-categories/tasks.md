# Tasks：预制分类 v2（第 51 批）

> 状态：代码与文档全部完成；真机验收（§5）待使用者实测。CI 与制品编号见末尾回填。

## 1. 清单与 ID 规则

- [x] 1.1 重写 `assets/default_categories.json` 为 v5（一级 16 / 二级 98，ID 按 `父×1000`；第 90 批新增「日常」一级）
- [x] 1.2 同步 `app/src/test/resources/default_categories.json` 逐字一致
- [x] 1.3 重写 `SeedData.categories` fallback，新增 `presetIds` 与 `isPresetCategoryId`
- [x] 1.4 断言：全局唯一 / 二级最小 > 一级最大 / 二级落在父段 / 一级在 1..99 / 三者一致

## 2. 删除策略与 UI

- [x] 2.1 新增纯 JVM `engine/CategoryDeletionPolicy.kt`
- [x] 2.2 `LedgerRepository.deleteCategory` 接入策略（有流水或预制 → 归档）
- [x] 2.3 删除确认弹窗补「预制不会自动补回 / 恢复标准清单需全新安装」警告
- [x] 2.4 归档区显示改经 `CategoryDisplay.resolve` 带父级前缀
- [x] 2.5 新增 `CategoryDeletionPolicyTest`（预制 / 有流水 / 手工未用三路径）

## 3. 规格与文档

- [x] 3.1 `category-stats`：新增 ID 规则、空洞不回填与删除策略、导入整表替换三条 Requirement（含 Scenario 与理由）
- [x] 3.2 `category-stats`：修「预置资产账户」→ 零账户、停用示例养车 → 宠物、A 方案人情 → 人情社交
- [x] 3.3 `ledger-transactions`：`version SHALL 为 3` → 5，补「onCreate 只对全新库生效」
- [x] 3.4 `backup-restore`：明确 MUST NOT 按 ID 增量合并 / 按名称重映射
- [x] 3.5 `project.md` 第 51 批、活文档 §7.33、`README` 无需改（未提分类名）
- [x] 3.6 `SeedCatalogTest` / `SeedDataTest` / `DescriptionRoundTripTest` 随清单改名

## 4. 版本与构建

- [x] 4.1 核实 `0.2.34` 未被 tag / release / artifact 占用
- [x] 4.2 `defaultVersionName` → `0.2.34`
- [x] 4.3 本地六个静态检查 + Kotlin 括号 + JSON 一致性 + ID 规则自检
- [x] 4.4 推送（单次 commit，parent 保持远端 main HEAD）并按新 commit sha 逐文件校验
- [x] 4.5 push CI 六静态检查 / 单测 / debug APK / release lintVital 全绿（仅 artifact 上传失败，见回填）
- [x] 4.6 出 R8 正式包 v0.2.34（打 tag + 坚果云 + GitHub Release 附件），取制品名与体积
- [x] 4.7 回填实测编号到 project.md 与活文档，第二个 commit

## 5. 真机验收（沙盒不能验，CI 全绿不得替代）

- [x] 5.1 全新安装首启：一级 16 个、默认可见支出一级，名字与清单 v5 一致
- [x] 5.2 「餐饮」下有「正餐 / 外卖 / 聚餐 / 买菜做饭」四个可见二级，无三级入口
- [x] 5.3 停用扩展项（零食 / 水果 / 话费）不在记一笔下拉；分类管理里可一键启用
- [x] 5.4 分类管理展开「已归档」区，归档项显示「一级 / 二级」全名
- [x] 5.5 误删一个无流水预制二级 → 转归档且可「恢复」，不出现「恢复无反应」
- [x] 5.6 删除弹窗文案可见
- [x] 5.7 统计 / 筛选 / 记一笔的分类显示名带父级前缀一致，无空项
- [x] 5.8 不导旧备份；若误导入 v0.2.33 备份，确认「旧分类表整体覆盖、新清单不生效」符合文档

## 实测回填

代码 `ca4c80f0db29` / push CI `45109206812`（代码门禁全绿，artifact 上传因配额失败）/ release `45109513641` success（tag `v0.2.34`，坚果云 success）/ GitHub Release 附件 `offline-ledger-v0.2.34-release-ca4c80f0.apk` 3,039,702 B。详见 `openspec/project.md` 第 51 批实测。


## 6. 第 90 批：清单 v3（日常一级 / 宠物启用 / 居住边界）

- [x] 6.1 `default_categories.json` 升 version 5、114 行；新增一级「日常」(11) 与 11001..11008
- [x] 6.2 三条搬迁换 id：4007→11002 话费、4011→11004 家政保洁、4009→5009 家具家电；旧 id 全删
- [x] 6.3 5004「家居」→「家居家纺」；6009 商业保险；宠物(8)与 7 个二级改默认启用
- [x] 6.4 三处清单逐行一致（assets / test resources / `SeedData` fallback）
- [x] 6.5 `CategoryIconKeys` 按新 id 重写；`CategoryIconKeysTest` 114 个 id + 代表映射
- [x] 6.6 新增 `scissors` / `flower` 两个 Tabler v3.34.0 drawable；Catalog / Tints / NOTICE 同步至 92
- [x] 6.7 `SeedCatalogTest` 改宠物启用断言 + 新增三段边界测试
- [x] 6.8 主 spec `category-stats`（居住边界 / 停用 Scenario / 计数 / 第 90 批 ADDED）与 `reporting-ui` 计数同步
- [x] 6.9 `project.md` 清单 v3 + 第 90 批、活文档 §7.72、提示词文档与 `RULE_PROMPT` 一级清单
- [x] 6.10 `check_docs_consistency.py` 增加清单四处一致性 / 三段边界 / 图标覆盖断言；版本号 0.2.69
- [x] 6.11 编译校验 CI + 正式出包 + 坚果云上传
- [x] 6.12 真机：卸载重装后快捷栏、购物/日常/居住归属、92 图标观感、统计与 CSV 往返

> 本 change 仍**保持活跃**：6.12 已于第 140 批回填，按使用者要求下轮归档。


## 7. 第 121 批：「日常 / 家用」(11009)

- [x] 7.1 清单升 v4：version 6 / 115 行，新增 11009「家用」在 11008 后
- [x] 7.2 三处清单逐字一致（assets / test resources / `SeedData` fallback）
- [x] 7.3 `CategoryIconKeys` 补 11009 → `heart-handshake`，不新增 drawable
- [x] 7.4 `CategoryIconKeysTest` 114→115 + 代表映射断言；`SeedCatalogTest` 新增 v4 断言
- [x] 7.5 `check_docs_consistency.py` 计数改 6 / 115 / 16 / 99 / 62 + 11009 断言
- [x] 7.6 主 spec `category-stats` 计数 / 快捷栏 Scenario / 覆盖安装 Scenario MODIFIED
- [x] 7.7 `project.md` 第 121 批、活文档 §7.101、版本号 `0.2.100`
- [x] 7.8 真机：全新库与补种后的老库都能在「日常」下选到「家用」，月报一级 / 二级均含该金额


## 8. 第 121 批实测回填

代码 `e8244595` → 修复 `e24e2e86`（release 基于它）；
push CI 首次 `47016251610` 失败（顶层 `@Test` 编译错），修复后 `47017152599` 全绿；
release `47017893844` success，tag `v0.2.100`，附件
`offline-ledger-v0.2.100-release-e24e2e86.apk` 3,706,480 B，坚果云 `nsfalse`。
§7.8 与 §6.12 真机验收已于第 140 批整体回填 `[x]`，本 change 保持活跃、不提前归档。


## 9. 第 122 批：养车拆分 + 全启用（清单 v5）

- [x] 9.1 清单升 v4→v5：version 7 / 116 行 / 二级 100 / 启用 66 / 停用 50
- [x] 9.2 养车段 3001..3010 整体重排，拆「加油」/「充电」，10 个全启用
- [x] 9.3 「充电」复用 `bolt`，92 drawable / NOTICE 零改动
- [x] 9.4 三处清单 + `SeedData` + `CategoryIconKeys` 逐行一致
- [x] 9.5 `CategoryIconKeysTest` 115→116 全量重建 ids 列表 + `bolt` 断言；
      `SeedCatalogTest` 新增 v5 拆分断言
- [x] 9.6 `check_docs_consistency.py` / `check_preset_category_sync.py` 计数与养车断言
- [x] 9.7 `category-stats` 主 spec 计数 MODIFIED + 第 122 批 ADDED
- [x] 9.8 `project.md` 第 122 批、活文档 §7.102、版本号 `0.2.101`
- [x] 9.9 真机（卸载重装）：养车下加油 / 充电两格可见且都无停用红点，
      无「加油充电」；分类统计分别含两格金额

## 10. 第 121 批真机验收回填（使用者 2026-12-03 确认）

- [x] 7.8 已从坚果云取到 v0.2.100 包，验证「补充预制分类」入口可用、按 id 补缺失 OK
- [x] 10.1 回填说明：使用者确认的是**补种能力**；「日常 / 家用」分类统计与
      R8 包冷启动仍列 9.9 / 6.x 真机项，不因本条一并勾选

**归档状态**：本 change 与 `add-preset-category-sync` 本轮继续承接第 122 批内容，
**保持活跃、不归档**；两份 change 的 delta 已合并回主 spec，归档留到本批真机回填后处理。


---

## 第 140 批回填（2026-12-04）

- 本 change 上述 **12 项**真机待验项按使用者整体确认回填为 `[x]`。
- 口径：**组级确认，非逐条点验**。使用者原话「已验证，除了 C 5.4 统计页没有标签卡，其他暂未发现问题」，随后对 C 5.4 完成复验并确认通过。
- 本轮**只回填**：不归档 change、不合入主 spec、不改代码、不改版本号、不出包。归档安排在下轮单独进行。
