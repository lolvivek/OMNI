package com.omni.power.armor;

import com.omni.registry.ModSounds;

import com.omni.capability.OmniCapability;
import com.omni.event.OmniLogic;
import com.omni.network.ModNetwork;
import com.omni.network.SuitFxPacket;
import com.omni.power.Fx;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.network.PacketDistributor;

/**
 * Thunder charging (user spec 2026-12-25): a suited player
 * in Battle absorbs lightning into the suit charge buffer
 * instead of taking damage from that strike.
 *
 * Hooks:
 *  - TEMPEST Lightning Strike / Chain Lightning / Tempest
 *    ult: +300 (call sites in StormbornPower).
 *  - Vanilla lightning-bolt damage (TEMPEST bolt entity AND
 *    natural lightning hitting a worn suit): cancelled +
 *    +300 in ModEvents' LivingHurtEvent hook.
 *  - Thunder Weapon Throw hit: +100 (ThunderWeaponEntity).
 *  - TEMPEST redstone-chunk connection: slow +10/s while a
 *    suited player stands in the powered chunk
 *    (SuitPassives 1x/second tick + StormCharge lookup).
 *  - Stage 2 (dev8): suit item held in hand absorbs +
 *    charges its NBT suit (same absorbLightning entry, so
 *    TEMPEST targeting the holder and natural lightning
 *    both work); natural/TEMPEST lightning near an armor
 *    stand display copy charges the copy NBT, and the
 *    owner's built suit too when they are online
 *    (onLightningBolt, EntityJoinLevelEvent). Offline
 *    owner: copy only, merged back on Battle fly-in
 *    (SuitWorkshop.prepareFlyIn).
 *
 * Full suit (dust AND charge capped) + strike = overload:
 * stun + knockback + spark burst, no block damage, wearer
 * still takes no strike damage. A dead suit revives as
 * soon as charge lands (total Power > 0 unlocks the frame).
 *
 * Dedupe: one strike can reach a wearer through several
 * paths in the same few ticks (bolt entity damage + the
 * ability's bonus magic hit). Absorbs inside a 10-tick
 * window after a charge still negate damage but do not
 * stack more charge, so one cast = one charge.
 */
public final class SuitCharge {
    private SuitCharge() {}

    // dev58 ECC hunt: multi-bolt casts stagger bolts over
    // ~45t; 10t let one ult charge 4-5x. 50t = one cast,
    // one charge (damage still negated inside window).
    private static final long DEDUPE_TICKS = 50;
    // Stand/ground-item suits: last charge tick per suit id.
    private static final java.util.Map<String, Long>
            STAND_CHARGE_TICK = new java.util.HashMap<>();

    /**
     * Try to absorb a lightning hit into the target's suit.
     * @return true if absorbed (caller must NOT apply the
     *         strike's damage/knockback), false if the
     *         target is not a suited Battle player.
     */
    public static boolean absorbLightning(ServerPlayer attacker,
                                          LivingEntity target,
                                          float amount) {
        if (!(target instanceof ServerPlayer wearer)) return false;
        // Dev22: own thunder charges your suit too - the
        // empty/worn suit must never be destroyed by the
        // strike meant to charge it.
        boolean[] absorbed = {false};
        OmniCapability.get(wearer).ifPresent(data -> {
            if (SuitLogic.wornDesign(data) == null) {
                // Not worn: a suit item held in hand charges
                // instead (stage 2). Still absorbs the strike.
                absorbed[0] = chargeHeldSuitItem(wearer, data,
                        attacker, amount);
                return;
            }
            absorbed[0] = true;
            long now = wearer.level().getGameTime();
            boolean dedupe = now - data.lastSuitChargeTick
                    < DEDUPE_TICKS;
            if (dedupe) return; // same strike, already charged
            data.lastSuitChargeTick = now;
            boolean wasDead = data.isSuitDead();
            if (SuitPowerMath.isFull(data.suitPower,
                    data.suitCharge)) {
                overload(wearer, attacker);
                return;
            }
            float gained = SuitPowerMath.absorbed(
                    data.suitCharge, amount);
            data.suitCharge = SuitPowerMath.addCharge(
                    data.suitCharge, amount);
            // Arcs crawling over the suit + visor flicker.
            if (wearer.level() instanceof ServerLevel level) {
                var pos = wearer.position().add(0, 1.0, 0);
                Fx.burst(level, ParticleTypes.ELECTRIC_SPARK,
                        pos, 26, 0.55, 0.12);
                Fx.burst(level, Fx.dust(0x9BE7FF, 1.4f),
                        pos, 10, 0.5, 0.08);
                Fx.expandingRing(level,
                        ParticleTypes.ELECTRIC_SPARK,
                        wearer.position().add(0, 0.25, 0),
                        0.3, 1.5, 5, 1);
            }
            com.omni.power.AbilityUtil.sound(wearer,
                    ModSounds.SUIT_POWER_UP.get(), 0.55f, 1.15f);
            flicker(wearer);
            // Dead frame unlocks the moment Power > 0.
            SuitWorkshop.storeWorn(data);
            SuitPassives.refreshAttributes(wearer, data);
            OmniLogic.sync(wearer);
            SuitLogic.syncSuit(wearer);
            SuitWorkshop.sendSync(wearer);
            wearer.displayClientMessage(Component.literal(
                    wasDead
                            ? "⚡ Suit revived! Charge +"
                                    + Math.round(gained)
                            : "⚡ Suit charged +"
                                    + Math.round(gained)
                                    + " (charge "
                                    + Math.round(data.suitCharge)
                                    + ")")
                    .withStyle(ChatFormatting.AQUA), true);
        });
        return absorbed[0];
    }

    /**
     * Suit item held in either hand absorbs the strike into
     * its NBT charge buffer (real item or display copy).
     * Same dedupe + overload cap as a worn suit.
     * @return true if a held suit item absorbed it.
     */
    private static boolean chargeHeldSuitItem(
            ServerPlayer holder,
            com.omni.capability.OmniData data,
            ServerPlayer attacker, float amount) {
        for (var hand : net.minecraft.world.InteractionHand
                .values()) {
            var stack = holder.getItemInHand(hand);
            BuiltSuit suit = com.omni.item.SuitItem.readSuit(stack);
            if (suit == null) continue;
            long now = holder.level().getGameTime();
            if (now - data.lastSuitChargeTick < DEDUPE_TICKS) {
                return true; // same strike, already charged
            }
            data.lastSuitChargeTick = now;
            if (SuitPowerMath.isFull(suit.power, suit.charge)) {
                overload(holder, attacker);
                return true;
            }
            float gained = SuitPowerMath.absorbed(suit.charge,
                    amount);
            suit.charge = SuitPowerMath.addCharge(suit.charge,
                    amount);
            com.omni.item.SuitItem.writeSuit(stack, suit);
            // If the holder also possesses this suit (display
            // copy in hand), keep the real entry in step.
            BuiltSuit owned = SuitWorkshop.find(data, suit.id);
            if (owned != null) {
                owned.charge = Math.max(owned.charge, suit.charge);
                if (owned.id.equals(data.lockedSuitId)) {
                    SuitWorkshop.applyLocked(data);
                }
                SuitWorkshop.sendSync(holder);
            }
            sparks(holder, holder.position().add(0, 1.0, 0));
            com.omni.power.AbilityUtil.sound(holder,
                    ModSounds.SUIT_POWER_UP.get(), 0.55f, 1.15f);
            holder.displayClientMessage(Component.literal(
                    "⚡ " + suit.displayName() + " charged +"
                            + Math.round(gained) + " (charge "
                            + Math.round(suit.charge) + ")")
                    .withStyle(ChatFormatting.AQUA), true);
            return true;
        }
        return false;
    }

    /**
     * Lightning bolt spawned (natural or TEMPEST): armor
     * stands within 8 blocks holding a suit display copy
     * charge +300 into the copy NBT. Owner online and
     * possessing the suit: their built suit charges too +
     * Workshop sync. Offline: copy only, merged on fly-in.
     * Full suit: sparks only, no stand damage from us
     * (vanilla lightning may still ignite the stand).
     * Lightning joins are rare, so the small stand scan is
     * not a hot path.
     */
    public static void onLightningBolt(ServerLevel level,
            net.minecraft.world.entity.LightningBolt bolt) {
        var box = bolt.getBoundingBox().inflate(8.0);
        for (var stand : level.getEntitiesOfClass(
                net.minecraft.world.entity.decoration.ArmorStand
                        .class, box)) {
            var chest = stand.getItemBySlot(
                    net.minecraft.world.entity.EquipmentSlot.CHEST);
            BuiltSuit suit = com.omni.item.SuitItem.readSuit(chest);
            if (suit == null) continue;
            // dev58: one multi-bolt cast = one charge.
            long nowTick = level.getGameTime();
            if (nowTick - STAND_CHARGE_TICK.getOrDefault(
                    suit.id, -9999L) < DEDUPE_TICKS) {
                stand.setInvulnerable(true);
                stand.clearFire();
                continue;
            }
            STAND_CHARGE_TICK.put(suit.id, nowTick);
            // Empty standing suit: bolt charges it, never
            // destroys/burns the stand or the suit.
            stand.setInvulnerable(true);
            stand.clearFire();
            // dev34 audit: invulnerability is for this bolt
            // only, never permanent.
            com.omni.power.Fx.schedule(level, 20,
                    () -> stand.setInvulnerable(false));
            if (SuitPowerMath.isFull(suit.power, suit.charge)) {
                sparks(null, stand.position().add(0, 1.0, 0),
                        level);
                continue;
            }
            suit.charge = SuitPowerMath.addCharge(suit.charge,
                    SuitPowerMath.LIGHTNING_CHARGE);
            com.omni.item.SuitItem.writeSuit(chest, suit);
            sparks(null, stand.position().add(0, 1.0, 0), level);
            // Owner online in this level? Charge the real
            // built suit too. NEVER MinecraftServer
            // .getPlayerList() - no SRG mapping in the
            // manual pipeline, crashed dev21 (NoSuchMethod
            // Error on any lightning near a suit stand).
            for (ServerPlayer online : level.players()) {
                OmniCapability.get(online).ifPresent(data -> {
                    BuiltSuit owned = SuitWorkshop.find(data,
                            suit.id);
                    if (owned == null) return;
                    owned.charge = Math.max(owned.charge,
                            suit.charge);
                    if (owned.id.equals(data.lockedSuitId)) {
                        SuitWorkshop.applyLocked(data);
                        OmniLogic.sync(online);
                    }
                    SuitWorkshop.sendSync(online);
                    online.displayClientMessage(Component.literal(
                            "⚡ " + suit.displayName()
                                    + " charged on its stand ("
                                    + Math.round(suit.charge)
                                    + ")")
                            .withStyle(ChatFormatting.AQUA), true);
                });
            }
        }
        // Empty suit as ground item near the bolt: charge
        // it too, and it can never burn/despawn from it.
        for (var item : level.getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class,
                box)) {
            var stack = item.getItem();
            BuiltSuit suit = com.omni.item.SuitItem.readSuit(stack);
            if (suit == null) continue;
            long nowTick = level.getGameTime();
            if (nowTick - STAND_CHARGE_TICK.getOrDefault(
                    suit.id, -9999L) < DEDUPE_TICKS) {
                item.setInvulnerable(true);
                item.clearFire();
                continue;
            }
            STAND_CHARGE_TICK.put(suit.id, nowTick);
            item.setInvulnerable(true);
            item.clearFire();
            com.omni.power.Fx.schedule(level, 20,
                    () -> item.setInvulnerable(false));
            if (!SuitPowerMath.isFull(suit.power, suit.charge)) {
                suit.charge = SuitPowerMath.addCharge(suit.charge,
                        SuitPowerMath.LIGHTNING_CHARGE);
                com.omni.item.SuitItem.writeSuit(stack, suit);
                sparks(null, item.position().add(0, 0.5, 0), level);
            }
        }
    }

    private static void sparks(ServerPlayer player,
                               net.minecraft.world.phys.Vec3 pos) {
        if (player != null
                && player.level() instanceof ServerLevel level) {
            sparks(player, pos, level);
        }
    }

    private static void sparks(ServerPlayer player,
                               net.minecraft.world.phys.Vec3 pos,
                               ServerLevel level) {
        Fx.burst(level, ParticleTypes.ELECTRIC_SPARK, pos,
                26, 0.55, 0.12);
        Fx.burst(level, Fx.dust(0x9BE7FF, 1.4f), pos,
                10, 0.5, 0.08);
    }

    /** Full-suit strike: stun + knockback + sparks.
     *  No block damage, no strike damage to the wearer. */
    private static void overload(ServerPlayer wearer,
                                 ServerPlayer attacker) {
        wearer.addEffect(new MobEffectInstance(
                MobEffects.MOVEMENT_SLOWDOWN, 30, 4, false, false));
        wearer.addEffect(new MobEffectInstance(
                MobEffects.DIG_SLOWDOWN, 30, 2, false, false));
        var away = attacker != null
                ? wearer.position().subtract(attacker.position())
                : wearer.getLookAngle().scale(-1);
        var flat = new net.minecraft.world.phys.Vec3(
                away.x, 0, away.z);
        if (flat.lengthSqr() < 0.001) flat =
                new net.minecraft.world.phys.Vec3(0, 0, 1);
        flat = flat.normalize().scale(0.85);
        wearer.setDeltaMovement(wearer.getDeltaMovement()
                .add(flat.x, 0.42, flat.z));
        wearer.hurtMarked = true;
        if (wearer.level() instanceof ServerLevel level) {
            var pos = wearer.position().add(0, 1.0, 0);
            Fx.burst(level, ParticleTypes.ELECTRIC_SPARK,
                    pos, 40, 0.7, 0.2);
            Fx.burst(level, Fx.dust(0xFFD23C, 1.5f),
                    pos, 14, 0.6, 0.14);
            Fx.shake(wearer, 0.7f, 3f, 10);
        }
        com.omni.power.AbilityUtil.sound(wearer,
                SoundEvents.LIGHTNING_BOLT_THUNDER, 0.7f, 1.9f);
        flicker(wearer);
        wearer.displayClientMessage(Component.literal(
                "⚡ OVERLOAD - suit is full!")
                .withStyle(ChatFormatting.YELLOW,
                        ChatFormatting.BOLD), true);
    }

    private static void flicker(ServerPlayer wearer) {
        ModNetwork.CHANNEL.send(
                PacketDistributor.TRACKING_ENTITY_AND_SELF
                        .with(() -> wearer),
                new SuitFxPacket(wearer.getId(),
                        SuitFxPacket.VISOR_FLICKER));
    }
}
