# Omni particle engine

> **dev26 supersedes mastery references below:** mastery system removed — all abilities/passives/ult unlocked at full scaling when a power is gained; no mastery XP/gates/command/config. Historical numbers kept for reference.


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

## Beams: geometry ribbons, not particles (dev21)

Repulsor / Twin Repulsor beams are **not particle tubes** — sprites
read as bubbly separated orbs at any affordable spacing (glow bright
diameter is only ~0.56x its size value) and near-eye culling
disconnected them from the palm. `Fx.beam` sends ONE
`EmitterPacket.BEAM` (kind 10, same wire format; field mapping on the
constant) and `client/BeamRenderer` draws it as crossed
camera-facing ribbons: deep-blue sheath + white core, vertex-alpha
gradient across the width (soft edge) and along the length (palm
flare 1.35x so it visibly leaves the gauntlet, impact taper),
additive blending, depth test on / depth write off, fog-exempt,
list capped at 24 beams. Repulsor life 16 ticks; charged Twin
merged beam (sprite=1) is fatter (full-charge sheath diameter
~0.69) and lives 26 ticks, visible from the release frame
(envelope alpha 0.45 at age 0, full ~tick 3-15) - dev21 proof
from directly behind had the old beam hidden behind the torso
and gone before capture. Twin palms sit wide (side 0.54) with
arms locked horizontal forward+out, so side beams/motes clear
the torso silhouette. Two helix strands (orbit 1.5x sheath
half-width, 0.05 half-width ribbons) wrap the sheath with phase
advancing palm->target; <=32 small star motes ride the same
helix with axial+tangential velocity toward the target.
Charge/release/fizzle/impact use `Fx.smallMotes` only: star
sprite, size <=0.07, life <=14t, count <=16, blue-white ->
deep blue, no upward bias - the old glow-dust bursts stacked
into huge white bubbles and are banned for Twin. Beam culling
is by distance to the segment, never behind-camera or
particle-cap. No impact flash — small motes at palm/impact
only. Widths/envelope/profiles/mote caps are pure maths
(`Fx.beamPlan`, `BeamRenderer`, `TwinCharge.motePlan`),
pinned by TestOmni.

**Near-camera guard (dev21 QA loop 3).** Full-size FP proof
showed Twin release as both palms giant white orbs filling
the screen and Repulsor FP with huge white bubbles: fixed
world width at a palm ~1.0 blocks from the eye (Twin side
sheath half 0.212 x palm flare 1.35 = 0.286, white core
0.126, crossed additive ribbons, start buried 0.15 toward
the eye), plus Repulsor's old glow-dust palm/impact bursts
(size ~0.14, 28t, upward bias). Fix is client-side, gated
on beam **origin** camera distance (`BeamRenderer.nearGate`:
full <=1.8 = own FP, off >=3.0 = third person front/back,
so the TP huge blue beam/spiral is byte-identical): per-row
angular width caps (sheath half <=0.022+0.058d, core
<=0.010+0.026d; FP palm row sheath <=0.080, core <=0.036,
full width back by ~3.3 blocks), per-row alpha (core fades
to ~0.31 at the palm, blue sheath keeps ~0.51 so it still
leaves the gauntlet), helix radius/strand caps, FP bury
0.02 not 0.15, denser rows near the palm (18 segments,
s^1.35). Beam/spiral/charge motes get a tight angular cap
(`JetParticleMath.moteAngularCap` 0.012+0.038d via
client-local `OmniParticleOptions.moteCap`, never
serialised; TP motes unbound), spiral mote plan size
0.114->0.092 quad at full charge, and Repulsor palm/impact
bursts are `Fx.smallMotes` like Twin. No protocol/version
change.

## Suit jets: GEOMETRY streams (dev21 QA loop 2)

Particle jets failed proof twice: cruise/boost showed giant
detached cyan orbs trailing into the third-person camera,
hover/palms showed white blobs, not streams. Sprites near a
camera cannot hold a shape, so the jet is now **tapered
ribbon geometry** (`client/JetStreamRenderer`, BeamRenderer
pattern): two crossed ribbons per layer — cyan sheath
(orange on orange suits) + white core (0.45x width, 0.72x
length, so the tip is pure coloured taper) — vertex-alpha
gradients across the width (soft rim) and along the length
(near-full at the nozzle, fade to a point), additive,
depth-test on / depth-write off. Anchors are recomputed
from the posed sole/palm maths **every frame**
(interpolated position), so streams stay pinned to the
soles/palms in hover/cruise/boost/brake and cannot detach
or segment. Lengths (x flameScale): hover 1.25, cruise
1.90, boost 2.45, brake 1.05 short wide flare; palms
0.55x boot length, hover/takeoff only (cruise palms would
fire into the trailing camera; boots carry cruise).
Trailing-camera locks (`JetStreamMath`, TestOmni-pinned):
fixed world-space width, length clamped so the tip stays
>=1.5 blocks from the camera, alpha fade when the nozzle
itself is <1.8 blocks from the camera. Subtle +-4% flicker.
Cost: <=4 streams/flyer, 144 quads/stream near (9 segments),
single-ribbon 6-segment past 24 blocks, culled past 48,
max 12 flyers, no packets/server cost.

Particles survive only as **tiny sparks**: one 0.05-quad
SPARK per boot every 3 ticks / per palm every 4, 4-tick
life, full velocity inheritance, angular-size cap, global
cap 64/tick, minimal particle setting = none. Worst case
~5 live jet sparks/flyer (was 70 stream particles).
Emission: `client/SuitFlames` (shares the renderer's
nozzle anchors via `JetStreamRenderer.computeStreams`).

Suit-up reads as plates **converging onto the body** and
snapping on: boots → legs → body → arms → helmet last →
faceplate shuts (38t clip, per-part body visibility
unchanged — the player is never invisible). QA fixes: no
storage/sky fly-in (the old origin 6 behind / 8 above left
torso/arms floating above the head — armor-stand fly-in
stays, plates assemble in place otherwise), assembly/
folding clip offsets tightened to ≤5u per axis (validator-
pinned in `tools/polish_suit_animation.py`), and the
Battle-toggle gold transform burst/ring is suppressed
while a suit assembles/folds (it covered the player as a
huge gold blob; non-suit powers keep it). Each lock fires
only a few **small orange snap sparks** around that limb
(≤8 streaks, one tick, culled/quality-scaled like jets, no
impact flash). **Eyes, core and palms all light together
at the end**, when the faceplate shuts (34t — glow stays
dark through assembly so a flying helmet never has lit
eyes). Folding reverses exactly: light dies first, smaller
release sparks as helmet/arms/body/legs leave, body
reappears per part. Fly-in (stand) assemblies suppress
early locks (plates still travelling) and snap once on
arrival. Original feel only — no copied model/texture/
name/HUD from any reference.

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
