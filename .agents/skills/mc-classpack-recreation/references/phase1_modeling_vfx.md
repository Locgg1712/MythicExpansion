# Phase 1 Reference — Research, True-3D Modeling & Translucent Anime VFX

Detailed engineering playbook for achieving **95–100% visual fidelity** when recreating Minecraft Java 3D weapons and anime RPG VFX in Blockbench 5.0 on Linux cloud.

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
mask = ((b - g) > 12) | ((r - g) > 12)  # adjust chroma filter for target hue

ys, xs = np.where(mask)
y0, y1 = ys.min(), ys.max()
shaft_y0, shaft_y1 = int(y0 + 0.58 * (y1 - y0)), int(y0 + 0.72 * (y1 - y0))
_, sxs = np.where(mask[shaft_y0:shaft_y1, :])
cx = float(np.median(sxs))
scale = (y1 - y0) / 47.0  # map onto Blockbench Y in [-15.5 .. +31.5]
print(f"scale={scale:.2f} px/BB-unit, width={(xs.max() - xs.min()) / scale:.2f} BB units")
```

### Critical Comparison Rule (1:1 Aspect Ratio)
When building `preview_comparison_ref_vs_model.png`, **always square-crop `ref_01`** centered on the weapon (`side = int(rh * 0.72)`) before resizing to `(540, 540)`. Resizing a rectangular crop straight into a square stretches the weapon vertically by ~35–40% and ruins visual judgment!

---

## 2. Blockbench 5.0 True-3D Constraints & Geometry Rules

1. **All 6 face keys required on every cube (`box_uv: false`):** `north`, `east`, `south`, `west`, `up`, `down`. Missing faces crash or render invisible in Blockbench 5.x.
2. **Java Item bounds:** Every element's unrotated `from`/`to` MUST stay strictly within `[-16, 32]`. Clamp defensively inside the builder helper.
3. **Single-axis fixed rotations only:** Exactly one axis non-zero, strictly in `{-45, -22.5, 0, 22.5, 45}`.
   - Tip: Right-hand `+Z` rotation on a vertical bar tilts the top toward **-X (left)** for `+angle` and **+X (right)** for `-angle`.
   - For kite spearheads, `±22.5°` forms the razor upper edges and `±45°` forms the lower shoulders & rotated diamonds.
4. **Minimum cube thickness `>= 1.0` unit** on all 3 axes to eliminate sub-pixel warnings.
5. **True-3D hollow frames over flat 2D sprites:**
   - When the reference shows an open hollow spearhead or filigree guard (visible in close-up & in-game stance shots), construct it from angled 3D cubes leaving **genuine see-through air gaps** and suspend the glowing core crystal inside.
   - Vary Z-thickness (e.g., outer razor edge `1.45u`, inner recessed bevel `1.85u`, center jewel `2.0u`) so `Right (+X)` and `3/4 Iso` angles read as rich sculpted geometry instead of paper cutouts.

---

## 3. Epic Polearm / Spear `display` Transform Presets

Standard sword scale makes a class-pack spear look tiny. Match in-game reference screenshots (`~2.8–3.0` blocks tall relative to a `1.8`-block player):

| Slot | Rotation | Translation | Scale |
| :--- | :--- | :--- | :--- |
| `thirdperson_righthand` | `[0, 90, 0]` | `[0.0, 2.0, 1.5]` | `[1.10, 1.22, 1.10]` |
| `thirdperson_lefthand` | `[0, -90, 0]` | `[0.0, 2.0, 1.5]` | `[1.10, 1.22, 1.10]` |
| `firstperson_righthand` | `[-10, 88, 12]` | `[2.4, 1.5, -0.8]` | `[0.78, 0.86, 0.78]` |
| `firstperson_lefthand` | `[-10, -88, -12]` | `[2.4, 1.5, -0.8]` | `[0.78, 0.86, 0.78]` |
| `gui` | `[0, 0, -45]` | `[0.0, 0.0, 0.0]` | `[0.56, 0.56, 0.56]` |
| `ground` | `[0, 0, -45]` | `[0.0, 3.5, 0.0]` | `[0.55, 0.55, 0.55]` |
| `fixed` | `[0, 0, -45]` | `[0.0, 0.0, 0.0]` | `[0.68, 0.68, 0.68]` |

---

## 4. Pixel-Art Atlas (`128×128`) & Anti-Washout Bloom Tuning

- **Sample real hex colors** from `ref_01` (`<= 16–24` curated colors). Example Amethyst Spear ramp:
  - Deep cavity/shaft: `#180626`, `#280a3b`, `#3e135e`
  - Royal amethyst facets: `#561882`, `#7822a8`, `#8e44c0`, `#a85fd6`
  - Lilac/silver bevel rims: `#b27dcc`, `#cda3ce`, `#e4c7eb`
  - Selective emissive glints (`_e.png`): `#f7ecfc`, `#ffffff`, subtle `#9ee0ff` (ice-cyan energy core)
- **Keep interiors rich & saturated** — never make pommel/collar centers pitch black unless truly hollow, and never make whole gem faces pure white.
- **2-Pass Alpha + Bloom Renderer (`bbmodel_studio.py`):**
  - Hero comparison tilt: exact **`-45.0°`** around Z (`hero45`).
  - Pass 1 (opaque `alpha >= 235`), Pass 2 (translucent `16 <= alpha < 235`, sorted back-to-front by centroid depth, no Z-write).
  - **Anti-white-clipping settings:** soft glow boost `1.03` (NOT `1.18`), bloom threshold `lum > 218` (opaque) / `lum > 188` (translucent), Gaussian blur mix **`0.18`** (NOT `0.34`).
  - Clay mode (`--clay`): strictly opaque alpha-cutout (`alpha >= 16`) with zero bloom.

---

## 5. Translucent Anime VFX Archetypes (`128×128` RGBA Sprites)

To eliminate chunky opaque box rims on VFX, make every VFX element a `1.0`-unit-thick panel where **only the two broad opposing faces carry UV texture** and the **4 thin edge faces set `"texture": None`**.

1. **Slash & Aura (`amethyst_vfx_slash`):**
   - Thin razor white leading edge (`<16%`), bold royal violet body (`34–72%`), dark black-purple wispy tendrils fading to `alpha=0`.
   - Add crossed jagged crystalline-lightning aura planes + sharp **4-pointed anime star flares**.
2. **Supersonic Lance (`amethyst_vfx_spear`):**
   - Crossed orthogonal needle-tapered lance planes along `-Z` (narrow white core `r < 0.14`, electric crackles, dark void wake).
   - **3 concentric octagonal serrated void shockwave rings** (`0°/±45°`) trailing behind the tip.
3. **Lotus Flame Domain (`amethyst_vfx_domain`):**
   - **Low, wide fiery crown hugging the ground** (do NOT build tall vertical corner candles!).
   - 8+ outward-flaring jagged purple-white lotus flame petals with diamond white hearts over an octagonal silver-lilac magic circle.
4. **Colossal Judgment (`amethyst_vfx_colossal_spear`):**
   - Towering crossed white-ice-cyan-violet colossal blade (`ZERO gold horns!`).
   - Ornate octagonal banded silver-lilac rune collar + **8 tall rising dark-violet/black ghostly flame veil curtains** + **8 radial crystal shatter spikes** + ground star impact.

---

## 6. Mandatory Visual QA Checklist & Interactive HTML Viewer

1. Run `python3 <studio> validate <model.bbmodel>` → **`0 ERROR`** on every weapon & VFX model.
2. Generate & open EVERY render via `view_file`:
   - `stage1_shaft_pommel.png`, `stage2_guard_filigree.png`, `stage3_spearhead_shards.png` (clay) + `stage4_textured_final.png` (`hero45` + bloom).
   - `preview_contact_sheet.png` (Melee) and `amethyst_spear_ranged_sheet.png` (Ranged).
   - `preview_comparison_ref_vs_model.png` (1:1 square-crop `ref_01` vs `hero45`).
   - `preview_vfx_comparison.png` (all 4 VFX paired side-by-side vs gameplay screenshots).
   - `amethyst_spear_texture_preview_8x.png` (verify zero UV bleed/overlap).
3. **Iterate (minimum 2 rounds if flawed)** until silhouette, hollow cavities, air gaps, saturation, and VFX translucency match ~95%+.
4. **Interactive HTML 3D Viewer:** embed all models in a single standalone `.html` artifact using Canvas2D **affine-textured triangles** (`imageSmoothingEnabled = false`), Emissive Glow toggle, and a **Player Scale (1.8-block silhouette)** toggle for weapon tabs.
