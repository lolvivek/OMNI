package com.omni.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Server -> tracking clients + self: play a suit cast
 * animation category on this player. Sent AFTER the server
 * effect already happened (cast response instant, animation
 * is visual only and never delays gameplay).
 */
public class SuitCastAnimPacket {
    public final int entityId;
    public final int categoryOrdinal;
    /** Which universal ability cast (SuitAbility ordinal,
     *  -1 = unknown): per-ability pose identity. */
    public final int abilityOrdinal;
    /** Hold/channel ticks after the click clip reaches
     *  its brace frame (missiles/twin): 0 = click only. */
    public final int holdTicks;

    public SuitCastAnimPacket(int entityId, int categoryOrdinal) {
        this(entityId, categoryOrdinal, -1, 0);
    }

    public SuitCastAnimPacket(int entityId, int categoryOrdinal,
                              int abilityOrdinal, int holdTicks) {
        this.entityId = entityId;
        this.categoryOrdinal = categoryOrdinal;
        this.abilityOrdinal = abilityOrdinal;
        this.holdTicks = holdTicks;
    }

    public static void encode(SuitCastAnimPacket p, FriendlyByteBuf buf) {
        buf.writeVarInt(p.entityId);
        buf.writeVarInt(p.categoryOrdinal);
        buf.writeVarInt(p.abilityOrdinal);
        buf.writeVarInt(p.holdTicks);
    }

    public static SuitCastAnimPacket decode(FriendlyByteBuf buf) {
        return new SuitCastAnimPacket(buf.readVarInt(), buf.readVarInt(),
                buf.readVarInt(), buf.readVarInt());
    }

    public static void handle(SuitCastAnimPacket p,
                              Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.omni.client.SuitPoseClient.startCast(
                        p.entityId, p.categoryOrdinal,
                        p.abilityOrdinal, p.holdTicks)));
        ctx.get().setPacketHandled(true);
    }
}
