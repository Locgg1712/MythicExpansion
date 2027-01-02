"""Minimal JSON-RPC client for the local headless bbmodel-mcp server (Lavapipe WebGPU)."""
from __future__ import annotations

import json
import os
import subprocess
from pathlib import Path
from typing import Any


class BbModelMcpClient:
    def __init__(self, root: Path | str, timeout_sec: float = 60.0) -> None:
        self.root = str(Path(root).resolve())
        self.timeout_sec = timeout_sec
        self._proc: subprocess.Popen[str] | None = None
        self._req_id = 0

    def __enter__(self) -> "BbModelMcpClient":
        env = os.environ.copy()
        if os.path.exists("/usr/share/vulkan/icd.d/lvp_icd.json"):
            env.setdefault("VK_ICD_FILENAMES", "/usr/share/vulkan/icd.d/lvp_icd.json")
        bin_path = Path.home() / ".local" / "bin" / "bbmodel-mcp"
        self._proc = subprocess.Popen(
            [str(bin_path), "--root", self.root],
            stdin=subprocess.PIPE,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            text=True,
            env=env,
        )
        self._rpc(
            "initialize",
            {
                "protocolVersion": "2024-11-05",
                "capabilities": {},
                "clientInfo": {"name": "neo-prism-shuriken-builder", "version": "1.0"},
            },
        )
        assert self._proc.stdin is not None
        self._proc.stdin.write(
            json.dumps({"jsonrpc": "2.0", "method": "notifications/initialized", "params": {}}) + "\n"
        )
        self._proc.stdin.flush()
        return self

    def __exit__(self, exc_type, exc, tb) -> None:
        if self._proc is not None:
            try:
                self._proc.terminate()
                self._proc.wait(timeout=5)
            except Exception:
                self._proc.kill()
            self._proc = None

    def _rpc(self, method: str, params: dict[str, Any]) -> dict[str, Any]:
        assert self._proc is not None and self._proc.stdin is not None and self._proc.stdout is not None
        self._req_id += 1
        rid = self._req_id
        self._proc.stdin.write(
            json.dumps({"jsonrpc": "2.0", "id": rid, "method": method, "params": params}) + "\n"
        )
        self._proc.stdin.flush()
        while True:
            line = self._proc.stdout.readline()
            if not line:
                err = self._proc.stderr.read() if self._proc.stderr else ""
                raise RuntimeError(f"bbmodel-mcp exited early during {method}: {err[:600]}")
            s = line.strip()
            if not s.startswith("{"):
                continue
            msg = json.loads(s)
            if msg.get("id") == rid:
                if "error" in msg:
                    raise RuntimeError(f"JSON-RPC error in {method}: {msg['error']}")
                return msg.get("result", {})

    def call_tool(self, name: str, arguments: dict[str, Any]) -> dict[str, Any]:
        return self._rpc("tools/call", {"name": name, "arguments": arguments})


def extract_text_json(result: dict[str, Any]) -> Any:
    """Parse JSON payload returned inside an MCP tools/call text content block."""
    content = result.get("content", [])
    for item in content:
        if isinstance(item, dict) and item.get("type") == "text":
            txt = item.get("text", "").strip()
            try:
                return json.loads(txt)
            except json.JSONDecodeError:
                return txt
    return result
