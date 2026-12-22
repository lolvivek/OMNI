package com.omni.client;

import com.omni.capability.OmniData;
import net.minecraft.nbt.CompoundTag;

/**
 * Client-side copy of your data, updated by SyncDataPacket.
 * No client-only imports here on purpose, so the network code can
 * reference it safely from common code.
 */
public final class ClientData {
    public static final OmniData DATA = new OmniData();

    private ClientData() {}

    public static void update(CompoundTag tag) {
        if (tag != null) DATA.deserializeNBT(tag);
    }
}
