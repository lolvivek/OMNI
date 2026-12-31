package com.omni.client;

import net.minecraftforge.client.event.ViewportEvent;


/**
 * Client-only camera juice: screen shake + FOV kick, triggered by
 * ShakePacket from the server. Both decay smoothly to zero.
 * Registered on the Forge event bus from ClientSetup.
 *
 * Dev21 flight vision (no HUD): first person, suit worn,
 * faceplate CLOSED, flying - FOV widens subtly with speed
 * (SuitPoseMath.flightFov: hover 0, cruise ~+3.5deg, boost
 * ~+6deg, brake flare narrows), plus a small surge pulse
 * when afterburner kicks in. Faceplate open = bare eyes =
 * vanilla FOV. Smoothed frame-rate independently; spyglass
 * zoom is never touched.
 */
public final class ClientFx {
    private ClientFx() {}

    private static float shakeIntensity = 0f;
    private static float fovKick = 0f;
    // Flight FOV state (smoothed value + boost surge).
    private static float flightFov = 0f;
    private static float boostSurge = 0f;
    private static boolean wasAfterburning = false;
    private static long lastFovNanos = 0L;
    private static long shakeEndMs = 0L;
    private static long shakeStartMs = 0L;

    /** Called when a ShakePacket arrives. Keeps the strongest shake. */
    public static void shake(float intensity, float kick, int durationTicks) {
        long now = System.currentTimeMillis();
        if (now > shakeEndMs || intensity >= shakeIntensity) {
            shakeIntensity = intensity;
            fovKick = kick;
            shakeStartMs = now;
            shakeEndMs = now + durationTicks * 50L;
        }
    }

    /** 1.0 at impact, easing to 0.0 at the end. */
    private static float envelope() {
        long now = System.currentTimeMillis();
        if (now >= shakeEndMs) return 0f;
        float t = (float) (now - shakeStartMs) / Math.max(1L, shakeEndMs - shakeStartMs);
        float left = 1f - t;
        return left * left;
    }

    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        float env = envelope();
        if (env <= 0f) return;
        // Smooth sine-noise shake (v2.5.0): per-frame random offsets
        // read as jitter/stutter; layered sines shake without it.
        double t = System.currentTimeMillis() / 1000.0;
        float amp = shakeIntensity * env;
        event.setYaw(event.getYaw() + (float) (Math.sin(t * 61) * 0.6
                + Math.sin(t * 97 + 1.7) * 0.4) * amp);
        event.setPitch(event.getPitch() + (float) (Math.sin(t * 73 + 0.6) * 0.6
                + Math.sin(t * 113) * 0.4) * amp);
        event.setRoll(event.getRoll() + (float) Math.sin(t * 53 + 2.1)
                * amp * 0.7f);
    }

    public static void onFov(ViewportEvent.ComputeFov event) {
        float add = fovKick * envelope() + flightFovOffset();
        if (add != 0f) {
            event.setFOV(event.getFOV() + add);
        }
    }

    /** Smoothed flight FOV offset (degrees), 0 unless FP
     *  suited flight with the faceplate closed. */
    private static float flightFovOffset() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        long now = System.nanoTime();
        float dt = lastFovNanos == 0L ? 0.016f
                : Math.min(0.1f,
                        (now - lastFovNanos) / 1.0e9f);
        lastFovNanos = now;
        float target = 0f;
        var player = mc.player;
        if (player != null
                && mc.options.getCameraType().isFirstPerson()
                && !player.isScoping()
                && SuitClientState.isWorn(player.getId())
                && SuitClientState.isFlying(player.getId())
                && !SuitClientState.isFaceplateOpen(
                        player.getId())) {
            var pose = SuitPoseClient.update(player, 0f);
            target = com.omni.power.armor.SuitPoseMath
                    .flightFov(pose.speedNorm, pose.burnW,
                            pose.brakeW);
            boolean burning = SuitClientState
                    .isAfterburning(player.getId());
            if (burning && !wasAfterburning) {
                boostSurge = 2.2f; // surge kick, decays below
            }
            wasAfterburning = burning;
        } else {
            wasAfterburning = false;
        }
        // Attack a touch faster than release: speed feels
        // responsive, slowing down settles gently.
        float tau = target > flightFov ? 0.35f : 0.55f;
        flightFov += (target - flightFov)
                * (1f - (float) Math.exp(-dt / tau));
        if (Math.abs(target - flightFov) < 0.01f) {
            flightFov = target;
        }
        boostSurge *= (float) Math.exp(-dt / 0.45f);
        if (boostSurge < 0.01f) boostSurge = 0f;
        return flightFov + boostSurge;
    }
}
