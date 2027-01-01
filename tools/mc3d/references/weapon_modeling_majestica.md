# 3D RPG Weapon Modeling Playbook (*Blades of Majestica* & Oraxen / Paper 26.3)

Distilled from **Realm of Majestica (*Blades of Majestica*)** and AAA marketplace RPG weapon packs for **Oraxen**, **ItemsAdder**, and vanilla **Paper 26.3 `item_model`**.

---

## 1. Anatomy of an AAA Non-Blocky 3D Minecraft Weapon

Standard Minecraft swords are flat 16×16 extruded sprites. High-end 3D RPG weapons (*True Excalibur*, *Requiem of the Ninth Abyss*, boss drop relics) achieve a forged fantasy look with **18–55 elements** using 5 key techniques:

1. **Multi-Layer Beveled Blade:**
   - **Central Spine (Fuller):** Narrower, slightly thicker cuboid (`thickness: 0.7–1.0 px`) running down the blade center, textured with metallic sheen or glowing rune channels.
   - **Cutting Edge Bevels:** Slightly thinner (`0.25–0.4 px`) wider cuboids or angled edge strips rotated `22.5°`/`45°` at the tip to create a razor spear-point instead of a blunt square end.
   - **Notches / Serrations:** Use thin alpha-cutout planes along the outer edge for curved flames, jagged demonic teeth, or scythe hooks.
2. **Sculpted Crossguard & Ricasso (Focal Anchor):**
   - Build crossguards from **symmetrical mirrored angled wings** (`±22.5°` or `±45°`) framing a central gemstone, skull, or emissive arcane core.
   - Add small collar rings (`inflate` or slightly larger cuboids) where the blade meets the guard and where the grip meets the pommel so transitions never look glued together.
3. **Ergonomic Wrapped Hilt & Counterweight Pommel:**
   - Octagonal or diamond-rotated (`45°`) grip shaft (`1.2–1.5 px` wide) with diagonal leather-wrap texture bands.
   - Distinct flared or crystal-tipped pommel at the base for visual balance.
4. **Floating / Detached Arcane Accents (Staves, Grimoires, Boss Relics):**
   - Surround staff heads or scythe blades with rotated rune rings, floating shards, or twin crescent blades hovering `0.5–1.5 px` off the shaft on an emissive texture layer.
5. **Strict Element Budget for Server Performance:**
   - Normal RPG weapon: **15–35 cubes/planes**.
   - Legendary Boss Relic / Scythe / Greatstaff: **35–65 cubes/planes** (avoid > 90 elements per item to keep FPS silky in crowded multiplayer hubs).

---

## 2. Weapon Archetype Recipes

| Weapon Type | Typical Length (Blockbench units) | Key Non-Blocky Trick |
|---|---|---|
| **Greatsword / Claymore** | `26–36` units | 3-part tapered blade + `45°` spear tip + swept winged crossguard + glowing fuller groove |
| **Katana / Odachi** | `24–34` units | Subtle 2–3 segment curve (`3° → 6° → 9°` pitch per blade segment) + circular `45°`-layered tsuba guard + tassel plane on pommel |
| **Battleaxe / Greataxe** | `24–32` units | Curved crescent axe head built from 3 angled wedge plates + alpha-cutout curved cutting edge + rear spike |
| **War Scythe / Halberd** | `30–42` units | Long `45°`-rotated pole + 3-segment sweeping curved scythe blade (`-22.5° → -45° → -67.5°`) + glowing rune ribbon |
| **Arcane Staff / Scepter** | `28–38` units | Twisted/angled upper prongs cradling a `45°`-tilted floating emissive crystal + orbiting thin halo ring |
| **Colossal Warhammer** | `26–34` units | Chamfered octagonal hammer head (`45°` bevel plates) + glowing lava/rune core recessed inside iron bands |

---

## 3. Java Block/Item Export & Display Presets (Paper 26.3 / Oraxen)

> **Java Item JSON Rotation Constraint:** Standard vanilla Java item models (`models/item/*.json`) only allow element rotations of **`-45`, `-22.5`, `0`, `22.5`, `45`** on a **single axis** per element! (Minecraft 1.21.4+ / 26.x relaxed some limits, but sticking to `±22.5° / ±45°` single-axis rotations guarantees **100% compatibility** across every vanilla client and Oraxen pack compiler.)

### Recommended `display` Block Starting Presets (synced with `bbmodel_studio.py: DISPLAY_PRESETS`)
- **Explicit `grip` group required:** Always name the wrapped handle bone/cube `grip` (or `handle`/`wrap`, `>= 4u` long). Run `bbmodel_studio.py export-java --auto-grip` to center `translation.y` cleanly into the hand anchor.
- **Native Emissive (`light_emission`):** Vanilla 1.21.4+/26.3 ignores `*_e.png`. `export-java` automatically sets `"light_emission": 15` on `glow_*`/`*core*`/`*eye*`/`*emissive*` elements.
- **3-Tier Razor Blade Taper (`--tier weapon_hd`):** Spine `1.0–1.4u` → beveled body `0.4–0.6u` → razor cutting edge & tip **`0.0–0.2u` alpha-cutout plane** with `0.3–0.6u` collar overlaps (prefix intentional floaters `float_`/`orbit_`/`halo_`).

| Preset | `thirdperson_righthand` | `firstperson_righthand` | `gui` |
|---|---|---|---|
| **`spear_melee`** | rot `[0, 90, 0]`, tr `[0, 2.0, 1.5]`, scl `[1.10, 1.22, 1.10]` | rot `[-10, 88, 12]`, tr `[2.4, 1.5, -0.8]`, scl `[0.78, 0.86, 0.78]` | rot `[0, 0, -45]`, scl `[0.56, 0.56, 0.56]` |
| **`spear_ranged`** | rot `[0, 90, 0]`, tr `[0, 2.2, 1.6]`, scl `[1.12, 1.25, 1.12]` | rot `[-10, 88, 12]`, tr `[2.4, 1.5, -0.8]`, scl `[0.78, 0.86, 0.78]` | rot `[0, 0, -45]`, scl `[0.56, 0.56, 0.56]` |
| **`sword`** | rot `[0, -90, 0]`, tr `[0, 3.5, 1.0]`, scl `[1.0, 1.0, 1.0]` | rot `[0, -90, 20]`, tr `[1.6, 2.6, 0.8]`, scl `[0.78, 0.78, 0.78]` | rot `[0, 0, -45]`, scl `[0.65, 0.65, 0.65]` |
| **`greatsword`** | rot `[0, -90, 0]`, tr `[0, 4.0, 1.2]`, scl `[1.22, 1.28, 1.22]` | rot `[-4, -88, 22]`, tr `[2.2, 2.0, 0.4]`, scl `[0.76, 0.80, 0.76]` | rot `[0, 0, -45]`, scl `[0.56, 0.56, 0.56]` |
| **`katana`** | rot `[0, -90, 0]`, tr `[0, 3.5, 1.0]`, scl `[1.08, 1.12, 1.08]` | rot `[-6, -90, 24]`, tr `[2.0, 2.4, 0.5]`, scl `[0.78, 0.82, 0.78]` | rot `[0, 0, -45]`, scl `[0.60, 0.60, 0.60]` |
| **`scythe`** | rot `[0, 90, 0]`, tr `[0, 2.5, 1.4]`, scl `[1.18, 1.24, 1.18]` | rot `[-8, 86, 16]`, tr `[2.6, 1.4, -0.6]`, scl `[0.72, 0.78, 0.72]` | rot `[0, 0, -45]`, scl `[0.52, 0.52, 0.52]` |
| **`staff`** | rot `[0, 90, 0]`, tr `[0, 1.8, 1.2]`, scl `[1.08, 1.16, 1.08]` | rot `[-6, 90, 10]`, tr `[2.2, 1.8, -0.4]`, scl `[0.75, 0.80, 0.75]` | rot `[0, 0, -45]`, scl `[0.56, 0.56, 0.56]` |
| **`axe`** | rot `[0, -90, 0]`, tr `[0, 3.2, 1.0]`, scl `[1.10, 1.10, 1.10]` | rot `[0, -90, 18]`, tr `[1.8, 2.2, 0.6]`, scl `[0.78, 0.78, 0.78]` | rot `[0, 0, -45]`, scl `[0.62, 0.62, 0.62]` |

### Mandatory Display QA (`display-sheet`)
Always run `python3 scripts/bbmodel_studio.py display-sheet model.json --out renders/display_qa.png --preset <preset>` and visually inspect:
1. **`firstperson_righthand`:** center crosshair occlusion badge reads **`CLEAR`** (`<12%`).
2. **`thirdperson_righthand`:** grip sits inside the 1.8-block player's right fist with intended reach.
3. **`gui`:** clean diagonal silhouette with margin inside the inventory slot (or swap to a crisp 2D icon via `item_model` `display_context: gui`).

### Paper 26.3 / Oraxen / ItemsAdder Integration Path
- **Oraxen / ItemsAdder:** Place exported `.json` in `assets/<ns>/models/item/`, `.png` in `textures/item/`, and register item YAML.
- **Vanilla Paper 26.3 (`item_model` component):** Works natively with **zero OptiFine/CIT needed** via the `minecraft:item_model` item component, supporting `light_emission: 15`, animated `.mcmeta` textures, and `select`/`condition` (`gui` vs in-hand) switching!
