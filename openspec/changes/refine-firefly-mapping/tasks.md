# 任务 · refine-firefly-mapping（v0.2.53）

## 实现（全部 `[x]`）

- [x] 1.1 `FireflyCategoryChoice` 加 `targetCategoryId` / `targetDisplayName`
- [x] 1.2 新增 `enum FireflyOpeningPolicy { KEEP, OVERWRITE, ADJUST }`，
      `FireflyMapping` 去掉布尔 `overwriteOpeningForExisting`
- [x] 1.3 `importFirefly` 分类段按 id 精确命中，类型/目标校验后整批回滚
- [x] 1.4 `importFirefly` 期初段改三态，修掉 `targetName == name`
- [x] 1.5 `ADJUST` 走 `BalanceAdjustmentEntity`（`FIREFLY_OPENING`）并做幂等
- [x] 1.6 `FireflyImportState` 改 `openingPolicy` + 加 `openingBySource`
- [x] 1.7 `SettingsViewModel` 同名一级自动预填改按 id；补三态 setter
- [x] 1.8 `FireflyImportScreen` 期初 Switch → 三态 FilterChip + 逐态说明
- [x] 1.9 分类行接 `CategorySelectDialog`，`⋯` 下拉只留两个动作
- [x] 1.10 账户行显示「当前期初 / FF3 期初」两值
- [x] 1.11 补 9 处 import / 删 `Switch` import / 版本号 0.2.53
- [x] 1.12 新建 `scripts/check_firefly_mapping.py`（第 9 个静态检查）
- [x] 1.13 四件套 + `docs/FireflyIII导入说明.md` + 活文档 §7.56 + project.md

## 验证与交付

- [x] 2.1 九个静态检查全 PASS（新增 `check_firefly_mapping.py`）
- [x] 2.2 首轮 push CI `45586904827` 挂在 `Cents` 包名，临时诊断两次后
      `ab7d9f78d20a` → `45588221397` **success**；`build.yml` 逐字节恢复
- [x] 2.3 触发与轮询拆独立调用，出包 CI `45589137394` success /
      tag `v0.2.53` / SHA256 `55b983cabeb26070eeeb597a3f2e3b6fe500589b98f30b86ec931f79c2502ee7`
- [x] 2.4 实测回填（活文档 §7.56 与 project.md）；正式归档校验仍保持 `[ ]`

## 真机待验（第 140 批已回填 `[x]`）

- [x] 3.1 点「选择分类」弹全量选择器，搜索 / 左导航 / 彩色网格可用
- [x] 3.2 选预制一级与已有二级，副行显示「映射到 · 餐饮 / 早餐」
- [x] 3.3 `⋯` 下拉只有两个动作，没有任何分类项
- [x] 3.4 选已有二级后流水 `categoryId` / `rootCategoryId` 正确，无新子类
- [x] 3.5 类型不一致 / 目标不存在报错并整批回滚
- [x] 3.6 三态 chip 可切且说明随策略变化；账户行两值正确
- [x] 3.7 `KEEP` 默认跳过；`OVERWRITE` 改名映射也生效
- [x] 3.8 `ADJUST` 不改期初、终值与覆盖一致、已对账余额不变
- [x] 3.9 第二次导入同一份文件，`ADJUST` 不重复累加
- [x] 3.10 无 OPENING 行三种策略都不动；新建账户仍用导出值
- [x] 3.11 v0.2.52 直接覆盖安装数据不丢、不升表
- [x] 3.12 §8 第 45–73 批既有真机待验项整体继承


## 第 123 批实现（v0.2.102）

- [x] 4.1 新建纯 JVM `FireflyCategoryInference.kt`（P1/P2/P3/P4 + 多命中不猜）
- [x] 4.2 新建纯 JVM `FireflyAccountName.kt`（复用 `parseAccountCell` +
      全角括号 + 裸尾数 / 分隔尾数，边界不误伤）
- [x] 4.3 `FireflyAccountChoice` 加 `sourceCardLast4: String? = null`
- [x] 4.4 `readFireflyPlan` 分类改四级推断、拼「一级 / 二级」显示名
- [x] 4.5 `readFireflyPlan` 账户改 `resolveAccount` 复合匹配，
      `isNew` 判定不再静默取同名第一张卡
- [x] 4.6 `importFirefly` 新建账户写 `pureName` + `cardLast4`；
      `inferAccountType` / `plan.accountNames` / `openingBySource` 口径不动
- [x] 4.7 `FireflyImportScreen` 账户行显示「识别尾号 xxxx」
- [x] 4.8 新增 2 份纯 JVM 单测（解析边界 / 四级推断 / 多命中不猜）
- [x] 4.9 `check_firefly_mapping.py`：delta 2→4、冲突断言翻转、结构断言、
      接入 `build.yml` / `release.yml` 双 CI（第 74 批建了脚本但没接）
- [x] 4.10 主 spec 2 条 ADDED 合并 + 本 change delta 2 条 ADDED +
      `project.md` 第 123 批 + 活文档 §7.103 + `FireflyIII导入说明.md`
- [x] 4.11 版本号 `0.2.101` → `0.2.102`（build.gradle.kts + 20 个脚本）
- [x] 4.12 第 122 批实测编号回填（只回填编号，真机项（第 140 批已回填 `[x]`；以下为当时记录））

## 第 123 批验证与交付

- [x] 5.1 本地全部静态检查 PASS（32 个脚本，含 `check_firefly_mapping.py` 新断言）
- [x] 5.2 push CI `47037372715` 全绿。首推 `47035585186`、二推 `47036476182`、
      三推 `47036903500` 挂在 `compileDebugKotlin`；根因是 `val parsed` 被写进
      `accountDao.insert(` 实参区（`70a3795e` 修复）。
      期间补了 `Long? in Set<Long>` 与 nullable `assertEquals` 两处防御性修正，
      并把 Gradle 错误行输出成 `::error::` annotation 以便定位（日志端点 403）。
- [x] 5.3 release `47038184659` **success**（head `70a3795e`，R8 / 单测 /
      静态检查 / 签名核对 / tag / Release / 坚果云 全 success）；
      tag `v0.2.102`，附件
      `offline-ledger-v0.2.102-release-70a3795e.apk` **3,706,512 B**
- [x] 5.4 实测编号已回填 `project.md` 第 123 批段落与本 tasks

> §6 真机待验九项已于第 140 批整体回填 `[x]`：v0.2.101 可直接覆盖安装（零改表），
> 取到包 ≠ 真机验过。

## 第 123 批真机待验（第 140 批已回填 `[x]`）

- [x] 6.1 FF3 样本「活-购物」等二级唯一命中时，预览副行直接显示
      「映射到 · 一级 / 二级」，无需手点「选择分类」
- [x] 6.2 手工造同名二级（跨父级）时不自动预填、留手动
- [x] 6.3 一级命中但二级不存在时仍映射到一级，与 v0.2.101 行为一致
- [x] 6.4 `交通银行信用卡2203` 导入后账户名为「交通银行信用卡」、
      `cardLast4 = 2203`，预览行显示「识别尾号 2203」
- [x] 6.5 同名两卡（如「中国银行」9565 / 7375）按尾号精确落位，
      流水不归错账户
- [x] 6.6 `支付宝花呗` / `美团月付` 无尾号，账户名原样不拆
- [x] 6.7 `我的卡 (12)` 等非四位后缀不被误提取
- [x] 6.8 三态期初 / 分类选择器 / 第二次导入幂等零回归
- [x] 6.9 v0.2.101 直接覆盖安装不丢数据、不升表


## 第 124 批：只加说明、精简文案（v0.2.103）

- [x] 7.1 导入页三段大段 → 一句 + 「导入要点」4 短行
- [x] 7.2 新增「分类映射说明」5 短行（含 `正餐 → 不推断`）
- [x] 7.3 预览页「分类映射（N）」标题下加一行就地提示
- [x] 7.4 期初三态说明 / 确认弹窗长句压短，语义不变
- [x] 7.5 新增纯展示 `FireflyNoteBlock(title, lines)`
- [x] 7.6 `docs/FireflyIII导入说明.md` 散文改表格 + 短要点，
      订正「绝大多数情况都能自动对上」误导、删 version 7 过时警告
- [x] 7.7 `check_firefly_mapping.py` 加「短行说明存在 / 旧大段不回归 /
      文档正餐行存在」断言，版本号断言改 0.2.103
- [x] 7.8 四件套追加 + `project.md` 第 124 批 + 活文档 §7.105
- [x] 7.9 版本号 `0.2.102` → `0.2.103`（build.gradle.kts + 20 个脚本）

## 第 124 批验证与交付

- [x] 8.1 本地全部静态检查 PASS（32 个脚本，含新增短行 / 旧大段防回归断言）
- [x] 8.2 push CI `47048367956` **全绿**（单次提交，无编译失败）
- [x] 8.3 release `47049316442` **success**（head `2d1830e9`，R8 / 单测 /
      静态检查 / 签名核对 / tag / Release / 坚果云 全 success）；
      tag `v0.2.103`，附件
      `offline-ledger-v0.2.103-release-2d1830e9.apk` **3,722,896 B**
- [x] 8.4 实测编号已回填 `project.md` 第 124 批段落与本 tasks

> §10 真机待验五项已于第 140 批整体回填 `[x]`：取到包 ≠ 真机验过。
> 本批零逻辑变更，`正餐` 行为与 v0.2.102 完全一致。

## 第 124 批真机待验（第 140 批已回填 `[x]`）

- [x] 9.1 导入页不再有大段连写；「分类映射说明」5 条短行清晰可读
- [x] 9.2 预览页分类映射区能看到就地提示
- [x] 9.3 期初三态切换后短句语义正确、无截断
- [x] 9.4 推断行为与 v0.2.102 完全一致（`正餐` 仍是新建一级）
- [x] 9.5 v0.2.102 直接覆盖安装不丢数据、不升表


---

## 第 140 批回填（2026-12-04）

- 本 change 上述 **26 项**真机待验项按使用者整体确认回填为 `[x]`。
- 口径：**组级确认，非逐条点验**。使用者原话「已验证，除了 C 5.4 统计页没有标签卡，其他暂未发现问题」，随后对 C 5.4 完成复验并确认通过。
- 本轮**只回填**：不归档 change、不合入主 spec、不改代码、不改版本号、不出包。归档安排在下轮单独进行。
