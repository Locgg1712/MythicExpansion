# Shadowmancer Pack — bbmodel-mcp Headless Validation & Render Summary (Round 2)

Renderer: `bbmodel-mcp` + Lavapipe WebGPU (`VK_ICD_FILENAMES=/usr/share/vulkan/icd.d/lvp_icd.json`).

## 1. `bbmodel_validate` (12 models)

| Model | Result |
|---|---|
| `orb_of_shadowmancer` | {   "revision": "3c50a6ee0272d2b3",   "format": "java_block",   "summary": {     "errors": 0,     "warnings": 1,     "passed": true   },   "gates": [     {       "id": "outliner",       "label": "Outliner references resolve and UUIDs are unique",       "severity": "error",       "ran": true,       " |
| `shiny_orb_of_shadowmancer` | {   "revision": "24df1d49903484fe",   "format": "java_block",   "summary": {     "errors": 0,     "warnings": 5,     "passed": true   },   "gates": [     {       "id": "outliner",       "label": "Outliner references resolve and UUIDs are unique",       "severity": "error",       "ran": true,       " |
| `shadow_spirit_fx` | {   "revision": "7898dce7a4c3e223",   "format": "free",   "summary": {     "errors": 0,     "warnings": 2,     "passed": true   },   "gates": [     {       "id": "outliner",       "label": "Outliner references resolve and UUIDs are unique",       "severity": "error",       "ran": true,       "violat |
| `shadow_burst_fx` | {   "revision": "9b59447d24a1286c",   "format": "free",   "summary": {     "errors": 0,     "warnings": 4,     "passed": true   },   "gates": [     {       "id": "outliner",       "label": "Outliner references resolve and UUIDs are unique",       "severity": "error",       "ran": true,       "violat |
| `shadow_teleport_fx` | {   "revision": "927daa248afd0f26",   "format": "free",   "summary": {     "errors": 0,     "warnings": 4,     "passed": true   },   "gates": [     {       "id": "outliner",       "label": "Outliner references resolve and UUIDs are unique",       "severity": "error",       "ran": true,       "violat |
| `shadow_print_fx` | {   "revision": "acda7bbd84ce3c2e",   "format": "free",   "summary": {     "errors": 0,     "warnings": 1,     "passed": true   },   "gates": [     {       "id": "outliner",       "label": "Outliner references resolve and UUIDs are unique",       "severity": "error",       "ran": true,       "violat |
| `shadow_knight_fx` | {   "revision": "f9bafe9346089342",   "format": "free",   "summary": {     "errors": 0,     "warnings": 15,     "passed": true   },   "gates": [     {       "id": "outliner",       "label": "Outliner references resolve and UUIDs are unique",       "severity": "error",       "ran": true,       "viola |
| `shadow_archer_fx` | {   "revision": "ab8d90a6c38c71b4",   "format": "free",   "summary": {     "errors": 0,     "warnings": 6,     "passed": true   },   "gates": [     {       "id": "outliner",       "label": "Outliner references resolve and UUIDs are unique",       "severity": "error",       "ran": true,       "violat |
| `shadow_arrow_fx` | {   "revision": "0f152c9bec948331",   "format": "free",   "summary": {     "errors": 0,     "warnings": 0,     "passed": true   },   "gates": [     {       "id": "outliner",       "label": "Outliner references resolve and UUIDs are unique",       "severity": "error",       "ran": true,       "violat |
| `shadow_wave_fx` | {   "revision": "75d6004d85edc6eb",   "format": "free",   "summary": {     "errors": 0,     "warnings": 4,     "passed": true   },   "gates": [     {       "id": "outliner",       "label": "Outliner references resolve and UUIDs are unique",       "severity": "error",       "ran": true,       "violat |
| `shadow_blade_fx` | {   "revision": "4da4923dbf0d27f1",   "format": "free",   "summary": {     "errors": 0,     "warnings": 1,     "passed": true   },   "gates": [     {       "id": "outliner",       "label": "Outliner references resolve and UUIDs are unique",       "severity": "error",       "ran": true,       "violat |
| `shadow_dragon_fx` | {   "revision": "bde442c207270f3e",   "format": "free",   "summary": {     "errors": 0,     "warnings": 15,     "passed": true   },   "gates": [     {       "id": "outliner",       "label": "Outliner references resolve and UUIDs are unique",       "severity": "error",       "ran": true,       "viola |

## 2. `bbmodel_validate_animations` (10 FX rigs)

| Model | Result |
|---|---|
| `shadow_spirit_fx` | {   "revision": "7898dce7a4c3e223",   "checked": [     "orbit_loop",     "curse_flare"   ],   "summary": {     "errors": 0,     "warnings": 2,     "passed": true   },   "gates": [     {       "id": "animated_bones_exist",       "label": "Animators target groups that exist",       "severity": "error" |
| `shadow_burst_fx` | {   "revision": "9b59447d24a1286c",   "checked": [     "burst"   ],   "summary": {     "errors": 0,     "warnings": 1,     "passed": true   },   "gates": [     {       "id": "animated_bones_exist",       "label": "Animators target groups that exist",       "severity": "error",       "ran": true,     |
| `shadow_teleport_fx` | {   "revision": "927daa248afd0f26",   "checked": [     "rift_open"   ],   "summary": {     "errors": 0,     "warnings": 1,     "passed": true   },   "gates": [     {       "id": "animated_bones_exist",       "label": "Animators target groups that exist",       "severity": "error",       "ran": true, |
| `shadow_print_fx` | {   "revision": "acda7bbd84ce3c2e",   "checked": [     "idle_loop",     "recall_flash"   ],   "summary": {     "errors": 0,     "warnings": 1,     "passed": true   },   "gates": [     {       "id": "animated_bones_exist",       "label": "Animators target groups that exist",       "severity": "error" |
| `shadow_knight_fx` | {   "revision": "f9bafe9346089342",   "checked": [     "idle_loop",     "combo_slash"   ],   "summary": {     "errors": 0,     "warnings": 0,     "passed": true   },   "gates": [     {       "id": "animated_bones_exist",       "label": "Animators target groups that exist",       "severity": "error", |
| `shadow_archer_fx` | {   "revision": "ab8d90a6c38c71b4",   "checked": [     "idle_loop",     "volley_3"   ],   "summary": {     "errors": 0,     "warnings": 0,     "passed": true   },   "gates": [     {       "id": "animated_bones_exist",       "label": "Animators target groups that exist",       "severity": "error",    |
| `shadow_arrow_fx` | {   "revision": "0f152c9bec948331",   "checked": [     "fly_loop"   ],   "summary": {     "errors": 0,     "warnings": 0,     "passed": true   },   "gates": [     {       "id": "animated_bones_exist",       "label": "Animators target groups that exist",       "severity": "error",       "ran": true,  |
| `shadow_wave_fx` | {   "revision": "75d6004d85edc6eb",   "checked": [     "wave_expand"   ],   "summary": {     "errors": 0,     "warnings": 0,     "passed": true   },   "gates": [     {       "id": "animated_bones_exist",       "label": "Animators target groups that exist",       "severity": "error",       "ran": tru |
| `shadow_blade_fx` | {   "revision": "4da4923dbf0d27f1",   "checked": [     "strike_drop"   ],   "summary": {     "errors": 0,     "warnings": 1,     "passed": true   },   "gates": [     {       "id": "animated_bones_exist",       "label": "Animators target groups that exist",       "severity": "error",       "ran": tru |
| `shadow_dragon_fx` | {   "revision": "bde442c207270f3e",   "checked": [     "fly_loop",     "breath_fire",     "summon_roar"   ],   "summary": {     "errors": 0,     "warnings": 2,     "passed": true   },   "gates": [     {       "id": "animated_bones_exist",       "label": "Animators target groups that exist",       "s |

## 3. Hero Renders (`512x512` Lavapipe WebGPU)

- `orb_of_shadowmancer_hero.png` — 512x512 (63891 bytes)
- `shiny_orb_of_shadowmancer_hero.png` — 512x512 (72797 bytes)
- `shadow_spirit_fx_hero.png` — 512x512 (41768 bytes), clip `orbit_loop` @ `0.4s`
- `shadow_burst_fx_peak.png` — 512x512 (72649 bytes), clip `burst` @ `0.15s`
- `shadow_teleport_fx_peak.png` — 512x512 (51305 bytes), clip `rift_open` @ `0.2s`
- `shadow_print_fx_hero.png` — 512x512 (48477 bytes), clip `idle_loop` @ `0.3s`
- `shadow_knight_fx_slash1.png` — 512x512 (45835 bytes), clip `combo_slash` @ `0.3s`
- `shadow_knight_fx_spin.png` — 512x512 (41941 bytes), clip `combo_slash` @ `1.2s`
- `shadow_archer_fx_volley.png` — 512x512 (48424 bytes), clip `volley_3` @ `0.3s`
- `shadow_arrow_fx_hero.png` — 512x512 (24852 bytes), clip `fly_loop` @ `0.1s`
- `shadow_wave_fx_peak.png` — 512x512 (53817 bytes), clip `wave_expand` @ `0.25s`
- `shadow_blade_fx_impact.png` — 512x512 (45717 bytes), clip `strike_drop` @ `0.35s`
- `shadow_dragon_fx_fly.png` — 512x512 (55715 bytes), clip `fly_loop` @ `0.3s`
- `shadow_dragon_fx_breath.png` — 512x512 (65927 bytes), clip `breath_fire` @ `0.25s`

## 4. Multi-View Contact Sheets (3x2 grid, all 6 views)

- `orb_contact_sheet.png` — 6 views stitched (79012 bytes)
- `knight_contact_sheet.png` — 6 views stitched (60681 bytes)
- `archer_contact_sheet.png` — 6 views stitched (55040 bytes)
- `dragon_contact_sheet.png` — 6 views stitched (69109 bytes)
