package com.omni.network;

import com.omni.event.AdminLogic;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Client -> server (v3.6.4): one admin GUI click. The
 * server re-checks admin permission and validates every
 * value - the client only sends intent (action id + value).
 * Action ids live in AdminLogic.
 */
public class AdminActionPacket {
    public final UUID targetId;
    public final int action;
    public final int value;
    public final String text;

    public AdminActionPacket(UUID targetId, int action,
                             int value, String text) {
        this.targetId = targetId;
        this.action = action;
        this.value = value;
        this.text = text == null ? "" : text;
    }

    public static void encode(AdminActionPacket p, FriendlyByteBuf buf) {
        buf.writeUUID(p.targetId);
        buf.writeInt(p.action);
        buf.writeInt(p.value);
        buf.writeUtf(p.text);
    }

    public static AdminActionPacket decode(FriendlyByteBuf buf) {
        return new AdminActionPacket(buf.readUUID(), buf.readInt(),
                buf.readInt(), buf.readUtf());
    }

    public static void handle(AdminActionPacket p,
                              Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer admin = ctx.get().getSender();
            if (admin != null) AdminLogic.handle(admin, p);
        });
        ctx.get().setPacketHandled(true);
    }
}
