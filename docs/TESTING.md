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

- [ ] `/omni set emberheart` → POWER LEARNED message, HUD bar appears
- [ ] **R** uses Flame Bolt, stamina drains; **V** cycles abilities
      with lock message at mastery 0 for slots 1/2
- [ ] `/omni mastery 100` → all abilities usable, biggest visual tier
- [ ] `/omni mastery 0` → slots 1-4 locked (M15/35/60/85), lock message shows
- [ ] K → Passives tab: list bright/dim correctly at M0/M40/M100, hover tooltips
- [ ] **K** screen shows power/mastery/stats; spend a point
      (give yourself one via `/omni reset` + kills, or test after
      levelling) and confirm values change
- [ ] Awakening: `/omni reset`, take fire damage to ≤2 hearts →
      usually NOTHING happens (silent fail, 3% first try);
      `/omni awakening info` shows attempts 1, chance 6%
- [ ] `/omni awakening force`, heal above 3 hearts, take fire
      damage to ≤2 hearts → AWAKENED Emberheart (burst, title,
      heal to half, server announcement, HUD appears)
- [ ] Cause check: force again after reset, fall damage →
      Voidwalker; explosion → Stonefist; deep dark → Warden
- [ ] Scrolls legacy only: no scrolls in chests/mob drops/
      crafting; admin `/omni scroll give` still works, second
      scroll rejected + kept; admin power set overrides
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
  mastery cap 100, XP curve total 43,135, 5 moves/power + 7 passives,
  passive maths, NBT round-trip, old-mastery carry-over).
- Dedicated server smoke: PASS (reached Done, omni 1.5.0 loaded).
- Headless client: PASS — real screenshots of HUD ability icons, parchment
  stats page (5 moves), passives list at M40 and M100, hover tooltip;
  video of 11 abilities at mastery 100 at night (incl. all 8 new
  abilities), custom particle engine glow visible; dedicated server
  smoke confirms no client particle classes load server-side.
- Not verified: Gradle build in the Muse VM (sandbox blocks Java
  networking); manual compile pipeline used instead. On a normal PC with
  JDK 17 + internet, `./gradlew build` is the route.

## Last verified run — 2.9.0 Frost + blue Storm (2026-12-23)

- Compile: PASS (manual pipeline, reobfuscated SRG, jar 2.9.0).
- Unit tests: 300 PASS (6 powers, 30 moves, 6 distinct ult poses,
  freeze->Frost cause, generic 5 starters, Frost balance/prison
  maths, Storm colour 0x2EA6FF).
- Dedicated server smoke: PASS (Done ~20s, omni 2.9.0, no omni
  errors; Yggdrasil auth error = sandbox networking only).
- Headless client proof `omni-v29-proof.mp4` (92s, labelled):
  freezing near-death -> AWAKENED Frost, all 5 Frost moves played
  (shard, ice-block dash trail, ice prison cage, spike models,
  Absolute Zero blizzard + crater + frozen ground), K screen,
  Storm Lightning Strike + Tempest blue with purple accents.
  Note: Frost Shard crystal is fast/end-on from behind, hard to
  catch in stills; model verified in game (summoned crystal +
  spike models clearly render).
- Not verified: `./gradlew build` in VM (sandbox); multiplayer
  with real players; Glacial Prison on a real player (mob cage
  verified, player 2s/mineable by code + unit maths).
