# Before Work: References, Quality Scoring, and the Temp Directory

## Scope

Run this intake for any new or rebuilt model, texture, character, or creature, before choosing a build method.

For review, recolor, or small adjustments, searching is optional, but the user's brief or the existing asset remains the source of truth.

## Step 1: Check Whether the User Supplied a Reference

In order:

- Attachments and images in the message.
- Files or links the user referenced with `@`.
- Art books, key art, or screenshots the user explicitly points to in prose.

Rules:

- **Supplied**: use it directly, do not search. Search only if it is clearly insufficient — missing side and back, subject under 256 px, heavy compression.
- **Not supplied**: move to web search.
- **Do not** treat unrelated old images in the workspace as references. Use earlier assets only when the user explicitly asks to follow that style.

## Step 2: Search for 2D References

The goal is **structure and proportion**, not a pretty image to copy.

Useful queries:

- `<subject> turnaround`, `<subject> model sheet`, `<subject> orthographic`
- `<subject> character design sheet`
- `<subject> concept art front side back`
- `pixel art <subject> sprite sheet`

Prefer official art books, model sheets, animation settees, game key art, and character pages on reputable wikis. Avoid AI composites, watermarked images, thumbnails, heavy filters, and screenshots with large occlusions.

Volume: 3–8 candidates, covering at least front and side, ideally back and one detail close-up.

## Step 3: Score Quality

0–2 each, 12 total:

| Item | 0 | 1 | 2 |
|---|---|---|---|
| Resolution | subject <256 px or blurry | 256–512 px | ≥512 px, or long edge ≥800 |
| View coverage | front only | front plus one side or back | front, side, back |
| Silhouette clarity | merges into background | readable | clean edges, traceable outline |
| Color information | grayscale or heavy filter | colored but shifted | clear local color, readable shading |
| Structural completeness | key areas cropped | minor occlusion | full body or full object |
| Style consistency | candidates conflict | locally inconsistent | one coherent set |

Decision:

- **≥8 with at least 1 in both view coverage and silhouette clarity**: adopt.
- **6–7**: usable but insufficient; search more or calibrate proportions from the brief.
- **≤5**: reject; do not use as a modeling basis.

## Step 4: Check Fit Against the Brief

Verify:

- Subject and type match (character, creature, prop, block).
- Proportion and build match (head ratio, weight, apparent age).
- Clothing, palette, and signature features match.
- Nothing the user explicitly rejected is present.
- Style target matches (vanilla, modded, realistic, chibi).

Three outcomes:

- **Full match**: primary reference.
- **Partial match**: extract only the matching parts (structure, proportion, local material); change the rest per the brief.
- **Conflict**: the brief wins; the reference drops to structural reference and no longer drives shape or palette.

## Step 5: After Adopting a Reference

1. Record in `.temp/notes/ref-review.md`: source links, scores, adopt or reject, extracted proportion numbers.
2. Convert the reference into modeling evidence: crop front/side/back views and annotate head height, shoulder width, leg length, part sizes.
3. **Extract structure and proportion only; never copy pixels.** Pixel-level copying brings both licensing risk and style mismatch.
4. Compare every render against the reference side by side, and write deviations back into `ref-review.md`.
5. State the reference source in the delivery note, along with its reference/fan-art status.

## When to Create Freely

Switch to free creation when any of these holds:

- No usable reference was found, or all scored ≤5.
- The reference conflicts with the brief and cannot be partially salvaged.
- Licensing is unclear and the use is commercial.
- The reference style cannot be reconciled with the target style.

Free creation still needs evidence. The brief leads; web information only fills in material, palette, structural common sense, and style references. Pin six things in writing before starting:

1. Type and function.
2. Proportion and build, as concrete numbers.
3. Silhouette memory points, no more than three.
4. Primary and accent colors.
5. Material and surface language.
6. Style tier (voxel scale and refinement).

Composition, pose, and lighting may be referenced; shape and palette may not be copied. Record every assumption in the delivery note and mark it as built without an external reference.

## Temp Directory

Project root:

```
<workspace>/<project-name>/
├── <project-name>.bbmodel    # main project
├── textures/                 # exported textures
├── preview/                  # acceptance views (delivered)
├── build/                    # generation scripts (optional)
└── .temp/                    # all process artifacts, not delivered
    ├── ref/                  # reference copies
    ├── crop/                 # crops and enlargements
    ├── shot/                 # process screenshots
    ├── compare/              # reference vs current render
    └── notes/                # ref-review.md, proportion notes, decisions
```

Rules:

- **All** temporary references and screenshots go under `.temp/`, never scattered in the project root or on the desktop.
- `.temp/` is excluded from the delivery list but kept after delivery so work can be reproduced and audited.
- Acceptance views live in `preview/`; process screenshots in `.temp/shot/`. Do not mix them.
- Once the project name is chosen, do not rename the directory; renaming breaks references and script paths.
- Never delete other people's files. If cleanup is needed, remove only files you generated inside this project's `.temp/`, with consent.

## Naming

Format:

```
<kind>_<subject>_<view>_<size>_v<NN>.<ext>
```

| Field | Values | Note |
|---|---|---|
| kind | `ref` / `crop` / `shot` / `cmp` | reference, crop, screenshot, comparison |
| subject | `full` / `head` / `torso` / `cape` … | lowercase snake_case, one subject per image |
| view | `front` / `back` / `left` / `right` / `top` / `bottom` / `3q` / `closeup` | camera or view |
| size | `512x512` | only for crops or when size disambiguates; optional |
| vNN | `v01`, `v02` | two-digit version, increments, never overwrites |

Examples:

```
ref_full_front_1024x1024_v01.png
crop_head_front_512x512_v01.png
shot_torso_3q_800x800_v03.png
cmp_full_front_800x800_v02.png
```

Hard rules:

- Lowercase ASCII, underscores, no spaces, no Chinese characters, no parentheses, no timestamps.
- New versions increment `vNN`; never overwrite the previous file.
- One subject per image; do not collage several parts into one screenshot and call it `shot_full`.
- If the original reference filename is unusable, rename it and keep the original link in `ref-review.md`.

## Checklist

- [ ] Was the user's reference checked first?
- [ ] If none, was a search run, covering at least two of front, side, and back?
- [ ] Were the six items scored, with adopt or reject recorded?
- [ ] Does it fit the brief, with the brief winning any conflict?
- [ ] Was structure and proportion extracted, without copying pixels?
- [ ] In free creation, were six things fixed in writing and the lack of external reference stated?
- [ ] Are all temporary images inside the matching `.temp/` subfolders?
- [ ] Does naming follow `kind_subject_view_size_vNN`, free of spaces and Chinese?
- [ ] Are acceptance views in `preview/` and process shots in `.temp/shot/`?

## Sources

- [Blockbench: Minecraft Style Guide](https://www.blockbench.net/wiki/guides/minecraft-style-guide)
- [Blockbench: Bedrock Modeling and Animation](https://blockbench.net/wiki/guides/bedrock-modeling/)
