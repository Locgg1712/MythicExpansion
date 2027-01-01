# Multi-View Validation Protocol

## Purpose and Boundaries

This protocol defines **which evidence** an asset must provide at acceptance, and **which questions** each piece of evidence must answer. It does not prescribe software, commands, or export steps.

When it applies:

- Any 3D asset before it enters the "worth enhancing" phase.
- Assets with multiple parts, occlusion, hidden-face culling, or split textures.
- Animated assets, with keyframe evidence added.

When it does not: a single sprite or a 16×16 block texture needs no view matrix, but still needs the single-tile and tiling checks in [Texturing](texturing.md).

The output is a set of views plus a written three-check record. No record means no validation.

Views must come from **real renders**, produced through the Blockbench MCP camera and screenshot capabilities. Diagrams, composites, and hand sketches are not acceptance evidence. If MCP is unavailable, follow the prerequisite in [SKILL.md](../SKILL.md) instead of substituting images.

## The View Matrix

Sixteen required views plus conditional ones. You may add, never remove.

| ID | View | Framing | What it exposes |
|---|---|---|---|
| V1–V4 | Front, back, left, right orthographic | Full bounds + 10% margin, no perspective, no ground grid | Silhouette, missing parts, asymmetry |
| V5–V6 | Top, bottom orthographic | Same | Unpainted tops, untextured undersides (most often missed) |
| V7–V8 | Front-left 35°, front-right 35° perspective | Elevation 15°–25°, model fills 70%+ of frame | Neck and shoulder joins, side thickness, gaps |
| V9–V10 | Back-left 35°, back-right 35° perspective | Same | Back structure, attachment roots, inner faces of capes |
| V11–V13 | 100%, 50%, 25% scale | Same camera, scale only | Distance readability, detail degrading into noise |
| V14 | Primary identity close-up | Region fills the frame | Face, pattern, stretching, seams |
| V15 | Joint or connection close-up | Region fills the frame | Interpenetration, cracks, unfinished faces |
| V16 | Edge-on view of the thinnest structure | Along the sheet normal | Single-layer sheets, paper-thin read, transparent edges |

Conditional:

| ID | Trigger | Requirement |
|---|---|---|
| V17 | Rigged or poseable | At least 2 non-rest poses: raised arm or reach, 45° torso turn |
| V18 | Animated | Start frame, extreme frame, frame before the loop seam |
| V19 | Tileable or combinable | 3×3 tiling, or two same-series pieces side by side |
| V20 | Transparent or emissive parts | One dark-background and one light-background shot |
| V21 | Structurally decomposed | Each L2 sub-structure rendered alone in four views plus 25%, passing the three checks |
| V22 | Layered outer and inner parts | Peeled views from inside out, each layer visible, checking what is covered |

Framing rules, or the views are not comparable:

- Identical light direction, intensity, and ambient across all views.
- Neutral gray or flat background; no gradient, no scene props.
- Orthographic views without perspective; perspective views without mixed focal lengths.
- No selection outlines, wireframes, or axes.
- Scale views from one camera position, scale changed only.
- Acceptance views go to `preview/` named `shot_<subject>_<view>_<size>_vNN.png`; process screenshots to `.temp/shot/`, comparisons to `.temp/compare/`. Keep the three sets separate.

## The Three Checks

Every view passes all three. No holistic impression allowed.

| Check | What to look for | Concrete failures |
|---|---|---|
| Structure | Continuous silhouette, complete parts, no penetration | A limb, attachment, or inner structure disappears from one view; a non-designed gap; a sheet edge reading as a bright line; parts intersecting |
| Texture | Every visible face carries content in the right orientation | Flat-color patches, default gray, magenta or pure black faces; patterns misaligned across faces; stripes widening or narrowing at a corner; texture stretched into bands |
| Consistency | The same part reads the same across views | Cloth in one view, metal in another; value relationships inverting without a lighting reason; one side of a symmetric pair darker for no reason; pattern direction flipping on adjacent faces |

One extra step: **culled-face re-check**. Any face hidden to save polygons must be re-checked in a V17 pose. Invisible at rest does not mean invisible in motion.

## The Four Questions

Answer all four for every image. "Looks fine overall" does not count.

1. Is any face flat-colored, blank, default gray, or visibly flatter than its neighbors?
2. Is there anywhere you can see the background or interior through the model — light leaks, gaps, sheet edges?
3. Compared with the previous view, are shape, color, and pattern direction continuous on the same part?
4. Shrunk to 25%, which three features can you still name?

Question 4 is the operational form of the minimum readable solution. If you cannot name three, that view depends on detail it should not depend on.

## Most-Missed Items

Ordered by frequency; check these first:

1. Undersides and inner faces: never painted because they were invisible while modeling.
2. Cape and hanging-piece inner faces: pattern outside, flat color inside.
3. Sheet edges: thinner than one voxel, reading as a line from every angle.
4. Part joins: black seams or z-fighting stripes where two parts meet.
5. Accidental mirroring: a part that needed left/right difference got mirrored away.
6. Culled-face exposure: faces hidden to save polygons show up empty in poses or animation.
7. UV pointing at emptiness: a valid, in-bounds UV over a region with no pixels.
8. Scale collapse: holds at 100%, reads as a straight line or a box at 25%.

## Numeric Backstops (Optional)

Programmatic pipelines can add these; they never replace inspection.

| Check | Method | Alarm |
|---|---|---|
| UV content variance | Per face, sample the pixels inside its UV rectangle and compute variance | Area >4 px² with variance under threshold: flat or blank face |
| Back-face coverage | Accumulate per-face render coverage across all cameras | Any visible face with zero coverage |
| Atlas occupancy | Share of pixels covered by UVs per image | Below 55% or above 85% |
| Density spread | Recompute pixels per unit per face, grouped by part | Same-tier parts differing by more than 15% |
| Bounds consistency | Model bounds must match across views that differ only by scale | A jump means a part is hidden in some view |

## Completion Criteria

All of the following must hold:

- V1–V16 produced, framing consistent.
- Three checks executed at least once on each view class (orthographic, perspective, scale), with no failures.
- Four questions answered explicitly on every image, none with "probably fine".
- Conditional views produced per trigger.
- For decomposed models, V21 covers every L2 sub-structure and each passes alone; V22 confirms covered inner layers have no holes or untextured faces.
- Culled faces re-checked in pose.
- Numeric backstops, if enabled, clean or manually reconciled.

On failure, stay in the repair phase. Do not move on to detail work.

## Sources

- [Blockbench: Minecraft Style Guide](https://www.blockbench.net/wiki/guides/minecraft-style-guide)
- [Blockbench: Bedrock Modeling and Animation](https://blockbench.net/wiki/guides/bedrock-modeling/)
- [How to Build a Texture Atlas for 3D Assets](https://www.messypoly.com/learn/texture-atlas-3d-assets)
