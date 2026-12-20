# 设计：设置页结果对话框（零改 ViewModel 写入点）

## 1. 核心思路：UI 层派生，不碰真相源

`SettingsState.message` / `SettingsState.error` 是既有单一真相源，20+ 个出口都用
`_state.update { st -> st.copy(message = ..., error = ...) }` 写入（§7.11 已统一原子写回）。
本批 **MUST NOT 改字段名、MUST NOT 逐个改写入点**。

改为在 `SettingsPages.kt` 里派生一个纯 UI 结果态：

```
SettingsResult(kind, title, summary, details)
  ← 由 state.message / state.error 单向派生；error 按 "\n" 拆成 details 全量保留
  ← 只活在 composition（remember / mutableStateOf），不进 ViewModel、不进备份、不落盘
```

`LaunchedEffect(state.message, state.error)` 监听变化：非空且 `!state.busy` 时构造结果并弹窗。
所有出口**自动**获得同一反馈形态，无需改一处写入点。

> 为什么用 `LaunchedEffect` 是安全的：§7.71 禁的是「把写 Room 的 suspend 流程放进
> LaunchedEffect」，本 effect **只读两个字符串、只改一个 Boolean**，不碰任何 DAO /
> Repository / 事务。静态契约 MUST 断言该 effect 块内零写库调用。

## 2. 三层呈现

| 层 | 形态 | 约束 |
|---|---|---|
| 结果对话框 | `AlertDialog`；标题成功「操作完成」/ 失败「账本未改动」；正文 `summary`；`details` 用 `LazyColumn(heightIn(max = 200.dp))` | 复用现有预览弹窗同款限高滚动（399–560 行已有 `heightIn(max=160/200.dp)` 先例），零新依赖 |
| 页内最近结果 | 单行 `Text` + `maxLines=1` 省略，可点重开对话框；成功中性色 / 失败 `ExpenseRed` | 放在原 310–319 行位置，**MUST NOT** 再把长清单塞进滚动列 |
| 既有页尾红字 | 移除 | 这是「塞进去」的直接根因 |

- 错误清单 MUST NOT 截断：`details` 全量，`LazyColumn` 限高滚动看全。
- 对话框 `onDismissRequest` / 「知道了」只置 `showResult=false`，**MUST NOT 清 message/error**
  （否则「最近结果」会消失），MUST NOT 调任何写方法。
- `dismiss` 由同一个 `onDismiss` 处理（活文档 §7.35 弹窗 dismiss 口径）。
- 重复弹防护：key 是字符串本身；`busy` 期间各出口会先清空 `message`/`error`，
  结果赋值后字符串由 "" → 非空，只触发一次；再加 `!state.busy` 守卫。
- 与既有预览弹窗互不冲突：`state.boc` / `state.bocTransfer` 等预览在写库前，
  那时 `message`/`error` 为空，不会同时弹两个 AlertDialog。

## 3. 关键数字来源（不动写入点也能齐全）

- 中行导入成功：`confirmBocImport` 现有文案已含「写入 N 条、跳过 N 条、新期初 B₀、
  新起算日、终值逐分不变」→ 直接作 `summary`。
- 中行解析失败：`"中行流水文件有问题，账本未改动：\n" + errors.joinToString("\n")`
  → 首行作 `summary`，其余作 `details`，14 行也能滚着看全。
- 「已全部导入过」：走 `message` 成功态，同一出口，不再静默。
- 配对完成、FF3、CSV、备份、自检、币种统一：各自现有文案原样呈现，口径自动一致。

## 4. 静态契约与版本

- 新增 `scripts/check_import_result_feedback.py`，正面锁「结果对话框 / 单行摘要 /
  `LaunchedEffect` / `maxLines=1` / `heightIn` / 双 workflow 挂载」，反面锁
  「结果态块内出现 `repository.` / `Dao.` / `withTransaction` / `DataRefreshBus`」、
  「页尾残留长错误 Text」、「清零 message/error 的 dismiss」。
- 挂 `.github/workflows/build.yml` 与 `release.yml`。
- 两处既有脚本随本批边界适配（MUST 同批改，否则 CI 假红）：
  `check_archive_state.py` 的 `CURRENT_ACTIVE` 登记本 change 为第 176 批当期；
  `check_settings_tag_ia.py` 的 `bkp_main` 截断锚点由已消失的
  `if (state.message.isNotBlank())` 改为优先取「第 176 批：长结果改走统一对话框」
  注释行、找不到才回退旧锚点 —— 旧写法在锚点消失后 `find` 返回 -1，
  会把后面「统一币种」弹窗的裸 `Button(` 误判成数据页大按钮。
- 版本号 `0.2.150 → 0.2.155`，`scripts/version_contract.py` 同步。
- 零改表、零新增依赖、零 `INTERNET`，可直接覆盖安装。

## 5. 考虑过的其他方案

| 方案 | 结论 | 原因 |
|---|---|---|
| ① 统一结果对话框 + 一行最近结果（**采用**） | ✅ | 窗口层天然置顶第一屏可见（§7.71）、长错误限高滚动不丢信息、零改写入点、全出口一致 |
| ② 只给中行导入加 Toast | ❌ 否决 | 一页两套口径，其余出口原样坏；且 Toast 无写库权限问题但 B₀ 一闪而过 |
| ③ Snackbar + SnackbarHostState | ❌ 否决 | 要改页面根布局与 Scaffold；长错误放不下；§7.24 的 Snackbar 是**配合整页结果态**用的，不是替代 |
| ④ 成功后自动 `scrollState.animateScrollTo(max)` | ❌ 否决 | 丢失阅读位置；仍不是「第一屏可见」；错误越长越糟 |
| ⑤ 页顶固定结果卡片 | ❌ 否决 | 与「设置主菜单按功能分组」既有层级冲突，常驻占位；错误清单仍要限高 |
| ⑥ 改 `message/error` 为结构化 `result` 字段 | ❌ 否决 | 牵动 20+ 写入点，违反单一出口；本批是展示层收口，不是状态机重写 |
| ⑦ 错误只留前 3 行 +「更多」 | ❌ 否决 | 丢排查信息；上一轮 14 行错误正是定位丢行根因的依据 |
| ⑧ 通知栏 / 日志兜底 | ❌ 否决 | 需 `POST_NOTIFICATIONS`（永久不做清单）；结果态不该落盘 |
| ⑨ 全 App 统一反馈 | ❌ 否决 | 牵动资产/明细/统计，超出本次反馈范围，回归面炸开 |
| ⑩ 并入 `add-boc-statement-import` | ❌ 否决 | 那是中行导入规格，本批跨 FF3/CSV/备份/自检/配对；且它真机项留白，混进去拖慢收口 |
| ⑪ 弹窗内展示原始异常堆栈 | ❌ 否决 | §7.154「失败原因别直接吐系统异常」，中文可读提示 + `cause` 即可 |

## 6. 真机边界（CI 全绿不得替代）

弹窗观感、14 行错误滚动手感、单行摘要省略后可读性、深浅色、`showCsvHelp` 展开时
弹窗与页面滚动不打架、`busy` 后只弹一次、SAF 返回后弹窗不丢 —— 全部列入
`docs/真机验收待确认清单.md`，留 `[ ]`。
