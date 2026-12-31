package com.omni.network;

import com.omni.power.GroundRepair;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client -> server (dev9, protocol 21): K-menu "Repair
 * ground" pressed (TITANFIST). Carries NO values on
 * purpose - power, radius, stamina, cooldown and which
 * blocks come back are all decided and validated
 * server-side in GroundRepair.repair, so a forged packet
 * can only ever repair destroyed ground near the sender,
 * at the sender's stamina cost.
 */
public class RepairGroundPacket {
    public RepairGroundPacket() {}

    public static void encode(RepairGroundPacket p,
                              FriendlyByteBuf buf) {}

    public static RepairGroundPacket decode(FriendlyByteBuf buf) {
        return new RepairGroundPacket();
    }

    public static void handle(RepairGroundPacket p,
                              Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) GroundRepair.repair(player);
        });
        ctx.get().setPacketHandled(true);
    }
}
