---
name: mc-blockbench-art-en
description: Use this skill to plan, improve, or review the art direction of Minecraft mod and Blockbench textures, models, and animations. Covers reference gathering and quality scoring, turnaround comparison, palette, pixel density, shading, material definition, silhouette and proportion, rounding and curvature, voxel layering, block stacking, structure decomposition, faceting, surface relief, grouping, texture-count and atlas allocation, animation timing, key poses, easing, loops, secondary motion, Minecraft style fit, in-game readability, multi-view consistency, and thematic consistency, and requests such as "more polished," "more tactile," "not enough detail," "too busy," "inconsistent style," "parts missing from some angles," "texture turned to mush," "character looks flat," or "model reads as a slab." Execution must go through the Blockbench MCP plugin; if MCP is not connected, prompt the user to enable or install it. It outputs art-direction decisions, practical principles, review checklists, and acceptance verdicts, not general programming tutorials or code.
agent_created: true
---

# MC Blockbench Art Direction and Review

## Purpose

Define refinement as **the clarity and richness of effective information**, not the number of pixels, color steps, voxels, decorative parts, or keyframes. Judge detail by six kinds of information: recognition, structure, material, space, action state, and theme.

Two facts sit alongside that definition: detail has both a floor and a ceiling; and in a block world curves can only be expressed as steps, so **rounding and curvature are themselves effective information** and must not be deleted in the name of "fewer voxels".

Build method follows scale: small, shape-heavy assets are stacked cube by cube on one shared voxel grid, with height offset and projection creating depth; large, structurally complex assets, characters, and creatures are decomposed and written down first, then each sub-structure is built to the small-asset standard and finally assembled.

Use this skill to plan, improve, and review blocks, items, entities, equipment, characters, and their animations. Art judgment is tool-agnostic, but **any actual modeling, texturing, rendering, or export must run through the Blockbench MCP plugin**. Without MCP you may deliver a plan, but you must not claim anything was built or verified.

## Prerequisite: Blockbench MCP

This skill depends on the Blockbench MCP plugin ([jasonjgardner/blockbench-mcp-plugin](https://github.com/jasonjgardner/blockbench-mcp-plugin)). Walk these three steps before starting. Do not skip them, and do not assume the tools work.

### Step 1: Check whether MCP exists

Confirm the session exposes `blockbench`-prefixed tools. The cheapest entry point is `get_capabilities`, which works without an open project and reports:

- Blockbench version and environment (desktop or web).
- Plugin version and build status.
- Whether a project is open (`project` is null or not).

Record the versions; state them in the delivery.

### Step 2: Tell "not connected" from "no project"

Tools that respond but show as disabled usually mean one of three things, not a broken plugin:

- `project` is null: no project open. Create one, or ask the user to open a `.bbmodel`.
- Wrong mode: modeling, painting, and animation live in different modes. Run `list_modes`, then switch.
- Missing selection or arguments: some tools require a selection first.

Rule these out before blaming the environment.

### Step 3: If not connected, prompt to enable or install

Do not silently degrade, and do not fake modeling in prose. Tell the user two things:

1. **Connect**: in the client's MCP or connector settings (WorkBuddy: Settings → Connectors) find Blockbench, enable it, and trust it. If no entry exists, add the server in the MCP config per the plugin README: desktop mode uses local HTTP, headless uses stdio.
2. **Install the plugin**: get it from [github.com/jasonjgardner/blockbench-mcp-plugin](https://github.com/jasonjgardner/blockbench-mcp-plugin), install from file or URL in Blockbench's plugin panel, and restart Blockbench. On desktop, confirm the port is free and the plugin is running.

After installation the desktop app still needs to be open with a project loaded before MCP has anything to operate on.

### Details and troubleshooting

Connection modes (desktop HTTP, headless stdio), the full symptom table, capability mapping, and write safety live in [MCP Setup and Troubleshooting](references/mcp-setup.md).

Three quick self-checks: no tools = not connected; responds but empty project = nothing open; tools stay disabled = wrong mode or missing selection. A blank screenshot is usually not a model problem — check whether the preview is active and the camera faces the model.

## Establish the Task Context

Before giving advice, establish:

- Asset type: item, block, entity, equipment, character, scene part, or animation.
- Function and character: purpose, rarity, weight, material, mood, and theme keywords.
- Viewing conditions: actual display size, expected distance, angle, background, and whether the asset is static or moving.
- Core recognition features: retain a small set of essential traits instead of preloading decoration.
- Style target: vanilla Minecraft fit, series matching, or another explicit style.
- Existing specification: read [project conventions](references/project-conventions.md). Do not impose one resolution or borrow another project's signature palette.

When information is missing and would materially change the advice, ask the most important question first. Otherwise, state the assumption and continue with reusable guidance.

## Before Work: References and the Temp Directory

When building or rebuilding a model, settle "what am I looking at" and "where does everything go" before choosing a build method.

**References**

1. User supplied one: use it directly. Only search further if it clearly lacks views or resolution.
2. None supplied: search for 2D references (turnarounds, model sheets, character design, concept art, pixel art), covering at least front and side, ideally back as well.
3. Score six items 0–2 each: resolution, view coverage, silhouette clarity, color information, structural completeness, style consistency. Adopt only at ≥8 with at least 1 in both "view coverage" and "silhouette clarity"; 6–7 needs more search or manual calibration; ≤5 is rejected.
4. Mismatched or low quality: create freely, led by the user's description and supported by web information. The reference drops to a structural or compositional reference; never copy its shape or palette wholesale.
5. Once adopted, extract structure and proportion only, never pixels. Record proportions, sources, and the adoption rationale in `.temp/notes/ref-review.md`, and compare each render against the reference side by side.

**Directories and naming**

- All process artifacts go under `<workspace>/<project-name>/.temp/`, split into `ref/` (reference copies), `crop/` (crops), `shot/` (process screenshots), `compare/` (side-by-side), and `notes/` (evaluation and proportions).
- Deliverables stay at the project root: the model file, `textures/`, `preview/`. Acceptance views go to `preview/`, process screenshots to `.temp/shot/`; never mix the two.
- Name everything `<kind>_<subject>_<view>_<size>_v<NN>.<ext>`, lowercase ASCII, underscore-separated, no spaces, no Chinese characters, no timestamps. New versions of the same image increment `vNN` instead of overwriting.
- `.temp/` is excluded from delivery but kept for reproducibility.

Scoring tables and the full procedure: [References and Temp Directory](references/reference-intake.md).

## Build a Three-Tier Visual Hierarchy

1. **Silhouette and major color masses**: remain identifiable when reduced, viewed from a distance, or seen in motion.
2. **Structure and material**: communicate volume, part relationships, lighting, and surface differences.
3. **Focus and ornament**: reward close inspection without damaging the first two tiers.

Preserve quiet areas and a contrast budget. The strongest value, color, texture, and motion contrast should support one visual strategy instead of making every area a focal point.

See [Visual Foundations and Effective Detail](references/visual-foundations.md).

## Validate the Minimum Readable Solution

Confirm in order:

- The subject remains recognizable after tier-three detail is removed.
- Major color masses and shading already describe basic volume.
- The model's overall shape works instead of relying on texture to rescue a weak silhouette.
- Animation key poses already communicate the action instead of relying on easing to hide weak posing.

If the minimum solution fails, fix silhouette, proportion, major masses, or key poses before adding micro-detail.

## Produce the View Matrix First

A 3D asset cannot be signed off from a front view and one three-quarter. Before detail work begins, produce the fixed view matrix and pass three checks on every image:

- **View matrix**: 6 orthographic views (including **top and bottom**), 4 perspective views at 35° (front-left, front-right, back-left, back-right), 3 scales (100%, 50%, 25%), a primary-identity close-up, a joint close-up, and an edge-on view of the thinnest structure. Add 2 pose views when the asset is rigged or animated.
- **Three checks**: structure (silhouette gaps, missing parts, sheet edges), texture (flat-color faces, blank faces, stretching, pattern misalignment), consistency (does the same part read as the same material across views).
- **Four questions** per image: any flat-color face; any see-through gap; is it continuous with the previous view; name three features at 25%.

Nothing enters the "worth enhancing" phase until the matrix passes. Faces hidden to save polygons must be re-checked in a pose view. Specification: [Multi-View Validation Protocol](references/validation-protocol.md).

## Choose the Build Method by Scale

Decide from the voxel-scale longest edge, not polygon count or real-world size.

| Longest edge (voxels) | Sub-structures | Method |
|---|---|---|
| ≤12 | 1 | Single stacking pass |
| 13–32 | 2–4 | Light decomposition |
| 33–64 | 5–10 | Three-level decomposition, each part stacked as a small asset |
| >64 | 10+ | Zoned pipeline |

Four design layers, never skipped: **style tier → silhouette and proportion → part shape → block implementation**. Do not touch the next layer until the current one is settled.

Small assets build depth from height offset, not from painted pattern: a main face needs at least three depth layers at 0, 1, and 2 voxels; most of the silhouette edge should be formed by two or more layers; stacked layers keep a 3–4 step value separation. One voxel scale per model — no part may be finer than one third of the model's median feature scale. A single over-detailed area is style fracture.

Large assets require a written split table (sub-structure, parent, block count, material family, texture slot, visual weight) before any stacking, then per-part building, per-part acceptance, and final assembly. No single sub-structure exceeds 25% of total blocks; mating faces overlap 0.5–1 voxel; joints keep a 0.2–0.5 voxel gap. Details: [Build Strategy](references/build-strategy.md).

## Allocate a Detail Budget by Information Value

For every added pixel cluster, color step, voxel layer, decorative part, or key-pose change, ask:

1. What new information does it add?
2. Can it be perceived under the actual viewing conditions?
3. Is it a better focal point than what already exists?
4. Does it fit the pixel density, lighting, theme, and motion language?
5. Does it remain effective when tiled, viewed from another angle, or played in a loop?

Prefer the clearest expression with the least interference:

- What major masses can say, do not say with speckle.
- What texture can say, do not say with unnecessary voxels.
- What silhouette and key pose can say, do not say with redundant keyframes.
- What one clear material cue can say, do not say with several competing patterns.

Give both additions and deletions. When they conflict: **game state and recognition > silhouette, proportion and curvature > structure and material > thematic focus > pure ornament > block and texture budget.**

## Allocate Geometry by Curvature

The previous section's "what texture can say, do not say with unnecessary voxels" applies to flat regions only. In a block world a curve can only be stepped, so transition blocks in high-curvature areas are necessary information, not waste. Zone the surface first, then decide whether to add blocks:

| Zone | Criterion | Block-count change | Means |
|---|---|---|---|
| R: high curvature or primary identity | local radius ≤3 voxels, or carries the first recognition feature | +50% to +100% | 2–3 chamfer levels, polygonal cross-section, 45° transitions |
| M: medium curvature | radius 3–8 voxels | +0% to +30% | single chamfer, cut corner |
| F: flat or low curvature | essentially flat, or information carried by texture | 0 | value steps and pattern |

Look up rounding by width: width 8–10 uses two levels with a 3-2-1 step sequence; width 11–14 uses three levels, 4-3-2-1. Sequences must be monotonically non-increasing, adjacent runs differ by at most 1, and no isolated diagonal blocks on arcs of radius ≥3. Keep the element count within 1.5× and faces within 1.8× of a qualified baseline at the same tier — if the first pass was under-sampled, fix the baseline before arguing about the ceiling. Roll back a batch of chamfers if the thumbnail view does not improve.

Adding blocks without a zone is rejected. Details: [Modeling](references/modeling.md).

## Grouping and Texture Allocation

Large complex models (characters, equipment sets, multi-part entities) fail in two predictable ways: groups are cut only along bones, and one texture is stuffed with every part.

**Groups** follow three semantic levels (plus a single root for the whole transform):

- L1 motion chain: one-to-one with joints, pivot on the joint.
- L2 semantic part: must be independently textureable, hideable, and animatable.
- L3 detail unit: a decoration that can be swapped as a whole.

If the elements inside one group differ in two or more of texture slot, material family, animation need, and visibility control, the group must be split.

**Textures** are budgeted before painting: required pixels ≈ visible surface area × target density squared. Target density by part — primary identity 3.0–4.0, hair and trim 2.5–3.0, torso and clothing 2.2–2.5, limbs 2.0, large cloth 1.5–2.0 pixels per unit.

Texture count follows the budget, not file tidiness: one image equals one material family plus one viewing-distance tier; atlas occupancy outside 55%–85% means the split is wrong. Characters and large models usually need 4–8 images, and the primary identity face may take one on its own. Details: [Texturing](references/texturing.md).

## Reference Index

| Task | Read |
|---|---|
| Reference search, quality scoring, fit for the brief, temp directory and naming | [References and Temp Directory](references/reference-intake.md) |
| MCP connection, plugin install, render and write troubleshooting | [MCP Setup and Troubleshooting](references/mcp-setup.md) |
| Stacking, scale decision, decomposition, per-part acceptance, assembly, character proportion, faceting | [Build Strategy](references/build-strategy.md) |
| Palette, pixel density, shading, material, atlas and texture count | [Texturing](references/texturing.md) |
| Silhouette, proportion, curvature and rounding, step specification, surface detail, geometry-vs-texture split | [Modeling](references/modeling.md) |
| Timing, key poses, easing, loops, secondary motion, game feedback | [Animation](references/animation.md) |
| Minecraft fit, in-game readability, thematic consistency, detail overload, cross-asset disputes | [Visual Foundations](references/visual-foundations.md) |
| Existing specs, mixed-resolution assets, the limits of 16×16, rule precedence | [Project Conventions](references/project-conventions.md) |
| View matrix, three checks, multi-view consistency, red lines | [Multi-View Validation](references/validation-protocol.md) |
| Final review, issue grading, rework and deletion calls | [Review Checklists](references/review-checklists.md) |

Load only what the current task needs.

## Organize the Advice

Split advice into:

- **Must fix**: recognition or state failure, severe style conflict, obvious density mismatch, broken loops, missing parts or textures from any angle, visible see-through.
- **Worth enhancing**: vague material, weak volume, insufficient rounding, weightless motion, unclear focal theme, misaligned grouping or texture allocation.
- **Optional ornament**: the base goal already holds; only improves close-up reward.
- **Suggest deleting**: no information, imperceptible, repetitive, or competing with higher-priority content.

For each significant item, state its information purpose and expected viewing conditions. Prefer judgments one can act on — "merge the near-identical color clusters that carry no material information" — over vague requests to "add detail" or "make it more premium".

## Review in Fixed Order

0. Is the view matrix complete, with three checks and four questions answered per image? Nothing proceeds until it passes.
1. Are recognition and game state clear?
2. Do silhouette, proportion, and rounding hold?
3. Are Minecraft style and project theme consistent?
4. Are material, space, and motion credible?
5. Does detail form focus rather than noise?
6. Do grouping and texture allocation match part semantics?
7. Does it hold alone, in combination, tiled, from many angles, and in motion?

Use [Review Checklists](references/review-checklists.md) and [Multi-View Validation](references/validation-protocol.md) to finish. An asset with "lots of detail" that does not improve recognition, material, structure, or motion is not refined. An asset that "saves polygons cleanly" but loses parts, textures, or rounded reads from some angles does not pass either.
