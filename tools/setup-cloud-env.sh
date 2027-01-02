#!/usr/bin/env bash
set -euo pipefail

# MythicExpansion — Idempotent Cloud, MCP, Lavapipe WebGPU, Superpowers & JDK 25/17 Setup
REPO_DIR="${MYTHIC_REPO_DIR:-$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)}"
HOME_DIR="${HOME:-/home/antigravity}"

echo "=== MythicExpansion Cloud & MCP Environment Setup ==="
echo "Repo: $REPO_DIR"

# 1. Strip non-interactive early-return guard from ~/.bashrc
if [ -f "$HOME_DIR/.bashrc" ]; then
  sed -i '/case \$- in/,/esac/d' "$HOME_DIR/.bashrc" 2>/dev/null || true
fi

# 2. APT packages (install only missing ones)
APT_PKGS=(
  openjdk-25-jdk
  openjdk-17-jdk
  mesa-vulkan-drivers
  mesa-utils
  xvfb
  openbox
  wmctrl
  xdotool
  scrot
  ffmpeg
  vorbis-tools
  vulkan-tools
  zip
  unzip
  jq
  ripgrep
)
MISSING_APT=()
for pkg in "${APT_PKGS[@]}"; do
  if ! dpkg -s "$pkg" >/dev/null 2>&1; then
    MISSING_APT+=("$pkg")
  fi
done
if [ "${#MISSING_APT[@]}" -gt 0 ]; then
  echo "[APT] Installing missing packages: ${MISSING_APT[*]}"
  sudo apt-get update -qq
  sudo DEBIAN_FRONTEND=noninteractive apt-get install -y -qq "${MISSING_APT[@]}"
else
  echo "[APT] All required packages already installed."
fi

# 3. Blockbench Desktop (optional best-effort)
if ! command -v blockbench >/dev/null 2>&1; then
  echo "[Blockbench] Attempting best-effort desktop .deb install..."
  (
    ARCH="$(uname -m)"
    if command -v gh >/dev/null 2>&1 && gh auth status >/dev/null 2>&1; then
      RELEASE_JSON="$(gh api repos/JannisX11/blockbench/releases/latest)"
    else
      RELEASE_JSON="$(curl -fsSL https://api.github.com/repos/JannisX11/blockbench/releases/latest)"
    fi
    DEB_URL="$(echo "$RELEASE_JSON" | jq -r --arg arch "$ARCH" '
      [
        .assets[]
        | select(.name | endswith(".deb"))
        | select(
            if ($arch == "aarch64" or $arch == "arm64") then
              (.name | test("arm64|aarch64"))
            else
              (.name | test("arm64|aarch64|armv7|i386") | not)
            end
          )
      ]
      | sort_by(if (.name | test("amd64|x86_64")) then 0 else 1 end)
      | .[0].browser_download_url // empty
    ')"
    if [ -n "$DEB_URL" ] && [ "$DEB_URL" != "null" ]; then
      echo "[Blockbench] Downloading $DEB_URL"
      curl -fsSL "$DEB_URL" -o /tmp/blockbench.deb
      sudo DEBIAN_FRONTEND=noninteractive apt-get install -y -qq /tmp/blockbench.deb
      rm -f /tmp/blockbench.deb
    else
      echo "[WARN] No matching Blockbench .deb asset found for architecture: $ARCH"
    fi
  ) || echo "[WARN] Blockbench desktop install skipped (headless bbmodel-mcp still ready)"
else
  echo "[Blockbench] Desktop already installed: $(command -v blockbench)"
fi

# 4. Persistent environment exports in ~/.bashrc (idempotent)
touch "$HOME_DIR/.bashrc"
EXPORTS=(
  'export JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64'
  'export JAVA_17_HOME=/usr/lib/jvm/java-17-openjdk-amd64'
  'export VK_ICD_FILENAMES=/usr/share/vulkan/icd.d/lvp_icd.json'
  'export PATH="$HOME/.local/bin:/usr/local/bun/bin:$HOME/.bun/bin:$JAVA_HOME/bin:$PATH"'
)
for line in "${EXPORTS[@]}"; do
  grep -qxF "$line" "$HOME_DIR/.bashrc" || echo "$line" >> "$HOME_DIR/.bashrc"
done

export JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64
export JAVA_17_HOME=/usr/lib/jvm/java-17-openjdk-amd64
export VK_ICD_FILENAMES=/usr/share/vulkan/icd.d/lvp_icd.json
export PATH="$HOME_DIR/.local/bin:/usr/local/bun/bin:$HOME_DIR/.bun/bin:$JAVA_HOME/bin:$PATH"

# 5. Gradle Maven Central Google mirror (idempotent)
GRADLE_MIRROR="$HOME_DIR/.gradle/init.d/maven-central-mirror.gradle"
if [ ! -f "$GRADLE_MIRROR" ]; then
  mkdir -p "$(dirname "$GRADLE_MIRROR")"
  cat > "$GRADLE_MIRROR" <<'GRADLE'
gradle.beforeProject { proj ->
    proj.repositories.configureEach { repo ->
        if (repo instanceof org.gradle.api.artifacts.repositories.MavenArtifactRepository) {
            def urlStr = repo.url?.toString()
            if (urlStr != null && (urlStr.startsWith("https://repo.maven.apache.org/maven2") || urlStr.startsWith("https://repo1.maven.org/maven2"))) {
                repo.setUrl("https://maven-central.storage-download.googleapis.com/maven2/")
            }
        }
    }
    proj.buildscript.repositories.configureEach { repo ->
        if (repo instanceof org.gradle.api.artifacts.repositories.MavenArtifactRepository) {
            def urlStr = repo.url?.toString()
            if (urlStr != null && (urlStr.startsWith("https://repo.maven.apache.org/maven2") || urlStr.startsWith("https://repo1.maven.org/maven2"))) {
                repo.setUrl("https://maven-central.storage-download.googleapis.com/maven2/")
            }
        }
    }
}
GRADLE
  echo "[Gradle] Wrote Maven Central mirror init script."
else
  echo "[Gradle] Maven Central mirror init script already present."
fi

# 6. Python 3D, graphics, audio, MCP, deploy & graph packages
if ! python3 - <<'PY' >/dev/null 2>&1
import importlib.metadata
import importlib.util
import re
import sys

mods = ("PIL", "numpy", "scipy", "matplotlib", "cv2", "yaml", "paramiko", "requests", "graphify", "pyautogui", "mss", "soundfile", "mcp")
missing = [m for m in mods if importlib.util.find_spec(m) is None]
if "mcp" not in missing:
    try:
        ver = importlib.metadata.version("mcp")
        m = re.match(r"^1\.(\d+)", ver)
        if not m or int(m.group(1)) < 29:
            missing.append("mcp")
    except importlib.metadata.PackageNotFoundError:
        missing.append("mcp")
sys.exit(1 if missing else 0)
PY
then
  echo "[Python] Installing missing Python packages..."
  python3 -m pip install --quiet --upgrade \
    pillow numpy scipy matplotlib opencv-python-headless \
    PyYAML paramiko requests graphifyy PyAutoGUI mss \
    soundfile "mcp>=1.29,<2"
else
  echo "[Python] All required Python packages already importable."
fi

# 7. Bun + Headless Blockbench MCP (bbmodel-mcp)
if ! command -v bun >/dev/null 2>&1; then
  echo "[Bun] Installing Bun..."
  curl -fsSL https://bun.sh/install | bash
  export PATH="$HOME_DIR/.bun/bin:$PATH"
else
  echo "[Bun] Already installed: $(command -v bun)"
fi

BBMCP_DIR="$HOME_DIR/.local/blockbench-mcp-plugin"
if [ ! -d "$BBMCP_DIR/.git" ]; then
  echo "[bbmodel-mcp] Cloning blockbench-mcp-plugin..."
  mkdir -p "$HOME_DIR/.local"
  git clone --depth 1 https://github.com/jasonjgardner/blockbench-mcp-plugin.git "$BBMCP_DIR"
else
  echo "[bbmodel-mcp] Plugin repo already present."
fi

if [ ! -d "$BBMCP_DIR/node_modules" ]; then
  echo "[bbmodel-mcp] Running bun install..."
  (cd "$BBMCP_DIR" && bun install)
else
  echo "[bbmodel-mcp] node_modules already present."
fi

mkdir -p "$HOME_DIR/.local/bin"
cat > "$HOME_DIR/.local/bin/bbmodel-mcp" <<'WRAPPER'
#!/usr/bin/env bash
set -euo pipefail
if [ -z "${VK_ICD_FILENAMES:-}" ] && [ -f /usr/share/vulkan/icd.d/lvp_icd.json ]; then
  export VK_ICD_FILENAMES=/usr/share/vulkan/icd.d/lvp_icd.json
fi
export PATH="/usr/local/bun/bin:$HOME/.bun/bin:$HOME/.local/bin:$PATH"
exec node "$HOME/.local/blockbench-mcp-plugin/bin/blockbench-mcp-headless.mjs" "$@"
WRAPPER
chmod +x "$HOME_DIR/.local/bin/bbmodel-mcp"

# 8. Global npm MCP (chrome-devtools-mcp)
if ! command -v chrome-devtools-mcp >/dev/null 2>&1; then
  if command -v npm >/dev/null 2>&1; then
    echo "[npm] Installing chrome-devtools-mcp..."
    npm install -g --silent chrome-devtools-mcp
  fi
else
  echo "[npm] chrome-devtools-mcp already installed: $(command -v chrome-devtools-mcp)"
fi

# 9. MCP config (~/.gemini/config/mcp_config.json) — idempotent merge preserving existing keys
REPO_DIR="$REPO_DIR" HOME_DIR="$HOME_DIR" python3 - <<'PY'
import json
import os
import shutil
from pathlib import Path

home = Path(os.environ["HOME_DIR"])
repo = os.environ["REPO_DIR"]
cfg_path = home / ".gemini" / "config" / "mcp_config.json"
cfg_path.parent.mkdir(parents=True, exist_ok=True)

data = {}
if cfg_path.exists():
    raw = cfg_path.read_text(encoding="utf-8").strip()
    if raw:
        try:
            loaded = json.loads(raw)
            if isinstance(loaded, dict):
                data = loaded
        except json.JSONDecodeError:
            data = {}

servers = data.setdefault("mcpServers", {})
if not isinstance(servers, dict):
    servers = {}
    data["mcpServers"] = servers

servers["bbmodel"] = {
    "command": str(home / ".local" / "bin" / "bbmodel-mcp"),
    "args": ["--root", repo],
    "env": {"VK_ICD_FILENAMES": "/usr/share/vulkan/icd.d/lvp_icd.json"},
}

chrome_bin = shutil.which("chrome-devtools-mcp")
if chrome_bin:
    servers["chrome-devtools"] = {
        "command": chrome_bin,
        "args": ["--headless"],
    }

cfg_path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")
print(f"[MCP] Updated {cfg_path} (servers: {', '.join(sorted(servers.keys()))})")
PY

# 10. Superpowers plugin (15 skills) + symlinks into ~/.agents/skills
SP_DIR="$HOME_DIR/.gemini/config/plugins/superpowers"
if [ ! -d "$SP_DIR/.git" ]; then
  echo "[Superpowers] Cloning obra/superpowers..."
  mkdir -p "$HOME_DIR/.gemini/config/plugins"
  git clone --depth 1 https://github.com/obra/superpowers.git "$SP_DIR"
else
  echo "[Superpowers] Already present."
fi
mkdir -p "$HOME_DIR/.agents/skills"
if [ -d "$SP_DIR/skills" ]; then
  for skill_dir in "$SP_DIR"/skills/*; do
    [ -d "$skill_dir" ] || continue
    ln -sfn "$skill_dir" "$HOME_DIR/.agents/skills/$(basename "$skill_dir")"
  done
fi
echo "[Superpowers] Skill symlinks synced into ~/.agents/skills"

# 10b. Repo-scoped Minecraft skills (.agents/skills/*) -> ~/.agents/skills
if [ -d "$REPO_DIR/.agents/skills" ]; then
  for skill_dir in "$REPO_DIR"/.agents/skills/*; do
    [ -d "$skill_dir" ] || continue
    ln -sfn "$skill_dir" "$HOME_DIR/.agents/skills/$(basename "$skill_dir")"
  done
  echo "[Repo Skills] Skill symlinks synced into ~/.agents/skills"
fi

# 11. Wiki npm deps (if present and not installed)
if [ -f "$REPO_DIR/wiki/package.json" ] && [ ! -d "$REPO_DIR/wiki/node_modules" ]; then
  echo "[Wiki] Installing npm dependencies..."
  (cd "$REPO_DIR/wiki" && npm ci --silent)
fi

# 12. Gradle compile warm-up
if [ -x "$REPO_DIR/gradlew" ]; then
  echo "[Gradle] Compiling Java & tests..."
  (cd "$REPO_DIR" && ./gradlew compileJava compileTestJava --no-daemon)
fi

# 13. Quick bbmodel-mcp JSON-RPC health check
REPO_DIR="$REPO_DIR" HOME_DIR="$HOME_DIR" python3 - <<'PY'
import json
import os
import subprocess
import sys

home = os.environ["HOME_DIR"]
repo = os.environ["REPO_DIR"]
env = os.environ.copy()
if os.path.exists("/usr/share/vulkan/icd.d/lvp_icd.json"):
    env.setdefault("VK_ICD_FILENAMES", "/usr/share/vulkan/icd.d/lvp_icd.json")

proc = subprocess.Popen(
    [f"{home}/.local/bin/bbmodel-mcp", "--root", repo],
    stdin=subprocess.PIPE,
    stdout=subprocess.PIPE,
    stderr=subprocess.PIPE,
    text=True,
    env=env,
)

def rpc(req_id, method, params):
    assert proc.stdin and proc.stdout
    proc.stdin.write(json.dumps({"jsonrpc": "2.0", "id": req_id, "method": method, "params": params}) + "\n")
    proc.stdin.flush()
    while True:
        line = proc.stdout.readline()
        if not line:
            err = proc.stderr.read() if proc.stderr else ""
            raise RuntimeError(f"bbmodel-mcp exited early during {method}: {err[:400]}")
        s = line.strip()
        if not s.startswith("{"):
            continue
        msg = json.loads(s)
        if msg.get("id") == req_id:
            if "error" in msg:
                raise RuntimeError(f"JSON-RPC error in {method}: {msg['error']}")
            return msg.get("result", {})

try:
    rpc(1, "initialize", {
        "protocolVersion": "2024-11-05",
        "capabilities": {},
        "clientInfo": {"name": "setup-healthcheck", "version": "1.0"},
    })
    proc.stdin.write(json.dumps({"jsonrpc": "2.0", "method": "notifications/initialized", "params": {}}) + "\n")
    proc.stdin.flush()
    tools_res = rpc(2, "tools/list", {})
    names = {t.get("name") for t in tools_res.get("tools", [])}
    required = {"bbmodel_create", "bbmodel_render", "bbmodel_validate"}
    missing = sorted(required - names)
    if missing:
        print(f"[ERROR] bbmodel-mcp missing tools: {missing}", file=sys.stderr)
        sys.exit(1)
    print(f"[Healthcheck] bbmodel-mcp OK ({len(names)} tools, verified: {', '.join(sorted(required))})")
finally:
    proc.terminate()
    try:
        proc.wait(timeout=5)
    except Exception:
        proc.kill()
PY

echo "=== Setup complete! ==="
