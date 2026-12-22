package com.omni.network;

import com.omni.event.OmniLogic;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client -> server: "I clicked Branch A/B in the skill tree".
 * Payload is just the branch (0 = A, 1 = B). The server validates
 * everything: current power, mastery 35+, not already chosen.
 * The choice is forever - the other branch locks permanently.
 */
public class ChooseBranchPacket {
    public final int branch; // 0 = A, 1 = B

    public ChooseBranchPacket(int branch) {
        this.branch = branch;
    }

    public static void encode(ChooseBranchPacket p, FriendlyByteBuf buf) {
        buf.writeVarInt(p.branch);
    }

    public static ChooseBranchPacket decode(FriendlyByteBuf buf) {
        return new ChooseBranchPacket(buf.readVarInt());
    }

    public static void handle(ChooseBranchPacket p,
                              Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) {
                OmniLogic.chooseBranch(player, p.branch == 0 ? "A" : "B");
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
