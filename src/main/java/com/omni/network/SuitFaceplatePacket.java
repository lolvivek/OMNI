package com.omni.network;

import com.omni.power.armor.SuitLogic;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.Supplier;

/**
 * Client -> server: "Sneak held + Jump pressed" faceplate
 * gesture intent (FaceplateCombo). No payload: each
 * packet is one physical press edge, so the server
 * flipping once per packet is exactly one toggle per
 * press and a fast repeat press toggles back even before
 * the previous sync lands (a desired-state payload read
 * from the client's stale copy would eat that repeat).
 * The server re-validates Battle/suit/spectator itself
 * (SuitLogic.toggleFaceplate) and syncs the result to
 * self + tracking players. Protocol 24 (appended id 24).
 */
public class SuitFaceplatePacket {
    public SuitFaceplatePacket() {}

    public static void encode(SuitFaceplatePacket p,
                              FriendlyByteBuf buf) {}

    public static SuitFaceplatePacket decode(FriendlyByteBuf buf) {
        return new SuitFaceplatePacket();
    }

    public static void handle(SuitFaceplatePacket p,
                              Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) {
                SuitLogic.toggleFaceplate(player);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
