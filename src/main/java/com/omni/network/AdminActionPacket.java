package com.omni.network;

import com.omni.event.AdminLogic;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client -> server (v3.6.5): one admin panel click
 * (toggle a power / toggle cooldowns). The server
 * re-checks admin permission - client sends intent only.
 * Action ids live in AdminLogic.
 */
public class AdminActionPacket {
    public final int action;
    public final String text;

    public AdminActionPacket(int action, String text) {
        this.action = action;
        this.text = text == null ? "" : text;
    }

    public static void encode(AdminActionPacket p, FriendlyByteBuf buf) {
        buf.writeInt(p.action);
        buf.writeUtf(p.text);
    }

    public static AdminActionPacket decode(FriendlyByteBuf buf) {
        return new AdminActionPacket(buf.readInt(), buf.readUtf(64));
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
