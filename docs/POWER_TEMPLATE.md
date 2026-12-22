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
import com.omni.power.Fx;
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
            // new Ability(name, staminaCost, unlockMastery, "description", castType, action)
            // Description is optional (shown when hovering the move
            // on the K screen); omit it and the old form still works.
            // Cast type = body animation while casting (v1.6.0):
            //   CastType.RAISE  small attack - one hand raised
            //   CastType.BUFF   self-buff - both hands up briefly
            //   CastType.CHARGE big attack/ult - both arms held up
            //                   while power gathers, thrust release
            // Omit it and Omni guesses from unlockMastery
            // (<= 15 RAISE, above CHARGE). Needs:
            //   import com.omni.power.CastType;
            // The action runs on the SERVER. `scale` already includes
            // the player's Power stat + mastery bonus (1.0x at M0,
            // 2.5x at M100): multiply your base damage by it.
            // `mastery` is 0..100. Scale particle counts with
            // Fx.n(base, Fx.tier(mastery)) so visuals tier up every
            // 10 mastery like the starter powers.
            // Visual effects: use the Fx helpers (server-spawned
            // particles, everyone sees them). Fx.projectile = travelling
            // bolt (optional spiral dust trail); damage in the impact
            // callback. Others: Fx.burst, Fx.flash, Fx.ring,
            // Fx.expandingRing, Fx.vortex, Fx.charge (ult wind-up),
            // Fx.afterimage, Fx.lingerRing, Fx.afterglow, Fx.branches,
            // Fx.thickLine, Fx.spokes, Fx.aura, Fx.shake (screen shake),
            // Fx.schedule / Fx.repeat for timed effects.
            new Ability("Ice Shard", 15f, 0, "Hurl a shard of ice at your target.", CastType.RAISE, (player, scale, mastery) -> {
                int tier = Fx.tier(mastery);
                AbilityUtil.sound(player, SoundEvents.GLASS_BREAK, 0.8f, 1.4f);
                Fx.projectile(player, ParticleTypes.SNOWFLAKE, ParticleTypes.CLOUD,
                        2.0, 24, 8, (pos, hit) -> {
                    if (player.level() instanceof net.minecraft.server.level.ServerLevel level) {
                        Fx.burst(level, ParticleTypes.SNOWFLAKE, pos, Fx.n(45, tier), 0.6, 0.1);
                        Fx.expandingRing(level, ParticleTypes.SNOWFLAKE,
                                pos.add(0, -0.4, 0), 0.4, 2.0, 5, 1);
                    }
                    if (hit instanceof LivingEntity target) {
                        AbilityUtil.hurt(player, target, 7f * scale);
                        target.addEffect(new MobEffectInstance(
                                MobEffects.MOVEMENT_SLOWDOWN, 80, 2)); // 4s, level III
                    }
                });
            }),

            // ---- Slot 1: unlocked at mastery 15 ----
            new Ability("Frozen Armour", 25f, 15, "Armour of ice.", CastType.BUFF, (player, scale, mastery) -> {
                player.addEffect(new MobEffectInstance(
                        MobEffects.DAMAGE_RESISTANCE, 300, 1)); // 15s
                AbilityUtil.particles(player, ParticleTypes.SNOWFLAKE,
                        player.getX(), player.getY() + 1, player.getZ(), 40, 0.5);
            }),

            // ---- Slots 2/3: mastery 35 / 60 (add two more abilities) ----
            // ---- Slot 4 (ult): unlocked at mastery 85 ----
            new Ability("Blizzard", 50f, 85, "A storm of ice.", CastType.CHARGE, (player, scale, mastery) -> {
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
| `unlockMastery` | Mastery level needed (cap 100). Convention: 0/15/35/60/85. |
| `action` | `(player, scale, mastery) -> { ... }`, server-side only. |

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

In game (cheats on): `/omni set frostbite`, then `/omni mastery 100`,
press **V** to cycle abilities, **R** to use each one. Check stamina
drains, HUD updates, and locked abilities unlock at mastery 15/35/60/85
(`/omni mastery 0` to re-lock). Full routine: `docs/TESTING.md`.


## Particle effects for your power

Read `docs/PARTICLES.md`. Short version: pass `Fx.dust(yourColour, 1f)`
to Fx helpers and they become additive glow emitters automatically
(white-hot -> your colour -> dark smoke). Mix vanilla particles for
debris. Design one silhouette per ability (ring/vortex/cone/spokes),
ults get `Fx.charge(...)` anticipation + `Fx.flash` + linger, counts
scaled with `Fx.n(base, Fx.tier(mastery))`. For full control use
`Fx.emit(...)` with an `EmitterPacket` shape.

## Branching tree (v2.0.0)

Give your power 8 abilities: 2 COMMON basics (M0/M15, no branch
argument), then Branch A and Branch B (M35/M60/M85 each, pass
`Branch.A` / `Branch.B` after the cast type). Override
`branchAName()/branchBName()` + descriptions. At mastery 35 the
player clicks a branch in the K tree and chooses FOREVER; the
other branch locks. Icons: `ability/<id>_0..7.png` in list order.
Powers with only COMMON abilities still work (no fork).
