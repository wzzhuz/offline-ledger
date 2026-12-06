# Delta for build-and-ci

## ADDED Requirements

### Requirement: 图标格式静态契约与纯 JVM 单测

系统 SHALL 新增 `scripts/check_icon_formats.py` 并挂到
`build.yml` 与 `release.yml` 两段静态检查。契约 SHALL：

- 正面锁 `arrayOf("image/png", "image/jpeg", "image/webp")`、
  `"导入图片"`、`IconImagePolicy`、`detectFormat`、`exifOrientation`、
  `estimateSolidBackground`、`removeSolidBackground`、`countTransparent`、
  `setPixels(cut`、`MAX_BYTES`、`IconImagePolicyTest`、双 workflow 挂载
- 反面主动拦 `launch(arrayOf("image/png"))`、`"导入 PNG"` 按钮、
  `androidx.exifinterface` / `ExifInterface`、`build.gradle.kts` 新增依赖、
  改 `Bitmap.CompressFormat.PNG` / `.png` 文件名 / `val inner = 104`、
  删 `require(transparent > 0)` / `coverage >= 0.80` / `whiteRatio >= 0.40`

`core/icon/IconImagePolicy` SHALL 保持纯 JVM、无 Android 依赖，
使格式 / EXIF / 背景判定 / 去白边都能跑纯 JVM 单测。

**理由**：第 150 批教训 —— 边界翻转时旧口径要同时进反面断言；
`AccountCustomIcons` 依赖 `Bitmap` / `Canvas` 跑不了 JVM 单测，
把可测逻辑抽出来才能机器守住「透明底零回归」。

#### Scenario: 旧 PNG 独占被拦下

- **GIVEN** 有人把 MIME 改回只有 `image/png`
- **WHEN** 跑 `check_icon_formats.py`
- **THEN** 返回非 0 并指出残留锚点

#### Scenario: 引入抠图库被拦下

- **GIVEN** 有人在 `build.gradle.kts` 加 `androidx.exifinterface` 或图像库
- **WHEN** 跑静态检查
- **THEN** 返回非 0，提示违反零新增依赖约束

---

### Requirement: 版本单一真相升到 0.2.128 并出包

`defaultVersionName` 与 `EXPECTED_VERSION` SHALL 同步为 `0.2.128`，
其余脚本 MUST NOT 出现 `0.2.x` 字面量。
本批零改表（DB version 14），Release body SHALL 沿用
「可直接覆盖安装、装前仍建议先导出备份」，MUST NOT 写「必须卸载重装」。

系统 SHALL 保证 release workflow 产出 `v0.2.128` tag 与
坚果云 `/my-apps/offline-ledger-releases/` 上传且 step 未跳过。

#### Scenario: 发版产物可辨别新旧

- **GIVEN** 实现推到 main 并手动触发 release
- **WHEN** workflow 跑完
- **THEN** conclusion 为 success，附件名含 `v0.2.128`，坚果云 step 为 success

## MODIFIED Requirements

### Requirement: 图标导入既有静态检查（check_account_icon_import.py 等）

**变更**：`check_assets_header_ia.py` 与 `check_preset_icon_sources.py`
的文案断言随三格式同步；`check_account_icon_import.py` 的
104px / 白圆底 / 删除与孤儿保护断言 SHALL 零改动。
`check_preset_icon_sources.py` 里第 112 批授权检索结论的历史串
「自行准备透明底纯图形 PNG 导入」SHALL 保留（NOTICE 补一句说明即可）。

**理由**：历史结论不是导入说明，篡改它会抹掉第 112 批的授权检索留痕。

#### Scenario: 预制资源零改动

- **GIVEN** `drawable-nodpi/ic_acct_*.png` 与 `tools/build_account_icons.py`
- **WHEN** 跑全量静态检查
- **THEN** 仍是 26 个文件、27 个键位、104px 口径，零 diff
