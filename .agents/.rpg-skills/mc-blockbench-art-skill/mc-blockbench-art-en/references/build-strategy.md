# Build Strategy: Block Stacking and Structure Decomposition

## Purpose

Two build methods, chosen by scale rather than habit:

- **Small assets, complex shape, few parts**: stack small blocks on one shared voxel unit, and build depth from height offset, projection, and value separation.
- **Large assets, characters, creatures, complex structures**: decompose and write the analysis down first, then build each sub-structure to the small-asset standard, then assemble.

Both methods share one voxel scale, one chamfer specification, and one texture discipline. The only difference is whether you split before stacking.

## Decide by Scale

The criterion is the model's longest edge in voxels — not real-world size, not polygon count.

| Longest edge (voxels) | Sub-structures | Method | Note |
|---|---|---|---|
| ≤12 | 1 | Single stacking pass | Small props, trims, single-piece weapons |
| 13–32 | 2–4 | Light decomposition | Small creatures, vessels, composite props |
| 33–64 | 5–10 | Three-level decomposition | Characters, mid-size creatures, equipment sets |
| >64 | 10+ | Zoned pipeline | Large characters, mounts, scene rigs |

Splitting below 13 voxels fragments the form. Stacking above 32 in one pass loses proportion, occlusion, and texture budget for certain.

## Four Design Layers

Settle all four before the first block drops:

1. **Style tier**: voxel scale and refinement level, applied to the whole model.
2. **Silhouette and proportion**: overall outline, head-to-body ratio, mass distribution.
3. **Part shape**: what each part looks like, where its curves run.
4. **Block implementation**: last, decide how many blocks express it.

**Do not touch the next layer until the current one is settled.** The most common failure is sizing blocks while still deciding proportions, which leaves proportion to chance and local detail to drift.

---

## Small Assets: Block Stacking

### One Voxel Scale

Feature scale means the geometric mean of a single block's width, height, and depth. A model gets exactly one.

| Tier | Feature scale | Reference block count | Use |
|---|---|---|---|
| Coarse | ≥2.0 | 100–400 | Distance reading, chibi, silhouette-led |
| Standard | 1.3–1.6 | 400–900 | Mainstream, holds up at close range |
| Fine | 1.0–1.2 | 900–2500 | Close-up, display pieces |

- No part may fall below one third of the model's median feature scale.
- One area far finer than the rest reads as "a high-res image pasted on a rough body" — style fracture.
- Faces may be finer than the body, typically 0.45–0.7 of the median, but only if the whole model shares one tier.
- Block counts are reference ranges, not targets. Small assets should satisfy layer count and height offset first; stop when the layers read, do not pad with dead blocks.

### Layered Stacking

Treat the form as a stack of horizontal slices, each one a pixel silhouette:

- Draw each slice's outline before deciding its height.
- Every slice must be closed: no floating blocks, no internal cavities, no single-block bridges.
- Step each slice in or out by one voxel to create terraces, projection, and interlock.
- Small assets usually need 3–8 slices at 1–2 voxels each; fewer reads as a flat card.
- At least 60% of the silhouette edge should be formed by two or more layers. A one-layer edge is a sheet from any angle.

### Four Sources of Depth

In order of importance:

1. **Height offset**: a main face needs at least three depth layers at 0, 1, and 2 voxels. This is the primary source.
2. **Projection**: grooves, eaves, overlaps, and overhangs creating self-shadow.
3. **Value separation**: 3–4 steps between stacked layers, or they collapse into one mass.
4. **Material zoning**: different materials get different color clusters and edge hardness.

Color is not the main tool for depth. Painted pattern alone leaves the form flat.

### Surface Relief

- A main face must not be one uninterrupted plane; give it at least two structural undulations.
- Relief follows material: metal takes hard steps and folded edges, cloth takes soft overlapping sheets, stone takes blocky bumps and chipped corners.
- Relief needs a structural reason: parting lines, panel seams, rivets, wear zones, openings.
- Flat zones whose information is already carried by texture get no meaningless bumps, or they become noise.

### Edges and Chamfers

- Removing one level of corner blocks is usually enough for a small asset; do not apply the large-model 3-2-1 sequence.
- No bevels thinner than one voxel; express those with texture instead.
- No multi-level chamfers on small assets — they fragment fast.

### Sheet Structures

Cloth panels, hair sheets, feathers, banners, and capes are surfaces rather than volumes, so they may be thinner than one voxel (commonly 0.1–0.5). Conditions:

- Content on both sides: outer face, inner face, and edge must all read.
- Not load-bearing for the silhouette: a sheet cannot be the only structure holding the outline.
- Offset in depth: adjacent sheets stagger 0.2–0.5 and rely on value separation to read front-to-back.
- Limited count: past 8 sheets that still fail to read, switch to one panel plus texture instead of adding more.

### Faceting (Advanced)

Stepping is not the only way to build a curve. Close-up characters can use many small blocks with slight angular differences to form a continuous surface — faceting:

- Each block differs from its neighbor by 1°–10°, so the arc comes from angle, not only from offset.
- Each block gets a different value, producing the illusion of cloth folds or skin transitions.
- Fits non-vanilla, close-up characters that need a rounded silhouette; vanilla Minecraft style stays axis-aligned and stepped.
- Never mix faceting and stepping on the same outline, or half the model looks carved and half looks like bricks.

### Small-Asset Check

- Is there exactly one voxel scale?
- At least 3 slices, with most of the edge formed by two or more layers?
- Three depth layers at 0/1/2 on the main face?
- At least 3 value steps between stacked layers?
- Any single area that is far finer than the rest?
- Do sheet structures have inner faces, and are they free of silhouette duty?

---

## Large Assets: Structure Decomposition

### Why Split

Stacking a 32+ voxel model in one pass loses three things at once: proportion control, occlusion order, and texture budget. Once split, each sub-structure is accepted on its own, so errors stop accumulating until the end.

### Cut Along Four Axes

| Axis | Cut | Purpose |
|---|---|---|
| Motion | Along joints | Posing and animation |
| Material | Along material boundaries | One material family per image |
| Occlusion | Along front-to-back layers | Inner/outer order, no interpenetration |
| Production | Along units that can be finished alone | Per-part acceptance |

Cutting only along "parts that look separate" leaves cross-group blocks at joints and cross-image UVs at material boundaries.

### Write the Split Table First

Decomposition is not a mental act. Put it in a table:

| Sub-structure | Parent | Blocks | Feature scale | Material family | Texture slot | Visual weight | Order |
|---|---|---|---|---|---|---|---|
| head | neck | 24 | 1.4 | skin | face | high | 1 |
| front hair | head | 18 | 1.2 | white hair | hair | high | 2 |
| torso | pelvis | 20 | 1.5 | cloth | body | mid | 3 |

Visual weight is how much the part contributes to overall recognition. High-weight parts get pixels first, get reviewed first, and get fixed first.

### Three Levels of Granularity

- **L1 primary masses**: no more than 7. Head, torso, pelvis, upper arm, forearm, thigh, shin.
- **L2 secondary**: 0–6 under each primary. Joints, equipment, hair groups, collars, skirt panels, capes.
- **L3 detail**: few. Trims, fasteners, emblems, glow pieces.

Granularity tests:

- A sub-structure should be describable in one sentence and map to one motion or one material.
- Sub-structures connect through only one or two mating faces.
- A single sub-structure should not exceed 25% of total blocks. Above that, either the split is too coarse or it is a model of its own.
- Two parts that always move together, share one material, and share one texture slot should merge. Do not split just to look detailed.

### Per-Part Workflow

Every sub-structure runs the small-asset loop, no skipping:

1. Block out with 3–5 blocks; check proportion and footprint.
2. Refine with layered stacking; round per the curvature specification.
3. Render four views plus a 25% thumbnail; pass the three checks.
4. Texture the part alone; confirm density and material read.
5. Enter the group only after the part passes.

Parts that enter the group before passing are the main source of late rework — the error hides behind assembly occlusion until a new angle exposes it.

### Assembly

- **One scale**: every sub-structure shares one voxel scale; nothing suddenly gets finer.
- **Overlap mating faces**: 0.5–1 voxel of depth overlap prevents black seams and light leaks.
- **Joint clearance**: 0.2–0.5 voxel gap where parts rotate, to avoid interpenetration.
- **Occlusion order**: build inner first, outer last; the outer layer overlaps the inner by 0.2–0.5 so no angle exposes a hollow.
- **Re-measure proportion**: after assembly, re-measure head ratio, shoulder width, leg length, arm length. Do not trust per-part numbers.
- **Re-check silhouette**: shrink the whole model to 25% and confirm it still reads as one character, not a pile of parts.

### Character Proportion Bands

These are the common bands for realistic-to-heroic proportions, not vanilla Minecraft rules. Chibi sets its own numbers but must stay internally consistent.

| Measure | Band | Note |
|---|---|---|
| Total height | 20–40 voxels | Below 20 the face will not fit; above 40 the block language dissolves |
| Head height / total | 0.15–0.20 | Heroic; chibi can reach 0.30–0.40 |
| Leg length / total | 0.44–0.56 | Below reads short, above reads floating |
| Arm length / total | 0.34–0.46 | Fingertips land between hip and knee |
| Shoulder span / head width | ≥1.8 | The torso reads because arms clear it, not because the chest is wide |
| Hip width / shoulder span | 0.50–0.85 | |
| Waist width / hip width | ≤0.95 | Waist comes from a narrower segment, not global scaling |
| Limb thickness / total | 0.07–0.16 | Below reads as a scaffold, above reads as a doll |
| Minimum edge of any feature | ≥2 voxels | For volumetric features; cloth and hair sheets follow the sheet rules instead |

Proportion is for the eye, not for the formula. When the numbers pass but the shape looks wrong, change the shape and record the new ratios — never argue the eye down.

### Decomposition Self-Check

- Does the split table cover parent, block count, material, texture slot, and visual weight?
- Does every sub-structure render alone and pass the three checks?
- Does any sub-structure exceed 25% of the total?
- After assembly, are there new seams, interpenetrations, or occlusion errors?
- Does the whole model still use one voxel scale?
- At 25%, does it still read as one object?

---

## Interface with Grouping and Texturing

- One L2 sub-structure maps to one texture slot; a cross-image part must be declared.
- One material family maps to one image; no sub-structure mixes two families.
- The two highest-weight parts claim pixels first; the rest follow the budget.
- Renaming, splitting, or merging sub-structures requires updating texture slots and UV regions in the same pass.

## Common Failures

| Symptom | Cause | Fix |
|---|---|---|
| Model reads as a pile of parts | Decomposed but never assembled-checked | Shrink to 25% and re-check outline and proportion |
| Parts missing or hollow from some angles | No mating overlap, wrong occlusion order | Overlap 0.5–1 voxel, build inner first |
| Face fine, body coarse | Local over-detailing | Unify the tier or raise the whole model |
| Half-carved, half-brick | Faceting mixed with stepping | One language per outline |
| Depth comes from pattern, form stays flat | Value only, no height offset | Add 0/1/2 depth layers first |
| Stacked sheets blur together | Insufficient value separation | 3–4 steps between adjacent layers |
| Joints interpenetrate when posed | No clearance, or pivot away from the joint | 0.2–0.5 gap, pivot on the joint |
| Textures get tighter every round | Split granularity and texture slots disagree | Return to the split table and re-cut slots |

## Sources

- [Blockbench: Minecraft Style Guide](https://www.blockbench.net/wiki/guides/minecraft-style-guide)
- [Blockbench: Bedrock Modeling and Animation](https://blockbench.net/wiki/guides/bedrock-modeling/)
- [How to Draw Voxel Art](https://artstyles.com/guides/how-to-draw-voxel-art-style): stepped silhouettes, detail built into masses, layered lighting
- [How to Create Voxel 3D Models](https://www.tripo3d.ai/zh/blog/how-to-create-voxel-3d-models): consistent block scale, clustered color planes, deliberate low-resolution detail
- [Blender voxel-style guide](https://www.skill4agent.com/zh/skill/arjun988-blender-skills/voxel-style): grid snapping, stepped silhouettes, modular pieces
- [Voxel Character Style spec](https://github.com/Jovinull/veldwake/blob/main/docs/audiovisual/CHARACTER_STYLE.md): total height range, proportion bands, minimum feature size
