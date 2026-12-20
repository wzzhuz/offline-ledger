#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 176 批：设置页操作结果反馈收口的静态契约。

守四条：
1. 所有出口共用一个结果对话框，长错误限高可滚动、MUST NOT 截断
2. 页内只留一行「最近结果」摘要，MUST NOT 回到「塞进可滚动列末尾」
3. 结果派生的 LaunchedEffect 块内零写库调用（§7.71 写事务不进 effect）
4. 关闭 / 重开只隐藏窗口，MUST NOT 清 message / error、MUST NOT 触发写库
"""
import pathlib
import re
import sys

from version_contract import gradle_matches

BASE = pathlib.Path(__file__).resolve().parents[1]
PAGES = BASE / "app/src/main/java/com/zwz/offlineledger/ui/settings/SettingsPages.kt"
VM = BASE / "app/src/main/java/com/zwz/offlineledger/ui/settings/SettingsViewModel.kt"
WF = BASE / ".github/workflows"


def effect_block(text, keys="LaunchedEffect(state.busy, state.message, state.error)"):
    """取 LaunchedEffect 块正文（简单大括号配对），用于「块内零写库」断言。"""
    i = text.find(keys)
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
    pages = PAGES.read_text(encoding="utf-8")
    vm = VM.read_text(encoding="utf-8")

    # ---- 1. 正面：统一结果对话框 ----
    for k in ["private data class SettingsResult(", "settingsResultOf(",
              "private fun SettingsResultDialog(", "onDismissRequest = onDismiss",
              'title = if (error.isBlank()) "操作完成" else "账本未改动"',
              "heightIn(max = 200.dp)", "items(result.details)",
              "confirmButton = { TextButton(onClick = onDismiss)"]:
        if k not in pages:
            e.append("结果对话框缺结构锚点：" + k)

    # ---- 2. 正面：单行摘要 + 结果态派生 ----
    for k in ["LaunchedEffect(state.busy, state.message, state.error)",
              "settingsResultOf(state.message, state.error)",
              "!state.busy", '"最近结果："', "maxLines = 1",
              "onDismiss = { showResult = false }",
              "vm.consumeFeedback()"]:
        if k not in pages:
            e.append("结果反馈缺锚点：" + k)
    # 第 177 批：结果 MUST 是「一次性事件」，消费即清，否则连续导入不弹
    vm_keys = ["fun consumeFeedback()",
               '_state.update { st -> st.copy(message = "", error = "") }']
    for k in vm_keys:
        if k not in vm:
            e.append("ViewModel 缺一次性事件消费出口：" + k)
    if "LaunchedEffect(state.message, state.error)" in pages:
        e.append("结果态 MUST NOT 退回只以字符串为 key（相同文案不弹 / 退出重进重放）")

    # ---- 3. 反面：页尾长 Text 不再出现 ----
    for bad in ["Text(text = state.message", "text = state.error,",
                "if (state.error.isNotBlank())"]:
        if bad in pages:
            e.append("结果与错误 MUST NOT 再塞进可滚动列：" + bad)

    # ---- 4. 反面：结果态块内零写库 ----
    block = effect_block(pages)
    if block is None:
        e.append("找不到结果派生的 LaunchedEffect")
    else:
        for bad in ["repository.", "Dao.", "withTransaction", "DataRefreshBus",
                    "viewModelScope", "launch("]:
            if bad in block:
                e.append("结果态块内出现写库 / 协程调用：" + bad)
        for good in ["settingsResultOf(", "showResult = true", "vm.consumeFeedback()"]:
            if good not in block:
                e.append("结果态块内缺只读派生 / 一次性消费：" + good)

    # ---- 5. 反面：dismiss 不清状态、状态字段名与写入点不变 ----
    if re.search(r"onDismiss\s*=\s*\{[^}]*(message|error)\s*=", pages):
        e.append("关闭结果对话框 MUST NOT 清 message / error")
    for k in ["message = \"中行流水导入完成", "message = \"内部转账配对完成",
              "error = \"中行流水文件有问题"]:
        if k not in vm:
            e.append("ViewModel 写入点被改名：" + k)

    # ---- 6. 双 workflow 挂载 + 版本单一真相 ----
    for wf in ["build.yml", "release.yml"]:
        lines = (WF / wf).read_text(encoding="utf-8").splitlines()
        hit = [l for l in lines if "check_import_result_feedback.py" in l]
        if not hit:
            e.append("workflow 未挂 check_import_result_feedback.py：" + wf)
        else:
            # 挂载行 MUST 与相邻的 check_*.py 行同缩进，缩进掉了会整份 YAML 解析失败
            idx = lines.index(hit[0])
            near = [l for l in lines[max(0, idx - 3):idx + 3]
                    if "python3 scripts/check_" in l and "check_import_result_feedback" not in l]
            indents = {len(l) - len(l.lstrip()) for l in near}
            if len(hit[0]) - len(hit[0].lstrip()) not in indents:
                e.append("挂载行缩进与相邻静态脚本不一致，YAML 会解析失败：" + wf)
    if not gradle_matches():
        e.append("gradle 与 version_contract 版本号不一致")

    if e:
        print("check_import_result_feedback: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_import_result_feedback: PASS（统一结果对话框 / 单行摘要 / "
          "结果态零写库 / 双 workflow 挂载）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
