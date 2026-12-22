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

    private record State(CastType type, long startTick) {}

    private static final Map<Integer, State> ACTIVE = new HashMap<>();

    private CastAnimations() {}

    /** Called from CastAnimPacket on the client thread. */
    public static void start(int entityId, CastType type) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        ACTIVE.put(entityId, new State(type, mc.level.getGameTime()));
    }

    /** Current pose for a player, or null if not casting / finished. */
    static CastPose.Pose poseFor(Player player, float partialTick) {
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
        return CastPose.at(state.type(), age);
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
        PlayerModel<?> model = event.getRenderer().getModel();
        model.rightArm.visible = false;
        model.rightSleeve.visible = false;
        if (pose.leftArmUsed()) {
            model.leftArm.visible = false;
            model.leftSleeve.visible = false;
        }
    }

    /** Restore visibility (next frame's setModelProperties also does). */
    public static void onRenderPlayerPost(RenderPlayerEvent.Post event) {
        PlayerModel<?> model = event.getRenderer().getModel();
        model.rightArm.visible = true;
        model.rightSleeve.visible = true;
        model.leftArm.visible = true;
        model.leftSleeve.visible = true;
    }

    /**
     * First person: lift + tilt the main hand while casting so the
     * cast reads from inside as well. Purely a pose-stack transform
     * on the hand render; cancelled cleanly when the anim ends.
     */
    public static void onRenderHand(RenderHandEvent event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.getCameraType().isFirstPerson() == false) return;
        CastPose.Pose pose = poseFor(mc.player, event.getPartialTick());
        if (pose == null) return;
        // How "raised" the casting hand is right now: 0 down, 1 up.
        float raised = Math.min(1f, Math.abs(pose.rightX()) / 2.6f) * pose.blend();
        if (raised <= 0.01f) return;
        PoseStack stack = event.getPoseStack();
        stack.translate(-0.08f * raised, 0.32f * raised, -0.12f * raised);
        stack.mulPose(Axis.XP.rotationDegrees(-38f * raised));
        stack.mulPose(Axis.ZP.rotationDegrees(10f * raised));
    }
}
