package com.omni.power.armor;

import com.omni.registry.ModSounds;

import com.omni.OmniMod;
import com.omni.capability.OmniCapability;
import com.omni.capability.OmniData;
import com.omni.event.OmniLogic;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Core worn-suit server logic (dev15). There is NO
 * per-design passive: all 30 models play by material
 * stats only (SuitDesign), plus the universal core kept
 * here - material attributes while worn, universal
 * flight tick, redstone Power idle drain, dead suit at
 * 0 Power, low-condition sputter/alarm, thunder chunk
 * charging and flight fall-damage cancel. Dev22: this is
 * the whole passive layer - no feature passives exist.
 *
 * Active ONLY while the suit is worn (locked + Battle).
 * Attribute modifiers: fixed UUIDs, TRANSIENT (never
 * saved on the entity), re-applied only when the
 * signature changes, and removed whenever the suit is
 * not worn - they cannot leak across suit/battle/
 * logout/death changes.
 */
@Mod.EventBusSubscriber(modid = OmniMod.MODID)
public final class SuitPassives {
    private SuitPassives() {}

    // Fixed modifier UUIDs (one per attribute we touch).
    private static final UUID ARMOR_MOD = UUID.fromString(
            "b2c3d4e5-1111-4222-8333-444455556666");
    private static final UUID TOUGH_MOD = UUID.fromString(
            "b2c3d4e5-2222-4222-8333-444455556666");
    private static final UUID SPEED_MOD = UUID.fromString(
            "b2c3d4e5-3333-4222-8333-444455556666");
    private static final UUID KB_MOD = UUID.fromString(
            "b2c3d4e5-4444-4222-8333-444455556666");
    private static final UUID STEP_MOD = UUID.fromString(
            "b2c3d4e5-5555-4222-8333-444455556666");
    private static final UUID STRENGTH_MOD = UUID.fromString(
            "b2c3d4e5-6666-4222-8333-444455556666");

    /** Transient per-player state (never saved): just the
     *  applied-attribute signature, so modifiers re-apply
     *  only on a real change. */
    private static final class State {
        String attrSignature = "";
    }

    private static final Map<UUID, State> STATES = new HashMap<>();

    private static State state(ServerPlayer player) {
        return STATES.computeIfAbsent(player.getUUID(), id -> new State());
    }

    /** Logout/death/destruction: drop transient state +
     *  suit attributes. */
    public static void cleanup(ServerPlayer player) {
        STATES.remove(player.getUUID());
        OmniCapability.get(player).ifPresent(data -> {
            SuitLogic.stopFlight(player, data, false);
            applyAttributes(player, null, false);
        });
    }

    // ---------- attributes (material-derived) ----------

    public static void refreshAttributes(ServerPlayer player,
                                         OmniData data) {
        SuitDesign design = SuitLogic.wornDesign(data);
        boolean dead = data.isSuitDead();
        String signature = (design == null ? "none" : design.id)
                + "|" + (dead ? "dead" : "live");
        State st = state(player);
        if (signature.equals(st.attrSignature)) return;
        st.attrSignature = signature;
        applyAttributes(player, design, dead);
    }

    private static void applyAttributes(ServerPlayer player,
                                        SuitDesign design,
                                        boolean dead) {
        // Dead suit (Power empty): locked frame, very slow,
        // no buffs. Faceplate + B exit still work.
        if (dead) design = null;
        mod(player, Attributes.ARMOR, ARMOR_MOD, "omni_suit_armor",
                design == null ? 0 : design.armorBonus(),
                AttributeModifier.Operation.ADDITION);
        mod(player, Attributes.ARMOR_TOUGHNESS, TOUGH_MOD,
                "omni_suit_toughness",
                design == null ? 0 : design.toughnessBonus(),
                AttributeModifier.Operation.ADDITION);
        mod(player, Attributes.MOVEMENT_SPEED, SPEED_MOD,
                "omni_suit_speed",
                dead ? -0.92
                        : design == null ? 0
                        : design.speedDelta(),
                AttributeModifier.Operation.MULTIPLY_TOTAL);
        mod(player, Attributes.ATTACK_DAMAGE, STRENGTH_MOD,
                "omni_suit_strength",
                design == null ? 0 : design.strengthDelta(),
                AttributeModifier.Operation.MULTIPLY_TOTAL);
        mod(player, Attributes.KNOCKBACK_RESISTANCE, KB_MOD,
                "omni_suit_kb_resist",
                design == null ? 0 : design.knockbackResist(),
                AttributeModifier.Operation.ADDITION);
        mod(player, net.minecraftforge.common.ForgeMod
                        .STEP_HEIGHT_ADDITION.get(),
                STEP_MOD, "omni_suit_step",
                design == null ? 0 : design.stepHeightBonus(),
                AttributeModifier.Operation.ADDITION);
    }

    private static void mod(ServerPlayer player, Attribute attr,
                            UUID id, String name, double amount,
                            AttributeModifier.Operation op) {
        AttributeInstance inst = player.getAttribute(attr);
        if (inst == null) return;
        inst.removeModifier(id);
        if (amount != 0) {
            // Transient: not written to entity NBT, so a crash/
            // logout can never leave a permanent suit bonus.
            inst.addTransientModifier(new AttributeModifier(
                    id, name, amount, op));
        }
    }

    // ---------- per-player tick (called from ModEvents) ----------

    public static void tick(ServerPlayer player) {
        OmniCapability.get(player).ifPresent(data -> {
            // Dev63 owner-only: a suit locked in under the
            // old sharing rule auto-unlocks for a non-owner -
            // it can never be worn, flown or cast again.
            BuiltSuit locked = data.lockedBuiltSuit();
            if (locked != null && !locked.isOwner(
                    player.getUUID().toString())) {
                SuitLogic.stopFlight(player, data, true);
                SuitWorkshop.unlockSuit(data);
                refreshAttributes(player, data);
                player.displayClientMessage(
                        net.minecraft.network.chat.Component
                                .literal(SuitWorkshop
                                        .notOwnerText(locked))
                                .withStyle(net.minecraft
                                        .ChatFormatting.RED),
                        true);
                SuitWorkshop.syncAll(player);
                return;
            }
            SuitDesign design = SuitLogic.wornDesign(data);
            if (design == null) {
                SuitLogic.tickFlight(player, data, null);
                // Strip attributes exactly once.
                refreshAttributes(player, data);
                return;
            }
            // Universal suit flight drain/exits (double jump).
            SuitLogic.tickFlight(player, data, design);

            // Redstone Power drain (Battle only - this tick
            // only runs worn): idle 0.15/s for every model.
            // Abilities and flight drain separately. Normal
            // mode: zero. No design refills/discounts it.
            float before = data.totalSuitPower();
            float idleDrain = 0.15f;
            // Low condition (<15%): Power drain +25%.
            float condition = SuitDesign.conditionFraction(
                    data.suitHp, data.suitMaxHp);
            idleDrain *= SuitWorkshop.powerDrainMul(condition)
                    * SuitWorkshop.coreLinkDrainMul(data.powerId);
            // Low condition (<30%): thruster sputter while
            // flying - a few smoke/spark motes at the boots,
            // never a swarm. Critical (<5%): alarm beep to
            // the wearer every 2s. Movement never locks.
            if (condition < 0.30f && data.suitFlying
                    && (player.tickCount + player.getId()) % 8 == 0
                    && player.level() instanceof ServerLevel sl) {
                com.omni.power.Fx.burst(sl, ParticleTypes.SMOKE,
                        player.position().add(0, 0.15, 0),
                        2, 0.25, 0.03);
                com.omni.power.Fx.burst(sl,
                        ParticleTypes.ELECTRIC_SPARK,
                        player.position().add(0, 0.15, 0),
                        1, 0.25, 0.05);
            }
            if (condition < 0.05f
                    && (player.tickCount + player.getId()) % 40 == 0) {
                player.playNotifySound(
                        ModSounds.SUIT_CRITICAL.get(),
                        SoundSource.PLAYERS, 0.45f, 1.0f);
            }
            data.spendSuitPower(idleDrain / 20f);
            if (before > 0f && data.totalSuitPower() <= 0f) {
                // Just died: emergency descent + dead frame.
                SuitLogic.stopFlight(player, data, true);
                refreshAttributes(player, data);
                SuitLogic.syncSuit(player);
                OmniLogic.sync(player);
            } else if ((player.tickCount + player.getId()) % 20 == 0
                    && Math.abs(before - data.totalSuitPower())
                            > 0.001f) {
                SuitWorkshop.storeWorn(data);
                OmniLogic.sync(player); // Power bar 1x/second
            }
            refreshAttributes(player, data);

            // 1x/second staggered: thunder charging -
            // standing in a TEMPEST-powered redstone chunk
            // slowly charges the buffer (+10/s). One tiny
            // map lookup, no world scan.
            if ((player.tickCount + player.getId()) % 20 != 0) return;
            if (data.suitCharge < SuitPowerMath.MAX_CHARGE
                    && player.level() instanceof
                            net.minecraft.server.level.ServerLevel sl
                    && com.omni.power.StormCharge
                            .hasConnectionInChunk(sl,
                                    player.blockPosition().getX() >> 4,
                                    player.blockPosition().getZ() >> 4)) {
                data.suitCharge = SuitPowerMath.addCharge(
                        data.suitCharge,
                        SuitPowerMath
                                .REDSTONE_CHUNK_CHARGE_PER_SECOND);
                OmniLogic.sync(player);
            }
        });
    }

    // ---------- damage hooks (core only) ----------

    @SubscribeEvent
    public static void hurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer victim)) return;
        long now = victim.level().getGameTime();
        OmniCapability.get(victim).ifPresent(data -> {
            if (SuitLogic.wornDesign(data) == null) return;
            // Universal flight: no fall damage while flying.
            if (data.suitFlying && event.getSource()
                    .is(DamageTypeTags.IS_FALL)) {
                event.setCanceled(true);
            }
        });
    }

    /** Dev42 (owner): suited EMPTY-HAND punch hits harder
     *  by material tier - flat SuitDesign punchBonus added
     *  to the vanilla fist hit. Direct melee only (source
     *  entity == direct entity == the wearer), so ability
     *  magic damage, arrows and held weapons never gain it.
     *  Dead suit (0 Power) = locked frame, no bonus. */
    @SubscribeEvent
    public static void punch(LivingHurtEvent event) {
        if (!(event.getSource().getEntity()
                instanceof ServerPlayer attacker)) return;
        if (event.getSource().getDirectEntity() != attacker) return;
        // dev58: ability damage now carries the attacker
        // (indirectMagic) - punch bonus is melee only.
        if (!event.getSource().is(net.minecraft.world
                .damagesource.DamageTypes.PLAYER_ATTACK)) return;
        if (event.getEntity() == attacker) return;
        if (!attacker.getMainHandItem().isEmpty()) return;
        OmniCapability.get(attacker).ifPresent(data -> {
            SuitDesign design = SuitLogic.wornDesign(data);
            if (design == null || data.isSuitDead()) return;
            event.setAmount(event.getAmount()
                    + design.material.punchBonus);
        });
    }

    /** Physical buff: jump velocity scaled by material
     *  speed bias. Dead suit cannot jump (locked frame). */
    @SubscribeEvent
    public static void jump(
            net.minecraftforge.event.entity.living.LivingEvent
                    .LivingJumpEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        OmniCapability.get(player).ifPresent(data -> {
            SuitDesign design = SuitLogic.wornDesign(data);
            if (design == null) return;
            Vec3 move = player.getDeltaMovement();
            if (data.isSuitDead()) {
                player.setDeltaMovement(move.x, 0, move.z);
            } else if (design.jumpBonus() != 0) {
                player.setDeltaMovement(move.x,
                        move.y + design.jumpBonus(), move.z);
            }
        });
    }

    /** Physical buff: mining speed scaled by material
     *  firepower bias (no mining-speed attribute in
     *  1.20.1, BreakSpeed is the clean hook). Dead suit
     *  mines at locked speed. */
    @SubscribeEvent
    public static void breakSpeed(
            net.minecraftforge.event.entity.player.PlayerEvent
                    .BreakSpeed event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        OmniCapability.get(player).ifPresent(data -> {
            SuitDesign design = SuitLogic.wornDesign(data);
            if (design == null) return;
            float mul = data.isSuitDead() ? 0.15f
                    : (float) (1.0 + design.miningDelta());
            event.setNewSpeed(event.getOriginalSpeed() * mul);
        });
    }
}
