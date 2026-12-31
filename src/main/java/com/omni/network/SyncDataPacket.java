package com.omni.network;
import com.omni.client.ClientData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;
/** Server -> client: full copy of your data, for HUD + screen. */
public class SyncDataPacket {
    public final CompoundTag tag;
    public SyncDataPacket(CompoundTag tag) { this.tag = tag; }
    public static void encode(SyncDataPacket p, FriendlyByteBuf buf) { buf.writeNbt(p.tag); }
    public static SyncDataPacket decode(FriendlyByteBuf buf) { return new SyncDataPacket(buf.readNbt()); }
    public static void handle(SyncDataPacket p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(
                Dist.CLIENT, () -> () -> ClientData.update(p.tag)));
        ctx.get().setPacketHandled(true);
    }
}
