# Modeling: Silhouette, Proportion, Curvature, and Voxels

## Purpose

Build clear identity, credible volume, and motion-ready structure with forms **proportionate to curvature**. Flat regions use the fewest forms; high-curvature regions get enough steps to read as a curve at thumbnail size.

The model owns overall shape; textures own most surface information. More geometry does not automatically mean more refined, but less geometry does not automatically mean more restrained either.

## Silhouette Recognition

### Establish Identity Before Adding Parts

- Let the outer contour state type, facing, function, and character first.
- Pick a few distinctive features as memory points: head shape, weapon silhouette, back structure, signature appendage.
- Build hierarchy through differences in size, direction, and spacing between the main mass and attachments.
- Avoid giving every part the same complexity, protrusion, or visual weight.

### Check Under Real Viewing Conditions

- Check the normal view, rear three-quarter, close range, and the farthest recognition distance.
- Walk the model in 45° increments: adjacent silhouettes should never be identical. Identical contours mean the part is still a box or cylinder.
- Look at 100%, 50%, and 25%. Rounding that only holds when enlarged does not exist in game.
- Check held, placed, occluded, and key motion poses rather than a static front view.
- Temporarily ignore interior decoration and judge whether the large silhouette still reads.
- Delete small bumps, stray voxels, and meaningless thickness that add no new contour information.

### Silhouette Decisions

| Problem | Fix first |
|---|---|
| Type hard to recognize | Adjust main mass proportions and signature parts |
| Silhouette looks fragmented | Merge small bumps, lower interior contrast |
| All angles look the same | Strengthen direction and front-to-back layering |
| Feature is occluded | Move the focus, change spacing, or change the key pose |
| Attachment steals the subject | Shrink it, simplify it, or reduce its motion range |

## Proportion

### Recognition and Character Outrank Realism

- Small props may exaggerate key features for in-game readability.
- Use head, torso, limbs, weapons, or functional parts to express cute, strong, heavy, agile, or imposing.
- Keep interaction scale compatible with the user's body size, grip, and function.
- Keep scale logic consistent within a series; do not let similar parts drift in size without a reason.

### Give Exaggeration a Direction

- Cute: enlarge the head or a rounded mass; reduce aggressive sharp structures.
- Strong: emphasize torso, shoulders, and support; do not scale everything evenly.
- Agile: use a compact core and clear directional lines; avoid heavy decoration.
- Heavy: add visual weight at the base and stable support; avoid top-heavy shapes without a reason.

Exaggeration must serve one goal. Random stretching only weakens structure and material credibility.

## Curvature Budget and Step Specification

Whether a model looks refined depends first on whether high-curvature areas got enough steps, not on total block count. In a block world a curve can only be approximated by steps, so the step itself is not a defect — **whether the step sequence is regular** is the criterion.

### Zone First, Then Decide Whether to Add Blocks

| Zone | Definition | Typical parts | Block-count change | Means |
|---|---|---|---|---|
| R: high curvature or primary identity | local radius ≤3 voxels, or carries the first recognition feature | head, jaw, shoulders, cuffs, hem edges, hair tips, ears, joints | +50% to +100% | 2–3 chamfer levels, 8- or 12-sided cross-sections, 45° transitions |
| M: medium curvature | radius 3–8 voxels | torso, upper arm, thigh, neck, tool bodies | +0% to +30% | single chamfer, cut corner |
| F: flat or low curvature | essentially flat, or information carried by texture | hanging panels, hem planes, crates, base plates | none | value steps, shading, pattern |

Adding blocks without a declared zone is rejected. Zoning prevents failure in both directions: under-sampling high-curvature areas and pointlessly densifying flat ones.

### Rounding Specification

Look up by the width W of the axis being rounded, in voxels. Do not float the level count by feel.

| W | Chamfer levels | Corner step sequence | Read |
|---|---|---|---|
| 4–5 | 1 | 1 | Slight corner cut, soft edge |
| 6–7 | 2 | 2-1 | Clear rounding, suits chibi proportion |
| 8–10 | 2 | 3-2-1 | Standard for heads and primary masses |
| 11–14 | 3 | 4-3-2-1 | Full hemisphere read |
| 15–20 | 4 | 5-4-3-2-1 | Large creature heads, domes |

A step sequence is the number of consecutive same-length voxels in each run, measured outward from the center. Sequences must decrease through consecutive integers; that is the mathematical signature of an arc read on a grid.

### Step Consistency Rules

1. **Monotonic non-increasing**: run length never grows as you move away from the center. A 3-1-3 sequence reads as a notch, not an arc.
2. **Adjacent difference ≤1**: neighboring runs differ by at most one block. Deliberate corners are allowed only at structural transitions, never mid-curve.
3. **No isolated diagonals**: on arcs of radius ≥3, a single diagonal block is forbidden; 45° transitions need at least two blocks. Radii below 3 are exempt.
4. **One transition block in and out**: where a curve meets a plane, keep one voxel that only serves the transition; never let a right angle cut straight in.
5. **Minimum edge ≥1 voxel**: bevels thinner than one voxel are expressed with texture and shading, or they produce sheets, flicker, and seams. Cloth, hair, feathers, and banners are exempt as surface-bearing structures, but must read from both sides and must not carry the silhouette alone.

### What Each Voxel Layer Must Carry

Adding voxel layers is legitimate when it:

- Changes a necessary outer contour, including transition blocks that turn a right angle into an arc.
- Expresses real thickness, occlusion, or front-to-back relationships.
- Creates meaningful projection or a lit plane.
- Explains a connection, joint, opening, or functional structure.
- Preserves volume and clearance in key motion poses.

### When Not to Add

- Interior micro-blocks that change no contour, cast no projection, and explain no connection.
- Geometry repeating a pattern, edge line, or wear that texture already states.
- Rotation without a shared rationale, irregular stacking, random offsets.
- Layers that turn into an evenly spaced "picket fence" while chasing a curve.

### Budget Ceiling

- Element count within 1.5× and face count within 1.8× of a qualified baseline at the same tier. If the first pass was under-sampled — say, the primary mass is a single box — fix the baseline before arguing about the ceiling.
- Every added block satisfies at least one of: changes the contour, creates projection, explains thickness or connection, serves joint motion.
- If a batch of chamfers does not improve recognition or rounded read at thumbnail size, roll it back instead of densifying further.

### Build Large, Medium, and Small Rhythm

- Large forms carry identity and primary volume.
- Medium forms carry structural zoning, functional parts, and contour change.
- Small forms are reserved for a few focal points or necessary connections, and should not vastly outnumber the larger forms.

## Block Stacking, Depth, and Decomposition

Curvature answers "is it round"; stacking answers "does it have depth". Neither comes from piling up blocks.

### Depth Comes From Height Offset, Not Pattern

In order of effectiveness:

1. Height offset: a main face shows at least three depth layers at 0, 1, and 2 voxels.
2. Projection: self-shadow from grooves, eaves, overlaps, and overhangs.
3. Value: 3–4 steps between stacked sheets.
4. Material: different color clusters and edge hardness per material.

Painted pattern and color adjustments alone leave the form flat — the direct cause of "busy texture, flat model".

### Small, Shape-Heavy Assets: Layered Stacking

- Treat the form as a stack of horizontal slices; draw each outline before setting its height.
- Each slice is closed: no floating blocks, no cavities, no single-block bridges.
- Step slices in or out by one voxel to create terraces and interlock.
- 3–8 slices at 1–2 voxels each; fewer reads as a single card.
- At least 60% of the silhouette edge is formed by two or more layers.

### Large, Structurally Complex Assets: Decompose First

Stacking 32+ voxels in one pass loses proportion, occlusion, and texture budget together. Cut along motion, material, occlusion, and production, write a split table, finish each part to the small-asset standard, then assemble.

Split tables, granularity tests, assembly rules, and character proportion bands: [Build Strategy](build-strategy.md).

## Surface Decoration and the Geometry/Texture Split

| Information | Preferred carrier | Criterion |
|---|---|---|
| Overall shape, functional silhouette | Geometry | Must hold from many angles and at distance |
| Rounding, curvature transitions | Geometry | Does it read as a curve at the intended scale, not a right angle |
| Real grooves, openings, thickness | Geometry | Does it create necessary occlusion, projection, or parallax |
| Joints and motion zoning | Geometry structure | Does it serve motion and pose |
| Pattern, text, shallow cracks | Texture | Avoid extra geometry when the contour is unchanged |
| Sheets, spikes, holes | Texture combined with simple forms | Can transparency express it more clearly |
| Micro-ornament, repeating motif | Texture | Perceptible at normal view, without breaking density |

Only add geometry when it provides clearer silhouette, space, or motion information. If both carriers are equally clear, choose the one with less visual noise and better series consistency.

## Organizing Surface Decoration

- Place decoration at connections, functional areas, worn edges, or thematic focal points.
- Keep large faces intact so material and volume remain perceptible.
- Use one primary decorative language plus a little secondary variation; do not stack rivets, cracks, trim, text, and pattern at once.
- Give repeated decoration rhythm in density rather than covering every surface evenly.
- Let decoration follow perspective, orientation, and structure instead of reading as random stickers.

## Form in Motion

- Let motion zoning serve overall action and local follow-through, not the number of movable parts.
- Anticipate faces, joints, and occlusion that motion will expose.
- Check primary recognition features at start, extreme, contact, and recovery poses.
- Keep attachments from passing through the body, covering the face, or blocking functional focus.
- Match movable-part thickness and connection to motion range and material character.
- Do not rely on texture to hide geometric breaks that appear only in motion.

## Style Consistency

Unify across a series:

- Pixel-to-model-unit density.
- Rules for squares, bevels, arcs, and sharp edges.
- Direction and degree of proportional exaggeration.
- Split between geometric and texture decoration.
- Material highlights, wear, and transparency.
- Detail density and number of focal points.

Avoid one asset being minimalist and the next hyper-realistic; also avoid faking unity by duplicating one part.

## Modeling Checklist

- [ ] Does the large silhouette state type, facing, function, and character?
- [ ] Are there a few clear memory points rather than every part competing?
- [ ] Does proportion serve recognition, character, and series scale?
- [ ] Are high-curvature areas zoned R/M/F instead of defaulting to boxes?
- [ ] Is the stacking method chosen by scale — small assets layered, large assets decomposed?
- [ ] Does the main face show 0/1/2 depth layers, with depth from height offset rather than pattern?
- [ ] Does the model use one voxel scale, with no single over-detailed area?
- [ ] For large models, is there a split table and did every part pass alone?
- [ ] Do the main rounded parts match the level count and step sequence in the spec?
- [ ] Are sequences monotonic, adjacent runs within 1, with no isolated diagonals?
- [ ] Does every voxel layer change thickness, occlusion, projection, or contour?
- [ ] Is there pure surface geometry that texture could replace?
- [ ] Are there pointless rotations, irregular stacking, or bevels under 1 voxel?
- [ ] Are elements and faces within the 1.5× / 1.8× budget?
- [ ] Is decoration concentrated with hierarchy, leaving large faces quiet?
- [ ] Does the contour change continuously every 45°, and does rounding still read at thumbnail size?
- [ ] After changing angle, holding, placing, or posing, is the silhouette still clear?
- [ ] Are there cracks, unfinished faces, or occluded focus exposed by motion?
- [ ] Do density, proportion, and decorative language match the rest of the series?

## Sources

- [Blockbench: Minecraft Style Guide](https://www.blockbench.net/wiki/guides/minecraft-style-guide)
- [Blockbench: Bedrock Modeling and Animation](https://blockbench.net/wiki/guides/bedrock-modeling/)
- [How to Draw Voxel Art](https://artstyles.com/guides/how-to-draw-voxel-art-style): stepped silhouettes, detail built into masses
- [Voxel Circle Generator guide](https://voxelai.studio/blog/voxel-circle-generator-guide): midpoint circle, eight-way symmetry, mirroring
- [Smooth Minecraft Circles with Stairs and Slabs](https://minecircles.com/blog/smooth-circles-stairs-slabs-minecraft): sub-block chamfering as voxel anti-aliasing
