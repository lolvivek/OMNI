# Omni dependency plan (whole mod audit, 2026-12-25)

> **Current state (dev34, 2026-12-27) supersedes the
> verdicts below where they conflict:** TWO required
> dependencies, client AND server, not bundled -
> GeckoLib 4.8.6 (range [4.4,5), suit geo/plates/
> faceplate/glowmask) and playerAnimator
> 1.0.2-rc1+1.20 (range [1.0.2-rc1,2), suit ground body
> clips only; flight/casts procedural, dev30 one-owner
> rule). Player Animation Library has no Forge 1.20.1
> build (1.21+ Fabric/NeoForge), bendy-lib/MoreRotation/
> FullMotion rejected (extra dep, conflict risk), Epic
> Fight/Curios/JEI still NO, Embeddium/Oculus compat
> only. Suits are 4 kept models (MODEL22-25), not 18.
> Install: Forge 1.20.1 47.x + both dependency jars +
> Omni jar in client and server mods folders.

User decision: "if we need dependency just use them." Rule: a
dependency must visibly improve quality or remove real complexity.
Never add one just because it exists. Target: ONE required
dependency maximum (GeckoLib), everything else optional or none.

## Verdict table

| System | Current | Dependency | Verdict |
|---|---|---|---|
| Armor power suits (18 blueprints, assembly, faceplate, wings, pods, armor-stand fly-in) | not built | **GeckoLib 4.x (Forge 1.20.1)** | **REQUIRED** — geo models, keyframe animation, easing, glowmasks. This is the reason the dependency enters Omni. |
| THE WARDEN battle form | custom layer + client code (~620 lines) | GeckoLib | Strong candidate AFTER suit MODEL12 proves quality: smoother transform/roar/sonic poses, glowing sculk parts. Migrate only if side-by-side proof is visibly better. |
| SOULFORGE spectral weapons (sword, spear, chakrams, hands, crossbow, hammer) | custom renderer (~340 lines) | GeckoLib | Candidate: unfolding/spinning/glow animations per weapon. Same proof rule. |
| WINTERFALL ice crystals / prison / spikes | custom renderer (~140 lines) | GeckoLib | Minor candidate: grow/shatter keyframes. Low priority, current look already works. |
| HEARTWOOD wood models / giant tree | custom renderer (~250 lines) | GeckoLib for tree only | Tree grow/sway could animate; wood-build structures stay block/custom (they are gameplay blocks, not models). |
| TEMPEST thrown weapon | custom renderer + physics | none | Keep custom. Spin/flight is physics code, GeckoLib adds nothing. |
| Cast animations (all powers, player body poses) | custom CastLayer/CastPose (~820 lines) | PlayerAnimator (KosmX) | OPTIONAL, later, only as soft/optional dependency with custom fallback. It animates the vanilla player skeleton (elbows/knees via bendy-lib) which GeckoLib does not. Adds a second install for players, so only if a MODEL12 cast animation is clearly better. Never required. |
| Particles / FX / HUD / screens / Workshop UI | custom | none | Keep custom: lighter, full control, server-friendly. |
| Networking, capability data, commands, config, stats, awakening, admin panel | custom | none | No library improves these. |
| Suit feature slots | Workshop UI | Curios: NO | Suit is not an accessory; extra slots add install burden and conflicts for zero gain. |
| Recipes | Workshop build flow | JEI: NO | No crafting-table recipes to display. |
| Shaders/performance | vanilla rendering | Embeddium/Oculus: optional compat only | Never required. Test Omni renders correctly with them, do not depend on them. |
| Combat overhaul | Omni moves | Epic Fight: NO | Replaces player skeleton/combat; would fight every Omni animation system. |

## Rules once GeckoLib ships with the armor power

- Required on client AND server; declare in `mods.toml`,
  `build.gradle`, README, Modrinth + CurseForge dependency lists
  (Modrinth can auto-install it with Omni).
- Pin a tested GeckoLib 4.x version range for Forge 1.20.1; do not
  accept untested major versions silently.
- Performance budget per suit model: keep bone/cube counts modest,
  no per-tick allocations in animation controllers, LOD/distance
  behaviour stays custom (hide detail parts far away) so large
  Oracle server + low-end clients stay smooth.
- Migration order: (1) MODEL03 MODEL12 proof, (2) all suits,
  (3) Warden form if proof wins, (4) Soulforge weapons if proof
  wins, (5) ice/tree only if cheap. Working systems are not
  rewritten just because the library is present.
- PlayerAnimator stays out until cast-animation quality is the
  bottleneck and a MODEL12 proves it; if added, optional only,
  Omni must run without it.
- Every future power design states its dependency need up front:
  model/animation-heavy = GeckoLib, player-body pose-heavy =
  evaluate PlayerAnimator, gameplay/logic = none.

## Big-update decision (user, 2026-12-25 15:47 IST)

"implement the dependency in whole mod that will be a big update"

GeckoLib migration is approved for the whole mod, shipped as one
big update (next major-feeling release, e.g. v4.0.0) once proven:
suits first (quality checkpoint), then Warden form, Soulforge
weapons, ice crystals and giant tree where GeckoLib visibly wins.
Working systems migrate one at a time with before/after proof;
nothing ships half-migrated or glitchy to hit a date. PlayerAnimator
remains optional-only evaluation for cast animations, Curios/JEI/
Epic Fight remain out, Embeddium/Oculus compat-test only.

## Whole-mod migration approved (user, 2026-12-25 15:47 IST)

User: "implement the dependency in whole mod, that will be a big
update." GeckoLib migration across Omni is approved as the v4.0.0
big update. Sequence for quality: (1) armor suits quality
checkpoint, (2) Warden form, (3) Soulforge weapons, (4) ice
crystals + giant tree where visibly better. Each system needs
before/after screenshot proof; no half-migrated/glitchy system
ships. Checkpoint jars are 4.0.0-dev; v4.0.0 releases only after
whole migration ready + user approves proof. PlayerAnimator:
optional evaluation only, never required. Curios/JEI/Epic Fight
remain out; Embeddium/Oculus compat only.

## Dependency-first direction (user, 2026-12-25 21:56 IST)

User: "Use dependency instead of scratch work." Standing rule:
prefer a mature dependency over custom scratch systems for models,
animation and rendering. GeckoLib is the required model/animation
dependency for suits and future model-heavy powers. PlayerAnimator
(KosmX) + bendy-lib move from optional-later to planned integration
for player-body cast/flight/stance poses, with proof comparison;
custom CastLayer/CastPose/SuitPose scratch code is deleted only
after the dependency version proves better in-game. Declare every
required dependency in mods.toml/README/listings with exact tested
versions and client/server side. Gameplay logic, HUD, networking,
commands and config stay custom (no dependency fits); flame cones
stay custom geometry (no library does this). No duplicate forks
(AzureLib alongside GeckoLib) and no Epic Fight.
