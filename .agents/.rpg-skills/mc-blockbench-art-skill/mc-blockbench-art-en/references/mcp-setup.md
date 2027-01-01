# Blockbench MCP: Setup and Troubleshooting

## Why It is Required

Modeling, texturing, rendering, and exporting all happen inside Blockbench. Without MCP this skill can only produce prose plans, not editable projects or acceptance views.

Plugin: [jasonjgardner/blockbench-mcp-plugin](https://github.com/jasonjgardner/blockbench-mcp-plugin)

## Two Connection Modes

| Mode | Use | Key point |
|---|---|---|
| Desktop HTTP | Blockbench is open locally, you want to watch edits | The plugin runs inside Blockbench and listens on a local port; the client MCP points at it |
| Headless stdio | Unattended batches, CI-style pipelines | The client launches the process directly; no open UI required |

Capabilities are largely the same; the difference is whether a human is watching. Use desktop mode while iterating, headless for batch renders.

## First-Time Setup

1. Install the plugin inside Blockbench: plugin panel → install from file or URL → restart Blockbench.
2. Confirm the plugin runs: check the port on desktop; confirm the process starts in headless mode.
3. Add the MCP server in the client: local address for desktop, launch command for headless.
4. Enable and trust the MCP, then call the capability query once to confirm it returns a version and project state.
5. Open or create a project — an empty session still answers capability queries, but most modeling tools stay unavailable without a project.

## Symptom Table

| Symptom | Likely cause | Fix |
|---|---|---|
| No blockbench tools in the list | MCP not connected | Redo setup steps 3–4 |
| Connection error or timeout | Blockbench not running, port blocked | Start the desktop app, reload the plugin, check the port |
| Responds but project state is null | No project open | Create one or open an existing file |
| Target tool stays disabled | Wrong mode, or missing selection | Check available modes, switch, select first |
| Blank or black screenshot | Preview inactive, camera facing away, zero-size viewport | Switch to preview, reset camera, check viewport size |
| Write succeeded but read-back differs | Change not persisted, or object overwritten | Read back immediately; redo if needed |
| Model renders all white | Texture unbound, or all UVs collapsed | Check the texture list and per-face UVs |
| Exported file older than the project | Exported before saving | Save first, then export |

## Capability Map

Exact tool names come from the capability query. Typical stages:

| Stage | Capability |
|---|---|
| Create and configure project | Create project, inspect format and capabilities, switch mode |
| Groups and geometry | Add group, place block, resize and rotate, mesh operations |
| Texturing | Create texture, apply texture, per-face UV, paint |
| Rendering | Set camera, capture preview, capture application window |
| Validation | Read project info, read UVs, read outliner and selection |

Names, arguments, and enabled state change with plugin versions. Query once at the start of each session and never call from memory. If a tool is missing, the version moved — read the current response before choosing.

## Version Record

Record the Blockbench version and plugin version before starting, and state them in the delivery. Both are required when reporting an issue.

## Write Safety

- Prefer semantic tools (add group, place block, set UV); they validate arguments.
- Use the generic script-execution capability only when semantic tools genuinely cannot cover the case, and only with short, auditable scripts.
- Read back key fields immediately after any write; a success response does not prove the change landed.
- Save or checkpoint before batch edits so you can roll back.

## Sources

- [Blockbench MCP Plugin](https://github.com/jasonjgardner/blockbench-mcp-plugin)
- [Blockbench documentation](https://www.blockbench.net/wiki/)
