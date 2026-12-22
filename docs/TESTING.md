# Testing Omni

Run these after any change. Be honest about what you did/didn't test —
"build passes" is not "gameplay works".

## 1. Compile (always)

```bash
./gradlew build
```

Must end with `BUILD SUCCESSFUL` and produce
`build/libs/omni-1.3.0.jar`. Fix errors; never ship a red build.
Needs JDK 17 + internet on first run (downloads Minecraft/Forge).

## 2. Dedicated server smoke test (always for common/server changes)

```bash
./gradlew runServer
# first run creates run/eula.txt -> set eula=true, run again
```

Wait for `Done (...)! For help, type "help"`, then type `stop`.
Check the log (`run/logs/latest.log`):

- `Omni` mod loads, no `ERROR`/`FATAL`/crash mentioning `omni`
- No `Attempted to load class ... for invalid dist DEDICATED_SERVER`
  (that means client code leaked into common code — see AGENTS.md
  sidedness rule)

Scripted version:

```bash
mkdir -p run && echo "eula=true" > run/eula.txt
(sleep 90; echo stop) | ./gradlew runServer --console=plain
grep -iE "omni|ERROR|FATAL" run/logs/latest.log | head -50
```

(Adjust the sleep to your machine; first run is slower.)

This catches: mod loading, registration, capability attach, command
registration, sidedness crashes. It does **not** test gameplay feel,
HUD, screen, or keybinds.

## 3. In-game manual test (gameplay changes)

```bash
./gradlew runClient
```

Create a creative world with cheats, then check:

- [ ] `/omni set emberheart` → awakening message, HUD bar appears
- [ ] **R** uses Flame Bolt, stamina drains; **V** cycles abilities
      with lock message at mastery 0 for slots 1/2
- [ ] `/omni mastery 100` → all abilities usable, biggest visual tier
- [ ] `/omni mastery 0` → slots 1-4 locked (M15/35/60/85), lock message shows
- [ ] K → Skill Tree tab: nodes bright/dim correctly at M0/M40/M100, hover tooltips
- [ ] **K** screen shows power/mastery/stats; spend a point
      (give yourself one via `/omni reset` + kills, or test after
      levelling) and confirm values change
- [ ] Catalyst: get from creative tab (Ingredients) or craft it,
      right-click → different power, mastery of old power kept
      (reroll back / check `/omni set` + K screen)
- [ ] Awakening: `/omni reset`, survival mode, take damage down to
      ≤3 hearts without dying → random power awakens
- [ ] Death: die and respawn → power/stats/mastery still there
- [ ] Logout/login → data still there, HUD correct
- [ ] Repeat spot-checks for any power/ability you changed

## 4. What cannot be tested headless

Client-only code — **HUD rendering, K screen layout, keybind feel,
particles/sounds** — needs a real client (`runClient`) and eyes.
A server smoke test passing does not prove these work. Say so in
your report if you couldn't run the client.

## 5. Sidedness quick check (no build needed)

Common/server code must not reference client classes:

```bash
grep -rn "net.minecraft.client" src/main/java --include=*.java \
  | grep -v "src/main/java/com/omni/client/"
# expect: no output
grep -rn "com.omni.client" src/main/java --include=*.java \
  | grep -v "src/main/java/com/omni/client/"
# expect only: OmniMod (DistExecutor) and SyncDataPacket -> ClientData
# (ClientData has no client-only imports, by design)
```

## Reporting test results

State: build result, server smoke result (mod loaded? errors?),
manual checks done, and what was **not** tested. Example:

> Build: PASS. Server smoke: PASS, no omni errors in log.
> Manual: tested Emberheart abilities + K screen in runClient.
> Not tested: multiplayer, other powers.

## Last verified run — 1.5.0 (2026-12-22)

- Compile: PASS (34 classes, official mappings; reobfuscated to SRG).
- Unit tests: ALL TESTS PASSED (5 abilities/power, unlocks 0/15/35/60/85,
  mastery cap 100, XP curve total 43,135, skill tree 12 nodes/power,
  passive maths, NBT round-trip, old-mastery carry-over).
- Dedicated server smoke: PASS (reached Done, omni 1.5.0 loaded).
- Headless client: PASS — real screenshots of HUD ability icons, parchment
  stats page (5 moves), skill tree at M40 and M100, node hover tooltip;
  video of 11 abilities at mastery 100 at night (incl. all 8 new
  abilities), custom particle engine glow visible; dedicated server
  smoke confirms no client particle classes load server-side.
- Not verified: Gradle build in the Muse VM (sandbox blocks Java
  networking); manual compile pipeline used instead. On a normal PC with
  JDK 17 + internet, `./gradlew build` is the route.
