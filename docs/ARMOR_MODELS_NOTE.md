# Armor suit models — generator note (Workstream A)

> **Dev15 supersedes the suit registry below:** old suits
> deleted, zero inheritance. All 21 catalog skins are suit
> models MODEL 01–MODEL 21 (ids skin01–skin21), all
> CLASSIC scale 1.00 geo 37.6u, uniform classic anchors,
> stats by material only, NO per-design passive. Legacy
> saved design ids migrate to the corresponding skin
> model on load (save compat only). Sections below that
> describe 18 designs / classes / design passives are
> historical; names were scrubbed to the mapped MODEL.


> **Dev14 naming:** suit display names are **MODEL 01–MODEL 21** only (neutral class + material subtitles, no thematic names or epithets anywhere display). Internal ids/enum constants are unchanged for saves and are not display names.

Status: **assets generated + offline-validated, quality pass v2 +
thrusters + ability clips done 2026-12-25. NOT in-game tested yet.**
No Java/build files were touched by this workstream.

## Files

- Generator: `tools/make_suits.py` (Pillow + numpy for previews;
  deterministic — same output every run, verified by checksum)
- Models: `src/main/resources/assets/omni/geo/suit/<id>.geo.json` (18)
- Textures: `src/main/resources/assets/omni/textures/entity/suit/<id>.png`
  plus `<id>_glowmask.png` (128x128 each)
- Animations: `src/main/resources/assets/omni/animations/suit/suit.animation.json`

Suggested resource locations for the model class:
`omni:geo/suit/<id>.geo.json`, `omni:textures/entity/suit/<id>.png`,
`omni:animations/suit/suit.animation.json`. The glowmask works through
GeckoLib's `AutoGlowingGeoLayer` (it derives `<texture>_glowmask.png`
automatically); add that render layer or the glow parts just render as
normal bright texture.

Regenerate / check:

```bash
python3 tools/make_suits.py            # all 18 + validation table
python3 tools/make_suits.py <internal-id>  # one suit (ids are save keys, not display names)
python3 tools/make_suits.py --preview  # + offline previews in /tmp
```

Previews are now **texture-mapped** (numpy z-buffer sampling the real
PNGs, glowmask composited additively like AutoGlowing fullbright).
The old flat face-average preview hid the visor entirely — do not
judge quality from it. Current preview files:
`/tmp/omni_suits_hero_preview2.png` (3/4), `..._hero_front2.png`,
`..._hero_back2.png`, `..._hero_side2.png`, `..._all_preview2.png`,
`..._face_check2.png`.

## Design

18 original designs (concept art was silhouette/colour target only):
leather MODEL10/MODEL19/MODEL09, chainmail MODEL12/MODEL13/MODEL02,
iron MODEL03/MODEL20/MODEL05, gold MODEL07/MODEL18/MODEL08,
diamond MODEL06/MODEL11/MODEL04, netherite MODEL01/MODEL15/MODEL17.

Silhouettes: slim (MODEL09, MODEL05, MODEL01, MODEL19, MODEL13), classic
(MODEL12, MODEL03, MODEL07, MODEL18, MODEL15, MODEL11), heavy
(MODEL10, MODEL02, MODEL06, MODEL08, MODEL04), MODEL20 ~1.15x,
MODEL17 ~1.35x (visual only — player hitbox unchanged, helmet top
~33.7 units vs 32 normal, so it will clip doorways visually).

Signature parts: MODEL18 3-plate wings + flight backpack, MODEL06
shoulder missile pods (4 tube rims + painted glow dots each),
MODEL08 red crest (own crest texture region — it painted gold
before v2) + shield, MODEL04 shield, MODEL02 teal spine light column,
MODEL11 giant chest core, MODEL07 sun spikes, MODEL10 rust
patches/wires/antenna/asymmetric pauldron/single amber eye, MODEL09 +
MODEL05 red visor slit, MODEL05 forearm blades, MODEL01 purple glow,
MODEL15 black-gold + white core with gold ring + thin white slit visor,
MODEL17 raised outboard shoulder cannon + exhaust stacks.

### Quality pass v2 (2026-12-25, after coordinator preview review)

The v1 problems were: huge blank helmet boxes, invisible visor,
short blocky torso, arms merging into torso, legs reading as one
block, small cores. Root causes found: the visor was a 2px texture
strip (and the old preview averaged it away), and a chest overlay
plate covered the painted chest texture. Fixes, all parametric in
the same builder so all 18 stay consistent:

- **Helmet**: smaller (hw -0.5), stacked taper — narrow crown slab,
  full-width brow/eye line, inset jaw sides + angled jaw plate with
  chin vent bar. Proud brow ridge overhangs the visor.
- **Visor is physical geometry**: dark recess frame + glowing strip
  cube(s) proud of the faceplate, plus a much bolder painted visor
  underneath (big near-black recess, thick glow, white-hot centre,
  two-tone jaw shading). Kinds: slit MODEL09/MODEL05/MODEL15/MODEL13,
  wide MODEL03/MODEL18/MODEL19/MODEL11, band
  MODEL20/MODEL06/MODEL12/MODEL02/MODEL07, T-visor MODEL08/MODEL04,
  angled eyes MODEL01/MODEL17, single eye MODEL10.
- **Torso**: chest block ends at the ribs; narrower dark undersuit
  waist + abs plates + belt + pelvis give a real taper. Angled pec
  plates leave the centre chest texture exposed. Dark neck gap
  separates helmet from torso. Backpack on flight suits (MODEL18
  gained one; wings mount into it).
- **Core**: +0.95 size, dark housing cube behind, accent frame bars
  (gold segment ring on MODEL15), physical bright centre cube.
- **Arms**: pauldrons separated from the torso by a visible gap over
  a recessed dark shoulder joint; slim upper arm, elbow gap, flared
  gauntlet, wrist gap, fist + knuckle bar + palm glow cube.
- **Legs**: centres pushed out (clear centre gap), thigh→shin taper,
  proud knee pad + knee light, boot with forward toe + sole slab
  (only the sole touches y=0).
- **Texture**: stronger panel contrast (gradient, hard dark outline,
  2px top highlight, bottom shadow, double accent stripes), then
  speckle/grid density reduced in iteration 2 so light suits don't
  read dirty. Glowmask painted in the same pass and matches the
  physical visor/core/strips.
- Iterated twice against the new textured previews (hero 8 first,
  then all 18): iteration 2 fixed MODEL15's blank white band visor
  (now thin slit), MODEL07/MODEL19 visor contrast, MODEL17 cannon
  hidden behind the pauldron (raised + outboard), MODEL06 pod rims
  dark-on-dark, MODEL08 crest colour, pauldron bulk, boot toe.

**Honest quality status:** hero 8 (MODEL03, MODEL20, MODEL05,
MODEL18, MODEL06, MODEL15, MODEL17, MODEL10) and the other 10 now share
the same v2 construction and all read clearly in offline
front/back/side/3-4 previews — visor, core, limb separation and leg
gap are unambiguous. It is still Minecraft-proportioned (head ~1/4
of height, wide pauldrons, blocky limb columns), panel texture is
still busy on light suits at close range, MODEL06 is mono-teal,
MODEL18 wings read as side slabs from front 3/4 (clear from back),
and there is **no in-game proof yet**. "Studio level" needs the
in-game screenshot pass + per-suit polish after seeing real
lighting/animation; do not call it final before that.

### Thrusters (ALL suits fly, user spec 2026-12-25)

Every suit has model thruster nozzles; flame is Java particles.

- **Back thrusters**: twin shoulder-blade units — angled housing
  cube, dark nozzle cone, glowing throat cube (flame origin for
  Java), accent flap plate. Housing/nozzle/glow are `armorBody`
  cubes; each flap is its own bone (`thruster_l`/`thruster_r`,
  parent `armorBody`, pivot at flap top) so animations swing it.
  Inboard of the pauldrons (no arm clipping at idle); on
  backpack/wing/cape suits the housing mounts into the pack/wing
  root and the nozzle+glow protrude below/behind it, readable from
  side (flap plate + glow) and back. MODEL18 wings + thrusters
  coexist.
- **Boot thrusters**: heel housing + glowing throat behind each
  boot, cubes in `armorLeftBoot`/`armorRightBoot` (follow the boot
  bone; glow bottom ~0.15 above ground when standing).
- **Animation**: flaps closed in `idle` (2.5° breathe) and `walk`
  (sway), **open in `fly`** (rotX -14..-18, rotZ ∓30..36 flutter),
  deploy snap in `assembly`, close first in `folding`, flare in
  `palm_blast`/`shoulder_launch`/`beam_brace`/`slam`.
- Java still owns: flight state/pose (body pitch/banking/bob),
  flame particles from the glow throat positions, sounds. Suggested
  flame anchors (model units, before player transform): back
  throats at approx `(±(tw/2-0.75-tw*0.055), 19.4, td/2+2.8)`,
  boot throats at `(±legCentre, 0.55, legDepth/2+1.48)` in boot
  bone space — or just read the glow cube centres from the geo.

## Bones (same 28 in every suit)

```
bipedHead > armorHead > faceplate, crest
bipedBody > armorBody > core, wing_l, wing_r, pod_l, pod_r, spine,
                        cannon, thruster_l, thruster_r
bipedRightArm > armorRightArm > palm_r
bipedLeftArm  > armorLeftArm > shield, palm_l
bipedLeftLeg  > armorLeftLeg, armorLeftBoot
bipedRightLeg > armorRightLeg, armorRightBoot
```

(Stage-1 note said 23 bones; the skeleton actually had 24 — a
miscount, structure was never changed. v2 adds `thruster_l/r` and
`palm_l/r` = 28, identical names/parents in all 18, verified.)

- Structure mirrors the GeckoLib 4.8.6 example armor geo. Pivots are
  anatomical (head/body `[0,24,0]`, arms `[+-5,22,0]`, legs
  `[+-1.9,12,0]`) because `GeoArmorRenderer` drives the `armor*`
  bones by name and copies player part rotation onto them. Front is
  `-Z`, character right is `-X`. These pivots are unchanged in v2.
- Extra bones exist in **every** model; suits that don't use one
  (wings/pods/shield/cannon/spine/crest) have no cubes in it, so
  shared animations never reference a missing bone and clips for
  other suits' parts are harmless no-ops. `faceplate`, `core`,
  `thruster_l/r`, `palm_l/r` have cubes in all 18.
- Helmet shell is panels with **no front panel**: opening the
  faceplate reveals the player's actual face. Faceplate pivot is at
  its top edge.
- Slot visibility: GeckoLib hides armor bones per equipment slot.
  faceplate/crest follow the helmet; core/wings/pods/spine/cannon/
  thrusters follow the chestplate (armorBody); shield/palm_l follow
  the left arm, palm_r the right arm (chestplate); boot thrusters
  are in the boot bones. Rendering the suit as one full-body
  layer/item shows everything.

## Texture / UV

One 128x128 atlas per suit, standard box-UV per cube mapped into a
named region. Hero surfaces get dedicated regions painted per cube
(faceplate visor, chest core ring + circuits, core, shield emblem,
pod tubes, wing feather slats, spine lights, cannon vents); ordinary
plates share painted panel-pattern templates (primary/secondary/dark/
accent/joint/glowtrim/crest) with gradient, plate grid, rivets, wear,
edge highlight/shadow, and per-material pattern (camo / chainmail
dots / rust / hazard). Glowmask is painted in the same pass: only
visor/core/glow strips/emblem/spine/pod dots are coloured, rest
transparent. Physical glow cubes (visor strip, core centre, palm,
thruster throats, knee/ear lights) use the glowtrim template, so
they are in the glowmask too.

Anti-glitch construction: overlay plates sit proud of the surface
under them, limbs clear the torso at idle, wings/pods/cannon clear
arms and head, thrusters clear pauldrons, and every cube gets a
deterministic micro-offset so no two faces share an exact plane.
The validator checks coplanar-face overlaps strictly — currently
**0 warnings on all 18**. (When adding cubes, keep nominal plane
separations > ~0.1 units or the micro-offsets can re-collide them;
the validator will catch it.)

## Animations (`suit.animation.json`)

Base clips (names unchanged): `idle` (3.2s loop), `walk` (0.8s
loop), `fly` (1.6s loop), `assembly` (1.9s), `faceplate_open`
(0.55s), `faceplate_close` (0.45s), `folding` (1.5s). All keyframes
eased, no snapping.

- idle/walk/fly move only extra bones (wings, pods, shield, crest,
  cannon, core pulse, thruster flaps) + a slight body bob. They
  deliberately do not animate armor limb bones — the player model
  drives those. **Flight body pitch/banking/bob is Java pose work**,
  not in the geo clip; `fly` only opens wings/pods/thruster flaps
  and pulses the core.
- assembly staggers pieces boots->legs->body->arms->head, extras
  unfold, thruster flaps deploy-snap then settle closed, faceplate
  closes, core lights last with a scale pop. folding reverses it
  (faceplate opens first, thruster flaps close, core shrinks, pieces
  fold to scale 0.01 — hide the suit when it ends).
- faceplate_open rotates +100 deg about the top-edge pivot with a
  small overshoot settle.

### Ability category clips (extras only — Java poses the body)

Short eased anticipation -> action -> recover clips. Armor arm/body
bones are player/Java-driven, so these animate only what Java
cannot pose. Fire the same clip name for any suit; parts a suit
doesn't have (pods/shield/wings/cannon) are empty-bone no-ops.

| clip | length | geo animates | Java must do |
|---|---|---|---|
| `palm_blast` | 0.55s | both palm glow scale pulse (0.55->2.0), core flare, thruster kick | raise/aim arm(s), blast particles/projectile |
| `shoulder_launch` | 0.7s | pod_l/r pop up + recoil back (staggered), core pulse, thruster flare | missile entities/particles (pods = MODEL06 geometry only) |
| `shield_raise` | 0.6s | shield swings in front + scale 1.14, hold, recover; core pulse | raise left arm across body (shield = MODEL08/MODEL04) |
| `beam_brace` | 0.8s | core scale to 1.6, palm glow 1.7, wings brace-spread, cannon recoil, thrusters open | brace pose/lean, beam particles from core/palms |
| `scan` | 0.7s | faceplate lift 8° + slight scale pulse, core double-pulse, palm glow pulse | head sweep, HUD/scan effect (visor texture itself cannot pulse) |
| `slam` | 0.65s | body dip, thruster flaps slam open, core flare, pods/cannon/shield recoil | dive/landing pose, ground particles, shake |

## Cube counts (validator output, all < 130)

| suit | cubes | suit | cubes | suit | cubes |
|---|---|---|---|---|---|
| MODEL10 | 120 | MODEL03 | 109 | MODEL06 | 123 |
| MODEL19 | 109 | MODEL20 | 103 | MODEL11 | 105 |
| MODEL09 | 113 | MODEL05 | 128 | MODEL04 | 110 |
| MODEL12 | 98 | MODEL07 | 114 | MODEL01 | 127 |
| MODEL13 | 105 | MODEL18 | 126 | MODEL15 | 117 |
| MODEL02 | 107 | MODEL08 | 116 | MODEL17 | 123 |

Validation (in the generator, runs every time): all geo/texture/
glowmask files present, JSON parses, parents exist, no duplicate
bones, positive cube sizes, every UV inside the atlas, textures
128x128, glowmask non-empty, every animation bone exists in every
model, easing names valid, keyframe times inside animation length,
cube count < 130, zero coplanar-face warnings. Deterministic output
verified by checksum across runs.

## Known gaps / verify in game first

1. **Assembly/folding armor-bone transforms:** `GeoArmorRenderer`
   matches player part rotation (and likely position) onto armor
   bones each frame, so the position/rotation part of piece fly-in
   may be overwritten; scale stagger should survive. If pieces don't
   fly in, drive assembly from Java instead (staggered per-slot bone
   visibility via `setBoneVisible`, or scale the whole suit) — the
   extra-bone parts (wings/pods/shield/cannon/faceplate/core/
   thrusters/palms) animate regardless.
2. **Faceplate rotation sign:** authored as +X = flips up over the
   brow (right-hand rule in model space). If in game it swings down
   instead, flip the sign of the faceplate rotation values in
   `faceplate_open/close`, `assembly`, `folding`, `scan` (one place
   each in `build_animations()`), nothing else changes. Same check
   for thruster flap rotation sign in `fly` (authored rotZ ∓ =
   swing outward, rotX - = tip back).
3. Held items will clip the gauntlet fist/palm glow cubes; a held
   shield will clip the MODEL08/MODEL04 arm shield. Decide in Java
   (hide held item in battle mode, or accept).
4. Cape/skirt panels are rigid (no cloth sim); they follow the torso.
   Back thruster housings intersect cape/backpack/wing-root volumes
   on those suits by design (mounted look, no coplanar faces) —
   check in game that it reads as attached, not clipping, especially
   MODEL18 wings + thrusters and cape suits in flight pitch.
5. Shared panel templates repeat visibly on large flat plates at
   close range; wing feather texture stretches slightly on the
   2nd/3rd wing plates. Polish per suit after in-game screenshots.
6. No in-game proof yet — first run should screenshot hero 8 in
   third person (front/back/side), faceplate open, fly pose with
   thruster flaps open + flame particles, assembly, one ability
   clip per category, and check arm swing clearance (pauldrons vs
   torso/thrusters) and sneak pose.

## 3D layered pass (2026-12-25, user: "make 3d suits not a flat skin")
`add_layered_armor()` in tools/make_suits.py, shared by ALL 18:
- Torso: rib side guards, 2nd angled pec step (hero: 3rd step +
  accent sternum plate), lower-chest step; chest protrudes in side view.
- Backpack power unit on ALL suits: full unit+cap+glow strip+canister
  ribs (plain), outer shell+side pods (existing backpack designs),
  slim high unit over cape top (cape designs).
- Helmet: cheek guards, crown ridge (non-hood), brow step layer,
  faceplate jaw side plates; recessed visor + back panel (all suits,
  proud of vanilla hat volume) already present.
- Arms: pauldron mid layer + outer side guard (stacked pads), bicep
  shell, elbow cop, forearm outer guard, chunky wrist ring;
  gauntlet thicker than upper arm.
- Legs: tasset on leg bone (swings with leg), thigh side shell,
  knee cop shell under pad+light, calf shell, boot cuff, toe cap.
- Layers >= ~0.3 proud; validator 0 coplanar warnings all 18.
- Cube counts: MODEL10 164 MODEL19 149 MODEL09 153 MODEL12 141
  MODEL13 148 MODEL02 148 MODEL03 153 MODEL20 147 MODEL05 174 MODEL07 157
  MODEL18 170 MODEL08 157 MODEL06 167 MODEL11 148 MODEL04 153
  MODEL01 165 MODEL15 161 MODEL17 167 (28 bones each). Aim was hero<=170 /
  others<=140; all-18-depth instruction took priority: MODEL05 174
  (claws/blades/spikes extras), non-hero 141-165. Validator cap 176.
- Offline previews (NOT in-game proof): /tmp/omni_suits_hero_front3.png
  _side3 _back3, /tmp/omni_suits_all_side3.png _all_front3.
  Side sheet inspected: chest/core forward, pack/thruster back,
  brow/jaw forward, boot toe/heel, gauntlet thickness all read.
- Known: fist vs thigh side shell slight idle overlap (pre-existing
  arm/thigh proximity, swing clears); held-item clipping unchecked;
  cape/power-unit intersection by design (unit over cape top);
  MODEL06 still teal-dominant with amber accents + bright cyan glow.

## Concept-match pass (2026-12-25 16:38-16:45 IST)
Bold identity over pixel detail. BUILDS scaled up (see generator
comment), slim only MODEL09/MODEL05/MODEL01/MODEL19, build classes
reassigned up. Shield front-facing with rim frame+boss (texture
face north/south), MODEL06 pods 6.3x5.7 with 2x2 dark barrel holes,
round stepped cores MODEL11/MODEL15/MODEL12 (rotated-square
octagon layers), MODEL18 wings +30% with 4th feather layer,
MODEL08 plume taller/wider, MODEL17 cannon enlarged, MODEL07 halo
disc + bigger sun spikes, MODEL05 spikes enlarged.
add_concept_details(): MODEL10 wrench/rust, MODEL19 strap/bedroll,
MODEL09 tattered back skirt, MODEL13 orange panels, MODEL02 tool
boxes, MODEL20 gold chest, MODEL05 red circuits, MODEL01 cloak
plates/purple lines, MODEL15 gold waist, MODEL11 glow column,
MODEL04 chest cross, MODEL12 core brackets.
Cubes 145-178, validator cap 210, 0 coplanar.
Ready stance is Java (SuitPoseClient/SuitPoseMath), not geo:
preview renderer shows geometry arms-down; judge stance in
recapture. Honest limits: no lighting/reflection match, tiny
wires simplified, fist/thigh idle proximity, held-item clip
unchecked, walk bob is roll/swing (no model translation).
