#!/usr/bin/env bash
# 第 155 批：构建期诊断 APK 里的 OCR native 库。
# 目的：把「真机上 System.loadLibrary 失败」的定位前移到 CI。
# 输出用 ::warning:: 注解，保证即使 job blob 日志取不到也能从
# check-run annotations 读到 NEEDED / LOAD 对齐 / libc++_shared 是否打包。
set -euo pipefail
APK="${1:-app/build/outputs/apk/release/app-release.apk}"
[ -f "$APK" ] || { echo "::error::找不到 APK：$APK"; exit 1; }
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
unzip -q -o "$APK" 'lib/arm64-v8a/*' -d "$TMP" || true
DIR="$TMP/lib/arm64-v8a"
echo "=== APK 内 arm64-v8a native 库 ==="
ls -lh "$DIR" 2>/dev/null || true

if [ ! -f "$DIR/libopencv_java4.so" ]; then
  echo "::error::APK 缺 lib/arm64-v8a/libopencv_java4.so，真机必然加载失败"
  exit 1
fi

NEEDED="$(readelf -d "$DIR/libopencv_java4.so" 2>/dev/null | grep NEEDED | tr '\n' ' ' || true)"
# -lW = wide 单行格式，Align 列在同一行；不加 -W 时 Align 落在第二行，
# grep LOAD 会漏掉，第 155 批首次诊断就漏了这一列。
LOAD="$(readelf -lW "$DIR/libopencv_java4.so" 2>/dev/null | grep LOAD | tr '\n' ' ' || true)"
ALIGN="$(readelf -lW "$DIR/libopencv_java4.so" 2>/dev/null | grep LOAD | awk '{print $NF}' | sort -u | tr '\n' ',' || true)"
CXX="$(if [ -f "$DIR/libc++_shared.so" ]; then echo present; else echo MISSING; fi)"
ZIPMODE="$(unzip -lv "$APK" 2>/dev/null | grep 'lib/arm64-v8a/' | awk '{print $1, $2, $4}' | tr '\n' ' ' || true)"
echo "::warning::OCR_NATIVE_NEEDED=$NEEDED"
echo "::warning::OCR_NATIVE_LOAD=$LOAD"
echo "::warning::OCR_NATIVE_ALIGN=$ALIGN"
echo "::warning::OCR_NATIVE_CXX_SHARED=$CXX"
echo "::warning::OCR_NATIVE_ZIPMODE=$ZIPMODE"
echo "=== NEEDED ==="; echo "$NEEDED"
echo "=== LOAD 段（含 Align，16KB 页对齐判据）==="; echo "$LOAD"
echo "=== Align 唯一值 ==="; echo "$ALIGN"
echo "=== APK 内 so 存储方式（Stored=未压缩 / Defl=压缩）==="; echo "$ZIPMODE"
if [ -n "$ALIGN" ] && ! echo "$ALIGN" | grep -q '0x4000'; then
  echo "::warning::OCR_NATIVE_16KB_RISK=LOAD Align 非 0x4000，16KB 页设备上可能加载失败；真机若仍报原因请把原文发回"
fi

if [ "$CXX" = "MISSING" ] && echo "$NEEDED" | grep -q 'libc++_shared.so'; then
  echo "::error::libopencv_java4.so 依赖 libc++_shared.so 但 APK 未打包， MUST 补齐"
  exit 1
fi
echo "OCR native 库构建期校验通过"
