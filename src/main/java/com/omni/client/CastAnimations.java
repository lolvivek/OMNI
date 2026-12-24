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

    private record State(CastType type, long startTick, String label) {}

    private static final Map<Integer, State> ACTIVE = new HashMap<>();

    private CastAnimations() {}

    /** Called from CastAnimPacket on the client thread. */
    public static void start(int entityId, CastType type) {
        start(entityId, type, "");
    }

    public static void start(int entityId, CastType type, String label) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        // Per-move variation (v2.8.0): same pose family, but each
        // move's amplitude differs a little (0.92x-1.10x by name),
        // so no two moves animate identically.
        ACTIVE.put(entityId, new State(type,
                mc.level.getGameTime(), label == null ? "" : label));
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
        if (age < 0f || age >= state.type().durationTicks) {
            if (age >= state.type().durationTicks) ACTIVE.remove(player.getId());
            return null;
        }
        if (!canPose(player)) return null;
        // v3.2.0: full-body keyframed clip per move.
        return CastPose.fullBody(com.omni.power.AnimClips
                .forMove(state.label(), state.type()), age);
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

    /**
     * Hide the vanilla arm(s) we are about to pose. Runs before
     * vanilla setupAnim; visibility flags are not reset by it
     * (setModelProperties already ran), and Post restores them.
     */
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        Player player = event.getEntity();
        CastPose.Pose pose = poseFor(player, event.getPartialTick());
        if (pose == null || pose.blend() <= 0.01f) return;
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
        // How "raised" the casting hand is right now: 0 down, 1 up.
        float raised = Math.min(1f, Math.abs(pose.rightX()) / 2.6f) * pose.blend();
        if (raised <= 0.01f) return;
        PoseStack stack = event.getPoseStack();
        stack.translate(-0.08f * raised, 0.32f * raised, -0.12f * raised);
        stack.mulPose(Axis.XP.rotationDegrees(-38f * raised));
        stack.mulPose(Axis.ZP.rotationDegrees(10f * raised));
    }
}
