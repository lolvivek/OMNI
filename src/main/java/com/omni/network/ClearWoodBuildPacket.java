package com.omni.network;

import com.omni.power.WoodBuild;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client -> server (dev9, protocol 20): K-menu "Clear my
 * builds" confirmed. Carries NO values on purpose - power
 * (HEARTWOOD only), radius (WoodBuild.CLEAR_RADIUS) and
 * ownership (caller's own OmniData.buildPieces) are all
 * decided and validated server-side in
 * WoodBuild.clearNearby, so a forged packet can only ever
 * clear the sender's own structures near the sender.
 */
public class ClearWoodBuildPacket {
    public ClearWoodBuildPacket() {}

    public static void encode(ClearWoodBuildPacket p,
                              FriendlyByteBuf buf) {}

    public static ClearWoodBuildPacket decode(FriendlyByteBuf buf) {
        return new ClearWoodBuildPacket();
    }

    public static void handle(ClearWoodBuildPacket p,
                              Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) WoodBuild.clearNearby(player);
        });
        ctx.get().setPacketHandled(true);
    }
}
