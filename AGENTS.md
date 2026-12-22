# AGENTS.md — instructions for AI coding assistants working on Omni

Read this file first. It is the contract for how this project is built.
The owner is learning and will keep developing this mod with AI help,
so keep code simple, commented, and consistent with what's here.

## What Omni is

A Minecraft Forge mod: a random superpower **awakens** when a hit drops
the player to ≤ 3 hearts (6 HP) and they survive. Powers have 8
abilities: 2 COMMON basics (M0/M15) + Branch A and Branch B
(M35/M60/M85 ult each). At mastery 35 the player clicks a branch in
the K skill tree and chooses FOREVER (other branch locked, per
power, saved). Passive spine M10/25/40/55/70/90, capstone M100
(damage + title, NO constant aura - removed v2.0.0, it was laggy).
Abilities cost stamina (no cooldowns), have cast animations
(RAISE/BUFF/CHARGE) and elemental immunity (own element never
hurts the caster). Healing: kill 3 Witches + 2 Iron Golems to
unlock forever, press H (stamina + cooldown, scales with level).
Omni level mirrors highest vanilla XP level, never drops on death;
max HP +1 heart/5 levels cap +10, strength +0.5%/level cap +25%.
Mastery XP from abilities/kills/surviving; stat points from
character XP. Catalyst rerolls power; mastery/branch stored per power.

All code/names/assets are original. Do not copy code, textures, names or
text from other mods.

## Tech stack (do not change without asking the owner)

- Minecraft **1.20.1**, Forge **47.2.0** (47.x), **Java 17**
- **Official Mojang mappings** (`mapping_channel=official` in
  gradle.properties) — use Mojang names like `ServerPlayer`,
  `LivingHurtEvent`, `MobEffects.MOVEMENT_SPEED`. Never SRG names
  (`m_12345_`) or Yarn names.
- Mod id: `omni`. Package: `com.omni`. Version in `gradle.properties`.
- No extra library dependencies. Forge + Minecraft only.

## Build / run

```bash
./gradlew build        # jar -> build/libs/omni-2.0.0.jar
./gradlew runClient    # dev client (singleplayer test)
./gradlew runServer    # dev dedicated server (accept eula in run/)
```

First build downloads Minecraft/Forge and decompiles: several minutes,
needs internet + JDK 17. See `docs/TESTING.md` for the test routine.

## Architecture map

```
src/main/java/com/omni/
  OmniMod.java                 Entry point. Registers items, capability,
                               network, creative tab. Client setup via
                               DistExecutor (never load client classes here).
  capability/
    OmniData.java              ALL per-player state + NBT save/load +
                               derived values (maxStamina, powerScale...).
                               Add new persistent fields HERE + in NBT.
    OmniCapability.java        Capability token/provider/attach helper.
  power/
    Power.java                 Interface every power implements (+ default
                               auraParticle/passive/capstone flavour).
    SkillTree.java             Branching tree nodes: basics + Branch
                               A/B fork at M35 + passive spine.
    Branch.java / Branches.java  Branch enum + visible-ability rules
                               (COMMON + chosen branch only).
    Ability.java               Record: name, stamina cost, unlock mastery,
                               optional description (K-screen hover
                               tooltip), cast type, action
                               (ServerPlayer, scale, mastery 0..100).
    CastType.java              Casting animation kind: RAISE (small
                               attack, one hand up), BUFF (both hands
                               up briefly), CHARGE (big attack, both
                               arms up while gathering, thrust
                               release). Default guessed from unlock.
    CastPose.java              Pure pose maths (arm rotations +
                               blend) per cast type. No MC imports,
                               unit-tested.
    Powers.java                Registry list. register(new XPower()) here.
    AbilityUtil.java           Helpers: targetEntity/targetBlock/nearby/
                               hurt/particles/sound. Extend this, reuse it.
    Fx.java                    Visual effects + custom particle engine
                               front-end: dust-coloured calls become
                               client-simulated glow emitters (one
                               EmitterPacket per effect; docs/PARTICLES.md).
                               burst/ring/expandingRing/
                               spiral/vortex/line/thickLine/spokes/
                               branches/aura/afterimage/charge/
                               lingerRing/afterglow/flash/projectile
                               (spiral trail) + screen shake packets +
                               server-tick scheduling (Fx.tick() runs
                               from ModEvents). Server-spawned particles,
                               visible to all. Scale counts with
                               Fx.n(base, Fx.tier(mastery)).
    impl/                      One class per power. Self-contained.
      EmberheartPower.java     Fire.  THE TEMPLATE for new powers.
      StormbornPower.java      Lightning.
      VoidwalkerPower.java     Teleport/shadow.
      StonefistPower.java      Earth/tank.
  event/
    ModEvents.java             Forge events: attach cap, clone on death,
                               login/respawn sync, awakening trigger
                               (LivingHurtEvent), kill XP, stamina regen tick.
    OmniLogic.java             Server gameplay rules: grantPower,
                               useSelectedAbility, cycleSlot, spendStat,
                               mastery/char XP, health attribute, sync().
  network/
    ModNetwork.java            SimpleChannel registration.
    UseAbilityPacket.java      C->S "pressed R" (no payload, server decides)
    CycleSlotPacket.java       C->S "pressed V"
    SpendStatPacket.java       C->S spend stat point (int stat id)
    SyncDataPacket.java        S->C full OmniData NBT for HUD/screen
    ShakePacket.java           S->C screen shake + FOV kick (big abilities)
    EmitterPacket.java         S->C particle emitter (shape+params;
                               client simulates, zero server cost)
    CastAnimPacket.java        S->C "play casting pose" (entity id +
                               cast type) to tracking players + self,
                               sent only on successful cast
    HealPacket.java            C->S "pressed H" (server validates)
    ChooseBranchPacket.java    C->S branch click (server validates:
                               M35+, once only, forever)
  registry/ModParticles.java   Custom particle types: glow/spark/shard/
                               ring/smoke/star (hand-made sprites).
  particle/OmniParticleOptions.java  Per-particle params (common code):
                               colour gradient, size, lifetime, gravity
                               mode (none/down/rise/attract/swirl), drag.
  client/                      CLIENT ONLY. Never import from common code
    ClientData.java            (except: no client imports in this file,
                               SyncDataPacket may reference it).
    ClientSetup.java           Keybinds R/V/K, bottom-right vertical
                               ability-bar HUD overlay (code-drawn frames).
    ClientFx.java              Camera shake/FOV kick rendering (client
                               only; triggered by ShakePacket).
    CastAnimations.java        Casting pose state + RenderPlayer
                               Pre/Post arm hiding + first-person
                               hand lift (client only).
    CastLayer.java             First render layer on player renderer:
                               redraws posed arms/sleeves so armor +
                               held item follow (client only).
    particle/OmniParticle.java Custom particle: additive glow, colour/
                               size/alpha over life, gravity modes, budget.
    particle/Emitters.java     Emitter shapes (burst/ring/spiral/vortex/
                               line/spokes/column/gather/cone/sphere),
                               distance culling.
    OmniScreen.java            K screen, 2 tabs: Stats (parchment, stats
                               + [+] left, logo/EXP/moves+icons right)
                               and Skill Tree (dark panel, glowing nodes
                               + lines, hover tooltips).
  item/CatalystItem.java       Reroll item.
  command/OmniCommands.java    /omni set|mastery|points|reset (permission 2).
src/main/resources/
  assets/omni/lang/en_us.json  Item/key names.
  assets/omni/models/item/     Item models.
  assets/omni/textures/item/   Item textures (16x16 PNG).
  assets/omni/textures/gui/    Parchment panel + power/<id>.png logos,
                               ability/<id>_<slot>.png icons, node/*.png
                               passive icons (32x32: dark purple bg,
                               glowing silhouette, light frame).
  data/omni/recipes/           Crafting recipes (JSON).
  META-INF/mods.toml           Mod metadata (values from gradle.properties).
docs/
  POWER_TEMPLATE.md            Copy-paste new-power template.
  PARTICLES.md                 Particle engine: sprites, emitter API,
                               design rules, optimization, provenance.
  ROADMAP.md                   Planned phases + implementation notes.
  TESTING.md                   How to test build/server/gameplay.
```

## Rules (important — breaking these causes the classic Forge bugs)

1. **Server-authoritative.** Abilities, XP, stamina, stats: all decided
   on the server (`ServerPlayer`). The client only sends *intent*
   packets ("I pressed R"). Never trust client-sent values (damage,
   positions, costs) — recompute/validate on the server.
2. **Sync after every state change.** After mutating `OmniData` on the
   server, call `OmniLogic.sync(player)`. HUD/screen read only the
   synced copy in `ClientData.DATA`.
3. **Sidedness.** Classes in `client/` and `net.minecraft.client.*` must
   never be referenced from common/server code paths that run on a
   dedicated server. Client init goes through `DistExecutor` in
   `OmniMod`. `ClientData` is the one exception: it has no client-only
   imports, so the sync packet can write into it.
4. **Powers are self-contained.** A power = one class in `power/impl/`
   + one `register(...)` line in `Powers.java`. No edits to events,
   network, HUD or screen to add a power. If a power needs a new
   helper, add it to `AbilityUtil`, not inside the power.
5. **Power ids are forever.** `id()` is saved in player NBT and in the
   mastery map. Never rename an id after release; add a new power
   instead. Ids: lowercase, no spaces.
6. **Persistence.** New player state goes in `OmniData` fields +
   `serializeNBT`/`deserializeNBT` (both!). Death-copy uses NBT, so if
   it's in NBT it survives death automatically. Transient fields
   (like `lastAbilityTick`) stay out of NBT on purpose.
7. **Damage scale.** Ability actions receive `scale` (Power stat +
   mastery bonus already included). Multiply base damage by `scale`;
   don't recompute stats inside abilities.
8. **Mastery credit.** Use `AbilityUtil.hurt(...)` for ability damage
   so mastery-on-hit works. Direct `target.hurt(...)` with other
   sources won't count the same way.
9. **No cooldowns** unless the owner asks — stamina is the limiter,
   by design.
10. **Keep it readable.** The owner is learning. Simple names, short
    methods, a comment explaining *why* for non-obvious code. Prefer
    boring code over clever code. No frameworks, no reflection hacks.
11. **Assets are original.** Draw/generate simple textures; never copy
    from other mods or Minecraft's own files beyond referencing
    vanilla items/sounds/particles by id.
12. **Verify before claiming done.** `./gradlew build` must pass.
    For gameplay changes, also run the server smoke test and, if
    possible, `runClient` manual checks (see docs/TESTING.md). Say
    clearly what you could not test.

## Checklist: add a power

- [ ] New class in `power/impl/` (copy `docs/POWER_TEMPLATE.md`)
- [ ] Unique `id()`, display name, description, colour
- [ ] Logo: `assets/omni/textures/gui/power/<id>.png` + one icon per
      ability `assets/omni/textures/gui/ability/<id>_<slot>.png`
      (32x32: dark purple bg, glowing silhouette, light frame)
- [ ] Each ability has a one-line description (K-screen hover tooltip)
- [ ] Each ability has a cast type: RAISE small / BUFF self-buff /
      CHARGE big+ult (or omit to guess from unlock mastery)
- [ ] Each ability has visual effects via `Fx` helpers, counts scaled
      by `Fx.n(base, Fx.tier(mastery))`; ults get a charge-up + shake
- [ ] 8 abilities: 2 COMMON (M0/15) + Branch A (35/60/85) +
      Branch B (35/60/85), branch names/descriptions overridden,
      stamina costs + cast types set, icons for all 8 slots
- [ ] `register(new MyPower());` + import in `Powers.java`
- [ ] Build passes; test with `/omni set <id>` and
      `/omni mastery 100`, use all abilities, check stamina drain/HUD

## Checklist: add an item

- [ ] Item class in `item/` (server logic in `use()`, check
      `!level.isClientSide`)
- [ ] Register in `OmniMod.ITEMS`, add to creative tab if wanted
- [ ] `assets/omni/models/item/<name>.json`
- [ ] `assets/omni/textures/item/<name>.png` (16x16, original)
- [ ] Lang entry `item.omni.<name>` in `en_us.json`
- [ ] Recipe JSON in `data/omni/recipes/` if craftable
- [ ] Build + in-game check (creative tab, recipe book, use action)

## Checklist: add a boss / mob (future, see ROADMAP)

- [ ] Entity class + `EntityType` registration + attributes event
- [ ] Renderer + model/texture (client, registered via DistExecutor)
- [ ] Spawn rules / summon item or structure; boss bar if boss
- [ ] Loot table JSON; lang entries
- [ ] Server test: summon, fight, kill, drops, no crash on restart

## Common pitfalls

- Forgetting `sync(player)` → HUD/screen show stale values.
- Doing gameplay in client tick/keybind code → desync/cheating/crash
  on servers. Keybinds only send packets.
- Referencing `Minecraft.getInstance()` outside `client/`.
- Renaming a power id or NBT key → existing players lose progress.
- Adding a field to `OmniData` but not to NBT → resets on logout.
- Using `player.level()` particles on server without `ServerLevel`
  (`sendParticles` is server-only; see `AbilityUtil.particles`).
