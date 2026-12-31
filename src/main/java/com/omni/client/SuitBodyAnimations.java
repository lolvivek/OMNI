package com.omni.client;

import com.omni.OmniMod;
import com.omni.power.armor.SuitAnimState;
import com.omni.power.armor.SuitDesign;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/**
 * Suit BODY animations via playerAnimator (dev17, owner ask).
 * PAL (the maintained successor) has no Forge 1.20.1 build,
 * so KosmX playerAnimator 1.0.2-rc1+1.20 is the dependency
 * that fits this loader/version; usage stays behind this one
 * wrapper so a future PAL port is a swap, not a rewrite.
 *
 * Division of labour: playerAnimator moves the vanilla player
 * joints (walk/run/hover/fast-flight/takeoff/landing/slam),
 * GeckoLib keeps the 3D plates + faceplate that hang from
 * those joints, and SuitPoseClient keeps the whole-body root
 * transform (fast flight = body horizontal) + cast poses.
 * IDLE plays no clip at all = pure Minecraft stance.
 *
 * State is derived client-side from observable movement for
 * every suited player, so multiplayer needs no new packet.
 * CLIENT ONLY.
 */
public final class SuitBodyAnimations {
    private SuitBodyAnimations() {}

    private static final ResourceLocation LAYER_ID =
            new ResourceLocation(OmniMod.MODID, "suit_body");
    /** Above emote-style layers, below nothing we own: suit
     *  locomotion is gameplay, it must win over idle emotes. */
    private static final int LAYER_PRIORITY = 1200;

    private static final class Track {
        SuitAnimState.State state = SuitAnimState.State.IDLE;
        boolean wasFlying;
        boolean wasOnGround = true;
        int takeoffTick = -1000;
        int landingTick = -1000;
        int flightEndTick = -1000;
        int stateSinceTick = -1000;
        int fadeStartTick = -1000;
        int fadeTicks = 1;
        float fadeFromWeight;
        double landingFall;
        double prevVelY;
    }

    private static final Map<Integer, Track> TRACKS =
            new HashMap<>();
    private static boolean registered;

    public static void register() {
        if (registered) return;
        registered = true;
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY
                .registerFactory(LAYER_ID, LAYER_PRIORITY,
                        player -> new ModifierLayer<>());
    }

    /** True while a body clip owns the joints: the procedural
     *  stance/flight-relative pose must not fight it. */
    public static boolean ownsJoints(int entityId) {
        return clipWeight(entityId, 0f) > 0.01f;
    }

    /**
     * Crossfade weight of the body clip this frame, 0..1.
     * Tracked here (not guessed from the state enum) so
     * SuitPoseClient can blend procedural joints OUT as a
     * clip fades IN and back IN as it fades to idle. The
     * old boolean flipped ownership on the same tick the
     * fade started: procedural pose vanished/appeared at
     * full strength under a half-faded clip = snap.
     */
    public static float clipWeight(int entityId,
            float partialTick) {
        Track t = TRACKS.get(entityId);
        if (t == null) return 0f;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return 0f;
        float age = (mc.level.getGameTime()
                - t.fadeStartTick) + partialTick;
        float u = Math.max(0f, Math.min(1f,
                age / Math.max(1, t.fadeTicks)));
        float eased = u * u * (3f - 2f * u);
        float target = t.state == SuitAnimState.State.IDLE
                ? 0f : 1f;
        return t.fadeFromWeight
                + (target - t.fadeFromWeight) * eased;
    }

    public static SuitAnimState.State stateOf(int entityId) {
        Track t = TRACKS.get(entityId);
        return t == null ? SuitAnimState.State.IDLE : t.state;
    }

    /** Client tick: classify every suited player, blend on
     *  state change, jet streams live in JetStreamRenderer. */
    public static void clientTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            TRACKS.clear();
            return;
        }
        int now = (int) mc.level.getGameTime();
        for (AbstractClientPlayer player : mc.level.players()) {
            tickPlayer(mc, player, now);
        }
        // dev19: was an O(n^2) stream scan every tick.
        if (TRACKS.size() > mc.level.players().size()) {
            var live = new java.util.HashSet<Integer>();
            for (AbstractClientPlayer p : mc.level.players()) {
                live.add(p.getId());
            }
            TRACKS.keySet().retainAll(live);
        }
    }

    private static void tickPlayer(Minecraft mc,
            AbstractClientPlayer player, int now) {
        Track t = TRACKS.computeIfAbsent(player.getId(),
                id -> new Track());
        boolean worn = SuitClientState.isWorn(player.getId());
        boolean flying = worn
                && SuitClientState.isFlying(player.getId());
        boolean onGround = player.onGround();
        Vec3 vel = player.getDeltaMovement();
        double horiz = Math.sqrt(vel.x * vel.x + vel.z * vel.z);
        boolean afterburning = flying
                && SuitClientState.isAfterburning(player.getId());
        boolean braking = flying
                && SuitClientState.isBraking(player.getId());
        // Local player velocity is input-driven and reliable;
        // remote players interpolate, so fall back to position
        // delta when delta movement reads near-zero in flight.
        if (player != mc.player && horiz < 0.01) {
            double dx = player.getX() - player.xo;
            double dz = player.getZ() - player.zo;
            horiz = Math.sqrt(dx * dx + dz * dz);
        }

        if (flying && !t.wasFlying) t.takeoffTick = now;
        if (!flying && t.wasFlying) t.flightEndTick = now;
        // Landing edge, robust to packet/tick ordering:
        // flight may end the tick before touchdown, on the
        // touchdown tick, or while already skimming ground.
        // Any of those within 2s of flight ending counts,
        // once per flight (landingTick consumed by age).
        boolean touchdown = onGround && !t.wasOnGround;
        boolean flightEndedOnGround = !flying && t.wasFlying
                && onGround;
        if ((touchdown || flightEndedOnGround)
                && (t.wasFlying
                        || now - t.flightEndTick <= 40)
                && (flightEndedOnGround
                        || now - t.landingTick > 30)) {
            t.landingTick = now;
            t.landingFall = Math.min(t.prevVelY, vel.y);
        }
        if (!worn) {
            t.takeoffTick = -1000;
            t.landingTick = -1000;
            t.flightEndTick = -1000;
        }

        SuitAnimState.State next = SuitAnimState.classify(
                t.state, worn, flying, onGround, horiz,
                player.isSprinting(), afterburning, braking,
                flying ? now - t.takeoffTick : -1,
                now - t.landingTick < 100
                        ? now - t.landingTick : -1,
                t.landingFall,
                SuitClientState.assemblyAgeTicks(player.getId()));
        // Dwell: threshold chatter may not restart a clip
        // fade every few ticks. Brake/landing entry and
        // leaving flight are never delayed.
        if (next != t.state
                && !SuitAnimState.dwellSatisfied(t.state, next,
                        now - t.stateSinceTick)) {
            next = t.state;
        }
        if (next != t.state) {
            t.fadeFromWeight = clipWeight(player.getId(), 0f);
            t.fadeStartTick = now;
            t.fadeTicks = SuitAnimState.fadeTicks(next);
            t.stateSinceTick = now;
            play(player, next);
            t.state = next;
            // dev24 three-point landing: dust ring + ground
            // motes at touchdown (client-only, capped, no flash).
            if ((next == SuitAnimState.State.LANDING
                    || next == SuitAnimState.State.SLAM)
                    && mc.level != null) {
                boolean slam = next == SuitAnimState.State.SLAM;
                int n = slam ? 26 : 14;
                for (int i = 0; i < n; i++) {
                    double a = i * Math.PI * 2 / n;
                    double r = slam ? 0.9 : 0.6;
                    mc.level.addParticle(
                            new com.omni.particle.OmniParticleOptions(
                                    com.omni.registry.ModParticles.SMOKE.get(),
                                    0xD8D8DE, 0x6A6A72, 0.28f, 22,
                                    com.omni.particle.OmniParticleOptions.G_RISE,
                                    0.003f, 0.94f, 0.1f, 0.45f, 0, 0, 0),
                            player.getX() + Math.cos(a) * r,
                            player.getY() + 0.12,
                            player.getZ() + Math.sin(a) * r,
                            Math.cos(a) * (slam ? 0.16 : 0.09), 0.03,
                            Math.sin(a) * (slam ? 0.16 : 0.09));
                }
            }
        }
        t.wasFlying = flying;
        t.wasOnGround = onGround;
        t.prevVelY = vel.y;

    }

    @SuppressWarnings("unchecked")
    private static void play(AbstractClientPlayer player,
            SuitAnimState.State state) {
        Object data = PlayerAnimationAccess
                .getPlayerAssociatedData(player).get(LAYER_ID);
        if (!(data instanceof ModifierLayer)) return;
        ModifierLayer<IAnimation> layer =
                (ModifierLayer<IAnimation>) data;
        String clip = SuitAnimState.clipName(state);
        if (clip == null) {
            // Fade back to pure Minecraft stance.
            layer.replaceAnimationWithFade(
                    AbstractFadeModifier.standardFadeIn(
                            SuitAnimState.fadeTicks(state),
                            Ease.INOUTSINE),
                    null);
            return;
        }
        var anim = PlayerAnimationRegistry.getAnimationOptional(
                new ResourceLocation(OmniMod.MODID, clip));
        if (anim.isEmpty()) return; // resource reload race
        layer.replaceAnimationWithFade(
                AbstractFadeModifier.standardFadeIn(
                        SuitAnimState.fadeTicks(state),
                        Ease.INOUTSINE),
                new KeyframeAnimationPlayer(anim.get()));
    }

}
