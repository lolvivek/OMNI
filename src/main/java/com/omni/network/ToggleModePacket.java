package com.omni.network;

import com.omni.event.OmniLogic;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client -> server: "I pressed B (Battle/Normal mode toggle)".
 * No payload - the server flips the mode, rescales HP, and checks
 * the anti-abuse cooldown itself.
 */
public class ToggleModePacket {
    public static void encode(ToggleModePacket p, FriendlyByteBuf buf) {}

    public static ToggleModePacket decode(FriendlyByteBuf buf) {
        return new ToggleModePacket();
    }

    public static void handle(ToggleModePacket p,
                              Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) OmniLogic.toggleMode(player);
        });
        ctx.get().setPacketHandled(true);
    }
}
