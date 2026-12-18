# Hướng dẫn: tính năng Premium (5.3.3) → MythicExpansion `mx*`

MythicExpansion là bản cài đặt độc lập (không chứa mã Premium). Tên `mx*` không ghi đè built-in của MythicMobs.
Chi tiết hành vi: `BEHAVIORAL_SPECIFICATIONS.md`; cú pháp admin: `ADMIN_GUIDE.md`.

| Tính năng Premium (bị khóa bởi `isVolatile`) | Tương ứng MythicExpansion |
|---|---|
| Math/variables trong placeholder số | `mxMath`, `mxExpr`, `mxExprVar` |
| MetaSkill có tham số | `mxMetaSkill`, `mxSkill` |
| Origin override | `mxOrigin`, `mxSetOrigin` |
| Targeter conditions | `mxFiltered`, `mxEntitiesInRadius`, `mxLocationsInRadius`, `mxEIR`, `mxLIR` |
| Custom damage types/modifiers | `mxDamage`, `mxElementDamage`, `mxDamageModifier`, `mxElementShield`, `mxOnDamaged` |
| Scaling equations (`base`/`v`, `level`/`l`) | cấu hình scaling của plugin |
| `chainMissile` | `mxChainMissile`, `mxChain` |
| `raytrace` / `raytraceTo` | `mxRaytrace`, `mxRaytraceTo` |
| `pasteSchematic` / `weReplace` | `mxPasteSchematic`, `mxWePaste`, `mxFawePaste`, `mxWeReplace`, `mxWorldEditReplace` |
| Projectile bounce / hitConditions | `mxProjectile`, `mxBounceProjectile` |
| AI `doNothing` | `mxDoNothing` / `mxNothing` |
| AI `fleeConditional` | `mxFleeIf` |
| AI `nearestConditionalTarget` | `mxNearestIf` |
| Condition `premium` | `mxPremium`, `mxCapable`, `mxMathCond` |
| Boss phase/threat | `mxPhase`, `mxBossPhase`, `mxThreat`, `mxBossThreat` |
| GUI menu/editor (`/mmmenu`) | GUI editor bất đồng bộ của plugin |

## Cách dùng chung
1. Cài MythicMobs Free 5.14.0 + MythicExpansion trên Paper.
2. Dùng tên `mx*` trong Skills/Mobs YAML (không phân biệt hoa thường).
3. Xem ví dụ trong thư mục `examples/`.

## Giới hạn
Hành vi tương đương về chức năng, không đảm bảo giống từng chi tiết với Premium. Xem `COMPATIBILITY_MATRIX.md`.
