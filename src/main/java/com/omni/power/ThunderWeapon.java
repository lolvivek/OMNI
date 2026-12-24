package com.omni.power;

import com.omni.entity.ThunderWeaponEntity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Storm slot 2 (v3.5.0): throw the weapon/item in your MAIN
 * HAND wrapped in thunder. The exact stack (enchantments,
 * name, damage) leaves the hand, flies head-first through blocks and
 * enemies, and returns to the hand - even out of render
 * distance, after chunk unload, or after death (then it
 * floats orbiting you if your inventory is full). Empty
 * hand summons a temporary thunder axe instead, so the
 * ability always works. No inventory weapon item exists.
 */
public final class ThunderWeapon {
    private ThunderWeapon() {}

    public static final float THROW_DAMAGE = 8.0f;
    /** Outbound speed blocks/tick (v3.6.2, was 1.85). */
    public static final double OUTBOUND_SPEED = 2.2;
    /** Return speed cap blocks/tick, accelerating curve. */
    public static final double RETURN_MAX_SPEED = 2.6;
    /** Throw range blocks: 32 at M0 -> 40 at M100 (+8,
     *  v3.6.2 owner). Return from max range is reliable:
     *  curve flight + out-of-render snap-in. */
    public static double rangeForMastery(int mastery) {
        return 32.0 + 8.0 * Math.max(0, Math.min(100, mastery)) / 100.0;
    }
    /** Damage from held weapon + thunder, capped (v3.5.0):
     *  empty-hand summoned axe counts as 7 weapon damage.
     *  Fist/trash 5, diamond sword ~11, netherite axe capped 13
     *  (before scale; PvP 0.6 applies in AbilityUtil.hurt). */
    public static float throwDamage(double weaponDamage, float scale) {
        double base = 4.0 + Math.max(0, weaponDamage) * 0.9;
        return (float) Math.max(5.0, Math.min(13.0, base)) * scale;
    }
    public static double weaponDamageOf(ItemStack stack) {
        if (stack.isEmpty()) return 7.0; // summoned thunder axe
        double dmg = 0;
        for (var mod : stack.getAttributeModifiers(
                net.minecraft.world.entity.EquipmentSlot.MAINHAND)
                .get(net.minecraft.world.entity.ai.attributes
                        .Attributes.ATTACK_DAMAGE)) {
            dmg += mod.getAmount();
        }
        return dmg;
    }
    /**
     * Weight-based hit knockback {horizontal, up} (v3.6.3):
     * lightweight mobs fly far along the throw direction +
     * slight up, medium mobs/players pushed a few blocks,
     * heavy (golem/ravager) small, boss tiny. Strength stat
     * scales it, knockback resistance respected (res 1.0
     * still leaves a tiny 15% push), return hits are
     * smaller (x0.45) along the curve direction.
     */
    public static double[] knockbackFor(double maxHealth,
            double width, boolean isPlayer, float strengthMul,
            double knockbackResistance, boolean returning) {
        double horiz, up;
        if (!isPlayer && (maxHealth <= 12 || width < 0.5)) {
            horiz = 2.2; up = 0.55;          // chicken/pig/sheep
        } else if (isPlayer || maxHealth <= 40) {
            horiz = 1.0; up = 0.32;          // zombie/player
        } else if (maxHealth <= 120) {
            horiz = 0.35; up = 0.12;         // iron golem/ravager
        } else {
            horiz = 0.12; up = 0.03;         // boss/warden/dragon
        }
        double res = Math.max(0, Math.min(1, knockbackResistance));
        double mul = strengthMul * (1.0 - 0.85 * res)
                * (returning ? 0.45 : 1.0);
        return new double[]{horiz * mul, up * mul};
    }
    public static final int MAX_SMASH_PER_THROW = 420;
    public static final int DURABILITY_COST = 2;

    private static final Map<UUID, ThunderWeaponEntity> ACTIVE =
            new HashMap<>();
    /** Stack owed back after death/logout/unload. */
    private static final Map<UUID, ItemStack> PENDING =
            new HashMap<>();
    /** Stack reserved during the 5-tick throw windup (v3.5.1
     *  dupe fix): the hand is already empty but the entity
     *  has not spawned yet. Without this lock a second cast
     *  in the windup window summoned a thunder axe AND the
     *  scheduled throw still spawned - two weapons out, the
     *  held one usable/duplicated. Reserved = out. */
    private static final Map<UUID, ItemStack> RESERVED =
            new HashMap<>();

    public static void register(UUID owner, ThunderWeaponEntity e) {
        ACTIVE.put(owner, e);
    }

    public static ThunderWeaponEntity active(ServerPlayer player) {
        ThunderWeaponEntity e = ACTIVE.get(player.getUUID());
        if (e != null && (e.isRemoved() || e.level() != player.level())) {
            ACTIVE.remove(player.getUUID());
            return null;
        }
        return e;
    }

    public static boolean isOut(ServerPlayer player) {
        return active(player) != null
                || PENDING.containsKey(player.getUUID())
                || RESERVED.containsKey(player.getUUID());
    }

    /** Cast: throw held main-hand stack, or a summoned axe. */
    public static boolean throwHeld(ServerPlayer player, float scale,
                                    int mastery) {
        if (!(player.level() instanceof ServerLevel level)) return false;
        if (isOut(player)) return false;
        ItemStack held = player.getMainHandItem();
        boolean summoned = held.isEmpty();
        ItemStack stack = summoned ? ItemStack.EMPTY : held.copy();
        // Reserve BEFORE emptying the hand: from this tick the
        // weapon counts as out, so no second cast / other-mod
        // right-click can double-spawn during the windup.
        RESERVED.put(player.getUUID(), stack);
        if (!summoned) {
            // Small durability cost, never breaks the item.
            if (stack.isDamageableItem()) {
                int max = stack.getMaxDamage();
                stack.setDamageValue(Math.min(max - 1,
                        stack.getDamageValue() + DURABILITY_COST));
            }
            player.setItemInHand(
                    net.minecraft.world.InteractionHand.MAIN_HAND,
                    ItemStack.EMPTY);
        }
        // Windup (owner reference): item leaves hand, arm
        // pulls back shoulder-height, release at tick 5 of
        // the THROW clip - weapon spawns then, head-first.
        Fx.burst(level, ParticleTypes.ELECTRIC_SPARK,
                player.position().add(0, 1.5, 0), 8, 0.3, 0.08);
        // Strength scales thrown damage (cap +40, Power parity);
        // Dexterity scales throw projectile speed (cap +20%).
        float[] strDex = {1f, 1f};
        com.omni.capability.OmniCapability.get(player).ifPresent(d -> {
            strDex[0] = d.strengthMul();
            strDex[1] = d.dexProjectileMul();
        });
        float dmg = throwDamage(weaponDamageOf(stack), scale) * strDex[0];
        ItemStack thrown = stack;
        boolean summonedFinal = summoned;
        Fx.schedule(level, 5, () -> {
            // Only spawn if this exact reservation is still
            // ours. Recall/death/logout during windup moves
            // it to PENDING/returning - spawning here too
            // would duplicate the weapon.
            if (RESERVED.remove(player.getUUID()) != thrown) return;
            if (!player.isAlive() || player.level() != level) {
                if (!thrown.isEmpty()) {
                    PENDING.putIfAbsent(player.getUUID(), thrown.copy());
                }
                return;
            }
            // Spawn at RIGHT HAND, eye height (v3.6.3):
            // eye + look*0.9 + right*0.35, slightly below eye.
            Vec3 look = player.getLookAngle();
            Vec3 right = new Vec3(-look.z, 0, look.x);
            if (right.lengthSqr() > 0.001) right = right.normalize();
            Vec3 from = player.getEyePosition()
                    .add(look.scale(0.9)).add(right.scale(0.35))
                    .add(0, -0.15, 0);
            Vec3 vel = player.getLookAngle().scale(OUTBOUND_SPEED * strDex[1]);
            ThunderWeaponEntity e = ThunderWeaponEntity.spawn(
                    level, player, from, vel, dmg, thrown,
                    summonedFinal, ThunderWeaponEntity.THROWN);
            e.maxRange = rangeForMastery(mastery);
            // Constant outgoing orientation = crosshair.
            e.setYRot(player.getYRot());
            e.setXRot(player.getXRot());
            e.strengthMul = strDex[0];
            // Low blue-primary / purple-secondary sparks.
            Fx.burst(level, ParticleTypes.ELECTRIC_SPARK, from, 4, 0.18, 0.06);
            Fx.burst(level, Fx.dust(0xA855F7, 0.4f), from, 1, 0.15, 0.05);
            Fx.burst(level, Fx.dust(0x2EA6FF, 0.45f), from, 3, 0.18, 0.05);
            level.playSound(null, from.x, from.y, from.z,
                    SoundEvents.TRIDENT_THROW, SoundSource.PLAYERS, 1.0f, 0.95f);
            level.playSound(null, from.x, from.y, from.z,
                    SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS,
                    0.55f, 1.7f);
        });
        return true;
    }

    /** Free recall cast. Works even if entity unloaded. */
    public static boolean recall(ServerPlayer player) {
        // Recall during windup: cancel the scheduled throw
        // (reservation token gone) and fly the stack back.
        ItemStack reserved = RESERVED.remove(player.getUUID());
        if (reserved != null) {
            spawnReturning(player, reserved);
            return true;
        }
        ThunderWeaponEntity e = active(player);
        if (e != null) {
            e.setMode(ThunderWeaponEntity.RETURNING);
            return true;
        }
        ItemStack owed = PENDING.remove(player.getUUID());
        if (owed != null) {
            spawnReturning(player, owed);
            return true;
        }
        return false;
    }

    private static void spawnReturning(ServerPlayer player, ItemStack stack) {
        if (!(player.level() instanceof ServerLevel level)) {
            PENDING.put(player.getUUID(), stack);
            return;
        }
        Vec3 from = player.position().add(
                -player.getLookAngle().x * 14, 3.5,
                -player.getLookAngle().z * 14);
        ThunderWeaponEntity.spawn(level, player, from, Vec3.ZERO,
                THROW_DAMAGE * 0.65f, stack, stack.isEmpty(),
                ThunderWeaponEntity.RETURNING);
    }

    /** Entity caught: back to main hand, else inventory,
     *  else float orbiting until space (handled by entity).
     *  Atomic (v3.5.1): inventory.add() can PARTIALLY add a
     *  stack and return false; the floating entity kept the
     *  full stack and retried = duplication. Only add when
     *  the WHOLE stack fits in one slot. */
    public static boolean tryReturn(ServerPlayer player, ItemStack stack) {
        if (stack.isEmpty()) return true; // summoned axe dissipates
        if (player.getMainHandItem().isEmpty()) {
            player.setItemInHand(
                    net.minecraft.world.InteractionHand.MAIN_HAND, stack);
            return true;
        }
        var inv = player.getInventory();
        for (int i = 0; i < inv.items.size(); i++) {
            ItemStack slot = inv.items.get(i);
            boolean fits = slot.isEmpty()
                    || (ItemStack.isSameItemSameTags(slot, stack)
                        && slot.getCount() + stack.getCount()
                                <= Math.min(slot.getMaxStackSize(),
                                        inv.getMaxStackSize()));
            if (fits) {
                inv.add(i, stack);
                return stack.isEmpty();
            }
        }
        return false;
    }

    /** Death/logout/dimension/unload: remember owed stack. */
    public static void cleanup(ServerPlayer player) {
        // Death/logout during windup: reservation becomes
        // owed; the scheduled throw then no-ops (token gone).
        ItemStack reserved = RESERVED.remove(player.getUUID());
        if (reserved != null && !reserved.isEmpty()) {
            PENDING.putIfAbsent(player.getUUID(), reserved.copy());
        }
        ThunderWeaponEntity e = ACTIVE.remove(player.getUUID());
        if (e != null && !e.isRemoved()) {
            if (!e.stack().isEmpty()) {
                PENDING.putIfAbsent(player.getUUID(), e.stack().copy());
            }
            e.discard();
        }
    }

    /** Idempotent return token (v3.5.1): only the entity
     *  currently registered for this owner may restore the
     *  stack, and registration is removed BEFORE restoring.
     *  A second/orphan entity calling return is a no-op. */
    public static boolean claimReturn(ServerPlayer player,
                                      ThunderWeaponEntity e) {
        if (ACTIVE.get(player.getUUID()) != e) return false;
        ACTIVE.remove(player.getUUID());
        // Clear owed/cache copies: after a return there is
        // no leftover stack for a later empty-hand cast or
        // login to resurrect as a second weapon.
        PENDING.remove(player.getUUID());
        RESERVED.remove(player.getUUID());
        return true;
    }

    /** Would tryReturn succeed right now? (no mutation) */
    public static boolean canReturn(ServerPlayer player, ItemStack stack) {
        if (stack.isEmpty() || player.getMainHandItem().isEmpty()) {
            return true;
        }
        var inv = player.getInventory();
        for (int i = 0; i < inv.items.size(); i++) {
            ItemStack slot = inv.items.get(i);
            if (slot.isEmpty()
                    || (ItemStack.isSameItemSameTags(slot, stack)
                        && slot.getCount() + stack.getCount()
                                <= Math.min(slot.getMaxStackSize(),
                                        inv.getMaxStackSize()))) {
                return true;
            }
        }
        return false;
    }

    /** Safeguard merge (v3.5.1): exactly ONE representation
     *  of the thrown stack may exist - active entity OR
     *  reserved windup OR pending owed, never two. Extra
     *  thunder entities for this owner are discarded WITHOUT
     *  restoring (they are copies). Returns removals count.
     *  Used on login and by admin GUI Cleanup Dupes. */
    public static int dedupe(ServerPlayer player) {
        int removed = 0;
        ThunderWeaponEntity keep = ACTIVE.get(player.getUUID());
        if (keep != null && keep.isRemoved()) {
            ACTIVE.remove(player.getUUID());
            keep = null;
        }
        if (player.level() instanceof ServerLevel level) {
            for (ThunderWeaponEntity e : level.getEntitiesOfClass(
                    ThunderWeaponEntity.class,
                    player.getBoundingBox().inflate(256),
                    e -> player.getUUID().equals(e.ownerId))) {
                if (e != keep) { e.discard(); removed++; }
            }
        }
        if (keep != null) {
            if (PENDING.remove(player.getUUID()) != null) removed++;
            if (RESERVED.remove(player.getUUID()) != null) removed++;
        } else if (RESERVED.containsKey(player.getUUID())
                && PENDING.remove(player.getUUID()) != null) {
            removed++;
        }
        return removed;
    }

    /** Respawn/login: owed weapon flies back to you. */
    public static void onReturn(ServerPlayer player) {
        dedupe(player); // merge any duplicate owed copies first
        ItemStack owed = PENDING.remove(player.getUUID());
        if (owed != null && player.isAlive()) {
            spawnReturning(player, owed);
        }
    }

    /** Per-player tick: if entity vanished (chunk unload)
     *  while out, respawn it returning from nearby. */
    public static void tick(ServerPlayer player) {
        ThunderWeaponEntity e = ACTIVE.get(player.getUUID());
        if (e != null && (e.isRemoved() || e.level() != player.level())) {
            ACTIVE.remove(player.getUUID());
            if (player.isAlive() && !e.stack().isEmpty()) {
                spawnReturning(player, e.stack().copy());
            } else if (player.isAlive()) {
                spawnReturning(player, ItemStack.EMPTY);
            }
        }
    }

    // ---- block smashing rules (unit-tested pure core) ----
    /**
     * FULL destruction (owner order): EVERYTHING breakable,
     * incl obsidian, containers, crafted house blocks. Only
     * unbreakable hardness<0 stays (bedrock, barrier,
     * command/structure/jigsaw, portals, end portal frame).
     * Containers drop contents first (no dupe); the block
     * itself drops nothing.
     */
    public static boolean canSmash(Block block, float hardness,
                                   boolean hasBlockEntity) {
        return hardness >= 0f;
    }

    public static boolean canSmashHardness(float hardness,
                                           boolean hasBlockEntity,
                                           boolean hardDenied) {
        return hardness >= 0f;
    }

    /** Tunnel radius by weapon type. */
    public static double tunnelRadius(ItemStack stack) {
        if (stack.isEmpty()) return 1.6; // summoned thunder axe
        var item = stack.getItem();
        if (item instanceof net.minecraft.world.item.AxeItem
                || item instanceof net.minecraft.world.item.PickaxeItem) {
            return 1.6;
        }
        if (item instanceof net.minecraft.world.item.SwordItem
                || item instanceof net.minecraft.world.item.TridentItem) {
            return 1.25;
        }
        return 0.95;
    }

    public static boolean destructionAllowed(ServerLevel level, Vec3 pos) {
        // FULL destruction by owner order: mobGriefing does
        // NOT gate this player-cast ability. Only the server
        // config toggle (ultDestruction, default on) and
        // spawn protection radius apply.
        if (!com.omni.OmniConfig.ultDestruction()) return false;
        var spawn = level.getSharedSpawnPos();
        return !com.omni.OmniConfig.inSpawnProtection(pos.x, pos.z,
                spawn.getX(), spawn.getZ(),
                com.omni.OmniConfig.spawnProtection());
    }
}
