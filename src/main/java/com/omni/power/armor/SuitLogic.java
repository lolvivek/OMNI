package com.omni.power.armor;

import com.omni.capability.OmniCapability;
import com.omni.capability.OmniData;
import com.omni.event.OmniLogic;
import com.omni.network.ModNetwork;
import com.omni.network.SuitSyncPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraftforge.network.PacketDistributor;

/**
 * Server suit state changes + sync (armor stage 1 +
 * Workshop stage 2 dev8).
 *
 * Built suits live in OmniData.builtSuits (SuitWorkshop);
 * the lockedSuit/suitPower/... fields are the worn mirror
 * of the locked BuiltSuit. Equip paths: Workshop build +
 * lock-in, suit item possession, Broken Armor awakening
 * starter, admin /omni suit set (creates/updates a built
 * suit + locks it, test flow kept). Battle mode works
 * with no Main Power, so a locked suit wears/renders/
 * passives-apply in Battle regardless of powerId - that is
 * also the sharing rule (others can wear a built suit;
 * building/editing is ARCHEART's Workshop job). One
 * exception (dev12 power-switch fix): switching Main
 * Power to a non-ARCHEART power stows the suit
 * (OmniData.suitStowed, foldForPowerSwitch) so the new
 * power is what Battle shows; explicit re-lock or an
 * ARCHEART grant un-stows it.
 */
public final class SuitLogic {
    private SuitLogic() {}

    /** Design locked by this player, or null. */
    public static SuitDesign designOf(OmniData data) {
        return SuitDesign.byId(data.lockedSuit);
    }

    /** Design actually worn (live locked suit + Battle),
     *  or null. Every passive/flight/cast check goes
     *  through this, so a destroyed/removed suit or a
     *  stale mirror design alone never runs anything:
     *  the locked BuiltSuit entry must exist above 0 HP
     *  (OmniData.hasLiveLockedSuit). */
    public static SuitDesign wornDesign(OmniData data) {
        return data.canUseSuitAbilities() ? designOf(data) : null;
    }

    private static SuitSyncPacket packet(ServerPlayer player,
                                         OmniData data) {
        return new SuitSyncPacket(player.getId(), data.lockedSuit,
                wornDesign(data) != null,
                data.faceplateOpen, data.suitAssemblyStartTick,
                data.suitFlying && wornDesign(data) != null,
                data.suitAfterburning && data.suitFlying
                        && wornDesign(data) != null,
                data.suitBraking && data.suitFlying
                        && wornDesign(data) != null,
                data.flyInX, data.flyInY, data.flyInZ,
                data.flyInStartTick,
                data.hasFlyIn && wornDesign(data) != null,
                data.suitHp, data.suitMaxHp,
                data.lastDamageLabel, data.lastDamageTick);
    }

    /** Send suit view to everyone tracking the player + self. */
    public static void syncSuit(ServerPlayer player) {
        OmniCapability.get(player).ifPresent(data ->
                ModNetwork.CHANNEL.send(
                        PacketDistributor.TRACKING_ENTITY_AND_SELF
                                .with(() -> player),
                        packet(player, data)));
    }

    /** Send one player's suit view to one viewer
     *  (StartTracking: a new viewer must see existing suits). */
    public static void sendSuitTo(ServerPlayer owner,
                                  ServerPlayer viewer) {
        OmniCapability.get(owner).ifPresent(data ->
                ModNetwork.CHANNEL.send(
                        PacketDistributor.PLAYER.with(() -> viewer),
                        packet(owner, data)));
    }

    /**
     * Admin test equip (/omni suit set): creates or updates
     * a built suit of this design (universal slots 1-3,
     * 16 dust, creator = wearer) and locks it in, so the
     * stage-1 test flow keeps working on the dev8 data
     * model. design=null removes the locked built suit.
     * Faceplate closed; assembly plays if already Battle.
     */
    public static void setSuit(ServerPlayer player, SuitDesign design) {
        OmniCapability.get(player).ifPresent(data -> {
            stopFlight(player, data, true);
            data.faceplateOpen = false;
            data.suitAbilityCooldownEnd.clear();
            if (design == null) {
                BuiltSuit locked = SuitWorkshop.lockedSuit(data);
                if (locked != null) data.builtSuits.remove(locked);
                data.lockedSuitId = "";
                SuitWorkshop.applyLocked(data);
                data.suitAssemblyStartTick = -1;
            } else {
                // Update an existing same-design suit instead
                // of piling up a new one per test command.
                BuiltSuit suit = null;
                for (BuiltSuit owned : data.builtSuits) {
                    if (design.id.equals(owned.designId)) {
                        suit = owned;
                        break;
                    }
                }
                if (suit == null) {
                    suit = new BuiltSuit(design.id,
                            design.displayName,
                            player.getGameProfile().getName(),
                            player.getUUID().toString());
                    data.builtSuits.add(suit);
                }
                suit.features = SuitAbility.emptyFeatures();
                suit.slots = SuitAbility.defaultSlots();
                suit.power = SuitDesign.STARTER_DUST
                        * SuitDesign.POWER_PER_DUST;
                suit.charge = 0f;
                // Admin test equip = fresh suit, full
                // condition (dev12).
                suit.maxHp = design.suitMaxHp();
                suit.hp = suit.maxHp;
                data.lastDamageLabel = "";
                data.lastDamageTick = -1;
                suit.creatorName =
                        player.getGameProfile().getName();
                suit.creatorUuid = player.getUUID().toString();
                SuitWorkshop.lockSuit(data, suit.id);
                data.suitAssemblyStartTick = data.battleMode
                        ? player.level().getGameTime() : -1;
            }
            SuitPassives.refreshAttributes(player, data);
            SuitWorkshop.syncAll(player);
        });
    }

    /**
     * Broken Armor awakening reward / ARCHEART grant: the
     * broken piece reforges into a starter MODEL 10 -
     * universal slots 1-3, 16 dust (1600 Power), no charge,
     * creator = the player, Workshop unlocked. A player
     * who already owns suits keeps them: a locked suit
     * un-stows and re-assembles in Battle (switching back
     * to ARCHEART is immediately visible), an unlocked
     * collection re-locks its newest suit instead of
     * piling up a duplicate starter. Only a player with
     * no suits at all gets the MODEL 10.
     */
    public static void grantStarterSuit(ServerPlayer player) {
        OmniCapability.get(player).ifPresent(data -> {
            data.workshopUnlocked = true;
            data.suitStowed = false;
            if (!data.hasLiveLockedSuit()
                    && !data.builtSuits.isEmpty()) {
                SuitWorkshop.lockSuit(data, data.builtSuits
                        .get(data.builtSuits.size() - 1).id);
            }
            if (!data.hasLiveLockedSuit()) {
                // Starter built suit: universal abilities,
                // 16 dust in the innate core, locked in.
                BuiltSuit suit = new BuiltSuit(
                        SuitDesign.MODEL10.id,
                        SuitDesign.MODEL10.displayName,
                        player.getGameProfile().getName(),
                        player.getUUID().toString());
                suit.features = SuitAbility.emptyFeatures();
                suit.slots = SuitAbility.defaultSlots();
                suit.power = SuitDesign.STARTER_DUST
                        * SuitDesign.POWER_PER_DUST;
                suit.charge = 0f;
                data.builtSuits.add(suit);
                SuitWorkshop.lockSuit(data, suit.id);
            }
            data.faceplateOpen = false;
            data.suitAbilityCooldownEnd.clear();
            data.hasFlyIn = false;
            data.suitAssemblyStartTick = data.battleMode
                    ? player.level().getGameTime() : -1;
            SuitPassives.refreshAttributes(player, data);
            // syncAll = SyncData + SuitSync (viewers see the
            // assembly) + Workshop list.
            SuitWorkshop.syncAll(player);
        });
    }

    /**
     * Main Power switched away from the suit (dev12 fix,
     * called by OmniLogic.grantPower BEFORE the new power
     * is set, when the new power is not ARCHEART): the
     * suit folds away NOW - flight ends gently, suit
     * attributes strip - while staying owned + locked
     * with its Power/condition
     * stored. OmniData.adminSetPower sets suitStowed, so
     * Battle keeps showing the NEW power (moves HUD, no
     * visor) across relogs and Battle toggles until an
     * explicit re-lock or ARCHEART grant. The caller syncs
     * SyncData + SuitSync after setting the power; the
     * SuitSync still carries the design id with worn=false,
     * so every viewer plays the folding clip.
     */
    public static void foldForPowerSwitch(ServerPlayer player) {
        OmniCapability.get(player).ifPresent(data -> {
            SuitWorkshop.storeWorn(data);
            // Stow here too (adminSetPower agrees): the
            // attribute refresh below must already see the
            // suit as not worn, or it strips a tick late.
            // dev44: unconditional latch (locked, left
            // standing, or unlocked) + cancel recall.
            data.suitStowed = true;
            SuitWorkshop.cancelRecallForPowerSwitch(player, data);
            stopFlight(player, data, true);
            data.suitAssemblyStartTick = -1;
            data.hasFlyIn = false;
            data.faceplateOpen = false;
        });
        OmniCapability.get(player).ifPresent(data ->
                SuitPassives.refreshAttributes(player, data));
    }

    /**
     * Stage-1 Workshop stand-in: reload redstone dust.
     * Adds dust (block = 9) capped at 64 total; dust=0
     * empties the pool (dead-suit test). @return new dust
     * count, or -1 if no locked suit.
     */
    public static int reloadDust(ServerPlayer player, int dust) {
        int[] result = {-1};
        OmniCapability.get(player).ifPresent(data -> {
            if (!data.hasLiveLockedSuit()) return;
            if (dust <= 0) {
                // Dead-suit test: empty BOTH stores, or the
                // charge buffer would keep the suit alive.
                data.suitPower = 0f;
                data.suitCharge = 0f;
            } else {
                data.suitPower = Math.min(SuitDesign.MAX_POWER,
                        data.suitPower
                                + dust * SuitDesign.POWER_PER_DUST);
            }
            SuitWorkshop.storeWorn(data);
            result[0] = SuitDesign.dustCount(data.suitPower);
            SuitPassives.refreshAttributes(player, data);
            SuitWorkshop.syncAll(player);
        });
        return result[0];
    }

    /**
     * Sneak + Jump faceplate gesture (dev12 fix: the
     * gesture was designed but never wired - only the
     * admin command flipped the plate, so the combo did
     * nothing). One packet = one Jump press edge with
     * Sneak held (client FaceplateCombo); the server
     * flips once, ground/air/flying and dead suit alike
     * (FaceplateCombo.canToggle), then syncs self
     * (OmniLogic.sync: HUD/visor gate) + tracking
     * players (syncSuit: model plate + open/close sound
     * transition in SuitSounds). 3-tick floor stops a
     * packet flood re-broadcasting syncs; a human repeat
     * press is far slower than that.
     */
    public static void toggleFaceplate(ServerPlayer player) {
        OmniCapability.get(player).ifPresent(data -> {
            // Live worn, not merely locked: a stowed or
            // destroyed suit has no faceplate to toggle.
            if (!FaceplateCombo.canToggle(data.battleMode,
                    wornDesign(data) != null,
                    player.isSpectator())) {
                return;
            }
            long now = player.level().getGameTime();
            if (now - data.lastFaceplateToggleTick < 3) return;
            data.lastFaceplateToggleTick = now;
            data.faceplateOpen = !data.faceplateOpen;
            OmniLogic.sync(player);
            syncSuit(player);
        });
    }

    /** Faceplate open/close (admin command path; the
     *  player gesture is toggleFaceplate above).
     *  No-op without a locked suit. */
    public static boolean setFaceplate(ServerPlayer player,
                                       boolean open) {
        boolean[] done = {false};
        OmniCapability.get(player).ifPresent(data -> {
            if (!data.hasLiveLockedSuit()) return;
            data.faceplateOpen = open;
            done[0] = true;
            OmniLogic.sync(player);
            syncSuit(player);
        });
        return done[0];
    }

    /**
     * Leave Suit (dev15 wheel): exit Battle/worn state and
     * leave the suit STANDING in the world at the player's
     * position, facing the player's way. The stand carries
     * the REAL suit item (displayCopy=false, full BuiltSuit
     * NBT: dust/charge, condition HP, creator) and the
     * suit is removed from the leaver's
     * owned list - possession moves to the stand, never
     * duplicated. Anyone (owner included) sneak +
     * right-clicks the stand to enter it
     * (SuitWorkshop.handleStandInteract); breaking the
     * stand drops the real suit item instead. Other owned
     * suits stay owned. Flight ends gently first, so
     * leaving mid-air slow-falls the player while the
     * stand drops to the ground. @return true if left.
     */
    public static boolean leaveSuit(ServerPlayer player) {
        boolean[] done = {false};
        OmniCapability.get(player).ifPresent(data -> {
            if (player.isSpectator() || !player.isAlive()
                    || !data.canUseSuitAbilities()) {
                return;
            }
            if (player.isPassenger()) {
                player.displayClientMessage(Component.literal(
                        "Dismount first, then leave the suit.")
                        .withStyle(ChatFormatting.RED), true);
                return;
            }
            BuiltSuit suit = SuitWorkshop.lockedSuit(data);
            if (suit == null) return;
            // Worn mirror (spent dust, condition, slots)
            // into the suit BEFORE it travels into NBT.
            SuitWorkshop.storeWorn(data);
            BuiltSuit standing = suit.copy();
            ArmorStand stand = new ArmorStand(player.level(),
                    player.getX(), player.getY(), player.getZ());
            stand.setYRot(player.getYRot());
            stand.setYHeadRot(player.getYRot());
            stand.yBodyRot = player.getYRot();
            // Owner dev22: ONLY the suit renders. Vanilla
            // invisible armor stands still draw equipment +
            // our SuitStandLayer, but no wooden body/base.
            stand.setInvisible(true);
            stand.setNoBasePlate(true);
            stand.setShowArms(false);
            stand.setItemSlot(EquipmentSlot.CHEST,
                    com.omni.item.SuitItem.create(standing, false));
            // Spawn first: if the world refuses the stand,
            // nothing else has changed and the suit stays
            // worn - never delete a suit into the void.
            if (!player.level().addFreshEntity(stand)) return;
            data.leftSuitId = standing.id;
            data.leftSuitStandUuid = stand.getUUID().toString();
            data.recallStandUuid = "";
            data.recallSuitId = "";
            data.recallStartTick = -1;
            float pct = player.getMaxHealth() > 0
                    ? player.getHealth() / player.getMaxHealth()
                    : 1f;
            data.battleMode = false;
            data.modeCooldownEnd = player.level().getGameTime()
                    + OmniData.MODE_COOLDOWN_TICKS;
            com.omni.power.WardenForm.onModeToggle(
                    player, data, false);
            // Fold path: flight off, attributes stripped,
            // viewers told worn=false.
            onBattleToggle(player, data);
                // Possession moves to the stand.
            data.builtSuits.remove(suit);
            data.lockedSuitId = "";
            SuitWorkshop.applyLocked(data); // clears mirror
            data.faceplateOpen = false;
            data.suitAssemblyStartTick = -1;
            data.hasFlyIn = false;
            SuitPassives.refreshAttributes(player, data);
            OmniLogic.applyHealthBonus(player, data);
            player.setHealth(Math.max(1f,
                    player.getMaxHealth() * pct));
            player.displayClientMessage(Component.literal(
                    "Left " + standing.displayName()
                            + " standing here · sneak + "
                            + "right-click it to enter")
                    .withStyle(ChatFormatting.AQUA), true);
            SuitWorkshop.syncAll(player);
            done[0] = true;
        });
        return done[0];
    }

    /**
     * Battle/Normal flipped (called from OmniLogic.toggleMode
     * AFTER battleMode changed). Entering Battle with a locked
     * suit starts assembly (faceplate closed); leaving Battle
     * folds the suit away and strips its attributes.
     */
    public static void onBattleToggle(ServerPlayer player,
                                      OmniData data) {
        // Stowed by a power switch: Battle shows the Main
        // Power, the suit stays folded until re-lock /
        // ARCHEART grant - toggling B never un-stows it.
        if (data.battleMode && !data.suitStowed
                && data.hasLiveLockedSuit()) {
            // Mirror is fresh from the locked built suit;
            // fly-in origin was set by OmniLogic.toggleMode
            // (armor-stand search) before this call.
            SuitWorkshop.applyLocked(data);
            data.faceplateOpen = false;
            data.suitAssemblyStartTick =
                    player.level().getGameTime();
        } else {
            // Folding away: spent Power writes back to the
            // built suit so the Workshop shows true dust.
            SuitWorkshop.storeWorn(data);
            data.suitAssemblyStartTick = -1;
            data.hasFlyIn = false;
            stopFlight(player, data, true);
            SuitWorkshop.sendSync(player);
        }
        SuitPassives.refreshAttributes(player, data);
        syncSuit(player);
    }

    // ---------- universal suit flight (double jump) ----------

    /**
     * Double-jump intent from the client; server decides.
     * The packet carries the DESIRED state (start/stop),
     * never a blind toggle (dev12 flight fix): a repeated
     * or late packet is a no-op, so an extra tap while
     * the takeoff sync is still in flight can no longer
     * toggle the flight it just started back off.
     * Start: Battle + locked suit + Power > 5, survival
     * AND creative (spectator/water/passenger blocked;
     * SuitFlightMath.flightBlock is the one gate, shared
     * with the client HUD hint). Airborne is NOT required
     * server-side: an early double-tap starts while still
     * grounded, and the old onGround rejection silently
     * ate exactly those takeoffs (client/server ground
     * state also races by a tick). A grounded start gets
     * a lift + takeoff grace (tickFlight) so it actually
     * leaves the floor. Stop: anytime (double-tap Jump
     * again = land). Uses vanilla mayfly/flying abilities
     * for hover steering (WASD + jump ascend); Sprint key
     * held = afterburner toward the aim, Sneak key held =
     * controlled descend/land (tickFlight). The POSE is
     * custom client-side (not creative-fly look).
     */
    public static void setFlight(ServerPlayer player,
                                 boolean start) {
        OmniCapability.get(player).ifPresent(data -> {
            if (!start) {
                if (data.suitFlying) {
                    stopFlight(player, data, true);
                    syncSuit(player);
                }
                return;
            }
            if (data.suitFlying) return; // already flying
            // Storm Fly owns flight until it ends (a suit
            // becoming worn ends it in StormFly.tick first).
            if (data.stormFlying) return;
            if (player.isFallFlying()
                    || SuitFlightMath.flightBlock(data.battleMode,
                    // Worn, not merely locked: a stowed suit
                    // (power switch) cannot take off.
                    wornDesign(data) != null,
                    data.totalSuitPower(),
                    player.isSpectator(), player.isInWater(),
                    player.isPassenger())
                    != SuitFlightMath.FlightBlock.NONE) {
                return;
            }
            data.suitFlying = true;
            data.suitFlightStartTick =
                    player.level().getGameTime();
            data.suitFlightStartedGrounded = player.onGround();
            player.getAbilities().mayfly = true;
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            player.fallDistance = 0;
            // Lift-off: never start slower than a gentle
            // rise, so a grounded/early start leaves the
            // floor and a falling rescue press stops the
            // fall instead of hovering into the ground.
            var vel = player.getDeltaMovement();
            if (vel.y < 0.32) {
                player.setDeltaMovement(vel.x, 0.32, vel.z);
                player.hurtMarked = true;
            }
            // Flight-start sound: client transition
            // (SuitSounds), heard by every nearby viewer.
            syncSuit(player);
        });
    }

    /** Y-wheel "Jets: Stop Flying" (dev26 owner): cut
     *  afterburner/boost and safe-descend at brake sink
     *  rate until touchdown - never a drop. No-op when
     *  not flying. Double-jump restarts flight. */
    public static void jetsStop(ServerPlayer player) {
        OmniCapability.get(player).ifPresent(data -> {
            if (!data.suitFlying
                    || wornDesign(data) == null) return;
            data.suitSafeDescend = true;
            data.suitAfterburning = false;
            data.suitBoostHeld = false;
            var vel = player.getDeltaMovement();
            double horiz = Math.hypot(vel.x, vel.z);
            double f = horiz > 0.25 ? 0.25 / horiz : 1.0;
            player.setDeltaMovement(vel.x * f,
                    Math.min(vel.y, -0.05), vel.z * f);
            player.hurtMarked = true;
            syncSuit(player);
        });
    }

    /** Clean flight exit. Gentle = brief slow-falling so
     *  Power-empty/battle-off never means drop-death.
     *  Creative keeps mayfly (vanilla creative flight is
     *  still there for the next double-jump) but flying
     *  itself turns off, so toggle-off/land really lands
     *  in creative too; spectator abilities are the
     *  gamemode's, never touched here. */
    public static void stopFlight(ServerPlayer player, OmniData data,
                                  boolean gentle) {
        data.suitAfterburning = false;
        data.suitBraking = false;
        data.suitSafeDescend = false;
        data.suitBoostHeld = false;
        data.suitJumpHeld = false;
        data.suitFlightStartTick = -1;
        data.suitFlightStartedGrounded = false;
        boolean wasFlying = data.suitFlying;
        data.suitFlying = false;
        // dev34 audit: even when suitFlying was already
        // cleared (portal/dimension), stale mayfly/flying
        // must be removed or vanilla flight is free forever.
        if (!wasFlying && !player.isSpectator()
                && !player.isCreative()
                && (player.getAbilities().mayfly
                        || player.getAbilities().flying)) {
            player.getAbilities().flying = false;
            player.getAbilities().mayfly = false;
            player.onUpdateAbilities();
            if (gentle && !player.onGround()) {
                player.addEffect(new net.minecraft.world.effect
                        .MobEffectInstance(net.minecraft.world.effect
                        .MobEffects.SLOW_FALLING, 60, 0, false, false));
            }
            return;
        }
        if (!wasFlying) return;
        if (!player.isSpectator()) {
            player.getAbilities().flying = false;
            player.getAbilities().mayfly = player.isCreative();
            player.onUpdateAbilities();
            if (gentle && !player.isCreative()
                    && !player.onGround()) {
                player.addEffect(new net.minecraft.world.effect
                        .MobEffectInstance(net.minecraft.world.effect
                        .MobEffects.SLOW_FALLING, 60, 0, false, false));
            }
        }
    }

    /**
     * Held-key intent from the client (SuitFlightInputPacket,
     * change-only): Sprint key = boost, Jump key = sneak+jump
     * hover cancel. Stored only - tickFlight re-validates
     * flying/worn/Power/water/passenger/mode every tick, so a
     * lying client gains nothing but the capped, drained
     * boost. A true is accepted only while actually
     * suit-flying + worn, so stale intent can never arm the
     * next flight; false (release/land) always lands.
     */
    public static void setFlightInput(ServerPlayer player,
                                      boolean boostHeld,
                                      boolean jumpHeld) {
        OmniCapability.get(player).ifPresent(data -> {
            boolean accept = data.suitFlying
                    && !data.suitSafeDescend
                    && wornDesign(data) != null;
            boolean was = data.suitBoostHeld;
            data.suitBoostHeld = boostHeld && accept;
            data.suitJumpHeld = jumpHeld && accept;
            // Dev22 no latch: release cuts boost momentum
            // to cruise speed immediately + sync flames off.
            if (was && !data.suitBoostHeld && data.suitFlying) {
                data.suitAfterburning = false;
                var vel = player.getDeltaMovement();
                double sp = vel.length();
                if (sp > 0.55) {
                    double f = 0.55 / sp;
                    player.setDeltaMovement(vel.x * f,
                            vel.y * f, vel.z * f);
                    player.hurtMarked = true;
                }
                syncSuit(player);
            }
        });
    }

    /**
     * Flight tick (from SuitPassives.tick): Power drain
     * hover ~10/s to fast ~25/s (+30/s afterburning),
     * same for every model (dev15, no design discount),
     * land/Power-empty/suit-off exits.
     *
     * Controls (owner correction 2026-12-25 18:29, replaces
     * pure-Shift boost): SPRINT key held = afterburner
     * toward the AIM/look vector including pitch (aim down
     * = dive, aim up = climb, level = cruise at up to
     * 1.6 b/t = 32 b/s); SNEAK key held = jet-controlled
     * descend/land (sink capped -0.35 b/t, -0.12 touchdown
     * flare near ground, horizontal brake damping, flame
     * flare; touchdown onGround exits flight, no fall
     * damage, no bounce). Sneak+jump cancels to hover;
     * Sprint+Sneak = brake wins, boost + extra drain off.
     * Jump ascend is vanilla flight steering. Sneak state
     * is server-observed; Sprint/Jump held arrive as
     * change-only intent (vanilla isSprinting needs forward
     * impulse, so it cannot report a pure Sprint hold).
     * Direction is recomputed from server look angles,
     * velocity smoothed + hard-capped in SuitFlightMath
     * and pushed with hurtMarked. Boost/brake start/stop
     * syncs to viewers (flames); plain flight never syncs
     * per tick.
     * @return true if still flying after this tick.
     */
    public static boolean tickFlight(ServerPlayer player,
                                     OmniData data,
                                     SuitDesign design) {
        if (!data.suitFlying) {
            if (data.suitAfterburning || data.suitBraking) {
                data.suitAfterburning = false;
                data.suitBraking = false;
                syncSuit(player);
            }
            data.suitBoostHeld = false;
            data.suitJumpHeld = false;
            return false;
        }
        if (design == null || player.isSpectator()
                || player.isPassenger() || player.isInWater()
                || data.totalSuitPower() <= 0f) {
            // Suit off / spectator / riding / splashed
            // down / dead Power: flight ends gently,
            // never a drop-death.
            stopFlight(player, data, true);
            syncSuit(player);
            return false;
        }
        // Authoritative state: while suit-flying, vanilla
        // abilities MUST say mayfly+flying. The vanilla
        // client double-tap toggles abilities.flying off
        // on its own (mayfly is on) - including ascend
        // taps with Sprint/Sneak held that are NOT a land
        // toggle - and without this re-assert the suit
        // stayed "flying" server-side while the player
        // fell. A real double-tap land sends the stop
        // packet too, so suitFlying is already false by
        // the time this would run.
        if (!player.getAbilities().mayfly
                || !player.getAbilities().flying) {
            player.getAbilities().mayfly = true;
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        }
        player.fallDistance = 0; // no fall damage in suit flight
        long ticksSinceStart = data.suitFlightStartTick < 0
                ? Long.MAX_VALUE
                : player.level().getGameTime()
                        - data.suitFlightStartTick;
        if (player.onGround() && !data.suitSafeDescend
                && !SuitFlightMath
                .sneakLandExitsFlight(true, ticksSinceStart,
                        data.suitFlightStartedGrounded,
                        player.isShiftKeyDown(),
                        data.suitBoostHeld)) {
            // dev24 sneak-only land: takeoff grace AND
            // afterburner/plain ground skim keep flying -
            // ground collision never false-lands. Gentle
            // lift only when not boosting (boost velocity
            // owns the vector while sprint held).
            if (!data.suitBoostHeld) {
                var vel = player.getDeltaMovement();
                if (vel.y < 0.18) {
                    player.setDeltaMovement(vel.x, 0.18,
                            vel.z);
                    player.hurtMarked = true;
                }
            }
        } else if (player.onGround()) {
            // Touchdown (sneak-land or plain): kill any sink
            // so the set-down never bounces or thuds through.
            var touchdown = player.getDeltaMovement();
            if (touchdown.y < 0) {
                player.setDeltaMovement(touchdown.x, 0,
                        touchdown.z);
            }
            stopFlight(player, data, false);
            // Land sound: client transition (SuitSounds).
            syncSuit(player);
            return false;
        }
        boolean braking = data.suitSafeDescend
                || SuitFlightMath.canDescend(
                player.isShiftKeyDown(), data.suitJumpHeld,
                data.suitFlying, data.isSuitWorn(),
                player.isInWater(), player.isPassenger(),
                player.isSpectator());
        boolean burning = !data.suitSafeDescend
                && SuitFlightMath.canAfterburn(
                data.suitBoostHeld, data.suitFlying,
                data.isSuitWorn(), data.totalSuitPower(),
                player.isInWater(), player.isPassenger(),
                player.isSpectator(),
                braking);
        if (burning) {
            double[] look = SuitFlightMath.lookVector(
                    player.getYRot(), player.getXRot());
            var vel = player.getDeltaMovement();
            double[] next = SuitFlightMath.boostVelocity(
                    new double[]{vel.x, vel.y, vel.z}, look);
            // Low condition (<15%): flight speed -20%.
            double boostMul = SuitWorkshop.flightSpeedMul(
                            SuitDesign.conditionFraction(
                                    data.suitHp, data.suitMaxHp));
            player.setDeltaMovement(next[0] * boostMul,
                    next[1], next[2] * boostMul);
            player.hurtMarked = true; // velocity packet to client
        } else if (braking) {
            // Jet descend/brake. Vanilla client sneak sink
            // still applies between velocity packets, so the
            // felt sink is a touch faster than the cap - still
            // gentle, and the flare target keeps touchdown soft.
            boolean nearGround = !player.level().noCollision(
                    player.getBoundingBox().move(0, -1.0, 0));
            var vel = player.getDeltaMovement();
            double[] next = SuitFlightMath.descendVelocity(
                    new double[]{vel.x, vel.y, vel.z}, nearGround);
            player.setDeltaMovement(next[0], next[1], next[2]);
            player.hurtMarked = true; // velocity packet to client
        }
        if (burning != data.suitAfterburning
                || braking != data.suitBraking) {
            data.suitAfterburning = burning;
            data.suitBraking = braking;
            syncSuit(player); // viewers: flame length/flare
        }
        double speed = player.getDeltaMovement().length() * 20.0;
        // Hover ~10/s, fast ~25/s, afterburning ~55/s
        // (starter 1600 = ~29s full boost, full 6400 =
        // ~116s; no per-design flight discount, dev15).
        // Low condition (<15%): Power drain +25%.
        float drainPerSecond = SuitFlightMath.drainPerSecond(
                speed, burning, 1f)
                * SuitWorkshop.powerDrainMul(
                        SuitDesign.conditionFraction(
                                data.suitHp, data.suitMaxHp))
                * SuitWorkshop.coreLinkDrainMul(data.powerId);
        data.spendSuitPower(drainPerSecond / 20f);
        if (data.totalSuitPower() <= 0f) {
            stopFlight(player, data, true);
            OmniLogic.sync(player);
            syncSuit(player);
            return false;
        }
        if ((player.tickCount + player.getId()) % 20 == 0) {
            SuitWorkshop.storeWorn(data); // built suit dust true
            OmniLogic.sync(player); // Power bar while flying
        }
        return true;
    }

    /** Login/respawn/dimension: suit state is in NBT; viewers
     *  get it via StartTracking, self via this + SyncData.
     *  Never assemble on login - start assembled. */
    public static void onJoin(ServerPlayer player) {
        OmniCapability.get(player).ifPresent(data -> {
            data.suitAssemblyStartTick = -1;
            data.hasFlyIn = false;
            data.suitFlying = false; // never log in flying
            data.suitFlightStartTick = -1;
            data.suitFlightStartedGrounded = false;
            data.suitAfterburning = false;
            data.suitBraking = false;
            data.suitSafeDescend = false;
            data.suitBoostHeld = false;
            data.suitJumpHeld = false;
            // dev34 audit: login/respawn/dimension must not
            // keep suit mayfly/flying (portal free-flight).
            if (!player.isSpectator() && !player.isCreative()
                    && (player.getAbilities().mayfly
                            || player.getAbilities().flying)) {
                player.getAbilities().flying = false;
                player.getAbilities().mayfly = false;
                player.onUpdateAbilities();
                if (!player.onGround()) {
                    player.addEffect(new net.minecraft.world.effect
                            .MobEffectInstance(net.minecraft.world.effect
                            .MobEffects.SLOW_FALLING, 60, 0, false, false));
                }
            }
            SuitPassives.refreshAttributes(player, data);
        });
        syncSuit(player);
        SuitWorkshop.sendSync(player); // built suits for Workshop
    }
}
