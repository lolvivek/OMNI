package com.omni.network;

import com.omni.power.WoodWhip;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client -> server: "I released the cast key" (Wood Whip
 * hold controls: release throws the grabbed target /
 * detaches the grapple). Server validates hold state.
 */
public class CastReleasePacket {
    public final boolean jumpLaunch;
    public CastReleasePacket() { this(false); }
    public CastReleasePacket(boolean jumpLaunch) {
        this.jumpLaunch = jumpLaunch;
    }
    public static void encode(CastReleasePacket p, FriendlyByteBuf buf) {
        buf.writeBoolean(p.jumpLaunch);
    }
    public static CastReleasePacket decode(FriendlyByteBuf buf) {
        return new CastReleasePacket(buf.readBoolean());
    }

    public static void handle(CastReleasePacket p,
                              Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) WoodWhip.release(player, true, p.jumpLaunch);
        });
        ctx.get().setPacketHandled(true);
    }
}
