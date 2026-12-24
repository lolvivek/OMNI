package com.omni.network;

import com.omni.power.BoulderThrow;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client -> server: "I pressed the attack button (left
 * click)". If a Boulder is floating beside the player,
 * throw it toward the crosshair. Server validates the
 * hold state; otherwise this packet does nothing.
 * No stamina: the throw was paid at pickup.
 */
public class BoulderThrowPacket {
    public static void encode(BoulderThrowPacket p, FriendlyByteBuf buf) {}

    public static BoulderThrowPacket decode(FriendlyByteBuf buf) {
        return new BoulderThrowPacket();
    }

    public static void handle(BoulderThrowPacket p,
                              Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null && BoulderThrow.isHolding(player)) {
                BoulderThrow.throwHeld(player);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
