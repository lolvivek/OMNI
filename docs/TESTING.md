# Testing Omni

Run these after any change. Be honest about what you did/didn't test —
"build passes" is not "gameplay works".

## 1. Compile (always)

```bash
./gradlew build
```

Must end with `BUILD SUCCESSFUL` and produce
`build/libs/omni-1.1.0.jar`. Fix errors; never ship a red build.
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
- [ ] `/omni mastery 10` → all abilities usable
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

## Last verified run (2026-12-21, build machine)

- Compile: PASS (javac against remapped Minecraft 1.20.1 + Forge
  47.2.0; `./gradlew build` itself could not run in that sandbox
  because Java networking was blocked there — run it on your PC).
- Dedicated server smoke: PASS — Forge server reached
  `Done (...)!` with omni-1.1.0.jar in mods/, no omni errors/crash.
  (Two unrelated ERROR lines: missing server.properties on first
  boot, Mojang key fetch blocked by sandbox network.)
- Unit checks (`src/test/java/com/omni/TestOmni.java`): PASS —
  registry (4 powers, unique ids, 3 abilities, unlocks 0/5/10),
  NBT save/load round-trip, derived stats, levelling.
- Not tested: client HUD/screen/keybinds visually, multiplayer,
  actual in-game ability feel. Needs `runClient` on a real PC.

## Last verified run (2026-12-21, v1.1.0 HUD update)

- Compile: PASS (javac vs remapped official-mappings MC+Forge,
  reobfuscated to SRG; Gradle still sandbox-blocked on build machine).
- Unit checks: PASS (27 checks, ALL TESTS PASSED).
- Dedicated server smoke: PASS — Done (79.7s), no omni errors
  (only unrelated Mojang Yggdrasil key-fetch ERROR, sandbox network).
- Headless client (Xvfb + Mesa software rendering): PASS —
  bottom-right ability bar, locked-slot dimming (M5/M10), K stats
  screen with no button overlap. Screenshots in docs/images/.
