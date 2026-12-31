package com.omni.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.omni.power.armor.SuitAbility;
import com.omni.power.armor.SuitAnimCategory;
import com.omni.power.armor.SuitPoseMath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.client.event.RenderPlayerEvent;
import org.joml.Quaternionf;

import java.util.HashMap;
import java.util.Map;

/**
 * Client suit poses, dev6 flight overhaul.
 *
 * ROOT TRANSFORM (the separation fix): one whole-body
 * pitch/roll/yaw-slip around the pelvis (0,15,0)u applied
 * to the PoseStack in RenderPlayerEvent.Pre and popped in
 * Post (ClientSetup hooks). At Pre the stack is at the
 * entity feet in world axes, before vanilla body-yaw/scale,
 * so skin, suit geo, held item and cape all share ONE
 * rigid matrix - neck/waist/hip gaps cannot open, whatever
 * the local joints do. Dev5 pitched sibling-root parts
 * separately around neck/shoulders/hips and separated
 * brutally in playtest. Local joints (applied in CastLayer
 * after setupAnim, as before) are now small RELATIVE pose:
 * torso spine differential, head counter-pitch/roll,
 * shoulder/hip counter-rotation, arm sweep, leg trail.
 *
 * One shared smoothed FlightPose state per player drives
 * root transform, local joints AND SuitFlames anchors, so
 * model and boot cones use the same numbers that frame.
 * Targets come from synced flying/afterburning/braking
 * flags + interpolated velocity/acceleration/yaw-rate
 * (SuitPoseMath, spec docs/reference-research/
 * FLIGHT_MOVEMENT.md); smoothing is frame-rate independent
 * alpha=1-exp(-dt/tau) / springs, never per-frame lerps.
 * States: takeoff crouch->thrust, hover, transition,
 * cruise, afterburner, brake flare, descend, landing
 * absorb, then exact straight-arm ground idle (transform
 * identity, stance untouched). Controls unchanged.
 * PlayerAnimator deliberately not added: second required
 * dependency + half-integration risk; root transform +
 * relative joints solves separation with GeckoLib only.
 * CLIENT ONLY.
 */
public final class SuitPoseClient {
    private SuitPoseClient() {}

    /** Shared flight pose snapshot (updated in place, no
     *  per-frame allocation). SuitFlames reads the same
     *  fields the model rendered with. */
    public static final class FlightPose {
        public SuitPoseMath.FlightState state =
                SuitPoseMath.FlightState.GROUNDED;
        public float flyBlend;
        public float pitch;      // root, rad, + head fwd
        public float roll;       // root, rad, + bank right
        public float yawOff;     // root slip, + turned left
        public double bodyYawRad;
        public float offsetX, offsetY, offsetZ; // world bob/lift
        public float legRelXR, legRelXL, legOutZ;
        public float legOutZR, legOutZL; // per-side, bank-asymmetric
        public float armRelX, armOutZ;
        public float flameLen, flameRad, flameFactor = 1f;
        public float flamePulse = 1f;
        public float landW;
        public boolean transformActive;
        // dev12 run gait (shared: root lean in Pre, joints
        // in CastLayer, plant dust/sound in update)
        public float gaitW;      // 0 idle .. 1 full gait
        public float sprintW;    // 0 walk .. 1 sprint pose
        public float gaitPhase;  // stride theta, left plant 0
        public float gaitLean;   // root pitch from gait, rad
        public float gaitSpeedMps;
        public float gaitForward; // -1 backpedal .. 1 forward
        // internal smoothing state
        float pitchVel, rollVel, offsetBaseY, offsetBaseVel;
        float deadW;
        public float sneakW; // dev27 crouch attach
        // Public snapshot weights (SuitFlames jet alignment,
        // ClientFx flight FOV, SuitHandRenderer FP drift).
        public float brakeW, burnW, descendW;
        public float cruiseW, speedNorm;
        float relArmX, relArmOut, relLegXR, relLegXL;
        float relLegOut, relTorsoX, relHeadX;
        float flameLenSmooth = 1.7f, flameRadSmooth = 0.19f;
        double velX, velY, velZ;
        double prevVelX, prevVelY, prevVelZ;
        double prevPosX, prevPosY, prevPosZ;
        float accelFwd, accelLeft; // smoothed, see update
        float yawRate;              // deg/sec smoothed
        float prevBodyYawDeg = Float.NaN;
        float lastClock = Float.NaN;
        float takeoffClock = -1e6f, landClock = -1e6f;
        float flightEndClock = -1e6f, burnStartClock = -1e6f;
        float landImpact;
        boolean wasFlying, wasOnGround = true, wasBurning;
        long lastPlantIndex;
        boolean gaitWasMoving;
        boolean pushed;
        SuitAnimCategory castCategory = null;
        long castStartTick = -1000;
        // Cast identity: ability + hold/channel
        // ticks + serial (geo clip restart + SuitLayer
        // context for the GeckoLib cast controller).
        SuitAbility castAbility = null;
        int castHoldTicks;
        long castSerial;
    }

    private static final Map<Integer, FlightPose> POSES =
            new HashMap<>();

    private static FlightPose pose(int entityId) {
        return POSES.computeIfAbsent(entityId,
                id -> new FlightPose());
    }

    public static void startCast(int entityId,
                                 int categoryOrdinal) {
        startCast(entityId, categoryOrdinal, -1, 0);
    }

    public static void startCast(int entityId,
                                 int categoryOrdinal,
                                 int abilityOrdinal,
                                 int holdTicks) {
        var values = SuitAnimCategory.values();
        if (categoryOrdinal < 0
                || categoryOrdinal >= values.length) {
            return;
        }
        FlightPose pose = pose(entityId);
        pose.castCategory = values[categoryOrdinal];
        var abilities = SuitAbility.values();
        pose.castAbility = abilityOrdinal >= 0
                && abilityOrdinal < abilities.length
                ? abilities[abilityOrdinal] : null;
        pose.castHoldTicks = Math.max(0, holdTicks);
        pose.castSerial++;
        var mc = Minecraft.getInstance();
        pose.castStartTick = mc.level != null
                ? mc.level.getGameTime() : 0;
        SuitSounds.servo(entityId);
    }

    /** Cast state for SuitLayer -> SuitRenderContext (geo
     *  part clips): {categoryOrdinal or -1, serial,
     *  loop 1/0 for hold/channel casts}. */
    // dev19: reused scratch, was a fresh long[3] per render.
    private static final long[] CAST_GEO = {-1, 0, 0};

    public static long[] castGeoState(int entityId,
                                      float partialTick) {
        FlightPose pose = POSES.get(entityId);
        CAST_GEO[0] = -1; CAST_GEO[1] = 0; CAST_GEO[2] = 0;
        if (pose == null || pose.castCategory == null) {
            return CAST_GEO;
        }
        var mc = Minecraft.getInstance();
        if (mc.level == null) return CAST_GEO;
        float age = (mc.level.getGameTime()
                - pose.castStartTick) + partialTick;
        int total = SuitPoseMath.castTotalTicks(
                SuitPoseMath.castDuration(pose.castCategory),
                pose.castHoldTicks);
        if (age < 0 || age > total) return CAST_GEO;
        CAST_GEO[0] = pose.castCategory.ordinal();
        CAST_GEO[1] = pose.castSerial;
        CAST_GEO[2] = pose.castHoldTicks > 0 ? 1 : 0;
        return CAST_GEO;
    }

    /** Live suit-cast state for first person (dev14):
     *  the gauntlet renderer reads the SAME envelope the
     *  third-person pose uses, so a Pulse thrusts and
     *  glows in first person instead of sitting idle -
     *  suit casts never went through CastAnimations
     *  (power casts only), which was the weak-Pulse QA. */
    public record CastView(float envelope, float holdWeight,
            float age, int duration, int holdTicks,
            SuitAnimCategory category,
            SuitAbility ability) {}

    public static CastView castView(int entityId,
                                    float partialTick) {
        FlightPose pose = POSES.get(entityId);
        if (pose == null || pose.castCategory == null) {
            return null;
        }
        var mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        float age = (mc.level.getGameTime()
                - pose.castStartTick) + partialTick;
        int duration = SuitPoseMath
                .castDuration(pose.castCategory);
        int total = SuitPoseMath.castTotalTicks(duration,
                pose.castHoldTicks);
        if (age < 0 || age > total) return null;
        return new CastView(
                SuitPoseMath.castEnvelope(age, duration,
                        pose.castHoldTicks),
                SuitPoseMath.holdWeight(age, duration,
                        pose.castHoldTicks),
                age, duration, pose.castHoldTicks,
                pose.castCategory, pose.castAbility);
    }

    /** Dev6: arm xRot is relative to the root-pitched
     *  torso, so CastLayer's clamp needs no flight
     *  allowance (that was the dev5 separate-pitch hack).
     *  Kept for CastLayer compatibility; always 0. */
    public static float flightPitchAllowance(int entityId) {
        return 0f;
    }

    public static boolean isTransformActive(int entityId) {
        FlightPose pose = POSES.get(entityId);
        return pose != null && pose.transformActive;
    }

    /**
     * Advance the shared flight state for this player and
     * return the snapshot. Idempotent within a frame: the
     * tick clock (tickCount+partialTick) does not move
     * between Pre, CastLayer and SuitFlames in one frame,
     * so dt=0 and springs do not double-step. If the
     * entity render was culled, SuitFlames calling this
     * still advances the pose with real dt.
     */
    public static FlightPose update(
            AbstractClientPlayer player, float partialTick) {
        FlightPose pose = pose(player.getId());
        Minecraft mc = Minecraft.getInstance();
        float clock = player.tickCount + partialTick;
        float dtTicks = Float.isNaN(pose.lastClock)
                ? 0f : clock - pose.lastClock;
        if (dtTicks < 0f && dtTicks > -2f) {
            // Partial-0 callers (client tick keep-alive,
            // FOV, SuitFlames) re-enter inside the same tick
            // the render already advanced past: clock reads
            // backwards by <1 tick. That is NOT a teleport -
            // keep the high-water clock and return the live
            // pose. The old resync branch reset prevPos and
            // skipped the update on those frames.
            return pose;
        }
        if (dtTicks < 0f || dtTicks > 40f) {
            // Teleport / dimension / long cull: resync
            // history, do not spring across the gap.
            dtTicks = 0f;
            pose.prevBodyYawDeg = Float.NaN;
            var p = player.getPosition(partialTick);
            pose.prevPosX = p.x; pose.prevPosY = p.y;
            pose.prevPosZ = p.z;
        }
        // Cap 0.10s (was 0.05): at <20fps the old cap ran
        // every spring/weight in slow motion, so the flat
        // arrow arrived seconds late on weak machines.
        // Springs substep below, alphas are exp-based:
        // frame-rate independent either way.
        float dt = Math.min(0.10f, dtTicks / 20f);
        boolean fresh = dt > 0.0001f
                || Float.isNaN(pose.lastClock);
        pose.lastClock = clock;

        float bodyYawDeg = Mth.rotLerp(partialTick,
                player.yBodyRotO, player.yBodyRot);
        pose.bodyYawRad = Math.toRadians(bodyYawDeg);
        if (!fresh) return pose;

        boolean flying = SuitClientState.isFlying(player.getId())
                && !player.isFallFlying()
                && !player.isSwimming()
                && !player.isPassenger()
                && !player.isSleeping();
        boolean afterburning = flying
                && SuitClientState.isAfterburning(player.getId());
        boolean braking = flying
                && SuitClientState.isBraking(player.getId());
        boolean onGround = player.onGround();
        boolean dead = mc.player != null
                && mc.player.getId() == player.getId()
                && ClientData.DATA.isSuitDead();

        // --- velocity: self is authoritative-local, other
        // players derive from interpolated position delta
        // (their client deltaMovement is unreliable). ---
        double rawVx, rawVy, rawVz;
        var pos = player.getPosition(partialTick);
        if (player == mc.player || dtTicks <= 0.01f) {
            var dm = player.getDeltaMovement();
            rawVx = dm.x; rawVy = dm.y; rawVz = dm.z;
        } else {
            rawVx = (pos.x - pose.prevPosX) / dtTicks;
            rawVy = (pos.y - pose.prevPosY) / dtTicks;
            rawVz = (pos.z - pose.prevPosZ) / dtTicks;
        }
        pose.prevPosX = pos.x; pose.prevPosY = pos.y;
        pose.prevPosZ = pos.z;
        double rawLen = Math.sqrt(rawVx * rawVx + rawVy * rawVy
                + rawVz * rawVz);
        if (rawLen > 2.5) {
            double k = 2.5 / rawLen;
            rawVx *= k; rawVy *= k; rawVz *= k;
        }
        float velAlpha = SuitPoseMath.alpha(dt,
                player == mc.player ? 0.09f : 0.14f);
        pose.prevVelX = pose.velX; pose.prevVelY = pose.velY;
        pose.prevVelZ = pose.velZ;
        pose.velX += (rawVx - pose.velX) * velAlpha;
        pose.velY += (rawVy - pose.velY) * velAlpha;
        pose.velZ += (rawVz - pose.velZ) * velAlpha;

        double yawRad = pose.bodyYawRad;
        double fwdX = -Math.sin(yawRad), fwdZ = Math.cos(yawRad);
        double leftX = Math.cos(yawRad), leftZ = Math.sin(yawRad);
        double vFwd = pose.velX * fwdX + pose.velZ * fwdZ;
        double vLeft = pose.velX * leftX + pose.velZ * leftZ;
        double horiz = Math.sqrt(pose.velX * pose.velX
                + pose.velZ * pose.velZ);
        float speedNorm = SuitPoseMath.flightSpeedNorm(
                horiz, pose.velY);
        pose.speedNorm += (speedNorm - pose.speedNorm)
                * SuitPoseMath.alpha(dt, 0.22f);
        float cruiseTarget = SuitPoseMath.smooth(
                SuitPoseMath.clamp01(
                        (pose.speedNorm - 0.08f) / 0.42f));
        if (afterburning) cruiseTarget = 1f; // dev25 arrow
        pose.cruiseW += (cruiseTarget - pose.cruiseW)
                * SuitPoseMath.alpha(dt,
                        cruiseTarget > pose.cruiseW
                                ? 0.16f : 0.20f);

        // Acceleration (longitudinal per-second derivative
        // for pitch lean; lateral per-tick^2 for bank) and
        // yaw rate, all smoothed so mouse flicks and packet
        // steps cannot flip the bank.
        if (dt > 0.001f) {
            double aFwd = ((pose.velX - pose.prevVelX) * fwdX
                    + (pose.velZ - pose.prevVelZ) * fwdZ) / dt;
            double aLeftTick2 = ((pose.velX - pose.prevVelX)
                    * leftX + (pose.velZ - pose.prevVelZ)
                    * leftZ) / Math.max(0.2f, dtTicks);
            float aAlpha = SuitPoseMath.alpha(dt, 0.18f);
            pose.accelFwd += (SuitPoseMath.clamp(
                    (float) aFwd, -3f, 3f) - pose.accelFwd)
                    * aAlpha;
            pose.accelLeft += (SuitPoseMath.clamp(
                    (float) aLeftTick2, -0.2f, 0.2f)
                    - pose.accelLeft) * aAlpha;
            if (!Float.isNaN(pose.prevBodyYawDeg)) {
                float rate = SuitPoseMath.clamp(
                        wrapDegrees(bodyYawDeg
                                - pose.prevBodyYawDeg) / dt,
                        -240f, 240f);
                pose.yawRate += (rate - pose.yawRate)
                        * SuitPoseMath.alpha(dt, 0.14f);
            }
        }
        pose.prevBodyYawDeg = bodyYawDeg;

        // --- state edges / envelopes ---
        if (flying && !pose.wasFlying) {
            pose.takeoffClock = clock;
        }
        if (!flying && pose.wasFlying) {
            pose.flightEndClock = clock;
        }
        if (afterburning && !pose.wasBurning) {
            pose.burnStartClock = clock;
        }
        if (onGround && !pose.wasOnGround) {
            float impact = (float) Math.max(0.0,
                    -pose.prevVelY);
            if (pose.wasFlying || pose.flyBlend > 0.2f
                    || impact > 0.22f) {
                pose.landClock = clock;
                pose.landImpact = Math.max(impact,
                        pose.wasFlying ? 0.18f : 0f);
            }
        }
        float takeoffAge = (clock - pose.takeoffClock) / 20f;
        float landAge = (clock - pose.landClock) / 20f;
        float sinceFlight = (clock - pose.flightEndClock) / 20f;
        float burnAge = (clock - pose.burnStartClock) / 20f;

        float crouchW = 0f, thrustW = 0f;
        if (flying && takeoffAge < 0.75f) {
            float scale = 1f - pose.cruiseW * 0.7f;
            crouchW = (takeoffAge < 0.18f
                    ? SuitPoseMath.smooth(takeoffAge / 0.18f)
                    : SuitPoseMath.clamp01(
                            1f - (takeoffAge - 0.18f) / 0.16f))
                    * scale;
            thrustW = takeoffAge < 0.18f ? 0f
                    : (float) Math.sin(SuitPoseMath.clamp01(
                            (takeoffAge - 0.18f) / 0.37f)
                            * Math.PI) * scale;
        }
        float landW = 0f;
        if (landAge < 0.8f && onGround) {
            float env = landAge < 0.22f
                    ? SuitPoseMath.smooth(landAge / 0.22f)
                    : SuitPoseMath.clamp01(
                            1f - (landAge - 0.22f) / 0.58f);
            landW = env * SuitPoseMath.clamp(
                    pose.landImpact * 1.8f, 0.3f, 1f);
        }
        pose.landW = landW;

        // --- weights (alpha = 1-exp(-dt/tau)) ---
        pose.flyBlend += ((flying ? 1f : 0f) - pose.flyBlend)
                * SuitPoseMath.alpha(dt, flying ? 0.20f : 0.18f);
        if (Math.abs((flying ? 1f : 0f) - pose.flyBlend)
                < 0.005f) {
            pose.flyBlend = flying ? 1f : 0f;
        }
        pose.brakeW += ((braking ? 1f : 0f) - pose.brakeW)
                * SuitPoseMath.alpha(dt, 0.22f);
        pose.burnW += ((afterburning ? 1f : 0f) - pose.burnW)
                * SuitPoseMath.alpha(dt, 0.18f);
        boolean descending = flying && pose.velY < -0.14
                && horiz < 0.30 && !afterburning;
        pose.descendW += ((descending ? 1f : 0f)
                - pose.descendW)
                * SuitPoseMath.alpha(dt, 0.30f);
        pose.deadW += ((dead ? 1f : 0f) - pose.deadW)
                * SuitPoseMath.alpha(dt, 0.30f);
        // Dev27 sneak crouch: vanilla crouch pitches the
        // skin torso around the neck + drops part y
        // offsets; GeckoLib geo bones pivot at the hips
        // and ignore part y, so the chest plate popped
        // off the torso (owner video 48e). Suit crouch =
        // rigid root pitch + sink (below) with vanilla
        // part crouch normalised out in applyPose, so
        // skin + shell move as one rigid body.
        boolean sneaking = player.isCrouching() && !flying
                && onGround && !player.isSwimming()
                && !player.isPassenger()
                && !player.isSleeping();
        pose.sneakW += ((sneaking ? 1f : 0f) - pose.sneakW)
                * SuitPoseMath.alpha(dt, 0.12f);
        if (Math.abs((sneaking ? 1f : 0f) - pose.sneakW)
                < 0.004f) {
            pose.sneakW = sneaking ? 1f : 0f;
        }

        // --- dev12 run gait state ---
        // Own stride phase integrated from real ground speed
        // (vanilla walkAnimation saturates: walk and sprint
        // posed identically, no lean - the floaty video).
        // Phase advances whenever actually moving so the
        // first blended step is already at full cadence;
        // gaitW only blends amplitude/pose in and out.
        float speedMps = (float) (horiz * 20.0);
        pose.gaitSpeedMps = speedMps;
        boolean gaitBlocked = player.isCrouching()
                || player.isSwimming() || player.isFallFlying()
                || player.isPassenger() || player.isSleeping();
        boolean groundedRun = onGround && !flying
                && !gaitBlocked;
        float gaitTarget;
        if (groundedRun) {
            gaitTarget = SuitPoseMath.gaitWeightTarget(speedMps);
        } else if (!flying && !gaitBlocked
                && pose.gaitW > 0.35f && speedMps > 2.6f) {
            gaitTarget = 0.8f; // sprint-jump: hold the stride
        } else {
            gaitTarget = 0f;
        }
        float gaitTau = gaitTarget > pose.gaitW ? 0.09f
                : (onGround ? 0.14f : 0.30f);
        pose.gaitW += (gaitTarget - pose.gaitW)
                * SuitPoseMath.alpha(dt, gaitTau);
        if (Math.abs(gaitTarget - pose.gaitW) < 0.004f) {
            pose.gaitW = gaitTarget;
        }
        float sprintTarget = speedMps < 1.0f ? 0f
                : SuitPoseMath.sprintWeightTarget(speedMps,
                        player.isSprinting());
        pose.sprintW += (sprintTarget - pose.sprintW)
                * SuitPoseMath.alpha(dt, 0.14f);
        float forward = horiz > 0.02
                ? SuitPoseMath.clamp((float) (vFwd / horiz),
                        -1f, 1f)
                : 1f;
        pose.gaitForward += (forward - pose.gaitForward)
                * SuitPoseMath.alpha(dt, 0.15f);
        if (!flying && !gaitBlocked && speedMps > 0.55f
                && (onGround || pose.gaitW > 0.2f)) {
            if (!pose.gaitWasMoving && pose.gaitW < 0.05f) {
                // Start just before a left plant so the first
                // visible motion is a step INTO the run, not
                // a mid-stride snap from idle.
                pose.gaitPhase = -1.15f;
                pose.lastPlantIndex = SuitPoseMath
                        .plantIndex(pose.gaitPhase);
            }
            pose.gaitWasMoving = true;
            float steps = SuitPoseMath.strideStepsPerSec(
                    speedMps, pose.sprintW)
                    * (1f - 0.35f * pose.deadW);
            pose.gaitPhase += (float) Math.PI * steps * dt;
            long plant = SuitPoseMath.plantIndex(pose.gaitPhase);
            if (plant != pose.lastPlantIndex) {
                pose.lastPlantIndex = plant;
                // Foot plant: dust + hydraulic step on the
                // SAME crossing the pose dip peaks on. Sound
                // goes through the existing SuitSounds step
                // call point (workstream M swaps the sounds
                // inside SuitSounds.step; sync lives here).
                if (groundedRun && pose.gaitW > 0.5f
                        && speedMps > 1.8f
                        && pose.flyBlend < 0.2f) {
                    boolean left = SuitPoseMath
                            .plantIsLeft(plant);
                    spawnPlantDust(player, partialTick, pose,
                            left);
                    SuitSounds.step(player, pose.sprintW);
                }
            }
            if (pose.gaitPhase >= (float) (2.0 * Math.PI)) {
                pose.gaitPhase -= (float) (2.0 * Math.PI);
                pose.lastPlantIndex = SuitPoseMath
                        .plantIndex(pose.gaitPhase);
            }
        } else if (onGround && speedMps <= 0.55f) {
            pose.gaitWasMoving = false;
        }
        // Dev17: playerAnimator walk/run clips carry their
        // own torso lean; root gait lean would double it.
        float leanTarget = SuitBodyAnimations.ownsJoints(
                player.getId()) ? 0f
                : SuitPoseMath.gaitRootLean(
                pose.sprintW) * pose.gaitW
                * SuitPoseMath.clamp01(pose.gaitForward + 0.25f)
                * (1f - pose.deadW) * (1f - pose.flyBlend);
        pose.gaitLean += (leanTarget - pose.gaitLean)
                * SuitPoseMath.alpha(dt, 0.12f);
        if (Math.abs(leanTarget - pose.gaitLean) < 0.002f) {
            pose.gaitLean = leanTarget;
        }

        pose.state = SuitPoseMath.classify(flying,
                afterburning, braking, onGround,
                pose.speedNorm, pose.velY, takeoffAge,
                landAge, pose.landImpact, sinceFlight);

        // --- root targets ---
        float lookPitch = (float) Math.toRadians(
                Mth.rotLerp(partialTick, player.xRotO,
                        player.getXRot()));
        // No afterburner anticipation dip/flare: the
        // 0.12s pitch dip + arm flare read as a snap at
        // burn entry. burnW (tau 0.24) + the pitch spring
        // already ease into the flat arrow.
        float pitchTarget = SuitPoseMath.pitchTarget(
                pose.speedNorm, horiz, pose.velY, lookPitch,
                pose.burnW, pose.brakeW, pose.descendW,
                crouchW, thrustW, landW, pose.accelFwd);
        float headingErr = 0f;
        if (horiz > 0.08) {
            double velYawDeg = Math.toDegrees(Math.atan2(
                    -pose.velX, pose.velZ));
            headingErr = (float) Math.toRadians(
                    wrapDegrees((float) velYawDeg - bodyYawDeg));
        }
        float rollTarget = SuitPoseMath.rollTarget(
                pose.yawRate, pose.accelLeft, vLeft,
                pose.speedNorm, pose.burnW, pose.brakeW,
                landW);
        float yawTarget = SuitPoseMath.yawOffTarget(
                headingErr, pose.yawRate, pose.speedNorm);
        // Hover micro sway (P/R +-2deg, 0.3Hz, phase
        // offset), LOD-damped past 48 blocks.
        float hoverW = (1f - pose.cruiseW) * pose.flyBlend
                * (1f - pose.brakeW * 0.5f);
        double camDist = mc.gameRenderer.getMainCamera()
                .getPosition().distanceTo(pos);
        float micro = camDist > 48.0 ? 0.3f : 1f;
        float swayPhase = clock * 0.094f; // 0.3Hz in ticks
        pitchTarget += (float) Math.sin(swayPhase)
                * 0.018f * hoverW * micro;
        rollTarget += (float) Math.sin(swayPhase + 1.7f)
                * 0.018f * hoverW * micro;
        // Blend root to identity on ground; landing absorb
        // keeps its pitch/drop through landW.
        float rootW = Math.max(pose.flyBlend,
                Math.min(1f, landW));
        pitchTarget *= rootW;
        rollTarget *= pose.flyBlend;
        yawTarget *= pose.flyBlend;
        pitchTarget += 0.17f * pose.sneakW
                * (1f - pose.flyBlend);
        float deadDamp = 1f - pose.deadW * 0.6f;
        pitchTarget *= deadDamp;
        rollTarget *= deadDamp;

        // Springs: pitch tau0.22 ratio0.92, roll tau0.18
        // ratio0.95, substepped. Near-critical damping:
        // the old under-damped pair overshot every brake/
        // burn edge and read as body jitter in strips.
        int steps = Math.max(1,
                Math.min(8, (int) Math.ceil(dt / 0.008f)));
        float h = dt / steps;
        for (int i = 0; i < steps; i++) {
            pose.pitchVel += SuitPoseMath.springAccel(
                    pose.pitch, pose.pitchVel, pitchTarget,
                    0.16f, 0.95f) * h;
            pose.pitch += pose.pitchVel * h;
            pose.rollVel += SuitPoseMath.springAccel(
                    pose.roll, pose.rollVel, rollTarget,
                    0.18f, 0.95f) * h;
            pose.roll += pose.rollVel * h;
        }
        pose.pitch = SuitPoseMath.clamp(pose.pitch,
                -0.20f, SuitPoseMath.MAX_FLIGHT_PITCH + 0.05f);
        pose.roll = SuitPoseMath.clamp(pose.roll,
                -SuitPoseMath.MAX_BANK_BURN - 0.05f,
                SuitPoseMath.MAX_BANK_BURN + 0.05f);
        pose.yawOff += (yawTarget - pose.yawOff)
                * SuitPoseMath.alpha(dt, 0.20f);

        // --- local joint targets, smoothed per spec tau ---
        float armX = SuitPoseMath.relArmX(pose.cruiseW,
                pose.burnW, pose.brakeW, pose.descendW,
                crouchW, thrustW, landW);
        float armOut = SuitPoseMath.relArmOutZ(pose.cruiseW,
                pose.burnW, pose.brakeW, pose.descendW,
                crouchW, thrustW, landW);
        float legXR = SuitPoseMath.relLegX(true, pose.cruiseW,
                pose.burnW, pose.brakeW, pose.descendW,
                crouchW, thrustW, landW);
        float legXL = SuitPoseMath.relLegX(false, pose.cruiseW,
                pose.burnW, pose.brakeW, pose.descendW,
                crouchW, thrustW, landW);
        float legOut = SuitPoseMath.relLegOutZ(pose.cruiseW,
                pose.burnW, pose.brakeW, pose.descendW,
                crouchW, thrustW, landW);
        float torsoX = SuitPoseMath.relTorsoX(pose.cruiseW,
                pose.burnW, pose.brakeW, pose.descendW,
                crouchW, thrustW, landW);
        float headX = SuitPoseMath.relHeadX(pose.pitch,
                lookPitch, pose.brakeW, pose.descendW,
                crouchW, landW);
        pose.relArmX += (armX - pose.relArmX)
                * SuitPoseMath.alpha(dt, 0.16f);
        pose.relArmOut += (armOut - pose.relArmOut)
                * SuitPoseMath.alpha(dt, 0.16f);
        pose.relLegXR += (legXR - pose.relLegXR)
                * SuitPoseMath.alpha(dt, 0.24f);
        pose.relLegXL += (legXL - pose.relLegXL)
                * SuitPoseMath.alpha(dt, 0.24f);
        pose.relLegOut += (legOut - pose.relLegOut)
                * SuitPoseMath.alpha(dt, 0.24f);
        pose.relTorsoX += (torsoX - pose.relTorsoX)
                * SuitPoseMath.alpha(dt, 0.20f);
        pose.relHeadX += (headX - pose.relHeadX)
                * SuitPoseMath.alpha(dt, 0.14f);
        pose.armRelX = pose.relArmX;
        pose.armOutZ = pose.relArmOut;
        // Shared leg pose INCLUDING bank asymmetry + hover
        // sway: applyFlightRelative writes exactly these
        // numbers to the model and SuitFlames anchors the
        // cones from exactly these numbers. (Pre-gate the
        // model added roll/sway terms the flames never saw,
        // up to ~0.05 block of sole/flame disagreement in a
        // hard bank - over the 0.03 acceptance error.)
        float hoverSway = (float) Math.sin(clock * 0.11f + 1.3f)
                * 0.010f * (1f - pose.cruiseW) * pose.flyBlend;
        pose.legRelXR = pose.relLegXR
                + Math.max(0f, pose.roll) * 0.10f + hoverSway;
        pose.legRelXL = pose.relLegXL
                + Math.max(0f, -pose.roll) * 0.10f - hoverSway;
        pose.legOutZ = pose.relLegOut;
        pose.legOutZR = pose.relLegOut + pose.roll * 0.08f;
        pose.legOutZL = pose.relLegOut - pose.roll * 0.08f;

        // --- root offset: plank lift + hover bob/sway +
        // takeoff/landing dip. Bob is direct (not sprung)
        // and shared with flames via offset fields; the
        // old SuitLayer-only bob moved suit but not flames.
        float lift = 0.30f * SuitPoseMath.smooth(
                SuitPoseMath.clamp01(pose.pitch / 1.45f))
                * pose.flyBlend;
        float offsetTarget = lift - 0.09f * landW
                - 0.06f * crouchW + 0.04f * thrustW
                - 0.15f * pose.sneakW * (1f - pose.flyBlend);
        for (int i = 0; i < steps; i++) {
            pose.offsetBaseVel += SuitPoseMath.springAccel(
                    pose.offsetBaseY, pose.offsetBaseVel,
                    offsetTarget, 0.16f, 0.85f) * h;
            pose.offsetBaseY += pose.offsetBaseVel * h;
        }
        float bobPhase = clock * 0.141f;
        // Dev22 no bounce/sway: suit + jet soles stay
        // locked together in every pose.
        pose.offsetX = 0f;
        pose.offsetZ = 0f;
        pose.offsetY = pose.offsetBaseY;
        pose.flamePulse = 1f + (float) Math.sin(
                bobPhase + Math.PI) * 0.05f * hoverW;

        // --- flame size/factor (shared with SuitFlames) ---
        float lenTarget = SuitPoseMath.flameLength(
                pose.cruiseW, pose.burnW, pose.brakeW,
                pose.descendW, thrustW);
        float radTarget = SuitPoseMath.flameRadius(
                pose.cruiseW, pose.burnW, pose.brakeW,
                pose.descendW, thrustW);
        pose.flameLenSmooth += (lenTarget
                - pose.flameLenSmooth) * SuitPoseMath.alpha(
                        dt, lenTarget > pose.flameLenSmooth
                                ? 0.08f : 0.12f);
        pose.flameRadSmooth += (radTarget
                - pose.flameRadSmooth)
                * SuitPoseMath.alpha(dt, 0.10f);
        pose.flameLen = pose.flameLenSmooth;
        pose.flameRad = pose.flameRadSmooth;
        if (flying) {
            float spool = takeoffAge < 0.55f
                    ? SuitPoseMath.smooth(SuitPoseMath
                            .clamp01(takeoffAge / 0.14f))
                    : 1f;
            pose.flameFactor = spool
                    * (0.25f + 0.75f * pose.flyBlend);
        } else if (onGround && landAge < 0.25f
                && sinceFlight < 0.4f) {
            // Touchdown cut eased from the live factor
            // (old code stepped 1.0 -> 0.6 on the land
            // tick = jet pop). sinceFlight gate stops a
            // long fall re-igniting jets at touchdown.
            pose.flameFactor = SuitPoseMath.clamp01(
                    1f - landAge / 0.22f)
                    * (0.35f + 0.65f * pose.flyBlend);
        } else {
            pose.flameFactor = 0f;
        }

        pose.transformActive = pose.flyBlend > 0.015f
                || landW > 0.015f || pose.gaitLean > 0.008f
                || pose.sneakW > 0.015f;
        pose.wasFlying = flying;
        pose.wasOnGround = onGround;
        pose.wasBurning = afterburning;
        return pose;
    }

    private static final RandomSource DUST_RNG =
            RandomSource.create();
    private static final double[] DUST_OFF = new double[3];

    /** Low foot-plant dust: ground-block particles kicked
     *  back/out at ankle height, count/spread by sprintW.
     *  Client-only, distance-culled, no server traffic.
     *  Fires once per plant crossing from update() (the
     *  fresh-frame guard makes render calls idempotent). */
    private static void spawnPlantDust(
            AbstractClientPlayer player, float partialTick,
            FlightPose pose, boolean left) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        var pos = player.getPosition(partialTick);
        if (mc.gameRenderer.getMainCamera().getPosition()
                .distanceToSqr(pos) > 32.0 * 32.0) return;
        var below = player.blockPosition().below();
        var state = mc.level.getBlockState(below);
        if (state.isAir()
                || !state.getFluidState().isEmpty()) return;
        float sprintW = pose.sprintW;
        float reach = SuitPoseMath.lerp(0.30f, 0.48f, sprintW);
        SuitPoseMath.rotateWhole(0f, 0f, 0f, pose.bodyYawRad,
                left ? 0.20 : -0.20, 0.0, reach, DUST_OFF);
        double fx = pos.x + DUST_OFF[0];
        double fz = pos.z + DUST_OFF[2];
        double fy = player.getY() + 0.05;
        double backX = Math.sin(pose.bodyYawRad);
        double backZ = -Math.cos(pose.bodyYawRad);
        int count = Math.round(SuitPoseMath.lerp(3f, 7f,
                sprintW));
        var particle = new com.omni.particle.OmniParticleOptions(
                com.omni.registry.ModParticles.SMOKE.get(),
                0xB8A898, 0x5A4A3A, 0.16f, 16,
                com.omni.particle.OmniParticleOptions.G_NONE, 0f,
                0.94f, 0.1f, 0.55f, 0, 0, 0);
        for (int i = 0; i < count; i++) {
            double kick = 0.02 + 0.05 * sprintW
                    + DUST_RNG.nextDouble() * 0.03;
            mc.level.addParticle(particle,
                    fx + (DUST_RNG.nextDouble() - 0.5) * 0.22,
                    fy + DUST_RNG.nextDouble() * 0.05,
                    fz + (DUST_RNG.nextDouble() - 0.5) * 0.22,
                    backX * kick
                            + (DUST_RNG.nextDouble() - 0.5) * 0.07,
                    0.015 + DUST_RNG.nextDouble() * 0.045,
                    backZ * kick
                            + (DUST_RNG.nextDouble() - 0.5) * 0.07);
        }
    }

    /**
     * Push the whole-body root transform (RenderPlayerEvent
     * .Pre, via ClientSetup suit hook). Returns true when
     * pushed; caller must pair with clearWholeBodyTransform
     * in Post. Skipped in container screens (inventory doll
     * stays upright) and for poses vanilla owns.
     */
    public static boolean applyWholeBodyTransform(
            RenderPlayerEvent.Pre event) {
        if (!(event.getEntity()
                instanceof AbstractClientPlayer player)) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof AbstractContainerScreen) {
            return false;
        }
        if (player.isSleeping() || player.isPassenger()
                || player.isSwimming()
                || player.isFallFlying()) {
            return false;
        }
        FlightPose pose = update(player,
                event.getPartialTick());
        if (!pose.transformActive) return false;
        // Dev30 leak self-heal: pushed=true at Pre entry can
        // only mean a previous Post never ran (missed event,
        // nested render, exception) - that PoseStack is gone,
        // so the flag must not block the root transform
        // forever. The old guard did exactly that: one leak
        // = upright body in afterburner until relog, while
        // jets/HUD (reading the pose, not the stack) showed
        // flat flight. Nested same-frame renders are stopped
        // by ClientSetup's render-depth guard, not here.
        pose.pushed = false;
        PoseStack stack = event.getPoseStack();
        stack.pushPose();
        // Gait lean rides the same rigid root transform as
        // flight pitch (dev12): whole figure leans about the
        // pelvis, no joint can separate. Drop compensation
        // keeps the planted sole on the ground plane instead
        // of floating (1-cos(lean))*pelvisHeight.
        float gaitDrop = (1f - (float) Math.cos(pose.gaitLean))
                * SuitPoseMath.PELVIS_Y;
        stack.translate(pose.offsetX,
                SuitPoseMath.PELVIS_Y + pose.offsetY - gaitDrop,
                pose.offsetZ);
        // R = Yaw(-bodyYaw+yawOff) * RollZ * PitchX
        //     * Yaw(+bodyYaw).
        // The Pre stack is at the entity feet in WORLD axes
        // and vanilla applies its own body-yaw INSIDE this
        // transform, so the trailing Yaw(+bodyYaw) first
        // takes world offsets back into entity-local axes,
        // pitch/roll act there, and Yaw(-bodyYaw+yawOff)
        // returns to world - the same local->world rotation
        // SuitPoseMath.rotateWhole applies to flame anchors
        // (which start from local vectors, hence no trailing
        // yaw there). Without the trailing yaw the figure
        // twisted around world axes whenever bodyYaw != 0
        // (e.g. cruise facing east/west: arms swung to the
        // wrong side, boots away from their flame cones).
        Quaternionf q = Axis.YP.rotation(
                (float) (-pose.bodyYawRad + pose.yawOff));
        q.mul(Axis.ZP.rotation(pose.roll));
        q.mul(Axis.XP.rotation(pose.pitch + pose.gaitLean));
        q.mul(Axis.YP.rotation((float) pose.bodyYawRad));
        stack.mulPose(q);
        stack.translate(0f, -SuitPoseMath.PELVIS_Y, 0f);
        pose.pushed = true;
        return true;
    }

    /** Pop the root transform pushed in Pre (Post hook). */
    public static void clearWholeBodyTransform(
            RenderPlayerEvent.Post event) {
        FlightPose pose = POSES.get(event.getEntity().getId());
        if (pose != null && pose.pushed) {
            event.getPoseStack().popPose();
            pose.pushed = false;
        }
    }

    /**
     * Apply stance/walk + relative flight joints + dead sag
     * + cast pose. Called from CastLayer after setupAnim;
     * the root pitch/roll is already on the PoseStack from
     * Pre, so joints here are relative only and small.
     */
    public static void applyPose(AbstractClientPlayer player,
            PlayerModel<AbstractClientPlayer> model,
            float partialTick, boolean flying) {
        FlightPose pose = update(player, partialTick);
        // Dev30 ONE flight pose owner: playerAnimator clips
        // exist only on the ground (suitup/landing/slam;
        // SuitAnimState returns IDLE while flying). While a
        // ground clip fades in/out, procedural joints blend
        // by (1-clipW) from its snapshot so landing/takeoff
        // never snap; in sustained flight clipW is 0 and
        // the procedural root+joints below are the whole
        // pose - nothing fights the flat arrow.
        float clipW = SuitBodyAnimations.clipWeight(
                player.getId(), partialTick);
        boolean bodyAnim = clipW > 0.01f;
        if (clipW < 0.99f) {
            // Crossfade, never ownership-flip: procedural
            // joints blend out as the clip fades in (and
            // back in on landing->idle). Snapshot the clip
            // pose first; stance/flight then lerp FROM it
            // by (1-clipW), so no joint jumps at fade start.
            float[] clip = snapshot(model);
            if (clipW <= 0.01f) {
                // Vanilla setupAnim does not reset body y/z
                // or head z; reset before additive pose or
                // it accumulates every frame (dev2 defect).
                model.body.yRot = 0f;
                model.body.zRot = 0f;
                model.head.zRot = 0f;
                if (!player.isPassenger()
                        && !player.isSwimming()) {
                    model.rightLeg.yRot = 0f;
                    model.leftLeg.yRot = 0f;
                }
            }
            applyStance(player, model, partialTick, pose);
            applyFlightRelative(player, model, partialTick,
                    pose);
            if (clipW > 0.01f) {
                blendFromSnapshot(model, clip, clipW);
            }
        }
        // Dev30: no additive layer over clips. Flight has
        // no clip (SuitAnimState), ground clips own their
        // joints outright, procedural flight joints above
        // are the single flight pose. bodyAnim now only
        // widens the arm clamp for landing/slam/suitup.
        if (pose.sneakW > 0.01f && !flying) {
            // Dev27: blend vanilla crouch part pose back
            // to standing defaults; root pitch+sink in
            // update() carries the crouch read rigidly.
            float w = pose.sneakW;
            model.body.xRot = SuitPoseMath.lerp(
                    model.body.xRot, 0f, w);
            model.body.y = SuitPoseMath.lerp(model.body.y, 0f, w);
            model.body.z = SuitPoseMath.lerp(model.body.z, 0f, w);
            model.head.y = SuitPoseMath.lerp(model.head.y, 0f, w);
            model.head.z = SuitPoseMath.lerp(model.head.z, 0f, w);
            model.rightArm.y = SuitPoseMath.lerp(
                    model.rightArm.y, 2f, w);
            model.leftArm.y = SuitPoseMath.lerp(
                    model.leftArm.y, 2f, w);
            model.rightArm.z = SuitPoseMath.lerp(
                    model.rightArm.z, 0f, w);
            model.leftArm.z = SuitPoseMath.lerp(
                    model.leftArm.z, 0f, w);
            model.rightArm.xRot -= 0.4f * w;
            model.leftArm.xRot -= 0.4f * w;
            model.rightLeg.y = SuitPoseMath.lerp(
                    model.rightLeg.y, 12f, w);
            model.leftLeg.y = SuitPoseMath.lerp(
                    model.leftLeg.y, 12f, w);
            model.rightLeg.z = SuitPoseMath.lerp(
                    model.rightLeg.z, 0f, w);
            model.leftLeg.z = SuitPoseMath.lerp(
                    model.leftLeg.z, 0f, w);
        }
        if (pose.deadW > 0.01f) {
            applyDeadSag(model, pose.deadW);
        }

        if (pose.castCategory != null
                && pose.castCategory
                        != SuitAnimCategory.NONE) {
            long now = player.level().getGameTime();
            float age = (now - pose.castStartTick) + partialTick;
            int duration = SuitPoseMath
                    .castDuration(pose.castCategory);
            int total = SuitPoseMath.castTotalTicks(
                    duration, pose.castHoldTicks);
            if (age < 0 || age > total) {
                pose.castCategory = null;
                pose.castAbility = null;
                pose.castHoldTicks = 0;
            } else {
                // Cast overrides arms/torso only; root and
                // legs keep the flight pose (spec). Hold/
                // channel plateau + capped shake (dev12).
                applyCast(model, pose.castCategory,
                        SuitPoseMath.castEnvelope(age, duration,
                                pose.castHoldTicks),
                        1f - pose.flyBlend, age, duration,
                        pose.castHoldTicks, pose.castAbility);
            }
        }

        clampArm(model.rightArm, true, bodyAnim);
        clampArm(model.leftArm, false, bodyAnim);
        model.hat.copyFrom(model.head);
        model.jacket.copyFrom(model.body);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);
    }

    /** Joint rotations snapshot for clip crossfade:
     *  body/head/arms/legs x,y,z (18 floats, render-only,
     *  one small array per suited player per frame). */
    private static float[] snapshot(
            PlayerModel<AbstractClientPlayer> m) {
        return new float[]{
            m.body.xRot, m.body.yRot, m.body.zRot,
            m.head.xRot, m.head.yRot, m.head.zRot,
            m.rightArm.xRot, m.rightArm.yRot, m.rightArm.zRot,
            m.leftArm.xRot, m.leftArm.yRot, m.leftArm.zRot,
            m.rightLeg.xRot, m.rightLeg.yRot, m.rightLeg.zRot,
            m.leftLeg.xRot, m.leftLeg.yRot, m.leftLeg.zRot};
    }

    private static void blendFromSnapshot(
            PlayerModel<AbstractClientPlayer> m, float[] c,
            float clipW) {
        ModelPart[] parts = {m.body, m.head, m.rightArm,
            m.leftArm, m.rightLeg, m.leftLeg};
        for (int i = 0; i < parts.length; i++) {
            parts[i].xRot = SuitPoseMath.lerp(parts[i].xRot,
                    c[i * 3], clipW);
            parts[i].yRot = SuitPoseMath.lerp(parts[i].yRot,
                    c[i * 3 + 1], clipW);
            parts[i].zRot = SuitPoseMath.lerp(parts[i].zRot,
                    c[i * 3 + 2], clipW);
        }
    }

    /**
     * Relative flight joints on top of the root transform.
     * Torso spine differential + shoulder-line roll into
     * the bank, hips counter, head counter-pitch/roll and
     * yaw into the turn, low-side arm abducts / high-side
     * tucks, legs together toes-pointed read in cruise,
     * soles presented in brake. All angles small: plates
     * stay overlapped at every joint.
     */
    private static void applyFlightRelative(
            AbstractClientPlayer player,
            PlayerModel<AbstractClientPlayer> model,
            float partialTick, FlightPose pose) {
        float b = Math.max(pose.flyBlend,
                Math.min(1f, pose.landW));
        if (b <= 0.01f) return;
        float roll = pose.roll;

        model.body.xRot = SuitPoseMath.lerp(model.body.xRot,
                pose.relTorsoX, b);
        model.body.yRot = SuitPoseMath.lerp(model.body.yRot,
                -pose.yawOff * 0.45f, b);
        // Shoulder line rolls more than hips: torso zRot
        // sign follows existing suit convention (negative
        // = top toward right, into a right bank).
        model.body.zRot = SuitPoseMath.lerp(model.body.zRot,
                -roll * 0.22f, b);

        model.head.xRot = SuitPoseMath.lerp(model.head.xRot,
                pose.relHeadX, b);
        model.head.yRot += (pose.yawOff * 0.80f
                + SuitPoseMath.clamp(pose.yawRate * 0.002f,
                        -0.25f, 0.25f)) * b;
        // Head counter-roll 60% of bank (sign per existing
        // convention; capture-verify, see report).
        model.head.zRot = SuitPoseMath.lerp(model.head.zRot,
                roll * 0.60f, b);

        float rightOut = pose.relArmOut + roll * 0.22f;
        float leftOut = pose.relArmOut - roll * 0.22f;
        float rightArmX = pose.relArmX
                + Math.max(0f, -roll) * 0.12f;
        float leftArmX = pose.relArmX
                + Math.max(0f, roll) * 0.12f;
        model.rightArm.xRot = SuitPoseMath.lerp(
                model.rightArm.xRot, rightArmX, b);
        model.leftArm.xRot = SuitPoseMath.lerp(
                model.leftArm.xRot, leftArmX, b);
        model.rightArm.zRot = SuitPoseMath.lerp(
                model.rightArm.zRot, rightOut, b);
        model.leftArm.zRot = SuitPoseMath.lerp(
                model.leftArm.zRot, -leftOut, b);

        // Leg targets are the shared pose fields verbatim
        // (bank/sway already folded in by update) so the
        // rendered boots and SuitFlames anchors agree.
        model.rightLeg.xRot = SuitPoseMath.lerp(
                model.rightLeg.xRot, pose.legRelXR, b);
        model.leftLeg.xRot = SuitPoseMath.lerp(
                model.leftLeg.xRot, pose.legRelXL, b);
        model.rightLeg.zRot = SuitPoseMath.lerp(
                model.rightLeg.zRot, pose.legOutZR, b);
        model.leftLeg.zRot = SuitPoseMath.lerp(
                model.leftLeg.zRot, -pose.legOutZL, b);
        // Toes together/pointed read in cruise (tiny yaw).
        model.rightLeg.yRot = SuitPoseMath.lerp(
                model.rightLeg.yRot, 0.04f * pose.cruiseW, b);
        model.leftLeg.yRot = SuitPoseMath.lerp(
                model.leftLeg.yRot, -0.04f * pose.cruiseW, b);
    }

    /**
     * Straight-arm idle stance + dev12 run gait. Idle is
     * additive on the vanilla pose and EXACTLY as before at
     * gaitW=0 (straight arms, stagger, breathing). As gaitW
     * rises the limbs blend to absolute procedural targets
     * from the shared stride phase (SuitPoseMath gait*):
     * forward lean (root in Pre + local torso), powerful
     * asymmetric stride, counter-phase gauntlet pump with
     * inward fist turn, torso twist/roll, plant dip, head
     * counter-rotated stable. Walk vs sprint blend by
     * sprintW; cadence/amplitude already speed-scaled in
     * update(). Fades out into flight, off for crouch/swim/
     * ride/elytra/sleep, per-arm off while that arm aims/
     * blocks/swings so vanilla owns it. Cast (applied after)
     * still overrides arms/torso; flight joints after that.
     */
    private static void applyStance(AbstractClientPlayer player,
            PlayerModel<AbstractClientPlayer> model,
            float partialTick, FlightPose pose) {
        float stance = SuitPoseMath.stanceWeight(pose.flyBlend,
                player.isCrouching(),
                player.isSwimming() || player.isFallFlying()
                        || player.isPassenger()
                        || player.isSleeping())
                * (1f - pose.deadW);
        if (stance <= 0.01f) return;

        // Dev22 vanilla run cycle base: grounded moving
        // keeps vanilla leg/arm swing, only heavy lean.
        if (pose.gaitW > 0.05f && pose.flyBlend < 0.05f) {
            model.body.xRot += 0.07f * pose.sprintW * stance;
            model.head.xRot -= 0.05f * pose.sprintW * stance;
            return;
        }
        float gaitW = pose.gaitW;
        float sprintW = pose.sprintW;
        float phase = pose.gaitPhase;
        // Blend actually applied to joints: dead suit shuffles
        // at reduced amplitude under its sag (applied after).
        float gait = stance * gaitW
                * (1f - 0.45f * pose.deadW);
        float idle = stance * (1f - gaitW);
        float time = player.tickCount + partialTick;
        // Breathing ~3.5s; arm settle lags the chest rise.
        float breathe = (float) Math.sin(time * 0.09f);
        float breatheLag = (float) Math.sin(time * 0.09f - 0.7f);
        // Backpedal/strafe: shorter stride, no charge lean
        // (lean already gated by gaitForward in update).
        float ampScale = (0.78f
                + 0.22f * Math.max(0f, pose.gaitForward)
                - 0.10f * Math.max(0f, -pose.gaitForward))
                * (1f - 0.35f * pose.deadW);

        // Legs: idle wide planted + stagger blends into the
        // stride. Absolute gait targets (vanilla scissor is
        // fully replaced at gaitW=1, never amplified).
        float legOut = SuitPoseMath.lerp(
                SuitPoseMath.STANCE_LEG_OUT_Z,
                SuitPoseMath.gaitLegOutZ(sprintW), gaitW)
                * stance;
        model.rightLeg.zRot += legOut;
        model.leftLeg.zRot += -legOut;
        model.rightLeg.xRot = SuitPoseMath.lerp(
                model.rightLeg.xRot
                        + SuitPoseMath.STANCE_LEG_STAGGER_X
                                * idle,
                SuitPoseMath.gaitLegX(true, phase, sprintW,
                        ampScale),
                gait);
        model.leftLeg.xRot = SuitPoseMath.lerp(
                model.leftLeg.xRot
                        - SuitPoseMath.STANCE_LEG_STAGGER_X
                                * idle,
                SuitPoseMath.gaitLegX(false, phase, sprintW,
                        ampScale),
                gait);
        // Hip counter-yaw against the shoulder twist.
        float twist = SuitPoseMath.gaitTwist(phase, sprintW);
        model.rightLeg.yRot += -twist * 0.30f * gait;
        model.leftLeg.yRot += -twist * 0.30f * gait;

        // Torso: idle chest arch blends into gait lean +
        // plant dip; roll toward the planted leg; shoulder
        // twist counter to hips. Root lean (Pre) adds under
        // all of this, pelvis carried rigidly.
        float dip = SuitPoseMath.gaitDip(phase, sprintW);
        float roll = SuitPoseMath.gaitRoll(phase, sprintW);
        model.body.xRot += SuitPoseMath.lerp(
                SuitPoseMath.STANCE_CHEST_X
                        + breathe * SuitPoseMath.BREATHE_CHEST_X,
                SuitPoseMath.gaitTorsoX(sprintW) + dip,
                gaitW) * stance;
        model.body.zRot += roll * gait
                + SuitPoseMath.STANCE_BODY_LIST_Z * idle;
        float bodyYaw = SuitPoseMath.STANCE_BODY_YAW_Y * idle
                + twist * gait;
        model.body.yRot += bodyYaw;

        // Head high and STABLE: counters root lean + torso
        // pitch (72%, net chin ~5deg up at sprint), twist
        // (85%), roll (80%) and plant dip
        // (70%) so the visor stays level and locked forward
        // while the heavy body charges under it. Vanilla look
        // pitch/yaw underneath still aims the gaze.
        model.head.xRot += (SuitPoseMath.STANCE_HEAD_X
                - breathe * SuitPoseMath.BREATHE_HEAD_X) * idle
                - (pose.gaitLean
                        + SuitPoseMath.gaitTorsoX(sprintW)
                                * gait)
                        * 0.72f
                - dip * 0.70f * gait
                - 0.02f * sprintW * gait;
        model.head.yRot -= SuitPoseMath.STANCE_BODY_YAW_Y
                * idle * 0.85f + twist * gait * 0.85f;
        model.head.zRot -= roll * gait * 0.80f
                + SuitPoseMath.STANCE_BODY_LIST_Z * idle * 0.75f;

        // Arms: idle LOCKED straight down (owner target
        // 2026-12-25, absolute targets - vanilla idle sway
        // must not leak in) blends into the counter-phase
        // pump. No vanilla-swing amplification: that plus
        // the back clamp was the stiff-arm defect.
        boolean rightFree = armFree(model.rightArmPose)
                && !swinging(player, InteractionHand.MAIN_HAND);
        boolean leftFree = armFree(model.leftArmPose)
                && !swinging(player, InteractionHand.OFF_HAND);
        float lag = (float) Math.cos(phase - 0.9f) * 0.030f;
        float armOut = SuitPoseMath.lerp(
                SuitPoseMath.STANCE_ARM_OUT_Z + breatheLag
                        * SuitPoseMath.BREATHE_ARM_Z * idle,
                SuitPoseMath.gaitArmOutZ(sprintW) + lag,
                gaitW);
        if (rightFree) {
            float targetX = SuitPoseMath.gaitArmX(true, phase,
                    sprintW, ampScale);
            model.rightArm.xRot = SuitPoseMath.lerp(
                    model.rightArm.xRot,
                    SuitPoseMath.STANCE_ARM_READY_X
                            - SuitPoseMath.STANCE_ARM_ASYM_X,
                    idle);
            model.rightArm.xRot = SuitPoseMath.lerp(
                    model.rightArm.xRot, targetX, gait);
            model.rightArm.zRot = SuitPoseMath.lerp(
                    model.rightArm.zRot, armOut, stance);
            model.rightArm.yRot = SuitPoseMath.lerp(
                    model.rightArm.yRot,
                    -SuitPoseMath.gaitFistTurn(targetX, sprintW),
                    gait);
        }
        if (leftFree) {
            float targetX = SuitPoseMath.gaitArmX(false, phase,
                    sprintW, ampScale);
            model.leftArm.xRot = SuitPoseMath.lerp(
                    model.leftArm.xRot,
                    SuitPoseMath.STANCE_ARM_READY_X
                            + SuitPoseMath.STANCE_ARM_ASYM_X,
                    idle);
            model.leftArm.xRot = SuitPoseMath.lerp(
                    model.leftArm.xRot, targetX, gait);
            model.leftArm.zRot = SuitPoseMath.lerp(
                    model.leftArm.zRot, -armOut, stance);
            model.leftArm.yRot = SuitPoseMath.lerp(
                    model.leftArm.yRot,
                    SuitPoseMath.gaitFistTurn(targetX, sprintW),
                    gait);
        }
    }

    /** Vanilla owns aiming/blocking/horn arms; stance only
     *  poses empty or item-holding arms. Held items still
     *  follow: ItemInHandLayer reads these rotations. */
    private static boolean armFree(HumanoidModel.ArmPose armPose) {
        return armPose == HumanoidModel.ArmPose.EMPTY
                || armPose == HumanoidModel.ArmPose.ITEM;
    }

    private static boolean swinging(AbstractClientPlayer player,
                                    InteractionHand hand) {
        return player.swinging && player.swingingArm == hand;
    }

    /** Dead suit: power empty, plates sag. The only slump
     *  in the whole pose set - hunched torso, dropped head,
     *  tucked hanging arms, merged legs, slight list. */
    private static void applyDeadSag(
            PlayerModel<AbstractClientPlayer> model, float sag) {
        model.body.xRot = SuitPoseMath.lerp(model.body.xRot,
                SuitPoseMath.DEAD_BODY_X, sag);
        model.body.zRot = SuitPoseMath.lerp(model.body.zRot,
                SuitPoseMath.DEAD_BODY_LIST_Z, sag);
        model.head.xRot = SuitPoseMath.lerp(model.head.xRot,
                model.head.xRot + SuitPoseMath.DEAD_HEAD_X, sag);
        model.rightArm.xRot = SuitPoseMath.lerp(
                model.rightArm.xRot, SuitPoseMath.DEAD_ARM_X, sag);
        model.leftArm.xRot = SuitPoseMath.lerp(
                model.leftArm.xRot, SuitPoseMath.DEAD_ARM_X, sag);
        model.rightArm.zRot = SuitPoseMath.lerp(
                model.rightArm.zRot,
                SuitPoseMath.DEAD_ARM_OUT_Z, sag);
        model.leftArm.zRot = SuitPoseMath.lerp(
                model.leftArm.zRot,
                -SuitPoseMath.DEAD_ARM_OUT_Z, sag);
        model.rightLeg.zRot = SuitPoseMath.lerp(
                model.rightLeg.zRot,
                SuitPoseMath.DEAD_LEG_OUT_Z, sag);
        model.leftLeg.zRot = SuitPoseMath.lerp(
                model.leftLeg.zRot,
                -SuitPoseMath.DEAD_LEG_OUT_Z, sag);
    }

    /**
     * Cast clips on top of stance/flight. Envelope e:
     * negative = anticipation wind-up (arms pull back/down,
     * body coils), 1 = full extension hold (the instant
     * server effect reads as landing here), then recover.
     * groundWeight fades leg braces out in flight, where
     * the plank owns the legs.
     */
    private static void applyCast(
            PlayerModel<AbstractClientPlayer> model,
            SuitAnimCategory cat, float e,
            float groundWeight, float age, int duration,
            int holdTicks, SuitAbility ability) {
        float[] t = SuitPoseMath.armTargetsForAbility(ability);
        float act = Math.min(1.14f, Math.max(0f, e));
        float wind = SuitPoseMath.anticipation(e);
        float holdW = SuitPoseMath.holdWeight(age, duration,
                holdTicks);
        // Capped channel tremble (beam recoil / grapple
        // tension / charge shake), smooth in age.
        float shake = SuitPoseMath.castShake(cat, age,
                duration, holdTicks)
                * (float) Math.sin(age * 3.1f);
        model.rightArm.xRot += shake;
        model.leftArm.xRot += shake;
        model.body.xRot += shake * 0.4f;
        switch (cat) {
            case PALM_BLAST -> {
                // Wind up: blast hand pulls back to the ribs,
                // torso coils away. Thrust: palm straight
                // forward at full extension, body twists and
                // leans in behind it, off arm counterbalances
                // back/out, staggered brace legs, eyes on
                // target (chin up against the lean).
                model.rightArm.xRot = SuitPoseMath.lerp(
                        model.rightArm.xRot, t[0], act)
                        + wind * 0.55f;
                // dev24 recoil: blast arm kicks back/up right
                // after discharge, torso absorbs it, then settles.
                float recoil = SuitPoseMath.smooth(
                        (age - duration * 0.32f) / 2f)
                        * (1f - SuitPoseMath.smooth(
                                (age - duration * 0.32f - 3f) / 5f));
                model.rightArm.xRot += 0.16f * recoil;
                model.body.xRot -= 0.05f * recoil;
                model.rightArm.zRot += 0.10f * e; // palm out
                model.leftArm.xRot = SuitPoseMath.lerp(
                        model.leftArm.xRot, t[1], Math.abs(e));
                model.leftArm.zRot += -0.30f * act; // out
                model.body.yRot += -0.28f * e + 0.10f * wind;
                model.body.xRot += 0.10f * act - 0.04f * wind;
                model.head.xRot += -0.08f * act;
                model.head.yRot += 0.18f * act;
                model.leftLeg.xRot += -0.22f * act * groundWeight;
                model.rightLeg.xRot += 0.18f * act * groundWeight;
            }
            case SHOULDER_LAUNCH -> {
                // Pods open: brace crouch, both arms down/out
                // against recoil, wide planted legs, chest
                // braced, eyes stay up over the pods.
                model.rightArm.xRot = SuitPoseMath.lerp(
                        model.rightArm.xRot, t[0], Math.abs(e));
                model.leftArm.xRot = SuitPoseMath.lerp(
                        model.leftArm.xRot, t[1], Math.abs(e));
                model.rightArm.zRot += 0.42f * e;
                model.leftArm.zRot += -0.42f * e;
                // dev24: body jolts at each staggered launch
                // (pods fire 3 ticks apart server-side).
                float jolt = 0f;
                for (int lt : new int[]{0, 3, 6}) {
                    float d = age - duration * 0.32f - lt;
                    if (d >= 0f && d < 4f) {
                        jolt = Math.max(jolt, 1f - d / 4f);
                    }
                }
                model.body.xRot += 0.20f * e - 0.05f * wind
                        + 0.06f * jolt;
                model.head.xRot += 0.04f * jolt;
                model.rightLeg.xRot += -0.28f * e * groundWeight;
                model.leftLeg.xRot += 0.22f * e * groundWeight;
                model.rightLeg.zRot += 0.10f * act * groundWeight;
                model.leftLeg.zRot += -0.10f * act * groundWeight;
                model.head.xRot += -0.12f * e;
            }
            case SHIELD_RAISE -> {
                // Shield arm dips in wind-up, then raises up
                // ACROSS the chest (zRot inward - the old
                // +0.38 raised it out to the side, away from
                // where the shield plate animates to). Guard
                // arm ready, torso turns behind the shield.
                model.leftArm.xRot = SuitPoseMath.lerp(
                        model.leftArm.xRot, t[1],
                        act * (1f - 0.22f * holdW))
                        + wind * 0.35f;
                model.leftArm.zRot = SuitPoseMath.lerp(
                        model.leftArm.zRot, 0.18f, act);
                model.rightArm.xRot = SuitPoseMath.lerp(
                        model.rightArm.xRot, t[0], Math.abs(e));
                model.rightArm.zRot += 0.25f * act;
                model.body.yRot += 0.22f * e;
                model.body.xRot += 0.06f * act;
                model.head.xRot += -0.06f * act;
                model.head.yRot += -0.14f * act;
            }
            case BLINK -> {
                model.rightArm.xRot = SuitPoseMath.lerp(
                        model.rightArm.xRot, t[0], Math.abs(e));
                model.leftArm.xRot = SuitPoseMath.lerp(
                        model.leftArm.xRot, t[1], Math.abs(e));
                model.body.xRot += 0.45f * e;
                model.head.xRot += -0.20f * act;
                model.rightLeg.xRot += 0.5f * e * groundWeight;
                model.leftLeg.xRot += 0.35f * e * groundWeight;
            }
            case OVERDRIVE -> {
                // Both arms thrown up/out, chest arched open.
                // zRot kept at 0.42 (was 0.55): pauldron vs
                // helmet clearance at full raise is the clip
                // risk to verify in capture.
                model.rightArm.xRot = SuitPoseMath.lerp(
                        model.rightArm.xRot, t[0], act)
                        + wind * 0.30f;
                model.leftArm.xRot = SuitPoseMath.lerp(
                        model.leftArm.xRot, t[1], act)
                        + wind * 0.30f;
                model.rightArm.zRot += 0.42f * e;
                model.leftArm.zRot += -0.42f * e;
                model.body.xRot += -0.14f * act + 0.06f * wind;
                model.head.xRot += -0.10f * act;
            }
            case BEAM_BRACE -> {
                // Both palms forward together, leaned in,
                // staggered brace.
                model.rightArm.xRot = SuitPoseMath.lerp(
                        model.rightArm.xRot, t[0], act)
                        + wind * 0.45f;
                model.leftArm.xRot = SuitPoseMath.lerp(
                        model.leftArm.xRot, t[1], act)
                        + wind * 0.45f;
                model.rightArm.zRot += 0.16f * act;
                model.leftArm.zRot += -0.16f * act;
                model.body.xRot += 0.14f * act - 0.04f * wind;
                model.head.xRot += -0.08f * act;
                model.leftLeg.xRot += -0.20f * act * groundWeight;
                model.rightLeg.xRot += 0.20f * act * groundWeight;
            }
            case GRAPPLE -> {
                model.rightArm.xRot = SuitPoseMath.lerp(
                        model.rightArm.xRot, t[0], act)
                        + wind * 0.35f;
                model.leftArm.xRot = SuitPoseMath.lerp(
                        model.leftArm.xRot, t[1], Math.abs(e));
                model.body.yRot += -0.20f * e;
                model.head.xRot += -0.12f * act;
            }
            case SLAM -> {
                // Overhead charge (orbital telegraph holds
                // here, shake growing), then CRASH down:
                // click slam crashes through the snap,
                // held slam crashes as the hold releases.
                float peak = duration * 0.32f;
                float crash = holdTicks > 0
                        ? SuitPoseMath.smooth(
                                (age - peak - holdTicks + 2f) / 3f)
                        : SuitPoseMath.smooth(
                                (age - duration * 0.16f)
                                        / (duration * 0.20f));
                float armX = SuitPoseMath.lerp(t[0], -0.48f,
                        crash);
                model.rightArm.xRot = SuitPoseMath.lerp(
                        model.rightArm.xRot, armX, act)
                        + wind * 0.25f;
                model.leftArm.xRot = SuitPoseMath.lerp(
                        model.leftArm.xRot, armX, act)
                        + wind * 0.25f;
                model.rightArm.zRot += 0.28f * crash * act;
                model.leftArm.zRot += -0.28f * crash * act;
                model.body.xRot += (0.34f * crash - 0.06f)
                        * act - 0.08f * wind;
                model.head.xRot += -0.15f * act
                        + 0.20f * crash * act;
                model.rightLeg.xRot += -0.20f * crash * act
                        * groundWeight;
                model.leftLeg.xRot += 0.16f * crash * act
                        * groundWeight;
            }
            case SCAN -> {
                model.rightArm.xRot = SuitPoseMath.lerp(
                        model.rightArm.xRot, t[0], act)
                        + wind * 0.30f;
                model.rightArm.zRot += 0.45f * e;
                model.head.xRot += 0.10f * e;
                model.head.yRot += -0.20f * act;
            }
            case INJECTOR -> {
                model.leftArm.xRot = SuitPoseMath.lerp(
                        model.leftArm.xRot, t[1], act)
                        + wind * 0.25f;
                model.leftArm.zRot += -0.55f * e;
                model.rightArm.xRot = SuitPoseMath.lerp(
                        model.rightArm.xRot, t[0], Math.abs(e));
                model.head.xRot += 0.18f * act; // watch the arm
            }
            case NONE -> { }
        }
        // Per-ability identity on top of the family pose.
        if (ability != null) {
            switch (ability.id) {
                case "pulse_blast" -> {
                    // Hardest thrust: torso drives behind
                    // the palm, chin locked on target.
                    model.body.yRot += -0.10f * act;
                    model.body.xRot += 0.06f * act;
                    model.head.yRot += 0.06f * act;
                    model.rightLeg.zRot += 0.06f * act
                            * groundWeight;
                }
                case "twin_repulsor" -> {
                    // Both palms forward AND out via arm
                    // YAW (dev21 QA loop2): ModelPart is
                    // Rz*Ry*Rx, so the old zRot roll could
                    // not move forward gauntlets sideways
                    // and they hid behind the torso. Yaw
                    // splays hands to |x|~0.62, matching
                    // TWIN_PALM_SIDE origins; small zRot
                    // remains as palm-orientation roll.
                    float splay = SuitPoseMath.TWIN_SPLAY_YAW
                            * act;
                    model.rightArm.yRot += splay;
                    model.leftArm.yRot += -splay;
                    model.rightArm.zRot += 0.06f * act;
                    model.leftArm.zRot += -0.06f * act;
                    model.body.xRot += 0.05f * act;
                    model.head.xRot += -0.04f * act;
                }
                case "micro_missiles" -> {
                    // Launch recoil dip, then brace holds.
                    float recoil = (float) Math.exp(
                            -Math.max(0f, age - 4f) / 2.5f);
                    model.body.xRot += 0.07f * recoil * act;
                    model.head.xRot -= 0.05f * recoil * act;
                }
                default -> { }
            }
        }
    }

    private static float wrapDegrees(float deg) {
        while (deg > 180f) deg -= 360f;
        while (deg < -180f) deg += 360f;
        return deg;
    }

    /** Hard joint clamp last, whatever the pose asked
     *  for: arms never render backwards RELATIVE to the
     *  torso. Root pitch carries the plank, so no flight
     *  allowance is needed or wanted. */
    private static void clampArm(ModelPart arm, boolean right) {
        clampArm(arm, right, false);
    }

    private static void clampArm(ModelPart arm, boolean right,
            boolean bodyAnim) {
        // Dev18: a PAL body clip owns the joints - the legacy
        // +31deg back clamp truncated cruise arm sweep
        // (58deg) and slam/landing poses. Clip poses clamp
        // to +66deg back instead; cast/procedural unchanged.
        arm.xRot = bodyAnim
                ? Math.max(-3.05f, Math.min(1.15f, arm.xRot))
                : SuitPoseMath.clampArmX(arm.xRot, 0f);
        arm.yRot = Math.max(-0.6f, Math.min(0.6f, arm.yRot));
        arm.zRot = SuitPoseMath.clampArmZ(arm.zRot, right);
    }
}
