# Phase 1 Reference — Research, Seamless True-3D Weapons, Display QA & Sharp Anime VFX

Engineering playbook for achieving **MCModels-grade visual fidelity, sharp silhouettes, seamless rigging, clean held ergonomics, and punchy translucent anime VFX** in Blockbench 5.0 on Linux cloud.

---

## 1. Measuring Exact Proportions from a Diagonal Reference (`ref_01`)

Many MCModels weapon thumbnails render the weapon tilted `~45°` (pommel bottom-left → tip top-right). Always rotate the upper weapon crop back to vertical before measuring coordinates — never eyeball!

```python
from PIL import Image
import numpy as np

img = Image.open("reference/ref_01_weapon_closeup.png").convert("RGB")
rw, rh = img.size
crop = img.crop((0, 0, rw, int(rh * 0.72)))  # exclude bottom logo banner
rot = crop.rotate(45, resample=Image.Resampling.NEAREST, expand=True, fillcolor=(30, 30, 30))
arr = np.array(rot)
r, g, b = arr[:, :, 0].astype(int), arr[:, :, 1].astype(int), arr[:, :, 2].astype(int)
mask = ((b - g) > 12) | ((r - g) > 12)  # adjust chroma filter for the target weapon hue

ys, xs = np.where(mask)
y0, y1 = ys.min(), ys.max()
shaft_y0, shaft_y1 = int(y0 + 0.58 * (y1 - y0)), int(y0 + 0.72 * (y1 - y0))
_, sxs = np.where(mask[shaft_y0:shaft_y1, :])
cx = float(np.median(sxs))
scale = (y1 - y0) / 47.0  # map onto Blockbench Y in [-15.5 .. +31.5]
print(f"scale={scale:.2f} px/BB-unit, width={(xs.max() - xs.min()) / scale:.2f} BB units")
```

### Texel Density vs. Atlas Size (Common Confusion)
- **Texel Density** (e.g., `Texture Resolution: 16` = 16 px per Minecraft block = `1 px / BB-unit`) describes pixel crispness on the weapon surface.
- **Atlas Size** (`128×128`, `256×256`, `512×512`) is the total packed image canvas holding all unwrapped faces + VFX sprites.
- Match the target's texel density; expand the atlas canvas when packing multiple weapon parts or high-resolution VFX gradients.

### Critical Comparison Rule (1:1 Aspect Ratio)
When building `preview_comparison_ref_vs_model.png`, **always square-crop `ref_01`** centered on the weapon (`side = int(rh * 0.72)`) before resizing to `(540, 540)`. Resizing a rectangular crop straight into a square stretches the weapon vertically by ~35–40% and ruins visual judgment!

---

## 2. Seamless Continuity ("Mềm & Liền") & 3-Tier Razor Sharpness

The #1 difference between boxy amateur models and MCModels packs is **joint continuity** and **edge thickness taper**:

1. **Mandatory Joint Overlap (`0.3–0.6u`):** Every adjacent structural part (`pommel → grip → guard → collar → blade/head`) must physically overlap its neighbor by `0.3–0.6` BB units through a collar ring, ferrule, or socket so seams never separate at any camera angle.
2. **No Accidental Floating Parts:** `mc_lint.py` computes world-space connected components across all structural cubes. If a cube/shard/halo is **intentionally** floating (orbiting arcane shards, detached energy rings), prefix its bone or element name with **`float_`**, **`orbit_`**, **`halo_`**, **`vfx_`**, or **`glow_`**. Anything else detached is flagged (and blocked by `--strict-rig`).
3. **3-Tier Tapered Razor Blades (`--tier weapon_hd`):**
   - **Central Spine / Fuller:** `1.0–1.4u` thick — gives weighty presence and crisp side silhouette.
   - **Beveled Blade Body:** `0.4–0.6u` thick — slopes cleanly outward from the spine.
   - **Cutting Edge & Spear/Scythe Tip:** `0.0–0.2u` thin plane with **sharp alpha-cutout edge** + crisp 1px specular rim. Never cap a blade tip with a blunt `>= 1.0u` square block!
4. **Blockbench 5.0 Structural Rules:**
   - **All 6 face keys required on every cube/plane (`box_uv: false`):** `north`, `east`, `south`, `west`, `up`, `down` (set unused/thin side faces to `{"uv": [0, 0, 0, 0], "texture": null}`).
   - **Java Item bounds:** `from`/`to` strictly within `[-16, 32]`.
   - **Single-axis Java rotations:** exactly one non-zero axis, strictly in `{-45, -22.5, 0, 22.5, 45}`.
   - **Shaft readability:** avoid paper-thin dark handles (`<1.1u` near-black) that vanish in 3rd-person against large glowing heads; give shafts leather/metal wraps and contrasting highlights.

---

## 3. Mandatory `grip` Group & Unified `display` Presets

Every weapon MUST define an explicit **`grip`**, **`handle`**, or **`wrap`** bone/element (`>= 4u` long with wrapped texture banding). Use `bbmodel_studio.py export-java --auto-grip` to center `translation.y` onto the grip midpoint, or start from these **unified presets** (exact match with `bbmodel_studio.py: DISPLAY_PRESETS`):

### Polearm / Spear (`spear_melee` / `spear_ranged`)
| Slot | Rotation | Translation | Scale |
| :--- | :--- | :--- | :--- |
| `thirdperson_righthand` | `[0, 90, 0]` | `[0.0, 2.0, 1.5]` (`ranged: [0.0, 2.2, 1.6]`) | `[1.10, 1.22, 1.10]` (`ranged: [1.12, 1.25, 1.12]`) |
| `thirdperson_lefthand` | `[0, -90, 0]` | `[0.0, 2.0, 1.5]` (`ranged: [0.0, 2.2, 1.6]`) | `[1.10, 1.22, 1.10]` (`ranged: [1.12, 1.25, 1.12]`) |
| `firstperson_righthand` | `[-10, 88, 12]` | `[2.4, 1.5, -0.8]` | `[0.78, 0.86, 0.78]` |
| `firstperson_lefthand` | `[-10, -88, -12]` | `[2.4, 1.5, -0.8]` | `[0.78, 0.86, 0.78]` |
| `gui` | `[0, 0, -45]` | `[0.0, 0.0, 0.0]` | `[0.56, 0.56, 0.56]` |
| `ground` | `[0, 0, -45]` | `[0.0, 3.5, 0.0]` | `[0.55, 0.55, 0.55]` |
| `fixed` | `[0, 0, -45]` | `[0.0, 0.0, 0.0]` | `[0.68, 0.68, 0.68]` |

Other built-in presets in `bbmodel_studio.py`: `sword`, `greatsword`, `katana`, `scythe`, `staff`, `axe`. Always tailor transforms **per form** (`MELEE` vs `RANGED`) when silhouettes differ.

### Mandatory Display QA (`display-sheet`)
```bash
python3 <studio> display-sheet path/to/weapon.json --out renders/display_qa.png --preset spear_melee
```
Open `renders/display_qa.png` with `view_file` and verify all 4 panels:
- **1st-Person Righthand:** center crosshair occlusion badge MUST read **`CLEAR`** (`< 12%` overlap inside center `24×24` box), handle sits cleanly in right hand, blade tip is not clipped awkwardly.
- **3rd-Person (1.8-block player):** grip lands inside the player's right fist, weapon scale matches reference gameplay shots (`~2.0–3.2` blocks for polearms/greatswords).
- **GUI Slot:** crisp diagonal framing with safe margins inside the classic Minecraft slot box.
- **3/4 Iso Closeup:** clean bevels, overlap collars, and zero paper-thin clipping.

---

## 4. Native Emissives (`light_emission`) & Ambient Held Effects

- **Vanilla 1.21.4+/26.3 ignores `*_e.png` files.** Set `"light_emission": 15` directly on emissive elements (`glow_*`, `*core*`, `*eye*`, `*emissive*`). `bbmodel_studio.py export-java` emits this automatically (opt out with `--no-emissive`).
- Keep `_e.png` as an auxiliary map for Optifine/shader/ItemsAdder workflows where supported, and keep emissive surface area selective (`<= 15–20%` of the weapon) so dark frames stay crisp.

---

## 5. Razor-Sharp Translucent Anime VFX (`--tier vfx --target bettermodel`)

1. **Atlas & Anime Ink Contrast (`256×256`–`512×512` RGBA):**
   - **Layer 1 — Dark Ink Outline:** wrap outer edges in deep near-black tinted ink (e.g., `#07040e`–`#1c0d2e`) so slashes and lightning stay razor-sharp even against bright daytime grass/sky.
   - **Layer 2 — Directional Energy Body:** smooth tapered crescent/streak gradient following motion direction. **NO `sin*cos` noisy checker textures** (which blur into pixel fuzz!).
   - **Layer 3 — Razor Core Highlight:** narrow pure-white/ice leading edge (`< 8%` of ribbon width) tapering cleanly to sharp needle points at both ends.
2. **Smooth Curved Bone Chains (`target=bettermodel`):**
   - Unlike vanilla item JSON, BetterModel/ModelEngine allows **free multi-axis bone rotations** (`10°`, `15°`, `18°`, …) and **zero-thickness alpha planes**.
   - Build slash arcs, shockwave rings, capes, and energy ribbons from **8–16 chained curved bones** instead of chunky octagons.
   - On thin panels with thickness `> 0`, leave the 4 narrow edge faces `"texture": null` so opaque box rims never show.
3. **Force-Aligned Silhouettes:**
   - Ground domains/flames: hug the floor and flare **outward**, never tall vertical fence posts around the perimeter.
   - Thrusts/colossal blades: sharp needle tapers + dark trailing wake + ground crack flare.
4. **Snap → Hold → Fade Animation Curves (20 TPS Grid):**
   - Snap all keyframes strictly to multiples of **`0.05s`** (`50ms`, 20 TPS).
   - Use **`catmullrom` / bezier easing** (never 100% `linear`!):
     - **Anticipation / Charge:** `1–4 ticks` compress/glow build.
     - **Snap:** `1–3 ticks` explosive scale/arc (`0.2 → 1.3`).
     - **Peak Hold (Hitstop):** `1–2 ticks` freeze/pulse at max silhouette.
     - **Fade / Dissipation:** `4–10 ticks` thin out along sweep vector and shrink/fade to zero.
5. **Anti-Washout Render Tuning (`bbmodel_studio.py`):**
   - Hero comparison tilt: exact `-45.0°` around Z (`hero45`).
   - 2-pass alpha (`>=235` opaque, `16..234` depth-sorted translucent), soft blend boost `1.03`, bloom threshold `lum > 218/188`, Gaussian blur mix `0.18`.

---

## 6. Objective Visual QA Checklist

1. `validate <weapon.bbmodel> --tier weapon_hd --target display --strict-rig` → **`0 ERROR`** (0 accidental detached parts, 0 bad joints, explicit `grip`).
2. `validate <vfx.bbmodel> --tier vfx --target bettermodel --vfx` → **`0 ERROR`**, 20 TPS snapped, easing curves present.
3. Generate and open EVERY render via `view_file`:
   - `display_qa.png` (`display-sheet`: `CLEAR` crosshair, 1.8b player grip/scale, GUI slot).
   - `contact_sheet.png` (weapon forms + VFX multi-angle & peak-force animation frames).
   - `preview_comparison_ref_vs_model.png` (1:1 **square-crop** `ref_01` vs `hero45`).
   - `preview_vfx_comparison.png` (VFX paired against gameplay references).
   - Texture atlas preview (verify zero UV bleed and zero muddy `sin*cos` noise).
4. Optional deliverable: standalone interactive HTML 3D viewer (`imageSmoothingEnabled = false`, Emissive toggle, Player Scale 1.8b toggle).

---

> **Reference Case Study (Example Only — Do NOT Hardcode for Other Packs):**
> *Amethyst Spear (MCModels #17718)* demonstrated: royal amethyst palette (`#180626 → #7822a8 → #e4c7eb`, selective ice-cyan `#9ee0ff` core), 4 VFX archetypes (`slash` arc + star flares, `spear` lance + octagonal shockwaves, low outward `domain` lotus flames, `colossal_spear` veil + crystal spikes), and epic `~2.8–3.0` block third-person reach. Always re-sample colors, silhouettes, and counts from the **current** target reference!
