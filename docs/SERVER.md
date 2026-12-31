# Omni on a large server (Oracle Cloud notes)

> **dev26 supersedes mastery references below:** mastery system removed — all abilities/passives/ult unlocked at full scaling when a power is gained; no mastery XP/gates/command/config. Historical numbers kept for reference.


Omni is built to stay light on a big multiplayer server. Target:
**50+ players casting at once without Omni dropping TPS.**

## Install

- **Java 17** (required by Forge 1.20.1).
- Put the **same `omni-<version>.jar`** in the server `mods/` folder
  **and** in every player's client `mods/`. Versions must match
  (network protocol is checked; mismatched clients can't join).
- Forge **1.20.1-47.x** on both sides.

## Oracle Cloud sizing / flags

- Always-Free Ampere (ARM) shapes run Forge fine with a Java 17
  ARM build. Give the JVM most of the instance RAM but leave
  ~1 GB for the OS, e.g. on a 12 GB instance:

  ```
  java -Xms8G -Xmx8G -XX:+UseG1GC -XX:+ParallelRefProcEnabled \
       -XX:MaxGCPauseMillis=200 -jar forge-server.jar nogui
  ```

- `server.properties` tips for player count over view distance:
  `view-distance=6` (or 5), `simulation-distance=4` (or 3),
  `sync-chunk-writes=false`. Chunk loading and entity ticking —
  not Omni — are what usually eat an Oracle box.
- Open the Minecraft port (25565) in the Oracle security list
  **and** the instance firewall.

## Server-cost audit (what Omni actually does per tick)

- **Per player per tick:** stamina regen = a few float ops. No
  entity scans, no block scans, no world queries.
- **Sync packets:** only while stamina is refilling, every
  10 ticks (2/sec), **staggered by entity id** so players never
  all sync on the same tick. Packet = one small NBT tag, sent
  only to that player.
- **Passive effects / level mirror:** checked once a second per
  player, also staggered.
- **Abilities:** event-driven (key press → packet). AoE scans are
  bounded boxes around the caster, capped target counts, and run
  once per cast — never per tick. Visual effects are **one packet
  per effect** to tracking players only; clients simulate the
  particles (zero server particle ticking, no particle entities).
  Client particle budget is capped (1800) with distance culling.
- **Anti-spam / anti-cheat (all server-checked):** stamina,
  mastery unlocks, Battle-Mode gate, heal cooldown + quest,
  mode cooldown are validated on the server; clients only send
  "I pressed a key". Rate limits: casts ≥5 ticks apart, move
  cycle ≥3, mode toggle 3 s, heal 8 s.
- **Loot injection:** adds one small pool to 7 vanilla chest
  tables at data-load time (2% random starter scroll, 4%
  ancient city/bastion, +4% Warden pool in ancient city;
  NO scrolls in the End). Zero per-tick cost. Mob scroll
  drops roll once per player kill (1-2%, Warden 10%).
- **Persistence:** per-player capability NBT (learned powers,
  mastery per power, stats, level, heal quest, mode). Survives
  death, logout and server restart. No world-level scans.
- **Multiple casters:** no shared mutable state except the
  scheduled-effects list (visuals only, ticked once per server
  tick, entries expire in seconds).

## Gameplay rules on a PvP server

- Abilities **do damage players** (PvP server default). Your own
  element never hurts you (Storm lightning, Emberheart fire,
  Voidwalker wither, Stonefist fall), and your own AoE never hits
  you. There is no friendly-fire toggle yet — teams are a future
  phase (see ROADMAP).
- **Grief protection:** abilities do not break blocks. The only
  block change is Earth Wall: fills **air only** with cobblestone
  and removes itself after 6 seconds. Note: Storm lightning
  can ignite ground like vanilla lightning — keep `doFireTick`
  in mind around wooden builds.
- Normal Mode = vanilla hearts (20 HP + half bonus, never below
  10 hearts), attacks locked, heal/movement allowed. Battle Mode
  = 20 + full bonus. Toggling rescales current HP proportionally
  (no free heal exploit), 3 s cooldown, respawn in Normal.
- `/omni` commands: usable in singleplayer/creative/op only —
  normal survival players on a server cannot cheat with them.

## v2.2.0 notes (grab / boulder)

- **Void Grasp mass grab** is capped (16, M100: 20) and only
  active grabbers cost per-tick steering; rope-coil particles are
  staggered (each target every 3 ticks). Players break free in 3s.
- **⚠️ Boulder Throw grief warning:** it rips a REAL block out of
  the world and the hole stays. Protected: bedrock, obsidian,
  deny list (command/structure/portal/spawner/beacon...), anything
  with a block entity (chests/furnaces/spawners - inventories are
  safe), and blocks harder than mastery allows (M60 ≈ hardness 7,
  M100 ≈ 10; obsidian 50 never). Common terrain/stone/wood CAN be
  ripped - on a public server, protect spawn/builds with your
  claim plugin (Omni does not integrate claims yet) or expect
  holes. Thrown blocks break on impact and never drop (no duping).
- Protocol **5**: server and all clients must run v2.2.0.

## v2.3.0 notes (blind warden / blink mark / punch)

- **Warden blindness** is server-applied Blindness + Darkness
  refreshed every second while transformed, removed on revert;
  the black overlay is client-side. Teal outlines are client-only
  (range 24) - no extra server entity scans.
- **Blink** range 18-32 blocks by mastery, server-stepped with
  collision checks (can't blink through walls or suffocate).
  **Blink Mark** teleports one marked mob/player with the caster
  (30s mark, line-of-sight to mark, bosses/creative immune,
  extra stamina). One map entry per marker, particles every
  5 ticks - negligible server cost. PvP note: a Voidwalker can
  drag a marked player up to 32 blocks - that's the move.
- **Super Punch** reach is melee (~3.5 blocks form / ~3.0 normal).
- Protocol **6**: server and all clients must run v2.3.0.

## v2.4.0 notes (sculk sense blind navigation)

- **Warden Vision is 100% client-side.** Vibration-lighting
  block scan is throttled (every 15 ticks / on move), capped at
  1200 blocks / 64 vibration events. No packets, no server
  scans, no TPS cost on a large server. Protocol stays **6**;
  clients should still update together for the feature.
- Blindness itself is unchanged (server Blindness + Darkness).

**IMPORTANT:** set `allow-flight=true` in server.properties - dash/leap/slow-fall moves otherwise trigger vanilla floating kicks.

## v2.7.0 notes (Meteor Call, wings removed, Z/X select)

- **Phoenix Wings are deleted** (model, flight, feather HP,
  cooldown, packet). Players who logged out mid-flight in an old
  version get flight turned off + 10s slow falling on login.
- **Meteor Call** (Emberheart M35): server-authoritative, one
  scheduled impact, capped particles, no block destruction -
  crater scorch is temporary magma/blackstone on whitelisted
  natural ground only and reverts after 10s. 18s cooldown
  (sneak big meteor 26s), saved per player.
- **Move selection:** Z/Up = previous, X/Down = next, V = next
  (unchanged). Wraps around, locked moves selectable (shows
  requirement). All rebindable in Controls.
- **Main Power (v2.7.0):** one per player, permanent. Scrolls
  cannot change it (not consumed on rejection); admin `/omni
  power give|set|remove|reset` is the only override. Migration:
  multi-power saves keep the active power as Main, rest dropped.
- Protocol **8**: server and all clients must run v2.7.0.

## v3.1.0 server protections + config

Forge SERVER config: `<world>/serverconfig/omni-server.toml`
(created on first start). Client: `config/omni-client.toml`.

| Key | Default | Meaning |
|---|---|---|
| awakening.baseChance | 0.03 | First-roll awakening chance |
| awakening.pityCap | 0.50 | Pity cap after many fails |
| awakening.cooldownMinutes | 10 | Between awakening rolls (per player; alt-farming still needs near-death + heal above 3 hearts each time) |
| protection.ultBlockDestruction | true | Ultimates destroy blocks |
| protection.spawnProtectionRadiusOptIn | **0 (OFF)** | No spawn protection by default: ults, thrown weapon, earth sink, Frostwalker, Wood Build all work at spawn - players must save their own base. Admins who want protection set a radius (e.g. 64). Old `spawnProtectionRadius` key (pre-3.6.0, default 64) is ignored on purpose so existing worlds switch OFF; delete it from the toml. |
| protection.pvpDamageScale | 0.60 | Ability (magic) damage vs players |
| performance.particleCap | 1800 | Client particle budget |
| hudScale (client) | 1.0 | Ability HUD size 0.5-2.0 |
| building.woodBuildCap | 256 | Max PERMANENT Wood Build pieces per player. At cap placement is refused (message), oldest never auto-removed; sneak+attack own piece dismantles. Pieces are real blocks - they stay until broken/dismantled, even across restarts. Spawn protection OFF by default also means builds work at spawn. |
| repair.groundRepairEnabled | true | TITANFIST ground repair: blocks Omni abilities destroy are tracked per dimension (SavedData `omni_destroyed_ground`) and restored as their original type from the K menu (16-block radius, 25 + 0.05/block stamina, 10s cooldown). Ores return as host rock, valuables as stone, TNT as dirt; containers/bedrock/spawners never return; carried blocks (Boulder rip, Spectral grab) are not tracked. Off = nothing tracked, repair refused. |
| repair.groundRepairMaxTracked | 20000 | Max destroyed blocks tracked per dimension (oldest forgotten first). |
| repair.groundRepairMaxAgeDays | 7 | Game-days a destroyed block stays repairable. 0 = never expires. |

- **Temp blocks survive restart:** earth sink + Frostwalker
  register originals in SavedData (`omni_temp_blocks`);
  leftovers restore on level load (never overwriting a block
  placed after a crash). Ice dash/prison and wood wall/tree
  still restore in-game only (short-lived, air/log blocks).
- **Death/logout cleanup:** grab, boulder, blink mark, storm
  connection, ember connection, warden form and double-sneak
  state are all cleared on death/logout/dimension change.
