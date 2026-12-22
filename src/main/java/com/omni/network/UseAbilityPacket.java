package com.omni.network;
import com.omni.event.OmniLogic;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;
/** Client -> server: "I pressed R". Server decides if it actually fires. */
public class UseAbilityPacket {
    public UseAbilityPacket() {}
    public static void encode(UseAbilityPacket p, FriendlyByteBuf buf) {}
    public static UseAbilityPacket decode(FriendlyByteBuf buf) { return new UseAbilityPacket(); }
    public static void handle(UseAbilityPacket p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) OmniLogic.useSelectedAbility(player);
        });
        ctx.get().setPacketHandled(true);
    }
}
