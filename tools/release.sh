#!/usr/bin/env bash
# 腕盘发布脚本：构建产物 → 产物目录（当前版）+ 历史版本归档 → 只保留最近 10 个版本。
#
# 用法：
#   tools/release.sh            # 用已有构建产物归档（最快）
#   tools/release.sh --build    # 先跑 assembleRelease 再归档
#
# 规则（用户明确要求）：
#   1. 产物目录根层只放「当前最新版」三个 ABI 包，方便日常安装；
#   2. 每个版本单独归档到 产物/历史版本/vX.Y.Z/（三个 ABI 各一份）；
#   3. 历史版本最多保留最近 10 个（按版本号数值排序），更早的自动删除——回档用。
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT_DIR="$(cd "$ROOT/.." && pwd)/产物"
APK_DIR="$ROOT/app/build/outputs/apk/release"
META="$APK_DIR/output-metadata.json"
KEEP=10

if [[ "${1:-}" == "--build" ]]; then
  echo "==> 构建 Release"
  (cd "$ROOT" && ./gradlew :app:assembleRelease -x lint)
fi

[[ -f "$META" ]] || { echo "找不到 $META，请先构建"; exit 1; }

VER="$(python3 -c "import json,sys; d=json.load(open('$META')); print(d['elements'][0]['versionName'])")"
CODE="$(python3 -c "import json,sys; d=json.load(open('$META')); print(d['elements'][0]['versionCode'])")"
echo "==> 版本 v$VER ($CODE)"

mkdir -p "$OUT_DIR/历史版本/v$VER"

# 1) 归档到历史版本（三个 ABI 全留）
for abi in arm64-v8a armeabi-v7a universal; do
  src="$APK_DIR/app-${abi}-release.apk"
  [[ -f "$src" ]] || { echo "缺少 $src"; exit 1; }
  cp -f "$src" "$OUT_DIR/历史版本/v$VER/腕盘-v$VER-$abi.apk"
done
echo "==> 已归档到 产物/历史版本/v$VER/"

# 2) 根层只保留当前版（清掉其它版本的扁平包）
find "$OUT_DIR" -maxdepth 1 -name '腕盘-v*.apk' -delete
for abi in arm64-v8a armeabi-v7a universal; do
  cp -f "$APK_DIR/app-${abi}-release.apk" "$OUT_DIR/腕盘-v$VER-$abi.apk"
done
echo "==> 根层已更新为 v$VER"

# 3) 历史版本只保留最近 $KEEP 个（版本号数值排序，2.0.9 < 2.0.14 正确）
python3 - "$OUT_DIR/历史版本" "$KEEP" <<'PY'
import os, re, shutil, sys
base, keep = sys.argv[1], int(sys.argv[2])
vers = []
for name in os.listdir(base):
    m = re.fullmatch(r'v(\d+)\.(\d+)\.(\d+)', name)
    if m and os.path.isdir(os.path.join(base, name)):
        vers.append((tuple(int(x) for x in m.groups()), name))
vers.sort()
drop = vers[:-keep] if len(vers) > keep else []
for _, name in drop:
    shutil.rmtree(os.path.join(base, name), ignore_errors=True)
    print(f"==> 已清理旧版本 {name}")
print(f"==> 历史版本保留 {min(len(vers), keep)} 个：" + ", ".join(n for _, n in vers[-keep:]))
PY

echo "==> 完成：产物/ 根层为最新版，历史版本见 历史版本/"
