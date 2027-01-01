# Amethyst Spear — Anime RPG Class Pack (MythicMobs Free + BetterModel + ItemsAdder)

Bộ class pack nguyên bản lấy cảm hứng từ **Minecraft Anime RPG Class Pack 07 | AMETHYST SPEAR** — chạy hoàn toàn trên **MythicMobs Free + MythicExpansion + BetterModel (MIT)**, **không cần** MythicMobs Premium, ModelEngine, MMOItems hay MythicLib!

Hỗ trợ song song cả **2 chế độ texture/model vũ khí**:
1. **Vanilla Paper 1.21.4+ / 26.3 (`item_model`)** — không cần ItemsAdder!
2. **ItemsAdder 4.x (`contents/amethyst_spear/` + `/iazip`)** — tự động nhận diện qua `ItemsAdderBridge` (optional runtime reflection).

---

## Kiến trúc thay thế (Zero Premium Stack)

| Pack gốc trả phí | Giải pháp độc lập trong nhánh này |
|---|---|
| MythicMobs Premium | **MythicMobs Free** + **MythicExpansion** (`mxDamage`, `mxProjectile`, `mxSkill`, `mxDash`, `mxForm`, `mxVfx`, `@mxEntitiesInRadius`, `@mxBound`) |
| ModelEngine R4 | **BetterModel** (Free / MIT) + `mxVfx` DummyTracker (tự fallback particle tím nếu chưa cài BetterModel) |
| MMOItems / MythicLib | **MythicExpansion Weapon Engine** (`weapons/amethyst_spear.yml`, cooldown/HUD/double-shift/hold-shift) |
| ItemsAdder | **Vanilla `item_model`** HOẶC **ItemsAdder 4.x** (đã kèm sẵn `ItemsAdder/contents/amethyst_spear/`) |

---

## Danh sách 6 kỹ năng (2 dạng Melee ↔ Ranged)

| Thao tác | Kỹ năng | Melee Form | Ranged Form | Cooldown |
|---|---|---|---|---|
| **Giữ Shift (1s)** | **Twin Form** | Đổi sang Ranged + đổi 3D model | Đổi sang Melee + đổi 3D model | 1.0s |
| **LMB** | **Amethyst Strike** | Chém ngang VFX + AoE `AMETHYST` | Ném giáo xoay xuyên mục tiêu | 0.45s / 0.55s |
| **RMB** | **Crystal Lance** | Dash tới + chém chữ X 2 nhịp | Giáo tự tìm mục tiêu + mưa 4 ngọn giáo | 4.0s / 4.5s |
| **Double Shift** | **Violet Tempest** | Liên hoàn 6 đòn chém bão tím | Nhảy lùi trên không + ném giáo nổ | 6.0s / 6.5s |
| **Shift + LMB** | **Shard Breaker** | Nhảy bổ xuống tạo sóng chấn động | Bắn 3 sóng kiếm + 1 sóng cực đại (`VOID`) | 7.0s / 7.5s |
| **Shift + RMB** | **Amethyst Judgment** | Mở kết giới Domain + mưa giáo + giáo khổng lồ giáng xuống | *(Chung)* | 18.0s |

---

## Cách cài đặt trên Paper Server (1.21.4 – 26.3)

1. Build plugin **MythicExpansion**:
   ```bash
   ./gradlew test build
   ```
   Copy `build/libs/MythicExpansion-1.1.0.jar` vào `plugins/`.
2. Copy **MythicExpansion Weapon Config**:
   - `packs/amethyst-spear/MythicExpansion/weapons/amethyst_spear.yml` → `plugins/MythicExpansion/weapons/`
3. Copy **MythicMobs Free Configs**:
   - `packs/amethyst-spear/MythicMobs/Items/AmethystSpearItems.yml` → `plugins/MythicMobs/Items/`
   - `packs/amethyst-spear/MythicMobs/Skills/AmethystSpearSkills.yml` → `plugins/MythicMobs/Skills/`
   - `packs/amethyst-spear/MythicMobs/Mobs/AmethystSpearVfxMobs.yml` → `plugins/MythicMobs/Mobs/`
4. Copy **BetterModel VFX Models**:
   - `packs/amethyst-spear/BetterModel/models/*.bbmodel` → `plugins/BetterModel/models/`
   - Chạy `/bm reload` (nếu đã cài BetterModel).
5. Chọn **1 trong 2** cách cài model 3D vũ khí:
   - **Cách A — Vanilla Resource Pack (không cần ItemsAdder):** Nén thư mục `packs/amethyst-spear/resourcepack/` thành `.zip` và nạp vào `server.properties` hoặc client.
   - **Cách B — ItemsAdder 4.x:** Copy `packs/amethyst-spear/ItemsAdder/contents/amethyst_spear/` → `plugins/ItemsAdder/contents/amethyst_spear/` và chạy `/iazip`.
6. Reload & test trong game:
   ```text
   /mx reload
   /mm reload
   /mx weapon list
   /mx weapon give AmethystSpear
   /mx weapon give AmethystSpear_NoCool
   ```

---

## Công cụ Linux Cloud 3D (`tools/mc3d/bbmodel_studio.py`)

```bash
# Cài môi trường Python cho Linux
./tools/setup-linux-3d-env.sh

# Tạo lại toàn bộ 6 model .bbmodel
python3 packs/amethyst-spear/generators/build_amethyst_spear_pack.py

# Validate model (thay thế bbmodel_validate)
python3 tools/mc3d/bbmodel_studio.py validate packs/amethyst-spear/models/amethyst_spear_melee.bbmodel --tier weapon

# Render ảnh contact sheet đa góc + animation
python3 tools/mc3d/bbmodel_studio.py contact-sheet packs/amethyst-spear/models/amethyst_vfx_colossal_spear.bbmodel --out out.png --anim judgment_fall --times 0.35,0.78,1.10,1.45

# Validate toàn bộ pack (resourcepack, JSON, YAML, cross-ref skill & BetterModel)
python3 tools/mc3d/bbmodel_studio.py validate-pack packs/amethyst-spear
```
