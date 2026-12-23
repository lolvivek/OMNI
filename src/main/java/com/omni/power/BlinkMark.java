package com.omni.power;

import com.omni.capability.OmniCapability;
import com.omni.event.OmniLogic;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Voidwalker Blink + Blink Mark (v2.3.0, server manager).
 *
 * Blink range is much longer now and scales with mastery
 * (18 blocks at M0 -> 32 at M100, was a flat 11).
 *
 * Blink Mark: SNEAK + aim at a mob/player + cast Blink = MARK
 * them instead of teleporting (purple mark floats above their
 * head, 30s, one at a time). Then un-sneak, look anywhere and
 * cast Blink standing: you teleport where you look AND the
 * marked target is pulled through with you, landing beside you.
 * The mark is removed. Bringing someone costs extra stamina
 * (charged in OmniLogic). No mark = normal blink.
 *
 * Server-authoritative and cheap: one map entry per marker,
 * a few particles every 5 ticks per active mark, nothing else.
 */
public final class BlinkMark {
    private BlinkMark() {}

    public static final int MARK_TICKS = 30 * 20;      // 30 seconds
    public static final float MARK_COST = 15f;          // same as Blink
    public static final float BRING_COST = 30f;         // Blink + passenger
    public static final double RANGE_M0 = 18.0;
    public static final double RANGE_M100 = 32.0;

    /** Blink range by mastery: 18 (M0) -> 32 (M100), linear. */
    public static double blinkRange(int mastery) {
        int m = Math.max(0, Math.min(100, mastery));
        return RANGE_M0 + (RANGE_M100 - RANGE_M0) * m / 100.0;
    }

    private record Mark(ServerPlayer owner, LivingEntity target,
                        long expiryTick) {}

    private static final Map<UUID, Mark> MARKS = new HashMap<>();

    private static boolean valid(Mark mark) {
        return mark != null
                && mark.target().isAlive()
                && !mark.target().isRemoved()
                && mark.owner().isAlive()
                && mark.target().level() == mark.owner().level()
                && mark.owner().level().getGameTime() < mark.expiryTick();
    }

    /** True if this player has a live mark (for the extra cost). */
    public static boolean hasValidMark(ServerPlayer player) {
        return valid(MARKS.get(player.getUUID()));
    }

    public static boolean isMarked(ServerPlayer player) {
        return MARKS.containsKey(player.getUUID());
    }

    /** Clear this player's own mark (switch/death/logout/dimension). */
    public static void cleanup(ServerPlayer player) {
        MARKS.remove(player.getUUID());
    }

    /** Clear any marks pointing AT this entity (it died/left). */
    public static void clearMarksOn(UUID targetId) {
        MARKS.values().removeIf(m -> m.target().getUUID().equals(targetId));
    }

    /**
     * Where a blink lands: step along the look direction (now
     * fully 3D - look up/down to blink up/down) until just before
     * a wall, so you never suffocate inside blocks.
     */
    static Vec3 blinkDest(ServerPlayer player, double range) {
        Vec3 look = player.getLookAngle();
        Vec3 from = player.position();
        Vec3 dest = from;
        for (double d = 1; d <= range; d += 0.5) {
            Vec3 candidate = from.add(look.scale(d));
            if (!player.level().noCollision(player,
                    player.getBoundingBox().move(candidate.subtract(from)))) {
                break;
            }
            dest = candidate;
        }
        return dest;
    }

    /** Can the marker actually see the target (no wall between)? */
    private static boolean lineOfSight(ServerPlayer player, LivingEntity target) {
        Vec3 eye = player.getEyePosition();
        Vec3 to = target.getEyePosition();
        var hit = player.level().clip(new ClipContext(
                eye, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.MISS
                || hit.getLocation().distanceToSqr(eye)
                        >= to.distanceToSqr(eye) - 1.0;
    }

    private static void refund(ServerPlayer player) {
        OmniCapability.get(player).ifPresent(d -> {
            d.stamina = Math.min(d.maxStamina(),
                    d.stamina + OmniLogic.lastPaidCost);
            OmniLogic.sync(player);
        });
    }

    private static void markFx(ServerLevel level, LivingEntity target) {
        Vec3 above = target.position().add(0, target.getBbHeight() + 0.55, 0);
        Fx.burst(level, Fx.dust(0xC77DFF, 2.2f), above, 16, 0.3, 0.03);
        Fx.burst(level, ParticleTypes.PORTAL, above, 14, 0.35, 0.08);
        Fx.expandingRing(level, Fx.dust(0x9B5DE5, 1.8f),
                target.position().add(0, 0.2, 0), 0.3, 1.3, 6, 1);
    }

    /** Sneak-cast: mark the aimed target instead of teleporting. */
    private static void tryMark(ServerPlayer player, int mastery) {
        if (!(player.level() instanceof ServerLevel level)) return;
        double range = blinkRange(mastery);
        LivingEntity target = AbilityUtil.targetEntity(player, range);
        boolean bad = target == null
                || target.getBbWidth() > 2.2f
                || target.getMaxHealth() > 150f
                || (target instanceof Player p
                        && (p.isCreative() || p.isSpectator()))
                || !lineOfSight(player, target);
        if (bad) {
            player.displayClientMessage(Component.literal(
                    "Blink Mark: sneak + aim at a mob/player (max "
                    + (int) range + " blocks) to mark them!")
                    .withStyle(ChatFormatting.RED), true);
            AbilityUtil.sound(player, SoundEvents.NOTE_BLOCK_BASS.value(), 0.6f, 0.7f);
            refund(player);
            return;
        }
        MARKS.put(player.getUUID(), new Mark(player, target,
                level.getGameTime() + MARK_TICKS));
        markFx(level, target);
        AbilityUtil.sound(player, SoundEvents.ENDER_EYE_LAUNCH, 0.9f, 1.3f);
        Fx.soundAt(level, target.position(), SoundEvents.ENDER_EYE_LAUNCH, 0.8f, 0.9f);
        String name = target instanceof Player p
                ? p.getGameProfile().getName()
                : target.getType().getDescription().getString();
        player.displayClientMessage(Component.literal(
                "🟣 MARKED: " + name + " (30s) - un-sneak, look anywhere, "
                + "Blink to pull them with you!")
                .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), true);
        if (target instanceof ServerPlayer victim) {
            victim.displayClientMessage(Component.literal(
                    "🟣 You are MARKED by a Voidwalker! "
                    + "Their next Blink drags you with them...")
                    .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), true);
            AbilityUtil.sound(victim, SoundEvents.ENDER_EYE_LAUNCH, 0.9f, 0.7f);
        }
    }

    /** Safe landing spot beside the blink destination for the passenger. */
    private static Vec3 besideDest(ServerPlayer player, LivingEntity target,
                                   Vec3 dest) {
        Vec3 look = player.getLookAngle();
        Vec3 side = new Vec3(-look.z, 0, look.x).normalize();
        Vec3[] tries = {
                dest.add(side.scale(1.3)),
                dest.add(side.scale(-1.3)),
                dest.add(-look.x * 1.3, 0, -look.z * 1.3),
                dest.add(look.x * 1.3, 0, look.z * 1.3),
                dest};
        for (Vec3 candidate : tries) {
            if (target.level().noCollision(target,
                    target.getBoundingBox().move(
                            candidate.subtract(target.position())))) {
                return candidate;
            }
        }
        return dest;
    }

    /**
     * Blink ability entry point. Sneaking = mark, standing = blink
     * (and bring the marked target along, if any).
     */
    public static void cast(ServerPlayer player, float scale, int mastery) {
        if (!(player.level() instanceof ServerLevel level)) return;
        if (player.isShiftKeyDown()) {
            tryMark(player, mastery);
            return;
        }
        int tier = Fx.tier(mastery);
        Vec3 from = player.position();
        Vec3 dest = blinkDest(player, blinkRange(mastery));

        Mark mark = MARKS.remove(player.getUUID());
        LivingEntity passenger = valid(mark) ? mark.target() : null;
        Vec3 passengerFrom = passenger != null ? passenger.position() : null;
        Vec3 passengerDest = passenger != null
                ? besideDest(player, passenger, dest) : null;

        VoidwalkerFx.implode(level, from, tier);
        if (passenger != null) {
            VoidwalkerFx.implode(level, passengerFrom, tier);
        }
        // Ghost silhouettes + tendril along the blink path.
        double dist = from.distanceTo(dest);
        for (double d = 1.6; d < dist; d += 2.2) {
            Vec3 ghost = from.lerp(dest, d / Math.max(0.1, dist));
            for (double y = 0.2; y <= 1.7; y += 0.5) {
                level.sendParticles(Fx.dust(0x9B5DE5, 1.9f),
                        ghost.x, ghost.y + y, ghost.z, 1, 0.15, 0.04, 0.15, 0.0);
            }
        }
        Fx.thickLine(level, ParticleTypes.PORTAL, Fx.dust(0x9B5DE5, 1.9f),
                from.add(0, 1, 0), dest.add(0, 1, 0));

        player.teleportTo(dest.x, dest.y, dest.z);
        player.fallDistance = 0;
        VoidwalkerFx.explodeOut(level, dest, tier);
        Fx.shake(player, 0.2f, 6f, 8);
        AbilityUtil.sound(player, SoundEvents.ENDERMAN_TELEPORT, 1.0f, 1.2f);
        Fx.soundAt(level, from, SoundEvents.ENDERMAN_TELEPORT, 0.8f, 0.8f);

        if (passenger != null) {
            passenger.stopRiding();
            passenger.teleportTo(passengerDest.x, passengerDest.y, passengerDest.z);
            passenger.setDeltaMovement(Vec3.ZERO);
            passenger.fallDistance = 0;
            passenger.hurtMarked = true;
            VoidwalkerFx.explodeOut(level, passengerDest, tier);
            Fx.soundAt(level, passengerDest,
                    SoundEvents.ENDERMAN_TELEPORT, 1.0f, 0.9f);
            player.displayClientMessage(Component.literal(
                    "🟣 Blink! Pulled your marked target with you.")
                    .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), true);
            if (passenger instanceof ServerPlayer victim) {
                victim.displayClientMessage(Component.literal(
                        "🟣 The Voidwalker blinked - and dragged you along!")
                        .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), true);
            }
        }
        Fx.schedule(level, 3, () -> AbilityUtil.sound(player,
                SoundEvents.ILLUSIONER_CAST_SPELL, 0.5f, 1.3f));
    }

    /**
     * Server tick: expire marks, float the purple mark indicator
     * above marked targets. Cheap: only active marks, particles
     * every 5 ticks.
     */
    public static void tick() {
        if (MARKS.isEmpty()) return;
        List<UUID> dead = new ArrayList<>();
        MARKS.forEach((ownerId, mark) -> {
            if (!valid(mark)) {
                dead.add(ownerId);
                if (mark.owner().isAlive()
                        && mark.owner().level().getGameTime() >= mark.expiryTick()) {
                    mark.owner().displayClientMessage(Component.literal(
                            "🟣 Your Blink Mark faded.")
                            .withStyle(ChatFormatting.GRAY), true);
                }
                return;
            }
            if (mark.owner().level().getGameTime() % 5 != 0) return;
            if (!(mark.target().level() instanceof ServerLevel level)) return;
            // Rotating purple diamond above the head.
            double t = level.getGameTime() * 0.35;
            Vec3 above = mark.target().position()
                    .add(0, mark.target().getBbHeight() + 0.55, 0);
            for (int i = 0; i < 4; i++) {
                double a = t + i * Math.PI / 2;
                level.sendParticles(Fx.dust(0xC77DFF, 1.9f),
                        above.x + Math.cos(a) * 0.35, above.y,
                        above.z + Math.sin(a) * 0.35, 1, 0, 0, 0, 0);
            }
            level.sendParticles(ParticleTypes.PORTAL,
                    above.x, above.y + 0.15, above.z, 2, 0.1, 0.05, 0.1, 0.0);
        });
        dead.forEach(MARKS::remove);
    }
}
