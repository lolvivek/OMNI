package com.omni.network;

import com.omni.event.OmniLogic;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client -> server hold-to-heal (v3.5.0): true = H pressed
 * (start channel), false = H released (stop instantly).
 * Server checks quest unlock, stamina and lockout itself.
 */
public class HealPacket {
    private final boolean holding;
    public HealPacket(boolean holding) { this.holding = holding; }

    public static void encode(HealPacket p, FriendlyByteBuf buf) {
        buf.writeBoolean(p.holding);
    }

    public static HealPacket decode(FriendlyByteBuf buf) {
        return new HealPacket(buf.readBoolean());
    }

    public static void handle(HealPacket p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) OmniLogic.healChannel(player, p.holding);
        });
        ctx.get().setPacketHandled(true);
    }
}
