# Changelog

## 3.0.2

- **Stonefist earth travel (owner asked to see underground
  travel + coming out).** Sneak+jump now shapes by aim:
  aim DOWN = pit sinks open, drop in; aim FORWARD = a
  3-high, 3-wide, 5-long tunnel sinks open ahead with the
  floor kept - walk through, repeat to travel underground;
  aim UP-FORWARD = tunnel staircases up, jump up the steps
  to emerge; aim almost STRAIGHT UP = ceiling sinks and
  the earth lifts you. Tunnel costs 10 stamina, 1s
  cooldown, blocks restore after ~8s (sealing behind you).
  Restore now waits while a cell is occupied instead of
  pushing the entity up (that ejected earth-travellers to
  the surface); blocks seal after you leave, nobody
  suffocates. Natural-earth-only and
  ores-never-sink rules unchanged.

## 3.0.1

- **Stonefist earth-sink exploit fix (owner choice: natural
  earth only, crafted base blocks stay).** Removed from the
  sink allowlist: stone bricks, cobblestone, mossy
  cobblestone, cobbled deepslate, sandstone, red sandstone,
  terracotta, farmland, dirt path. Only natural terrain
  (dirt/grass/stone/gravel/sand/deepslate/granite/clay/mud/
  snow...) sinks now, so a Stone player can no longer open
  a hole in a crafted base wall. Ores/minerals still never
  sink; restore-after-5s, stamina, cooldown unchanged.
- **Admin commands take a player name everywhere** (owner
  request): every /omni admin action (power give/remove/set/
  list, mastery set/add, level, points, scroll give,
  awakening info/force, heal unlock, meteor reset, reset,
  info, plus old set/healunlock aliases) accepts an optional
  [player] name or @p selector with tab-complete; no name =
  yourself, console without a name gets a clear error with
  an example. /omni help now shows named examples
  (/omni mastery set Steve 50, /omni power set Steve frost,
  /omni level Steve 30). Fixed Wood scroll give crashing.

## 3.0.0

- **New Main Power: WOOD** (forest, ex-Thornweaver). 5 moves,
  bare-hand, real models/blocks matching the concept
  (docs/references/wood-concept.webp): **Wood Whip** (animated
  twisting vine-arm model extends, hit + pull + poison),
  **Root Trap** (root models wrap/pin enemies, dirt debris),
  **Poison Bloom** (giant purple flower model opens, poison
  cloud, small particle counts), **Wood Wall** (real oak-log
  wall grows block by block, temporary), **Giant Tree** ult
  (massive tree grows trunk+canopy, roots grab/poison enemies,
  heals caster/allies, then decays cleanly). New GROW cast pose
  (7 ults = 7 different poses). Passive Forest Heart: slow
  SILENT healing near trees / in forests - no particle swarm
  (owner: lag). Poison never hurts a Wood player. Capstone
  Heart of the Forest. Detailed 64x64 scene icons + logo.
- **Awakening cause:** poison / Witch poison near-death -> Wood.
  Generic cause is now weighted random of the 6 starters
  (never Warden).
- **LOGICAL ult destruction audit (owner: "Check ALL the ult
  and make destruction logical by the attack not a hole in
  middle"):** Absolute Zero centre crater REMOVED - holes only
  where each ice spike pierces the ground + fragile blocks
  shatter from cold in a cracked pattern, rest freezes.
  Inferno = blast ellipsoid at caster (it explodes), Tempest =
  shallow crater at each strike point on the surface, Void
  Grasp = shallow crater where the thrown target lands, Meteor
  Fist = wide shallow landing crater, Sonic Boom = beam tunnel,
  Giant Tree = holes at trunk/root burst points only. Full
  table in README + docs/BALANCE.md.
- **Storm passive: redstone connection** (owner idea + owner
  controls). Sneak+right-click (empty hand) redstone dust/a
  component powers its whole 1 chunk at strength 15 (dust,
  lamps, pistons, doors, dispensers, hoppers, note blocks,
  bells, rails; TNT ignites) until double-sneak stops it.
  Invisible charge blocks next to each component, throttled
  1s rescan, occasional small blue/purple spark at the source,
  no swarm. One connection per player.
- **Emberheart passive: furnace lighting** (owner idea).
  Sneak+right-click (empty hand) a furnace/blast furnace/
  smoker: burns + smelts without fuel while connected,
  double-sneak stops. Same click lights campfires/candles/
  candle cakes and ignites TNT. No fake fuel item is inserted
  (BurnTime topped up via the furnace's own NBT).
- **Stonefist passive: earth sink** (owner earthbender idea).
  Sneak+jump aiming at earth: common earth in radius ~2
  slides down/disappears into a pit, no drops, originals
  restore exactly after ~5s (delayed/pushed-up if occupied).
  Ores/minerals
  (incl. deepslate ores, ancient debris), bedrock, obsidian,
  containers, portals, spawners, valuables never sink.
  12 stamina + 2s cooldown, respects mobGriefing.
- New `wood_model` entity type (vine/root/flower models,
  noSave, server-authoritative). Protocol unchanged (8); both
  sides must update for the new power/entity registry.

## 2.9.0

- **New Main Power: FROST** (ice). 5 moves, bare-hand, real
  models/blocks not particles only: **Frost Shard** (flying
  ice-crystal model entity, slow + freeze ticks), **Ice Dash**
  (temporary real ice blocks form underfoot and melt, chills
  enemies you pass), **Glacial Prison** (real ice-block cage,
  mob 4-5s / player 2s and mineable, small DoT, bosses
  chill-only), **Ice Spikes** (tapered spike models erupt in a
  line, launch + chill), **Absolute Zero** ult (blizzard zone,
  heavy chill, ground freezes to snow/ice, spike ring, destroys
  blocks like every ult). Each move a different casting pose.
  Passive Frostblood (freezing never hurts you, Speed I on ice/
  snow at M40), capstone Winter Sovereign. Detailed 64x64
  scene icons + logo in the v2.8.1 style.
- **Awakening cause:** freezing / powder snow / Stray near-death
  -> Frost. Generic cause is now weighted random of the 5
  starters (never Warden).
- **Storm recoloured** (owner: "make thunder power color into
  blue with smol purple particles"): electric blue lightning,
  particles, HUD accent, awakening burst and icons with white
  core + small purple accent particles mixed in (minority).
- New `ice_crystal` entity type (shard/spike model, noSave,
  server-authoritative, capped counts, no particle swarms).
  Protocol unchanged (8); both sides must update for the new
  power/entity registry.

## 2.8.1

- **Icon pass:** all 25 ability icons + 5 power logos redrawn as
  detailed 64x64 scene icons in the Meteor Call style (owner:
  "make icons more visually stunning with details like u did
  with meteoroid icon") - gradient sky in the power tint, glowing
  gradient subject with white-hot core, motion streaks, sparks/
  debris, ground/crater where it fits, consistent light frame
  with power-colour corners. Same filenames; HUD/K blits updated
  to 64px UV. Regenerate with `python3 tools/make_icons.py`.
  Node/passive icons unchanged (32x32).

## 2.8.0

- **Rare cause-based AWAKENING replaces Main Power scrolls**
  (owner: "make awakening to gain main power but not at first
  try it needs to be rare" + "no msg if fails" + "cause decides
  power"). With no Main Power, damage dropping you to <=2
  hearts (crossing the threshold) rolls once: **3%** first
  near-death, pity rising 6/10/15/22/30/40/**50% cap** per
  failed attempt (persisted), **10-minute cooldown** between
  rolls, must heal above 3 hearts to re-arm (anti-farm).
  **Failure is total silence** - no message, sound, particles
  or packet; the player never knows a roll happened.
- **Cause decides the Main Power:** fire/lava/burning/magma/
  Blaze/Ghast -> Emberheart; lightning/Phantom/drowning/high
  in a thunderstorm -> Storm; fall/void/Enderman/wither/
  magic -> Voidwalker; explosion/crushing/Iron Golem/Ravager
  -> Stonefist; Warden/sonic boom/deep dark/darkness -> The
  Warden; anything else -> weighted random of the 4 starters
  (never Warden). A lethal crossing can awaken instead of
  killing (survive at 1 HP, then heal to half + brief
  Resistance/Slow Falling).
- **Success is epic:** power-colour burst/spiral/ring/flash,
  thunder, "AWAKENED" title + power name, heal to half,
  server-wide "[Omni] X has awakened <Power>!" announcement.
  Main Power permanent as before; attempts reset.
- **Scroll acquisition removed:** no chest loot injection, no
  mob scroll drops, no scroll crafting recipes. Scroll items
  stay registered for legacy inventories + admin
  `/omni scroll give`. K screen no-power hint is now vague:
  "Survive near death... What nearly kills you decides your
  power." (no percentages shown to players).
- Admin: `/omni awakening info [player]` (attempts/chance/
  armed/cooldown), `/omni awakening force [player]` (next roll
  succeeds, cause still decides - test hook).
- Protocol unchanged (8) - no new packets; title uses vanilla
  title packets.

## 2.7.0

- **Phoenix Wings REMOVED entirely** (owner: "remove the whole
  flying wings shit"). Model/renderer/textures, flight, feather
  HP, 8-min cooldown, HUD timer, `/omni wings` commands and the
  wings packet are all deleted. Old saves load (wing NBT ignored);
  anyone who logged out mid-flight lands with slow falling.
- **NEW Emberheart M35 move: Meteor Call.** Aim at the ground
  (up to 32 blocks), press R bare-handed: a glowing target ring
  marks the spot with a warning sound, ~1.2s later a giant
  flaming meteor falls diagonally from the sky and explodes -
  AoE damage with falloff (~11 centre at M35, 14 at M100, no
  one-shot), knockback, ignite, burning crater patch for ~4s,
  camera shake, temporary magma/blackstone scorch that reverts
  after 10s (no block destruction/grief). Caster immune to their
  own meteor. 35 stamina, 18s cooldown (HUD timer).
- **Sneak+R = big meteor:** larger radius/damage, 2.2s warning,
  50 stamina, 26s cooldown.
- **Move selection up/down:** **Z** or **Up arrow** = previous
  move, **X** or **Down arrow** = next move, **V** still = next.
  Wraps around; locked moves selectable showing requirement
  (same as V). HUD highlight slides smoothly up/down. All
  rebindable in Options > Controls > Omni.
- **Clean HUD text:** the selected-move name no longer stays on
  screen forever - it fades in when the selection changes
  (Z/X/V/G), shows ~2.5s, fades out and disappears completely.
  The cast announcement (move name after using a move) is now
  small (0.6x), positioned low just above the hotbar, and fades
  smoothly instead of blocking the view. The old centre
  action-bar "Ability: ..." text is gone.
- **Key hints follow your bindings:** HUD/screen/tooltip hints
  now read the current assigned key (rebind cast R->E and the
  HUD shows [E], unbound shows "Unbound"); server messages use
  generic "cast key" wording since the server cannot see your
  bindings.
- **Main Power scrolls are RARE now:** structure chests 2%
  (ancient city/bastion 4%, +4% Warden pool in ancient city),
  mob drops Blaze/Phantom/Golem 2%, Enderman 1%, Warden kill
  10%. **No scrolls in the End at all** (End city excluded).
  Crafting unchanged and very expensive - the reliable route.
- Admin: `/omni meteor reset` clears the cooldown.
- **MAIN POWER design:** one power per player, permanent.
  The G switch-power key and multi-power switching are removed.
  Using a Power Scroll when you already have a Main Power (same
  or different) does nothing, the scroll is NOT consumed, and
  you see "Your Main Power is X - it cannot be changed." Only
  admin `/omni` commands can set/remove/reset a Main Power.
  Migration: players with several learned powers keep their
  currently active one as Main Power, the others are dropped.
  K screen/commands now say "Main Power".
- Network protocol **8** - both sides must update.
- Controls: cast use, Z/X (or arrows) select, V next, stats,
  heal, battle. No G - Main Power cannot be switched.

## 2.6.1

- **Phoenix Wings animation slowed** (owner: keep the model,
  animation was way too fast). Same rigid sickle blades/texture,
  only timing changed: hover flap ~0.5 Hz (was ~1 Hz, one flap
  per 2s), climb max 0.65 Hz, glide sway ~0.25 Hz, idle slower,
  slightly larger amplitude so it still reads, tips stay drooped.
- Unfold ~1.15s / fold ~1.0s with softer overshoot; banking and
  velocity response smoothed/lagged. Fixed velocity sampling:
  positions change once per tick, per-frame sampling spiked the
  flap rate/bank - now sampled over a >=1-tick window and the
  flap rate itself is smoothed. Frame-rate independent.

## 2.6.0

- **Phoenix Wings REDONE - rigid sickle blades** (owner video
  reference; v2.5 membranes looked like a skirt in the wind).
  Each wing is ONE long narrow curved blade: smooth convex
  leading edge arching above the shoulder then curving down to
  a sharp tip, scalloped flame fringe trailing edge, pale gold
  leading edge -> orange -> dark red tip. No segments, no
  membrane cape, small black root mounts only.
- **Animation like the reference:** both blades rotate rigidly
  about the root, symmetric, small smooth flap around a
  drooped inverted-V base (tips below horizontal). Climb
  slightly bigger/faster (~1 Hz), glide small sway, dive more
  drooped + swept, subtle bank, folded down/back along the
  back, eased unfold. Mechanics unchanged: unlimited flight,
  30 wing HP, destroyed = 8 min cooldown.

## 2.5.0

- **Phoenix Wings REDESIGNED - flame membrane wings** (owner
  reference): black arched harness across the upper back, two
  membranes hanging down/out like capes, pixel flame gradient
  (dark red/black edges -> orange -> yellow tips), black vein
  streaks, jagged silhouette. No more feathered bird wings.
  Original hand-made texture, damage stages = tears + scorch.
- **Smooth fluid animation:** each membrane is 4 chained
  segments; unfold ripples root->tip with an overshoot settle,
  flapping is a travelling wave (segment phase lag), flap
  speed/depth follow velocity - climb = deep flaps, fast level
  = glide (swept, calm ripple), dive = swept back, idle =
  gentle sway, turning banks the wings. Frame-rate independent,
  other players see the same.
- **Fire moves = pixel-art flames.** All Emberheart fire
  (Flame Bolt + trail, Ember Dash, Inferno Nova, Magma
  Eruption, Phoenix Wings embers) now uses a hand-made pixel
  flame sprite: swirling teardrop, layered orange/yellow glow,
  near-white core with cyan tint, pink/purple edge streaks,
  sparkle embers, 4 animated flicker frames. Bigger + fewer
  particles, same budget - each reads as a little pixel flame.
- **Smoothness pass (no jitter/stutter):** camera shake is now
  layered sine noise instead of per-frame random (that WAS the
  stutter), held/carried/boulder entities use damped springs
  (no overshoot oscillation), projectile trails interpolate
  substeps (continuous, no burst-then-gap dots), particle
  fade-in is smoothstep (no pop-in), wings/HUD/cast poses were
  already partial-tick + lerped and stay that way.
- Mechanics unchanged: unlimited flight, 30 HP wing pool,
  destroyed = slow-fall + 8 minute cooldown. No packet
  changes - network protocol stays 6.

## 2.4.0

- **WARDEN VISION - vibration lighting only.** Form is still
  fully blind (black screen, Blindness + Darkness), and the old
  teal entity outlines are REMOVED. You see vibrations
  (concept inspired by vibration-vision addons, original code):
  - **Walking lights blocks** around your feet/path teal, fading.
  - **Moving mobs/players light blocks around them** - behind a
    wall you see their lit patch move; that's how you find them.
    Entities themselves are NOT outlined.
  - **Sonic Pulse: tap sneak in form** (3s cooldown) sends a wave
    that lights the whole area (14 blocks) as it passes, fading.
  - Subtle heartbeat pulse backs it up so standing still in a
    room isn't total black; wall in your face still reads.
  Lit blocks are translucent teal surfaces + edges. Floors are
  dimmer blue-teal, walls bright teal; doorways read as gaps.
- All client-only rendering: throttled cached scan, capped
  blocks/vibrations, zero server cost (large-server safe).
  No packet changes - network protocol stays 6.

## 2.3.0

- **Warden form = BLIND.** Transforming (B) now makes you truly
  blind: continuous Blindness + Darkness + heavy black overlay.
  You see NOTHING of the world - only the teal sculk-sense
  outlines of nearby beings through walls, and your HUD.
  Sight returns the moment you revert / death-save / switch.
- **Voidwalker Blink is much stronger:** range 18 blocks at M0
  scaling to **32 at M100** (was flat 11), fully 3D (look up/down
  to blink up/down), still stops before walls (no suffocating).
- **NEW: Blink Mark.** Sneak + aim at a mob/player + R = MARK
  them (purple mark floats above their head, 30s, one at a time;
  marked players get a warning). Un-sneak, look anywhere, press
  R standing: you blink there AND the marked target is pulled
  through with you, landing beside you. Mark removed. Extra
  stamina (30 vs 15) when bringing someone. Bosses/huge mobs/
  creative players can't be marked; walls block marking.
- **Super Punch is a REAL punch now.** The arm visibly pulls back
  and slams forward (first person hand + third person arm;
  warden arm in form, human arm in Normal) and range is melee
  only: ~3.5 blocks in form (small shockwave), ~3.0 Normal -
  no more hitting things metres away. Punching on cooldown no
  longer eats stamina or plays a fake animation.
- Network protocol 6 - server and all clients must update.

## 2.2.0

- **Void Grasp = grab + throw (Voidwalker ult).** Cast grabs up to
  3 targets in front (4 at M100) in purple/black particle ROPE
  coils (rotating helix wrapping the body, tightening) + rope
  strand from your hand; they hang suspended following your look.
  Press R again to THROW them where you aim (auto-throw when the
  5s hold ends). **Sneak+R = MASS GRAB**: whole cluster in radius
  12, cap 16 (20 at M100), 55 stamina, 4s hold. Players can be
  grabbed but break free after 3s; bosses/huge mobs immune.
  Throw damage 3.5x scale (mass 3x) + fall, 5s recast gate.
- **Phoenix Wings = real 3D model (Emberheart M35).** Cuboid
  feather wings with hand-made flame texture unfold from your back
  (folded -> spread, eased, flap while flying; other players see
  it). **Unlimited flight**, no stamina drain, R again to fold.
  Feathers are destructible: hits while flying tear a separate
  30 HP feather pool (3 tattered visual stages, feathers burn
  off). Destroyed = flight ends, slow-fall grace, **8 minute**
  regrow cooldown (saved, survives death/logout, HUD timer).
- **Boulder Throw rips a REAL block (Stonefist M60).** Aim at a
  block: it's ripped out of the world (real block texture, hole
  stays), hovers in front of you, R again throws it; impact
  damage + small AoE, block breaks (no drop, no duping).
  **Sneak+R = 2x2 chunk** (50 stamina). No valid block aimed =
  pull cobblestone from the ground. Anti-grief: bedrock/obsidian/
  deny list, anything with a block entity (chests, spawners),
  and blocks harder than your mastery allows can't be ripped.
  See docs/SERVER.md - the hole is real, mind your builds.
- **NEW POWER: THE WARDEN (5th power).** Own scroll (ancient city
  25%, Warden kill 50%, craft echo shard + sculk + Catalyst),
  icons/logo, mastery. **Battle Mode = transform into Warden
  form** (vanilla warden model, sculk burst, heartbeat, -28%
  speed, +8 armor/-30% dmg/+10 HP, charge drains 1.4/s, dark
  vignette + teal outlines through walls). Normal = human, only
  weak Punch + weak Sonic Boom. Abilities: Super Punch (windup
  shockwave), Carry (pick up + throw), Sculk Dive (place patch,
  sneak burrow underground 15s, emerge), Darkness Roar (blindness
  6s), Sonic Boom (piercing beam, long cooldown). **Death-save:**
  lethal hit in form reverts you at 4 hearts + Weakness 90s +
  Battle locked (once per transformation). Tank balance in
  docs/BALANCE.md - no vanilla 30-dmg nonsense.
- Admin: `/omni wings reset|damage <n>`. Network protocol 5 -
  both sides must update. Old saves load (wings start full).

## 2.1.0

- **Skill tree REMOVED - moves like before.** No branching, no
  branch choice, nothing locked forever. Each power is back to
  its original 5 moves unlocking at mastery 0/15/35/60/85
  (Emberheart: Flame Bolt, Ember Dash, Phoenix Wings, Magma
  Eruption, Inferno Nova - and likewise for the other powers).
  The 12 branch-B abilities (Dragon/Thunder God/Shadow Assassin/
  Titan paths) are gone.
- K screen: Skill Tree tab replaced by a simple **Passives** list
  (M10/25/40/55/70/90 + M100 capstone, unlock automatically).
  Stats page unchanged, moves list shows all 5 with hover.
- HUD: always the 5 real moves, no placeholders, no bottom
  hint texts (kept from 2.0.1).
- Everything else from 2.0.0 stays: casting animations, healing
  quest (H), Battle/Normal mode (B), level/HP scaling, elemental
  immunity, /omni command fix, baked-in performance, no M100 aura.
- **Scrolls only - awakening REMOVED.** Near-death no longer gives
  a random power. Powers are learned ONLY from **Power Scrolls**
  (Emberheart / Storm / Voidwalker / Stonefist Scroll):
  right-click to learn (consumed; already-learned scrolls are not
  consumed). Learn several powers, switch active with **G**,
  mastery kept per power. Obtain scrolls from structure chests
  (~10% random scroll: dungeon/mineshaft/pyramid/jungle temple/
  stronghold library/end city/bastion/ancient city), rare thematic
  mob drops (Blaze 10%, Phantom 8%, Enderman 5%, Iron Golem 10%),
  or craft: paper + Omni Catalyst + thematic rare items (README).
  Catalyst is now only a crafting ingredient (no reroll).
  No power yet: HUD hidden, K screen shows "Find a Power Scroll",
  healing + Battle/Normal still work.
- **HP fix:** Normal mode is never below vanilla 10 hearts
  (20 HP + half bonus); Battle = 20 + full bonus. Lv0 = 10 hearts
  in both modes.
- **Large-server safe:** staggered per-player sync/passive checks,
  packet anti-spam rate limits, no per-tick entity scans - see
  docs/SERVER.md (Oracle hosting notes).
- **Clean HUD:** no power plate, no cost numbers beside slots.
  Just 5 move icons, charge bar with number (87/100), selected
  move name + cost, tiny mode dot. Dimmed icon = not enough charge.
- **Balance pass (PvP):** damage scaling 0.70x M0 → ~2.03x M100
  total (was 1.0x → 4.17x). Basics ~3.5 dmg at M0, ults 14-18
  at M85/M100, no one-shots. Full table: docs/BALANCE.md.
- **Commands redesigned:** /omni help (clickable), /omni info,
  /omni power give|remove|list|set, mastery set|add, scroll give,
  heal unlock, reset with confirm, optional [player] everywhere.
  Old /omni set, mastery <n>, healunlock aliases still work.
- **Smoothness polish:** casting poses smootherstep-eased with
  partial-tick interpolation (raise-hold-release-recover, no
  snapping), charge bar lerps client-side every frame, ability
  icons show a smooth cooldown sweep while charge refills.
- **Bare-hand casting rule:** every ability is castable with empty
  hands - no weapon/item ever required, no weapon-themed moves.
- Old saves load: mastery/heal/level kept, old branch choice in
  NBT ignored, current power counts as learned. Network protocol
  4 - both sides must update.

## 2.0.1

- **HUD fix: always 5 move slots.** Before choosing a branch the
  bar showed only the 2 basic moves; now the 3 branch slots show
  as dimmed "?" placeholders (tiny K marker - choose in the K
  skill tree) so you can see more moves exist. After choosing,
  they become your branch abilities. V cycles usable moves only.
- **HUD clutter text removed.** The bottom line ("[H] heal 0/3W
  0/2G CHOOSE BRANCH [K] [B] normal [V] [K]") overlapping the
  hotbar is gone. HUD keeps only power plate (name/M/Lv/mode,
  tiny ♥ when healing unlocked), selected move + cost, 5 slots,
  stamina bar. Heal/branch progress is in the K screen only.

## 2.0.0

- **Branching skill tree (real tree, not a line).** Basics first
  (M0/M15 abilities + passives), at **Mastery 35 the tree forks**:
  click **Branch A or Branch B** in the K skill tree to choose
  FOREVER - that branch continues (M35/M60/M85 ult), the other is
  locked permanently (red X). Per power, saved, survives death.
  Only /omni reset (full wipe) undoes it. 12 new branch-B
  abilities with hand-made icons, sounds, particles, cast poses:
  Emberheart Dragon Path (Dragon Breath, Flame Cyclone, Solar
  Flare) vs Phoenix Path; Storm Thunder God (Hammer Slam,
  Skyfall Hammer, God of Thunder - Thor-inspired) vs Stormcaller;
  Voidwalker Shadow Assassin (Umbral Shuriken, Death Mark, Void
  Execution) vs Riftwalker; Stonefist Titan (Titan Grip, Ground
  Shatter, World Breaker Slam) vs Earthbender.
- **Constant M100/M90 aura REMOVED** (it was laggy). Capstone =
  +20% damage + title + upgraded ult, zero constant particles.
  M90 is now Master's Focus (+10% damage). Low white particles
  appear only while healing.
- **Healing mechanic.** Kill **3 Witches + 2 Iron Golems** to
  unlock forever (progress in chat + K screen + HUD). Press **H**:
  costs 30 stamina, 8s cooldown, heals 4 HP at level 0 scaling to
  24 HP at level 50. Both-hands cast pose + soft white motes.
- **Level = Minecraft XP level, but never drops.** Omni level
  mirrors your highest XP level ever; death losing XP does not
  lower it. **Max HP grows**: +1 heart per 5 levels, cap +10
  hearts at level 50 (still killable). Ability strength +0.5%/level
  cap +25%. Healing scales with level too.
- **Power hotbar/HUD much smaller** (~65% size): 18px slots, thin
  stamina bar, tiny plate, heal/branch indicator line.
- **Casting animations** (from 1.6.0 work, first shipped here):
  small attacks raise one hand; buffs/heal raise both hands; big
  attacks hold both arms up while power gathers (shake ramp) then
  thrust release. Third person, other players, first-person lift.
- **Battle Mode / Normal Mode (press B).** Normal Mode (default):
  basic HP = half your Battle max HP, attacking powers locked,
  but healing + non-violent moves (dash/blink/veil/stone skin/
  earth wall/phoenix wings/static surge) work. Battle Mode: full
  level-scaled HP, all powers ready. Transformation burst + pose
  on switch (no constant aura), 3s toggle cooldown, HP rescales
  proportionally (no free heal), respawn in Normal Mode. HUD shows
  ⚔BATTLE / 🕊NORMAL and dims locked attacks.
- **Low-end performance pass:** particle counts cut ~45-60%
  (tier multiplier 1.0-4.5x -> 0.55-1.75x), global budget
  6000 -> 1800, per-packet clamp 700 -> 260, culling 72 -> 48
  blocks, behind-camera skip, lighter screen shake, capped AoE
  scans. Baked into the mod itself - no settings needed;
  vanilla particle option still scales as a bonus.
  See docs/PARTICLES.md for before/after counts.
- **Elemental immunity:** your own element does nothing to you.
  Storm takes no lightning damage (incl. vanilla bolts + own
  Tempest), Emberheart no fire/lava/burn damage, Voidwalker no
  wither, Stonefist no fall damage, and own ability AoE never
  damages the caster. Others still take full damage.
- **/omni command fix:** commands needed op/cheats before, so
  `/omni set` did not exist in cheats-off singleplayer. Now usable
  in singleplayer, creative, or as op (survival multiplayer still
  protected). Tab-completion, clear feedback, HUD updates
  instantly. New testing commands: /omni level <n>, /omni healunlock.
  Usage: `/omni set emberheart|stormborn|voidwalker|stonefist`,
  `/omni mastery <0-100>`, `/omni points <n>`, `/omni reset`.
- Migration: old saves load; mastery carries; branch unchosen
  until you pick at M35+; heal quest starts fresh. Network
  protocol 3 - client and server must both update. — 2026-12-22

## 1.6.0 (never released - folded into 2.0.0)

- **Casting animations.** Small attacks: the character just raises
  one hand, casts, and lowers it (~0.5s). Self-buffs raise both
  hands briefly. Big attacks/ults: both arms raised and held while
  the charge-up particles gather (shaking harder as power builds),
  then a forward thrust on release (~1s total, release lined up
  with the gather FX). Smooth eased motion blended over the vanilla
  walk/idle animation; visible in third person, to other players,
  and as a hand lift in first person. Skipped while swimming,
  flying, sleeping, riding or using an item. Server tells clients
  only after stamina is paid and the ability fires, so failed casts
  never animate. New abilities pick a cast type in the Ability
  constructor (RAISE / BUFF / CHARGE); if omitted it is guessed
  from unlock mastery (<=15 RAISE, above CHARGE). Network protocol
  bumped to 2 - client and server must both update. — 2026-12-22

## 1.5.0

- **Custom particle engine**: hand-made glow/spark/shard/ring/smoke/star
  sprites, additive blending, colour/size/alpha gradients over life,
  gravity modes (attract/swirl/rise/fall), emitter shapes (burst, ring,
  spiral, vortex, line, spokes, column, gather, cone, sphere) sent as
  one packet and simulated client-side — zero server cost, 6000-particle
  budget, distance culling. All ability effects redesigned on it
  (gather -> burst -> linger timing). See docs/PARTICLES.md. — 2026-12-22
- **Mastery now goes to 100** (per power) and means something the
  whole way. **5 abilities per power** unlock at mastery
  **0 / 15 / 35 / 60 / 85** (was 3 abilities at 0/5/10), with
  **passive skill-tree nodes** between them: M10 +10% damage,
  M25 -10% stamina cost, M40 power passive (Emberheart fire
  resistance, Storm Speed I, Voidwalker night vision, Stonefist
  knockback resistance), M55 +15% damage, M70 +50% stamina regen,
  M90 power aura, M100 **capstone** (+20% damage, blazing aura,
  upgraded ult, title on the K screen). Damage scale from mastery
  alone: 1.0x at M0, 1.75x at M50, **2.5x at M100** (before passives).
  XP curve retuned: early levels fast (20 XP to M1), ~43,000 XP
  total to M100 (ability hit +3, kill +8, surviving +2).
  `/omni mastery` accepts 0..100. Migration: saved mastery carries
  over as-is (old M10 stays M10).
- **8 new abilities:** Phoenix Wings (launch + glide) and Magma
  Eruption (lava pillars); Chain Lightning and Thunder Dash;
  Phase Strike and Void Rift (pull zone); Earth Wall (temporary
  wall, only fills air and reverts) and Meteor Fist (leap slam ult;
  Boulder Throw is now the M60 slot).
- **Skill tree screen:** K screen gained a Skill Tree tab — dark
  panel, glowing framed node icons connected by lines, bright =
  unlocked, dim = locked with requirement, next node pulses, hover
  tooltips. Stats page kept as page 1.
- **New icon style everywhere:** hand-crafted 32x32 pixel icons
  (dark purple background, glowing power-colour silhouette, light
  frame) for power logos, all 20 abilities and passive nodes; used
  in HUD slots, K screen moves list and skill tree.
- **Much bigger attack visuals**, scaling with mastery: visual tier
  up every 10 mastery (particle counts up to 4.5x, radii up to 1.6x
  at M100). Layered coloured dust + vanilla particles, impact
  flashes, triple rings/shockwaves, fire/void/stone vortexes,
  afterimage silhouettes on dashes/Blink, branching ground
  electricity on lightning, thick void tendrils, lingering scorch/
  dust rings and ember/spark afterglow for seconds.
- **Ult charge-ups** (Inferno Nova, Tempest, Void Grasp, Meteor
  Fist, Magma Eruption, Void Rift, Boulder Throw): particles gather
  inward for ~0.4s with a rising sound before release. **Screen
  shake + FOV kick** on big abilities (server decides via new
  ShakePacket, client renders).
- Ability action signature is now `(player, scale, mastery)` —
  custom powers add the `mastery` parameter; skill tree + passives
  generate automatically around any power's abilities (override
  passiveName/passiveDescription/capstoneTitle/auraParticle to
  flavour them). Icons: power/<id>.png + ability/<id>_<slot>.png.
- Fx helper grew: tier/mul/n/dust/flash/charge/vortex/afterimage/
  lingerRing/afterglow/branches/thickLine/shake/shakeNearby +
  projectile spiral trail. New SkillTree node model.

## 1.3.0 — 2026-12-22
- Rich visual effects for all 12 abilities, server-spawned so everyone
  nearby sees them: travelling Flame Bolt / Boulder projectiles with
  trails and impact bursts (damage lands on visual impact), Ember Dash
  ember trail, Inferno Nova expanding fire rings + flame spiral + smoke
  column, Lightning/Tempest electric spark bursts, rings and staggered
  strikes with spark rain, Static Surge / Shadow Veil / Stone Skin
  aura particles while active, Blink implosion/explosion void swirls,
  Void Grasp purple tendrils from enemies to you, Seismic Slam ground
  crack spokes + dust shockwave. Fitting vanilla sounds throughout.
- New `power/Fx.java` helper: burst/ring/expandingRing/spiral/line/
  spokes/aura/projectile + tick scheduling, for custom powers too.

## 1.2.0 — 2026-12-22
- K stats screen redesigned on a parchment panel: left column has
  stat points on top, then Health/Stamina/Regen/Power rows each with
  a [+] button; right column has the power logo, mastery + level EXP
  bars, and the moves list. Hovering a move shows its description
  and stamina cost (locked moves show the mastery needed).
- Original 48x48 pixel-art power logos (flame/bolt/void eye/fist)
  in assets/omni/textures/gui/power/<id>.png; logo also shown in the
  HUD power plate. Custom powers: add a logo file named after your
  power id to get the same treatment.
- Ability gained an optional description (shown in the hover
  tooltip); the old 4-arg constructor still works.
- New op command: /omni points <n> sets available stat points.

## 1.1.0 — 2026-12-21
- HUD redesigned: bottom-right vertical ability bar with dark framed
  slots, selected-slot highlight in power colour, locked slots dimmed
  with mastery requirement, bordered vertical stamina bar with numeric
  readout, power name plate, R/V/K key hints. Old wide stamina bar and
  chat-overlapping text removed. Original code-drawn frames/icons.
- Fixed K stats screen: stat buttons no longer overlap the "+0" line.

## 1.0.0 — 2026-12-21
- First release: awakening at <=3 hearts, 4 powers x 3 abilities,
  mastery + character levelling, stat points, Catalyst reroll item,
  R/V/K controls, /omni commands, AI handoff docs.
