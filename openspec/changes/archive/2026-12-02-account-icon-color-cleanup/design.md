# 设计决策（第 111 批）

## 1. 颜色不是丢了，是生成阶段被覆写

`AccountIconBox` 两条分支都写 `tint = Color.Unspecified`，渲染层没有差异。
差异在 `import` 第 ③ 步的 `gp[i] = argb(a, GLYPH_R, GLYPH_G, GLYPH_B)`。
所以 1A 只改**文件生成**：删 GLYPH 常量、删覆写循环，改为
`if (alpha == 0) gp[i] = 0`（清掉透明像素的 RGB 脏值即可），
其余 bbox 裁方 / 128×128 白圆底 / 56% 内缩全部不动。

预制 PNG 实测彩色像素 5000–9000 个 / 128×128，四角约 4000 个全透明像素。
两条路径现在输出同构文件，观感一致。

## 2. 白圆底检测为什么用两个条件

单看「近白像素多」会误伤：透明底、图形较小但 logo 本身是白色的图，
近白占比也可能高。单看「bbox 大」也会误伤：透明底但图形铺满画布的图。

取 `coverage = bboxSide² / (w*h) >= 0.80` **且**
`whiteRatio = nearWhite / opaque >= 0.40` 同时满足才拒。
预制白圆底 PNG 实测 coverage ≈ 0.92、whiteRatio ≈ 0.6–0.8 → 命中拒绝；
透明底纯 logo 一般 coverage < 0.8 → 通过。

`require(transparent > 0)` 仍保留在最前：四角也白的完全不透明方图
走原有「请使用透明底 PNG」提示，不混进新判定。

**明确不做自动抠白**：零依赖下把「接近白的像素转透明」会连带把
白色 logo 主体一起抠掉，比拒绝更糟。2A 选的是「明确拒绝 + 可读提示」。

## 3. 删除必须与保存同事务语义

编辑表单是**草稿态**：`iconRef` 只是 state，点保存才 `onConfirm` 落库。
若「移除本机图标」当场 `delete()`，用户按返回取消 →
数据库里 `iconRef` 仍是 `custom:<uuid>`，文件已删 → 图标空白。

做法：`pendingDeleteRefs: List<String>` 作为 `onConfirm` 第 10 参数传出；
调用方在 `assetsVm.editAccount(...)` **返回 null（成功）之后**才遍历
`AccountCustomIcons.delete(context, ref)`。取消走 `onDismiss` 不删，
保存失败也不删。导入新图 / 点自动 / 点预置同样只收集旧 ref。

删账户路径另补一处：`AccountDetailScreen` 删除确认成功后
`acc.iconRef?.let { delete(...) }`（ViewModel 不带 Context，不为了
一个文件操作把 `ViewModel` 改成 `AndroidViewModel`）。

## 4. 集中管理页：被引用 MUST NOT 直接删

`listRefs()` 列 `filesDir/account-icons/*.png`；引用关系用现成的
`AccountDao.all()` 在内存里筛 `iconRef == ref`，**零新增 DAO 查询**。
被使用的行只显示「被 N 个账户使用」并给文字指引，不给删除按钮；
未使用的行给「删除」，顶部给「清理全部未使用」。

预制 26 个是 APK 内置资源，不在此列、不需要清理，页面顶部写明。

## 5. 层级张力（不假装同类）

见 proposal「层级判断」。落「记账配置」第六项，不动设置一级 6 张卡，
不改 `ledger` route，只在 `RecordConfigSettingsScreen` 加一张卡 +
NavHost 加 `composable("account-icons")`。迁移成本一处调用点。

## 6. 规格单一真相

`AppFacts.MECHANISMS` 的「自定义账户图标规格」由「统一染成中性深灰」
改为「保留原色 / 别自带白圆底 / 可在记账配置 → 账户图标里清理」。
关于页 `MECHANISMS.forEach` 自动带出；静态脚本断言旧「染灰」字面串
MUST 清除，避免又一处口径腐化。

## 7. 规格修订

`check_account_edit_form.py` 第 109 批锁了「onConfirm 9 参数签名零改动」，
本批扩为 10 参数。脚本改为断言 `iconRef, pendingDeleteRefs` 与
`List<String>) -> Unit` 在位、旧 9 参数字面串已清除，并补修订注记——
不直接删断言，历史约束仍可查。
