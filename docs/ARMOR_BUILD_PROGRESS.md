# Armor power stage 1 — build progress

> **Dev15 supersedes the suit registry below:** old suits
> deleted, zero inheritance. All 21 catalog skins are suit
> models MODEL 01–MODEL 21 (ids skin01–skin21), all
> CLASSIC scale 1.00 geo 37.6u, uniform classic anchors,
> stats by material only, NO per-design passive. Legacy
> saved design ids migrate to the corresponding skin
> model on load (save compat only). Sections below that
> describe 18 designs / classes / design passives are
> historical; names were scrubbed to the mapped MODEL.


Started 2026-12-25. User approved: all 18 suit designs + passive
each, GeckoLib dependency (needed ones only; no Curios/JEI/Epic
Fight; Embeddium/Oculus compat only). Quality gate: NO push/release
until user approves real proof screenshots/video.

- GeckoLib: 4.8.6 Forge 1.20.1 (Modrinth latest, requires
  Forge >=47.1), jar cached at
  ~/workspace/.omni-build/libs/geckolib-forge-1.20.1-4.8.6.jar
  for manual build pipeline. Declared as dependency, NOT bundled.
- Workstream A: tools/make_suits.py + geo/textures/glowmask/
  animations for 18 suits. (running)
- Workstream B: registry, OmniData suit state, renderer, command,
  passives, build files, compile. (running)
- Then: jar build, dedicated server smoke WITH GeckoLib, headless
  client contact sheet all 18 + closeups + proof video, inspect,
  fix, report. Workshop / item=features / armor-stand fly-in /
  visor HUD are later stages unless explicitly landed.
- Power name: internal id `armor`, display placeholder. No
  awakening cause yet (unapproved).

## Quality update 15:46 IST (user)
"take 1hr but deliver good quality studio lvl models with no bugs
and glith and animation error" — quality > breadth/speed.
Hero set to flawless bar first: MODEL03, MODEL20, MODEL05, MODEL18,
MODEL06, MODEL15, MODEL17, MODEL10. Remaining 10 via same parametric
generator; report exact quality-approved vs pending count.
Teaser screenshot paths will be written here as soon as first
in-game render exists.

## Whole-mod GeckoLib migration (user approved 15:47 IST)
"implement the dependency in whole mod, that will be a big update"
Final release target: **v4.0.0** (checkpoint jars: 4.0.0-dev).
No push/release until user approves proof per system.
Each system needs before/after screenshot proof; no half-migrated
or glitchy system ships.

Migration checklist:
- [ ] 1. Armor suits (18 designs, hero 8 quality first) — IN PROGRESS
- [ ] 2. THE WARDEN battle form (custom layer -> GeckoLib)
- [ ] 3. SOULFORGE spectral weapons (custom renderer -> GeckoLib)
- [ ] 4. WINTERFALL ice crystals (only if visibly better)
- [ ] 5. HEARTWOOD giant tree (tree only; wood-build stays blocks)
- [ ] Cast animations: PlayerAnimator OPTIONAL evaluation only,
      never required, custom fallback stays
- [x] Out: Curios, JEI, Epic Fight. Embeddium/Oculus compat only.
- [ ] v4.0.0 release: README/mods.toml/Modrinth/CurseForge declare
      GeckoLib required (client+server), proof video all systems,
      user approval, then push+release.

## Proof standard (user 15:47 IST)
"record them and send them like u used to after updates" — real
gameplay recording + full screenshots with jar, like past Omni
updates. Concept art is NEVER proof.
Suit checkpoint video must show: third-person idle/walk, assembly,
faceplate open/close, fly/hover, each delivered hero suit briefly,
passive visible where possible. Contact sheet all delivered suits
+ closeups MODEL03/MODEL20/MODEL17/MODEL05.
Whole-mod migration: before/after clips/screenshots per system
(Warden, Soulforge, ice, tree).
Drop usable jar + GeckoLib install note as soon as build+smoke
pass; finish recording after if recording is the slow stage.
Final media paths recorded here + in coordinator report.

Media:
- jar: (pending)
- contact sheet: (pending)
- proof video: (pending)
- teaser: (pending)

## Delivery correction (user 15:49 IST)
"drop everything together after test and verification then send"
— OVERRIDES jar-first/teaser-first. ONE package only after tests +
verification: jar + GeckoLib install note + screenshots/contact
sheet + proof video + test report together. No partial drop.
Verify before delivery: compile, dedicated server smoke with
GeckoLib, headless client screenshots inspected, third-person
animation check, passives logic tests, jar contents/metadata.
Unverified areas listed honestly in report.

## Ability slots decision (user 15:52 IST)
ALL 5 slots fully custom from installed features. Jet Dash removed,
no fixed Pulse/Dash. Slots1-4 any active feature, slot5 ult-capable
only (default Overdrive), passives slotless, flight/pulse are
features not free, empty slot no-op/no cost, cooldown+Power cost
travel with feature, no slot-1-no-cooldown rule, all slots open
from start. Stage1: data model + feature registry categories
(active/passive/ult) + per-suit slot assignment; a few real
assignable actives to prove slots if time without hurting quality.

## Universal flight (user spec 15:57 IST)
ALL suits fly via double jump (supersedes flight-as-feature;
thruster features upgrade only). Jets: boots + behind trap muscles
(upper back), animated thruster nozzles/flaps on every model,
flame scales with thrust. Human flight pose: pitch forward with
speed, upright hover, arms back/down stabilizers, legs together
slight bend, banking roll. Hover bob sine 0.05-0.1 + sway, flame
pulse. Sounds: low servo/hydraulic, heavy metallic footsteps,
jet loop, distance culled. Server-authoritative, Power drain, no
fall damage in flight, clean exit death/logout/suit destroyed.
Proof: side-view third person pitch/bob in video.

## Ability animation quality bar (user 15:57 IST)
Anticipation->action->follow-through->recover, eased, effect at
full extension, suit parts sync (pods open before missiles, palm
glow before pulse, shield arm before bubble), no jitter/backwards
arms, verify 3rd person front/side/back. Shared category clips:
palm blast, shoulder launch, beam brace, shield raise, grapple,
slam, scan, injector; per-feature timing/colour. Gameplay instant,
animation adds no input delay. Proof video shows ability anims.

## Power/dust/dead-suit spec (user 16:01 IST)
Right-side vertical POWER bar + stamina + redstone dust count.
Chest slot3 dust stack max64 (block=9), 1 dust=100 Power, drains
slowly (idle tiny Battle, abilities/flight more, Normal zero),
persistent per built suit. Battle physical buffs scaled
material/design (strength/speed/jump/step/knockback/mining,
capped, PvP 0.60). Empty = dead locked suit: cannot move,
emergency slow descent, faceplate opens, exit only B Normal,
reload Workshop. Low warnings amber/red + beep + sputter + HUD
text. Proof: bar draining + low power + dead suit exit.

## Shareable suits + thunder charging (user 16:05 IST)
Built suits physical/shareable: other players wear/use in Battle
(flight/passive/features, fuel drains; build/edit Workshop stays
armor-power job; non-builder reduced mastery scaling; creator
name on suit). TEMPEST Lightning/Chain on no-power suit
(worn/stand/core in hand) charges +300 Power instead of damage,
arcs + visor flicker, dead suit revives; natural lightning near
stand suit charges; Thunder Weapon hit +100; Tempest redstone
chunk passive slow charge. Charge buffer separate from dust, used
first, cap 64-dust worth; full suit strike = overload stun/
knockback sparks, no block damage; wearer no damage from charge
strike. Stage scope: charge buffer data + tempest hooks; full
sharing UI stage 2. SEQUENCING: implement after current proof
baseline (jar under capture), then rebuild + re-verify, so proof
media matches shipped jar.

## Power name: ARCHEART (user 16:07 IST)
Internal id `archeart`, display ARCHEART, command
/omni power set <player> archeart, admin Enable/Disable toggle.
Awakening cause UNCONFIRMED - do not finalize mapping without
user approval; admin/command equip for checkpoint. Implement with
thunder-charging batch after proof baseline, then rebuild +
re-verify before package.

## ARCHEART awakening: Broken Armor (user 16:13 IST)
No Main Power + worn metal armor piece breaks from real hostile
hit leaving player <=half health -> pity roll 3->50%, 10min cd,
SILENT failure, success heal/title/announcement + Workshop unlock
+ broken piece reforges into starter MODEL10 (empty slots, 16
dust). Never generic pool. Admin disable blocks new awakenings
only. Anti-farm: hostile damage only, not self/cactus/fall/
durability grind. Implement in post-proof batch (with ARCHEART
registration + thunder charging), rebuild + re-verify.

## Optimized + clean bar (user 16:14 IST)
Server: throttled/event passives, no per-tick entity scans or
allocations, sync on change only. Client: bone/cube budget,
distance-cull detail/glow, capped thruster particles, HUD no
per-frame string churn. Clean registry architecture, sweep
placeholder 'armor' id -> archeart everywhere, delete dead
renderers only after migration proof, comments why, AGENTS/docs
handoff updated. Jar audit + clean smoke log. Final report lists
concrete budgets/counts, not just "optimized" claim. Enforce in
post-proof batch + final verification.

## Proof stage results (2026-12-25, headless Xvfb 1280x720)
Media (real in-game, Dev on local dedicated server, survival):
- jar: ~/workspace/your_files/omni-4.0.0-dev.jar (1.2M, rebuilt fresh;
  18 geo x 28 bones, 36 suit textures, 13 anim clips, 0 software/bernie
  classes, mods.toml geckolib mandatory [4.4,5) BOTH)
- contact sheet: ~/workspace/your_files/omni-v400dev-contact-sheet.png
- hero sheet: ~/workspace/your_files/omni-v400dev-hero-sheet.png
- proof video: ~/workspace/your_files/omni-v400dev-proof.mp4 (86.8s 720p30)
- screenshots: /tmp/v400-shots/ (suit-<id>.png x18, backs, closeup-*.png
  centre crops, faceplate/walk/flight-hover/low/dead)
- capture: .omni-test/capture400.py + run_capture400.sh + make_sheets400.py
  (PHASE=test|shots|video|all; studio arena, body-align walk, FOV 70)

Fixes made during proof (in jar above):
1. HUD dust count clipped off screen bottom -> drawSuitPowerBar shifts
   bar up 24px (ClientSetup). Count now visible; "POWER EMPTY" text
   still clips at right edge (see defects).
2. GeckoLib AutoGlowingGeoLayer punched glow pixels out of base texture
   but emissive layer never drew -> black visor/core holes day+night.
   Replaced with direct RenderType.eyes(glowmask) layer in
   SuitArmorRenderer; base texture intact, visor/core readable in
   daylight. Night emissive still weak/inconsistent (thin bright core
   lines only) - NOT fully fixed.

Verification checklist:
- [x] package.sh rebuild + jar contents (above)
- [x] Dedicated server smoke with omni+geckolib: Done 19.8s, no omni/
      geckolib errors (Yggdrasil/SSL sandbox noise only), /omni help
      shows suit set/info/faceplate/assign/cast/reload
- [x] Client joins, all 18 suits render third-person front, no missing
      texture/invisible/inside-out; hero 8 + backs MODEL03/MODEL18/
      MODEL15/MODEL17; closeups MODEL03/MODEL20/MODEL17/MODEL05 (crops)
- [x] Assembly on B (video 0-5s), idle, walk (suit follows leg/arm swing)
- [x] Faceplate open reveals player face, close works (direction correct)
- [x] Assign pulse_blast/micro_missiles/shield_bubble/overdrive;
      cast 1/2/3 server CAST ok, effect particles visible
- [ ] Cast POSE animation: arms never raise in pulse/missiles/shield
      frames (10fps strips checked) - pose not visible in 3rd person
- [x] Flight double-jump in survival: ascend, hover + boot flames,
      fly forward, descend/land (video 27-44s, flight-hover.png)
- [ ] Side-profile hover/pitch: not captured (solo front/back cam only);
      back view MODEL18 wings/thrusters shown instead
- [x] Power bar + dust count HUD; LOW POWER at 1 dust; reload 0 =
      POWER EMPTY dead suit; B exit to Normal + folding
- [ ] Dead-suit slow walk: inconclusive (player drifted toward camera
      before reload 0, likely stuck W from earlier segment)
- [ ] Sounds: not verified (headless SoundSystem error, no audio device)
- [ ] Multiplayer other-player suit view, passives in combat, sneak/
      swim poses, held-item clipping: not verified this stage

Visual defects seen (honest):
- Player skin/clothes show through suit gaps: pale jacket slabs at torso
  sides on many suits, purple pants stripe at crotch, brown arms at
  waist gaps. MODEL18 back of head is bare hair (helmet back open).
- Night glow weak (above). MODEL06 mono-teal, MODEL07 core washed pale,
  MODEL01 visor dim - readable but flat vs hero suits.
- "POWER EMPTY" HUD text clips right screen edge; dust count sits at
  very bottom edge (readable).
- Feature Power costs tiny vs 6400 pool (pulse 6) - bar barely moves
  on casts; low/dead only via reload commands in proof.

## Fix + feature batch (2026-12-25, after proof baseline)
Defect checklist - FIXED IN CODE, visual re-proof pending
next-stage recapture at same angles (capture400.py unchanged,
suit commands unchanged):
- [x] 1 Skin through gaps: vanilla player model hidden while
  suited+Battle (head/hat only when faceplate open; first-
  person hand restores in Post), CastLayer never redraws skin
  over plates, generator undersuit core + hip block + wider
  waist/pelvis, helmet back panel moved proud of hat volume
  + crown covers hat top + back spine stripe on ALL 18.
  Validator: 0 coplanar, cubes 101-131, 28 bones.
- [x] 2 Cast pose invisible: ROOT CAUSE was applying pose in
  RenderPlayerEvent.Pre - vanilla setupAnim runs after Pre and
  overwrote every rotation (flight pitch was broken the same
  way). Pose now applied in CastLayer (first layer, after
  setupAnim) driving suit/armor/held-item; palm -1.52 forward,
  shoulder crouch+brace, shield arm -1.15 across body, eased
  anticipation/action/hold/recover. Pure maths in
  SuitPoseMath, pinned by headless tests (envelope/targets/
  clamp). In-game visibility = recapture to confirm.
- [x] 3 Night glow weak: RenderType.eyes (EQUAL depth +
  view-offset) failed on coplanar geometry; switched to
  entityTranslucentEmissive (fullbright, LEQUAL) + generator
  glowmask saturation boost (base texture unchanged, no
  daylight blowout). Distance culled >72 blocks.
- [x] 4 Flat colours: MODEL06 deep teal + amber accent contrast,
  MODEL07 glow saturated gold #ffc21a, MODEL01 glow #d24aff +
  brighter accent. Regenerated, validator clean.
- [x] 5 HUD clipping: warn pill right-aligned clamped to
  screenW-4, count row reserved inside screenH, charge shown
  as lighter segment + lightning count. Fits GUI scale 2/3
  by construction (scaled coords); recapture to confirm.
- [x] 6 Costs retuned vs 6400 pool: pulse 20, blink 40,
  missiles 80, shield 30+12/s drain, overdrive 400, flight
  hover ~10/s fast ~25/s, idle 0.5/s Battle. Starter 1600 =
  minutes of fly+fight; full 6400 = long session.

Features landed same batch:
- [x] ARCHEART registered (id archeart, 9th power, command
  /omni power set <player> archeart, admin Enable/Disable row
  9, icons archeart.png + archeart_0..4, HUD/K show assigned
  feature names + Power costs, R casts assigned slot feature
  in Battle, empty slot silent no-op, no stamina/mastery gate).
  Placeholder "armor" id swept (never existed in saves).
- [x] Broken Armor awakening: metal piece breaks on hostile
  hit (mob/player/explosion; not cactus/fall/self/own pet)
  leaving <=half HP -> pity 3->50%, 10-min cooldown, SILENT
  failure, success heal/title/announcement + starter
  MODEL10 (empty slots, 16 dust) + Workshop unlock flag.
  Never generic pool. Admin-disabled blocks. Snapshot in
  LivingHurtEvent vs LivingDamageEvent (armor absorption
  order). Pure eligibility tested.
- [x] Thunder charging: charge buffer separate from dust,
  cap 6400, spent first, NBT, HUD lighter segment. TEMPEST
  Lightning/Chain/ult + vanilla bolt damage (incl natural
  lightning on worn suit) +300 instead of damage, Thunder
  Weapon +100, redstone-chunk +10/s, dead suit revives,
  full+full strike = overload stun/knockback/sparks (no
  block damage), arcs + visor flicker packet (protocol 17),
  10-tick strike dedupe. Stage-2 TODO honest: armor-stand
  suit + core-in-hand (no such entity/item yet).
- [x] Sharing fields: creator name + builder UUID in NBT,
  non-builder flat 0.70x feature scaling vs builder
  0.85+0.003*mastery. Physical suit item/trade UI stage 2.
- [x] Optimization: passives event/1s-staggered (magnet 2/s
  cap 12, MODEL04 1/s r8), no per-tick scans, sync on change
  + 1/s power bar, glow cull 72, thruster particles hard max
  4/frame/player + 48-block skip, HUD cached strings, texture
  cache, no per-frame armor array alloc. Budgets in
  ARMOR_CODE_NOTE batch section.
- [ ] Recapture proof (next stage): cast poses 3rd person,
  skin-gap angles, night glow, HUD scale 2+3, dead->thunder
  revive, overload. NOT done in this batch by instruction.
- [ ] Workshop screen, armor-stand suit, physical sharing,
  faceplate gesture/visor HUD: still later stages.

## 3D depth direction (user 16:34 IST)
"make 3d suits yk not a flat skin" — layered geometry all 18,
hero 8 first: stepped chest plates, layered pauldrons, gauntlets,
thigh/shin shells, boot+back thruster housings, helmet shell/
recessed visor/jaw, belt/pelvis armor, extras as geometry.
Side profile must show depth. Budget <=170 cubes hero / <=140
others, no z-fight/clipping in walk/cast/flight. Verify front+
side+back closeups hero before delivery; cube counts in report.

## Time limit removed (user 16:35 IST)
"use as much as u want im going out today" — complete quality:
all 18 real 3D geometry, all defects fixed + re-verified same
angles, cast poses, flight side profile, HUD, glow, costs,
passives, optimization/clean audit. After suit checkpoint passes
verification: whole-mod GeckoLib migration (Warden, Soulforge,
ice, tree) before/after proof per system if feasible, no
half-migrated shipping. Final = everything together after test/
verification incl honest unverified (sounds/multiplayer).
NO GitHub/Modrinth push/release without user proof approval.
Update this file at each milestone.

## Deadline 19:30 IST today (user 16:35 IST)
Complete verified SUIT checkpoint package by 19:30. Priority:
18x 3D suits, defects fixed, cast/flight/HUD/glow/costs, jar +
server smoke + screenshots + video + report together.
Whole-mod migration only if zero deadline/quality risk, else next
session (state clearly). Milestones: fixes+3D geometry first,
rebuild+re-screenshot, final video/package last-hour buffer.
Blocker/scope cut reported early here, never fake verification.
- 16:35 fix+3D+ARCHEART batch running (target done ~18:00)
- pending: rebuild/tests/smoke, recapture, package by 19:30

### Milestone (2026-12-25 ~17:00 IST): fixes + 3D geometry done
- All defect fixes + ARCHEART + Broken Armor + thunder/sharing +
  optimization in code (checklist above, visual re-proof pending
  coordinator recapture same angles).
- 3D layered geometry ALL 18 suits: cubes 141-174/suit (viper174,
  stratos170, MODEL06/siege167, spectre165, scrapjack164, omega161,
  MODEL07/centurion157, MODEL09/MODEL03/paladin153, ranger149,
  MODEL13/MODEL02/heartcore148, bulwark147, prototype141), 28 bones,
  validator clean 0 coplanar. Previews /tmp/omni_suits_hero_*3.png +
  all_side3/all_front3 inspected: side profile stepped depth reads.
- Next: rebuild jar + tests + server smoke (milestone 2), then
  coordinator recapture (3), final package buffer (4). Whole-mod
  GeckoLib migration (Warden/Soulforge/ice/tree) NOT in this batch -
  left for next session, zero deadline risk taken. No push/release.

## Concept-match feedback (user 16:38 IST) - FIX PRIORITY
"not matching... exactly same side details and ready body stance
and movement". Current: too thin/flat, arms straight down, legs
together, boxy visor, pale torso sides.
- Proportions: wide pauldrons, broad chest->waist taper, thick
  legs/boots, head recessed heavy suits; slim only MODEL09/MODEL05/
  MODEL01/MODEL19. Parts scale beyond player body.
- Ready stance idle: feet apart, knees bent, chest forward, arms
  10-15deg out, elbows bent, fists ready, breathing sway. Walk
  heavy sway+swing. Flight pitched. No stiff pose.
- Per-suit geometry details: MODEL06 4-barrel pods, MODEL11 round
  core, MODEL04 shield+crown, MODEL01 cape, MODEL15 round core+
  skirt, MODEL17 cannon+giant fists, MODEL03 square core+cape,
  MODEL20 huge pauldrons, MODEL05 spikes/claws, MODEL07 sun spikes,
  MODEL18 big wings, MODEL08 red plume+shield, MODEL10
  pouches/wires/wrench, MODEL19 hood+quiver, MODEL09 tattered,
  MODEL12 chainmail+round core, MODEL13 grapple claw, MODEL02
  spine column+backpack.
- Honest limit: AI lighting/reflections/tiny wires not pixel
  exact; silhouette/details/stance/movement must match.
- Cut thunder/sharing/audit depth before stance/silhouette.
Per-suit match checklist to fill at recapture.

### Milestone (2026-12-25 ~16:45 IST): concept match + ready stance
User vs concept lineups: "exactly same side details, ready body
stance and movement" / "keep the suit concept, not pixel details".
Done: bold readable identity at 4-6 blocks, not pixel texture.
- Proportions: BUILDS scaled beyond player body (pauldron span
  ~2.6-2.9x head, broad chest, thick limbs, head recessed heavy+).
  Slim ONLY MODEL09/MODEL05/MODEL01/MODEL19; MODEL13->classic,
  MODEL03/MODEL07/MODEL18/MODEL11/MODEL15->heavy, MODEL20/MODEL17/
  MODEL06 biggest.
- Ready stance (SuitPoseClient, eased by flyBlend): feet apart
  leg rotZ +-5.4deg, idle stagger, chest fwd, arms out 13deg +
  fists fwd, breathing sway; walk = body roll sway + amplified
  arm swing; cast/flight override on top; off crouch/swim/ride.
  Constants pure in SuitPoseMath, test-pinned (608 PASS).
- Per-suit concept checklist (geometry, preview-verified front):
  MODEL10 wrench hip+rust patches+wires+pouches [x]
  MODEL19 hood+big quiver/bedroll+chest strap+camo [x]
  MODEL09 slim+red slit+tattered back skirt [x]
  MODEL12 chainmail mesh+round blue core [x]
  MODEL13 orange chest/thigh panels+grapple claw [x]
  MODEL02 spine light column+big backpack+tool boxes [x]
  MODEL03 blue square core+cape plates [x]
  MODEL20 huge pauldrons+slit visor+gold chest [x]
  MODEL05 spikes+blades+claws+red circuit strips [x]
  MODEL07 gold sun spikes+halo disc+bright core [x]
  MODEL18 big layered white-gold wings x4 plates/side [x]
  MODEL08 red plume (tall/wide)+front shield [x]
  MODEL06 big square pods 2x2 dark barrel holes+rims [x]
  MODEL11 big ROUND stepped core+glow column [x]
  MODEL04 front shield emblem+crown+chest cross [x]
  MODEL01 cloak side plates+purple lines+cape [x]
  MODEL15 big round white core+gold ring/waist+cape/skirt [x]
  MODEL17 giant cannon+fists+orange eyes [x]
- Cubes 145-178/suit (viper178 aegis175 stratos172 spectre169
  scrapjack168 siege167 omega166 centurion162 paladin159
  helios158 ghost156 vanguard153 lancer152 rigger152
  heartcore152 ranger151 bulwark149 prototype145), 28 bones,
  validator clean 0 coplanar. Previews /tmp/omni_suits_*3.png
  (geometry only - stance is Java, shows in recapture).
- Verify: package.sh green, jar 1,266,987B 18 geo 0 bernie,
  tests 608 PASS exit0, dedicated server Done(23.075s) with
  GeckoLib (only sandbox Yggdrasil key error), /omni help ok.
- Skin-hide fix already in code (pale torso sides root cause).
- Next: coordinator recapture (stance/cast/flight side/night
  glow/HUD). Whole-mod migration NOT this batch. No push/release.

## Recapture + final verification (2026-12-25 ~16:46-17:25 IST)
Infra: .omni-test/capture401.py + run_capture401.sh +
make_sheets401.py (capture400 kept). Jar installed client+server
md5-verified each rebuild; final jar md5
320abc8226ec5bb141abbb716066a6c3 (your_files = client = server),
GeckoLib 4.8.6 both. Server Done ~18-23s each boot, Dev joined,
survival, Xvfb 1280x720, GUI scale 2 (+ scale-3 HUD shot).
Media (real in-game):
- ~/workspace/your_files/omni-4.0.0-dev.jar (1.3M)
- ~/workspace/your_files/omni-v400dev-contact-sheet.png (all 18 front)
- ~/workspace/your_files/omni-v400dev-hero-sheet.png (hero 8 front)
- ~/workspace/your_files/omni-v400dev-hero-side-sheet.png (NEW, hero 8 side)
- ~/workspace/your_files/omni-v400dev-proof.mp4 (92.3s, 1280x720, 30fps;
  raw 110.8s sped 1.2x: assembly, ready idle, walk, faceplate,
  pulse/R/missiles/shield front+side, flight side hover+forward,
  MODEL18 front/back, MODEL15, MODEL17 walk, night MODEL15, low/empty, B exit)
- /tmp/v401-shots/ (99 png: suit-* x18, side-* x8, back-* x8,
  hero-back-sheet, night-MODEL03/MODEL15/MODEL05, hud-low-power,
  hud-power-empty, hud-scale3-power-empty, k-screen,
  archeart-r-cast, faceplate open/closed, walk, cast-*-peak +
  strip-cast-* frame strips, flight-hover-1/2, flight-forward-side)

Defect verdicts (inspected every key image):
- [x] Skin through gaps FIXED: no pale jacket/purple pants/brown
  arms on any of 18 front, hero side/back. MODEL18 back head
  covered (helmet+spine stripe, wings layered). Concept identity
  readable per suit (MODEL06 pods, MODEL08 plume+shield, MODEL04
  shield, MODEL15 round core, MODEL17 cannon+giant fists, MODEL05
  red/black slim, MODEL10 brown pouches...).
- [x] Ready stance VISIBLE: arms out ~13deg elbows bent fists
  fwd, chest fwd, slight stagger/feet apart (modest on slim
  MODEL09/MODEL05/MODEL19). Side = 3/4 profile (body-yaw clamp vs
  head tp; head faces cam, torso/legs profile) - honest limit.
- [x] Cast poses FIXED+VISIBLE front+side (strips/peak frames):
  pulse arm raised palm fwd, missiles both-arm shoulder brace
  crouch, shield arm across body + bubble particles. Peak
  ~0.4s into 14-18t clip, recover by ~0.8s.
- [x] Flight side: double-jump, hover upright + boot flames
  (back flame small), forward strafe-east profile pitched
  ~45deg with trailing flames, descend/land. Hover bob in
  video (2 stills); head still faces cam in profile shots.
- [x] Night glow FIXED (2026-12-25 ~17:35 IST, jar md5
  d5fe0b7ca729b99c9bdcfd2ac1f6435e, was 320abc82...):
  visor/core/trim full texture brightness at night
  (MODEL15 core 255,255,255; MODEL03 53,200,255; MODEL05
  235,31,46 = exact glowmask values), daylight bright not
  blown, no holes. Root cause chain: (1) glow pass
  packedLight literal 15728640 = FULL_SKY (block 0), dark
  lightmap column at night - the dim grey. GeckoLib
  renderToBuffer DOES re-fetch texture via
  getTextureLocation and honour packedLight (bytecode
  verified), so texture switch/layers were never the bug.
  (2) FULL_BRIGHT/entityTranslucentEmissive still cap
  front faces ~51% (white core 131/255) via entity-shader
  minecraft_mix_light diffuse. Fix: SuitLayer FULL_BRIGHT
  + SuitArmorRenderer.getRenderType returns GlowType
  (eyes shader - no lightmap/diffuse - with LEQUAL depth
  instead of vanilla eyes EQUAL, translucent blend, no
  depth write/cull, cached per texture) during glowPass.
  Night shots + all-18/hero/side/back sheets recaptured
  on this jar; proof video night segment predates fix
  (dimmer than jar).
- [x] HUD FIXED (incl. new bug found+fixed this session: dust
  count row overlapped stamina "100/100" text -> dust icon+count
  moved to dark pill left of power bar, bar bottoms aligned;
  ClientSetup.drawSuitPowerBar). Power bar+dust count visible,
  LOW POWER (reload 1), POWER EMPTY full text inside screen
  (reload 0) at GUI scale 2 AND 3, dead suit walk 0.70 blocks
  in 2s W (pos 2000.5->2001.20), B exit to Normal verified.
- [x] Faceplate open (player face) / close, assembly on B,
  walk sway - stills + video.
- [x] ARCHEART: /omni power set Dev archeart -> "Main Power is
  now ARCHEART", info M0, K screen shows ARCHEART + assigned
  feature names/costs (Pulse 20, Missiles 80, Overdrive 400,
  Empty Slot), R cast segment in video (still missed peak).
- Flat colours: MODEL06 deep teal+amber, MODEL07 gold, MODEL01
  purple readable on contact sheet (daylight).
- Costs: bar drains visibly over video (48->44 dust through
  casts+flight); low/dead via reload commands.

Honest gaps: proof-video night segment predates glow fix;
sounds not verified (headless,
no audio device); multiplayer other-player suit view not tested;
thunder-charge visual (arcs/flicker) not captured; Workshop
stage 2 not built (assign/cast via commands); whole-mod GeckoLib
migration (Warden/Soulforge/ice/tree) not in this batch; side
profile is 3/4 not pure 90deg; proof video 1.2x speed.
No push/release. Client/server/Xvfb killed after capture,
guiScale restored to 2; runner deletes Dev playerdata on boot
(nothing to restore).

### PAUSED 2026-12-25 17:57 IST - reference approval gate
User rejected checkpoint visuals ("shy/pouting", weak jet fire),
then ordered: show reference images first, approval before rebuild.
NO model/texture/code/jar changes made. Research only:
docs/reference-research/reference-board-concepts.png (Board A,
user concept lineups), reference-board-internet.png (Board B,
22 numbered Pinterest/internet candidates), REFERENCE_BOARD.md
(grouped archetypes, source links, per-suit target + flame
mapping, approval questions), DESIGN_LANGUAGE.md (stance/plate/
helmet/flame rules). Waiting user approval by board/number.

### REMAKE APPROVED 2026-12-25 18:19 IST - dev2 build started (~5%)
User: "Approved all and finish them all in new update."
Scope: remake all 18 suits (Board A identity + Board B construction),
confident A-stance/no pout, constant big 2-variant jet flames
(blue MODEL09/MODEL12/MODEL03/MODEL18/MODEL06/MODEL11/MODEL04/
MODEL01/MODEL15; orange MODEL10/MODEL19/MODEL13/MODEL02/MODEL20/
MODEL05/MODEL07/MODEL08/MODEL17), PURE Shift afterburner toward aim
(descend=aim down+Shift, land=double-jump). Version 4.0.0-dev2,
protocol bump if sync changes. No push/release without proof approval.
Workstreams: A models/textures generator, B flight/flames/shift Java,
C stance/pose. Then integrate, tests, server smoke, headless proof.

### REMAKE workstreams done 2026-12-25 ~18:55 IST (~55%)
A models: all 18 remade, 141-177 cubes, 28 bones, validator OK,
preview your_files/archeart-dev2-model-preview.png inspected:
angry high visors, distinct archetypes, designed backs.
B flight: constant layered flames 4 nozzles, blue/orange sets exact,
pure Shift afterburner 32b/s cap drain 55/s, protocol 18, HUD hint.
C stance: arms 21.2deg out, legs 7.7deg, chest arch -4.3deg (old
+0.07 was a hunch), chin up, walk/flight/cast/dead-sag poses.
Tests 629 PASS. Next: package dev2 jar, audit, server smoke,
headless capture proof, defect fix/recapture, package together.

### CONTROL CORRECTION 2026-12-25 18:29 IST (supersedes pure Shift)
Boost = SPRINT/run key binding (Ctrl default) hold while flying =
afterburner toward aim. SNEAK (Shift) while flying = jet descend
+ gentle land, flames flare/brake. Jump ascend, double-jump toggle.
HUD/help read actual bindings, no hardcoded Ctrl/Shift labels.
Also dev2 proof defect found: body y/z + head z rotations accumulated
per frame (vanilla setupAnim does not reset them) twisting stance;
fixed by resetting to neutral in SuitPoseClient.applyPose.

### Cleanup + ETA 2026-12-25 18:32 IST (~60%)
Baseline project 367 files/28M (docs 23M incl README GIFs +
reference boards 9.3M preserved, src 3.5M). Cleanup audit running:
delete only clearly generated/duplicate/unreferenced, jar audit
(no test/reference files, 0 GeckoLib classes, duplicates).
Remaining: control correction (sprint boost/sneak descend) ->
rebuild dev2 -> tests -> server smoke -> capture all-18/hero/
flames/boost/descend/video -> inspect/fix/recapture -> sheets/
package/report. Estimate 45-75 min from 18:32; slow stage =
headless capture + defect recapture. Flag here if slipping.

### DEADLINE 20:00 IST 2026-12-25 (user 18:36)
Complete verified package by 20:00. Capture done by ~19:30,
packaging/report 19:30-20:00. Cut optional polish, never
verification. Control correction done (sprint boost packet,
sneak descend/land, 631 tests), pose accumulation fix in,
dev2 jar rebuilt md5 4b5b18484ad0948b74e0b4ab2c1d9077,
fresh server+client boot capture test running.

### dev2 PACKAGE COMPLETE 2026-12-25 ~19:17 IST (before 20:00)
Jar your_files/omni-4.0.0-dev2.jar md5 afbad602bcc35e3282fe5e75d748170b
1.2M 344 entries, 18 geo/36 suit textures, 0 GeckoLib bundled,
GeckoLib 4.8.6 required [4.4,5) client+server, protocol 18.
Tests 631 PASS. Dedicated server smoke Done 20.894s with GeckoLib.
Capture inspected: all-18 front (angry visors, distinct, stance),
hero side/back, blue/orange hover flames constant, sprint boost
(orange x2000->2054 east), sneak descend/land, casts, faceplate,
night, low/empty, B exit. Defects fixed in proof loop: pose
rotation accumulation twist, camera-state backs-not-fronts,
flame white-out tuned down twice.
Media: omni-v400dev2-contact/hero/hero-side/hero-back/flames/
before-after sheets + omni-v400dev2-proof.mp4 106s 720p30 1.5x.
Cleanup: 367 files/28M -> 348/26M, deleted 20 files ~1.75MB
(generated jars/caches/logs, superseded screenshots, raw search
JSONs, unused parchment); audit docs/CLEANUP_AUDIT.md; uncertain
kept+listed there. No push/release - user proof approval first.
Honest gaps: sounds unverified headless, multiplayer other-player
view untested, boost plume toward back-camera can blob white in
stills, MODEL17 cannon reads detached in front view, Workshop/
armor-stand/visor HUD stage 2, whole-mod migration not started.

### dev3 FLAME FIX 2026-12-25 ~19:17-19:40 IST (parent proof rejection)
dev2 flames rejected: hover = smoke puffs, boost = white blobs,
HUD hint clipped right. Root cause: additive soft GLOW sprite
particles (overlaps add to white). Fix: particle cone DELETED;
new client/SuitFlames renders constant geometry cones every
frame (AFTER_ENTITIES, own BufferBuilder - shared Tesselator
crashes "Already building"; endOrDiscardIfEmpty null handled):
4 nozzles (2 boots + 2 trap) x nested outer+core 8-sided tapered
cones, normal alpha blending (no additive white-out), depth
test on (occluded behind torso), saturated blue/cyan vs
orange/yellow per SuitDesign.blueFlames, hover boot 1.45/trap
1.20 blocks, sprint boost 2.85/2.45, flicker length breathing,
128 quads/flyer, culled >64 blocks, first-person self skipped.
HUD hint: two short lines ("<Sprint> boost" / "<Sneak>
descend/land"), right edge pinned screenW-6, left clamp >=4,
actual bindings; verified GUI scale 3 in capture (scale 2 by
same clamp maths, options restored to 2 after). MODEL17 cannon
lowered+inward (cx ac+2.55, y28.75) + front strut/piston/
outer brace into tower pauldron; front shot reads attached.
Version bumped 4.0.0-dev3 (README+gradle.properties), protocol
18 unchanged, GeckoLib 4.8.6 required not bundled.
Verify: package.sh green, jar md5 56b02f0be8ecc0989a9727fd5e088c4d
345 entries 18 geo 0 bernie/geckolib, 631 tests PASS, dedicated
server Done 19.502s with dev3+GeckoLib, headless capture exit 0
(blue boost x2000.5->2057.8), sheets/video inspected:
your_files/omni-v400dev3-flames-sheet.png,
omni-v400dev3-model17-front.png, omni-v400dev3-flight-proof.mp4
(30s flight segment). Cleanup numbers unchanged (348 files/26M,
docs/CLEANUP_AUDIT.md). No push/release.
Gaps: boost trap cones read as coloured discs from directly
behind (axis toward camera, solo capture); sounds/multiplayer
other-player view still unverified; Workshop stage 2 not built.

### dev4 CORRECTIONS STARTED 2026-12-25 21:21 IST
User playtest: invisible before suit-up finishes; suits not
remastered enough (19 uploaded references, mapping in
ARMOR_POWER_PLAN.md Dev3 playtest corrections); back/trap jets
illogical - remove flames AND housings, boot jets only bigger.
Workstreams: A model/texture remaster generator, B invisible
assembly timing + boot-only flames. Then integrate dev4, tests,
server smoke, assembly frame strip + all-18/hero/flames capture,
proof video, package together. No push/release.

### dev4 PACKAGE COMPLETE 2026-12-25 ~22:00 IST
Jar your_files/omni-4.0.0-dev4.jar md5
0fa3f40d37191f80df0711f695119c21 1.2M 348 entries, 18 geo,
36 suit textures, 0 GeckoLib/bernie classes, 0 reference/
test files, mods.toml 4.0.0-dev4 + GeckoLib [4.4,5) BOTH
sides mandatory, tested 4.8.6, NOT bundled (install
separately client+server). Tests 639 PASS (reproduced
twice). Dedicated server smoke Done 21.597s dev4+GeckoLib
4.8.6 (fresh boot, player joined, full capture on it).
Models: 18 remastered, back/trap jet housings deleted,
boot jets only. Flames boot-only bigger cones blue/orange.
PROOF DEFECT FOUND+FIXED in capture: assembly still had
invisible torso/arms (head+boots only ~0.65-1.1s) + full-
suit flash at B. Cause: skin-hide age from SERVER tick vs
client clip start (clock skew under load ~20t) + assembled
self-fallback draw + 5t controller blend from idle. Fix
(minimal, 3 files): SuitClientState stamps assembly start
on CLIENT clock when a new worn sync lands (repeat syncs
never restamp), no-view fails skin-visible; SuitLayer no
longer draws assembled fallback before sync; SuitAnimations
transition length 0 while assembling. Rebuilt, retested
639, recaptured: player visible EVERY frame assembly+
folding. HUD hint "clip" was sheet-crop only, not code:
hint fits in-game at GUI scale 2 (Left Control boost /
Left Shift descend/land, right-pinned); flames sheet crop
widened, recaptured+inspected, no jar change for that.
Media (all inspected): omni-v400dev4-assembly-strip.png
(front, before/B/+0.3/0.6/1.0/1.4/2.0/2.8 assembly +
folding + faceplate open/closed), -contact-sheet.png
(all 18 front), -hero-side-sheet.png, -hero-back-sheet.png
(no back housings/flames), -flames-sheet.png (blue/orange
hover side+back, sprint boost back, boot cones only, hint
fits), -proof.mp4 77.8s 1280x720 30fps (assembly, idle/
walk, faceplate, pulse/missiles/shield casts, flight
hover/forward/sprint boost/sneak descend-land, folding).
Capture: .omni-test/capture404.py + run_capture404.sh +
make_sheets404.py (CAM0 env = client's starting camera;
desync run discarded+recaptured). Cleanup: project
348 files/26M (dev3) -> 353/26M (A/B additions incl.
SuitAssemblyVisibility; no duplicates/junk added by
integration, capture scripts live in .omni-test).
Dependency-first: GeckoLib is the runtime model/animation
dependency; gameplay/HUD/network/flame cones stay custom;
PlayerAnimator+bendy-lib = next-stage pose integration
with proof before deleting CastLayer/CastPose/SuitPose;
no AzureLib/Epic Fight. No push/release.
Honest gaps: sounds unverified headless, multiplayer
other-player suit view untested, MODEL18 tiny red pod tips
read slightly detached in side/back, boost cones read as
solid skirt from directly behind (coloured, not white),
Workshop/armor-stand/visor HUD stage 2, whole-mod
GeckoLib migration not started, user playtest pending.

### dev5 STRAIGHT IDLE ARMS 2026-12-25 ~22:05-22:25 IST
Owner corrected misread: TARGET = faceplate-open MODEL03 arms
STRAIGHT down at sides; REJECTED = dev4 diagonal idle (21.2deg
abduction + 15.5deg fist-forward). Diagonal only cast/flight/
walk swing. Cause of open-vs-closed angle difference: vanilla
setupAnim phase-varying idle arm sway under additive stance
offset + transition frames; faceplate never entered pose code.
Fix: STANCE_ARM_OUT_Z 0.37->0.07 rad (4deg, approved 0-5),
READY_X -0.27->-0.04, ASYM 0.035->0.01; SuitPoseClient idle
arms now ABSOLUTE lock (lerp to target by stance/idle weight),
not additive, so open/closed/after-assembly/after-cast/after-
landing/walk-stop idle is identical straight. Geometry/assets
unchanged from dev4 (brief diagonal forearm-bone experiment
fully reverted before packaging; generator validation OK,
28 bones/suit). Version 4.0.0-dev5, protocol 18.
Verify: 639 tests PASS (stance checks re-pinned straight),
dedicated server smoke Done 18.941s dev5+GeckoLib 4.8.6,
headless capture all checks true (assembly/folding/boost/
casts), sheets inspected: MODEL03-straight-arms (open+closed
+front+side arms vertical matching target), contact all-18
straight idle, hero side/back, assembly strip visible every
frame, flames boot-only blue/orange unchanged, proof video
77.8s. Jar md5 6e51211bfcc6aee18b3431cb8b80521d, 348 entries,
18 geo, 0 GeckoLib bundled. No push/release.
Gaps: sounds unverified, multiplayer view untested, Workshop
stage 2 not built, user playtest pending.

### dev6 STRUCTURE + FLIGHT POSE + BOOT FLAMES 2026-12-25/26 IST
Integration gate over structure rebuild + flight/flame Java +
FLIGHT_MOVEMENT.md spec. Structure (tools/make_suits.py, all 18
regenerated, validation OK 0 coplanar): tapered torso ribs
0.84x / waist 0.66x / pelvis 0.80x chest, visible neck column
3.1 wide, pauldron shell top y23.6 (below chin 25.5), limbs
narrowed ~0.4-0.8u per build (classic arm 4.3->3.8, forearm
top 4.15->3.45, fist 4.0->3.4, thigh 4.28->3.9; slim leg
4.2->3.9, giant leg 6.5->6.0) with vanilla-coverage floors,
longer thigh/shin plates, short boot sole + under-sole glow
nozzle. Horns single-piece embedded (two-segment stacks read
as floating dashes under Gecko cube rotation in-game, unlike
offline preview); crystal glow tips deeply embedded (t=0.28ln).
Flight: whole-body root transform about pelvis (yaw-frame
corrected), local joints only, states takeoff/hover/
transition/cruise/bank/afterburner/brake/descend/land, root
pitch hover ~0deg cruise 62-74 afterburner 74-82 brake flare,
bank to ~38/48deg, head counter-pitch. Controls unchanged
(double-jump toggle, Sprint hold afterburner to aim, Sneak
descend/land, sneak+jump hover cancel, brake wins).
KEY BUG: arm/leg zRot sign was reversed (right outward is
POSITIVE, left NEGATIVE, vanilla) - legs/arms rotated inward,
feet together, flame cones outside boots on slim suits.
Flipped flight/stance/dead/cast signs + clamps.
Boot sole contract exact per build: sole centre
(+-lc, 0.3, -0.95)u geo, lc slim2.65 classic2.90 heavy3.20
bulwark3.50 giant3.90, nozzle throat flush at same x/z;
Java anchor BOOT_SOLE_Z +0.95/16 entity-local, per-design
scale applied in bootSoleLocal. Flames sole-centred, axis =
sole normal, gimbal cap 7deg blend 0.25 (near-parallel jets,
no boost skirt); lengths hover1.7 cruise2.3 burn3.0 brake2.5
descend1.9 blocks, radii hover/cruise0.17 burn0.16 brake0.20
descend0.18. Boot jets only, no back/trap/palm flames.
Verify: 657 tests PASS, dedicated server smoke Done 21.135s
(full capture) + 24.412s (final jar) with GeckoLib 4.8.6,
headless capture all checks true (assembly/folding visible
every frame, blue+orange boost moved, casts), sheets + proof
video inspected frame by frame; defects found in proof
(inward legs, boost skirt, floating MODEL17 shards, 3/4 side)
fixed and recaptured same angles. True side profile in
cruise/boost-side flight frames (idle side is 3/4: vanilla
body yaw follows head, tp sets body yaw - camera limit).
Jar omni-4.0.0-dev6.jar md5 e414f434843058a1015f42e1d27058ea
1,246,371 bytes, 349 entries, 18 geo + 18 glowmask, 0
GeckoLib/test/reference/python bundled, mods.toml dev6 +
GeckoLib mandatory [4.4,5) BOTH. Proof: omni-v400dev6-*.png
sheets (contact/proportion/hero side+back/flames/boot
closeups/gap/assembly/flight side+front/straight arms) +
omni-v400dev6-proof.mp4 85.8s 1280x720 ~30fps h264 valid.
Capture: .omni-test/capture406.py + capture406fix*.py +
make_sheets406.py. Project 353 files/26M, no pycache/dupes.
No push/release.
Gaps: sounds unverified headless, multiplayer other-player
suit view untested, idle side proof 3/4 not true profile
(flight side is true profile), proportions still
Minecraft-chunky on MODEL20/MODEL17 by design, Workshop/
armor-stand/visor HUD stage 2, whole-mod GeckoLib migration
not started, user playtest pending.

### dev7 FULL WHOLE-BODY REMAKE + BULK 2026-12-26 IST
Integration gate over Workstream A (all-18 whole-body remake,
validator clean, preview archeart-dev7-model-preview.png:
angry shallow-wedge visors, bigger helmets/bodies) +
Workstream B Java (geometry bulk slim+8/classic+10/heavy+12,
Java height +1.8-3.4%, sole lc slim2.85 classic3.15 heavy3.55
bulwark3.90 giant4.35, renderLiftY, flameScale). No Sketchfab
NoAI/downloaded/Marvel assets; all original generator geometry.
Verify: package.sh jar omni-4.0.0-dev7.jar md5
99769107a64bca1f18d681c1d56b3af5, 1,327,380 bytes, 350
entries, 18 geo + 18 glowmask, 0 GeckoLib/test/reference/
python bundled, mods.toml dev7 + GeckoLib mandatory [4.4,5)
BOTH. 662 tests PASS rerun on final packaged classes.
Dedicated server smoke final jar + GeckoLib 4.8.6 Done
21.786s (earlier dev7 runs 20.589/20.198/19.466s), no omni
errors (SSL/RCON sandbox noise only). Headless real-client
capture all checks true (assembly/folding visible every
frame, blue+orange boost moved, pulse/missiles/shield casts);
sheets inspected full size: helmet front/side hero 8 (angry
visors, NO crying read on all-18 contact; MODEL10 single
amber eye is design), proportion front/side, hero side/back
(no back jets), boot closeups blue/orange hover/side/back/
cruise/boost/brake (cones sole-centred), flight strips
side+front, gap closeups slim+heavy hover/cruise (no body
gaps), assembly strip, straight idle arms faceplate
open/closed identical, proof video 85.9s 1280x720 30fps h264.
Defects found in proof + fixed in generator, regenerated
(validator OK, 0 coplanar), repackaged, recaptured same
angles: MODEL18 wing tip caps read as floating red squares
+ hairline in side/back -> deleted; MODEL13/MODEL18 forearm
fins offset from forearm -> embedded in outer wall. Capture
fixes: blue brake front + blue/orange side-hover recaptured
airborne (side_fast tp had grounded the player).
Capture: .omni-test/capture407.py + capture407fix.py +
run_capture407*.sh + make_sheets407.py (scripts in .omni-test,
not project). Proof: omni-v400dev7-*.png sheets (contact/
helmet front+side/proportion/hero side+back/flames/boot
closeups/gap/assembly/flight side+front/straight arms) +
omni-v400dev7-proof.mp4. Project 353 files/27M, no
pycache/dupes. No push/release.
Gaps: sounds unverified headless, multiplayer other-player
suit view untested, idle side proof 3/4 not true profile
(flight side is true profile), boost-side frame flames
foreshortened behind body (cruise side + boost back prove
alignment), MODEL18 lowest feather edge reads as thin
hairline from back (attached plate edge), flight-front
strip landed frame still descending over mesa, Workshop/
armor-stand/visor HUD stage 2, whole-mod GeckoLib migration
not started, user playtest pending.

### dev8 WORKSHOP STAGE 2 STARTED 2026-12-26 09:58 IST
User approved dev7, directed Workshop stage 2. 10:00 IST user:
build whole thing, take as much time as needed, whole day
available, progress questions curiosity not pressure, do not
panic/rush, make it perfect. Quality-first, no saving mode.
Contracts: docs/WORKSHOP_STAGE2_CONTRACT.md.
Workstreams: A backend BuiltSuit/build/lock/share/destroy/
thunder/packets/tests; B Workshop UI/K button/visor HUD;
C armor-stand display/fly-in rendering. Then integration,
protocol 19, dev8 package, tests/server/headless proof
(Workshop GUI scales, stand fly-in, destruction, visor HUD,
flight/boot/assembly regression), defect-fix loops.
Progress estimate at start: ~5% (contracts + workstreams launched).

### dev8 STAND DISPLAY + FLY-IN (workstream C) 2026-12-26 IST
Implemented (rendering only; backend fields/item/protocol
19 are workstream A, VisorHud file is workstream B):
- SuitSyncPacket gains flyInX/Y/Z doubles + flyInStartTick +
  hasFlyIn (appended encode/decode; old constructor kept
  delegating hasFlyIn=false so send sites compile until
  backend passes OmniData transient fly-in fields through
  the full constructor in SuitLogic.packet()).
- SuitClientState stores per-player fly-in origin/start
  (client-stamped on the new-assembly sync like assembly;
  repeat syncs of the same assembly never cancel it, late
  viewers assemble in place, non-finite origin ignored).
  bodyPartVisible returns true for every part during the
  24t travel - no invisible gap while plates are away.
- SuitLayer fly-in: whole suit (base+glow) offset origin ->
  player over 24t of the 38t assembly window, easeInOutCubic
  + arc (cap 3 blocks), plates staggered by existing
  assembly clip, arrives then faceplate shuts/locks.
  Pure maths in power/armor/SuitFlyInMath (headless-checked:
  endpoints exact, monotonic, arc, world->layer-local
  inverse for 6 yaws). No fly-in data = in-place assembly
  unchanged. Origin >96 blocks = stale, assemble on body.
  Other players see travel via SuitSyncPacket. Faceplate-
  open head redraw suppressed while offset (head stays on
  body). Flight root transform not composed into the offset
  (assembly is a ground action; gap noted).
- Armor-stand display: client/SuitStandLayer registered on
  the ArmorStand renderer in ClientSetup AddLayers; reads
  chest stack builtSuit.designId NBT only, straight idle
  pose (parent part rotations zeroed for the render and
  restored), faceplate closed/untouched, glow pass, sole
  lift, no flames. Missing/invalid NBT/unknown design =
  draws nothing. Vanilla duplication: suit item is not
  armor so vanilla draws nothing; if chest stack ever is
  an ArmorItem, ClientSetup RenderLivingEvent pre/post
  swaps it out and stashes the design for the layer.
- VisorHud hook: client/VisorHud.java existed at finish
  with public IGuiOverlay OVERLAY (not render(...));
  registered in ClientSetup above experience bar as
  omni_visor_hud next to omni_ability_bar.
Verify: manual javac pipeline compile PASS for whole tree
except UI workstream VisorHud.java + WorkshopClientState.java
(both await backend SuitFeature.itemId; VisorHud stubbed in
/tmp for the check, real file untouched). Fly-in maths
harness ALL PASS. No in-game proof yet - needs backend
suit_item + fly-in origin sender + protocol 19, then
headless stand/fly-in strip. No push.
- dev8 progress ~30%: stand display + fly-in rendering complete
  (SuitSync fly-in fields, SuitLayer travel offset, stand layer,
  VisorHud overlay registered, fly-in maths tests pass, compile
  pass except UI files awaiting backend SuitFeature.itemId).
  Backend + Workshop UI still running.

### dev8 UI workstream (Workshop + visor HUD) 2026-12-26 IST

Implemented (UI only; backend/packets/OmniData untouched by
this workstream, ClientSetup = visor overlay registration +
ability-bar step-aside for a worn ARCHEART suit):

- `client/WorkshopClientState.java`: built-suit list +
  lockedSuitId from WorkshopSyncPacket via
  `apply(CompoundTag, String)` (tolerant NBT parsing,
  version counter so the screen notices server-confirmed
  mutations), shared feature-item icon lookup.
- `client/WorkshopScreen.java`: blueprint gallery grouped
  by material (18 designs, set-owned tick/cross, passive +
  stat tooltip), click blueprint -> centre rotatable 3D
  preview (real geo suit on the player model via a
  temporary SuitClientState preview override, drag rotate,
  click body part), 11 slot boxes + pointer lines
  (helmet2/chest2+core/hands1+1/legs2+2), left structured
  feature list filtered to the selected part
  (head/chest/hands/legs/core chips; item icon, name,
  one-line effect, owned count green/red, search +
  only-owned toggle, conflict rows red with plain-words
  reason via SuitFeature.conflictReason, one-totem rule,
  level-II duplicate cap), click feature fills selected
  box, click filled box removes, summary cost icons
  owned/needed + missing list, stat bars
  Armor/Speed/Flight/Fire, name field, trim cycle, core
  dust stepper 1-64 (shift = 8, scroll on preview),
  BUILD enabled only when everything owned (click when
  disabled explains what is missing), edit swap-cost
  (refunds netted, dust pool untouched by edit per
  backend), build animation overlay after server success
  is verified (new suit appeared / edit landed - server
  re-syncs on failure too, so no phantom celebration):
  welding sparks, legs->chest->arms->helmet, core last,
  visor flash. Right scrollable built-suit cards
  (preview icon, name, design, dust, locked badge, trim
  chip), click card -> centre preview, LOCK IN/UNLOCK
  under preview, EDIT, DISMANTLE (two-click, unlocked
  only), RELOAD +16/+64, TAKE ITEM (two-click, unlocked
  only), ability-slot assignment panel (click installed
  active/ult chip, then slot 1-5; rule messages in plain
  words; ASSIGN_SLOT whole-list form). All actions send
  WorkshopActionPacket with backend constants.
- `client/OmniScreen.java`: WORKSHOP button in K menu
  footer; ARCHEART opens WorkshopScreen, others disabled
  "WORKSHOP (locked)" + tooltip reason. Move/passive rows
  shortened so nothing overlaps the footer at any scale.
- `client/VisorHud.java`: Battle + suit worn + faceplate
  closed only: compass strip (N/NE/E... with caret),
  scanner diamond markers + distance on nearby hostiles
  (32 blocks, capped 12; needs scanner feature installed,
  legacy pre-sync suits still get markers), 5 feature
  icons with selected highlight, Power-cost dimming and
  cooldown sweep + seconds, Power/dust/charge readout,
  low-power/dead warnings, actual keybinding hints.
  Faceplate open hides all suit HUD except the dead-suit
  exit hint (ability bar steps aside for worn ARCHEART;
  shared-wearer suit power bar also hidden when open).
- Layout computed from GUI size, all text clipped to its
  column with full-text tooltips: designed for GUI scale
  2 (640x360) and 3 (426x240) with no overlap (dust
  stepper, reload labels, assignment chips all sized for
  scale 3). Headless GUI capture at both scales still
  owed by proof stage - not yet visually verified.
- Compile: whole tree javac-clean via manual pipeline
  classpath (mc-official + GeckoLib 4.8.6 + client libs)
  after backend landed SuitFeature.itemId/bodyParts/
  conflictIds, BuiltSuit, WorkshopActionPacket (String[]
  features/slots - UI sends arrays) and WorkshopSyncPacket
  (handler already calls WorkshopClientState.apply).

Assumptions/gaps (honest):
- Cooldown sweep reads OmniData.suitFeatureCooldownEnd /
  abilityCooldownEnd, but neither is synced to the client
  yet (suitFeatureCooldownEnd is transient, not in NBT;
  suit casts do not set abilityCooldownEnd). Icons show
  ready until backend syncs cooldowns (contract said
  SyncDataPacket fields - still owed).
- Preview shows the design's geo suit; fitted features do
  not yet add/remove model parts (pods/visor/thruster
  visuals per feature) and trim is an accent bar/chip,
  not a suit recolour. Model workstream item.
- Combo-pair gold glow (plan step 4) not implemented:
  no combo registry exists in backend yet.
- Preview renders the local player (held item visible,
  flight pose if opened mid-flight); faceplate closed,
  assembled. Proof capture must confirm the geo suit
  actually draws in-GUI at scale 2/3.
- Scanner markers are bearing-ring projection, not true
  screen-space tracking of on-screen mobs.

### dev8 Workshop stage 2 BACKEND (2026-12-26 IST)
Backend workstream only (client screens/HUD/SuitLayer are
the UI workstream): BuiltSuit (11 part slots 0-1 helmet
2-3 chest 4 redstone_core-only power 5-6 hands 7-10 legs,
5 ability slots, power/charge, NBT roundtrip/copy,
sanitising fromTag); OmniData.builtSuits + lockedSuitId
save/load, dev7 lockedSuit migrates to one built suit
(starter pulse/missiles/shield/blink + overdrive slot,
existing slots/power/charge/creator kept, stable id on
re-load); worn mirror SuitWorkshop.applyLocked/storeWorn
(serialize, cast, flight/passive 1s sync, battle fold,
logout) so flight/cast/passives unchanged. SuitFeature
gains itemId + BodyPart set + conflict ids (symmetric,
plain messages), redstone_core (POWER/passive/never
assignable), totem_emergency (chest passive, implemented),
+20 plan features for helmet/chest/hand/leg variety
(registry-only honest except proof actives/totem/core);
existing ids stable. SuitWorkshop server actions via
WorkshopActionPacket (BUILD/EDIT/DISMANTLE/LOCK/UNLOCK/
RELOAD/TAKE_ITEM/ASSIGN_SLOT, protocol 19 appended ids
20-21): ARCHEART required build/edit/dismantle/reload,
possession enough lock/unlock/assign/take; build cost =
material armor set + feature items + loaded dust 1-64
(dust only for core), recount-then-consume with inventory
snapshot rollback, plain stacks consumed before enchanted;
edit = feature multiset diff (design fixed, dust pool
untouched, RELOAD adds capped 64); dismantle refunds
feature items + dust, armor back 40% damaged, charge
dissipates, locked suit must unlock first; name/trim
sanitised; conflicts/part/slot/totem-max-1 validated.
WorkshopSyncPacket (builtSuits NBT + lockedId) on login/
mutation/destruction/possession -> client
WorkshopClientState.apply(tag, lockedId). omni:suit_item
(NBT builtSuit, tooltip design/name/creator/dust/features,
no recipe/tab, model+texture+lang): right-click possess +
lock (non-ARCHEART ok, duplicate id refused item kept);
armor stand right-click places display copy (real item
possesses+locks, suit stays in owner list), sneak+empty
hand takes copy off; display copy right-click never
creates possession (yours = copy destroyed, not yours =
inert refused). Battle toggle stand search within 64:
copy consumed, stand breaks dropping armor_stand item,
fly-in origin = stand; else above/behind player; transient
OmniData flyInX/Y/Z/startTick/hasFlyIn for SuitSyncPacket.
Destruction in LivingDamageEvent before awakening roll
(suit worn first; void/kill/starve bypass): totem feature
consumed + heal 10 + stay Battle, else built suit removed,
lock empty, forced Normal (+Warden revert), health 10,
flight cleared, syncs. Thunder: held suit item absorbs +
charges NBT (TEMPEST/natural, dedupe + overload cap),
lightning bolt join charges stand copies within 8 (+owner
built suit + sync if online, else copy-only merged on
fly-in). Commands: suit set creates/updates built suit +
locks (starter loadout), suit info lists built + locked.
Verify: full-tree javac clean (1 pre-existing deprecation
warning), package.sh omni-4.0.0-dev8.jar md5
cadf6bd15c612e4811ce3e85464f0e39 1,418,520B 368 entries
0 GeckoLib bundled, 703 tests PASS on packaged classes
(+41 dev8: BuiltSuit/cost/validity/conflicts/slots/
dismantle/lock-single/dust-cap/migration/destruction).
Not backend-verified: in-game Workshop UI flow, stand
render/fly-in visuals, visor HUD (UI workstream + proof);
enchantments on consumed armor do not carry over (plain
stacks consumed first). No push/release.
- dev8 progress ~55%: Workshop UI + visor HUD complete, whole
  tree compiles clean. Gaps owed at integration: cooldown sync
  to client, combo gold glow (no registry), preview feature
  model parts/trim recolour, visual proof GUI scale 2/3.
  Backend workstream still running.
- dev8 progress ~70%: all three workstreams landed (backend
  703 tests/package green, UI compiles, stand/fly-in rendering).
  Integration+proof stage: fly-in packet wiring, cooldown sync,
  combo glow, docs, package/tests/server, headless proof
  Workshop GUI scales/stand fly-in/destruction/visor/regression,
  defect-fix loops, final package.
- dev8 progress 100% of stage-2 scope (integration + proof
  complete, user playtest pending, no push/release):
  SuitLogic.packet() full fly-in constructor; cooldown map
  NBT sync (tolerant load, logout/login/respawn reset kept)
  feeding VisorHud sweep; SuitCombo registry (12 combos
  mapped to existing features) + gold slot/pointer glow +
  combo name in summary (effects not built, labelled in UI);
  README/CHANGELOG/AGENTS dev8 protocol 19 GeckoLib
  required. Defects found by proof and fixed: glyph boxes
  (check/cross) replaced with text, scale-3 chip truncation
  short labels, armor-stand right-click never fired because
  ArmorStand.interactAt raises EntityInteractSpecific (sibling
  of EntityInteract) - handler signature fixed.
  Verify: 709 tests PASS on packaged classes, dedicated
  server Done (23.097s) with GeckoLib 4.8.6, jar
  omni-4.0.0-dev8.jar md5 022966bc5d9e08937d312659cba07a30
  1,422,382B 369 entries 18 suit geo 0 GeckoLib bundled.
  Proof (headless real client, capture408): K WORKSHOP
  button; gallery GUI scale 2+3; centre geo preview + 11
  boxes/pointer lines; feature owned/missing/search/only-
  owned; build ProofOne, card right stack, LOCK IN; slot
  assignment; combo gold glow + name; edit/dismantle/
  reload/take-item; suit item tooltip; stand display +
  Battle fly-in from stand + cast; visor closed (compass,
  scanner 8m, cooldown sweep) vs faceplate open HUD off;
  destruction (suit gone, health 10.0) + totem precedence
  (consumed, stay Battle, health 10+regen); regression
  all-18 front contact straight arms angry helmets, boot
  flames hover front/back + sprint boost, flight strip,
  assembly strip; 91s proof video. Sheets/video in
  ~/workspace/your_files omni-v400dev8-*.
  Honest gaps: combo effects not built; many registry
  features installable but cast "not built yet" (no cost);
  per-feature model parts + trim recolour not done; preview
  renders local player; scanner is bearing-ring projection;
  sounds unverified headless; multiplayer other-player suit
  view untested; whole-mod GeckoLib migration not started;
  stand fly-in strip camera angle poor (arms visible, suit
  travel clearer in video/assembly strip); hover-side flame
  shot landed before capture (front/back/boost show flames).

### dev9 HUD + WORKSHOP DECLUTTER + INTIMIDATING EYES (2026-12-26 IST)
Owner playtest on dev8: abilities overlapped HP,
Normal/Battle confusion, Workshop messy, eyes must be
intimidating on all suits. Three workstreams landed:
- HUD (VisorHud/ClientSetup): Battle feature icons
  bottom-right column (generic-bar geometry), Power bar
  left of column + dust pill, 3-line header; Normal =
  pill only ("Normal · [B] Battle"), no icons/stamina;
  faceplate open = suit HUD off, dead-suit hint top pill;
  scanner clamped out of column/vanilla rows.
- Workshop (WorkshopScreen only, same packets): three
  calm panels, numbered steps, ~25% larger preview,
  labelled slot rails, grouped actions, one gold primary,
  wrapped toast, tooltips not truncation, GUI 2+3 fit.
- Eyes (tools/make_suits.py VISOR_STYLES): steep angry
  glowing slits inner-corner-to-nose + heavy brows, all
  18 suits, assets regenerated validator clean; preview
  ~/workspace/your_files/archeart-dev9-helmet-preview.png.
Protocol 19 UNCHANGED (no packet files touched in dev9).
- dev9 addenda landed: commands old-style player-first
  tab-complete fix (OmniCommands tree, 724 tests claimed
  by workstream) + Workshop geo preview renderer
  (SuitPreviewRenderer, thumbnails geo, no vanilla armor).
- dev9 addenda 2 landed: HEARTWOOD whip range+controlled
  pull + clear-builds K button (protocol 20, packet 22,
  740 tests claimed), TITANFIST ground repair K button
  (protocol 21, packet 23, 774 tests claimed).
- dev9 integration+proof: FINALIZING all scope (repackage,
  full tests, server smoke, headless capture: commands
  typing, HUD GUI2/3, Workshop geo previews GUI2/3,
  helmets all18, flight/assembly, whip pull+grab, clear
  builds before/after, titan crater repair materials/
  ore->stone/chest/fallback/cooldown, proof video).
- dev9 FINAL verify (2026-12-26): 774 PASS ALL TESTS
  PASSED on packaged classes; dedicated server Done
  19.285s/20.719s with GeckoLib 4.8.6 + dev9 both sides,
  client joined, no Omni errors in final server log.
  Jar omni-4.0.0-dev9.jar 1,457,813 bytes, md5
  c980ad78f9cf143ee4030fdb260e84cf, 378 files, 18 suit
  geo + 18 glowmasks, 0 GeckoLib bundled, mods.toml
  4.0.0-dev9, protocol 21. Proof in ~/workspace/your_files
  omni-v400dev9-*: commands/HUD/workshop/previews/
  helmets-all18/hero/flight/heartwood/titanfist sheets,
  assembly/flight/whip strips, 130s labelled proof video
  (incl. whip pull segment). Proof-found fixes during
  capture: Workshop glyph boxes removed, centre preview
  enlarged + anchors/toast moved, GUI3 narrow overlaps
  fixed. Whip pull measured 2000.5 -> 2033.9 (33+ blocks
  toward 40-block wall, M100 range 48); grab at 25.
  Clear builds: 3 own pieces removed, natural logs stay.
  Repair: mixed stripes restored, diamond ore -> stone
  (server query), chest preserved by ult (never duped),
  K cooldown label shown. Gaps: other-player Wood Build
  ownership + far-piece survival unit-test only; combo
  effects not built; many features cast "not built yet";
  per-feature model parts/trim recolour future; whole-mod
  GeckoLib migration not started; sounds/multiplayer
  other-player suit view unproven. No push/release.

### dev10 20-DEGREE EAR-UP EYES (2026-12-26 IST)
Owner: eyes still sad; make them a horizontal line 20
degrees up from the ear side (reference: 20deg measured
from horizontal baseline, mirrored both eyes). ROOT CAUSE:
dev9 geo rotation sign rendered slope backwards in
GeckoLib (inner high / ear low = sad) despite design
intent; offline preview renderer uses opposite convention
and masked it. Dev10: all 18 visors one straight uniform
glowing line exactly 20deg ear-up (rot -sx*20, single
-20), pointed tip continuing same line, brow + brow-shadow
parallel 20deg, painted wedge straight 20deg band
(rise=tan20*run) + glowmask aligned. Validator enforces
angle==20 + sign per side (visor/tip/brow/brow_shadow).
Assets only, protocol 21 unchanged, cube counts unchanged.
Verify: generator VALIDATION OK 18 suits 0 coplanar;
774 tests PASS 0 FAIL; dedicated server Done 19.541s
GeckoLib 4.8.6 + dev10 both sides, client joined, no Omni
errors; headless capture regression+video exit 0 (battle/
assembly/boost checks true). Proof inspected: all-18
helmet sheet eyes angry ear-up parallel to 20deg guides,
hero MODEL03 closeup, contact, assembly/flight strips,
119s proof video. Jar omni-4.0.0-dev10.jar 1,457,604
bytes md5 5040706d5894ad7a595aeedb53c7c667, 378 files,
18 geo, 0 GeckoLib bundled. Gaps: sounds/multiplayer
view unproven; combo effects + many feature casts still
not built; offline preview slope reads opposite (renderer
convention) - in-game proof is authority. No push/release.

### dev11 REMAINING FEATURE CASTS + COMBOS (started 2026-12-26 IST)
Owner approved dev10, directed build remaining casts.
Inventory: ACTIVE built pulse/blink/missiles/shield, not-built
heat/freeze/sonic/grapple/boost/rapid/lightning/spear/crossbow/
turret/smoke (11); PASSIVE built core/totem, not-built 25
(glide/thruster/visor/clear/scanner/compass/sculk/toxin/light/
camo/plating/blast/thorns/poison-thorns/emergency-heal/moss/
ocean/magnet/no-fall/speed/silent/high-jump/wall-climb/ice/
lava/soul); ULT built overdrive, not-built orbital/core-beam/
MODEL17-slam/phase-storm (4); combos 12 glow-only.
Workstreams: casts+ults, feature passives, registry/combo/UI/
tests, then integration/package/server/proof. No push/release.
- dev11 FINAL: all 48 features implemented (15/28/5), 12
  combos real, SuitFeatureCasts + SuitFeaturePassives
  integrated (tick/cleanup/flight mul/compass gate/homing
  swarm), 949 tests PASS, dedicated server Done 22.299s
  GeckoLib 4.8.6 + dev11 both sides, client joined, capture
  exit 0 casting 11 actives + 4 ults, Workshop/HUD/helmet
  regression, 76s proof video. Jar omni-4.0.0-dev11.jar
  1,492,619 bytes md5 16eb9e4b343cf2394f4c07e86e2ee4be,
  384 files, 0 GeckoLib bundled, protocol 21 unchanged.
  Gaps: passive/combo gameplay unit+code verified, capture
  sheets post-cast HUD states (effects in video); sounds/
  multiplayer view unproven; scanner glow visible to all;
  silent footstep emission needs mixin; suit-light crash
  can leave one light block. No push/release.

### dev12 HAND/HUD/SUIT HP/WORKSHOP (2026-12-26 IST)
First-person geo gauntlet both hands; visor coords/condition/
situation/look-at; persistent suit HP + 70/30 split + iron
repair 15%/ingot + low-condition effects; bigger Workshop
icons, plain labels + ? help, duplicate-per-part blocked,
item sources Creative Inventory / survival inv+ender+shulker
labels, draft persistence + RESET, zero-feature suit legal,
highlighting audit. Protocol 22, 1006 tests PASS.

## 4.0.0-dev14 (2026-12-26, local checkpoint, NOT pushed/released)
- All 18 suits rebuilt adult-bulky, display MODEL 01–21 (internal ids + old-save names compat unchanged), classes 6 slim/6 classic/6 heavy, render scale 1.00/1.00, exact per-design sole/hip/shoulder/head/palm anchors from tools/make_suits.py validator; MODEL03-only preview/hand/flame cases removed.
- Workstream B kept: Fx visibility, FP cast poses, peak motes, suit feature poses/effects, persistent shield bubble, tapered cruise flames, smaller FP gauntlet, HUD controls hint top-right auto-hide. Scope note (owner 21:33 IST): moves/effects focus = ARCHEART only; other 8 powers regression only, no per-power authoring changes.
- Protocol 26 unchanged (no packet changes). GeckoLib 4.8.6 tested both sides, not bundled.
- Tests: 1131 PASS. Dedicated server Done (22.150s first boot, 24.499s after HUD shadow fix repackage), client joined.
- Jar: your_files/omni-4.0.0-dev14.jar, 2780214 bytes, md5 a202d19174537f9154e22850f758b704.
- Proof: your_files/omni-v400dev14-*.png sheets (all-18 front/side/back, hero, helmet/boot closeups, flight, assembly/run, suit casts x2, ults+FP, combo+regression, workshop/HUD GUI2/3, video frames) + omni-v400dev14-proof.mp4 (114.9s).
- Known gaps: hint scaled text slight MODEL09 in stills, missiles visual weak in front-cam strip, multiplayer other-player view + sounds not verified, Gradle not run (manual pipeline), owner playtest pending.
- QA fix loop (2026-12-26, same dev14 version): effects denser/colour-keeping lines, FP near-camera cap, epithets purged from display/docs (progress log + changelog keep history), MODEL09/16 lightened, MODEL03 jaw primary, MODEL17 core 0.95, validator OK. 1133 tests PASS, server Done (19.665s). Jar 2781569 bytes, md5 9bde50e4ed57fae1d15b3914c143eb5f. Proof recaptured v418 (true backs, side casts with targets, uncropped boot, filled assembly strip, FP cap, neutral Workshop). No push/release.

## dev15 (2026-12-26/27) — skin suits + hero architecture
- All 21 user skins = suit models MODEL01-21, old suits/names/
  passives deleted zero inheritance, sleek video proportions,
  skin texture/pixel pattern exact place, raised plates.
- Pure Minecraft stance: idle constants zero, static idle clip,
  no sway/bob/breathing/hero; gait normal symmetric, no lean/
  twist/roll/dip. Helmet overlay pale veil fixed.
- HERO MODEL03 architecture test: vanilla player proportions,
  skin base+second layer exact, small plates (pauldrons/
  gauntlets/core/boots/backpack), head shell open front so
  faceplate rotates up/back revealing real player face, visor
  HUD closed only. Others unchanged until approval.
- Epic Fight 20.15.5 Forge1.20.1 tested: boots, suit renders,
  no crash; suit geo does NOT follow EF attack joints (static
  arm during EF swing). Compat options in ANIMATION_COMPAT.md.
- Universal iron abilities: slot1 Repulsor (blue beam, white
  particles), slot2 Back Missiles (destroy aimed blocks),
  slot3 Twin Repulsor (both hands huge beam) on every suit
  when slot empty; flight existing. 9 suits x2 exclusive later.
- Hidden wheel: Leave Suit + Faceplate (in progress).
- Tests 1124 PASS. No push/release (dev checkpoint).

## dev16 (2026-12-27) — quality fix pass, NOT pushed
- Hero MODEL03: box-UV bug fixed (per-face UV exact 2x atlas),
  light silver-blue grade, symmetric face/core, solid backpack
  plate+pods (tendrils deleted), visible pauldrons/boots/
  faceplate frame. tools/make_hero_suit.py regenerates+validates.
- Universal FX: Fx.beam coherent blue beam + white motes
  (small particles, tight spacing; dev15/orb proof rejected),
  Twin both-hands merge beam, Back Missiles arcing pod trails
  + logical UltDestruction bites (protections, no drops).
- HUD/wheel/workshop: universal slots 1-3 icons/names/costs
  everywhere (Empty-slot root cause fixed), wheel centre single
  mark + state hint, condition pill compact, workshop toast
  strip + universal assign icons.
- Epic Fight: NOT cleanly implementable today (jar absent,
  no mixin infra, 128 atlas not 64 skin) — plan in
  ANIMATION_COMPAT.md. Non-hero 20 gaps quantified there;
  hero rollout wave to 9 suits gated on owner MODEL03 verdict.
- Tests 1129 PASS. No push/release.

## dev18 (2026-12-27)

Model/animation glitch fix. ROOT CAUSE (measured with a
standalone playerAnimator deserializer): dev17 body clips
used axis keys "x"/"z", but the Emotecraft format reads
x/y/z as POSITION and pitch/yaw/roll as ROTATION - every
joint rotation parsed as zero, no clip ever posed the body,
and ownsJoints() blocked the procedural hover pose, leaving
straight merged limbs with boot flames at the procedural
anchors (user screenshot). Loop also needs returnTick;
body-y position is ModelPart pixels, down-positive.
Generator now emits pitch/yaw/roll in vanilla signs
(AnimationApplier applies them directly, no negation),
returnTick, body-y x16 negated. TestOmni guards the format.

Clean shell per owner correction (no plate spam): 42 cubes
(was 169), fewer bigger designed plates only (helmet
brow/jaw, pauldrons, chest+core, gauntlets, thigh, shin,
boots, backpack), exact skin textures unchanged, helmet
8.9u narrower than chest 10.0u, chest:waist:hip
10.0:7.1:8.5 = 1.41:1:1.20, leg/boot plates never cross
centre. Hover arms abduct 32deg palms down/back, legs
abduct 16deg + trail stagger, boot flames sole-centred
(procedural anchor pose synced to clip), hand thrusters at
palms hover/takeoff only, cruise off. Walk 38deg / run
52deg stride, cruise arms swept 58-63deg + head
counter-pitch, takeoff/landing/slam clips live. Legacy arm
clamp widened for PAL-owned joints. Faceplate open reveals
real face, no clip (proof). 1147 tests PASS, dedicated
server Done (41.0s) clean, real-client proof in
your_files/omni-v400dev18-*. No push/release; best-9
textures licence unknown, private only.

## dev19 (2026-12-27)
Lag + jet particles (owner screenshot: solid orange cones).
SuitFlames geometry cones DELETED; jets are client-tick
particles (boot soles + palms, JetParticleMath budget/LOD:
hover ~42 live/flyer, boost ~48, culled >48 blocks, far/
minimal halves, global particle cap respected, vanilla
particle setting respected, zero server cost/packets).
Hover/cruise/boost/brake lengths+colours by state/design.
Hover legs natural parallel (clip+procedural abduction
16deg->4deg, trail stagger 6/4deg; jet anchors match clip
soles). Perf: BodyAnimations O(n^2) stream cleanup removed,
castGeoState scratch reuse, OmniParticle far sqrt skip,
glow-pass cull 72->48 blocks. Proof capture430 hover/
cruise/boost/brake + F3 (software-GL VM fps relative only).
No push/release; best-9 licence unknown, private only.

## dev20 (2026-12-27)
Jet fire MORE, small length (owner on dev19 video: "jet
fire should be more and coming out of legs with small
length"). JetParticleMath: near boot emission doubled
(hover/cruise 4/boot/tick, boost 5, brake 3), lifetimes
shortened (6/6/7) so worst-case live stays capped at 60
per flyer; lengths shortened (hover 1.35, cruise 1.85,
boost 2.45, brake 1.05 blocks). SuitFlames stream: first
two particles white-hot core at the sole, larger coloured
outer stream tapering to the tip, tighter spread, higher
alpha, saturated outer colours; palms subtle (intensity
0.55, hover/takeoff only). Lag caps preserved: 240 jet
particles/tick across all flyers, 48-block cull, far/minimal
halving, global particle budget, zero server cost.
Repo TestOmni: stale dev18 hover-leg checks updated to
dev19 natural legs (4deg), dev20 jet budget/length checks
added; 1160 tests PASS. Quality target plan for the whole
mod saved in docs/QUALITY_TARGET_PLAN.md (owner: top-tier
power/armor-mod polish bar, inspiration only, no copying;
audit order + acceptance criteria + known gaps).
No push/release; best-9 licence unknown, private only.

## dev21 worker B: re-enter fix, HUD unchanged (2026-12-27)
Re-enter root cause: handleStandInteract only handled
sneak+empty-hand and suit-item clicks; every other click
on a suit stand fell through to vanilla armor-stand
interact, which takes/swaps the chest suit item off the
stand (plain right-click = suit in hand + empty stand,
held-item click = swap) - bypassing enter and able to
put a second copy of an already-possessed suit in a hand.
Fix: SuitWorkshop.standAction pure decision - sneak+
EMPTY main hand ENTERS a real left suit (anyone) or
takes a display copy; ALL other clicks on a suit stand
BLOCK with a few-word hint, cancelled in ModEvents;
plain stands stay vanilla. enterRefusal pure gate
(broken/destroyed/spectator/passenger/already-possessed/
already-wearing/storage-full/Warden-weakness) - every
refusal leaves stand+suit untouched; possession moves
atomically (add+lock proven before stand consumed, roll
back on lock failure), stand+suit drop nothing, foreign
gear on other stand slots drops instead of being deleted.
HUD: NO changes (owner direction) - VisorHud/ClientSetup
stay exactly as dev20. Capture still needed: leave->
sneak+empty-hand re-enter (owner + other player), plain/
held-item click on left suit blocked. No push/release.
