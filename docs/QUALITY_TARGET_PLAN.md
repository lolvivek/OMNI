# Omni Quality Target Plan — "insane quality" bar

> **dev26 supersedes mastery references below:** mastery system removed — all abilities/passives/ult unlocked at full scaling when a power is gained; no mastery XP/gates/command/config. Historical numbers kept for reference.


Owner direction (2026-12-27): the whole mod should reach the
polish level players associate with top-tier power/armor mods
(the owner named Awakening / Exosavant as the quality reference
point). That is a **quality bar, not a content source**: Omni
takes inspiration from the *standard* — animation weight, effect
readability, HUD clarity, sound identity, balance discipline,
proof before claims — and copies **nothing**: no code, models,
textures, names, lore, sounds or UI art from any other mod.
Every asset stays original or owner-supplied with a checked
licence. This plan sits on top of `QUALITY_STANDARD.md`
(anti-AI-slop rubric, 85/100 release gate); this file is the
audit map + acceptance criteria to get every system over that
gate, one verified checkpoint at a time.

## Current state (dev20, 2026-12-27)

- 9 Main Powers: PYREHEART, TEMPEST, UMBRA, TITANFIST,
  THE WARDEN, WINTERFALL, HEARTWOOD, SOULFORGE (released
  v3.6.5) + ARCHEART (dev line, not pushed/released).
- 5 moves/power at mastery 0/15/35/60/85 (5th = ult),
  slot-1 no cooldown (ARCHEART: universal Repulsor /
  Back Missiles / Twin Repulsor slots 1-3 + flight + Y
  hidden-abilities wheel; 9 suits x 2 exclusives = owner
  design pending, do not invent).
- Suits: kept MODEL22-25 (dev69 original textures,
  slim/classic, HD kept; no supplied skin in jar).
- Body animation: playerAnimator clips (walk/run/hover/fast
  flight/takeoff/landing/slam, pure Minecraft idle) +
  GeckoLib plates/faceplate. Epic Fight combat mode does
  NOT move the suit yet (documented, not claimed).
- Effects: client-simulated particle engine, per-move
  identity table (`MOVE_IDENTITY.md`), no impact flash,
  logical ult destruction (`DESTRUCTION.md`).
- Sounds: 91 original synthesized events; proof videos are
  silent, so owner ears are still the final judge.
- HUD: visor HUD (coords/condition/situation/look-at),
  controls hint top-right, few-word labels + "?" help.
- Performance: baked-in budgets (jet particles capped,
  distance culling, HUD scan throttled, server-authoritative
  cheap ticks), large-server target.
- Proof: headless real client + dedicated server + unit
  tests (1160 PASS at dev20) + full-size screenshot/video
  inspection. Multiplayer view, Gradle build on a normal
  PC, and game feel are NOT proven by this pipeline.

## The bar, per system

A system passes when it meets every line below in real-client
proof, not in a contact-sheet thumbnail.

### Powers (all 9, every move)

- [ ] Identity: one sentence per power, one role per move
      (damage / mobility / control / defence / ult), a real
      weakness, no two moves doing the same job.
- [ ] Input feel: click/hold/channel matches the move;
      anticipation -> snap (peak tick 4-6) -> recover;
      arms never backwards; third-person front/side/back
      checked, aiming high and low, empty hand and held item.
- [ ] Effect read: visible at play distance day AND night,
      colour language consistent per power, no particle
      swarm, no impact flash, destruction follows the attack
      shape (never a generic crater).
- [ ] Sound identity: own timbre per move, low volume,
      distance-culled, no vanilla placeholder sounds.
- [ ] Balance: strong but killable, no one-shot ults, PvP
      scale respected, cost/cooldown/stamina numbers in
      `BALANCE.md`, tested at mastery 0 and 100.
- [ ] Edge cases: death/logout/unload mid-cast, power switch
      cleanup, full inventory, mobGriefing off, spawn
      protection off (default), other players see it right.

### Suits / ARCHEART

- [ ] Model: clean silhouette, fewer bigger designed plates
      (no layering spam), exact owner skin identity, designed
      side/back, no gaps in idle/walk/run/flight/cast,
      faceplate opens to the real face, pure Minecraft idle.
- [ ] Animation: heavy walk/run, hover legs down arms out,
      fast flight horizontal arms back, takeoff, superhero
      landing, slam; smooth blends; thruster particles at
      boots (dense, short) and palms (subtle), sole-centred.
- [ ] Systems: Workshop build/lock/draft/reset, item sources
      shown, suit HP persists exactly, iron-ingot repair,
      leave-suit standing + anyone sneak+right-click enter,
      dead suit at 0 Power, thunder charging, sharing rules.
- [ ] Compatibility: animation/combat mods tested by whether
      animations actually move the suit, never by "it boots".
- [ ] Licence gate: best-9 textures stay private until the
      source/licence is checked; public release needs
      original or licensed suits only.

### HUD / UI

- [ ] Few-word labels, important info highlighted, detail
      behind "?", no long hover text, no stat soup.
- [ ] No overlap at GUI scale 2 and 3, Normal and Battle,
      actual key bindings shown, hints clamped on screen.
- [ ] Menus show the actual suit/move, icons recognisable
      at GUI size, one clear primary action per screen.

### Sounds

- [ ] Every cast/ult/suit state has its own sound; loops
      crossfade (flight/boost), warnings escalate, UI sounds
      quiet; owner listens before any "studio sound" claim.

### Balance / progression

- [ ] Awakening rare + cause-based + silent failure; mastery
      curve reaches ult in ~15-20h without grind; 5 stats
      only; healing quest/bar readable; economy (redstone
      Power, repair) cannot be farmed into immortality.

### Performance

- [ ] Budgets measured before/after: particle caps + culling,
      no per-frame allocation in render/HUD paths, throttled
      scans, compact sync, suit cube counts bounded.
- [ ] Large-server rules: server-authoritative, cheap ticks,
      no all-entity per-tick scans, config caps respected.

### Proof / release

- [ ] Every checkpoint: unit tests + dedicated server Done +
      real-client screenshots/video inspected full-size +
      honest gaps list. Rubric >= 85/100, no hard blockers
      (crash / licence / placeholder) at any score.
- [ ] Dev checkpoints stay local until owner playtest
      approves the line as a release; then version, README,
      listings, dependency declarations (GeckoLib +
      playerAnimator, client+server) updated together.

## Audit order (one checkpoint each, owner verdict between)

1. **Dev20 jets** (done first): denser short boot fire,
   budget preserved, hover/cruise/boost/brake proof + FPS.
2. Beam coherence: Repulsor/Twin read as one blue beam with
   white particles in daylight stills, not scattered motes.
3. Re-enter suit: sneak+right-click enter retest green in
   capture; leave/enter/steal rules exactly as designed.
4. Suit model pass: non-hero suits to hero clean-plate
   standard or cut; side-profile depth proof per suit.
5. Animation pass: slam/takeoff/landing isolated in proof,
   hover/fast-flight front views, blend timing check.
6. Per-power audit: 9 powers x 5 moves against the checklist
   above; fix list ranked by player-visible defect, not by
   code convenience. Powers/features remake design with the
   owner before rebuilding any move.
7. Sound pass: owner listens to a recorded pass of every
   move/suit state; replace anything cheap-sounding.
8. HUD/UI pass: GUI 2+3, Normal/Battle, Workshop flow timed
   end-to-end by a fresh player path (command -> build ->
   lock -> Battle -> fly -> cast -> leave suit).
9. Performance pass: profile with many suited flyers +
   ability spam; publish the numbers in the checkpoint.
10. Multiplayer pass: two-client view of suits/casts/flight,
    PvP balance spot-checks, server restart persistence.
11. Release gate: licence check, rubric rescore by a
    separate reviewer, listings/README/dependency text,
    owner approval, then push/release.

## Known gaps carried into this plan (do not claim fixed)

- Repulsor/Twin beam coherence in daylight stills.
- Re-enter suit capture check was false in dev16 captures;
  dev21 worker B fixed the vanilla stand steal/swap
  fall-through (all non-sneak+empty clicks blocked) -
  capture retest still required before claiming green.
- Epic Fight combat-mode body clips invisible.
- Non-hero MODEL01-21 heavier/bulkier than hero standard.
- Sounds unheard by owner; multiplayer view untested;
  Gradle build untested in this VM (manual pipeline used).
- 9 suits x 2 exclusive powers: owner design pending.
- Reference video quality comparisons only from frames
  actually watched; blocked videos are claimed as unwatched.

## Definition of done for the whole mod

Every checklist box above ticked with proof attached, rubric
>= 85 with no hard blockers, owner playtest approval on the
exact jar, and the release package (jar + dependencies +
install/controls in plain words + proof video) delivered
together. Anything less is a dev checkpoint, labelled as one.
