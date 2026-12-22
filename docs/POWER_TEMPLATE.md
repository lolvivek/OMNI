# Power template — copy, paste, rename, register

A new power is **one class + one registration line**. Everything else
(awakening pool, Catalyst reroll, HUD, K screen, `/omni set`, mastery)
picks it up automatically.

## Step 1: create the class

Create `src/main/java/com/omni/power/impl/FrostbitePower.java`
(change the name to your power) and paste:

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

/**
 * Frostbite - ice power. (Write what your power is about here.)
 */
public class FrostbitePower implements Power {

    // Unique id saved in player data. Lowercase, no spaces.
    // NEVER rename this after players have it.
    @Override public String id() { return "frostbite"; }

    // Name players see in chat, HUD and the K screen.
    @Override public String displayName() { return "Frostbite"; }

    // One flavour line shown when the power awakens.
    @Override public String description() { return "Winter follows your footsteps."; }

    // Colour (0xRRGGBB) used for the stamina bar and chat text.
    @Override public int color() { return 0x7FD4FF; }

    @Override
    public List<Ability> abilities() {
        return List.of(
            // ---- Slot 0: unlocked at mastery 0 ----
            // new Ability(name, staminaCost, unlockMastery, action)
            // The action runs on the SERVER. `scale` already includes
            // the player's Power stat + mastery bonus: multiply your
            // base damage by it.
            new Ability("Ice Shard", 15f, 0, (player, scale) -> {
                LivingEntity target = AbilityUtil.targetEntity(player, 24);
                if (target != null) {
                    AbilityUtil.hurt(player, target, 7f * scale);
                    target.addEffect(new MobEffectInstance(
                            MobEffects.MOVEMENT_SLOWDOWN, 80, 2)); // 4s, level III
                }
                AbilityUtil.sound(player, SoundEvents.GLASS_BREAK, 0.8f, 1.4f);
            }),

            // ---- Slot 1: unlocked at mastery 5 ----
            new Ability("Frozen Armour", 25f, 5, (player, scale) -> {
                player.addEffect(new MobEffectInstance(
                        MobEffects.DAMAGE_RESISTANCE, 300, 1)); // 15s
                AbilityUtil.particles(player, ParticleTypes.SNOWFLAKE,
                        player.getX(), player.getY() + 1, player.getZ(), 40, 0.5);
            }),

            // ---- Slot 2: unlocked at mastery 10 ----
            new Ability("Blizzard", 50f, 10, (player, scale) -> {
                for (LivingEntity e : AbilityUtil.nearby(player, player.position(), 8)) {
                    AbilityUtil.hurt(player, e, 10f * scale);
                    e.addEffect(new MobEffectInstance(
                            MobEffects.MOVEMENT_SLOWDOWN, 120, 3));
                }
                AbilityUtil.particles(player, ParticleTypes.SNOWFLAKE,
                        player.getX(), player.getY() + 1, player.getZ(), 120, 2.5);
                AbilityUtil.sound(player, SoundEvents.POWDER_SNOW_PLACE, 1.0f, 0.8f);
            })
        );
    }
}
```

### Method-by-method

| Method | What it does |
|---|---|
| `id()` | Permanent save-data key. Unique per power. |
| `displayName()` | Player-facing name. Can change anytime. |
| `description()` | Flavour line on awakening + K screen. |
| `color()` | `0xRRGGBB` for stamina bar / chat. |
| `abilities()` | List in slot order. Slot = index. Player cycles with V, uses with R. |

### Ability parameters

| Parameter | Meaning |
|---|---|
| `name` | Shown on HUD, K screen, lock messages. |
| `staminaCost` | Drained on use. Base max stamina is 100. No cooldowns by design. |
| `unlockMastery` | Mastery level needed. Convention: 0 / 5 / 10. |
| `action` | `(player, scale) -> { ... }`, server-side only. |

### Helpers you get (`AbilityUtil`)

```java
AbilityUtil.targetEntity(player, range)   // mob near crosshair, or null
AbilityUtil.targetBlock(player, range)    // BlockPos you're looking at
AbilityUtil.nearby(player, center, radius)// List<LivingEntity> around a point
AbilityUtil.hurt(player, target, damage)  // ability damage (mastery credit)
AbilityUtil.particles(player, type, x,y,z, count, spread)
AbilityUtil.sound(player, sound, volume, pitch)
```

Useful vanilla building blocks inside actions:
`player.addEffect(new MobEffectInstance(MobEffects.X, ticks, amplifier))`,
`player.setDeltaMovement(...)` + `player.hurtMarked = true` (dash/knockback),
`player.teleportTo(x, y, z)`, `target.setSecondsOnFire(s)`,
`EntityType.LIGHTNING_BOLT.create(player.level())` (see Stormborn).

## Step 2: register it (one line)

In `src/main/java/com/omni/power/Powers.java`, add the import and line:

```java
import com.omni.power.impl.FrostbitePower;
// ...
static {
    register(new EmberheartPower());
    // ... existing powers ...
    register(new FrostbitePower());   // <-- yours
}
```

## Step 3: (optional) lang entries

Power/ability names come from the class, so no lang entries are
required. Only add lang entries if you add items/keys (see AGENTS.md
item checklist).

## Step 4: test it

```bash
./gradlew build
./gradlew runClient
```

In game (cheats on): `/omni set frostbite`, then `/omni mastery 10`,
press **V** to cycle abilities, **R** to use each one. Check stamina
drains, HUD updates, and locked abilities unlock at mastery 5/10
(`/omni mastery 0` to re-lock). Full routine: `docs/TESTING.md`.
