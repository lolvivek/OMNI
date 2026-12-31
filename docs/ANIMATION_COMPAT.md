# Animation / combat-mod compatibility (dev15 hero architecture)

## Hero architecture (MODEL03 test, others unchanged until approval)
- Battle body = vanilla player model proportions wearing the suit
  skin texture exact: base layer + second layer boxes at vanilla
  UV/positions (head 8, torso 8x12x4, arms/legs 4x12x4, total 32u).
- Small 3D plates attached to bones only: pauldrons, gauntlet
  cuffs, chest core plate, boot toe/sole, backpack pods/spine.
- Faceplate = front plate on top pivot; faceplate_open clip
  rotates it up/back revealing the player face beneath.
- Pure Minecraft stance: every idle constant zero, static idle
  clip, no sway/bob/breathing/hero pose. Gait = normal symmetric
  Minecraft swing, no lean/twist/roll/dip.
- Visor HUD drawn only faceplate-closed (existing VisorHud gate).

## Why this helps animation mods
Vanilla-proportion bones (bipedHead/Body/Arm/Leg pivots at vanilla
positions) mean any mod animating the vanilla player model moves
the same joints the suit plates hang from. The old sleek geo
(37.6u, offset pivots) could never line up with those joints.

## Epic Fight reality
Epic Fight replaces the player renderer/model with its own jointed
mesh; a GeckoLib layer posed by SuitPoseClient will not follow EF
joints automatically. Options, in order:
1. Detect EF loaded: hide GeckoLib suit geo, apply suit skin
   texture to EF player model + keep plates minimal/hidden;
   flight/casts still Omni-driven. Safe, no double body.
2. EF armor integration: register suit as EF-compatible armor so
   EF skins it onto its mesh (needs EF API, compile-time dep).
3. Full joint mirroring: read EF pose each frame, copy rotations
   to suit bones (fragile, version-locked).
Test result recorded in ARMOR_BUILD_PROGRESS dev15 entry.

## Dev16 audit (2026-12-27) — EF: plan only, NO code landed
Honest status: **not implemented, and not cleanly implementable
today.** Evidence checked this pass:
- EF jar is NOT present anymore: `.omni-client/mods/` holds only
  GeckoLib + omni-dev15; `.omni-build/libs/` only GeckoLib. Only
  EF config remains in `.omni-client/config/epicfight*`. The dev15
  test (EF 20.15.5: boots, suit renders, no crash, suit geo does
  NOT follow EF attack joints — static arm during EF swing) cannot
  be re-run or extended until the jar is restored.
- How the suit draws now: `SuitLayer` (vanilla `RenderLayer` on
  both skin renderers, added in ClientSetup) renders the GeckoLib
  geo posed by SuitPoseClient/CastLayer from the vanilla
  PlayerModel; `ClientSetup.suitRenderPre` hides the vanilla body
  parts per assembly state (`SuitClientState.bodyPartVisible`)
  and swaps vanilla armor out for the render call. EF's patched
  mesh is none of those things: hiding PlayerModel parts does not
  hide/retexture the EF mesh, and the geo layer keeps drawing in
  vanilla pose over/inside it (the dev15 static-arm result).
- "Hide geo + suit skin on EF model" splits into an easy half and
  a blocked half:
  - Easy/clean: `ModList.get().isLoaded("epicfight")` detection
    (no hard dep; no ModList use exists in the codebase yet) +
    early-return in SuitLayer + `bodyPartVisible` forced true.
  - Blocked: applying the suit texture. Nothing in vanilla/Forge
    lets a layer swap another renderer's skin texture:
    `AbstractClientPlayer.getSkinTextureLocation()` is not
    overridable without a mixin (project has NO mixin infra —
    no mixin config/deps in build.gradle/mods.toml), and EF reads
    the skin inside its own patched renderer. The only no-dep
    routes are reflection into EF internals or into PlayerInfo's
    skin field around the render — both version-locked, both
    unverifiable without the EF jar, and whether
    RenderPlayerEvent Pre/Post even wraps EF's patched draw is
    itself unproven.
  - Asset gap too: suit textures are 128x128 atlases (skin 2x at
    origin, rest empty), NOT valid 64x64 player skins; EF/vanilla
    UVs would sample the wrong quarter. A per-design 64x64 suit
    skin texture must be generated first (trivial downscale of
    the atlas crop, but it does not exist yet).
  - Hiding geo alone is not a finished fallback either:
    SuitFlames boot cones, SuitPoseClient flight/cast pose on the
    vanilla model, whole-body flight transform and the FP
    gauntlet would all keep running in vanilla pose while EF
    animates the body — floating flames, double pose. Gating all
    of those on EF-present = suit identity fully off in EF
    (plain player skin doing EF moves). That is a product call
    for the owner, not a silent degradation to ship untested.
- Plan when EF jar is restored (in order):
  1. Generate 64x64 suit-skin textures per design (generator).
  2. Probe with the real jar: does EF's patched renderer read
     `getSkinTextureLocation()` per frame, and does
     RenderPlayerEvent wrap its draw? One throwaway reflection
     experiment answers both; if yes, skin-swap in Pre/Post +
     hide geo/flames = option 1 with no hard dep.
  3. If no: owner picks between (a) EF-present = geo/flames/
     pose off, suit skin only if a hook exists else plain skin,
     (b) compile-time EF API armor integration (violates the
     one-dependency rule in AGENTS.md — needs explicit owner
     approval), or (c) leave as-is (boots + static suit).
  4. Whatever lands: proof sheet EF idle/walk/attack/flight/
     faceplate with suit on, plus EF-absent regression sheet.

## Non-hero 20 suits: identity/sleek gaps (dev16 audit)
All 20 non-hero suits are ONE parametric template
(tools/make_skin_suits.py `build_geometry`): identical anchors
(37.6u tall = 2.35 blocks vs 1.8 hitbox, span 19.8, shoulder
pivot ±7.4/26.0, hip ±2.9/13.9, head pivot 28.6 — vanilla is
32u, ±5/22, ±1.9/12, 24), identical plate layout. Identity is
texture-only. Concrete gaps vs hero MODEL03 (40 cubes, vanilla
pivots) and vs their own skins (preview sheet
omni-v400dev15-skin-vs-suit-preview.png + front sheet):
- 205–410 cubes/suit (relief run-plates) vs hero 40: perf cost
  for pattern noise that duplicates the chest/arm/leg texture
  already on the shell beneath, muddy at gameplay distance.
  Dark suits (01, 09, 10, 16) read as near-black blobs in-game;
  their skin identity is lost even though preview cells differ.
- Empty bones: wing_l/r, spine, cannon, thruster_l/r, shield
  (and crest) have NO cubes in all 20 — backpack/cast-geo clips
  move nothing; hero fills all of them. No back identity beyond
  pods + relief.
- Faceplate-open is fake on non-hero: armorHead is a closed
  head+overlay shell, so opening the plate reveals the suit
  face, not the player face (hero shell is open-front).
- Pattern stretch/smear: 8px torso face stretched over 11.8u
  chest; abs bands + hip skirt re-slice/repeat torso rows
  (v 0.62–1.0 three times), so waist pattern is invented, not
  the skin's. Relief rows use composite overlay-over-base, so
  front pattern ≠ either layer exactly.
- White-armor erasure: atlas makes near-white overlay pixels
  transparent (alpha was already destroyed by convert("RGB") in
  normalise_skin), so true white overlay armor (04, 06, 08, 12,
  15) becomes holes showing base. 64x32 sources get mirrored
  limbs (asymmetry lost); 128x128 source (04) downscales lossy.
- Glow is heuristic, not designed: any bright saturated pixel
  glows (06/13/18 cyan wash), dark suits get almost none; the
  forced "core" is just the brightest torso pixel in a box —
  off-centre/wrong on several (e.g. 02 oversized cyan blob,
  10 lone red dot).
- Sleek ≠ compatible: offset pivots are exactly why these 20
  cannot follow vanilla-model animation mods (EF/PlayerAnimator)
  or vanilla gait/cast joints cleanly; held-item/palm anchor
  ±7.4 vs vanilla hand ±5.

## Rollout plan: hero architecture to 9 suits (first wave)
Gate: owner approval of MODEL03 hero test first (unchanged).
1. Generalise tools/make_hero_suit.py: parameterise skin id
   (today hardcoded skin03 path/identifier; plate UVs already
   sample generic skin regions, so geometry is skin-agnostic),
   add validator (vanilla pivots, top 32.5, sole, cube budget,
   open-front head shell, all cast bones non-empty).
2. Replace the three `skin03` special cases (SuitDesign
   geoHeightU/flameScale, SuitPoseMath.anchorsForDesign) with
   one hero flag/set on SuitDesign — no per-id ifs multiplied.
3. First wave = 9 suits covering every material + identity
   extremes so the template is proven where it can break:
   MODEL03 iron (done), 04 diamond white/red (white-overlay),
   06 diamond cyan/white (glow wash), 07 gold, 09 leather
   near-black, 12 chainmail silver/white, 15 netherite
   red/gold, 18 gold cyan/black, 21 netherite purple.
   Remaining 12 stay sleek until wave-1 proof is approved.
4. Regenerate wave-1 geo only (textures/glowmask unchanged),
   preview sheet + in-game front/side/back/faceplate/flight
   sheet per suit; check dark/white/glow cases at distance.
5. Wave 2 (remaining 12) is then a pure generator run + proof;
   delete sleek template + anchors once all 21 are hero, and
   only then revisit EF option 1 (hero skin base = the texture
   EF would wear).

## Dev17 suit body animations (playerAnimator)
- Library choice: PAL (maintained successor) has NO Forge
  build and no 1.20.1 build (starts 1.21.1 Fabric/NeoForge),
  so KosmX playerAnimator 1.0.2-rc1+1.20 (MIT, Forge 1.20.1)
  is the dependency that fits. Required client+server, NOT
  bundled, pinned in mods.toml [1.0.2,2). Unmaintained
  (major bugfixes only) - all usage is behind
  client/SuitBodyAnimations so a PAL port is a swap.
  bendy-lib NOT required (clips use no bend transforms).
- Clips (assets/omni/player_animation/, generated by
  tools/make_suit_body_animations.py): suit_walk (heavy),
  suit_run, suit_hover (legs down, arms slightly out),
  suit_fast_flight (arms swept back; whole-body root
  transform pitches body horizontal), suit_takeoff,
  suit_landing, suit_slam. Idle = no clip = pure Minecraft
  stance. Blends via replaceAnimationWithFade (3-7 ticks).
- State classified client-side from observable movement
  (power/armor/SuitAnimState, unit-tested) for every suited
  player: multiplayer needs no new packet. Procedural
  stance/flight-relative pose + root gait lean stand down
  while a clip owns the joints; cast poses, dead sag, arm
  clamps, root flight pitch/roll and GeckoLib plates/
  faceplate keep working on top.
- Thrusters: boot flame cones (SuitFlames) + new palm
  thruster particles in flight (hover down-jet, cruise
  back-jet), colour follows design blue/orange flames.
- Epic Fight: playerAnimator animations do NOT play while
  EF combat mode owns rendering (vanilla-model limitation,
  same as before). Suit still renders; body clips are
  invisible in EF mode until a hand-off is built. Not
  claimed compatible.

## Pack suits (dev17; dev45: kept MODEL22-25)
Hero architecture generalised in tools/make_hero_suit.py
(`--pack`): vanilla proportions, base + second layer, small
plates, open-front faceplate, pure Minecraft stance.
Textures are byte-identical copies of the supplied skins
(no resize/recolour; 128 HD stays 128, 64 stays 64, geo
texture size + UVs scale to native), arm width matches the
skin (MODEL22/30 slim 3u, rest classic 4u), glowmask is
the only derived file (bright saturated accents). Registry:
SuitDesign kept MODEL22-25 + legacy MODEL27-30, hero flag keyed
anchors (slim palm |x| 5.5), Workshop gallery + /omni suit
set pick them up via SuitDesign.values(); universal
abilities/wheel/flight unchanged, no exclusive powers yet
(later owner design). Player outer layer stays hidden while
suited (existing body-part hiding; faceplate open shows the
real face). Licence UNKNOWN: private dev only, never public
repo/Modrinth/release until cleared. The 20 non-hero catalog
suits keep the sleek template; rollout plan above is
unchanged for them.

## Dev30 flight: one pose owner + dependency evaluation

Approved concept panels are the flight target: hover
upright, legs down parallel, arms out, parallel sole+palm
particle jets; cruise bends toward travel, legs together,
arms swept back, sole jets; afterburner completely flat
horizontal arrow, head forward, arms back, legs together,
long dense sole+palm jets trailing opposite travel.

Division of labour (evaluated dev30, keep):
- **GeckoLib 4.8.6** (Forge 1.20.1, current/mature):
  geo suit plates + faceplate + glowmask. Required
  client AND server, not bundled.
- **playerAnimator 1.0.2-rc1+1.20** (KosmX): the only
  Forge 1.20.1 player-keyframe library; unmaintained
  except bugfixes, and its successor PAL has no Forge
  1.20.1 build (1.21+ Fabric/NeoForge). Kept ONLY for
  ground clips (suitup/landing/slam; walk/run already
  vanilla) behind the `SuitBodyAnimations` wrapper, so a
  future PAL port is a swap. Required client AND server,
  not bundled. Flight clips (hover/fast/brake/takeoff)
  no longer play: they posed joints upright and fought
  the procedural root plank (two pose owners).
- **Rejected: bendy-lib / MoreRotation / FullMotion.**
  Extra dependency, elbow/knee bend is not needed for
  the approved flight silhouettes, and each adds
  conflict risk with the player model.
- **Whole-body flight pitch is a procedural root
  transform** (`SuitPoseClient`, PoseStack pitch/roll
  about the pelvis in RenderPlayerEvent.Pre): no clip
  library rotates the whole player rigidly together
  with the GeckoLib suit and held item, so this is the
  correct division, not scratch work for its own sake.
  Joints, transitions (hover->cruise->afterburner->
  brake->land) and jet anchors share the same smoothed
  FlightPose, so body and jets cannot disagree.

Install (client AND server `mods/` folders, none
bundled): Forge 47.x + `geckolib-forge-1.20.1-4.8.6.jar`
+ `player-animation-lib-forge-1.0.2-rc1+1.20.jar` + the
Omni jar.
