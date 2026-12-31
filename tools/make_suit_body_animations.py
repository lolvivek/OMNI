#!/usr/bin/env python3
"""Generate playerAnimator (Emotecraft-format) suit body animations.

DEV18 ROOT-CAUSE FIX (measured, standalone PAL deserializer):
dev17 clips used axis keys "x"/"z" - playerAnimator's
Emotecraft format reads x/y/z as POSITION and pitch/yaw/roll
as ROTATION, so every joint rotation parsed as zero (tiny
position offsets instead) and no clip ever posed the body.
ownsJoints() still blocked the procedural hover pose, leaving
straight merged limbs with flames at the procedural anchors -
the user screenshot glitch. Loop also needs returnTick.
Rotations apply DIRECTLY to ModelPart xRot/yRot/zRot
(AnimationApplier.updatePart, no negation), so clips are
authored in VANILLA terms and emitted as pitch/yaw/roll:
  arm/leg x: negative = forward, positive = trail back
  right arm/leg z positive = outward, left negative = outward
  torso x positive = lean forward, head x positive = look down
Body y authored in blocks, positive = up (crouch negative);
emitted x16 negated: PAL position is ModelPart pixels,
down-positive (measured via standalone deserializer).
QA: hover abduction 32deg palms down/back, legs near-parallel down,
4deg abduct, slight trail stagger (dev19 owner: spread/
crossed boots looked weird), walk swing 38deg, run 52deg,
cruise arms swept 58deg + head counter-pitch, landing absorb,
slam overhead-to-crash. No knee/elbow bones without bendy-lib.
Idle absent: no clip = pure Minecraft stance.
"""
import json, math, os
OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main",
                   "resources", "assets", "omni", "player_animation")
D = math.radians
def move(tick, easing="inOutSine", **parts):
    m = {"tick": tick, "easing": easing}
    AXIS = {"x": "pitch", "y": "yaw", "z": "roll"}
    for part, axes in parts.items():
        if part == "body":
            m[part] = {a: round(-v * 16, 4)
                       for a, v in axes.items()}
        else:
            m[part] = {AXIS[a]: round(v, 4)
                       for a, v in axes.items()}
    return m
def clip(name, end, loop, moves):
    return {"name": name, "author": "Omni",
            "emote": {"beginTick": 0, "endTick": end,
                      "stopTick": end, "isLoop": loop,
                      "returnTick": 0, "degrees": False,
                      "moves": moves}}
def gait(name, period, leg, arm, lean, arm_out, bob):
    h, q, moves = period // 2, period // 4, []
    for i, t in enumerate([0, q, h, h + q, period]):
        s = [1, 0, -1, 0, 1][i]
        moves.append(move(t, torso={"x": D(lean), "y": D(5 * s)},
            head={"x": D(-lean * 0.55)},
            rightArm={"x": D(arm * s), "z": D(arm_out)},
            leftArm={"x": D(-arm * s), "z": D(-arm_out)},
            rightLeg={"x": D(-leg * s), "z": D(3)},
            leftLeg={"x": D(leg * s), "z": D(-3)},
            body={"y": bob if i % 2 else 0.0}))
    return clip(name, period, True, moves)
# dev24 reference pass (original poses, no copied assets):
# hover = palms-down stabilisers out to the sides, boots lift;
# landing/slam = three-point fist-down, head down then snap up;
# suit-up = arms out, head bowed, chin lifts at faceplate shut.
# Flight clip angles MATCH the procedural pose endpoints
# (SuitPoseMath relArmX/relArmOutZ/relLegX/relLegOutZ) so
# clip<->procedural crossfades and jet anchors agree:
# hover arm 12/32, leg 7/4 out 2.5; fast arm 34/5 leg 8/1;
# brake arm -30/38 leg -16/-13 out 6. Loop mids move <=2deg
# and legs never swap stagger (that read as jitter and
# walked the soles away from their jets).
HOVER = dict(torso={"x": D(-4)}, head={"x": D(5)},
             rightArm={"x": D(12), "z": D(32)},
             leftArm={"x": D(12), "z": D(-32)},
             rightLeg={"x": D(7), "z": D(2.5)},
             leftLeg={"x": D(4), "z": D(-2.5)}) # legs down parallel, slight stagger
# Brake flare: palms forward/out (air-brake), soles presented,
# chest up. Entered from hover OR cruise, so it sits between
# them (arms -30, not a full reverse) and loops subtly.
BRAKE = dict(torso={"x": D(-8)}, head={"x": D(10)},
             rightArm={"x": D(-30), "z": D(38)},
             leftArm={"x": D(-30), "z": D(-38)},
             rightLeg={"x": D(-16), "z": D(6)},
             leftLeg={"x": D(-13), "z": D(-6)})
CLIPS = {
    "suit_walk": gait("suit_walk", 20, 38, 28, 7, 8, -0.025),
    "suit_run": gait("suit_run", 14, 52, 40, 12, 10, -0.04),
    "suit_hover": clip("suit_hover", 40, True, [
        move(0, **HOVER),
        move(20, torso={"x": D(-5)}, head={"x": D(6)},
             rightArm={"x": D(13), "z": D(33)},
             leftArm={"x": D(13), "z": D(-33)},
             rightLeg={"x": D(7), "z": D(2.5)},
             leftLeg={"x": D(4), "z": D(-2.5)}),
        move(40, **HOVER)]),
    "suit_fast_flight": clip("suit_fast_flight", 30, True, [
        move(0, torso={"x": D(2)}, head={"x": D(-72)},
             rightArm={"x": D(34), "z": D(5)},
             leftArm={"x": D(34), "z": D(-5)},
             rightLeg={"x": D(8), "z": D(1)},
             leftLeg={"x": D(8), "z": D(-1)}), # arrow legs together toes back
        move(15, torso={"x": D(2)}, head={"x": D(-73)},
             rightArm={"x": D(35), "z": D(5)},
             leftArm={"x": D(35), "z": D(-5)},
             rightLeg={"x": D(8), "z": D(1)},
             leftLeg={"x": D(8), "z": D(-1)}),
        move(30, torso={"x": D(2)}, head={"x": D(-72)},
             rightArm={"x": D(34), "z": D(5)},
             leftArm={"x": D(34), "z": D(-5)},
             rightLeg={"x": D(8), "z": D(1)},
             leftLeg={"x": D(8), "z": D(-1)})]),
    "suit_brake": clip("suit_brake", 36, True, [
        move(0, **BRAKE),
        move(18, torso={"x": D(-9)}, head={"x": D(11)},
             rightArm={"x": D(-31), "z": D(39)},
             leftArm={"x": D(-31), "z": D(-39)},
             rightLeg={"x": D(-16), "z": D(6)},
             leftLeg={"x": D(-13), "z": D(-6)}),
        move(36, **BRAKE)]),
    "suit_takeoff": clip("suit_takeoff", 16, False, [
        move(0, "outSine", torso={"x": D(8)}, head={"x": D(-4)},
             rightArm={"x": D(18), "z": D(22)},
             leftArm={"x": D(18), "z": D(-22)},
             rightLeg={"x": D(-14), "z": D(5)},
             leftLeg={"x": D(10), "z": D(-5)}, body={"y": -0.05}),
        move(7, "inOutSine", torso={"x": D(0)}, head={"x": D(2)},
             rightArm={"x": D(16), "z": D(32)},
             leftArm={"x": D(16), "z": D(-32)},
             rightLeg={"x": D(8), "z": D(4)},
             leftLeg={"x": D(6), "z": D(-4)}, body={"y": 0.02}),
        move(16, "outSine", **HOVER)]),
    "suit_landing": clip("suit_landing", 22, False, [
        move(0, "outSine", torso={"x": D(2)}, head={"x": D(10)},
             rightArm={"x": D(-20), "z": D(34)},
             leftArm={"x": D(22), "z": D(-42)},
             rightLeg={"x": D(-20), "z": D(6)},
             leftLeg={"x": D(16), "z": D(-6)}, body={"y": -0.02}),
        move(8, "inOutSine", torso={"x": D(28)}, head={"x": D(24)},
             rightArm={"x": D(-68), "z": D(14)},
             leftArm={"x": D(48), "z": D(-46)},
             rightLeg={"x": D(-48), "z": D(8)},
             leftLeg={"x": D(34), "z": D(-8)}, body={"y": -0.16}),
        move(14, "outSine", torso={"x": D(24)}, head={"x": D(19)},
             rightArm={"x": D(-72), "z": D(13)},
             leftArm={"x": D(43), "z": D(-43)},
             rightLeg={"x": D(-43), "z": D(8)},
             leftLeg={"x": D(30), "z": D(-8)}, body={"y": -0.13}),
        move(22, "outSine", torso={"x": D(2)}, head={"x": D(-6)},
             rightArm={"x": D(-6), "z": D(6)},
             leftArm={"x": D(4), "z": D(-6)},
             rightLeg={"x": D(-8), "z": D(4)},
             leftLeg={"x": D(6), "z": D(-4)}, body={"y": 0.0})]),
    "suit_slam": clip("suit_slam", 24, False, [
        move(0, "outSine", torso={"x": D(-4)}, head={"x": D(14)},
             rightArm={"x": D(-84), "z": D(24)},
             leftArm={"x": D(40), "z": D(-46)},
             rightLeg={"x": D(-30), "z": D(9)},
             leftLeg={"x": D(26), "z": D(-9)}, body={"y": 0.04}),
        move(8, "inQuad", torso={"x": D(38)}, head={"x": D(30)},
             rightArm={"x": D(-80), "z": D(12)},
             leftArm={"x": D(62), "z": D(-54)},
             rightLeg={"x": D(-58), "z": D(10)},
             leftLeg={"x": D(44), "z": D(-10)}, body={"y": -0.20}),
        move(15, "outSine", torso={"x": D(32)}, head={"x": D(24)},
             rightArm={"x": D(-72), "z": D(12)},
             leftArm={"x": D(54), "z": D(-50)},
             rightLeg={"x": D(-50), "z": D(9)},
             leftLeg={"x": D(38), "z": D(-9)}, body={"y": -0.17}),
        move(24, "outSine", torso={"x": D(2)}, head={"x": D(-8)},
             rightArm={"x": D(-8), "z": D(7)},
             leftArm={"x": D(5), "z": D(-7)},
             rightLeg={"x": D(-10), "z": D(5)},
             leftLeg={"x": D(7), "z": D(-5)}, body={"y": 0.0})]),
    "suit_suitup": clip("suit_suitup", 38, False, [
        move(0, "outSine", torso={"x": D(4)}, head={"x": D(16)},
             rightArm={"x": D(6), "z": D(16)},
             leftArm={"x": D(6), "z": D(-16)},
             rightLeg={"x": 0.0, "z": D(4)},
             leftLeg={"x": 0.0, "z": D(-4)}, body={"y": 0.0}),
        move(16, "inOutSine", torso={"x": D(2)}, head={"x": D(12)},
             rightArm={"x": D(10), "z": D(26)},
             leftArm={"x": D(10), "z": D(-26)},
             rightLeg={"x": 0.0, "z": D(5)},
             leftLeg={"x": 0.0, "z": D(-5)}, body={"y": -0.02}),
        move(28, "inOutSine", torso={"x": D(-2)}, head={"x": D(6)},
             rightArm={"x": D(14), "z": D(32)},
             leftArm={"x": D(14), "z": D(-32)},
             rightLeg={"x": 0.0, "z": D(5)},
             leftLeg={"x": 0.0, "z": D(-5)}, body={"y": 0.01}),
        move(38, "outSine", torso={"x": 0.0}, head={"x": D(-4)},
             rightArm={"x": 0.0, "z": D(4)},
             leftArm={"x": 0.0, "z": D(-4)},
             rightLeg={"x": 0.0, "z": D(3)},
             leftLeg={"x": 0.0, "z": D(-3)}, body={"y": 0.0})])
}
if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    for name, data in CLIPS.items():
        path = os.path.join(OUT, name + ".json")
        with open(path, "w") as f:
            json.dump(data, f, indent=1)
        print("wrote", path)
