# Changelog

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
  resistance, Stormborn Speed I, Voidwalker night vision, Stonefist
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
