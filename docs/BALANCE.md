# Omni balance (v2.1.0 PvP pass, v2.2.0/v2.3.0 moves)

## Scaling formula

```
damage = base × masteryScale × passiveMul × levelMul × powerStatMul
masteryScale = 0.70 + mastery × 0.009        (0.70× M0 → 1.60× M100)
passiveMul   = 1.05 (M10) × 1.07 (M55) × 1.05 (M90) × 1.08 (M100)
                                              (cap ≈1.27×)
levelMul     = 1 + min(level,50) × 0.002      (cap +10%)
powerStatMul = 1 + Power stat × 0.03
```

Total (no stats/level): **0.70× at M0, ~1.64× at M85, ~2.03× at M100.**
Before: 1.0× / ~3.2× / 4.17× — basics hit like ults early, ults
one-shot late. Targets: M0 basic 3–5 dmg (≈ iron sword), M100
basic 7–9, ult 14–18 vs unarmored (armor reduces further).

Anti-spam: casts ≥5 ticks apart (server), stamina is the limiter,
heal 8 s / mode 3 s cooldowns. No per-ability cooldowns by design.

## Ability table (damage vs unarmored player, before armor)

| Power | Move | Unlock | Cost | Base | At unlock | At M100 | Notes |
|---|---|---|---|---|---|---|---|
| Emberheart | Flame Bolt | M0 | 15 | 5 | 3.5 | 10.2 | + fire ticks |
| Emberheart | Ember Dash | M15 | 20 | — | — | — | movement |
| Emberheart | Meteor Call | M35 | 35 (sneak 50) | centre 10+0.04×M | 11.4 centre | 14 centre (sneak 18.9) | v2.7.0 replaces wings; 1.2s telegraph ring (sneak 2.2s), falloff to 30% at edge, radius 5.7→7.5 (sneak ×1.4), 18s cooldown (sneak 26s), burning crater patch, caster immune, no block destruction (temporary scorch reverts) |
| Emberheart | Magma Eruption | M60 | 40 | 7.5 | 10.1 | 15.2 | AoE, delayed pillars |
| Emberheart | Inferno Nova | M85 | 45 | 8.5 | 13.9 | 17.3 | ult, AoE + burn |
| Storm | Lightning Strike | M0 | 20 | 2.5 + bolt 5 | 6.8 | 10.1 | vanilla bolt is fixed 5 |
| Storm | Static Surge | M15 | 15 | — | — | — | speed/jump buff |
| Storm | Chain Lightning | M35 | 30 | 6.5 | 7.4 | 13.2 | −20% per jump, 4–7 targets |
| Storm | Thunder Dash | M60 | 35 | 5 | 6.7 | 10.2 | dash-through AoE |
| Storm | Tempest | M85 | 55 | 4 + bolts | 6.6 + bolts | 8.1 + bolts | ult, area storm |

Connection passives (v3.0.0, no stamina cost, one per player):
Storm sneak+right-click redstone powers its 1 chunk at 15
until double-sneak (scan band clicked Y-6..Y+10, max 160
charge blocks, 1s rescan); Emberheart sneak+right-click
furnace smelts without fuel until double-sneak. Stonefist sneak+jump earth
travel (v3.0.2): aim down = radius 2 pit (12 stamina, 2s
cooldown, restores 5s); aim forward = 5-long 3-wide 3-high
tunnel, floor kept (10 stamina, 1s cooldown, restores 8s);
aim up-forward = staircase tunnel out; aim straight up =
ceiling shaft + lift. NATURAL earth only (v3.0.1: crafted
base blocks + ores never), no drops, restore waits if
occupied (no push-out, no suffocation).
| Voidwalker | Blink | M0 | 15 (30 bringing marked target) | — | — | — | teleport 18 blocks M0 -> 32 M100, 3D, sneak+aim+R marks (30s) to drag along |
| Voidwalker | Shadow Veil | M15 | 25 | — | — | — | invis + speed |
| Voidwalker | Phase Strike | M35 | 30 | 7 | 7.9 | 14.2 | dash slash, single line |
| Voidwalker | Void Rift | M60 | 42 | 1.2/tick + 5 | ~8 total | ~12 total | pull + shred + implosion |
| Voidwalker | Void Grasp | M85 | 40 (sneak mass 55) | grab+throw 3.5 (mass 3) | 5.7 + fall | 7.1 + fall | ult: grab 3 (M100: 4), sneak mass-grab 16 (M100: 20), players break free 3s, 5s recast |
| Stonefist | Seismic Slam | M0 | 20 | 5.5 | 3.9 | 11.2 | AoE around caster |
| Stonefist | Stone Skin | M15 | 25 | — | — | — | resistance/absorption |
| Stonefist | Earth Wall | M35 | 26 | — | — | — | temporary wall |
| Stonefist | Boulder Throw | M60 | 35 (sneak chunk 50) | 8 direct / 4.4 AoE edge (chunk 4.5/block) | 10.8 | 16.2 | rips a REAL aimed block, throw again to hurl, breaks on impact, no drop |
| Stonefist | Meteor Fist | M85 | 50 | 9 | 14.7 | 18.3 | ult, leap AoE |
| Frost | Frost Shard | M0 | 15 | 5 | 3.5 | 10.2 | crystal model projectile, slow + freeze ticks |
| Frost | Ice Dash | M15 | 20 | — | — | — | movement, temp ice trail, chills passers-by |
| Frost | Glacial Prison | M35 | 35 | 1.1/s DoT | ~4.4 total | ~8.9 total | real ice cage, mob 4-5s / player 2s (mineable), bosses chill-only |
| Frost | Ice Spikes | M60 | 40 | 6.5 | 8.8 | 13.2 | spike models in a line, launch + chill, once per enemy |
| Frost | Absolute Zero | M85 | 55 | 7.6 total | 12.5 | 15.5 | ult blizzard 4 pulses, frozen ground, spike ring; LOGICAL destruction: spike-base holes + fragile shatter, NO centre crater |
| Wood | Wood Whip | M0 | 15 | 5 | 3.5 | 10.2 | vine-arm model, hit + pull + poison |
| Wood | Root Trap | M15 | 30 | 2.2 + 0.7/0.5s DoT | ~5 total | ~9 total | root models pin enemies, mob 4.5-5.5s / player 2.5s, bosses slow-only |
| Wood | Poison Bloom | M35 | 35 | 1.5/pulse x5 + poison | ~7.5 total | ~12 total | giant purple flower model, poison cloud r4.6, small particles |
| Wood | Wood Wall | M60 | 30 | — | — | — | oak-log wall grows block by block, ~9s, blocks projectiles |
| Wood | Giant Tree | M85 | 55 | 7.6 total | 12.5 | 15.5 | ult tree grows, roots grab+poison, heal caster/allies 1.5HP/pulse; LOGICAL destruction at trunk/root burst points only; tree decays cleanly |

Utility moves scale duration/radius modestly with mastery tier
(visual tier + small radius growth), not damage.

## Before → after (examples)

- Flame Bolt: 7.0 (M0) / 29.2 (M100) → **3.5 / 10.2**
- Seismic Slam: 8.0 / 33.4 → **3.9 / 11.2**
- Chain Lightning first target: 11×~1.4=15.4 (M35) → **7.4**
- Void Rift shred: 4×scale every 0.25 s ×10 (could exceed 60)
  → **1.2/tick, ~8–12 total**
- Inferno Nova: 12×~3.2=38 (M85, one-shot) → **13.9**
- Meteor Fist: 16×~3.2=51 → **14.7** (M85), 18.3 at M100

## The Warden (tank tradeoffs)

Tank: hits hard, takes low damage, **but pays for it**:

| Stat | Warden form | Cost |
|---|---|---|
| Armor | +8 armor, -30% damage taken, +10 max HP, knockback resist | Charge drains 1.4/s - form ends when empty |
| Super Punch | 5.5 base ≈ 8-11 dmg + huge knockback | Arm windup, hit at full extension, 1.5s cooldown, MELEE range only (~3.5 battle / ~3.0 normal) |
| Sonic Boom | 6 base ≈ 10-13 piercing (ignores armor) | 8s cooldown, 45 stamina, charge-up sound warns enemies |
| Carry / Roar / Dive | control + blindness 6s | Battle-form only, high stamina (25/35/30) |
| Movement / vision | - | **-28% speed**, big visible model (easy target), **BLIND** - black screen; navigation only via vibration-lit blocks (footsteps / moving beings / sneak-tap Sonic Pulse 14 blocks, 3s cd; subtle heartbeat backing). NO entity outlines - a still, silent enemy is invisible. No colours/textures/reading signs, far terrain invisible |
| Death-save | lethal hit reverts you at 4 hearts instead of dying | Weakness II + slowness **90s**, Battle locked, once per transformation |
| Normal Mode | weak Punch 3 dmg (3s cd), weak Boom 3 dmg (10s cd) | abilities 2/3/4 locked |

Not vanilla Warden damage (30) - deliberately player-balanced.
Awakening (v2.8.0): near-death in the deep dark / by sonic
boom can awaken The Warden - see Awakening table below.


## Awakening - gaining the Main Power (v2.8.0)

Trigger: no Main Power + damage drops HP to **<=4 (2 hearts)**,
crossing from above (final damage after armor). Survival only;
self-inflicted and starvation/dry-out damage never roll.

| Failed attempts so far | Next roll chance |
|---|---|
| 0 (first near-death) | **3%** |
| 1 | 6% |
| 2 | 10% |
| 3 | 15% |
| 4 | 22% |
| 5 | 30% |
| 6 | 40% |
| 7+ | **50% cap** |

Anti-farm: **10-minute cooldown** between rolls (persisted),
must heal **above 6 HP** to re-arm, staying below the
threshold never re-rolls. **Failure is total silence** (no
message/sound/particles/packet). Expected attempts to awaken
is roughly 5-6 near-deaths; first-try awakening is a 3% story.

Cause decides the power (priority: warden/deep-dark, then
element, then attacker, then storm context, else generic):

| Cause | Power |
|---|---|
| Sonic boom, Warden attacker | The Warden |
| Deep dark biome, darkness effect | The Warden |
| Fire/lava/burning/magma damage, in lava/on fire, Blaze/Magma Cube/Ghast | Emberheart |
| Lightning bolt damage | Storm |
| Phantom attacker | Storm |
| Fall damage | Voidwalker |
| Void (fell out of world) | Voidwalker |
| Enderman/Endermite/Shulker attacker | Voidwalker |
| Explosion damage | Stonefist |
| Falling block/anvil/stalactite, stalagmite, in-wall, cramming | Stonefist |
| Freezing damage, in powder snow, Stray attacker | Frost |
| Poison effect damage, Witch poison | Wood |
| Iron Golem/Ravager attacker | Stonefist |
| Wither/magic damage, Witch/Evoker/Vex attacker | Voidwalker |
| Drowning, Drowned/Guardian attacker | Storm |
| Generic danger at Y>=100 under open sky in a thunderstorm | Storm |
| Anything else | weighted random of Emberheart/Storm/Voidwalker/Stonefist/Frost/Wood (never Warden) |

Success: survive the hit (lethal crossing caps at 1 HP), heal
to half max, Resistance II 5s + Slow Falling 10s, title +
server announcement, attempts reset. Main Power permanent.
Scrolls: no loot/drops/crafting since v2.8.0 (legacy/admin
item only).

## Ult block destruction (v2.8.0)

Inferno Nova r4.2, Meteor Fist r4.5, Tempest r3.2 centre +
r1.3 per extra strike, Void Grasp throw impact r2.1 (mass
r2.6), battle Sonic Boom beam r1.7. Hardness-scaled: centre
breaks up to hardness ~6.5, edge ~0.5. Protected: bedrock,
obsidian, portals, spawners, ender chests, containers/
block-entities, reinforced deepslate, unbreakables, valuables.
No drops. `mobGriefing=false` disables. Cap 220 blocks/impact.

## Logical ult destruction audit (v3.0.0)

Owner: "Check ALL the ult and make destruction logical by
the attack not a hole in middle."

| Ult | Before | After (logical) |
|---|---|---|
| Inferno Nova | sphere crater at caster | blast ellipsoid (4.2 x 2.1) at caster — it IS an explosion, wider than deep |
| Tempest | sphere at centre + spheres at centre height | shallow ellipsoid (2.4x1.2 main, 1.3x0.8 extra) at each strike point ON the ground surface |
| Void Grasp | sphere at landing | shallow ellipsoid (2.1-2.6 x 1.2) where thrown target impacts |
| Meteor Fist | sphere at landing | wide shallow ellipsoid (4.5 x 1.9) landing crater |
| Sonic Boom | beam tunnel r1.7 | unchanged — already logical (beam path only) |
| Absolute Zero | sphere crater in front of caster (ILLOGICAL) | NO centre crater: narrow holes at each spike base (1.25x1.5) + fragile blocks shatter from cold in cracked pattern (glass/leaves/plants/dirt/sand), stone only near spikes, rest freezes to snow/ice |
| Giant Tree | new | holes only at trunk base + 7 root burst points (1.5x1.6), dirt debris, no explosion sound |

All: protected blocks safe, no drops, mobGriefing respected,
hardness-scaled, capped counts.
