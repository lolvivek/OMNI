# Omni — Forge 1.20.1

> **AI coding assistants: read [AGENTS.md](AGENTS.md) first.**
> Humans: this README is for you. New-power template:
> [docs/POWER_TEMPLATE.md](docs/POWER_TEMPLATE.md) ·
> Roadmap: [docs/ROADMAP.md](docs/ROADMAP.md) ·
> Testing: [docs/TESTING.md](docs/TESTING.md)

A random superpower **awakens** when a hit drops you to **3 hearts or less**
(and you survive). Master your power, level your character, spend stat
points, and add your own custom powers in minutes.

All code, names and assets are original.

## Gameplay

- **Awakening:** survive a hit that leaves you at ≤ 6 HP → random power.
- **Abilities:** 5 per power, unlocked at mastery
  **0 / 15 / 35 / 60 / 85** (slot 4 = ult). No cooldowns — abilities
  cost **stamina**, which regenerates over time.
- **Mastery caps at 100** and it matters the whole way: damage
  scales to **2.5x**, visuals get bigger/denser every 10 mastery
  (visual tiers), and the **skill tree** (K screen → Skill Tree tab)
  has passive nodes between abilities: M10 +10% damage, M25 -10%
  stamina cost, M40 power passive (fire resist / speed / night
  vision / knockback resist), M55 +15% damage, M70 +50% stamina
  regen, M90 power aura, M100 **capstone** (+20% damage, blazing
  aura, upgraded ult, title).
- **Mastery XP:** hit enemies with abilities (+3), kill mobs (+8),
  survive damage (+2). Early levels are fast; M100 is a long grind
  (~43,000 XP total).
- **Character XP:** from kills. Each level = **1 stat point**.
- **Stats (K screen):** Health (+2 max HP), Stamina (+15 max),
  Regen (+0.6/s), Power (+6% ability damage).
- **Catalyst item:** right-click to reroll into a different random power.
  Mastery is stored **per power**, so rerolling back keeps your progress.
  Craft: gold ingots + amethyst shard + 2 ender pearls.

### Starter powers

| Power | M0 | M15 | M35 | M60 | M85 ult |
|---|---|---|---|---|
| **Emberheart** (fire) | Flame Bolt | Ember Dash | Phoenix Wings — launch + glide | Magma Eruption — lava pillars | Inferno Nova |
| **Stormborn** (lightning) | Lightning Strike | Static Surge | Chain Lightning | Thunder Dash | Tempest |
| **Voidwalker** (shadow) | Blink | Shadow Veil | Phase Strike | Void Rift — pull zone | Void Grasp |
| **Stonefist** (earth) | Seismic Slam | Stone Skin | Earth Wall — temp wall | Boulder Throw | Meteor Fist — leap slam |

### Branching skill tree, healing, levels (v2.0.0)

Basics first; at **Mastery 35** the K skill tree forks - click
**Branch A or B** to choose FOREVER (other branch locks, red X).
Each power has two different paths with their own ult.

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
(Stormborn vs lightning, Emberheart vs fire/lava, Voidwalker vs
wither, Stonefist vs fall damage, own AoE never hits the caster).

**Commands:** `/omni set emberheart|stormborn|voidwalker|stonefist`
(tab-completes), `/omni mastery <0-100>`, `/omni points <n>`,
`/omni level <n>`, `/omni healunlock`, `/omni reset`. Works in
singleplayer/creative/op - no cheats toggle needed in singleplayer.

No constant aura at M90/M100 anymore (it was laggy) - capstone is
damage + title only. HUD hotbar is compact now.

## Casting animations

Small attacks raise one hand and cast; self-buffs raise both hands;
big attacks and ults hold both arms overhead while power gathers,
then thrust forward on release. Visible in third person, to other
players, and as a hand lift in first person.

## Controls

| Key | Action |
|---|---|
| **R** | Use selected ability |
| **V** | Switch ability slot |
| **K** | Stats / branching skill tree (click branch at M35) |
| **H** | Heal (after 3 Witch + 2 Iron Golem quest) |
| **B** | Battle Mode / Normal Mode toggle |

Rebindable in Options → Controls → Omni.

The HUD is a **bottom-right vertical ability bar**: one framed slot per
ability (locked slots dimmed with their mastery requirement), the
selected slot highlighted in your power's colour, a stamina bar beside
the slots, and R/V/K key hints.

### Commands (op / cheats)

```
/omni set <powerId>    give yourself a power (tab-completes)
/omni mastery <0-100>  set mastery of current power
/omni points <n>       set available stat points
/omni reset            wipe all Omni data
```

## Build & install

Needs **JDK 17**.

```bash
./gradlew build
```

Jar appears in `build/libs/omni-2.0.0.jar`. Drop it into your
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
the awakening pool, the Catalyst reroll pool, the HUD, the K screen and
`/omni set frostbite` — automatically.

### Ability building blocks (`AbilityUtil`)

- `targetEntity(player, range)` — mob near your crosshair
- `targetBlock(player, range)` — block you're looking at
- `nearby(player, center, radius)` — all mobs around a point
- `hurt(player, target, damage)` — ability damage (counts for mastery)
- `particles(...)`, `sound(...)` — effects

`scale` in every ability already includes your Power stat and mastery
bonus (1.0x at M0 → 2.5x at M100) — just multiply your base damage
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
  event/                    awakening trigger, XP, stamina regen, logic
  network/                  R/V/K packets + data sync + screen shake
  client/                   keybinds, bottom-right ability-bar HUD, K screen
  item/                     Catalyst
  command/                  /omni commands
```

## Screenshots

![Omni ability-bar HUD](docs/images/omni-hud-v2.png)

![Omni stats screen (K)](docs/images/omni-stats-v3.png)

## License

MIT — see [LICENSE](LICENSE). Anyone may use, modify and distribute this mod with attribution.
