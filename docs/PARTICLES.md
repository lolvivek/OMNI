# Omni particle engine

Custom client-side particle system (added 1.5.0). The server sends ONE
small emitter packet per effect; every client simulates the particles
locally. No entities, no per-particle server cost, no lag route.

## Low-end performance (v2.0.0)

Attacks were lagging low-end devices, so counts were cut hard and
quality is player-controlled:

- `Fx.n(base, tier)` multiplier: was 1.0x..4.5x, now **0.55x..1.75x**
  (~45% fewer particles early, ~60% fewer at M100). Ults still read
  big via larger sprites/rings/flashes, not raw count.
- Global client budget: 6000 -> **1800** live particles.
- Per-packet clamp: 700 -> **260**. Distance culling: 72 -> **48**
  blocks (server send radius too). Behind-camera emitters skipped.
- No settings to tweak: optimization is baked into the mod itself.
  Vanilla particle option still scales as a bonus (Decreased 60%,
  Minimal 30%).
- No constant emitters/aura. Screen shake at 60% strength.
- AoE entity scans capped at 12-block radius.

Example counts (one burst, before -> after, baked in):

| Effect | M0 before | M0 after | M100 before | M100 after |
|---|---|---|---|---|
| Small bolt burst (base 45) | 45 | 25 | 202 |
| Charge gather (base 90) | 90 | 50 | 405 |
| Ult burst (base 160) | 160 | 88 | 720 |
| World Breaker burst (base 220) | 220 | 121 | 990 |

## Sprites (hand-made, white = tintable)

`assets/omni/textures/particle/<name>.png` + `assets/omni/particles/<name>.json`

| Sprite | Id constant | Look | Blending |
|---|---|---|---|
| glow | `ModParticles.S_GLOW` | soft radial dot | additive (glows) |
| spark | `S_SPARK` | elongated streak | additive |
| shard | `S_SHARD` | crystal shard | translucent |
| ring | `S_RING` | shockwave ring | additive |
| smoke | `S_SMOKE` | soft puff | translucent |
| star | `S_STAR` | 4-point sparkle | additive |

## How a particle behaves (OmniParticle)

- **Colour gradient**: `colorStart` (white-hot core) -> `colorEnd`
  (power colour darkening to smoke), smoothstep easing.
- **Alpha**: fade in over first 12% of life, out over last 45%.
- **Size**: grows in, shrinks out. Fullbright (visible at night).
- **Gravity modes** (`OmniParticleOptions.G_*`): `G_NONE` drift,
  `G_DOWN` fall, `G_RISE` embers float up, `G_ATTRACT` pulled to the
  emitter centre, `G_SWIRL` orbit the centre Y axis + pull in (vortex).
- **Drag** (velocity kept/tick), **roll** spin, **lifetime** ticks.

## Emitter shapes (EmitterPacket kinds)

Call from server code via `Fx.emit(level, kind, sprite, pos, dir,
colorStart, colorEnd, count, radius, speed, size, lifetime,
gravityMode, gravity, drag, roll, alpha, aux)`.

| Kind | Shape | dir / aux meaning |
|---|---|---|
| `BURST` | sphere burst | aux = upward bias |
| `RING` | flat ring expanding | speed = expand/tick, aux = rise |
| `SPIRAL` | helix rising | speed = total height, aux = turns |
| `VORTEX` | swirl into centre | aux = height spread |
| `LINE` | points pos -> pos+dir | radius = jitter |
| `SPOKES` | ground crack spokes | aux = spoke count |
| `COLUMN` | vertical column | aux = height |
| `GATHER` | charge-up stream-in | aux = height spread |
| `CONE` | cone along dir | aux = spread |
| `SPHERE` | shell of points | — |

## The easy way: Fx helpers auto-upgrade

Existing helpers (`burst`, `ring`, `expandingRing`, `spiral`, `line`,
`spokes`, `flash`, `charge`, `vortex`, `afterimage`, `lingerRing`,
`afterglow`, `branches`) detect `Fx.dust(colour, size)` and convert to
custom emitters with the colour language above. Vanilla types
(`ParticleTypes.FLAME` etc.) still spawn vanilla — mix both: custom
glow for the silhouette, vanilla for debris/flame texture.

```java
// Designed ult timing: gather -> flash+ring -> linger
Fx.charge(player, ParticleTypes.FLAME, Fx.dust(0xFF6A00, 1f), 10, 3.0);
Fx.schedule(level, 10, () -> {
    Fx.flash(level, pos, 0xFF6A00, tier);
    Fx.expandingRing(level, Fx.dust(0xFF6A00, 1f), pos, 0.5, 7, 10, 1);
    Fx.lingerRing(level, Fx.dust(0xFF6A00, 1f), pos, 6, 70);
    Fx.afterglow(level, Fx.dust(0xFFB347, 1f), pos, 6, 80, Fx.n(5, tier));
});
```

## Design rules (style over spam)

1. One silhouette per ability: ring, vortex, cone, spokes, column...
2. Colour language: white-hot -> power colour -> dark smoke. Never
   rainbow, never flat single colour.
3. Timing: anticipation (gather) -> burst -> linger. Ults charge ~0.4s.
4. Scale with mastery via `Fx.n(base, Fx.tier(mastery))`, not raw spam.
5. Counts: a big ult is ~300-600 custom particles total across its
   emitters; a basic ability ~60-150. Budget cap is 6000 live
   particles per client, culled beyond 72 blocks.

## Optimization notes

- Client-simulated: server sends 1 packet/effect (~90 bytes).
- Global budget + distance culling + per-packet clamp (700).
- No entities, no object pooling needed at these counts (particles are
  short-lived quads in Minecraft's own particle engine).

## Provenance

Concepts learned from Pm7-dev/ParticleLib (MIT; Paper plugin using
display entities — not usable in Forge and entity-per-particle is the
laggy route, so nothing was copied) and a datapack particle tutorial
(parametric circle/line/spiral shapes). Implementation is original
Forge-native code.
