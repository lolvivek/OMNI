package com.omni.power.armor;

import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;

/**
 * Suit animation contract + controller predicates.
 *
 * The model workstream provides ONE shared animation file
 * assets/omni/animations/suit/suit.animation.json with these
 * animation names (bones armorHead/armorBody/armorRightArm/
 * armorLeftArm/armorRightLeg/armorLeftLeg/armorRightBoot/
 * armorLeftBoot + a faceplate bone under armorHead):
 *   assembly       play once (1.9s/38t, plates snap in
 *                  boots->legs->body->arms->helmet LAST,
 *                  faceplate swings shut 1.25s->1.70s;
 *                  per-part body visibility + orange snap
 *                  sparks + end ignition in
 *                  SuitAssemblyVisibility / SuitFlames,
 *                  glow gated to faceplate-shut in
 *                  SuitLayer - dev21)
 *   idle           EMPTY clip = pure Minecraft stance
 *   walk           loop (limb gait is procedural in
 *                  SuitPoseClient via GeoArmorRenderer bone
 *                  following - this is suit flavour only:
 *                  wings/pods/shield/core + palm clench.
 *                  NEVER vertical body/pod bob: a fixed-timer
 *                  clip bob against stride phase was the
 *                  dev12 floaty-running defect)
 *   run            loop, sprint flavour: wings swept,
 *                  thrusters open, palms clenched tighter,
 *                  core hotter. Same no-bob rule.
 *   fly            loop, thruster pose/flare
 *   folding        play once (1.5s/30t, exact reverse:
 *                  faceplate opens + light dies first,
 *                  helmet/arms/body/legs leave, body
 *                  reappears per part)
 *   faceplate_open  closed -> open, holds at the end
 *   faceplate_close open -> closed, holds at the end
 *
 * Three controllers so faceplate, locomotion and cast
 * part clips never fight: "suit" (assembly -> fly/walk/
 * idle), "faceplate", and "cast" (dev12: the authored
 * palm_blast/shoulder_launch/shield_raise/beam_brace/
 * scan/slam/grapple/injector/blink/overdrive clips -
 * pods, palms, shield, visor, core, wings, thrusters -
 * existed in the animation file but NO controller ever
 * played them, so suit parts never moved on cast).
 * Cast state arrives via SuitRenderContext (SuitLayer
 * fills it from SuitPoseClient per rendered player);
 * serial change restarts the clip for repeat casts,
 * hold/channel casts loop the part clip while the Java
 * pose holds its brace/guard frame.
 * Predicates read SuitRenderContext (set by SuitLayer right
 * before the render call). Reusable shape for the later
 * Warden/Soulforge GeckoLib migrations: named RawAnimations
 * + a context-fed predicate, no per-tick allocation (the
 * RawAnimation constants are built once).
 */
public final class SuitAnimations {
    private SuitAnimations() {}

    public static final RawAnimation ASSEMBLY = RawAnimation.begin()
            .thenPlay("assembly").thenLoop("idle");
    public static final RawAnimation IDLE = RawAnimation.begin()
            .thenLoop("idle");
    public static final RawAnimation WALK = RawAnimation.begin()
            .thenLoop("walk");
    public static final RawAnimation RUN = RawAnimation.begin()
            .thenLoop("run");
    public static final RawAnimation FLY = RawAnimation.begin()
            .thenLoop("fly");
    public static final RawAnimation FOLDING = RawAnimation.begin()
            .thenPlayAndHold("folding");
    public static final RawAnimation FACEPLATE_OPEN = RawAnimation.begin()
            .thenPlayAndHold("faceplate_open");
    public static final RawAnimation FACEPLATE_CLOSE = RawAnimation.begin()
            .thenPlayAndHold("faceplate_close");

    /** Main controller: assembly first, then locomotion. */
    public static <T extends software.bernie.geckolib.core.animatable.GeoAnimatable>
    AnimationController<T> mainController(T animatable) {
        return new AnimationController<>(animatable, "suit", 5, state -> {
            // Assembly must start AT the clip's first frame
            // (plates tiny/offset): blending in from idle/the
            // default pose flashes the full suit, then plates
            // shrink and re-assemble (dev4 proof defect).
            // Folding likewise hard-cuts: its first frame IS
            // the assembled pose, and blending would delay
            // the faceplate-first opening (dev21 reverse).
            // 10t locomotion crossfade (fly parts travel
            // with the 10t body-clip fade, not ahead of it).
            state.getController().setTransitionLength(
                    SuitRenderContext.assembling()
                            || SuitRenderContext.folding ? 0 : 10);
            if (SuitRenderContext.folding) {
                return state.setAndContinue(FOLDING);
            }
            if (SuitRenderContext.assembling()) {
                return state.setAndContinue(ASSEMBLY);
            }
            if (SuitRenderContext.flying) {
                return state.setAndContinue(FLY);
            }
            if (SuitRenderContext.moving) {
                return state.setAndContinue(
                        SuitRenderContext.sprinting ? RUN : WALK);
            }
            return state.setAndContinue(IDLE);
        });
    }

    // Cast part clips, indexed by AnimCategory ordinal.
    private static final RawAnimation[] CAST_PLAY = {
            play("palm_blast"), play("shoulder_launch"),
            play("beam_brace"), play("shield_raise"),
            play("grapple"), play("slam"), play("scan"),
            play("injector"), play("blink"), play("overdrive"),
            null};
    private static final RawAnimation[] CAST_LOOP = {
            loop("palm_blast"), loop("shoulder_launch"),
            loop("beam_brace"), loop("shield_raise"),
            loop("grapple"), loop("slam"), loop("scan"),
            loop("injector"), loop("blink"), loop("overdrive"),
            null};

    private static RawAnimation play(String name) {
        return RawAnimation.begin().thenPlay(name);
    }

    private static RawAnimation loop(String name) {
        return RawAnimation.begin().thenLoop(name);
    }

    /** Cast controller: part clips only (limbs are Java
     *  pose). STOP when no cast - clips end neutral, so
     *  stopping never snaps a part. */
    public static <T extends software.bernie.geckolib.core.animatable.GeoAnimatable>
    AnimationController<T> castController(T animatable) {
        long[] lastSerial = {0};
        return new AnimationController<>(animatable, "cast", 4, state -> {
            int cat = SuitRenderContext.castCategoryOrdinal;
            if (cat < 0 || cat >= CAST_PLAY.length
                    || CAST_PLAY[cat] == null
                    || SuitRenderContext.assembling()
                    || SuitRenderContext.folding) {
                return PlayState.STOP;
            }
            if (SuitRenderContext.castSerial != lastSerial[0]) {
                lastSerial[0] = SuitRenderContext.castSerial;
                state.getController().forceAnimationReset();
            }
            return state.setAndContinue(
                    SuitRenderContext.castLoop
                            ? CAST_LOOP[cat] : CAST_PLAY[cat]);
        });
    }

    /** Faceplate controller: only animates on a real change.
     *  Never-touched + closed = STOP (bone stays in its
     *  modelled closed pose, no close animation on spawn). */
    public static <T extends software.bernie.geckolib.core.animatable.GeoAnimatable>
    AnimationController<T> faceplateController(T animatable) {
        return new AnimationController<>(animatable, "faceplate", 3, state -> {
            if (SuitRenderContext.faceplateOpen) {
                return state.setAndContinue(FACEPLATE_OPEN);
            }
            if (SuitRenderContext.faceplateTouched) {
                return state.setAndContinue(FACEPLATE_CLOSE);
            }
            return PlayState.STOP;
        });
    }
}
