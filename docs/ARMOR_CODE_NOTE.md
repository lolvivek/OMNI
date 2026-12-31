# Armor stage 1 code note (v4.0.0-dev checkpoint)

> **Dev15 supersedes the suit registry below:** old suits
> deleted, zero inheritance. All 21 catalog skins are suit
> models MODEL 01–MODEL 21 (ids skin01–skin21), all
> CLASSIC scale 1.00 geo 37.6u, uniform classic anchors,
> stats by material only, NO per-design passive. Legacy
> saved design ids migrate to the corresponding skin
> model on load (save compat only). Sections below that
> describe 18 designs / classes / design passives are
> historical; names were scrubbed to the mapped MODEL.


Code integration for the armor power suits. Models/textures/
animations are the model workstream's; this note is the
contract between the two and the honest list of what is real,
stubbed, and unverified. NOT a release: no push, final v4.0.0
only after whole-mod GeckoLib migration + owner proof.

## GeckoLib + manual build pipeline (the SRG question)

GeckoLib 4.8.6 Forge jar is SRG-named (runtime names).
Checked with javap: its own API methods keep readable names
(`prepForRender`, `actuallyRender`, `addRenderLayer`,
`getModelResource`...), only overrides of Minecraft methods
carry SRG names (`m_7695_` = renderToBuffer, `m_8009_` =
setAllVisible). Class names in signatures are identical in
both mappings. Therefore:

- Compiling Omni (official mappings) against the SRG jar
  works WITHOUT a remapped copy, as long as we only call
  GeckoLib-named methods, or Minecraft methods inherited
  through GeckoLib classes (javac resolves those from
  mc-official.jar; FART then remaps the call site
  official->SRG, verified: SuitLayer's renderToBuffer call
  ships as `m_7695_`, dispatching into GeoArmorRenderer).
- NEVER write SRG names in Omni source, and never override a
  Minecraft method on a GeckoLib subclass expecting the
  official name to override in dev (it would be a new method
  in dev, an override only after FART). We override only
  GeckoLib-named methods (`applyBoneVisibilityBySlot`,
  GeoModel resource methods).
- `package.sh` puts the GeckoLib jar on the javac classpath
  and as a FART `--lib` (so FART knows GeckoLib signatures),
  compile-only: 0 `software/bernie` classes in the omni jar
  (verified). Players + server install GeckoLib separately.
- Gradle route: Cloudsmith maven
  `https://dl.cloudsmith.io/public/geckolib3/geckolib/maven/`,
  `implementation fg.deobf("software.bernie.geckolib:geckolib-forge-1.20.1:4.8.6")`
  (fg.deobf remaps to official for dev). mods.toml:
  geckolib mandatory, `[4.4,5)`, ordering AFTER, side BOTH.
  GeckoLib itself needs Forge >= 47.1 (its mods.toml).

## Renderer approach (chosen, and why)

Suit is NOT inventory armor. `client/SuitLayer` (RenderLayer
on both player skin renderers, appended last) reads synced
suit state and renders ONE shared `SuitArmorRenderer`
(GeckoLib GeoArmorRenderer) full-body in a single render:

- GeoArmorRenderer normally draws one equipment slot's bones
  per render; `applyBoneVisibilityBySlot` is overridden to
  show all bones, so no 4x animation processing and no seams.
  Bones follow the vanilla player pose (walk/sneak/swim/cast
  poses written back by CastLayer).
- The animatable is a hidden registered item `omni:suit_core`
  (GeoItem, never given out, no tab/recipe/loot, item model
  parents vanilla iron chestplate, lang entry present). An
  unregistered dummy Item is impossible in 1.20.1: Item's
  constructor creates an intrusive registry holder; creating
  it after freeze throws, and an unregistered holder makes
  registry freeze itself throw (verified in bytecode).
- Per-player animation state: GeoArmorRenderer.getInstanceId
  derives the instance from the rendered entity (our stack
  has no GeckoLib id NBT); singleton cache keeps one
  AnimatableManager per instance id.
- Which design/faceplate/assembly a render is for travels via
  `power/armor/SuitRenderContext` (set by SuitLayer right
  before the render call, cleared after; rendering is
  single-threaded and animation processing is synchronous
  inside the call, so this is exact). `SuitGeoModel` picks
  geo/texture from it; `SuitAnimations` predicates read it.
  This pair is the reusable shape for Warden/Soulforge/ice
  migration stages.
- Vanilla armor is hidden while suited (incl. folding):
  RenderPlayerEvent.Pre swaps the 4 armor stacks out
  client-side, Post restores them same frame. No Forge event
  skips the armor layer; this prevents clipping/z-fight.
  Server inventory and armor stats never change (suit armor
  bonus is modest because worn armor still counts). Elytra
  hides with the chestplate slot. Held items still render.
- Glow: AutoGlowingGeoLayer, expects `<id>_glowmask.png`
  next to `<id>.png` (suffix verified in jar). All 18 ship
  one. Packed light honoured; hurt-flash overlay is NOT
  tinted on the suit (GeoArmorRenderer ignores overlay).
- Scale per design (SuitDesign.scaleWidth/Height):
  MODEL20 1.10x1.03, MODEL17 1.16x1.06, MODEL09 0.96x0.99, etc.
  Needs visual confirmation that feet stay planted.
- MODEL01 invisibility hides the suit for other players
  (you still see your own). Warden form suppresses the suit.
- Assembly (1.9s clip) plays on entering Battle; folding
  (1.5s) keeps drawing after leaving Battle until the clip
  ends. Faceplate controller only animates on a real state
  change (no close animation on first sight). Known minor:
  during assembly/folding the faceplate controller is STOP,
  which may reset the faceplate bone against those clips'
  faceplate keys - end pose is closed either way; check in
  proof video.

### Asset contract (verified against delivered assets)

- `assets/omni/geo/suit/<id>.geo.json` x18, bones
  bipedHead>armorHead(+faceplate,crest), bipedBody>armorBody
  (+core,wing_l/r,pod_l/r,spine,cannon), bipedRightArm>
  armorRightArm, bipedLeftArm>armorLeftArm(+shield),
  bipedLeftLeg>armorLeftLeg+armorLeftBoot, bipedRightLeg>
  likewise. All 24 bones present in every suit.
- `assets/omni/textures/entity/suit/<id>.png` +
  `<id>_glowmask.png`, 128x128 matching geo texture size.
- `assets/omni/animations/suit/suit.animation.json` with
  assembly/idle/walk/fly/faceplate_open/faceplate_close/
  folding. Idle/walk/fly animate flavour bones only (core,
  crest, pods, wings, cannon, shield, armorBody) - limb
  swing comes from the vanilla pose, so they must stay
  subtle and never fight it.

## State, sync, commands

- OmniData: `lockedSuit`, `faceplateOpen`, `suitPower`,
  `suitSlots[5]` saved in NBT; `suitAssemblyStartTick`,
  feature cooldowns, shield end transient.
- SyncDataPacket is SELF-only, so `SuitSyncPacket`
  (entityId, suitId, worn, faceplateOpen, assemblyStartTick)
  goes to tracking+self on suit set / Battle toggle /
  faceplate / login / respawn / dimension, and to each new
  viewer on StartTracking. Slot loadout syncs to self via
  SyncDataPacket NBT only. Protocol bumped 15 -> 16.
- Battle mode works with no Main Power, so a locked suit
  wears/renders/passives-apply in Battle regardless of
  powerId. Armor power is NOT in the Powers registry and has
  no awakening cause yet (placeholder name "armor").
- Admin commands (op2/SP/creative, tab-complete):
  `/omni suit set <player> <design|none>`,
  `/omni suit info [player]`,
  `/omni suit faceplate <player> <open|closed>`,
  `/omni suit assign <player> <slot 1-5> <feature|none>`,
  `/omni suit cast <slot 1-5>` (self).
  Workshop is NOT built; these are the stage-1 test paths.
  Sneak+jump faceplate gesture + visor HUD come later.

## Feature slots (user decision 2026-12-25)

Fully custom: slots 1-4 ACTIVE, slot 5 ULT only (default
Overdrive), PASSIVE slotless, flight/Pulse are features not
free, empty slot no-op no cost, cooldown+Power cost travel
with the feature, NO slot-1-no-cooldown rule, all slots open
from start. `SuitFeature` registry (21 entries: 10 active,
6 passive, 5 ult) with category/cooldownTicks/powerCost/
implemented. Real server-authoritative casts today:
Pulse Blast (hitscan 6 dmg, 10t cd, 6 Power), Blink Dash
(8-block wall-checked dash, 60t, 12), Micro Missiles
(simplified lock-on burst 9 dmg, 100t, 20 - real homing
projectile entities later), Shield Bubble (projectile block
+ Resistance II 5s, MODEL08 7s, 200t, 25), Overdrive ult
(10s speed/resistance/strength + heal 4, 2400t, 40).
Registry-only features assign fine but cast reports
not-built and costs nothing. R/select casting joins when the
armor Main Power is registered; until then suit cast command.

## Passives (all 18, Battle-only)

`SuitPassives`: fixed-UUID TRANSIENT attribute modifiers
(armor/toughness/speed/knockback-resist/step-height),
re-applied only on signature change, removed when not worn,
cleaned on logout/death/respawn - cannot leak. Scans max
1x/second staggered. Implemented for real: MODEL10 nugget
drops, MODEL19 natural speed + fall half, MODEL09 detection
range, MODEL12 regen + kill-XP bonus (interim), MODEL13
momentum speed, MODEL02 auto-repair + magnet, MODEL03
adaptive resist (cap -20%), MODEL20 kb-immune + explosion
-40% + slower, MODEL05 poison + backstab, MODEL07 day regen x2
+ night vision (interim light), MODEL18 no fall + altitude
speed, MODEL08 kb resist + block reflect, MODEL06 projectile
-35% + auto-flare, MODEL11 capacity +150% + slower regen
+ damage bonus, MODEL04 undead weakness + daylight heal,
MODEL01 dodge + invis, MODEL15 cost -15% + combat regen,
MODEL17 armor/kb/explosion/step-1.5/slow. Suit Power regen
4/s base, combat x0.35 (MODEL15 x0.8), self-sync 1x/s while
refilling.

Honest stubs (future systems): MODEL10 repair-cost halving
(Workshop), MODEL13 grapple cooldown, MODEL08 shield-feature
strength (bubble duration bonus is real), MODEL11 beam/
pulse (interim +10% magic / +15% pulse+missiles), MODEL12
suit-action mastery (interim kill bonus), MODEL07 dynamic
light (glowmask + night vision instead, no light blocks),
MODEL15 scanner range, MODEL09 footstep silence (needs mixin;
detection range is real), MODEL18 flight cost (helper ready,
no flight feature yet).

## Verified / not verified

Verified: javac compile vs mc-official + SRG GeckoLib
(147 classes), 560 headless tests PASS (incl. 18-design
registry, passives unique, slot rules, NBT round-trips),
package.sh jar (4.0.0-dev, no GeckoLib bundled, mods.toml
dependency, SRG call-site remap checked in bytecode),
dedicated server smoke with omni+geckolib jars (Done, no
omni errors, suit commands in help; Yggdrasil error is
sandbox networking only), asset contract check above.
NOT verified: any in-game rendering (third person idle/
walk/fly/assembly/folding/faceplate, scale feet-planting,
armor hiding, glowmask look), multiplayer suit visibility,
Gradle build (sandbox networking; manual pipeline used),
passives in live combat. That is the proof-video stage -
do not call visuals done from this note.

## Universal flight + cast animation + redstone Power (15:57-16:01 specs)

Flight: EVERY suit flies (supersedes flight-as-feature;
thruster features upgrade only). Client double-jump intent
(SuitFlightPacket, no payload) -> server validates worn/
airborne/Power>5 -> vanilla mayfly/flying abilities (jump
ascend, sneak descend, sprint fast), Power drain hover
~2/s fast ~8/s x flightCostMul (MODEL18 -30%, MODEL15 -15%),
fall damage cancelled + fallDistance reset while flying,
clean exit on land (golem-step thud), Power empty / battle
off / suit change / death / logout (gentle slow-falling,
never drop-death), never log in flying. Synced via
SuitSyncPacket.flying.
Pose (client/SuitPoseClient, applied in RenderPlayerEvent.Pre
so body+suit move together): speed-pitched body (0.15 hover
-> 1.15 rad fast), arms back/down palm stabilizers within
the never-backwards clamp (xRot <= 0.55), legs together
trailing, head counter-rotation, smoothed banking roll from
yaw rate, blend lerp in/out. Hover micro-bob/sway is a
visual poseStack offset in SuitLayer (amplitude fades with
speed), thruster flames at boots + upper back, client
particles capped ~3/frame, pulse with thrust, sputter at
low Power. Sounds vanilla-only, low volume, distance-culled
(client/SuitSounds): ELYTRA_FLYING jet loop (volume/pitch by
speed), IRON_GOLEM_STEP metallic footsteps + soft piston
servo per step, piston servo on cast/flight start. Gaps:
nozzle flap animation is model-side (bones exist: wing/pod),
flame positions are body offsets not nozzle-bone tracked,
no custom audio assets.

Cast animation: SuitFeature.animCategory (PALM_BLAST/
SHOULDER_LAUNCH/BEAM_BRACE/SHIELD_RAISE/GRAPPLE/SLAM/SCAN/
INJECTOR/BLINK/OVERDRIVE/NONE; every ACTIVE mapped, tested).
Server sends SuitCastAnimPacket (tracking+self) AFTER the
instant server effect - animation never delays gameplay.
Client clips are eased anticipation(-18% wind-up) -> action
-> hold -> recover envelopes, 10-20 ticks per category,
arm clamps last. Pulse=palm, Missiles=shoulder launch,
Shield=shield raise, Blink=blink pose, Overdrive=arms-up.
Gaps: pod-open/palm-glow suit-part sync needs model bones/
glow keyframes (animation file), per-feature colour/timing
variants not yet, effect-at-full-extension is visual only
(damage instant by design).

Redstone Power: pool 0..6400 (64 dust x 100, block=9 dust),
dustCount=ceil(power/100), persistent NBT, /omni suit set
grants 16 starter dust, /omni suit reload <player> <0-64>
adds capped (0 empties). Drain: idle 0.15/s in Battle
(MODEL15 0.075), abilities/flight as above, Normal zero,
MODEL07 solar +1/s daylight only (no other free regen;
MODEL12/MODEL11/MODEL15 efficiency via cost multipliers).
Physical buffs in Battle scaled by bias, capped, fixed-UUID
transient modifiers: armor/toughness/speed/strength
(firepower x1.5%, cap +15%)/knockback resist/step height,
jump velocity (LivingJumpEvent), mining speed (BreakSpeed,
cap +30%). Suit damage is magic-typed so existing PvP 0.60
scale + single-hit cap apply. Dead suit (Power 0 in Battle):
speed -92%, no jump/mining buffs, no abilities/flight,
emergency slow descent if flying, faceplate still opens,
only exit B Normal + reload. HUD: vertical redstone bar
left of stamina bar (standalone right side if no Main
Power), dust icon+count, amber <=4 dust, red <=1, LOW
POWER / POWER EMPTY text, warning beep 2s, thruster
sputter. Bar fill is fraction of 6400 max pool.

## Fix + feature batch (2026-12-25, protocol 17)

Cast pose root cause: SuitPoseClient.applyPose was called
from RenderPlayerEvent.Pre, but vanilla setupAnim runs
AFTER Pre and overwrites arm/body rotations - so cast arms
(and flight pitch) never showed. Fix: pose applied in
CastLayer.render (first layer, post-setupAnim); skin model
hidden while suited in suitRenderPre (head only faceplate-
open, restored in Post so first-person hand is normal) and
CastLayer never redraws skin over plates. Clip maths pure
in power/armor/SuitPoseMath (envelope -0.18 anticipation ->
1.0 at 55% -> hold -> recover; palm -1.52, shield -1.15,
shoulder brace 0.48 + crouch; clamp xRot -3.05..0.55),
headless-tested. Generator: undersuit core/hip, helmet back
panel proud of hat (old back face 4.02 < hat 4.25 = hair
through), crown covers hat, MODEL06/MODEL07/MODEL01 palettes,
glowmask saturation boost. Glow render type:
entityTranslucentEmissive (eyes EQUAL-depth failed coplanar).

ARCHEART (power/impl/ArcheartPower): 5 Ability shells
(unlock 0, stamina 0); OmniLogic intercepts cast ->
SuitFeatures.cast(selected slot), feedback messages, 8t
lockout, no CastAnimPacket. HUD/K override name/cost from
assigned feature. grantPower(archeart) -> workshopUnlocked
+ starter MODEL10 if no locked suit (empty slots, 1600).
Admin panel 9 rows (18px), COMMAND_NAMES archeart.

Broken Armor awakening (Awakening.brokenArmorShouldRoll
pure + ModEvents glue): LivingHurtEvent snapshots worn
armor (unawakened + hostile only), LivingDamageEvent
compares - metal piece gone + healthAfter <= max/2 rolls
shared pity/cooldown; hostile = explosion or Mob/Player
attacker (not self/own tamed pet); cactus/fall/fire have
no such attacker. Roll consumes the hit (no generic roll
same hit); failure silent; success caps lethal, awaken()
heal/title/announce, starter suit via grantPower. Disabled
archeart = not eligible (generic roll may still run).

Thunder charging (power/armor/SuitCharge + SuitPowerMath):
suitCharge 0..6400 NBT, spent before dust everywhere
(OmniData.spendSuitPower/totalSuitPower; isSuitDead uses
total). Absorb hooks: Stormborn Lightning/Chain/ult call
sites, ModEvents LivingHurtEvent LIGHTNING_BOLT cancel
(covers bolt entity + natural lightning on worn suit),
ThunderWeaponEntity +100 (skips damage+knockback),
SuitPassives 1/s redstone-chunk +10/s via
StormCharge.hasConnectionInChunk. 10-tick dedupe (bolt +
bonus hit = one charge). Full dust+charge = overload
(slow/dig-slow 30t, knockback, sparks, shake, flicker; no
block damage). SuitFxPacket visor flicker (protocol 17).
TODO stage 2: stand-suit/core-in-hand charging (no entity/
item exists), physical suit sharing item/trade UI. Creator
name/UUID fields + masteryFactor (builder 0.85+0.003M,
non-builder 0.70 flat) applied to feature damage/shield
duration/overdrive heal.

Costs retuned: pulse 20, blink 40, missiles 80, shield
30+12/s, overdrive 400, registry ults 450-600, flight
10->25/s, idle 0.5/s, flare 40, MODEL01 invis 60, MODEL02
repair 8/s. Starter 1600, full 6400 (+6400 charge max).

Budgets (concrete): 28 bones/suit, cubes 101 (MODEL12)
to 131 (MODEL05), validator cap <136, 0 coplanar. Particles:
thruster hard max 4/frame/player chance-gated (~2 avg),
skipped >48 blocks; charge arcs 26+10+ring per strike.
Scans: passives event-driven; tick scans 1x/s staggered
(MODEL04 r8 undead, MODEL02 repair, redstone-chunk map
lookup), magnet 2x/s r6 cap 12 items. Sync: suit view on
set/battle/faceplate/login/respawn/dimension/StartTracking/
charge; self data on change + 1/s while power drains.
Client: glow pass culled >72 blocks, HUD strings cached by
value, suit textures cached, armor-hide arrays static.

Flight/flames/Shift afterburner (workstream B, owner
approved 2026-12-25, protocol 18): PURE Shift boost.
Double-jump fly/land; HOLD Shift while suit-flying =
afterburner toward AIM/look incl pitch (aim down+Shift =
descend, aim up = climb); NO sneak-descend while flying.
Server SuitLogic.tickFlight + pure SuitFlightMath: gate
shift+flying+worn+Power>5+not water/passenger/creative/
spectator, velocity lerp 0.12/tick toward look*1.6 b/t
(32 b/s) hard-clamped, hurtMarked push, drain hover 10 /
fast 25 / burning 55 per sec x flightCostMul. Shift is
server-observed (vanilla input packet, no new C2S).
Client ClientSetup START-phase pre-adds +flySpeed*3 y to
cancel vanilla sneak sink before the move (gates mirror
server; low Power/water/passenger = sneak-descend back);
Shift+jump while flying never counts toward double-tap
land. Faceplate: NO gesture exists (admin command only);
future sneak+jump gesture MUST gate on !suitFlying.
Sync: OmniData.suitAfterburning transient +
SuitSyncPacket.afterburning (appended boolean, protocol
17->18 in ModNetwork) sent on boost start/stop + all
existing suit sync paths (set/battle/faceplate/login/
respawn/dimension/StartTracking); SuitClientState.
isAfterburning (+self fallback). Flames client/SuitLayer:
tick-accumulator (1 set/tick <24 blocks, 1/2 ticks 24-48,
cull >48, first-person own + camera-proximity skip),
4 nozzles (2 boots + 2 trap), layered custom GLOW outer
cone (0.75, life 7) + bright core (0.38, life 4) staggered
0/0.45/0.90 + 0/0.38 x thrust along pose-pitch exhaust
axis (afterburner axis = -look exactly), 82% velocity
inherit, size-variant flicker (prebuilt options, 18),
afterburner size x1.5 + trap spark streaks 2/tick, low-
Power own sputter, budget shed outer >1500 particles.
Counts: near 20/tick/player, far 6/tick avg. Colours:
SuitDesign.blueFlames() BLUE MODEL09/MODEL12/MODEL03/
MODEL18/MODEL06/MODEL11/MODEL04/MODEL01/MODEL15 (outer
0x1E6BFF->0x0A1E8A core 0xEAF7FF->0x35C4FF), ORANGE
MODEL10/MODEL19/MODEL13/MODEL02/MODEL20/MODEL05/MODEL07/
MODEL08/MODEL17 (outer 0xFF6A00->0xB81E00 core
0xFFF3C4->0xFFB347); exact set pinned in TestOmni.
Help: /omni help keys line, ARCHEART passive text,
awakening message, HUD hint pill while flying
(SHIFT boost / AFTERBURNER). Manual pipeline: compile
main+stubs vs mc-official + SRG GeckoLib to a scratch
classes dir (package.sh unchanged, jar assembly is
coordinator's), compile TestOmni vs those classes, run
com.omni.TestOmni with mc-official+GeckoLib+client libs
on cp. Vanilla moved-too-quickly allowance (100 sqr)
>> boost 1.6^2=2.56/tick, no rubber-band expected.

## Control correction: Sprint boost / Sneak descend (owner 2026-12-25 18:29)

SUPERSEDES the pure-Shift afterburner paragraph above
(Flight/flames/Shift afterburner, workstream B). Final
controls, all read from the player's actual key BINDINGS
(rebind-safe, no hardcoded Ctrl/Shift in player text):
double-jump fly/land; hold SPRINT key (Ctrl default) while
suit-flying = afterburner toward AIM incl pitch (aim down
= dive, aim up = climb, cap 1.6 b/t, lerp 0.12, drain
hover 10 / fast 25 / burning 55 per sec x flightCostMul -
numbers unchanged); hold SNEAK key (Shift default) while
flying = jet-controlled descend/land (sink eases in,
hard cap -0.35 b/t, touchdown flare -0.12 b/t within
~1 block of ground, horizontal brake damping 0.80/tick,
flame flare thrust 1.35 + wide cone + exhaust straight
down, touchdown onGround exits flight, sink zeroed, no
fall damage/bounce; vanilla client sneak sink still adds
a little between velocity packets). Jump = ascend
(vanilla steering). Sneak+jump = descend+ascend cancel
(hover; never faceplate - faceplate is still admin
command only, future gesture MUST gate grounded +
!suitFlying; never counts toward double-jump land).
Sprint+jump = boost+ascend, jump presses with Sprint or
Sneak held while flying never count toward double-tap
land (flight start unaffected). Sprint+Sneak both held =
brake wins, boost + extra drain off. Power empty/dead =
existing gentle exit unchanged; descend has NO Power
gate (safe way down on a dying suit).

Trigger mechanism: vanilla player.isSprinting() CANNOT
report a pure Sprint-key hold (sprint starts only with
forward impulse and cancels without it - hover/aim-up/
aim-down boost would never fire), so the client sends
change-only intent SuitFlightInputPacket {boostHeld,
jumpHeld} (ClientSetup.sendSuitFlightInput; only while
suit worn+flying+no screen, landing/screen/suit-off flip
to false = the clear; never per tick). Server
SuitLogic.setFlightInput accepts a true only while
actually suit-flying+worn; tickFlight re-validates
flying/worn/Power>5/water/passenger/creative/spectator,
recomputes direction from server look, caps speed +
charges drain server-side - intent is a held-key claim
like sneak (sneak itself stays server-observed, no
packet). Client START-phase sneak-sink cancel DELETED.
Sync: OmniData.suitBraking/suitBoostHeld/suitJumpHeld
transient; SuitSyncPacket appends braking boolean;
SuitClientState.isBraking + isAfterburning self-fallbacks
now read keySprint/keyShift/keyJump. Protocol STAYS 18
(v4.0.0-dev unreleased; input packet + braking boolean
join the same dev protocol, both sides same build).
HUD flight hint uses keyName(keySprint)/keyName(keyShift)
cached by binding name ("<Sprint> boost · <Sneak>
descend/land · double-jump land", AFTERBURNER / DESCEND
states); server-sent help/passive/awakening strings name
the Sprint/Sneak ACTIONS (server cannot know bindings).
Conflicts guarded: double-sneak tracker (Soul Sword /
Wood Build / Storm-Ember disconnect) fully suppressed +
tap history cleared while suit-flying; EarthSink
sneak+jump gated !suitFlying. Residual: WardenClient
sneak-tap sonic pulse is client-side form-only and not
flight-gated (tap while suit-flying in Warden form could
pulse; holding sneak to descend does not tap).
Tests: sprint gate matrix incl brake precedence, descend
gate incl jump-cancel, descend velocity ease/cap/damping/
flare, flame thrust brake 1.35, drain unchanged - 631
headless checks PASS, main tree compiles vs mc-official
+ SRG GeckoLib (scratch classes, package.sh untouched).
Capture keys (XTEST): Sprint = Control_L 0xffe3, Sneak =
Shift_L 0xffe1, Jump = space 0x0020.

## dev4 playtest corrections: invisible suit-up + boot-only jets (2026-12-25, protocol 18 unchanged)

Invisible fix (owner: "invisible before suit-up
finishes"): root cause was ClientSetup.suitRenderPre
hiding the WHOLE vanilla model on isWorn while the
assembly clip still had plates scaled 0.01 / offset -
and the mirror gap while folding (body hidden until the
fold clip fully ended). Now per-part against the clip
keyframes (pure power/armor/SuitAssemblyVisibility,
TestOmni-pinned): a body part hides only at its plate's
lock tick (left leg 12, right leg 13, body 16, left arm
20, right arm 21, head 34 = faceplate fully shut; helmet
plate itself locks 25 but the face shows through the
closing visor; boots lock 9/10 but the one-piece vanilla
leg waits for the leg plate) and reappears at its
folding reveal tick (head 0 - faceplate opens first,
arms 13, body 15, legs 17). Age 0 = all visible;
assembled (incl. Long.MAX_VALUE late-viewer and the
no-view self fallback, which draws the suit assembled)
= previous behaviour, head only with faceplate open.
One shared age computation (SuitClientState.
assemblyAgeTicks/foldAgeTicks/isFolding/
bodyPartVisible) feeds SuitLayer's clip choice AND skin
hiding (ClientSetup main pass, CastLayer redraw), so
they cannot disagree; self third-person and other
viewers use the same path. Cast interaction:
CastAnimations.Pre hides all + suitRenderPre keeps all
hidden while a cast pose blends (CastAnimations.isPosing)
and CastLayer redraws only the still-visible parts
posed - no unposed main-pass draw, no MODEL09 limbs, no
gap. Overlay layers (hat/jacket/sleeves/pants) follow
their base part AND skin-customization toggles.
Vanilla armor stacks still swap out for the whole
assembly/folding render. If the assembly/folding clips
are retimed, update SuitAssemblyVisibility + tests.

Boot-only jets (owner: back/trap jets illogical):
SuitFlames trap cones DELETED (model housings are the
model workstream's), boot cones bigger to compensate -
hover length 1.45->1.85 blocks (+speed to 2.55), sneak
brake 1.80->2.30, sprint boost 2.85->3.60; radius
0.145/0.175 -> 0.185 hover / 0.210 brake / 0.225 boost.
64 quads/flyer (was 128), blue/orange palettes and
SuitDesign.blueFlames sets unchanged, exhaust axis
unchanged (hover trailing legs, boost exactly -look =
toward aim, brake straight down), sprint-boost /
sneak-descend / Power drain untouched. Dead
particle-era SuitFlightMath.flameSpawnInterval/
flameThrust deleted (nothing called them since geometry
cones); their test block replaced by the visibility
pins. This supersedes every "4 nozzles / boots + trap /
upper back" flame claim in the batches above and in
ARMOR_POWER_PLAN's original flight spec. Version
4.0.0-dev4 (gradle.properties + README), protocol 18
unchanged (no sync changes). NOT verified here: in-game
assembly frame strip / flame look - integration capture.

## Dev28 per-suit exclusives
Slots 1-3 universal. Slot4/ult per kept suit in
power/armor/SuitExclusive (pure data) + SuitAbilities
.exclusiveCast: MODEL22 Cryo Snare (aimed freeze/slow) /
Glacial Cataclysm (3 ice waves); MODEL23 Gravity Well
(aimed pull) / Event Horizon (big pull + crush); MODEL24
Solar Flare (burn/blind/knockback) / Sunfall Barrage
(12 raining bolts); MODEL25 Arc Chain (6 jumps) /
Tempest Overcharge (6s strike field). Cooldown map key =
exclusive id; HUD/K name/cost/cooldown/icon resolve from
locked design via ClientSetup.suitExclusive. Legacy
Shield Pulse/Core Overdrive code is unreachable fallback
only; do not surface those names.


## Dev29 recall + standing dust + flight root cause
Leave Suit records leftSuitId/stand UUID (OmniData, saved).
OmniLogic.toggleMode gates Battle entry through
SuitWorkshop.tryRecallLeftSuit when no live locked suit:
search loaded real standing suits within 256 blocks (mine by
left id / stand UUID / creator). Energy = suit.power+charge
> 0; zero = actionbar "No Power", Battle cancels, stays
Normal. With energy the stand entity itself flies to the
player (SuitWorkshop.tickRecall from ModEvents.playerTick,
arc + jet sparks, speed 0.35..1.35 b/t), then attaches via
enterStandSuit possession path. B again cancels recall.
Right-click standing suit holding redstone dust =
StandAction.LOAD_DUST: stores min(held, room) dust at
250 Power/dust, cap 16000, creative no consume; display
copy loads owner's real suit only. Sneak+empty enter
unchanged. Flight: SuitFlames jet particles inherit only
10% player velocity (full inheritance cancelled backward
axis); SuitPoseMath.flightSpeedNorm full at 0.46 b/t;
SuitAnimState fast clip enter 0.30 / exit 0.20; fast clip
head -72deg arms 34/5 legs 8/1 (generator + JSON in sync,
JetStreamRenderer clip mirrors updated).
