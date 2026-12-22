package com.omni.client;

import net.minecraftforge.client.event.ViewportEvent;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Client-only camera juice: screen shake + FOV kick, triggered by
 * ShakePacket from the server. Both decay smoothly to zero.
 * Registered on the Forge event bus from ClientSetup.
 */
public final class ClientFx {
    private ClientFx() {}

    private static float shakeIntensity = 0f;
    private static float fovKick = 0f;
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
        ThreadLocalRandom r = ThreadLocalRandom.current();
        float amp = shakeIntensity * env;
        event.setYaw(event.getYaw() + (r.nextFloat() * 2f - 1f) * amp);
        event.setPitch(event.getPitch() + (r.nextFloat() * 2f - 1f) * amp);
        event.setRoll(event.getRoll() + (r.nextFloat() * 2f - 1f) * amp * 0.7f);
    }

    public static void onFov(ViewportEvent.ComputeFov event) {
        float env = envelope();
        if (env <= 0f) return;
        event.setFOV(event.getFOV() + fovKick * env);
    }
}
