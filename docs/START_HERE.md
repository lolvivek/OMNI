# Omni 4.0.0 — Start Here

## Play

1. Install **Forge 1.20.1**.
2. Put these three jars in `mods/` (client AND server,
   same versions everywhere):
   - `omni-4.0.0.jar`
   - GeckoLib 4.8.6 for Forge 1.20.1
   - playerAnimator 1.0.2-rc1+1.20
3. Start the game, make a world. Survive near-death damage
   and you may awaken — what nearly killed you decides your
   one permanent Main Power. All moves/passives/ult are
   unlocked immediately; there is no mastery system.
4. Keys: **R** cast, **Z/X/V** select move, **K** stats /
   Origin / Workshop, **H** hold to heal, **B** battle mode,
   **Y** wheel. Rebindable in Controls.

Testing shortcut (cheats on): `/omni power set @s pyreheart`
(names: pyreheart, tempest, umbra, titanfist, warden,
winterfall, heartwood, soulforge, archeart).

## Continue building with your AI

Start every session with:

> Read AGENTS.md first. Follow its rules. Build with
> ./gradlew build and run docs/TESTING.md checks before
> saying done.

## If something breaks

- Crash on start: check Forge 1.20.1 and that GeckoLib +
  playerAnimator are installed on BOTH client and server.
- Keys do nothing: Options, Controls, Omni — check conflicts.
- Send the crash log with your bug report.
