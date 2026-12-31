package com.omni.network;

import com.omni.power.armor.SuitLogic;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.Supplier;

/**
 * Client -> server: "I double-jumped" (universal suit
 * flight intent), carrying the DESIRED state: start=true
 * takeoff, start=false land. Desired-state, never a blind
 * toggle (dev12 flight fix): repeated/late packets are
 * server no-ops, so an extra tap while the takeoff sync
 * is in flight cannot toggle flight back off. Server
 * still validates Battle/suit/Power itself
 * (SuitLogic.setFlight + SuitFlightMath.flightBlock).
 * Protocol 23 (payload added; both sides same build).
 */
public class SuitFlightPacket {
    public final boolean start;

    public SuitFlightPacket(boolean start) {
        this.start = start;
    }

    public static void encode(SuitFlightPacket p,
                              FriendlyByteBuf buf) {
        buf.writeBoolean(p.start);
    }

    public static SuitFlightPacket decode(FriendlyByteBuf buf) {
        return new SuitFlightPacket(buf.readBoolean());
    }

    public static void handle(SuitFlightPacket p,
                              Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) {
                SuitLogic.setFlight(player, p.start);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
