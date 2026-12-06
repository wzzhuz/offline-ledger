#!/usr/bin/env bash
# 第 154 批：CI 构建期下载 PP-OCRv6 tiny 官方 ONNX 权重与配置。
# 模型不进 git（.gitignore 已排除），只在 build / release workflow 里下载，
# 下载后逐个 sha256sum -c 校验；运行时 App 不下载任何模型。
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
DEST="$ROOT/app/src/main/assets/models"
mkdir -p "$DEST/det" "$DEST/rec"

DET_COMMIT=2ba1506c0380b8f0b03dd142459aac66d4421f6c
REC_COMMIT=2612ab37152ae0a677521bae4e1e3d4fb4cf7c30
BASE_DET="https://huggingface.co/PaddlePaddle/PP-OCRv6_tiny_det_onnx/resolve/$DET_COMMIT"
BASE_REC="https://huggingface.co/PaddlePaddle/PP-OCRv6_tiny_rec_onnx/resolve/$REC_COMMIT"

fetch() {
  curl -fsSL --retry 3 --retry-delay 2 --max-time 180 "$1" -o "$2"
}
fetch "$BASE_DET/inference.onnx" "$DEST/det/inference.onnx"
fetch "$BASE_DET/inference.yml"  "$DEST/det/inference.yml"
fetch "$BASE_REC/inference.onnx" "$DEST/rec/inference.onnx"
fetch "$BASE_REC/inference.yml"  "$DEST/rec/inference.yml"

cd "$DEST"
sha256sum -c <<'SUMS'
193bab7a04fca699a6c82e6abb5b81bdb28177f0abd4062552b04908dafb19f8  det/inference.onnx
3ac018be6f97499a08faa3bbdeb33640968d9307f6736d152902747a9f259593  det/inference.yml
9ef676d6ed3c88256a2d92c640c44f25b0c40947e111b14b8be8f594091563e6  rec/inference.onnx
66170210bad538e83fff3c4a3867e547d6bf20b50d64b20347c4b913f3034ea1  rec/inference.yml
SUMS
echo "PP-OCRv6 tiny 模型已下载并逐文件校验通过（运行时不下载）"
