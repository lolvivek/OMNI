package com.omni.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Server -> client (v3.6.5): open / refresh the admin
 * panel. disabledMask bit i = power i (COMMAND_NAMES
 * order) is disabled for new awakenings.
 */
public class OpenAdminPacket {
    public final int disabledMask;
    public final boolean cooldownsEnabled;

    public OpenAdminPacket(int disabledMask, boolean cooldownsEnabled) {
        this.disabledMask = disabledMask;
        this.cooldownsEnabled = cooldownsEnabled;
    }

    public static void encode(OpenAdminPacket p, FriendlyByteBuf buf) {
        buf.writeInt(p.disabledMask);
        buf.writeBoolean(p.cooldownsEnabled);
    }

    public static OpenAdminPacket decode(FriendlyByteBuf buf) {
        return new OpenAdminPacket(buf.readInt(), buf.readBoolean());
    }

    public static void handle(OpenAdminPacket p,
                              Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(
                Dist.CLIENT, () -> () ->
                        com.omni.client.AdminScreen.openOrUpdate(p)));
        ctx.get().setPacketHandled(true);
    }
}
