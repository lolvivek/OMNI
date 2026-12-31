# Workshop Stage 2 (dev8) — shared contracts

> **dev26 supersedes mastery references below:** mastery system removed — all abilities/passives/ult unlocked at full scaling when a power is gained; no mastery XP/gates/command/config. Historical numbers kept for reference.


Owner approved dev7 2026-12-26 09:58 IST. Full quality, no saving.

## Data model
- New `power/armor/BuiltSuit.java`: id (UUID string), designId,
  name, trim, creatorName, creatorUuid, features String[11],
  slots String[5], power (dust pool float), charge (float).
  toTag()/fromTag()/copy(). Pure-ish (NBT only), unit-testable logic
  split where possible.
- Feature part-slot indices: 0-1 helmet, 2-3 chest, 4 chest power
  source (feature id `redstone_core` only), 5 left hand, 6 right
  hand, 7-8 left leg, 9-10 right leg.
- `OmniData.builtSuits` List<BuiltSuit>, `lockedSuitId` string.
  Legacy dev7 lockedSuit design migrates into one built suit
  (starter features pulse/missiles/shield/blink + overdrive,
  existing power/charge/creator) on load if list empty.
- Worn runtime mirrors locked built suit into existing fields
  (lockedSuit design id, suitPower, suitCharge, suitSlots,
  creator) via `SuitWorkshop.applyLocked(data)`; write back via
  `SuitWorkshop.storeWorn(data)` before lock change/destruction/
  logout-sensitive ops and on power spend sync points where cheap.
  Existing flight/cast/passive code keeps working unchanged.

## Feature registry extension
- SuitFeature gains: itemId (Minecraft item registry id string),
  body parts allowed (enum BodyPart HELMET/CHEST/HAND/LEG/POWER),
  conflict ids, implemented flag stays honest. Existing ids stable.
- Add plan core features incl. totem_emergency (PASSIVE, chest),
  redstone_core (POWER part, passive category, never assignable),
  night vision/scanner/magnet/no-fall/glide/thruster already exist.
  Casts not implemented report not-built, cost nothing (existing).
- Base build cost per design material: full armor set of material
  (helmet+chestplate+leggings+boots; chainmail pieces) + feature
  items (redstone_core costs loaded dust count chosen in UI 1-64,
  default 16; redstone block in inventory counts 9 dust value but
  consumption exact dust-first then blocks with change returned as
  dust if needed — simpler: dust only for core, blocks convert in
  UI count display; server consumes dust only, UI says dust).
  Keep cheap: no extra rare ingredients.

## Packets (protocol 18 -> 19)
- `WorkshopActionPacket` C2S: action int, suitId string,
  designId string, name string, trim string, features list
  (11 strings), slots list (5 strings), dust int, slot int.
  Actions: BUILD, EDIT, DISMANTLE, LOCK, UNLOCK, RELOAD,
  TAKE_ITEM, ASSIGN_SLOT. Server validates everything:
  ARCHEART holder required for build/edit/dismantle/lock/reload
  (sharing wearer may LOCK a suit they possess via item use,
  see below), inventory recount, part validity, conflicts,
  slot rules, dust 1-64, name length/charset sanitised.
- `WorkshopSyncPacket` S2C: builtSuits NBT list + lockedSuitId.
  Sent on login, after every workshop mutation, on destruction.
  Client store: `client/WorkshopClientState`.
- SuitSyncPacket gains fly-in origin (3 doubles + start tick +
  hasFlyIn boolean) for armor-stand/storage fly-in rendering.

## Sharing / physical item
- New item `omni:suit_item` (SuitItem): NBT `builtSuit` tag,
  tooltip design/name/creator/dust/features. TAKE_ITEM removes
  built suit from list (must unlock first if locked) and gives
  item (drop if inventory full). Right-click suit item: adds suit
  to player's builtSuits (possession transfer, creator retained)
  and locks it; works for non-ARCHEART (shared wearer, reduced
  mastery scaling existing). Duplicate id already possessed =
  refuse with message, item kept. Drop/give/trade = vanilla item.
- Armor stand: right-click stand with suit item places it in
  chest slot (vanilla equip may handle; ensure NBT kept).
  Client render layer on ArmorStand draws geo suit from item NBT.
  Battle toggle: server searches stands within 64 blocks for
  chest suit_item with lockedSuitId; found -> remove item, break
  stand dropping armor stand item, fly-in origin = stand pos.
  Not found -> fly-in origin = above/behind player (storage/sky).
  Suit item on stand is NOT also in builtSuits list while placed?
  DECISION: placed suit stays in owner's builtSuits (locked) and
  stand holds a display copy flagged `displayCopy=true` in NBT;
  taking it off stand by hand returns display copy which
  right-click destroys if id already possessed (anti-dupe).
  Battle fly-in consumes display copy. Destruction while display
  copy exists: copy becomes inert (right-click refuses, tooltip
  says destroyed) — server checks owner list only for owner;
  other players taking copy: possession transfer only if suit id
  not in their list; original owner list entry remains (shared
  suit can exist for two possessors only via item transfer path
  where TAKE_ITEM removed it first; display copy path must not
  create second possession: non-owner right-click display copy
  refused with message). Keep anti-dupe simple and tested.

## Destruction
- Lethal damage while suit worn: totem_emergency installed ->
  consume that feature from built suit, heal to 10 HP, stay Battle,
  cooldown/message. Else suit destroyed: remove built suit,
  lockedSuitId="", lockedSuit="", battleMode=false, health=10
  (half normal 20), flight cleared, sync + WorkshopSync.
  Other built suits remain. No immortality chaining.

## Thunder charging extensions
- Existing worn-suit absorb stays. Add: suit item held in hand
  charged by TEMPEST strike targeting holder / natural lightning
  near stand with suit display copy charges built suit charge
  buffer (owner online lookup by creator? charge stored in item
  NBT for item/stand copy; owner list syncs when next online via
  item possession only — document honestly if stand charge only
  updates copy). Overload cap existing SuitCharge rules.

## UI
- K/stats OmniScreen: WORKSHOP button (ARCHEART: opens
  WorkshopScreen; others: disabled with locked tooltip/text).
- WorkshopScreen: left feature list / blueprint gallery toggle,
  centre rotatable preview (drag rotate, geo suit rendered via
  SuitArmorRenderer on dummy context or item render), 11 slot
  boxes + pointer lines, right built-suit scroll stack + LOCK IN,
  summary cost/missing/stat bars/conflicts, search + only-owned,
  name field, trim cycle button, BUILD/EDIT/DISMANTLE/RELOAD/
  TAKE ITEM buttons, slot assignment row (click installed active
  then slot 1-4, ult slot 5), build animation overlay
  (welding sparks, parts assemble, core lights last) client-side
  after server success sync.
- GUI scale 2/3 no clipping: layout scales, text truncated with
  tooltip where needed. Actual key bindings in hints.
- Visor HUD (ClientSetup overlay): faceplate closed + Battle +
  suit worn: compass strip top, scanner markers (nearby hostile
  entities, client-side, capped), feature icons + cooldown sweep
  (cooldowns synced via SyncDataPacket fields), power bar/dust
  existing, warnings. Faceplate open: visor HUD off (power bar
  may stay minimal? spec: HUD off — hide all suit HUD except
  dead-suit exit hint).

## Verification
- Pure tests: BuiltSuit NBT roundtrip, part validity, conflicts,
  slot rules, build cost calculation, dismantle refund calc,
  destruction selection, lock-in single, dust reload cap.
- Server smoke, headless capture Workshop GUI scales, stand
  fly-in strip, destruction, visor HUD, flight/boot/assembly
  regression, proof video. Version 4.0.0-dev8, protocol 19.
