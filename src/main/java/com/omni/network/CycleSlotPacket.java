package com.omni.network;
import com.omni.event.OmniLogic;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;
/** Client -> server: "select move" - dir +1 = next (V/X/Down), -1 = previous (Z/Up). */
public class CycleSlotPacket {
    private final int dir;
    public CycleSlotPacket(int dir) { this.dir = dir < 0 ? -1 : 1; }
    public static void encode(CycleSlotPacket p, FriendlyByteBuf buf) { buf.writeByte(p.dir); }
    public static CycleSlotPacket decode(FriendlyByteBuf buf) { return new CycleSlotPacket(buf.readByte()); }
    public static void handle(CycleSlotPacket p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) OmniLogic.cycleSlot(player, p.dir);
        });
        ctx.get().setPacketHandled(true);
    }
}
