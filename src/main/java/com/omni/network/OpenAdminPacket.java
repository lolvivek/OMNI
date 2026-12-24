package com.omni.network;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Server -> client (v3.6.4): open / refresh the admin GUI
 * with a snapshot of the TARGET player's OmniData (the
 * admin's own ClientData is untouched) + online player
 * names for the target selector.
 */
public class OpenAdminPacket {
    public final UUID targetId;
    public final String targetName;
    public final CompoundTag tag;
    public final String onlineNames; // newline separated

    public OpenAdminPacket(UUID targetId, String targetName,
                           CompoundTag tag, String onlineNames) {
        this.targetId = targetId;
        this.targetName = targetName;
        this.tag = tag;
        this.onlineNames = onlineNames;
    }

    public static void encode(OpenAdminPacket p, FriendlyByteBuf buf) {
        buf.writeUUID(p.targetId);
        buf.writeUtf(p.targetName);
        buf.writeNbt(p.tag);
        buf.writeUtf(p.onlineNames);
    }

    public static OpenAdminPacket decode(FriendlyByteBuf buf) {
        return new OpenAdminPacket(buf.readUUID(), buf.readUtf(),
                buf.readNbt(), buf.readUtf());
    }

    public static void handle(OpenAdminPacket p,
                              Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(
                Dist.CLIENT, () -> () ->
                        com.omni.client.AdminScreen.openOrUpdate(p)));
        ctx.get().setPacketHandled(true);
    }
}
