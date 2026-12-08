## ADDED Requirements

### Requirement: 模态底部弹层静态契约遍历全仓调用点

`scripts/check_modal_sheet_dismiss.py` SHALL 挂
`.github/workflows/build.yml` 与 `release.yml` 双 workflow
（缩进 10 空格，沿用第 163 批 YAML 缩进教训）。

正面 SHALL：遍历 `app/src/main/java/**/*.kt`，按行匹配真实调用
`^\s*ModalBottomSheet\(`（MUST 排除以 `//` / `*` / `/*` 开头的注释行）；
每个含调用的文件 SHALL 含 `rememberModalBottomSheetState(`、
`skipPartiallyExpanded = true`、`sheetState = sheetState`；
调用点总数 SHALL ≥ 2（防删组件蒙混过关）；
`reporting-ui` 主 spec SHALL 含通用 Requirement 标题与
「系统返回手势 SHALL 直接关闭」；`category-stats` SHALL 含
`skipPartiallyExpanded` 口径；`AccountSelectSheet.kt` 的
`skipPartiallyExpanded = true` SHALL 仍在。

反面 SHALL 主动拦：任一调用点写成 `ModalBottomSheet(onDismissRequest`
且同文件无 `sheetState =`；出现 `NestedScrollConnection` /
`userScrollEnabled = false` / sheet 文件内自造 `BackHandler` /
`BottomSheetScaffold` / 第三方 sheet 依赖坐标；
`build.gradle.kts` 新增其它 bottom-sheet 实现库。

`defaultVersionName` 与 `scripts/version_contract.py` SHALL 同步为
`0.2.141`；新脚本 MUST NOT 写当前版本号字面量
（`check_version_single_source.py` 会拦）。
`AppDatabase.version` SHALL 保持 16、`Migrations.ALL` 保持空。
本地全量 `scripts/check_*.py` SHALL 零失败。

**理由**：第 85 批的静态断言只读一个固定文件
（`check_record_layout.py` 读 `AccountSelectSheet.kt`），
`check_stats_merge.py` 只数「有 `ModalBottomSheet` 字样」，
都没能覆盖统计页。改成遍历式断言是结构性防漏，
沿用第 150/152/154/158/161/163/164 批正反锚点口径。

#### Scenario: 反面锚点命中

- **GIVEN** 有人把 `StatsDrillSheet` 改回
      `ModalBottomSheet(onDismissRequest = onDismiss)` 不传 `sheetState`
- **WHEN** 跑 `check_modal_sheet_dismiss.py`
- **THEN** 返回非 0 并指出「未跳过半屏态，系统返回会先回半屏」

#### Scenario: 全链路发版

- **GIVEN** 修订落地
- **WHEN** 跑本地全量静态检查并推送
- **THEN** 零失败，push CI 静态 / 单测 / Debug / lintVital 全绿，
      release 出 `v0.2.141` tag 且坚果云上传 step 未跳过
- **AND** Release body 写「零改表、从 `v0.2.140` 可直接覆盖安装」，
      MUST NOT 写成「改表 / 卸载重装」

---
