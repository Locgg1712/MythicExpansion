# The Watcher's Shield — Zero-Premium Class Pack

Tái dựng độc lập **Outer Gods Series: The Watcher's Shield** (*The Unblinking Warden of Yog-Sothoth*) theo stack **100% Zero-Premium**:
- **Paper `26.3-278`**, **MythicMobs Free `5.14.0`**, **BetterModel `3.10.0` (MIT)**, **MythicExpansion `3.3.1`**, Vanilla `item_model` (`1.21.4+`) + **ItemsAdder `4.x`**.

## Thành phần gói
- **Vũ khí 3D (`java_block`, `256×256` `3 px/u`):** `eldritch_gauntlet.bbmodel` (`WARDEN` form) & `eldritch_gauntlet_rift.bbmodel` (`RIFT` form).
- **6 BetterModel VFX (`free`, 20 TPS, `<= 20` bones):** `ws_vfx_shields`, `ws_vfx_perihelion`, `ws_vfx_ward`, `ws_vfx_singularity`, `ws_vfx_lurker_beam`, `ws_vfx_awakening`.
- **Âm thanh 4 lớp:** `35` file `.ogg` (`resonance`, `perihelion`, `ward`, `singularity`, `lurker`, `rift`, `awakening`) + `sounds.json`.
- **Đóng gói sẵn:** `resourcepack-final.zip` (45 file, `pack.mcmeta` ở root) & `ItemsAdder.zip` (7 file).

## Cài đặt nhanh
1. Copy `MythicExpansion/weapons/watchers_shield.yml` → `plugins/MythicExpansion/weapons/`
2. Copy `MythicMobs/*` → `plugins/MythicMobs/`
3. Copy `BetterModel/models/ws_vfx_*.bbmodel` → `plugins/BetterModel/models/`
4. Cài `resourcepack-final.zip` (Vanilla) **hoặc** giải nén `ItemsAdder.zip` vào `plugins/ItemsAdder/`. ZIP đã có thư mục `contents/`. Khi dùng ItemsAdder, cần thêm thư mục `sounds/` và `sounds.json` của namespace `watchers_shield` vào gói tài nguyên trước khi chạy `/iazip`.
5. Chạy `/mm reload`, `/bm reload`, `/mx reload` và lấy vũ khí bằng `/mm items get WatchersShield`.

Đọc [kế hoạch khắc phục và kiểm thử](KHAC_PHUC.md) trước khi triển khai. Bản mẫu còn lệch ID âm thanh, thời gian xả Ward và cách tính sát thương theo stack.
