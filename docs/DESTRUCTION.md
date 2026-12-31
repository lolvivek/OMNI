# Logical destruction — per-move table (dev12 audit)

> **dev26 supersedes mastery references below:** mastery system removed — all abilities/passives/ult unlocked at full scaling when a power is gained; no mastery XP/gates/command/config. Historical numbers kept for reference.


Owner rule: destruction must match the attack's physics and
material identity. No generic centre hole unless the attack
truly explodes/impacts there. Ults are strongest; Meteor
Fist (TITANFIST) is the terrain ceiling at **560 blocks/cast**.
Every multi-impact cast shares ONE total budget.

## Gates, protections, repair (all moves)

- **Gate** (`UltDestruction.terrainAllowed`): `mobGriefing`
  gamerule ON + server config `protection.ultBlockDestruction`
  ON + centre outside opt-in spawn protection
  (`spawnProtectionRadiusOptIn`, default 0 = off), **plus a
  per-block spawn check** so a shape centred outside cannot
  eat into protected spawn. Off = damage/effects still land,
  terrain does not change.
- **Owner full-destruction exceptions** (config + spawn gate,
  *not* mobGriefing — owner order, do not "fix"): Thunder
  Weapon tunnel, Spectral Hands punch/chunk grab. Everything
  breakable breaks there, incl. obsidian/containers (contents
  drop first); only hardness < 0 (bedrock/barrier/command/
  portals…) stays.
- **Protected everywhere else**: bedrock/barrier/command/
  structure/jigsaw, obsidian + crying obsidian, reinforced
  deepslate, portals + end portal frames, spawners, ender
  chests, beacons/conduits/enchanting/respawn anchors/
  lodestones, ancient debris, netherite blocks, anything
  with a block entity, anything hardness < 0. Spectral
  Hammer is the one ult that also breaks obsidian/containers
  (contents drop); bedrock/unbreakable/portals/spawner/
  ender chest still survive it.
- **No item drops** from destroyed blocks (anti-farm/lag),
  except container contents where noted.
- **TITANFIST repair tracking**: every block Omni *destroys*
  is recorded pre-removal (`GroundRepair.record`) — all ult
  shapes, non-ult surface cracks/pierces/dents, Spectral
  punch, Thunder smash. Ores restore as host rock, valuables
  as stone, TNT as dirt, containers/bedrock never. NOT
  recorded: carried blocks (Boulder rip, Spectral chunk —
  they can be placed back, recording would dupe), conversions
  (scorch/freeze/snow — nothing deleted), temporary blocks
  (restore themselves, crash-safe via `TempBlocks`).
- **Temporary conversions** (ice trail, prison cage, earth
  wall, sculk patch, meteor scorch, suit crust/light, grapple
  cobweb) register their original in `TempBlocks` SavedData;
  a restart mid-effect restores the original instead of
  permanently eating/converting the block. Solid combat
  constructs (Earth Wall, Glacial Prison cage, Giant Tree)
  take the **full gate** above (centre `terrainAllowed` +
  per-block `allowedAt`): gated Earth Wall = blocked +
  stamina refund, gated prison = no cage but chill/DoT still
  land. **Spawn-only exception**: invisible/non-solid or
  surface passives (Suit Light, ice/lava trail, Frostwalker,
  Grapple Web cobweb) check `allowedAt` (spawn) only, not
  mobGriefing/config — nothing is eaten or trapped, and the
  mobGriefing half would silently kill the passive on
  griefing-off servers.
- **Hardness falloff**: ellipsoid centre breaks stone/
  deepslate/iron, edge only soft blocks. Surface cracks are
  1-deep, top exposed block per column, hardness-capped per
  move (soft 0.65 = dirt/grass/sand; dent 1.6 = + stone).

Input key: powers cast with **R** on the selected slot
(unlock mastery M0/15/35/60/85, slot 5 = ult). ARCHEART
features go in custom slots 1–4 (active) / 5 (ult) in Battle.

## PYREHEART (fire)

| Move | Input | Destruction shape |
|---|---|---|
| Fireball | R slot 1 (M0) | No crater. Ignites flammable blocks at impact (cap ~7 fires, vanilla spread after) |
| Ember Dash | R slot 2 (M15) | None — movement/embers only |
| Meteor Call | R slot 3 (M35), sneak+R bigger | No deletion. Temporary scorch disc r3–4: natural ground → magma centre / blackstone rim, reverts 10s (crash-safe); ignites flammables r≈0.8×blast |
| Magma Eruption | R slot 4 (M60) | No crater. Each lava pillar ignites flammables at its own base + centre ignite |
| Inferno Nova | R slot 5 ult (M85) | Radial blast bowl 4.6×1.7 cap 220 at caster (it IS an explosion) + scorched rim ring (blackstone/magma, sparse) + ignite r6.5 |

Passive: sneak+right-click furnace/campfire/candle/TNT lights
it (flint-and-steel rules); fire attacks ignite as above.

## TEMPEST (lightning)

| Move | Input | Destruction shape |
|---|---|---|
| Lightning Strike | R slot 1 (M0) | No crater. Strike point scorches (sand→glass, natural ground→blackstone, cap 6) + ignites flammables. Real vanilla bolt only where terrain gate passes, else visual-only |
| Thunder Weapon Throw | R slot 2 (M15), cast again recall | **Full-destruction exception**: tunnel along flight path, radius 0.95–1.6 by weapon, cap 420/throw, everything breakable incl. obsidian/containers (contents drop), bedrock/unbreakable safe, per-block spawn check |
| Chain Lightning | R slot 3 (M35) | Scorch chain: ground under each jump target scorches (cap 3/jump). No crater |
| Storm Fly | R slot 4 (M60) | None — 12s hover/surge flight, no damage |
| Tempest | R slot 5 ult (M85) | Shallow crater at EACH strike point only (main 1.8×0.9, extras 1.0×0.6), nothing between strikes; shared budget 320/cast; each strike also scorches/ignites its point |

Passive: sneak+right-click redstone powers the chunk (invisible
charge blocks in air cells only, removed on disconnect).

## UMBRA (void)

| Move | Input | Destruction shape |
|---|---|---|
| Blink | R slot 1 (M0), sneak mark | None — teleport |
| Shadow Veil | R slot 2 (M15) | None — vanish |
| Phase Strike | R slot 3 (M35) | None — phases through enemies, not walls |
| Void Rift | R slot 4 (M60) | Implosion withers fragile surface in a cracked disc r4 cap 36 hardness ≤0.65 (plants/dirt/sand decay; stone/crafted survive) + Wither effect |
| Void Grasp | R slot 5 ult (M85), sneak = mass grab, R again throw | Body-impact crater only where each thrown target lands (3.4×1.6, mass 4.2×1.8); **shared budget 420/cast** across all bodies |

## TITANFIST (rock)

| Move | Input | Destruction shape |
|---|---|---|
| Seismic Slam | R slot 1 (M0) | Spoke cracks r4.5 cap 18, soft surface only (≤0.65), 1 deep. Stone/crafted floors survive |
| Stone Skin | R slot 2 (M15) | None — self buff |
| Earth Wall | R slot 3 (M35) | Constructive: temporary cobblestone wall in air cells only, crumbles 6s (full terrain gate + per-block spawn, crash-safe; gated = blocked, stamina refunded) |
| Boulder Throw | R slot 4 (M60), sneak = 2×2 chunk, left-click throw | Rips the aimed real block(s) out (hardness ≤ mastery cap, deny list + block entities safe, gated); impact dents surface r1.7/2.2 cap 12/18 hardness ≤1.6. Carried block not repair-tracked (place-back dupe) |
| Meteor Fist | R slot 5 ult (M85) | **Most destructive**: deep crater 6.2×2.8 cap 420 + delayed shockwave ring + 8 radial fissures to r10.5, total cap 560 |

Passives: sneak+jump earth travel (pit/tunnel/stairs/shaft,
natural-earth allowlist only, temporary, mobGriefing-gated,
crafted/ores never sink); K menu Repair ground (see above).

## THE WARDEN (sculk/sonic)

| Move | Input | Destruction shape |
|---|---|---|
| Super Punch | R slot 1 (M0) | Battle form: spoke ground crack r2.2 cap 12 hardness ≤1.6 in front of fist. Normal form: none |
| Carry | R slot 2 (M15), R again throw | None (thrown body, no crater — non-ult) |
| Sculk Dive | R slot 3 (M35), sneak+R burrow/emerge | Temporary 3×3 sculk patch converting natural ground only (hardness ≤3, protected/valuables safe), restores 25s (crash-safe) |
| Darkness Roar | R slot 4 (M60) | None — blindness/darkness |
| Sonic Boom | R slot 5 ult (M85) | Beam tunnel only: radius 1.45 along aim, range 22, cap 220. Normal-form weak boom: no terrain |

## WINTERFALL (ice)

| Move | Input | Destruction shape |
|---|---|---|
| Frost Shard | R slot 1 (M0) | No deletion. Impact freeze patch r1.2 cap 5: water→ice skin, ground→snow layer |
| Ice Dash | R slot 2 (M15) | Temporary ice trail converting surface underfoot (water/solid, protected safe), restores ~4.5s (gated, crash-safe) |
| Glacial Prison | R slot 3 (M35) | Real ice cage in **air cells only** (never eats plants/water), melts after duration (full terrain gate + per-block spawn, crash-safe; gated = no cage, chill/DoT still land) |
| Ice Spikes | R slot 4 (M60) | Each spike pierces its own base: narrow hole 0.7×1.0 cap 10/spike, hardness-capped centre ~3 (dirt/wood/stone, not deepslate/iron) |
| Absolute Zero | R slot 5 ult (M85) | **No centre crater.** Fragile surface shatters in cracked pattern (glass/leaves/plants/dirt/sand, cap 140) + spike-ring pierce holes 1.0×1.7 (shared cap 120) + freeze surface r7 cap 160 (water→ice, snow layers) |

Passive Frostwalker: temporary frosted-ice disc on still
water, melts back (sneak = off, spawn-safe, crash-safe).

## HEARTWOOD (wood)

| Move | Input | Destruction shape |
|---|---|---|
| Wood Whip | R slot 1 (M0) hold/release, sneak+hold pull | None — vine grab/pull, anchor block untouched |
| Root Trap | R slot 2 (M15), sneak = mass (≤12) | Roots crack soft ground at each eruption point r1.3 cap 4/target hardness ≤0.65 |
| Poison Bloom | R slot 3 (M35), sneak = 3 blooms | Stem cracks soft ground r1.1 cap 3/bloom hardness ≤0.65; poison gas, no other terrain |
| Wood Build | R slot 4 (M60), double-sneak cycle piece | Constructive permanent pieces in air/replaceable cells only; own-piece dismantle/clear removes only own placed block types |
| Giant Tree | R slot 5 ult (M85), recast collapse | Holes only where trunk/roots burst through (1.3×1.4 points, shared cap 160); tree blocks grow in **air cells only**, gated, decay removes only own blocks |

## SOULFORGE (soul)

| Move | Input | Destruction shape |
|---|---|---|
| Spectral Spear | R slot 1 (M0), attack/right-click throw | None — piercing soul weapon |
| Chakrams | R slot 2 (M15), right-click shoot | None — dismantle slash, no terrain |
| Spectral Hands | R slot 3 (M35): attack punch, hold right-click grab, release throw, sneak+right-click put down | **Full-destruction exception**: punch breaks 3×3 (5×5 high Strength) face, everything except bedrock/barrier/unbreakable, container contents drop, repair-tracked; grab removes 3×3×3 chunk (block entities left behind, carried = not tracked); thrown chunk dents surface r2 cap 16 hardness ≤1.6 |
| Spectral Crossbow | R slot 4 (M60), hold/release | None — bolt burst |
| Spectral Hammer | R slot 5 ult (M85) | Wide crater r5 depth 2.5 cap 360 + diamond-sigil diagonal fissures cap 72 (total < Meteor Fist); obsidian/containers break (contents drop), bedrock safe; Wither effect + withered soul-soil rim (natural surface only, cap 28) |

Passive Soul Sword: deflect/auto-slash, no terrain.

## ARCHEART (suit features)

Actives (slots 1–4) — small, material-logical, all gated:

| Feature | Input | Destruction shape |
|---|---|---|
| Pulse Blast | slot 1–4 | None — hitscan beam |
| Blink Dash | slot 1–4 | None — teleport dash, stops before walls |
| Micro Missiles | slot 1–4 | Dent + scorch under target: surface crack r1.5 cap 10 hardness ≤1.6 + scorch cap 6 (homing follow-ups: no extra terrain) |
| Shield Bubble | slot 1–4 | None — energy bubble |
| Heat Beam | slot 1–4 | Ignites flammables at beam impact r1.8 (Inferno Beam combo r2.6) |
| Freeze Shots | slot 1–4 | Freeze patch at impact r1.6 cap 8 (Deep Freeze r2 cap 12): water→ice, snow layer |
| Sonic Pulse | slot 1–4 | None — knockback ring |
| Grapple Web | slot 1–4 | Temporary cobweb in air cell on latch face, removed 3s (crash-safe) |
| Boost Burst | slot 1–4 | None — thruster dash |
| Rapid Bolts | slot 1–4 | None — energy bolts |
| Lightning Call | slot 1–4 (Overclock chains) | Visual-only bolt; strike point scorches cap 6 + ignites flammables (chain strike same) |
| Energy Spear | slot 1–4 | None — thrown spear returns |
| Wrist Crossbow | slot 1–4 | None — bolt |
| Auto Turret | slot 1–4 | None — shoulder volley |
| Smoke Bomb | slot 1–4 | None — smoke/escape |

Ults (slot 5):

| Feature | Input | Destruction shape |
|---|---|---|
| Overdrive | slot 5 | None — self buff |
| Orbital Strike | slot 5 | Impact crater at aim point 4.2×1.6 cap 180 + scorch rim r6 cap 24 (natural only) + ignite r4.5 |
| Core Beam | slot 5 | Beam tunnel only: radius 1.0, range 28, cap 180 + ignite at beam end |
| Siege Slam | slot 5 | Slam crater under suit 4.6×1.5 cap 200 + spoke fissures r7 cap 36 hardness ≤1.6 |
| Phase Storm | slot 5 | None by design — phasing passes through blocks |

Terrain passives: Ice Trail / Lava Walk temporary crust over
still source water/lava only (plus shape, restores exact fluid,
spawn-safe, crash-safe); Suit Light one light block in air at
feet (spawn-gated `allowedAt` only — documented exception
above, crash-safe). All other passives: no terrain change.

## Cap hierarchy (blocks/cast, ults strongest)

Meteor Fist 560 > Spectral Hammer 432 > Void Grasp 420
(shared) > Tempest 320 (shared) > Inferno Nova 220 = Sonic
Boom 220 > Siege Slam 200 > Orbital Strike 180 = Core Beam
180 > Giant Tree 160 (burst points) > Absolute Zero
140 shatter + 120 pierce. Non-ult terrain is surface-only
caps ≤36 (Void Rift) down to single-digit ignite/scorch,
except the two owner full-destruction moves (Thunder
Weapon 420/throw tunnel, Spectral Hands 9–25/punch face).
