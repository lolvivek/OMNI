package com.omni.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Server -> unlocking client ONLY (dev48): a Main Power
 * was just granted or awakened. Carries just the power
 * id; the client plays that power's unique cinematic
 * awakening notification (AwakeningNotifications).
 * No chat declaration, no keybinding text, no broadcast,
 * other players never see it.
 */
public class PowerRevealPacket {
    public final String powerId;

    public PowerRevealPacket(String powerId) {
        this.powerId = powerId;
    }

    public static void encode(PowerRevealPacket p,
                              FriendlyByteBuf buf) {
buf.writeUtf(p.powerId, 64);
    }

    public static PowerRevealPacket decode(FriendlyByteBuf buf) {
return new PowerRevealPacket(buf.readUtf(64));
    }

    public static void handle(PowerRevealPacket p,
                              Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(
                Dist.CLIENT,
                () -> () -> com.omni.client.PowerRevealHud.show(
                        p.powerId)));
        ctx.get().setPacketHandled(true);
    }
}
