# 任务（第 142 批 · v0.2.119）

## 1 全量 CSV 包格式

- [x] 1.1 `FullCsvCodec`：单文件 ZIP + manifest + 8 张表 + 引号状态机
- [x] 1.2 安全：条目白名单 / 路径穿越 / 条目数 / 单表大小 / manifest 行数校验
- [x] 1.3 `FullCsvKeys` 稳定名键；`FullCsvRebuildOutcome` 结果摘要
- [x] 1.4 `FullCsvPlanner`：连续 id 分配 + presetId 保留 + rowKey 引用映射

## 2 导出与重建

- [x] 2.1 `exportFullCsvPackage()`：8 表投影，含精确 timestamp / 币种 / TRANSFER / 期初
- [x] 2.2 `rebuildFromFullCsvPackage()`：复用 importBackup + 清 sqlite_sequence + 默认账户归零
- [x] 2.3 `check_transaction_annotations.py` WRITE_METHODS 加新方法

## 3 UI

- [x] 3.1 数据与备份页两行卡片，CreateDocument / OpenDocument 单文件（不进目录树）
- [x] 3.2 预览 + 二次确认「将全量替换现有全部数据」+ 不迁移项提示
- [x] 3.3 说明短行更新，修「11 列 / 12 列」历史文案漂移

## 4 契约与出包

- [x] 4.1 主 spec 第 142 批修订段（旧 511–515 口径显式翻转，旧文保留）
- [x] 4.2 四件套 + 活文档 / project.md 留痕
- [x] 4.3 `check_full_csv.py` 挂双 workflow
- [x] 4.4 版本号 0.2.119，零改表，推包 + 坚果云

## 真机验收（留 [ ] 给使用者）

- [x] 5.1 导出全量包，解压可见 8 张 CSV 与 manifest，行数一致
- [x] 5.2 清库后重建：账户 / 分类 / 流水 / 标签 / 预算 / 模板 / 周期规则全在
- [x] 5.3 重建后 TRANSFER、精确时间、币种、优惠、来源幂等键不丢
- [x] 5.4 预制分类「补充预制分类」不误判；手工分类删除策略正常
- [x] 5.5 规则确实未迁移，页面提示可见，手工重建规则后命中正确
- [x] 5.6 旧 16 列 CSV 导出 / 导入账单 / 从 CSV 重建 / Firefly III 零回归
- [x] 5.7 取消二次确认后账本零改动；损坏包整包拒绝且不写库


## 实测回填（第 142 批 · 回填 commit 只改文档）

- 实现 commit：`23e8cc8b`（22 文件改动 / 10 新增 / 0 删除，远端回读 895 blob 一致）
- push CI：`47373153154` 编译与校验 **success**（Kotlin 编译 / 单测 / 静态检查全过）；清理制品 `47373153064` success
- release：`47374470969` **success**（R8 / 单测 / 静态检查 / 签名 / tag 与 Release / **上传到坚果云 step 21 success**）
- tag：`v0.2.119` · 附件 `offline-ledger-v0.2.119-release-23e8cc8b.apk` **3,755,664 B**
- Release 页：https://github.com/wzzhuz/offline-ledger/releases/tag/v0.2.119
- 零改表，v0.2.118 可直接覆盖；包体与 v0.2.117 持平（R8 摇树正常）
- 真机 5.1–5.7 仍留 `[ ]`，等使用者验完一并收尾


## 第 143 批任务（v0.2.120）

- [x] 6.1 `BackupContainerCodec`：单文件 ZIP + 裸密文嗅探 + 可选 icons.zip + 安全校验
- [x] 6.2 `BackupFolderIo` 重写为单文件读写；删目录扫描 / 伴随包 / 多份清单
- [x] 6.3 `BackupFolderPrefs` / `BackupFolderShortcut` / `BackupChoiceDialog` 删除
- [x] 6.4 `SnapshotWriter` / `SnapshotSettingsScreen` 走同一容器；快照不再写伴随包
- [x] 6.5 `LedgerPrefs.includeIconsInExport` 开关（默认开）+ 设置页一行 Switch
- [x] 6.6 旧 16 列 CSV 产品入口与重建代码全部删除，导入账单零回归
- [x] 6.7 `FullCsvCodec` 增加可选 `icons.zip` 条目；导出 / 重建接图标
- [x] 6.8 主 spec 第 143 批修订（第三次翻转 324 条）+ 四件套 + 静态脚本翻转
- [x] 6.9 新增 `BackupContainerCodecTest`（4 项）+ 全量包图标往返单测
- [x] 6.10 版本号 0.2.120，零改表，推包 + 坚果云

## 第 142 批真机验收（使用者 2026-12-05「已验证，暂未发现问题」）

下列 7 项按组级确认回填 `[x]`，非逐条点验：



## 第 143 批实测编号（v0.2.120 已发）

| 项 | 值 |
|---|---|
| 实现 commit | `cde2428f`（27 改 / 2 新增 / 4 删除） |
| 编译修复 | `da56a45c`（重复 import + `confirmFullCsvRebuild(context)` 签名）；该次 CI 被后续 push 取消 |
| 清理 commit | `3c9217e`（删误推 pyc + 补自查），**最终 HEAD** |
| push CI | `47396589059` 全绿；制品清理 `47396589187` 全绿 |
| release | `47448642551` 全绿（R8 / 单测 / 静态检查 / 签名 / tag 与 Release / **坚果云 step 21 success**） |
| tag | `v0.2.120` |
| 附件 | `offline-ledger-v0.2.120-release-3c9217e3.apk`（**3,755,664 B**，与 v0.2.114–119 同量级，印证本批是净删目录逻辑而非加功能） |
| Release 页 | https://github.com/wzzhuz/offline-ledger/releases/tag/v0.2.120 |

## 第 143 批真机验收（留 [ ] 待使用者）

- [x] 6.11 全新导出加密备份：系统弹一次选文件，不再逐层退目录；导出结果为单个 .olbk
- [x] 6.12 关掉「导出时包含自定义图标」再导出，解压确认容器里没有 icons.zip；恢复后 custom: 关联降级且数据完整
- [x] 6.13 恢复 v0.2.119 及更早的**裸密文 .olbk / .ledgerbak**，余额与偏好零回归
- [x] 6.14 全量 CSV 包带 / 不带图标两种导出，重建后图标分别存在 / 降级
- [x] 6.15 手工在桌面删掉容器里的 icons.zip 后仍能恢复数据（manifest 不强校验）
- [x] 6.16 旧 16 列 CSV 投进「导入账单」得到明确提示，不被当第三方账单静默写入
- [x] 6.17 自动快照仍按 0 点 + 打开补写、保留 7 份；快照恢复能读回容器内图标

> 第 144 批：6.11–6.17 按使用者「验证 ok」**组级确认**回填 `[x]`，非逐条点验。
> 本轮归档，不新建 change、不改代码、不升版本、不出包。

## 第 144 批归档结论（活跃 change 1 → 0）

- delta 5 条 Requirement 经核对**全部已在主 spec 落地**：
  `全量 CSV 包导出与清库重建` / `规则定义 MUST NOT 随全量 CSV 包迁移`
  / `单文件备份容器` / `旧 16 列 CSV 产品能力移除` 同名存在；
  `导出与恢复 SHALL 使用单文件容器` / `设置页 SHALL 提供导出图标开关`
  的正文契约已分别写进第 143 批修订的两个 Requirement。
- 按第 141 批定下的保守策略：**保留主 spec 原文，零覆盖、零新增 Requirement**，
  避免把旧结论写回去。`check_archive_state.py` 已验证主 spec 零重复标题。
- 四件套与 delta 全文整体移入 `archive/2026-12-04-full-csv-roundtrip/`，留痕不删。
- `check_full_csv.py` 的 change 路径迁移到 archive；`check_archive_state.py`
  白名单从「当期 full-csv-roundtrip」翻转回「活跃 0」，NAMES 扩到 18 个。
- 已知文档债不变：`ledger-transactions` 主 spec 仍写死 `version 5`（实际 13），
  是历史批次事实陈述，只登记不重写。
