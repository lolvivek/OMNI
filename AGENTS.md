# AGENTS.md — instructions for AI coding assistants working on Omni

Read this file first. It is the contract for how this project is built.
The owner is learning and will keep developing this mod with AI help,
so keep code simple, commented, and consistent with what's here.

## What Omni is

A Minecraft Forge mod: the Main Power is gained by rare
cause-based AWAKENING (v2.8.0): near-death damage (<=2 hearts)
rolls with pity chance 3%->50% cap, 10-min cooldown, heal
above 3 hearts to re-arm, FAILURE IS TOTAL SILENCE (no
message/sound/particles/packet - never add feedback), and the
cause decides the power (fire=Emberheart, lightning=Storm (id stormborn),
fall/void=Voidwalker, explosion/crush=Stonefist, warden/deep
dark=Warden, freezing/powder snow/stray=Frost (v2.9.0),
poison/witch=Wood (v3.0.0), generic=random of 6 starters). Storm is electric BLUE with
small purple accent particles (v2.9.0, owner). Connection
passives (v3.0.0, owner controls): Storm sneak+right-click
(empty hand) redstone = power its whole 1 chunk at 15
(StormCharge manager + invisible storm_charge blocks next to
components), double-sneak stops; Emberheart sneak+right-click
furnace = burns/smelts without fuel until double-sneak
(EmberHeat manager, BurnTime via furnace NBT), same click
lights campfire/candle/TNT. DoubleSneak = pure tap logic.
Stonefist sneak+jump = earth travel (EarthSink v3.0.2):
aim down = pit radius ~2, aim forward = 5x3x3 tunnel (floor
kept), aim up-forward = staircase out, aim straight up =
ceiling shaft + lift. NATURAL-earth allowlist only v3.0.1 -
crafted base blocks and ores/valuables never, no drops,
stamina+cooldown, mobGriefing, TEMPORARY: originals restore
(pit 5s, tunnel 8s), restore waits if occupied (never
push-out/suffocate). Scrolls are legacy/admin
only (no loot/drops/crafting). ONE Main Power per player,
permanent; admin /omni commands are the only override. No
power switching. No gods/mythology framing (owner rejected).
Slot-5 ults destroy blocks LOGICALLY (v3.0.0 audit: shape
matches attack physics, NO generic centre crater - Frost =
spike-base holes + fragile freeze-shatter, Wood = root/trunk
burst points, Tempest = strike points, Sonic = beam tunnel;
only Inferno/Meteor Fist/Void impact crater where they truly
explode/land. UltDestruction protections apply).
ALL abilities are bare-hand castable: NO weapon/item requirement
and no weapon-themed moves, unless the owner explicitly asks. Powers have 5
abilities unlocking at mastery 0/15/35/60/85 (ult) - NO skill
tree / branching (removed v2.1.0, moves like v1.5). Passives
unlock automatically M10/25/40/55/70/90, capstone M100
(damage + title, NO constant aura - removed v2.0.0, it was laggy).
Abilities cost stamina (no cooldowns), have cast animations
(RAISE/BUFF/CHARGE) and elemental immunity (own element never
hurts the caster). Healing: kill 3 Witches + 2 Iron Golems to
unlock forever, press H (stamina + cooldown, scales with level).
Omni level mirrors highest vanilla XP level, never drops on death;
max HP +1 heart/5 levels cap +10, strength +0.5%/level cap +25%.
Mastery XP from abilities/kills/surviving; stat points from
character XP. Catalyst is a legacy item (was scroll ingredient);
mastery stored per power id (admin override keeps old mastery).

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
./gradlew build        # jar -> build/libs/omni-3.0.2.jar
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
    Passives.java              Mastery passive list (M10..M100)
                               shown on the K Passives tab.
    Ability.java               Record: name, stamina cost, unlock mastery,
                               optional description (K-screen hover
                               tooltip), cast type, action
                               (ServerPlayer, scale, mastery 0..100).
    CastType.java              Casting animation kind (12, v2.8.0):
                               POINT/PUSH/SLAM/SPREAD/PULL/SPIN/SKY/ROAR
                               per-move poses + RAISE (small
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
    SculkSense.java            Pure sonar/marker maths (v2.4.0):
                               pulse alpha, off-screen test, pips.
                               Rendering is client WardenClient.
    BlinkMark.java             Blink range (18->32) + Blink Mark
                               (sneak mark, drag target along).
    VoidwalkerFx.java          Shared void teleport visuals.
    UltDestruction.java        Slot-5 ult block destruction (v2.8.0):
                               hardness-scaled, protected blocks,
                               no drops, mobGriefing-respecting.
    VoidGrab.java              Void Grasp grab/mass-grab/throw manager
                               (rope-coil particles, server tick).
    MeteorCall.java            Meteor Call (v2.7.0, Emberheart
                               M35, replaced Phoenix Wings):
                               target ring, falling meteor, AoE
                               falloff, burning crater, temporary
                               scorch (reverts, anti-grief).
    BoulderThrow.java          Rip real block / 2x2 chunk / throw
                               manager + anti-grief deny list.
    impl/                      One class per power. Self-contained.
      EmberheartPower.java     Fire.  THE TEMPLATE for new powers.
      StormbornPower.java      Lightning.
      VoidwalkerPower.java     Teleport/shadow.
      StonefistPower.java      Earth/tank.
      FrostPower.java          Ice (v2.9.0): crystal shard,
                               ice trail/prison/spikes/blizzard.
      WoodPower.java           Forest (v3.0.0): vine whip,
                               root trap, poison bloom, log
                               wall, giant tree; silent forest
                               heal passive (NO particles).
  entity/
    WoodModelEntity.java       Vine/root/flower MODEL entity.
  client/WoodModelRenderer.java  Twisting vine, roots, flower.
    IceCrystalEntity.java      Real ice-crystal MODEL entity
                               (SHARD projectile / SPIKE eruption),
                               noSave, server-authoritative.
  client/IceCrystalRenderer.java  Translucent crystal/spike model.
  event/
    ModEvents.java             Forge events: attach cap, clone on death,
                               login/respawn sync, scroll loot/drops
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
                               M35+, once only, forever)
  registry/ModParticles.java   Custom particle types: glow/spark/shard/
                               ring/smoke/star (hand-made sprites).
  particle/OmniParticleOptions.java  Per-particle params (common code):
                               colour gradient, size, lifetime, gravity
                               mode (none/down/rise/attract/swirl), drag.
  client/                      CLIENT ONLY. Never import from common code
    ClientData.java            (except: no client imports in this file,
                               SyncDataPacket may reference it).
    ClientSetup.java           Keybinds cast, Z/X+arrows+V select, stats/heal/battle,
                               bottom-right vertical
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
                               and Passives (dark panel, simple list
                               + lines, hover tooltips).
  item/PowerScrollItem.java    Legacy/admin scroll: right-click learn power (consumed).
  item/CatalystItem.java       Legacy item (was scroll ingredient).
  command/OmniCommands.java    /omni help|info|power|mastery|level|awakening|
                               points|scroll|heal|reset (admin=op2/SP/creative).
src/main/resources/
  assets/omni/lang/en_us.json  Item/key names.
  assets/omni/models/item/     Item models.
  assets/omni/textures/item/   Item textures (16x16 PNG).
  assets/omni/textures/gui/    Parchment panel + power/<id>.png logos,
                               ability/<id>_<slot>.png icons (64x64 detailed
                               scene icons, v2.8.1 - regenerate via
                               tools/make_icons.py), node/*.png
                               passive icons (32x32).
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
13. **Bare-hand casting, awakening only.** No ability may require a
    weapon/item or be weapon-themed (no hammer/sword moves) unless
    the owner asks. The Main Power comes only from rare
    cause-based Awakening (v2.8.0) - failure MUST stay silent,
    and scrolls must not return to loot/drops/crafting.
14. **Verify before claiming done.** `./gradlew build` must pass.
    For gameplay changes, also run the server smoke test and, if
    possible, `runClient` manual checks (see docs/TESTING.md). Say
    clearly what you could not test.

## Checklist: add a power

- [ ] New class in `power/impl/` (copy `docs/POWER_TEMPLATE.md`)
- [ ] Unique `id()`, display name, description, colour
- [ ] Logo: `assets/omni/textures/gui/power/<id>.png` + one icon per
      ability `assets/omni/textures/gui/ability/<id>_<slot>.png`
      (64x64 detailed scene icons like Meteor Call - add the power
      to tools/make_icons.py and rerun it)
- [ ] Each ability has a one-line description (K-screen hover tooltip)
- [ ] Each ability has a cast type: RAISE small / BUFF self-buff /
      CHARGE big+ult (or omit to guess from unlock mastery)
- [ ] Each ability has visual effects via `Fx` helpers, counts scaled
      by `Fx.n(base, Fx.tier(mastery))`; ults get a charge-up + shake
- [ ] 5 abilities unlocking M0/15/35/60/85 (ult),
      stamina costs + cast types set, icons for all 5 slots
- [ ] `register(new MyPower());` + import in `Powers.java`
- [ ] Build passes; test with `/omni power set <id>` and
      `/omni mastery set 100`, use all abilities, check stamina drain/HUD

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
