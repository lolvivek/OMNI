package com.omni.power.armor;

import com.omni.capability.OmniCapability;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Repulsor click vs hold (dev24): click = single instant
 * blast (SuitAbilities.pulse on press). Holding the cast
 * key past HOLD_START_TICKS turns it into a continuous
 * repulsion beam: pulses alternate right/left palms,
 * each draining Power, pushing the target back. Release
 * (or Power empty / invalid state) ends it and starts
 * the cooldown. Server-authoritative; client only sends
 * press/release intent.
 */
public final class RepulsorHold {
    private RepulsorHold() {}

    public static final int HOLD_START_TICKS = 5;
    public static final int PULSE_INTERVAL_TICKS = 3; // continuous until release
    public static final float PULSE_DRAIN = 6f; // 20/s
    public static final int RELEASE_COOLDOWN_TICKS = 0; // dev25 drain only

    private static final class Hold {
        final long startTick;
        int pulses;
        Hold(long startTick) { this.startTick = startTick; }
    }

    private static final Map<UUID, Hold> HOLDING = new HashMap<>();

    /** Palm sign for pulse n: alternate right/left. */
    public static double palmSign(int pulse) {
        return pulse % 2 == 0 ? 1 : -1;
    }

    public static boolean isHolding(ServerPlayer player) {
        return HOLDING.containsKey(player.getUUID());
    }

    public static void begin(ServerPlayer player) {
        HOLDING.put(player.getUUID(), new Hold(
                player.level().getGameTime()));
    }

    /** Release intent: true if a hold was resolved. */
    public static boolean release(ServerPlayer player) {
        Hold hold = HOLDING.remove(player.getUUID());
        if (hold == null) return false;
        long age = player.level().getGameTime()
                - hold.startTick;
        // dev25: no release cooldown, Power drain only.
        OmniCapability.get(player).ifPresent(data ->
                data.suitAbilityCooldownEnd.remove(
                        SuitAbility.REPULSOR.id));
        return true;
    }

    public static void cleanup(ServerPlayer player) {
        HOLDING.remove(player.getUUID());
    }

    public static void tick(ServerPlayer player) {
        Hold hold = HOLDING.get(player.getUUID());
        if (hold == null) return;
        long age = player.level().getGameTime()
                - hold.startTick;
        boolean[] valid = {false};
        OmniCapability.get(player).ifPresent(data ->
                valid[0] = player.isAlive()
                        && "archeart".equals(data.powerId)
                        && data.battleMode
                        && data.canUseSuitAbilities()
                        && !data.isSuitDead()
                        && Math.floorMod(data.selectedSlot, 5) == 0
                        && data.totalSuitPower() >= PULSE_DRAIN);
        if (!valid[0]) {
            release(player);
            return;
        }
        if (age >= HOLD_START_TICKS
                && (age - HOLD_START_TICKS)
                        % PULSE_INTERVAL_TICKS == 0) {
            SuitAbilities.continuousPulse(player,
                    palmSign(hold.pulses));
            hold.pulses++;
            // dev58: pose expired after 10t while beams
            // kept firing from idle arms. Refresh pose.
            if (hold.pulses % 3 == 0) {
                var ability = SuitAbility.REPULSOR;
                com.omni.network.ModNetwork.CHANNEL.send(
                        net.minecraftforge.network
                                .PacketDistributor
                                .TRACKING_ENTITY_AND_SELF
                                .with(() -> player),
                        new com.omni.network.SuitCastAnimPacket(
                                player.getId(),
                                ability.animCategory.ordinal(),
                                ability.ordinal(), 12));
            }
        }
    }
}
