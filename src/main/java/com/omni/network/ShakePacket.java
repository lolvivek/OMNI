package com.omni.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Server -> client: screen shake + FOV kick for big abilities.
 * The server decides when/how hard; the client only renders it.
 */
public class ShakePacket {
    public final float intensity;   // degrees of camera jitter at peak
    public final float fovKick;     // extra FOV degrees at peak
    public final int durationTicks;

    public ShakePacket(float intensity, float fovKick, int durationTicks) {
        this.intensity = intensity;
        this.fovKick = fovKick;
        this.durationTicks = durationTicks;
    }

    public static void encode(ShakePacket p, FriendlyByteBuf buf) {
        buf.writeFloat(p.intensity);
        buf.writeFloat(p.fovKick);
        buf.writeVarInt(p.durationTicks);
    }

    public static ShakePacket decode(FriendlyByteBuf buf) {
        return new ShakePacket(buf.readFloat(), buf.readFloat(), buf.readVarInt());
    }

    public static void handle(ShakePacket p, Supplier<NetworkEvent.Context> ctx) {
        // DistExecutor: ClientFx (client-only) is never loaded on a server.
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.omni.client.ClientFx.shake(
                        p.intensity, p.fovKick, p.durationTicks)));
        ctx.get().setPacketHandled(true);
    }
}
