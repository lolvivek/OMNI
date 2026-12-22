package com.omni.network;
import com.omni.event.OmniLogic;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;
/** Client -> server: "I pressed V, cycle my ability slot". */
public class CycleSlotPacket {
    public CycleSlotPacket() {}
    public static void encode(CycleSlotPacket p, FriendlyByteBuf buf) {}
    public static CycleSlotPacket decode(FriendlyByteBuf buf) { return new CycleSlotPacket(); }
    public static void handle(CycleSlotPacket p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) OmniLogic.cycleSlot(player);
        });
        ctx.get().setPacketHandled(true);
    }
}
