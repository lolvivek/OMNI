#!/usr/bin/env python3
"""
Suit plate animation polish (dev21) + Blockbench source.

Blockbench is not installed in the build VM, so the suit
clips are authored here as deterministic edits to the
GeckoLib/Bedrock animation JSON that the Blockbench
GeckoLib plugin exports:

  src/main/resources/assets/omni/animations/suit/
      suit.animation.json

Run:
  python3 tools/polish_suit_animation.py
      apply the polish edits in place + validate
  python3 tools/polish_suit_animation.py --check
      validate only (bones vs geo, easing names vs
      GeckoLib 4.8.6, loop endpoints, pinned timings)
  python3 tools/polish_suit_animation.py --bbmodel
      also (re)generate docs/animations/suit_plates.bbmodel
      from the skin22 hero geo + these clips, for opening
      in Blockbench (GeckoLib Models & Animations plugin)

Design rules (do not break):
- Idle stays EMPTY: pure Minecraft stance, no breathing/
  sway/bob (owner rule, docs/ANIMATION_COMPAT.md).
- Walk/run get NO body bob (dev12 floaty-running defect);
  only secondary plates (wings/thrusters/pods/core) move.
- Assembly/folding armor-part keyframe TIMES and lock
  vectors are pinned: SuitAssemblyVisibility lock ticks
  and TestOmni are derived from them. Polish = easing
  curves + secondary-bone settle keyframes only.
- Cast clip lengths/endpoints are pinned to the Java
  pose timing (SuitAnimations cast controller); clips
  end neutral so stopping never snaps a plate.
- Easing vocabulary: snap-in = easeOutExpo, pop/settle
  = easeOutBack, coil/charge = easeInQuad, gravity slam
  = easeInExpo, mechanical loop = easeInOutCubic, soft
  loop/core = easeInOutSine. All names verified against
  the GeckoLib 4.8.6 jar's EasingType registry.
"""
import argparse
import base64
import json
import os
import sys
import uuid

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ANIM = os.path.join(
    ROOT, "src/main/resources/assets/omni/animations/suit/"
          "suit.animation.json")
GEO = os.path.join(
    ROOT, "src/main/resources/assets/omni/geo/suit/"
          "skin22.geo.json")
TEX = os.path.join(
    ROOT, "src/main/resources/assets/omni/textures/entity/"
          "suit/skin22.png")
BBMODEL = os.path.join(ROOT, "docs/animations/"
                             "suit_plates.bbmodel")

# EasingType registry of GeckoLib 4.8.6 (read from the
# jar: linear/step + in/out/inout x sine/quad/cubic/
# quart/quint/expo/circ/back/elastic/bounce + catmullrom;
# lookup is case-insensitive, we keep camelCase).
GECKOLIB_EASINGS = {"linear", "step", "catmullrom"} | {
    f"ease{side}{family}"
    for side in ("In", "Out", "InOut")
    for family in ("Sine", "Quad", "Cubic", "Quart",
                   "Quint", "Expo", "Circ", "Back",
                   "Elastic", "Bounce")}

# Clip lengths pinned to SuitAnimations/Java pose timing.
PINNED_LENGTHS = {
    "idle": 1.0, "walk": 0.8, "run": 0.62, "fly": 1.6,
    "assembly": 1.9, "faceplate_open": 0.55,
    "faceplate_close": 0.45, "folding": 1.5,
    "palm_blast": 0.55, "shoulder_launch": 0.7,
    "shield_raise": 0.6, "beam_brace": 0.8, "scan": 0.7,
    "slam": 0.65, "grapple": 0.7, "injector": 0.7,
    "blink": 0.5, "overdrive": 1.0,
}

# Assembly lock keyframes (time -> vector) pinned by
# SuitAssemblyVisibility/TestOmni: legs 12/13t, body 16t,
# arms 20/21t, faceplate shut 34t (20t = 1s).
PINNED_ASSEMBLY_LOCKS = {
    ("armorLeftLeg", "position", "0.60"): [0, 0, 0],
    ("armorRightLeg", "position", "0.65"): [0, 0, 0],
    ("armorBody", "position", "0.80"): [0, 0, 0],
    ("armorLeftArm", "position", "1.00"): [0, 0, 0],
    ("armorRightArm", "position", "1.05"): [0, 0, 0],
    ("faceplate", "rotation", "1.70"): [0, 0, 0],
}


def kf(clip, bone, channel, time):
    return clip["bones"][bone][channel][time]


def set_easing(anims, clip_name, bone, channel, time, easing):
    kf(anims[clip_name], bone, channel, time)["easing"] = easing


def add_keyframe(anims, clip_name, bone, channel, time,
                 vector, easing):
    """Insert/replace a settle keyframe, keeping the
    channel's keyframes sorted by time (idempotent)."""
    chan = anims[clip_name]["bones"][bone][channel]
    chan[time] = {"vector": vector, "easing": easing}
    anims[clip_name]["bones"][bone][channel] = {
        t: chan[t] for t in sorted(chan, key=float)}


def polish(anims):
    # ---- assembly (suit-up): plates snap in hard, then
    # settle. Position/rotation easeOutExpo = fast flight,
    # soft arrival exactly on the pinned lock frame;
    # scale easeOutQuint keeps the authored 1.06 overshoot
    # vector without easeOutBack double-overshooting it.
    asm = anims["assembly"]["bones"]
    for bone, channels in asm.items():
        for channel, frames in channels.items():
            for time, frame in frames.items():
                if float(time) == 0.0 or "easing" not in frame:
                    continue
                if channel == "scale" and \
                        frame["easing"] == "easeOutQuad":
                    frame["easing"] = "easeOutQuint"
                elif frame["easing"] == "easeOutCubic":
                    frame["easing"] = "easeOutExpo"
    # Faceplate latch: slam keeps easeInCubic, the -3 -> 0
    # settle gets a tiny easeOutBack bounce (satisfying
    # mechanical latch, ~0.3 degree overshoot).
    set_easing(anims, "assembly", "faceplate", "rotation",
               "1.70", "easeOutBack")
    # Spine unfurls with the same quint settle as scales.
    set_easing(anims, "assembly", "spine", "scale",
               "1.30", "easeOutQuint")

    # ---- folding: accelerate away (easeInCubic kept),
    # shrink easeInQuad -> easeInCubic (no hard stop at
    # 0.01 scale), faceplate pops open easeOutExpo, core
    # flare easeOutBack.
    fold = anims["folding"]["bones"]
    for channels in fold.values():
        for frames in channels.values():
            for frame in frames.values():
                if frame.get("easing") == "easeInQuad":
                    frame["easing"] = "easeInCubic"
    set_easing(anims, "folding", "faceplate", "rotation",
               "0.35", "easeOutExpo")
    set_easing(anims, "folding", "core", "scale",
               "0.25", "easeOutBack")

    # ---- faceplate: expo flip, cubic overshoot arrival,
    # back-ease latch settle both ways.
    set_easing(anims, "faceplate_open", "faceplate",
               "rotation", "0.30", "easeOutExpo")
    set_easing(anims, "faceplate_open", "faceplate",
               "rotation", "0.42", "easeOutCubic")
    set_easing(anims, "faceplate_open", "faceplate",
               "rotation", "0.55", "easeOutBack")
    set_easing(anims, "faceplate_close", "faceplate",
               "rotation", "0.45", "easeOutBack")

    # ---- cast clips: coil (easeInQuad) -> snap/pop
    # (easeOutExpo/easeOutBack) -> sine settle. Lengths
    # and neutral endpoints untouched.
    for palm in ("palm_l", "palm_r"):
        set_easing(anims, "palm_blast", palm, "scale",
                   "0.14", "easeInQuad")
        # settle step so the 2.0 blast scale does not
        # glide home in one flat sine
        add_keyframe(anims, "palm_blast", palm, "scale",
                     "0.38", [1.18, 1.18, 1], "easeOutCubic")
    set_easing(anims, "palm_blast", "core", "scale",
               "0.14", "easeInQuad")
    set_easing(anims, "palm_blast", "core", "scale",
               "0.26", "easeOutBack")
    for thr in ("thruster_l", "thruster_r"):
        set_easing(anims, "palm_blast", thr, "rotation",
                   "0.24", "easeOutExpo")

    for pod, peak in (("pod_l", "0.30"), ("pod_r", "0.36")):
        set_easing(anims, "shoulder_launch", pod, "position",
                   peak, "easeOutBack")
        set_easing(anims, "shoulder_launch", pod, "rotation",
                   peak, "easeOutExpo")
    set_easing(anims, "shoulder_launch", "core", "scale",
               "0.30", "easeOutBack")
    set_easing(anims, "shoulder_launch", "thruster_l",
               "rotation", "0.30", "easeOutExpo")
    set_easing(anims, "shoulder_launch", "thruster_r",
               "rotation", "0.36", "easeOutExpo")

    set_easing(anims, "shield_raise", "shield", "position",
               "0.30", "easeOutExpo")
    set_easing(anims, "shield_raise", "shield", "rotation",
               "0.30", "easeOutExpo")
    set_easing(anims, "shield_raise", "shield", "position",
               "0.60", "easeInOutCubic")
    set_easing(anims, "shield_raise", "shield", "rotation",
               "0.60", "easeInOutCubic")
    set_easing(anims, "shield_raise", "core", "scale",
               "0.30", "easeOutBack")

    set_easing(anims, "beam_brace", "core", "scale",
               "0.22", "easeInQuad")
    for palm in ("palm_l", "palm_r"):
        set_easing(anims, "beam_brace", palm, "scale",
                   "0.38", "easeOutBack")
        # plateau step matching the core's 0.58 hold so
        # hold/channel casts brace instead of deflating
        add_keyframe(anims, "beam_brace", palm, "scale",
                     "0.58", [1.55, 1.55, 1], "easeInOutSine")
    for bone in ("wing_l", "wing_r", "thruster_l",
                 "thruster_r"):
        set_easing(anims, "beam_brace", bone, "rotation",
                   "0.38", "easeOutExpo")
    set_easing(anims, "beam_brace", "cannon", "position",
               "0.38", "easeOutExpo")

    # scan stays sine-smooth (a scanner sweep must not
    # snap); only the visor tilt firms up to cubic.
    for time in ("0.20", "0.45", "0.70"):
        set_easing(anims, "scan", "faceplate", "rotation",
                   time, "easeInOutCubic")

    set_easing(anims, "slam", "armorBody", "position",
               "0.28", "easeInExpo")
    set_easing(anims, "slam", "armorBody", "position",
               "0.45", "easeOutBack")
    for bone in ("thruster_l", "thruster_r", "shield"):
        set_easing(anims, "slam", bone, "rotation",
                   "0.28", "easeOutExpo")
    for bone in ("pod_l", "pod_r", "cannon"):
        set_easing(anims, "slam", bone, "position",
                   "0.28", "easeOutExpo")

    set_easing(anims, "grapple", "core", "scale",
               "0.20", "easeOutBack")
    for thr in ("thruster_l", "thruster_r"):
        set_easing(anims, "grapple", thr, "rotation",
                   "0.25", "easeOutExpo")

    set_easing(anims, "injector", "palm_l", "scale",
               "0.22", "easeOutBack")
    set_easing(anims, "injector", "core", "scale",
               "0.25", "easeOutBack")

    set_easing(anims, "blink", "core", "scale",
               "0.14", "easeInExpo")
    for bone in ("wing_l", "wing_r", "thruster_l",
                 "thruster_r"):
        set_easing(anims, "blink", bone, "rotation",
                   "0.18" if bone.startswith("wing")
                   else "0.20", "easeOutExpo")

    set_easing(anims, "overdrive", "core", "scale",
               "0.22", "easeInQuad")
    for pod in ("pod_l", "pod_r"):
        set_easing(anims, "overdrive", pod, "position",
                   "0.45", "easeOutBack")
    for bone in ("wing_l", "wing_r", "thruster_l",
                 "thruster_r"):
        set_easing(anims, "overdrive", bone, "rotation",
                   "0.45", "easeOutExpo")

    # ---- loops: wings/thrusters firm up to easeInOutCubic
    # (mechanical plates), core/pods keep soft sine.
    # No new body motion anywhere (no-bob rule).
    for clip_name in ("walk", "run", "fly"):
        for bone in ("wing_l", "wing_r", "thruster_l",
                     "thruster_r"):
            chan = anims[clip_name]["bones"][bone]["rotation"]
            for frame in chan.values():
                if frame.get("easing") == "easeInOutSine":
                    frame["easing"] = "easeInOutCubic"
    # Fly phase offsets: wings and thrusters peak a beat
    # apart instead of every plate hitting its extreme on
    # the same 0.80 frame (robotic metronome feel).
    add_keyframe(anims, "fly", "wing_l", "rotation", "0.40",
                 [4, -13, 34], "easeInOutCubic")
    add_keyframe(anims, "fly", "wing_r", "rotation", "0.40",
                 [4, 13, -34], "easeInOutCubic")
    add_keyframe(anims, "fly", "wing_l", "rotation", "1.20",
                 [0, -12, 30], "easeInOutCubic")
    add_keyframe(anims, "fly", "wing_r", "rotation", "1.20",
                 [0, 12, -30], "easeInOutCubic")
    add_keyframe(anims, "fly", "thruster_l", "rotation",
                 "0.40", [-17, 0, 34], "easeInOutCubic")
    add_keyframe(anims, "fly", "thruster_r", "rotation",
                 "0.40", [-17, 0, -34], "easeInOutCubic")
    add_keyframe(anims, "fly", "thruster_l", "rotation",
                 "1.20", [-15, 0, 32], "easeInOutCubic")
    add_keyframe(anims, "fly", "thruster_r", "rotation",
                 "1.20", [-15, 0, -32], "easeInOutCubic")
    return anims


def validate(data, geo_bones):
    errors = []
    anims = data["animations"]
    if set(anims) != set(PINNED_LENGTHS):
        errors.append(
            f"clip set {sorted(anims)} != pinned "
            f"{sorted(PINNED_LENGTHS)} (SuitAnimations "
            "contract)")
    for name, clip in anims.items():
        length = clip.get("animation_length")
        if length != PINNED_LENGTHS.get(name):
            errors.append(f"{name}: length {length} != "
                          f"pinned {PINNED_LENGTHS.get(name)}")
        for bone, channels in clip.get("bones", {}).items():
            if bone not in geo_bones:
                errors.append(f"{name}: bone {bone} not in "
                              "skin22 geo")
            for channel, frames in channels.items():
                if channel not in ("rotation", "position",
                                   "scale"):
                    errors.append(f"{name}/{bone}: bad "
                                  f"channel {channel}")
                times = [float(t) for t in frames]
                if times != sorted(times):
                    errors.append(f"{name}/{bone}/{channel}: "
                                  "keyframes unsorted")
                for time, frame in frames.items():
                    if not 0.0 <= float(time) <= length:
                        errors.append(
                            f"{name}/{bone}/{channel}@{time} "
                            "outside clip length")
                    vec = frame.get("vector")
                    if not (isinstance(vec, list)
                            and len(vec) == 3
                            and all(isinstance(v, (int, float))
                                    for v in vec)):
                        errors.append(
                            f"{name}/{bone}/{channel}@{time}: "
                            f"bad vector {vec}")
                    easing = frame.get("easing")
                    if easing is not None and \
                            easing not in GECKOLIB_EASINGS:
                        errors.append(
                            f"{name}/{bone}/{channel}@{time}: "
                            f"easing {easing} not in "
                            "GeckoLib 4.8.6 registry")
                if clip.get("loop") and len(frames) > 1:
                    first = frames[min(frames, key=float)]
                    last = frames[max(frames, key=float)]
                    if first["vector"] != last["vector"]:
                        errors.append(
                            f"{name}/{bone}/{channel}: loop "
                            "endpoints differ (visible pop)")
    if anims["idle"].get("bones"):
        errors.append("idle must stay empty (pure Minecraft "
                      "stance, no breathing/sway)")
    for clip_name in ("walk", "run"):
        if "armorBody" in anims[clip_name].get("bones", {}):
            errors.append(f"{clip_name}: armorBody motion = "
                          "body bob (dev12 defect, banned)")
    # Dev21 QA: assembly/folding plates converge ONTO the
    # body from close in. Any armor-part position offset
    # beyond 5u on an axis (old body [0,4,7], arms [+-8,2,2],
    # head [0,8,3]) reads as parts floating off/above the
    # player in proof - banned.
    for clip_name in ("assembly", "folding"):
        for bone, channels in \
                anims[clip_name].get("bones", {}).items():
            for time, frame in \
                    channels.get("position", {}).items():
                if any(abs(v) > 5 for v in frame["vector"]):
                    errors.append(
                        f"{clip_name}/{bone}@{time} offset "
                        f"{frame['vector']} too far from body "
                        "(plates must converge onto the body)")
    for (bone, channel, time), vec in \
            PINNED_ASSEMBLY_LOCKS.items():
        try:
            got = kf(anims["assembly"], bone, channel,
                      time)["vector"]
        except KeyError:
            got = None
        if got != vec:
            errors.append(f"assembly lock {bone}/{channel}"
                          f"@{time} = {got}, pinned {vec}")
    return errors


def det_uuid(*parts):
    return str(uuid.uuid5(uuid.NAMESPACE_URL,
                          "omni-suit-plates/" +
                          "/".join(str(p) for p in parts)))


def build_bbmodel(data, geo, model_format="geckolib_model"):
    """Blockbench project: skin22 hero geo bones/cubes +
    every suit clip as bone animators with easing.
    Animation-editing source ONLY - do not export geo
    from it (geo stays generator-owned; see
    docs/BLOCKBENCH_WORKFLOW.md)."""
    bones = geo["bones"]
    elements = []
    group_children = {}
    for bone in bones:
        kids = []
        for i, cube in enumerate(bone.get("cubes", [])):
            origin, size = cube["origin"], cube["size"]
            faces = {}
            for face, uv in cube.get("uv", {}).items():
                u, v = uv["uv"]
                w, h = uv["uv_size"]
                faces[face] = {"uv": [u, v, u + w, v + h],
                               "texture": 0}
            el_uuid = det_uuid("cube", bone["name"], i)
            elements.append({
                "name": f"{bone['name']}_{i}",
                "box_uv": False, "rescale": False,
                "locked": False, "render_order": "default",
                "allow_mirror_modeling": True,
                "from": origin,
                "to": [origin[j] + size[j] for j in range(3)],
                "autouv": 0, "color": 0,
                "origin": bone["pivot"], "rotation": [0, 0, 0],
                "faces": faces, "type": "cube",
                "uuid": el_uuid,
            })
            kids.append(el_uuid)
        group_children[bone["name"]] = kids

    def group(bone):
        kids = list(group_children[bone["name"]])
        for child in bones:
            if child.get("parent") == bone["name"]:
                kids.append(group(child))
        return {
            "name": bone["name"], "origin": bone["pivot"],
            "rotation": [0, 0, 0], "bedrock_binding": "",
            "color": 0, "uuid": det_uuid("bone", bone["name"]),
            "export": True, "mirror_uv": False,
            "isOpen": True, "locked": False,
            "visibility": True, "autouv": 0,
            "selected": False, "children": kids,
        }

    outliner = [group(b) for b in bones if not b.get("parent")]

    animations = []
    for name, clip in data["animations"].items():
        animators = {}
        for bone, channels in clip.get("bones", {}).items():
            keyframes = []
            for channel, frames in channels.items():
                for time, frame in frames.items():
                    vec = frame["vector"]
                    entry = {
                        "channel": channel,
                        "data_points": [{
                            "x": str(vec[0]), "y": str(vec[1]),
                            "z": str(vec[2])}],
                        "uuid": det_uuid("kf", name, bone,
                                         channel, time),
                        "time": float(time),
                        "interpolation": "linear",
                    }
                    if frame.get("easing"):
                        entry["easing"] = frame["easing"]
                    keyframes.append(entry)
            keyframes.sort(key=lambda k: (k["time"],
                                          k["channel"]))
            animators[det_uuid("bone", bone)] = {
                "name": bone, "type": "bone",
                "keyframes": keyframes,
            }
        animations.append({
            "name": name,
            "loop": "loop" if clip.get("loop") else "once",
            "override": False,
            "length": clip["animation_length"],
            "snapping": 20, "selected": False,
            "uuid": det_uuid("anim", name),
            "animators": animators,
        })

    tex_b64 = base64.b64encode(open(TEX, "rb").read()).decode()
    return {
        "meta": {"format_version": "4.10",
                 "model_format": model_format,
                 "box_uv": False},
        "name": "suit_plates",
        "model_identifier": "geometry.omni.suit.skin22",
        "parent": "", "ambientocclusion": True,
        "front_gui_light": "front",
        "visible_box": [4, 4, 0],
        "variable_placeholders": "",
        "resolution": {"width": 128, "height": 128},
        "elements": elements,
        "outliner": outliner,
        "textures": [{
            "path": "skin22.png", "name": "skin22.png",
            "folder": "", "namespace": "", "id": "0",
            "particle": False, "render_mode": "default",
            "render_sides": "auto", "frame_time": 1,
            "frame_order_type": "loop",
            "frame_interpolate": False, "visible": True,
            "mode": "bitmap", "saved": True,
            "uuid": det_uuid("texture", "skin22"),
            "relative_path": "skin22.png",
            "source": "data:image/png;base64," + tex_b64,
        }],
        "animations": animations,
    }


def main(argv=None):
    ap = argparse.ArgumentParser(
        description="Polish/validate suit plate animations")
    ap.add_argument("--check", action="store_true",
                    help="validate only, write nothing")
    ap.add_argument("--bbmodel", action="store_true",
                    help="also regenerate "
                         "docs/animations/suit_plates.bbmodel")
    ap.add_argument("--bbmodel-format",
                    default="animated_entity_model",
                    choices=("geckolib_model",
                             "animated_entity_model"),
                    help="Blockbench plugin format id "
                         "(new GeckoLib Models & Animations "
                         "plugin vs old Animation Utils)")
    args = ap.parse_args(argv)

    data = json.load(open(ANIM))
    geo = json.load(open(GEO))["minecraft:geometry"][0]
    geo_bones = {b["name"] for b in geo["bones"]}

    if not args.check:
        before = json.dumps(data, sort_keys=True)
        polish(data["animations"])
        # indent=1 matches the shipped file's formatting
        # (round-trip verified), so diffs stay reviewable.
        with open(ANIM, "w") as fh:
            fh.write(json.dumps(data, indent=1))
        changed = before != json.dumps(data, sort_keys=True)
        print(f"{'polished' if changed else 'already polished'}"
              f": {ANIM}")

    errors = validate(data, geo_bones)
    anims = data["animations"]
    n_kf = sum(len(frames)
               for clip in anims.values()
               for channels in clip.get("bones", {}).values()
               for frames in channels.values())
    easings = {}
    for clip in anims.values():
        for channels in clip.get("bones", {}).values():
            for frames in channels.values():
                for frame in frames.values():
                    e = frame.get("easing", "linear")
                    easings[e] = easings.get(e, 0) + 1
    print(f"{len(anims)} clips, {n_kf} keyframes, easings: "
          + ", ".join(f"{k}x{v}" for k, v in
                      sorted(easings.items(),
                             key=lambda kv: -kv[1])))
    if errors:
        for err in errors:
            print("ERROR:", err)
        return 1
    print("validation OK (bones, GeckoLib 4.8.6 easings, "
          "loop endpoints, pinned lengths/locks, idle "
          "empty, no walk/run body bob)")

    if args.bbmodel:
        bb = build_bbmodel(data, geo, args.bbmodel_format)
        os.makedirs(os.path.dirname(BBMODEL), exist_ok=True)
        with open(BBMODEL, "w") as fh:
            json.dump(bb, fh, indent=1)
            fh.write("\n")
        print(f"bbmodel: {BBMODEL} "
              f"({len(bb['elements'])} cubes, "
              f"{len(bb['animations'])} animations, "
              f"format {args.bbmodel_format})")
    return 0


if __name__ == "__main__":
    sys.exit(main())
