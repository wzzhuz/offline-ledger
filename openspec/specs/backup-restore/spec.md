# 备份与恢复 Specification

## Purpose

定义备份格式、兼容性、导入事务与导入后重算。备份是本项目的交付证明，必须在数据层阶段就最小可用。

---

## Requirements

### Requirement: 备份 DTO 与 Entity 分离并带版本号

备份 SHALL 使用与 Room Entity 分离的 DTO，并 SHALL 包含 `schemaVersion`。系统 SHALL 支持旧版本备份导入，导入时 SHALL 补全新增字段的默认值。

#### Scenario: v1 备份导入 v2

- **GIVEN** 导入一份无 `rootCategoryId` / `parentId` 的旧备份
- **WHEN** 解析
- **THEN** 所有分类 `parentId = null`、`level = 0`、`rootCategoryId = 自身 id`
- **AND** 历史流水 `rootCategoryId = categoryId`，统计结果正确

**理由**：Entity 加字段不该破坏旧备份解析；版本号让未来迁移有明确入口。

---

### Requirement: 导出流式写入且默认加密压缩

导出 SHALL 采用协程 + 流式序列化写入，SHALL 经 Gzip 压缩并默认口令加密。系统 MUST NOT 把全部记录拼成一个超大 String 再写出。

#### Scenario: 大数据量导出

- **GIVEN** 账本含 5 万条流水
- **WHEN** 执行导出
- **THEN** 逐条写入并生成文件
- **AND** 内存占用平稳，不发生 OOM

**理由**：10 年账本约 2–5 万条，全量字符串拼接是最容易在老数据上炸掉的写法。

---

### Requirement: 导入事务化且失败整体回滚

整包恢复 SHALL 在单个事务内完成，SHALL 先校验 `schemaVersion` 与外键完整性；校验或解析失败 SHALL 整体回滚，MUST NOT 留下半套数据。

#### Scenario: 导入中途失败

- **GIVEN** 备份文件在中途损坏
- **WHEN** 解析到第 N 条报错
- **THEN** 事务回滚
- **AND** 原账本数据完全不变

**理由**：覆盖导入是最危险的操作，「修到一半」比「没导入」更难恢复。

---

### Requirement: 导入后强制重算与自检

导入完成后 SHALL 执行 `rebuildAllBalances()` 与账本健康自检，检查孤儿流水、`rootCategoryId` 一致性、调整记录合法性。

#### Scenario: 恢复备份

- **GIVEN** 从加密 JSON 全量恢复
- **WHEN** 事务提交后
- **THEN** 自动重算余额
- **AND** 净资产与流水聚合一致，异常写入审计日志

**理由**：导入等价于一次性写入上万条流水，必须走与日常写操作相同的一致性保障。

---

### Requirement: 覆盖导入前二次确认与口径明确

覆盖导入前 SHALL 二次确认并明确提示「将全量替换现有全部数据」。备份覆盖导入（含快照恢复）SHALL 把预置账户/分类的去重规则定义为**全量替换**：先清空 `categories` 再按父先子后整表插回，MUST NOT 按 id 增量合并或按名称重映射。分类 id 只是主键、不含语义，整表搬运与具体数值无关；旧备份导入会把旧分类表整体覆盖回来，新版预制清单不自动生效（第 51 批），第 121 批起 SHALL 由「设置 → 记账配置 → 补充预制分类」显式按 id 补回，MUST NOT 靠卸载重装。「补充预制分类」是独立显式入口，不属于备份覆盖导入，不受本条全量替换约束。

#### Scenario: 覆盖导入

- **GIVEN** 用户选择一份备份进行恢复
- **WHEN** 确认前
- **THEN** 弹窗说明将替换全部数据
- **AND** 确认后按全量替换执行，不产生重复预置分类
- **AND** 导入完成后提示可到「补充预制分类」补回新版预制项

**理由**：「合并还是替换」不写死，实现时必然摇摆，且会产生重复的默认账户。

---

### Requirement: 最小可用导出在第一阶段落地

分阶段计划 SHALL 把「最小可用 JSON 导出」安排在数据层阶段，早于任何页面实现。

#### Scenario: 数据层阶段验收

- **GIVEN** 第 1 阶段完成
- **WHEN** 验收
- **THEN** 能导出并重新导入一份含流水与账户的备份
- **AND** 每个阶段结束都跑一遍导出

**理由**：开发期表结构天天变，没有导出等于边写边丢数据；备份也是「数据是你的」这一铁律的可验证证据。

---

### Requirement: CSV 格式约定

若提供 CSV 导出，SHALL 使用 UTF-8 with BOM，
金额列以「元」为单位保留两位小数，并 SHALL 注明 `currencyCode` 列。
JSON 加密备份 SHALL 保持口令加密（已交付能力，MUST NOT 倒退成明文）。
新增任何导出格式之前 MUST 先显式更新 `project.md` 的 v1.1 分批计划。
**本地导出文件为明文不构成隐私基线违规**：
隐私边界是账本数据 MUST NOT 上传第三方服务器或托管给厂商，
文件留在用户自己的设备或自选位置即由用户自行掌控。

#### Scenario: 导出文件留在用户自选位置

- **GIVEN** 用户通过 SAF 导出一份账本文件
- **WHEN** 选择本机目录或自选同步文件夹
- **THEN** 文件只写入该位置，应用 MUST NOT 发起任何网络上传
- **AND** 是否加密由所用导出格式决定，不由隐私基线强制

#### Scenario: 有人以「明文风险」否决 CSV

- **GIVEN** 有人提议以「CSV 是明文、与导出默认加密冲突」否决 CSV
- **WHEN** 评审
- **THEN** 评审发现该理由已被使用者在 6c-1 正式推翻
- **AND** 只按批次顺序与闸门状态决策，不再做隐私评审

**理由**：6c-1 使用者明确「导出明文是可接受的，数据掌控在自己手里就可以，
不可接受的是市场上 app 将数据保存在他们服务器上」。
原 Requirement 的「默认关闭 / 导出前二次确认 / 注明导出即明文 /
明文文件勿放公共目录」都以「明文=风险」为前提，属于被推翻的论据；
同时原文本绑定「v1 SHALL NOT」阶段版本号，会随阶段推进反复失效。
本 MODIFIED 保留格式约定与闸门纪律，删除错误论据与阶段绑定，
不新增任何 CSV 入口（结论保留，仅理由改为批次顺序）。

---

### Requirement: 备份信封头部稳定且带版本号

系统 SHALL 提供 `BackupSchema.CURRENT` 与 `MIN_SUPPORTED` 常量，
并提供与 Room Entity 分离的 `@Serializable BackupEnvelope`。
信封头部 SHALL 包含 `schemaVersion`、`exportedAtEpochMilli`、`currencyCode`
与 `counts`，且头部字段 SHALL NOT 在后续阶段变更。

#### Scenario: 阶段 1 往备份里加数据 DTO

- **GIVEN** 阶段 1 定义了 `BackupAccount` / `BackupRecord` 等数据 DTO
- **WHEN** 把它们加入 `payload`
- **THEN** `schemaVersion`、`exportedAtEpochMilli`、`currencyCode` 三项字段名与含义不变
- **AND** 阶段 0 已导出的信封仍能被解析

#### Scenario: 序列化往返

- **GIVEN** 构造一个 `BackupEnvelope(exportedAtEpochMilli = 123456789L, currencyCode = "HKD")`
- **WHEN** 用 `kotlinx.serialization` 编码再解码
- **THEN** `schemaVersion` 为 1、`currencyCode` 为 `"HKD"`、时间戳不变

**理由**：备份格式必须在数据层阶段就定下来，否则开发期表结构频繁变动时
无法边写边导出验证。头部稳定是「旧备份可导入」的前提。

### Requirement: 备份头部不动且 payload 另起

系统 SHALL 新增顶层 `BackupFile(envelope, payload)`，
`BackupEnvelope` 的四项头部字段 SHALL NOT 变更。
`BackupPayload` SHALL 含 accounts / categories / records /
balanceAdjustments / trash 五类 DTO。

#### Scenario: 旧信封仍可解析

- **GIVEN** 阶段 0 导出的、只有头部字段的信封
- **WHEN** 用阶段 1 的解码器读取
- **THEN** 不抛异常
- **AND** 四项头部值保持不变

**理由**：Entity 加字段不该破坏旧备份解析；头部稳定是「旧备份可导入」的前提。

---

### Requirement: 编解码为纯 JVM 且可往返

`BackupExporter.encode` 与 `BackupImporter.decode` SHALL 不依赖 Android SDK，
以便纯 JVM 单测验证往返。

#### Scenario: 导出再导入余额一致

- **GIVEN** 一个含账户、两级分类、若干流水与一条校准的账本快照
- **WHEN** 编码为 JSON 再解码并交给 `LedgerEngine.computeBalances`
- **THEN** 各账户余额与原快照完全一致
- **AND** 净资产一致

**理由**：开发期表结构天天变，必须能边写边导出验证；纯 JVM 才能在没有模拟器的环境里测。

---

### Requirement: 导入事务化且导入后强制重算

整包恢复 SHALL 在 `withTransaction` 内先全量替换再调用 `rebuildAllBalances()`，
解析或校验失败 SHALL 整体回滚。恢复 SHALL 处理 `categories` 自引用外键：
MUST 在清空前解除 `parentId` 引用或按拓扑序删除，
MUST 按父先子后的顺序插入分类，
MUST 在提交前用 `PRAGMA foreign_key_check` 兜底，
MUST NOT 用事务内 `PRAGMA foreign_keys = OFF`（该写法是 no-op），
MUST NOT 删除外键约束来绕过 1811。
备份 DTO SHALL 携带分类启用态、账户卡号后四位与商户别名规则，
恢复后这些字段 MUST NOT 回退成默认值。

#### Scenario: 导入中途失败
- **GIVEN** 备份文件结构非法或存在悬空外键
- **WHEN** 执行导入
- **THEN** 事务回滚，原账本完全不变，不留半套数据

#### Scenario: 分类含二级且父级排在子级之后
- **GIVEN** 备份里某个二级分类的数组位置早于它的一级父级
- **WHEN** 执行恢复
- **THEN** 不出现 `FOREIGN KEY constraint failed (code 1811)`，层级关系完整

#### Scenario: 启用态与别名随备份还原
- **GIVEN** 导出前停用了「养车」并保存了商户别名规则
- **WHEN** 恢复该备份
- **THEN** 「养车」仍为停用，别名规则仍在，统计仍读全量分类

### Requirement: 设置页提供临时明文导出入口

设置页 SHALL 提供「导出加密备份」与「从加密备份恢复」两个入口，
SHALL 通过 SAF 由用户选择文件位置，SHALL 要求输入至少 6 位口令，
并 SHALL 在覆盖导入前二次确认「将全量替换现有全部数据」。
导出前 SHALL 调用 `BackupExporter.encode` 生成 JSON 再经
`SecureBackupCodec` 压缩加密后流式写入 URI。
系统 MUST NOT 再提供「导出明文 JSON」按钮，
MUST NOT 为此申请任何存储权限，MUST NOT 把明文备份写入公共目录。

#### Scenario: 加密导出

- **GIVEN** 用户在设置页点「导出加密备份」
- **WHEN** 输入口令并选择保存位置
- **THEN** 生成加密文件且可用同一口令解密回原快照
- **AND** 界面不再出现「明文，勿外传」的临时导出按钮

#### Scenario: 导入后余额一致

- **GIVEN** 一份含账户、两级分类、流水与校准的加密备份
- **WHEN** 二次确认并导入
- **THEN** 事务提交后自动重算余额
- **AND** 净资产与流水聚合一致

**理由**：阶段 2 的临时明文导出只是为兑现「每阶段跑一遍导出备份」，
本阶段用 SAF + 口令加密把它替换掉，兑现第一条铁律「导出文件默认加密」。

---

### Requirement: 对账锚点随备份往返且不改信封

`BackupAccount` SHALL 保留 `lastReconciledAt` / `lastReconciledBalanceCents` 两个可空字段，
`LedgerMappers.toDto` / `toEntity` SHALL 双向映射它们。
导出 SHALL 自动带上锚点，SHALL NOT 为此修改 `BackupEnvelope` 头部或递增 `schemaVersion`。
阶段 3 MUST NOT 写 Room Migration。

#### Scenario: 锚点备份往返

- **GIVEN** 某账户锚点为 `at = 1762000000000`、`balance = 99999` 分
- **WHEN** 导出 JSON 再解析
- **THEN** 两个锚点字段值不变
- **AND** `schemaVersion` 仍为 1、信封四项头部不变

#### Scenario: 旧备份无锚点

- **GIVEN** 一份阶段 1 导出的、账户无锚点字段的备份
- **WHEN** 解析并导入
- **THEN** 两个锚点字段为 `null`
- **AND** 核对视图默认退回「全部流水」且不报错

**理由**：字段在阶段 1 就预留了，阶段 3 只是启用；
可空 + 默认 null 保证旧备份兼容，不需要递增版本号或写迁移。

### Requirement: 加密备份文件自带魔数与随机盐

加密备份 SHALL 以固定 MAGIC 开头，并 SHALL 携带每次随机生成的
16 字节 SALT 与 12 字节 IV。系统 MUST NOT 复用 IV、MUST NOT 把口令、
盐或密钥写进文件头之外的任何持久化位置。口令 SHALL 不落盘。

#### Scenario: 两次导出不同

- **GIVEN** 同一份账本、同一个口令
- **WHEN** 连续导出两次
- **THEN** 两份文件字节不完全相同
- **AND** 两份都能用同一口令解密

#### Scenario: 口令不落盘

- **GIVEN** 用户导出一份加密备份
- **WHEN** 检查应用私有目录与 SharedPreferences
- **THEN** 找不到口令明文
- **AND** 换设备后凭口令仍可解密

**理由**：GCM 复用 IV 会直接破坏机密性；把任何设备绑定密钥（含历史上的
Keystore 数据库口令）当备份口令，是「本机一切正常、换机永久打不开」的最隐蔽自毁。

---

### Requirement: 加密编解码为纯 JVM 且错口令不改账本

`SecureBackupCodec` SHALL 只用 `javax.crypto` / `java.util.zip` / `java.security`，
SHALL NOT 依赖 Android SDK。错口令、密文篡改、文件截断或 MAGIC 不匹配
SHALL 抛出明确异常，且系统 MUST NOT 调用 `importBackup()`、原账本 MUST 完全不变。

#### Scenario: 错口令

- **GIVEN** 用 `abc123` 导出的备份
- **WHEN** 用 `wrong` 解密
- **THEN** 提示「口令错误或备份文件已损坏」
- **AND** 不区分是口令错还是文件坏
- **AND** 账本数据一条未变

#### Scenario: 密文被篡改

- **GIVEN** 加密备份的某个密文字节被翻转
- **WHEN** 解密
- **THEN** GCM tag 校验失败并抛异常
- **AND** 不产生部分可读的 JSON

**理由**：GCM 自带完整性校验；不区分「口令错」与「文件坏」可避免口令探测。
纯 JVM 才能在无模拟器环境里把往返与失败路径都测掉。

---

### Requirement: SAF 导出导入且零存储权限

导出与恢复 SHALL 通过 `ActivityResultContracts.OpenDocumentTree` 由用户选择
**文件夹**（第 134 批为支持同目录可选图标伴随包而翻转，旧
`CreateDocument` / `OpenDocument` 单文件契约正式作废），二者 SHALL 用
`ContentResolver.openOutputStream` / `openInputStream` 读写 URI。
系统 MUST NOT 申请 `READ/WRITE_EXTERNAL_STORAGE`，
MUST NOT 用 `File(path)` 写公共目录。
设置页 MUST NOT 再提供「导出明文 JSON」入口。

系统 DocumentsUI 内部的返回键逐层退父目录是 Android 原生行为，
应用 MUST NOT 尝试拦截或在其上叠自定义取消按钮。
应用 SHALL 通过 `takePersistableUriPermission` 记住上次使用的文件夹，
SHALL 以该 Uri 作为 `EXTRA_INITIAL_URI` 传给 `OpenDocumentTree.launch()`，
并 SHALL 提供「直接用此目录」入口使常规导出 / 恢复完全不进系统选择器。
持久化权限失效时 SHALL 回退到从根起步并提示重新选择，MUST NOT 崩溃。
该文件夹 Uri 是本机授权，MUST NOT 进加密备份 payload；
与自动快照目录是两个独立偏好，MUST NOT 混用。

#### Scenario: 导出备份

- **GIVEN** 用户点击「导出加密备份」并输入口令
- **WHEN** 系统文件选择器打开
- **THEN** 用户自行选择手机本地或同步文件夹
- **AND** 应用权限列表仍无存储权限
- **AND** 写出的文件用文本编辑器打开看不到明文分类名与金额

#### Scenario: 覆盖导入二次确认

- **GIVEN** 用户选择一份备份进行恢复
- **WHEN** 确认前
- **THEN** 弹窗说明「将全量替换现有全部数据」
- **AND** 取消则不写任何数据
- **AND** 确认后走既有单事务 `importBackup()` 并自动重算余额

#### Scenario: 放弃选择不再逐层退（第 138 批）

- **GIVEN** 用户此前已选过某坚果云子目录并完成过一次导出
- **WHEN** 再次点「导出加密备份」并选「直接用此目录导出」
- **THEN** 不打开系统目录选择器，直接进口令框且显示目标文件夹名
- **AND** 按一次返回即退回 App 界面，不写任何数据

#### Scenario: 目录授权失效

- **GIVEN** 用户在系统设置里撤销了目录授权，或该目录已被删除
- **WHEN** 打开数据与备份页
- **THEN** 显示「上次目录授权已失效」提示，卡片点击从根目录起步
- **AND** 不抛异常、不残留半可用 Uri、不跳过恢复的二次确认勾选

**理由**：Android 官方明确 SAF 由用户参与选择、无需任何存储权限；
覆盖导入是最危险的操作，二次确认不能省。第 134 批把手动路径改成选目录
后，系统选择器的逐层返回成为常态摩擦；本批不试图改变系统行为，
只把「进系统选择器」从每次必经降为偶尔才需要。

### Requirement: 备份 schemaVersion 升至 2 且兼容 v1

`BackupSchema.CURRENT` SHALL 为 2、`MIN_SUPPORTED` SHALL 保持 1。
`BackupEnvelope` 的四项头部字段 MUST NOT 改动。
系统 SHALL 能导入 `schemaVersion = 1` 的加密备份且解析成功。

#### Scenario: 导入 v1 备份

- **GIVEN** 一份 v1 导出的 `schemaVersion = 1` 加密备份
- **WHEN** 用 v1.1 包导入
- **THEN** 解码与落库成功、全量替换现有数据
- **AND** 模板与周期规则列表为空
- **AND** 余额重算后净资产与备份一致

#### Scenario: 拒绝过高版本

- **GIVEN** 一份 `schemaVersion = 99` 的备份
- **WHEN** 解码
- **THEN** 抛出「备份版本高于当前应用」
- **AND** 现有账本完全不变

**理由**：`ignoreUnknownKeys = true` + 新增字段带默认值，
v1 JSON 缺两个键时会解析成空列表，兼容不需要额外分支。

---

### Requirement: 模板与周期规则纳入备份且全量替换语义一致

`BackupPayload` / `LedgerSnapshot` SHALL 增加 `templates` 与
`recurringRules` 两个列表，均带 `emptyList()` 默认值。
`exportSnapshot` SHALL 导出两张新表的全量数据，
`importBackup` SHALL 先清空再插入，事务末尾 SHALL 重算余额。
`BackupCounts` SHALL 增加两项带默认值的计数。

#### Scenario: v2 往返

- **GIVEN** 账本里有 3 条模板与 2 条规则
- **WHEN** 导出再导入
- **THEN** 模板 / 规则的字段全量一致
- **AND** `BackupCounts` 报告 3 / 2

#### Scenario: v1 备份清空规则

- **GIVEN** 当前有模板与规则，导入一份 v1 备份
- **WHEN** 覆盖导入完成
- **THEN** 模板与规则被清空
- **AND** 这与「全量替换」语义一致，不算数据丢失

**理由**：规则存 SharedPreferences 就进不了备份，换设备会全丢；
进 Room 并纳入 payload 才能「数据随时可带走」。

### Requirement: 备份 schemaVersion 升至 3 且兼容 v1 与 v2

`BackupSchema.CURRENT` SHALL 为 3、`MIN_SUPPORTED` SHALL 保持 1。
`BackupEnvelope` 四项头部字段 MUST NOT 改动。
系统 SHALL 能导入 `schemaVersion = 1` 与 `= 2` 的加密备份。

#### Scenario: 导入 v1 备份

- **GIVEN** 一份 v1 加密备份（无 templates / recurringRules / budgets / linkedRecordId）
- **WHEN** 用 6b 包导入
- **THEN** 解码与落库成功、新增列表为空、linkedRecordId 为 null
- **AND** 余额重算后净资产一致

#### Scenario: 导入 v2 备份

- **GIVEN** 一份 v2 加密备份（含模板与规则、无 budgets / linkedRecordId）
- **WHEN** 用 6b 包导入
- **THEN** 模板与规则完整保留、budgets 为空
- **AND** 余额重算后净资产一致

**理由**：`ignoreUnknownKeys` + 新字段带默认值，
旧 JSON 缺键时自动补空列表 / null，兼容不需要额外分支。

---

### Requirement: 预算规则与 linkedRecordId 纳入备份

`BackupPayload` SHALL 增加带默认空列表的 `budgets`，
`BackupRecord` SHALL 增加带默认 null 的 `linkedRecordId`，
`BackupCounts` SHALL 增加 `budgets` 计数。
`exportSnapshot` SHALL 导出全部预算，
`importBackup` SHALL 先清空再插入，事务末尾 SHALL 重算余额。

#### Scenario: v3 往返

- **GIVEN** 3 条预算规则与一条带 linkedRecordId 的 SETTLEMENT
- **WHEN** 导出再导入
- **THEN** 预算字段全量一致、SETTLEMENT 关联不丢失
- **AND** `BackupCounts` 报告 budgets = 3

#### Scenario: v1 备份清空预算

- **GIVEN** 当前有预算规则，导入一份 v1 备份
- **WHEN** 覆盖导入完成
- **THEN** 预算被清空
- **AND** 这与「全量替换」语义一致

**理由**：预算塞 SharedPreferences 就进不了备份，换设备全丢；
进 Room 并纳入 payload 才能「数据随时可带走」。

### Requirement: 备份 schemaVersion 升至 4 且兼容 v1 至 v3

`BackupSchema.CURRENT` SHALL 为 4、`MIN_SUPPORTED` SHALL 保持 1，
`BackupEnvelope` 四项头部字段 MUST NOT 改动。
`BackupRecord` SHALL 增加带默认值的 `currencyCode`，
系统 SHALL 能导入 `schemaVersion` 为 1 / 2 / 3 的加密备份。

#### Scenario: v3 备份导入

- **GIVEN** 一份含 budgets 与 linkedRecordId、无 currencyCode 的 v3 备份
- **WHEN** 用 6c-1 包导入
- **THEN** 全量一致、旧流水币种默认 HKD、budgets 完整保留

#### Scenario: v4 往返

- **GIVEN** 一条 CNY 流水
- **WHEN** 导出再导入
- **THEN** 币种字段保持 CNY

**理由**：DTO 新字段带默认值 + `ignoreUnknownKeys` 让旧备份缺键自动补 HKD，
兼容不需要额外分支；信封头部不动保证既有解析器不返工。

### Requirement: CSV 明文导出格式

CSV 明文导出 MUST 带 `importSource` 与 `sourceId` 列，导入缺列按空串处理；
加密备份 DTO 亦 MUST 携带这两个字段。系统 SHALL 按首行表头把文件区分为
「本 App 自有导出格式」与「第三方账单格式」，MUST NOT 靠文件名判定。
自有导出文件 SHALL 由「从 CSV 重建」入口处理，第三方账单 SHALL 由
「导入账单」处理；把自有文件投进「导入账单」SHALL 给出明确引导而
MUST NOT 静默兼容或静默丢弃。二次重建 MUST 继续按
`UNIQUE(importSource, sourceId)` 幂等（0 写入）。

**导出格式 ≠ 重建格式**：自有 CSV 只有 11 列流水，不含账户表与分类树。
「从 CSV 重建」SHALL 只定义为「在已有账户 / 分类体系上回灌
`EXPENSE` / `INCOME` 流水」；清库 / 换机后的完整重建 SHALL 走
「从加密备份恢复」或「自动快照与恢复」，MUST NOT 在按钮、说明或帮助文本里
引导使用者清库后用 CSV 重建。该入口 SHALL 使用 `rebuildFromOwnCsv` 专用
写路径，MUST NOT 复用 `importRecords` 的严格行级校验；MUST 与
`importBackup` 共用「单事务 + 末尾重算 + 失败整库回滚」骨架。
归档账户与停用分类 SHALL 视为已知（历史归属仍有效），MUST NOT 判成缺失。
缺账户 / 缺分类 MUST NOT 抛异常中断整批，SHALL 跳过受影响行、
在结果摘要里逐项列出缺失名称，并给出「先建立体系或改用加密备份 /
快照恢复」的可操作引导；分类清单换名导致的失配 SHALL 在摘要里说明，
MUST NOT 被表述成数据损坏。

#### Scenario: 导出文件被投进账单入口
- **WHEN** 使用者把本 App 导出的 CSV 选进「导入账单」
- **THEN** 页面提示改用「从 CSV 重建」（需已有账户与分类）或完整重建走加密备份 / 快照，账本不改动

#### Scenario: 自有文件重建
- **WHEN** 使用者把本 App 导出的 CSV 选进「从 CSV 重建」
- **THEN** 仅 `EXPENSE` / `INCOME` 且账户与一级分类齐备的行进入确认计划
- **AND** 转账、无账户、无一级分类的行以带行号的说明明确列出跳过
- **AND** 归档账户、停用分类不算缺失，历史归属仍可回灌
- **AND** 确认后单事务写入、末尾重算，来源字段原样保留

#### Scenario: 缺账户或分类时不整批失败
- **WHEN** 当前库无同名账户或分类（含刚卸载重装、v0.2.14 换过分类清单）
- **THEN** 不抛「账户不存在或已归档」，缺项名称逐项列出，受影响行跳过，其余行照常写入
- **AND** 结果摘要提示先建立上述账户 / 分类，或改用加密备份 / 快照恢复做完整重建
- **AND** 事务仍整体提交或整体回滚，账本不留半截数据

#### Scenario: 导出再重建同一份 CSV
- **WHEN** 在已有账户与分类体系上用同一份导出文件重建两次
- **THEN** 第二次全部行按来源唯一键跳过，写入 0 条

#### Scenario: 缺列兼容
- **WHEN** 重建一份没有 `importSource` / `sourceId` 列的旧 CSV
- **THEN** 按空串解析，不报错，手工流水仍不受唯一索引约束

### Requirement: 账单导入解析失败整体回滚

系统 SHALL 提供两种互不冲突的账单导入入口：自定义极简 CSV / TSV 账单导入，
以及 Firefly III 6.6.x `transactions.csv` 导出导入。
自定义极简 CSV 的解析 MUST 为纯 JVM 且先全量校验，
任一行非法（金额、类型、日期、账户名、分类名）SHALL 返回带行号的错误报告，
且 MUST NOT 进入写入事务。
校验全部通过后 SHALL 展示「将写入 N 条」确认，
确认后 SHALL 在单个事务内批量写入并在末尾重算余额，
MUST NOT 留下半套数据。
自定义极简 CSV 导入 SHALL 只接受 `EXPENSE` / `INCOME`，
MUST NOT 生成 TRANSFER 或 SETTLEMENT；该限制**仅约束自定义极简 CSV 入口**，
不适用于 Firefly III 导出导入。
`currencyCode` 列 SHALL 在自定义极简 CSV 导入时被忽略，币种 MUST 从账户继承。
第 23 批：导入前 SHALL 按「金额分相同 + 同一账户 + localDate ±1 天」生成疑似匹配候选，
逐笔由使用者勾选「跳过该行 / 仍导入」；MUST NOT 自动合并、静默删除或按描述文本判等。
确认后 SHALL 只写入未勾选跳过的行，结果 SHALL 报告疑似匹配数与按勾选跳过的行数。

#### Scenario: 一行非法金额

- **GIVEN** 一份 10 行自定义极简 CSV，其中第 7 行金额写成 `abc`
- **WHEN** 导入
- **THEN** 报告「第 7 行：金额格式非法」且账本零变化
- **AND** 不产生任何流水、余额不变

#### Scenario: 合法导入

- **GIVEN** 10 行合法自定义极简 CSV，其中 2 行与已有流水重复
- **WHEN** 确认导入
- **THEN** 写入 8 条、报告「跳过 2 条重复」
- **AND** 余额重算后各账户一致、币种从账户继承

**理由**：导入是最容易写脏账本的路径；
「先全量校验 + 单事务 + 末尾重算」沿用 `importBackup` 已验证的范式。
Firefly III 入口是另一种文件格式，不能因为这里有 `EXPENSE / INCOME` 限制
就推断系统整体禁止导入 TRANSFER。

### Requirement: CSV 与加密备份携带收款方

CSV 表头 SHALL 增加第 9 列 `counterparty`，导出 SHALL 写出该列；
导入时该列 SHALL 为**可选**（缺列按空串处理），保证旧 8 列 CSV 仍可导入。
加密备份的 `BackupRecord` / `BackupTemplate` / `BackupRecurringRule`
SHALL 带 `counterparty: String = ""`，往返后 MUST NOT 丢失。
导入去重键 MUST NOT 包含 `counterparty`。

#### Scenario: 往返一致

- **GIVEN** 一条收款方为「盒马」的支出
- **WHEN** 导出加密备份再导入
- **THEN** 该流水收款方仍为「盒马」

#### Scenario: 旧 CSV 仍可导入

- **GIVEN** 一份只有 8 列、无 `counterparty` 的 CSV
- **WHEN** 解析
- **THEN** 不报「表头缺少列」
- **AND** 每行收款方为空串

**理由**：使用者上一版导出的测试数据要能带回新装包；同时收款方
要能在电脑 Excel 与备份里一起核对。

### Requirement: Firefly III 导出导入

系统 SHALL 提供 Firefly III 6.6.x `transactions.csv` 的一次性历史迁移。
解析 MUST 按列名别名映射表头并复用引号状态机，MUST 为纯 JVM 且先全量校验，
任一行非法 SHALL 返回带行号的错误且 MUST NOT 进入写入事务。
解析通过后 SHALL 展示映射预览：待映射账户数、待映射分类数、
将写入流水数、期初余额行数、跳过行数、外币与不支持类型的提示。
账户与分类 SHALL 逐项可改：同名已有项自动建议，允许一键新建或跳过分类。
确认后 SHALL 在单个事务内按需新建账户与两级分类、批量写入流水、
末尾重算余额；任一行失败 SHALL 整体回滚。
导入 SHALL 给每条流水写入 `importSource = FIREFLY_III` 与 `sourceId = journal_id`，
由 `records(importSource, sourceId)` 复合唯一索引保证数据库级幂等；
备注里的 `ff3:<journal_id>` 只作人类可读线索，MUST NOT 再当去重键。
`AppDatabase.version` SHALL 升到 2 且不注册 Migration，使用者 MUST 卸载重装并先导出备份；
MUST NOT 引入网络权限或含网络行为的依赖。

#### Scenario: 真实样本迁移

- **GIVEN** 一份 6.6.6 导出的 1916 行 `transactions.csv`
- **WHEN** 解析并确认导入
- **THEN** 报告「1753 条支出 / 74 条收入 / 75 条转账 / 14 条期初余额」
- **AND** 支出取来源账户、收款方取外部对方账户；收入取目标账户、付款方取外部对方账户
- **AND** 期初余额转成账户 `initialBalanceCents` 且不生成流水
- **AND** 每条带唯一键 `FIREFLY_III / journal_id`，重复导入第二次全部跳过

#### Scenario: 已有账户的期初余额

- **GIVEN** 某 FF3 账户映射到 App 内已存在的同名账户
- **WHEN** 未打开「覆盖已有账户的期初余额」
- **THEN** 不修改该账户现有 `initialBalanceCents`
- **AND** 对应期初行计入跳过数并在结果里明示

**理由**：一次性搬家最怕悄悄改掉使用者正在核对的余额；
零表结构幂等键符合稳定版前不背升级负担的约束。

---

### Requirement: 导入结果反馈与当前页刷新

所有导入 / 备份恢复成功后，系统 SHALL 在对应页面给出整页结果视图
（写入 / 跳过 / 新建账户 / 新建分类 / 期初应用 / 期初跳过，附耗时与文件总行数）
并附一次 Snackbar 反馈，MUST NOT 只用一行容易被挤出屏幕的 message，
也 MUST NOT 在写入完成后自动返回。写入失败 SHALL 同样显示结果视图并给出失败原因，
MUST NOT 停留在运行中动画。
写入期间 SHALL 显示「正在写入 N 条」与进度指示，MUST NOT 只把确认按钮置灰。
Firefly III 结果视图 SHALL 提供「去看明细」（成功时）与「完成」入口。
结果状态 MUST 由 `MutableStateFlow.update` 原子更新，MUST NOT 被并行的
分类 / 账户 reload 协程基于旧快照覆盖回运行中态；长耗时写操作的状态机
SHALL 有单一出口，MUST NOT 在多个分支分别赋值结果。
写操作成功后 SHALL 发一次进程内数据变更事件，明细 / 资产 / 统计 MUST
在**当前月份 / 当前币种**立即重查，使用者 MUST NOT 靠「切月份再切回来」触发刷新。
明细页与资产页 SHALL 各自使用官方 `PullToRefreshBox` 提供下拉刷新：
手势只在可滚动内容已到顶部、不能继续上划时接管，超过阈值松手触发，
刷新完成 SHALL 给出结果反馈；两页刷新标志 MUST 相互分离且与首屏加载分离。
MUST NOT 用教手势的常驻小字、MUST NOT 自造拖动动画、MUST NOT 额外增加
TopAppBar 无障碍刷新按钮（使用者明确要求不增加业务按钮）。

#### Scenario: 导入后不切月份

- **GIVEN** 使用者在明细页当前月份，从设置页完成一次 Firefly III 导入
- **WHEN** 回到明细页
- **THEN** 当前月份立即出现新流水，月度合计与日头同步更新
- **AND** 列表滚动位置与筛选条件不因刷新而被清空


#### Scenario: 写入结果的原子性

- **GIVEN** 一次 1916 行 Firefly III 导入，写入期间同时触发分类与账户列表重载
- **WHEN** 事务提交、结果状态与两个重载先后完成
- **THEN** 页面显示整页结果视图（含写入 / 跳过 / 耗时 / 总行数）
- **AND** MUST NOT 被任一重载协程覆盖回「正在写入」或回到选文件说明

#### Scenario: 资产页下拉刷新

- **GIVEN** 资产页账户列表已滚到顶部
- **WHEN** 使用者向下拉超过阈值并松手
- **THEN** 账户与按币种小计重查，显示 Snackbar 反馈，且不出现双转圈

### Requirement: 自动快照自包含且可跨卸载重建
写入外部授权目录的快照 SHALL 使用 `SecureBackupCodec` 加密并带 SHA-256 校验和与 schema 版本；恢复时 SHALL 仅凭使用者自设备份口令解密，MUST NOT 依赖任何设备绑定密钥或数据库口令。裸 `.db` 文件 MUST NOT 作为重建依据，主库 MUST 留在内部私有目录。第 50 批去加密后，这条「快照自包含」是导出侧唯一保留的加密边界，MUST NOT 倒退。

#### Scenario: 卸载重装后重建
- **WHEN** 使用者误卸载后重装并重新授权同一目录、选择最近快照
- **THEN** 校验通过、凭口令解密、单事务重建并完成余额重算
- **AND** 账户、分类、流水、模板、预算与统计合计与快照一致

#### Scenario: 原子写与保留策略
- **WHEN** 快照写入过程中被中断
- **THEN** 目录里 MUST NOT 出现被当成成品的半截文件
- **AND** 成品文件保留最近 7 份，临时文件优先清理

### Requirement: 卸载时给出保留数据确认
Manifest SHALL 声明 `android:hasFragileUserData="true"`；该声明 MUST NOT 被当作对「清除数据」的保障，也不得替代外部快照。

#### Scenario: 手滑卸载
- **WHEN** 使用者在卸载对话框操作
- **THEN** 系统提示是否保留此应用的数据

### Requirement: 导出与重建保留启用态
CSV 导出与加密备份 DTO SHALL 包含 `categories.enabled`，重建后停用状态 MUST NOT 丢失；导出 MUST 读取全量分类，MUST NOT 因停用而漏掉历史归属。

#### Scenario: 重建后状态一致
- **WHEN** 导出后清库再导入
- **THEN** 各分类的启用 / 停用状态与导出前一致


---

## 第 123 批：FF3 二级分类自动推断与账户名尾号提取

### Requirement: Firefly III 分类映射自动推断到同名二级

「Firefly III 导入」预览生成时 SHALL 对 `ck.root` / `ck.child` 做四级推断，
推断 SHALL 由纯 JVM 出口 `FireflyCategoryInference.pick()` 承载，
候选 MUST 先按 `type` 隔离并排除归档项：

1. 一级名 == `root` 且其下二级名 == `child` 恰好一条 → 自动映射到该**二级 id**；
2. 仅一级名恰好一条命中 → 映射到该一级（与第 74 批行为一致）；
3. 一级未命中但同 `type` 下二级名 == `child` 全局恰好一条 → 映射到该二级；
4. 其余 → `targetCategoryId = null`，保持「按原名自动新建」。

**多命中 MUST NOT 猜**：一级同名多条、或二级同名多条时 SHALL 返回 null，
由使用者在预览页用全量只读选择器手动指定。
自动命中二级时 `targetDisplayName` SHALL 为「一级名 / 二级名」，
`targetCategoryId` SHALL 仍是唯一真相源，MUST NOT 退回按名称匹配。
`LedgerRepository.importFirefly` 的按 id 精确映射分支 SHALL 零改动。

#### Scenario: FF3「餐饮-外卖」对上本机「餐饮 / 外卖」

- **GIVEN** 本机已存在一级「餐饮」(EXPENSE) 与其下二级「外卖」
- **WHEN** 导入含 `category = "餐饮-外卖"` 的 Withdrawal 行并打开映射预览
- **THEN** 该行副行显示「映射到 · 餐饮 / 外卖」，无需点「选择分类」
- **AND** 确认导入后流水 `categoryId` = 该二级 id、`rootCategoryId` = 餐饮 id
- **AND** MUST NOT 新建同名二级

#### Scenario: 二级名跨父级重名时不猜

- **GIVEN** 使用者手工在「交通」与「养车」下各建了名为「洗车」的二级
- **WHEN** 导入含 `category = "生活-洗车"` 且本机无「生活」一级的 FF3 行
- **THEN** 该行不自动预填，保持「按原名自动新建」
- **AND** 使用者仍可点「选择分类」手动指定任一二级

**理由**：清单 v5 的 100 个二级名跨父级零重复，全局唯一命中是安全的；
但使用者手工造的重名不受清单约束，沿用既有「多命中不猜」口径。

### Requirement: Firefly III 账户名自动提取卡号后四位

「Firefly III 导入」SHALL 由纯 JVM 出口 `FireflyAccountName.parse()`
从源账户名解析 `(纯名, 后四位?)`，SHALL 复用
`AccountCsvMatch.parseAccountCell` 的括号口径，并补 FF3 特有的
全角括号、裸尾数与分隔尾数（`交通银行信用卡2203` / `中国银行9565` /
`中国石化加油卡-5663`）。解析边界 SHALL 为：末尾恰好 4 位数字、
纯名长度 ≥ 2 且至少含一个非数字字符、纯名 MUST NOT 为纯数字；
非四位后缀（如 `我的卡 (12)`）与无尾号名（`支付宝花呗`）MUST NOT 被改写。
`FireflyAccountChoice` SHALL 新增 `sourceCardLast4` 承载源尾号，
MUST NOT 复用表示映射目标的 `targetCardLast4`。

匹配已有账户 SHALL 走既有 `resolveAccount(AccountRef 列表, ParsedAccount)`，
按 `(纯名, last4)` 复合键并继承第 98 批卡种词归一：
`Unique` 才自动映射，`Missing` / `Ambiguous` 保持 `isNew`，
MUST NOT 静默取同名第一张卡。新建账户 SHALL 写
`name = 纯名` 与 `cardLast4 = 源尾号`。预览行 SHALL 显示「识别尾号 xxxx」，
使用者仍可在下拉里改。

`plan.accountNames` SHALL 继续以**原始名**作 `accountIds` /
`openingBySource` 的 key，`inferAccountType` SHALL 继续吃原始名，
两者 MUST NOT 因解析而改变。解析结果 MUST NOT 写回既落库的账户名。

#### Scenario: 裸尾数与同名两卡

- **GIVEN** FF3 含 `中国银行9565` 与 `中国银行7375` 两个账户名，
  本机已有「中国银行」两张卡且 `cardLast4` 分别为 9565 / 7375
- **WHEN** 打开映射预览
- **THEN** 两行分别显示「识别尾号 9565」「识别尾号 7375」并各映射到对应卡
- **AND** 确认导入后两账户的流水不交叉，`newAccounts = 0`

#### Scenario: 本机还没有该账户

- **GIVEN** FF3 含 `交通银行信用卡2203` 且本机无同名账户
- **WHEN** 确认导入
- **THEN** 新建账户名为「交通银行信用卡」、`cardLast4 = "2203"`、
  类型仍为 `LIABILITY`
- **AND** 预览行与资产页展示为「交通银行信用卡 (2203)」，
  MUST NOT 出现「交通银行信用卡2203 (2203)」

#### Scenario: 不误伤与零回归

- **GIVEN** FF3 含 `支付宝花呗`、`美团月付`、`我的卡 (12)`
- **WHEN** 打开映射预览并确认导入
- **THEN** 三者账户名原样保留、`cardLast4 = null`
- **AND** 三态期初、第二次导入幂等、分类选择器零回归

**理由**：`cardLast4` 列自第 30 批已存在，零改表即可补齐；
`AccountCsvMatch` 的正则属自有 CSV 口径，扩它会破坏第 98 批零回归，
故另建 FF3 专用出口并复用其 `parseAccountCell` / `resolveAccount`。


---

## 第 134 批修订（v0.2.113）：备份内容补齐 + 图标改为可选伴随包

**触发**：使用者实测「账户关联预制图标，备份恢复后关系丢失」，要求盘点还有哪些会丢。

**根因**：`AccountEntity.iconRef` 未进 `BackupAccount` DTO；回收站
`exportSnapshot()` 是手工构造 `BackupRecord`，漏了 `description` / `deletedAt`；
用户配置偏好除分期计划外全不进备份；虚拟账本定义按第 91 批结论不进备份。

**补齐**：`iconRef` / `description` / 原 `deletedAt` /
`BackupPreferences` 白名单 9 项 / `BackupVirtualBooks`，`CURRENT 12 → 13`
（`MIN_SUPPORTED` 仍 1，信封四头不动，零改表）。
安全类偏好（PIN / 应用锁 / 防截屏 / 日志 / 快照口令）刻意排除。

**图标按使用者判断做成可选增强**：PNG 不进加密主 DTO，改为同目录
明文 `.icons.zip` 伴随包；导出/恢复从单文件 Uri 改成**选目录**。
漏拷图标包只丢装饰、数据完整，`custom:` 关联降级 null。
恢复顺序为「DB 事务先提交 → PNG 后落盘 → 按实际落盘集合降级」，
避免 DB 回滚留下孤儿文件。zip 有文件名白名单 / 路径穿越 / 体积 / PNG 头校验，
损坏包忽略不阻断。自动快照同套规则。

**翻转留痕**：第 91 批「虚拟账本定义不进备份 DTO、换机需按原名重建」
正式翻转；`VirtualBookStore` 注释、`VirtualBookSettingsScreen`、`AppFacts`
机制条目与 FAQ、图标管理页文案逐处同步。

**不改**：表结构 / `AppDatabase.version = 13` / `Migrations.ALL` /
全量替换语义 / 加密编解码与信封四头 / CSV 列 / 统计与余额真相源 /
4 Tab / 三条铁律 / 零新增依赖与权限。


---

## 第 135 批修订（v0.2.114）：多份备份不再静默挑

**触发**：使用者问「备份目录下有多个备份文件，恢复时候也没让选择恢复哪个」。
第 134 批 `findBackup` 实为「固定名一票否决，否则按文件名字典序倒序取第一个」，
页面与结果都不显示选了哪份——恢复是全量替换，却偷偷替用户决定，
与分类推断 / 账户解析「多命中不猜、留手动」的口径相反。

**修订**：0 个明确提示并给「去自动快照」出口；1 个直进密码弹窗但显示
「将恢复：xxx.olbk」；≥2 个弹选择清单（文件名 / 大小 / 修改时间 /
是否带图标包，按修改时间倒序、取不到退回文件名倒序），点选才恢复。
结果摘要补「恢复自 xxx」，图标包按选中那份派生，取消不写任何数据。

**不改**：导出同名覆盖语义、备份 `CURRENT 13`、信封四头、加密编解码、
图标包格式、表结构、统计口径、零新增依赖与权限。
`AppDatabase.version = 13` 不动 → v0.2.113 可直接覆盖 v0.2.114。

**新增书面口径**：导出是「覆盖同名」，不是「每次留一份」；
要历史请用自动快照（保留 7 份）。自动快照 `.ledgerbak` 仍走自己的列表页，
不混入数据备份入口，避免一名两态。


---

## 第 136 批修订（v0.2.115）：自动快照触发时机写进契约

**触发**：使用者打开「每日自动快照」后实测打开应用没有备份，问触发时机。
第 31 批实为 `setInexactRepeating(ELAPSED_REALTIME_WAKEUP, 开机时长 + 1 天, 1 天)`：
首次约 24 小时后、时间随开机漂移、**AlarmManager 不跨重启持久**，
而 `auto_enabled` 仍在 prefs → 重启后开关显示「开」却再也不触发。
三道前置失败静默 `return`、写失败只 `Log.w`，页面完全看不出来。
本 spec 此前只定义加密 / 校验和 / 保留 7 份 / 原子写，**没有触发时机 Requirement**。

**修订（使用者 Q4 = 每天 0 点固定）**：

- `RTC_WAKEUP` 对齐本地次日 0 点 + 触发后自我重排；删除旧 `ELAPSED_REALTIME_WAKEUP`
- 零新增权限：`MainActivity.onResume` 与快照页刷新调幂等 `ensure()` 恢复调度
- 补写判定用**本自然日尚无成功快照**，不是「距上次 > 24h」——
  后者与固定 0 点组合会一天两份、冲掉 7 份保留；前者保证**每天最多一份**，
  且 0 点边界固定，方便「恢复快照之后开始补录」
- 三道前置失败写进 prefs，页面三行显示 上次成功 / 下次预计 / 上次失败
- `AtomicBoolean` 防定时广播与打开补写并发写两份

**不改**：快照加密 / SHA-256 / 保留 7 份 / 原子写 / 目录授权 / 恢复流程 /
加密备份 payload / `CURRENT 13` / `AppDatabase.version 13` / 统计口径。
**零改表 → v0.2.114 可直接覆盖 v0.2.115。**


---
## 第 141 批归档补入（2026-12-04）

> 本节由 17 个活跃 change 的 delta 归档合入。**主 spec 原有的 Requirement 全部保留、零覆盖**：同名条目普遍含更晚批次的修订段落，
> 用 delta 整块替换会把旧正文写回去。以下仅补入「主 spec 既无同名标题、正文特征句也未出现」的原创需求。
> 每条标注来源 change；完整 delta 原文见 `openspec/changes/archive/2026-12-04-<change>/specs/`。

<!-- 归档来源: refine-firefly-mapping -->
### Requirement: Firefly III 分类映射使用全量分类选择器按 id 精确映射
Firefly III 导入预览页 SHALL 为每个 FF3 分类键（`EXPENSE|一级|二级` /
`INCOME|一级|二级`）提供分类映射，MUST NOT 用 `DropdownMenu` 逐项列出分类。
分类本体 SHALL 通过既有只读全量选择器 `CategorySelectDialog` 选择：
搜索 + 左侧一级分组导航 + 右侧彩色图标网格，按 `RecordType` 过滤、
归档项不进选择器、点任一项立即回填并关闭。
选择器返回值 SHALL 以 `CategorySelectChoice.categoryId` **按 id** 写入
`FireflyCategoryChoice.targetCategoryId`，`displayLabel` 写入
`targetDisplayName` 供预览回显；可指向一级或二级分类。
「更多映射方式」下拉 MUST 只含「按原名自动新建」「不设分类」两个**动作**，
MUST NOT 含任何分类项。
执行层 `importFirefly` 在 `targetCategoryId != null` 时 SHALL 直接按 id
命中既有 `categories` 行，MUST NOT 再按名字新建 / 复用，也 MUST NOT
把 FF3 的二级名挂成新子类；选一级时 `rootCategoryId = id` 且
`categoryId = rootCategoryId`，选二级时 `rootCategoryId = parentId`
且 `categoryId = id`。类型不一致（`EXPENSE` 映射到收入分类）SHALL
报错并整批回滚；目标 id 不存在 SHALL 报错并整批回滚。
`targetCategoryId == null && !skip` 时 SHALL 保留「按 FF3 原名自动新建」
旧路径；`skip` SHALL 保持「不设分类」。
同名一级自动预填 SHALL 同样按 id 写入，MUST NOT 再按名字匹配。
`CategorySelectDialog` / `CategorySelectChoice` / `CategoryDisplay` /
`colorHex` / 统计口径 / 加密备份 DTO MUST NOT 改动；
映射模型只在内存，MUST NOT 升表。

#### Scenario: 用选择器映射到已有二级分类

- **GIVEN** 库里有预制「餐饮 / 早餐」，FF3 分类键为 `EXPENSE|食|堂食`
- **WHEN** 点该行的「选择分类」，在搜索框输「早餐」并点选
- **THEN** 选择器关闭，副行显示「映射到 · 餐饮 / 早餐」
- **AND** `targetCategoryId` 为早餐的 id，`targetDisplayName` 为「餐饮 / 早餐」

#### Scenario: 选已有二级后不新建子类

- **GIVEN** 上一步映射已保存
- **WHEN** 确认写入并检查导入的支出流水
- **THEN** `categoryId` = 早餐 id、`rootCategoryId` = 餐饮 id
- **AND** 库里 MUST NOT 新增名为「堂食」或「食」的分类

#### Scenario: 用选择器映射到预制一级

- **GIVEN** 库里有预制一级「交通」，FF3 分类键为 `EXPENSE|行|交通`
- **WHEN** 在左分组导航点「交通」并点该一级格
- **THEN** 副行显示「映射到 · 交通」，`targetCategoryId` 为该一级 id
- **AND** 导入流水 `categoryId` 与 `rootCategoryId` 都等于该 id

#### Scenario: 下拉不含任何分类

- **WHEN** 点分类映射行的「更多映射方式」
- **THEN** 下拉只有「按原名自动新建」「不设分类」两项
- **AND** MUST NOT 出现任何分类名称或分类网格

#### Scenario: 两个动作仍可用

- **WHEN** 在下拉里分别点「按原名自动新建」「不设分类」
- **THEN** 前者清空 `targetCategoryId` / `targetDisplayName` / `skip`
  并走按 FF3 原名建树；后者置 `skip = true`，流水不带分类

#### Scenario: 按收支类型过滤

- **GIVEN** FF3 分类键 type 为 `INCOME`
- **WHEN** 打开选择器
- **THEN** 只列出收入类分类，MUST NOT 出现支出类分类
- **AND** 强制映射成支出 id 时 SHALL 报「分类映射类型不一致」并整批回滚

#### Scenario: 目标 id 不存在

- **GIVEN** 映射里 `targetCategoryId` 指向已被清理的 id
- **WHEN** 确认写入
- **THEN** 报「分类映射目标不存在」并整批回滚，账本不变

#### Scenario: 同名自动预填按 id

- **GIVEN** 库里已有一级「餐饮」，FF3 分类根名也是「餐饮」
- **WHEN** 进入预览页（未手动改映射）
- **THEN** 该行 `targetCategoryId` 自动为「餐饮」的 id
- **AND** MUST NOT 靠名字字符串匹配落位

#### Scenario: 零升表

- **WHEN** 检查 `AppDatabase` / `Migrations.ALL` / 各 Entity
- **THEN** `version` 仍为 7、`Migrations.ALL` 仍为空、Entity 零改动
- **AND** v0.2.52 可直接覆盖安装，数据不丢

---

<!-- 归档来源: refine-firefly-mapping -->
### Requirement: Firefly III 已有账户期初采用保持覆盖差额调整三态策略
`FireflyMapping` SHALL 用 `FireflyOpeningPolicy { KEEP, OVERWRITE, ADJUST }`
取代原布尔 `overwriteOpeningForExisting`，默认 `KEEP`。
预览页 SHALL 提供三态可选控件并逐态说明后果；账户映射行 SHALL 显示
「当前期初 ¥X · FF3 期初 ¥Y / 无（不动）」，使空账户与已有流水账户可区分。
`KEEP` 映射到已有账户时 SHALL 完全不动 `initialBalanceCents`，
FF3 期初行计入 `openingsSkipped`；新建账户 SHALL 仍用导出值作期初。
`OVERWRITE` SHALL 把 FF3 期初写入 `initialBalanceCents`，
MUST NOT 再附带 `targetName == name` 前置条件（改名映射同样生效）；
说明 MUST 明示「会重写余额真相源、已有流水的账户全部历史余额平移、
已对账余额会变」。
`ADJUST` SHALL 不改 `initialBalanceCents`，按
`delta = FF3 期初 − 当前期初` 经既有 `BalanceAdjustmentEntity`
（`source = FIREFLY_OPENING`）写入调整；末尾
`rebuildAllBalancesInternal()` SHALL 把 adjustments 计入余额，
使最终余额与 `OVERWRITE` 一致但历史起点不变。
同一账户已有 `FIREFLY_OPENING` 调整时 SHALL 不再插入第二条
（第二次导入同一份文件 MUST NOT 重复累加差额）。
三种策略 SHALL 只在「映射到已有账户且 FF3 文件里有该账户的 OPENING 行」
时生效；无 OPENING 行时 SHALL 不做任何处理，新建账户期初记 0。
FF3 期初行的 `currency_code` 仍 SHALL 被忽略、新建账户写死 `CNY`
（与「外币不折算、按主币种落账」一致）。

#### Scenario: KEEP 默认跳过

- **GIVEN** 已有账户「工商银行」当前期初 ¥1000，FF3 期初 ¥800
- **WHEN** 保持默认策略导入
- **THEN** `initialBalanceCents` 仍为 100000 分，期初行计入跳过报告
- **AND** 余额 = 原期初 + 已有流水 + 新导入流水，期初不被改写

#### Scenario: OVERWRITE 改名映射也生效

- **GIVEN** FF3 源名「Bank A」映射到已有「工商银行」（名字不同）
- **WHEN** 选「覆盖」并导入
- **THEN** `initialBalanceCents` 被写成 FF3 期初值
- **AND** MUST NOT 因 `targetName != name` 而静默跳过

#### Scenario: OVERWRITE 已有流水账户平移历史余额

- **GIVEN** 目标账户已有 12 条流水且已做过对账
- **WHEN** 选「覆盖」并导入
- **THEN** 期初被替换，`rebuildAllBalancesInternal()` 重算后
  所有历史余额整体平移，已对账快照与当前余额不再一致
- **AND** 预览页说明 MUST 已提前明示该后果

#### Scenario: ADJUST 不改写历史起点且终值一致

- **GIVEN** 当前期初 ¥1000、FF3 期初 ¥800、已有流水若干
- **WHEN** 选「差额调整」并导入
- **THEN** `initialBalanceCents` 仍为 100000 分
- **AND** 插入一条 `deltaCents = -20000`、`source = FIREFLY_OPENING` 的调整
- **AND** 最终余额与「覆盖」相同，但历史起点 / 已对账余额不变

#### Scenario: ADJUST 二次导入不重复累加

- **GIVEN** 已用「差额调整」导入过同一份文件
- **WHEN** 再次导入（流水按 `(FIREFLY_III, journal_id)` 全跳过）
- **THEN** 期初段 MUST NOT 再插入第二条 `FIREFLY_OPENING` 调整
- **AND** 余额 MUST NOT 被差额重复扣减

#### Scenario: 无 OPENING 行

- **GIVEN** FF3 文件里没有该账户的 `Opening balance` 行
- **WHEN** 分别用三种策略导入
- **THEN** 已有账户的期初三种策略都不做任何处理
- **AND** 新建账户期初记 0

#### Scenario: 预览两值回显

- **GIVEN** 账户映射到已有账户
- **WHEN** 查看预览页账户行
- **THEN** 显示「当前期初 ¥X · FF3 期初 ¥Y」，无 OPENING 行时显示「无（不动）」
- **AND** ¥X 取自 `(targetName, targetCardLast4)` 复合命中的账户，
  ¥Y 与 repository 的 OPENING 累加口径一致


---

## 第 123 批：二级分类自动推断与账户名尾号提取

---

<!-- 归档来源: add-discount-and-fee -->
### Requirement: 升表版本与迁移口径
`AppDatabase.version` SHALL 升到 7；按使用者既定「测试数据、
不考虑升级迁移」口径，`Migrations.ALL` SHALL 保持空、
`MigrationContractTest` SHALL 零改动。文档 MUST 明示
「覆盖安装会开库失败，MUST 先导出备份再卸载重装」，
MUST NOT 包装成「可直接覆盖安装」。

#### Scenario: 版本与迁移一致

- **WHEN** 静态检查核对 version / ALL / SQL 列名
- **THEN** version=7、ALL 为空、`MigrationContractTest` 断言不变

---

<!-- 归档来源: complete-backup-payload -->
### Requirement: 备份 DTO 覆盖账户图标关联与回收站全字段
`BackupAccount` SHALL 携带 `iconRef`，`LedgerMappers` 双向映射 MUST 覆盖它；
`BackupRecord` SHALL 携带 `deletedAt`，回收站导出 MUST 同时带上 `description`
与 `deletedAt`，导入 MUST 优先使用原删除时间。
全部新字段 SHALL 带默认值，v12 及更早备份缺键 SHALL 按
「无关联 / 恢复时刻 / 空描述」兼容。

#### Scenario: 预制图标关联往返

- **GIVEN** 账户显式关联 `preset:<key>`
- **WHEN** 导出加密备份再覆盖恢复
- **THEN** `iconRef` 不变，改名也不退回按名自动推断

#### Scenario: 回收站删除时间往返

- **GIVEN** 一条带描述、12 月 1 日删除的回收站流水
- **WHEN** 导出再恢复
- **THEN** 描述仍在，删除时间仍为 12 月 1 日，MUST NOT 变成恢复时刻

---

<!-- 归档来源: complete-backup-payload -->
### Requirement: 备份格式版本升至 13 且信封四头不动
`BackupSchema.CURRENT` SHALL 升到 13，`MIN_SUPPORTED` SHALL 保持 1。
信封四项头部字段与 `SecureBackupCodec` 编解码 MUST NOT 改变。
本版本是**备份格式版本**，与 Room `AppDatabase.version = 13` 互相独立；
本批 MUST NOT 改表结构、MUST NOT 注册 Migration。

**理由**：DTO 新增的是全部带默认值的可选字段，旧备份解析不受影响；
信封一旦改动会破坏 v1 起的所有兼容测试。


---

## 第 135 批 delta：目录里多份备份 MUST 由用户选择

---

<!-- 归档来源: complete-backup-payload -->
### Requirement: 导出与恢复改为选目录且图标为可选明文伴随包
手动「导出 / 恢复」SHALL 使用 `OpenDocumentTree`（目录 Uri）。
主备份 `offline-ledger-backup.olbk` SHALL 仍是口令加密单文件、数据自包含。
同目录 `*.icons.zip` SHALL 为**可选、明文、不加密**的自定义图标伴随包，
包名 SHALL 从主备份的实际 `COLUMN_DISPLAY_NAME` 派生。
本机无自定义图标时 SHALL 不生成该包。

恢复 SHALL 先扫描同目录图标包：有则解码到内存，无 / 损坏 / 恶意包
SHALL 忽略并提示，MUST NOT 阻断数据恢复。
DB 单事务提交成功后 SHALL 才把 PNG 写进 `filesDir`，再按实际落盘集合
把悬空 `custom:` 引用降级为 `null`；`preset:` 与 `auto` MUST NOT 被改动。
`IconPackCodec` SHALL 拒绝路径穿越、非法文件名、条目 / 单文件超限、
非 PNG 内容与 manifest 不一致。

自动快照 SHALL 使用同一套同 stem 图标包规则，清理旧快照时 SHALL 同步删除
孤立或过期的图标包。

#### Scenario: 只拷数据文件也能换机

- **GIVEN** 目录里只有 `.olbk`，没有 `.icons.zip`
- **WHEN** 从该目录恢复
- **THEN** 账户 / 流水 / 配置 / 虚拟账本全部恢复
- **AND** 缺失的自定义图标关联降级为自动推断，恢复成功并有汇总提示

#### Scenario: 图标包损坏不阻断数据

- **GIVEN** 同目录 `.icons.zip` 被截断或含路径穿越条目
- **WHEN** 从该目录恢复
- **THEN** 数据照常恢复，图标包被忽略，原账本不被半途改动

#### Scenario: DB 失败不留孤儿 PNG

- **GIVEN** 备份解密失败或外键校验不通过
- **WHEN** 触发恢复
- **THEN** 整事务回滚，`filesDir/account-icons/` 不新增任何文件

---

<!-- 归档来源: complete-backup-payload -->
### Requirement: 恢复前 MUST 列出目录备份并让用户明确选择
从文件夹恢复时，系统 SHALL 先列出该目录全部 `.olbk` 备份：

- **0 个**：SHALL 明确提示「没有找到 .olbk；自动快照是 .ledgerbak」，
  并 SHALL 提供前往自动快照页的出口；MUST NOT 把 `.ledgerbak` 混入本入口。
- **1 个**：SHALL 直接进入口令确认（零新增步骤），但口令弹窗
  SHALL 显示「将恢复：文件名」。
- **≥2 个**：SHALL 弹选择清单，每行含文件名 / 大小 / 修改时间 /
  是否带配套图标包，按 `COLUMN_LAST_MODIFIED` 倒序；provider 不提供时间时
  SHALL 退回文件名倒序。MUST NOT 静默选固定名、MUST NOT 按字典序默认取第一个。

选中后 SHALL 精确按该名字取文件与派生图标包；恢复结果 SHALL 写明
「恢复自 文件名」。取消选择 SHALL NOT 触发任何写操作。

第 134 批 `findBackup` 的「固定名一票否决 + 字典序倒序取第一个」正式翻转。

#### Scenario: 两份备份选旧档

- **GIVEN** 目录里有 `offline-ledger-backup.olbk`（旧）与 `备份-12月.olbk`（新），
  两者各有配套图标包
- **WHEN** 点「从文件夹恢复」并选中 `offline-ledger-backup.olbk`
- **THEN** 弹窗显示「将恢复：offline-ledger-backup.olbk」
- **AND** 恢复的是旧档数据、用的是旧档派生的图标包
- **AND** 结果摘要写明「恢复自 offline-ledger-backup.olbk」

#### Scenario: 目录里没有数据备份

- **GIVEN** 目录里只有自动快照 `.ledgerbak`
- **WHEN** 点「从文件夹恢复」
- **THEN** 提示去自动快照页，账本零改动，MUST NOT 报「解密失败」之类误导性错误

### 不变契约（留痕）

导出 SHALL 仍是同名覆盖 `offline-ledger-backup.olbk`，
**MUST NOT** 改成时间戳留历史（要历史请用自动快照，保留 7 份）。
备份 `CURRENT` SHALL 保持 13、信封四头与加密编解码 SHALL 不改、
表结构 SHALL 不改。本批是 UI 层决策，不是备份格式变更。


---

## 第 138 批追加：目录选择摩擦收口

---

<!-- 归档来源: ff3-description-field -->
### Requirement: 描述字段随备份与快照重建
加密备份与自动快照 SHALL 带上每条流水的 description；旧备份缺该键时 MUST 按空串解析，不得整份拒绝。

#### Scenario: 导出再恢复描述不丢

- **WHEN** 导出一份含 description 的加密备份并恢复
- **THEN** 恢复后 description 原样存在，`PRAGMA foreign_key_check` 零错误，不复发 1811

#### Scenario: 旧备份缺键兼容

- **WHEN** 恢复一份不含 description 键的 v4 备份
- **THEN** 解析成功，历史流水 description 为空串，其余字段不受影响

#### Scenario: 自有 CSV 重建

- **WHEN** 从本 App 导出的 12 列 CSV 重建
- **THEN** description 原样回写且二次重建按复合唯一键幂等；旧 11 列 CSV 缺列时按空串处理

---

<!-- 归档来源: add-record-tags -->
### Requirement: 标签随备份 CSV Firefly 与回收站四条链路往返
系统 SHALL 让标签随加密备份、CSV、Firefly III 导入与回收站删除/恢复四条链路保真往返：

- 加密备份：`BackupPayload` SHALL 增加 `tags: List<BackupTag>`，
  `BackupRecord` SHALL 增加 `tagNames: List<String>`；新增字段 MUST 带默认值，
  旧备份与旧快照缺键 SHALL 解析为空列表且不破坏 `ignoreUnknownKeys` 兼容。
  `exportSnapshot` / `importBackup` / `BackupExporter` / `SnapshotCodec` MUST 同步。
- CSV：`CsvRow` SHALL 增加 `tags: String`（逗号分隔标签名、最多 8 个），
  `CsvCodec.HEADER` SHALL 在末尾追加 `tags` 并列进 optional 集合；
  `parseImport` / `parseRebuild` / `detectFormat` 三处 MUST 同步，
  旧 8~15 列文件缺列 SHALL 按空串兼容。
  `CsvRow.duplicateKey()` MUST NOT 含 tags。
- Firefly III：`FireflyRow.tags` SHALL 透传到 `FireflyEntry`，
  `importFirefly` 写流水后 SHALL 按逗号拆分落成标签；
  备注 SHALL 仍只保留 `notes` 原文，MUST NOT 再出现标签串。
  `docs/FireflyIII导入说明.md` 与 Firefly 预览页「不会导入标签系统」文案 SHALL 同步删除。
- 回收站：`TrashEntryEntity` SHALL 增加 `tagNames` 文本快照；
  `deleteRecord` SHALL 在移动前存快照，`restoreRecord` SHALL 按名重新绑定关联。
  MUST NOT 为 trash 建外键级联关联表（会随 records 删除被清空）。

四条链路 SHALL 统一走「按名 `ensureByName` 复用或新建 + 整体替换关联」，
MUST NOT 各自写一套映射。含逗号的标签名 SHALL 在导入时报错并列入报告。

#### Scenario: 加密备份往返

- **GIVEN** 一笔挂 2 个标签的流水与一个已归档标签
- **WHEN** 导出加密备份、清库、恢复
- **THEN** 标签定义、归档状态与流水关联全部还原

#### Scenario: 旧备份缺键

- **GIVEN** 一份 v0.2.53 导出的备份（无 `tags` 键）
- **WHEN** 恢复
- **THEN** 解析成功、标签为空列表，既有流水与账户一分不差

#### Scenario: CSV 往返

- **GIVEN** 一笔挂「家用,旅行」的流水
- **WHEN** 导出 CSV 再导入
- **THEN** `tags` 列为「家用,旅行」，导入后仍挂这两个标签
- **AND** 旧文件无 `tags` 列时不报错

#### Scenario: Firefly 标签落位

- **GIVEN** 一行 FF3 流水 `tags = "朋友,旅行"`
- **WHEN** 确认导入
- **THEN** 该流水挂两个标签，备注里 MUST NOT 出现「朋友,旅行」

#### Scenario: 删除后恢复

- **GIVEN** 一笔挂 3 个标签的流水
- **WHEN** 删除再从回收站恢复
- **THEN** 3 个标签全部回来，且未产生重复标签

---

<!-- 归档来源: complete-backup-payload -->
### Requirement: 用户配置类偏好随备份往返且安全类偏好不被覆盖
备份 SHALL 携带 `BackupPreferences` 白名单 9 项，
导入 SHALL 在 `importBackup` 事务尾部写回；`defaultAccountId` SHALL 校验
账户存在性，指向已删账户时归零。
PIN hash / salt、应用锁、防截屏、自动记账诊断日志、快照记住的口令、
已单独备份的分期计划原始串 MUST NOT 进入该对象，MUST NOT 被旧备份覆盖。
v12 及更早备份缺该对象时 SHALL 保持本机现状。

#### Scenario: 换机后自动记账配置不丢

- **GIVEN** 配好文本分类规则并关闭自动落库
- **WHEN** 导出到文件夹、新机恢复
- **THEN** 规则与开关保持，自动记账不回默认基线

---

<!-- 归档来源: fix-auto-snapshot-schedule -->
### Requirement: 自动快照 SHALL 固定在每日 0 点并可由前台 ensure 补写
自动快照的调度 SHALL 满足：

1. **固定基准**：SHALL 使用 `RTC_WAKEUP` 对齐**本地时区次日 0 点**，
   MUST NOT 再使用 `ELAPSED_REALTIME_WAKEUP` 的「开机时长 + 24h」基准。
   每次触发后 SHALL 重排下一个 0 点，MUST NOT 因一次写失败让闹钟链断掉。
2. **重启恢复**：系统 SHALL 在 `MainActivity.onResume` 与自动快照页刷新时调用
   幂等 `ensure()`；闹钟计划时间过期（重启 / 强停丢失）时 SHALL 重排。
   MUST NOT 为此注册 `RECEIVE_BOOT_COMPLETED` 或新增任何权限、Gradle 依赖。
3. **打开补写**：`ensure()` 发现**本自然日（本地 0 点起）尚无成功快照**时
   SHALL 异步补写一份。判定 MUST 按自然日而非「距上次成功 > 24h」——
   后者与固定 0 点组合会一天两份、冲掉「保留 7 份」语义。
   **每天最多一份**；同日反复打开 MUST NOT 重复生成。
4. **防重入**：定时广播与打开补写 SHALL 共用单一写入口并进程内防重入，
   MUST NOT 并发写两份。
5. **失败可见**：三道前置（开关 / 目录 / 口令解密）失败 SHALL 记录时间与原因，
   页面 SHALL 显示「上次成功 / 下次预计 / 上次失败」三行短句。
   MUST NOT 静默 `return` 或只写 `Log.w`。
6. **状态不下发**：调度状态 SHALL 只存本机偏好，
   MUST NOT 写进加密备份 payload；换机后首次打开自然补一份。

**理由**：第 31 批的 `ELAPSED_REALTIME_WAKEUP` 闹钟不跨重启持久，而
`auto_enabled` 存在 SharedPreferences —— 重启后开关仍显示「开」却再也不触发，
比「打开 App 不备份」更危险。固定 0 点还让恢复边界清晰：
恢复一份快照后，使用者能明确知道「0 点之后的数据需要补录」。

#### Scenario: 打开应用发现当天漏了

- **GIVEN** 自动快照开启、昨日 0 点成功过一份，今日 0 点设备关机未触发
- **WHEN** 今日首次打开应用
- **THEN** 重排下一个 0 点，并补写恰好 1 份今日快照
- **AND** 同日再次打开不产生第 2 份，目录仍遵守保留最近 7 份
- **AND** 页面「上次成功」更新为本次时间

#### Scenario: 重启后调度不死

- **GIVEN** 自动快照开启且已排次日 0 点
- **WHEN** 设备重启后再次打开应用
- **THEN** `ensure()` 检测到计划时间过期并重排
- **AND** 页面「下次预计」显示新的次日 00:00，MUST NOT 出现「开关显示开但无闹钟」

#### Scenario: 口令解密失败不再静默

- **GIVEN** 自动快照开启，但 AndroidKeystore 条目丢失导致 `loadPassphrase()` 返回 null
- **WHEN** 定时触发或打开应用
- **THEN** 不写快照，页面显示「上次失败：… · 快照口令解密失败，请重新记住口令」
- **AND** 闹钟仍已重排下一个 0 点，恢复口令后自动继续

### 不变契约（留痕）

`SecureBackupCodec` 加密 / SHA-256 校验 / 保留最近 7 份 /
`.tmp → 回读校验 → rename` 原子写 / SAF 目录持久化授权 / 恢复流程 /
加密备份 payload / 备份 `CURRENT 13` / 表结构 `AppDatabase.version 13`
SHALL 全部保持第 135 批行为。本批只改调度，零改表、零改格式。

---

<!-- 归档来源: complete-backup-payload -->
### Requirement: 虚拟账本定义随备份往返（翻转第 91 批）
备份 SHALL 携带 `BackupVirtualBooks`（`VirtualBookCodec` 原始串 +
`excludeByDefault`），恢复 SHALL 写回 `VirtualBookStore`。
第 91 批「定义不进备份 DTO、换机需按原名重建」的书面结论正式翻转。
v12 及更早备份缺键时 SHALL 保持本机现状。

#### Scenario: 换机不用重建视图

- **GIVEN** 两个虚拟账本、关掉「默认不计入收支」
- **WHEN** 导出再恢复
- **THEN** 视图列表与开关原样回来，流水标签仍按原名聚合

---

<!-- 归档来源: add-discount-and-fee -->
### Requirement: 附加金额在 CSV / 备份 / 回收站全程往返
`CsvRow` SHALL 增 `discountYuan` / `feeYuan` 两列（导出必带、
导入缺列按空串），MUST NOT 改动 `duplicateKey()` 与账户
`(name, cardLast4)` 复合匹配。加密备份 DTO、`LedgerSnapshot`、
回收站实体 SHALL 补两可选字段并按默认值兼容旧备份；
删除→恢复 MUST NOT 丢失附加金额。

#### Scenario: 老 CSV 兼容

- **WHEN** 导入第 8~13 列的老 CSV（无两列）
- **THEN** 按空串解析、附加金额为 null，其余字段与匹配键行为零变化

#### Scenario: 回收站往返

- **WHEN** 删除一条带优惠的流水再从回收站恢复
- **THEN** `discountCents` 原值恢复，MUST NOT 归零

---


---

## 第 142 批修订：全量 CSV 包（单文件明文 ZIP）

本章节**显式修订**第 511–515 行口径，旧文一字保留：那句
「MUST NOT 在按钮、说明或帮助文本里引导使用者清库后用 CSV 重建」
仍且仅适用于**旧 16 列 CSV**；新增的「全量 CSV 包」是另一条独立入口，
允许「导出 → 系统清库 → 重建」，因为它不带任何 rowid、天然跨世代兼容，
不需要 `ledgerEpoch`。历史文案里的「11 列 / 12 列」是当时表头，
`CsvCodec.HEADER` 实际已为 16 列，两类格式 MUST NOT 混称。

### Requirement: 全量 CSV 包导出与清库重建

系统 SHALL 提供单文件明文 ZIP 全量包：`manifest.txt` + 8 张按表分的 CSV
（accounts / categories / tags / records / budgets / templates /
recurring_rules / aliases），包内引用只用稳定名与 `rowKey`。
导出 SHALL 带账户期初余额、分类 `presetId`、流水精确时间戳 / 币种 /
`excludeFromStats` / `linkedRecordId` / 优惠 / 手续费 / 来源幂等键 /
`TRANSFER` 与 `SETTLEMENT`；MUST NOT 携带数据库 rowid。
解析 SHALL 在写入前全量校验（缺表 / 缺列 / 行数不符 / 非法条目名整包拒绝）。

#### Scenario: 清库后重建

- **GIVEN** 系统清除数据后的全新库
- **WHEN** 二次确认「将全量替换现有全部数据」并从全量包重建
- **THEN** 复用 `importBackup` 单事务全量替换 + 外键校验 + 末尾重算余额
- **AND** 主表 id 从 1 连续，预制分类沿用清单固定 id，手工分类从 100000 起连续
- **AND** 规则 / 回收站 / 余额调整 / 分期计划 / 虚拟账本 / 偏好 / 自定义图标不迁移，manifest 明列

#### Scenario: 旧格式零回归

- **WHEN** 用旧 16 列 CSV 走「从 CSV 重建」或恢复旧加密备份
- **THEN** 行为与第 142 批前一致；旧备份恢复回旧编号体系，与新体系互不混用

### Requirement: 规则定义 MUST NOT 随全量 CSV 包迁移

`definitionJson` 内嵌旧 id，迁移后规则可能静默误命中；规则组与定义
SHALL 不进包，重建后由使用者手工重配。预算 / 模板 / 周期规则 SHALL 随包往返。


---

## 第 143 批修订：单文件备份容器（第三次翻转第 324 条 Requirement）

本章节**显式修订**第 324–339 行，旧文一字保留：第 134 批「单文件 → 选目录」
与第 138 批「记住上次目录 + 快捷行」的前提，都是「图标必须与主文件并列」。
把图标作为**容器内的一个可选条目**后，这个前提消失。

### Requirement: 单文件备份容器

系统 SHALL 通过 `BackupContainerCodec` 把密文 `data.olbk`（`SecureBackupCodec`
产物逐字节不变）、可选明文 `icons.zip`、`manifest.txt` 打成**一个 ZIP 文件**。
解码器 SHALL 嗅探 ZIP magic，非 ZIP 一律按 v0.2.119 及更早的**裸密文**兼容，
存量 `.olbk` / `.ledgerbak` 零迁移。
导出 / 恢复 SHALL 使用 `CreateDocument` / `OpenDocument` 单文件契约；
MUST NOT 选目录、MUST NOT 列目录里多份备份、MUST NOT 持久化目录 Uri 权限。
自动快照 SHALL 写同一容器，文件名 / tree 目录 / 保留 7 份 / 原子写不变。
manifest 的 `icons` 数量 SHALL 仅作提示、MUST NOT 强制校验（支持手工删条目）。

#### Scenario: 图标可选增强

- **GIVEN** 使用者关闭图标开关，或在桌面手工删掉容器里的 `icons.zip`
- **WHEN** 恢复该备份 / 快照
- **THEN** 数据照常恢复，缺失的 `custom:` 关联降级，MUST NOT 整包拒绝

### Requirement: 导出图标开关

设置页 SHALL 提供「导出时包含自定义图标」开关，**默认开**，
SHALL 同时作用于加密备份、自动快照、全量 CSV 包三类导出。
图标在容器内 MUST 为明文，导出结果 SHALL 如实告知。

### Requirement: 旧 16 列 CSV 产品能力移除

「导出 CSV」/「从 CSV 重建」入口、`parseRebuild`、`CsvRebuildResolver`、
`rebuildFromOwnCsv`、`CsvRebuildOutcome` SHALL 删除，**不考虑旧文件兼容**。
理由：旧格式只有日期没有精确时间，用于核对不好用；全量 CSV 包更齐全，
维护两套不如只保留一套。
`CsvCodec.HEADER`（16 列）作为「导入账单」模板表头保留，`parseImport` /
`findImportCandidates` / 疑似匹配零回归；`CsvCodec.export` 仅作模板样本与单测辅助，
MUST NOT 再暴露到 UI。读到**旧 16 列 CSV** 时 SHALL 明确提示
「v0.2.120 起不再提供回灌，请改用全量 CSV 包」，MUST NOT 静默当第三方账单导入。

#### Scenario: 存量备份与第三方账单零回归

- **WHEN** 恢复第 134 批的裸 `.olbk`、第 142 批前的 `.ledgerbak`，或用「导入账单」吃第三方 CSV
- **THEN** 三者行为与本批前一致；只有自有旧 CSV 回灌被移除


---

## 第 144 批归档（活跃 change 1 → 0）

`full-csv-roundtrip` 四件套与 delta 全文移入
`openspec/changes/archive/2026-12-04-full-csv-roundtrip/`，留痕不删。
归档时逐条核对 delta 5 条 Requirement：**全部已在第 142 / 143 批修订章节落地**，
因此按第 141 批保守策略**零覆盖、零新增 Requirement**，不把旧结论写回去。
主 spec 零重复标题由 `check_archive_state.py` 守护。
真机 6.11–6.17 按使用者「验证 ok」组级确认回填 `[x]`。
本轮不改代码、不升版本、不出包；`v0.2.120` 仍是最新 Release。


## 第 149 批历史留痕（已由第 150 批推翻，不作当前行为）

> `add-net-income-with-cost` 的一次性双录页、成本支出 `excludeFromStats = true`、
> `CostNet.balance` 减成本、v0.2.125 卸载重装、`check_cost_recovery.py` 均已作废，
> 详见 `openspec/changes/archive/2026-12-05-add-net-income-with-cost/`。
> 仍有效的只有数据层：四列快照、DB version 14、备份与全量 CSV 四列兼容，
> 这些已由第 150 批下述正式 Requirement 继承并重新定义。

## 第 150 批归档合并：中奖返款（add-prize-return-from-detail）

> 原 delta 的 `ADDED Requirements` 已逐条合入本节，主 spec 自此描述当前行为。
> 归档目录：`openspec/changes/archive/2026-12-05-add-prize-return-from-detail/`。

### Requirement: 零改表且 v0.2.125 遗留数据幂等修复

本批 SHALL 零改表：`RecordEntity` / `TrashEntryEntity` / `BackupRecord` /
`LedgerMappers` / `FullCsvCodec` / `FullCsvPlanner` / DB version 14
全部 MUST NOT 改动。四列备份兼容由第 149 批已落地链路承担。

系统 SHALL 在开库时幂等执行一条修复，把 v0.2.125 期间由双录页生成的、
被返款关联过的成本支出重置为普通支出：

```sql
UPDATE records SET excludeFromStats = 0
WHERE type = 'EXPENSE' AND excludeFromStats = 1
  AND id IN (SELECT costRecordId FROM records
             WHERE type = 'INCOME' AND costRecordId IS NOT NULL)
```

该语句 SHALL 只作用于「确实被返款关联过的成本支出」，MUST NOT 误伤用户
主动排除的其它流水；重复执行 MUST 零变化。

**理由**：不改表即可覆盖安装；但 v0.2.125 若已录入数据，其成本支出带着
`excludeFromStats = 1`，与新口径不符。幂等修复让有无旧数据都安全。

#### Scenario: 覆盖安装不丢数据

- **GIVEN** 手机装着 v0.2.125 且已有流水
- **WHEN** 直接覆盖安装 v0.2.126
- **THEN** 开库成功、数据完整，MUST NOT 出现 Room identity 校验失败

#### Scenario: 主动排除的流水不被误伤

- **GIVEN** 用户手动把某笔无关支出勾了「不计入收支」
- **WHEN** 幂等修复执行
- **THEN** 该笔仍为 `excludeFromStats = 1`

---

### Requirement: 返款四列经备份与回收站往返不丢

带四列的返款 INCOME SHALL 经「加密备份 → 覆盖导入」与「全量 CSV 包 →
重建」后，四列与净结果 MUST 完整保留；删除 → 恢复 MUST NOT 丢关联。
系统 SHALL 提供回归单测覆盖该往返。

#### Scenario: 备份重建后净结果不变

- **GIVEN** 成本 10.00 / 中奖 5.00，统计支出 5.00 / 结余 −5.00
- **WHEN** 导出加密备份、清空、覆盖导入
- **THEN** 四列仍在，统计仍为 5.00 / −5.00，MUST NOT 变回 10.00

> 本批 `REMOVED Requirements` 不进主 spec（旧契约已失效）：v0.2.125 改表需卸载重装（第 149 批）。


## 第 152 批归档合并：图标导入格式扩展（extend-icon-import-formats）

> 原 delta 的 `ADDED Requirements` 与 `MODIFIED Requirements` 已逐条合入本节，
> 主 spec 自此描述当前行为。归档目录：`openspec/changes/archive/2026-12-06-extend-icon-import-formats/`。

### Requirement: 图标导入格式扩展不改变备份与私有文件契约

尽管输入新增 JPG / WebP，本机自定义图标 SHALL 仍统一落盘为
`filesDir/account-icons/<uuid>.png`（`Bitmap.CompressFormat.PNG`）。
`AccountCustomIcons.listRefs` SHALL 仍只枚举 `.png`，
`load` / `delete`、导出到文件夹的可选 `.icons.zip` 明文伴随包、
以及孤儿文件清理 SHALL 零改动。

加密主备份 DTO SHALL 继续不携带图标文件；
漏拷图标包 SHALL 只降级关联、不阻断数据恢复（沿用第 134 批口径）。

**理由**：使用者第 4 点一贯强调「数据库架构定义清晰」；
输入格式是 UI 层变化，持久化格式与备份链路必须保持单一，
否则旧 `custom:` 引用与跨设备恢复会静默丢图标。

#### Scenario: 跨设备恢复旧图标包

- **GIVEN** 旧版本导出的加密备份 + 同目录 `.icons.zip`
- **WHEN** 在新版本恢复
- **THEN** 账户图标照常显示，MUST NOT 因新增输入格式而改变读取路径

#### Scenario: 新导入的 JPG 也能随包带走

- **GIVEN** 用 JPG 导入的图标
- **WHEN** 导出到文件夹并勾选图标包
- **THEN** 包内仍是 `.png` 文件，恢复后与预置图标并排观感一致

---

### Requirement: 图标为可选增强（第 134 批）

**变更**：仅补充「输入格式三选一、输出格式唯一」的说明，
第 134 批「不进加密主备份 / 可选伴随包 / 漏拷只降级」三条约不变。
MUST NOT 因本次扩展把图标塞回加密主 DTO。

#### Scenario: 主备份仍不含图标

- **GIVEN** 仅导出加密主备份（不勾图标包）
- **WHEN** 在另一设备恢复
- **THEN** 图标按账户名自动推断，MUST NOT 崩溃或空白


## 第 153 批归档合并：图标多账户复用（reuse-custom-icon-refs）

> 原 delta 的 `ADDED Requirements` 与 `MODIFIED Requirements` 已逐条合入本节，
> 主 spec 自此描述当前行为。归档目录：`openspec/changes/archive/2026-12-06-reuse-custom-icon-refs/`。

### Requirement: 删除自定义图标文件 MUST 走引用计数单一出口

系统 SHALL 把 `AccountCustomIcons.delete` 降为 `private`，
只暴露 `suspend fun deleteIfUnused(context, ref, dao)` 作为删文件的唯一出口。
出口 SHALL 在落库成功之后读取 `accountDao().all()` 的全部 `iconRef`，
仅当 `IconRefPolicy.shouldDelete(ref, refs)` 为真（`custom:` 前缀且零引用）
时才真正删文件；`preset:` 引用 MUST NOT 触发任何文件删除。

三个调用点 SHALL 全部改走该出口：
账户编辑保存成功后的 `deletedIconRefs`、删除账户成功后的 `acc.iconRef`、
账户图标管理页的单删与「清理全部未使用」。
调用点 MUST NOT 再直接调用 `AccountCustomIcons.delete`。

**理由**：共享后无条件删文件会让其他账户图标变空白；
这是「加选择入口」必须先补的数据安全契约。

#### Scenario: 改掉一个共用账户不误删

- **GIVEN** A、B 两个账户都引用 `custom:u1`
- **WHEN** 编辑 A 把图标换成 `preset:icbc` 并保存成功
- **THEN** `u1.png` 仍在磁盘，B 的图标仍正常显示
- **AND** `pendingDeleteRefs` 里虽记录了 `custom:u1`，`shouldDelete` 为 false

#### Scenario: 删掉一个共用账户不误删

- **GIVEN** A、B 共用 `custom:u1`
- **WHEN** 删除账户 A 成功
- **THEN** `u1.png` 仍在磁盘，B 的图标仍正常显示

#### Scenario: 最后一个引用消失才删

- **GIVEN** 仅 A 引用 `custom:u1`
- **WHEN** 编辑 A 换成预置图标并保存成功
- **THEN** `dao.all()` 不再含 `u1`，`u1.png` 被删除
- **AND** 管理页「清理全部未使用」不再列出它

---

### Requirement: 归档账户仍算图标引用

`deleteIfUnused` SHALL 使用不带归档过滤的 `accountDao().all()`，
已归档账户的 `iconRef` SHALL 仍计入引用；
取消归档后该账户图标 MUST 仍可正常显示，MUST NOT 变空白。

**理由**：归档账户仍在 DB 里，图标是它的显示配置；
按「活跃账户」过滤会在取消归档时静默丢图标。使用者已明确该口径。

#### Scenario: 归档账户的图标不被回收

- **GIVEN** 账户 A 已归档且引用 `custom:u1`，无其他账户引用
- **WHEN** 在管理页点「清理全部未使用」
- **THEN** `u1.png` MUST NOT 被删除
- **AND** 取消归档 A 后图标仍显示

---

### Requirement: 共享不改变持久化与备份契约

本批 SHALL 零改表（DB version 14），`iconRef` 字段语义、
`custom:<uuid>` 文件命名、输出 `.png` 格式、
加密主备份 DTO 不携带图标、`.icons.zip` 可选伴随包、
全量 CSV 与恢复链路 SHALL 全部零改动。
多个账户指向同一 ref 的备份恢复 SHALL 与单账户一致。

**理由**：共享是引用层面的语义，不是存储格式变化；
把「加一个选择入口」做成「换一套持久化」会不必要地动备份链路。

#### Scenario: 共享后备份往返

- **GIVEN** A、B 共用 `custom:u1`，导出加密备份并勾选图标包
- **WHEN** 在另一设备恢复
- **THEN** A、B 都显示同一图标，且磁盘只有一份 `u1.png`
- **AND** 漏拷图标包仍只降级关联、不阻断数据恢复

## REMOVED Requirements

### Requirement: 换图标 / 删账户后无条件删除旧 custom 文件（第 111 批 3A）

移除原因：该口径建立在「一图标只属于一账户」的旧假设上，共享后会造成数据丢失。
改为 `deleteIfUnused` 引用计数出口；「落库成功才删」「取消 / 失败不删」
两条保护 MUST 保留。归档本 change 时 MUST NOT 把这条误合并进主 spec。

---

---

## 第 154/155/156 批归档合并（截图 OCR 能力，主线封存）

> 本批完整 OCR 实现已存分支 `archive/screenshot-ocr-full`；
> 以下为 **main 封存后的现行契约**，不是完整 OCR 的现行行为。


### Requirement: 主线封存后零改表与备份格式零变化

`AppDatabase.version` SHALL 保持 14，加密备份 DTO、`.icons.zip`、
全量 CSV 表头与恢复链路 SHALL 零改动。截图原图与 OCR 中间产物
MUST NOT 进入任何备份。封存版 `v0.2.133` SHALL 可直接覆盖安装
（含从 `v0.2.132` 大包覆盖到小包），旧备份与全量 CSV 往返零回归。

**理由**：封存只是不打运行库，MUST NOT 触碰持久化契约；
大包 → 小包覆盖安装合法，不得要求卸载重装。

#### Scenario: 大包覆盖到封存版

- **GIVEN** 设备装有 v0.2.132（48.81 MiB 完整 OCR 包）
- **WHEN** 覆盖安装 v0.2.133（3.61 MiB 封存版）并导出/恢复备份
- **THEN** 流水、图标引用、规则覆盖层逐项一致，零卸载重装


---

## 第 157/158/161 批归档合并

> 归档日期 2026-12-07。第 157 批（退款可指定时间 + 刷卡金返还案例）、
> 第 158 批（权益钱包优先抵扣 + 立减金案例，改表 14→15）、
> 第 161 批（分类占比卡收支切换，零改表）的 delta 已逐条合入本节，
> 主 spec 自此描述当前行为。完整提案 / 设计 / 任务 / 修订留痕见
> `openspec/changes/archive/2026-12-07-*`。同名 MODIFIED 已在上方整块替换；
> REMOVED「分类占比卡提供分类管理短跳转」已从 reporting-ui 删除。

### Requirement: 同笔支付组列随全链路备份往返

`paymentGroupId` SHALL 进入 `RecordEntity` / `TrashEntryEntity` /
`BackupPayload` / 全量 CSV 表头与读写 / `FullCsvPlanner` rowKey 重映射 /
恢复链路。同组两条的关联 SHALL 在导出 → 恢复后不丢，
恢复后详情页仍能合成展示。旧 14 列备份 SHALL 可导入并升级，
缺失列按 null 处理，旧流水零回归。

本批 `AppDatabase.version` SHALL 14→15。实施期核查修正：项目自稳定版前
一律**不注册 Migration**（`Migrations.ALL` 保持空数组），
故覆盖安装会开库失败，SHALL 卸载重装再导入备份，
MUST NOT 写成「可直接覆盖安装」。`paymentGroupId` 是 UUID 字符串、
不是外键 id，全量 CSV SHALL 原样透传，MUST NOT 套 rowKey 重映射。
加密信封结构与全量 CSV **格式语义** SHALL 不变（只增一列），
`.icons.zip`、余额调整、标签、模板、规则覆盖层 SHALL 零回归。

**理由**：改表是使用者明确接受的代价；关联列若漏进任一环节，
恢复后「一笔消费」会散成两条互不相识的流水。

#### Scenario: 备份往返

- **GIVEN** 一笔 30+170 混合抵扣，两条共享 `paymentGroupId`
- **WHEN** 导出加密备份并在另一设备恢复
- **THEN** 两条关联不变，详情页仍合成显示 200 / 30 / 170

#### Scenario: 旧版本备份升级

- **GIVEN** `v0.2.134` 导出的 14 列备份
- **WHEN** 在 `v0.2.135` 导入
- **THEN** `paymentGroupId` 为 null，全部旧流水逐项一致

#### Scenario: 回收站往返

- **GIVEN** 同组两条中的一条被删进回收站后恢复
- **WHEN** 打开详情
- **THEN** 合成关系恢复，MUST NOT 出现半组残影

---

---

## 第 163/164 批归档合并

> 归档日期 2026-12-07。第 163 批（储值卡返红包 `giftRecordId` 独立成列 +
> 四类关联反向展示 + 关于页第 6 条案例，改表 15→16）、
> 第 164 批（真机回归修正：编辑派生流水不再抹掉 8 列关联，
> 零改表）的 delta 已逐条合入本节，主 spec 自此描述当前行为。
> 完整提案 / 设计 / 任务 / 实施期勘误见
> `openspec/changes/archive/2026-12-07-add-gift-rebate-from-detail/`。
>
> **版本留痕按批次**：第 163 批首版 `v0.2.139`（改表 15→16，装前导出、
> 卸载重装再导入）；第 164 批 `v0.2.140`（零改表，从 `v0.2.139`
> 可直接覆盖安装）。两条版本 Requirement 原样保留作历史快照，
> **现行版本与安装口径**以 `scripts/version_contract.py` 与
> `.github/workflows/release.yml` 单一真相为准。
> 真机 `v0.2.139` 8 项 / `v0.2.140` 8 项按使用者「可以归档」做
> **组级确认**回填，非逐条点验（同第 140/150/151 批口径）。

### Requirement: giftRecordId 随全链路备份往返且改表 15→16

`giftRecordId` SHALL 进入 `RecordEntity` / `TrashEntryEntity` /
`BackupPayload`（带默认值）/ 双向 Mapper / 导出构造 / 导入构造 /
`FullCsvCodec` 表头与读写 / `FullCsvPlanner` / `SeedData` 默认值 /
静态断言字段差集。关联 SHALL 在导出 → 恢复后不丢，
回收站删除 → 恢复后关联 SHALL 不出现半组残影。
旧 15 列备份 SHALL 可导入并升级，缺失列按 null 处理，旧流水零回归。

本批 `AppDatabase.version` SHALL 15→16。沿用第 158 批实施期核查结论：
项目稳定版前一律**不注册 Migration**（`Migrations.ALL` 保持空数组），
故覆盖安装会开库失败，SHALL 卸载重装再导入备份，
MUST NOT 写成「可直接覆盖安装」。
加密信封结构与全量 CSV **格式语义** SHALL 不变（只增一列），
`.icons.zip`、余额调整、标签、模板、规则覆盖层 SHALL 零回归。

**理由**：改表是使用者明确接受的代价；关联列若漏进任一环节
（尤其 `exportSnapshot` 里手工构造的 trash DTO，§7.115 高发区），
恢复后「关联记录」会静默丢失，且同设备覆盖导入也会丢。

#### Scenario: 加密备份往返

- **GIVEN** 一笔加油支出 200 与一条返红包 INCOME 20 带 `giftRecordId`
- **WHEN** 导出加密备份并在另一设备恢复
- **THEN** 关联不变，两条详情页均显示「关联记录」
- **AND** 统计仍为支出 1020 / 收入 20 / 结余 −1000

#### Scenario: 旧版本备份升级

- **GIVEN** `v0.2.138` 导出的 15 列备份
- **WHEN** 在 `v0.2.139` 导入
- **THEN** `giftRecordId` 为 null，全部旧流水逐项一致

#### Scenario: 全量 CSV 往返

- **GIVEN** 全量 CSV 含 `giftRecordId` 列
- **WHEN** 导出再导入
- **THEN** 关联 id 原样保留，MUST NOT 被 rowKey 重映射误改

### Requirement: 加密备份与全量 CSV 的四类关联字段完整性

加密备份 `.ledgerbak` SHALL 在 `records` 与 `trash` 两侧携带
`linkedRecordId` / `costCents` / `costRecordId` / `costCategoryId` /
`costRootCategoryId` / `paymentGroupId` / `giftRecordId` / `currencyCode`，
恢复后关联 id SHALL 原值保留；旧 15 列备份缺键 SHALL 按 null 兼容。

全量 CSV SHALL 在 `records` 表头与导出行携带 `linkedRowKey` /
`costRowKey` / `giftRowKey` / `paymentGroupId`，
`FullCsvPlanner` SHALL 按 `rowIds` 把三个 RowKey 重映射到恢复后的新 id，
MUST NOT 把旧 id 硬写回去。

以下两项 SHALL 作为**已知边界**登记，本批 MUST NOT 改动 CSV 格式语义：
① 全量 CSV `tables` 不导出回收站，恢复后回收站为空（加密备份才含 trash）；
② `recordKeys` 只含有效流水，关联的原支出已进回收站时三个 RowKey 判空，
CSV 恢复后该关联丢失，加密备份不受影响。

**理由**：使用者要求核查「备份和全量 CSV 导出、恢复当前信息是否全的」。
核查远端 `8051fde` 后加密备份全链路齐全，CSV 四类关联也齐全；
两个边界是既有设计（非缺陷），改动格式语义会牵动 Planner / 表头 /
旧 CSV 兼容，收益低。编辑态丢关联（见 ledger-transactions delta）是
另一条链路的因，导出前若已丢，备份里本来就没有关联。

#### Scenario: 四类关联加密备份往返

- **GIVEN** 库里同时有退款 SETTLEMENT、中奖返款 INCOME、
      返红包 INCOME、同组两条 EXPENSE，以及一条在回收站的派生流水
- **WHEN** 导出加密备份并在另一设备恢复
- **THEN** 四类关联逐项不变，回收站里的关联也不丢

#### Scenario: 全量 CSV 重映射

- **GIVEN** 全量 CSV 含 `giftRowKey` 指向某条原支出
- **WHEN** 解包重建
- **THEN** `giftRecordId` 指向恢复后该原支出的新 id，
      MUST NOT 保留导出前的旧 id

#### Scenario: 已知边界不扩需求

- **GIVEN** 全量 CSV 包
- **WHEN** 解包后查看回收站
- **THEN** 回收站为空（登记为既有边界），MUST NOT 为此新增 trash 表

---

## 第 169 批归档合并（账户期初余额起算日，DB 16→17）

### Requirement: 期初余额起算日随全链路备份往返且旧文件缺列兼容

`initialBalanceDate` SHALL 出现在 `BackupPayload.BackupAccount`、
`LedgerMappers` 的 `toEntity` / `toDto` 两处、
`FullCsvCodec` 的 accounts 表头、`FullCsvPlanner` 的解析、
`LedgerRepository` 建 / 改账户签名与 `SeedData` INSERT 列清单，
MUST NOT 在任何一环被丢成 0 或伪造日期。

**旧文件兼容是硬约束**：旧加密备份缺该键 SHALL 反序列化为 `null`；
旧全量 CSV 表头缺该列或该列为空 SHALL 读成 `null`，
MUST NOT 因缺列导致整份导入失败，MUST NOT 改动其它字段的往返结果。
全量 CSV 表头 SHALL 只**追加一个可空列**，MUST NOT 改变既有列的顺序与语义
（备份 / CSV 格式语义零改动）。

**理由**：改表批次必须能安全卸载重装再导入；若旧备份读不进来或把
「未指定」写成 0（会被显示成 1970-01-01 之类的伪日期），追溯能力反而变成脏数据。

#### Scenario: 旧备份导入

- **GIVEN** 一份 `v0.2.146` 导出的加密备份（无 `initialBalanceDate`）
- **WHEN** 在 `v0.2.147` 卸载重装后导入
- **THEN** 所有账户该字段为 `null`，其它字段逐项一致，冷启动正常
- **AND** 新导出后再导入，显式设置的起算日不丢

#### Scenario: 旧 CSV 缺列

- **GIVEN** 一份无 `initialBalanceDate` 表头的全量 CSV
- **WHEN** 导入
- **THEN** 成功且该字段为 `null`，MUST NOT 抛缺列异常
- **AND** 新 CSV 往返后显式日期逐字符一致

---

## 第 199 批归档合并（投资分析层，DB 21→22）

### Requirement: 两张分析表随加密备份往返
系统 SHALL 把 `investment_knot_points` 与 `security_analysis` 两段纳入 `BackupPayload`，
`BackupSchema.CURRENT` 升 **16**，`MIN_SUPPORTED` 仍为 **1**；
v15 及更早备份缺这两段时 SHALL 按空列表兼容，其余历史数据 MUST NOT 回归。
两段 DTO 与 Entity 分离并带默认值，双向映射 MUST 覆盖全部字段（含 `markAt` / `feeCents` / 备注）。

#### Scenario: 新备份往返
- **GIVEN** 已录入若干打结点与股票分析行（含未清仓市值与估值日）
- **WHEN** 导出加密备份后在同版本导入
- **THEN** 两表逐行逐字段还原，主账本与既有统计逐分不变

#### Scenario: 旧备份缺段
- **GIVEN** 一份 `schemaVersion ≤ 15` 的备份，不含两段分析数据
- **WHEN** 新版本导入
- **THEN** 两段按空列表解析，导入成功且历史流水 / 账户 / 关联层零回归
- **AND** MUST NOT 触发 `rebuildAllBalances` 之外的额外主账本写动作

**理由**：铁律 1「数据随时可带走」；分析数据是使用者手填的资产，重装后不该丢。

---

### Requirement: 两张分析表随全量 CSV 包往返
`FullCsvCodec.SCHEMAS` SHALL 增加两段表头，`VERSION` 升 **3**；
新版 MUST 能读 `VERSION=1` 与 `VERSION=2` 旧包，旧包缺段 SHALL 按空列表兼容。
旧版应用读 `VERSION=3` 包时 SHALL 给出「文件版本高于当前应用」可读提示（沿用第 198 批版本守卫形态）。

#### Scenario: 新包往返
- **GIVEN** 两表有数据
- **WHEN** 导出 `VERSION=3` 全量 CSV 包并重新导入
- **THEN** 两段逐行还原，且与加密备份通道结果一致

#### Scenario: 旧包兼容
- **GIVEN** 一份 `VERSION=2` 全量 CSV 包
- **WHEN** 新版本导入
- **THEN** 缺的两段按空列表兼容，其余表与关联两段零回归

#### Scenario: 版本守卫
- **GIVEN** 旧版应用读到 `VERSION=3` 包
- **WHEN** 导入解码
- **THEN** 给可读的版本过高提示，MUST NOT 静默丢段或半途写入

**理由**：CSV 通道与加密备份双通道等价（第 198 批同款口径）；版本守卫防「旧版读新包静默丢数据」。

---

### Requirement: 分析数据不参与导入重算
导入含两段分析数据的备份 / CSV 包时，系统 SHALL 只把两段写入两张独立分析表；
它们 MUST NOT 参与 `rebuildAllBalances`、`recomputeInvestmentPrincipalsInternal`、
`B₀ / D₀`、三道自检、幂等键去重或任何主账本重算。
导入完成后 `StatRules` 相关聚合与 `SUM(balance)` MUST 与导入前主账本数据逐分一致。

#### Scenario: 含分析段的导入
- **GIVEN** 备份含 3 个打结点与 5 条股票分析行
- **WHEN** 导入并结束事务
- **THEN** 两表写入 3 + 5 行，主账本流水条数、`balanceCents`、`principalCents` 与成本池结果全部不变

#### Scenario: 重复导入
- **GIVEN** 同一份含分析段的包重复导入
- **WHEN** 第二次导入结束
- **THEN** 主账本 0 写入，分析表按既有导入去重口径处理，MUST NOT 产生虚拟流水

**理由**：分析层是挂在账本旁边的只读维度，不能渗入「账要算得准」的权威重算链。
