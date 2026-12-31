package com.omni.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Server -> tracking clients + self: suit visual effect.
 * Kind 0 = visor flicker (thunder charge / overload): the
 * glow pass strobes for ~12 ticks so everyone sees the core
 * take the strike. Visual only, no state.
 */
public class SuitFxPacket {
    public static final int VISOR_FLICKER = 0;

    public final int entityId;
    public final int kind;

    public SuitFxPacket(int entityId, int kind) {
        this.entityId = entityId;
        this.kind = kind;
    }

    public static void encode(SuitFxPacket p, FriendlyByteBuf buf) {
        buf.writeVarInt(p.entityId);
        buf.writeVarInt(p.kind);
    }

    public static SuitFxPacket decode(FriendlyByteBuf buf) {
        return new SuitFxPacket(buf.readVarInt(), buf.readVarInt());
    }

    public static void handle(SuitFxPacket p,
                              Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.omni.client.SuitClientState
                        .startFlicker(p.entityId)));
        ctx.get().setPacketHandled(true);
    }
}
