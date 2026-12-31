#!/usr/bin/env python3
"""Generate the SOULFORGE Spectral Hands GeckoLib assets (dev12).

Remake of the old code-drawn giant blocky hands: two mirrored
geo models (right/left) with articulated fingers (3 phalanges
each + opposed thumb), tapered palm/wrist/forearm wisp, one
translucent spectral-blue texture, and per-side animation
clips (summon / idle / grab / hold / slam / release).

Proportions (geo units, 16 = 1 block, before the 0.90 spawn
scale in SpectralArsenal): palm+fingers ~24u long, palm
10.4u wide, whole hand incl. forearm wisp ~32u. Human ratio
(length:width ~2:1), imposing next to a 1.8-block player but
no longer a 3+ block slab.

Orientation contract (matches SpectralModelRenderer):
palm faces -Z (model front = punch/grab direction), fingers
+Y, back of hand +Z toward the owner. Finger curl is +X
rotation (tips fold toward the palm). GeckoLib's entity-yaw
render transform mirrors model X on screen: the base build
(thumb at model -X) therefore reads as the anatomical LEFT
hand in game, and its exact X mirror reads as RIGHT. The
emitted filenames follow the in-game anatomy (dev37 owner
correction: thumbs must sit medially, toward the body, in
back, front and first-person views), so no negative-scale
winding flip is ever needed.

Run: python3 tools/make_spectral_hand.py
Outputs:
  assets/omni/geo/spectral_hand_{right,left}.geo.json
  assets/omni/animations/spectral_hand_{right,left}.animation.json
  assets/omni/textures/entity/spectral_hand.png
"""
import json
import math
import os
import random

from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(__file__), "..",
                    "src/main/resources/assets/omni")
Y_OFF = -8.5          # shift so palm centre sits at entity origin
TEX = 128
CELL = 16

# Texture swatches: name -> (col, row) in the 8x8 grid.
SWATCH = {
    "deep": (0, 0), "azure": (1, 0), "pale": (2, 0),
    "core": (3, 0), "sigil": (4, 0), "gold": (5, 0),
    "pad": (6, 0), "back": (7, 0), "finger": (0, 1),
    "wisp": (1, 1), "edge": (2, 1), "knuckle": (3, 1),
}


def face_uv(mat):
    col, row = SWATCH[mat]
    u, v = col * CELL + 0.5, row * CELL + 0.5
    face = {"uv": [u, v], "uv_size": [CELL - 1, CELL - 1]}
    return {side: dict(face) for side in
            ("east", "north", "west", "south", "up", "down")}


class Hand:
    """Base bone/cube builder (in-game left); mirror is right."""

    def __init__(self):
        self.bones = {}   # name -> {pivot, parent, cubes}

    def bone(self, name, pivot, parent=None):
        self.bones[name] = {
            "pivot": [pivot[0], pivot[1] + Y_OFF, pivot[2]],
            "parent": parent, "cubes": []}

    def cube(self, bone, centre, size, mat, rot=None):
        c = {"origin": [round(centre[0] - size[0] / 2, 3),
                        round(centre[1] + Y_OFF - size[1] / 2, 3),
                        round(centre[2] - size[2] / 2, 3)],
             "size": [round(s, 3) for s in size],
             "uv": face_uv(mat)}
        if rot:
            c["rotation"] = [round(r, 2) for r in rot]
            c["pivot"] = [round(centre[0], 3),
                          round(centre[1] + Y_OFF, 3),
                          round(centre[2], 3)]
        self.bones[bone]["cubes"].append(c)


# Finger table: name, base x, widths, segment lengths.
FINGERS = [
    ("index",  -3.9, 2.5, (3.6, 2.9, 2.7)),
    ("middle", -1.3, 2.6, (4.0, 3.3, 3.1)),
    ("ring",    1.3, 2.5, (3.8, 3.0, 2.8)),
    ("pinky",   3.8, 2.1, (3.0, 2.3, 2.1)),
]
FINGER_BASE_Y = 12.3


def build_hand():
    h = Hand()
    h.bone("hand", (0, 8.5, 0))
    h.bone("wrist", (0, 0, 0), "hand")
    h.bone("palm", (0, 1.5, 0), "wrist")

    # ---- forearm: tapered spectral tail + cuff ring ----
    h.cube("wrist", (0, -1.4, 0), (6.6, 3.0, 2.7), "deep")
    h.cube("wrist", (0, -3.6, 0.15), (5.1, 2.8, 2.3), "azure")
    h.cube("wrist", (0, -5.7, 0.3), (3.5, 2.6, 1.8), "wisp")
    for i, dx in enumerate((-1.7, 0.0, 1.7)):  # dissolving shards
        h.cube("wrist", (dx, -7.3 - abs(dx) * 0.35, 0.4),
               (1.15, 2.2 - abs(dx) * 0.4, 1.0), "wisp",
               rot=(6, 0, dx * 7))
    for i in range(8):  # cuff ring of alternating rune blocks
        a = math.pi * 2 * i / 8
        h.cube("wrist", (math.cos(a) * 4.05, 0.25,
                         math.sin(a) * 2.15),
               (1.75, 1.2, 1.05),
               "gold" if i % 2 else "sigil",
               rot=(0, -math.degrees(a), 0))
    h.cube("wrist", (0, 1.15, 0), (7.5, 2.6, 3.0), "deep")

    # ---- palm: layered tapered slabs, mounds, sigils ----
    h.cube("palm", (0, 4.7, 0), (9.1, 6.6, 3.2), "azure")
    h.cube("palm", (0, 9.7, 0.1), (10.2, 5.8, 3.3), "azure")
    h.cube("palm", (0, 12.25, 0), (10.4, 2.1, 3.5), "knuckle")
    for s in (-1, 1):  # bevelled side walls
        h.cube("palm", (s * 4.95, 7.9, 0), (1.6, 9.2, 2.7),
               "edge", rot=(0, 0, -s * 7))
    # Palm-side mounds + centre plate + sigil (palm = -Z).
    h.cube("palm", (-3.05, 5.5, -1.72), (4.2, 6.9, 1.1),
           "pad", rot=(-6, 0, 13))
    h.cube("palm", (3.4, 6.3, -1.68), (3.2, 6.1, 1.0),
           "pad", rot=(-5, 0, -8))
    h.cube("palm", (0, 8.7, -1.78), (5.5, 6.3, 0.7), "pad")
    h.cube("palm", (0, 8.7, -2.28), (2.7, 2.7, 0.45),
           "sigil", rot=(0, 0, 45))
    h.cube("palm", (0, 8.7, -2.55), (1.35, 1.35, 0.4),
           "core", rot=(0, 0, 45))
    # Back plate + big sigil (owner sees this side).
    h.cube("palm", (0, 8.3, 1.82), (7.6, 8.7, 0.8), "back")
    h.cube("palm", (0, 8.7, 2.38), (3.7, 3.7, 0.5),
           "sigil", rot=(0, 0, 45))
    h.cube("palm", (0, 8.7, 2.68), (2.0, 2.0, 0.45),
           "pale", rot=(0, 0, 45))
    h.cube("palm", (0, 8.7, 2.92), (0.95, 0.95, 0.4),
           "gold", rot=(0, 0, 45))
    for name, fx, fw, _ in FINGERS:  # knuckle caps + gold studs
        h.cube("palm", (fx, 12.95, 1.5), (fw - 0.25, 1.8, 0.95),
               "knuckle", rot=(18, 0, 0))
        h.cube("palm", (fx, 13.05, 2.05), (0.8, 0.8, 0.4),
               "gold", rot=(0, 0, 45))

    # ---- fingers: 3 articulated phalanges each ----
    for name, fx, fw, lens in FINGERS:
        y = FINGER_BASE_Y
        parent = "palm"
        for seg, ln in enumerate(lens):
            bone = f"finger_{name}_{seg + 1}"
            h.bone(bone, (fx, y, -0.15), parent)
            w = fw - seg * 0.38
            d = 2.55 - seg * 0.42
            cy = y + ln / 2
            h.cube(bone, (fx, cy, -0.15), (w, ln + 0.4, d),
                   "finger")
            # Palm-side pad (brighter) + back ridge.
            h.cube(bone, (fx, cy, -0.15 - d / 2 - 0.16),
                   (w - 0.55, ln - 0.35, 0.42), "pad")
            h.cube(bone, (fx, cy, -0.15 + d / 2 + 0.13),
                   (w * 0.42, ln - 0.5, 0.34), "edge")
            if seg == 2:  # tapered glowing fingertip
                h.cube(bone, (fx, y + ln + 0.42, -0.42),
                       (w - 0.65, 1.25, d - 0.75), "core",
                       rot=(24, 0, 0))
            y += ln
            parent = bone

    # ---- thumb: opposed, 3 segments angled out/forward ----
    pts = [(-4.35, 4.1, -0.75), (-6.55, 7.55, -1.55),
           (-7.85, 10.55, -1.95), (-8.55, 12.95, -2.15)]
    parent = "palm"
    for seg in range(3):
        bone = f"thumb_{seg + 1}"
        h.bone(bone, pts[seg], parent)
        a, b = pts[seg], pts[seg + 1]
        mid = tuple((a[i] + b[i]) / 2 for i in range(3))
        ln = math.dist(a, b)
        tilt_z = math.degrees(math.atan2(-(b[0] - a[0]),
                                         b[1] - a[1]))
        tilt_x = math.degrees(math.atan2(b[2] - a[2],
                                         b[1] - a[1]))
        w = 2.75 - seg * 0.42
        h.cube(bone, mid, (w, ln + 0.45, w - 0.25), "finger",
               rot=(tilt_x, 0, tilt_z))
        pad = (mid[0] + 0.35, mid[1], mid[2] - w / 2 - 0.1)
        h.cube(bone, pad, (w - 0.7, ln - 0.4, 0.4), "pad",
               rot=(tilt_x, 0, tilt_z))
        if seg == 2:
            h.cube(bone, (b[0] - 0.18, b[1] + 0.4, b[2] - 0.25),
                   (1.35, 1.2, 1.15), "core",
                   rot=(24, 0, tilt_z))
        parent = bone
    return h


def mirror_bones(bones):
    """Exact X mirror: pivots/origins flip, Y/Z rotations flip."""
    out = {}
    for name, b in bones.items():
        cubes = []
        for c in b["cubes"]:
            mc = {"origin": [round(-(c["origin"][0]
                                     + c["size"][0]), 3),
                             c["origin"][1], c["origin"][2]],
                  "size": c["size"], "uv": c["uv"]}
            if "rotation" in c:
                r = c["rotation"]
                mc["rotation"] = [r[0], -r[1], -r[2]]
                p = c["pivot"]
                mc["pivot"] = [-p[0], p[1], p[2]]
            cubes.append(mc)
        out[name] = {"pivot": [-b["pivot"][0], b["pivot"][1],
                               b["pivot"][2]],
                     "parent": b["parent"], "cubes": cubes}
    return out


def emit_geo(bones, side):
    geo_bones = []
    for name, b in bones.items():
        entry = {"name": name,
                 "pivot": [round(v, 3) for v in b["pivot"]]}
        if b["parent"]:
            entry["parent"] = b["parent"]
        if b["cubes"]:
            entry["cubes"] = b["cubes"]
        geo_bones.append(entry)
    doc = {"format_version": "1.12.0",
           "minecraft:geometry": [{
               "description": {
                   "identifier": f"geometry.omni_spectral_hand_{side}",
                   "texture_width": TEX, "texture_height": TEX,
                   "visible_bounds_width": 3,
                   "visible_bounds_height": 3,
                   "visible_bounds_offset": [0, 0.4, 0]},
               "bones": geo_bones}]}
    path = os.path.join(ROOT, "geo",
                        f"spectral_hand_{side}.geo.json")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(doc, f, indent=1)
    return sum(len(b["cubes"]) for b in bones.values())


# ---------------- animation ----------------

def kf(pairs):
    """[(time, [x,y,z], easing?)] -> GeckoLib keyframe dict."""
    out = {}
    for item in pairs:
        entry = {"vector": [round(v, 2) for v in item[1]]}
        if len(item) > 2 and item[2]:
            entry["easing"] = item[2]
        out[f"{item[0]:.2f}"] = entry
    return out


def finger_tracks(curl_keys, spread_mul=1.0):
    """curl_keys: [(time, (c1,c2,c3), easing)] shared shape;
    each finger gets its natural spread + slight curl bias."""
    tracks = {}
    for name, fx, _fw, _lens in FINGERS:
        spread = -fx * 1.55 * spread_mul
        bias = {"index": 0.94, "middle": 1.0,
                "ring": 1.04, "pinky": 1.14}[name]
        for seg in range(3):
            pairs = []
            for item in curl_keys:
                t, curls = item[0], item[1]
                ease = item[2] if len(item) > 2 else None
                z = spread if seg == 0 else spread * 0.25
                pairs.append((t, [curls[seg] * bias, 0, z], ease))
            tracks[f"finger_{name}_{seg + 1}"] = {
                "rotation": kf(pairs)}
    return tracks


def thumb_track(keys):
    """keys: [(time, curl, adduct_z, easing)]"""
    tracks = {}
    for seg, mul in enumerate((0.55, 0.85, 0.7)):
        pairs = [(k[0], [k[1] * mul, 0,
                          k[2] if seg == 0 else k[2] * 0.3],
                  k[3] if len(k) > 3 else None) for k in keys]
        tracks[f"thumb_{seg + 1}"] = {"rotation": kf(pairs)}
    return tracks


def clip(length, loop, bones):
    return {"loop": loop, "animation_length": length,
            "bones": bones}


def build_animations():
    anims = {}

    # Summon: unfold from a clenched spark, settle open.
    bones = {
        "hand": {"scale": kf([(0, [0.55] * 3),
                              (0.42, [1.06] * 3, "easeOutBack"),
                              (0.6, [1.0] * 3, "easeOutCubic")])},
        "wrist": {"rotation": kf([(0, [30, 0, -6]),
                                  (0.6, [4, 0, 0],
                                   "easeOutCubic")])},
    }
    bones.update(finger_tracks(
        [(0, (74, 90, 62)), (0.6, (11, 15, 9), "easeOutCubic")],
        spread_mul=1.15))
    bones.update(thumb_track([(0, 78, -14),
                              (0.6, 20, 7, "easeOutCubic")]))
    anims["summon"] = clip(0.6, False, bones)

    # Idle: open palm, slow finger wave, gentle wrist sway.
    bones = {
        "hand": {"position": kf(
            [(0, [0, 0, 0]), (1.5, [0, 0.42, 0], "easeInOutSine"),
             (3.0, [0, 0, 0], "easeInOutSine")])},
        "wrist": {"rotation": kf(
            [(0, [4, 0, -2.4]), (1.5, [7, 0, 2.4],
              "easeInOutSine"),
             (3.0, [4, 0, -2.4], "easeInOutSine")])},
    }
    bones.update(finger_tracks(
        [(0, (9, 13, 8)), (0.75, (15, 20, 13), "easeInOutSine"),
         (1.5, (8, 12, 7), "easeInOutSine"),
         (2.25, (14, 19, 12), "easeInOutSine"),
         (3.0, (9, 13, 8), "easeInOutSine")]))
    bones.update(thumb_track(
        [(0, 18, 7), (1.5, 24, 4, "easeInOutSine"),
         (3.0, 18, 7, "easeInOutSine")]))
    anims["idle"] = clip(3.0, True, bones)

    # Grab: spread wide, reach, snap shut (holds at the end;
    # the controller then blends into hold/idle).
    bones = {
        "hand": {"position": kf(
            [(0, [0, 0, 0.9]), (0.22, [0, 0.3, -1.7],
              "easeOutCubic"),
             (0.5, [0, 0, -0.7], "easeInQuad")])},
        "wrist": {"rotation": kf(
            [(0, [-9, 0, 0]), (0.22, [-4, 0, 0], "easeOutCubic"),
             (0.5, [15, 0, 0], "easeInQuad")])},
    }
    bones.update(finger_tracks(
        [(0, (3, 5, 3)), (0.22, (0, 2, 1), "easeOutCubic"),
         (0.5, (54, 66, 50), "easeInQuad")], spread_mul=1.0))
    # Widen the spread only while reaching: rebuild seg-1 z.
    for name, fx, _fw, _lens in FINGERS:
        rot = bones[f"finger_{name}_1"]["rotation"]
        base = -fx * 1.55
        rot["0.00"]["vector"][2] = round(base * 1.9, 2)
        rot["0.22"]["vector"][2] = round(base * 2.1, 2)
        rot["0.50"]["vector"][2] = round(base * 0.65, 2)
    bones.update(thumb_track(
        [(0, 8, 16), (0.22, 4, 19, "easeOutCubic"),
         (0.5, 52, -7, "easeInQuad")]))
    anims["grab"] = clip(0.5, False, bones)

    # Hold: cupped grip with a slow squeeze pulse.
    bones = {
        "hand": {"position": kf(
            [(0, [0, 0, 0]), (1.2, [0, 0.3, 0], "easeInOutSine"),
             (2.4, [0, 0, 0], "easeInOutSine")])},
        "wrist": {"rotation": kf(
            [(0, [13, 0, -2]), (1.2, [16, 0, 2],
              "easeInOutSine"),
             (2.4, [13, 0, -2], "easeInOutSine")])},
    }
    bones.update(finger_tracks(
        [(0, (50, 62, 47)), (1.2, (55, 67, 51),
          "easeInOutSine"),
         (2.4, (50, 62, 47), "easeInOutSine")],
        spread_mul=0.62))
    bones.update(thumb_track(
        [(0, 50, -6), (1.2, 55, -8, "easeInOutSine"),
         (2.4, 50, -6, "easeInOutSine")]))
    anims["hold"] = clip(2.4, True, bones)

    # Slam/punch: coil, clench to a fist, thrust, recover.
    bones = {
        "hand": {"position": kf(
            [(0, [0, 0, 0]), (0.1, [0, 0.55, 1.25],
              "easeOutCubic"),
             (0.2, [0, -0.4, -2.7], "easeInQuad"),
             (0.3, [0, -0.25, -2.3], "easeOutCubic"),
             (0.45, [0, 0, 0], "easeOutCubic")])},
        "wrist": {"rotation": kf(
            [(0, [4, 0, 0]), (0.1, [-11, 0, 0], "easeOutCubic"),
             (0.2, [17, 0, 0], "easeInQuad"),
             (0.45, [5, 0, 0], "easeOutCubic")])},
    }
    bones.update(finger_tracks(
        [(0, (11, 15, 9)), (0.1, (40, 50, 38), "easeOutCubic"),
         (0.2, (98, 114, 90), "easeInQuad"),
         (0.3, (100, 116, 92), "easeOutCubic"),
         (0.45, (28, 38, 26), "easeOutCubic")],
        spread_mul=0.35))
    bones.update(thumb_track(
        [(0, 20, 7), (0.1, 42, 0, "easeOutCubic"),
         (0.2, 82, -17, "easeInQuad"),
         (0.45, 30, 2, "easeOutCubic")]))
    anims["slam"] = clip(0.45, False, bones)

    # Release/throw: grip springs open with a flick.
    bones = {
        "hand": {"position": kf(
            [(0, [0, 0, 0]), (0.16, [0, 0.35, -1.5],
              "easeOutCubic"),
             (0.4, [0, 0, 0], "easeInOutSine")])},
        "wrist": {"rotation": kf(
            [(0, [15, 0, 0]), (0.16, [-6, 0, 0], "easeOutCubic"),
             (0.4, [4, 0, 0], "easeInOutSine")])},
    }
    bones.update(finger_tracks(
        [(0, (52, 64, 49)), (0.16, (3, 5, 3), "easeOutCubic"),
         (0.4, (10, 14, 8), "easeInOutSine")], spread_mul=1.5))
    bones.update(thumb_track(
        [(0, 52, -7), (0.16, 6, 17, "easeOutCubic"),
         (0.4, 19, 7, "easeInOutSine")]))
    anims["release"] = clip(0.4, False, bones)
    return anims


def mirror_animations(anims):
    """Flip Y/Z rotation signs for the mirrored hand."""
    out = {}
    for name, a in anims.items():
        bones = {}
        for bone, channels in a["bones"].items():
            nb = {}
            for channel, keys in channels.items():
                nk = {}
                for t, entry in keys.items():
                    v = list(entry["vector"])
                    if channel == "rotation":
                        v = [v[0], -v[1], -v[2]]
                    elif channel == "position":
                        v = [-v[0], v[1], v[2]]
                    ne = {"vector": v}
                    if "easing" in entry:
                        ne["easing"] = entry["easing"]
                    nk[t] = ne
                nb[channel] = nk
            bones[bone] = nb
        out[name] = {"loop": a["loop"],
                     "animation_length": a["animation_length"],
                     "bones": bones}
    return out


def emit_animations(anims, side):
    doc = {"format_version": "1.8.0", "animations": anims}
    path = os.path.join(ROOT, "animations",
                        f"spectral_hand_{side}.animation.json")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(doc, f, indent=1)


# ---------------- texture ----------------

def lerp(a, b, t):
    return tuple(round(a[i] + (b[i] - a[i]) * t)
                 for i in range(len(a)))


def paint_texture():
    """128x128 translucent spectral-blue swatch sheet.
    Alpha < 255 everywhere: the renderer uses
    entityTranslucentEmissive, so the hand glows and stays
    see-through like a soul construct."""
    img = Image.new("RGBA", (TEX, TEX), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    rng = random.Random(20261226)
    # name -> (top RGBA, bottom RGBA, pattern)
    styles = {
        "deep":    ((38, 32, 110, 208), (16, 14, 62, 196), "plain"),
        "azure":   ((86, 140, 255, 202), (44, 62, 190, 192), "plain"),
        "pale":    ((196, 232, 255, 216), (120, 180, 255, 204), "plain"),
        "core":    ((255, 255, 255, 238), (190, 230, 255, 228), "plain"),
        "sigil":   ((168, 110, 255, 232), (96, 52, 210, 224), "diamond"),
        "gold":    ((255, 214, 96, 238), (214, 150, 40, 230), "plain"),
        "pad":     ((120, 170, 255, 208), (70, 84, 220, 198), "runes"),
        "back":    ((64, 84, 200, 214), (30, 30, 110, 204), "runes"),
        "finger":  ((110, 175, 255, 204), (58, 86, 216, 194), "centre"),
        "wisp":    ((140, 200, 255, 150), (90, 130, 255, 52), "plain"),
        "edge":    ((225, 248, 255, 228), (140, 205, 255, 214), "plain"),
        "knuckle": ((128, 104, 245, 218), (72, 52, 185, 208), "plain"),
    }
    for name, (col, row) in SWATCH.items():
        top, bottom, pattern = styles[name]
        x0, y0 = col * CELL, row * CELL
        for y in range(CELL):
            c = lerp(top, bottom, y / (CELL - 1))
            d.line([(x0, y0 + y), (x0 + CELL - 1, y0 + y)], fill=c)
        # Bright rim so every facet reads as an energy edge.
        rim = lerp(top, (255, 255, 255, top[3]), 0.55)
        d.rectangle([x0, y0, x0 + CELL - 1, y0 + CELL - 1],
                    outline=rim)
        for _ in range(26):  # soul sparkle speckle
            px = x0 + rng.randrange(1, CELL - 1)
            py = y0 + rng.randrange(1, CELL - 1)
            d.point((px, py), fill=(255, 255, 255, 235))
        if pattern == "centre":
            d.line([(x0 + 8, y0 + 1), (x0 + 8, y0 + CELL - 2)],
                   fill=(235, 250, 255, 235))
        elif pattern == "diamond":
            cx, cy = x0 + 8, y0 + 8
            d.polygon([(cx, cy - 6), (cx + 5, cy), (cx, cy + 6),
                       (cx - 5, cy)], outline=(255, 255, 255, 245))
            d.point((cx, cy), fill=(255, 255, 255, 255))
        elif pattern == "runes":
            for i in range(3):
                ry = y0 + 3 + i * 5
                d.line([(x0 + 2, ry), (x0 + 6, ry),
                        (x0 + 4, ry + 3)],
                       fill=(210, 240, 255, 220))
                d.line([(x0 + 10, ry + 3), (x0 + 13, ry)],
                       fill=(190, 160, 255, 220))
    path = os.path.join(ROOT, "textures/entity",
                        "spectral_hand.png")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)


def validate(bones, anims):
    problems = []
    for name, a in anims.items():
        for bone in a["bones"]:
            if bone not in bones:
                problems.append(f"{name}: missing bone {bone}")
    xs, ys = [], []
    for b in bones.values():
        for c in b["cubes"]:
            xs += [c["origin"][0], c["origin"][0] + c["size"][0]]
            ys += [c["origin"][1], c["origin"][1] + c["size"][1]]
    print(f"bounds x {min(xs):.1f}..{max(xs):.1f} "
          f"y {min(ys):.1f}..{max(ys):.1f} "
          f"({(max(ys) - min(ys)) / 16:.2f} blocks at scale 1)")
    if problems:
        raise SystemExit("PROBLEMS: " + "; ".join(problems))


def main():
    hand = build_hand()
    anims = build_animations()
    validate(hand.bones, anims)
    # Dev37 anatomy: base build = in-game LEFT, mirror = RIGHT
    # (see orientation contract above). Geo and animation
    # pairs must swap together or finger spread/thumb tracks
    # would fight the mirrored bones.
    left_cubes = emit_geo(hand.bones, "left")
    right_cubes = emit_geo(mirror_bones(hand.bones), "right")
    emit_animations(anims, "left")
    emit_animations(mirror_animations(anims), "right")
    paint_texture()
    print(f"spectral hands: {len(hand.bones)} bones, "
          f"{right_cubes}/{left_cubes} cubes, "
          f"{len(anims)} clips x2 sides, texture {TEX}x{TEX}")


if __name__ == "__main__":
    main()
