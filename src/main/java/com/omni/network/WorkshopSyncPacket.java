package com.omni.network;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Server -> owner client (Workshop stage 2, dev8,
 * protocol 19): the owner's built suits + locked suit id.
 * Sent on login, after every workshop mutation, on suit
 * destruction and on possession transfer. The client store
 * is client/WorkshopClientState (UI workstream); this
 * packet only carries the data: a CompoundTag with a
 * "builtSuits" ListTag of BuiltSuit tags, plus lockedId.
 * Dev12 item sources: the tag also carries "itemSources"
 * (ListTag of {id, ender, shulker, detail} for cost items
 * in the Ender Chest / Shulker Boxes - client merges its
 * live inventory count) and "creative" (costs free).
 * Wire shape unchanged, still protocol 22 (dev12).
 */
public class WorkshopSyncPacket {
    public final CompoundTag suits;
    public final String lockedId;

    public WorkshopSyncPacket(CompoundTag suits, String lockedId) {
        this.suits = suits == null ? new CompoundTag() : suits;
        this.lockedId = lockedId == null ? "" : lockedId;
    }

    public static void encode(WorkshopSyncPacket p,
                              FriendlyByteBuf buf) {
        buf.writeNbt(p.suits);
        buf.writeUtf(p.lockedId, 64);
    }

    public static WorkshopSyncPacket decode(FriendlyByteBuf buf) {
        CompoundTag suits = buf.readNbt();
        String lockedId = buf.readUtf(64);
        return new WorkshopSyncPacket(suits, lockedId);
    }

    public static void handle(WorkshopSyncPacket p,
                              Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(
                Dist.CLIENT,
                () -> () -> com.omni.client.WorkshopClientState
                        .apply(p.suits, p.lockedId)));
        ctx.get().setPacketHandled(true);
    }
}
