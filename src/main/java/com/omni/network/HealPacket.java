package com.omni.network;

import com.omni.event.OmniLogic;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client -> server: "I pressed H (heal)". No payload - the server
 * checks the heal quest unlock, stamina and cooldown itself.
 */
public class HealPacket {
    public static void encode(HealPacket p, FriendlyByteBuf buf) {}

    public static HealPacket decode(FriendlyByteBuf buf) {
        return new HealPacket();
    }

    public static void handle(HealPacket p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) OmniLogic.heal(player);
        });
        ctx.get().setPacketHandled(true);
    }
}
