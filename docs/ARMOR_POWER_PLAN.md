# Omni — Armor Power Plan (Iron Man-like)

> **dev26 supersedes mastery references below:** mastery system removed — all abilities/passives/ult unlocked at full scaling when a power is gained; no mastery XP/gates/command/config. Historical numbers kept for reference.


> **Dev15 supersedes the suit registry below:** old suits
> deleted, zero inheritance. All 21 catalog skins are suit
> models MODEL 01–MODEL 21 (ids skin01–skin21), all
> CLASSIC scale 1.00 geo 37.6u, uniform classic anchors,
> stats by material only, NO per-design passive. Legacy
> saved design ids migrate to the corresponding skin
> model on load (save compat only). Sections below that
> describe 18 designs / classes / design passives are
> historical; names were scrubbed to the mapped MODEL.


> **Dev14 naming:** suit display names are **MODEL 01–MODEL 21** only (neutral class + material subtitles, no thematic names or epithets anywhere display). Internal ids/enum constants are unchanged for saves and are not display names.

Status: **PLANNED, not built.** Design agreed in chat 2026-12-25.
Power name not final yet (ARCBOUND was only a suggestion).
Original design inspired by powered-armor fantasy; no Marvel names,
models, or assets. Must stay Modrinth/CurseForge safe.

## Core idea (user's design)

- Armor-power users get a **Workshop** button inside the K stats menu.
- Workshop screen: crafting area on the left, **human figure preview on
  the right** showing the suit live as it is built.
- Player puts a **normal Minecraft armor piece** (helmet / chestplate /
  leggings / boots) in the centre slot and surrounds it with items.
- **Item = feature.** Every extra item in the grid adds its feature to
  that armor piece. The preview lists the features before crafting.
- Base armor material decides **look, colour style, and base stats**.
  Surrounding items decide **features**. Same diamond chestplate +
  different items = completely different suit piece.
- Players build their own suits cheaply. Mastery is the real gate,
  not rare materials. No boss-hunt ingredients required.
- NOT a passive: no "whatever armor you craft becomes a suit for
  others" system (rejected by user 2026-12-25). Suits are personal.

## Workshop flow — blueprints first (user design, 2026-12-25)

1. **Blueprint gallery:** Workshop opens with prebuilt suit blueprint
   previews. **Every material type gets 3 custom suit designs**
   (leather, chainmail, iron, gold, diamond, netherite x 3 designs
   = 18 blueprints). Example Iron: Classic balanced, Heavy bulky,
   Slim fast. Design = look + small stat tradeoff; slot counts stay
   the same. Locked blueprints show mastery/material needed, greyed.
   Player must have all required items in inventory to build.
2. **Click a blueprint** -> suit preview appears in the **middle**
   of the menu, full body, rotatable. Empty feature boxes float
   around the body with pointer lines to the part they belong to.
3. **Click a body part** (head / chest / left hand / right hand /
   left leg / right leg) -> the **left structured list** opens that
   part's item = feature options only. Each row: item icon, feature
   name, one-line effect, owned count (green = have it, red = missing).
   Search box + "only items I own" toggle at top of list.
4. **Click a feature in the list** -> it fills the selected empty
   box on the preview. The suit part visually changes (missile pod
   appears, visor glows, thruster lights). Click a filled box to
   remove/swap. Combo pairs glow gold when both are placed.
5. **Summary strip (bottom of centre preview):** selected features,
   total material cost (base armor pieces + feature items, missing
   in red), suit stats bars (Armor / Speed / Flight / Firepower),
   conflicts in red plain words. Name + trim colour here too,
   preview updates live.
6. **BUILD button:** enabled only when player has base pieces + all
   feature items **in inventory**. Click -> welding/sparks animation
   in menu, parts assemble on the figure one by one, core lights
   last, visor flash. Items consumed server-side.
7. **Built suits stack on the RIGHT side** of the Workshop menu.
   Every built suit adds a preview card to the right column; cards
   stack and the column **scrolls** as more suits are built.
   Click a built suit card -> its preview shows in the middle.
8. **LOCK IN button** at the bottom of a built suit's preview.
   Only ONE suit can be locked in at a time. The locked-in suit is
   the suit that wears you when you enter Battle mode (B).
   Locking a different suit replaces the previous lock.
9. **Armor stand display:** player can place a built suit onto an
   armor stand in the world (suit stands there as display/flex).
   If that suit is the locked-in suit and player enters Battle
   mode, the suit **breaks/destroys the armor stand, flies to the
   player, and attaches piece by piece** like Iron Man.
   Open decision: stand drops as item (recommended, no loss) vs
   destroyed completely (user wording). If locked suit is not on a
   stand, it flies in from storage/sky the same way.
10. Edit/dismantle from built suit preview: Edit reopens blueprint
    with features filled (swap refunds old, costs new), Dismantle
    refunds feature items, base armor back damaged. Locked-in suit
    cannot be dismantled until another suit is locked or unlocked.

## Battle mode, faceplate, HUD, suit destruction (user design)

- **Battle mode (B):** locked-in suit flies to player and attaches
  (from armor stand if placed there, destroying/breaking the stand;
  otherwise from storage). Faceplate closed by default.
- **Faceplate:** sneak + jump toggles faceplate open/close.
  Open = face visible, visor HUD off, can eat/drink, slightly less
  head protection. Closed = full protection + HUD on.
- **Iron Man GUI:** with faceplate closed in Battle mode, player
  gets a visor HUD overlay: suit power bar, feature icons/cooldowns,
  target markers from scanner features, suit damage warnings,
  compass strip. Clean, small, no clutter numbers; HUD scale config
  respected; actual key bindings shown.
- **Normal mode (B again):** suit folds up and disappears
  (pieces fold into chest core, core flies off / fades), features
  off. Not dropped as items, not in inventory.
- **Suit destruction:** if player HP reaches 0 while suited, the
  suit is destroyed instead of the player dying: suit explodes off
  in pieces, player ejected with **half of normal Minecraft health**
  (10 HP / 5 hearts), forced to Normal mode. ONLY that built suit
  is removed from built suits; other built suits stay. Locked-in
  slot becomes empty until player locks another suit in Workshop
  (no instant mid-fight suit swap = no immortality chain).
  Totem feature, if installed, triggers before suit destruction.

## Feature limit (slots on the preview, user counts)

Empty boxes around the preview body limit features, forcing choices:

| Body part | Feature slots |
|---|---|
| Helmet | 2 |
| Chestplate | 3 |
| Left hand | 1 |
| Right hand | 1 |
| Left leg (incl. boot) | 2 |
| Right leg (incl. boot) | 2 |
| **Full suit** | **11 max** |

Hands are separate: left hand can hold Pulse, right hand Missiles.
Legs are separate: one leg hover, other leg speed, etc.

**Chestplate slot 3 is the POWER SOURCE slot (user rule).** It only
accepts a power source, and the power source is **Redstone** —
powerful and efficient. No redstone in slot 3 = suit cannot build /
cannot activate. Suit runs on a **Power bar** from this core, separate
from player stamina: basic attacks (Pulse etc.) must NOT eat too much
stamina, they drain small Power instead. Heavy features (missiles,
beam, shield, flight) drain more Power. Power recharges over time,
faster when not fighting; redstone is not consumed per attack.
Open decision: power tiers (Redstone Dust = small core, Redstone
Block = big core, other sources later) vs redstone dust only.

- One item per slot. Same item twice = stronger version of that
  feature (level II), using 2 slots. Max level II per feature.
- Conflicting features cannot combine (listed per feature below);
  Workshop shows a red X and explains why in plain words.
- Features only work while the full piece is worn and suit is active
  (Battle mode). Normal mode: suit hidden, features off, weak basic
  pulse only (same pattern as THE WARDEN).

## Material = look + base stats

| Base armor | Suit style | Base stats |
|---|---|---|
| Leather | Brown patched scout suit | Light, fast, weak armor |
| Chainmail | Grey mesh suit | Balanced, cheap |
| Iron | Silver suit, red accents optional | Balanced all-round |
| Gold | Gold suit | Fast flight/move, weak armor |
| Diamond | Cyan heavy suit | Tank armor, slow |
| Netherite | Black elite suit | Best armor, fireproof |

Trim/accent items (do not use a feature slot, 1 trim slot per piece):
Amethyst Shard = purple glow, Emerald = green glow, Copper Ingot =
orange accents, Redstone = red circuit lines, Lapis = blue glow,
Glow Ink Sac = glowing lines, Echo Shard = dark teal glow.
Dyes recolour accent parts. Preview figure updates live.

Full set same material = set bonus:
Leather +speed, Chainmail +energy regen, Iron +balanced stats,
Gold +flight speed, Diamond knockback immunity, Netherite fire/lava
immunity. Mixed materials = no bonus, own style.

## Item = feature master table

Part key: H helmet, C chestplate, L leggings, B boots, A any part.
Trigger key: Passive always-on, Cast = becomes/uses a move slot,
Gesture = sneak/double-sneak/hold input, Auto = triggers itself.

### Flight and movement
| Item | Feature | Parts | Trigger | Notes |
|---|---|---|---|---|
| Feather | Glide + slow fall | L/B | Passive | Cheap starter flight |
| Phantom Membrane | Silent hover flight | C/L | Hold jump / sneak descend | Energy drain; stealth suit core |
| Elytra (as ingredient) | Fast jet flight | C | Double-tap jump boost | Optional luxury, never required |
| Firework Rocket | Boost burst | L/B | Gesture: sneak in air | Consumes nothing, cooldown |
| Ender Pearl | Blink dash | L/B | Cast / double-sneak | Short range, cooldown, no pearl consumed |
| Chorus Fruit | Random safe teleport escape | H/C | Auto at low HP | Once per cooldown |
| Slime Ball | Bounce landing, no fall damage | B | Passive | Bounce height by fall |
| Honeycomb | Wall climb / stick | L/B | Hold against wall | Slow climb |
| Cobweb | Grapple web shot | C (arms) | Cast | Pull to block, like HEARTWOOD vine but tech |
| Sugar | Speed run | L | Passive | +move speed, FOV kick small |
| Rabbit's Foot | High jump + air control | B | Passive | |
| Ice / Blue Ice | Ice trail + freeze shots | B/C | Passive/Cast | Water freezes underfoot while flying low |
| Soul Sand / Soul Soil | Soul speed on soul blocks, dark trail | B | Passive | |
| Magma Block | Lava walk (temporary crust) | B | Passive | Crust melts back, restore blocks |

### Weapons (arms = chestplate piece, since arms attach to chest)
| Item | Feature | Parts | Trigger | Notes |
|---|---|---|---|---|
| Redstone | Pulse blast (basic hand beam) | C | Cast slot 1 | No cooldown, stamina cost; core weapon |
| Fire Charge | Micro missiles (lock-on) | C | Cast | Shoulder pods visual, homing, cooldown |
| TNT | Ground slam explosion | B/C | Cast in air, land | Logical crater, mobGriefing respected |
| Arrow | Rapid bolt shots | C | Cast | Fast weak projectiles |
| Spectral Arrow | Piercing glow bolts | C | Cast | Marks target glowing |
| Trident (ingredient) | Energy spear throw + return | C | Cast | Single-instance invariant, anti-dupe rules |
| Blaze Powder / Blaze Rod | Heat beam (continuous) | C | Hold cast | Melts ice, ignites, heavy stamina |
| Snowball / Powder Snow | Freeze shots | C | Cast | Slows + freezes, WINTERFALL-lite |
| Lightning Rod | Call lightning strike | C | Cast | Only outdoors, cooldown |
| Amethyst Shard | Sonic pulse knockback | C | Cast | Ring knockback, low damage |
| Echo Shard | Sonic boom beam | C | Cast | Narrow beam, WARDEN-like but tech |
| Prismarine Shard | Water jet cutter | C | Cast | Stronger in water/rain |
| Nether Star | Orbital strike unlock | C | Ult slot | Luxury only; ult also unlocks by mastery without it |
| Dispenser | Auto turret mode | C | Gesture toggle | Shoots hostiles nearby, energy drain, capped rate |
| Crossbow (ingredient) | Wrist crossbow | C | Cast | Uses no arrows, cooldown |

### Defence
| Item | Feature | Parts | Trigger | Notes |
|---|---|---|---|---|
| Shield | Energy shield bubble | C | Hold sneak | Blocks projectiles, drains energy |
| Iron Ingot (extra) | Reinforced plating | A | Passive | +armor for that piece |
| Obsidian | Blast resistance | C/L | Passive | Explosion damage reduced |
| Turtle Shell | Water shield + breath | H | Passive | Underwater defence |
| Totem of Undying | Emergency auto-repair / death save | C | Auto | Consumes feature until repaired at Workshop; long cooldown |
| Golden Apple | Emergency heal burst | C | Auto at low HP | Cooldown, not consumed item after craft |
| Milk Bucket | Cleanse debuffs | H/C | Gesture | Removes poison/wither/slow, cooldown |
| Honey Bottle | Poison immunity | H | Passive | |
| Leather (extra) | Soft landing + thorns cushion | B/L | Passive | Fall damage reduced |
| Cactus | Thorns plating | C/L | Passive | Attackers take small damage |
| Pufferfish | Poison thorns | C | Passive | Attackers poisoned briefly |

### Vision and senses (helmet mainly)
| Item | Feature | Parts | Trigger | Notes |
|---|---|---|---|---|
| Glowstone / Sea Lantern | Night vision visor | H | Passive toggle | Clean HUD tint |
| Spyglass | Zoom + target scan | H | Hold sneak / gesture | Shows mob HP/type |
| Compass | Waypoint HUD (spawn/death point) | H | Passive | Small HUD marker |
| Clock | Time + weather HUD | H | Passive | Tiny HUD readout |
| Recovery Compass | Death location marker | H | Passive | |
| Sculk Sensor | Vibration sense | H | Sneak tap | Moving entities through walls, still = hidden |
| Amethyst Cluster | Ore ping (short range) | H | Gesture, cooldown | Highlights nearby ores briefly, capped radius, server-safe |
| Glow Ink Sac | Entity outline in darkness | H | Passive | Short range only |
| Carrot / Golden Carrot | Clear vision in water/dark | H | Passive | |
| Map | Minimap-style HUD chunk | H | Passive | Simple, low cost, no full minimap mod clone |

### Utility and world interaction
| Item | Feature | Parts | Trigger | Notes |
|---|---|---|---|---|
| Crafting Table | Portable crafting | C | Gesture open | Workshop-lite anywhere |
| Furnace / Blast Furnace | Suit smelting (energy fuel) | C | Gesture open | Smelts using stamina/energy |
| Anvil | Field repair | C | Gesture | Repair suit/tools with iron |
| Ender Chest | Remote storage access | C | Gesture open | Own ender chest only |
| Shulker Shell | Extra suit storage slots | C/L | Passive | Small extra inventory |
| Hopper | Item magnet | L/B | Passive | Pulls drops, capped radius/rate |
| Magnet-like: Lodestone | Stronger item magnet + compass lock | C | Passive | |
| Torch / Lantern | Suit light | H/C | Passive toggle | Dynamic light via client render, no block spam |
| Bucket / Water Bucket | Water jet / douse fire | C | Cast | Pushes mobs, puts out fire |
| Lava Bucket | Lava jet | C | Cast | Dangerous, cooldown, no griefing pools |
| Bone Meal | Growth pulse | C | Cast | Grows crops/plants in radius |
| Shears | Auto-harvest aura | L | Passive toggle | Harvests mature crops while walking |
| Fishing Rod | Grapple hook | C | Cast | Pull items/mobs |
| Lead | Tow / carry mob | C | Cast | One mob, weight limits |
| Name Tag | Target marking for team | H | Cast | Marked mob visible to wearer |
| Bell | Alarm pulse | C | Cast | Reveals + slows hostiles in radius, sound |
| Note Block | Suit sound effects / horn | H/C | Gesture | Fun, harmless |
| Jukebox | Music player suit | C | Gesture | Plays disc inserted in Workshop, client audio |

### Survival and environment
| Item | Feature | Parts | Trigger | Notes |
|---|---|---|---|---|
| Heart of the Sea | Underwater breathing + swim jets | H/C | Passive | Full ocean suit |
| Prismarine Crystals | Swim speed | L/B | Passive | |
| Magma Cream | Fire/lava resistance | C/L | Passive | Not full immunity unless netherite set |
| Blaze Powder (helmet) | Heat vision through smoke/fire | H | Passive | |
| Snow / Snow Block | Cold immunity, no freeze | A | Passive | Powder snow safe |
| Wool | Silent steps + fall cushion | B | Passive | Mobs hear less |
| Moss Block | Slow regen in nature | C | Passive | Silent, no particle swarm |
| Glow Berries | Hunger slow drain | H/C | Passive | Suit feeds you slowly |
| Cake | Emergency food reserve | C | Gesture | Restores hunger, cooldown |
| Potion (any, ingredient) | Built-in potion injector | C | Gesture | Effect of that potion, cooldown, refilled cheap |
| Suspicious Stew | Random buff injector | C | Gesture | Fun gamble, cooldown |
| Dragon Breath | Acid spray | C | Cast | Lingering cloud, capped particles |
| Wither Rose | Wither aura | C | Toggle | Damages nearby hostiles, drains energy |
| Soul Lantern | Undead repel | C | Passive | Undead avoid wearer, short radius |
| End Crystal (luxury) | Levitation field | C/L | Toggle | Slow rise, heavy drain; never required |

### Stealth
| Item | Feature | Parts | Trigger | Notes |
|---|---|---|---|---|
| Phantom Membrane (helmet) | Silent + mob detection reduced | H | Passive | Pairs with hover |
| Ink Sac | Smoke bomb escape | C/B | Gesture | Blind cloud + speed burst |
| Glass | Camouflage (semi-invisible) | A | Toggle | Breaks on attack, energy drain |
| Sculk | Silent movement, no vibration | B/L | Passive | Warden-safe steps |
| Black Dye / Wither Rose trim | Dark stealth look | Trim | Passive | Cosmetic + tiny detection cut |

### Support and team
| Item | Feature | Parts | Trigger | Notes |
|---|---|---|---|---|
| Golden Apple (chest, support mode) | Heal pulse to nearby allies/pets | C | Cast | No ally system: heals tamed pets + self; players only if same suit team later approved |
| Beacon (luxury) | Buff aura | C | Toggle | Speed/regen aura, heavy drain; never required |
| Conduit (luxury) | Water aura | C | Toggle | Breathing for nearby in water |
| Campfire | Warmth aura, cook food | C | Toggle | Melts ice, cooks raw food slowly |
| Dispenser (support) | Supply drop | C | Cast | Drops food/arrows for team, cooldown, costs energy |

## Combos (two items together unlock special feature)

- Fire Charge + Redstone = Homing missile swarm (instead of single)
- Feather + Firework Rocket = Afterburner flight (fast + boost)
- Ender Pearl + Chorus Fruit = Phase escape (teleport + invis 2s)
- Glowstone + Spyglass = Full visor (night vision + zoom + scan)
- Shield + Obsidian = MODEL17 shield (blocks explosions)
- Blaze Rod + Magma Cream = Inferno beam (stronger heat beam)
- Ice + Snowball = Deep freeze shots (freeze solid briefly)
- Sculk Sensor + Wool = MODEL09 suit (silent + vibration sense)
- Heart of the Sea + Prismarine = Abyss suit (full ocean master)
- TNT + Slime Ball = Bounce bomb slam (slam + launch self up)
- Totem + Golden Apple = Second wind (death save + heal burst)
- Redstone + Copper = Overclock (all cooldowns shorter, energy drain up)

Combos use both slots. Workshop preview shows combo name when both
items are placed, so players discover them by experimenting.
Recipe book tab in Workshop lists discovered combos only.

## Controls mapping

- Existing Omni controls stay: R cast, Z/X/V select, K menu, H heal,
  B Battle/Normal. No new keybinds if avoidable.
- Weapon features become selectable moves in the normal 5-slot HUD.
  Slot 1 = first weapon feature crafted (default Pulse if Redstone).
  Ult slot = strongest weapon feature / Orbital Strike at M85.
- Passive features always on in Battle mode.
- Gesture features: double-sneak = suit utility toggle (shield /
  camo / turret cycle), sneak-hold = hover descend / shield,
  sneak in air = boost / slam context. Must test against normal
  sneaking so it never fires by accident.
- Workshop button inside K menu, only visible for armor power.
  Other powers see no Workshop button.

## Awakening and progression

- Awakening cause: nearly die to explosion while wearing any metal
  armor (iron/gold/diamond/netherite piece equipped). Plain explosion
  without metal armor stays TITANFIST. Silent failure as always.
- On awakening: starter MODEL10 suit granted (leather, empty slots;
  Glide only). Workshop unlocked. Player repairs/upgrades from there.
- Built suits: no small slot cap — built suits stack in the right
  Workshop column and scroll (user design). Only ONE locked in.
  Mastery gates blueprints/combos instead: M35 combo recipes visible,
  M85 ult feature. Higher material blueprints may gate by mastery.
- Moves still unlock M0/15/35/60/85 like every power; weapon
  features fill those slots in craft order, player can reorder in
  Workshop.

## Economy and repair

- Crafting a suit piece consumes centre armor + feature items.
  Dismantle in Workshop refunds feature items, centre armor returns
  damaged. No dupe: server-authoritative, one suit piece item with
  feature list in NBT, single-instance rules for thrown features.
- Repair: 2 iron (or piece material) at Workshop. Totem feature
  recharges only by repair. Suit Power (redstone core, chest slot 3)
  is separate from stamina; basic attacks drain little Power, not
  heavy stamina. Power recharges free over time.
- Enchantments on centre armor carry over to suit piece and back on
  dismantle. Suit piece cannot be enchanted directly (features are
  the enchantments), preventing stacking exploits.

## Balance and server safety

- PvP: suit weapon damage scaled by existing PvP ability scale 0.60.
  Flight in PvP drains energy faster; hover has max altitude soft cap
  in config. No permanent free creative flight for whole server:
  only armor-power player, energy-limited.
- Ore ping, scanner, magnet, turret, auras: capped radius, throttled
  scans, server-authoritative, config toggles for owners.
- Block-changing features (ice trail, magma crust, slam crater)
  restore temporary blocks, respect mobGriefing, never break crafted
  bases except ult logical destruction rules.
- Particles: client-simulated, capped, no impact flash, no swarms.
  Suit assembly animation: pieces fly in, helmet last, visor lights.
- Admin panel: armor power gets Enable/Disable toggle like others.
  Commands: /omni power set <player> <armor-name> once name final.

## Implementation shape (for later build)

- One registration point: `SuitFeature` registry, one small class per
  feature + one registration line, item -> feature map data-driven.
- Suit piece = one item type per armor slot, NBT: base material,
  trim, dye colour, feature ids + levels, creator name, suit slot id.
- Client: Workshop screen (feature list left, blueprint/suit preview
  centre with slot boxes, built suits stack scroll right, LOCK IN
  bottom of preview), suit renderer (3 designs x 6 materials, trim
  glow, core light), assembly/folding animation, faceplate + visor
  HUD. Dependency decision (user approved 2026-12-25: "if we need
  dependency just use them"): use GeckoLib 4.x for Forge 1.20.1 for
  suit geo models, keyframe animation, easing and glowmasks. It
  becomes a required dependency on client + server once the armor
  power ships; README, mods.toml and Modrinth/CurseForge listings
  must declare it. No OptiFine. Build ONE MODEL12 suit in-game
  first (MODEL03) and get user quality approval from real
  screenshots/video before making the other 17. Concept art is a
  target silhouette/colour reference, not pixel-exact in-game proof.
- Server: build/edit/dismantle validation, inventory item checks,
  feature tick logic throttled, Power costs, suit destruction,
  armor-stand suit entity, sync suit state compactly.
- Phase 1 build (quality first): Workshop UI + blueprints (3 designs
  for iron + diamond first, rest after), 12 core features (Pulse,
  Hover, Glide, Missiles, Shield, Night Vision, Scanner, Blink,
  No Fall, Magnet, Suit Light, Heat Beam), redstone power core,
  lock-in, armor stand fly-in, faceplate + visor HUD, suit
  destruction, proof video.
- Phase 2: all 18 blueprints, rest of table, combos, set bonuses.
- Test like user plays: third person assembly/flight, craft/dismantle
  dupe checks, death/logout with suit, feature conflicts, PvP scale,
  headless screenshots of Workshop at GUI scale 2 and 3, proof video
  playing with suit features, then auto push + release per standing
  instruction, Modrinth version upload after.

## Open decisions (user to choose before build)

1. Power name (ARCBOUND / STEELHEART / WARFORGE / EXOFRAME / own).
2. Phase 1 only, or full table in one big build (quality risk).
3. Ult: Orbital Strike fixed, or strongest crafted weapon becomes ult.
4. Armor stand when suit flies off: drops as item (recommended)
   or destroyed completely.
5. Power source tiers: redstone dust only, or dust = small core /
   redstone block = big core.

## Suit design passives (user asked 2026-12-25: passive for each)

One passive per design (18), active only while that suit is worn in
Battle mode. Balanced, server-cheap (event/throttled tick, no aura
entity spam), no ally/party effects.

| Suit | Passive | Effect |
|---|---|---|
| MODEL10 | MODEL10 passive | Repair cost halved; armored mobs you kill have a capped chance to drop metal nuggets |
| MODEL19 | MODEL19 passive | Faster on natural blocks, fall damage halved |
| MODEL09 | MODEL09 passive | No footstep sound; mob detection range reduced, stronger in low light |
| MODEL12 | MODEL12 passive | +15% Power regen; suit actions grant bonus mastery XP |
| MODEL13 | MODEL13 passive | Speed builds while sprinting/flying in a straight line; grapple cooldown reduced |
| MODEL02 | MODEL02 passive | Slow auto-repair using Power; small item magnet |
| MODEL03 | MODEL03 passive | Repeated damage of same type builds capped resistance, decays |
| MODEL20 | MODEL20 passive | Knockback immune, explosion resistance, slower movement |
| MODEL05 | MODEL05 passive | Melee hits can poison; bonus damage from behind |
| MODEL07 | MODEL07 passive | Daytime Power regen doubled; suit emits light |
| MODEL18 | MODEL18 passive | Flight Power cost -30%, no fall damage, faster at altitude |
| MODEL08 | MODEL08 passive | Shield features stronger; blocking reflects small damage; knockback resist |
| MODEL06 | MODEL06 passive | Projectile damage reduced; auto-flare destroys one incoming projectile on cooldown |
| MODEL11 | MODEL11 passive | +50% Power capacity; beam/pulse damage up, regen slower |
| MODEL04 | MODEL04 passive | Undead near you are weakened; slow heal in daylight |
| MODEL01 | MODEL01 passive | Dodge chance; brief invisibility after taking a hit, long cooldown |
| MODEL15 | MODEL15 passive | All Power costs -15%; scanner range up; slow Power regen in combat |
| MODEL17 | MODEL17 passive | Very high armor, knockback + explosion resist, step up 1.5 blocks, much slower |

Build start approved by user 2026-12-25 ("start with building all
from there"): all 18 suit designs + passives, GeckoLib required.
Concept art is silhouette/colour target, not pixel-exact proof.

## Ability slots (user decision 2026-12-25)

ALL 5 SLOTS FULLY CUSTOM from installed features. No fixed Pulse,
no Jet Dash (user: "change desh" then chose fully custom).
- Player assigns installed ACTIVE features to slots 1-4 in Workshop.
- Slot 5 = ult slot: only ult-capable features (Orbital Strike,
  Core Beam, Siege Slam, Phase Storm...); none installed = default
  Overdrive. Ult features cannot go in slots 1-4.
- Passive features never take a slot; always on in Battle.
- Flight/hover is a feature (leg/thruster items), not free: no
  flight feature installed = no flight. Pulse is a hand feature
  (redstone), not fixed.
- Empty slot: cast does nothing, no Power cost, HUD shows empty.
- Cooldown + Power cost belong to the feature, travel with it to
  whichever slot. Slot-1-no-cooldown rule of other powers does NOT
  apply here (would let heavy weapons spam); Power cost balances.
- All slots open from start; building the suit is progression.
  Mastery strengthens features + unlocks ult feature blueprints.
- Controls unchanged: R cast, Z/X/V select, B battle, sneak+jump
  faceplate. HUD shows player's assigned feature icons/names.

## Universal suit passive: flight + sounds (user, 2026-12-25)

Supersedes "flight is a feature, not free": EVERY suit flies.
- Double jump (jump, then jump again in air) starts flight.
  Double jump again / land to stop. Sneak descends, jump ascends.
- Jet fire from BOOTS only on ALL suits (dev4: back/trap
  jets removed, owner playtest - illogical; supersedes the
  original boots + trap-muscle/upper-back spec). Boot
  nozzle flaps open + flame scale with thrust.
- Flight pose must look like a human actually flying, NOT creative
  fly: body pitches forward with speed (near-horizontal at full
  speed, upright hover), arms slightly back/down with palm
  stabilizers, legs together slight bend, banking roll on turns,
  head looks toward travel.
- Hover float: no static height, micro bob up/down (small sine,
  ~0.05-0.1 block) plus slight sway; thruster flames pulse with it.
- Sounds, low volume: hydraulic/servo sounds while moving
  (flight start/stop, faceplate, landing), Iron Man type heavy
  metallic walking footsteps with soft servo whir per step, jet
  loop while flying. Distance-culled, volume capped, no spam.
- Server-authoritative flight state, Power drain while flying
  (hover cheap, full speed more), no fall damage while suit
  flight active, clean exit on suit destruction/logout/death.
- Leg/thruster features now UPGRADE flight (speed, control, cost,
  afterburner) instead of unlocking it.

## Ability animation quality bar (user, 2026-12-25)

Every suit ability/feature gets smooth polished animation:
anticipation -> action -> follow-through -> recover, eased
(no linear/robotic motion), hit/effect lands at full extension,
suit parts move with it (pods open before missiles, palm glow
before pulse, thruster flare before flight burst, shield arm
raises before bubble). No jitter/stutter, no backwards-bending
arms, checked in third person front/side/back. Shared animation
clips per feature category (palm blast, shoulder launch, beam
brace, shield raise, grapple throw, slam, scan, injector) with
per-feature timing/colour so 70 features stay consistent quality
without 70 one-off animations. Animation never delays gameplay
feel: cast response instant, visual catches up.

## Power bar, redstone fuel, physical buffs, dead suit (user 2026-12-25)

- HUD: vertical "POWER" bar on the right side with the stamina bar,
  redstone icon + dust count, smooth drain, amber under 25%, red
  pulsing under 10% with soft warning beep + thruster sputter.
- Fuel: chestplate slot 3 holds a redstone dust stack (load up to
  64 in Workshop; redstone block loads as 9). Dust count DECREASES
  slowly as suit Power is used: 1 dust = 100 Power. Battle idle
  tiny drain, flight/abilities real drain (pulse ~2, missile ~8,
  ult ~40, hover ~1/s, fast flight ~2.5/s, tuned in balance pass).
  Normal mode = zero drain. Remaining dust saved per built suit,
  returned on dismantle. No auto-pull from inventory in Battle.
- Physical buffs in suit (Battle): strength, speed, jump, step
  height, knockback resist, mining speed scaled by material
  (leather small -> netherite large) and design (heavy = stronger
  + slower, slim = faster + weaker). Capped, PvP-scaled, does not
  stack with itself; potions still work normally.
- EMPTY POWER = dead suit: abilities/flight stop, suit locks and
  player cannot move (heavy dead armor, sagging pose, power-down
  hydraulic sound). If flying when it empties: emergency slow
  descent, no fall death from empty power, then locked on ground.
  Faceplate can still open. Only exit = B to Normal mode, suit
  folds away, player free. Reload dust in Workshop, lock in, go
  again. Warning stages exist so empty never surprises: bar colour,
  beep, sputter, HUD "LOW POWER" then "POWER EMPTY - B: EXIT".
- Logic fills (user authorised filling gaps in their direction):
  suit destruction keeps remaining dust lost with suit; death in
  suit handled by existing suit-destroyed rule; logout/login keeps
  dust + lock state; other players see thruster sputter/dead pose.

## Sharing suits + thunder charging (user, 2026-12-25)

- Built suits are physical: can be dropped/given/traded, placed on
  armor stands, and OTHER players can use a built suit (wear it in
  Battle, flight/passive/features work, fuel drains). Building and
  editing suits in Workshop remains the armor power's job; a
  non-builder wearing someone else's suit gets features at reduced
  mastery scaling. Creator name stays on the suit.
- THUNDER CHARGING: a no-power suit can be charged by thunder
  strikes. TEMPEST Lightning Strike / Chain Lightning hitting a
  dead suit (worn, on armor stand, or suit core held in hand)
  charges instead of damaging: +300 Power per strike (3 dust
  worth) into the core charge buffer, arcs crawl over suit, visor
  flickers back on, dead locked suit revives and can move again.
  Natural lightning striking near a suit on a stand also charges
  it. Thunder Weapon Throw hit = smaller charge (+100).
  TEMPEST redstone-chunk passive slowly charges suits in chunk.
- Charge buffer separate from dust: dust is fuel loaded in slot 3,
  thunder charge is stored energy used first. Cap = slot capacity
  (64 dust worth); striking a FULL suit = overload: stun +
  knockback + spark burst, no block damage, no grief.
- Player inside a charging suit takes no damage from that strike
  (suit absorbs it) - a TEMPEST teammate can rescue a dead suit,
  an enemy TEMPEST feeding you power is their mistake.

## Power name (user chose 2026-12-25): ARCHEART
Display name ARCHEART (arc = electric core/thunder charging,
heart = redstone core in chest). Internal id: archeart.
Command: /omni power set <player> archeart. Awakening cause still
to confirm (proposal: near-death explosion while wearing metal
armor; plain explosion stays TITANFIST).

## ARCHEART awakening: Broken Armor (user chose 2026-12-25)

Unique trigger, not near-death-by-damage-type like other powers.
- Player with NO Main Power wears metal armor (chainmail/iron/
  gold/diamond/netherite). A piece BREAKS from a real hostile hit
  (mob/player/explosion; not self-grind, cactus, fall, durability
  farming) that leaves player at half health or below -> roll.
- Same pity chance curve 3% -> 50% cap, 10-min roll cooldown,
  FAILURE IS TOTAL SILENCE like all awakenings.
- Success: lethal follow-up protection + heal like other
  awakenings, title/announcement, Workshop unlocks, and the broken
  piece reforges into a starter MODEL10 suit (empty feature
  slots, 16 redstone dust loaded) so the player can fly/test
  immediately and learn building from there.
- ARCHEART never rolls from generic random pool (special like
  Warden). Admin-disabled ARCHEART blocks new awakenings only.

## Optimization + clean code bar (user, 2026-12-25)

- Server: passives/feature ticks throttled or event-driven, no
  per-tick scans of all entities, no allocations in hot loops,
  compact sync packets only on state change, flight/power maths
  cheap and capped. Large Oracle server is the target.
- Client: suit model bone/cube budget per design, detail/glow
  parts distance-culled, thruster particles capped + camera
  proximity skip, HUD renders only changed values, textures
  atlas-friendly sizes, no per-frame string building in HUD.
- Clean: one registry point per suit/feature/passive, small
  classes, original names swept everywhere (archeart, no leftover
  placeholder ids), dead custom renderers deleted after each
  GeckoLib migration proves better, comments explain WHY, docs +
  AGENTS.md updated with final architecture for user's own AI.
- Verify: compile warnings clean where practical, tests pass,
  server smoke log clean, jar contents audited (no private/test
  files, GeckoLib declared not bundled).

## Visual remake direction (user, 2026-12-25 17:56 IST)

Current checkpoint rejected visually: suits look "shy"/pouting,
jet fire too weak. Remake all 18 suits, reference-led from the
approved concept lineups plus Pinterest/internet powered-armor and
Minecraft Blockbench references (original Omni geometry/textures;
no copied third-party/Marvel models or assets).

- Confident heroic stance: head level, chest out, shoulders back
  and broad, arms away from body with bent elbows/fists ready,
  wide stable legs; no slumped shoulders, inward arms/knees,
  downward head, or mouth-like visor slit.
- Distinct body archetypes and layered plate geometry per suit,
  not one base recolored; signature concept details readable.
- Jet flames CONSTANT while hovering/flying and much bigger:
  layered animated flame cones from boots only (dev4;
  originally boots + trap/back), bright inner core,
  flicker/scale with thrust.
- Two flame variants by suit: normal orange/yellow fire and
  blue/cyan fire, assigned in suit registry and documented.
- Hold Shift while flying = afterburner: jets push faster toward
  the player's aim/look direction (including up/down), longer
  flames, higher Power drain, capped/smoothed speed. Resolve the
  old sneak-descend conflict cleanly and document controls.
- Proof: before/after, all-18 contact sheet, stance closeups,
  normal-vs-blue flame stills, shift-boost flight video segment,
  tests/server smoke/jar together after verification. No push or
  release without user approval.

## Reference approval (user, 2026-12-25 18:19 IST)

User approved all: Board A concept lineups as per-suit target,
Board B internet/Pinterest construction references, confident
A-stance, flame mapping (blue MODEL09/MODEL12/MODEL03/MODEL18/
MODEL06/MODEL11/MODEL04/MODEL01/MODEL15; normal orange MODEL10/
MODEL19/MODEL13/MODEL02/MODEL20/MODEL05/MODEL07/MODEL08/MODEL17).
Finish all in new update. Boost control follows user's original
words: hold Shift while flying = afterburner toward aim; descend
by aiming down + Shift, land by double-jump. No push/release
until user approves proof of remade package.

## Control correction (user, 2026-12-25 18:29 IST)

Misunderstanding corrected: boost button is the SPRINT/run key
(Minecraft sprint binding, Ctrl by default), NOT Shift. Hold
Sprint while flying = afterburner toward aim. Hold Sneak (Shift)
while flying = jet-controlled descend and land. Jump ascends,
double-jump toggles flight. This supersedes the pure-Shift boost
note above. HUD/help must read actual sprint/sneak bindings.

## Control correction (user, 2026-12-25 18:29 IST)
Supersedes pure-Shift boost: hold SPRINT/run key (Ctrl default)
while flying = afterburner toward aim. SNEAK (Shift) while flying
= jet-controlled descend + gentle land, flames flare/brake.
Jump ascend, double-jump toggle flight. HUD/help show actual
sprint/sneak bindings, never hardcoded Ctrl/Shift labels.

## Dev3 playtest corrections (user, 2026-12-25 21:20 IST)

1. BUG: player gets invisible before suit-up finishes. Fix assembly
   so player/suit is visible every frame: body stays visible until
   each suit part locks over it; no invisible gap. Verify frame by
   frame in third person.
2. Suits still not remastered enough. Remaster all 18 using the
   user's uploaded reference images in
   ~/workspace/user/media_library/image/ as per-suit targets
   (original geometry/textures; no watermarks/logos/text copied):
   MODEL10=dark copper weathered tabard; MODEL19=dark slate knight
   brown skirt; MODEL09=hooded long-coat stealth (no logo);
   MODEL12=cyan angular blocky frame; MODEL13=purple samurai weapon
   arm recolored; MODEL02=light copper engineer; MODEL03=grey knight
   red scarf; MODEL20=fur-trim dark brute; MODEL05=ruby crystal armor;
   MODEL07=gold armor; MODEL18=gold/red cape + wings;
   MODEL08=blue/white knight commander; MODEL06=dark lightning
   samurai big shoulder guards; MODEL11=white/cyan mech core;
   MODEL04=white cross-glow knight; MODEL01=purple samurai;
   MODEL15=netherite purple glow; MODEL17=black/purple crystal horn brute.
3. Back/trap jets are illogical: REMOVE back jet flames and jet
   housings entirely. Boot jets only, bigger/constant, blue/orange
   variants unchanged. Backpacks/details may remain, not thrusters.

## Dev4 playtest correction (user, 2026-12-25 22:03 IST)
Arms hang straight/vertical, not diagonal. Fix idle stance on all
suits: upper arms diagonal away from torso (~30-35 degrees),
elbows bent, forearms angled inward/forward, fists ready, confident
A-stance. No straight hanging robot arms. Keep walk/flight/cast/
assembly/folding poses coherent; prove front/side all-18 + hero
closeups + assembly strip still visible every frame.

## Correction to dev5 stance (user, 2026-12-25 22:05 IST)
User clarified with screenshot: "No i want arms like this" -
arms STRAIGHT down at sides like the MODEL03 screenshot, NOT
diagonal A-stance. This overrides the diagonal interpretation
above. Idle arms: straight/near-vertical, parallel to torso,
natural small gap, elbows straight, fists at sides. Diagonal
only during cast/flight/walk swing where motion needs it.

## Dev4 playtest correction CORRECTED (user, 2026-12-25 22:05 IST)
Supersedes the 22:03 diagonal reading above (misread). TARGET =
faceplate-open MODEL03 screenshot: idle arms STRAIGHT down at
sides, near-vertical, parallel to torso, natural small gap,
elbows straight, fists at sides. REJECTED = visor-closed shot
arms angled diagonally outward (dev4 stance 21.2deg abduction +
15.5deg fist-forward). Diagonal only during cast/flight/walk
swing, returning to straight idle in ALL idle states (faceplate
open/closed, after assembly, after cast/flight landing, walk
stop). Cause of differing angles: vanilla setupAnim phase-varying
idle arm sway added under the stance offset, plus transition
frames; faceplate state never entered pose code. Fix dev5:
abduction 4deg, pitch -2.3deg, absolute idle arm lock in
SuitPoseClient (not additive), geometry unchanged from dev4.

## Dev5 playtest: flight/alignment overhaul (user, 2026-12-25 23:14 IST)
User: alignment is bad; jet fire comes from LEFT side of boots,
not from boots; flying body parts separate brutally with visible
gaps; torso does not move. Make flight like Iron Man: study all
Iron Man flying movements and implement movement animation.
Required: flame cones centred exactly under each boot sole,
following boot pitch/roll, symmetric left/right, every suit.
Suit parts locked together in flight, overlapping plates, no gaps
at neck/shoulders/waist/hips/knees. Torso pitches/rolls/yaws with
velocity, acceleration and turning; head counter-pitches to look
toward travel. Flight states: takeoff, hover (upright, palm
stabilizers, micro bob/sway corrections), transition pitch-forward,
cruise near-horizontal streamlined (arms swept back, legs together,
toes pointed), banking roll in turns, afterburner stretch,
braking flare upright, descend/land hover touchdown. Boot jets
only, no back jets. Proof: boot-flame alignment closeups
front/side/back, flight sequence frame strip side profile,
gap check, torso angle change visible.

## Body structure correction (user, 2026-12-25 23:15 IST)
User: the problem body structure stays. Pose fixes are not enough;
underlying suit proportions/skeleton must be rebuilt human/Iron-Man
like: broad tapered chest to narrower waist, visible neck/head
seated correctly not sunk, shoulder pivots aligned to vanilla
skeleton, upper arm/forearm/gauntlet lengths and thickness
proportioned (no giant hanging gauntlet blocks), hip width and
thigh/shin/boot lengths balanced (no short stubby legs), joint
pivots at real shoulder/elbow/hip/knee/ankle. Archetype variation
(heavy/slim) scales this structure, never breaks anatomy.
Proof: front/side proportion closeups hero suits + all-18.

## Dev6 playtest: crying helmets + bigger 3D suits (user, 2026-12-26 09:12 IST)
User: helmet designs look like they are crying. References:
PlanetMinecraft Iron Man suits collection, Sketchfab Iron Man Suit
(Minecraft), NovaSkin ironman skins. Use skins as design reference,
make them 3D and slightly bigger to feel like suits, remake suits.
Boundary: Sketchfab model is marked NoAI - do not use it as input.
No downloaded skins/models/textures, no exact Marvel copy. Original
Omni geometry/textures from general powered-armor design language:
sharp angry visor (inner corners down, brow overhang, no droopy
sad-eye curve), sculpted faceplate cheek/jaw planes, central
forehead ridge, side vents/ears, segmented neck. Convert flat skin
colour-blocking/panel lines into layered 3D plates. Scale suits
slightly bigger/bulkier than player (powered armor feel) while
keeping door/camera/hitbox sanity, straight idle arms, boot flame
sole alignment recalculated for new scale, flight no gaps,
assembly visible every frame.

## Dev7 approved, Workshop stage 2 (user, 2026-12-26 09:58 IST)
User approved dev7 and directed Workshop stage 2 next. Build full
Workshop: button in K/stats menu, blueprint gallery by material
(18 designs), centre rotatable suit preview, clickable body parts,
11 feature slots (helmet2 chest3 hands1+1 legs2+2, chest slot3 =
redstone power source) with pointer lines, left feature list by
body part with owned/missing counts, assign active features slots
1-4 and ult slot5, BUILD consumes items server-side with build
animation, built suits stack scrollable right side, LOCK IN one
suit for Battle, armor-stand display + fly-in assembly on Battle,
physical suit sharing/trade, suit destruction at 0 HP leaving
player half health, visor HUD completion. Preserve dev7 suits,
straight idle, boot flames, flight, assembly visibility.

## Dev8 playtest corrections (user, 2026-12-26 11:43 IST)
1. Abilities HUD misplaced, overlapping HP bar. Audit Normal vs
   Battle, faceplate open/closed: ability icons must be clearly
   visible in Battle, not overlapping hearts/armor/hunger/hotbar,
   and not cluttering Normal mode.
2. Workshop menu too messy: clean decluttered layout, clear
   hierarchy, bigger preview, readable text, fewer tiny labels,
   spacing/alignment consistent GUI scale 2/3.
3. Eyes/visors more intimidating in ALL suits: sharper angry
   angled visor, stronger brow shadow, glowing pointed tips.

## Dev9 eye correction (user, 2026-12-26 14:19 IST)
Suit eyes still look sad. Visor = horizontal glowing line tilted
20 degrees UP from ear side: inner end near nose lower, outer end
toward ear higher by 20 degree angle, sharp straight slit, heavy
brow. All 18 suits. No droopy/sad curve.

## Dev10 eye spec (user, 2026-12-26 14:19 IST)
Suit eyes: straight horizontal line tilted exactly 20
degrees up from the ear side (20deg from horizontal
baseline, inner end low at nose, ear end high, mirrored
both eyes), all 18 suits. Implemented dev10; note geo
rotation sign renders opposite offline preview.

## Dev10 approved, feature casts next (user, 2026-12-26 14:36 IST)
Build every remaining registry feature cast (no "not built yet")
and combo effects, with polished animations, Power/cooldown,
balance/PvP scale, server optimization. Preserve dev10 eyes,
Workshop, HUD, commands, flight, wood/titan fixes.

## Dev11 feature/combo completion (2026-12-26)

Every registry feature cast + passive + combo effect is
being built (coordinator integrates the new cast/passive
files); no feature reports unavailable in normal play.

Workstream C (registry/UI text only):
- `SuitFeature`: `implemented=true` for all features;
  descriptions state the real effect (no placeholder
  wording). Anim categories: visor/sensor passives
  (scanner, night vision, clear vision, compass,
  vibration sense) = SCAN, heal/chemistry passives
  (emergency heal, regen moss, toxin filter, emergency
  totem) = INJECTOR, other always-on passives stay NONE;
  active/ult clips unchanged.
- `SuitCombo`: summary line names each active combo with
  its real effect; effect text rewritten in plain words.
- `WorkshopScreen`: placeholder tooltip/meta/combo labels
  removed; tooltips show description + real combo effect.
- `OmniLogic`/`OmniCommands`: the kept `NOT_BUILT` result
  (defensive fallback only) now reads "That feature is
  unavailable right now" - no user-facing placeholder text
  anywhere in src.
Preserve dev10 eyes, Workshop, HUD, commands, flight,
wood/titan fixes. No push/release of dev checkpoints.

## Dev11 playtest: suit hand, visor HUD, suit HP/repair (user, 2026-12-26 14:52 IST)
1. First person inside suit shows player skin hand; must show
   suit gauntlet hand per design, held items still correct.
2. Visor HUD inside suit too empty: coordinates top-left.
3. Suit condition warning percentage left-middle; below it
   situation feed: what hit user, damage source, current action
   (flying/hover/afterburner/descending/grounded/casting).
4. Looking at block/entity: information panel top-right
   (name, distance, HP/hardness/tool etc as applicable).
5. Every suit has persistent HP/condition per built suit:
   damaged suit HP stays same when worn again later, does not
   reset on Battle toggle/logout. Repair damaged suits with
   iron ingots (Workshop/action, server-validated cost by damage).
