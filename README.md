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
- **Abilities:** 3 per power, unlocked at mastery **0 / 5 / 10**.
  No cooldowns — abilities cost **stamina**, which regenerates over time.
- **Mastery XP:** hit enemies with abilities, kill mobs, survive damage.
- **Character XP:** from kills. Each level = **1 stat point**.
- **Stats (K screen):** Health (+2 max HP), Stamina (+15 max),
  Regen (+0.6/s), Power (+6% ability damage).
- **Catalyst item:** right-click to reroll into a different random power.
  Mastery is stored **per power**, so rerolling back keeps your progress.
  Craft: gold ingots + amethyst shard + 2 ender pearls.

### Starter powers

| Power | Slot 0 (mastery 0) | Slot 1 (mastery 5) | Slot 2 (mastery 10) |
|---|---|---|---|
| **Emberheart** (fire) | Flame Bolt — ray damage + ignite | Ember Dash | Inferno Nova — AoE + knockback |
| **Stormborn** (lightning) | Lightning Strike at crosshair | Static Surge — speed/jump | Tempest — 7 strikes |
| **Voidwalker** (shadow) | Blink forward | Shadow Veil — invisibility | Void Grasp — pull + damage |
| **Stonefist** (earth) | Seismic Slam — AoE knockback | Stone Skin — resistance | Boulder Throw — heavy hit + slow |

### Controls

| Key | Action |
|---|---|
| **R** | Use selected ability |
| **V** | Switch ability slot |
| **K** | Stats screen (spend stat points) |

Rebindable in Options → Controls → Omni.

The HUD is a **bottom-right vertical ability bar**: one framed slot per
ability (locked slots dimmed with their mastery requirement), the
selected slot highlighted in your power's colour, a stamina bar beside
the slots, and R/V/K key hints.

### Commands (op / cheats)

```
/omni set <powerId>    give yourself a power (tab-completes)
/omni mastery <0-20>   set mastery of current power
/omni reset            wipe all Omni data
```

## Build & install

Needs **JDK 17**.

```bash
./gradlew build
```

Jar appears in `build/libs/omni-1.1.0.jar`. Drop it into your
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
            new Ability("Ice Shard", 15f, 0, (player, scale) -> {
                LivingEntity target = AbilityUtil.targetEntity(player, 24);
                if (target != null) {
                    AbilityUtil.hurt(player, target, 7f * scale);
                    target.addEffect(new MobEffectInstance(
                            MobEffects.MOVEMENT_SLOWDOWN, 80, 2));
                }
                AbilityUtil.sound(player, SoundEvents.GLASS_BREAK, 0.8f, 1.4f);
            }),
            new Ability("Frozen Armour", 25f, 5, (player, scale) -> {
                player.addEffect(new MobEffectInstance(
                        MobEffects.DAMAGE_RESISTANCE, 300, 1));
                AbilityUtil.particles(player, ParticleTypes.SNOWFLAKE,
                        player.getX(), player.getY() + 1, player.getZ(), 40, 0.5);
            }),
            new Ability("Blizzard", 50f, 10, (player, scale) -> {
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
bonus — just multiply your base damage by it. Everything runs
server-side, so abilities work in multiplayer.

## Project layout

```
src/main/java/com/omni/
  OmniMod.java          entry point, item registration
  capability/               player data (power, mastery, stamina, stats)
  power/                    Power + Ability API, registry, helpers
  power/impl/               the 4 starter powers (templates!)
  event/                    awakening trigger, XP, stamina regen, logic
  network/                  R/V/K packets + data sync
  client/                   keybinds, bottom-right ability-bar HUD, K screen
  item/                     Catalyst
  command/                  /omni commands
```

## Screenshots

![Omni ability-bar HUD](docs/images/omni-hud-v2.png)

![Omni stats screen (K)](docs/images/omni-stats-v2.png)

## License

MIT — see [LICENSE](LICENSE). Anyone may use, modify and distribute this mod with attribution.
