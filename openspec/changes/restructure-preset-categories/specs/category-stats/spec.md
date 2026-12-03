# category-stats Delta（第 51 批）

## MODIFIED Requirements

### Requirement: 预置两级中文分类

系统 SHALL 在全新库创建时预置至少 7 个一级支出分类、3 个一级收入分类及若干二级分类；
第 30 批起首启为零账户，账户由资产页快捷模板创建，MUST NOT 再预置资产账户或信用负债账户。
第 51 批 SHALL 预置 15 个一级（支出 10 / 收入 5）、91 个二级，其中扩展二级 `enabled=false`
（在分类管理按需启用），停用一级下二级 SHALL 同步停用。

#### Scenario: 首次启动

- **GIVEN** 全新安装后首次创建数据库
- **WHEN** `SeedCallback.onCreate` 执行
- **THEN** `categories` 表存在 106 行预置数据，`accounts` 表为空
- **AND** 所有二级分类的 `type` 与父级一致、`level ∈ {0,1}`、无三级

#### Scenario: 换清单只在全新库生效

- **GIVEN** 设备上有 v0.2.33 及更早版本留下的库
- **WHEN** 覆盖安装 v0.2.34
- **THEN** 分类表不变（`onCreate` 不重跑）
- **AND** MUST NOT 声称新清单生效，装包说明 SHALL 要求全新安装且不导入旧备份

### Requirement: 预置分类清单可替换且支持启用开关

（原条款不变；仅把停用 Scenario 的示例一级由「养车」改为「宠物」，
因第 51 批养车改为默认启用。）

#### Scenario: 停用后记一笔不可选但统计仍计入

- **WHEN** 使用者停用一级「宠物」
- **THEN** 记一笔、筛选面板、预算、模板的分类选项不再出现「宠物」及其二级
- **AND** 统计占比卡、排行、历史流水与该分类的既有金额保持不变

#### Scenario: 重新启用

- **WHEN** 使用分类管理再次启用「宠物」
- **THEN** 该一级与其二级重新出现在录入侧，历史流水归属不变

### Requirement: 按 A 方案区分租房与代缴父母水电

「居住」一级 SHALL 只包含租房 / 自住产生的成本。代父母缴纳的水电 SHALL 归到
「**人情社交** / 赡养·代缴水电」，MUST NOT 与租房费用混在同一一级下。

## ADDED Requirements

### Requirement: 预置分类 ID 分配规则且 ID 无语义

随包 JSON 的 `id` SHALL 按：支出一级 `1..10`、收入一级 `30..34`、一级预留 `11..29`/`35..99`；
二级 `id = parentId × 1000 + 序号(1..999)`。系统 MUST NOT 从 ID 数值解析父子或收支类型，
树关系 SHALL 唯一由 `parentId` 表达，统计 SHALL 走 `records.rootCategoryId`。
一级与二级 ID 段 MUST NOT 重叠、全部 id MUST 全局唯一。
手工新建 / 导入新建 SHALL 由 AUTOINCREMENT 从历史 max+1 分配、MUST NOT 显式指定 id。
三处清单 SHALL 逐行一致，`SeedData.isPresetCategoryId` SHALL 由清单 id 集合生成。

#### Scenario: 加一级与二级不撞号

- **GIVEN** 未来新增一级与某父下新增多个二级
- **WHEN** 按预留段与父段内空位分配
- **THEN** 不重复、父子段不重叠，无需改表 / Migration / 重刷历史 `rootCategoryId`

**理由**：旧隐式规则 `父×100` 每父最多 99 个二级，父 1 第 101 个会撞父 2 第 1 个。
ID 数值对查询效率零影响（主键 B-tree / HashMap / GROUP BY 均与数值无关）。

### Requirement: AUTOINCREMENT 空洞不回填且删除策略可恢复

系统 MUST NOT 回填物理删除留下的 rowid 空洞。分类删除 SHALL 由
`CategoryDeletionPolicy.shouldArchive(linkedRecordCount, isPreset)` 判定：有流水或属于预制清单的
分类 MUST NOT 物理删，SHALL 转 `isArchived=1`；仅手工新建且无流水才可物理删。
删除确认弹窗 SHALL 明确提示「预制分类删除后不会自动补回，恢复标准清单需全新安装且不导入旧备份」。
归档区 SHALL 经 `CategoryDisplay.resolve` 显示「一级 / 二级」全名。

#### Scenario: 误删预制分类

- **GIVEN** 使用者误点删除一个无流水的预制二级分类
- **WHEN** `deleteCategory` 执行
- **THEN** 该行转归档、id 与父子关系保留
- **AND** 「已归档」区显示全名，点「恢复」即回到录入侧

#### Scenario: 外部导入产生大量不合理分类

- **GIVEN** 从 CSV / Firefly III 导入的分类大多已挂流水
- **WHEN** 使用者批量删除整理
- **THEN** 按既有规则转归档而非物理删，几乎不产生 ID 空洞
- **AND** 归档列表累积为已知且可接受限制，MUST NOT 为「整理干净」改写历史归属

**理由**：`onCreate` 只种一次、`Migrations.ALL` 为空、无「恢复默认」入口、
`restoreCategory` 对已删行影响 0 行；AUTOINCREMENT 永不重用正是引用不破的保证。

### Requirement: 分类导入必须整表替换

任何分类导入路径（含 `importBackup`）SHALL 先清空 `categories` 再按父先子后整表插回，
MUST NOT 按 id 增量合并、MUST NOT 按名称重映射、MUST NOT 只恢复流水而丢弃分类表。

#### Scenario: 旧备份导入新版

- **GIVEN** 使用者持有第 50 批及更早的加密备份
- **WHEN** 在 v0.2.34 全新安装后导入
- **THEN** 关联不错乱（备份内 id 自洽）
- **AND** 旧分类表整体覆盖新清单，新版预制分类不生效
- **AND** 装包说明 MUST 写明「恢复标准清单 = 全新安装且不导入旧备份」


---

## MODIFIED Requirements（第 90 批，v2 → v3）

### Requirement: 预置两级中文分类（v3）

随包 `assets/default_categories.json` SHALL 为 version 5 / 114 行
（一级 16 = 支出 11 + 收入 5，二级 98，启用 61 / 停用 53）。
新增支出一级「日常」(id=11, sortOrder=5) SHALL 默认启用；
「居住」SHALL 只含绑在房子上的成本，话费 / 家具家电 / 保洁搬家 MUST NOT 再挂其下；
「家具家电」(5009) SHALL 归「购物」；「宠物」(8) 与其 7 个二级 SHALL 默认启用。
搬迁 MUST 换新 id 到新父段（`父ID×1000+序号`），旧 id `4007 / 4009 / 4011`
MUST NOT 留在清单或 `CategoryIconKeys` 中。
默认停用一级 SHALL 只剩「学习娱乐」(7) 与「人情社交」(9)。

#### Scenario: 全新安装后的默认快捷栏

- **GIVEN** 全新安装且不导入旧备份
- **WHEN** 首次打开记一笔
- **THEN** 「日常」「宠物」可见，「学习娱乐」「人情社交」不可见
- **AND** 「购物」下「家具家电」与「家居家纺」是两条不同二级
- **AND** 「居住」下不再有话费 / 家具家电 / 保洁搬家

**理由**：v2 的「居住」边界与主 spec 自相矛盾；本次按「房子 / 人 / 实物」三段收口，
并把宠物从停用改启用、补齐理发等最易漏记的日常生活服务。
完整条款以 `openspec/specs/category-stats/spec.md`「第 90 批：预制分类清单 v3」为准。


---

## 第 121 批追加：清单 v4 计数与「日常 / 家用」

## ADDED Requirements

### Requirement: 清单 v4 新增「日常 / 家用」为默认启用二级

随包 `assets/default_categories.json` SHALL 为 version 6、115 行
（一级 16 / 二级 99，启用 62 / 停用 53），
并在「日常」(11) 下含 `id=11009`、`name=家用`、`type=EXPENSE`、`level=1`、
`enabled=true`、`sortOrder=9`、`iconKey=heart-handshake` 一行。
该行 SHALL 复用现有 Tabler key，MUST NOT 新增 drawable 或改动一级清单。
「家用」语义 SHALL 为「转给配偶、用于家庭开支、资金已离开本账本」，
记账 SHALL 用 `EXPENSE`，`TRANSFER` 口径 MUST NOT 改动。

#### Scenario: 记一笔家庭开支

- **GIVEN** 使用者转给配偶一笔钱用于家庭开支，资金已不在本账本账户内
- **WHEN** 记一笔选「日常 / 家用」并保存
- **THEN** 该流水 `type=EXPENSE`、`categoryId=11009`、`rootCategoryId=11`
- **AND** 月报一级「日常」与二级「家用」的支出合计均包含该金额

#### Scenario: 不与预置标签冲突

- **GIVEN** `SeedCallback.onCreate` 已预置 `tags` 行「家用」
- **WHEN** 清单 v4 种入 `categories` 行「家用」
- **THEN** 两行分属不同表、互不覆盖，标签与分类各自可独立归档 / 停用

**理由**：预制清单没有能表达「转出即家庭开支终点」的分类；
`TRANSFER` 会被唯一统计口径排除，与「也是用于家庭开支」矛盾。

## MODIFIED Requirements

### Requirement: 清单 v4 收口「居住 / 日常 / 购物」边界（完整替换文本）

随包 `assets/default_categories.json` SHALL 为 version 6、115 行（一级 16 / 二级 99，
启用 62 / 停用 53），支出一级 11 个、收入一级 5 个。
`SeedData.categories` fallback 与 `app/src/test/resources/default_categories.json`
SHALL 与之逐行一致（`SeedCatalogTest` 断言）。
一级「日常」(id=11, sortOrder=5) SHALL 默认启用，其下 9 个二级落在 `11001..11009`：
理发美容 / 话费 / 快递邮寄 / 家政保洁 / 家用（启用），
洗衣护理 / 上门维修 / 生活杂费 / 绿植鲜花（停用扩展）。
「话费」从 `4007` 迁入 `11002`，「保洁搬家」从 `4011` 迁入 `11004` 并改名「家政保洁」；
两条旧 id MUST NOT 再出现在清单中，MUST NOT 靠改 parentId 保留旧 id
（二级 id MUST 落在 `父ID×1000+序号` 段）。
「家具家电」从 `4009` 迁入 `5009` 并归「购物」，SHALL 默认启用；
原 `5004`「家居」SHALL 改名「家居家纺」，两条并存，MUST NOT 合并或同名。
「医疗 / 商业保险」(6009) 作为停用扩展补齐。
「宠物」(8) 与其 7 个二级 SHALL 默认启用；默认停用一级只剩「学习娱乐」(7) 与「人情社交」(9)。
每个预置 id SHALL 能在 `CategoryIconKeys` 回查到 key 且该 key 有配色；
第 121 批 MUST NOT 新增 drawable，仍为 92 个。

#### Scenario: 全新安装后的默认快捷栏

- **GIVEN** 全新安装且未导入旧备份
- **WHEN** 首次打开记一笔
- **THEN** 默认可见支出一级含「日常」「宠物」，不含「学习娱乐」「人情社交」
- **AND** 「日常」下可见理发美容 / 话费 / 快递邮寄 / 家政保洁 / 家用
- **AND** 「购物」下可见「家具家电」与「家居家纺」两条不同二级
- **AND** 「居住」不再出现话费 / 家具家电 / 保洁搬家

#### Scenario: 覆盖安装与旧备份

- **GIVEN** 从旧版直接覆盖安装
- **THEN** 清单 v4 MUST NOT 自动生效（`SeedCallback.onCreate` 只对全新库执行）
- **AND** 使用者 SHALL 到「设置 → 记账配置 → 补充预制分类」按 id 补回缺失项，MUST NOT 再要求卸载重装
- **AND** 导入旧备份会整表覆盖分类表，装包说明 MUST 写明「导入后请再来补一次」

**理由**：第 90 批 v3 已按「房子 / 人 / 实物」三段收口；本批只加一个二级表达
「转出即家庭开支终点」，并把老库生效路径从卸载重装改为显式补种。


---

## 第 122 批追加：清单 v5 养车拆分（并入本 change 收口）

## ADDED Requirements

### Requirement: 养车下加油与充电为两个独立二级且整组默认启用

「养车」(3) 下 SHALL 不再存在名为「加油充电」的二级，
SHALL 为「加油」(3001, `iconKey=gas-station`) 与「充电」(3002, `iconKey=bolt`) 两项，
按拆分后的顺序整体顺延到 `3001..3010` 共 10 个二级，全部 `enabled=true`。
`bolt` SHALL 复用现有 key，MUST NOT 新增 drawable 或改动 NOTICE 的 92 个计数。
每个二级 id SHALL 仍在 `父ID×1000+序号` 段；三处清单 + `SeedData` +
`CategoryIconKeys` SHALL 逐行一致。

#### Scenario: 全新库记一笔加油与充电

- **GIVEN** 全新安装且未导入旧备份
- **WHEN** 打开记一笔 → 分类 chip → 养车组
- **THEN** 可见「加油」与「充电」两格、都无停用红点
- **AND** 不存在「加油充电」

#### Scenario: 养车整组启用

- **GIVEN** 清单 v5
- **WHEN** 统计养车下二级
- **THEN** 10 个全部 `enabled=true`
- **AND** 其它一级的启用态一字不变

**理由**：油 / 电补能是两种场景；使用者明确全启用，稳定版前可整体重排。

## MODIFIED Requirements

### Requirement: 清单 v5 收口「居住 / 日常 / 购物」边界（完整替换文本）

随包 `assets/default_categories.json` SHALL 为 version 7、116 行
（一级 16 / 二级 100，启用 66 / 停用 50），支出一级 11 个、收入一级 5 个。
`SeedData.categories` fallback 与 `app/src/test/resources/default_categories.json`
SHALL 与之逐行一致（`SeedCatalogTest` 断言）。
一级「日常」(11) SHALL 默认启用，其下 9 个二级 `11001..11009`（含 11009「家用」）；
「养车」(3) 下 10 个二级 `3001..3010`（含拆分出的「加油」「充电」）SHALL 全部默认启用。
「话费」从 `4007` 迁入 `11002`，「保洁搬家」从 `4011` 迁入 `11004` 并改名「家政保洁」；
「家具家电」从 `4009` 迁入 `5009`；三条旧 id MUST NOT 再出现在清单中。
「宠物」(8) 与其 7 个二级 SHALL 默认启用；默认停用一级只剩「学习娱乐」(7) 与「人情社交」(9)。
每个预置 id SHALL 能在 `CategoryIconKeys` 回查到 key 且该 key 有配色；
第 122 批 MUST NOT 新增 drawable，仍为 92 个。

#### Scenario: 全新安装后的默认快捷栏

- **GIVEN** 全新安装且未导入旧备份
- **WHEN** 首次打开记一笔
- **THEN** 默认可见支出一级含「日常」「养车」「宠物」，不含「学习娱乐」「人情社交」
- **AND** 「日常」下可见理发美容 / 话费 / 快递邮寄 / 家政保洁 / 家用
- **AND** 「养车」下可见加油 / 充电 / 停车 / 保险 / 保养维修 / 高速过路 / 洗车美容 /
  年检上牌 / 违章罚款 / 车载用品
- **AND** 「居住」不再出现话费 / 家具家电 / 保洁搬家

#### Scenario: 覆盖安装与旧备份

- **GIVEN** 从旧版直接覆盖安装
- **THEN** 清单 v5 MUST NOT 自动生效（`SeedCallback.onCreate` 只对全新库执行）
- **AND** 使用者 SHALL 到「补充预制分类」按 id 补缺失行，并可选同步字段（Q2=B）
- **AND** 导入旧备份会整表覆盖分类表，装包说明 MUST 写明「导入后请再来补一次」
- **AND** 本轮使用者按测试数据口径用卸载重装验收

**理由**：第 90 批 v3、第 121 批 v4 的三段边界不变；本批只重排养车段。
