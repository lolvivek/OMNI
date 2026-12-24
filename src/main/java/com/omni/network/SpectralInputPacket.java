package com.omni.network;

import com.omni.power.SpectralArsenal;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client -> server Spectral controls (v3.5.0):
 * 0 = attack press, 1 = use/right-click press,
 * 2 = use release, 3 = drop key. Server validates the
 * Spectral state (held spear / orbiting chakrams / hands);
 * otherwise this packet does nothing.
 */
public class SpectralInputPacket {
    public static final int ATTACK = 0;
    public static final int USE_PRESS = 1;
    public static final int USE_RELEASE = 2;
    public static final int DROP = 3;

    private final int action;

    public SpectralInputPacket(int action) { this.action = action; }

    public static void encode(SpectralInputPacket p, FriendlyByteBuf buf) {
        buf.writeVarInt(p.action);
    }

    public static SpectralInputPacket decode(FriendlyByteBuf buf) {
        return new SpectralInputPacket(buf.readVarInt());
    }

    public static void handle(SpectralInputPacket p,
                              Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) SpectralArsenal.input(player, p.action);
        });
        ctx.get().setPacketHandled(true);
    }
}
