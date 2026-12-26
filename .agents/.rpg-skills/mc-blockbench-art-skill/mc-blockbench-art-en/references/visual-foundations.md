# Visual Foundations and Effective Detail

## Core Principle

Define "refined" as effective information organized clearly, richly, and with restraint, not as an increasing count of pixels, color steps, voxels, decorative parts, or keyframes.

Effective information falls into six categories:

| Information type | Question it answers | Typical carriers |
|---|---|---|
| Recognition | What is this, and what is it for? | Silhouette, major color masses, signature parts |
| Structure | How do parts connect, overlap, or move? | Thickness, occlusion, seams, voxel layering |
| Material | Is the surface metal, stone, wood, or cloth? | Color clusters, edges, highlights, grain direction |
| Space | Are volume, orientation, and front-to-back relationships credible? | Shading, face relationships, cast shadows, proportion |
| State | Are action, weight, speed, and mood legible? | Key poses, timing, easing, secondary motion |
| Theme | Does it belong to the same world, series, and style? | Color bias, shape language, ornamental vocabulary |

For every prominent detail, identify which type of information it contributes. If that cannot be answered, remove, merge, or weaken it first.

## Three-Tier Visual Hierarchy

### Tier One: Silhouette and Major Color Masses

- Make the subject identifiable at the intended display size, distance, and angle.
- Establish identity with a few large relationships, not with decoration that only appears up close.
- Let silhouette carry type and function; let major masses carry region separation and visual weight.
- If the subject is unrecognizable without surface detail, fix silhouette, proportion, or major masses first.

### Tier Two: Structure and Material

- Use value, thickness, occlusion, and color clusters to explain volume, part relationships, and surface properties.
- Derive material differences from organized visual regularities, not random noise or a large color count.
- Keep structure convincing in motion instead of only from one static angle.

### Tier Three: Focus and Ornament

- Add close-viewing value after the large relationships are stable.
- Concentrate ornament on identity features, interaction areas, joints, or a thematic focal point.
- Preserve quiet areas so high-contrast detail has room to register.
- Do not make every area a focal point at once.

## Contrast Budget

Treat contrast as a limited resource. Contrast comes from value, hue, saturation, texture density, shape complexity, and motion amplitude.

- Reserve the strongest value contrast for identity features or key structure.
- Use the highest saturation where attention is required, not uniformly across the surface.
- Place the densest texture at the close-view focal point; avoid making an entire face uniformly high-frequency.
- Reserve the largest motion amplitude for the primary action; keep secondary motion subordinate.
- Avoid combining high saturation, strong value contrast, dense texture, and large motion in the same area.

If everything stands out, nothing has emphasis. Reduce contrast in secondary areas before strengthening the subject further.

## Minecraft Style Fit

### Understand Simplicity as Information Compression

- Let the model define overall shape and the texture define most surface detail.
- Express the object accurately with as few elements as possible without simplifying away recognition.
- Stepping is the only way a block world expresses a curve: high-curvature areas get enough steps per specification, flat areas keep no information-free voxels.
- Judge a step by whether the sequence is regular, not by how many blocks it uses (see [Modeling](modeling.md)).
- Thin plates, points, holes, and patterns do not all need real thickness; assess whether texture and transparency communicate them more clearly.
- Maintain consistent pixel density within an asset and across a set that must match; avoid purposeless mixels.

### Allow Purposeful Exaggeration

- Adjust real-world proportion for recognition, character, or gameplay function.
- Use a large head and small torso for charm; use an exaggerated torso and limbs for strength.
- Keep the direction of exaggeration consistent with function; do not treat random distortion as stylization.
- For non-vanilla or non-Minecraft assets, borrow only the useful principles instead of enforcing the full ruleset.

## In-Game Readability

Evaluate assets under actual viewing conditions rather than in the editor view:

- Consider actual display size, common distance, viewing angle, background, and occlusion.
- Check static, moving, held, placed, tiled, and grouped states.
- Test fast recognition with silhouette and key poses; do not only inspect local texture beauty.
- Make attack, hit, interaction, and disabled states visibly distinct from common viewpoints.
- Avoid relying on detail that requires magnification to prove quality.

Readability does not mean making everything high-contrast. Excessive internal contrast fragments the silhouette and hides the real state focus.

## Thematic Consistency

Establish a small, stable visual vocabulary for a series:

- Color bias: primary, secondary, and accent colors and their proportions.
- Shape language: squarish, rounded, sharp, heavy, slender, or geometric.
- Material vocabulary: highlight hardness, grain direction, wear logic, and transparency.
- Lighting relationship: primary light direction and value hierarchy across faces.
- Ornament density: where complexity is allowed and where quiet areas remain.
- Animation character: a rhythmic tendency toward light, heavy, mechanical, soft, mysterious, or lively motion.

Consistency is not copying. Different assets may have their own silhouettes and focal points while still following the same visual laws.

## Detail Addition and Removal Decisions

### Add Detail When It

- Resolves silhouette ambiguity with a prominent recognition feature.
- Distinguishes two materials that currently look too similar.
- Clarifies a joint, thickness, edge, articulation, or occlusion relationship.
- Fixes flat volume where existing shading cannot explain face relationships.
- Supplies a necessary series symbol where recognition is currently weak.
- Clarifies the weight, direction, contact, or state change of an action.
- Provides a clear close-view focal point after the large forms already work.

### Remove, Merge, or Weaken Detail When It

- Repeats existing information without adding recognition, structure, or material value.
- Degrades into noise, flicker, or meaningless jitter at normal viewing size.
- Breaks silhouette, hides key parts, or steals focus from the subject.
- Causes inconsistent density, jaggies, banding, pillow shading, or excessive dithering.
- Creates abrupt patches, obvious repetition, or directional conflict when tiled.
- Causes drift, false weight, loop breaks, or delayed state feedback in animation.
- Only works at high magnification while the asset is mainly seen at normal gameplay scale.

### Priority When Goals Conflict

**Game state and recognition > silhouette and key poses > structure and material > thematic focus > pure ornament.**

A low-priority detail should be removed or weakened if it damages a higher-priority goal, no matter how attractive it looks in isolation.

## Diagnosing Common Problems

| Perceived problem | Check first | Avoid |
|---|---|---|
| Polished but not Minecraft-like | Pixel density, geometric abstraction, arbitrary rotation, overpainting | Adding more micro-voxels and fine color steps |
| Rich but cluttered | Number of focal points, quiet areas, contrast allocation | Adding equally strong ornament everywhere |
| Good alone, poor in game | Actual size, background, tiling, motion state | Editing only in a magnified static view |
| Series does not feel related | Palette, proportion, material vocabulary, ornament density, animation character | Copying one silhouette or pattern literally |
| Lots of detail but still cheap-looking | Structural logic, material separation, visual hierarchy | Masking basic problems with more noise |
| Smooth animation but lifeless | Key poses, timing, weight, primary-secondary relationship | Applying the same easing to every track |

## Quick Check

- [ ] Is the subject still recognizable after tier-three ornament is removed?
- [ ] Is the view matrix complete, with no missing parts, missing textures, or see-through from any angle?
- [ ] Can every prominent detail state its information value?
- [ ] Is there one clear focal point and enough quiet area?
- [ ] Does it hold up under the actual gameplay view?
- [ ] Does series consistency come from shared laws rather than mechanical copying?
- [ ] Has at least one low-value distraction been removed or weakened?

## Sources

- [Blockbench: Minecraft Style Guide](https://www.blockbench.net/wiki/guides/minecraft-style-guide)
- [Game animation principles and readability](https://gamineai.com/blog/game-animation-principles-from-sprites-to-3d-character-movement)
