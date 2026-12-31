package com.omni.power.armor;

import com.omni.capability.OmniCapability;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * MODEL25 ultimate channel (dev32): Twin Thunder Stream.
 *
 * Distinct from the TEMPEST power (sky strikes / chain /
 * Storm Fly): the suit pours continuous jagged thunder
 * from BOTH palms to the exact crosshair for the whole
 * channel, re-aimed every pulse so sweeping the mouse
 * sweeps both streams. Damage pulses and gated block
 * carving live in SuitAbilities.thunderStreamTick.
 *
 * Server-authoritative state only; ends on duration,
 * death, logout, dimension change, suit loss/death or
 * leaving Battle (validated every tick).
 */
public final class ThunderStream {
    private ThunderStream() {}

    /** Channel length: 5.5 seconds. */
    public static final int DURATION_TICKS = 110;
    /** Stream range (blocks), matches Twin. */
    public static final double RANGE = 64.0; // dev44 long range
    /** Visual arcs redrawn every 2 ticks. */
    public static final int VISUAL_EVERY_TICKS = 2;
    /** Damage pulse every 4 ticks (28 pulses). */
    public static final int DAMAGE_EVERY_TICKS = 4;
    /** Block carving every 8 ticks (gated). */
    public static final int CARVE_EVERY_TICKS = 8;

    private static final class Channel {
        final long startTick;
        final float mul;

        Channel(long startTick, float mul) {
            this.startTick = startTick;
            this.mul = mul;
        }
    }

    private static final Map<UUID, Channel> ACTIVE =
            new HashMap<>();

    public static void begin(ServerPlayer player, float mul) {
        ACTIVE.put(player.getUUID(), new Channel(
                player.level().getGameTime(), mul));
        SuitAbilities.thunderStreamTick(player, mul, 0L);
    }

    public static boolean isActive(ServerPlayer player) {
        return ACTIVE.containsKey(player.getUUID());
    }

    public static void cleanup(ServerPlayer player) {
        ACTIVE.remove(player.getUUID());
    }

    /** Per-player server tick (ModEvents). */
    public static void tick(ServerPlayer player) {
        Channel channel = ACTIVE.get(player.getUUID());
        if (channel == null) return;
        long age = player.level().getGameTime()
                - channel.startTick;
        if (age <= 0) return;
        if (age >= DURATION_TICKS || !player.isAlive()
                || !stillValid(player)) {
            ACTIVE.remove(player.getUUID());
            return;
        }
        if (age % VISUAL_EVERY_TICKS == 0) {
            SuitAbilities.thunderStreamTick(
                    player, channel.mul, age);
        }
    }

    /** Suit still worn, alive, Battle, MODEL25. */
    private static boolean stillValid(ServerPlayer player) {
        boolean[] ok = {false};
        OmniCapability.get(player).ifPresent(data -> {
            SuitDesign design = SuitLogic.wornDesign(data);
            ok[0] = data.canUseSuitAbilities()
                    && !data.isSuitDead()
                    && design != null
                    && design.migrated() == SuitDesign.MODEL25;
        });
        return ok[0];
    }

    // Pure cadence helpers, unit-tested.
    public static boolean damagePulse(long age) {
        return age % DAMAGE_EVERY_TICKS == 0;
    }

    public static boolean carvePulse(long age) {
        return age > 0 && age % CARVE_EVERY_TICKS == 0;
    }

    public static int damagePulses() {
        int n = 0;
        for (long age = 0; age < DURATION_TICKS; age++) {
            if (age % VISUAL_EVERY_TICKS == 0
                    && damagePulse(age)) n++;
        }
        return n;
    }
}
