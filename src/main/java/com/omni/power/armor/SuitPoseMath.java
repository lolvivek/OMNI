package com.omni.power.armor;

/**
 * Pure suit pose maths (no Minecraft imports) so headless
 * tests can pin the shapes: confident heroic stance, heavy
 * walk, flight plank, cast clips, dead-suit sag.
 * client/SuitPoseClient applies these to the vanilla player
 * model AFTER vanilla setupAnim (from CastLayer, the first
 * render layer) - applying them in RenderPlayerEvent.Pre
 * was the 2026-12-25 proof bug: setupAnim runs after Pre
 * and overwrote every rotation, so arms never raised.
 *
 * Rotation conventions (vanilla model parts; suit bones
 * bipedHead/bipedBody/bipedRightArm/... are sibling roots,
 * so body pitch does NOT carry head/arms/legs - dev6
 * flight therefore pitches the WHOLE figure once at
 * PoseStack level around the pelvis, and local joints
 * below are small relative pose only):
 *   arm/leg xRot 0 = hanging down, negative = forward/up
 *     (-1.52 straight forward, -2.55 overhead),
 *     positive = backward (+0.55 hard clamp on ground).
 *   body xRot positive = hunch/lean forward (vanilla crouch
 *     is +0.5), negative = arch back, chest lifted/out.
 *   head xRot positive = look down, negative = chin up.
 *   zRot outward: right arm/leg POSITIVE, left NEGATIVE
 *     (vanilla setupAnim idle sway: rightArm.zRot =
 *     +0.05..0.10, leftArm.zRot = -0.05..-0.10). Dev6
 *     gate proof: the old reversed sign rotated suit
 *     legs/arms INWARD (feet together) while flame
 *     anchors abducted outward - cones outside boots.
 * Arms/legs are rigid segments (vanilla model + suit geo).
 * Owner target (2026-12-25 22:05, corrected): idle arms
 * STRAIGHT down at the sides, near-vertical, parallel to
 * the torso, elbows straight, fists at sides - like the
 * faceplate-open suit screenshot. Diagonal arms only
 * during cast/flight/walk swing. No elbow-bend geometry.
 *
 * Stance intent: chest arched out, chin level/up, wide
 * planted legs - but idle ARMS STRAIGHT DOWN at the sides
 * (owner target screenshot 2026-12-25 22:05; the 21deg
 * diagonal A-stance was rejected). The ONLY slumped pose
 * is the dead suit (power empty).
 */
public final class SuitPoseMath {
    private SuitPoseMath() {}

    // ---------- Idle stance: straight arms (radians) ----------
    /** Idle arm abduction: 0.07 rad = 4deg - straight down
     *  at the sides with a natural small gap (pauldron width
     *  provides the clearance). Dev4 shipped 21.2deg diagonal
     *  and the owner rejected it vs the straight-arm target
     *  screenshot (2026-12-25 22:05). Never diagonal at idle. */
    public static final float STANCE_ARM_OUT_Z = 0.0f;
    /** Idle arm pitch: -0.04 rad = -2.3deg, essentially
     *  hanging straight with fists at the sides (dev4's
     *  -15.5deg fist-forward read as diagonal/ready). */
    public static final float STANCE_ARM_READY_X = 0.0f;
    /** Contrapposto asymmetry: right fist a touch more
     *  forward, left a touch back, so idle is not a
     *  mirrored mannequin. Applied +/- around READY_X. */
    public static final float STANCE_ARM_ASYM_X = 0.0f;
    /** Leg spread: 0.135 rad = 7.7deg per leg (15.5deg
     *  total), feet clearly apart and planted. More than
     *  ~9deg stands on the boot edge (rigid leg, no ankle). */
    public static final float STANCE_LEG_OUT_Z = 0.0f;
    /** Idle stagger: left foot forward, right back, 5.7deg
     *  each - soft-knee / weight-shift read. */
    public static final float STANCE_LEG_STAGGER_X = 0.0f;
    /** Chest out: NEGATIVE body pitch arches the torso
     *  back and lifts the chest plate (-4.3deg). The old
     *  +0.07 was a hunch. Never positive in stance. */
    public static final float STANCE_CHEST_X = 0.0f;
    /** Chin level/slightly up: -3.2deg offset on top of the
     *  player's own look pitch (aim still wins when they
     *  deliberately look up/down). Never positive. */
    public static final float STANCE_HEAD_X = 0.0f;
    /** Contrapposto torso twist (shoulders vs hips) and
     *  slight list toward the weight leg, idle only. Head
     *  counter-rotates so the gaze stays straight. */
    public static final float STANCE_BODY_YAW_Y = 0.0f;
    public static final float STANCE_BODY_LIST_Z = 0.0f;
    /** Breathing sway amplitudes (subtle, ~3.5s period in
     *  SuitPoseClient): chest rise, arm settle lagging it,
     *  chin micro-lift. */
    public static final float BREATHE_CHEST_X = 0.0f;
    public static final float BREATHE_ARM_Z = 0.0f;
    public static final float BREATHE_HEAD_X = 0.0f;

    /** Idle arm abduction (straight down, see above). The
     *  gait has its own wider pump abduction below; idle
     *  must never inherit it (straight-idle owner target). */
    public static float stanceArmOutZ() {
        return STANCE_ARM_OUT_Z;
    }

    /** Idle leg spread (planted stance). Gait narrows it
     *  via gaitLegOutZ so the stride does not waddle. */
    public static float stanceLegOutZ() {
        return STANCE_LEG_OUT_Z;
    }

    // ---------- Run gait (dev12 remake) ----------
    // Owner video: running read floaty/bobbing with stiff
    // arms. Causes in the old code: (1) walkSpeed saturated
    // at 1 for BOTH walk and sprint, so sprint posed exactly
    // like walk with no lean; (2) vanilla arm swing amplified
    // x1.55 then hard-clamped at +0.55 back, truncating half
    // the cycle into a stiff asymmetric flap; (3) the GeckoLib
    // walk clip bobbed armorBody/pods vertically on a fixed
    // 0.8s timer unrelated to stride phase (suit-only bob =
    // float + plate separation); (4) torso dip peaked at
    // mid-swing (passing), not at foot plant.
    // Remake: ONE procedural stride phase integrated from
    // actual ground speed (SuitPoseClient), limbs overridden
    // absolutely and blended in by gait weight, idle untouched
    // at weight 0. Phase theta: left foot plants at theta=0
    // (mod 2pi), right foot at theta=pi; left leg forward =
    // xRot negative, right arm forward at the same instant
    // (counter-phase pump). sprintW 0=walk, 1=sprint blends
    // every parameter, so walk and sprint are distinct poses
    // with no pop between them. All angles radians.
    /** Reference ground speeds (blocks/sec): vanilla walk /
     *  sprint. Cadence and amplitude scale around these, so
     *  suit speed passives visibly quicken/lengthen stride. */
    public static final float GAIT_WALK_SPEED = 4.3f;
    public static final float GAIT_SPRINT_SPEED = 5.6f;
    /** Cadence at reference speed, steps/sec (2 per cycle).
     *  Heavy suit: a touch under human sprint cadence, the
     *  stride length carries the speed instead. */
    public static final float GAIT_WALK_STEPS = 1.85f;
    public static final float GAIT_SPRINT_STEPS = 2.65f;
    /** Root forward lean (whole figure about pelvis, the
     *  flight transform reused): walk 3deg, sprint 9deg.
     *  Local torso pitch adds on top (below), head counters
     *  most of the sum so the gaze stays level/stable. */
    public static final float GAIT_ROOT_LEAN_WALK = 0.0f;
    public static final float GAIT_ROOT_LEAN_SPRINT = 0.0f;
    /** Local torso pitch relative root: walk +3.4deg (total
     *  ~6.5deg with root), sprint +9deg (total ~18deg -
     *  charging, feared; chest plate still overlaps hips
     *  because root carries the pelvis with it). */
    public static final float GAIT_TORSO_X_WALK = 0.0f;
    public static final float GAIT_TORSO_X_SPRINT = 0.0f;
    /** Leg swing amplitude / centre bias: walk front -43deg
     *  back +46deg, sprint front -55deg back +64deg. Bias
     *  positive = drive leg extends further behind than the
     *  reach leg goes forward (push-off power read). Less
     *  than vanilla's +-69/80deg scissor on purpose: lean,
     *  twist, pump and plant dust sell the mass instead. */
    public static final float GAIT_LEG_AMP_WALK = 0.78f;
    public static final float GAIT_LEG_AMP_SPRINT = 1.04f;
    public static final float GAIT_LEG_MID_WALK = 0.0f;
    public static final float GAIT_LEG_MID_SPRINT = 0.0f;
    /** Arm pump amplitude / centre: walk fist -25..+19deg,
     *  sprint -38..+25deg. Forward-biased centre, back swing
     *  stays well inside the +31.5deg clamp - no truncation,
     *  no stiff flap. Rigid arm (no elbow bone): the pump
     *  reads through amplitude + inward fist turn + pauldron
     *  abduction, not a fake elbow. */
    public static final float GAIT_ARM_AMP_WALK = 0.38f;
    public static final float GAIT_ARM_AMP_SPRINT = 0.55f;
    public static final float GAIT_ARM_MID_WALK = 0.0f;
    public static final float GAIT_ARM_MID_SPRINT = 0.0f;
    /** Shoulder counter-yaw vs hips: walk 5.7deg, sprint
     *  9.7deg peak. Head counter-yaws 85% (stable gaze). */
    public static final float GAIT_TWIST_WALK = 0.0f;
    public static final float GAIT_TWIST_SPRINT = 0.0f;
    /** Torso roll toward the planted leg: walk 4deg, sprint
     *  5.7deg peak, phase-locked cos(theta). */
    public static final float GAIT_ROLL_WALK = 0.0f;
    public static final float GAIT_ROLL_SPRINT = 0.0f;
    /** Plant dip (extra torso pitch at foot strike, twice
     *  per cycle): walk 1.4deg, sprint 2.6deg. Peaks AT the
     *  plant (theta=0/pi) with the dust + hydraulic step,
     *  never mid-swing. Head counters 70%. */
    public static final float GAIT_DIP_WALK = 0.0f;
    public static final float GAIT_DIP_SPRINT = 0.0f;
    /** Arm abduction while pumping: walk 5.2deg, sprint
     *  7.5deg - pauldrons clear the torso, fists stay tight
     *  to the body line (clenched, not flapping out). */
    public static final float GAIT_ARM_OUT_WALK = 0.0f;
    public static final float GAIT_ARM_OUT_SPRINT = 0.0f;
    /** Leg abduction in stride: walk 4deg, sprint 2.9deg. */
    public static final float GAIT_LEG_OUT_WALK = 0.0f;
    public static final float GAIT_LEG_OUT_SPRINT = 0.0f;
    /** Inward fist turn (arm yRot magnitude at full forward
     *  pump): knuckles roll in/down, gauntlet clenched read.
     *  No finger bones exist; palm scale in the GeckoLib
     *  walk/run clips (0.92/0.88) completes it. */
    public static final float GAIT_FIST_TURN_WALK = 0.0f;
    public static final float GAIT_FIST_TURN_SPRINT = 0.0f;

    private static float gaitLerp(float walk, float sprint,
                                  float sprintW) {
        return lerp(walk, sprint, clamp01(sprintW));
    }

    /** Sprint blend target from ground speed + sprint flag.
     *  Flag is primary (synced for other players); speed
     *  alone past ~5.6 also counts so boosted suits and
     *  flag-sync lag still read as sprint, never a pop. */
    public static float sprintWeightTarget(float speedMps,
                                           boolean sprinting) {
        float bySpeed = smooth(clamp01(
                (speedMps - 4.75f) / 0.85f));
        float byFlag = sprinting && speedMps > 4.35f ? 1f : 0f;
        return Math.max(bySpeed, byFlag);
    }

    /** Gait blend target from ground speed: still/slow
     *  shuffle stays idle stance, full gait by brisk walk.
     *  Caller smooths (tau ~0.09 in / 0.14 out) and gates
     *  grounded/airborne; this is the speed shape only. */
    public static float gaitWeightTarget(float speedMps) {
        return smooth(clamp01((speedMps - 0.55f) / 1.65f));
    }

    /** Cadence steps/sec: base by sprintW, scaled by actual
     *  speed vs reference (clamped 0.55..1.35) so slow walk
     *  strides slow and speed-passive sprint strides fast.
     *  Phase rate = pi * this (half cycle per step). */
    public static float strideStepsPerSec(float speedMps,
                                          float sprintW) {
        float base = gaitLerp(GAIT_WALK_STEPS,
                GAIT_SPRINT_STEPS, sprintW);
        float ref = gaitLerp(GAIT_WALK_SPEED,
                GAIT_SPRINT_SPEED, sprintW);
        float ratio = clamp(speedMps / ref, 0.55f, 1.35f);
        return base * ratio;
    }

    /** Stride waveform: tanh-flattened cosine. Extremes
     *  dwell (foot planted / drive extended) and the swing-
     *  through is quick - the opposite of floaty sine scissor.
     *  Flattening grows with sprintW. Input cos(theta). */
    public static float gaitShape(float cosTheta,
                                  float sprintW) {
        float a = gaitLerp(0.35f, 0.60f, sprintW);
        return (float) (Math.tanh(a * cosTheta)
                / Math.tanh(a));
    }

    /** Leg pitch target. Left leg forward at theta=0,
     *  right leg forward at theta=pi. ampScale lets caller
     *  shrink stride (backpedal, dead suit) without touching
     *  phase or cadence. */
    public static float gaitLegX(boolean right, float phase,
                                 float sprintW, float ampScale) {
        float amp = gaitLerp(GAIT_LEG_AMP_WALK,
                GAIT_LEG_AMP_SPRINT, sprintW) * ampScale;
        float mid = gaitLerp(GAIT_LEG_MID_WALK,
                GAIT_LEG_MID_SPRINT, sprintW);
        float shaped = gaitShape((float) Math.cos(phase),
                sprintW);
        return mid + (right ? amp : -amp) * shaped;
    }

    /** Arm pump pitch target, counter-phase to same-side
     *  leg: right fist forward when left leg plants. */
    public static float gaitArmX(boolean right, float phase,
                                 float sprintW, float ampScale) {
        float amp = gaitLerp(GAIT_ARM_AMP_WALK,
                GAIT_ARM_AMP_SPRINT, sprintW) * ampScale;
        float mid = gaitLerp(GAIT_ARM_MID_WALK,
                GAIT_ARM_MID_SPRINT, sprintW);
        float shaped = gaitShape((float) Math.cos(phase),
                sprintW);
        return mid + (right ? -amp : amp) * shaped;
    }

    public static float gaitRootLean(float sprintW) {
        return gaitLerp(GAIT_ROOT_LEAN_WALK,
                GAIT_ROOT_LEAN_SPRINT, sprintW);
    }

    public static float gaitTorsoX(float sprintW) {
        return gaitLerp(GAIT_TORSO_X_WALK,
                GAIT_TORSO_X_SPRINT, sprintW);
    }

    /** Shoulder twist, sin(theta): right shoulder forward
     *  as the left foot plants (theta=0 crossing). */
    public static float gaitTwist(float phase, float sprintW) {
        return (float) Math.sin(phase) * gaitLerp(
                GAIT_TWIST_WALK, GAIT_TWIST_SPRINT, sprintW);
    }

    /** Roll toward planted leg, cos(theta) (left plant at
     *  theta=0 rolls one way, right plant the other). */
    public static float gaitRoll(float phase, float sprintW) {
        return (float) Math.cos(phase) * gaitLerp(
                GAIT_ROLL_WALK, GAIT_ROLL_SPRINT, sprintW);
    }

    /** Plant dip: (0.5+0.5cos2theta)^1.5 peaks exactly at
     *  theta=0/pi (foot strike), zero at passing. */
    public static float gaitDip(float phase, float sprintW) {
        float u = 0.5f + 0.5f
                * (float) Math.cos(2f * phase);
        return (float) Math.pow(u, 1.5) * gaitLerp(
                GAIT_DIP_WALK, GAIT_DIP_SPRINT, sprintW);
    }

    public static float gaitArmOutZ(float sprintW) {
        return gaitLerp(GAIT_ARM_OUT_WALK,
                GAIT_ARM_OUT_SPRINT, sprintW);
    }

    public static float gaitLegOutZ(float sprintW) {
        return gaitLerp(GAIT_LEG_OUT_WALK,
                GAIT_LEG_OUT_SPRINT, sprintW);
    }

    /** Fist-turn magnitude for one arm: grows as that fist
     *  pumps forward (armX negative), releases on back
     *  swing. Caller applies sign (right -, left +... see
     *  SuitPoseClient: yRot turns fist across the body). */
    public static float gaitFistTurn(float armX, float sprintW) {
        float fwd = clamp01(-armX / 0.65f);
        return fwd * gaitLerp(GAIT_FIST_TURN_WALK,
                GAIT_FIST_TURN_SPRINT, sprintW);
    }

    /** Foot-plant counter: increments at every theta=k*pi.
     *  Crossing into an even index = left plant, odd =
     *  right plant. ONE definition shared by pose dip,
     *  foot dust and the hydraulic step sound hook so all
     *  three land on the same frame/tick. */
    public static long plantIndex(float phase) {
        return (long) Math.floor(phase / Math.PI);
    }

    public static boolean plantIsLeft(long plantIndex) {
        return (plantIndex & 1L) == 0L;
    }

    /** Stance weight: full on ground, fades out into flight,
     *  off while crouching/swimming/riding/elytra/sleeping
     *  (the vanilla pose owns those - stance must not fight
     *  a crouch, a swim stroke, or a horse). */
    public static float stanceWeight(float flyBlend,
                                     boolean crouching,
                                     boolean blockedPose) {
        if (crouching || blockedPose) return 0f;
        return clamp01(1f - flyBlend);
    }

    // ---------- Flight: whole-body root + local joints ----------
    // Dev6 (docs/reference-research/FLIGHT_MOVEMENT.md): ONE
    // root transform pitches/rolls/yaws the whole figure
    // around the pelvis (SuitPoseClient, RenderPlayerEvent
    // Pre/Post PoseStack), local joints only add small
    // relative pose. The dev5 code pitched sibling-root
    // parts separately around neck/shoulders/hips, which
    // mathematically opened waist/neck/hip gaps.
    //
    // Root frame (entity-local, origin at feet):
    //   +X = character LEFT, +Y = up, +Z = forward.
    //   pitch + = head forward toward prone (0 upright,
    //     ~70deg cruise plank, cap 82deg, never flat).
    //   roll  + = bank right (right shoulder drops).
    //   yawOff + = body turned LEFT of its body-yaw heading
    //     (velocity slip, clamp +-18deg).
    // Local joint xRot keeps the vanilla/suit convention:
    //   arm/leg + = trail back, - = forward/up;
    //   body + = hunch, - = chest arch; head + = look down.
    // Local zRot abduction magnitude is quoted positive;
    // applied sign is vanilla: right outward POSITIVE,
    // left outward NEGATIVE (see class comment - the
    // reversed sign put feet together in dev6 proof).

    /** Root pivot: pelvis/COM (0,15,0)u, never the neck. */
    public static final float PELVIS_Y = 15f / 16f;
    /** Hip pivot default (classic adult template):
     *  x +-3.6u, y 17.7u. Per-design: anchors table. */
    public static final float HIP_X = 2.9f / 16f;
    public static final float HIP_Y = 13.9f / 16f;
    // Boot sole anchor contract, reconciled EXACTLY with
    // tools/make_suits.py ANATOMY/BUILDS + regenerated geo
    // (dev6 integration gate, verified cube-by-cube in all
    // the geo files): sole cube centre is (+-lc, 0.3, -0.95)u
    // in GEO space (front = -Z), sole size (lw-0.3) x 0.6 x
    // min(ld+2.2, 8.4), bottom plane y=0, glow nozzle throat
    // centred at the same x/z with bottom y=-0.03u. Entity-
    // local space here is +X left / +Z FORWARD, so the geo
    // z=-0.95 (toe-side of the ankle, centre of the short
    // foot) becomes BOOT_SOLE_Z = +0.95/16 - the pre-gate
    // -0.7/16 sat 1.65u (0.103 block) heel-side of the
    // nozzle, i.e. fire beside/behind the sole centre.
    // Dev15: one uniform classic template for all 21
    // models, sole centre x = 3.6u. Design render scale
    // (SuitDesign.scaleWidth/Height, 1.00) is applied in
    // bootSoleLocal, NOT baked into this value.
    public static final float BOOT_SOLE_X = 2.9f / 16f;

    /**
     * Geometry anchors: ONE uniform sleek set for the 20
     * non-hero MODEL designs, ONE hero set (vanilla
     * proportions) for MODEL03 + pack models, keyed
     * by SuitDesign.hero (zero per-design anchors).
     * soleX/soleZ/hipX/hipY are blocks (entity-local, +Z
     * forward: geo sole centre (+-sole_x, sole_h/2, -1.1)u
     * becomes flame anchor z +1.1/16, soleY = sole_h/2 in
     * geo units); soleW/H/D, shoulder, headPivotY, palm
     * and preview span are geo units. fpScale is the
     * first-person gauntlet scale (smaller by class so the
     * bigger palm never reads as a cannon slab).
     * Internal design ids only; display names never appear
     * here (presentation, not identity). No per-design
     * special cases anywhere else: preview/hand/flame all
     * read this table.
     */
    public record SuitAnchors(float soleX, float soleY,
            float soleZ, float soleW, float soleH, float soleD,
            float hipX, float hipY, float shoulderX,
            float shoulderY, float headPivotY, float palmX,
            float palmY, float palmZ, float fpScale,
            float flameScale, float previewWidth,
            boolean adultTemplate) {}

    /** Every design is on the adult template (dev15)
     *  (geometry in final units, scale exactly 1.00/1.00). */
    public static boolean adultTemplate(SuitDesign design) {
        return design != null && design.scaleWidth == 1.0f
                && design.scaleHeight == 1.0f;
    }

    public static SuitAnchors anchorsForDesign(
            SuitDesign design) {
        // Dev15 uniform video-sleek anchors for ALL 21 models
        // (and the null fallback): sole (3.6/16, 0.35,
        // 1.1/16) size 5.6x0.7x8.6, hip (3.6/16, 17.7/16),
        // shoulder (9.8, 27.4), head pivot 29.7, palm
        // (9.8, 14.2, -3.15), fpScale 0.48, flameScale
        // 1.12, previewWidth 25.83/16, adult template.
        // Record order: soleX, soleY, soleZ, soleW, soleH,
        // soleD, hipX, hipY, shoulderX, shoulderY,
        // headPivotY, palmX, palmY, palmZ, fpScale,
        // flameScale, previewWidth, adultTemplate.
        if (design != null && design.hero) {
            // HERO models (MODEL03 + pack models):
            // vanilla player proportions. Slim-arm skins
            // centre the palm at |x| 5.5 (arm spans 4..7),
            // classic at 6 (arm spans 4..8, dev44 fit fix).
            boolean slim = design.build
                    == SuitDesign.Build.SLIM;
            float palmX = slim ? 5.5f : 6f;
            return new SuitAnchors(1.9f / 16f, 0.24f,
                    0.78f / 16f, 3.5f, 0.48f, 7.25f,
                    1.9f / 16f, 12f / 16f, 5f, 22f, 24f,
                    palmX, 10.5f, -2.2f, 0.42f, 0.8f,
                    (slim ? 15f : 17.7f) / 16f, false);
        }
        return new SuitAnchors(2.9f / 16f, 0.35f,
                0.9f / 16f, 4.9f, 0.7f, 7.8f,
                2.9f / 16f, 13.9f / 16f, 7.4f, 26.0f, 28.6f,
                7.4f, 14.6f, -2.7f, 0.48f, 0.92f,
                19.8f / 16f, true);
    }

    public static SuitAnchors anchorsForDesignId(String id) {
        return anchorsForDesign(SuitDesign.byId(id));
    }

    /** Boot sole centre |x| in blocks for a design id. */
    public static float bootSoleXForDesign(String designId) {
        return anchorsForDesignId(designId).soleX();
    }

    public static float bootSoleZForDesign(String designId) {
        return anchorsForDesignId(designId).soleZ();
    }

    public static float hipXForDesign(String designId) {
        return anchorsForDesignId(designId).hipX();
    }

    public static float hipYForDesign(String designId) {
        return anchorsForDesignId(designId).hipY();
    }

    /** Sole bottom plane y=0u (nozzle throat bottom is
     *  -0.03u; SuitFlames embeds the cone root 0.04 block
     *  up-axis from this anchor, inside the housing). */
    public static final float BOOT_SOLE_Y = 0f;
    /** +0.95u forward of the ankle = sole/nozzle centre
     *  (geo z=-0.95, front=-Z there, +Z forward here). */
    public static final float BOOT_SOLE_Z = 0.9f / 16f;

    public enum FlightState {
        GROUNDED, TAKEOFF, HOVER, TRANSITION, CRUISE,
        AFTERBURNER, BRAKE, DESCEND, LANDING
    }

    /** Hover root pitch: chest up, -3..+5deg band. */
    public static final float HOVER_PITCH = -0.035f;
    /** Approved concept panels (dev30, tune HERE):
     *  HOVER root -2deg upright, legs down parallel, arms
     *  out 38deg palms down, sole+palm jets parallel down.
     *  CRUISE root 52deg bend toward travel (panel 02
     *  diagonal lean, NOT near-flat), legs together in the
     *  body line, arms swept back 30deg, sole jets only.
     *  AFTERBURNER root 90deg completely flat arrow head
     *  forward (panel 03), legs together, arms back 31deg
     *  along the body, dense sole+palm jets trailing.
     *  Dive may overshoot to 93deg so the body axis can
     *  align with a steep descent instead of fighting it. */
    public static final float MAX_CRUISE_PITCH = 1.02f;
    public static final float BURN_PITCH = 1.57f;
    public static final float MAX_FLIGHT_PITCH = 1.62f;
    public static final float MIN_FLIGHT_PITCH = -0.10f;
    /** Brake flare root pitch: upright 12deg, chest to travel. */
    public static final float BRAKE_PITCH = 0.21f;
    /** Descend root pitch: slight forward lean 6deg. */
    public static final float DESCEND_PITCH = 0.10f;
    /** Bank caps: 38deg cruise, 48deg afterburner turn. */
    public static final float MAX_BANK = 0.66f;
    public static final float MAX_BANK_BURN = 0.84f;
    /** Velocity slip clamp +-18deg. */
    public static final float MAX_SLIP = 0.31f;

    /** Speed norm s = smoothstep(0.08, 0.46, effSpeed),
     *  blocks/tick; vertical counts 85% (dive/climb). */
    public static float flightSpeedNorm(double horizSpeed,
                                        double vertSpeed) {
        double eff = Math.max(horizSpeed,
                Math.abs(vertSpeed) * 0.85);
        float t = clamp01((float) ((eff - 0.08) / 0.28)); // dev29 cruise plank at normal W speed
        return smooth(t);
    }

    public static boolean isAfterburnerSpeed(double horizSpeed) {
        return horizSpeed >= 0.82;
    }

    /**
     * Root pitch target (spec section 4):
     * P = clamp(lerp(-2deg, 73deg, s) - 0.6*phi*s
     *     + accelLean + aimLean, -6deg, 82deg),
     * phi = flight-path angle atan2(vy, horizSpeed).
     * Afterburner +8deg before clamp. Aim lean max +-8deg
     * and only once moving (s>0.3): looking down in hover
     * must not hunch the suit. Brake/descend/takeoff/
     * landing weights then pull P to their state pose.
     * accelForward: blocks/tick per second (smoothed).
     */
    public static float pitchTarget(float speedNorm,
            double horizSpeed, double vy, float lookPitchRad,
            float burnW, float brakeW, float descendW,
            float crouchW, float thrustW, float landW,
            float accelForward) {
        float s = clamp01(speedNorm);
        // Flight-path angle: + climb, - dive. The body
        // BENDS toward the velocity vector: cruise pitch
        // is the speed plank rotated by -0.85*phi, so a
        // 45deg climb reads ~35deg root pitch (body axis
        // near the climb line) and a 45deg dive steepens
        // past horizontal, instead of the old -0.6*phi
        // leaving the suit visibly off its travel line.
        double phi = Math.atan2(vy, Math.max(0.001, horizSpeed));
        float p = lerp(HOVER_PITCH, MAX_CRUISE_PITCH, s)
                - (float) (0.85 * phi) * s;
        // Accel/aim lean are seasoning only, capped small:
        // at the old caps mouse flicks and packet velocity
        // steps visibly rocked the root (jitter).
        p += clamp(accelForward * 0.10f, -0.06f, 0.08f);
        float aimW = smooth(clamp01((s - 0.3f) / 0.4f));
        p += clamp(lookPitchRad * 0.14f, -0.10f, 0.10f) * aimW;
        p = clamp(p, MIN_FLIGHT_PITCH, MAX_FLIGHT_PITCH);
        // Afterburner FORCES the flat arrow: pitch lerps
        // to BURN_PITCH rotated by the flight path (level
        // burn = 90deg completely flat, climbing burn tilts
        // up the climb line, diving burn points down it).
        // Full weight: accel/aim noise must never leave
        // the arrow a few degrees off flat (owner video).
        float burnTarget = clamp(BURN_PITCH
                - (float) (0.85 * phi),
                MIN_FLIGHT_PITCH, MAX_FLIGHT_PITCH);
        p = lerp(p, burnTarget, clamp01(burnW));
        // State poses override the velocity plank.
        p = lerp(p, DESCEND_PITCH, clamp01(descendW) * 0.85f);
        p = lerp(p, BRAKE_PITCH, clamp01(brakeW));
        p = lerp(p, 0.17f, clamp01(crouchW));   // load +10deg
        p = lerp(p, -0.07f, clamp01(thrustW) * 0.8f); // liftoff arch
        p = lerp(p, 0.31f, clamp01(landW));     // absorb +18deg
        return clamp(p, -0.16f, MAX_FLIGHT_PITCH);
    }

    /**
     * Root roll target: 65% lateral-acceleration bank
     * atan2(aLeft*400, 9.8) (aLeft blocks/tick^2 -> m/s^2;
     * accelerating left = bank left = roll negative) +
     * 35% yaw-rate bank (turning right, yawRate>0, banks
     * right), plus strafe lean toward lateral velocity.
     * Brake/landing decay roll to level.
     */
    public static float rollTarget(float yawRateDegPerSec,
            float accelLeftPerTick2, double velLeft,
            float speedNorm, float burnW, float brakeW,
            float landW) {
        float cap = lerp(MAX_BANK, MAX_BANK_BURN, clamp01(burnW));
        float accelBank = (float) -Math.atan2(
                accelLeftPerTick2 * 400.0, 9.8);
        float yawBank = clamp(yawRateDegPerSec * 0.013f,
                -cap, cap);
        float moveW = 0.35f + 0.65f * clamp01(speedNorm);
        // Dev21: yaw-rate share up (0.30 -> 0.35) so the
        // suit banks INTO a turn as the mouse moves, not
        // only after lateral acceleration builds.
        float roll = (0.65f * accelBank + 0.35f * yawBank)
                * moveW;
        roll -= clamp((float) velLeft * 0.55f, -0.28f, 0.28f);
        roll *= (1f - 0.75f * clamp01(brakeW))
                * (1f - 0.85f * clamp01(landW));
        return clamp(roll, -cap, cap);
    }

    /** Root yaw slip: torso yaws toward velocity heading.
     *  headingErrRad + = velocity heading right of body,
     *  so slip (positive = turned left) is negative. */
    public static float yawOffTarget(float headingErrRad,
            float yawRateDegPerSec, float speedNorm) {
        float slip = clamp(-headingErrRad * 0.45f,
                -MAX_SLIP, MAX_SLIP) * clamp01(speedNorm);
        slip += clamp(-yawRateDegPerSec * 0.0016f,
                -0.12f, 0.12f);
        return clamp(slip, -MAX_SLIP, MAX_SLIP);
    }

    /** State classification (targets only; continuous
     *  weights drive the pose so nothing pops). Ages in
     *  seconds; landImpact = downward speed at touchdown. */
    public static FlightState classify(boolean flying,
            boolean afterburning, boolean braking,
            boolean onGround, float speedNorm, double vy,
            float takeoffAgeSec, float landAgeSec,
            float landImpact, float sinceFlightSec) {
        if (onGround && landAgeSec < 0.8f && landImpact > 0.14f) {
            return FlightState.LANDING;
        }
        if (!flying) {
            return !onGround && vy < -0.30 && sinceFlightSec < 1.5f
                    ? FlightState.DESCEND : FlightState.GROUNDED;
        }
        if (takeoffAgeSec < 0.55f) return FlightState.TAKEOFF;
        if (braking) return FlightState.BRAKE;
        if (afterburning) return FlightState.AFTERBURNER;
        if (vy < -0.14 && speedNorm < 0.45f) {
            return FlightState.DESCEND;
        }
        if (speedNorm < 0.35f) return FlightState.HOVER;
        if (speedNorm < 0.80f) return FlightState.TRANSITION;
        return FlightState.CRUISE;
    }

    // ---- Local joint targets (relative to root) ----
    // Weights: cruiseW 0 hover..1 cruise, burn/brake/
    // descend/crouch/thrust/land 0..1 state envelopes.
    // Rigid limbs (no elbow/knee bones yet): shoulder
    // sweep is therefore smaller than the spec's anatomical
    // Sh+62deg - local 0 already lies along the plank, so
    // +22..32deg puts fists past the hip line, palms back.

    /** Arm pitch: hover +12deg stabiliser, cruise swept
     *  +30deg, burn +31deg tucked, brake -28deg air-brake
     *  palms forward, descend hover-wider, takeoff crouch
     *  hands down/back then thrust press, landing balance. */
    public static float relArmX(float cruiseW, float burnW,
            float brakeW, float descendW, float crouchW,
            float thrustW, float landW) {
        float x = lerp(0.21f, 0.52f, clamp01(cruiseW));
        x = lerp(x, 0.55f, clamp01(burnW));
        x = lerp(x, 0.17f, clamp01(descendW) * 0.7f);
        x = lerp(x, -0.49f, clamp01(brakeW));
        x = lerp(x, 0.31f, clamp01(crouchW));
        x = lerp(x, 0.45f, clamp01(thrustW) * 0.8f);
        x = lerp(x, 0.28f, clamp01(landW));
        return x;
    }

    /** Arm abduction magnitude: hover 38deg teepee, cruise
     *  10deg, burn 6deg, brake 38deg air-brake, descend
     *  38deg, landing 34deg -> idle 4deg as weights decay. */
    public static float relArmOutZ(float cruiseW, float burnW,
            float brakeW, float descendW, float crouchW,
            float thrustW, float landW) {
        float z = lerp(0.66f, 0.13f, clamp01(cruiseW));
        z = lerp(z, 0.07f, clamp01(burnW));
        z = lerp(z, 0.66f, clamp01(descendW) * 0.8f);
        z = lerp(z, 0.66f, clamp01(brakeW));
        z = lerp(z, 0.24f, clamp01(crouchW));
        z = lerp(z, 0.52f, clamp01(thrustW) * 0.7f);
        z = lerp(z, 0.59f, clamp01(landW));
        return z;
    }

    /** Leg pitch: hover trail +10deg staggered, cruise
     *  +3deg plank line, burn 0, brake -16deg soles
     *  presented, descend -8deg pre-bent, takeoff crouch
     *  forward then thrust trail, landing absorb step. */
    public static float relLegX(boolean right, float cruiseW,
            float burnW, float brakeW, float descendW,
            float crouchW, float thrustW, float landW) {
        // Dev30: hover legs down parallel (concept panel
        // 01), tiny trail stagger right 3deg / left 2deg;
        // cruise/burn legs together in the body line.
        // Procedural pose is the only flight owner, so jet
        // anchors read these exact angles (no clip blend).
        float x = lerp(right ? 0.05f : 0.035f, 0.10f,
                clamp01(cruiseW));
        x = lerp(x, 0.06f, clamp01(burnW)); // in body line
        x = lerp(x, -0.14f, clamp01(descendW) * 0.8f);
        x = lerp(x, -0.28f, clamp01(brakeW));
        x = lerp(x, right ? -0.35f : -0.26f, clamp01(crouchW));
        x = lerp(x, 0.32f, clamp01(thrustW) * 0.85f);
        x = lerp(x, right ? -0.42f : 0.18f, clamp01(landW));
        return x;
    }

    /** Leg abduction magnitude: hover 4deg (dev19 natural
     *  parallel legs, matches PAL hover clip; jet anchors
     *  on soles), cruise 2deg together, burn 1deg, brake
     *  6deg, descend 5deg, landing 7deg absorb. */
    public static float relLegOutZ(float cruiseW, float burnW,
            float brakeW, float descendW, float crouchW,
            float thrustW, float landW) {
        float z = lerp(0.045f, 0.017f, clamp01(cruiseW)); // parallel/together
        z = lerp(z, 0.01f, clamp01(burnW));
        z = lerp(z, 0.09f, clamp01(descendW) * 0.8f);
        z = lerp(z, 0.105f, clamp01(brakeW));
        z = lerp(z, 0.17f, clamp01(crouchW));
        z = lerp(z, 0.07f, clamp01(thrustW) * 0.7f);
        z = lerp(z, 0.12f, clamp01(landW));
        return z;
    }

    /** Spine differential (torso relative root): hover
     *  arch -6deg, cruise streamline +4deg, brake chest-up
     *  -10deg, crouch coil, landing absorb fold. Small on
     *  purpose: body pivot is the neck, plates must overlap. */
    public static float relTorsoX(float cruiseW, float burnW,
            float brakeW, float descendW, float crouchW,
            float thrustW, float landW) {
        float x = lerp(-0.10f, 0.07f, clamp01(cruiseW));
        x = lerp(x, 0.03f, clamp01(burnW));
        x = lerp(x, -0.17f, clamp01(brakeW));
        x = lerp(x, -0.06f, clamp01(descendW) * 0.6f);
        x = lerp(x, 0.14f, clamp01(crouchW));
        x = lerp(x, -0.08f, clamp01(thrustW) * 0.7f);
        x = lerp(x, 0.16f, clamp01(landW));
        return x;
    }

    /** Head local pitch: counter-pitch -0.78*P (spec
     *  -0.75*P clamp -62..+20deg) plus a damped look
     *  offset so gaze still follows aim; descend looks
     *  down at the landing spot, brake chin up. */
    public static float relHeadX(float rootPitch,
            float lookPitchRad, float brakeW, float descendW,
            float crouchW, float landW) {
        // 0.82 counter-pitch + wider clamp: at the flat
        // 88deg burn plank the head must still come up
        // to look along travel (concept head forward),
        // the old -62deg clamp left it tucked down.
        float x = -0.86f * rootPitch
                + clamp(lookPitchRad, -0.6f, 0.9f) * 0.55f;
        x += 0.20f * clamp01(descendW);
        // Brake flare: chin drops toward travel (matches
        // suit_brake head +10deg), not up.
        x += 0.28f * clamp01(brakeW);
        x += 0.10f * clamp01(crouchW);
        x -= 0.05f * clamp01(landW);
        return clamp(x, -1.25f, 0.72f);
    }

    // ---- First-person vision (dev21, no HUD) ----

    /**
     * Flight FOV offset in degrees, first person with the
     * faceplate closed only (ClientFx gates + smooths it):
     * hover 0 (calm visor), cruise widens ~+3.5deg with
     * speed, afterburner surges to ~+6deg, brake flare
     * narrows ~-1.5deg (focus as the world rushes back),
     * descend neutral. Subtle on purpose: speed feel, not
     * a fisheye, and never enough to fight vanilla sprint
     * FOV. Pure, unit-tested.
     */
    public static float flightFov(float speedNorm, float burnW,
                                  float brakeW) {
        float cruise = smooth(clamp01(
                (clamp01(speedNorm) - 0.30f) / 0.60f));
        float fov = 3.5f * cruise
                + 2.5f * clamp01(burnW)
                - 1.5f * clamp01(brakeW)
                - 1.0f * cruise * clamp01(brakeW);
        return clamp(fov, -2f, 6.5f);
    }

    /**
     * First-person empty-gauntlet drift by flight state,
     * written into out[4] = {outward, up, cameraZ, rotXdeg}
     * (cameraZ + = trail back toward viewer, - = push fwd)
     * (SuitHandRenderer applies it; cast/held-item poses
     * never drift). Hover: palms-down stabiliser read,
     * slightly low/out. Cruise/boost: gauntlets trail to
     * the bottom corners so the centre visor stays clear
     * (arrow arms swept back, seen from inside). Brake:
     * rise + push forward, palms-forward air-brake.
     * Descend: wider, ready to catch the landing.
     */
    public static void fpGauntletDrift(float cruiseW,
            float burnW, float brakeW, float descendW,
            float[] out) {
        float c = clamp01(cruiseW), b = clamp01(burnW);
        float br = clamp01(brakeW), d = clamp01(descendW);
        float hover = (1f - c) * (1f - br);
        out[0] = 0.03f * hover + 0.07f * c + 0.03f * b
                + 0.05f * d - 0.02f * br;
        out[1] = -0.03f * hover - 0.10f * c - 0.04f * b
                + 0.09f * br - 0.02f * d;
        out[2] = 0.02f * hover + 0.06f * c + 0.03f * b
                - 0.10f * br;
        out[3] = 8f * hover + 14f * c + 6f * b
                - 22f * br + 4f * d;
    }

    // ---- Smoothing ----
    /** Frame-rate independent blend factor alpha =
     *  1-exp(-dt/tau). Spec taus: root P 0.18s (spring),
     *  R 0.14s (spring), head 0.10, arms 0.12 (lead torso
     *  by ~60ms), legs 0.20, flame 0.08 on / 0.12 off. */
    public static float alpha(float dtSec, float tauSec) {
        if (dtSec <= 0f) return 0f;
        return 1f - (float) Math.exp(-dtSec / tauSec);
    }

    /** Second-order spring acceleration for root pitch/
     *  roll: stiffness=(1/tau)^2, dampingRatio 0.82-0.9
     *  gives the spec's small overshoot (brake flare 4deg,
     *  roll exit <=3deg) without oscillation. Caller
     *  integrates value/velocity with substeps. */
    public static float springAccel(float value, float vel,
            float target, float tauSec, float dampingRatio) {
        float omega = 1f / tauSec;
        return omega * omega * (target - value)
                - 2f * dampingRatio * omega * vel;
    }

    // ---- Boot anchor / axis / root rotation (pure) ----

    /**
     * Posed boot sole anchor in entity-local space
     * (+X left, +Y up, +Z forward, origin feet), before
     * the root transform. sideSign +1 left / -1 right.
     * Leg local pose rotates the sole offset around the
     * hip pivot exactly as the rigid leg bone does;
     * design scale applies outside bone rotation
     * (GeckoLib withScale), x/z by width, y by height.
     * Acceptance: anchor centred under sole, mirrored
     * L/R, error <0.03 block once BOOT_SOLE_* match the
     * rebuilt boot geometry.
     */
    public static void bootSoleLocal(float sideSign,
            float legRelX, float legOutZ,
            float scaleWidth, float scaleHeight, double[] out) {
        bootSoleLocal(sideSign, legRelX, legOutZ,
                BOOT_SOLE_X, scaleWidth, scaleHeight, out);
    }

    public static void bootSoleLocal(float sideSign,
            float legRelX, float legOutZ, float soleX,
            float scaleWidth, float scaleHeight, double[] out) {
        bootSoleLocal(sideSign, legRelX, legOutZ, soleX,
                BOOT_SOLE_Z, HIP_X, HIP_Y,
                scaleWidth, scaleHeight, out);
    }

    /** Full sole anchor with explicit sole-z / hip pivot
     *  (uniform classic hip; defaults above reproduce the
     *  same maths). */
    public static void bootSoleLocal(float sideSign,
            float legRelX, float legOutZ, float soleX,
            float soleZ, float hipX, float hipY,
            float scaleWidth, float scaleHeight, double[] out) {
        double ox = sideSign * (soleX - hipX);
        double oy = BOOT_SOLE_Y - hipY;
        double oz = soleZ;
        // Rx(legRelX): trail back = sole swings to -Z.
        double cy = Math.cos(legRelX), sy = Math.sin(legRelX);
        double oy1 = oy * cy - oz * sy;
        double oz1 = oy * sy + oz * cy;
        // Rz(side*legOutZ): abduction moves sole outward.
        double phi = sideSign * legOutZ;
        double cz = Math.cos(phi), sz = Math.sin(phi);
        double ox2 = ox * cz - oy1 * sz;
        double oy2 = ox * sz + oy1 * cz;
        out[0] = (sideSign * hipX + ox2) * scaleWidth;
        // GeckoLib GeoArmorRenderer scale origin is at
        // neck height, not feet: preRender applies
        // scale(w,h,w), actuallyRender then translates
        // (0,1.5,0) + scale(-1,-1,1) inside the vanilla
        // (0,-1.501,0) model transform (verified in
        // GeckoLib 4.8.6 bytecode). Uncompensated rendered
        // sole height would be py*h + 1.501 - 1.5h, i.e.
        // tall designs sink 1.5*(h-1) below the feet
        // (h=1.096 would bury the boot 0.144 block).
        // Dev7: SuitLayer lifts the whole suit render by
        // renderLiftY(h) = 1.5*(h-1), planting the sole
        // back at y=0.001 for EVERY design, so the anchor
        // is simply py*h + 0.001. Anchor and rendered sole
        // stay in lockstep; do not change one without the
        // other (TestOmni pins sole y at idle for all 21).
        double soleY = hipY + oy2;
        out[1] = soleY * scaleHeight + 0.001;
        out[2] = oz1 * scaleWidth;
    }

    /**
     * World-up lift SuitLayer must apply to the suit
     * render so the scaled sole stays planted at the feet
     * (see bootSoleLocal): 1.5*(scaleHeight-1) blocks.
     * Zero at h=1 (every dev15 model). In the
     * render-layer PoseStack
     * (vanilla scale(-1,-1,1) already applied, +Y = world
     * DOWN) this is translate(0, -renderLiftY(h), 0).
     * The faceplate-open head redraw rides the same lift
     * so the face stays seated in the scaled helmet.
     */
    public static float renderLiftY(float scaleHeight) {
        return 1.5f * (scaleHeight - 1f);
    }

    /** Boot sole normal (exhaust axis) in entity-local
     *  space before root transform: local -Y of the boot
     *  after leg pose, design-scale distorted, normalised.
     *  Never blended toward the look vector. */
    public static void bootAxisLocal(float sideSign,
            float legRelX, float legOutZ,
            float scaleWidth, float scaleHeight, double[] out) {
        double oy = -1.0, oz = 0.0;
        double cy = Math.cos(legRelX), sy = Math.sin(legRelX);
        double oy1 = oy * cy - oz * sy;
        double oz1 = oy * sy + oz * cy;
        double phi = sideSign * legOutZ;
        double cz = Math.cos(phi), sz = Math.sin(phi);
        double ox2 = -oy1 * sz;
        double oy2 = oy1 * cz;
        out[0] = ox2 * scaleWidth;
        out[1] = oy2 * scaleHeight;
        out[2] = oz1 * scaleWidth;
        normalize(out);
    }

    /**
     * Posed palm anchor in entity-local space, same frame
     * and rotation order as bootSoleLocal: shoulder pivot
     * (+-0.3125, 1.44, 0), rigid arm length 0.70 to the
     * gauntlet palm centre, rotated Rx(armX) then
     * Rz(side*armOutZ). Hover (12deg/32deg) lands at
     * |x|~0.68, y~0.85 - the old hardcoded hover palm -
     * but now the anchor FOLLOWS the arm through cruise
     * sweep, brake flare and burn tuck instead of
     * floating at the hover spot while the hand moved.
     */
    public static void palmLocal(float sideSign, float armX,
            float armOutZ, float scaleWidth,
            float scaleHeight, double[] out) {
        double oy = -0.70, oz = 0.03;
        double cy = Math.cos(armX), sy = Math.sin(armX);
        double oy1 = oy * cy - oz * sy;
        double oz1 = oy * sy + oz * cy;
        double phi = sideSign * armOutZ;
        double cz = Math.cos(phi), sz = Math.sin(phi);
        double ox2 = -oy1 * sz;
        double oy2 = oy1 * cz;
        out[0] = (sideSign * 0.3125 + ox2) * scaleWidth;
        out[1] = (1.44 + oy2) * scaleHeight;
        out[2] = oz1 * scaleWidth;
    }

    /** Palm exhaust axis: local -Y of the posed arm
     *  (palms push along the forearm line), normalised. */
    public static void palmAxisLocal(float sideSign,
            float armX, float armOutZ, float scaleWidth,
            float scaleHeight, double[] out) {
        double oy = -1.0, oz = 0.0;
        double cy = Math.cos(armX), sy = Math.sin(armX);
        double oy1 = oy * cy - oz * sy;
        double oz1 = oy * sy + oz * cy;
        double phi = sideSign * armOutZ;
        double cz = Math.cos(phi), sz = Math.sin(phi);
        out[0] = -oy1 * sz * scaleWidth;
        out[1] = oy1 * cz * scaleHeight;
        out[2] = oz1 * scaleWidth;
        normalize(out);
    }

    /** Gimbal the exhaust axis toward a desired thrust
     *  direction by at most maxRad (spec +-12deg from leg
     *  axis, cruise/afterburner steering read only; brake
     *  and descend use the pure sole normal). Inputs and
     *  out are unit vectors; out may alias axis. */
    public static void gimbalAxis(double[] axis,
            double[] desired, double maxRad, double[] out) {
        double dot = clampD(axis[0] * desired[0]
                + axis[1] * desired[1] + axis[2] * desired[2],
                -1.0, 1.0);
        double angle = Math.acos(dot);
        if (angle < 1e-6 || angle <= maxRad) {
            // Within gimbal range: full desired direction
            // only when caller asked for it via blend;
            // here move at most maxRad toward desired.
            double t = angle < 1e-6 ? 0.0
                    : Math.min(1.0, maxRad / angle);
            slerpUnit(axis, desired, t, out);
            return;
        }
        slerpUnit(axis, desired, maxRad / angle, out);
    }

    private static void slerpUnit(double[] a, double[] b,
                                  double t, double[] out) {
        // True slerp (linear lerp undershoots the angle:
        // 12deg clamp came out 8.7deg in tests).
        double dot = clampD(a[0] * b[0] + a[1] * b[1]
                + a[2] * b[2], -1.0, 1.0);
        double angle = Math.acos(dot);
        if (angle < 1e-9) {
            out[0] = a[0]; out[1] = a[1]; out[2] = a[2];
            return;
        }
        double sin = Math.sin(angle);
        double wa = Math.sin((1.0 - t) * angle) / sin;
        double wb = Math.sin(t * angle) / sin;
        out[0] = a[0] * wa + b[0] * wb;
        out[1] = a[1] * wa + b[1] * wb;
        out[2] = a[2] * wa + b[2] * wb;
    }

    /**
     * Root rotation R = Yaw(-bodyYaw+yawOff) * RollZ(roll)
     * * PitchX(pitch) applied to an entity-local vector,
     * giving the world offset. This is the exact rotation
     * SuitPoseClient builds as a quaternion for the
     * PoseStack, so flames and model cannot disagree.
     * bodyYawRad: Minecraft body yaw (0 = facing +Z).
     */
    public static void rotateWhole(float pitch, float roll,
            float yawOff, double bodyYawRad,
            double x, double y, double z, double[] out) {
        double cp = Math.cos(pitch), sp = Math.sin(pitch);
        double y1 = y * cp - z * sp;
        double z1 = y * sp + z * cp;
        double cr = Math.cos(roll), sr = Math.sin(roll);
        double x2 = x * cr - y1 * sr;
        double y2 = x * sr + y1 * cr;
        double a = -bodyYawRad + yawOff;
        double ca = Math.cos(a), sa = Math.sin(a);
        out[0] = x2 * ca + z1 * sa;
        out[1] = y2;
        out[2] = -x2 * sa + z1 * ca;
    }

    // ---- Flame size by state (spec section 5) ----
    /** Cone length blocks: hover 1.7, cruise 2.05,
     *  afterburner 2.65, brake flare 2.5, descend 1.9,
     *  takeoff thrust 2.2. Dev14 QA: cruise cones read as
     *  oversized solid beams, so cruise/burn shortened
     *  and narrowed (below) with a needle taper and lower
     *  alpha in SuitFlames - two distinct jets, never a
     *  merged skirt. Caller smooths (tau 0.08 on) and
     *  applies spool/landing-cut/low-power factors. */
    public static float flameLength(float cruiseW, float burnW,
            float brakeW, float descendW, float thrustW) {
        float len = lerp(1.70f, 2.05f, clamp01(cruiseW));
        len = lerp(len, 1.90f, clamp01(descendW) * 0.8f);
        len = lerp(len, 2.50f, clamp01(brakeW));
        len = lerp(len, 2.20f, clamp01(thrustW) * 0.85f);
        len = lerp(len, 2.65f, clamp01(burnW));
        return len;
    }

    /** Cone root radius blocks: hover 0.145, cruise
     *  0.125, afterburner 0.105 (narrowest - faster =
     *  tighter jet; dev14 QA solid-beam fix, and dev6
     *  proof: wide boost cones merged into a skirt),
     *  brake 0.185 widest (flare), descend 0.155,
     *  thrust 0.15. Two distinct parallel jets always:
     *  burn diameter x flameScale stays well under sole
     *  separation for every design (TestOmni). */
    public static float flameRadius(float cruiseW, float burnW,
            float brakeW, float descendW, float thrustW) {
        float rad = lerp(0.145f, 0.125f, clamp01(cruiseW));
        rad = lerp(rad, 0.155f, clamp01(descendW) * 0.8f);
        rad = lerp(rad, 0.185f, clamp01(brakeW));
        rad = lerp(rad, 0.15f, clamp01(thrustW) * 0.85f);
        rad = lerp(rad, 0.105f, clamp01(burnW));
        return rad;
    }

    public static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    public static double clampD(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static void normalize(double[] a) {
        double len = Math.sqrt(a[0] * a[0] + a[1] * a[1]
                + a[2] * a[2]);
        if (len < 1e-9) {
            a[0] = 0; a[1] = -1; a[2] = 0;
            return;
        }
        a[0] /= len; a[1] /= len; a[2] /= len;
    }

    // ---------- Dead suit sag (the ONLY slump) ----------
    /** Power empty: torso hunches, head drops, arms hang
     *  tucked, legs merge. Every other pose keeps chest
     *  out / chin up; this contrast is the point. */
    public static final float DEAD_BODY_X = 0.36f;
    public static final float DEAD_HEAD_X = 0.32f;
    public static final float DEAD_ARM_X = 0.20f;
    public static final float DEAD_ARM_OUT_Z = 0.05f;
    public static final float DEAD_LEG_OUT_Z = 0.03f;
    public static final float DEAD_BODY_LIST_Z = 0.04f;

    // ---------- Cast clips ----------
    /** Click-clip duration in ticks per category (the
     *  geo part clip lengths match these roughly). Hold/
     *  channel time is separate: SuitAbility.holdTicks. */
    public static int castDuration(SuitAnimCategory cat) {
        return switch (cat) {
            case PALM_BLAST -> 10;
            case SHOULDER_LAUNCH -> 14;
            case SHIELD_RAISE -> 16;
            case BLINK -> 10;
            case OVERDRIVE -> 16;
            case BEAM_BRACE -> 14;
            case GRAPPLE -> 16;
            case SLAM -> 14;
            case SCAN -> 16;
            case INJECTOR -> 14;
            case NONE -> 0;
        };
    }

    /**
     * Snappy click envelope (dev12 remake). Gameplay is
     * instant, so the visual must catch up fast: 12%
     * anticipation coil (dip -0.22), action snap to an
     * OVERSHOOT peak 1.14 at 32%, follow-through settle
     * to 1.0 by 48%, hold, recover over the last 24%.
     * Old curve peaked at 55% (8-11t late = cheap/laggy).
     * t = age/duration 0..1.
     */
    public static float envelope(float t) {
        if (t <= 0f || t >= 1f) return 0f;
        if (t < 0.12f) return -0.22f * smooth(t / 0.12f);
        if (t < 0.32f) {
            float u = (t - 0.12f) / 0.20f;
            return -0.22f + 1.36f * easeOutExpo(u);
        }
        if (t < 0.48f) {
            // dev24 recoil settle: overshoot kicks back past
            // the hold (0.96) then returns - damped spring,
            // reads as thrust recoil, not a flat pose swap.
            float u = (t - 0.32f) / 0.16f;
            return 1.14f - 0.18f * smooth(u)
                    + 0.04f * smooth(Math.max(0f, u - 0.55f) / 0.45f);
        }
        if (t < 0.76f) return 1f;
        return 1f - smooth((t - 0.76f) / 0.24f);
    }

    /**
     * Hold/channel envelope: same anticipation+snap, then
     * the brace/guard/lock plateau at 1.0 for holdTicks,
     * then a 5t eased recover (release power pose decays,
     * never snaps off). age/duration/hold in ticks.
     */
    public static float castEnvelope(float age, int duration,
                                     int holdTicks) {
        if (holdTicks <= 0 || duration <= 0) {
            return envelope(duration <= 0 ? 1f : age / duration);
        }
        float peak = duration * 0.22f; // dev24 snappier
        float holdEnd = peak + holdTicks;
        if (age < peak) return envelope(age / duration);
        if (age <= holdEnd) {
            // Settle overshoot into the plateau.
            float u = clamp01((age - peak) / 3f);
            return 1.14f - 0.14f * smooth(u);
        }
        return 1f - smooth((age - holdEnd) / 5f);
    }

    /** Total ticks a cast pose lives (click + hold +
     *  recover tail). */
    public static int castTotalTicks(int duration, int holdTicks) {
        return holdTicks <= 0 ? duration
                : (int) (duration * 0.32f) + holdTicks + 5;
    }

    /** Plateau weight 0..1 while holding (guard lowers a
     *  touch, pods stay open, beam brace stays planted). */
    public static float holdWeight(float age, int duration,
                                   int holdTicks) {
        if (holdTicks <= 0) return 0f;
        float peak = duration * 0.22f; // dev24 snappier
        float in = smooth((age - peak) / 3f);
        float out = 1f - smooth((age - peak - holdTicks) / 5f);
        return clamp01(Math.min(in, out));
    }

    /**
     * Capped deterministic tremble amplitude (rad) for
     * channel/charge states: beam brace recoil, grapple
     * tension, orbital/siege charge shake growing toward
     * release. Smooth in partial-tick age, hard caps, so
     * third person reads power, never jitter.
     */
    public static float castShake(SuitAnimCategory cat,
                                  float age, int duration,
                                  int holdTicks) {
        float peak = duration * 0.22f; // dev24 snappier
        float holdW = holdWeight(age, duration, holdTicks);
        return switch (cat) {
            case BEAM_BRACE -> 0.030f * Math.max(holdW,
                    envelope(age / Math.max(1, duration)) > 0.5f
                            ? 0.7f : 0f);
            case GRAPPLE -> 0.018f * holdW;
            case SLAM -> holdTicks > 0 && age > peak
                    ? 0.05f * clamp01((age - peak)
                            / Math.max(1f, holdTicks)) : 0f;
            case OVERDRIVE -> 0.022f * holdW;
            case SHOULDER_LAUNCH -> 0.020f * holdW;
            default -> 0f;
        };
    }

    /** Anticipation amount 0..1 from the envelope value:
     *  1 at the deepest wind-up dip, 0 once extending.
     *  Wind-up pulls arms BACK/down (positive xRot). */
    public static float anticipation(float envelope) {
        return clamp01(-envelope / 0.22f);
    }

    public static float smooth(float u) {
        u = clamp01(u);
        return u * u * (3f - 2f * u);
    }

    public static float easeOutExpo(float u) {
        u = clamp01(u);
        return u >= 1f ? 1f
                : 1f - (float) Math.pow(2f, -10f * u);
    }

    /** Full-extension arm pitch targets {rightX, leftX}.
     *  Dev12 fixes: GRAPPLE was -2.75 (arm overhead, web
     *  fires forward) -> -1.56 locked forward; SCAN was
     *  -2.15 (arm up) -> hand-to-visor -1.85; SLAM target
     *  is the overhead wind-up, SuitPoseClient crashes it
     *  down through the action phase. */
    public static float[] armTargets(SuitAnimCategory cat) {
        return switch (cat) {
            case PALM_BLAST -> new float[]{-1.52f, 0.45f};
            case SHOULDER_LAUNCH -> new float[]{0.48f, 0.48f};
            case SHIELD_RAISE -> new float[]{-0.55f, -1.15f};
            case BLINK -> new float[]{0.52f, 0.52f};
            case OVERDRIVE -> new float[]{-2.55f, -2.55f};
            case BEAM_BRACE -> new float[]{-1.42f, -1.42f};
            case GRAPPLE -> new float[]{-1.56f, 0.30f};
            case SLAM -> new float[]{-2.70f, -2.70f};
            case SCAN -> new float[]{-1.85f, 0.20f};
            case INJECTOR -> new float[]{-0.65f, -0.85f};
            case NONE -> new float[]{0f, 0f};
        };
    }

    /**
     * Per-ability full-extension arm targets {rightX,
     * leftX}: Repulsor is the strongest single-palm thrust,
     * Twin locks BOTH arms horizontal forward (-90deg, not
     * the family -1.42 dip; SuitPoseClient adds outward
     * YAW so gauntlets clear the torso silhouette).
     * Missiles use the shoulder-launch family target.
     * Null falls back to NONE.
     */
    public static float[] armTargetsForAbility(
            SuitAbility ability) {
        if (ability == null) {
            return armTargets(SuitAnimCategory.NONE);
        }
        return switch (ability) {
            case REPULSOR -> new float[]{-1.58f, 0.52f};
            case TWIN_REPULSOR -> new float[]{-1.57f, -1.57f};
            case BACK_MISSILES -> armTargets(
                    SuitAnimCategory.SHOULDER_LAUNCH);
            case SHIELD_PULSE -> new float[]{-1.35f, -1.35f};
            case CORE_OVERDRIVE -> new float[]{-0.65f, -0.65f};
        };
    }

    // ---------- Twin charge splay (dev21 QA loop2) ----------
    /** Outward arm YAW for Twin charge/release, rad.
     *  ROOT CAUSE of gauntlets hidden behind the torso:
     *  ModelPart applies Rz*Ry*Rx, so zRot (roll) cannot
     *  move a horizontal-forward arm sideways at all -
     *  the old 0.36rad zRot only rolled the forearm
     *  cross-section, hands stayed at shoulder x=+-0.31
     *  inside the pauldron/torso silhouette. Yaw is the
     *  axis that splays a forward arm: right arm yRot
     *  +0.42, left -0.42 (model right arm sits at -x). */
    public static final float TWIN_SPLAY_YAW = 0.42f;
    /** Shoulder pivot |x| (5/16) and arm length (12/16). */
    public static final float TWIN_SHOULDER_X = 0.3125f;
    public static final float TWIN_ARM_LEN = 0.75f;
    /** Palm/beam origin offsets matching the splayed
     *  gauntlet: lateral = hand x, forward = hand reach
     *  + gauntlet front. Charge motes, side beams and
     *  the pose all read these, so glow sits ON the
     *  visible gauntlet, outside the torso. */
    public static final float TWIN_PALM_SIDE = 0.62f;
    public static final float TWIN_PALM_FORWARD = 0.80f;

    /** Hand-centre lateral offset at full splay:
     *  0.3125 + 0.75*sin(0.42) = 0.618 (torso half-width
     *  0.25, pauldron ~0.45: gauntlet fully clear). */
    public static float twinHandLateral() {
        return TWIN_SHOULDER_X + TWIN_ARM_LEN
                * (float) Math.sin(TWIN_SPLAY_YAW);
    }

    /** Hand-centre forward reach at full splay:
     *  0.75*cos(0.42) = 0.685. */
    public static float twinHandForward() {
        return TWIN_ARM_LEN
                * (float) Math.cos(TWIN_SPLAY_YAW);
    }

    // ---------- Joint clamps ----------
    /** Hard joint clamp: arms never render backwards.
     *  Ground/hover form: shoulder pitch -175..+31deg. */
    public static float clampArmX(float xRot) {
        return clampArmX(xRot, 0f);
    }

    /** Legacy flight form: dev5 pitched parts separately,
     *  so swept arms needed a pitch allowance. Dev6 root
     *  transform carries the plank and arm xRot is purely
     *  relative to the torso, so callers pass flyPitch 0
     *  and the hard +0.55 relative clamp always applies
     *  (cruise sweep +0.38 / burn +0.52 stay inside it).
     *  Signature kept for CastLayer compatibility. */
    public static float clampArmX(float xRot, float flyPitch) {
        float allowance = Math.max(0f,
                Math.min(MAX_FLIGHT_PITCH, flyPitch));
        float maxBack = 0.55f + allowance * 0.85f;
        return Math.max(-3.05f, Math.min(maxBack, xRot));
    }

    /** Arm roll clamp: outward <=60deg, inward cross-body
     *  <=23deg (shield-across pose stays inside this).
     *  Right outward is POSITIVE zRot, left NEGATIVE. */
    public static float clampArmZ(float zRot, boolean right) {
        return right
                ? Math.max(-0.40f, Math.min(1.05f, zRot))
                : Math.max(-1.05f, Math.min(0.40f, zRot));
    }

    public static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    public static float lerp(float from, float to, float t) {
        return from + (to - from) * clamp01(t);
    }
}
