#!/usr/bin/env python3
"""Original Omni suit skins, drawn from scratch in code.

Dev69 replaces every supplied/NovaSkin suit texture that could enter
the jar (MODEL22-25, plus hidden legacy MODEL03) with original
panel designs.  Colour identity only is kept: silver/cyan, white/
red/black, red/gold and white/silver/black.  No source skin is read,
traced, recoloured or sampled by this generator.

The canvas is the modern 64x64 Minecraft skin layout.  MODEL22/23
(and legacy MODEL03) render at 128x128 to match their existing geo
UVs; panel edges get half-pixel bevels there.  MODEL24/25 stay
64x64.  Glowmasks are generated from the same original coordinates
(visor, chest core, palms, spine and knee lights only).
"""
import hashlib
import os
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TEX_DIR = os.path.join(
    ROOT, "src/main/resources/assets/omni/textures/entity/suit")

# name -> (u, v, width, depth, height), modern skin layout.
def regions(arm_w):
    return {
        "head": (0, 0, 8, 8, 8), "head_ov": (32, 0, 8, 8, 8),
        "torso": (16, 16, 8, 4, 12), "torso_ov": (16, 32, 8, 4, 12),
        "rarm": (40, 16, arm_w, 4, 12),
        "rarm_ov": (40, 32, arm_w, 4, 12),
        "rleg": (4, 16, 4, 4, 12), "rleg_ov": (4, 32, 4, 4, 12),
        "lleg": (20, 48, 4, 4, 12), "lleg_ov": (4, 48, 4, 4, 12),
        "larm": (32, 48, arm_w, 4, 12),
        "larm_ov": (48, 48, arm_w, 4, 12),
    }


def C(hex_value):
    h = hex_value.lstrip("#")
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) + (255,)


# Palettes are original Omni colourways.  p0..p4 is a five-step
# plate ramp (deep shade -> highlight); joint is the fitted dark
# undersuit showing at neck, elbows, waist, knees and inner limbs.
SUITS = {
    "skin22": dict(model="MODEL22", size=128, slim=True, motif="frost",
                   p=["#39434d", "#626f7a", "#93a1ab", "#c3ccd2", "#eef4f6"],
                   joint="#151b21", seam="#202a32", trim="#67d8ef",
                   glow="#a9f2ff", accent="#1d8fb8"),
    "skin23": dict(model="MODEL23", size=128, slim=False, motif="gravity",
                   p=["#4a4d52", "#7d8288", "#b9bec4", "#e7eaed", "#ffffff"],
                   joint="#101114", seam="#232529", trim="#e51f2d",
                   glow="#ff4652", accent="#8f0f1c"),
    "skin24": dict(model="MODEL24", size=64, slim=False, motif="solar",
                   p=["#65121e", "#941c2b", "#c12736", "#e0444c", "#ff7a66"],
                   joint="#1c1114", seam="#2b171b", trim="#f2b33d",
                   glow="#ffd166", accent="#b96d12"),
    "skin25": dict(model="MODEL25", size=64, slim=False, motif="arc",
                   p=["#3d454e", "#68737e", "#9aa6b1", "#ccd4db", "#f4f7f9"],
                   joint="#11151a", seam="#1d242c", trim="#43c7ff",
                   glow="#b8ecff", accent="#1677b8"),
    # Hidden legacy design still ships a texture/geo pair, so it is
    # replaced too: no supplied skin texture remains in the jar.
    "skin03": dict(model="MODEL03-legacy", size=128, slim=False,
                   motif="arc",
                   p=["#2e3a46", "#4d6070", "#71879a", "#a7bac9", "#dde8f0"],
                   joint="#10161c", seam="#1a242e", trim="#55c8ff",
                   glow="#b8ecff", accent="#1d6f9e"),
}


class Skin:
    def __init__(self, cfg):
        self.cfg = cfg
        self.size = cfg["size"]
        self.s = self.size // 64
        self.regions = regions(3 if cfg["slim"] else 4)
        self.img = Image.new("RGBA", (self.size, self.size), (0, 0, 0, 0))
        self.glow = Image.new("RGBA", (self.size, self.size), (0, 0, 0, 0))
        self.d = ImageDraw.Draw(self.img)
        self.gd = ImageDraw.Draw(self.glow)
        self.p = [C(x) for x in cfg["p"]]
        self.joint = C(cfg["joint"])
        self.seam = C(cfg["seam"])
        self.trim = C(cfg["trim"])
        self.glow_c = C(cfg["glow"])
        self.accent = C(cfg["accent"])

    def face(self, region, face):
        u, v, w, dep, h = self.regions[region]
        return {
            "east": (u, v + dep, dep, h),
            "north": (u + dep, v + dep, w, h),
            "west": (u + dep + w, v + dep, dep, h),
            "south": (u + 2 * dep + w, v + dep, w, h),
            "up": (u + dep, v, w, dep),
            "down": (u + dep + w, v, w, dep),
        }[face]

    def rect(self, region, face, x, y, w, h, colour, glow=False):
        fx, fy, fw, fh = self.face(region, face)
        # Clip to the face so a motif can never bleed into a neighbour.
        x0, y0 = max(0, x), max(0, y)
        x1, y1 = min(fw, x + w), min(fh, y + h)
        if x1 <= x0 or y1 <= y0:
            return
        draw = self.gd if glow else self.d
        px0, py0 = round((fx + x0) * self.s), round((fy + y0) * self.s)
        px1 = max(px0 + 1, round((fx + x1) * self.s))
        py1 = max(py0 + 1, round((fy + y1) * self.s))
        draw.rectangle([px0, py0, px1 - 1, py1 - 1], fill=colour)

    def px(self, region, face, x, y, colour, glow=False):
        self.rect(region, face, x, y, 1, 1, colour, glow)

    def panel(self, region, face, x, y, w, h, level=2, bevel=True):
        """One fitted plate: ramp fill, top/left light, bottom shade."""
        self.rect(region, face, x, y, w, h, self.p[level])
        if not bevel or w < 2 or h < 2:
            return
        self.rect(region, face, x, y, w, 0.5, self.p[min(4, level + 1)])
        self.rect(region, face, x, y, 0.5, h, self.p[min(4, level + 1)])
        self.rect(region, face, x, y + h - 0.5, w, 0.5,
                  self.p[max(0, level - 1)])
        self.rect(region, face, x + w - 0.5, y, 0.5, h,
                  self.p[max(0, level - 1)])
        # Deterministic brushed-metal steps, stronger on HD canvases.
        if self.s == 2 and w >= 3 and h >= 3:
            for i in range(1, int(w)):
                if (i * 7 + int(y) * 3) % 3 == 0:
                    self.rect(region, face, x + i, y + 1, 0.5, h - 2,
                              self.p[min(4, level + 1)])

    def fill_part(self, region, colour=None):
        colour = colour or self.joint
        for face in ("east", "north", "west", "south", "up", "down"):
            _, _, w, h = self.face(region, face)
            self.rect(region, face, 0, 0, w, h, colour)

    def line(self, region, face, points, colour, width=1, glow=False):
        fx, fy, _, _ = self.face(region, face)
        pts = [((fx + x + 0.5) * self.s, (fy + y + 0.5) * self.s)
               for x, y in points]
        draw = self.gd if glow else self.d
        draw.line(pts, fill=colour, width=max(1, width * self.s // 2))

    # ---------------------------------------------------------- head
    def head(self):
        self.fill_part("head")
        # Crown and side/back shell.
        self.panel("head", "up", 0, 0, 8, 8, 3)
        self.rect("head", "up", 3, 0, 2, 8, self.p[1])
        self.rect("head", "up", 3.5, 0, 1, 8, self.trim)
        for face in ("east", "west"):
            self.panel("head", face, 0, 0, 8, 8, 2)
            self.rect("head", face, 0, 0, 8, 1, self.p[3])
            self.rect("head", face, 3, 3, 2, 2, self.seam)      # ear housing
            self.rect("head", face, 3, 4, 2, 0.5, self.trim)
            self.rect("head", face, 0, 7, 8, 1, self.p[0])      # jaw shadow
        self.panel("head", "south", 0, 0, 8, 8, 2)
        self.rect("head", "south", 3, 0, 2, 8, self.p[1])
        for x in (1, 2, 5, 6):
            self.rect("head", "south", x, 2, 0.5, 3, self.p[1])
        self.rect("head", "south", 0, 7, 8, 1, self.p[0])
        # Faceplate: high thin visor under a brow, solid jaw.  The
        # eye line sits in row 2 so it never reads as a sad mouth.
        self.panel("head", "north", 0, 0, 8, 8, 3)
        self.rect("head", "north", 0, 0, 8, 1, self.p[4])
        self.rect("head", "north", 0, 1, 8, 1, self.seam)       # brow
        self.rect("head", "north", 3, 0, 2, 2, self.accent)     # crest root
        self.rect("head", "north", 0, 2, 8, 1, self.joint)      # visor slot
        for x in (1, 2, 5, 6):
            self.px("head", "north", x, 2, self.glow_c)
            self.px("head", "north", x, 2, self.glow_c, glow=True)
        self.rect("head", "north", 3, 2, 2, 1, self.seam)       # nose bridge
        self.panel("head", "north", 0, 3, 3, 3, 2)              # cheeks
        self.panel("head", "north", 5, 3, 3, 3, 2)
        self.rect("head", "north", 3, 3, 2, 3, self.p[1])
        self.rect("head", "north", 0, 5, 3, 0.5, self.trim)
        self.rect("head", "north", 5, 5, 3, 0.5, self.trim)
        self.rect("head", "north", 1, 6, 6, 1, self.p[1])       # jaw
        self.rect("head", "north", 2, 7, 4, 1, self.p[0])
        self.rect("head", "north", 3, 6, 2, 0.5, self.trim)
        self.rect("head", "down", 0, 0, 8, 8, self.joint)
        # Overlay: raised brow/cheek trim only, mostly transparent.
        self.rect("head_ov", "north", 0, 0, 8, 0.5, self.p[4])
        self.rect("head_ov", "north", 0, 3, 0.5, 3, self.trim)
        self.rect("head_ov", "north", 7.5, 3, 0.5, 3, self.trim)
        self.rect("head_ov", "up", 3, 0, 2, 8, self.p[2])

    # --------------------------------------------------------- torso
    def torso(self):
        self.fill_part("torso")
        motif = self.cfg["motif"]
        # Front: pec plates, segmented abdomen, belt and hip plates.
        self.panel("torso", "north", 0, 0, 8, 4, 3)
        self.rect("torso", "north", 3.5, 0, 1, 4, self.seam)
        self.line("torso", "north", [(0, 3), (3, 1)], self.p[1])
        self.line("torso", "north", [(7, 3), (4, 1)], self.p[1])
        self.rect("torso", "north", 0, 4, 8, 4, self.joint)
        for row in (4, 6):
            self.panel("torso", "north", 1, row, 6, 1.5, 1)
            self.rect("torso", "north", 3.5, row, 1, 1.5, self.seam)
        self.rect("torso", "north", 0, 8, 8, 1, self.accent)    # belt
        self.rect("torso", "north", 3, 8, 2, 1, self.trim)
        self.panel("torso", "north", 0, 9, 3.5, 3, 2)
        self.panel("torso", "north", 4.5, 9, 3.5, 3, 2)
        self.rect("torso", "north", 3.5, 9, 1, 3, self.joint)
        # Chest core + motif (the suit's readable identity).
        if motif == "frost":
            for x, y in ((3, 1), (4, 1), (2, 2), (3, 2), (4, 2), (5, 2),
                         (3, 3), (4, 3)):
                self.px("torso", "north", x, y, self.glow_c)
                self.px("torso", "north", x, y, self.glow_c, glow=True)
            self.line("torso", "north", [(0, 4), (3, 6), (7, 4)], self.trim)
            self.line("torso", "north", [(1, 9), (3, 11)], self.trim)
            self.line("torso", "north", [(6, 9), (4, 11)], self.trim)
        elif motif == "gravity":
            self.rect("torso", "north", 2, 0, 4, 4, self.joint)
            self.rect("torso", "north", 3, 1, 2, 2, self.trim)
            self.px("torso", "north", 3, 1, self.glow_c)
            self.px("torso", "north", 4, 2, self.glow_c)
            self.px("torso", "north", 3, 1, self.glow_c, glow=True)
            self.px("torso", "north", 4, 2, self.glow_c, glow=True)
            self.line("torso", "north", [(0, 0), (7, 5)], self.trim, 2)
            self.line("torso", "north", [(0, 9), (7, 11)], self.trim)
        elif motif == "solar":
            self.rect("torso", "north", 3, 0, 2, 4, self.trim)
            self.rect("torso", "north", 2, 1, 4, 2, self.trim)
            for x, y in ((3, 1), (4, 1), (3, 2), (4, 2)):
                self.px("torso", "north", x, y, self.glow_c)
                self.px("torso", "north", x, y, self.glow_c, glow=True)
            for pts in ([(0, 0), (2, 1)], [(7, 0), (5, 1)],
                        [(0, 4), (2, 3)], [(7, 4), (5, 3)]):
                self.line("torso", "north", pts, self.trim)
            self.rect("torso", "north", 0, 9, 8, 0.5, self.trim)
        else:  # arc
            self.rect("torso", "north", 3, 0, 2, 4, self.seam)
            for x, y in ((3, 1), (4, 1), (3, 2), (4, 2)):
                self.px("torso", "north", x, y, self.glow_c)
                self.px("torso", "north", x, y, self.glow_c, glow=True)
            self.line("torso", "north", [(2, 0), (1, 2), (2, 4), (1, 7)],
                      self.trim)
            self.line("torso", "north", [(5, 0), (6, 2), (5, 4), (6, 7)],
                      self.trim)
            self.line("torso", "north", [(1, 9), (2, 11)], self.trim)
            self.line("torso", "north", [(6, 9), (5, 11)], self.trim)
        # Sides: fitted ribs over dark joints.
        for face in ("east", "west"):
            self.panel("torso", face, 0, 0, 4, 4, 2)
            self.rect("torso", face, 0, 4, 4, 4, self.joint)
            self.rect("torso", face, 1, 4, 2, 4, self.p[1])
            self.rect("torso", face, 0, 8, 4, 1, self.accent)
            self.panel("torso", face, 0, 9, 4, 3, 2)
            self.line("torso", face, [(0, 0), (3, 3)], self.trim)
        # Back: backpack plate, spine light, vents, hip plate.
        self.panel("torso", "south", 0, 0, 8, 7, 2)
        self.rect("torso", "south", 1, 1, 6, 5, self.p[1])
        self.rect("torso", "south", 3, 0, 2, 8, self.seam)
        for y in range(1, 7):
            self.px("torso", "south", 3, y, self.glow_c)
            self.px("torso", "south", 3, y, self.glow_c, glow=True)
        for y in (2, 3, 4):
            self.rect("torso", "south", 0.5, y, 2, 0.5, self.joint)
            self.rect("torso", "south", 5.5, y, 2, 0.5, self.joint)
        self.rect("torso", "south", 0, 8, 8, 1, self.accent)
        self.panel("torso", "south", 0, 9, 8, 3, 2)
        self.line("torso", "south", [(0, 11), (3, 9)], self.trim)
        self.line("torso", "south", [(7, 11), (4, 9)], self.trim)
        self.rect("torso", "up", 0, 0, 8, 4, self.p[2])
        self.rect("torso", "up", 3, 0, 2, 4, self.seam)
        self.rect("torso", "down", 0, 0, 8, 4, self.joint)
        # Overlay trim: chest top edge + belt line.
        self.rect("torso_ov", "north", 0, 0, 8, 0.5, self.p[4])
        self.rect("torso_ov", "north", 0, 8, 8, 0.5, self.trim)
        self.rect("torso_ov", "south", 0, 0, 8, 0.5, self.p[3])

    # ---------------------------------------------------------- arms
    def arm(self, region, ov, mirror):
        w = self.regions[region][2]
        self.fill_part(region)
        for face in ("north", "south"):
            self.panel(region, face, 0, 0, w, 3, 3)             # pauldron
            self.rect(region, face, 0, 2.5, w, 0.5, self.trim)
            self.panel(region, face, 0, 3, w, 4, 1)             # upper arm
            self.rect(region, face, 0, 7, w, 1, self.joint)     # elbow
            self.panel(region, face, 0, 8, w, 4, 2)             # gauntlet
            self.rect(region, face, 0, 11, w, 1, self.p[0])     # fist
            stripe_x = 0 if mirror else w - 1
            self.rect(region, face, stripe_x, 3, 1, 4, self.trim)
            self.rect(region, face, 0, 9.5, w, 0.5, self.trim)
        for face in ("east", "west"):
            self.panel(region, face, 0, 0, 4, 3, 2)
            self.panel(region, face, 0, 3, 4, 4, 1)
            self.rect(region, face, 0, 7, 4, 1, self.joint)
            self.panel(region, face, 0, 8, 4, 4, 2)
            self.rect(region, face, 1, 0, 2, 3, self.accent)
            self.rect(region, face, 0, 9.5, 4, 0.5, self.trim)
        self.rect(region, "up", 0, 0, w, 4, self.p[3])
        self.rect(region, "down", 0, 0, w, 4, self.p[0])
        # Palm repulsor light (front, gauntlet row 10).
        cx = w // 2 - (0 if w % 2 else 1)
        for x in {cx, min(w - 1, cx + 1)}:
            self.px(region, "north", x, 10, self.glow_c)
            self.px(region, "north", x, 10, self.glow_c, glow=True)
        self.rect(ov, "north", 0, 0, w, 0.5, self.p[4])
        self.rect(ov, "north", 0, 8, w, 0.5, self.trim)

    # ---------------------------------------------------------- legs
    def leg(self, region, ov, mirror):
        self.fill_part(region)
        for face in ("north", "south"):
            self.panel(region, face, 0, 0, 4, 5, 2)             # thigh
            self.line(region, face, [(0, 4), (3, 1)], self.p[1])
            self.rect(region, face, 0, 5, 4, 1, self.joint)     # knee
            self.rect(region, face, 1, 5, 2, 1, self.accent)
            self.panel(region, face, 0, 6, 4, 4, 3)             # shin
            self.rect(region, face, 1.5, 6, 1, 4, self.trim)
            self.panel(region, face, 0, 10, 4, 2, 1)            # boot
            self.rect(region, face, 0, 11, 4, 1, self.p[0])
        for face in ("east", "west"):
            self.panel(region, face, 0, 0, 4, 5, 1)
            self.rect(region, face, 0, 5, 4, 1, self.joint)
            self.panel(region, face, 0, 6, 4, 4, 2)
            self.panel(region, face, 0, 10, 4, 2, 1)
            self.rect(region, face, 1.5, 0, 1, 5, self.trim)
            self.rect(region, face, 1.5, 6, 1, 4, self.trim)
        self.rect(region, "up", 0, 0, 4, 4, self.p[2])
        self.rect(region, "down", 0, 0, 4, 4, self.joint)       # sole
        self.px(region, "north", 1, 5, self.glow_c)
        self.px(region, "north", 2, 5, self.glow_c)
        self.px(region, "north", 1, 5, self.glow_c, glow=True)
        self.px(region, "north", 2, 5, self.glow_c, glow=True)
        self.rect(ov, "north", 0, 6, 4, 0.5, self.p[4])
        self.rect(ov, "north", 0, 10, 4, 0.5, self.trim)

    def build(self):
        self.head()
        self.torso()
        self.arm("rarm", "rarm_ov", mirror=False)
        self.arm("larm", "larm_ov", mirror=True)
        self.leg("rleg", "rleg_ov", mirror=False)
        self.leg("lleg", "lleg_ov", mirror=True)
        return self.img, self.glow


def main():
    os.makedirs(TEX_DIR, exist_ok=True)
    for design_id, cfg in SUITS.items():
        img, glow = Skin(cfg).build()
        tex = os.path.join(TEX_DIR, design_id + ".png")
        glow_p = os.path.join(TEX_DIR, design_id + "_glowmask.png")
        img.save(tex, optimize=True)
        glow.save(glow_p, optimize=True)
        md5 = lambda p: hashlib.md5(open(p, "rb").read()).hexdigest()
        opaque = sum(1 for px in img.getdata() if px[3] > 0)
        glow_px = sum(1 for px in glow.getdata() if px[3] > 0)
        print(f"{cfg['model']} {design_id} {cfg['size']}px "
              f"{'slim' if cfg['slim'] else 'classic'} motif={cfg['motif']} "
              f"opaque={opaque} glow={glow_px} md5={md5(tex)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
