<p align="center"><img src="docs/images/logo.png" alt="Omni logo" width="180" /></p>

# Omni

**Survive near death. Awaken a power. Master it.**

`Minecraft 1.20.1` · `Forge 47.x` · `v3.6.5` · `MIT`

Omni is a superpower mod with **8 Main Powers**. You don't choose
yours — when damage drops you to 2 hearts, there is a rare chance
you awaken, and **what nearly killed you decides your power**.
One power per player, permanent, cast bare-handed. No weapons,
no skill tree, no settings to fix lag — performance is baked in
for large servers.

All code, names and assets are original.

## Attack GIFs

| Fireball (PYREHEART) | Meteor Call (PYREHEART) |
|---|---|
| ![Fireball](docs/images/gif-fireball.gif) | ![Meteor Call](docs/images/gif-meteor-call.gif) |

| Thunder Weapon Throw (TEMPEST) | Void Grasp (UMBRA) |
|---|---|
| ![Thunder Weapon Throw](docs/images/gif-thunder-throw.gif) | ![Void Grasp](docs/images/gif-void-grasp.gif) |

| Shadow Veil (UMBRA) | Meteor Fist ult (TITANFIST) |
|---|---|
| ![Shadow Veil](docs/images/gif-shadow-veil.gif) | ![Meteor Fist](docs/images/gif-meteor-fist.gif) |

| Sonic Boom ult (THE WARDEN) | Absolute Zero ult (WINTERFALL) |
|---|---|
| ![Sonic Boom](docs/images/gif-sonic-boom.gif) | ![Absolute Zero](docs/images/gif-absolute-zero.gif) |

| Giant Tree ult (HEARTWOOD) | Vine Grapple (HEARTWOOD) |
|---|---|
| ![Giant Tree](docs/images/gif-giant-tree.gif) | ![Vine Grapple](docs/images/gif-grapple.gif) |

| Spectral Hammer ult (SOULFORGE) | Chakrams (SOULFORGE) |
|---|---|
| ![Spectral Hammer](docs/images/gif-spectral-hammer.gif) | ![Chakrams](docs/images/gif-chakrams.gif) |

## The 8 Main Powers

| Power | Style | Ult (Mastery 85) |
|---|---|---|
| 🔥 **PYREHEART** | Fire, meteors, magma | Inferno Nova |
| ⚡ **TEMPEST** | Blue lightning, purple sparks | Tempest |
| 🌌 **UMBRA** | Teleport, shadow, grab & throw | Void Grasp |
| 🪨 **TITANFIST** | Earth, tank, throw real blocks | Meteor Fist |
| 🗿 **THE WARDEN** | Transform, blind, vibration vision | Sonic Boom |
| ❄️ **WINTERFALL** | Ice crystal, prison, spikes | Absolute Zero |
| 🌿 **HEARTWOOD** | Vine, roots, poison, giant tree | Giant Tree |
| ◆ **SOULFORGE** | Lilac spectral weapons, soul sword | SOULFORGE Hammer |

Each power has **5 moves** unlocking at Mastery
**0 / 15 / 35 / 60 / 85** (the 5th is the ult). Moves cost
**stamina**, not cooldowns, and every move has its own
casting animation.

<details>
<summary><b>Full move list</b></summary>

| Power | M0 | M15 | M35 | M60 | M85 ult |
|---|---|---|---|---|---|
| PYREHEART | Fireball | Ember Dash | Meteor Call | Magma Eruption | Inferno Nova |
| TEMPEST | Lightning Strike | Thunder Weapon Throw | Chain Lightning | Thunder Dash | Tempest |
| UMBRA | Blink | Shadow Veil | Phase Strike | Void Rift | Void Grasp |
| TITANFIST | Seismic Slam | Stone Skin | Earth Wall | Boulder Throw | Meteor Fist |
| THE WARDEN | Super Punch | Carry | Sculk Dive | Darkness Roar | Sonic Boom |
| WINTERFALL | WINTERFALL Shard | Ice Dash | Glacial Prison | Ice Spikes | Absolute Zero |
| HEARTWOOD | HEARTWOOD Whip | Root Trap | Poison Bloom | HEARTWOOD Build | Giant Tree |
| SOULFORGE | SOULFORGE Spear | Chakrams | SOULFORGE Hands | SOULFORGE Crossbow | SOULFORGE Hammer |

Highlights: Meteor Call marks the ground and a meteor falls
(sneak+cast = bigger). Blink goes 18–32 blocks and can mark a
target to drag along. Void Grasp grabs and throws enemies
(sneak = mass grab). Boulder Throw rips a real block out of the
ground. THE WARDEN transforms with **B** — blind, seeing only
vibration-lit blocks (sneak-tap = Sonic Pulse). WINTERFALL cages
targets in real ice blocks. SOULFORGE's **Soul Sword** summons
itself when you enter Battle (or a hostile comes near):
20–40s of auto-slashes and projectile deflects by mastery,
then it dissipates into a diamond sigil (30–18s cooldown,
timer on HUD + K screen).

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
| Fire, lava, Blaze | 🔥 PYREHEART |
| Lightning, Phantom, thunderstorm | ⚡ TEMPEST |
| Fall, void, Enderman | 🌌 UMBRA |
| Explosion, crushing, Iron Golem | 🪨 TITANFIST |
| Freezing, powder snow, Stray | ❄️ WINTERFALL |
| Poison, Witch | 🌿 HEARTWOOD |
| Wither, soul fire, soul sand valley, darkness | ◆ SOULFORGE |
| Warden, sonic boom, deep dark | 🗿 THE WARDEN |
| Anything else | Random starter (never Warden) |

## Connection passives

Your power works on the world, not just in fights:

- ⚡ **TEMPEST** — sneak + right-click redstone (empty hand):
  the whole **1 chunk** is powered at strength 15. Double-sneak
  stops. (Yes, TNT in the chunk ignites.)
- 🔥 **PYREHEART** — sneak + right-click a furnace: it smelts
  **without fuel** until double-sneak. Also lights campfires
  and candles.
- 🪨 **TITANFIST** — sneak + jump: aim down for a pit, forward
  for a tunnel, up-forward for a staircase out. Natural earth
  only, blocks come back, **ores and crafted base blocks never
  sink** — no raiding through stone-brick walls.
- 🌿 **HEARTWOOD** — slow silent healing near trees / in a forest.
- ◆ **SOULFORGE** — **Soul Sword:** timed floating sword
  (see above); pale lilac translucent weapons with violet
  diamond sigils, sparse sparkles.
- ❄️ **WINTERFALL** — **Frostwalker:** walk on still water and it
  freezes under your feet, melting back seconds after you
  leave. Sneak turns it off (swim/dive). Lava never freezes.
- 🌌 **UMBRA** — **Unseen:** sneak in darkness (light ≤ 7)
  and mobs can't acquire you / lose you, unless you hit them
  recently or they're right next to you. Fall damage halved.
- 🗿 **THE WARDEN (Normal mode)** — sneak-tap **Vibration
  Sense:** moving beings within 16 blocks glow teal through
  walls for 2s (3s cooldown). Standing still = invisible.
- Your own element never hurts you (fire, lightning, freezing,
  poison, fall damage for TITANFIST…).

## Progression

- **Mastery 0–100** per power: damage scales 0.70× → ~2.0×,
  visuals grow, passives unlock at M10/25/40/55/70/90, and
  M100 is the capstone (damage + title).
- **Level** mirrors your highest XP level and never drops,
  even after death: +1 heart per 5 levels (cap +10), up to
  +25% ability strength. 110 stat points go into six
  Souls-like stats on the **K** screen: **Vigor** (HP),
  **Endurance** (stamina), **Strength** (melee/thrown),
  **Dexterity** (speed/cast), **Power** (ability damage),
  **Regen** (HP regen/heal). Cap 40/stat, soft tiers after
  20/35 - you cannot max everything. Slot 1 moves have no
  cooldown (stamina + cast animation limit spam).
- **Healing:** kill **3 Witches + 2 Iron Golems** to unlock
  forever, then press **H**. Scales with level.
- **Battle / Normal (B):** Normal = 10 hearts base, attacks
  locked, healing and non-violent moves allowed. Battle =
  full HP, all moves. THE WARDEN transforms in Battle Mode.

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
2. Download `omni-3.6.5.jar` from
   [Releases](https://github.com/lolvivek/OMNI/releases).
3. Drop it in your `mods/` folder. On a server, **every player
   and the server** need the same version.

## Commands (admin)

Essential commands only. The **admin panel** `/omni admin`
has just two things: enable/disable each Main Power for
new awakenings (existing holders keep a disabled power,
and `/omni power set` still equips it) and a Cooldowns
True/False toggle (False = all ability cooldowns zero,
stamina still limits).
Power names are the new names only: `pyreheart`, `tempest`,
`umbra`, `titanfist`, `warden`, `winterfall`, `heartwood`,
`soulforge`. Player name may be omitted = yourself.

```
/omni help                        clickable help
/omni info [player]               power, mastery, level, heal
/omni power set Steve heartwood   set Steve's Main Power
/omni mastery set Steve 50        set Steve's mastery 0-100
/omni level set Steve 30          set Steve's level
/omni heal unlock Steve           unlock healing for Steve
/omni awakening force Steve       force awakening (random enabled)
/omni awakening force Steve heartwood  force specific power
/omni admin                       power on/off + cooldowns panel
```

Admin = op level 2 (or singleplayer / creative). Panel
settings persist across restart. A disabled power's cause
rerolls into enabled starters; if all starters are
disabled, awakening silently cannot happen.

## For developers

Build with JDK 17: `./gradlew build` → `build/libs/omni-3.6.5.jar`.

- [AGENTS.md](AGENTS.md) — read this first (AI assistants too)
- [docs/POWER_TEMPLATE.md](docs/POWER_TEMPLATE.md) — add your
  own power: one class + one registration line
- [docs/BALANCE.md](docs/BALANCE.md) — damage tables, ult rules
- [docs/TESTING.md](docs/TESTING.md) — build/server/gameplay tests
- [docs/ROADMAP.md](docs/ROADMAP.md) — what's planned
- [CHANGELOG.md](CHANGELOG.md) — version history

## v3.6.5 highlights

- **Admin panel slimmed** (`/omni admin`): ONLY 8 power
  Enable/Disable toggles + Cooldowns True/False. Disabled =
  new players cannot awaken that power; existing holders
  keep using it; `/omni power set` still equips it.
  Settings persist across restart.
- **Force awakening is a command**:
  `/omni awakening force <player> [power]` — random enabled
  starter, or a named power (bypasses disabled).
- **HEARTWOOD Wood Build**: double-sneak (tap-tap) cycles all
  10 structure pieces, cast places instantly.
- **Clean commands**: essentials only, new power names only.
  Scrolls + Catalyst deleted — Awakening is the way in.

## Earlier highlights (v3.5.0)

- **Thunder Weapon Throw** (TEMPEST slot 2): throws the item in
  your main hand wrapped in thunder — same stack and
  enchantments back, small durability cost, smashes blocks in
  its path, returns even after death/unload (floats orbiting
  you if your inventory is full). Empty hand summons a
  temporary thunder axe. No bound weapon item.
- **SOULFORGE remake**: held spear (attack/right-click throw,
  drop dismiss), chakrams you shoot one by one
  (sneak+right-click both, Dismantle-style slashes), and two
  big **SOULFORGE Hands** (attack punch, hold right-click grab
  blocks/enemies/players, release throw, sneak+right-click
  put down). Studio lilac/violet/white/gold styling + dust.
- **HEARTWOOD**: thin one-hand vine (alternates hands, uses the
  free hand if one is busy; both busy = left), Poison Bloom
  sneak-cast grows 3 blooms in a triangle with green poison
  gas dust.
- **SOULFORGE Crossbow** is held like a real crossbow: hold right-click to draw, release to shoot (charge = speed/damage/pierce), 5 bolts then it vanishes; drop dismisses.
- **PYREHEART slot 1 is now Fireball**: one big fireball,
  small explosion, ignites flammables.

All code, names and assets are original.

## License

MIT — see [LICENSE](LICENSE). Use, modify and distribute with
attribution.

