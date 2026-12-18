# Hướng dẫn: tính năng Premium (tham khảo) → MythicExpansion `mx*`

MythicExpansion là bản triển khai độc lập (không chứa mã Premium). Tên `mx*` không ghi đè built-in của MythicMobs.
Chi tiết hành vi: [BEHAVIORAL_SPECIFICATIONS.md](BEHAVIORAL_SPECIFICATIONS.md); cú pháp admin: [ADMIN_GUIDE.md](ADMIN_GUIDE.md).

| Tính năng Premium (tham khảo) | Tương ứng MythicExpansion |
|---|---|
| Math/variables trong placeholder & skill | `mxMath`, `mxExpr`, `mxExprVar`, `<mx.math.*>`, `<mx.var.*>` |
| Math/placeholder trong Item Attributes | `ItemAttributeEngine` (`Attributes.*` / `MythicExpansion.Attributes.*`) |
| Math/placeholder trong Drop Table Amounts | `mxDrop`, `mxMathDrop`, `mxItemDrop` |
| MetaSkill có tham số & kế thừa | `mxMetaSkill`, `mxSkill` (`params`, `defaults`, `inherit`) |
| Origin override & `origin=@targeter` | `mxOrigin`, `mxSetOrigin`, `mxSkill{origin=@...}` |
| Targeter conditions & bounds | `@mxFiltered`, `@mxEntitiesInRadius`, `@mxLocationsInRadius`, `@mxBound` |
| Custom damage types/modifiers | `mxDamage`, `mxElementDamage`, `mxDamageModifier`, `mxElementShield`, `mxOnDamaged` |
| Scaling equations (`base`/`v`, `level`/`l`) | cấu hình `scaling.*` trong `config.yml` |
| `chainMissile` | `mxChainMissile`, `mxChain` |
| `raytrace` / `raytraceTo` | `mxRaytrace`, `mxRaytraceTo` |
| `pasteSchematic` / `weReplace` | `mxPasteSchematic`, `mxFawePaste`, `mxWePaste`, `mxWeReplace`, `mxWorldEditReplace` |
| Projectile bounce / hitConditions | `mxProjectile`, `mxBounceProjectile` |
| AI `doNothing` | `mxDoNothing` / `mxNothing` |
| AI `fleeConditional` | `mxFleeIf` |
| AI `nearestConditionalTarget` | `mxNearestIf` |
| Condition kiểm tra capability | `mxCapable`, `mxPremium`, `mxMathCond` |
| Boss phase/threat (Product Extension) | `mxPhase`, `mxBossPhase`, `mxThreat`, `mxBossThreat` |
| GUI editor (Product Extension) | `/mx` (`mobs`, `items`, `spawners` browse/edit) |

## Cách dùng chung
1. Cài MythicMobs Free 5.14.0 + MythicExpansion trên Paper 26.3.
2. Dùng tên `mx*` trong Skills/Mobs/DropTables YAML (không phân biệt hoa thường).
3. Xem ví dụ trong thư mục `examples/`.

## Giới hạn
Hành vi tương đương về chức năng trên baseline MythicMobs 5.14.0; các khác biệt kỹ thuật được ghi rõ trong [COMPATIBILITY_MATRIX.md](COMPATIBILITY_MATRIX.md).
