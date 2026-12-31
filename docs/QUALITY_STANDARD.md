# Omni Quality Standard — Anti-AI-Slop Summary

Source PDF (user-supplied, 2026-12-26):
[`ANTI_AI_SLOP_QUALITY_STANDARD.pdf`](ANTI_AI_SLOP_QUALITY_STANDARD.pdf)
— *Minecraft Modding Anti-AI-Slop & Artistic Quality Standard*,
Operational Handbook v1.0, 20 pages. This file is Omni's working
summary; the PDF is the full reference. Read before a feature
begins and again before any release.

## What AI slop is

Content that exists because it was cheap to produce, not because a
player needs it: no clear gameplay purpose, generated in bulk
without a brief, never run in game, or copying vanilla/popular-mod
content without a reason. One failure is a defect; two is slop.
Filler items, cloned recolours, muddy textures, placeholder assets,
unverified claims, dead content and stat soup are the named forms.
Quantity is the wrong measure: every addition costs testing,
balance, maintenance and player attention.

Artistic AI-assisted work is the opposite loop: a brief names the
player moment first, AI drafts options, a person/agent picks
against the brief, assets are cleaned to palette, everything is
played in a real world, and what fails is cut even if cheap.
Dividing question: did someone decide what this is for, look at it
in game, and accept responsibility for it?

## Eleven design principles

1. Feature purpose — state the player moment or do not build it.
2. Originality — new behaviour/form/context; recolour is a variant.
3. Vanilla compatibility — extend mechanics, never break silently.
4. Cohesive world-building — everything has a reason/cost in-world.
5. Visual language — one shape/line/detail rule set mod-wide.
6. Silhouettes — reads as a clear black shape before colour.
7. Palettes — fixed, limited, shared; new hues need a reason.
8. Texture readability — reads at 1× and GUI size; detail that
   disappears at scale is noise.
9. Animation — motion explains state/action; short, purposeful.
10. Sound — each sound marks a clear event; reuse before adding.
11. UI — show what the player needs next, vanilla grammar first.

A principle is real only when it changes a decision; record which
principle drove which choice in the feature brief.

## Asset standards

- One pixel grid per asset family; no mixed scales in one set.
- One light direction (upper left) for every sprite.
- Fixed shared palette (example cap: 12 colours), written list.
- One outline rule: 1px dark outline or none, never both.
- Silhouette test first; one highlight + one shadow per material.
- Test at 1×, GUI scale and in hand; never colour-alone identity.
- Reject generic AI artefacts: smeared gradients/soft glow,
  stray pixels/noise, impossible geometry, mixed rendering styles,
  fake text. Verify licence and credit; never ship placeholder,
  missing-texture or unlicensed assets.

## Gameplay / engineering standards

- Every mob/item/weapon/armour/structure/ability: one clear role,
  stated benefit + stated cost, wins somewhere and loses elsewhere,
  no strict-upgrade-without-trade-off, no invulnerability stacking.
- Abilities: cost (cooldown/resource/risk) + visible state.
- Progression gated by meaningful tasks, not grind alone.
- Multiplayer: server validates all client input; two players
  cannot race-duplicate; effects sync; dedicated-server tested.
- Accessibility: not colour-alone, readable contrast, keyboard usable.
- Inspect before coding: Minecraft/loader/Java/dependency versions
  from build files, official docs per touched system, existing
  code map. Verify every API/registry/format for this version.
- Client/server separation; registries once, correct phase,
  lowercase namespaced ids; data files validated + reload-tested.
- Small single-job classes, comments on intent, no unread generated
  code merged. No per-tick work that can be event-driven; profile
  before/after. Do not touch unrelated files; report them instead.

## Workflow — nine stages, exit criterion each

1. Concept — player moment in one paragraph.
2. Design brief — purpose, principles, what it will not do.
3. Research — confirmed APIs/versions/doc links.
4. Scope — smallest version serving the moment; cut list written.
5. Implementation — one increment at a time; builds + runs in game.
6. Test — matrix below, statuses recorded.
7. Polish — art/sound/UI reviewed in game at 1×.
8. Integration — alongside existing mod + companions, no regressions.
9. Release notes — only verified behaviour + known limits.

Stages 5–7 repeat per increment, recorded before integration.
Visual redesigns add Omni's approval gate before stage 5: exact
references, target vs rejected, mapping per variant, user approval.

## Testing matrix — Run / Assumed / Not run

Clean startup, dedicated server + join, multiplayer two clients,
survival fresh world + save/reload, resource reload (F3+T),
performance profile before/after, edge cases (full inventory, zero
durability, creative, dimension change, death mid-action),
compatibility companions or "not tested", regression re-run.
Only **Run** results may support a release-note claim.

## Rubric — 100 points, pass 85, blockers override

| Criterion | Points | Evidence |
|---|---:|---|
| Gameplay usefulness | 20 | Players choose it for its moment |
| Art direction | 20 | Silhouette/palette/light consistent, in game 1× |
| Originality | 15 | New behaviour/context, no copy as new |
| Technical correctness | 20 | APIs confirmed; startup/server/reload Run |
| Balance | 15 | Wins somewhere, dominated nowhere |
| Polish & performance | 10 | No artefacts/placeholders; measured cost in budget |

- **85–100 + no blockers: Pass/Accept.**
- **70–84: Revise** — name the lowest criterion, fix, re-review.
- **0–69: Redesign** from the brief.
- Outcomes: Accept / Simplify (cut scope) / Redesign / Ask user
  (taste, scope, licence or policy choice — one question, 2–3 options).
- **Hard blockers, any score:** critical bugs, crashes (startup,
  dedicated server, world load, resource reload), licensing problems.
- Always reject: filler for count, cloned recolours, placeholder/
  unlicensed assets, unrun testing/compatibility claims, giant
  one-shot unread changes, invented APIs, unrelated-file changes,
  unreachable content.

## Review + release gate

Separate reviewer from author: concept, code, art and release
reviews return checkable findings (file/location/severity/fix).
Pre-release checklist (20 items, PDF §13): versions/deps recorded,
docs read, APIs confirmed, brief written, scope clean, art at 1×/GUI,
palette/light consistent, assets licensed, no placeholders,
client/server separated, server validates input, registries correct,
data reload passes, clean startup, dedicated server + second player,
survival + restart, performance measured, unrelated files untouched,
rubric ≥85 no blockers, known limits/untested companions stated.
One unchecked blocker item stops the release.

## Omni application notes

- Suits: silhouette/bulk first, palette per material family,
  geometry before texture, 20° ear-up visor rule, straight idle,
  boot-sole flame contract, assembly visibility, flight states.
- Proof: real client screenshots/video, inspected full-size,
  target vs rejected, honest Run/Assumed/Not-run gaps.
- References give style/silhouette/mechanic direction only;
  original geometry/textures/names, no copied mod/Marvel assets.
- GitHub: this summary + PDF live in `docs/`. The text summary
  pushes via connector snapshot; the PDF binary needs the
  signed-in browser upload route (snapshot carries text only).
  Dev-line files are not pushed until user approves that line.
