package com.omni.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Server -> clients (tracking + self): this player is
 * STORM FLYING (TEMPEST slot 4, dev12). SyncDataPacket is
 * SELF-only, so other players need this for the hover/
 * bank pose; the caster reads remainingTicks for the HUD
 * timer and the held-key input gate. Sent on start, on
 * surge/brake transitions, on end (flying=false, pose
 * fades out client-side), and to each new viewer on
 * StartTracking. Never per tick. Visual state only -
 * flight itself is decided server-side in power/StormFly.
 * Appended id 25, protocol 26.
 */
public class StormFlySyncPacket {
    public final int entityId;
    public final boolean flying;
    /** Sprint surge toward aim (pose leans in). */
    public final boolean surging;
    /** Sneak descend/brake (pose opens up). */
    public final boolean braking;
    /** Flight ticks left at send time (HUD timer). */
    public final int remainingTicks;

    public StormFlySyncPacket(int entityId, boolean flying,
                              boolean surging, boolean braking,
                              int remainingTicks) {
        this.entityId = entityId;
        this.flying = flying;
        this.surging = surging;
        this.braking = braking;
        this.remainingTicks = remainingTicks;
    }

    public static void encode(StormFlySyncPacket p,
                              FriendlyByteBuf buf) {
        buf.writeVarInt(p.entityId);
        buf.writeBoolean(p.flying);
        buf.writeBoolean(p.surging);
        buf.writeBoolean(p.braking);
        buf.writeVarInt(p.remainingTicks);
    }

    public static StormFlySyncPacket decode(FriendlyByteBuf buf) {
        return new StormFlySyncPacket(buf.readVarInt(),
                buf.readBoolean(), buf.readBoolean(),
                buf.readBoolean(), buf.readVarInt());
    }

    public static void handle(StormFlySyncPacket p,
                              Supplier<NetworkEvent.Context> ctx) {
        // DistExecutor: StormFlyClient never loads on a server.
        ctx.get().enqueueWork(() -> DistExecutor
                .unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                        com.omni.client.StormFlyClient.update(
                                p.entityId, p.flying, p.surging,
                                p.braking, p.remainingTicks)));
        ctx.get().setPacketHandled(true);
    }
}
