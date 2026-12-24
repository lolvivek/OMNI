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
poison/witch=Wood (v3.0.0), wither/soul fire/soul sand valley/darkness=Spectral (v3.4.0, 8th power: timed Soul Sword passive 20-40s/cooldown 30-18s by mastery, HUD/K timer, lilac translucent weapon models in entity/SpectralModelEntity + client/SpectralModelRenderer, manager power/SpectralArsenal), generic=random of 7 starters (never Warden). Storm is electric BLUE with
small purple accent particles (v2.9.0, owner). Connection
passives (v3.0.0, owner controls): Storm sneak+right-click
(empty hand) redstone = power its whole 1 chunk at 15
(StormCharge manager + invisible storm_charge blocks next to
components), double-sneak stops; Emberheart sneak+right-click
furnace = burns/smelts without fuel until double-sneak
(EmberHeat manager, BurnTime via furnace NBT), same click
lights campfire/candle/TNT. DoubleSneak = pure tap logic.
Mastery XP v3.1.0 (MasteryXp.java): kill XP by mob max HP
(weak6/normal12/strong25/elite60/huge150/boss500/player40),
ability-hit max 7/cast, survive +2 hostile-only 5s cd,
passive use +5 60s cd, curve 15+3L+L^2/40 (M85 16,985,
M100 24,525). Connection passives v3.1.0 (ConnectionPassives.java):
Frostwalker (still water freezes radius-2 disc underfoot,
melts 3s after leaving, sneak=off, lava/flowing never),
Voidwalker Unseen (sneak+light<=7 mobs lose/can't acquire,
5s hit memory, 4-block close notice, fall dmg halved),
Warden Normal sneak-tap Vibration Sense (client-only,
moving entities radius 16 teal outlines through walls 2s,
3s cd, still=invisible; Battle blind vision unchanged).
Stonefist sneak+jump = earth travel (EarthSink v3.0.2):
aim down = pit radius ~2, aim forward = 5x3x3 tunnel (floor
kept), aim up-forward = staircase out, aim straight up =
ceiling shaft + lift. NATURAL-earth allowlist only v3.0.1 -
crafted base blocks and ores/valuables never, no drops,
stamina+cooldown, mobGriefing, TEMPORARY: originals restore
(pit 5s, tunnel 8s), restore waits if occupied (never
push-out/suffocate). Scrolls DELETED entirely
(v3.6.4: items/catalyst/recipe/command gone). ONE Main Power per player,
permanent; admin /omni commands are the only override. No
power switching. No gods/mythology framing (owner rejected).
Slot-5 ults destroy blocks LOGICALLY (v3.0.0 audit: shape
matches attack physics, NO generic centre crater - Frost =
spike-base holes + fragile freeze-shatter, Wood = root/trunk
burst points, Tempest = strike points, Sonic = beam tunnel;
only Inferno/Meteor Fist/Void impact crater where they truly
explode/land. v3.2.1 signature shapes in UltDestruction.Shape:
Inferno bowl+scorch rim, Tempest strike craters, Void body
impact, Sonic beam tunnel, Frost spike holes, Wood root
bursts, Meteor Fist MOST destructive (deep crater+fissures+
shockwave ring, cap 560, damage unchanged). Protections apply).
ALL abilities are bare-hand castable. Storm slot 2 Thunder
Weapon Throw (v3.5.0) throws the HELD main-hand stack itself
(same stack/enchantments return, durability cost 2, never
breaks; empty hand = summoned temporary thunder axe; returns
after death/unload, floats if inventory full; NO bound weapon
item/hip - Mjolnir fully removed v3.5.0, do not re-add).
Spectral v3.5.0: held spear, shootable chakrams, Spectral
Hands slot 3, Crossbow slot 4. Wood vine one-hand alternating
(free-hand aware, both busy=left), bloom triangle + green gas.
Ember slot 1 Fireball. Other powers:
no weapon/item requirement unless the owner asks. Powers have 5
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
character XP. mastery stored per power id (admin override keeps old mastery).

All code/names/assets are original (v3.5.0 removed the only
third-party asset). Do not copy other mods' code/textures/
names/text; references are look/mechanic inspiration only.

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
./gradlew build        # jar -> build/libs/omni-3.1.0.jar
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
                               login/respawn sync, kill XP, stamina regen tick,
                               double-sneak tracking (Soul Sword /
                               Wood Build piece cycle).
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
  command/OmniCommands.java    ESSENTIALS ONLY: /omni help|info|power set|
                               mastery set|level set|heal unlock|
                               awakening force|admin (admin=op2/SP/
                               creative; panel = client/AdminScreen +
                               event/AdminLogic + AdminSettings).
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
    and scrolls are deleted - never re-add them.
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

## v3.6.0 notes
Wood Whip grapple Spider-Man: range 24->40 mastery, pendulum
rope, A/D steer (player.xxa), W zip/S lengthen (player.zza),
jump/release launch boost, chain free, drain 2/s, grab r20.
Giant Tree domain ult: aim16, 1s telegraph, roots r14 grab12
3s drain, 20s domain caster+pets heal/stamina, enemy spore+
slow, branch 8dmg/2s max2/target, vine trunk, 3 golden fruit,
recast collapse slam+heal, fire ends domain, HUD timer.
NO party/ally system ever (owner dropped it): other players
are enemies, only caster + own tamed pets benefit.
Wood Build PERMANENT 9 pieces (Wall/Ramp/Floor/Roof pyramid/
Stairs/Door/Window/Pillar/Bridge), DOUBLE-TAP cast cycles
(0.35s window, cycle-only+refund), single tap places after
window, sneak+cast places (no cycle), cap 256 config
building.woodBuildCap (refuse at cap, never auto-remove),
sneak+attack own piece dismantles half refund, ownership in
OmniData.buildPieces. Spawn protection OFF default (opt-in
key spawnProtectionRadiusOptIn; old 64 key ignored). Wood
Root Trap sneak = mass roots cap12/r10/+4 stamina per extra.
Souls-like 6 stats (110 pts, cap40, tiers 20/35): Vigor=statHealth,
Endurance=statStamina, Regen, Power, Strength (melee/thrown/
boulder/hands +40% cap, knockback), Dexterity (speed/attack/
projectile +20% cap, cooldown/lockout -15% cap). Stat ids
0 Vigor 1 Endurance 2 Regen 3 Power 4 Strength 5 Dexterity,
respec packet 9. Slot1 NO cooldown all powers, cost 12.

## v3.5.1 notes
Thunder Weapon anti-dupe: RESERVED lock from cast tick (windup
included), one entity/owner spawn guard, claimReturn token
(unregister+discard entity BEFORE restore), atomic inventory
return, dedupe() merge on login + /omni cleanup. Trail dust
small (0.65/0.55, every 2 ticks). Never restore a stack from
an unregistered/orphan thunder entity.

## v3.5.0 notes
No Mjolnir ever. Storm slot2 throws held item/summoned axe, FULL destruction (hardness<0 only safe; config+spawn protection gate, not mobGriefing). Throw/catch right-arm only (owner pen reference). Soul Sword double-sneak toggle, no Y. Hammer/ground abilities clamp+ground-snap aim. Renderer hard-clamps shoulders: arms never backwards. Balance/stats per docs/BALANCE.md v3.5 section (110 pts, cap40, Battle HP max 99.5, slot CD 4/15/14/28/120).

## v3.6.1 notes
Hold-H healing has NO hand-rising/glow pose (owner): never send
a CastAnimPacket for Heal, arms normal/idle. Visual only: low
white (0xFFFFFF) + golden (0xFFD873->0xC98A1B) S_GLOW motes,
3 per 6 ticks, G_RISE gently around body, no flash/swarm/hearts.

## v3.6.2 notes
Thunder Weapon Throw: head/tip-first along velocity, slight
roll only, NO end-over-end tumble (renderer aligns +Y to
position-delta velocity, diagonal tool sprite rotated 42deg,
scale 0.95 / 0.72 near camera, summoned axe 0.80). Outbound
2.2 blocks/tick, return accelerating cap 2.6 curved side/up
arc tip-to-hand, swept 6-substep AABB hits. Trail blue
streaks primary, purple small secondary, low count.
Cooldown 4s (Ability exception), stamina 15, recall free
and never resets cooldown. Range 32->40 by mastery.

## v3.6.3 notes
Thunder outgoing ONLY fix (return curve/catch good, do not
change): spawn right-hand eye height (eye+look*0.9+
right*0.35-0.15y), straight crosshair flight, renderer
THROWN/STUCK orientation constant from synced spawn
yaw/pitch YP(-yaw) XP(90+pitch) roll 90+-12 ZP42 diagonal.
Held item render NONE context + bounds-normalized longest
side ~1.05 blocks (huge modded models normal scale).

## v3.6.4 notes (protocol 14)
Wood Build piece change = DOUBLE-SNEAK ONLY (tap-tap 0.6s,
slot 4 selected, mastery>=60; ModEvents.trackDoubleSneak ->
WoodBuild.cyclePiece). NO double-tap cast ever (owner
rejected it): single cast places IMMEDIATELY, no pending/
delay window. Holding sneak never cycles; sneak+cast
places; guard now-lastAbilityTick>10 so sneak+cast place
does not become a cycle. Client held-cast repeat 14 ticks.
Commands ESSENTIALS ONLY (help/info/power set/mastery set/
level set/heal unlock/admin); power arg = NEW names only
(Powers.COMMAND_NAMES / byCommandName; internal ids + old
names rejected in commands, saves keep ids). Everything
else = admin GUI: /omni admin [player] -> OpenAdminPacket
(snapshot of TARGET + online names) -> client/AdminScreen;
clicks = AdminActionPacket -> event/AdminLogic (re-checks
op2/SP/creative, clamps, syncs target, refreshes snapshot).
Scrolls + Catalyst deleted entirely (registry/items/
models/textures/lang/recipe/command); old items vanish on
world load. README install jar = current version.

## v3.6.5 notes (protocol 15)
Admin panel SLIM (owner): /omni admin = ONLY 8 power
Enable/Disable toggles + Cooldowns True/False toggle.
Nothing else ever goes back in (no mastery/level/points/
respec/heal/reset/battle/stamina/clear/cleanup/target/
force awakening). Disabled = NEW awakenings only
(Awakening.powerForCauseEnabled: disabled cause rerolls
to enabled starters, generic excludes disabled, all
starters off = null silent fail, Warden never in fallback
pool). Existing holders cast normally; /omni power set
and /omni awakening force <player> <power> bypass
disabled. Force awakening is a COMMAND:
awaken immediately, random enabled starter if unnamed,
error if already awakened. Cooldowns FALSE = ability
cooldown gates skipped + timers cleared (OmniLogic),
stamina still limits; heal/mode timers unaffected.
Settings persist in event/AdminSettings SavedData
(static cache + write-through per dimension, overworld
authoritative; MinecraftServer.overworld/getLevel have
no mapping in manual pipeline - do not call them).
