# 构建与持续集成 Specification

## Purpose

定义构建工具链、CI 验证、固定签名与静态检查的行为约定。CI 类坑在踩坑清单里占了近一半，却没有 spec 覆盖，本模块把这些「顺手就会被改掉」的参数写成可测的 SHALL 级要求。

---

## Requirements

### Requirement: 版本组合有单一维护点

系统 SHALL 在顶层 `build.gradle.kts` 声明全部构建插件版本，
并 SHALL 在 `openspec/changes/*/design.md` 记录锁定依据与应急回退顺序。
系统 MUST NOT 在多个文件重复维护同一插件的版本号。

#### Scenario: 升级 Kotlin 版本

- **GIVEN** 需要升级 Kotlin / KSP 版本
- **WHEN** 修改版本声明
- **THEN** 只改顶层 `build.gradle.kts` 一处
- **AND** 按 design 中记录的回退顺序，每次只改一个版本并单独推送验证

**理由**：`踩坑清单.md` 1.2 记录过 KSP 从 2.3.0 起不再与 Kotlin 版本绑定、
AGP 9.0 内置 Kotlin 插件等版本绑定坑。集中声明 + 单次单改，
才能在 CI 报错时定位是哪次改动引入的。

---

### Requirement: targetSdk 跟随当年官方要求

系统 SHALL 以开工当年 Google Play 目标 API 要求为准设置 `targetSdk`，
并 SHALL 在阶段 0 的 `design.md` 记录查证依据与复核约定。
系统 MUST NOT 把某个 API 级别永久写死在规格里。

#### Scenario: 年度复核

- **GIVEN** 新一年 Google Play 目标 API 要求更新
- **WHEN** 复核 `targetSdk`
- **THEN** 按新要求提 change 调整，并在 design 中更新依据
- **AND** 不因「规格里写着 36」而跳过复核

**理由**：v1 规格书曾把 targetSdk 钉死在 API 35，而 Android 16 已发布、
Play 要求逐年抬升。值会过期，复核约定不会。

---

### Requirement: 全分支触发编译

`.github/workflows/build.yml` SHALL 使用 `on.push.branches: ['**']` 覆盖所有分支，
并 SHALL 包含 `workflow_dispatch` 手动触发入口。

#### Scenario: 推送到非 main 分支

- **GIVEN** 推送一个 `fix/xxx` 前缀的分支
- **WHEN** 查看 Actions 列表
- **THEN** 能查到该分支对应的运行记录
- **AND** 编译结果可据此判定，而不是「查不到就当通过」

**理由**：`踩坑清单.md` 2.1：曾因只写 `[main, master, 'feature/**']` 导致
Actions 静默不跑，提交在、分支在、列表里却没有记录，极易被误读成编译通过。

---

### Requirement: 显式声明 workflow 权限

`build.yml` 的 `permissions:` 块 SHALL 同时声明 `contents: write` 与
`actions: write`。系统 MUST NOT 只声明其中一项。

#### Scenario: 上传制品

- **GIVEN** workflow 使用 `upload-artifact@v4`
- **WHEN** 执行到上传步骤
- **THEN** 上传成功
- **AND** 不出现因 `actions` 权限为 `none` 导致的失败

**理由**：`踩坑清单.md` 2.2.1：一旦写了 `permissions:` 块就覆盖全部默认值，
只写 `contents: write` 会让 `actions` 变成 `none`，
而报错信息完全看不出是权限问题。

---

### Requirement: 固定 debug 签名

系统 SHALL 把 `app/debug.keystore` 提交进仓库，
并 SHALL 在 `signingConfigs` 中显式引用它。
系统 MUST NOT 使用 `create("debug")` 覆盖 AGP 内置的 debug SigningConfig。

#### Scenario: 两次独立编译覆盖安装

- **GIVEN** CI 在两个不同的全新环境各编译一次 debug APK
- **WHEN** 把第二个 APK 装到已装第一个的设备上
- **THEN** 直接覆盖安装成功
- **AND** 无需卸载，账本数据不丢失

**理由**：`踩坑清单.md` 2.4：Actions 每次全新环境会重新生成 debug 密钥，
签名不同的 APK 装不上，必须先卸载且数据全丢。
1.2 另记：`create("debug")` 会报 already exists，必须换名。

---

### Requirement: 单元测试独立于 APK 构建执行

`build.yml` SHALL 单独执行 `gradle testDebugUnitTest`，
MUST NOT 以 `assembleDebug` 成功代替单元测试通过。

#### Scenario: 测试代码有编译错误

- **GIVEN** `src/test` 下存在一个编译不过的测试类
- **WHEN** CI 运行
- **THEN** 单元测试步骤失败并使整个 job 失败
- **AND** 不出现「APK 编译通过但测试形同虚设」

**理由**：`assembleDebug` 只编译主源码，不碰 `src/test`。
已有项目实测过这一步漏跑导致测试文件白写。

---

### Requirement: 阶段 0 即验证 release Lint

`build.yml` SHALL 包含一次 release 构建或 `lintVitalRelease`，
使 fatal 级 Lint 错误在阶段 0 即暴露。

#### Scenario: 备份规则 XML 写法有误

- **GIVEN** 备份规则里 `<include>` 与 `<exclude>` 组合成非法白名单
- **WHEN** CI 执行 release 构建
- **THEN** `lintVital` 判为 fatal 并使构建失败
- **AND** 问题在阶段 0 被修掉，而不是潜伏到第一次发版

**理由**：`踩坑清单.md` 2.3：release 跑 `lintVital`、debug 不跑，
Lint 问题会一直潜伏到出正式包时才炸。已有真实案例。

---

### Requirement: 制品上传显式允许覆盖

使用 `upload-artifact@v4` 时 SHALL 显式设置 `overwrite: true`，
并 SHALL 使用确切的 APK 文件路径而非不稳定的 glob。

#### Scenario: 同名制品已存在

- **GIVEN** 上一次运行已上传过同名 artifact
- **WHEN** 本次运行再次上传
- **THEN** 上传成功并覆盖
- **AND** 不出现「上传失败」而界面看不出原因的情况

**理由**：`踩坑清单.md` 2.2.4：v4 的 `overwrite` 默认 false，
同名冲突直接失败，Actions 界面只显示「上传失败」。

---

### Requirement: 隐私基线由 CI 脚本强制检查

`build.yml` SHALL 在编译前执行 `scripts/check_manifest_privacy.py`、
`check_kotlin_strings.py` 与 `check_docs_consistency.py`，
任一脚本失败 SHALL 中断构建。

#### Scenario: 有人误加 INTERNET 权限

- **GIVEN** 某次提交在 Manifest 中声明了 `android.permission.INTERNET`
- **WHEN** CI 执行隐私检查步骤
- **THEN** 脚本报错并使 job 失败
- **AND** 不会编译出一个带网络权限的 APK

**理由**：「数据是你的」是第一条铁律，只写在 `project.md` 里没有强制力。
把铁律变成可执行检查，才能防住半年后的一次「顺手加个权限」。

---

### Requirement: CI 诊断步骤不得因返回码误判构建结果

`build.yml` 中的诊断性步骤（打印证书、计算校验值、输出提示）
SHALL 使用 `if ...; then ...; else ...; fi` 或显式 `|| true` 处理
`grep -q` / `test` / `git diff --quiet` 等可能返回非 0 的命令。
系统 MUST NOT 用 `cmd && echo` 作为步骤的最后一条语句。
只有真正的硬断言 MAY 用 `|| exit 1` 中断构建。

#### Scenario: 签名证书输出格式与预期不符

- **GIVEN** 三个编译门禁（单测 / debug APK / release lintVital）均已 success
- **WHEN** 签名诊断步骤里 `grep -q` 未匹配到预期字符串
- **THEN** 该步骤仍为 success
- **AND** 诊断内容写入日志或 Job Summary
- **AND** job 整体结论为 success，不出现「编译全绿但流水线判红」

#### Scenario: 真正的硬断言失败

- **GIVEN** 某个必须成立的条件（如 `app/debug.keystore` 缺失）
- **WHEN** 校验步骤执行
- **THEN** 显式 `exit 1` 使 job 失败
- **AND** 失败原因在日志中可读

**理由**：Actions 的 `run` 默认 `bash -e`，提示性命令的返回码会让整步失败。
首轮 CI 实测：三个编译门禁全 success，却因 `grep -q ... && echo` 判红，
差点被误读成「编译没过」。诊断步骤的职责是给信息，不是当质量门禁。

### Requirement: 阶段 1 单测独立于 APK 构建执行

`build.yml` SHALL 继续执行 `gradle testDebugUnitTest`，
且阶段 1 新增的纯 JVM 单测 SHALL 全部通过。

#### Scenario: 余额算法单测失败

- **GIVEN** `LedgerEngine` 的净变动算错一个符号
- **WHEN** CI 运行单元测试
- **THEN** `testDebugUnitTest` 失败并使 job 失败
- **AND** 不出现「APK 编译通过但算法错误被放过」

**理由**：账本里最难查的是「编译能过、不崩溃、数字静默全错」，
纯 JVM 单测是唯一能在无模拟器环境里拦住它的手段。

---

### Requirement: 静态检查覆盖事务与统计口径

`build.yml` SHALL 在编译前执行 `check_transaction_annotations.py` 与
`check_stat_rules.py`，任一失败 SHALL 中断构建。

#### Scenario: 有人新增写方法但忘了包事务

- **GIVEN** Repository 新增一个直接调用 DAO 写操作的方法
- **WHEN** CI 执行静态检查
- **THEN** 脚本报错并使 job 失败
- **AND** 不会产出一个「流水已记但余额未变」的版本

**理由**：Room 在 Repository 方法上的 `@Transaction` 不生效，
这类错误编译期发现不了，只能靠静态检查兜底。

### Requirement: 阶段 2 依赖锁定且零网络面

`app/build.gradle.kts` SHALL 显式声明
`androidx.compose.material:material-icons-core`（由 Compose BOM 管理，实际使用的图标均在 frozen core set 内）、
`navigation-compose:2.9.0`、`lifecycle-viewmodel-compose:2.9.1`、
`paging-common:3.3.6` 与 `paging-compose:3.3.6`。
系统 MUST NOT 引入 `room-paging`、`hilt-navigation-compose`、
Vico / Coil / Glide 或任何含网络行为的依赖。

#### Scenario: 图标 artifact 缺失

- **GIVEN** Compose BOM 2026.06 不再通过 `material3` 传递图标 artifact
- **WHEN** `assembleDebug` 编译
- **THEN** 因已显式声明 `material-icons-core` 而通过
- **AND** 依赖树中不含任何网络上报 SDK

**理由**：阶段 2 首次使用图标，漏声明会直接编译失败；
新增五个 artifact 时最容易顺手引入不需要的传递依赖。

---

### Requirement: 计算器单测独立于 UI

CI 的 `testDebugUnitTest` SHALL 覆盖计算器表达式优先级、除法舍入、
非法表达式与月份范围换算，且这些测试 SHALL 为纯 JVM 测试，不依赖模拟器。

#### Scenario: 表达式算错

- **GIVEN** `Calculator.evaluate` 把 `×` 当成 `+` 处理
- **WHEN** CI 运行单元测试
- **THEN** `12.5+3×2` 断言失败并使 job 失败
- **AND** 不产出一个「能编译但金额静默全错」的版本

**理由**：金额错误不崩溃、编译也能过，只能靠纯 JVM 单测在无模拟器环境里拦住。

### Requirement: 事务静态检查清单随写方法同步扩展

`scripts/check_transaction_annotations.py` 的 `WRITE_METHODS` SHALL 覆盖
`reconcile` / `createAccount` / `updateAccountMeta` / `archiveAccount`，
连同原有 9 个共 13 个写方法。任一方法 SHALL 在其函数体内出现 `db.withTransaction`。
系统 MUST NOT 因新增写方法不在硬编码清单而漏检。

#### Scenario: 新写方法漏包事务

- **GIVEN** `reconcile` 被改成直接调 DAO 而不包事务
- **WHEN** CI 运行静态检查
- **THEN** `check_transaction_annotations` 失败并使 job 失败
- **AND** 不产出一个「能编译但对账可能半写」的版本

#### Scenario: 清单不同步

- **GIVEN** 又新增一个写方法但没加进清单
- **WHEN** 评审或检查
- **THEN** 被判定为规格与实现不同步
- **AND** 需同步更新清单与 build-and-ci spec

**理由**：硬编码清单最典型的失效方式就是「加了新方法忘了登记」；
阶段 1 只有 9 个，阶段 3 新增 4 个必须一起扩。

---

### Requirement: 对账引擎单测独立于 UI 与 Android SDK

CI 的 `testDebugUnitTest` SHALL 覆盖差额正负、尾差边界（100 / 101 分）、
可用额度、展示聚合值不被减法污染、三种金额反查区间与疑似标记解码，
且这些测试 SHALL 为纯 JVM 测试，不依赖模拟器或 Room。

#### Scenario: 尾差边界算错

- **GIVEN** `isTailDifference` 把 101 分误判为尾差
- **WHEN** CI 运行单元测试
- **THEN** 边界断言失败并使 job 失败
- **AND** 不产出一个「大额差额被一键抹平」的版本

#### Scenario: 净资产被减法倒推

- **GIVEN** 有人把 `displayTotals` 的净资产改成「总资产 − 总负债」
- **WHEN** 运行含 `includeInTotal = false` 账户的用例
- **THEN** 断言失败
- **AND** 拦住凭空虚高的净资产

**理由**：金额与差额错误不崩溃、编译也能过，只能靠纯 JVM 单测在无模拟器环境里拦住。

### Requirement: 统计口径静态检查覆盖阶段 4 新查询

`scripts/check_stat_rules.py` 的统计查询清单 SHALL 覆盖
`subcategoryTotalsUnderRoot`，并要求其 `@Query` 带 `excludeFromStats = 0`。
`check_transaction_annotations.py` 的 `WRITE_METHODS` SHALL 保持 13 个不变
（阶段 4 不新增写方法）。

#### Scenario: 新查询漏了口径

- **GIVEN** `subcategoryTotalsUnderRoot` 的 `@Query` 未带 `excludeFromStats = 0`
- **WHEN** CI 运行静态检查
- **THEN** `check_stat_rules` 失败并使 job 失败
- **AND** 五个静态检查仍全部在编译前执行

#### Scenario: 写方法清单未被误扩

- **GIVEN** 阶段 4 只新增只读查询
- **WHEN** 查看 `WRITE_METHODS`
- **THEN** 仍为 13 个
- **AND** 不因「新增了 DAO 方法」就顺手把只读方法算进事务清单

**理由**：硬编码清单最典型的失效方式是「加了新方法忘了登记」；
反过来，把只读方法误登记进写清单也是一处规格与实现不同步。

---

### Requirement: 图表数据准备层为纯 JVM 且可单测

CI 的 `testDebugUnitTest` SHALL 覆盖合计一致 / 不一致、
闰年 2 月与大小月补 0、空月补 0、全 0 与单系列归一化、
扇区角度与跨 0° 点击命中、颜色解析合法 / 非法，
且这些测试 SHALL 为纯 JVM 测试，不依赖模拟器、Room 或 `android.graphics`。

#### Scenario: 闰年补零

- **GIVEN** 2028 年 2 月（29 天）只有 2 月 3 日一笔流水
- **WHEN** 生成每日序列
- **THEN** 返回 29 个点
- **AND** 其余 28 天支出均为 0

#### Scenario: 合计不一致被拦住

- **GIVEN** 有人把 `checkTotals` 改成只比两个口径
- **WHEN** 运行单元测试
- **THEN** 三口径断言失败并使 job 失败
- **AND** 不产出一个「静默显示错数」的版本

**理由**：统计口径与补 0 的错误不崩溃、编译也能过，
只能靠纯 JVM 单测在无模拟器环境里拦住。

### Requirement: 阶段 5 新增依赖与权限进入检查清单

`app/build.gradle.kts` SHALL 声明 `androidx.biometric:biometric:1.1.0`
（官方最新稳定版，1.4.0 属 alpha 线不用于 v1），
`check_manifest_privacy.py` SHALL 把 `USE_BIOMETRIC` 列为唯一允许的
`<uses-permission>`，`check_transaction_annotations.py` 的
`WRITE_METHODS` SHALL 为 17 个。
`MainActivity` SHALL 继承 `FragmentActivity` 以支持 `BiometricPrompt`。
系统 MUST NOT 为应用锁引入含网络行为的依赖。

#### Scenario: 误用 alpha 版

- **GIVEN** 有人把 biometric 依赖改成 1.4.0-alpha07
- **WHEN** 评审或 CI 检查
- **THEN** 发现与 `design.md` 锁定的稳定版不符
- **AND** 要求改回 1.1.0 或显式提 change 复核

#### Scenario: 权限白名单漏登记

- **GIVEN** 新增 `USE_BIOMETRIC` 却没扩 `ALLOWED_PERMISSIONS`
- **WHEN** CI 执行隐私检查
- **THEN** 检查失败并使 job 失败
- **AND** 不产出一个「检查器与实际 Manifest 不同步」的版本

**理由**：阶段 5 是首个同时新增依赖、权限、Activity 基类的阶段，
版本与白名单必须在 change 里锁定，不能靠记忆。

---

### Requirement: 加密层单测为纯 JVM 且覆盖失败路径

CI 的 `testDebugUnitTest` SHALL 覆盖加密往返、错口令、密文篡改、
MAGIC 不匹配、文件截断、短口令拒绝、密文不含明文分类名与金额、
同明文两次导出密文不同，且这些测试 SHALL 为纯 JVM 测试，
不依赖模拟器、Room、Android SDK 或 `android.graphics`。

#### Scenario: 错口令被拦住

- **GIVEN** 有人把解密异常吞掉并返回空字符串
- **WHEN** 运行单元测试
- **THEN** 错口令断言失败并使 job 失败
- **AND** 不产出一个「静默导入空账本」的版本

**理由**：加密代码写错不会崩溃，只会「看起来能用但换设备打不开」；
纯 JVM 单测是沙盒无模拟器环境里唯一能验证的环节。

### Requirement: release.yml 手动触发产出 Release 包

系统 SHALL 提供一条 `workflow_dispatch` 触发的 `release.yml`，
SHALL 支持版本号覆盖、是否创建 tag 与 GitHub Release、是否编译 AAB、
是否上传坚果云、以及 R8 开关 `none / on / both` 六个输入。
系统 SHALL 在 Actions 页面可见（不是「查不到=通过」），
并 SHALL 在编译前跑完五个静态检查与单元测试。

#### Scenario: Actions 页能看到工作流

- **GIVEN** `release.yml` 已推送
- **WHEN** 打开仓库 Actions 页
- **THEN** 左侧工作流列表出现「编译 Release 包」
- **AND** 点击后能填 6 个输入并手动运行

#### Scenario: 发布前跑质量门禁

- **GIVEN** 手动触发一次 release 构建
- **WHEN** 编译开始前
- **THEN** 五个静态检查、workflow 语法检查与 `testDebugUnitTest` 全部通过
- **AND** 任一失败则 job 失败、不产出 Release 包

**理由**：release 包是最终交付物，不能只靠「能编出来」就发；
`workflow_dispatch` 的 choice option `'on'` 不加引号会被 YAML 1.1
解析成布尔 true 并导致工作流**静默不注册**，必须实际在 Actions 页确认可见。

---

### Requirement: R8 默认开启且 Gradle 侧保持可关闭

`release.yml` 的 `minify` 输入 SHALL 默认 `on`，
SHALL 通过 `-PminifyRelease=true` 打开 Gradle 侧的
`isMinifyEnabled` 与 `isShrinkResources`。
`app/build.gradle.kts` 的 `minifyRelease` 属性 SHALL 默认 `false`，
使 `build.yml` 的日常 push 构建行为保持不变。
`minify=both` SHALL 一次产出 plain 与 minified 两个 APK，
并在 Job Summary 打印两者字节数与差值。

#### Scenario: 默认出包即混淆

- **GIVEN** 使用者在 Actions 页直接点「Run workflow」，不改任何输入
- **WHEN** 编译
- **THEN** Gradle 收到 `-PminifyRelease=true`
- **AND** 产出经 R8 混淆与资源压缩的 release APK

#### Scenario: 一次对比体积

- **GIVEN** `minify=both`
- **WHEN** 两次 `assembleRelease` 完成
- **THEN** 产出 `...-plain.apk` 与 `...-minified.apk`
- **AND** Summary 打印两者大小与差值
- **AND** minified 包不大于 plain 包

#### Scenario: 日常 CI 不受影响

- **GIVEN** 一次普通 push 触发 `build.yml`
- **WHEN** 跑 `assembleDebug` 与 `assembleRelease`
- **THEN** 不带 `-PminifyRelease`
- **AND** 编译时长与阶段 5 基本一致

**理由**：把 R8 开在 debug 或日常 release 门禁上没意义、还拖慢每次 push；
但出包时又必须默认开，所以拆成「Gradle 默认关、workflow 默认开」两层。

---

### Requirement: R8 keep 规则覆盖序列化与 JNI 边界

`app/proguard-rules.pro` SHALL 保留 `kotlinx.serialization` 的
`$$serializer` / `Companion` / `serializer(...)` 与 `@Serializable` 注解属性，
SHALL 保留备份 DTO 的字段名、Room 生成实现与 TypeConverter 边界、
Hilt 生成组件、通用 `native <methods>` 方法名、枚举的
`values()` / `valueOf(String)`，
并 SHALL 保留 `SourceFile,LineNumberTable`。
第 50 批起 MUST NOT 再保留 `net.sqlcipher` / `net.zetetic` 相关 keep 规则。

#### Scenario: 混淆后备份仍可往返

- **GIVEN** 用 R8 混淆后的包导出一份加密备份
- **WHEN** 再用同一包导入
- **THEN** 账户 / 分类 / 流水 / 校准 / 锚点全量一致
- **AND** 不出现「找不到 serializer」或字段全为默认值

#### Scenario: 混淆后能打开数据库

- **GIVEN** 用 R8 混淆后的包冷启动
- **WHEN** 首次打开 Room 数据库（第 50 批起为平台默认明文 SQLite）
- **THEN** 不出现类初始化失败或 serializer 丢失
- **AND** 预置分类与账户正常加载

**理由**：多数 AndroidX 库自带 consumer rules，但序列化与 native 方法名边界
必须显式补；R8 出问题的典型表现是「装得上、一启动就崩」，
CI 编译通过完全看不出来。去加密后不再有 JNI 库，但仍需保留通用 native 保护。

---

### Requirement: mapping.txt 作为制品上传

开启 R8 时，系统 SHALL 把
`app/build/outputs/mapping/release/mapping.txt` 作为 Actions 制品上传，
并 SHALL 在 Job Summary 注明用途。未开启 R8 时该步骤 SHALL 跳过且不使 job 失败。

#### Scenario: 混淆包可排查崩溃

- **GIVEN** 一次 `minify=on` 的构建
- **WHEN** 编译完成
- **THEN** 制品中能下载 `mapping.txt`
- **AND** Summary 写明「用于反混淆线上堆栈」

#### Scenario: 不混淆时不误报

- **GIVEN** 一次 `minify=none` 的构建，没有 mapping 文件
- **WHEN** 上传步骤执行
- **THEN** 步骤跳过
- **AND** job 结论仍为 success

**理由**：R8 后的堆栈全是 `a.b.c`，没有 mapping 等于放弃排查能力；
`if-no-files-found: error` 用在非混淆构建上会误伤 job。

---

### Requirement: 版本号不再恒为 1 且 CI 覆盖传进 Gradle

`app/build.gradle.kts` SHALL 定义 `defaultVersionName` 与
`versionCodeFrom()`（`major*10000 + minor*100 + patch`），
SHALL 支持 `-PversionNameOverride` / `-PversionCodeOverride`。
CI 确定的版本号 MUST 传给 Gradle，**MUST NOT** 只用于文件名与 Release 标题。
版本号 SHALL NOT 回写文件，覆盖时 SHALL 打印警告提醒发版后同步。

#### Scenario: 覆盖生效到 APK 内

- **GIVEN** 手动触发时填 `version_name=0.2.0`
- **WHEN** 编译
- **THEN** APK 的 `versionName=0.2.0`、`versionCode=200`
- **AND** 文件名与 Release 标题也是 `v0.2.0`

#### Scenario: 文件仍是旧值

- **GIVEN** CI 覆盖为 `0.2.0`，文件里 `defaultVersionName` 仍是 `0.1.0`
- **WHEN** 编译开始
- **THEN** 打印 `::warning::` 提醒发版后同步修改
- **AND** 不擅自改仓库文件

**理由**：lifelog 注释里记过这个隐蔽 bug——只改文件名和标题，
APK 内仍是旧版本号，装上去显示不对。

---

### Requirement: 签名缺失降级且诊断不依赖 v1 JAR 签名

系统 SHALL 支持 4 个 Secret 启用正式签名；缺任一 SHALL 回退仓库内
`debug.keystore` 并打印告警，**MUST NOT** 因此中断发版。
签名诊断 SHALL 用 `apksigner verify --print-certs`，
MUST NOT 只依赖 `keytool -printcert -jarfile`（后者只认 v1 JAR 签名）。
回退 debug 时 SHALL 明确提示「随仓库公开的密钥，仅供个人自用，勿对外分发」。

#### Scenario: 没配 Secrets 照样出包

- **GIVEN** 仓库未配置 `RELEASE_KEYSTORE_BASE64` 等 4 个 Secret
- **WHEN** 手动触发 release 构建
- **THEN** 使用 `commonDebug` 签名、流程继续、job success
- **AND** Summary 写明「公开密钥，勿对外分发」

#### Scenario: 配齐 Secrets

- **GIVEN** 4 个 Secret 齐全
- **WHEN** 编译
- **THEN** 使用 `official` signingConfig
- **AND** `apksigner` 打印的证书不含 OfflineLedger Debug

**理由**：本项目从阶段 0 起就把 `debug.keystore` 提交进仓库，
历史包与它同签名可覆盖安装且不丢数据；个人自用不该被
「忘配 4 个 Secret」卡死。阶段 0 已踩过 `keytool -printcert -jarfile`
对 v2/v3 签名不输出 Owner 的坑。

---

### Requirement: 坚果云上传与创建 Release 解耦

`release.yml` 的坚果云上传步骤 SHALL 只依赖 `upload_nutstore` 输入，
MUST NOT 依赖 `create_release`。上传 SHALL 依次执行
PROPFIND 认证、两级 MKCOL、`curl -T` 上传、HEAD 落盘校验四步，
并 SHALL 把诊断日志写进 Job Summary。
未配置 `JGY_USER` / `JGY_APP_PASSWORD` 时 SHALL 跳过且 job 仍 success，
Summary SHALL 写明补齐路径。凭据 SHALL 取自 Secrets，
MUST NOT 写进仓库。

#### Scenario: 不打 tag 也能传

- **GIVEN** `create_release=false`、`upload_nutstore=true`
- **WHEN** 编译完成
- **THEN** 仍执行坚果云四步上传
- **AND** 不创建 tag、不建 GitHub Release

#### Scenario: 未配 Secrets

- **GIVEN** 未配置坚果云应用密码
- **WHEN** 上传步骤执行
- **THEN** 打印「跳过坚果云上传」与补齐路径
- **AND** job 结论仍为 success

#### Scenario: 用错密码

- **GIVEN** 配置了 `JGY_APP_PASSWORD` 但填的是登录密码
- **WHEN** PROPFIND 返回 401 / 403
- **THEN** 提示「必须用应用密码，不是登录密码」
- **AND** 不把 401 归因为代码问题

**理由**：lifelog 的坚果云步骤绑死 `create_release`，
导致「出个临时包也想传到手机」做不到；把两者解耦更贴合自用场景。
2023 年起坚果云拒绝登录密码直连 WebDAV。

---

### Requirement: workflow 语法静态检查接入日常门禁

`scripts/check_workflow_syntax.py` SHALL 检查 `release.yml` 的
`workflow_dispatch` 声明、choice option 引号、`permissions` 同时含
contents/actions、产物名纯 ASCII、`upload-artifact@v4` 的
`overwrite: true`、以及不含硬编码凭据字面量。
该检查 SHALL 接入 `build.yml` 的静态检查步骤。
检查 MUST 精确匹配并先剥除注释，MUST NOT 用宽泛子串匹配。

#### Scenario: 有人把 `on` 的引号删了

- **GIVEN** 有人把 choice option `'on'` 改成裸 `on`
- **WHEN** CI 执行静态检查
- **THEN** 检查失败并使 job 失败
- **AND** 不产出一个 Actions 页静默找不到工作流的文件

#### Scenario: 注释里提到凭据名

- **GIVEN** `release.yml` 注释解释了需要哪些 Secret
- **WHEN** 执行静态检查
- **THEN** 不因注释里的 Secret 名误报
- **AND** 六个静态检查仍全部在编译前执行

**理由**：阶段 5 归档第 6 次自误报的教训——检查器比被检查对象更容易出错，
精确匹配与先剥注释是硬要求。

### Requirement: 写方法清单与迁移静态检查扩展

`check_transaction_annotations.py` 的 `WRITE_METHODS` SHALL 扩到 26 个，
覆盖阶段 6a 新增的 9 个写方法；并 SHALL 精确检查
`AppDatabase version = 2`、`Migrations.ALL` 含 `Migration(1, 2)`、
两条 CREATE TABLE SQL 常量含全部必要列名。
检查 MUST 先剥注释再匹配，MUST NOT 用宽泛子串。
六个静态检查 SHALL 在每次 push 时全部执行。

#### Scenario: 漏登记写方法

- **GIVEN** 有人新增一个不包在事务内的写方法
- **WHEN** CI 执行静态检查
- **THEN** 检查失败并使 job 失败
- **AND** 不产出一个「看着能编译」的包

#### Scenario: 注释里提到破坏性迁移

- **GIVEN** `Migrations.kt` 注释解释「禁止破坏性迁移」
- **WHEN** 执行静态检查
- **THEN** 不因注释自误报
- **AND** 六个静态检查仍全部执行

**理由**：阶段 6a 首次引入 Migration，静态检查是沙盒里唯一能
拦住「忘登记 ALL / 忘加 addMigrations / SQL 列写漏」的手段；
本仓库已有 7 次「检查器自误报」教训，精确匹配是硬要求。

---

### Requirement: 阶段 6a 纯 JVM 单测覆盖迁移与排期

系统 SHALL 提供 `RecurringScheduleTest`、`BackupV1CompatTest`、
`MigrationContractTest` 三个纯 JVM 单测类，
分别覆盖月度 / 周度 / 日度排期与幂等与 catch-up 上限、
v1 备份解析成空列表与 v2 往返与过高版本拒绝、
以及两条 CREATE TABLE 常量列齐全。
`testDebugUnitTest` MUST 在 CI 中单独执行。

#### Scenario: 月末规则

- **GIVEN** 每月 31 日的规则
- **WHEN** 计算 2 月到期日
- **THEN** 返回 2 月最后一天（平年 28 / 闰年 29）
- **AND** 不抛 `DateTimeException`

#### Scenario: v1 备份兼容

- **GIVEN** 一段不含 `templates` / `recurringRules` 键的 v1 JSON
- **WHEN** 用 `BackupImporter.decode` 解析
- **THEN** 成功且两个列表为空
- **AND** 不要求调用方传额外参数

**理由**：CI 没有模拟器，仪器测试跑不了；纯 JVM 层是唯一能自动验证
「排期算对、旧备份能读、SQL 列齐全」的地方。

### Requirement: 迁移静态检查覆盖两段 Migration 与 ALTER TABLE

`check_transaction_annotations.py` 的 `WRITE_METHODS` SHALL 扩到 30 个，
并 SHALL 精确检查 `AppDatabase version = 3`、
`Migrations.ALL` 同时含 `MIGRATION_1_2` 与 `MIGRATION_2_3`、
budgets 的 CREATE TABLE 常量列齐全、
ALTER TABLE 语句含 `linkedRecordId`。
`check_stat_rules.py` SHALL 把 3 条 SETTLEMENT 聚合查询纳入 marker 清单，
并要求其 `@Query` 带 `excludeFromStats = 0`。
检查 MUST 先剥注释再匹配，MUST NOT 用宽泛子串。

#### Scenario: 漏登记第二段迁移

- **GIVEN** 有人把 `ALL` 改回只含 `MIGRATION_1_2`
- **WHEN** CI 执行静态检查
- **THEN** 检查失败并使 job 失败
- **AND** 不产出「看着能编译」的包

#### Scenario: 新统计查询漏口径

- **GIVEN** `settlementByRootInRange` 的 `@Query` 未带 `excludeFromStats = 0`
- **WHEN** 执行 `check_stat_rules.py`
- **THEN** 检查失败并指出该查询

**理由**：6b 首次 ALTER TABLE，静态检查是沙盒里唯一能拦住
「忘登记 ALL / 列名写漏 / 新查询漏口径」的手段；
本仓库已有 7 次「检查器自误报」教训，精确匹配是硬要求。

---

### Requirement: 阶段 6b 纯 JVM 单测覆盖净支出、预算与备份兼容

系统 SHALL 提供 `SettlementNetTest`、`BudgetEngineTest`、
`BackupV2CompatTest`，并 SHALL 扩展 `MigrationContractTest` 覆盖
`Migration(2→3)`。`testDebugUnitTest` MUST 在 CI 中单独执行。

#### Scenario: 净支出按 id 相减

- **GIVEN** 餐饮毛支出 5000 分、报销 2000 分
- **WHEN** 计算净切片
- **THEN** 餐饮净支出 3000 分
- **AND** 无分类出现负数

#### Scenario: 预算超支判定

- **GIVEN** 限额 100000 分、消耗 120000 分
- **WHEN** 计算 BudgetProgress
- **THEN** `isOver = true`、`overCents = 20000`、剩余为 0

#### Scenario: v2 备份兼容

- **GIVEN** 一段不含 `budgets` / `linkedRecordId` 键的 v2 JSON
- **WHEN** 用 `BackupImporter.decode` 解析
- **THEN** 成功、budgets 为空、linkedRecordId 为 null

**理由**：CI 没有模拟器且使用者已推迟真机验证，
纯 JVM 层是唯一能自动验证「净支出算对、预算判定对、
旧备份能读、ALTER TABLE 列齐全」的地方。

### Requirement: 迁移与统计静态检查覆盖第三段迁移和新查询

`check_transaction_annotations.py` SHALL 精确检查
`AppDatabase version = 4`、`Migrations.ALL` 含三段迁移、
两条 `SQL_3_4_ALTER_*` 常量含 `currencyCode` 与 `DEFAULT 'HKD'`，
检查 MUST 先剥注释再匹配。
`check_stat_rules.py` marker SHALL 覆盖全部 `...ForCurrency` 查询
并要求带唯一统计口径。
`WRITE_METHODS` SHALL 保持 30 个（6c-1 不新增写方法）。

#### Scenario: 漏登记 MIGRATION_3_4

- **GIVEN** `ALL` 只含两段迁移
- **WHEN** CI 执行静态检查
- **THEN** 检查失败并使 job 失败

#### Scenario: ALTER 缺默认值

- **GIVEN** `SQL_3_4_ALTER_RECORDS` 写成 `NOT NULL` 但无 `DEFAULT 'HKD'`
- **WHEN** CI 执行静态检查
- **THEN** 检查失败并指出该常量

**理由**：SQLite 对 `NOT NULL` 的 `ADD COLUMN` 强制要求默认值；
静态检查是沙盒里唯一能拦住「忘登记 ALL / 漏默认值」的手段。

---

### Requirement: 阶段 6c-1 单测覆盖币种继承与旧备份兼容

系统 SHALL 提供 `CurrencyInheritTest` 与 `BackupV3CompatTest`，
并 SHALL 扩展 `MigrationContractTest` 覆盖 `Migration(3,4)`。
`testDebugUnitTest` MUST 在 CI 中单独执行。

#### Scenario: 报销复制原流水币种

- **GIVEN** 一笔 CNY 支出
- **WHEN** 对它发起报销
- **THEN** SETTLEMENT 流水币种也是 CNY

#### Scenario: v1 备份默认 HKD

- **GIVEN** 一段不含 `currencyCode` 键的 v1 JSON
- **WHEN** 用 `BackupImporter.decode` 解析
- **THEN** 成功且所有流水币种为 HKD

**理由**：CI 无模拟器且使用者已推迟真机验证，
纯 JVM 层是唯一能自动验证「币种算对、旧备份能读、ALTER 列齐全」的地方。

### Requirement: 迁移静态检查在稳定版前降级为记录性提示

`check_transaction_annotations.py` SHALL 把
`AppDatabase version`、`Migrations.ALL`、`addMigrations`、
CREATE / ALTER SQL 常量与 `DEFAULT 'HKD'` 检查从硬失败改为
**记录性提示（打印但不 `return 1`）**。
**保留硬失败**：31 个写方法 MUST 包在 `db.withTransaction` 内、
源码出现 `fallbackToDestructiveMigration` MUST 失败。
其余五个静态检查脚本 MUST NOT 改动。
`WRITE_METHODS` SHALL 从 30 扩到 31（新增 `importRecords`）。

#### Scenario: 删掉一段迁移

- **GIVEN** `Migrations.ALL` 只含两段
- **WHEN** CI 执行静态检查
- **THEN** 打印「迁移检查：稳定版前暂缓」提示但 job 仍 success

#### Scenario: 写方法漏事务

- **GIVEN** `importRecords` 未包裹 `db.withTransaction`
- **WHEN** CI 执行静态检查
- **THEN** 检查 FAIL
- **AND** 报错指出 `importRecords`

**理由**：`project.md`「稳定版前的版本策略」已明确条件性暂缓；
门禁若继续硬卡，就等于用代码把被使用者否定的约束偷偷加回来。
写方法事务与破坏性迁移禁令是账本正确性底线，不能一起降级。

---

### Requirement: 6c-2 单测覆盖 CSV 编解码与门禁降级

系统 SHALL 提供 `CsvCodecTest` / `CsvImportPlanTest` /
`RecordFilterCurrencyTest` / `MigrationGateRelaxedTest` 纯 JVM 单测类，
覆盖 UTF-8 BOM、8 列表头、两位小数、引号转义、TSV、
非法行带行号、去重键、币种列忽略、`activeCount()` 与门禁 `warnings`。
`testDebugUnitTest` MUST 在 CI 中单独执行。

#### Scenario: 含逗号的备注

- **GIVEN** 一条备注为「午餐, 加饮料」的流水
- **WHEN** 导出再解析
- **THEN** 备注完整还原，不被拆成两列

#### Scenario: 门禁含 warnings

- **GIVEN** 6c-2 已落地
- **WHEN** 检查 `check_transaction_annotations.py`
- **THEN** 存在 `warnings` 且 version / ALL 检查不写入 `problems`

**理由**：CI 无模拟器且使用者已推迟真机验证，
纯 JVM 层是唯一能自动验证「CSV 字节正确、解析回滚、门禁真的降级」的地方。

### Requirement: 真机反馈批次的静态检查与单测

本批次 SHALL 保持六个静态检查全 PASS，且 SHALL 新增纯 JVM 单测覆盖
默认币种 / 时区、`counterparty` 在备份与 CSV 的往返、以及 8 列旧 CSV 兼容。
CI 编译通过 MUST NOT 被表述为「可覆盖升级」或「真机已验证」。

#### Scenario: 检查全绿

- **GIVEN** 推送本批次代码
- **WHEN** Actions 跑完
- **THEN** 六个静态检查、单测、debug / release 构建全绿
- **AND** 能在 Actions 列表查到该次运行

#### Scenario: 迁移门禁不误伤

- **GIVEN** `AppDatabase version = 1` 且 `Migrations.ALL` 为空
- **WHEN** 跑 `check_transaction_annotations.py`
- **THEN** 只产生记录性 warnings，job 仍 success
- **AND** 写方法漏事务仍使 job 失败

**理由**：稳定版前迁移检查已降级为 warnings（6c-2），本批次要确认
重置版本不会意外让 CI 变红。

---

### Requirement: 横屏趋势页与图表刻度门禁
系统 SHALL 提供横屏全屏趋势页（Manifest 固定 landscape、`exported=false`、零新增权限），
SHALL 在竖屏图表显示竖轴具体数值刻度，单线趋势 SHALL 按该系列自身最大值缩放。
新增写方法 MUST 全部登记进 `check_transaction_annotations.py` 的写方法清单，
且 MUST 全部包在 `db.withTransaction` 内。

**理由**：使用者反馈「最大值是不是和收入用了同一个、横轴只显示 3 个标签、看不到数值、
是否提供放大然后横屏显示」。

#### Scenario: 单线独立缩放
- **GIVEN** 月支出最大 320 元、月收入 5000 元
- **WHEN** 查看支出单线
- **THEN** 支出线按 320 元缩放至画布顶部，竖轴显示 0.00 / 80.00 / 160.00 / 240.00 / 320.00

#### Scenario: 横屏放大
- **GIVEN** 用户在统计页点「横屏放大」
- **WHEN** 全屏页打开
- **THEN** 横轴标签全量铺开、双指可缩放、点击数据点显示具体金额，且不申请任何权限

---

### Requirement: 发版产物可辨别新旧
版本号 SHALL 随每次发版递增；release 产物文件名 SHALL 带 8 位短 commit sha，
MUST NOT 用固定同名文件覆盖，以免使用者下载到旧包却无法分辨。

**理由**：第 4 批事件里，旧代码重跑 release 生成的同名包与前一版仅差压缩包时间戳，
使用者下载后无法判断是否更新，直到质疑「确定提交了吗」才被发现。

#### Scenario: 两次不同提交
- **GIVEN** 两个不同 commit 各触发一次 release
- **WHEN** 比较两者 APK 文件名
- **THEN** 短 sha 不同，文件名不同，坚果云上不会互相覆盖

### Requirement: 洞察只读聚合 MUST 纳入统计口径静态检查

本批新增的笔数、交易对方 Top、支出账户 Top、分类笔数与分类详情等只读查询
MUST 全部带全局唯一统计口径 `type IN ('EXPENSE','INCOME') AND excludeFromStats = 0`，
MUST 按当前选中币种过滤，MUST 用 `GROUP BY` 返回聚合行且带 `LIMIT` 兜底，
MUST NOT 加载流水实体到内存后分组。
`scripts/check_stat_rules.py` 的 marker 清单 SHALL 登记这些新查询名，
漏登记或缺口径 MUST 使静态检查 FAIL，MUST NOT 以「只读查询」为由豁免。

#### Scenario: 漏口径被拦截

- **GIVEN** 有人把交易对方排行查询的 `excludeFromStats = 0` 删掉
- **WHEN** 跑六个静态检查
- **THEN** `check_stat_rules.py` 报 FAIL 并指出该查询名
- **AND** CI 不进入编译步骤

#### Scenario: 年度只返回聚合行

- **GIVEN** 账本含 5 万条流水
- **WHEN** 切到年度洞察视图
- **THEN** 新增查询返回 ≤ 若干行聚合结果，MUST NOT 返回流水实体列表

**理由**：第 4 批起 `check_stat_rules.py` 就是「统计口径唯一出口」的机械防线；
第 13 批新增 4 条聚合必须一并登记，否则防线出现缺口，与指南 §7.1
「新 DAO 方法 MUST 继续复用唯一口径」一致。


## 第 149 批历史留痕（已由第 150 批推翻，不作当前行为）

> `add-net-income-with-cost` 的一次性双录页、成本支出 `excludeFromStats = true`、
> `CostNet.balance` 减成本、v0.2.125 卸载重装、`check_cost_recovery.py` 均已作废，
> 详见 `openspec/changes/archive/2026-12-05-add-net-income-with-cost/`。
> 仍有效的只有数据层：四列快照、DB version 14、备份与全量 CSV 四列兼容，
> 这些已由第 150 批下述正式 Requirement 继承并重新定义。

## 第 150 批归档合并：中奖返款（add-prize-return-from-detail）

> 原 delta 的 `ADDED Requirements` 已逐条合入本节，主 spec 自此描述当前行为。
> 归档目录：`openspec/changes/archive/2026-12-05-add-prize-return-from-detail/`。

### Requirement: 静态契约随边界翻转并锁死实现偏离

`check_cost_recovery.py` SHALL 改名为 `check_prize_return.py`（旧名对应被
推翻的页面概念），断言整体翻转，双 workflow MUST 挂载新名脚本。

正面锚点 SHALL 包含：并列入口、`PrizeReturnScreen`、`AccountSelectDialog(` /
`CategorySelectDialog(` / `TagPickerDialog(` / `DateTimeRow(`、对方 / 描述 /
备注字段、`recordPrizeReturn`、`deduction(`、四列仍在、幂等修复 SQL。

反面锚点 SHALL 主动拦截：`CostRecoveryScreen`、`cost-recovery` 路由、
`DropdownMenu`、`insertNetIncomeWithCost`、写方法里的
`excludeFromStats = true`、`CostNet.balance`、旧边界
`require(incomeCents >= costCents)`、**写方法里的 `linkedRecordId`**。

**理由**：第 149 批的教训是「spec 写了复用现成组件，实现却用了下拉框」。
静态契约必须锁结构而非锁文案，且边界翻转时 MUST 把旧口径一并列入反面断言，
MUST NOT 把旧边界锁成永久规则。

**理由**：第 149 批的真实教训是「spec 写了复用现成组件，实现却用了下拉框」，
静态契约必须锁结构而非锁文案；边界翻转时旧口径要同时进反面断言。

#### Scenario: 下拉框回归被拦下

- **GIVEN** 有人把返款页账户选择器改回 `DropdownMenu`
- **WHEN** 跑 `check_prize_return.py`
- **THEN** 返回非 0 并指出「MUST NOT 出现 DropdownMenu 作为账户或分类选择器」

---

### Requirement: 版本单一真相升到 0.2.126

`app/build.gradle.kts` 的 `defaultVersionName` 与
`scripts/version_contract.py` 的 `EXPECTED_VERSION` SHALL 同步为 `0.2.126`，
其余 29 个脚本 MUST NOT 出现 `0.2.x` 字面量。
`check_archive_state.py` 白名单 SHALL 同时登记
`add-net-income-with-cost` 与 `add-prize-return-from-detail` 两个当期 change。

系统 SHALL 保证本地 `scripts/check_*.py` 全量零失败、push CI（静态检查 /
单测 / Debug / Release lintVital）全绿、release 全绿并产出
`v0.2.126` tag 与坚果云 `/my-apps/offline-ledger-releases/` 上传。

**理由**：版本号单一真相是第 139 批固化下来的口径，每批只改两处；
新 change 未登记白名单会让 `check_archive_state.py` 在推四件套当天就把 CI 染红。

#### Scenario: 发版前全绿

- **GIVEN** 实现提交推到 main
- **WHEN** push CI 与手动 release workflow 跑完
- **THEN** 两者 conclusion 均为 success，坚果云 step 未跳过

> 本批 `REMOVED Requirements` 不进主 spec（旧契约已失效）：check_cost_recovery.py 锁双录页结构（第 149 批）。


## 第 151 批归档合并：关于页四块分区（refine-about-page-sections）

> 原 delta 的 `ADDED Requirements` 已逐条合入本节，主 spec 自此描述当前行为。
> 归档目录：`openspec/changes/archive/2026-12-05-refine-about-page-sections/`。

### Requirement: 关于页静态契约随交互边界整体翻转

`check_about_and_launcher.py` 的关于页断言 SHALL 整体翻转：

- 正面锚点 MUST 含：`"版本说明"` / `"机制说明"` / `"案例"` / `"常见问题"` /
  `AboutDetailScreen(` / `AppFacts.resolve(` / `CASE_STUDIES` / `bodyLarge` /
  `.clickable(` / `BuildConfig.VERSION_NAME` /
  `composable("about-detail/{group}/{index}")` / `SettingsPageTopBar`
- 反面锚点 MUST 主动拦截：`ExpandableCard` / `"展开"` / `"收起"` /
  `"机制速查"`；`MECHANISMS` 里 MUST NOT 含「中奖返款怎么记」
  「余额调整怎么用」
- `CASE_STUDIES` 三条标题与关键数字（10,30,20 / 100,60,40 / 1,000.00）
  MUST 逐项断言

图标 / Manifest / `CATEGORY_PRIORITY` 单一真相 / 双 workflow 挂载 /
`gradle_matches()` 断言 SHALL 零改动。

**理由**：第 150 批的教训是「边界翻转时旧口径要同时进反面断言」，
否则「改了但没改干净」不会被 CI 拦下。

#### Scenario: 旧展开卡残留被拦下

- **GIVEN** 有人恢复 `ExpandableCard` 或「展开」按钮
- **WHEN** 跑 `check_about_and_launcher.py`
- **THEN** 返回非 0 并列出具体残留锚点

---

### Requirement: 单测覆盖四块解析与三条案例短行

`AppFactsTest` SHALL 把「余额调整怎么用」「中奖返款怎么记」两条断言
从 `MECHANISMS` 移到 `CASE_STUDIES`，并新增：
`resolve` 四个 group 各自可解析、未知 group 与越界 index 返回 null、
三条案例各 6~9 行且每行 ≤28 字、关键数字齐全。
`MECHANISMS.size == 11` / `CASE_STUDIES.size == 3` / `FAQS.size == 6`
SHALL 有显式断言。

`check_kotlin_strings.py` SHALL 保持零奇数引号（转义 `
` 口径不变）。
`check_archive_state.py` 当期白名单 SHALL 登记
`refine-about-page-sections`。

#### Scenario: 纯文案改动也要过全量脚本

- **GIVEN** `AppFacts` 新增 `CASE_STUDIES` 与 `resolve`
- **WHEN** 跑本地全量 `scripts/check_*.py`
- **THEN** 零失败，push CI 静态检查 / 单测 / Debug / Release lintVital 全绿

---

### Requirement: 版本单一真相升到 0.2.127 并出包

`app/build.gradle.kts` 的 `defaultVersionName` 与
`scripts/version_contract.py` 的 `EXPECTED_VERSION` SHALL 同步为 `0.2.127`，
其余脚本 MUST NOT 出现 `0.2.x` 字面量。
本批零改表（DB version 14），Release body SHALL 沿用
「可直接覆盖安装、装前仍建议先导出备份」，MUST NOT 写「必须卸载重装」。

系统 SHALL 保证 release workflow 产出 `v0.2.127` tag 与
坚果云 `/my-apps/offline-ledger-releases/` 上传且 step 未跳过。

#### Scenario: 发版产物可辨别新旧

- **GIVEN** 实现推到 main 并手动触发 release
- **WHEN** workflow 跑完
- **THEN** conclusion 为 success，附件名含 `v0.2.127`，坚果云 step 为 success

> 本批 `REMOVED Requirements` 不进主 spec（旧契约已失效）：check_about_and_launcher.py 锁三段式与 ExpandableCard（第 108 批）。


## 第 152 批归档合并：图标导入格式扩展（extend-icon-import-formats）

> 原 delta 的 `ADDED Requirements` 与 `MODIFIED Requirements` 已逐条合入本节，
> 主 spec 自此描述当前行为。归档目录：`openspec/changes/archive/2026-12-06-extend-icon-import-formats/`。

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

---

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


### 第 152 批真机修复（v0.2.129）

- 根因：无 alpha 路径 `src.setPixels` 基于 `copy(ARGB_8888, false)` 的不可变 bitmap，
  抛 `IllegalStateException: Bitmap is immutable`，表现为「除透明底 PNG 外全部导入失败」。
- 修复：`copy(ARGB_8888, true)`；系统英文异常统一包装成中文可读提示，
  并在账户编辑页失败时弹 Toast，MUST NOT 再出现「没有失败原因」。
- 使用者三张验证图均为 **JPEG 内容 / `.png` 后缀**，印证「按 magic bytes 而非扩展名识别」的必要性。


## 第 153 批归档合并：图标多账户复用（reuse-custom-icon-refs）

> 原 delta 的 `ADDED Requirements` 与 `MODIFIED Requirements` 已逐条合入本节，
> 主 spec 自此描述当前行为。归档目录：`openspec/changes/archive/2026-12-06-reuse-custom-icon-refs/`。

### Requirement: 删除判定为纯 JVM 且单测覆盖共享边界

系统 SHALL 新增 `core/icon/IconRefPolicy`（纯 JVM、零 Android 依赖），
提供 `isReferenced(ref, allIconRefs)` 与 `shouldDelete(ref, allIconRefs)`；
`AccountCustomIcons` 的 `deleteIfUnused` SHALL 只通过该策略判定，
MUST NOT 自行复制一份引用计数逻辑。

`IconRefPolicyTest` SHALL 覆盖：0 / 1 / 2 个引用、
`preset:` 前缀永不删、列表中含 `null`、含已归档账户的 ref 算引用。

**理由**：`AccountCustomIcons` 依赖 `Context` 跑不了 JVM 单测；
删文件是唯一会丢数据的路径，判定逻辑 MUST 可机器验证。

#### Scenario: 两个引用时拒绝删除

- **GIVEN** `allIconRefs = ["custom:u1", "custom:u1", null]`
- **WHEN** 调 `shouldDelete("custom:u1", allIconRefs)`
- **THEN** 返回 false
- **AND** 即使其中一个账户已归档，结果仍为 false

---

### Requirement: 静态契约随删除边界整体翻转

系统 SHALL 新增 `scripts/check_custom_icon_reuse.py` 并挂到
`build.yml` 与 `release.yml` 两段静态检查：

- 正面锁：`showLocal` / 「本机」按钮 / `localRefs` / `listRefs(context)` /
  网格内 `AccountIconBox(` / `showPreset = false` 互斥 / `localRefs + it` /
  `IconRefPolicy` / `shouldDelete` / `deleteIfUnused(context` /
  `dao.all().map { it.iconRef }` / `IconRefPolicyTest` / 三处调用点 /
  双 workflow 挂载
- 反面主动拦：调用点出现 `AccountCustomIcons.delete(context, it)` 或
  `AccountCustomIcons.delete(context, ref)`；`fun delete(` 非 `private`；
  新增 `icon_library` 表 / `CREATE TABLE` / DB version 变更；
  网格内 `verticalScroll`；改 `custom:` 前缀 / `.png` 输出 / 11 参数签名

`check_account_icon_import.py` 的三处旧 `AccountCustomIcons.delete` 正面断言
SHALL 整体翻转为 `deleteIfUnused`，并补「调用点 MUST NOT 残留裸 delete」反面断言；
`onDismiss` 禁止删文件的断言 SHALL 扩展到 `deleteIfUnused`。

`check_account_edit_form.py` / `check_icon_formats.py` 的既有断言
（`if (showPreset) {`、`iconRef, pendingDeleteRefs`、11 参数、透明底等）
SHALL 零改动。

**理由**：第 150 / 152 批教训 —— 边界翻转时旧口径要同时进反面断言，
否则「改了但没改干净」不会被 CI 拦下。

#### Scenario: 裸删除回归被拦下

- **GIVEN** 有人把某调用点改回 `AccountCustomIcons.delete(context, ref)`
- **WHEN** 跑 `check_custom_icon_reuse.py` 与 `check_account_icon_import.py`
- **THEN** 两者都返回非 0 并指出具体文件

---

### Requirement: 版本单一真相升到 0.2.130 并出包

`defaultVersionName` 与 `EXPECTED_VERSION` SHALL 同步为 `0.2.130`，
其余脚本 MUST NOT 出现 `0.2.x` 字面量。
本批零改表（DB version 14），Release body SHALL 沿用
「可直接覆盖安装、装前仍建议先导出备份」，MUST NOT 写「必须卸载重装」。

系统 SHALL 保证 release workflow 产出 `v0.2.130` tag 与
坚果云 `/my-apps/offline-ledger-releases/` 上传且 step 未跳过。

#### Scenario: 发版产物可辨别新旧

- **GIVEN** 实现推到 main 并手动触发 release
- **WHEN** workflow 跑完
- **THEN** conclusion 为 success，附件名含 `v0.2.130`，坚果云 step 为 success

## REMOVED Requirements

### Requirement: check_account_icon_import.py 锁无条件 delete（第 111 批）

移除原因：三处正面断言会把正确的 `deleteIfUnused` 实现判成回归。
改锁引用计数出口，旧字面串进反面断言。
归档本 change 时 MUST NOT 把这条误合并进主 spec。

#### Scenario: 旧断言不再误判正确实现

- **GIVEN** 三处调用点已全部改为 `deleteIfUnused`
- **WHEN** 跑 `check_account_icon_import.py`
- **THEN** PASS，MUST NOT 因「缺 `AccountCustomIcons.delete`」而失败
- **AND** 旧字面串出现在调用点时 MUST 判失败

---

---

## 第 154/155/156 批归档合并（截图 OCR 能力，主线封存）

> 本批完整 OCR 实现已存分支 `archive/screenshot-ocr-full`；
> 以下为 **main 封存后的现行契约**，不是完整 OCR 的现行行为。


### Requirement: 封存契约脚本整体翻转且双 workflow 挂载

`check_screenshot_ocr.py` SHALL 在双 workflow 挂载，正面锁
`OcrEngine` 接口 / `OcrImageInput` / `OcrSourcePolicy` 仅草稿护栏 /
`OcrEngineProvider` 唯一切换点 / `docs/OCR封存与启用.md`；
反面 MUST 主动拦 `onnxruntime-android`、`com.quickbirdstudios:opencv`、
`kotlinx-coroutines-android:1.9.0`、`abiFilters`、`pickFirsts`、
`app/src/main/java/com/paddle`、`PpOcrV6TinyEngine.kt`、
`OcrNativeLoader.kt` 与双 workflow 的模型下载 / native 诊断步骤。
`fetch_ocr_models.sh` 与 `check_ocr_native_libs.sh` SHALL 保留备用但不调用。
完整实现存分支 `archive/screenshot-ocr-full`；启用时加回依赖即恢复。
`defaultVersionName` 与 `version_contract.py` SHALL 同步为 `0.2.133`。

**理由**：第 150/152 批教训 —— 边界翻转时旧口径必须同时进反面断言，
否则「封存了但依赖还在」不会被 CI 拦下。

#### Scenario: 误带回运行库

- **GIVEN** 有人把 OCR 依赖加回 main 的 gradle
- **WHEN** 跑 `check_screenshot_ocr.py`
- **THEN** 返回非 0 并列出具体残留锚点


---

## 第 157/158/161 批归档合并

> 归档日期 2026-12-07。第 157 批（退款可指定时间 + 刷卡金返还案例）、
> 第 158 批（权益钱包优先抵扣 + 立减金案例，改表 14→15）、
> 第 161 批（分类占比卡收支切换，零改表）的 delta 已逐条合入本节，
> 主 spec 自此描述当前行为。完整提案 / 设计 / 任务 / 修订留痕见
> `openspec/changes/archive/2026-12-07-*`。同名 MODIFIED 已在上方整块替换；
> REMOVED「分类占比卡提供分类管理短跳转」已从 reporting-ui 删除。

### Requirement: 退款时间静态契约与案例断言

`check_settlement_time.py` SHALL 挂 `.github/workflows/build.yml` 与
`release.yml` 双 workflow，正面 MUST 锁：
`DetailViewModel.settle` 的 `atEpochMilli` 形参、
退款对话框内 `DateTimeRow`、调用点显式传 `settleTimestamp`、
`AppFacts.CASE_STUDIES` 第 4 条标题与关键数字、
`AppFactsTest` 案例数 4 与新断言、`check_about_and_launcher.py` 锚点。
反面 MUST 主动拦：调用点残留 `System.currentTimeMillis()`、
退款对话框内嵌套第二层 dialog、案例回到 `MECHANISMS`、
`recordSettlement` 签名被改、`AppDatabase.version` 被改。

`check_about_and_launcher.py` 案例锚点列表 SHALL 追加本批关键句；
`AppFactsTest` 的 `assertEquals(3, AppFacts.CASE_STUDIES.size)` SHALL 改 4，
`titles` 列表 SHALL 追加「刷卡金返还怎么记」。
`check_version_single_source.py` SHALL 保持「其它脚本零 `0.2.x` 字面量」。

**理由**：第 150/152 批教训 —— 边界翻转时旧口径要同时进反面断言，
否则「UI 加了时间但 ViewModel 仍写死」不会被 CI 拦下。

#### Scenario: 写死时间被拦下

- **GIVEN** 有人把调用点改回 `System.currentTimeMillis()`
- **WHEN** 跑 `check_settlement_time.py`
- **THEN** 返回非 0 并指出具体残留锚点

#### Scenario: 全量检查

- **GIVEN** 四件套与实现落地
- **WHEN** 跑本地全量 `scripts/check_*.py`
- **THEN** 零失败，push CI 静态检查 / 单测 / Debug / Release lintVital 全绿

---

### Requirement: 版本升 0.2.134 并出包

`app/build.gradle.kts` 的 `defaultVersionName` 与
`scripts/version_contract.py` 的 `EXPECTED_VERSION` SHALL 同步为 `0.2.134`，
其余脚本 MUST NOT 出现 `0.2.x` 字面量。本批零改表（DB version 14），
Release body SHALL 沿用「可直接覆盖安装、装前仍建议先导出备份」，
MUST NOT 写「必须卸载重装」。
release workflow SHALL 产出 `v0.2.134` tag 与坚果云上传且 step 未跳过；
实现推到 main 后 SHALL 按 commit sha 用 Trees API 逐文件比对远端 blob 一致。

**理由**：本批零改表、同签名，覆盖安装不应丢数据；时间字段进了流水表，
必须靠真机与逐文件比对确认「只加可选时间、不改既有行为」。

#### Scenario: 发版产物可辨别新旧

- **GIVEN** 实现推到 main 并手动触发 release
- **WHEN** workflow 跑完
- **THEN** conclusion 为 success，附件名含 `v0.2.134`，坚果云 step 为 success
- **AND** 远端逐文件 blob 与本地 commit 一致

---

### Requirement: 权益抵扣静态契约与改表闸门

`check_wallet_offset.py` SHALL 挂双 workflow，正面 MUST 锁：
`paymentGroupId` 在 Entity / Trash / BackupPayload / FullCsvCodec /
FullCsvPlanner 全链路、`AppDatabase.version = 15` 与
`Migrations.ALL` 保持空数组（实施期核查修正）、
`recordWalletOffset`、`AccountType.PREPAID`、预览三段文案、
详情页合成、案例第 5 条、`AppFactsTest` 案例数 5。
反面 MUST 主动拦：用 `linkedRecordId` / `costRecordId` 充当支付组、
`dropdown` / `DropdownMenu`、`min(...)` 缺失导致透支、
按实付记统计、修改 6 条收支聚合 SQL / `StatRules` / `SettlementNet` /
`CostNet`、漏登记 `WRITE_METHODS`、案例回到 `MECHANISMS`。

`check_version_single_source.py` SHALL 保持「其它脚本零 `0.2.x` 字面量」；
`check_archive_state.py` 当期白名单 SHALL 登记本 change。

**理由**：改表 + 新写方法 + 新 UI 的组合最容易「改了没改干净」，
尤其关联列漏进备份链路；沿用第 150/152/154 批的正反断言口径。

#### Scenario: 复用旧关联列被拦下

- **GIVEN** 有人把 `paymentGroupId` 换回 `linkedRecordId`
- **WHEN** 跑 `check_wallet_offset.py`
- **THEN** 返回非 0 并指出「一字段两义」

#### Scenario: 全量检查

- **GIVEN** 四件套与实现落地
- **WHEN** 跑本地全量 `scripts/check_*.py`
- **THEN** 零失败，push CI 静态检查 / 单测 / Debug / Release lintVital 全绿

---

### Requirement: 版本升 0.2.135 且 Release 写明改表

`defaultVersionName` 与 `version_contract.py` SHALL 同步为 `0.2.135`。
Release body SHALL 写明「本批改表（DB 14→15），装前 MUST 先导出加密备份；
覆盖安装开库失败时卸载重装再导入」，
MUST NOT 沿用「可直接覆盖安装」。
release workflow SHALL 产出 `v0.2.135` tag 与坚果云上传且 step 未跳过；
实现推到 main 后 SHALL 按 commit sha 用 Trees API 逐文件比对远端 blob 一致。

**理由**：稳定版前允许改表（`project.md`），但 MUST 把数据风险前置告知，
不能让使用者覆盖安装后开库失败才看到。

#### Scenario: 发版说明可辨别

- **GIVEN** release workflow 跑完
- **WHEN** 查看 Release body 与附件
- **THEN** 含改表与备份提示、附件名含 `v0.2.135`、坚果云 step 为 success
- **AND** 远端逐文件 blob 与本地 commit 一致

---

### Requirement: 收支维度静态契约整体翻转

`check_stats_merge.py` SHALL 把正面锚点从「分类占比卡保留分类管理 ›」
换成 `ShareDimension` 枚举、单枚「支出 ⇌」/「收入 ⇌」chip、
两套切片与两次 `ChartData.checkTotals`、设置页仍可进分类管理；
反面锚点 SHALL 主动拦：残留 `分类管理 ›`、`onOpenCategories` 参数、
`centerLabel = "净支出"` 硬编码、下钻 SQL 残留
`IN ('EXPENSE','INCOME')`、两枚并列 Tab / 蓝底 `StatsHeader` /
「分析 / 概览」双 Tab。
第 10 节主 spec 标题清单 SHALL 在归档轮同步移除
「分类占比卡提供分类管理短跳转」，MUST NOT 留下矛盾断言。

新增 `check_share_dimension.py` SHALL 挂
`.github/workflows/build.yml` 与 `release.yml` 双 workflow：
正面 MUST 锁 5 条收入侧 DAO（4 条收入分类聚合 + 1 条按收入分类的带成本聚合）的 `type = 'INCOME' AND excludeFromStats = 0`、
`shareDimension` 默认 EXPENSE、`ShareSlicePolicy` 纯 JVM 护栏、`incomeDisplay` 中心、
`amountColor = LedgerColors.IncomeGreen`、下钻 `typeFilter`；
反面 MUST 主动拦「收入切片复用支出查询」「收入侧按成本分类分组」「收入侧减 SETTLEMENT 抵扣」
「`typeFilter` 缺失」「改动既有 6 条收支聚合 SQL」。

`check_archive_state.py` 白名单 SHALL 登记
`add-share-income-expense-switch` 为第 161 批当期；
`check_version_single_source.py` SHALL 保持「其它脚本零 `0.2.x` 字面量」。

**理由**：第 150/152 批教训 —— 边界翻转时旧口径 MUST 同时进反面断言，
否则「chip 换了但收入数据仍是支出」不会被 CI 拦下；
本批还要防第 70 批被否决的蓝底双 Tab 借「参考一羽」回潮。

#### Scenario: 假切换被拦下

- **GIVEN** 有人把右上角改成「收入 ⇌」但环仍读 `state.netExpenseCents`
- **WHEN** 跑 `check_share_dimension.py`
- **THEN** 返回非 0，指出「收入维度未接 `incomeDisplay` / 收入切片」

#### Scenario: 旧入口残留被拦下

- **GIVEN** 有人把「分类管理 ›」留在标题行
- **WHEN** 跑 `check_stats_merge.py`
- **THEN** 返回非 0，指出残留短跳转与 `onOpenCategories`

---

### Requirement: 版本升 0.2.138 并出包

`app/build.gradle.kts` 的 `defaultVersionName` 与
`scripts/version_contract.py` 的 `EXPECTED_VERSION` SHALL 同步为 `0.2.138`，
其余脚本 MUST NOT 出现 `0.2.x` 字面量。本批零改表
（`AppDatabase.version = 15`、`Migrations.ALL` 保持空数组），
Release body SHALL 写「零改表、同签名、可直接覆盖安装」，
**并 SHALL 提醒**从 `v0.2.134`（DB 14）跳装会开库失败，
需先装 `v0.2.135`+ 或卸载重装再导入备份，
MUST NOT 让使用者误以为任何旧版本都能直接覆盖。

release workflow SHALL 产出 `v0.2.138` tag 与坚果云上传且 step 未跳过；
实现推到 main 后 SHALL 按 commit sha 用 Trees API 逐文件比对远端 blob 一致；
push CI 静态检查 / 单测 / Debug / Release lintVital 全绿。

**理由**：本批零改表、同签名，覆盖安装不应丢数据；但 DB 14→15 发生在
`v0.2.135`，跳版本安装的开库失败是真实已知限制，MUST 在 Release body 写明。

#### Scenario: 发版产物可辨别新旧

- **GIVEN** 实现推到 main 并手动触发 release
- **WHEN** workflow 跑完
- **THEN** conclusion 为 success，附件名含 `v0.2.138`，坚果云 step 为 success
- **AND** 远端逐文件 blob 与本地 commit 一致

#### Scenario: 全量静态检查

- **GIVEN** 四件套与实现落地
- **WHEN** 跑本地全量 `scripts/check_*.py`
- **THEN** 零失败，MUST NOT 因 `check_stats_merge.py` 旧锚点误报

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

### Requirement: 返红包静态契约与 DB 白名单整体翻转

`scripts/check_gift_rebate.py` SHALL 挂 `.github/workflows/build.yml`
与 `release.yml` 双 workflow。正面 MUST 锁：
`giftRecordId` 在 Entity / Trash / BackupPayload / Mapper /
FullCsvCodec / FullCsvPlanner 全链路、
`recordGiftRebate` 登记 `WRITE_METHODS`、
`costCents` 恒 null、`AppDatabase.version = 16`、
`Migrations.ALL` 保持空数组、入口名「返红包 / 赠送」、
四类关联反查、案例第 6 条、`AppFactsTest` 案例数 6、
纯 JVM 单测。
反面 MUST 主动拦：生成 SETTLEMENT、写 `costCents`、
复用 `linkedRecordId` / `costRecordId` / `paymentGroupId`、
`DropdownMenu`、修改 `SettlementNet` / `CostNet` /
6 条收支聚合 SQL / `StatRules`、案例回到 `MECHANISMS`、
残留 `version = 15`。

`design.md §8` 列出的 **12 个脚本** DB version 白名单 SHALL
整体翻转 15→16；其中 `check_screenshot_ocr.py` 与
`check_settlement_time.py` 的「未登记地升到 16」反面断言
SHALL 改为拦 `version = 17`。
`check_wallet_offset.py` 案例数断言 SHALL 5→6。
`check_archive_state.py` 当期白名单 SHALL 登记本 change。
`check_version_single_source.py` SHALL 保持
「其它脚本零 `0.2.x` 字面量」；`check_kotlin_strings.py`
SHALL 通过转义换行检查。

**理由**：改表 + 新写方法 + 新 UI + 案例的组合最容易「改了没改干净」；
沿用第 150/152/154/158/161 批的正反断言口径。
12 个脚本的 DB version 白名单是第 158 批改表时留下的，
不整体翻转会让 CI 在第一次推送就失败。

#### Scenario: 复用旧关联列被拦下

- **GIVEN** 有人把新关联写成 `costRecordId = originalId`
- **WHEN** 跑 `check_gift_rebate.py`
- **THEN** 返回非 0 并指出「一字段两义」

#### Scenario: 白名单漏改被拦下

- **GIVEN** 有人升了 `AppDatabase.version = 16` 但漏改某个白名单
- **WHEN** 跑本地全量 `scripts/check_*.py`
- **THEN** 至少一处返回非 0，MUST NOT 静默通过

#### Scenario: 全量检查

- **GIVEN** 四件套与实现落地
- **WHEN** 跑本地全量 `scripts/check_*.py`
- **THEN** 零失败，push CI 静态检查 / 单测 / Debug / Release lintVital 全绿

### Requirement: 版本升 0.2.139 且 Release 写明改表

`app/build.gradle.kts` 的 `defaultVersionName` 与
`scripts/version_contract.py` 的 `EXPECTED_VERSION` SHALL 同步为 `0.2.139`，
其余脚本 MUST NOT 出现 `0.2.x` 字面量。
Release body SHALL 写明「本批改表（DB 15→16），装前 MUST 先导出加密备份；
覆盖安装开库失败时卸载重装再导入」，
MUST NOT 沿用「可直接覆盖安装」；
从 `v0.2.134`（DB 14）跳装同样失败的提醒 SHALL 保留。
release workflow SHALL 产出 `v0.2.139` tag 与坚果云上传且 step 未跳过；
实现推到 main 后 SHALL 按 commit sha 用 Trees API 逐文件比对远端 blob 一致。

**理由**：稳定版前允许改表（`project.md`），但 MUST 把数据风险前置告知，
不能让使用者覆盖安装后开库失败才看到；
第 158 批已因实施期核查把「可直接覆盖安装」订正为卸载重装。

#### Scenario: 发版说明可辨别

- **GIVEN** release workflow 跑完
- **WHEN** 查看 Release body 与附件
- **THEN** 含改表与备份提示、附件名含 `v0.2.139`、坚果云 step 为 success
- **AND** 远端逐文件 blob 与本地 commit 一致

### Requirement: 编辑保留关联的静态契约与 v0.2.140 发版

`scripts/check_editor_preserves_links.py` SHALL 挂
`.github/workflows/build.yml` 与 `release.yml` 双 workflow。
正面 MUST 锁：`EditorEntityMerge.applyEditable`、`existing.copy(`、
`recordDao.byId(editingId)`、8 列关联名、纯 JVM `EditorEntityMergeTest`
存在、版本 `0.2.140`、DB version 保持 16。
反面 MUST 主动拦：编辑分支残留 `val entity = RecordEntity(`、
`EditorState` 出现 8 列关联字段、`updateRecord` 被改成按列 patch、
CSV 表头删掉三个 RowKey。

实施时 SHALL 逐个复核 `check_record_source.py` /
`check_extra_amount.py` / `check_installment.py` /
`check_prize_return.py` / `check_text_intake.py` /
`check_virtual_books.py` 六个读 ViewModel 的既有锚点（清单见 `design.md §12.5`），
全量 `scripts/check_*.py` SHALL 零失败。

`defaultVersionName` 与 `scripts/version_contract.py` SHALL 同步为 `0.2.140`；
`AppDatabase.version` SHALL 保持 16、`Migrations.ALL` 零改动。
Release body SHALL 写「零改表、从 `v0.2.139` 可直接覆盖安装」与
「从 `v0.2.134`（DB 14）跳装仍会开库失败」提醒，
MUST NOT 写成「改表 / 卸载重装」。
第 163 批 delta 的「版本升 `0.2.139`」SHALL 作为首版留痕保留，
归档合并时两条按批次留痕，现行版本以 `version_contract.py` 单一真相为准。

**理由**：编辑态丢关联是「改了没改干净」的回归，沿用第 150/152/154/158/161
批正反断言口径；六个既有脚本都锁了 ViewModel 的构造体锚点，
不逐个复核会在第一次推送就误报。

#### Scenario: 反面锚点命中

- **GIVEN** 有人把编辑分支改回全新 `RecordEntity(...)`
- **WHEN** 跑 `check_editor_preserves_links.py`
- **THEN** 返回非 0 并指出「编辑分支全新构造会抹掉关联列」

#### Scenario: 全链路发版

- **GIVEN** 修订落地
- **WHEN** 跑本地全量静态检查并推送
- **THEN** 零失败，push CI 静态 / 单测 / Debug / lintVital 全绿，
      release 出 `v0.2.140` tag 且坚果云上传 step 未跳过

---

## 第 165 批归档合并

> 归档日期 2026-12-07。第 165 批（`v0.2.141`，零改表 DB 16）
> 「全仓模态 `ModalBottomSheet` MUST 跳过半屏态」delta 已合入本节，
> 主 spec 自此描述当前行为。完整提案 / 设计 / 任务 / 实施期两处勘误见
> `openspec/changes/archive/2026-12-07-align-drill-sheet-skip-partially-expanded/`。
> 真机 7 项按使用者「验证了，没发现问题」做**组级确认**回填
> （同第 140/150/151/157-158-161/163-164 批口径，非逐条点验）。
> 同名 MODIFIED「分类流水页内底部 sheet 按明细行渲染」已在原位**整块替换**。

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

## 第 166 批归档合并

> 归档日期 2026-12-07。第 166 批（`v0.2.142`，零改表 DB 16）
> 「跨入口先查看再编辑」delta 已合入本节，主 spec 自此描述当前行为。
> 完整提案 / 设计 / 任务 / `design §9` 实施期勘误见
> `openspec/changes/archive/2026-12-07-open-record-detail-from-stats/`。
> **真机如实登记**：使用者已从统计页分类流水点进「交易详情」（顶层
> `RecordDetailHost` 通路成立），但随即发现返回直接回统计页、不回分类列表，
> 由此开启第 167 批。其余项**未逐条点验，也未做组级确认**，
> 同 165 批的「验证了没发现问题」口径不同，MUST NOT 包装成已验证。

### Requirement: 跨入口详情页静态契约整体翻转并锁死直接编辑

`check_stats_merge.py` / `check_installment.py` /
`check_virtual_books.py` 三处既有锚点 SHALL 按行为变更整体翻转：

- `check_stats_merge.py` 正面由
  `onEditRecord = { rid -> openEditor(rid) }` 改为
  `onOpenRecord = { rid -> openRecordDetail(rid) }`，
  并**反面主动拦**旧整句与 `StatsScreen` / `DrillDownDialog` 里残留的
  `onEditRecord`
- `check_installment.py` / `check_virtual_books.py` 的
  `"onEditRecord"` 正面锚点 SHALL 改为 `"onOpenRecord"`
- 第 125 批 `_req_body()` 对两条 `category-stats` Requirement
  「含第 125 批字样」的断言 SHALL 放宽为「含第 125 批或第 166 批」，
  MODIFIED delta MUST 保留「第 125 批原口径（历史留痕）」字样

新增 `scripts/check_record_detail_entry.py` SHALL 挂
`.github/workflows/build.yml` 与 `release.yml` 双 workflow
（缩进 10 空格，沿用第 163/165 批 YAML 缩进教训）。
正面 SHALL 锁：`LedgerApp.kt` 含 `detailRecordId` /
`openRecordDetail(` / `RecordDetailHost(` / 顶层 `if (detailRecordId != null)`；
`ui/detail/RecordDetailHost.kt` 含 `vm.rowById(` / `relatedStack` /
`RecordDetailPage(` / 三个动作回调 / `BackHandler`；
`RecordDetailPage.kt` 仍含 `Icons.Filled.Lock` 与「交易详情」；
四处入口参数均为 `onOpenRecord`；`AppDatabase.version` 仍 16、
`Migrations.ALL` 空；版本 `0.2.142` 由 `version_contract.py` 单一真相校验，
新脚本 MUST NOT 写当前版本号字面量。

反面 SHALL 主动拦：任一入口残留 `onEditRecord = { rid -> openEditor(rid) }`；
`DetailScreen.kt` 残留 `actionRow` 那一大块状态；
出现 `navigate("detail")` 作为打开单条的落点；
出现第二份 `RecordDetailPage(` 宿主或新做只读 `Dialog`；
`RecordDetailPage.kt` 被改动（锁图标 / 交易详情标题 / 三个入口消失）。

本地全量 `scripts/check_*.py` SHALL 零失败；
`defaultVersionName` 与 `scripts/version_contract.py` SHALL 同步 `0.2.142`；
push CI 静态 / 单测 / Debug / lintVital 与 release 静态 / 单测 / R8 /
整理产物 / 签名核对 / 建 tag / **坚果云上传** SHALL 全 success；
Release body SHALL 写「零改表、从 `v0.2.141` 可直接覆盖安装」，
MUST NOT 写成「改表 / 卸载重装」。

**理由**：第 125 批的正面断言会把「先查看」判成回归，
只加新脚本不改旧断言第一次推送就会假红；
沿用第 150/152/154/158/161/163/164/165 批
「正反锚点 + 改了没改干净」口径，把旧口径也进反面。

#### Scenario: 旧写路径回归被拦

- **GIVEN** 有人把统计页分流改回 `onEditRecord = { rid -> openEditor(rid) }`
- **WHEN** 跑 `check_record_detail_entry.py` 与 `check_stats_merge.py`
- **THEN** 两者返回非 0 并指出「统计页残留直接打开编辑器」

#### Scenario: 全链路发版

- **GIVEN** 改动落地
- **WHEN** 跑本地全量静态检查并推送
- **THEN** 零失败，push CI 四步全绿，
      release 出 `v0.2.142` tag 且坚果云上传 step 未跳过
- **AND** 按最终 commit sha 用 Trees API 逐文件比对远端 blob 一致

## 第 167 批归档合并

> 归档日期 2026-12-07。第 167 批（`v0.2.143` 分类流水独立页 / `v0.2.144`
> 写操作后刷新 / `v0.2.145` 未分类扇区可点开，三次均零改表 DB 16）
> 的 ADDED / MODIFIED / REMOVED delta 已合入本节，主 spec 自此描述当前行为。
> 完整提案 / 设计 / 任务 / 类型链整翻勘误见
> `openspec/changes/archive/2026-12-07-stats-category-drill-as-page/`。
> 真机清单按使用者「验证了，没发现问题」做**组级确认**回填
> （同第 140/150/151/157-158-161/163-164/165/166 批口径，非逐条点验）；
> 第 166 批另 8 项、第 167 批原 8 项留白，未包装成逐条点验。
> 第 165 批「全仓模态弹层跳过半屏」通用契约在本批**收窄适用范围**：
> 统计页分类下钻已改独立导航页，当前唯一模态调用点为账户选择器；
> `check_modal_sheet_dismiss.py` 数量断言由 `>= 2` 放宽为 `>= 1`，
> 遍历式逐个断言结构保留。
> 本批含 `v0.2.145` 架构口径修正：未分类 MUST 走
> 「边界归一化 + 显式三态」，MUST NOT 把 Room 隐式兜底的 0 升格成常量。

### Requirement: 分类流水独立页静态契约整体翻转并发版

`check_stats_merge.py` §5 / §9b SHALL 按行为变更整体翻转：
正面由 `ModalBottomSheet` / `StatsDrillSheet` /
`state.drillCategoryId != null` + `StatsDrillSheet(state` 改为
`StatsDrillScreen(` / `composable("stats-category-drill")` /
`vm = statsVm` / `onOpenDrill`；反面 SHALL 主动拦统计下钻残留
`ModalBottomSheet` / `StatsDrillSheet(` / `rememberModalBottomSheetState`、
点行回调里出现 `closeDrill()`、`StatsScreen.kt` 残留 `viewModel(` 或
sheet 挂载块。`_req_body()` 对两条 `category-stats` Requirement 的
「第 125 批」断言 SHALL 放宽为「第 125 / 166 / 167 批」任一
（归档轮 MODIFIED 整块替换后仍含历史字样）。

`check_modal_sheet_dismiss.py` 的 `total_calls >= 2` / `call_files >= 2`
SHALL 放宽为 `>= 1`，提示文案改为「账户选择器 1 个调用点」；
通用 Requirement 标题与遍历式逐个断言结构 SHALL 保留；
SHALL 新增反面「统计下钻文件残留 `ModalBottomSheet`」。
`check_record_detail_entry.py` 的 `sheet` 读取路径 SHALL 由
`DrillDownDialog.kt` 改为 `StatsDrillScreen.kt`，四处入口断言标签同步改名。
`check_record_layout.py` / `check_share_dimension.py` SHALL 零改动
（账户选择器与第 161 批 VM 状态未动）。

新增 `scripts/check_stats_drill_page.py` SHALL 挂
`.github/workflows/build.yml` 与 `release.yml` 双 workflow
（缩进 10 空格，沿用第 163 / 165 / 166 批 YAML 缩进教训）。
正面 SHALL 锁：`LedgerApp.kt` 含
`val statsVm: StatsViewModel = viewModel(` /
`composable("stats-category-drill")` / `vm = statsVm` / `onOpenDrill = {`，
且 `MAIN_ROUTES` 不含该路由；`StatsDrillScreen.kt` 含 `BackHandler` /
`vm.closeDrill()` / `onOpenRecord(id)` / `rememberLazyListState` /
`DrillRecordRow` / `statusBarsPadding`；`StatsScreen.kt` 含
`vm: StatsViewModel` / `onOpenDrill` / `vm.openSliceRows`；
`AppDatabase.version` 仍 16、`Migrations.ALL` 空；
版本 `0.2.143` 由 `version_contract.py` 单一真相校验，
新脚本 MUST NOT 写当前版本号字面量。

反面 SHALL 主动拦：`DrillDownDialog.kt` 文件仍存在；
统计下钻残留 `ModalBottomSheet` / `StatsDrillSheet(`；
点行回调里出现 `closeDrill()`；
`StatsScreen.kt` 残留 `viewModel(` 或 `state.drillCategoryId != null` 挂载；
出现 `navigate("detail")` 作为分类流水的落点；
`DetailViewModel.filterBy` 注入；独立页内部自建 `StatsViewModel`。

本地全量 `scripts/check_*.py` SHALL 零失败；
`defaultVersionName` 与 `scripts/version_contract.py` SHALL 同步 `0.2.143`；
push CI 静态 / 单测 / Debug / lintVital 与 release 静态 / 单测 / R8 /
整理产物 / 签名核对 / 建 tag / **坚果云上传** SHALL 全 success；
Release body SHALL 写「零改表、从 `v0.2.142` 可直接覆盖安装」，
MUST NOT 写成「改表 / 卸载重装」；
包体与 SHA256 SHALL 回填 `tasks.md` / `project.md` / 真机清单。

**理由**：第 125 / 165 / 166 批的正面断言会把「独立页」判成回归，
只加新脚本不改旧断言第一次推送就会假红；沿用
第 150/152/154/158/161/163/164/165/166 批「正反锚点 + 改了没改干净」口径。

#### Scenario: 旧弹层口径回归被拦

- **GIVEN** 有人把统计下钻改回 `ModalBottomSheet` 或点行加回 `closeDrill()`
- **WHEN** 跑 `check_stats_drill_page.py` 与 `check_stats_merge.py`
- **THEN** 两者返回非 0 并指出具体文件与残留锚点

#### Scenario: 全链路发版

- **GIVEN** 改动落地
- **WHEN** 跑本地全量静态检查并推送
- **THEN** 零失败，push CI 四步全绿（含 Kotlin 真编译），
      release 出 `v0.2.143` tag 且坚果云上传 step 未跳过
- **AND** 按最终 commit sha 用 Trees API 逐文件比对远端 blob 一致

---

---

### Requirement: 未分类下钻的静态契约 MUST 锁「无哨兵」而非锁 0 常量

新增 `scripts/check_uncategorized_drill.py` SHALL 挂
`.github/workflows/build.yml` 与 `release.yml` 双 workflow（缩进 10 空格）。
正面 SHALL 锁：`core/CategoryRef.kt` 的 `object CategoryRef` /
`fun fromRowId(id: Long): Long?` 唯一存在；`ui/stats/DrillTarget.kt`
的 `sealed interface` 三分支；`StatsViewModel` 的
`val drillTarget: DrillTarget = DrillTarget.None` /
`fun openSliceRows(categoryId: Long?` / `.toCategorySums()` /
`.toCategorySumMap()` / `Map<Long?, Long>` / 穷尽 `when` 三分支 /
`if (_state.value.drillTarget != target) return`；
`ChartData.netSlices` 的 `settlements: Map<Long?, Long>` 与 `settlements[s.id]`；
`RecordDao` 两条下钻 SQL 的 `IS NULL` 分支与可空形参；
`StatsScreen` 的 `vm.openSliceRows(sl.id, isRoot, sl.name)`；
`StatsDrillScreen` 的 `?: "未分类"`；`DonutChart` 的 `if (cid != null)`；
`AppDatabase.version` 保持 16；版本由 `version_contract.py` 单一真相校验。

反面 SHALL 主动拦（**必须先剥 Kotlin 注释**，沿用第 155/167 批教训）：
任一统计文件残留 `drillCategoryId`；`UNCATEGORIZED_ID` / `ID = 0L` /
`ChartSlice(0L` / `key(it) ?: 0L` / `key ?: 0L` 等 0 哨兵；
`ShareSlicePolicy` 残留 `?: 0L`；`val id = sl.id ?: return`；
`?: "转账"`；下钻 SQL 残留 `AND r.categoryId = :categoryId AND` 旧等值单分支。
契约 MUST NOT 写死任何「未分类 = 0」常量，MUST NOT 把 0 升格成正式语义。

`check_share_dimension.py` 的 `setShareDimension` 锚点 SHALL 由
`drillCategoryId = null` 翻成 `drillTarget = DrillTarget.None`；
`check_stats_drill_page.py` 的 `if (_state.value.drillCategoryId != cid) return`
SHALL 翻成 `if (_state.value.drillTarget != target) return`。
本批 MUST NOT 改 `check_stat_rules.py` 锁的 6 条收支聚合 SQL，
MUST NOT 改表（DB 16），`defaultVersionName` 与 `version_contract.py` SHALL 同步 `0.2.145`。

**理由**：把框架隐式行为固化成 `0` 常量等于把技术债写进契约；
静态契约的职责是**禁止**哨兵扩散，而不是替哨兵背书。
只加新脚本不翻旧正面断言会在第一次推送假红（第 125/165/166 批同型）。

#### Scenario: 哨兵写法回归被拦

- **GIVEN** 有人把 `drillTarget` 改回 `drillCategoryId: Long?`，
      或在 `ShareSlicePolicy` 写回 `key ?: 0L`
- **WHEN** 跑 `check_uncategorized_drill.py`
- **THEN** 返回非 0 并指出具体文件与残留锚点

#### Scenario: 全链路发版

- **GIVEN** 改动落地
- **WHEN** 跑本地全量 `scripts/check_*.py` 并推送
- **THEN** 零失败，push CI 静态 / 单测 / Debug / lintVital 与
      release 静态 / 单测 / R8 / 建 tag `v0.2.145` / 坚果云上传全 success
- **AND** 按最终 commit sha 用 Trees API 逐文件比对远端 blob 一致

---

---

## 第 169 批归档合并（账户期初余额起算日，DB 16→17）

### Requirement: 期初余额起算日静态契约与 DB 白名单整体翻转

新增 `scripts/check_initial_balance_date.py` SHALL 挂
`build.yml` 与 `release.yml` 双 workflow：

- **正面**：`initialBalanceDate: Int?` 在 Entity / `LedgerAccount` / `BackupPayload` /
  `FullCsvCodec` / `FullCsvPlanner` / `LedgerMappers` 两处 / Repository 签名 /
  表单 / 详情页全链路；`version = 17`；`Migrations.ALL` 仍空；旧 CSV 缺列读 `null`
- **反面**：`Long?` / `Instant` / `TimePickerDialog` / 非空默认值 / 注册 Migration /
  改 `LedgerEngine.computeBalances` / 起算日进统计 SQL / 复用 `lastReconciledAt` /
  旧 CSV 缺列抛异常 / 残留 `version = 16`

**实测 27 个脚本 DB 白名单 SHALL 整体翻转**（比第 163 批 12 个多，
因 164–167 批新增守护脚本）：

- **A 类 18 个**范围集合加 `17`：`check_account_detail_ia` /
  `check_auto_snapshot_schedule` / `check_balance_adjustment` /
  `check_billing_cutoff` / `check_billing_cycle`（含 `EXPECTED_VERSION`） /
  `check_billing_timeline` / `check_complete_backup_payload` /
  `check_custom_icon_reuse` / `check_extra_amount` / `check_filter_chips` /
  `check_firefly_mapping` / `check_installment` / `check_prize_return` /
  `check_record_layout` / `check_record_tags` / `check_settings_tag_ia` /
  `check_stats_merge` / `check_virtual_books`
- **B 类 7 个**正面锁 `version = 16` → 放行 17：
  `check_editor_preserves_links` / `check_modal_sheet_dismiss` /
  `check_record_detail_entry` / `check_stats_drill_page` /
  `check_uncategorized_drill` / `check_wallet_offset` / `check_gift_rebate`
  （后者另有反面「残留 version = 15」→ 改拦 16）
- **C 类 2 个**反面拦 `version = 17` → 改拦 18：
  `check_screenshot_ocr` / `check_settlement_time`

`check_category_entry_refine.py` / `check_docs_consistency.py` /
`check_preset_category_sync.py` 的 `version != 7` 是**分类清单版本**，
MUST NOT 被误改。`check_version_single_source.py` 保持
「其它脚本零 `0.2.x` 字面量」。

**理由**：改表批次最常见的假红就是漏翻一个历史 DB 白名单；
第 163 批列过 12 个，之后四批又新增守护，实施前 MUST 按实测清单逐个过。

#### Scenario: 漏翻一个脚本即假红

- **GIVEN** 只改了 `AppDatabase.version = 17`，某脚本仍只放行到 16
- **WHEN** 跑全量 `check_*.py`
- **THEN** 该脚本返回非 0 且指出文件名，MUST NOT 靠放宽断言蒙混过关

---

### Requirement: 期初余额起算日独立改表发版

本批 SHALL 升 `versionName = 0.2.147`，**独立出包**，
MUST NOT 与第 168 批 `v0.2.146` 合并发版。
Release body SHALL 写明「装前 MUST 导出加密备份、**卸载重装再导入**，
覆盖安装会开库失败；从 `v0.2.134`（DB 14）跳装同样失败」，
MUST NOT 沿用「可直接覆盖安装」（第 163 批已踩过一次）。

**理由**：5 条反馈里 4 条零改表可顺滑覆盖，唯独本条要动 Entity 与备份格式；
拆包让零改表批次先解真机痛点，改表批次单独承担卸载重装代价。

#### Scenario: 发版顺序

- **GIVEN** 第 168 批 `v0.2.146` 已出包并回填
- **WHEN** 触发第 169 批 release
- **THEN** 产出 `v0.2.147` 且 tag / 坚果云上传成功
- **AND** Release body 含卸载重装提醒，不含「可直接覆盖安装」

---

## 第 182 批归档合并（UI 分组打磨静态契约，第 182 批）

### Requirement: UI 分组打磨静态契约与活跃白名单（第 182 批）

`check_settings_group_dividers.py` 与 `check_filter_sheet_grid.py` MUST 挂
`.github/workflows/build.yml` 与 `release.yml`，缩进 MUST 遵循 10 空格口径。

- 前者 MUST 断言 `ListDivider` 含 `strong` 分级且默认形态常量不变、
  `SettingGroupCard` 含 `boundary` 参数且 `boundary = true` 恰 3 处、
  设置一级仍无 `SectionTitle`、7 张卡与全部 route 仍在；
  MUST NOT 允许 `SettingGroupCard` 内残留逐卡 `Box(height(1.dp))`。
- 后者 MUST 断言 `FilterRowShell` 与 `heightIn(min = 40.dp)` 存在、
  时间模式说明位于时间快捷段块内、双 workflow 已挂载，
  且 `PickRow("标签"` / `TagFilterSheet(` / `activeCount` / `timePreset(` 等
  条件语义锚点仍在；MUST NOT 允许 `OutlinedTextField` / `DecorationBox` /
  `contentPadding` 命名参数 / 行组件内 `ThinLine()` / 固定 `height(` 残留。
- `scripts/check_archive_state.py` 的 `CURRENT_ACTIVE` MUST 登记
  `polish-settings-grouping-and-filter-sheet` 为「第 182 批当期（数据与备份页分组线 +
  筛选面板统一行壳，零改表）」；受 `SettingGroupCard` 签名或 `CompactField` 实现影响的
  既有静态脚本 MUST 同批按注释锚点适配，MUST NOT 放宽既有断言。
- `app/build.gradle.kts` 的 `defaultVersionName` 与 `scripts/version_contract.py`
  MUST 同为 `0.2.161`；活文档 MUST 补 §7.173、
  `docs/真机验收待确认清单.md` MUST 追加第 182 批待验项并留 `[ ]`、
  `openspec/project.md` MUST 补第 182 批段落与发版留痕。
- 本批 MUST 零改表（DB 仍 17）、零新增 Gradle 依赖 / 权限 / `INTERNET`，
  可直接覆盖安装；`check_*.py` 全量 MUST 零失败。

理由：两项都是呈现层改动，编译与纯 JVM 单测都发现不了「线又变回等权」「输入框又带边框」，
只能靠结构断言防回归；按 §7.76 坑 6 以被约束模块分两个脚本，不把断言寄存在不相干脚本里。

#### Scenario: 退回逐卡等权线即 CI 失败
- **GIVEN** 有人把 `SettingGroupCard` 改回每张卡尾部画 `Box(height(1.dp))`
- **WHEN** push 触发编译与校验
- **THEN** `check_settings_group_dividers.py` 失败，构建不通过

#### Scenario: 输入框又带外框即 CI 失败
- **GIVEN** 有人把 `CompactField` 改回 `OutlinedTextField` 或给行组件补回 `ThinLine()`
- **WHEN** push 触发编译与校验
- **THEN** `check_filter_sheet_grid.py` 失败，构建不通过

#### Scenario: 当期活跃白名单与版本一致
- **GIVEN** 本 change 四件套已推远端且 `defaultVersionName` 升到 `0.2.161`
- **WHEN** 跑 `check_archive_state.py` 与 `check_version_single_source.py`
- **THEN** 活跃白名单含「第 182 批当期」，版本两处一致且静态检查全绿

---

## 第 183 批归档合并（关键词与呈现层静态契约，第 183 批）

### Requirement: 关键词与呈现层静态契约及活跃白名单（第 183 批）

`check_filter_keyword_and_help.py` 与 `check_transfer_pair_row.py` MUST 挂
`.github/workflows/build.yml` 与 `release.yml`，缩进 MUST 遵循 10 空格口径。

- 前者 MUST 断言 `FilterSheet.kt` 代码行无时间模式说明文案、
  `AppFacts.MECHANISMS`「明细时间模式」条目含四枚快捷段语义与「时间模式独立于其它筛选条件」、
  第 182 批活跃 delta 含翻转留痕段、`check_filter_sheet_grid.py` 已由「锁文案」翻转为「锁面板无说明」；
  MUST 断言 `keywordQuery` 在 `RecordFilter.activeCount` / `applyFilter` / `clearField` /
  `buildFilterChips` / 面板回填五处齐全，`FilterField.KEYWORD`、`FilterValues.keywordQuery`、
  `RecordPagingSource` 传参在，`pagedFiltered` 仍只一条签名且含三字段 OR LIKE 与 `COALESCE`；
  MUST NOT 允许 `FTS` / 第二 SQL 出口 / 前端 filter 已加载页 / 关键词联想列表残留。
- 后者 MUST 断言 `RecordListRowCard` 转账态双账户拼接（` → `、`type == RecordType.TRANSFER`、
  两侧均 `accountLabel(`）、其它类型回退链与 `showDate` 前缀不变；
  MUST NOT 允许旧单账户写法 `val account = accountLabel(row.fromAccountName` 残留；
  并断言 `RecordListRow` 字段与 `pagedFiltered` 投影未被改动。
- `check_filter_sheet_grid.py` 与 `check_record_list_pages.py` MUST 同批按本批结论翻转各自的
  说明 / 账户锚点，**MUST NOT 放宽既有断言**（§7.119 / §7.120）。
- `scripts/check_archive_state.py` 的 `CURRENT_ACTIVE` MUST 登记
  `polish-filter-help-keyword-transfer-row` 为「第 183 批当期（时间说明归关于页 +
  跨字段关键词 + 转账行双账户，零改表）」；
  `app/build.gradle.kts` 的 `defaultVersionName` 与 `scripts/version_contract.py`
  MUST 同为 `0.2.162`。
- 活文档 MUST 补 §7.174；`docs/真机验收待确认清单.md` MUST 追加第 183 批待验项并留 `[ ]`；
  `openspec/project.md` MUST 补第 183 批段落与发版留痕；
  `RecordFilter` 纯 JVM 单测 MUST 覆盖关键词计数 / 独立清除 / 清空筛选零回归。
- 本批 MUST 零改表（DB 仍 17）、零新增 Gradle 依赖 / 权限 / `INTERNET`，
  可直接覆盖安装；`check_*.py` 全量 MUST 零失败。

理由：三项都是呈现层与只读查询参数改动，编译与纯 JVM 单测都发现不了
「说明又回到面板」「关键词漏改一处」「转账行又只剩转出账户」，只能靠结构断言防回归；
按 §7.76 坑 6 以被约束模块分两个脚本，不把断言寄存在不相干脚本里。
活跃 delta 翻转后的静态断言也 MUST 同批翻转，否则 CI 假红（第 137 批教训）。

#### Scenario: 说明回到面板即 CI 失败
- **GIVEN** 有人把 `when(timePresetKey)` 说明小字加回筛选面板
- **WHEN** push 触发编译与校验
- **THEN** `check_filter_keyword_and_help.py` 与翻转后的 `check_filter_sheet_grid.py` 失败，构建不通过

#### Scenario: 关键词漏改一处即 CI 失败
- **GIVEN** 有人加了 `keywordQuery` 字段却漏了 `clearField(KEYWORD)` 或 chips
- **WHEN** push 触发编译与校验
- **THEN** 静态检查指出缺失文件，且纯 JVM 单测的红项与之一致

#### Scenario: 转账行退回单账户即 CI 失败
- **GIVEN** 有人把 `RecordListRowCard` 账户取值改回 `from ?: to`
- **WHEN** push 触发编译与校验
- **THEN** `check_transfer_pair_row.py` 与翻转后的 `check_record_list_pages.py` 失败，构建不通过

#### Scenario: 当期活跃白名单与版本一致
- **GIVEN** 本 change 四件套已推远端且 `defaultVersionName` 升到 `0.2.162`
- **WHEN** 跑 `check_archive_state.py` 与 `check_version_single_source.py`
- **THEN** 活跃白名单含「第 183 批当期」，版本两处一致且静态检查全绿

---

## 第 184 批归档合并（账户行布局与共享组合静态契约，第 184 批）

### Requirement: 账户行布局与共享组合静态契约及活跃白名单（第 184 批）

`check_transfer_pair_row.py` MUST 由「只读 `RecordListRowCard`」翻转为
「同时读 `RecordListRowCard.kt` / `RecordRowCard.kt` / `core/AccountLabel.kt`」，
并 MUST 继续挂 `.github/workflows/build.yml` 与 `release.yml`。

- 正面 MUST 断言：两组件都调用 `accountPairLabel(`；时间行与账户行分离
  （`maxLines = 2` + `TextOverflow.Ellipsis`）；`MonthRange.dateLabel` 仍在公共出口；
  `secondary` 组成、`TagChips`、方向箭头、金额列 `width(92.dp)`、
  `heightIn(min = 60.dp)` 保持；`RecordListRow` 与 `pagedFiltered` 投影零改动；
  第 183 批活跃 delta 与主 spec 含「口径翻转留痕（第 184 批）」；
  活文档 §7.174 表格已翻转；`AccountPairLabelTest` 存在且 ≥5 个 `@Test`。
- 反面 MUST NOT 允许：`timeLabel + " · " + account`、
  `val account = accountLabel(row.fromAccountName` 在任一组件残留；分类并进时间行
  （`timeLabel + " · " + category` 类写法）；` → -` 伪账户；
  `DetailScreen.kt` 移除 `RecordRowCard(row = row`（借本批做 §9 二期迁移）；
  双 workflow 缺挂载或版本不一致。
- `check_record_list_pages.py` MUST 同步翻转第 183 批加的两个正面锚点
  （删 `" → "` / `type == RecordType.TRANSFER`，换锁两组件都调 `accountPairLabel(`），
  `:96` 的「明细 Tab 本批 MUST 零改动」断言 MUST 保留不动；
  两个脚本 **MUST NOT 放宽既有断言**，且 MUST NOT 为此新增第三个脚本
  （同一模块不重复寄放断言，§7.76 坑 6）。
- `scripts/check_archive_state.py` 的 `CURRENT_ACTIVE` MUST 登记
  `polish-transfer-pair-row-detail-and-layout` 为「第 184 批当期（转账行双账户补齐
  明细 Tab + 账户独占一行，零改表）」，并保留第 183 批条目（仍活跃未归档）；
  `app/build.gradle.kts` 的 `defaultVersionName` 与 `scripts/version_contract.py`
  MUST 同为 `0.2.163`。
- 活文档 MUST 补 §7.175；`docs/真机验收待确认清单.md` MUST 追加第 184 批待验项并留 `[ ]`；
  `openspec/project.md` MUST 补第 184 批段落与发版留痕。
- 本批 MUST 零改表（DB 仍 17）、零新增 Gradle 依赖 / 权限 / `INTERNET`、
  零改 DAO 投影与 Paging，可直接覆盖安装；`check_*.py` 全量 MUST 零失败。

理由：第 183 批的静态脚本只锁了 `RecordListRowCard`，是「明细 Tab 没改」没被 CI 拦住
的直接原因；纯 JVM 单测验证不了 Compose 行结构，只能靠结构断言。按 §7.119 / §7.120，
活跃 delta 翻转后的静态断言 MUST 同批翻转，否则 CI 假红。
按 §7.76 坑 6 不把断言寄存在不相干脚本，也不为「每批加一个脚本」制造腐化。

#### Scenario: 只改一处即 CI 失败
- **GIVEN** 有人把账户组合逻辑改回 `RecordListRowCard` 内联、漏了 `RecordRowCard`
- **WHEN** push 触发编译与校验
- **THEN** `check_transfer_pair_row.py` 与翻转后的 `check_record_list_pages.py` 失败，构建不通过

#### Scenario: 账户并回时间行即 CI 失败
- **GIVEN** 有人把时间行改回 `timeLabel + " · " + account` 或把分类并进时间行
- **WHEN** push 触发编译与校验
- **THEN** 静态检查指出具体组件与写法，构建不通过

#### Scenario: 借本批做二期迁移即 CI 失败
- **GIVEN** 有人把明细 Tab 迁到 `RecordListRowCard`
- **WHEN** push 触发编译与校验
- **THEN** `check_record_list_pages.py` 的明细 Tab 零改动断言与
  `check_transfer_pair_row.py` 的反面锁同时失败

#### Scenario: 当期活跃白名单与版本一致
- **GIVEN** 本 change 四件套已推远端且 `defaultVersionName` 升到 `0.2.163`
- **WHEN** 跑 `check_archive_state.py` 与 `check_version_single_source.py`
- **THEN** 活跃白名单含「第 184 批当期」且仍含第 183 批，版本两处一致、静态检查全绿

---

## 第 199 批归档合并（投资分析层，DB 21→22）

### Requirement: 分析层静态契约与当期活跃白名单同批同步
系统 SHALL 新增 `scripts/check_investment_analysis.py` 并挂 `build.yml` / `release.yml` 静态检查步；
正面 SHALL 锁两表名、`AppDatabase` 的 `entities` 登记与 `version = 22`、三口径年化与
「同名同公式」锚点、双线对账与双条件阈值、`markAt`、零写库断言、
`BackupSchema.CURRENT = 16`、`FullCsvCodec.VERSION = 3`、旧包缺段兼容；
反面 SHALL 锁分析表写 `records` / `trash` / `BalanceAdjustment`、调用
`rebuildAllBalances` / `rebuildInvestmentPrincipals`、收益或年化落库列、
引 `INTERNET` / 行情源 / 自动市值重估、`RecordType` / `AccountType` 加值、TWR、
第二套统计 SQL、修改挂起 change 的「不新增表」边界。
`scripts/check_archive_state.py` 的 `CURRENT_ACTIVE` SHALL 同批加入
`"add-investment-analysis": "第 199 批当期"`；四件套与该白名单 MUST 同批推送，
MUST NOT 出现中间态假红。

#### Scenario: 同批推送
- **GIVEN** 本 change 四件套与白名单改动在同一批
- **WHEN** 触发「编译与校验」
- **THEN** 静态检查全 PASS，无「活跃目录未登记」类假红

#### Scenario: 反面锁拦截
- **GIVEN** 假设实现里误把验证差额写进 `BalanceAdjustment`
- **WHEN** 跑 `check_investment_analysis.py`
- **THEN** 检查 MUST 失败并给出明确条目，CI 不静默通过

**理由**：第 182 批踩过「白名单未登记导致中间态假红」；静态契约是本项目把红线落成可执行检查的手段。

---

### Requirement: 分析表写方法与 WRITE_METHODS 登记
分析表自身的写方法（如 `saveKnotPoint` / `deleteKnotPoint` / `saveSecurityAnalysis` /
`deleteSecurityAnalysis`）SHALL 登记进 `scripts/check_transaction_annotations.py` 的 `WRITE_METHODS`，
各自 `suspend fun` 且 `db.withTransaction` 包裹；事务内 MUST 只写两张独立分析表，
MUST NOT 触碰 `records` / `trash` / `accounts` / `balance_adjustments` 等主账本表。

#### Scenario: 事务登记
- **GIVEN** 新增的分析表写方法
- **WHEN** 跑 `check_transaction_annotations.py`
- **THEN** 四个方法均在 `WRITE_METHODS` 内且通过 `db.withTransaction` 检查

#### Scenario: 事务边界
- **GIVEN** 保存一个打结点
- **WHEN** 事务结束
- **THEN** 仅 `investment_knot_points` 增一行，主账本任何表零写入

**理由**：事务包裹 ≠ 写主账本；登记写方法是既有静态契约要求，同时由零写库反面锁互为双保险。

---

### Requirement: DB 22 版本契约与稳定版前装包口径
`AppDatabase.version` SHALL 为 **22**，`Migrations.ALL` 仍 `emptyArray()`，
`DatabaseModule` MUST NOT 注册 Migration、MUST NOT 用 `fallbackToDestructiveMigration`；
`version_contract.EXPECTED_VERSION` 与 `app/build.gradle.kts` 的 `defaultVersionName`
SHALL 同为 `0.2.178`（第 199 批）。
Release body SHALL 写明「覆盖安装开库失败、MUST 卸载重装、装前导出加密备份 + 全量 CSV 包各一份」。

#### Scenario: 版本契约
- **GIVEN** 升版改动
- **WHEN** 跑 `check_version_single_source.py` 与 `check_investment_analysis.py`
- **THEN** gradle 与本模块版本号一致、DB 22 成立，其它脚本无 `0.2.x` 字面量残留

#### Scenario: 装包口径
- **GIVEN** v0.2.178 发版
- **WHEN** 查看 Release body
- **THEN** 含卸载重装与导出步骤说明，口径与 `project.md`「稳定版前条件性暂缓」一致

**理由**：稳定版前 `project.md` 明写不得因「要写 Migration / 旧备份读不了」否决数据结构调整；
但仍要把重装与导出风险显式告知使用者。

---

### Requirement: 零回归守护与真机留白
`StatRules.SQL_STAT_RELEVANT`、`RecordDao.aggregateAccountDeltas`、`LedgerEngine.deltasFrom`、
既有 12 条收支聚合 SQL / 6 条 SETTLEMENT 聚合 SQL、`InvestmentPool` 成本池、
`record_link_groups` / `record_link_members` 关联层与 `INVESTMENT_LOT` 组卡
SHALL 全部零改动；CI 全绿 MUST NOT 替代真机观感与性能验证，
真机未验项 SHALL 由 `docs/真机验收待确认清单.md` 第 199 批继承且 MUST NOT 提前勾选。
交付前 SHALL 给出可点开的真实 commit sha 与 run id，并按该 commit sha 逐文件比对 blob sha。

#### Scenario: 零回归
- **GIVEN** 本 change 实现完成
- **WHEN** 对照 `HEAD` 检查上述文件
- **THEN** 逐文件无 diff，既有纯 JVM 单测全部通过

#### Scenario: 真机留白
- **GIVEN** CI 全绿、出包完成
- **WHEN** 查看第 199 批真机验收清单
- **THEN** 打结点手感 / 三口径并列观感 / 归因清单 / 卸载重装恢复等项仍为 `[ ]`，未被提前勾选

**理由**：本项目发生过「没做说做了」「没查当通过」三次状态事故；CI 全绿只是编译与静态契约通过，
不等于真机可用。
