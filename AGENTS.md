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
poison/witch=Wood (v3.0.0), wither/soul fire/soul sand valley/darkness=Spectral (v3.4.0, 8th power: timed Soul Sword passive 40s/cooldown 18s, HUD/K timer, lilac translucent weapon models in entity/SpectralModelEntity + client/SpectralModelRenderer, manager power/SpectralArsenal), generic=random of 7 starters (never Warden). Storm is electric BLUE with
small purple accent particles (v2.9.0, owner). Connection
passives (v3.0.0, owner controls): Storm sneak+right-click
(empty hand) redstone = power its whole 1 chunk at 15
(StormCharge manager + invisible storm_charge blocks next to
components), double-sneak stops; Emberheart sneak+right-click
furnace = burns/smelts without fuel until double-sneak
(EmberHeat manager, BurnTime via furnace NBT), same click
lights campfire/candle/TNT. DoubleSneak = pure tap logic.
NO MASTERY (dev26, owner): whole mastery system removed -
every ability/passive/ult unlocked at full scaling the
moment a power is gained; no XP/tiers/gates/command.
Legacy mastery NBT ignored, milestone points granted once
on migration. Connection passives v3.1.0 (ConnectionPassives.java):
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
abilities ALL unlocked on awakening (dev26) - NO skill
tree / branching (removed v2.1.0, moves like v1.5). Passives are
immediate on awakening (no mastery, no capstone gate).
Abilities cost stamina (no cooldowns), have cast animations
(RAISE/BUFF/CHARGE) and elemental immunity (own element never
hurts the caster). Healing: kill 3 Witches + 2 Iron Golems to
unlock forever, press H (stamina + cooldown, scales with level).
Omni level mirrors highest vanilla XP level, never drops on death;
max HP +1 heart/5 levels cap +10, strength +0.5%/level cap +25%.
Stat points from character XP only.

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
- **GeckoLib 4.x REQUIRED** (owner approved 2026-12-25:
  "if we need dependency just use them") since 4.0.0
  for armor-power suits (geo models, keyframe animation,
  glowmasks). Client AND server, Forge 1.20.1 build,
  mods.toml range [4.4,5), tested 4.8.6, NOT bundled into
  the Omni jar. No Curios/JEI/Epic Fight dependency,
  playerAnimator 1.0.2-rc1+1.20 REQUIRED too
  (mods.toml [1.0.2-rc1,2), client AND server, not bundled).
  4.0.0 is the final released version (2026-12-30), protocol 31.
  Suit textures are original (tools/make_original_suit_skins.py);
  no supplied/NovaSkin texture in source package or jar.

## Build / run

```bash
./gradlew build        # jar -> build/libs/omni-4.0.0.jar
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
    Passives.java              Passive list (all on)
                               shown on the K Passives tab.
    Ability.java               Record: name, stamina cost, slot tier,
                               optional description (K-screen hover
                               tooltip), cast type, action
                               (ServerPlayer, scale, FULL_TIER).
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
                               Fx.n(base, Fx.tier(FULL_TIER)).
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
                               char XP, health attribute, sync().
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
                               level set|heal unlock|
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
   player NBT. Never rename an id after release; add a new power
   instead. Ids: lowercase, no spaces.
6. **Persistence.** New player state goes in `OmniData` fields +
   `serializeNBT`/`deserializeNBT` (both!). Death-copy uses NBT, so if
   it's in NBT it survives death automatically. Transient fields
   (like `lastAbilityTick`) stay out of NBT on purpose.
7. **Damage scale.** Ability actions receive `scale` (Power stat +
   fixed full-power bonus, dev26 no mastery). Multiply base damage
   by `scale`; don't recompute stats inside abilities.
8. **Ability damage.** Use `AbilityUtil.hurt(...)` for ability
   damage (own-element immunity + PvP scale). Direct
   `target.hurt(...)` bypasses those rules.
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
      CHARGE big+ult (or omit to guess from slot tier)
- [ ] Each ability has visual effects via `Fx` helpers, counts scaled
      by `Fx.n(base, Fx.tier(FULL_TIER))`; ults get a charge-up + shake
- [ ] 5 abilities, ALL unlocked on power gain (dev26, ult slot 5),
      stamina costs + cast types set, icons for all 5 slots
- [ ] `register(new MyPower());` + import in `Powers.java`
- [ ] Build passes; test with `/omni power set <player> <id>`,
      use all 5 abilities immediately, check stamina drain/HUD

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
Universal 5 stats ONLY (dev12, supersedes the old 6):
Strength, Speed, Stamina, Power, HP (110 pts; caps
50/50/50/50/80; tiers 20/35, HP tiers doubled 40/70 at
half rate so HP80 = old combined health max, HP40 = old
20+20 split). Fields statStrength/statSpeed/statStamina/
statPower/statHp, NBT statSchema=2; legacy keys migrate
once in deserializeNBT (HP = old max-HP + old HP-recovery
points, Speed = old speed points, total preserved,
over-cap excess refunded). Stat ids 0 Strength 1 Speed
2 Stamina 3 Power 4 HP, refund 10-14, respec packet 9
(protocol 25). Spend/refund/respec go through
OmniData.changeStat/resetStats. Slot1 NO cooldown all
powers, cost 12.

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
slot 4 selected (no mastery gate); ModEvents.trackDoubleSneak ->
WoodBuild.cyclePiece). NO double-tap cast ever (owner
rejected it): single cast places IMMEDIATELY, no pending/
delay window. Holding sneak never cycles; sneak+cast
places; guard now-lastAbilityTick>10 so sneak+cast place
does not become a cycle. Client held-cast repeat 14 ticks.
Commands ESSENTIALS ONLY (help/info/power set/
level set/heal unlock/awakening force/admin; NO mastery command); power arg = NEW names only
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

## v4.0.0-dev armor stage 1 notes (protocol 16)

Suit models in power/armor/SuitDesign (dev15: 21 skin
models MODEL01..MODEL21, ids skin01..skin21, material-only
stats, NO design passives; legacy design ids migrate in
byId for save compat only), core worn-suit logic in
power/armor/SuitPassives (Battle-only,
transient attribute modifiers with fixed UUIDs, removed
when not worn - never permanent, never leak), state in
OmniData (lockedSuit/faceplateOpen/suitPower saved,
suitAssemblyStartTick transient), other-player sync via
SuitSyncPacket (SyncDataPacket is self-only) sent on suit
set/Battle toggle/faceplate/login/respawn/dimension/
StartTracking. Suit is NOT inventory armor: client/SuitLayer
renders the shared GeckoLib GeoArmorRenderer full-body in
one render (applyBoneVisibilityBySlot overridden to all
bones) over the vanilla pose; vanilla armor stacks are
hidden client-side during the render only (stats still
count) to stop clipping/z-fight. Hidden registered
omni:suit_core GeoItem is the shared animatable (never
given out; unregistered Item would crash registry freeze).
Design/animation context via power/armor/SuitRenderContext
+ SuitAnimations (reusable for Warden/Soulforge migration).
Assets contract: geo/suit/<id>.geo.json,
textures/entity/suit/<id>.png + <id>_glowmask.png,
animations/suit/suit.animation.json (assembly/idle/walk/
fly/faceplate_open/faceplate_close; bones armorHead/
armorBody/armorRightArm/armorLeftArm/armorRightLeg/
armorLeftLeg/armorRightBoot/armorLeftBoot + faceplate).
Equip paths: Broken Armor awakening starter + admin
/omni suit set|info|faceplate; Workshop NOT built yet;
Battle works without a Main Power so suits wear in Battle
regardless of powerId. Full details + stubs:
docs/ARMOR_CODE_NOTE.md. Manual build: package.sh compiles
against the SRG GeckoLib jar (compile-only, not bundled)
and FART-reobfuscates with it as --lib; see the note file
for why that is safe and what must never be called.
ARCHEART registered 2026-12-25 fix batch (protocol 17):
id archeart, 9th power, /omni power set <player> archeart,
admin toggle row 9, R casts assigned feature slot in Battle
(OmniLogic intercept, no stamina/mastery gate, empty=no-op),
HUD/K show feature names/costs. Broken Armor awakening:
metal piece breaks on hostile hit (mob/player/explosion,
never cactus/fall/self/own pet) at <=half HP -> pity roll,
silent fail, starter MODEL10 empty slots 16 dust +
workshopUnlocked; never generic pool. Thunder charge buffer
suitCharge 0..6400 spent before dust; TEMPEST lightning/
chain/ult + bolt damage +300 absorb, Thunder Weapon +100,
redstone chunk +10/s, full+full = overload stun/kb/sparks.
Creator name/UUID sharing fields, non-builder 0.70x scaling.
Cast/flight pose MUST apply in CastLayer (post-setupAnim);
RenderPlayerEvent.Pre pose is overwritten by setupAnim (the
invisible-cast bug). Skin hidden PER-PART only after that
suit part locks during assembly (SuitAssemblyVisibility:
legs 12/13, body 16, arms 20/21, head 34 ticks; head shows
faceplate-open), and reappears per-part while folding
(head 0, arms 13, body 15, legs 17) - never an invisible
gap. Boot jets ONLY: no back/trap jet housings or flames
(removed dev4); SuitFlames = 2 boot cones. Glow = second
renderToBuffer pass,
glowmask texture, SuitArmorRenderer.GlowType (eyes shader +
LEQUAL depth; vanilla eyes EQUAL fails, entity shaders cap
front faces ~51% via diffuse, FULL_SKY light dark at night).
Costs: pulse
20/blink 40/missiles 80/shield 30+12ps/ult 400/flight
10-25ps/idle 0.5ps. Details docs/ARMOR_CODE_NOTE.md batch.
Feature slots fully custom (owner 2026-12-25): slots 1-4
ACTIVE, slot 5 ULT only (default Overdrive), PASSIVE
slotless, flight/Pulse are features not free, empty slot
no-op, cooldown+Power cost travel with the feature, NO
slot-1-no-cooldown rule for armor, all slots open from
start. Registry power/armor/SuitFeature, casts
power/armor/SuitFeatures (Pulse/Blink/Missiles/Shield/
Overdrive real, rest registry-only), test commands
/omni suit assign + /omni suit cast until Workshop +
armor power registration join the R/select flow.
Universal suit flight (owner 2026-12-25): every suit flies
double-jump, thruster features upgrade only. Controls
(18:29 correction, supersedes pure-Shift boost): hold
SPRINT key = afterburner toward aim, hold SNEAK key =
controlled descend/land, sneak+jump = hover cancel,
brake wins over boost; bindings read live, HUD shows
actual key names. Sprint/jump held = change-only
SuitFlightInputPacket intent (isSprinting needs forward
impulse), sneak server-observed, server caps/drains.
Server SuitLogic.toggleFlight/tickFlight + SuitFlightPacket,
Power drain, gentle exits, custom client flight pose
(SuitPoseClient) + bob/flames/sounds (SuitSounds, vanilla
sounds low volume). Cast anim categories on SuitFeature,
SuitCastAnimPacket after instant server effect, eased
anticipation/action/recover clips, arm clamps. Redstone
Power pool 0..6400 (64 dust, 1 dust=100), idle drain
Battle only, dead suit at 0 (very slow, B exit + reload),
HUD power bar + dust count, /omni suit reload test command,
suit set grants 16 starter dust. Details ARMOR_CODE_NOTE.

ARCHEART dev6 (2026-12-25/26, protocol 18): structure rebuild
(tapered torso waist 0.66x, neck visible, pauldron top below
chin, narrowed segmented limbs, short sole + under-sole
nozzle), whole-body root flight transform about pelvis +
small local joints (never sibling-root pitch = gaps), boot
flames sole-centred per exact contract: geo sole centre
(+-lc,0.3,-0.95)u, lc 2.65/2.90/3.20/3.50/3.90 by build,
Java BOOT_SOLE_Z +0.95/16, design scale in bootSoleLocal,
gimbal <=7deg. CRITICAL sign convention: vanilla arm/leg
zRot right outward POSITIVE, left NEGATIVE - reversed sign
put feet together with cones outside boots (dev6 proof).
Horns/crystal tips: single-piece/deeply embedded only;
multi-segment rotated stacks read detached in-game under
Gecko cube rotation even when offline preview shows attached.
Idle arms straight 4deg; controls unchanged. Details
docs/ARMOR_BUILD_PROGRESS.md dev6 + FLIGHT_MOVEMENT.md.

ARCHEART dev7 (2026-12-26): full whole-body remake all 18
(angry shallow-wedge visors - never deep-V/tear lines, bigger
helmets), geometry bulk slim+8/classic+10/heavy+12, Java
height +1.8-3.4%, sole lc 2.85/3.15/3.55/3.90/4.35 by build
(sole centre (+-lc,0.3,-0.95)u), renderLiftY + flameScale.
Proof-found rules: NO MODEL18 wing tip caps (floating red
square in side/back even embedded); forearm fins must embed
in the forearm outer wall, never offset. Straight idle arms,
boot-only sole-centred flames, no body gaps in flight -
all re-verified dev7 (662 tests, server Done 21.786s final
jar, jar md5 99769107a64bca1f18d681c1d56b3af5). Details
docs/ARMOR_BUILD_PROGRESS.md dev7. No push/release.

ARCHEART dev8 Workshop stage 2 (2026-12-26, protocol 19):
BuiltSuit list + lockedSuitId in OmniData (dev7 lockedSuit
migrates to one built suit), worn mirror applyLocked/
storeWorn keeps flight/cast/passives unchanged. Workshop
actions WorkshopActionPacket (BUILD/EDIT/DISMANTLE/LOCK/
UNLOCK/RELOAD/TAKE_ITEM/ASSIGN_SLOT, server-validated,
ARCHEART build/edit/dismantle/reload, possession lock/
assign/take), WorkshopSyncPacket -> WorkshopClientState.
omni:suit_item possession/sharing (non-ARCHEART wearer
reduced scaling, duplicate id refused), armor-stand
display copy (anti-dupe: copy never creates possession;
Battle consumes copy, breaks stand, fly-in origin=stand,
else above/behind; SuitSyncPacket fly-in fields wired in
SuitLogic.packet full constructor, SuitLayer 24t travel).
Destruction: lethal worn -> totem_emergency consumed +
heal 10 stay Battle, else suit removed, Normal, health 10.
Thunder charges held item + stand copies. UI: K WORKSHOP
button, WorkshopScreen (gallery/preview geo/11 boxes/
feature list/cost/build anim/cards/assign, GUI scale 2+3),
VisorHud (closed faceplate only; suitFeatureCooldownEnd
serialised into sync NBT for the sweep, cleared on login/
respawn/logout so reset semantics keep; cast syncs after
setting it). Combo registry power/armor/SuitCombo (12 plan
pairs mapped to closest existing features, gold glow +
summary name; effects NOT built, summary says so).
GeckoLib 4.x required BOTH sides [4.4,5) tested 4.8.6 not
bundled. Details docs/WORKSHOP_STAGE2_CONTRACT.md +
ARMOR_BUILD_PROGRESS dev8. No push/release.

ARCHEART dev9 polish (2026-12-26, protocol 19 UNCHANGED -
no packet files touched): owner playtest fixes. (1) HUD:
VisorHud feature icons bottom-RIGHT vertical column (same
geometry as generic ability bar: slot1 top, ult bottom,
bottom=height-18, right=width-6), vertical Power bar left
of column, dust pill at its foot, 3-line header above;
scanner clamps x<=width-64, y<=height-86 so markers never
touch column/vanilla rows; faceplate open = NO suit HUD
except dead-suit hint as top pill (y=24, was height-68 on
heart rows). ClientSetup: Normal mode = ONLY small
"Normal · [B] Battle" pill bottom-right (drawNormalPill),
no icons/stamina for any power; worn suit steps generic
bar aside entirely (VisorHud owns Battle suit HUD);
selected-move pill above column. Vanilla hearts/armor/
hunger centre (width/2+-91) can never collide at GUI 2/3.
(2) WorkshopScreen declutter ONLY (same packets/flow):
three calm panels, numbered steps 1 Blueprints/2 Features/
3 Ability slots, preview ~25% larger + title pill +
labelled slot rails (H1..R2 tags), grouped right actions,
one gold primary, wrapped toast feedback, tooltips over
truncated text, auto-fit button labels GUI 2+3.
(3) Intimidating eyes all 18: tools/make_suits.py
VISOR_STYLES steep angry slits, inner corner dropped to
nose, heavy brow geometry; geo+textures+glowmasks
regenerated, validator clean; ids/stats/features same.
GeckoLib 4.x both sides [4.4,5) tested 4.8.6 not bundled.
Details docs/ARMOR_BUILD_PROGRESS.md dev9. No push/release.

ARCHEART dev9 Workshop preview fix (2026-12-26, protocol 19
UNCHANGED): owner - preview must show how the SUIT looks,
not Minecraft armor. Centre preview + blueprint rows +
built-suit cards now render the actual geo design via new
client/SuitPreviewRenderer (shared SuitArmorRenderer/
SuitGeoModel, base+glowmask passes, faceplate closed/
untouched, assembled, absolute straight idle from
SuitPoseMath stance constants, fitScale frames helmet
crest inside title pill/floor/slot rails GUI 2+3, drag
yaw/pitch centre only). NO local-player doll: dummy
never-added ArmorStand (reserved negative id = own
GeckoLib animation instance) + baked PlayerModel used
ONLY for bone pivots, cubes never drawn; vanilla
inventory-entity transform replicated by hand, GUI
buffer flushed per preview so slot boxes/title/text
paint over. SuitClientState preview override DELETED.
Gallery/card thumbnails culled to list viewport (only
visible rows pay base+glow geo draw, never all 18);
card trim = strip along card foot. Feature/cost item
icons unchanged (they are items, not suit previews).
Compile-checked vs mc-official + SRG GeckoLib; no
package/proof/push (coordinator captures).
dev9 addenda (2026-12-26): (4) Commands ONE path player-
FIRST (/omni power set Steve heartwood); NO bare-value
self shortcut anywhere a value follows (Brigadier read it
as <player> too -> duplicate "soulforge soulforge"
suggestions, unfinishable by tab). powerArgNode uses
SharedSuggestionProvider.suggest (prefix-filtered, each
once); /omni suit suggests suit subcommands only; wrong
slot = helpful "Player name first" error; trailing
[player] optional only info/heal unlock/suit info.
(5) Workshop preview = SuitPreviewRenderer standalone geo
render (centre + gallery thumbnails + built cards),
faceplate closed, NEVER vanilla armor/player model.
(6) HEARTWOOD Wood Whip (owner 2026-12-26): range up -
grab 20 flat -> 24->32 mastery, sneak pull 24->40 ->
32->48 mastery (M50 28/40). Sneak+hold cast latches
aimed block OR mob/player (nearer crosshair hit wins,
wall in front of mob = block) and ACTIVELY PULLS the
caster to the anchor with speed - pendulum latch-only
swing DELETED, do not re-add. Velocity-only steering:
desired 1.75->2.20 blocks/tick by mastery tapering
inside ~6 blocks, accel cap 0.30/tick (W boost x1.18
cap 0.36 drain 8/s, S brake x0.45 cap 0.42, A/D steer
0.35 desired lateral), hard cap 2.6 incl. incoming
momentum, no position snap/rubber-band. Arrival
(2.3 block / 2.4+width/2 entity) auto-detaches capping
into-anchor speed 0.5, tangential momentum exact;
release/timeout/stamina-empty keep momentum exact,
jump-release +0.42y pop only. Player anchor: speed
x PvP scale clamped 0.5..1 (default 1.05->1.32), max
4s (block/mob 10s), LOS raycast detach, stuck watchdog
1.25s. Slot 1 NO cooldown, cost 12, drain pull 5/s
grab 3/s, miss/too-close full refund, normal grab/
carry/throw unchanged. Visual: WoodModelEntity
VINE_TAUT=3 straight taut vine (same synced variant,
no protocol change) + CastType.GRAPPLE appended
ordinal 32t arms-extended pose via OmniLogic sneak
wood slot0 label "Wood Whip Grapple" (lockout stays
18t). Details power/WoodWhip.java + docs/BALANCE.md.

dev9 addenda 2 (2026-12-26, protocol 20): (7) Wood Whip
pull CONTROLLED retune (owner "moves too much", supersedes
(6) numbers, ranges unchanged grab 24->32 pull 32->48):
cruise 1.35->1.70 blocks/tick (PvP x0.6 = 0.81->1.02),
accel cap 0.18 (W boost x1.15 cap 0.22, S brake x0.40
cap 0.34), A/D steer 0.22, tangential swing damped
x0.80/tick toward steer target (no orbit), taper
0.30+0.16/block (full cruise only beyond ~7-9, 0.67 at
arrival), overspeed decel cap 0.34 (arrival braking),
arrival radial cap 0.35, hard cap 2.0. (8) K-menu
"Clear my builds" HEARTWOOD ONLY (takes locked Workshop
slot, label "Clear my builds · 32m (N)", two-click
confirm 5s expiry, tooltip own-only): WoodBuild
.clearNearby server-validated - power wood, fixed
CLEAR_RADIUS 32 (any cell in radius = whole piece),
only caller's own OmniData.buildPieces entries (ownership
record; natural/other players' never touched), cells
removed only if still placed block type, half stamina
refund/piece, low particles (3/piece, cap 12 pieces),
20t packet spam guard. ClearWoodBuildPacket appended
id 22, carries NO values; PROTOCOL 19->20. Client count
from synced buildPieces via WoodBuild.countNearby
(cellPositions geometry-only mirror of layout - keep in
sync; 250ms label cache). 740 tests. No package/push
(coordinator proof: menu + before/after).

dev9 addenda 3 (2026-12-26, protocol 21): (9) TITANFIST
ground repair (owner: rock user repairs destroyed ground
ANY type). power/GroundRepair: every block Omni DESTROYS
is recorded pre-removal (pos, restore blockstate id, game
time) in per-dimension SavedData omni_destroyed_ground
(parallel arrays, insertion-ordered; config repair.*:
enabled true, maxTracked 20000/dim FIFO, maxAgeDays 7,
0=never). Record sites: ALL UltDestruction removeBlock
paths (ellipsoid/meteor ring+fissure/freezeShatter/
spectralBreak) + SpectralArsenal punch + ThunderWeapon
smash. NOT recorded: BoulderThrow rip + Spectral chunk
grab (carried/moved, place-back = dupe), EarthSink
(self-restores), Inferno scorch conversion. restoreKind
(pure, decided at record): block-entity blocks (chests/
containers/furnaces...), bedrock/unbreakable/portals/
spawner/ender chest/beacon/enchanting/respawn anchor/
lodestone/conduit/reinforced deepslate/budding amethyst/
fire/fluids NEVER; ores->host rock (deepslate ores->
deepslate, nether ores+ancient debris->netherrack, else
stone; gilded blackstone->blackstone), valuables (diamond/
emerald/netherite/gold/iron/lapis/redstone/amethyst/raw-
metal/obsidian/anvil/copper-block family)->stone, TNT->
dirt; everything else ORIGINAL state any material.
K menu TITANFIST ONLY "Repair ground · 16m" (Workshop
slot, like HEARTWOOD clear; one click closes screen to
see it; cooldown label from synced OmniData
.groundRepairCooldownEnd). Server: stonefist only, radius
16 3D, cap 600/use, nearest-first selection, bottom-up
placement, ONLY air/replaceable cells (never overwrites
placed/builds), entity-occupied cells skipped+kept
tracked, stamina 25+0.05/block (partial nearest-first if
short, rest stays tracked), 200t cooldown persisted.
Fallback ONLY if zero tracked in radius (pre-update/
creeper craters): natural-terrain fill, rim=median natural
surface annulus 6-8, fill r<=6 columns 1-4 below rim with
own surface material (grass top+dirt under), cap 256,
min 12 cells + deep centre (anti-hillside), crafted
surfaces/deep holes/occupied/spawn-protection refused,
onGround required, same cost/cooldown. mobGriefing does
not block repair (constructive). RepairGroundPacket
appended id 23, NO values; PROTOCOL 20->21. 774 tests.
No package/proof/push (coordinator: crater before/after,
multiple ground types).
dev9 addenda 2: (6) HEARTWOOD whip grab 24->32, sneak+hold
pull 32->48 mastery, CONTROLLED cruise 1.35->1.70 b/t,
damped swing, early taper, momentum kept, W/S/A/D.
K "Clear my builds 32m (n)" two-click, own pieces only,
ClearWoodBuildPacket id22 protocol20. (7) TITANFIST
GroundRepair: tracked Omni destruction (ults/Spectral
Hands/Thunder) SavedData, K "Repair ground 16m"
RepairGroundPacket id23 protocol21, original type any
material, air-only, ore->host rock, valuable->stone,
TNT->dirt, block-entities never recorded, untracked
fallback natural fill, stamina+10s cd. Both K buttons
share Workshop slot, power-gated visibility.

ARCHEART dev11 (2026-12-26, protocol 21 unchanged): ALL 48
registry features implemented (15 active/28 passive/5 ult),
no not-built casts. Remaining actives+ults in
power/armor/SuitFeatureCasts (Fx.schedule timed effects,
re-check worn/alive), feature passives in
SuitFeaturePassives (tick every tick after SuitPassives.tick
via ModEvents, cleanup with SuitPassives.cleanup, own effect/
attribute tracking, temporary ice/lava crust restore).
Combos all real: homing swarm follow-ups in SuitFeatures.
missiles, cast combos in SuitFeatureCasts, passive combos in
SuitFeaturePassives. Thruster upgrade flightPowerMul/
flightSpeedMul consumed in SuitLogic.tickFlight. Compass
HUD gated compass_hud/full-visor in VisorHud. Camo hides
suit for other players via existing SuitLayer invisibility
check. 949 tests. No push/release.

Short-text rule (owner 2026-12-26 dev12, "stop long
hovering tooltip text everywhere"): ordinary hover =
basic few words, max 2 lines (numbers kept short);
full detail only behind "?" help icons (hover explains,
Workshop click = short toast), detail lines wrapped
<=7 words. Shared helper client/HelpTip (lines/detail/
shortText/drawIcon) - use it for new UI text, never
hand-roll a multi-line hover. Applied WorkshopScreen
(row/card/cost "?" + short hovers/toasts), OmniScreen
(STATS/MOVES/row/footer "?"), AdminScreen ("?" +
toggle hovers), VisorHud (labels only, no cursor).

ARCHEART dev12 run gait (2026-12-26, protocol 21 unchanged):
procedural stride in SuitPoseMath gait* + SuitPoseClient
(own phase from ground speed, cadence walk1.85/sprint2.65
steps/s speed-scaled 0.55-1.35x, tanh-dwell waveform,
legs walk -43/+46 sprint -55/+64deg, counter-phase fist
pump -25/+19 / -38/+25 + inward fist turn, root lean
walk3/sprint9deg via flight whole-body transform + local
torso, twist 5.7/9.7, roll, plant dip AT strike, head
counter-stable). Walk!=sprint via sprintW blend. Gecko
walk/run clips secondary ONLY, NO vertical bob ever
(fixed-timer bob = floaty defect); run clip = swept wings/
open thrusters/palm clench 0.88 (walk 0.92), selected via
SuitRenderContext.sprinting. Foot plant (theta=k*pi, one
plantIndex definition) fires ground-block dust 3-7 low +
SuitSounds.step(player,sprintW) hydraulic hook same frame;
old 4x/sec swing poll deleted. Straight idle exact at
gaitW0; flight/cast untouched (cast overrides after gait).

ARCHEART dev12 sound remake (2026-12-26, protocol
unchanged): ALL suit + worst power sounds are now
original synthesis (tools/make_sounds.py, fixed seed,
mono 44.1k ogg, no samples/vanilla audio) registered in
registry/ModSounds + assets/omni/sounds.json (91 events,
92 files, subtitles in en_us). Suit: assembly/fold/
faceplate/flight start+loop/afterburner start+loop/land/
hydraulic steps x2/servo x2/warning/critical/power
empty+up/feature casts/ults/emergency/destroyed/
build/repair/dismantle/UI click+select+error - client
transition-driven in client/SuitSounds (distance-culled,
pitch-varied, cooldowns, jet loops crossfade; low/empty
Power warnings local there, NOT ClientSetup). Per-move
identity: move_<power>_<slot> signature (element timbre
x slot contour x root note) for all 40 moves of the 8
powers, played low in OmniLogic.moveSound under the
move's own effect sound (free recasts pitch-shifted);
feat_<feature> for 16 suit features (pulse/blink/
missiles/shield keep their own custom sound). Cheap
vanilla deleted everywhere: NOTE_BLOCK_*, BEACON_*,
PISTON_*, ELYTRA_FLYING, IRON_GOLEM_STEP, UI_TOAST,
PLAYER_LEVELUP, EXPERIENCE_ORB, ANVIL_USE, TOTEM_USE,
ITEM_BREAK, ARMOR_EQUIP_IRON, firework/crossbow/arrow/
enderman/glass in suit casts. Kept thematic vanilla:
lightning/trident (storm+spear), warden sonic boom,
smoke hiss, elemental break/place/explode in powers.
AbilityUtil.sound adds +-5% pitch variation. Regenerate:
python3 tools/make_sounds.py (also merges move/feat
events into sounds.json + lang).

Cast animation remake (owner 2026-12-26 dev12, protocol
24 shared with faceplate packet): CastPose keyframe
tracks, arm z sign CORRECTED (right outward +, left -;
was inverted = SPREAD/ROAR/SPIN arms crossed inward
clamped at torso), click peak tick 4-6 (2-3t coil,
easeOutExpo snap + overshoot, settle, recover), charge
ults coil+shake/glow-grow capped to tick 8 release
(server effect scheduled there), hold/channel freeze
on holdFrame/brace plateau for exact server hold
(CastAnimPacket +holdTicks, -1 = until replaced: Wood
Whip grab/grapple, Boulder, Void Grasp; SuitCastAnim
Packet +featureOrdinal/holdTicks: shield real bubble,
grapple 20, turret 96, rapid 18 recoil pulses, beam
brace, orbital 24 charge-crash). Packet CastType is
authoritative over AnimClips clip type (clip = amp/
twist/crouch/lean/charge colour). Suit geo cast clips
FINALLY play: SuitAnimations cast controller +
SuitRenderContext cast fields from SuitPoseClient via
SuitLayer (pods/palm/shield/visor/core/thrusters;
hold loops; new grapple/injector/blink/overdrive clips
in make_suits.py + json). Suit envelope peak 32%
overshoot 1.14 (was 55%); GRAPPLE arm forward -1.56
(was overhead -2.75), SCAN hand-to-visor, SLAM crashes
down. Per-move identity table docs/MOVE_IDENTITY.md
(input click/hold/channel/use, pose, effect) - new
moves add a row + clip. Heal still NO pose (owner).

ARCHEART dev12 faceplate fix (2026-12-26, protocol 24):
sneak held + Jump PRESS edge toggles faceplate (was
designed, never wired - admin command only, owner
"sneak+jump nothing happening"). Pure gate
power/armor/FaceplateCombo (TestOmni-pinned): worn
Battle suit, ground/air/flying/dead-suit all toggle,
repeat press toggles back, combo press CONSUMED for
flight + clears half double-tap (never takeoff/land),
jump alone + sneak-alone descend unchanged, holding
both after toggle = hover cancel. SuitFaceplatePacket
appended id 24 (no payload, 1 packet = 1 press edge;
server SuitLogic.toggleFaceplate revalidates + 3t
anti-spam, syncs self + tracking; plate anim/sound via
existing SuitSyncPacket transition hooks). Suit worn
suppresses Stonefist EarthSink sneak+jump. HUD: visor
key line ground+flying "[Sneak]+[Jump] face" actual
bindings + transient open/close pill.

SOULFORGE Spectral Hands remake (dev12, protocol unchanged -
pose rides entity synched data, no packet): code-drawn giant
blocky hands DELETED. GeckoLib geo hands from
tools/make_spectral_hand.py (right/left mirrored geo +
animation pairs, 18 bones/84 cubes, 3 phalanges/finger +
opposed thumb, tapered palm/mounds/sigils/cuff/forearm wisp,
128px translucent spectral-blue texture alpha ~190-235).
Scale HAND_SCALE 0.90 (was 1.25): ~1.8 blocks incl wisp,
palm+fingers ~1.35, human 2:1 ratio. SpectralModelEntity
implements GeoEntity, synced POSE+POSE_SERIAL (serial
restarts repeat clips), clips summon/idle/grab/hold/slam/
release, blend 0-5t per pose; SpectralArsenal.handPoseFor
priority slam>grab>hold>release>summon>idle. Palm faces -Z
(fist/grab forward, back sigil to owner), curl +X, XRot =
finger tilt (renderer XP(-pitch), frame-interpolated).
Follow is server-eased (handEase/handAngleEase, velocity
lead, teleport snap >3.2 blocks): idle k.36 palms in 17deg,
grab in 46, hold cupped in 70 pitch24, punching fist k.74
crosses to centre, thrust sin over 9t. Renderer =
GeoEntityRenderer, HAND geo path (translucent emissive,
fullbright via actuallyRender, alpha breathe .86-.96),
other variants keep cuboids w/ interpolated yaw/pitch.
Hand particles capped (summon dust10, grab 8/10+8, punch
8+6/target, ambient 2/hand staggered 24t, expiry 6).
Regenerate: python3 tools/make_spectral_hand.py.

Per-move destruction audit (dev12, protocol unchanged):
docs/DESTRUCTION.md is the authoritative per-move table
(all 9 powers + ARCHEART features: input + shape). Shared
helpers in power/UltDestruction (terrainAllowed gate =
mobGriefing+ultBlockDestruction config+spawn, allowedAt
per-block spawn, crackSurface/scorchSurface/freezeSurface
surface-only material-logical, named suit-ult shapes,
shared multi-impact budgets Void420/Tempest320, Meteor
560 ceiling). Owner full-destruction exceptions Thunder
Weapon + Spectral Hands: config+spawn only, NOT
mobGriefing - do not gate them with terrainAllowed.
Every destroyed block GroundRepair.record before removal;
conversions (scorch/freeze) natural-surface only, never
crafted; temporary blocks register TempBlocks originals
(crash-safe). New moves/features: add row to
docs/DESTRUCTION.md + use these helpers, ults strongest.

Power-switch fix (owner 2026-12-26 dev12, protocol
unchanged - no packet shape change): /omni power set
any->any is immediate. Root cause was isSuitWorn =
Battle+locked regardless of powerId and grantPower
never folding the suit, so ARCHEART->HEARTWOOD/
SOULFORGE kept suit HUD/visor/flight over the new
power. OmniLogic.grantPower: real switch runs
cleanupForPowerSwitch (suit fold+stow unless new=
ARCHEART, Warden form revert no exhaustion/Battle
kept, Spectral/WoodWhip/domain/grabs/connections/
passive effects end, heal channel ends), Battle
stays, SyncData + SuitSync always sent (design id +
worn=false = fold clip for viewers), max HP follows
new mastery. OmniData.suitStowed (saved): locked suit
stays owned/locked with Power/condition/slots but
never wears across Battle toggles/relogs until
explicit re-lock (Workshop/item/admin suit set) or
ARCHEART grant (un-stow + re-assemble in Battle;
suitless = starter, unlocked collection re-locks
newest, never duplicate starter). Same-power re-grant
never stows (shared wearer safe); real switch stows
shared suits too. Switch TO Warden in Battle
transforms. Per-power mastery + stats preserved.

Suit destruction cleanup (owner 2026-12-26 dev12, protocol
unchanged): destroyed suit = entry removed by id, lock +
mirror + slots cleared, selected slot reset, shield/feature
cooldowns/damage feed cleared, Normal at 10 HP, flight ends
gently, faceplate/visor off, design + feature passives strip
immediately, syncAll. THE cast gate is
OmniData.canCastSuitFeature = Battle + not stowed + live
locked BuiltSuit entry above 0 HP (hasLiveLockedSuit); the
mirror design/slots alone NEVER cast/fly/visor/passive
(SuitLogic.wornDesign, SuitFeatures.cast, OmniLogic R +
cycle, VisorHud/ClientSetup all read it). Suitless ARCHEART
HUD = clean pill only (Normal pill / Battle "No suit -
Workshop"), R says lock another suit; locking another live
suit is the only way back. 0-HP suits cannot lock/reload.

Heal usage bar (owner 2026-12-26 dev12, protocol unchanged -
healUse/healChanneling ride SyncDataPacket NBT): bar = heal
LIMIT not HP (hearts separate). OmniData.healUse 0..1 saved+
synced (death/logout/re-press never reset), fills by HP healed
toward 6s burst budget (healBudget, same rate/stamina as old
channel), healing stops at full, drains full->0 over 20s while
not healing (power/HealUse pure maths + tests). Old per-press
budget + heal cooldown/lockout DELETED (release/re-press exploit
gone); stopped channel never auto-resumes while key held.
ClientSetup HEAL_HUD own overlay (Normal/Battle/suit/no-power):
centre pill height-111..-92 clear hearts/hotbar/abilities GUI2+3,
"♥ Heal [<actual key>]" + %/Full, gradient emerald->gold->amber,
sub-pixel edge, near-full (>=80%) amber glow pulse, client
extrapolation between 2/s syncs + lerp (no tick jumps).
Auto-hide: fade in on press/channel, stays healing/held/FULL
(warning), fades out 2.5s after last activity, drain continues
hidden. Heal still NO pose, white/gold motes only.

TEMPEST Storm Fly (owner 2026-12-26 dev12, protocol 26):
slot 4 Thunder Dash DELETED everywhere (move/HUD/icon/
docs/lang/animation file; historical changelog kept),
replaced by Storm Fly (M60, violent=false Normal+Battle):
cast thunder-launches to a LOW hover ~8 blocks above
ground (6-10 band, rescue cast hovers in place, void
+2), 12s flight, 18s cooldown from cast, 20 stamina
upfront + drain hover 2.5/s surge 5/s brake 1.5/s with
regen PAUSED while flying. Controls = ARCHEART suit
flight: WASD/Jump hover (vanilla flying abilities,
server re-asserted), hold Sprint = surge toward AIM incl
pitch (aim up climbs high; cap 1.25 b/t), hold Sneak =
descend/land (suit descendVelocity), sneak+jump hover
cancel, brake wins. Recast slot 4 = free toggle-off
(cooldown keeps running). No jet flames/damage/
destruction; particles capped low (launch 24 sparks+6
purple+ring, trail 2/4t, arc 1/12t, land 12) in
power/StormFlyMath ceilings; thunder = move signature +
vanilla lightning/trident cracks (transition only).
Server power/StormFly (+ pure StormFlyMath), state
transient in OmniData storm*, held-key intent reuses
SuitFlightInputPacket (each manager accepts true only
while its flight active), pose sync StormFlySyncPacket
appended id 25 (start/surge-brake/end/StartTracking,
never per tick) -> client/StormFlyClient (blend/bank
smoothing, timer expiry) -> CastLayer held pose under
cast clips (CastAnimations.Pre hides like casts; suited
never storm-flies, start blocked worn + suit flight
blocked while storm-flying). Fall damage cancelled
flying + landing grace (160t airborne end, cleared at
touchdown), gentle slow-fall exits, touchdown ends.
HUD timer pill both modes with actual Sprint/Sneak
bindings. Icon stormborn_3 regenerated (hover figure,
lightning wings, no flames). 1104 tests.

DEFECT2/3 (dev12, protocol unchanged): destruction gate
is SuitWorkshop.hasWornLockedSuit (Battle+not stowed+
locked entry, ANY condition) - NEVER canCastSuitFeature
(hp>0), which refused the death-save at exactly 0 HP.
destroyBrokenSuit sweep every player tick (before
passives): 0% by any path = totem rebuild or entry
removed + lock/mirror cleared + syncAll same tick
(worn=false, condition 0/0), worn = Normal at half
Normal HP, not-worn cleanup leaves HP/mode untouched;
broken unlocked purge, Workshop/client never list or
render 0% LOCKED/worn, stale mirror cannot resurrect
(storeWorn). Heal bar display state = HealUse.displayUse/
stateLabel(server, shown): server-full forces full fill
+ "Full", label always drawn incl 0%. 1125 tests.

QA fixes (dev12, protocol unchanged): Earth Wall + Glacial
Prison cage = solid combat constructs, full terrain gate
(terrainAllowed centre + allowedAt per block; gated wall =
blocked+refund, gated prison = no cage, chill/DoT land).
Suit Light = spawn-only allowedAt, documented exception
from mobGriefing/config half (invisible non-solid, like
trail/Frostwalker; docs/DESTRUCTION.md). Heal bar charges
APPLIED HP only (PvP x0.7 fills x0.7, like stamina).
VisorHud coords cache key = XYZ+dimension+biome. Empty
suit slot (and cooldown/Power refusal) = no cast lockout /
lastAbilityTick, lockout only on CAST.

ARCHEART dev13 MODEL03 adult-bulky hero-one (2026-12-26,
protocol unchanged): ONLY MODEL03 geometry/texture/glowmask
changed (other 17 + shared animation byte-identical, hash-
verified). Dedicated build_vanguard/paint_vanguard in
tools/make_suits.py, ONE plate pass, geo in FINAL visual
units, SuitDesign scale 1.00/1.00, renderedHeight 37.6/16,
flameScale 1.12. Measurements validator-pinned: height
37.6u, head 9.14x7.8u (20.7%), shoulders 25.8u, waist
13.2u (ratio 1.96), depth 7.8u, hip/legs 17.7u (47.1%),
195 cubes (cap 220), palette 5+glow flat, crystal core,
20deg ear-up visor, straight idle stance unchanged.
Pivots at VISUAL joints (head 29.7, body 19.0, shoulder
+-9.8/27.4, hip/boot +-3.6/17.7, palm +-9.8/14.2/-3.15):
GeckoLib copies vanilla part rotation only, so limbs rotate
about real joints. Sole contract MODEL03-only: centre
(+-3.6,0.35,-1.1)u size 5.6x0.7x8.6, nozzle flush;
SuitPoseMath bootSoleZ/hipX/hipYForDesign + bootSoleLocal
overload (defaults = old maths for other 17), SuitFlames
passes them. FP gauntlet MODEL03 anchor palm 9.8/14.2/
-3.15 fpScale 0.72; Workshop fitScale width 1.82.
Regenerate: python3 tools/make_suits.py skin03 (named
regen no longer rewrites shared animation). Known proof
checks: faceplate-open vanilla face sits below helmet chin
(eye/hitbox unchanged, inherent to 37.6u visual), held-item
offset vs fist, doorway clipping 2.35 blocks visual.

ARCHEART dev14 MODEL all-18 (2026-12-26, protocol 26
UNCHANGED - no packet changes): all 18 suits adult-bulky
skin designs, display names MODEL 01–21 everywhere display
(Workshop/HUD/commands help/README/lang via
SuitDesign.displayName; internal ids + enum constants +
old saves unchanged, legacy auto-names = id-uppercase or
id+" Suit" read as MODEL via SuitDesign.savedNameDisplay).
Classes exactly 6 slim/6 classic/6 heavy (Build enum now
only those three): 01 classic 02 slim 03 slim 04 classic
05 slim 06 heavy 07 classic 08 heavy 09 slim 10 classic
11 slim 12 heavy 13 heavy 14 classic 15 heavy 16 slim
17 classic 18 heavy (by internal id order). Geo final
units 188-203 cubes, scale 1.00/1.00 all, geoHeightU per
design, flameScale by class slim1.00/classic1.12/heavy1.24.
Exact anchors SuitPoseMath.anchorsForDesign table from
make_suits.py validator: sole centre (+-sole_x, sole_h/2,
-1.1)u, flame z +1.1/16, hip x = sole x, palm x =
shoulder x, head pivot, preview span; NO MODEL03-only
special cases in preview/hand/flame (all read the table).
Plus workstream B: Fx size/count, FP cast poses all
powers, peak motes, suit feature poses/effects, shield
bubble persistent, tapered cruise flames, smaller FP
gauntlet (fpScale .50/.48/.46 by class), HUD hint
top-right auto-hide. 1131 tests. No push/release.
Dev14 QA fix loop (2026-12-26, same version/protocol 26,
repackaged): cast/ult Fx denser + Fx.line keeps colour
(30t, 32% dark mix, bigger sparks; counts still capped,
no balance/damage change); near-camera particle cap
OmniParticleOptions.nearCameraCap (FP motes no longer
giant blocks); suit epithets purged from display -
Workshop/commands neutral
"Classic - iron" subtitles (SuitDesign.neutralSubtitle);
generator minors MODEL09/16 lightened, MODEL03 jaw uses
primary (no beard read), MODEL17 core 1.15->0.95,
validator OK. 1133 tests PASS, server Done (19.665s),
client joined. Jar 2781569 bytes md5
9bde50e4ed57fae1d15b3914c143eb5f. Proof recaptured
(v418): TRUE backs all-18 + hero, side casts with live
targets (peaceful despawned 417 targets - use easy +
helmet zombies), uncropped boot static/hover/cruise,
assembly strip all panels filled, FP cap, neutral
Workshop. No push/release.

ARCHEART dev15 skin models (2026-12-26, protocol 26
UNCHANGED): old suits deleted, zero inheritance. All 21
catalog skins are suit models MODEL01..MODEL21 (ids
skin01..skin21, display "MODEL 01".."MODEL 21"),
materials 1 netherite 2 chainmail 3 iron 4 diamond
5 iron 6 diamond 7 gold 8 gold 9 leather 10 leather
11 diamond 12 chainmail 13 chainmail 14 diamond
15-17 netherite 18 gold 19 leather 20 iron 21 netherite.
All Build.CLASSIC, scale 1.00/1.00, geoHeightU 37.6,
uniform classic anchors SuitPoseMath.anchorsForDesign
(sole 3.6/16,0.35,1.1/16 size 5.6x0.7x8.6, hip 3.6/16,
17.7/16, shoulder 9.8/27.4, head 29.7, palm 9.8/14.2/
-3.15, fpScale 0.48, flameScale 1.12, previewWidth
25.83/16). Stats derived from MATERIAL only (bias, max
HP, armor/toughness/speed/jump/mining/knockback/step,
blue flames chain/diamond/netherite); per-design
passives DELETED (fields + SuitPassives branches +
feature/cast/flight design branches; Workshop/command
"No design passive"). Core kept: attributes, universal
flight, Power idle/shield drain, dead suit, condition
sputter/alarm, thunder chunk charge, shield projectile
block, flight fall cancel. Legacy saved design ids
migrate via SuitDesign.byId to the corresponding skin
model (save compat only, never displayed; BuiltSuit/
WorkshopDraft normalise to skinNN on load). Starter =
MODEL10, default/fallback = MODEL03. Assets contract
geo/suit/skinNN.geo.json + textures/entity/suit/skinNN
(+_glowmask) from generator workstream. No push/release.

ARCHEART dev17 (2026-12-27, protocol 27 unchanged): suit
BODY animations via playerAnimator 1.0.2-rc1+1.20 (owner
ask; PAL has no Forge 1.20.1 build). REQUIRED client+server
like GeckoLib, not bundled, no bendy-lib. Clips in
assets/omni/player_animation/ (tools/
make_suit_body_animations.py): heavy walk, run, hover
(legs down arms out), fast flight (arms back + root
transform horizontal), takeoff, landing, slam; idle = no
clip = pure Minecraft stance. client/SuitBodyAnimations
classifies from observable movement (SuitAnimState pure,
unit-tested), blends 3-7t; procedural stance/flight joints
+ root gait lean stand down while a clip owns joints; cast
poses/dead sag/clamps/root pitch/GeckoLib plates+faceplate
layer on top. Palm thruster particles in flight + boot
flame cones. Epic Fight combat mode: body clips do not
play (vanilla-model limit), not claimed compatible.
Best-9 pack suits (img_0423/0430/0426/0427/0431/0417/
0414/0429/0415) owner-approved: exact unchanged textures,
slim/classic, HD128 preserved, neutral model names,
licence UNKNOWN = private dev only, never public repo/
Modrinth without licence check. 2 exclusive powers per
suit = later owner design, do not invent. No push/release.

Pack implemented (dev17; dev45 kept MODEL22-25 only)
in SuitDesign, hero flag (MODEL03 + pack; replaces skin03
special cases in SuitDesign/SuitPoseMath anchors, slim palm
5.5), materials 22 diamond 23 netherite 24 gold 25 chainmail
27 diamond 28 netherite 29 iron 30 leather, slim
22/30. Assets via tools/make_hero_suit.py --pack:
textures byte-identical copies (md5-verified in generator),
HD128 preserved, geo UVs at native texture size, glowmask
derived only. Workshop/commands via values(). Licence
unknown = private dev only. Tests updated (30 models).

ARCHEART dev18 (2026-12-27): glitch ROOT CAUSE was clip
format, not signs: playerAnimator Emotecraft JSON reads
x/y/z as POSITION, pitch/yaw/roll as ROTATION; dev17 clips
used x/z so all rotations parsed zero, no clip posed the
body, ownsJoints blocked procedural hover = merged limbs +
flames offset. Generator emits pitch/yaw/roll (vanilla
signs, applied directly), returnTick for loop, body-y in
ModelPart pixels down-positive (authored blocks up-positive,
x16 negated on emit). NEVER use x/y/z for rotation in
player_animation clips; TestOmni guards it. Clean shell:
42 cubes (was 169), fewer bigger plates only, exact
textures, helmet 8.9u < chest 10.0u, ratio 1.41:1:1.20.
Hover 32deg arms / 16deg legs, flames sole-centred, palm
thrusters hover/takeoff only. 1147 tests, server clean,
proof your_files/omni-v400dev18-*. No push/release.

ARCHEART dev19 (2026-12-27): solid flame cones DELETED
(owner lag + "use particles with the jet"). SuitFlames =
client-tick particle jets at boot soles + palms,
JetParticleMath budget/LOD (cull >48 blocks, far/minimal
halve, global particle cap, multi-flyer cap 240/tick,
zero server cost/packets). Hover legs natural parallel
4deg (supersedes dev18 16deg; clip + procedural + jet
anchors agree). Perf: VisorHud scan throttled 5x/s,
animation cleanup O(n^2) removed, glow cull 48 blocks.
No push/release.

ARCHEART dev20 (2026-12-27): jet fire MORE, small length
(owner). Near boot emission doubled (hover/cruise
4/boot/tick, boost 5, brake 3), lifetimes 6/6/7 so
worst-case live capped 60/flyer; lengths hover 1.35 /
cruise 1.85 / boost 2.45 / brake 1.05 blocks. Stream =
2 white-hot core particles at sole + larger coloured
outer stream tapering to tip, tighter spread; palms
subtle intensity 0.55 hover/takeoff only. All lag caps
preserved. Whole-mod quality bar + audit order in
docs/QUALITY_TARGET_PLAN.md (top-tier polish reference =
inspiration only, never copy assets/code/names). 1160
tests PASS. No push/release; best-9 licence unknown.

ARCHEART dev21 QA defect fix (2026-12-27, same version/
protocol, no HUD change, idle = pure Minecraft stance):
proof defects were giant detached cyan/white orbs in
cruise/boost, tiny sparse hover bubbles + invisible palms,
and suit-up torso/arms floating above the head under a huge
gold blob. Root causes + fixes: jet particles spawned up
to 60% down-stream with 20% velocity inheritance (segmented,
trailed into TP camera, perspective-ballooned) -> spawn AT
sole/palm (sub-tick stagger <=16%), FULL velocity inheritance
(drag 0.96), outward bulge + attract-to-tip taper, bigger
sprites (core/mid/edge 0.27/0.40/0.34) under hard angular
cap JetParticleMath.angularCap via client-local
OmniParticleOptions.angularCap (never serialised); denser
hover/cruise 5/boot, boost 6, brake 4, palms 2/hand near-
boot size/alpha, life 5/5/6, worst live 70 hover/60 boost,
lengths hover 1.50/cruise 2.15/boost 2.85, arrow/banking
kept. Suit-up: storage/sky fly-in DELETED (armor-stand
fly-in only; otherwise plates assemble in place converging
onto body), assembly/folding clip offsets <=5u/axis
(validator-pinned), Battle-toggle gold burst/ring suppressed
while a suit assembles/folds (non-suit powers keep it),
small orange snap sparks only (<=8/lock), eyes+core+palms
light together at faceplate shut 34t (nothing staged).
Details docs/PARTICLES.md. No jar/version/capture/push in
this fix; recapture same angles before calling it fixed.

ARCHEART dev21 QA loop2 jets (2026-12-27, same version/
protocol, no HUD change): particle jet streams DELETED -
proof still showed giant detached cyan orbs in cruise
(trailing TP camera) and white palm/boot blobs in hover.
Jets are GEOMETRY now: client/JetStreamRenderer tapered
crossed ribbons (white core 0.45x width/0.72x length inside
cyan/orange sheath, alpha fade to point), anchors recomputed
per frame from posed sole/palm maths (interpolated pos),
lengths hover1.25/cruise1.90/boost2.45/brake1.05 flare
(x flameScale), palms 0.55x hover/takeoff only. Camera
locks in power/armor/JetStreamMath: tip clamped >=1.5
blocks from camera, near-nozzle alpha fade <1.8, fixed
world width. SuitFlames = only tiny sparks (0.05 quad,
boot/3t palm/4t, life4, ~5 live/flyer) + suit-up snap
sparks unchanged. JetParticleMath slimmed to quality/cull/
axis-align/angularCap/snap timing (teardrop budget deleted).
144 quads/stream near, far single-ribbon, cull 48, max 12
flyers. 1203 tests PASS, compile to /tmp only.
No jar/capture/version/push; recapture cruise+hover same
angles before calling it fixed.

ARCHEART dev21 QA loop3 beams (2026-12-27, same version/
protocol, no HUD): FP proof = Twin both palms giant white
orbs, Repulsor FP huge white bubbles. Cause: fixed-width
ribbons at palm ~1.0 from eye (flared sheath half 0.286 +
white core 0.126, crossed additive, bury 0.15 toward eye)
+ Repulsor glow-dust palm/impact bursts. Fix client-side
BeamRenderer near-camera guard GATED on origin distance
(nearGate full <=1.8 own FP, off >=3.0 TP front/back -
TP huge blue beam/spiral unchanged): per-row angular
width caps (sheath 0.022+0.058d, core 0.010+0.026d),
alpha core ~0.31/sheath ~0.51 at palm recovering by
~3.3 blocks, helix radius/strand caps, FP bury 0.02,
18 rows s^1.35. Motes: JetParticleMath.moteAngularCap
(0.012+0.038d) via client-local OmniParticleOptions
.moteCap for beam/spiral + Fx.smallMotes signature
(charge/release/impact); spiral mote plan 0.092 quad
full charge; Repulsor bursts -> Fx.smallMotes. 1208
tests PASS, compile/TestOmni to /tmp only. No jar/
capture/version/push; recapture FP twin release +
repulsor sky + TP side before calling it fixed.

ARCHEART dev26 flight-transition smoothing (2026-12-27):
frame-strip root causes were single-threshold hover/fast
clip restart chatter, no BRAKE body state, takeoff clip
blocking afterburner arrow then snapping, boolean
ownsJoints ownership flip under half-faded clips,
state-gated additive clip layer, under-damped root
springs + double hover sway, Gecko fly armorBody bob,
and landing edge depending on flight-end/touchdown tick
order. Fix: SuitAnimState hysteresis enter 0.38 / exit
0.24 + 8t dwell, BRAKE state/clip (suit_brake), brake
wins, afterburner interrupts takeoff, fades hover/fast
10t brake/idle 8t landing/slam/takeoff 6t;
SuitBodyAnimations clipWeight crossfade (procedural
joints blend by 1-clipWeight, no flip), robust landing
edge; SuitPoseClient slower velocity/cruise/brake/burn
weights, near-critical pitch/roll springs, half sway,
continuous clip layer; gentler takeoff/landing entry
poses; Gecko fly torso bob removed, locomotion
transition 10t. Pure classifier tests pass standalone;
full compile/capture pending dev26 mastery integration.
No push/release.

ARCHEART dev30 flight ONE pose owner (2026-12-27, protocol
unchanged): playerAnimator flight clips (hover/fast/brake/
takeoff) NEVER play - SuitAnimState.classify returns IDLE
while flying; ground suitup/landing/slam clips stay.
Root cause owner video (upright + arms down, AFTERBURNER
HUD, scattered cyan jets): fast-flight clip posed joints
upright (torso 2deg) and applyPose skipped procedural
joints at clipW~1, so the procedural PoseStack root pitch
was the ONLY thing making the arrow; any root-transform
leak (pushed flag never cleared / nested render Post
popping the outer transform) left upright body while
SuitFlames/JetStream anchors + HUD read the flat pose.
Fixes: pushed self-heal in applyWholeBodyTransform,
ClientSetup suitRenderDepth LIFO + 100ms leak reset,
update() clock high-water (partial-0 callers), dt cap
0.10. Concept-matched constants in SuitPoseMath (tune
there): hover root -2deg arms out 38deg legs parallel
down; cruise root 52deg (was 73 near-flat) arms swept
30deg legs together sole jets only; afterburner root
90deg flat (was 88 x0.92 weight) arms back 31deg dense
sole+palm jets axis 0.92 opposite travel; brake 12deg
palms forward. Jet anchors = procedural angles verbatim
(no clip blend). VisorHud dust pill left of ult label.
Deps: GeckoLib 4.8.6 geo plates/faceplate + playerAnimator
1.0.2-rc1+1.20 ground clips only, both client+server, not
bundled; whole-body pitch is procedural root transform
(no clip lib rotates player+suit+held item rigidly).
See docs/ANIMATION_COMPAT.md dev30. No push/release.

ARCHEART dev32 ultimate-outline rule (2026-12-27, owner):
yellow/gold ability outline is ULTIMATE ONLY (slot 5),
universal across all 4 suits and all 9 powers. Never use
it as a selected/important marker on slots 1-4. Shared
pure helper client/AbilityOutline (border/selection
frame/name colours) is the one rule for VisorHud, generic
ClientSetup HUD and OmniScreen K rows; selected slots
1-4 use cyan (visor) / power accent (generic/K), ult is
permanently gold selected or not. TestOmni pins all
slots x selected/unselected. No push/release.

ARCHEART dev32 MODEL25 ult (2026-12-27, owner): Twin
Thunder Stream replaces Tempest Overcharge storm field
(deleted). Both palms pour continuous jagged thunder
arcs to exact crosshair, 110t channel (ThunderStream
manager, tick+cleanup in ModEvents death/logout/
dimension, validates worn MODEL25/Battle/dead-suit
every tick), visuals every 2t, pierce damage 1.8 every
4t (28 pulses), gated UltDestruction carving every 8t,
pose BEAM_BRACE held full channel. Distinct from
TEMPEST power (no sky strikes/chain/field). Exclusive
id twin_thunder_stream, icon regenerated. No push.

ARCHEART dev33 suit GUI speed + low power (2026-12-27,
owner): VisorHud condition panel SPEED row only while
suit-flying (dev34 km/h: SuitDesign.flightSpeedKmh
= |vel|*72, owner rejected m/s display;
smoothed display, amber afterburner). Low Power
indicator ONLY at <=10 dust left (SuitDesign
LOW_POWER_DUST/isLowPower; warning pill + bar amber/
pulse + dust count share it, red <=2 dust); never show
it earlier. Dead-suit hint unchanged. No push.

ARCHEART dev39 MODEL22 skin-leak fix (2026-12-28, owner:
player skin came out of the wearable armor): full suit
underlayer = 5 inflated exact-texture boxes (torso/arms/
legs) under the raised plates plus dark seal boxes
plugging transparent texture pixels (helmet seal front
transparent, faceplate seal rides faceplate bone),
validator pins coverage
of vanilla body extents + exactly 5 underlayer boxes.
Player base body still renders (never invisible);
hat/jacket/sleeve/pants overlays hidden while wearable
suit active (SuitClientState.wearableSuitActive, applied
in ClientSetup/CastLayer/SuitLayer flight head redraw);
first-person vanilla arm cancelled once gauntlet locks.
Faceplate open = real face. MODEL22 only, MODEL23-25
untouched, approval before roll-out. No push.
