# Changelog

## 4.0.0 (final)
- Audit consistency fix: version 4.0.0 everywhere
  (gradle.properties, mods.toml, README, docs);
  mastery removed in code and docs (slotTier is a
  cooldown budget, not a gate); GeckoLib 4.8.6 +
  playerAnimator declared in build.gradle and
  mods.toml; testing/start docs rewritten current.
- Final release. Same content as the dev69 checkpoint
  with final version naming: 9 powers incl. ARCHEART
  suits/Workshop/flight, no mastery gating, awakening
  origin screen, K Origin stories/plain passives,
  glossy icons, Warden wiki-scale/red-glow vision,
  builder-locked suits, original suit textures.
  Requires Forge 1.20.1 + GeckoLib 4.8.6 +
  playerAnimator 1.0.2-rc1+1.20 client and server,
  same jar both sides.
- ARCHEART suit textures are now original Omni designs
  drawn from scratch in tools/make_original_suit_skins.py.
  MODEL22 silver/cyan frost, MODEL23 white/red/black
  gravity, MODEL24 red/gold solar and MODEL25
  white/silver/black arc keep their colour identities
  with new panel layouts, visors, cores and glowmasks.
  Hidden legacy MODEL03 texture replaced too, so no
  supplied/NovaSkin suit texture remains in the jar.
  Suit geo seals regenerated from the new textures.

## 4.0.0-dev68 (local, no push)
- Dev67 excessive effects reverted (owner: too much,
  rest old ones are peak). Only PYREHEART fire (flame
  sprite) stays visible with particles off/Minimal.
  Everything else restored old behaviour: Emitters and
  suit jets respect vanilla particle quality scaling,
  non-fire particles spawn via level.addParticle, and
  Fx burst/ring/line vanilla types use sendParticles
  again (dev67 custom mapping deleted).

## 4.0.0-dev67 (local, no push)
- Particles OFF/Minimal bug: important ability effects
  now custom-rendered and always visible regardless of
  Minecraft particle setting. Emitters/SuitFlames ignore
  particle quality scaling and spawn bypassing vanilla
  addParticle gate; all server sendParticles converted
  to Fx custom emitters (vanilla types mapped to Omni
  sprites); cast/suit client particles custom too.
  PYREHEART slot1 fireball visible with particles off.

## 4.0.0-dev66 (local, no push)
- PYREHEART extinguish rework: aim at fire (burning
  entity, fire block, lit campfire/candle/furnace)
  + sneak extinguishes it, no click, 16 blocks.
  Old sneak+right-click extinguish removed completely
  (right-click only lights/connects now).

## 4.0.0-dev65 (local, no push)
- TITANFIST: Earth Wall cooldown 1s, Boulder Throw
  cooldown 24s -> 8s. Boulder damages anything in
  its flight path (swept, once per entity) and
  smashes a small number of soft blocks along the
  path (cap 6, chunk 10, repair-tracked).
- SOULFORGE bug fix: spear/chakram slash scan missed
  close targets (nearby cap vs 56 range) - attacks
  passed through a villager in front with no damage.
  Whole segment scanned now; villagers are valid
  orbit/auto-slash targets.

## 4.0.0-dev64 (local, no push)
- THE WARDEN mob detection like players: mobs always
  sensed within 60 blocks in Battle vision, red glow
  visible far through darkness, moving or still.

## 4.0.0-dev63 (local, no push)
- Level up text (dev62): exactly "Level up (lvl)".
- ARCHEART suit sharing REMOVED: every suit belongs
  to the user who built it (creator UUID). Nobody
  else - even another ARCHEART user - can enter,
  possess, place, load dust into, lock, recall or
  wear it. Server-side enforced on every path; a
  suit locked under the old sharing rule auto-
  unlocks for a non-owner. Legacy unowned suits are
  claimed once by their owner on enter/possess.
- K menu: action buttons + ? icon no longer overlap
  the Origin page; tooltip wrapped + clamped inside
  the window, flips at edges.

## 4.0.0-dev62 (local, no push)
- Leveling up now says exactly "Level up (lvl)"
  (e.g. Level up (5)), clean, no extra text.
  Both character-level and Omni peak-level
  messages use it; stat points still granted.

## 4.0.0-dev61 (local, no push)
- THE WARDEN form wiki-scale (mob: 500 HP, melee
  30 Normal/45 Hard, 1.8s melee cooldown, shield
  disabled 5s, sonic ignores armor, knockback
  immune; owner died twice fighting one in form):
  +134 HP (~200 total), knockback immune, Super
  Punch base 16 (~30 fresh, ~44 max Power),
  ATTACK button empty-hand fist in form = 30 at
  full charge (vanilla charge curve spammed),
  punches disable raised shields 5s, Battle sonic
  boom uses real sonic_boom damage (ignores
  armor/shields, base 14 x scale). Still killable:
  slow, blind, stamina drain, death-save exhausts.

## 4.0.0-dev60 (local, no push)
- THE WARDEN vision: OLD masterpiece restored exactly -
  Blindness + Darkness + heavy black overlay (0xA8);
  dev44 clearer vision (no Blindness, 0x55 overlay,
  ground visible) rejected/removed.
- Mobs AND players glow RED in Warden vision only;
  players sensed within 60 blocks. Vibration-lit
  blocks stay teal.

## 4.0.0-dev59 (development checkpoint, not released)

- K menu: removed ALL UNLOCKED text everywhere
  (right title + header + level line).
- THE WARDEN stronger like the original mob (Battle
  form): +50 HP, +14 armor, +8 toughness, 0.9
  knockback resist, takes 45% less damage, punch
  9x scale, sonic boom 18x scale. Still killable:
  slow, form drains stamina, death-save exhausts.
- Warden vision: players within 60 blocks glow
  red, only in Warden vision (client-side).
- Warden slot 2 Carry REPLACED by Sculk Shockwave:
  highlights all mobs/players within 10 blocks,
  then sculk rings + damage (9 centre -> 4 edge)
  + knockback. New icon.

## 4.0.0-dev58 (development checkpoint, not released)

- K Origin: passive headtext ("1st Passive ability:")
  highlighted with a textured band in the power's own
  colours (banded primary->secondary, pixel speckle,
  top highlight/bottom shade, accent edge), darkened
  toward the deep tint so white text stays readable.
  Plain description text untouched.
- ECC double-activation bug hunt (3 parallel audits:
  input/packets, cast charge paths, passive/event/
  animation) - fixes: ability damage carries attacker
  (indirectMagic; PvP scale/veil-break/kill credit now
  fire, suit punch melee-only), lightning one cast =
  one charge (50t dedupe worn/held/stand/ground),
  sneak+hold interact debounce, respec duplicate token
  guard, Giant Tree/Sculk Dive duplicate-cancel lockout,
  Spectral punch 7t floor + crossbow draw guard,
  Workshop BUILD 20t server floor, suit switch blocked
  in Battle (cooldown rotation), Twin release lockout,
  Thunder Stream double-damage removed, Thunder recall
  spam no-op, Fx.vortex double-emit, TempestCharge dust
  kept with no suit, double-sneak tap/cast guards +
  connection-stop priority, Boulder/Spectral vanilla
  attack/use cancel, Repulsor hold pose refresh.

## 4.0.0-dev57 (development checkpoint, not released)

- K Origin page: old generic passive rows deleted.
  After the story it now reads "Story ends..", blank
  line, then plain numbered passives only, e.g.
  "1st Passive ability: Fire cannot hurt you. Always
  on, nothing to press." Real passives per power,
  plain English, how to use each.

## 4.0.0-dev56 (development checkpoint, not released)

- Awakening: TITANFIST stone man REMOVED - just a huge
  faceted rock sliding/dropping onto the title, small rock
  parts on the OK button, loop. HEARTWOOD treant walk
  REMOVED - grows from the title centre, vines spread over
  the title letters with leaves/blooms, loop. No sprite
  sheet/tile for either (deleted); other 7 unchanged.
- K menu: Passives page renamed ORIGIN. Full dramatic
  fantasy origin story per power (power/OriginStories),
  then PASSIVE ABILITIES list with how to use each,
  scrollable wrapped column + scrollbar, no overlap.

## 4.0.0-dev55 (development checkpoint, not released)

- Awakening beings remade ORIGIN TRUE FORM only (owner
  rejected dev54: "Animation are not humans and no that
  is not wardon", then: no humans/monsters where the
  origin is not one, no forced humanoid): PYREHEART
  phoenix bird, TEMPEST living storm cloud, UMBRA void
  shadow being, TITANFIST earth titan, THE WARDEN real
  Warden (bulky, horns, long arms, chest cavity + rib
  arcs + soul core, no eyes), WINTERFALL ice shard
  being, HEARTWOOD treant, SOULFORGE soul-forge spirit,
  ARCHEART armored suit. Boxy vanilla proportions,
  straight box limbs, 2px texture patches, hue-shift
  ramps, dark selective outline
  (tools/make_pixel_sprites.py rewritten). Traverse,
  midway signature, continue, flipped return, loop
  until OK - structure unchanged.
- Title effects (owner): HEARTWOOD vines grow/spread
  over the title letters with leaves + blooms, loop;
  WINTERFALL snow falls, collects/builds on top of the
  letters like a roof, icicles, melt/reset loop;
  TITANFIST large rock slides/drops from top onto the
  title with bounce + dust, small stones under title
  and on top of OK button, loop.
- Box outline removed entirely for all powers (owner
  "eww"); themed backdrop/tile and coloured textured
  per-power OK button kept. Screen stays until OK, Esc
  does not close, chat clean, unlocking player only.
- K menu GUI-scale fix: at GUI scale 3 passives rows
  overlapped and the capstone title collided with
  ALL UNLOCKED; tight-row metrics + title clip fixed,
  verified full-size at scale 3; all 9 powers Stats +
  Passives captured at scale 2.
- 1029 tests PASS, dedicated server Done with exact
  dev55 jar both sides, capture475/475b/475c proof.

## 4.0.0-dev54 (development checkpoint, not released)

- All 9 power icons remade Codixel style (owner reference
  image, style only, nothing copied): glossy elemental
  emblem, thick dark outline, saturated hue-shift gradient
  bands, bright core highlight, inner glow rim, sparkle
  accents, readable silhouette at HUD size. Original
  emblems in tools/make_power_icons.py: PYREHEART flame,
  TEMPEST cloud + bolt, UMBRA crescent, TITANFIST rock
  peaks + amber core, THE WARDEN horns + chest core,
  WINTERFALL snowflake crystal, HEARTWOOD flower + leaves,
  SOULFORGE soul sword + wisps, ARCHEART core ring + wing
  plates. Same gui/power/<id>.png paths, so K screen logo
  and HUD pick them up everywhere power icons are used.
  Includes dev53 mob/player midway-signature awakening.
- ALL 60 ability icons remade in the same glossy emblem
  style (tools/make_ability_icons.py): one clean readable
  motif per move - fireball, dash wing, meteor + target,
  eruption, nova; bolt, thunder axe, chain nodes, storm
  fly, tempest; blink portal, veil, phase slash, rift,
  grasp hand; slam fist, stone shield, brick wall,
  boulder arc, meteor fist; punch, carry crate, sculk
  dive, roar, sonic rings; shard, ice dash, prison bars,
  spikes, absolute zero; whip, root trap, bloom, build
  house, giant tree; spear, chakrams, spectral hands,
  crossbow, hammer; suit repulsor/missiles/twin beam per
  suit tint plus cryo snare, glacial cataclysm, gravity
  well, event horizon, solar flare, sunfall barrage, arc
  chain, twin thunder stream. Same gui/ability paths.


## 4.0.0-dev53 (development checkpoint, not released)

- Awakening pixel classification (owner): mob-inspired
  powers show the Minecraft mob walking, midway signature
  move, continue (Warden sonic boom, Enderman teleport,
  stray frost arrow, iron golem ground slam); non-mob
  powers show a pixel player using the power traversing
  both directions with signature midway (fire wings +
  fireball, storm flight + bolt, vine whip + roots, soul
  sword + spectral slam, suit repulsor). 16-frame sheets.

## 4.0.0-dev52 (development checkpoint, not released)

- Codixel-method pixel awakening animations, themed box,
  coloured + textured per-power OK button, stays until OK.

## 4.0.0-dev51 (development checkpoint, not released)

- Pixel-art awakening screen, traverse loop, OK dismiss.

<!-- Older entries were lost in a dev54 file-edit accident
     and summarised above; full history lives in
     omni_skill references/current-state.md. -->
