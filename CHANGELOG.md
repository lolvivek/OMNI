# Changelog

## 4.0.0-dev69 (pre-release)
- Published as a GitHub pre-release with `omni-4.0.0-dev69.jar`.
- Includes the v4 changes documented in the dev68 and earlier
  entries below and in `RELEASE_NOTES_v4.md`.
- Requires Minecraft 1.20.1, Forge 47.4.10 and Java 17;
  GeckoLib 4.8.3 and Curios 5.14.1 are optional.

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
