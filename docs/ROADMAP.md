# Omni roadmap

> **dev26 supersedes mastery references below:** mastery system removed — all abilities/passives/ult unlocked at full scaling when a power is gained; no mastery XP/gates/command/config. Historical numbers kept for reference.


Goal: grow the MVP into a full "awaken a Main Power by surviving
near death, master it, become a legend" experience. Phases are ordered so each one builds on the
last and stays playable. Sizes are rough (S = an evening, M = a few
sessions, L = a project).

## Phase 0 — MVP (done)

- (Historical) scrolls/G switch - replaced: ONE permanent Main
  Power via rare cause-based Awakening (v2.8.0, silent failure)
- Stamina, mastery to 100 (unlock 0/15/35/60/85, passives,
  capstone, visual tiers), character levels, stat points
- Catalyst scroll ingredient, HUD, K screen, `/omni` commands
- AI-handoff docs: AGENTS.md, POWER_TEMPLATE.md, TESTING.md

## Phase 1 — More powers + 5 abilities each (M)

- Add powers until the pool feels varied (ice, nature, gravity,
  sound, blood, light...). Each is one class — see POWER_TEMPLATE.
- DONE in 1.5.0: 5 abilities per power + passive skill-tree nodes
  (M10/25/40/55/70/90) + M100 capstone + skill-tree screen.
- ~~Scroll rarity tiers~~ (scrolls legacy since v2.8.0).

## Phase 2 — Config + admin tools (S–M)

- Forge config (`ModConfigSpec`): awakening chances/cooldown, stamina
  base/regen, XP rates, enable/disable individual powers. Read config in `OmniLogic`/`OmniData` derived values.
- Admin menu: op-only screen (or richer `/omni` subcommands:
  `give <player> <power>`, `points <player> <n>`, `info <player>`).
  Commands first — cheaper than a GUI and scriptable.
- Datapack-able power definitions? Only if needed; code powers are
  more flexible. Skip unless non-coders must add powers.

## Phase 3 — Trials (M)

- Mastery gates: at mastery 50/75, require a **trial** to unlock the
  next ability tier (kill X mobs with abilities, survive Y seconds
  below 3 hearts, defeat a trial guardian...).
- Implementation: trial state in `OmniData` (active trial id +
  progress), progress hooks in `ModEvents` (kill/hurt events),
  trial definitions as small classes like powers (`trial/` package),
  K screen shows current trial + progress. Sync after progress change.

## Phase 4 — Bosses (L)

- Custom boss entities tied to powers (e.g. Emberheart trial boss).
  Needs: entity class + attributes, renderer/model/texture (client),
  boss bar (`ServerBossEvent`), arena summon item/structure, loot.
- Start with ONE boss reusing vanilla model shapes (scaled zombie/
  wither skeleton with custom texture + ability AI goals) before
  custom models. AI goals can reuse ability-style effects.
- Boss drops: relic items (Phase 5) / guaranteed Catalyst / stat points.

## Phase 5 — Relics & gear (M)

- Relic items: passive bonuses while held/worn (curios-like without
  the dependency: check inventory/hotbar, or armour slots).
  Examples: +max stamina, mastery XP multiplier, ability cost cut.
- Implementation: relic = item + effect hook evaluated in
  `OmniData` derived values or tick; keep bonuses server-side and
  synced. Crafting/boss drops as sources.
- Power-infused weapons (right-click = ability at reduced cost).

## Phase 6 — Prestige (M)

- At mastery 100 + character level cap: **prestige** — reset mastery
  and character level, gain a permanent prestige rank + small
  permanent bonus (e.g. +2% damage per prestige, cosmetic title/
  particle aura).
- Implementation: `prestige` field in `OmniData` NBT, prestige action
  in `OmniLogic` with confirmation in K screen, title in chat via
  `PlayerEvent.NameFormat` or prefix component.

## Phase 7 — Trading & teams (M–L)

- Power trading: two players swap powers via a trade screen/packet
  flow (request → accept → server swaps `powerId`s, mastery stays
  per-player-per-power). Validate everything server-side; timeouts
  and distance checks to prevent abuse.
- Teams: party system (invite/accept/leave), friendly-fire toggle for
  abilities (check team in `AbilityUtil.nearby` filtering or in
  `hurt`), shared mastery XP bonus when fighting together.
- Implementation: team data in a world-level SavedData (not player
  capability), packets for invite/accept, K screen team tab.

## Phase 8 — Polish & release (M)

- Sounds/particles pass per ability; scroll-learn cutscene feel
  (slow-mo is hard — use FOV kick + particles + sound instead).
- Advancements for awakening/mastery/boss kills (datapack JSON).
- JEI/REI compat (optional dependency).
- Balance pass with config values; multiplayer test with 2+ clients.
- Publish: Modrinth/CurseForge page, screenshots, changelog.
  Bump `mod_version` in gradle.properties per release.

## Idea (not final): single-move scrolls

- Owner idea, NOT decided/built: future scrolls that teach one
  extra move (not a whole power), fitting the Main Power design.
  Do not build until the owner confirms the design.

## Notes for whoever implements a phase

- Follow AGENTS.md rules (server-authoritative, sync after change,
  sidedness, ids are forever, NBT both ways).
- New persistent state → `OmniData` + NBT. World state → SavedData.
- New packets → register in `ModNetwork`, bump protocol version if
  packet shapes change.
- Test each phase with docs/TESTING.md before calling it done.

## Wood DONE v3.0.0 (2026-12-23) + logical ult destruction audit
- Frost DONE v2.9.0: Frost Shard, Ice Dash, Glacial Prison, Ice Spikes, Absolute Zero (ult destroys blocks). Awaken: freezing/powder snow/stray. Storm recoloured electric blue + small purple accents.
- Wood (ex-Thornweaver): Wood Whip, Root Trap, Poison Bloom, Wood Build, Giant Tree (ult destroys blocks). Awaken: poison near-death. Reference: docs/references/wood-concept.webp — user: keep exactly same look as close as possible.
- Wood passive: slow healing when near a tree / inside a forest (throttled biome+log check). NO green particle swarm — owner 2026-12-23: "no green partical swarmp its leggi"; healing is silent, hearts only.
- Frost/Wood attacks use real models/blocks (ice crystal, ice trail/prison/spikes; vine arm, root models, flower, log wall, growing tree), not particles only — owner asked what attacks will use and approved the concept look.
- Stormborn display name -> Storm. Frostborn -> Frost.
- Every move gets a different casting animation pose.
- All ults destroy blocks (protected: bedrock/obsidian/containers/portals/spawners).

- v3.0.0 DONE: Wood power + Frost ult logical destruction fix + all-7-ult audit (see README table). Next: owner approval / push+release decision. Graviton/Bloodreaver/Solaris/Chronos remain unchosen suggestions only.
