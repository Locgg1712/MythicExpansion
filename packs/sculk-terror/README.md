# The Sculk Terror — Boss Only Pack (Zero-Premium)

Gói boss **The Sculk Terror** (lấy cảm hứng từ *Sculk Souls Boss*) vận hành hoàn toàn trên **MythicMobs Free + MythicExpansion + BetterModel (MIT)** — **không phụ thuộc** MythicMobs Premium hay ModelEngine.

> **Phạm vi gói (Scope):** **Boss Only Pack** — chỉ bao gồm boss, 17 chiêu thức, 3 trạng thái model biến hình, 7 model VFX, gói âm thanh `.ogg` 4 lớp, spline camera mở đầu tùy chọn và 2 vật phẩm liên quan trực tiếp đến boss (`SculkTerrorSummoner`, `SculkTerrorTrophy`). Không bao gồm bộ giáp hay vũ khí class cho người chơi.

---

## Kiến trúc Zero-Premium

| Thành phần cũ (Premium / trả phí) | Thay thế trong gói này (100% Free / MIT) |
| :--- | :--- |
| MythicMobs Premium (`$[...]`, AI goals, raytrace, boss phase) | **MythicMobs Free** + **MythicExpansion** (`mxBossPhase`, `mxBossThreat`, `mxDamage`, `mxDash`, `mxRaytraceTo`, `mxVfx`, `mxCamera`, `mxMath`, `mxExpr`, `mxTeleport`, `mxDoNothing`, `mxMeleeIf`, `mxMoveIf`, `mxNearestIf`, `@mxEntitiesInRadius`) |
| ModelEngine R4 (`meg`, `subhitbox`, `bodyclamp`) | **BetterModel** (Free / MIT) + `mxVfx` named slots (`action=close` dọn sạch khi chết/despawn) |
| Particle spam mờ | 7 model VFX 3D riêng biệt + fallback particle an toàn nếu thiếu BetterModel |
| Audio vanilla lặp lại | **24 file `.ogg` Vorbis 4 lớp** tổng hợp bằng Python, tách biệt **Whiff/Whoosh SFX** và **Hit Confirm SFX** |

### Chế độ Giảm Hiệu Ứng (Reduced-Effects Toggle)
Biến caster `sculk_reduced_fx` mặc định là `0` (bật đầy đủ VFX phụ & camera `mxCamera`). Đặt thành `1` để **bỏ qua** burst trang trí và cutscene camera, nhưng **giữ nguyên 100%** telegraph (`telegraph_pillar`, `laser_channel`, `dig_cue`), hitbox, sát thương và âm thanh cốt lõi:
```text
/mm mobs setvar TheSculkTerror sculk_reduced_fx 1
```
*(hoặc chỉnh trực tiếp giá trị mặc định trong `SculkTerrorBoss.yml`.)*

---

## Ba Model Boss & Bảy Model VFX

- **Phase 1 (100%–55% HP):** `sculk_terror`
- **Phase 2 (55%–15% HP):** `sculk_terror_p2`
- **Overload (≤15% HP):** `sculk_terror_overload`
- **VFX Models (7):** `sculk_claw_marks` (`claw_rake`), `sculk_spin_slash` (`slash_360`, `ribbon_beam`, `dash_arc`), `sculk_emerging_spikes` (`telegraph_pillar`, `spike_erupt`), `sculk_spike_crater` (`laser_channel`, `crystal_forest`), `sculk_table_flip_rocks` (`table_flip`, `serious_flip`), `sculk_dig_fx` (`dig_cue`, `dig_erupt`), `sculk_dimensional_rift` (`rift_burst`, `rift_shatter`).

---

## Bảng Đồng Bộ 27 Animation & 17 Chiêu Thức (20 TPS Single Combat Clock)

| Clip / Chiêu | Thời lượng | Mốc chính (hit / event) | VFX liên kết |
| :--- | :---: | :--- | :--- |
| `spawn` | 50t | hit 26t | `sculk_claw_marks:claw_rake` |
| `idle` / `idle_phase2` / `walk` / `run` | loop | sync 40t | — |
| `wide_scratch` | 24t | hit 12t | `sculk_claw_marks:claw_rake` |
| `kick` | 20t | hit 10t | `sculk_dig_fx:dig_erupt` |
| `dig` | 28t | dive 14–18t | `sculk_dig_fx:dig_cue` |
| `dig_emerge` | 24t | erupt 10t | `sculk_dig_fx:dig_erupt`, `sculk_emerging_spikes:spike_erupt` |
| `grab` | 32t | seize 14t, slam/bite 24t | `sculk_claw_marks:claw_rake` |
| `scratch_dash` | 26t | hit 14t | `sculk_claw_marks:claw_rake`, `sculk_spin_slash:dash_arc` |
| `slam_sweep` | 30t | slam 15t, sweep 21t | `sculk_claw_marks:claw_rake`, `sculk_spin_slash:slash_360` |
| `table_flip` | 36t | telegraph 0–16t, heave 20t | `sculk_emerging_spikes:telegraph_pillar` → `sculk_table_flip_rocks:table_flip`, `sculk_emerging_spikes:spike_erupt` |
| `echo_howl` | 36t | charge 0–16t, beam 18t | `sculk_spin_slash:ribbon_beam` |
| `spin_slash` | 24t | windup 0–8t, hit 10t | `sculk_spin_slash:slash_360` |
| `dig_combo` | 40t | hits 16t & 28t | `sculk_dig_fx:dig_cue/dig_erupt`, `sculk_claw_marks:claw_rake` |
| `double_slash` | 28t | hits 10t & 18t | `sculk_claw_marks:claw_rake` |
| `double_slam_smash` | 36t | hits 14t & 24t | `sculk_emerging_spikes:spike_erupt` |
| `slam_bite` | 28t | lunge chomp 15t | `sculk_claw_marks:claw_rake` |
| `slam_bite_combo` | 44t | whips 12t & 22t, bite 32t | `sculk_claw_marks:claw_rake` |
| `slam_dash` | 44t | leap 14t, dive slam 30t | `sculk_emerging_spikes:telegraph_pillar/spike_erupt`, `sculk_table_flip_rocks:table_flip` |
| `serious_table_flip` | 52t | lasers 18t, crystal forest 32t | `sculk_spike_crater:laser_channel` → `sculk_spike_crater:crystal_forest`, `sculk_table_flip_rocks:serious_flip` |
| `roar_of_the_deep` | 48t | shockwave 22t | `sculk_dimensional_rift:rift_burst`, `sculk_spin_slash:ribbon_beam` |
| `phase2_transition` | 50t | chain burst 20t, halo 26t | `sculk_dimensional_rift:rift_burst` + đổi sang `sculk_terror_p2` |
| `stagger` | 24t | posture break knee drop | — |
| `overload_enrage` | 40t | crimson surge 24t | đổi sang `sculk_terror_overload` |
| `death` | 64t | skyward 24t, rift 44t, collapse 64t | `sculk_dimensional_rift:rift_shatter` + đóng toàn bộ slot `mxVfx` |

---

## Cài đặt & Lệnh Kiểm Thử

1. Copy file vào server Paper (1.21.4+ / 26.x) đã cài **MythicMobs Free**, **MythicExpansion**, và **BetterModel**:
   - `MythicMobs/Mobs/SculkTerrorBoss.yml` → `plugins/MythicMobs/Mobs/`
   - `MythicMobs/Skills/SculkTerrorSkills.yml` → `plugins/MythicMobs/Skills/`
   - `MythicMobs/Items/SculkTerrorItems.yml` → `plugins/MythicMobs/Items/`
   - `MythicExpansion/cinematics/sculk_terror_cinematics.yml` → `plugins/MythicExpansion/cinematics/` *(tùy chọn — chỉnh lại tọa độ đấu trường của bạn; nếu muốn thêm camera Phase 2, tách block chú thích ở cuối file thành `sculk_terror_phase2.yml` vì `CinematicEngine` đọc 1 path/file)*
   - `resourcepack/` → gộp vào server resource pack (định dạng `pack_format: 46`, `supported_formats: 46–75`).
   - File `.bbmodel` của 3 model boss và 7 model VFX đặt vào `plugins/BetterModel/models/`.
2. Reload và triệu hồi boss:
   ```text
   /bm reload
   /mx reload
   /mm reload
   /mm mobs spawn TheSculkTerror
   ```
3. Tái tạo audio pack (tùy chọn):
   ```bash
   python3 packs/sculk-terror/generators/build_sculk_terror_audio.py
   ```

---

## Trạng thái Xác thực (Trung thực)

- **Đã kiểm tra tĩnh:** cú pháp YAML (`yaml.safe_load`), đối chiếu toàn bộ event `sculk_terror:*` trong `SculkTerrorSkills.yml` với `sounds.json`, đủ 24 file `.ogg` Vorbis hợp lệ qua `soundfile.info` / `ffprobe`, đúng schema `CinematicEngine` và các mechanic thật của `MythicExpansion` (`MythicMobsComponentRegistrar.java`, `MxVfxMechanic.java`, `AiAndBossEngine.java`, `RaytraceEngine.java`, `MxCommonMechanics.java`).
- **Chưa kiểm tra runtime:** gói **cần kiểm thử trực tiếp trên server Minecraft Paper 1.21.4+/26.x** kèm MythicMobs Free + MythicExpansion + BetterModel 3.9+ để xác nhận chuyển model `model{mid=...;r=true}` lúc đổi phase, hitbox, nhịp hình-tiếng in-game và hướng nhìn `mxCamera` theo tọa độ đấu trường thật.

*(English note: Static YAML, sound cross-references, and all 24 Vorbis `.ogg` files are validated locally; live runtime verification on Paper 1.21.4+/26.x with MythicMobs Free, MythicExpansion, and BetterModel is still required.)*
