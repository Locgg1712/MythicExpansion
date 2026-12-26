# Minecraft Mod Art Review Checklist

## How to Use

Confirm Blockbench MCP is available before starting (see the prerequisite in [SKILL.md](../SKILL.md)). Acceptance evidence must come from real renders.

Check blocking problems first, then enhancements, and finally optional ornament. Do not begin with local texture or secondary motion.

Review in this order:

0. View matrix and the three checks (structure, texture, consistency) — stop here if it fails.
1. Recognition and game state.
2. Silhouette, proportion, and rounding.
3. Minecraft style and series theme.
4. Structural, material, spatial, and motion credibility.
5. Focus, detail density, and quiet areas.
6. Grouping and texture allocation.
7. Tiling, combination, multi-angle, and motion.

Principles live in [Visual Foundations](visual-foundations.md), [Texturing](texturing.md), [Modeling](modeling.md), [Animation](animation.md), and [Multi-View Validation](validation-protocol.md).

## Issue Grading

| Level | Criterion | Direction |
|---|---|---|
| Must fix | Recognition or state failure, severe style conflict, obvious density mismatch, broken loop, missing part or texture from any angle, visible see-through or sheet edge | Fix large relationships and view blockers first; stop adding ornament |
| Worth enhancing | Vague material, weak volume, insufficient rounding in high-curvature areas, weightless motion, unclear thematic focus, misaligned grouping or texture allocation | Add detail with clear information value, allocated by curvature and budget |
| Optional ornament | Base goal already holds; only improves close-up reward | Control area, contrast, and count |
| Suggest deleting | No information, imperceptible, repetitive, or competing with higher-priority content | Delete, merge, or lower contrast and amplitude |

## References and Process Files

- [ ] Was the user's reference checked before starting?
- [ ] If none, was a 2D search run, covering at least two of front, side, and back?
- [ ] Are the six scores recorded, with source links and the adopt/reject rationale?
- [ ] When the reference conflicts with the brief, did the brief win?
- [ ] Was only structure and proportion extracted, with no pixel-level copying?
- [ ] Are all temporary references and process screenshots inside the matching `.temp/` subfolder?
- [ ] Does naming follow `kind_subject_view_size_vNN`, free of spaces, Chinese characters, and timestamps?
- [ ] Are `preview/` and `.temp/shot/` separate, with no process images mixed into acceptance?

## Multi-View and Consistency

### View Completeness

- [ ] Are the six orthographic views (front, back, left, right, top, bottom) complete and consistently framed?
- [ ] Are the four 35° perspective views complete, with a sensible elevation?
- [ ] Were 100%, 50%, and 25% all inspected?
- [ ] Is there a close-up of the primary identity, a joint, and the thinnest structure?
- [ ] For rigged or animated assets, were pose and keyframe views added?

### Structure Check

- [ ] Does any part disappear from some angle without a design reason?
- [ ] Are there non-designed gaps, black seams, or interpenetration?
- [ ] Does a single-layer sheet read as a bright line or a paper edge?
- [ ] Do faces hidden to save polygons reveal empty space in pose or animation?

### Texture Check

- [ ] Are there flat-color faces, default gray faces, blank faces, magenta, or pure black?
- [ ] Do patterns misalign across faces, or textures widen and cut off at corners?
- [ ] Is any face mapped to a valid UV region that contains no pixels?
- [ ] Are undersides and inner faces — the ones usually unseen — actually painted?

### Consistency Check

- [ ] Does the same part read as the same material across views (not cloth on one side, metal on another)?
- [ ] Are value relationships within one color family stable across views?
- [ ] Do symmetric parts differ only for lighting reasons, not arbitrary light/dark?
- [ ] Is pattern direction continuous on adjacent faces, without mirror reversal?
- [ ] Does the contour change continuously every 45°, with no identical adjacent silhouettes?

## Acceptance Red Lines

Hard thresholds. Failing any one is a fail; "feels fine overall" does not offset it.

| Item | Threshold |
|---|---|
| Reference record | Source, six scores, adopt or reject rationale |
| Temp files | All inside `.temp/`, naming compliant |
| View matrix | 6 ortho + 4 perspective + 3 scales + 3 close-ups complete; one missing is a fail |
| Visible untextured faces | 0 |
| Flat or blank faces (>4 px², declared flat-color parts excepted) | 0 |
| Visible holes, see-through, sheet edges | 0 |
| Newly exposed untextured faces in pose or animation | 0 |
| Primary identity density | ≥3.0 px/unit |
| Same-tier density spread | ≤15% |
| Atlas occupancy | 55%–85% |
| Minimum gutter | ≥1 px at 64², ≥2 px at 128² |
| Major material families per image | ≤3 |
| Step count in high-curvature areas | ≥2; head and primary mass ≥3 |
| Step-consistency violations | 0 |
| One voxel scale | Yes; no part below 1/3 of the median feature scale |
| Largest sub-structure share | ≤25% |
| Per-part acceptance | 100% of L2 parts pass |
| Mating overlap | 0.5–1 voxel; joint clearance 0.2–0.5 voxel |
| Depth layers on the main face | ≥3 (0/1/2 voxels) |
| Value steps between stacked sheets | ≥3 |
| Element / face count increase | ≤1.5× / ≤1.8× |
| Thumbnail recognition | 3 features named at 25%; rounded parts read as curves |

## Cross-Asset Checks

### Recognition and Hierarchy

- [ ] With tier-three ornament removed, is the subject still recognizable?
- [ ] Do silhouette and major masses resolve before structure and material?
- [ ] Is there one clear primary focus?
- [ ] Is there enough quiet area and contrast headroom?
- [ ] Can every significant detail name its recognition, structure, material, spatial, state, or thematic value?

### Style and Theme

- [ ] Are pixel and model-unit densities consistent, with no purposeless mixels?
- [ ] Are color bias, shape language, material vocabulary, lighting, and decorative density unified?
- [ ] Does unity come from shared rules rather than mechanically duplicated outlines or patterns?
- [ ] Do Minecraft rules match the intended target, without forcing non-MC assets into them?
- [ ] Does it fit the asset's existing spec and series conventions?

### Real Conditions

- [ ] Is it readable at actual display size, distance, angle, and background?
- [ ] Does it hold alone and in combination, tiled, held, or in motion?
- [ ] Are there details only perceptible when enlarged that read as noise at normal view?
- [ ] Is there a case of "lots of detail, still no material, structure, or state information"?

## Texturing Specifics

### Palette and Density

- [ ] Do primary, secondary, and accent colors have clear roles?
- [ ] Are value steps distinguishable and balanced, with no mergeable near-colors?
- [ ] Do hue and saturation shifts serve material and theme rather than a formula?
- [ ] Are highlights and saturation concentrated at the focus instead of spread evenly?
- [ ] Is there purposeless mixing of fine and coarse pixels within one asset?
- [ ] Are isolated pixels and non-informative noise removed at actual size?

### Shading and Material

- [ ] Does shading describe volume and face relationships rather than mechanical outlines?
- [ ] Is there pillow shading, sandwich shading, banding, or over-dithering?
- [ ] Do shadows retain structure and highlights retain local color?
- [ ] Is material expressed through clusters, direction, edges, and highlights rather than random dots?
- [ ] Does decoration alter or confuse the underlying material?

### Asset Differences

- [ ] Items: silhouette first, clean transparent edges, readable at actual size?
- [ ] Blocks: hold both alone and tiled, with periodic focus controlled?
- [ ] Entities: value hierarchy maintained on all faces, with motion-exposed faces checked?
- [ ] Held items and equipment: close-range material and common game angles both handled?

## Modeling Specifics

### Silhouette and Proportion

- [ ] Does the large silhouette state type, facing, function, and character?
- [ ] Are there a few clear memory points rather than every part competing?
- [ ] Does proportion serve recognition, character, interaction, and series scale?
- [ ] Is the exaggeration direction unified, without purposeless stretching or distortion?

### Curvature and Voxels

- [ ] Are high-curvature areas zoned and given enough steps for their tier?
- [ ] Do rounding level counts and step sequences match the spec, monotonically non-increasing, adjacent runs within 1?
- [ ] Does every voxel layer change necessary thickness, occlusion, projection, structure, or contour?
- [ ] Is there pure surface geometry that texture could replace?
- [ ] Are there purposeless rotations, irregular stacking, or bevels under 1 voxel?
- [ ] Do large, medium, and small forms have rhythm, with small forms not dominating?
- [ ] Is decoration concentrated at functional or thematic focus, leaving large faces intact?

### Grouping and Texture Allocation

- [ ] Can every L2 semantic part be textured, hidden, and animated independently?
- [ ] Does any group mix two or more materials or two or more texture slots?
- [ ] Is the texture count derived from the pixel budget, with enough pixels for the primary identity?
- [ ] Does each image hold ≤3 material families and 55%–85% occupancy?

### Multi-Angle and Motion

- [ ] Is the silhouette still clear at normal view, rear three-quarter, held, or placed?
- [ ] Are primary recognition features visible in key poses?
- [ ] Are there cracks, accidental interpenetration, or unfinished faces exposed by motion?
- [ ] Do attachments cover the body, face, or functional focus?

## Stacking, Decomposition, and Assembly

Applies to shape-heavy small assets and to decomposed large assets, characters, and creatures.

### Decomposition Quality

- [ ] Is there a written split table with parent, block count, material family, texture slot, and visual weight?
- [ ] Was the cut made along all four axes — motion, material, occlusion, production — rather than appearance alone?
- [ ] Does any sub-structure exceed 25% of total blocks?
- [ ] Are there leftover micro-groups that always move, material-match, and share a slot but were never merged?

### Per-Part Quality

- [ ] Does every L2 sub-structure render four views alone and pass the three checks?
- [ ] Does each part share the model's voxel scale, with nothing suddenly finer?
- [ ] Was each part textured and accepted before entering the group, rather than patched afterwards?

### Assembly Quality

- [ ] Do mating faces overlap 0.5–1 voxel, with no black seams or light leaks?
- [ ] Do rotating joints keep 0.2–0.5 voxel clearance?
- [ ] Is the inner/outer order correct, with the outer layer overlapping the inner by 0.2–0.5?
- [ ] Were head ratio, shoulder width, and leg length re-measured after assembly?
- [ ] At 25%, does it still read as one object rather than a pile of parts?

### Depth and Stacking

- [ ] Does the main face show three depth layers at 0, 1, and 2 voxels?
- [ ] Is more than 60% of the silhouette edge formed by two or more layers, not a single sheet?
- [ ] Do stacked sheets hold 3–4 value steps?
- [ ] Does depth come from height offset and projection, not painted pattern alone?

## Animation Specifics

### Intent, Pose, and Timing

- [ ] Are the action's force, speed, emotion, and functional state clear?
- [ ] Are start, anticipation, extreme, contact, and recovery poses readable?
- [ ] Are key-pose silhouette, direction, center of gravity, and support credible?
- [ ] Are redundant keyframes without narrative or timing value removed?
- [ ] Does time allocation serve weight and state rather than equal length and speed?
- [ ] Is primary game feedback timely, not delayed by ornamental motion?

### Easing and Naturalness

- [ ] Does easing match material and character rather than applying uniform smoothing to every track?
- [ ] Do overshoot, recoil, and bounce have a clear reason and controlled amplitude?
- [ ] Do smooth transitions cause interpenetration, foot sliding, or false weightlessness?
- [ ] Are all parts avoiding simultaneous start, stop, and equal amplitude?
- [ ] Do secondary motions show plausible inertia, phase offset, and material character?

### Loops

- [ ] Are start and end poses, direction, speed, center of gravity, and support continuous?
- [ ] Are contact points stable, without unintended sliding?
- [ ] Are secondary motion phase and inertia continuous across the loop boundary?
- [ ] Are unintended pops, holds, and jitter removed?
- [ ] Do idle, locomotion, ambient, and mechanical loops use type-appropriate timing?

## Detail Overload Final Pass

- [ ] Is at least one low-value detail identified for deletion, merging, or weakening?
- [ ] Are the strongest value, color, texture, and motion contrasts all serving one visual strategy?
- [ ] Are there multiple competing high-contrast focal points?
- [ ] Does secondary motion outshine the primary action?
- [ ] Does ornament damage silhouette, material, tiling, looping, or state feedback?
- [ ] If half the pure ornament were removed with no loss of expression, should it be?

## Pass Criteria

An asset passes art review only when all of the following hold:

- The view matrix is complete, with three checks and four questions answered per image and no blocking issues.
- Reference source, scores, and adoption decision are recorded; temp files are in `.temp/` and correctly named.
- Recognition, state, and real-scene readability have no blocking problems.
- Silhouette, proportion, rounding, and key poses hold.
- Depth from stacking holds: main faces have height offset, edges are not single-layer, stacked sheets have value separation.
- For large models, the split table, per-part acceptance, and assembly re-check are all done.
- Material, structure, and motion are credible and organized.
- Grouping semantics align with texture allocation, and the pixel budget sits inside the red lines.
- Significant detail carries clear information value.
- Focus is clear, quiet areas are sufficient, and detail is not overloaded.
- It fits the target spec, series theme, and intended Minecraft style fit.
- The delivery note records the Blockbench and plugin versions, and views trace back to real renders rather than diagrams.

"Lots of detail" alone does not pass, and "clean polygon savings" alone does not pass either. Both failures return to the view matrix.
