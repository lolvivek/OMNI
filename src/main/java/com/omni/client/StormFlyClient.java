package com.omni.client;

import com.omni.power.StormFlyMath;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Map;

/**
 * Client STORM FLY view state (dev12): who is storm
 * flying, surge/brake, and the pose blend/bank smoothing.
 * Fed only by StormFlySyncPacket (server-authoritative);
 * views expire on their own timer if an end packet is
 * ever missed, so a pose can never stick forever.
 * CastLayer draws the pose; ClientSetup reads the local
 * player's state for held-key input + the HUD timer.
 * CLIENT ONLY.
 */
public final class StormFlyClient {
    private StormFlyClient() {}

    private static final class View {
        boolean flying;
        boolean surging;
        boolean braking;
        long startTick = -1;
        long endTick = -1;    // fade-out start, -1 = flying
        long expiryTick = -1; // server duration end (client clock)
        double bank;
        float prevYaw;
        boolean yawSeeded;
    }

    private static final Map<Integer, View> VIEWS = new HashMap<>();
    /** Pose blend ramps (ticks): launch settle-in, landing
     *  settle-out - never a one-frame snap. */
    private static final float BLEND_IN_TICKS = 6f;
    private static final float BLEND_OUT_TICKS = 8f;

    public record Posed(StormFlyMath.Pose pose, float blend) {}

    /** Called from StormFlySyncPacket on the client thread. */
    public static void update(int entityId, boolean flying,
                              boolean surging, boolean braking,
                              int remainingTicks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        View view = VIEWS.computeIfAbsent(entityId, id -> new View());
        if (flying) {
            if (!view.flying || view.endTick >= 0
                    || now >= view.expiryTick) {
                view.startTick = now;
                view.bank = 0;
                view.yawSeeded = false;
            }
            view.flying = true;
            view.endTick = -1;
            view.expiryTick = now + Math.max(0, remainingTicks);
        } else if (view.flying) {
            view.flying = false;
            view.endTick = now;
        }
        view.surging = surging && flying;
        view.braking = braking && flying;
    }

    private static long now() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? -1 : mc.level.getGameTime();
    }

    /** Authoritative storm flight for this entity (local
     *  input gate + HUD); expiry counts as landed. */
    public static boolean isFlying(int entityId) {
        View view = VIEWS.get(entityId);
        return view != null && view.flying && now() < view.expiryTick;
    }

    public static boolean isSurging(int entityId) {
        View view = VIEWS.get(entityId);
        return view != null && view.surging && isFlying(entityId);
    }

    /** Whole seconds of flight left (HUD timer), 0 = none. */
    public static int remainingSeconds(int entityId) {
        View view = VIEWS.get(entityId);
        if (view == null || !isFlying(entityId)) return 0;
        long left = view.expiryTick - now();
        return (int) Math.max(0, (left + 19) / 20);
    }

    /** Pose blend 0..1 (in/out ramps + expiry fade). */
    public static float blend(int entityId, float partialTick) {
        View view = VIEWS.get(entityId);
        if (view == null || view.startTick < 0) return 0f;
        float now = now() + partialTick;
        float in = Math.min(1f,
                (now - view.startTick) / BLEND_IN_TICKS);
        long fadeStart = view.endTick >= 0 ? view.endTick
                : view.expiryTick;
        float out = now <= fadeStart ? 1f
                : Math.max(0f, 1f - (now - fadeStart)
                        / BLEND_OUT_TICKS);
        float blend = Math.max(0f, Math.min(in, out));
        if (blend <= 0f && !view.flying) VIEWS.remove(entityId);
        return blend;
    }

    /**
     * Current storm pose for a player, or null. Bank is
     * smoothed here (lateral velocity + yaw rate); the
     * shape itself is pure StormFlyMath.pose. Called once
     * per render from CastLayer.
     */
    public static Posed poseFor(Player player, float partialTick) {
        float blend = blend(player.getId(), partialTick);
        if (blend <= 0.01f) return null;
        View view = VIEWS.get(player.getId());
        if (view == null) return null;
        var vel = player.getDeltaMovement();
        double horiz = Math.sqrt(vel.x * vel.x + vel.z * vel.z);
        double yawRad = Math.toRadians(player.getYRot());
        // Right-hand vector in xz (yaw 0 = facing +z,
        // right = -x): lateral velocity + = strafing right.
        double lateral = vel.x * -Math.cos(yawRad)
                + vel.z * -Math.sin(yawRad);
        float yawRate = 0f;
        if (view.yawSeeded) {
            yawRate = wrapDegrees(player.getYRot() - view.prevYaw);
            yawRate = Math.max(-12f, Math.min(12f, yawRate));
        }
        view.prevYaw = player.getYRot();
        view.yawSeeded = true;
        double target = StormFlyMath.bankTarget(lateral, yawRate);
        view.bank += (target - view.bank) * 0.15;
        long age = Math.max(0, now() - view.startTick);
        return new Posed(StormFlyMath.pose(horiz, vel.y,
                view.surging, view.braking, view.bank, age), blend);
    }

    private static float wrapDegrees(float deg) {
        while (deg > 180f) deg -= 360f;
        while (deg < -180f) deg += 360f;
        return deg;
    }
}
