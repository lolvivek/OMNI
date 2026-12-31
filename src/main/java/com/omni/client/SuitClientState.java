package com.omni.client;

import com.omni.network.SuitSyncPacket;
import com.omni.power.armor.SuitAssemblyVisibility;
import com.omni.power.armor.SuitDesign;
import com.omni.power.armor.SuitFlyInMath;
import com.omni.power.armor.SuitRenderContext;

import java.util.HashMap;
import java.util.Map;

/**
 * Client view of every player's suit (from SuitSyncPacket).
 * Keyed by entity id; entries are overwritten on every sync
 * and simply stop being drawn when worn=false, so a stale
 * entry for a departed player is harmless (ids are reused
 * only with a fresh sync from StartTracking/login).
 * CLIENT ONLY (packet handler reaches it via DistExecutor).
 */
public final class SuitClientState {
    private SuitClientState() {}

    public static final class View {
        public SuitDesign design;
        public boolean worn;
        public boolean faceplateOpen;
        public boolean faceplateTouched;
        /** CLIENT tick assembly started (stamped when the
         *  worn sync lands, dev4 proof fix - see update). */
        public long assemblyStartTick = -1;
        /** Last assemblyStartTick the SERVER sent; only used
         *  to detect a NEW assembly, never for age maths:
         *  client/server gameTime skew under load put the
         *  skin-hide age ~20t ahead of the clip in proof
         *  (torso/arms invisible, head+boots only). */
        public long serverAssemblyStartTick = Long.MIN_VALUE;
        /** Client game tick the suit started folding away
         *  (left Battle), -1 = not folding. The layer keeps
         *  drawing the folding clip for FOLDING_TICKS. */
        public long foldStartTick = -1;
        public boolean flying;
        /** Sprint afterburner on (server-synced): SuitLayer
         *  draws the long/bright flame cone + sparks. */
        public boolean afterburning;
        /** Sneak descend/brake on (server-synced): SuitLayer
         *  draws the wide/down flame flare. */
        public boolean braking;
        /** Client tick the thunder visor flicker ends. */
        public long flickerEndTick = -1;
        /** Fly-in origin (world feet position the suit
         *  travels from), valid only when hasFlyIn. Set on
         *  the new-assembly sync, kept through repeat syncs
         *  of the same assembly even if the backend clears
         *  its transient fields early - cancelling mid-flight
         *  would teleport the suit onto the body. */
        public boolean hasFlyIn;
        public double flyInX;
        public double flyInY;
        public double flyInZ;
        /** CLIENT tick the fly-in started (same stamp as
         *  assemblyStartTick); serverFlyInStartTick is the
         *  server value, kept for identification only. */
        public long flyInStartTick = -1;
        public long serverFlyInStartTick = -1;
        /** Suit condition (dev12 SuitSyncPacket): locked
         *  suit HP/max (max 0 = none) + last hit label and
         *  its SERVER game tick (-1 = none). Stored for
         *  every player; the HUD reads the local statics
         *  below (fed from the local player's packet). */
        public float suitHp = 0f;
        public float suitMaxHp = 0f;
        public String lastDamageLabel = "";
        public long lastDamageTick = -1;
    }

    private static final Map<Integer, View> VIEWS = new HashMap<>();

    // ---------- local player's suit condition (dev12) ----------
    // Filled by the suit-condition sync (workstream A packet
    // handler); read by VisorHud's condition bar + situation
    // feed. LOCAL PLAYER ONLY - other players' suit HP is
    // never shown, so this is deliberately not per-View.
    // suitMaxHp <= 0 = not synced yet (HUD shows 100%).
    public static float suitHp = -1f;
    public static float suitMaxHp = 0f;
    /** Last damage source label, e.g. "Zombie", "Fall". */
    public static String lastDamageLabel = "";
    /** Epoch millis (System.currentTimeMillis) of that hit;
     *  the HUD fades the feed line ~6s after it. */
    public static long lastDamageAtMs = 0L;
    /** Last server damage tick already fed to the HUD, so
     *  repeat syncs (flight/faceplate) never re-stamp the
     *  feed line's age. */
    private static long lastDamageServerTick = -1;

    public static float suitHp() { return suitHp; }

    public static float suitMaxHp() { return suitMaxHp; }

    public static String lastDamageLabel() {
        return lastDamageLabel == null ? "" : lastDamageLabel;
    }

    public static long lastDamageAtMs() { return lastDamageAtMs; }

    /** Packet entry point: suit HP/max for the local player. */
    public static void updateSuitCondition(float hp, float maxHp) {
        suitHp = hp;
        suitMaxHp = maxHp;
    }

    /** Packet entry point: a hit landed on the local suit. */
    public static void recordSuitDamage(String label, long atMs) {
        lastDamageLabel = label == null ? "" : label;
        lastDamageAtMs = atMs > 0 ? atMs
                : System.currentTimeMillis();
    }

    /** Suit off / respawn / logout: back to unsynced. */
    public static void clearSuitCondition() {
        suitHp = -1f;
        suitMaxHp = 0f;
        lastDamageLabel = "";
        lastDamageAtMs = 0L;
        lastDamageServerTick = -1;
    }

    public static void update(SuitSyncPacket p) {
        View view = VIEWS.computeIfAbsent(p.entityId, id -> new View());
        SuitDesign design = SuitDesign.byId(p.suitId);
        // Broken suit in a sync (condition 0 with a real
        // max, DEFECT2): never render it worn or folding,
        // whatever the worn flag says - destruction drops
        // the model/visor/HUD in the same tick, no B press
        // and no stale last-synced condition.
        boolean brokenSync = p.suitMaxHp > 0f
                && p.suitHp <= 0f;
        boolean worn = p.worn && !brokenSync;
        if (view.design != design) {
            // New suit: faceplate history resets with it.
            view.faceplateTouched = false;
        }
        if (view.worn && worn
                && view.faceplateOpen != p.faceplateOpen) {
            view.faceplateTouched = true;
        }
        if (!worn) view.faceplateTouched = false;
        if (view.worn && !worn && !brokenSync && design != null
                && view.design == design) {
            var mc = net.minecraft.client.Minecraft.getInstance();
            view.foldStartTick = mc.level != null
                    ? mc.level.getGameTime() : -1;
        }
        if (worn || brokenSync) view.foldStartTick = -1;
        // New assembly = worn sync with a start tick we have
        // not seen (Battle toggle, suit set in Battle, first
        // sight). Stamp the CLIENT clock now: the clip starts
        // on the next render, so skin-hide age and clip agree
        // exactly, whatever the server clock is doing. Repeat
        // syncs (faceplate/flight/reload) carry the same
        // server start and never restamp. Start -1 = already
        // assembled (login), age reads assembled.
        boolean newAssembly = worn && design != null
                && p.assemblyStartTick >= 0
                && (!view.worn
                    || view.serverAssemblyStartTick
                            != p.assemblyStartTick);
        view.serverAssemblyStartTick = p.assemblyStartTick;
        if (newAssembly) {
            var mc = net.minecraft.client.Minecraft.getInstance();
            view.assemblyStartTick = mc.level != null
                    ? mc.level.getGameTime() : -1;
        } else if (!worn || p.assemblyStartTick < 0) {
            view.assemblyStartTick = -1;
        }
        // Fly-in: capture origin only on the new-assembly
        // sync (a late viewer arriving mid-assembly gets
        // assembled/in-place, never a suit flying from a
        // stand that is already empty). Non-finite origin =
        // corrupt data, assemble in place. Leaving Battle or
        // a fresh assembly without fly-in clears it.
        if (newAssembly && p.hasFlyIn
                && Double.isFinite(p.flyInX)
                && Double.isFinite(p.flyInY)
                && Double.isFinite(p.flyInZ)) {
            view.hasFlyIn = true;
            view.flyInX = p.flyInX;
            view.flyInY = p.flyInY;
            view.flyInZ = p.flyInZ;
            view.flyInStartTick = view.assemblyStartTick;
            view.serverFlyInStartTick = p.flyInStartTick;
        } else if (newAssembly || !worn) {
            view.hasFlyIn = false;
            view.flyInStartTick = -1;
            view.serverFlyInStartTick = -1;
        }
        view.suitHp = p.suitHp;
        view.suitMaxHp = p.suitMaxHp;
        view.lastDamageLabel = p.lastDamageLabel;
        view.lastDamageTick = p.lastDamageTick;
        // Local player: feed the HUD condition statics.
        var mcLocal = net.minecraft.client.Minecraft.getInstance();
        if (mcLocal.player != null
                && mcLocal.player.getId() == p.entityId) {
            if (brokenSync || design == null) {
                clearSuitCondition();
            } else if (p.suitMaxHp > 0f) {
                updateSuitCondition(p.suitHp, p.suitMaxHp);
            }
            if (p.lastDamageTick >= 0
                    && p.lastDamageTick != lastDamageServerTick
                    && !p.lastDamageLabel.isEmpty()) {
                lastDamageServerTick = p.lastDamageTick;
                recordSuitDamage(p.lastDamageLabel,
                        System.currentTimeMillis());
            }
        }
        view.design = brokenSync ? null : design;
        view.worn = worn && design != null;
        view.faceplateOpen = p.faceplateOpen;
        view.flying = p.flying && view.worn;
        view.afterburning = p.afterburning && view.flying;
        view.braking = p.braking && view.flying;
    }

    // Workshop previews do NOT come through here any
    // more (dev9 fix): SuitPreviewRenderer draws the geo
    // suit standalone, so no preview override ever
    // presents the local player as suited and world
    // rendering behind the screen is never affected.

    public static View view(int entityId) {
        return VIEWS.get(entityId);
    }

    public static boolean isFlying(int entityId) {
        View view = view(entityId);
        if (view != null) return view.flying && view.worn;
        var mc = net.minecraft.client.Minecraft.getInstance();
        // Self fallback before the first sync: abilities
        // only count in survival - in creative vanilla
        // flight is on without any suit flight, and
        // reading it as suit flight broke the double-jump
        // toggle there. The server syncs on login and on
        // every flight change, so this window is tiny.
        return mc.player != null && mc.player.getId() == entityId
                && ClientData.DATA.canUseSuitAbilities()
                && !mc.player.isCreative()
                && mc.player.getAbilities().flying;
    }

    /** Sprint afterburner on for this player? Self fallback:
     *  Sprint key held (and Sneak not braking) while
     *  suit-flying with Power to burn (mirrors the server
     *  gate; the synced flag wins once a SuitSyncPacket has
     *  landed). */
    public static boolean isAfterburning(int entityId) {
        View view = view(entityId);
        if (view != null) return view.afterburning && view.worn;
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc.player != null && mc.player.getId() == entityId
                && isFlying(entityId)
                && mc.options.keySprint.isDown()
                && !mc.options.keyShift.isDown()
                && ClientData.DATA.totalSuitPower() > 5f;
    }

    /** Sneak descend/brake on for this player? Self fallback:
     *  Sneak held without Jump while suit-flying (mirrors
     *  the server gate; synced flag wins once landed). */
    public static boolean isBraking(int entityId) {
        View view = view(entityId);
        if (view != null) return view.braking && view.worn;
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc.player != null && mc.player.getId() == entityId
                && isFlying(entityId)
                && mc.options.keyShift.isDown()
                && !mc.options.keyJump.isDown();
    }

    /** Faceplate open for this player? (head visibility:
     *  face shows only when open, helmet covers it closed) */
    public static boolean isFaceplateOpen(int entityId) {
        View view = view(entityId);
        if (view != null && view.worn) return view.faceplateOpen;
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc.player != null && mc.player.getId() == entityId
                && ClientData.DATA.faceplateOpen;
    }

    /** Thunder charge/overload: strobe the glow pass. */
    public static void startFlicker(int entityId) {
        View view = VIEWS.computeIfAbsent(entityId, id -> new View());
        var mc = net.minecraft.client.Minecraft.getInstance();
        view.flickerEndTick = (mc.level != null
                ? mc.level.getGameTime() : 0) + 12;
    }

    /** True during the flicker's dark phase (2-tick strobe). */
    public static boolean flickerDark(int entityId) {
        View view = VIEWS.get(entityId);
        if (view == null || view.flickerEndTick < 0) return false;
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level == null) return false;
        long now = mc.level.getGameTime();
        return now < view.flickerEndTick && (now / 2) % 2 == 0;
    }

    /**
     * Ticks since this player's assembly started;
     * Long.MAX_VALUE = fully assembled. THE one computation
     * shared by SuitLayer (which clip to play) and the skin
     * hiding (ClientSetup/CastLayer via bodyPartVisible) so
     * the clip and the body can never disagree - the dev3
     * invisible-suit-up bug was the body hiding on isWorn
     * while the clip was still flying plates in.
     * Server/client game time are kept in sync by vanilla;
     * a stale start (viewer arrived late) reads assembled.
     * No view yet (self fallback before the first
     * SuitSyncPacket): assembled age, but bodyPartVisible
     * fails VISIBLE and SuitLayer draws no suit in that
     * window (dev4 proof: the old assembled fallback
     * flashed the full suit for a frame at B, then the
     * clip restarted from tiny plates).
     */
    public static long assemblyAgeTicks(int entityId) {
        View view = view(entityId);
        if (view == null || view.assemblyStartTick < 0) {
            return Long.MAX_VALUE;
        }
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level == null) return Long.MAX_VALUE;
        long age = mc.level.getGameTime() - view.assemblyStartTick;
        if (age < 0) return 0; // tiny clock skew: just started
        return age > SuitRenderContext.ASSEMBLY_TICKS + 100
                ? Long.MAX_VALUE : age;
    }

    /** Ticks since folding started, -1 = not folding. */
    public static long foldAgeTicks(int entityId) {
        View view = view(entityId);
        if (view == null || view.worn || view.foldStartTick < 0) {
            return -1;
        }
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level == null) return -1;
        return Math.max(0,
                mc.level.getGameTime() - view.foldStartTick);
    }

    /** Folding clip still playing for this player? */
    public static boolean isFolding(int entityId) {
        long age = foldAgeTicks(entityId);
        return age >= 0 && age < SuitRenderContext.FOLDING_TICKS;
    }

    /** Wearable-armor suit (MODEL22 hero) worn/folding?
     *  Base player parts stay rendered (never invisible),
     *  but skin overlay layers (hat/jacket/sleeves/pants,
     *  inflated past the suit underlayer) must not draw or
     *  player skin leaks through the armor (dev39). */
    public static boolean wearableSuitActive(int entityId) {
        View v = view(entityId);
        return v != null && v.design != null
                && v.design.wearableLayer()
                && (v.worn || isFolding(entityId));
    }

    /**
     * Should this vanilla body part draw right now?
     * Not suited (incl. fold finished) = always yes.
     * Assembling = yes until that part's plate locks;
     * folding = yes from the tick its plate starts leaving;
     * assembled = no, except head with faceplate open.
     * Thresholds: SuitAssemblyVisibility (clip keyframes).
     */
    public static boolean bodyPartVisible(int entityId,
            SuitAssemblyVisibility.Part part) {
        // Dev38/39 wearable hero (MODEL22): the player is
        // NEVER hidden. The full suit underlayer + plates
        // draw over the visible body in assembly, worn,
        // folding and flight; skin must not leak through
        // joints/gaps (dev39 owner correction).
        View v = view(entityId);
        if (v != null && v.design != null
                && v.design.wearableLayer()
                && (v.worn || isFolding(entityId))) {
            return true;
        }
        var mc0 = net.minecraft.client.Minecraft.getInstance();
        if (v == null && mc0.player != null
                && mc0.player.getId() == entityId
                && ClientData.DATA.canUseSuitAbilities()) {
            SuitDesign locked = SuitDesign.byId(
                    ClientData.DATA.lockedSuit);
            if (locked != null && locked.wearableLayer()) {
                return true;
            }
        }
        // No sync view yet: fail visible (never invisible).
        if (view(entityId) == null) return true;
        if (!isWorn(entityId)) return true;
        // Fly-in travel: the suit is still on its way from
        // the stand/storage, so NO body part may hide yet -
        // the assembly lock ticks would otherwise erase the
        // body while its plates are metres away (invisible
        // gap). On arrival (FLY_IN_TICKS) the per-part locks
        // below take over; most plates are already locked by
        // then and cover the body they replace.
        if (flyInInProgress(entityId)) return true;
        return SuitAssemblyVisibility.bodyVisible(part,
                assemblyAgeTicks(entityId),
                isFolding(entityId),
                foldAgeTicks(entityId),
                isFaceplateOpen(entityId));
    }

    /** Suit still travelling from its fly-in origin?
     *  Tick-granular (body visibility); SuitLayer uses the
     *  fractional age for the smooth travel offset and
     *  reaches the player exactly at FLY_IN_TICKS. */
    public static boolean flyInInProgress(int entityId) {
        View view = VIEWS.get(entityId);
        return view != null && view.worn && view.hasFlyIn
                && view.flyInStartTick >= 0
                && assemblyAgeTicks(entityId)
                        < SuitFlyInMath.FLY_IN_TICKS;
    }

    /** Is this player currently showing a suit? (armor hiding) */
    public static boolean isWorn(int entityId) {
        View view = view(entityId);
        if (view != null) {
            // Worn, or still folding away (keep vanilla armor
            // hidden until the plates are gone; the BODY
            // reappears per-part via bodyPartVisible).
            return view.worn || isFolding(entityId);
        }
        // Self fallback before the first SuitSyncPacket lands:
        // our own data already syncs via SyncDataPacket.
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc.player != null && mc.player.getId() == entityId
                && ClientData.DATA.canUseSuitAbilities()
                && SuitDesign.byId(ClientData.DATA.lockedSuit) != null;
    }
}
