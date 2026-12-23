package com.omni.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server -> clients: this player is / is not in Warden form. */
public class FormPacket {
    public final int entityId;
    public final boolean form;

    public FormPacket(int entityId, boolean form) {
        this.entityId = entityId;
        this.form = form;
    }

    public static void encode(FormPacket p, FriendlyByteBuf buf) {
        buf.writeVarInt(p.entityId);
        buf.writeBoolean(p.form);
    }

    public static FormPacket decode(FriendlyByteBuf buf) {
        return new FormPacket(buf.readVarInt(), buf.readBoolean());
    }

    public static void handle(FormPacket p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.omni.client.WardenClient.update(p.entityId, p.form)));
        ctx.get().setPacketHandled(true);
    }
}
