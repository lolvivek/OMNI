package com.omni.network;
import com.omni.event.OmniLogic;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;
/** Client -> server: spend/refund 1 stat point. stat: 0 Strength, 1 Speed, 2 Stamina, 3 Power, 4 HP add; 10-14 refund same stat; 9 respec. */
public class SpendStatPacket {
    public final int stat;
    public SpendStatPacket(int stat) { this.stat = stat; }
    public static void encode(SpendStatPacket p, FriendlyByteBuf buf) { buf.writeInt(p.stat); }
    public static SpendStatPacket decode(FriendlyByteBuf buf) { return new SpendStatPacket(buf.readInt()); }
    public static void handle(SpendStatPacket p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) OmniLogic.spendStat(player, p.stat);
        });
        ctx.get().setPacketHandled(true);
    }
}
