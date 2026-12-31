# Testing Omni 4.0.0

Current version: **4.0.0 final**, Minecraft Forge 1.20.1,
protocol 31. Required on client AND server, not bundled:
GeckoLib 4.8.6 (`[4.4,5)`) + playerAnimator
1.0.2-rc1+1.20 (`[1.0.2-rc1,2)`).

**No mastery system.** Every ability/passive/ult is unlocked
at full scaling when a power is gained. There is no mastery
XP, gate or `/omni mastery` command. Code `slotTier`
0/15/35/60/85 is only a cooldown/cast-pose budget.

Be honest about what was/wasn't tested — "build passes" is
not "gameplay works".

## 1. Clean build

```bash
./gradlew clean build
```

JDK 17 + internet on first run (downloads Minecraft, Forge,
GeckoLib, playerAnimator from the repos declared in
`build.gradle`). Must end `BUILD SUCCESSFUL` and produce
`build/libs/omni-4.0.0.jar`. Check the jar's
`META-INF/mods.toml`: version 4.0.0, mandatory `geckolib`
and `playeranimator` dependencies, both sides.

## 2. Unit tests

The logic suite lives in `src/test/java/com/omni/TestOmni.java`
(1039 checks at 4.0.0: powers/moves, no-mastery NBT
migration, damage maths, suit ownership, commands). Run it
with the project's test harness and report the PASS count;
a red check blocks release.

## 3. Dedicated server smoke test

```bash
./gradlew runServer   # first run: set eula=true in run/eula.txt
```

Or drop `omni-4.0.0.jar` + GeckoLib + playerAnimator jars
into a Forge 1.20.1 server `mods/` folder. Wait for
`Done (...)!`, check the log: Omni loads, no ERROR/FATAL
mentioning `omni`, no invalid-dist class loading. Stop with
`stop`. Same jar + both deps on every client.

## 4. In-game manual test

```bash
./gradlew runClient
```

Creative world, cheats on:

- [ ] `/omni power set @s pyreheart` → awakening screen,
      click OK; all 5 moves usable immediately (R cast,
      Z/X/V select), no lock messages
- [ ] K menu: Stats + Origin page (story, `Story ends..`,
      numbered passives), no overlap at GUI scale 2 and 3
- [ ] Repeat grant for all 9 powers; cast every slot at a
      villager and a hostile, close and far; check target HP
      actually drops (effects alone are not proof)
- [ ] ARCHEART: K → Workshop, build a suit, B battle,
      double-jump flight, Y wheel; another player (even
      ARCHEART) cannot enter/recall your suit
- [ ] THE WARDEN Battle: black vision, red mob/player glow
      to 60 blocks, attack-button fist, Sculk Shockwave
- [ ] Death/respawn and logout/login: power/stats/suit kept
- [ ] Particles Minimal/off: PYREHEART fireball still visible
- [ ] `/omni admin`: power toggles + cooldowns toggle only

## 5. Sidedness check

```bash
grep -rn "net.minecraft.client" src/main/java --include=*.java \
  | grep -v "src/main/java/com/omni/client/"
# expect: no output
```

## Reporting

State build result, test count, server result, manual checks
done, and what was NOT tested (e.g. two-client multiplayer,
Epic Fight, sound by ear).
