package com.omni.network;

import com.omni.OmniMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

/** One channel, six packets. Protocol version must match client/server. */
public final class ModNetwork {
    private static final String PROTOCOL = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(OmniMod.MODID, "main"),
            () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private static int id = 0;

    private ModNetwork() {}

    public static void register() {
        CHANNEL.registerMessage(id++, UseAbilityPacket.class,
                UseAbilityPacket::encode, UseAbilityPacket::decode, UseAbilityPacket::handle);
        CHANNEL.registerMessage(id++, CycleSlotPacket.class,
                CycleSlotPacket::encode, CycleSlotPacket::decode, CycleSlotPacket::handle);
        CHANNEL.registerMessage(id++, SpendStatPacket.class,
                SpendStatPacket::encode, SpendStatPacket::decode, SpendStatPacket::handle);
        CHANNEL.registerMessage(id++, SyncDataPacket.class,
                SyncDataPacket::encode, SyncDataPacket::decode, SyncDataPacket::handle);
        CHANNEL.registerMessage(id++, ShakePacket.class,
                ShakePacket::encode, ShakePacket::decode, ShakePacket::handle);
        CHANNEL.registerMessage(id++, EmitterPacket.class,
                EmitterPacket::encode, EmitterPacket::decode, EmitterPacket::handle);
    }
}
