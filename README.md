# Omni

**Survive near death. Awaken a power.**

`Minecraft 1.20.1` · `Forge 47.x` · `v4.0.0` · `MIT`

Omni is a superpower mod with **9 Main Powers**. You don't choose
yours — survive damage that drops you to 2 hearts and there is a
rare chance you awaken; **what nearly killed you decides your
power**. One permanent power per player, cast bare-handed, no
skill tree, performance baked in for large servers.

**No mastery system:** every ability, passive and ultimate is
unlocked at full scaling the moment the power is gained. There
is no mastery XP, gate or command. (The `slotTier` numbers
0/15/35/60/85 in code are internal cooldown/cast-pose budgets
only — they never lock a move.)

## Showcase

![Awakening](docs/images/v4/awakening-origin.gif)
![Warden fight](docs/images/v4/warden-fight.gif)
![Soulforge / Titanfist](docs/images/v4/soulforge-titan.gif)

## The 9 Main Powers

| Power | Awakening origin | Ult |
|---|---|---|
| PYREHEART | Fire / lava | Inferno Nova |
| TEMPEST | Lightning | Tempest |
| UMBRA | The void | Void Grasp |
| TITANFIST | Falling / crushing | Meteor Fist |
| THE WARDEN | Warden sonic boom | Sonic Boom |
| WINTERFALL | Freezing | Absolute Zero |
| HEARTWOOD | Nature / poison | Giant Tree |
| SOULFORGE | Soul / undeath | Spectral Hammer |
| ARCHEART | Metal armor breaks saving you | Per-suit ult |

Each power has 5 moves, a passive written with its origin story
(K menu, Origin page) and an ultimate. Slot 1 moves have no
cooldown; stamina limits spam.

ARCHEART: build one of 4 builder-locked suits (MODEL22-25) in
the Workshop (K). Nobody else can use your suit, not even
another ARCHEART player. Universal: Repulsor, back missiles,
Twin Beam, flight/hover, faceplate. Per-suit slot 4 + ult:
MODEL22 Cryo Snare / Glacial Cataclysm, MODEL23 Gravity Well /
Event Horizon, MODEL24 Solar Flare / Sunfall Barrage, MODEL25
Arc Chain / Twin Thunder Stream. Suit textures are original.

## Controls

| Key | Action |
|---|---|
| R | Cast selected move |
| Z / X / arrows / V | Select move |
| K | Stats / Origin / Workshop (ARCHEART) |
| H | Hold to heal |
| B | Battle / Normal |
| Y | Wheel (suit flight / leave suit / faceplate) |

All rebindable in Options, Controls, Omni.

## Install (4.0.0 final)

Minecraft **Forge 1.20.1** + both required dependencies,
client **and** server, same `omni-4.0.0.jar` both sides,
protocol 31. Dependencies are **not bundled**:

- **GeckoLib 4.8.6** (accepted `[4.4,5)`) -
  https://modrinth.com/mod/geckolib
- **playerAnimator 1.0.2-rc1+1.20** (accepted `[1.0.2-rc1,2)`) -
  https://modrinth.com/mod/playeranimator

Drop all three jars in `mods/` on client and server.

## Commands (admin, op 2)

```
/omni help
/omni info [player]
/omni power set Steve heartwood
/omni level set Steve 30
/omni heal unlock Steve
/omni awakening force Steve [power]
/omni admin
```

Power names: `pyreheart tempest umbra titanfist warden
winterfall heartwood soulforge archeart`. Admin panel only
enables/disables powers for new awakenings and toggles
cooldowns. There is no mastery command.

## For developers

JDK 17 + internet on first run:

```bash
./gradlew build   # -> build/libs/omni-4.0.0.jar
```

Dependencies are declared in `build.gradle` (GeckoLib and
KosmX maven repos, `fg.deobf` implementation) and required at
runtime in `META-INF/mods.toml` (`geckolib [4.4,5)`,
`playeranimator [1.0.2-rc1,2)`, mandatory, both sides).

- [AGENTS.md](AGENTS.md) - read first
- [docs/TESTING.md](docs/TESTING.md) - build/server/gameplay tests
- [docs/POWER_TEMPLATE.md](docs/POWER_TEMPLATE.md) - add a power
- [CHANGELOG.md](CHANGELOG.md) - version history

## Licence

MIT. All code, names and assets are original.
