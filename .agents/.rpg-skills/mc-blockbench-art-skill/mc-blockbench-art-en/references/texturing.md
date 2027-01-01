# Texturing: Color, Density, Shading, and Material

## Purpose

Use purposeful pixel organization to communicate silhouette, volume, material, and theme. Do not equate high resolution, many colors, or dense texture with refinement.

## Palette

### Build Value Steps Before Expanding the Palette

- Start from the middle value that represents the material's local color.
- Add one main dark and one main light first; verify volume and readability.
- Add transition colors only when the existing steps cannot separate faces, materials, or focus.
- Keep adjacent steps distinguishable with relatively even spacing; delete colors whose difference only shows at extreme zoom.
- Reuse suitable mid-tones or neutrals across a series to strengthen cohesion.

### Use Value, Hue, and Saturation Together

- Avoid generating every step by adding black or white; that reads as plastic and monotone.
- Allow modest hue and saturation shifts between shadows and lights to express lighting, material, and mood.
- Do not mechanically apply "cool shadows, warm lights"; follow theme and actual appearance.
- Let high saturation and high value serve the focus, not the whole surface.
- Check that the brightest highlight still carries local color and the darkest shadow still carries structure.

### Palette Decisions

| Goal | Preferred strategy | Watch out for |
|---|---|---|
| Clear recognition | Separate subject and background with mass and value | Interior color outshining the contour |
| Series unity | Shared color bias, neutrals, and accent rules | Identical palettes copied across every asset |
| Rare or premium | Limit accent area; few high-quality focal points | Full-surface saturation, brightness, and glow |
| Natural material | Organized but irregular variation | Per-pixel randomness |
| Fantasy material | Distinctive hue shift plus a clear focal cue | Multiple competing effect colors |

## Pixel Density

### Separate Resolution From Density

- Image resolution is canvas size; pixel density is the scale of detail on the actual surface. A bigger image does not automatically give better density.
- Confirm asset type, target style, existing specs, and actual display size before deciding information volume.
- Keep one pixel scale within an asset or a matched set; avoid fine pixels in one area and coarse pixels in another.
- Do not add speckle to fill emptiness; empty and quiet masses can strengthen material and focus.
- In vanilla Minecraft item or block sprites, 16×16 is common but is not a universal standard for models, characters, or atlases.

### Delete Low-Value Pixels

- Remove isolated pixels imperceptible at the actual size.
- Merge micro color clusters that contribute no material, volume, or contour.
- Fix irregular step lengths and stray double pixels in diagonals and curves.
- Do not keep random noise for a "handmade" feel.

## Atlas Budget and Texture Count

### Compute the Need Before Choosing a Count

Treat textures as a limited pixel budget rather than painting first and cramming later. Required pixels are roughly:

```
Σ (visible surface area of part × target pixel density²)
```

Target density by part. Variation within one asset is fine, but same-tier parts should not differ noticeably:

| Part | Target density (px per model unit) | Basis |
|---|---|---|
| Primary identity (face, front pattern, nameplate) | 3.0–4.0 | Facial features or text need 4–5 pixel layers |
| Hair, trim, emissive parts | 2.5–3.0 | Directional texture and hard highlights |
| Torso and clothing | 2.2–2.5 | Folds, value steps, pattern |
| Limbs | 2.0 | Folds and value steps suffice |
| Large cloth (cape, skirt, banner) | 1.5–2.0 | Reads from massed value and pattern, not fine grain |

### Derive the Count From the Budget

- Atlas occupancy above 85%: crowded, no gutter, must split or increase resolution.
- Atlas occupancy below 55%: wrong split or waste; consider merging.
- Any part measured below its tier's lower bound: split the atlas; never compress that part to make room.
- More than 3 major material families in one image: split.

**One image equals one material family plus one viewing-distance tier.** Do not divide evenly by body-part count, and do not merge for the sake of a tidy file list.

| Asset | Typical count | Image size |
|---|---|---|
| Item, block | 1 | 16²–32² |
| Mid-size entity | 2–3 | 32²–64² |
| Character, large complex model | 4–8 | 64²–128² |

Typical failure: packing a character's face, skull sides, ears, bangs, back hair, side hair, and hair ornament into one 64². The face ends up with twenty-some pixels, competing with the back hair for the same space, and neither reads. The fix is to give the primary identity its own image even if the rest needs one more.

### Slot by Sub-Structure

Texture slots should follow the structural split:

- One L2 sub-structure maps to one slot; a part spanning two images must be declared.
- One material family never splits across two images; one sub-structure never mixes two families.
- The two highest-weight parts claim pixels first; the rest follow the budget.
- When a sub-structure is split, merged, or renamed, update slots and UV regions in the same pass.

## UV Packing and Seams

- **Leave a gutter**: at least 1 px on a 64² image, 2 px on 128². Islands must not touch, or filtering and scaling bleed colors.
- **One orientation**: u horizontal, v vertical. Do not rotate islands 90° to save space; it turns wood grain, hair strands, and stripes the wrong way on the model.
- **No cross-material UV sharing**: mirrored pairs may share, but name them as mirrored and accept that the two sides cannot be painted differently.
- **Cluster families**: keep one material family's islands in one region so the palette and value range stay unified.
- **Same density adjacent**: neighboring islands should be within 15% target density, so one area is not sharp while another is blurry.
- **Hide seams in structure**: put seams at corners, lower edges, hard material breaks, or backlit faces; never across the primary face or a large gradient.

## Shading

### Overall First, Then Local

1. Establish main regions and basic lighting with large color masses.
2. Explain face relationships and volume with main darks and lights.
3. Express material with a few local color shifts.
4. Handle focus, wear, and ornament last.

If step one does not hold, do not rescue it with detail.

### Organize Lighting by Asset Type

- **Items**: silhouette first, then volume, then surface properties. Vanilla items often use upper-left light, but series conventions can override.
- **Entities**: keep value hierarchy across top, front, bottom, and back, and check volume within each face.
- **Blocks**: avoid a tile that works alone but forms an obvious light-dark repeat when tiled.
- **Held items and equipment**: balance close-range material with silhouette and highlight placement at common held angles.

### Layering and Values

Depth from stacking only exists if value separation supports it:

- Keep 3–4 value steps between stacked sheets, or the front-to-back read collapses no matter how many layers you add.
- The nearer layer sits slightly brighter or darker depending on the main light, consistently across the asset.
- Grooves, inner faces, and covered layers drop 1–2 steps; do not rely on outlines.
- Never crush shadows to pure black; dark clothing starts from a deep gray around #1a1a20 so structure survives.
- Use value steps within a material and color clusters plus edge hardness across materials; do not substitute one for the other.

### Avoid Common Shading Problems

- **Pillow shading**: brightening concentrically from edge to center, which inflates a flat plane.
- **Sandwich shading**: mechanically lighting one side and darkening the other, ignoring actual face relationships.
- **Banding**: value steps queued along a straight line, diagonal, or corner, exposing the pixel grid and warping shape.
- **Mechanical outlining**: the same dark color on every internal edge, chopping structure apart.
- **Over-dithering**: large checkerboards or random interleaving to fake a gradient, dirtying small textures.

## Material Texture

Express material through cluster size, direction, edge, contrast, and relative placement. Define how it reacts to light before adding surface pattern.

| Material | Effective cues | Trade-offs |
|---|---|---|
| Metal | Hard-edged highlights, controlled value breaks, local reflectivity | Avoid even noise and equally bright edges |
| Stone | Irregular but clustered patches, low-mid contrast, few cracks | Avoid per-pixel randomness and even speckling |
| Wood | Directional grain, rhythmic density, occasional knot or end grain | Avoid directionless noise and dense parallel lines |
| Cloth | Wider soft clusters, low high-frequency contrast, plausible fold direction | Avoid hard specular and too many sharp highlights |
| Leather | Restrained highlights, larger clusters, wear at edges and creases | Avoid metal-like reflections |
| Crystal or frost | Clear facets, cool value range, few sharp highlights, controlled translucency | Avoid uniformly bright surfaces and equal contrast everywhere |
| Rough or dirty surfaces | Wear and stains with a usage logic along edges | Avoid even aging across the whole area |

## Detail Choices

### Worth Adding

- Distinguishes two currently similar materials.
- Explains an edge, connection, fold, thickness, or wear pattern.
- Establishes a series focal point or functional marking.
- Provides close-range layering after the large masses already work.

### Worth Removing

- Fills emptiness without carrying material or function.
- Becomes noise at actual display size.
- Makes soft material look hard or rough material look mirror-like.
- Creates abrupt repetition, directional conflict, or periodic focus when tiled.
- Obscures silhouette, transparent areas, or key structure.

## Review by Asset Type

### Items

- Check outer contour and transparent areas before interior texture.
- Reduce tiny narrative marks; keep functional and material cues.
- Small items may sacrifice realistic proportion for readability; do not force every structure into the grid.

### Blocks

- Judge the single tile and the tiled field together.
- Check repetition early with few value steps, then add shading and material.
- Control unique patches, bright lines, and directional texture so no obvious periodic pattern forms.

### Entities, Equipment, and Held Items

- Organize masses around three-dimensional volume and part zoning.
- Check faces that motion may expose; no hidden area should reveal unfinished texture.
- Let surface detail follow contour and motion instead of over-investing in a flat local effect.

## Texturing Checklist

- [ ] Does silhouette resolve before shading and texture?
- [ ] Are value steps distinguishable, balanced, and material-appropriate?
- [ ] Are there mergeable near-colors or non-informative noise?
- [ ] Does shading describe volume rather than pillow, sandwich, or banding?
- [ ] Is material expressed through organized clusters and highlights?
- [ ] Is pixel density consistent, with no purposeless mix of fine and coarse?
- [ ] Is the texture count derived from the pixel budget rather than file count?
- [ ] Does each texture slot map to one L2 sub-structure?
- [ ] Do stacked sheets hold 3–4 value steps, so the layering reads?
- [ ] Are atlas occupancy and material-family count within limits?
- [ ] Is quiet space preserved and the focus clear?
- [ ] Are items readable at actual size, with clean transparent edges?
- [ ] Do blocks hold both alone and when tiled?
- [ ] Do entities retain material and volume after changing angle and in motion?

## Sources

- [Blockbench: Minecraft Style Guide](https://www.blockbench.net/wiki/guides/minecraft-style-guide)
- [Minecraft art style (Chinese mirror)](https://miemiemethod.github.io/bedrock-docs/guides/tools/blockbench/minecraft-style)
- [How to Build a Texture Atlas for 3D Assets](https://www.messypoly.com/learn/texture-atlas-3d-assets): padding plus edge dilation; mip chains eat narrow gutters
- [Texture Atlas: Pack Game Materials Without Bleeding](https://craftpbr.com/guides/texture-atlas): derive atlas size from density and area; clamp does not protect internal island borders
- [UV Unwrap Low Poly Models](https://lowpoly3d.com/en/tools/uv-unwrap-low-poly): allocate density by camera importance; keep seams off large gradients
