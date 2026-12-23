# Omni — Forge 1.20.1

> **AI coding assistants: read [AGENTS.md](AGENTS.md) first.**
> Humans: this README is for you. New-power template:
> [docs/POWER_TEMPLATE.md](docs/POWER_TEMPLATE.md) ·
> Roadmap: [docs/ROADMAP.md](docs/ROADMAP.md) ·
> Testing: [docs/TESTING.md](docs/TESTING.md)

**Survive near death to awaken.** When damage drops you to
2 hearts, there is a rare chance you **awaken** a **Main
Power** - and what nearly killed you decides which one.
One per player, permanent, it cannot be changed. Cast
**bare-handed** (no weapon ever needed). Master your power, level
your character, spend stat points, add your own custom powers.

All code, names and assets are original.

## Gameplay

- **Awakening (only way to get a Main Power, v2.8.0):** with
  no Main Power, damage that drops you to **2 hearts or less**
  rolls once. It is **rare** - 3% on the first near-death,
  rising with every silent failure (pity: 3/6/10/15/22/30/40/
  50% cap), 10-minute cooldown between rolls, and you must
  heal back above 3 hearts before the next roll. **Failure is
  silent** - no message, sound or particles; you never know a
  roll happened. **The cause decides the power:** fire/lava ->
  Emberheart, lightning/phantom/storm -> Storm, fall/void/
  enderman -> Voidwalker, explosion/crushing/golem -> Stonefist,
  freezing/powder snow/stray -> Frost, warden/deep dark ->
  The Warden, anything else -> random
  starter power. Success is loud: burst, title, heal to half,
  server announcement. **One Main Power per player, permanent;**
  only admin `/omni` commands can override it.
- **Abilities:** 5 per power, unlocked at mastery
  **0 / 15 / 35 / 60 / 85** (slot 4 = ult). No cooldowns — abilities
  cost **stamina**, which regenerates over time.
- **Mastery caps at 100** and it matters the whole way: damage
  scales smoothly (0.70x → ~2.0x total, see docs/BALANCE.md),
  visuals get bigger/denser every 10 mastery
  (visual tiers), and **passives** unlock automatically between
  abilities (K screen → Passives tab, simple list): M10 +10% damage,
  M25 -10% stamina cost, M40 power passive (fire resist / speed /
  night vision / knockback resist), M55 +15% damage, M70 +50%
  stamina regen, M90 Master's Focus +10% damage, M100 **capstone**
  (+20% damage, upgraded ult, title, no constant aura).
- **Mastery XP:** hit enemies with abilities (+3), kill mobs (+8),
  survive damage (+2). Early levels are fast; M100 is a long grind
  (~43,000 XP total).
- **Character XP:** from kills. Each level = **1 stat point**.
- **Stats (K screen):** Health (+2 max HP), Stamina (+15 max),
  Regen (+0.6/s), Power (+6% ability damage).
- **Main Power:** exactly one per player, forever (v2.7.0).
  There is no power switching. Old saves with several learned
  powers keep the currently active one as Main Power; the rest
  are dropped.
- **Omni Catalyst:** legacy item (was a scroll crafting
  ingredient; Main Power scrolls no longer drop/craft).

### Awakening - cause decides your Main Power

| What nearly kills you | Main Power |
|---|---|
| Fire, lava, burning, magma, Blaze, Ghast | **Emberheart** |
| Lightning, Phantom, drowning, high up in a thunderstorm | **Storm** |
| Fall, void, Enderman/Endermite/Shulker, wither/magic | **Voidwalker** |
| Explosion, anvil/falling block, Iron Golem, Ravager | **Stonefist** |
| Freezing, powder snow, Stray | **Frost** |
| Poison, Witch poison | **Wood** |
| Warden, sonic boom, deep dark, darkness | **The Warden** |
| Anything else (zombie, skeleton, ...) | random of the 6 starters (never Warden) |

Chance per near-death (pity): 3% -> 6% -> 10% -> 15% -> 22%
-> 30% -> 40% -> 50% cap. 10-minute cooldown between rolls;
heal above 3 hearts to re-arm. Failed rolls are completely
silent. A lethal hit can awaken you instead of killing you.
Main Power scrolls no longer appear in chests, mob drops or
crafting (v2.8.0); the item still exists for legacy/admin use
(`/omni scroll give`).

### Starter powers

| Power | M0 | M15 | M35 | M60 | M85 ult |
|---|---|---|---|---|
| **Emberheart** (fire) | Flame Bolt | Ember Dash | Meteor Call — mark the ground, a meteor falls and explodes (sneak+cast = bigger meteor) | Magma Eruption — lava pillars | Inferno Nova |
| **Storm** (lightning) | Lightning Strike | Static Surge | Chain Lightning | Thunder Dash | Tempest |
| **Voidwalker** (shadow) | Blink — 18-32 blocks, sneak+aim marks a target to drag along | Shadow Veil | Phase Strike | Void Rift — pull zone | Void Grasp — grab + throw (sneak = mass grab) |
| **The Warden** (tank) | Super Punch — real melee punch | Carry | Sculk Dive | Darkness Roar | Sonic Boom — B transforms you (BLIND - see only vibration-lit blocks; sneak-tap = Sonic Pulse)! |
| **Stonefist** (earth) | Seismic Slam | Stone Skin | Earth Wall — temp wall | Boulder Throw — rip a real block + throw it (sneak = 2x2) | Meteor Fist — leap slam |
| **Frost** (ice, v2.9.0) | Frost Shard — flying ice-crystal model | Ice Dash — real ice forms underfoot, melts | Glacial Prison — real ice-block cage | Ice Spikes — spike models erupt in a line | Absolute Zero — blizzard, spikes pierce ground, cold shatters fragile blocks |
| **Wood** (forest, v3.0.0) | Wood Whip — vine arm grabs + pulls | Root Trap — roots trap enemies | Poison Bloom — giant purple flower, poison cloud | Wood Wall — oak-log wall grows | Giant Tree — tree erupts, roots grab/poison, allies heal |

**Storm colours (v2.9.0):** electric blue lightning/particles/
icons with white core + small purple accent particles.
**Storm passive (v3.0.0):** sneak + right-click (empty hand) a
redstone dust/component to open a powered connection over that
whole 1 chunk (16x16): dust/lamps/pistons/doors/etc. in the
chunk run at strength 15 until you **double-sneak** (sneak
twice quickly) to stop it. One connection at a time. Yes, TNT
in the chunk will ignite.
**Emberheart passive (v3.0.0):** sneak + right-click (empty
hand) a furnace/blast furnace/smoker - it burns and smelts
**without fuel** while connected; double-sneak stops it. Same
click lights campfires/candles and ignites TNT.
**Stonefist passive (v3.0.0, fixed v3.0.1, earth travel
v3.0.2):** sneak + jump - **aim down** at earth and a pit
sinks open (radius ~2), drop in; **aim forward** underground
and a 3-high tunnel sinks open ahead (floor kept), walk
through and repeat to travel; **aim up-forward** and the
tunnel staircases up so you can jump out; aim almost
straight up and the ceiling sinks while the earth lifts you.
NATURAL earth only (dirt/grass/stone/gravel/sand/
deepslate...), no drops, original blocks **come back**
(pit ~5s, tunnel ~8s sealing behind you; restore waits
while someone stands in a cell - nobody gets pushed out
or suffocated). Crafted/placed building blocks never sink
(stone bricks, cobblestone, sandstone, terracotta,
farmland, dirt paths - no raiding through crafted base
walls), and neither do ores/minerals, bedrock, obsidian,
containers, portals, spawners or valuables. Small stamina
cost + 2s cooldown, respects mobGriefing.

### Moves, healing, levels

**Moves (v2.1.0):** no skill tree, no branch choice - the 5 moves
above simply unlock at mastery 0/15/35/60/85, like before.

**Healing:** kill **3 Witches + 2 Iron Golems** to unlock forever,
then press **H** (30 stamina, 8s cooldown). Heals more as your
level grows (4 HP at Lv0 -> 24 HP at Lv50), low white particles.

**Level:** mirrors your highest Minecraft XP level and never
drops, even after death. Max HP +1 heart per 5 levels (cap +10
hearts at Lv50), ability strength up to +25%.

**Battle / Normal Mode (B):** Normal = half max HP, attacks
locked, healing + non-violent moves (dash/blink/veil/shield/wall/
flight) allowed. Battle = full HP, all powers. HP rescales
proportionally on switch, 3s cooldown, respawn in Normal.

**Elemental immunity:** your own element cannot hurt you
(Storm vs lightning, Emberheart vs fire/lava, Voidwalker vs
wither, Stonefist vs fall damage, Frost vs freezing, Wood vs
poison, own AoE never hits the caster). **Wood passive:**
slow silent healing near trees / in a forest (no particles).

**Commands:** `/omni help` (clickable), `/omni info`, and admin:
`/omni power give|remove|list|set [player] <power>`,
`/omni mastery set|add [player] <n>`, `/omni level|points [player] <n>`,
`/omni scroll give [player] <power>` (legacy), `/omni awakening info|force [player]`, `/omni heal unlock [player]`,
`/omni reset [player]` (asks to confirm). Tab-completes. Works in
singleplayer/creative/op - no cheats toggle needed in singleplayer.

No constant aura at M90/M100 anymore (it was laggy) - capstone is
damage + title only. HUD hotbar is compact now.

## Casting animations

Small attacks raise one hand and cast; self-buffs raise both hands;
big attacks and ults hold both arms overhead while power gathers,
then thrust forward on release. Visible in third person, to other
players, and as a hand lift in first person.

## Ultimates destroy blocks — LOGICALLY (v3.0.0 audit)

Owner rule: *"Check ALL the ult and make destruction logical
by the attack not a hole in middle."* The destruction shape
matches each attack's physics; there is no generic centre
crater except where the attack truly explodes/impacts there:

| Ult | Attack physics | Destruction shape |
|---|---|---|
| Inferno Nova | radial explosion centred on caster | blast ellipsoid crater at caster, wider than deep |
| Tempest | lightning bolts strike points | small shallow crater at EACH strike point on the ground surface, nothing between |
| Void Grasp | thrown body slams into ground/wall | shallow impact crater where the target actually lands |
| Meteor Fist | caster crashes down like a meteor | wide shallow landing crater at impact point |
| Sonic Boom | piercing sound beam | tunnel along the beam path only |
| Absolute Zero | blizzard freezes + ice spikes erupt | NO centre crater: holes only where each spike pierces the ground + fragile blocks (glass/leaves/plants/dirt/sand) shatter from cold in a cracked pattern; stone only near spikes; rest of ground freezes to snow/ice |
| Giant Tree | trunk/roots burst through ground | holes only at trunk base + each root burst point, dirt debris, no explosion |

Protections for all: never bedrock, obsidian, portals,
spawners, ender chests, containers/block-entities or
reinforced deepslate. Destroyed blocks drop nothing.
Respects the `mobGriefing` gamerule (off = no block damage).
Hardness-scaled: impact centre breaks stone/iron, edges only
soft blocks.

## Controls

| Key | Action |
|---|---|
| **R** | Use selected ability |
| **Z** / **↑** | Select move up (previous) |
| **X** / **↓** | Select move down (next) |
| **V** | Switch ability slot (next) |
| **K** | Stats / passives list |
| **H** | Heal (after 3 Witch + 2 Iron Golem quest) |
| **B** | Battle Mode / Normal Mode toggle |

Rebindable in Options → Controls → Omni.

The HUD is a **bottom-right vertical ability bar**: one framed slot per
ability (locked slots dimmed with their mastery requirement), the
selected slot highlighted in your power's colour (the highlight
slides smoothly up/down with Z/X), a stamina bar beside the slots.

### Commands (op / cheats)

```
Every admin action accepts an optional [player] name (online
player, tab-completes; @p/@a selectors work too). No name =
yourself. From the server console you must give a name.

/omni power set Steve frost   set Steve's Main Power
/omni mastery set Steve 50    set Steve's mastery
/omni mastery add Steve 10    add mastery
/omni level Steve 30          set Steve's Omni level
/omni points Steve 5          set Steve's stat points
/omni heal unlock Steve       complete Steve's heal quest
/omni awakening force Steve   Steve's next awakening succeeds
/omni info Steve              show Steve's Omni data
/omni reset Steve             wipe Steve's data (confirm)
/omni mastery set 50          no name = yourself
```

## Build & install

Needs **JDK 17**.

```bash
./gradlew build
```

Jar appears in `build/libs/omni-3.0.2.jar`. Drop it into your
Minecraft `mods/` folder with **Forge 1.20.1 (47.x)** installed.
Works in singleplayer and on servers (players need the mod too).

> First build downloads Minecraft + Forge and decompiles — it can take
> several minutes. Later builds are fast.

## Add YOUR custom power (the fun part)

**Step 1.** Create a class in
`src/main/java/com/omni/power/impl/`, e.g. `FrostbitePower.java`.
Copy this template:

```java
package com.omni.power.impl;

import com.omni.power.Ability;
import com.omni.power.AbilityUtil;
import com.omni.power.Power;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import java.util.List;

public class FrostbitePower implements Power {
    @Override public String id() { return "frostbite"; }        // unique, lowercase
    @Override public String displayName() { return "Frostbite"; }
    @Override public String description() { return "Winter follows your footsteps."; }
    @Override public int color() { return 0x7FD4FF; }           // HUD/chat colour

    @Override
    public List<Ability> abilities() {
        return List.of(
            // name, stamina cost, mastery needed, what it does
            new Ability("Ice Shard", 15f, 0, (player, scale, mastery) -> {
                LivingEntity target = AbilityUtil.targetEntity(player, 24);
                if (target != null) {
                    AbilityUtil.hurt(player, target, 7f * scale);
                    target.addEffect(new MobEffectInstance(
                            MobEffects.MOVEMENT_SLOWDOWN, 80, 2));
                }
                AbilityUtil.sound(player, SoundEvents.GLASS_BREAK, 0.8f, 1.4f);
            }),
            new Ability("Frozen Armour", 25f, 15, (player, scale, mastery) -> {
                player.addEffect(new MobEffectInstance(
                        MobEffects.DAMAGE_RESISTANCE, 300, 1));
                AbilityUtil.particles(player, ParticleTypes.SNOWFLAKE,
                        player.getX(), player.getY() + 1, player.getZ(), 40, 0.5);
            }),
            new Ability("Blizzard", 50f, 85, (player, scale, mastery) -> {
                for (LivingEntity e : AbilityUtil.nearby(player, player.position(), 8)) {
                    AbilityUtil.hurt(player, e, 10f * scale);
                    e.addEffect(new MobEffectInstance(
                            MobEffects.MOVEMENT_SLOWDOWN, 120, 3));
                }
            })
        );
    }
}
```

**Step 2.** Register it — one line in `src/main/java/com/omni/power/Powers.java`:

```java
register(new FrostbitePower());
```

(and add the import at the top of that file).

**Step 3.** `./gradlew build`, replace the jar, done. Your power is now in
scrolls, the HUD, the K screen and
`/omni power set frostbite` — automatically.

### Ability building blocks (`AbilityUtil`)

- `targetEntity(player, range)` — mob near your crosshair
- `targetBlock(player, range)` — block you're looking at
- `nearby(player, center, radius)` — all mobs around a point
- `hurt(player, target, damage)` — ability damage (counts for mastery)
- `particles(...)`, `sound(...)` — effects

`scale` in every ability already includes your Power stat and mastery
bonus (0.70x at M0 → ~2.0x at M100) — just multiply your base damage
by it. `mastery` is your level in the power (0..100); scale particle
counts with `Fx.n(base, Fx.tier(mastery))` so visuals grow with
mastery. `Fx` also has charge-ups, vortexes, afterimages, lingering
rings, screen shake (`Fx.shake`) and more — see `power/Fx.java`.
Everything runs server-side, so abilities work in multiplayer.

## Project layout

```
src/main/java/com/omni/
  OmniMod.java          entry point, item registration
  capability/               player data (power, mastery, stamina, stats)
  power/                    Power + Ability API, registry, helpers
  power/impl/               the 4 starter powers (templates!)
  event/                    XP, stamina regen, loot/drops, logic
  network/                  key packets + data sync + screen shake
  client/                   keybinds, bottom-right ability-bar HUD, K screen
  item/                     Legacy Power Scrolls + Catalyst
  command/                  /omni commands
```


## Attack GIFs (reference)

| Meteor Call (Emberheart) | Tempest ult (Storm) |
|---|---|
| ![Meteor Call](docs/images/gif-meteor-call.gif) | ![Tempest](docs/images/gif-tempest.gif) |

| Ice Spikes (Frost) | Absolute Zero ult (Frost) |
|---|---|
| ![Ice Spikes](docs/images/gif-ice-spikes.gif) | ![Absolute Zero](docs/images/gif-absolute-zero.gif) |

| Giant Tree ult (Wood) | Earth travel (Stonefist passive) |
|---|---|
| ![Giant Tree](docs/images/gif-giant-tree.gif) | ![Earth travel](docs/images/gif-earth-travel.gif) |

## Screenshots

![Omni ability-bar HUD](docs/images/omni-hud-v5.png)


![Omni stats screen (K)](docs/images/omni-stats-v4.png)

## License

MIT — see [LICENSE](LICENSE). Anyone may use, modify and distribute this mod with attribution.
