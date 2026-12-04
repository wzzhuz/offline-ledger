# complete-backup-payload（第 134 批 · v0.2.113）

## Why

使用者实测：「账户关联预制图标，备份恢复后关系丢失」。盘点发现
`AccountEntity.iconRef` 根本没进 `BackupAccount` DTO；再查还漏了
回收站 `description` / 原 `deletedAt`、几乎所有用户配置偏好、虚拟账本定义。
同时提出一个更重要的产品判断：**图标是可选增强、体积比 Tabler 矢量图标大，
重点应该是数据**——所以图标不该塞进加密主备份。

## What Changes

### P0（零改表，补全 DTO）

- `BackupAccount.iconRef`（带默认值，v12 缺键按 null 兼容）
- `BackupRecord.deletedAt`（Q5 保留原删除时间）；trash 导出补 `description`
- 新增 `BackupPreferences`：白名单 9 项（尾差阈值 / 统计反色 / 默认币种 /
  默认账户 / 金额遮蔽 / 文本分类规则 / 规则补丁 / 自动落库 / 账户选择器布局）。
  **排除** PIN hash+salt、应用锁、防截屏、自动记账日志、快照记住的口令、
  已单独备份的分期计划原始串。默认账户 id 恢复后校验存在性。
- `BackupSchema.CURRENT 12 → 13`，`MIN_SUPPORTED` 仍 1。
  **这是备份格式版本，与 Room `AppDatabase.version = 13` 互相独立，同号巧合。**

### P1（翻转第 91 批）

虚拟账本 `books` + `excludeByDefault` 随备份往返（`BackupVirtualBooks`，
直接携带 `VirtualBookCodec` 原始串，避免两套真相）。同步翻转
`VirtualBookStore` 注释、`VirtualBookSettingsScreen` 文案、`AppFacts`
机制条目与 FAQ「换机怎么迁」。

### P2-B（目录化 + 可选图标伴随包）

- 手动「导出 / 恢复」从**单文件 Uri** 改成**选目录**（`OpenDocumentTree`）。
  单文件 Uri 拿不到兄弟文件枚举权限，无法自动扫描；自动快照本来就有
  tree 权限，正好复用同一套规则。
- 主备份 `offline-ledger-backup.olbk` 仍是口令加密单文件（**数据自包含**）。
- 同目录可选 `offline-ledger-backup.icons.zip`：**明文、不加密**，
  只放 `account-icons/<uuid>.png` + `manifest.txt`。本机没有自定义图标时
  完全不生成；恢复时找不到就跳过，不报错。
- 包名从主备份的**实际** `COLUMN_DISPLAY_NAME` 派生（防 SAF 重名加 `(1)`）。
- 恢复顺序：扫描并解码图标包到内存 → DB 单事务全量替换 → **提交成功后**
  才把 PNG 写进 `filesDir` → 按实际落盘集合调 `retainCustomIcons` 把
  `custom:` 悬空引用降级 null → 写回虚拟账本偏好 → 自检。
  反过来写会留下「DB 回滚了但文件已落地」的孤儿 PNG。
- zip 安全：文件名白名单、禁止路径穿越、条目数 / 单文件上限、PNG 头校验；
  损坏或恶意包忽略并提示，**MUST NOT 阻断数据恢复**。
- 自动快照同套规则：同 stem 写图标包，`prune` 同步删孤立 / 过期图标包。

## 不改

表结构 / `AppDatabase.version = 13` / `Migrations.ALL` / 全量替换语义 /
加密编解码与信封四头 / CSV 列定义 / 统计与余额真相源 / 4 Tab / 三条铁律 /
零新增 Gradle 依赖（`java.util.zip` 是 JDK 自带）/ 零新增权限（SAF 不需要）。

## 装包

零改表 → **v0.2.112 可直接覆盖 v0.2.113**。更早版本覆盖仍会因第 132 批
`version 13` 开库失败，按「还是测试数据」口径卸载重装最干净。

## 已知边界

- 只拷主备份文件、不拷图标包：数据完整，自定义图标关联降级为自动推断。
  `preset:<key>` 是 APK 内置资源，永远不需要图标包。
- 明文图标包需如实告知使用者（导出结果、密码弹窗、图标管理页、关于页均已写明）。
- 图标写 `filesDir` 不在 Room 事务里；写得慢 / 失败只影响装饰，且会汇总提示。
