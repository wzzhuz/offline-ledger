#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 179 批：中行连续导入多年份 MUST 用当前库的账户状态。

真实故障：ViewModel 的 accounts 只在 init 里 loadAccounts() 拉一次；
confirmBocImport 只发 DataRefreshBus.notifyChanged()，设置页自己没订阅。
导入第 N 年后账户 initialBalanceCents / initialBalanceDate 已前移，
接着导第 N−1 年时 buildBocPlan 仍用旧快照算 b0 = B_stale − Δ，
第三道起点自检必拒（真机数值：180219.53 vs 83718.19，差 96501.34 恰为
上一批净变动）。退出设置页重进 → ViewModel 重建 → loadAccounts() → 才导得进去。

守三条：
1. readBocPlan / buildBocPlan MUST 从 accountDao.all() 读，MUST NOT 用 _state.value.accounts
2. confirmBocImport 成功分支 MUST 在同一次 update 里刷新 accounts
3. 起点自检、单事务、B₀ 公式 MUST 保持不动
"""
import pathlib
import sys

from version_contract import gradle_matches

BASE = pathlib.Path(__file__).resolve().parents[1]
VM = BASE / "app/src/main/java/com/zwz/offlineledger/ui/settings/SettingsViewModel.kt"
REPO = BASE / "app/src/main/java/com/zwz/offlineledger/data/repository/LedgerRepository.kt"
WF = BASE / ".github/workflows"


def code_only(text):
    """只取真实代码行：注释里提到旧写法不该被当成回归。"""
    return "\n".join(
        l for l in text.splitlines()
        if not l.lstrip().startswith(("//", "*", "/*"))
    )


def method_body(text, name):
    i = text.find("fun " + name + "(")
    if i < 0:
        return None
    j = text.find("{", i)
    depth, k = 0, j
    while k < len(text):
        if text[k] == "{":
            depth += 1
        elif text[k] == "}":
            depth -= 1
            if depth == 0:
                return text[j + 1:k]
        k += 1
    return None


def main():
    e = []
    vm = VM.read_text(encoding="utf-8")
    repo = REPO.read_text(encoding="utf-8")

    for name in ["readBocPlan", "buildBocPlan"]:
        body = method_body(vm, name)
        if body is None:
            e.append("缺方法：" + name)
            continue
        if "accountDao.all()" not in body:
            e.append(name + " MUST 从 accountDao.all() 读当前账户状态")
        if "_state.value.accounts" in code_only(body):
            e.append(name + " MUST NOT 用 _state.value.accounts 快照")

    confirm = method_body(vm, "confirmBocImport")
    if confirm is None:
        e.append("缺 confirmBocImport")
    else:
        for k in ["accountDao.all()", "accounts = freshAccounts",
                  "DataRefreshBus.notifyChanged()", "boc = null"]:
            if k not in confirm:
                e.append("confirmBocImport 缺账户刷新锚点：" + k)

    # 起点自检与写入事务不动
    plan = method_body(vm, "buildBocPlan") or ""
    for k in ["newInitialBalanceCents", "起点校验不通过",
              "bocDuplicateCount"]:
        if k not in plan:
            e.append("buildBocPlan 自检锚点被改动：" + k)
    imp = method_body(repo, "importBocStatement") or ""
    for k in ["updateInitialBalance", "rebuildAllBalancesInternal()",
              "countByImportSourceAnywhere"]:
        if k not in imp:
            e.append("importBocStatement 事务锚点被改动：" + k)

    for wf in ["build.yml", "release.yml"]:
        if "check_boc_accounts_refresh.py" not in (WF / wf).read_text(encoding="utf-8"):
            e.append("workflow 未挂 check_boc_accounts_refresh.py：" + wf)
    if not gradle_matches():
        e.append("gradle 与 version_contract 版本号不一致")

    if e:
        print("check_boc_accounts_refresh: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_boc_accounts_refresh: PASS（预览读 DAO / 成功后刷新快照 / "
          "自检与事务口径不动）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
