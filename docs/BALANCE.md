# Omni balance (v3.5.0 balance pass: cooldowns, stat distribution)

> **dev26 supersedes mastery references below:** mastery system removed — all abilities/passives/ult unlocked at full scaling when a power is gained; no mastery XP/gates/command/config. Historical numbers kept for reference.


## Scaling formula

```
damage = base × masteryScale × passiveMul × levelMul × powerStatMul
masteryScale = 0.70 + mastery × 0.009        (0.70× M0 → 1.60× M100)
passiveMul   = 1.05 (M10) × 1.07 (M55) × 1.05 (M90) × 1.08 (M100)
                                              (cap ≈1.27×)
levelMul     = 1 + min(level,50) × 0.002      (cap +10%)
powerStatMul = 1 + effective Power stat × 0.01 (soft cap after 20)
```

Total (no stats/level): **0.70× at M0, ~1.64× at M85, ~2.03× at M100.**
Before: 1.0× / ~3.2× / 4.17× — basics hit like ults early, ults
one-shot late. Targets: M0 basic 3–5 dmg (≈ iron sword), M100
basic 7–9, ult 14–18 vs unarmored (armor reduces further).

Anti-spam (v3.5.0): stamina success-only (full refund = no
stamina AND no cooldown) + per-slot cooldowns with HUD sweep:
basic (M0) 1.2s, utility (M15) 4s, mid (M35) 6s, strong (M60)
11s, ult (M85) 60s. Exceptions: Wood Build 0.5s, Wood Whip 1s,
Blink 1.5s, Spectral Hands 8s. Toggle/recall second casts free
(Thunder recall, Boulder drop, Void throw, Carry throw).
PvP ability damage ×0.60 (config). Bosses: partial CC only
(root drain 35%, prison chill-only, hands cannot grab >150HP,
punch knockback ~1/3, Void boss drag+slow). Ult totals target
14–18 at M85–M100 vs unarmored — no one-shot (Spectral Hammer
base 24→9.5 in v3.5.0). Basics ~similar DPS (base 5–7.5),
slot2 utility, slot3 mid (6.5–7.5), slot4 strong (5–9 + AoE/CC).
Range/AoE by slot: basic 18–28 line or r3–5 AoE; utility
self/14–24; mid 18–27, r4–6; strong 12–34, r3.5–7; ult
r5–16 area. Per-move exceptions in table notes.

## Stat points (~100 by Lv50/M85, v3.5.0)

Sources ~70% level / 20% mastery+boss / rest starter:
Awakening +5 starter. Character level +1/level, +1 extra
every 3 levels (Lv50 = 66). Mastery milestones
M10/25/40/55/70/85/100 +2 each (14). First boss kills
Warden/Wither/Ender Dragon/Elder Guardian +2 each (8),
repeat boss +1, boss total capped 20. Total 91 at
Lv50/M85/first-bosses, 105 maxed.
Stats: Health +1 HP/pt, Stamina +2 max +0.02 regen/pt,
HP-recovery +2% heal & stamina regen/pt, Power +1% damage/pt.
Hard cap 30/stat, soft cap after 20 = half value
(effective 25 at 30). Free respec (K button confirm or
/omni respec confirm). Retro migration on login once:
grant = earned − spent − unspent.
Hold-heal: budget healAmount(level)×HP mul over 5s
holding, stamina 30 proportional, release = stop + 0.5s
lockout, full use = 3s cooldown, damage halves rate.

## Ability table (damage vs unarmored player, before armor)

| Power | Move | Unlock | Cost | Base | At unlock | At M100 | Notes |
|---|---|---|---|---|---|---|---|
| Emberheart | Fireball | M0 | 16 | 5 | 3.5 | 10.2 | + fire ticks |
| Emberheart | Ember Dash | M15 | 20 | — | — | — | movement |
| Emberheart | Meteor Call | M35 | 35 (sneak 50) | centre 10+0.04×M | 11.4 centre | 14 centre (sneak 18.9) | v2.7.0 replaces wings; 1.2s telegraph ring (sneak 2.2s), falloff to 30% at edge, radius 5.7→7.5 (sneak ×1.4), 18s cooldown (sneak 26s), burning crater patch, caster immune, no block destruction (temporary scorch reverts) |
| Emberheart | Magma Eruption | M60 | 40 | 7.5 | 10.1 | 15.2 | AoE, delayed pillars |
| Emberheart | Inferno Nova | M85 | 45 | 8.5 | 13.9 | 17.3 | ult, AoE + burn |
| Storm | Lightning Strike | M0 | 20 | 2.5 + bolt 5 | 6.8 | 10.1 | vanilla bolt is fixed 5 |
| Storm | Thunder Weapon Throw | M15 | 25 | clamp(4+0.9×weapon dmg, 5, 13) | by scale | by scale | throws HELD main-hand stack (same stack/enchants return, durability -2 never breaks; empty hand = summoned thunder axe); recall free; smashes breakable blocks incl. obsidian (never bedrock/containers/portals; spawn/config/mobGriefing; no drops; cap 420); returns after death/unload, floats if inv full; PvP 60% |
| Storm | Chain Lightning | M35 | 30 | 6.5 | 7.4 | 13.2 | −20% per jump, 4–7 targets |
| Storm | Storm Fly | M60 | 20 + drain | — | — | — | 12s flight: launch to ~8-block hover, Sprint surge toward aim (aim up climbs), Sneak descend/land, recast ends; drain hover 2.5/s surge 5/s brake 1.5/s (regen paused), no damage, no fall damage flying/landing; Normal+Battle |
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
| Voidwalker | Void Grasp | M85 | 40 (sneak mass 55) | throw 7 (mass 5) + crush 2.2/s held | ~11.5 + fall | ~14.3 + fall | ult v3.3: grab 5 (M100: 7), sneak mass r16 cap 24 (M100: 32), boss partial drag+slow+13 base, players break free 3s, PvP 60%, 5s recast |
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
| Wood | Wood Whip | M0 | 12, no CD (slot 1) + drain 3/s grab, 5/s pull, 8/s boost (miss 0) | throw 3 + poison | ~5 | ~7.5 | HOLD grab/carry range 24->32 mastery, release throw, player break-free 2.5s, boss resist; sneak+hold vine latches block/mob range 32->48 and PULLS caster to it, controlled tune 1.35->1.70 blocks/tick cruise (PvP player-anchor x0.6 = 0.81->1.02, hard cap 2.0, accel 0.18/tick, tangential swing damped x0.80/tick, taper 0.30+0.16/block, arrival braking decel 0.34 + radial cap 0.35), W boost x1.15, S brake x0.40, A/D steer 0.22, arrival/release keep momentum (dev9, was pendulum latch 24->40, then 1.75->2.20 too swingy) |
| Wood | Root Trap | M15 | 30 on hit, 0 on miss (2s cd) | 2.2 + drain 0.45/0.5s, 50% lifesteal cap 8 | ~6 total | ~11 total | roots pin + drain HP to caster, mob 4.5-5.5s / player 2.5s, boss slow + 35% drain, PvP scaled |
| Wood | Poison Bloom | M35 | 35 (sneak 3 blooms +25) | 1.25/pulse x6 + poison | ~7.5 total | ~12 total | hanging bell flower, spore drip cloud r4.6, small particles |
| Wood | Wood Build | M60 | 4/piece | - | - | - | PERMANENT 10 pieces block/wall/ramp/floor/roof/stairs/door/window/pillar/bridge, cast places instantly, DOUBLE-SNEAK cycles piece, ghost preview, cap 256 config, sneak+attack dismantle half refund, K-menu 'Clear my builds' (HEARTWOOD only, own pieces within 32 blocks, two-click confirm, half refund, protocol 20), stamina 1-12 by size |
| Wood | Giant Tree | M85 | 55 | 7.6 total | 12.5 | 15.5 | ult tree grows, roots grab+poison, heal caster/allies 1.5HP/pulse; LOGICAL destruction at trunk/root burst points only; tree decays cleanly |
| The Warden | Super Punch | M0 | 18 | 6 + knockback | by scale | by scale | melee cone, own punch cd |
| The Warden | Carry | M15 | 25 | throw 5 | by scale | by scale | grab/carry/throw, player break-free |
| The Warden | Sculk Dive | M35 | 30 | emerge 6 AoE | by scale | by scale | underground travel, emerge burst |
| The Warden | Darkness Roar | M60 | 35 | 5 + darkness/slow | by scale | by scale | AoE CC, boss partial |
| The Warden | Sonic Boom | M85 | 45 | 8.5 beam | ~13.9 | ~17.3 | ult beam tunnel, logical destruction |
| Spectral | Soul Sword (passive) | M0 | - | slash 5, deflect 50-80% | by scale | by scale | summoned entering Battle / hostile near (Battle only), duration 20s->40s by mastery, dissipates diamond sigil, cooldown 30s->18s; auto-slash r4.6 cd2.5s + projectile deflect cd4s ONLY while active; HUD/K timer; leaving Battle/death starts cooldown |
| Spectral | Spectral Spear | M0 | 18 | 7 pierce | by scale | by scale | held spear 12s; attack/right-click throw pierces line then vanishes; drop dismisses |
| Spectral | Chakrams | M15 | 24 | orbit 6/contact, shot 6.9 pierce | by scale | by scale | orbit 12s; right-click shoot one Dismantle slash r27, sneak+right-click both |
| Spectral | Spectral Crossbow | M60 | 26 | 3.5–9 by charge, pierce | by scale | by scale | held crossbow 5 bolts/20s, hold right-click draw, release shoot, drop dismiss |
| Spectral | Spectral Hands | M35 | 30 | 7.5 punch, throw 6 | by scale | by scale | two hands 14s; attack punch AoE, hold right-click grab block/entity/player, release throw (6), sneak+right-click put down |
| Spectral | Spectral Hammer | M85 | 55 | 9.5 falloff r6.5 | ~15.6 centre | ~19 centre pre-armor/PvP0.6 | ult giant hammer slam, diamond sigil telegraph, crater 3.8x1.7 cap300 + fissure spokes - LESS than Meteor Fist 6.2x2.8 cap420+ring (rock stays most destructive); protections/config/mobGriefing, no drops |

Utility moves scale duration/radius modestly with mastery tier
(visual tier + small radius growth), not damage.

## Before → after (examples)

- Fireball (was Flame Bolt): 7.0 (M0) / 29.2 (M100) → **3.5 / 10.2**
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

dev61 owner: form IS near vanilla Warden (wiki 500HP/30 melee): ~200 HP, punch/attack fist ~30, shield disable 5s, sonic armor-pierce, KB immune; killable via blind/slow/stamina drain/death-save.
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
| Deep dark biome | The Warden |
| Wither damage/effect, Wither/Wither Skeleton, soul fire/soul sand/soul soil, soul sand valley, darkness effect (outside deep dark) | Spectral |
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
| Magic damage, Evoker/Vex attacker | Voidwalker |
| Drowning, Drowned/Guardian attacker | Storm |
| Generic danger at Y>=100 under open sky in a thunderstorm | Storm |
| Anything else | weighted random of Emberheart/Storm/Voidwalker/Stonefist/Frost/Wood/Spectral (never Warden) |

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

## Connection passives v3.1.0

- Frostwalker: radius-2 disc, still water only, melt 3s,
  sneak off, global cap 512 frozen blocks, no stamina cost
  (traversal, like Storm/Ember connections).
- Unseen: light <=7 + sneak, memory 5s after hitting a mob,
  4-block close range still notices, fall damage x0.5
  (Stonefist keeps full fall immunity).
- Vibration Sense: radius 16, reveal 2s, cooldown 3s,
  moving only, client-only zero server cost.

## Mastery grind v3.1.0

Curve `15 + 3L + L^2/40` (was `20 + 5L + L^2/20`):

| Unlock | Old total | New total | Normal kills (12 XP) | Est. active play* |
|---|---|---|---|---|
| M15 move 2 | 871 | 560 | ~47 | ~0.6 h |
| M35 move 3 | 4,348 | 2,640 | ~220 | ~3 h |
| M60 move 4 | 13,541 | 7,945 | ~662 | ~9 h |
| M85 ULT | 29,578 | 16,985 | ~1,415 | ~15-20 h |
| M100 capstone | 43,135 | 24,525 | ~2,044 | ~25-30 h prestige |

*Estimate assumes ~900 XP/h mixed active combat (kills +
capped ability-hit XP + survive/passive XP); strong/elite
mobs pay far more than normal kills, so dungeons/raids are
faster than the normal-kill column.

XP sources (anti-farm):
- Kill: weak 6 / normal 12 / strong 25 / elite 60 / huge 150
  / boss (Warden, Dragon, Wither) 500 / player 40, by max HP.
- Ability hit: 4+2+1 = max 7 XP per CAST, not per target.
- Taking damage: +2, hostile mob/player source only, 5s
  cooldown (no cactus/fire/self farming).
- Connection passive use (redstone/furnace/earth/frostwalk/
  unseen): +5, shared 60s cooldown.


## Signature ult destruction (v3.2.1)

| Ult | Terrain shape | Cap |
|---|---|---|
| Inferno Nova | blast bowl 4.6x1.7 + scorched rim (blackstone/magma) | 220 |
| Tempest | strike craters 1.8x0.9 main, 1.0x0.6 extra, strike points only | 90/45 |
| Void Grasp | body-impact crater 3.4x1.6 (mass 4.2x1.8) at landing | 260/340 |
| **Meteor Fist** | **deep crater 6.2x2.8 + shockwave ring + 8 fissures to r10.5** | **560 total** |
| Sonic Boom | beam tunnel r1.45 along beam only | 220 |
| Absolute Zero | spike holes 1.0x1.7 + fragile freeze-shatter, centre intact | 220 |
| Giant Tree | trunk/root burst holes 1.3x1.4 | 220 |

Meteor Fist terrain is strongest by design; its entity
damage is unchanged. All shapes: protected blocks safe,
no drops, spawn protection + config + mobGriefing apply.


## Battle HP vs bosses (v3.3.0)

Awakened Battle max HP = 40 + min(32, level*0.64)
+ min(20, mastery*0.2) + 2*statHealth, hard cap 100.
Normal = 20 + half the old level/stat bonus (near-vanilla).

| Build | Battle HP | Hearts |
|---|---|---|
| Fresh awakening Lv0 M0 | 40 | 20 |
| Lv30 M50 | ~69 | ~40 |
| Lv50 M100 | 92 | 46 |
| Cap (stat points) | 100 | 50 |

Vanilla boss damage reference (before armor): Warden melee
16/30/45 (easy/normal/hard), sonic boom 10 (ignores armor),
Wither skull ~8 + wither effect, Elder Guardian laser 8,
Ender Dragon charge ~10-15. Even at 92 HP a hard Warden
kills in ~3 clean melee hits without armor/healing - tanky
enough to fight bosses (incl. modded), never immortal.
PvP: ability damage scaled 0.60 server-side, so big HP
pools do not make player fights one-sided; melee weapons
are unchanged.

## v3.5.0 researched balance (supersedes earlier tables)

Slot budgets (endgame PvE, total incl DoT/multi-hit):
Basic CD 4s stam 10 dmg 8-10 | Utility CD 15s stam 15 dmg 0-5+CC |
Mid CD 14s stam 20 dmg 15-18 | Strong CD 28s stam 30 dmg 20-25 |
Ult CD 120s stam 40 dmg 30-35 single / 24-30 AoE.
Exceptions: Wood Build CD 0.5s (4 stam/piece), Wood Whip 2s, Blink 3s,
Spectral Hands 12s, Chakrams 12s, Crossbow 16s (5 bolts, full-charge
bolt 11 base). Mastery scale 0.50 at M0 -> 1.50 at M100, so low
mastery hits 40-60% of endgame. PvP ability damage x0.60, heal x0.7
recent PvP, single hit capped 35% of target max HP, boss partial CC.
Cooldown + stamina only spent on success; toggle/recall casts free.
HUD slot shows cooldown veil + seconds.

All 40 moves (slot: name - CD/stam - notes): Ember Fireball 4/10
big projectile AoE+ignite; Ember Dash 15/15; Meteor Call 14/20;
Magma Eruption 28/30 ground-snap; Inferno Nova 120/40.
Storm Lightning Strike 4/10 ground-snap; Thunder Weapon Throw
15/15 held-item damage capped 5-13, FULL block destruction tunnel
(axe/pick r1.6, sword/trident r1.25, item r0.95, summoned axe r1.6;
everything breakable incl obsidian/containers - contents drop,
block drops nothing; only hardness<0 stays; gated only by config
ultDestruction + spawn protection, NOT mobGriefing), recall free;
Chain Lightning 14/20; Storm Fly 18/20+drain (12s flight); Tempest 120/40.
Void Blink 3/15; Shadow Veil 15/15; Phase Strike 14/20;
Void Rift 28/30 ground-snap; Void Grasp 120/40.
Stone Seismic Slam 4/10; Stone Skin 15/15; Earth Wall 14/20;
Boulder Throw 28/30 (drop/cancel free); Meteor Fist 120/40 most
destructive ult. Warden Super Punch 4/10; Carry 15/15 (throw free);
Sculk Dive 14/20; Darkness Roar 28/30; Sonic Boom 120/40.
Frost Frost Shard 4/10; Ice Dash 15/15; Glacial Prison 14/20;
Ice Spikes 28/30; Absolute Zero 120/40 centre intact.
Wood Wood Whip 2/10 one-hand alternating; Root Trap 15/15;
Poison Bloom 14/20 (sneak = 3 triangle); Wood Build 0.5cd/1-12 stamina permanent cap256, double-sneak changes piece;
Giant Tree 120/40. Spectral Spear 4/10 held 12s throw pierce;
Chakrams 12/15 orbit, shoot 1/1/both, return+catch; Spectral Hands
12/20 punch/grab/carry/throw/put-down 14s; Spectral Crossbow 16/30
held 20s/5 bolts charge-scaled, bolt sticks 5.5s; Spectral Hammer
120/40 aim clamped range 14 / height +14, ground-snaps, air-slam
if no ground - never disappears.

Stats (dev12 universal 5): 110 total = awakening +4, +2/level
levels 2-50 (98, banked highest level, gated by mastery
tranches cap 15@M0 25@M20 35@M40 45@M60 50@M75), +2 at
M25/50/75/100 (8). Strength/Speed/Stamina/Power cap 50,
HP cap 80; tiers 1-20 full, 21-35 ~68%, 36-50 ~35%
(HP tiers doubled 1-40/41-70/71-80 at half rate).
See the dev12 stat table below.
Battle HP: base 62 awakened + level (cap +4) + mastery (cap +4)
+ health stat = max 99.5; no-health endgame 70. Normal vanilla-ish.
Heal hold-H: budget min(12, 2+0.2*peakLevel) x healMul over 5s,
30 stamina proportional, release stops + 0.5s lockout, full use
3s cooldown, damage halves rate. Respec free to Lv15, then free
once/7 days or boss token (Warden/Wither/Dragon/Elder Guardian),
locked in combat/PvP. Catch-up XP/mastery x1.75 config below
Lv30/M40. Soul Sword: double-sneak toggle (no Y key), 40s duration,
18s cooldown, 80% deflect. Animation: hard shoulder clamp pitch
[-3.05, 0.55] roll/yaw limits in renderer - arms never backwards;
throw/catch right-arm only per owner reference.


## dev12 universal 5 stats + slot 1 no cooldown (supersedes stat notes above)

110 total points unchanged (awakening +4, +2/level 2-50 gated
by mastery, +2 at M25/50/75/100). Five stats only:
**Strength, Speed, Stamina, Power, HP**. Caps 50 each,
HP 80 (HP replaces two old 40-cap health stats, so a maxed
old build migrates with no loss). Soft tiers 1-20 full /
21-35 ~68% / 36-50 ~35%; HP tiers are doubled
(1-40 / 41-70 / 71-80) at half rate per effect, so HP 80 =
the old combined max of both health effects and HP 40 =
an old 20+20 split, exactly. 110 points cannot max all 5
(280 cap total) - builds must choose. Per-point rates for
the first 40 points are the old rates, so migrated
Strength/Speed/Stamina/Power builds keep their effects;
points 41-50 continue at the low tier rate.

Migration (NBT statSchema 2, once, idempotent): HP = old
max-HP points + old HP-recovery points combined;
Stamina/Strength/Power keep their points; Speed = old
speed points. Spent + unspent total preserved exactly;
over-cap values refund the excess to the pool. Respec and
K [-]/undo refund point-for-point. Packet ids:
0 Strength, 1 Speed, 2 Stamina, 3 Power, 4 HP add;
10-14 refund; 9 respec (protocol 25).

| Stat | Per point (tier1/2/3) | Max |
|---|---|---|
| Strength | +1.3/0.8/0.4% melee, thrown weapon, boulder, Spectral Hands; knockback +0.010/0.007/0.004 | +44% at 50 (+40% at 40) |
| Speed | +0.65/0.4/0.2% move/attack/projectile speed; -0.5/0.3/0.15% cooldowns + cast lockout | +22% speed, -16.75% cooldown at 50 |
| Stamina | +2.5/1.75/1.0 max stamina, stamina recovery 4->~7.2/s, knockback resist +0.002/0.0014/0.0008 | 191 stamina at 50 (181 at 40) |
| Power | +1.3/0.8/0.4% ability damage, heal at half rate | +44% ability, +22% heal at 50 |
| HP | +0.45/0.325/0.175 max HP and +0.025/0.0175/0.010 HP/s recovery (50% in combat), heal channel rate | +29.5 HP, ~1.63 HP/s at 80 |

Slot 1 (first move, all 8 powers): NO cooldown, no HUD veil.
Limiter = stamina cost 12 (was 10) + cast animation lockout
(~10-14 ticks, Speed -16.75% max). Burst ~8 casts from full
191 stamina, sustained ~1 cast/1.7s at max recovery - no
infinite DPS. Other slots: Utility 15s, Mid 14s, Strong 28s,
Ult 120s (Speed shaves up to 16.75%).

Giant Tree domain (v3.6.0): radius 14, grab max 12 (3s mobs /
1.75s players / boss slow-only), drain lifesteal cap 10 total.
Domain 20s: caster 1.5 HP/s + stamina regen x2, own pets
1 HP/s (no party/ally system - other players are enemies,
PvP scale applies). Enemy spore 0.35xscale/s cap 7/target +
poison/slow; branch strike 8 dmg every 2s highest-HP enemy,
max 2 hits/target. Single-target ult total cap ~27 over 20s
(drain ~3 + spore 7 + branch 16) + collapse slam 6xscale if
recast. Fire burns tree = domain ends. CD 120s, stamina 40.

## Per-move logical destruction (dev12)

Full table (every power move + ARCHEART feature, input,
destruction shape, gates, repair): **docs/DESTRUCTION.md**.
Non-ult terrain is surface-only and material-logical (fire
ignites/scorches, ice freezes/pierces, lightning scorches
strike/chain points, rock spoke-cracks, roots crack soft
ground, void/soul wither fragile surface); ults strongest,
Meteor Fist 560 ceiling, multi-impact casts share one
budget (Void 420, Tempest 320). Thunder Weapon + Spectral
Hands remain owner full-destruction exceptions (config +
spawn gated, not mobGriefing).
