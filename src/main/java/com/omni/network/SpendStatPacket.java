package com.omni.network;
import com.omni.event.OmniLogic;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;
/** Client -> server: spend 1 stat point. stat: 0 Vigor 1 Endurance 2 Regen 3 Power 4 Strength 5 Dexterity add, 10-15 refund same stat, 9 respec. */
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
