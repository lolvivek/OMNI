package com.omni.network;

import com.omni.OmniMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

/** One channel, eleven packets. Protocol version must match client/server. */
public final class ModNetwork {
    private static final String PROTOCOL = "8"; // v2.7.0: Wings+SwitchPower packets removed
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
        CHANNEL.registerMessage(id++, CastAnimPacket.class,
                CastAnimPacket::encode, CastAnimPacket::decode, CastAnimPacket::handle);
        CHANNEL.registerMessage(id++, HealPacket.class,
                HealPacket::encode, HealPacket::decode, HealPacket::handle);
        CHANNEL.registerMessage(id++, ToggleModePacket.class,
                ToggleModePacket::encode, ToggleModePacket::decode, ToggleModePacket::handle);
        CHANNEL.registerMessage(id++, FormPacket.class,
                FormPacket::encode, FormPacket::decode, FormPacket::handle);
    }
}
