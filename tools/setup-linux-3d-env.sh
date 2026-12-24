#!/usr/bin/env bash
set -euo pipefail

echo "=== MythicExpansion Linux Cloud 3D Modeling Environment Setup ==="

PYTHON_BIN="${PYTHON_BIN:-python3}"
if ! command -v "$PYTHON_BIN" >/dev/null 2>&1; then
  echo "ERROR: python3 not found." >&2
  exit 1
fi

echo "[1/3] Installing Python packages (pillow, numpy, pyyaml)..."
"$PYTHON_BIN" -m pip install --quiet --upgrade pillow numpy pyyaml

echo "[2/3] Checking Python imports..."
"$PYTHON_BIN" - <<'PY'
import PIL, numpy, yaml
from PIL import Image
print(f"  PIL:   {PIL.__version__}")
print(f"  numpy: {numpy.__version__}")
print(f"  yaml:  {yaml.__version__}")
PY

echo "[3/3] Checking CLI toolchain..."
for tool in python3 java gradle node jq zip unzip; do
  if command -v "$tool" >/dev/null 2>&1; then
    printf "  [OK]      %-10s %s\n" "$tool" "$(command -v "$tool")"
  else
    printf "  [MISSING] %-10s\n" "$tool"
  fi
done

echo ""
echo "Ready! Headless Blockbench & Minecraft Pack Studio:"
echo "  python3 tools/mc3d/bbmodel_studio.py --help"
