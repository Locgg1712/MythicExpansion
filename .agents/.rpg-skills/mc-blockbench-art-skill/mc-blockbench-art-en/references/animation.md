# Animation: Timing, Posing, Easing, and Secondary Motion

## Purpose

Make motion clearly communicate state, weight, speed, emotion, and character. Naturalness does not mean every part moves continuously, and smoothness does not mean every track uses the same soft interpolation.

## Action Intent and Visual Hierarchy

First define the action intent in one sentence, such as "land heavily," "scan the surroundings briskly," or "lock onto a target mechanically." Then separate:

- **Primary action**: directly communicates state and function; readability is the first priority.
- **Supporting action**: reinforces weight, direction, material, or emotion.
- **Ambient motion**: provides a sense of life and environment without interfering with the first two.

Decorative motion must not delay game feedback, hide attack anticipation, or blur key poses. If removing a motion does not reduce information, remove it or reduce its amplitude.

## Timing and Spacing

### Express Weight Through Time Allocation

- Heavy actions emphasize anticipation, contact, and recovery so force has a visible path.
- Light actions reduce unnecessary delay and keep response crisp.
- Fast actions may shorten transitions while retaining a recognizable start and result.
- Slow actions need pose change and center-of-gravity logic, not merely the same action stretched longer.

### Avoid Metronome Motion

- Do not give every action the same duration, pauses, and uniform speed.
- Give anticipation, action, contact, and recovery time ratios that match intent.
- Use spatial change between key poses to control impact and softness.
- Do not substitute more keyframes for timing design; extra frames provide finer control but do not create weight by themselves.

### Prioritize Game Feedback

- Let players read the start, effective moment, and end of an action in time.
- Strong enemy attacks may use clearer anticipation for readability, but avoid meaningless delay.
- Secondary follow-through on player-controlled actions must not postpone the primary response.
- Keep hit, damage, and interaction states synchronized with the visual focus instead of drowning them in ambient motion.

## Keyframes and Key Poses

### Pose First, Transition Second

Evaluate poses that contribute to the action's story:

- Start: are the current state and center of gravity clear?
- Anticipation: does it provide a readable preparation for direction and force?
- Drive or extreme: are silhouette, line of action, and emotion clear enough?
- Contact: are support points, collision relationships, and force credible?
- Recovery: does the character return to a controllable state while retaining appropriate inertia?

Not every action needs every stage. Omit stages that add no information, but do not let necessary states jump abruptly.

### Key-Pose Decisions

- If a static key pose cannot be read, do not fix it with easing or secondary motion.
- If two key poses express the same state and have no rhythmic value, merge or remove one.
- If an unreadable pose appears during a transition, inspect silhouette, center of gravity, and part occlusion instead of only adding in-betweens.
- Preserve concise, explicit posing in blocky Minecraft models; do not destroy shape language in pursuit of realism.

## Easing

Treat easing as a means of expressing motion character, not a global beautification filter.

| Motion character | Appropriate expression | Aesthetic caution |
|---|---|---|
| Natural start and stop | Gradual acceleration and deceleration | Do not flatten necessary impact and contact |
| Heavy landing | Clear contact, brief settle, moderate recovery | Avoid rubber-like continuous bouncing |
| Elastic or lively | Controlled overshoot and recoil | Keep amplitude from breaking volume and silhouette |
| Soft appendage | Delayed follow and gradual settle | Do not start and stop exactly with the body |
| Mechanical motion | Intentional constant speed, hard holds, or snap transitions | Keep the mechanical character consistent, not randomly stiff |
| Impact and hit | Compact transition and clear result pose | Do not weaken force with excessively long ease-out |

- Do not use one easing type for every track.
- Do not use overshoot and bounce as universal "liveliness" tools.
- Check whether smooth curves create accidental intersections, foot sliding, or false weightlessness.
- Let material, weight, and character determine the motion curve.

## Naturalness and Force Transfer

- Use anticipation to help the viewer understand the coming primary action.
- Use follow-through and overlap so parts do not all start and stop at once.
- Let organic joints and swinging parts follow credible arcs instead of mechanical straight paths.
- Keep center of gravity, support base, and contact points believable.
- Transfer force from the primary load-bearing area toward attachments; do not let a tip part move the whole body without reason.
- Preserve blocky volume; do not break model structure in pursuit of softness.

## Loop Naturalness

### Seam Continuity Is More Than Equal Values

Check the loop boundary for:

- Pose and orientation.
- Motion direction and speed.
- Center of gravity and support relationships.
- Sliding at feet, contact points, or suspension points.
- Phase and inertia continuity in secondary motion.

Remove non-designed jumps, sudden stops, jitter, and drift. If an intentional pause is needed, make it part of the rhythm instead of exposing the loop seam.

### Design by Loop Type

| Type | Focus | Avoid |
|---|---|---|
| Idle | Low-amplitude life, stable center of gravity, a few focus changes | Every part oscillating at the same frequency |
| Walk or run | Contact, weight transfer, limb rhythm, body rise and fall | Foot sliding and mechanical symmetry |
| Environmental motion | Stable regularity with moderate phase offset | Motion so strong it steals interaction focus |
| Mechanical loop | Predictable rhythm and intentional hard holds | Forcing organic rebound in the name of naturalness |
| Magical or fantastical loop | Thematic rhythm, suspension, secondary motion | Multiple tracks with equal amplitude and frequency creating clutter |

Small phase offsets can reduce mechanical repetition, but must not introduce random drift. A natural loop is not random variation on every cycle, nor a pile of noisy motion.

## Secondary Motion

### Add It Only After the Primary Action Is Clear

Secondary motion can express:

- Inertia: tails, cloth, pendants, or soft parts responding after the body.
- Material: soft, elastic, stiff, or heavy.
- Character: alert, languid, lively, imposing, or mechanical.
- Life: breathing, small observations, weight shifts, and occasional pose changes.

### Preserve Hierarchy

- Keep the amplitude, contrast, and frequency of secondary motion below the primary action.
- Let driven parts respond slightly after the body without meaningless delay.
- Do not move every attachment at once; choose the few parts relevant to the action.
- Weaken or remove secondary motion when it steals focus, blurs silhouette, exposes intersections, or interferes with feedback.
- Do not use continuous motion to hide problems in static form or key posing.

## Animation Checklist

- [ ] Is the one-sentence action intent clear?
- [ ] Can the key poses be read without explanation?
- [ ] Are primary, supporting, and ambient motion clearly ranked?
- [ ] Does timing express weight, speed, and emotion instead of uniform playback?
- [ ] Does every keyframe have narrative or transitional value?
- [ ] Does easing fit material and action character instead of being uniformly smooth?
- [ ] Are center of gravity, support, contact, and motion arcs credible?
- [ ] Are pose, direction, speed, and phase continuous at the loop boundary?
- [ ] Are there non-designed jumps, pauses, jitter, or sliding?
- [ ] Does secondary motion reinforce the primary action without stealing focus or delaying feedback?
- [ ] If half the decorative motion were removed with no loss of meaning, should it be simplified further?

## Sources

- [AzureLib: Using easing curves](https://moddedmc.wiki/en/project/azurelib/docs/blockbench/animating_in_bb)
- [The 12 Principles of Animation reference](https://animationreference.org/resources/12-principles-of-animation-reference)
- [Game animation principles and readability](https://gamineai.com/blog/game-animation-principles-from-sprites-to-3d-character-movement)
- [Blockbench: Bedrock Modeling and Animation](https://blockbench.net/wiki/guides/bedrock-modeling/)
