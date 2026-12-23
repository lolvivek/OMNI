# Omni

**Survive near death. Awaken a power. Master it.**

`Minecraft 1.20.1` · `Forge 47.x` · `v3.0.2` · `MIT`

Omni is a superpower mod with **7 Main Powers**. You don't choose
yours — when damage drops you to 2 hearts, there is a rare chance
you awaken, and **what nearly killed you decides your power**.
One power per player, permanent, cast bare-handed. No weapons,
no skill tree, no settings to fix lag — performance is baked in
for large servers.

All code, names and assets are original.

## Attack GIFs

| Meteor Call (Emberheart) | Tempest ult (Storm) |
|---|---|
| ![Meteor Call](docs/images/gif-meteor-call.gif) | ![Tempest](docs/images/gif-tempest.gif) |

| Ice Spikes (Frost) | Absolute Zero ult (Frost) |
|---|---|
| ![Ice Spikes](docs/images/gif-ice-spikes.gif) | ![Absolute Zero](docs/images/gif-absolute-zero.gif) |

| Giant Tree ult (Wood) | Earth travel (Stonefist) |
|---|---|
| ![Giant Tree](docs/images/gif-giant-tree.gif) | ![Earth travel](docs/images/gif-earth-travel.gif) |

## The 7 Main Powers

| Power | Style | Ult (Mastery 85) |
|---|---|---|
| 🔥 **Emberheart** | Fire, meteors, magma | Inferno Nova |
| ⚡ **Storm** | Blue lightning, purple sparks | Tempest |
| 🌌 **Voidwalker** | Teleport, shadow, grab & throw | Void Grasp |
| 🪨 **Stonefist** | Earth, tank, throw real blocks | Meteor Fist |
| 🗿 **The Warden** | Transform, blind, vibration vision | Sonic Boom |
| ❄️ **Frost** | Ice crystal, prison, spikes | Absolute Zero |
| 🌿 **Wood** | Vine, roots, poison, giant tree | Giant Tree |

Each power has **5 moves** unlocking at Mastery
**0 / 15 / 35 / 60 / 85** (the 5th is the ult). Moves cost
**stamina**, not cooldowns, and every move has its own
casting animation.

<details>
<summary><b>Full move list</b></summary>

| Power | M0 | M15 | M35 | M60 | M85 ult |
|---|---|---|---|---|---|
| Emberheart | Flame Bolt | Ember Dash | Meteor Call | Magma Eruption | Inferno Nova |
| Storm | Lightning Strike | Static Surge | Chain Lightning | Thunder Dash | Tempest |
| Voidwalker | Blink | Shadow Veil | Phase Strike | Void Rift | Void Grasp |
| Stonefist | Seismic Slam | Stone Skin | Earth Wall | Boulder Throw | Meteor Fist |
| The Warden | Super Punch | Carry | Sculk Dive | Darkness Roar | Sonic Boom |
| Frost | Frost Shard | Ice Dash | Glacial Prison | Ice Spikes | Absolute Zero |
| Wood | Wood Whip | Root Trap | Poison Bloom | Wood Wall | Giant Tree |

Highlights: Meteor Call marks the ground and a meteor falls
(sneak+cast = bigger). Blink goes 18–32 blocks and can mark a
target to drag along. Void Grasp grabs and throws enemies
(sneak = mass grab). Boulder Throw rips a real block out of the
ground. The Warden transforms with **B** — blind, seeing only
vibration-lit blocks (sneak-tap = Sonic Pulse). Frost cages
targets in real ice blocks. Wood grows a real oak-log wall.

**Ults destroy blocks — logically.** The shape matches the
attack: Tempest craters only at strike points, Sonic Boom
tunnels along its beam, Absolute Zero breaks only where spikes
pierce and fragile blocks freeze-shatter, Giant Tree bursts
only at trunk/root points. Protected blocks (bedrock, obsidian,
containers, portals…) are always safe, destroyed blocks drop
nothing, and `mobGriefing` is respected.

</details>

## Awakening

With no Main Power, damage that drops you to **2 hearts or
less** rolls once. It's rare: **3%** on the first near-death,
rising with every failure (3 → 6 → 10 → 15 → 22 → 30 → 40 →
**50% cap**), 10-minute cooldown between rolls, and you must
heal above 3 hearts to re-arm.

**Failure is silent** — no message, no sound. You never know a
roll happened. Success is loud: burst, title, heal to half,
server announcement.

| What nearly kills you | You awaken |
|---|---|
| Fire, lava, Blaze | 🔥 Emberheart |
| Lightning, Phantom, thunderstorm | ⚡ Storm |
| Fall, void, Enderman | 🌌 Voidwalker |
| Explosion, crushing, Iron Golem | 🪨 Stonefist |
| Freezing, powder snow, Stray | ❄️ Frost |
| Poison, Witch | 🌿 Wood |
| Warden, sonic boom, deep dark | 🗿 The Warden |
| Anything else | Random starter (never Warden) |

## Connection passives

Your power works on the world, not just in fights:

- ⚡ **Storm** — sneak + right-click redstone (empty hand):
  the whole **1 chunk** is powered at strength 15. Double-sneak
  stops. (Yes, TNT in the chunk ignites.)
- 🔥 **Emberheart** — sneak + right-click a furnace: it smelts
  **without fuel** until double-sneak. Also lights campfires
  and candles.
- 🪨 **Stonefist** — sneak + jump: aim down for a pit, forward
  for a tunnel, up-forward for a staircase out. Natural earth
  only, blocks come back, **ores and crafted base blocks never
  sink** — no raiding through stone-brick walls.
- 🌿 **Wood** — slow silent healing near trees / in a forest.
- Your own element never hurts you (fire, lightning, freezing,
  poison, fall damage for Stonefist…).

## Progression

- **Mastery 0–100** per power: damage scales 0.70× → ~2.0×,
  visuals grow, passives unlock at M10/25/40/55/70/90, and
  M100 is the capstone (damage + title).
- **Level** mirrors your highest XP level and never drops,
  even after death: +1 heart per 5 levels (cap +10), up to
  +25% ability strength. Stat points go into Health, Stamina,
  Regen or Power on the **K** screen.
- **Healing:** kill **3 Witches + 2 Iron Golems** to unlock
  forever, then press **H**. Scales with level.
- **Battle / Normal (B):** Normal = 10 hearts base, attacks
  locked, healing and non-violent moves allowed. Battle =
  full HP, all moves. The Warden transforms in Battle Mode.

## Controls

| Key | Action |
|---|---|
| **R** | Cast selected move |
| **Z** / **↑** | Select move up |
| **X** / **↓** | Select move down |
| **V** | Next move |
| **K** | Stats / passives |
| **H** | Heal (after the quest) |
| **B** | Battle / Normal toggle |

All rebindable in Options → Controls → Omni. The HUD shows
your actual keys.

![Omni ability-bar HUD](docs/images/omni-hud-v5.png)

## Install

1. Install **Forge 1.20.1 (47.x)**.
2. Download `omni-3.0.2.jar` from
   [Releases](https://github.com/lolvivek/OMNI/releases).
3. Drop it in your `mods/` folder. On a server, **every player
   and the server** need the same version.

## Commands (admin)

Every admin action takes an optional player name
(tab-completes). No name = yourself.

```
/omni help                     clickable help
/omni power set Steve frost    set Steve's Main Power
/omni mastery set Steve 50     set Steve's mastery
/omni level Steve 30           set Steve's level
/omni heal unlock Steve        complete Steve's heal quest
/omni info Steve               show Steve's data
/omni reset Steve              wipe Steve's data (confirm)
```

## For developers

Build with JDK 17: `./gradlew build` → `build/libs/omni-3.0.2.jar`.

- [AGENTS.md](AGENTS.md) — read this first (AI assistants too)
- [docs/POWER_TEMPLATE.md](docs/POWER_TEMPLATE.md) — add your
  own power: one class + one registration line
- [docs/BALANCE.md](docs/BALANCE.md) — damage tables, ult rules
- [docs/TESTING.md](docs/TESTING.md) — build/server/gameplay tests
- [docs/ROADMAP.md](docs/ROADMAP.md) — what's planned
- [CHANGELOG.md](CHANGELOG.md) — version history

## License

MIT — see [LICENSE](LICENSE). Use, modify and distribute with
attribution.
