package com.omni.client;

import com.omni.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

import java.util.HashMap;
import java.util.Map;

/**
 * Suit sounds (dev12 premium remake): 100% original
 * synthesised audio (tools/make_sounds.py - servo whirs,
 * inharmonic metal clanks, filtered-noise jets, sub
 * thumps, UI blips; no vanilla placeholders any more).
 *
 * Design rules: LOW volume, distance-culled, pitch
 * variation on every one-shot, per-sound cooldowns so
 * nothing spams, jet loops crossfade by speed/afterburner
 * instead of starting/stopping hard.
 *
 * One-shots are transition-driven from the synced suit
 * view (assembly start, fold, faceplate flip, flight
 * start/land, afterburner ignite) checked 4x/second from
 * ClientSetup, so every nearby viewer hears the same
 * suit, not just the wearer. Feature-cast sounds are
 * server-side (SuitAbilities). Low/empty
 * Power warnings are local-only. CLIENT ONLY.
 */
public final class SuitSounds {
    private SuitSounds() {}

    // ---------- jet loops ----------

    private static final class JetLoop
            extends AbstractTickableSoundInstance {
        private final AbstractClientPlayer player;
        private final boolean afterburner;
        private float smoothVolume = 0.001f;

        JetLoop(AbstractClientPlayer player, boolean afterburner) {
            super(afterburner
                            ? ModSounds.SUIT_AFTERBURNER_LOOP.get()
                            : ModSounds.SUIT_FLIGHT_LOOP.get(),
                    SoundSource.PLAYERS, RandomSource.create());
            this.player = player;
            this.afterburner = afterburner;
            this.looping = true;
            this.delay = 0;
            this.volume = 0.001f;
            this.attenuation = SoundInstance.Attenuation.LINEAR;
        }

        void kill() { stop(); }

        @Override
        public void tick() {
            if (player.isRemoved()
                    || !SuitClientState.isFlying(player.getId())) {
                stop();
                return;
            }
            this.x = player.getX();
            this.y = player.getY() + 0.6;
            this.z = player.getZ();
            double speed = player.getDeltaMovement().length();
            boolean burning =
                    SuitClientState.isAfterburning(player.getId());
            // Crossfade: base loop ducks under the
            // afterburner loop, both capped low.
            float target;
            if (afterburner) {
                target = burning ? 0.65f : 0.0f; // dev24 louder deep roar, release stops
                this.pitch = (float) Math.min(1.25,
                        0.95 + speed * 0.22);
            } else {
                target = (float) Math.min(0.36,
                        0.17 + speed * 0.22);
                if (burning) target *= 0.45f;
                this.pitch = (float) Math.min(1.30,
                        0.88 + speed * 0.34);
            }
            // Smooth towards target: no zipper steps when
            // speed/afterburner changes between checks.
            smoothVolume += (target - smoothVolume) * 0.18f;
            this.volume = Math.max(0.001f, smoothVolume);
        }
    }

    private static final Map<Integer, JetLoop> JETS = new HashMap<>();
    private static final Map<Integer, JetLoop> BURNERS = new HashMap<>();


    private static void updateLoop(Minecraft mc,
            Map<Integer, JetLoop> loops,
            AbstractClientPlayer player, boolean afterburner,
            boolean active) {
        int id = player.getId();
        JetLoop loop = loops.get(id);
        if (active) {
            if (loop == null || loop.isStopped()) {
                loop = new JetLoop(player, afterburner);
                loops.put(id, loop);
                mc.getSoundManager().play(loop);
            }
        } else if (loop != null) {
            loop.kill();
            loops.remove(id);
        }
    }

    // ---------- transition tracking ----------

    private static final class Prev {
        boolean seen;
        boolean worn;
        boolean flying;
        boolean afterburning;
        boolean faceplateOpen;
        long assemblyStart = Long.MIN_VALUE;
        long foldStart = Long.MIN_VALUE;
    }

    private static final Map<Integer, Prev> PREV = new HashMap<>();
    /** Cooldowns: "entityId:sound" -> last client tick. */
    private static final Map<String, Long> LAST_PLAYED = new HashMap<>();

    private static boolean cooledDown(int entityId, String key,
                                      long now, int ticks) {
        String k = entityId + ":" + key;
        Long last = LAST_PLAYED.get(k);
        if (last != null && now - last < ticks) return false;
        LAST_PLAYED.put(k, now);
        return true;
    }

    /** Positional one-shot, culled + pitch-varied. */
    private static void play(AbstractClientPlayer player,
                             SoundEvent sound, float volume,
                             float pitch, double cullBlocks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (player.distanceToSqr(mc.player)
                > cullBlocks * cullBlocks) return;
        float varied = pitch * (0.96f
                + mc.level.random.nextFloat() * 0.08f);
        mc.level.playLocalSound(player.getX(), player.getY() + 1,
                player.getZ(), sound, SoundSource.PLAYERS,
                volume, varied, false);
    }

    /** Servo whir on cast / suit move (quiet, culled). */
    public static void servo(int entityId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (!(mc.level.getEntity(entityId)
                instanceof AbstractClientPlayer player)) return;
        long now = mc.level.getGameTime();
        if (!cooledDown(entityId, "servo", now, 8)) return;
        play(player, ModSounds.SUIT_SERVO.get(), 0.20f, 1.0f, 24);
    }

    // ---------- Workshop UI blips (local, low) ----------

    public static void uiClick() {
        ui(ModSounds.SUIT_UI_CLICK.get(), 0.35f);
    }

    public static void uiSelect() {
        ui(ModSounds.SUIT_UI_SELECT.get(), 0.35f);
    }

    public static void uiError() {
        ui(ModSounds.SUIT_UI_ERROR.get(), 0.40f);
    }

    private static void ui(SoundEvent sound, float volume) {
        Minecraft mc = Minecraft.getInstance();
        float pitch = mc.level != null
                ? 0.97f + mc.level.random.nextFloat() * 0.06f
                : 1.0f;
        mc.getSoundManager().play(
                SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    // ---------- local Power warnings ----------

    private static long lastWarningTick = -1000;
    private static boolean wasPowerEmpty;

    private static void localWarnings(Minecraft mc, long now) {
        if (!ClientData.DATA.canUseSuitAbilities()) {
            wasPowerEmpty = false;
            return;
        }
        float power = ClientData.DATA.totalSuitPower();
        boolean empty = power <= 0f;
        if (empty && !wasPowerEmpty) {
            // The moment it dies: full power-down sweep.
            mc.player.playSound(
                    ModSounds.SUIT_POWER_EMPTY.get(), 0.55f, 1.0f);
            lastWarningTick = now;
        } else if (empty && now - lastWarningTick >= 100) {
            // Dead suit reminder, gentle, every 5s.
            mc.player.playSound(
                    ModSounds.SUIT_WARNING.get(), 0.22f, 0.8f);
            lastWarningTick = now;
        } else if (com.omni.power.armor.SuitDesign
                        .isLowPower(power)
                && now - lastWarningTick >= 60) {
            // Low Power (<=10 dust, same rule as HUD dev33):
            // double-beep every 3s.
            mc.player.playSound(
                    ModSounds.SUIT_WARNING.get(), 0.32f, 1.0f);
            lastWarningTick = now;
        }
        wasPowerEmpty = empty;
    }

    /**
     * Hydraulic step hook: ONE foot plant (dev12 gait).
     * Called by SuitPoseClient exactly on the stride-phase
     * plant crossing, same frame as the torso plant dip +
     * foot dust - replaces the old 4x/second limb-swing
     * poll, which was up to 250ms late and phase-misaligned
     * (floor(swing/pi) is not a leg extreme). sprintW
     * 0 walk .. 1 sprint: louder + lower at sprint.
     */
    public static void step(AbstractClientPlayer player,
                            float sprintW) {
        float w = Math.max(0f, Math.min(1f, sprintW));
        play(player, ModSounds.SUIT_STEP.get(),
                0.34f + 0.14f * w, 1.02f - 0.12f * w, 24);
    }

    /** 4x/second: transitions + jet loops. Footsteps are
     *  plant-synced via step() above, not polled here. */
    public static void clientTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        long now = mc.level.getGameTime();
        localWarnings(mc, now);
        for (AbstractClientPlayer player : mc.level.players()) {
            int id = player.getId();
            var view = SuitClientState.view(id);
            boolean worn = view != null && view.worn;
            boolean flying = SuitClientState.isFlying(id);
            boolean burning = SuitClientState.isAfterburning(id);

            // --- transition one-shots ---
            Prev prev = PREV.computeIfAbsent(id, k -> new Prev());
            if (prev.seen && view != null) {
                // Assembly: new start stamp, still young
                // (a late viewer mid-clip hears no restart).
                if (worn && view.assemblyStartTick >= 0
                        && view.assemblyStartTick
                                != prev.assemblyStart
                        && now - view.assemblyStartTick <= 12
                        && cooledDown(id, "assembly", now, 30)) {
                    play(player, ModSounds.SUIT_ASSEMBLY.get(),
                            0.55f, 1.0f, 28);
                }
                if (!worn && view.foldStartTick >= 0
                        && view.foldStartTick != prev.foldStart
                        && now - view.foldStartTick <= 12
                        && cooledDown(id, "fold", now, 30)) {
                    play(player, ModSounds.SUIT_FOLD.get(),
                            0.45f, 1.0f, 24);
                }
                if (worn && prev.worn
                        && view.faceplateOpen
                                != prev.faceplateOpen
                        && cooledDown(id, "faceplate", now, 10)) {
                    play(player, view.faceplateOpen
                                    ? ModSounds
                                            .SUIT_FACEPLATE_OPEN.get()
                                    : ModSounds
                                            .SUIT_FACEPLATE_CLOSE.get(),
                            0.42f, 1.0f, 18);
                }
                if (flying && !prev.flying
                        && cooledDown(id, "flight", now, 16)) {
                    play(player, ModSounds.SUIT_FLIGHT_START.get(),
                            0.50f, 1.0f, 28);
                }
                if (!flying && prev.flying && worn
                        && cooledDown(id, "land", now, 16)) {
                    if (player.onGround()) {
                        play(player, ModSounds.SUIT_LAND.get(),
                                0.55f, 1.0f, 26);
                    } else {
                        // Cut out mid-air (Power empty / toggle):
                        // servo wind-down, not a fake landing.
                        play(player, ModSounds.SUIT_SERVO.get(),
                                0.30f, 0.72f, 24);
                    }
                }
                if (burning && !prev.afterburning && flying
                        && cooledDown(id, "burner", now, 20)) {
                    play(player,
                            ModSounds.SUIT_AFTERBURNER_START.get(),
                            0.70f, 0.9f, 34);
                }
            }
            prev.seen = true;
            prev.worn = worn;
            prev.flying = flying;
            prev.afterburning = burning;
            if (view != null) {
                prev.faceplateOpen = view.faceplateOpen;
                prev.assemblyStart = view.assemblyStartTick;
                prev.foldStart = view.foldStartTick;
            }

            // --- jet loops ---
            boolean near = player.distanceToSqr(mc.player)
                    < 36 * 36;
            updateLoop(mc, JETS, player, false, worn && flying && near);
            updateLoop(mc, BURNERS, player, true,
                    worn && flying && near);

        }
    }
}
