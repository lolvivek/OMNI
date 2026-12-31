package com.omni.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import com.omni.OmniMod;
import com.omni.power.CastPose;
import com.omni.power.CastType;
import com.omni.power.armor.SuitAssemblyVisibility;
import com.omni.power.armor.SuitDesign;
import com.omni.power.armor.SuitPoseMath;
import com.omni.power.armor.SuitRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraftforge.client.event.RenderArmEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import org.joml.Matrix4f;
import software.bernie.geckolib.cache.object.GeoBone;

/**
 * First-person suit gauntlet (dev12): in Battle wearing a
 * suit, your own hand is the suit's arm - never the player
 * skin hand inside the suit (owner screenshot). Faceplate
 * open or closed, it is still your armoured arm. Normal
 * mode, no suit, other powers: untouched vanilla hand.
 *
 * Approach (dependency-first, GeckoLib already required):
 * draw the ACTUAL geo arm bone subtree (armorRightArm /
 * armorLeftArm + palm core child) from the worn design's
 * own model + texture + glowmask, with every other bone
 * hidden. That gives all 30 models their exact plating,
 * colours and glowing palm core with zero duplicated
 * palette data - a design retexture or remodel flows into
 * first person automatically.
 *
 * The subtree is drawn DIRECTLY (renderRecursively into
 * the event's own buffer), NOT via
 * GeoArmorRenderer.renderToBuffer. Proof defect (dev12):
 * through renderToBuffer the gauntlet never appeared in
 * first person (skin arm cancelled, no log error, every
 * design/faceplate state) while the same renderer drew
 * the suit fine in third person and the Workshop preview.
 * renderToBuffer is the wrong tool here anyway: it
 * ignores the passed consumer and re-fetches the level
 * buffer source, fires a cancelable pre-render event,
 * re-derives bone visibility by equipment slot, follows
 * a base player model, and runs the animation controllers
 * (assembly clip scales the arm bone from 0.01) - five
 * intermediaries between this code and the vertices, none
 * of which first person needs. Direct rendering removes
 * all of them: explicit whole-tree bone visibility
 * (ancestors included), arm bone transforms reset to the
 * authored pose (the gate already waits for the plate to
 * lock, so the assembly clip has nothing left to say),
 * and vertices written into the exact buffer vanilla
 * flushes at the end of the hand pass.
 *
 * Event split (Forge 1.20.1):
 *  - RenderHandEvent: we DRAW the gauntlet and do NOT
 *    cancel (one exception: idle shield, re-rendered at
 *    0.8x - see onRenderHand). Cancelling would kill the
 *    held item and every vanilla use animation
 *    (bow/block/eat/spyglass...). Vanilla then draws the
 *    item over/inside the gauntlet grip exactly as before;
 *    depth sorting puts the shield in front of the
 *    gauntlet and fingers around handles.
 *    Registered AFTER CastAnimations::onRenderHand in
 *    ClientSetup, so the pose stack already carries the
 *    cast lift/tilt/punch-thrust and the gauntlet follows
 *    the cast for free; we add the palm-forward roll and
 *    palm-core glow brightening on top.
 *  - RenderArmEvent: cancel the vanilla skin arm (empty
 *    hand, map hands) whenever the gauntlet is drawn for
 *    that arm. Held items never draw a skin arm in vanilla,
 *    so nothing else needs cancelling.
 *
 * Placement is fist-anchored in camera space (x right,
 * y up, forward -z): translate to the fist target, rotate
 * the hanging geo arm forward, then translate by the
 * design's fist centre in geo space and apply the same
 * scale(-1,-1,1) + translate(0,-1.501,0) flip SuitLayer's
 * layer pose carries, followed by the design scale and
 * the translate(0,1.5,0) + scale(-1,-1,1) flip
 * GeoArmorRenderer.actuallyRender would have added (both
 * folded into applyPlacement now that actuallyRender is
 * bypassed, so the composed transform is unchanged: the
 * two flips cancel and BAKED geo coords - front -Z,
 * character right +X (GeckoLib negates X at bake time,
 * see applyPlacement), y up from the feet, blocks - land
 * in camera space as baked). The fist stays
 * at z <= -0.52, well clear of the near plane; only the
 * pauldron shoulder exits the frame edge, like the
 * vanilla arm's elbow. CLIENT ONLY, render thread only.
 */
public final class SuitHandRenderer {
    private SuitHandRenderer() {}

    private static final GauntletRenderer RENDERER =
            new GauntletRenderer();
    private static PlayerModel<AbstractClientPlayer> baseModel;
    private static ItemStack coreStack;

    // ------------------------------------------------ gate

    /**
     * Design whose gauntlet should draw for this arm, or
     * null for the vanilla hand. Worn = Battle + locked
     * suit (SuitSyncPacket view; ClientData fallback before
     * the first sync). The arm plate must have LOCKED
     * during assembly (same per-part threshold that hides
     * the third-person skin arm, SuitAssemblyVisibility):
     * before that the skin hand shows and the plate is
     * still flying in - never a gap, never skin inside a
     * finished gauntlet. Folding (left Battle) = Normal =
     * vanilla hand immediately.
     */
    private static SuitDesign gauntletDesign(Minecraft mc,
                                             HumanoidArm arm) {
        AbstractClientPlayer player = mc.player;
        if (player == null) return null;
        SuitDesign design;
        SuitClientState.View view =
                SuitClientState.view(player.getId());
        if (view != null) {
            if (!view.worn || view.design == null) return null;
            design = view.design;
        } else if (ClientData.DATA.canUseSuitAbilities()) {
            design = SuitDesign.byId(ClientData.DATA.lockedSuit);
            if (design == null) return null;
        } else {
            return null;
        }
        SuitAssemblyVisibility.Part part = arm == HumanoidArm.RIGHT
                ? SuitAssemblyVisibility.Part.RIGHT_ARM
                : SuitAssemblyVisibility.Part.LEFT_ARM;
        if (design.wearableLayer()) {
            // Wearable hero: full underlayer + gauntlet
            // plates draw once locked and replace the skin
            // arm in first person (dev39 leak fix); before
            // that (or during fly-in) the plain arm shows.
            if (SuitClientState.flyInInProgress(player.getId())
                    || SuitClientState.assemblyAgeTicks(
                            player.getId())
                            < SuitAssemblyVisibility.lockTick(part)) {
                return null;
            }
            return design;
        }
        if (SuitClientState.bodyPartVisible(player.getId(), part)) {
            return null; // plate not locked yet (or fly-in)
        }
        return design;
    }

    /** Cancel the skin arm wherever the gauntlet replaces it. */
    public static void onRenderArm(RenderArmEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getPlayer() != mc.player) return;
        if (WardenClient.localInForm()) return;
        SuitDesign design = gauntletDesign(mc, event.getArm());
        // The geo arm (underlayer + plates) replaces the
        // vanilla skin arm for every suit once locked;
        // wearable hero included (dev39: skin came out).
        if (design != null) {
            event.setCanceled(true);
        }
    }

    // ------------------------------------------------ hand

    public static void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        AbstractClientPlayer player = mc.player;
        if (player == null
                || !mc.options.getCameraType().isFirstPerson()) {
            return;
        }
        if (WardenClient.localInForm()) return;
        InteractionHand hand = event.getHand();
        boolean mainHand = hand == InteractionHand.MAIN_HAND;
        HumanoidArm arm = mainHand ? player.getMainArm()
                : player.getMainArm().getOpposite();
        SuitDesign design = gauntletDesign(mc, arm);
        if (design == null) return;

        ItemStack stack = event.getItemStack();
        ItemStack mainStack = player.getMainHandItem();
        boolean using = player.isUsingItem()
                && player.getUsedItemHand() == hand;
        UseAnim useAnim = stack.getUseAnimation();
        // Spyglass at the eye: vanilla shows no arm either,
        // and a gauntlet would block the zoomed view.
        if (using && useAnim == UseAnim.SPYGLASS) return;

        CastPose.Pose cast = CastAnimations.poseFor(
                player, event.getPartialTick());
        // Suit ability casts ride their own packet/state
        // (SuitPoseClient), never CastAnimations - read
        // that envelope here or the gauntlet sits idle
        // through every suit attack (dev14 weak Pulse).
        SuitPoseClient.CastView suitCast =
                SuitPoseClient.castView(player.getId(),
                        event.getPartialTick());
        boolean suitTwoHands = suitCast != null
                && switch (suitCast.category()) {
                    case BEAM_BRACE, SHOULDER_LAUNCH -> true;
                    default -> false;
                };
        boolean castTwoHands = (cast != null
                && cast.leftArmUsed() && cast.blend() > 0.01f)
                || suitTwoHands;

        // Which hands draw a gauntlet:
        //  main: always (empty fist, item grip, map edge).
        //  offhand: holding an item/shield, the free hand of
        //  a two-handed map, the support hand under a charged
        //  / charging crossbow, or the second hand of a
        //  two-handed cast. Empty idle offhand stays hidden,
        //  exactly like vanilla.
        boolean twoHandedMap = mainStack.is(Items.FILLED_MAP)
                && player.getOffhandItem().isEmpty();
        boolean crossbowSupport = !mainHand && stack.isEmpty()
                && mainStack.getItem() instanceof CrossbowItem
                && (CrossbowItem.isCharged(mainStack)
                    || (player.isUsingItem()
                        && player.getUsedItemHand()
                                == InteractionHand.MAIN_HAND));
        if (!mainHand && stack.isEmpty() && !twoHandedMap
                && !crossbowSupport && !castTwoHands) {
            return;
        }

        float side = arm == HumanoidArm.RIGHT ? 1f : -1f;
        float equip = event.getEquipProgress();
        float swing = event.getSwingProgress();
        // Placement: fist target xyz + rotX/rotY/rotZ degrees.
        // rotX ~115 pitches the baked geo arm (fist->shoulder
        // is +Y, palm front -Z) so the shoulder exits the
        // bottom corner toward the camera and the palm core
        // faces up+toward the viewer (glow reads). rotX 68
        // was measured wrong: shoulder up+toward camera, a
        // huge slab with the fist far and small. rotY sign
        // is side*+ : shoulder swings OUTWARD to its corner.
        // Casts raise rotX toward ~135 (palm core turned
        // up+toward viewer, repulsor charging read).
        float[] p;
        float glowAmount = 0f;
        boolean attackSwing = false;

        if (!mainHand && stack.isEmpty() && castTwoHands
                && !twoHandedMap && !crossbowSupport) {
            // Second cast hand rises palm-forward, mirrored.
            float b = cast != null ? cast.blend()
                    : Math.max(0f, Math.min(1f,
                            suitCast.envelope()));
            p = new float[]{side * Mth.lerp(b, 0.48f, 0.40f),
                    Mth.lerp(b, -0.46f, -0.32f), -0.70f,
                    Mth.lerp(b, 122f, 138f), side * 24f, side * -8f};
            glowAmount = b;
        } else if (stack.is(Items.FILLED_MAP)) {
            // Fist at the map's lower edge (both hands when
            // two-handed; skin map hands are cancelled via
            // RenderArmEvent where Forge fires it there).
            p = new float[]{side * 0.41f, -0.50f, -0.58f,
                    118f, side * 20f, side * 10f};
        } else if (!mainHand && stack.isEmpty() && twoHandedMap) {
            p = new float[]{side * 0.41f, -0.50f, -0.58f,
                    118f, side * 20f, side * 10f};
        } else if (crossbowSupport) {
            // Support fist under the crossbow's front.
            p = new float[]{side * 0.10f, -0.55f, -0.84f,
                    100f, side * -15f, side * -8f};
        } else if (stack.isEmpty()) {
            // Empty main fist (dev14 QA: cannon slab ->
            // smaller gauntlet, lower/outward/farther,
            // rolled so fingers + palm core read).
            p = new float[]{side * 0.39f, -0.36f, -0.70f,
                    128f, side * 27f, side * 11f};
            if (swing > 0f) {
                // Vanilla empty-arm swing sweep, approximated
                // on the fist: inward, forward, knuckles roll.
                float s1 = Mth.sin(Mth.sqrt(swing)
                        * (float) Math.PI);
                float s2 = Mth.sin(swing * (float) Math.PI);
                p[0] -= side * 0.22f * s1;
                p[1] += -0.10f * s1 + 0.05f * Mth.sin(
                        Mth.sqrt(swing) * 2f * (float) Math.PI);
                p[2] -= 0.28f * s2;
                p[3] += 25f * s1;
                p[4] += side * 35f * s1;
                p[5] += side * 15f * s1;
            }
        } else if (using) {
            // Follow vanilla's use poses approximately: the
            // item transform itself is never touched, the
            // gauntlet just stays wrapped around it.
            p = switch (useAnim) {
                case BLOCK -> new float[]{side * 0.16f, -0.40f,
                        -0.66f, 102f, side * 30f, side * 6f};
                case BOW -> new float[]{side * 0.15f, -0.33f,
                        -0.80f, 108f, side * 8f, 0f};
                case CROSSBOW -> new float[]{side * 0.13f, -0.42f,
                        -0.72f, 115f, side * 12f, side * 6f};
                case EAT, DRINK -> new float[]{side * 0.24f,
                        -0.20f + 0.03f * Mth.sin(player
                                .getUseItemRemainingTicks() * 0.9f),
                        -0.52f, 135f, side * 20f, side * 12f};
                case SPEAR -> new float[]{side * 0.44f, -0.28f,
                        -0.58f, 142f, side * 14f, side * 8f};
                case TOOT_HORN -> new float[]{side * 0.20f, -0.22f,
                        -0.50f, 140f, side * 16f, side * 8f};
                default -> heldPlacement(side, stack);
            };
        } else {
            p = heldPlacement(side, stack);
            // Swing: rotate the whole gauntlet about the item
            // grip point with vanilla's attack transform, so
            // fist and item stay glued through the swing.
            attackSwing = swing > 0f;
        }

        // Flight drift (dev21, FP vision): empty main
        // gauntlet only, never during a cast - hover palms-
        // down stabiliser, cruise/boost trails to the
        // bottom corner (centre visor clear), brake rises
        // palms-forward, descend widens. Held items and
        // cast poses are never drifted.
        if (mainHand && stack.isEmpty() && cast == null
                && suitCast == null
                && SuitClientState.isFlying(player.getId())) {
            var pose = SuitPoseClient.update(player,
                    event.getPartialTick());
            if (pose.flyBlend > 0.05f) {
                float[] drift = new float[4];
                SuitPoseMath.fpGauntletDrift(pose.cruiseW,
                        pose.burnW, pose.brakeW,
                        pose.descendW, drift);
                float b = pose.flyBlend;
                p[0] += side * drift[0] * b;
                p[1] += drift[1] * b;
                p[2] += drift[2] * b; // camera z: + = trail back
                p[3] += drift[3] * b;
            }
        }

        // Equip dip: hand lowers while switching items, same
        // -0.6 * equipProgress vanilla applies to arm + item.
        if (mainHand || !stack.isEmpty()) {
            p[1] -= 0.6f * equip;
        }

        // Cast: pose stack already carries CastAnimations'
        // lift/tilt/thrust (registered before us). Add the
        // palm-forward roll + core glow. Punch/throw/catch
        // keep their thrust orientation (palm-forward strike
        // reads as a repulsor blast on a suit).
        if (mainHand && cast != null) {
            CastType type = CastAnimations.activeType(
                    player, event.getPartialTick());
            if (type == CastType.PUNCH) {
                glowAmount = Math.max(0f, Math.min(1f,
                        -cast.rightX() / 1.62f)) * cast.blend();
            } else if (type != CastType.THROW
                    && type != CastType.CATCH) {
                float raised = Math.min(1f,
                        Math.abs(cast.rightX()) / 2.6f)
                        * cast.blend();
                p[3] += 20f * raised;
                p[0] -= side * 0.05f * raised;
                p[1] += 0.10f * raised;
                // Flare reads even on low-raise casts
                // (pulse POINT rightX is small): floor the
                // glow by cast blend, lift stays raised-only.
                glowAmount = Math.max(raised,
                        0.8f * cast.blend());
            } else {
                glowAmount = cast.blend() * 0.7f;
            }
        }

        // Suit cast presentation (dev14): thrust/raise/
        // brace the gauntlet on the same envelope as the
        // third-person pose, palm core flaring at the
        // snap. Anticipation pulls back/down first.
        if (suitCast != null) {
            float e = suitCast.envelope();
            float act = Math.max(0f, Math.min(1.14f, e));
            float wind = SuitPoseMath.anticipation(e);
            boolean rightArm = arm == HumanoidArm.RIGHT;
            switch (suitCast.category()) {
                case PALM_BLAST, GRAPPLE -> {
                    if (rightArm || suitTwoHands) {
                        float k = rightArm ? 1f : 0.75f;
                        p[0] -= side * 0.10f * act * k;
                        p[1] += 0.13f * act * k
                                - 0.05f * wind;
                        p[2] -= 0.14f * act * k
                                - 0.07f * wind;
                        p[3] += 20f * act * k;
                        p[4] -= side * 10f * act * k;
                        glowAmount = Math.max(glowAmount,
                                act * k);
                    }
                }
                case BEAM_BRACE -> {
                    {
                        p[0] -= side * 0.07f * act;
                        p[1] += 0.10f * act - 0.04f * wind;
                        p[2] -= 0.10f * act - 0.06f * wind;
                        p[3] += 16f * act;
                        glowAmount = Math.max(glowAmount, act);
                    }
                }
                case SHIELD_RAISE -> {
                    if (!rightArm) {
                        // Shield gauntlet across the view.
                        p[0] -= side * 0.16f * act;
                        p[1] += 0.14f * act;
                        p[2] -= 0.08f * act;
                        p[5] += side * 18f * act;
                    } else {
                        p[1] -= 0.04f * act;
                    }
                    glowAmount = Math.max(glowAmount,
                            0.5f * act);
                }
                case SHOULDER_LAUNCH -> {
                    p[0] += side * 0.06f * act;
                    p[1] -= 0.09f * act;
                    p[2] += 0.05f * act;
                    glowAmount = Math.max(glowAmount,
                            0.3f * act);
                }
                case BLINK -> {
                    p[1] -= 0.12f * act;
                    p[2] += 0.10f * act;
                    p[0] += side * 0.05f * act;
                    glowAmount = Math.max(glowAmount,
                            0.55f * act);
                }
                case OVERDRIVE -> {
                    p[0] -= side * 0.08f * act;
                    p[1] += 0.26f * act - 0.05f * wind;
                    p[3] += 24f * act;
                    glowAmount = Math.max(glowAmount, act);
                }
                case SLAM -> {
                    float peak = suitCast.duration() * 0.32f;
                    float crash = suitCast.holdTicks() > 0
                            ? SuitPoseMath.smooth(
                                    (suitCast.age() - peak
                                            - suitCast.holdTicks()
                                            + 2f) / 3f)
                            : SuitPoseMath.smooth(
                                    (suitCast.age()
                                            - suitCast.duration()
                                                    * 0.16f)
                                            / (suitCast.duration()
                                                    * 0.20f));
                    p[1] += (0.22f - 0.34f * crash) * act;
                    p[2] -= 0.10f * crash * act;
                    p[3] += (22f - 30f * crash) * act;
                    glowAmount = Math.max(glowAmount,
                            0.7f * act);
                }
                case SCAN, INJECTOR -> {
                    p[1] += 0.08f * act;
                    glowAmount = Math.max(glowAmount,
                            0.4f * act);
                }
                case NONE -> { }
            }
        }

        draw(event, mc, player, design, arm, side, p,
                attackSwing ? swing : 0f, equip, glowAmount);

        // Idle shield shrink: vanilla first-person shield
        // fills half the screen (owner defect: "shield
        // huge" with no gauntlet visible behind it). While
        // suited and not blocking/swinging, re-render the
        // shield at 0.8x about the grip point with vanilla's
        // own arm transform replicated, and cancel the
        // event so vanilla does not draw the full-size one.
        // Blocking (use anim) keeps the vanilla transform.
        if (stack.is(Items.SHIELD) && !using && swing <= 0f) {
            event.setCanceled(true);
            PoseStack pose = event.getPoseStack();
            pose.pushPose();
            float gx = side * 0.56f;
            float gy = -0.52f - 0.6f * equip;
            pose.translate(gx, gy, -0.72f);
            pose.scale(0.8f, 0.8f, 0.8f);
            pose.translate(-gx, -gy, 0.72f);
            // Vanilla applyItemArmTransform.
            pose.translate(side * 0.56f, gy, -0.72f);
            mc.getItemRenderer().renderStatic(player, stack,
                    mainHand
                            ? net.minecraft.world.item
                                    .ItemDisplayContext
                                    .FIRST_PERSON_RIGHT_HAND
                            : net.minecraft.world.item
                                    .ItemDisplayContext
                                    .FIRST_PERSON_LEFT_HAND,
                    arm == HumanoidArm.LEFT, pose,
                    event.getMultiBufferSource(), player.level(),
                    event.getPackedLight(),
                    OverlayTexture.NO_OVERLAY,
                    player.getId() + hand.ordinal());
            pose.popPose();
        }
    }

    /** Fist wrapped around a held item's grip. Blocks sit
     *  on the fist, tools/weapons emerge from its top. */
    private static float[] heldPlacement(float side,
                                         ItemStack stack) {
        if (stack.getItem() instanceof BlockItem) {
            return new float[]{side * 0.34f, -0.48f, -0.60f,
                    118f, side * 16f, side * 8f};
        }
        if (stack.is(Items.SHIELD)) {
            // Fist behind the shield plate, forearm exiting
            // the bottom corner; shield item itself stays
            // vanilla in front of the gauntlet.
            return new float[]{side * 0.44f, -0.48f, -0.82f,
                    115f, side * 20f, side * 8f};
        }
        return new float[]{side * 0.48f, -0.46f, -0.71f,
                112f, side * 18f, side * 10f};
    }

    // ------------------------------------------------ draw

    private static void draw(RenderHandEvent event, Minecraft mc,
                             AbstractClientPlayer player,
                             SuitDesign design, HumanoidArm arm,
                             float side, float[] p, float swing,
                             float equip, float glowAmount) {
        if (baseModel == null) {
            baseModel = new PlayerModel<>(mc.getEntityModels()
                    .bakeLayer(ModelLayers.PLAYER), false);
            baseModel.setAllVisible(false);
        }
        if (coreStack == null) {
            coreStack = new ItemStack(OmniMod.SUIT_CORE.get());
        }
        // Render context: only the design + glow-pass flag
        // are read on this path (SuitGeoModel texture/model
        // switch, SuitArmorRenderer glow type). No animation
        // controllers run in first person (see class
        // comment), so assembly/faceplate/locomotion fields
        // have nothing to feed here.
        SuitRenderContext.design = design;
        SuitRenderContext.glowPass = false;

        PoseStack pose = event.getPoseStack();
        MultiBufferSource buffer = event.getMultiBufferSource();
        try {
            RENDERER.showArm = arm;
            // prepForRender only records entity/stack/slot/
            // base model on the renderer (animatable for
            // getTextureLocation/getRenderType); the direct
            // draw below does the rest itself. baseModel
            // cubes are never drawn.
            RENDERER.prepForRender(player, coreStack,
                    EquipmentSlot.CHEST, baseModel);
            // Base pass: design texture, hand packed light.
            pose.pushPose();
            applyPlacement(pose, design, arm, side, p,
                    swing, equip, 1f);
            RENDERER.drawArmSubtree(pose, buffer, arm,
                    event.getPartialTick(),
                    event.getPackedLight());
            pose.popPose();
            // Emissive pass: glowmask (palm core, trim) at
            // full brightness on a proud shell, shell grows
            // slightly while casting. SuitArmorRenderer
            // swaps texture + GlowType on glowPass.
            SuitRenderContext.glowPass = true;
            pose.pushPose();
            applyPlacement(pose, design, arm, side, p,
                    swing, equip, 1.008f + 0.012f * glowAmount);
            RENDERER.drawArmSubtree(pose, buffer, arm,
                    event.getPartialTick(),
                    LightTexture.FULL_BRIGHT);
            pose.popPose();
            SuitRenderContext.glowPass = false;
            // dev25: no palm flare/ball; beam straight from hand.
        } finally {
            SuitRenderContext.clear();
        }
    }

    /**
     * Fist-anchored placement (see class comment for the
     * flip cancellation). shellScale > 1 grows the gauntlet
     * about the fist point for the glow pass.
     */
    private static void applyPlacement(PoseStack pose,
                                       SuitDesign design,
                                       HumanoidArm arm, float side,
                                       float[] p, float swing,
                                       float equip,
                                       float shellScale) {
        if (swing > 0f) {
            // Vanilla applyItemArmAttackTransform, replicated
            // about the grip point (0.56, -0.52, -0.72).
            float gx = side * 0.56f;
            float gy = -0.52f - 0.6f * equip;
            pose.translate(gx, gy, -0.72f);
            float f = Mth.sin(swing * swing * (float) Math.PI);
            pose.mulPose(Axis.YP.rotationDegrees(
                    side * (45f + f * -20f)));
            float f1 = Mth.sin(Mth.sqrt(swing)
                    * (float) Math.PI);
            pose.mulPose(Axis.ZP.rotationDegrees(
                    side * f1 * -20f));
            pose.mulPose(Axis.XP.rotationDegrees(f1 * -80f));
            pose.mulPose(Axis.YP.rotationDegrees(side * -45f));
            pose.translate(-gx, -gy, 0.72f);
        }
        pose.translate(p[0], p[1], p[2]);
        if (shellScale != 1f) {
            pose.scale(shellScale, shellScale, shellScale);
        }
        pose.mulPose(Axis.YP.rotationDegrees(p[4]));
        pose.mulPose(Axis.XP.rotationDegrees(p[3]));
        pose.mulPose(Axis.ZP.rotationDegrees(p[5]));
        // First-person scale + palm anchor from the
        // design-driven table (SuitPoseMath.anchorsForDesign,
        // dev14): adult-template designs flip together when
        // their assets land, legacy designs keep build-class
        // anchors. fpScale is deliberately small (0.50-0.60,
        // was 0.70-0.84): fingers/palm presentation, the
        // forearm exits the frame corner, never a slab.
        SuitPoseMath.SuitAnchors anchors =
                SuitPoseMath.anchorsForDesign(design);
        float fpScale = anchors.fpScale();
        pose.scale(fpScale, fpScale, fpScale);
        // Anchor on the design's fist centre in BAKED geo
        // space (palm pivot from the anchors table; fist
        // centre sits ~0.05 behind the palm housing front).
        // ROOT CAUSE of the invisible gauntlet (dev12,
        // measured): GeckoLib's BakedModelFactory negates
        // X when baking - cube origin becomes
        // -(origin.x+size.x)/16, bone/cube pivot x negated
        // - so baked vertices are X-MIRRORED vs the
        // authored geo.json (right arm authored at -X
        // bakes to +X). The old anchor used the authored
        // sign, shifting the whole gauntlet ~1.0 block
        // sideways off-screen while draw calls, cubes,
        // texture, light and buffer flush were all fine.
        // Anchor x therefore takes the BAKED sign:
        // right arm +, left arm -.
        float fistX = (arm == HumanoidArm.RIGHT
                ? anchors.palmX() : -anchors.palmX())
                / 16f * design.scaleWidth;
        float fistY = anchors.palmY() / 16f
                * design.scaleHeight;
        float fistZ = (anchors.palmZ() / 16f + 0.05f)
                * design.scaleWidth;
        pose.translate(-fistX, -fistY, -fistZ);
        // Layer flip (SuitLayer's pose carries this much).
        pose.scale(-1f, -1f, 1f);
        pose.translate(0f, -1.501f, 0f);
        // Design scale + GeoArmorRenderer's internal flip,
        // folded in: preRender's scaleModelForRender and
        // actuallyRender's translate(0,1.5,0) +
        // scale(-1,-1,1) no longer run on the direct path,
        // so applyPlacement composes the identical total
        // transform itself (see class comment).
        pose.scale(design.scaleWidth, design.scaleHeight,
                design.scaleWidth);
        pose.translate(0f, 1.5f, 0f);
        pose.scale(-1f, -1f, 1f);
    }

    /**
     * Suit renderer showing ONLY one arm subtree, drawn
     * directly into the hand event's buffer (see class
     * comment for why renderToBuffer is bypassed). The geo
     * shield bone (child of the left
     * arm) stays hidden in first person: a held shield
     * item renders in front of the gauntlet instead, never
     * two shields.
     */
    private static final class GauntletRenderer
            extends SuitArmorRenderer {
        HumanoidArm showArm = HumanoidArm.RIGHT;

        /**
         * Draw the arm subtree under the caller's placement
         * pose. Bone visibility is set explicitly over the
         * WHOLE tree every call - hide everything, then
         * show the arm subtree and its ancestors (the
         * cubeless bipedRightArm/bipedLeftArm parent must
         * not hide its children, or renderChildBones prunes
         * the arm before a single cube is written) - and
         * restored to all-visible afterwards, since the
         * baked bones are shared with SuitLayer/preview.
         * Arm bone transforms are reset to the authored
         * pose: no animation controllers or base-model
         * following run here, so nothing else can scale,
         * offset or rotate the gauntlet away. Third person
         * re-derives both visibility and transforms on its
         * next render (preRender + handleAnimations), so
         * the reset cannot leak into it.
         */
        void drawArmSubtree(PoseStack pose,
                            MultiBufferSource buffer,
                            HumanoidArm arm, float partialTick,
                            int packedLight) {
            var baked = model.getBakedModel(
                    model.getModelResource(animatable, this));
            GeoBone armBone = baked.getBone(
                    arm == HumanoidArm.RIGHT
                            ? "armorRightArm" : "armorLeftArm")
                    .orElse(null);
            if (armBone == null) return;
            GeoBone root = armBone;
            while (root.getParent() != null) {
                root = root.getParent();
            }
            try {
                for (GeoBone top : baked.topLevelBones()) {
                    setTreeHidden(top, true);
                }
                showSubtree(armBone);
                for (GeoBone bone = armBone.getParent();
                        bone != null; bone = bone.getParent()) {
                    bone.setHidden(false);
                    bone.setChildrenHidden(false);
                    resetTransform(bone);
                }
                resetSubtree(armBone);
                // renderRecursively only reads these when a
                // bone tracks matrices (none do here); keep
                // them non-null so that can never NPE.
                entityRenderTranslations = new Matrix4f();
                modelRenderTranslations = new Matrix4f();
                RenderType type = getRenderType(animatable,
                        getTextureLocation(animatable), buffer,
                        partialTick);
                renderRecursively(pose, animatable, root, type,
                        buffer, buffer.getBuffer(type), false,
                        partialTick, packedLight,
                        OverlayTexture.NO_OVERLAY,
                        1f, 1f, 1f, 1f);
            } finally {
                for (GeoBone top : baked.topLevelBones()) {
                    setTreeHidden(top, false);
                }
            }
        }

        private static void setTreeHidden(GeoBone bone,
                                          boolean hidden) {
            bone.setHidden(hidden);
            bone.setChildrenHidden(hidden);
            for (GeoBone child : bone.getChildBones()) {
                setTreeHidden(child, hidden);
            }
        }

        private static void showSubtree(GeoBone bone) {
            bone.setHidden(false);
            bone.setChildrenHidden(false);
            for (GeoBone child : bone.getChildBones()) {
                if (child.getName().equals("shield")) {
                    setTreeHidden(child, true);
                    continue;
                }
                showSubtree(child);
            }
        }

        private static void resetTransform(GeoBone bone) {
            bone.setPosX(0f);
            bone.setPosY(0f);
            bone.setPosZ(0f);
            bone.setRotX(0f);
            bone.setRotY(0f);
            bone.setRotZ(0f);
            bone.setScaleX(1f);
            bone.setScaleY(1f);
            bone.setScaleZ(1f);
        }

        private static void resetSubtree(GeoBone bone) {
            resetTransform(bone);
            for (GeoBone child : bone.getChildBones()) {
                resetSubtree(child);
            }
        }

        /** Kept for completeness if this renderer is ever
         *  driven through renderToBuffer again: one arm
         *  subtree only, ancestors included. */
        @Override
        protected void applyBoneVisibilityBySlot(
                EquipmentSlot slot) {
            setAllBonesVisible(false);
            GeoBone armBone = showArm == HumanoidArm.RIGHT
                    ? rightArm : leftArm;
            if (armBone == null) return;
            showSubtree(armBone);
            for (GeoBone bone = armBone.getParent();
                    bone != null; bone = bone.getParent()) {
                bone.setHidden(false);
                bone.setChildrenHidden(false);
            }
        }
    }
}
