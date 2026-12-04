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

- [ ] 5.1 导出全量包，解压可见 8 张 CSV 与 manifest，行数一致
- [ ] 5.2 清库后重建：账户 / 分类 / 流水 / 标签 / 预算 / 模板 / 周期规则全在
- [ ] 5.3 重建后 TRANSFER、精确时间、币种、优惠、来源幂等键不丢
- [ ] 5.4 预制分类「补充预制分类」不误判；手工分类删除策略正常
- [ ] 5.5 规则确实未迁移，页面提示可见，手工重建规则后命中正确
- [ ] 5.6 旧 16 列 CSV 导出 / 导入账单 / 从 CSV 重建 / Firefly III 零回归
- [ ] 5.7 取消二次确认后账本零改动；损坏包整包拒绝且不写库


## 实测回填（第 142 批 · 回填 commit 只改文档）

- 实现 commit：`23e8cc8b`（22 文件改动 / 10 新增 / 0 删除，远端回读 895 blob 一致）
- push CI：`47373153154` 编译与校验 **success**（Kotlin 编译 / 单测 / 静态检查全过）；清理制品 `47373153064` success
- release：`47374470969` **success**（R8 / 单测 / 静态检查 / 签名 / tag 与 Release / **上传到坚果云 step 21 success**）
- tag：`v0.2.119` · 附件 `offline-ledger-v0.2.119-release-23e8cc8b.apk` **3,755,664 B**
- Release 页：https://github.com/wzzhuz/offline-ledger/releases/tag/v0.2.119
- 零改表，v0.2.118 可直接覆盖；包体与 v0.2.117 持平（R8 摇树正常）
- 真机 5.1–5.7 仍留 `[ ]`，等使用者验完一并收尾
