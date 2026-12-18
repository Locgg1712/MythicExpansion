# MythicMobs 5.3.3: Premium vs Free
Reference jar: official free build (reference/MythicMobs-5.3.3-free.jar), SHA-256 0b585371e732bcdc6e78e89767a157a82376bb6393a3c8bf55857ca512a8d2cf.
The Premium build is NOT redistributed here (proprietary). Hash of the analysed Premium jar: SHA-256 d742f4af1cd73f94c4d8d448bd9bdc5c5a7939824b7a136b3675bf5802fe0b3c (14,402,012 bytes).

## Diff
9197/9203 files are byte-identical. No malware found.
Added: `io/lumine/mythic/utils/CarsonJF.class` (flag making `isVolatile()` true), `META-INF/maven/io.lumine/Mythic-Dist-Premium/*`, `module-info.class`. Two classes carry a leak watermark annotation, no behavioural change.

## Premium-gated (32 isVolatile sites)
Math/variables in placeholders, MetaSkill params, origin override, targeter conditions, custom damage types/modifiers, scaling equations, chainMissile, raytrace, raytraceTo, pasteSchematic, weReplace, bounce/hitConditions, AI goals doNothing/fleeConditional/nearestConditionalTarget, `premium` condition, GUI menus/editors.
MythicExpansion reimplements these independently via `mx*` identifiers.
