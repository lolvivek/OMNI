package com.omni.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Server -> clients (tracking + self): this player's suit
 * view state. SyncDataPacket is SELF-only (HUD/screen), so
 * other players need this to see your suit. Sent on suit
 * set, Battle toggle, faceplate change, afterburner/brake
 * start/stop, login/respawn/dimension change, and to each
 * new viewer on StartTracking.
 * Assembly start is a server game tick; clients compare it
 * with their level game time (kept in sync by vanilla).
 */
public class SuitSyncPacket {
    public final int entityId;
    public final String suitId;        // "" = no locked suit
    public final boolean worn;         // locked + Battle mode
    public final boolean faceplateOpen;
    public final long assemblyStartTick; // -1 = assembled
    public final boolean flying; // universal suit flight
    public final boolean afterburning; // Sprint boost (long flames)
    // Sneak descend/brake (flame flare). Appended in the
    // same unreleased dev protocol 18 as SuitFlightInputPacket.
    public final boolean braking;
    // Fly-in origin (dev8, protocol 19): where the suit
    // travels FROM when Battle starts - the armor stand it
    // was displayed on. hasFlyIn=false = assemble in place,
    // plates converging onto the body (dev21 QA: the old
    // above/behind storage origin floated the torso over
    // the player's head, so it is gone). flyInStartTick is the server game tick the
    // fly-in began (normally == assemblyStartTick); clients
    // stamp their own clock on receipt like assembly, the
    // server value only identifies a new fly-in.
    // Suit condition (dev12, protocol 22): locked suit's
    // persistent HP + last hit for the HUD situation feed.
    // suitMaxHp 0 = no locked suit. lastDamageTick is the
    // server game tick of that hit (-1 = none); clients
    // stamp their own clock on a changed tick for age.
    public final float suitHp;
    public final float suitMaxHp;
    public final String lastDamageLabel; // "" = none
    public final long lastDamageTick;
    public final double flyInX;
    public final double flyInY;
    public final double flyInZ;
    public final long flyInStartTick;
    public final boolean hasFlyIn;

    public SuitSyncPacket(int entityId, String suitId, boolean worn,
                          boolean faceplateOpen, long assemblyStartTick,
                          boolean flying, boolean afterburning,
                          boolean braking,
                          double flyInX, double flyInY, double flyInZ,
                          long flyInStartTick, boolean hasFlyIn,
                          float suitHp, float suitMaxHp,
                          String lastDamageLabel,
                          long lastDamageTick) {
        this.entityId = entityId;
        this.suitId = suitId == null ? "" : suitId;
        this.worn = worn;
        this.faceplateOpen = faceplateOpen;
        this.assemblyStartTick = assemblyStartTick;
        this.flying = flying;
        this.afterburning = afterburning;
        this.braking = braking;
        this.flyInX = flyInX;
        this.flyInY = flyInY;
        this.flyInZ = flyInZ;
        this.flyInStartTick = flyInStartTick;
        this.hasFlyIn = hasFlyIn;
        this.suitHp = suitHp;
        this.suitMaxHp = suitMaxHp;
        this.lastDamageLabel = lastDamageLabel == null
                ? "" : lastDamageLabel;
        this.lastDamageTick = lastDamageTick;
    }

    /** Fly-in, no condition (defaults 0/0/""/-1). Kept so
     *  existing send sites compile; SuitLogic.packet uses
     *  the full constructor. */
    public SuitSyncPacket(int entityId, String suitId, boolean worn,
                          boolean faceplateOpen, long assemblyStartTick,
                          boolean flying, boolean afterburning,
                          boolean braking,
                          double flyInX, double flyInY, double flyInZ,
                          long flyInStartTick, boolean hasFlyIn) {
        this(entityId, suitId, worn, faceplateOpen,
                assemblyStartTick, flying, afterburning, braking,
                flyInX, flyInY, flyInZ, flyInStartTick, hasFlyIn,
                0f, 0f, "", -1);
    }

    /** No fly-in (assemble in place). Kept so existing send
     *  sites compile until the backend passes the transient
     *  OmniData fly-in fields through the full constructor. */
    public SuitSyncPacket(int entityId, String suitId, boolean worn,
                          boolean faceplateOpen, long assemblyStartTick,
                          boolean flying, boolean afterburning,
                          boolean braking) {
        this(entityId, suitId, worn, faceplateOpen,
                assemblyStartTick, flying, afterburning, braking,
                0, 0, 0, -1, false);
    }

    public static void encode(SuitSyncPacket p, FriendlyByteBuf buf) {
        buf.writeVarInt(p.entityId);
        buf.writeUtf(p.suitId, 32);
        buf.writeBoolean(p.worn);
        buf.writeBoolean(p.faceplateOpen);
        buf.writeLong(p.assemblyStartTick);
        buf.writeBoolean(p.flying);
        buf.writeBoolean(p.afterburning);
        buf.writeBoolean(p.braking);
        buf.writeDouble(p.flyInX);
        buf.writeDouble(p.flyInY);
        buf.writeDouble(p.flyInZ);
        buf.writeLong(p.flyInStartTick);
        buf.writeBoolean(p.hasFlyIn);
        buf.writeFloat(p.suitHp);
        buf.writeFloat(p.suitMaxHp);
        buf.writeUtf(p.lastDamageLabel, 32);
        buf.writeLong(p.lastDamageTick);
    }

    public static SuitSyncPacket decode(FriendlyByteBuf buf) {
        return new SuitSyncPacket(buf.readVarInt(), buf.readUtf(32),
                buf.readBoolean(), buf.readBoolean(), buf.readLong(),
                buf.readBoolean(), buf.readBoolean(),
                buf.readBoolean(),
                buf.readDouble(), buf.readDouble(),
                buf.readDouble(), buf.readLong(),
                buf.readBoolean(),
                buf.readFloat(), buf.readFloat(),
                buf.readUtf(32), buf.readLong());
    }

    public static void handle(SuitSyncPacket p,
                              Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.omni.client.SuitClientState.update(p)));
        ctx.get().setPacketHandled(true);
    }
}
