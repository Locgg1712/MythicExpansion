# Art Conventions for Mixed-Spec Projects

## Scope

Use these rules when a project contains assets in different styles, formats, and texture sizes. They establish a consistent way to judge such assets without binding the skill to a specific directory, project name, or existing file, so the conventions can travel with the skill to another workspace.

## Confirm Per Asset, No Global Resolution

Mixed-spec projects usually contain:

| Asset form | Example spec (illustrative, not a default) | What matters |
|---|---|---|
| Vanilla-style item or block sprite | 16×16 or 32×32 pixel image | Silhouette, clusters, tiling, pixel density |
| Block atlas or high-resolution material | Geometry in block units, texture may be 128×128 or larger | Geometry units are not bitmap size |
| Character, equipment, weapon | Different sizes and proportions per part | Keep each asset's spec, density, and viewing distance |
| Free-form or non-MC target | Format, style, and resolution set by the goal | Do not apply all Minecraft rules by default |

Principles:

- Confirm asset type, target style, purpose, existing spec, and typical viewing conditions first.
- Do not force 16×16 onto every model, character, weapon, or atlas.
- Do not auto-resize, crop, or repaint existing high-resolution assets.
- Do not flatten legitimate resolution and detail differences between asset types in the name of "consistency".
- Keep pixel density and detail scale reasonably consistent within one asset or a matched set.

## Where 16×16 Applies

Treat 16×16 as a common choice for vanilla-style Minecraft items and block sprites, or as a constraint the user explicitly sets. It does not automatically apply to:

- Generic models.
- High-resolution character or weapon textures.
- Existing multi-resolution atlases.
- Hytale or other non-MC targets.
- New assets that must match an existing high-resolution series.

Even at 16×16, prioritize silhouette, color clusters, and shading over blaming resolution for a lack of detail.

## Texture Count and Resolution Follow the Budget

Set no global default count, and do not merge for the sake of a tidy file list. Compute required pixels from part surface area and target density, then decide the count and sizes.

- Occupancy above 85% means crowded; below 55% means waste or a wrong split.
- The primary identity (face, front pattern, nameplate) needs its own space and should not compete with secondary parts in one image.
- One image equals one material family plus one viewing-distance tier; no more than 3 major material families per image.
- Existing high-resolution atlases are not downgraded by new assets; new assets set density from their own viewing conditions.
- Counts and sizes may differ within a series, but same-tier parts should sit at similar pixel density.

Use common power-of-two sizes to avoid sampling and padding problems from non-standard dimensions. When density is insufficient, add images or size rather than compressing detail into a smaller canvas.

## Where Style Rules Apply

- Apply vanilla Minecraft rules in full only when the user asks for vanilla fit, the series needs matching, or the asset clearly belongs to that style.
- For non-MC assets, borrow only general principles: silhouette, visual hierarchy, material organization, motion readability, and detail budget.
- Do not import another project's signature palette, fixed light direction, or series decoration language.
- When an existing asset already has its own style, new advice should respect its color, proportion, material, and animation setup.

## Review Conditions

Choose review conditions by purpose instead of relying on one large static view:

- Items and held objects: actual size, silhouette, transparent regions, common held angles.
- Blocks: single tile and tiled field, repetition, seams, directionality.
- Entities and characters: six orthographic views, four perspectives, group semantics, occluded faces, key poses, series proportion.
- Animation: key poses, game states, loop seams, primary vs secondary motion.
- High-resolution atlases: material scale and density consistency, not pixel count.
- Rigged or multi-part assets: complete the view matrix and pose re-check per [Multi-View Validation](validation-protocol.md).

Zooming in is useful for finding pixel-structure problems, but final quality must be judged under actual viewing conditions.

## Precedence

When rules conflict, resolve in this order:

1. The user's explicit art request for this asset.
2. The established art setup of the specific series or existing asset.
3. The mixed-spec conventions in this file.
4. General art principles.

When intentionally departing from common Minecraft style, still keep recognition, real-scene readability, and internal consistency under review.

## Project Checklist

- [ ] Are asset type, purpose, style, and existing spec confirmed?
- [ ] Is 16×16 or any single palette avoided as a global rule?
- [ ] Are existing high-resolution atlases and character assets kept at their proper scale?
- [ ] Are Minecraft rules applied only where appropriate?
- [ ] Are new suggestions compatible with the series' material, proportion, and animation character?
- [ ] Is the asset reviewed under actual use conditions rather than only in a zoomed static view?
- [ ] Are texture count and resolution derived from surface area and target density?
