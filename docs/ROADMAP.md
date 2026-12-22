# Omni roadmap

Goal: grow the MVP into a full "awaken a superpower, master it, become
a legend" experience. Phases are ordered so each one builds on the
last and stays playable. Sizes are rough (S = an evening, M = a few
sessions, L = a project).

## Phase 0 — MVP (done)

- Awakening at ≤3 hearts, random power, 4 powers × 3 abilities
- Stamina, mastery (unlock 0/5/10), character levels, stat points
- Catalyst reroll, HUD, K screen, `/omni` commands
- AI-handoff docs: AGENTS.md, POWER_TEMPLATE.md, TESTING.md

## Phase 1 — More powers + 5 abilities each (M)

- Add powers until the pool feels varied (ice, nature, gravity,
  sound, blood, light...). Each is one class — see POWER_TEMPLATE.
- Extend every power to **5 abilities** (unlock mastery 0/3/6/10/15).
  `Ability` list already supports any count; HUD/screen cycle
  automatically. Rebalance stamina costs.
- Passive ability slot per power (e.g. Emberheart: fire resistance).
  Implementation: `Power.passive()` hook called from player tick /
  login / grant; store nothing extra, derive from current power.
- Rarity tiers for awakening (common/rare/legendary weights in
  `Powers.random()`), shown in awakening message colour.

## Phase 2 — Config + admin tools (S–M)

- Forge config (`ModConfigSpec`): awakening HP threshold, stamina
  base/regen, XP rates, enable/disable individual powers, rarity
  weights. Read config in `OmniLogic`/`OmniData` derived values.
- Admin menu: op-only screen (or richer `/omni` subcommands:
  `give <player> <power>`, `points <player> <n>`, `info <player>`).
  Commands first — cheaper than a GUI and scriptable.
- Datapack-able power definitions? Only if needed; code powers are
  more flexible. Skip unless non-coders must add powers.

## Phase 3 — Trials (M)

- Mastery gates: at mastery 10/15, require a **trial** to unlock the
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

- At mastery 20 + character level cap: **prestige** — reset mastery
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

- Sounds/particles pass per ability; awakening cutscene feel
  (slow-mo is hard — use FOV kick + particles + sound instead).
- Advancements for awakening/mastery/boss kills (datapack JSON).
- JEI/REI compat for Catalyst recipe (optional dependency).
- Balance pass with config values; multiplayer test with 2+ clients.
- Publish: Modrinth/CurseForge page, screenshots, changelog.
  Bump `mod_version` in gradle.properties per release.

## Notes for whoever implements a phase

- Follow AGENTS.md rules (server-authoritative, sync after change,
  sidedness, ids are forever, NBT both ways).
- New persistent state → `OmniData` + NBT. World state → SavedData.
- New packets → register in `ModNetwork`, bump protocol version if
  packet shapes change.
- Test each phase with docs/TESTING.md before calling it done.
