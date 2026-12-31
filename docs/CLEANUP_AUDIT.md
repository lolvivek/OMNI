# Cleanup Audit — 2026-12-25

Scope: `~/workspace/omni-mod` only. No `.java`, tests, gradle files,
`src/main/resources` assets, `tools/*.py`, AGENTS.md, README.md, licences,
current plans, or approved reference boards were touched. Parallel agents
were editing Java during this pass, so byte totals may drift slightly.

## Before / after

| | Files | Bytes |
|---|---|---|
| Before | 367 | 27,824,294 (28M) |
| After (before this audit file) | 348 | 26,144,488 (26M) |
| Deleted | 19 files | 1,683,825 B (~1.6 MiB) |

Net byte drop is ~4 KB less than deleted bytes because of parallel Java edits.
No exact-duplicate files (md5) existed anywhere in the project.
Biggest remaining weight: `docs/images` ~11M (README GIFs), 
`docs/reference-research` boards 9.65M (approved, kept), `docs/references` 1.6M,
`src` 3.5M.

## Deleted (all verified 0 references in README/docs/src, except noted)

- **Generated / gitignored — 7 files, 508,386 B**
  - `build/libs/omni-1.0.0.jar`, `omni-1.1.0.jar`, `omni-1.2.0.jar`,
    `omni-1.3.0.jar` (371,432 B; identical-size copies already exist in
    `~/workspace/your_files/`, untouched) and the now-empty `build/`
  - `tools/__pycache__/make_suits.cpython-312.pyc` (136,954 B)
  - `logs/latest.log`, `logs/debug.log` (both 0 B) and empty `logs/`
  - Note: `docs/TESTING.md:13` still shows `build/libs/omni-1.3.0.jar` as an
    example path — stale version example, coordinator may refresh it.
- **Superseded screenshots — 6 files, 1,068,340 B**
  - `docs/images/omni-hud-v2.png`, `omni-hud-v3.png`, `omni-hud-v4.png`
    (README uses `omni-hud-v5.png` only)
  - `docs/images/omni-stats-v2.png`, `omni-stats-v3.png`, `omni-stats-v4.png`
    (no stats screenshot is referenced anywhere)
- **Uncited raw reference-search downloads — 6 files, 107,099 B**
  - `docs/reference-research/Minecraft-Blockbench-3D-armor-model.json`,
    `Minecraft-mech-suit-armor-model.json`,
    `jetpack-thruster-flame-armor-flying.json`,
    `powered-armor-concept-art-full-body.json`,
    `sci-fi-heavy-armor-suit-concept-art.json`,
    `sci-fi-stealth-armor-suit-concept-art.json`

Verification: grep for every deleted filename across `*.md/*.java/*.py/*.json/*.gradle`
= 0 hits (sole exception: the stale TESTING.md example above; `run/logs/latest.log`
mentions there are a different path).

## Kept — uncertain, coordinator/user decides

- `docs/animations/` — 39 files, ~146 KB. Fully regenerable by
  `tools/make_animations.py` from `AnimClips.java`; nothing loads them, but
  `AnimClips.java`'s comment points at the dir as the Blockbench-editable export.
  Delete + update that comment, or keep as editing source.
- `docs/images/gif-awakening.gif` — 182 KB, the only GIF not referenced by
  README (other 12 are). Add to README/Modrinth or delete.
- `docs/references/` — 4 concept images, 1.6M, referenced from code comments,
  CHANGELOG and ROADMAP for shipped Frost/Wood powers. Archive candidates once
  no longer used as design reference.
- `LICENSE.txt` — 27.7 KB Forge MDK LGPL text sitting next to the project's MIT
  `LICENSE`. Looks like MDK leftover and invites licence confusion; not deleted
  because licences were out of scope.
- `docs/reference-research/{pinterest-minecraft-armor,minecraft-mech-armor,powered-armor-stance}.json`
  — 48 KB raw search dumps kept only because `DESIGN_LANGUAGE.md` cites them as
  provenance; delete together with editing those citations if unwanted.
- Reference boards (9.65M) and README GIFs (~10M) kept per instructions;
  resizing/compressing them is the only remaining multi-MB saving.
- `docs/START_HERE.md`, `docs/ARMOR_BUILD_PROGRESS.md` have 0 inbound references
  but are current docs — kept.

## Jar audit — `~/workspace/your_files/omni-4.0.0-dev2.jar` (read-only)

Verdict: **clean.** 1,265,938 B, 346 entries, 2,740,113 B uncompressed.
163 classes (1.12M), 18 suit geo (1.09M), 45 ability icons (226K),
36 suit textures (102K), 29 other textures (136K), 1 suit animation (55K),
lang/models/blockstates/particles ~1K, META-INF + pack.mcmeta.
No duplicate paths, **0 `software/bernie` GeckoLib classes**, no test/docs/
reference/research/.md/.py/.gif/.webp/.bbmodel entries.
Largest entries: suit `.geo.json` files (58–68K each), then
`textures/gui/parchment.png` (62,619 B — see unused candidate below).
Minor: empty `data/omni/` dir entry and a 204 B
`fernflower_abstract_parameter_names.txt` (not in src; ForgeGradle/MDK artifact).

## Unused code/assets/lang scan (report only, nothing deleted)

- **Candidate: `src/main/resources/assets/omni/textures/gui/parchment.png`**
  (62,619 B, largest texture in jar) — 0 references in all Java
  (`grep -ri parchment src/main/java` = 0); only stale mentions in AGENTS.md:249
  and docs/TESTING.md:114. Coordinator to confirm + delete.
- **Candidate: empty dir `src/main/resources/data/omni/`** — ships as empty
  `data/omni/` in the jar; remove if no datapack content is planned.
- No unreferenced Java classes: all 111 `.java` files are referenced from
  another file. Lang: all 16 keys used in code or auto-used by registry naming
  (entity/block/item). Assets: all 18 suit geo + 36 suit textures (incl.
  dynamic `_glowmask`) match the 18 `SuitDesign` ids; 9 power icons + 45 ability
  icons match the 9 power ids via dynamic `power.id()` paths; particle
  textures match `particles/*.json`. No other unreferenced assets found.
- Quality note (not cleanup): `wood_2.png`/`wood_3.png` and `archeart_*.png`
  ability icons are <1 KB, likely placeholders.

Addendum (coordinator): deleted unused `parchment.png` (62,619 B,
0 references) + empty `data/omni/` dirs. Final jar 344 entries,
1.2M, 0 GeckoLib classes, 0 parchment. Project after: 348 files, 26M.
