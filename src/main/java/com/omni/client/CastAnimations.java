package com.omni.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.omni.power.CastPose;
import com.omni.power.CastType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;

import java.util.HashMap;
import java.util.Map;

/**
 * Client-side casting animations (v1.6.0). CLIENT ONLY.
 *
 * How it works: the server sends CastAnimPacket when an ability
 * fires. We remember (entityId -> type + start tick). While the
 * animation is active:
 *
 *  - RenderPlayerEvent.Pre hides the vanilla arm(s) that are about
 *    to be posed (the model would otherwise draw them hanging /
 *    swinging, because vanilla setupAnim runs after this event and
 *    overwrites arm rotations).
 *  - CastLayer (a render layer inserted FIRST, before armor and
 *    held-item layers) re-draws those arms with the casting pose
 *    from CastPose, blended over the vanilla rotation. Because it
 *    runs first and writes the pose into the model, the armor and
 *    held-item layers that run after it follow the raised arms.
 *  - RenderHandEvent lifts the first-person main hand so you see
 *    your own cast from inside too.
 *
 * Works for your own character (third person) and for other players
 * you can see. Skipped while swimming / flying / sleeping / riding /
 * using an item (bow, food...) so vanilla poses are never broken.
 */
public final class CastAnimations {

    private record State(CastType type, long startTick, String label,
                         int holdTicks) {}

    private static final Map<Integer, State> ACTIVE = new HashMap<>();
    /** Last game tick charge particles spawned per caster
     *  (hard cap: one small batch per tick, never per frame). */
    private static final Map<Integer, Long> LAST_PARTICLE_TICK =
            new HashMap<>();
    /** Cast start tick whose peak motes already fired. */
    private static final Map<Integer, Long> PEAK_FIRED =
            new HashMap<>();
    /** Indefinite holds (Wood Whip) still expire client-side
     *  if the release packet never arrives. */
    private static final int HOLD_CAP_TICKS = 220;

    private CastAnimations() {}

    /** Called from CastAnimPacket on the client thread. */
    public static void start(int entityId, CastType type) {
        start(entityId, type, "");
    }

    public static void start(int entityId, CastType type, String label) {
        start(entityId, type, label, 0);
    }

    public static void start(int entityId, CastType type, String label,
                             int holdTicks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        // Per-move clip (AnimClips): same pose family, own
        // amplitude/twist/crouch/lean/charge colour per move.
        // A new packet replaces any hold in progress - that
        // is how server hold-ends (whip release/throw) land.
        ACTIVE.put(entityId, new State(type,
                mc.level.getGameTime(), label == null ? "" : label,
                holdTicks));
        // Punch: also trigger the vanilla swing on the caster's
        // client - guaranteed first-person fist motion.
        if ((type == CastType.PUNCH || type == CastType.POINT
                || type == CastType.SLAM) && mc.player != null
                && mc.player.getId() == entityId) {
            mc.player.swing(InteractionHand.MAIN_HAND);
        }
    }

    /** Active cast type for a player, or null (WardenLayer punch). */
    public static CastType activeType(Player player, float partialTick) {
        State state = ACTIVE.get(player.getId());
        if (state == null) return null;
        return poseFor(player, partialTick) != null ? state.type() : null;
    }

    /** Current pose for a player, or null if not casting / finished. */
    public static CastPose.Pose poseFor(Player player, float partialTick) {
        State state = ACTIVE.get(player.getId());
        if (state == null) return null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        float age = (mc.level.getGameTime() - state.startTick()) + partialTick;
        if (age < 0f) return null;
        // Hold/channel mapping (dev12): freeze on the clip's
        // locked tension frame while the server hold lasts,
        // then resume the recover tail from that frame.
        float holdFrame = CastPose.holdFrame(state.type());
        int hold = state.holdTicks() < 0 ? HOLD_CAP_TICKS
                : state.holdTicks();
        float total = state.type().durationTicks + hold;
        if (age >= total) {
            ACTIVE.remove(player.getId());
            return null;
        }
        boolean holding = hold > 0 && age > holdFrame
                && age <= holdFrame + hold;
        float effAge = age <= holdFrame || hold == 0 ? age
                : holding ? holdFrame
                : holdFrame + (age - holdFrame - hold);
        if (!canPose(player)) return null;
        var base = com.omni.power.AnimClips
                .forMove(state.label(), state.type());
        // Packet type is authoritative for THIS moment
        // (hold vs throw vs catch of the same move); the
        // per-move clip supplies amp/twist/crouch/lean/
        // colour. Pre-dev12 the clip type silently won, so
        // e.g. Boulder Throw's PUNCH packet played PULL.
        var clip = base.type() == state.type() ? base
                : new com.omni.power.AnimClips.Clip(base.move(),
                        state.type(), base.amp(), base.twist(),
                        base.crouch(), base.lean(), base.color());
        chargeParticles(player, clip, effAge);
        peakMotes(player, clip, state, effAge);
        CastPose.Pose pose = CastPose.fullBody(clip, effAge);
        if (holding) {
            // Breathing/tension tremble on the locked frame:
            // smooth in age, capped, never jitter.
            float tremble = 0.018f * (float) Math.sin(age * 1.9f)
                    + 0.010f * (float) Math.sin(age * 4.7f);
            pose = new CastPose.Pose(
                    pose.rightX() + tremble, pose.rightZ(),
                    pose.leftX() + tremble, pose.leftZ(),
                    pose.leftArmUsed(), pose.blend(),
                    pose.bodyX(), pose.bodyY(),
                    pose.headX(), pose.headY(),
                    pose.rightLegX(), pose.rightLegZ(),
                    pose.leftLegX(), pose.leftLegZ(),
                    pose.crouch());
        }
        return pose;
    }

    /**
     * Growing charge glow (dev12): while a gather clip
     * charges, motes spiral into the hands in the move's
     * own colour, count+size growing with charge. Capped:
     * max 3/tick/caster, skipped past 48 blocks. Client
     * only, purely visual - server Fx stays authoritative
     * for the effect itself.
     */
    private static void chargeParticles(Player player,
            com.omni.power.AnimClips.Clip clip, float effAge) {
        float charge = CastPose.chargeAmount(clip.type(), effAge);
        if (charge <= 0.05f) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        long now = mc.level.getGameTime();
        Long last = LAST_PARTICLE_TICK.get(player.getId());
        if (last != null && last == now) return;
        if (player.distanceToSqr(mc.player) > 48.0 * 48.0) return;
        LAST_PARTICLE_TICK.put(player.getId(), now);
        int count = 2 + (int) (charge * 3f);
        float r = ((clip.color() >> 16) & 0xFF) / 255f;
        float g = ((clip.color() >> 8) & 0xFF) / 255f;
        float b = (clip.color() & 0xFF) / 255f;
        // Near-camera cap (dev14 QA): FP charge motes spawn
        // ~0.55 blocks from the eye; uncapped vanilla dust
        // scale reads as giant pixel blocks filling the view.
        var camPos = mc.gameRenderer.getMainCamera().getPosition();
        double camDist = Math.sqrt(player.distanceToSqr(
                camPos.x, camPos.y, camPos.z));
        float dustScale = com.omni.particle.OmniParticleOptions
                .nearCameraCap(1.0f + charge * 1.1f, camDist);
        var dust = new com.omni.particle.OmniParticleOptions(
                com.omni.registry.ModParticles.GLOW.get(),
                clip.color(), clip.color(), 0.10f + dustScale * 0.08f, 18,
                com.omni.particle.OmniParticleOptions.G_NONE, 0f, 0.92f,
                0f, 0.95f, 0, 0, 0);
        var look = player.getLookAngle();
        double cx = player.getX() + look.x * 0.55;
        double cy = player.getY() + 1.35;
        double cz = player.getZ() + look.z * 0.55;
        for (int i = 0; i < count; i++) {
            double ang = now * 0.9 + i * 2.1 + player.getId();
            double rad = 0.85 - charge * 0.45;
            double px = cx + Math.cos(ang) * rad;
            double pz = cz + Math.sin(ang) * rad;
            double py = cy + Math.sin(now * 0.7 + i * 1.7) * 0.35;
            mc.level.addParticle(dust, px, py, pz,
                    (cx - px) * 0.12, (cy - py) * 0.12,
                    (cz - pz) * 0.12);
        }
    }

    /**
     * Peak motes (dev14): EVERY move bursts a small capped
     * spray of its own colour at the hands on the action
     * peak tick, so click moves (no charge gather) still
     * read at the caster in third person and daylight -
     * before, only gather clips had caster-side particles
     * and click casts looked like nothing happened until
     * the effect landed elsewhere. Once per cast, 8 motes,
     * distance-culled, no flash (spread only).
     */
    private static void peakMotes(Player player,
            com.omni.power.AnimClips.Clip clip, State state,
            float effAge) {
        float peak = CastPose.peakTick(clip.type());
        if (effAge < peak) return;
        Long fired = PEAK_FIRED.get(player.getId());
        if (fired != null && fired == state.startTick()) return;
        PEAK_FIRED.put(player.getId(), state.startTick());
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (player.distanceToSqr(mc.player) > 48.0 * 48.0) return;
        float r = ((clip.color() >> 16) & 0xFF) / 255f;
        float g = ((clip.color() >> 8) & 0xFF) / 255f;
        float b = (clip.color() & 0xFF) / 255f;
        // Near-camera cap (dev14 QA): peak motes spawn at
        // the hands ~0.65 blocks ahead - in first person the
        // old fixed 1.5 dust scale was giant yellow pixel
        // blocks across the screen. Cap by camera distance
        // (third person at ~4 blocks is effectively uncapped).
        var camPos = mc.gameRenderer.getMainCamera().getPosition();
        double camDist = Math.sqrt(player.distanceToSqr(
                camPos.x, camPos.y, camPos.z));
        float dustScale = com.omni.particle.OmniParticleOptions
                .nearCameraCap(1.5f, camDist);
        var dust = new com.omni.particle.OmniParticleOptions(
                com.omni.registry.ModParticles.GLOW.get(),
                clip.color(), clip.color(), 0.10f + dustScale * 0.08f, 16,
                com.omni.particle.OmniParticleOptions.G_NONE, 0f, 0.92f,
                0f, 0.95f, 0, 0, 0);
        var look = player.getLookAngle();
        double cx = player.getX() + look.x * 0.65;
        double cy = player.getY() + 1.35;
        double cz = player.getZ() + look.z * 0.65;
        for (int i = 0; i < 8; i++) {
            double ang = i * Math.PI / 4.0 + player.getId();
            mc.level.addParticle(dust,
                    cx + Math.cos(ang) * 0.22, cy
                            + Math.sin(ang * 2.0) * 0.16,
                    cz + Math.sin(ang) * 0.22,
                    Math.cos(ang) * 0.05, 0.03,
                    Math.sin(ang) * 0.05);
        }
    }

    /** Don't fight vanilla poses that own the arms/body. */
    private static boolean canPose(Player player) {
        return !player.isInvisible()
                && !player.isFallFlying()
                && !player.isSwimming()
                && !player.isSleeping()
                && !player.isPassenger()
                && !player.isUsingItem()
                && (player.getPose() == Pose.STANDING
                    || player.getPose() == Pose.CROUCHING);
    }

    /** Cast pose actively blending for this player?
     *  ClientSetup.suitRenderPre asks so it does not re-show
     *  assembling body parts in the main pass (CastLayer
     *  redraws the still-visible ones posed instead). */
    public static boolean isPosing(Player player,
                                   float partialTick) {
        CastPose.Pose pose = poseFor(player, partialTick);
        return pose != null && pose.blend() > 0.01f;
    }

    /**
     * Hide the vanilla arm(s) we are about to pose. Runs before
     * vanilla setupAnim; visibility flags are not reset by it
     * (setModelProperties already ran), and Post restores them.
     * Suited + assembling/folding: this still hides everything
     * in the main pass, and CastLayer redraws only the parts
     * whose plate has not locked / has already left
     * (SuitClientState.bodyPartVisible) - posed, never a gap.
     */
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        Player player = event.getEntity();
        CastPose.Pose pose = poseFor(player, event.getPartialTick());
        boolean casting = pose != null && pose.blend() > 0.01f;
        // Storm Fly held pose redraws in CastLayer the
        // same way (suited players use the suit hide path
        // and never storm-fly - server gate).
        boolean storm = !SuitClientState.isWorn(player.getId())
                && StormFlyClient.blend(player.getId(),
                        event.getPartialTick()) > 0.01f;
        if (!casting && !storm) return;
        // Full-body: hide whole vanilla model; CastLayer
        // redraws it posed (armor/item layers follow).
        PlayerModel<?> model = event.getRenderer().getModel();
        model.head.visible = model.hat.visible = false;
        model.body.visible = model.jacket.visible = false;
        model.rightArm.visible = model.rightSleeve.visible = false;
        model.leftArm.visible = model.leftSleeve.visible = false;
        model.rightLeg.visible = model.rightPants.visible = false;
        model.leftLeg.visible = model.leftPants.visible = false;
    }

    /** Restore visibility (next frame's setModelProperties also does). */
    public static void onRenderPlayerPost(RenderPlayerEvent.Post event) {
        PlayerModel<?> model = event.getRenderer().getModel();
        model.head.visible = model.hat.visible = true;
        model.body.visible = model.jacket.visible = true;
        model.rightArm.visible = model.rightSleeve.visible = true;
        model.leftArm.visible = model.leftSleeve.visible = true;
        model.rightLeg.visible = model.rightPants.visible = true;
        model.leftLeg.visible = model.leftPants.visible = true;
    }

    /**
     * First person: lift + tilt the main hand while casting so the
     * cast reads from inside as well. Purely a pose-stack transform
     * on the hand render; cancelled cleanly when the anim ends.
     */
    public static void onRenderHand(RenderHandEvent event) {
        // Warden form: no human hand - you are blind anyway.
        if (WardenClient.localInForm()) {
            event.setCanceled(true);
            return;
        }
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.getCameraType().isFirstPerson() == false) return;
        CastPose.Pose pose = poseFor(mc.player, event.getPartialTick());
        if (pose == null) return;
        // PUNCH first person: fist pulls back, then SLAMS forward
        // toward the crosshair (extension from the pose curve).
        if (activeType(mc.player, event.getPartialTick()) == CastType.PUNCH) {
            float ext = Math.max(0f, Math.min(1f, -pose.rightX() / 1.62f))
                    * pose.blend();
            float pull = Math.max(0f, Math.min(1f, pose.rightX() / 0.95f))
                    * pose.blend();
            PoseStack stack = event.getPoseStack();
            // Big, unmistakable fist thrust toward the crosshair.
            stack.translate(-0.40f * ext + 0.12f * pull,
                    0.24f * ext - 0.08f * pull,
                    -0.90f * ext + 0.22f * pull);
            stack.mulPose(Axis.XP.rotationDegrees(-85f * ext + 20f * pull));
            stack.mulPose(Axis.ZP.rotationDegrees(16f * ext));
            return;
        }
        // THROW/CATCH first person (owner reference): right
        // hand pulls back shoulder-height, thrusts forward,
        // follow-through; catch extends then pulls to chest.
        CastType active = activeType(mc.player, event.getPartialTick());
        if (active == CastType.THROW || active == CastType.CATCH) {
            float fwd = Math.max(0f, Math.min(1f,
                    -pose.rightX() / 1.55f)) * pose.blend();
            float back = Math.max(0f, Math.min(1f,
                    pose.rightX() / 0.45f)) * pose.blend();
            PoseStack stack = event.getPoseStack();
            stack.translate(0.14f * back - 0.10f * fwd,
                    0.16f * back + 0.10f * fwd,
                    0.20f * back - 0.55f * fwd);
            stack.mulPose(Axis.XP.rotationDegrees(
                    28f * back - 55f * fwd));
            return;
        }
        // Per-type first-person presentation (dev14): the
        // old generic lift scaled with |rightX|, so SLAM
        // at impact (-0.42), SPIN sweep-back (+0.48) and
        // PULL yank barely moved the hand - "lacks
        // animation" from inside. Each family now drives
        // the hand through anticipation -> action ->
        // follow-through on the same pose values the
        // third-person clip uses. fwd = arm extended
        // forward/up, back = coiled behind, out = spread.
        CastType type = activeType(mc.player,
                event.getPartialTick());
        float blend = pose.blend();
        float fwd = Math.max(0f, Math.min(1f,
                -pose.rightX() / 1.6f)) * blend;
        float up = Math.max(0f, Math.min(1f,
                (-pose.rightX() - 1.6f) / 1.4f)) * blend;
        float back = Math.max(0f, Math.min(1f,
                pose.rightX() / 0.5f)) * blend;
        float out = Math.max(0f, Math.min(1f,
                Math.abs(pose.rightZ()) / 0.9f)) * blend;
        PoseStack stack = event.getPoseStack();
        switch (type) {
            case PUSH, POINT, GRAPPLE -> {
                // Palm thrust toward the crosshair.
                stack.translate(-0.22f * fwd + 0.08f * back,
                        0.16f * fwd - 0.06f * back,
                        -0.55f * fwd + 0.16f * back);
                stack.mulPose(Axis.XP.rotationDegrees(
                        -62f * fwd + 18f * back));
            }
            case SLAM -> {
                // Overhead raise, then crash DOWN through
                // the impact (up -> fwd as arms fall).
                stack.translate(-0.10f * up,
                        0.42f * up - 0.22f * fwd * (1f - up),
                        -0.18f * up - 0.30f * fwd);
                stack.mulPose(Axis.XP.rotationDegrees(
                        -95f * up + 35f * fwd * (1f - up)));
            }
            case SPIN -> {
                // Wing sweep: hand swings out and back.
                stack.translate(0.30f * back, -0.10f * back,
                        0.22f * back);
                stack.mulPose(Axis.ZP.rotationDegrees(
                        -34f * back));
                stack.mulPose(Axis.XP.rotationDegrees(
                        24f * back));
            }
            case PULL -> {
                // Reach out, yank back to the chest.
                stack.translate(-0.14f * fwd + 0.06f * back,
                        0.14f * fwd,
                        -0.48f * fwd + 0.30f * back);
                stack.mulPose(Axis.XP.rotationDegrees(
                        -55f * fwd + 26f * back));
            }
            case BUFF, RAISE, SKY, GROW -> {
                // Gather low, throw the hand skyward.
                stack.translate(-0.06f * up,
                        0.46f * Math.max(up, fwd * 0.6f)
                                - 0.08f * back,
                        -0.14f * up + 0.10f * back);
                stack.mulPose(Axis.XP.rotationDegrees(
                        -80f * Math.max(up, fwd * 0.6f)
                                + 16f * back));
            }
            case CHARGE, SPREAD, ROAR -> {
                // Cross-in gather, explode wide/up.
                stack.translate(0.26f * out - 0.10f * fwd,
                        0.30f * Math.max(up, out * 0.7f),
                        -0.20f * fwd);
                stack.mulPose(Axis.ZP.rotationDegrees(
                        -40f * out));
                stack.mulPose(Axis.XP.rotationDegrees(
                        -55f * Math.max(up, fwd * 0.7f)));
            }
            default -> {
                float raised = Math.max(fwd, up);
                if (raised <= 0.01f) return;
                stack.translate(-0.08f * raised,
                        0.32f * raised, -0.12f * raised);
                stack.mulPose(Axis.XP.rotationDegrees(
                        -38f * raised));
            }
        }
    }
}
