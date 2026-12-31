package com.omni.network;

import com.omni.OmniMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

/** One channel. Protocol version must match client/server.
 *  Packet ids are append-only: never reorder registrations. */
public final class ModNetwork {
    private static final String PROTOCOL = "31"; // dev48 cinematic awakening notifications (PowerRevealPacket carries power id): same jar both sides enforced; was 30 dev47 power reveal (PowerRevealPacket id 27, screen-only name, no chat): same jar both sides enforced; was 29 dev46 owner MP fixes (Spectral ult enemy-aim + Blink ground-slide): same jar both sides enforced; was 28 dev34 packet directions (PLAY_TO_SERVER/PLAY_TO_CLIENT on every registration); was 27 dev15 hidden abilities wheel: WheelActionPacket appended id 26 (LEAVE_SUIT/FACEPLATE, server-validated worn suit); was 26 dev12 Storm Fly: StormFlySyncPacket appended id 25 (TEMPEST slot 4 flight pose/timer sync); was 25 dev12 universal 5 stats: SpendStatPacket ids remapped (0 Strength 1 Speed 2 Stamina 3 Power 4 HP, 10-14 refund) + SyncDataPacket NBT statSchema 2; was 24 dev12 faceplate fix: SuitFaceplatePacket appended id 24 (sneak+jump gesture); was 23 dev12 flight fix: SuitFlightPacket +start boolean (desired state, not toggle); was 22 dev12 suit condition + item sources: SuitSyncPacket + suitHp/suitMaxHp/lastDamageLabel/lastDamageTick, WorkshopActionPacket REPAIR 8 / REFRESH 9 / SAVE_DRAFT 10, WorkshopSyncPacket tag + itemSources/creative/draft; was 21 dev9 TITANFIST, GeckoLib required (both sides must run the same dev build)
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(OmniMod.MODID, "main"),
            () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private static int id = 0;

    // Dev34 audit: every packet declares its direction, so
    // a client can never send a server->client packet (or
    // vice versa) into the wrong handler.
    private static final java.util.Optional<NetworkDirection>
            TO_SERVER = java.util.Optional.of(
                    NetworkDirection.PLAY_TO_SERVER);
    private static final java.util.Optional<NetworkDirection>
            TO_CLIENT = java.util.Optional.of(
                    NetworkDirection.PLAY_TO_CLIENT);

    private ModNetwork() {}

    public static void register() {
        CHANNEL.registerMessage(id++, UseAbilityPacket.class,
                UseAbilityPacket::encode, UseAbilityPacket::decode, UseAbilityPacket::handle, TO_SERVER);
        CHANNEL.registerMessage(id++, CycleSlotPacket.class,
                CycleSlotPacket::encode, CycleSlotPacket::decode, CycleSlotPacket::handle, TO_SERVER);
        CHANNEL.registerMessage(id++, SpendStatPacket.class,
                SpendStatPacket::encode, SpendStatPacket::decode, SpendStatPacket::handle, TO_SERVER);
        CHANNEL.registerMessage(id++, SyncDataPacket.class,
                SyncDataPacket::encode, SyncDataPacket::decode, SyncDataPacket::handle, TO_CLIENT);
        CHANNEL.registerMessage(id++, ShakePacket.class,
                ShakePacket::encode, ShakePacket::decode, ShakePacket::handle, TO_CLIENT);
        CHANNEL.registerMessage(id++, EmitterPacket.class,
                EmitterPacket::encode, EmitterPacket::decode, EmitterPacket::handle, TO_CLIENT);
        CHANNEL.registerMessage(id++, CastAnimPacket.class,
                CastAnimPacket::encode, CastAnimPacket::decode, CastAnimPacket::handle, TO_CLIENT);
        CHANNEL.registerMessage(id++, HealPacket.class,
                HealPacket::encode, HealPacket::decode, HealPacket::handle, TO_SERVER);
        CHANNEL.registerMessage(id++, ToggleModePacket.class,
                ToggleModePacket::encode, ToggleModePacket::decode, ToggleModePacket::handle, TO_SERVER);
        CHANNEL.registerMessage(id++, FormPacket.class,
                FormPacket::encode, FormPacket::decode, FormPacket::handle, TO_CLIENT);
        CHANNEL.registerMessage(id++, CastReleasePacket.class,
                CastReleasePacket::encode, CastReleasePacket::decode,
                CastReleasePacket::handle, TO_SERVER);
        CHANNEL.registerMessage(id++, BoulderThrowPacket.class,
                BoulderThrowPacket::encode, BoulderThrowPacket::decode,
                BoulderThrowPacket::handle, TO_SERVER);
        CHANNEL.registerMessage(id++, SpectralInputPacket.class,
                SpectralInputPacket::encode, SpectralInputPacket::decode,
                SpectralInputPacket::handle, TO_SERVER);
        CHANNEL.registerMessage(id++, OpenAdminPacket.class,
                OpenAdminPacket::encode, OpenAdminPacket::decode,
                OpenAdminPacket::handle, TO_CLIENT);
        CHANNEL.registerMessage(id++, AdminActionPacket.class,
                AdminActionPacket::encode, AdminActionPacket::decode,
                AdminActionPacket::handle, TO_SERVER);
        CHANNEL.registerMessage(id++, SuitSyncPacket.class,
                SuitSyncPacket::encode, SuitSyncPacket::decode,
                SuitSyncPacket::handle, TO_CLIENT);
        CHANNEL.registerMessage(id++, SuitFlightPacket.class,
                SuitFlightPacket::encode, SuitFlightPacket::decode,
                SuitFlightPacket::handle, TO_SERVER);
        CHANNEL.registerMessage(id++, SuitCastAnimPacket.class,
                SuitCastAnimPacket::encode, SuitCastAnimPacket::decode,
                SuitCastAnimPacket::handle, TO_CLIENT);
        CHANNEL.registerMessage(id++, SuitFxPacket.class,
                SuitFxPacket::encode, SuitFxPacket::decode,
                SuitFxPacket::handle, TO_CLIENT);
        CHANNEL.registerMessage(id++, SuitFlightInputPacket.class,
                SuitFlightInputPacket::encode,
                SuitFlightInputPacket::decode,
                SuitFlightInputPacket::handle, TO_SERVER);
        // dev8 Workshop stage 2 (appended, ids 20-21).
        CHANNEL.registerMessage(id++, WorkshopActionPacket.class,
                WorkshopActionPacket::encode,
                WorkshopActionPacket::decode,
                WorkshopActionPacket::handle, TO_SERVER);
        CHANNEL.registerMessage(id++, WorkshopSyncPacket.class,
                WorkshopSyncPacket::encode,
                WorkshopSyncPacket::decode,
                WorkshopSyncPacket::handle, TO_CLIENT);
        // dev9 HEARTWOOD clear-builds (appended, id 22).
        CHANNEL.registerMessage(id++, ClearWoodBuildPacket.class,
                ClearWoodBuildPacket::encode,
                ClearWoodBuildPacket::decode,
                ClearWoodBuildPacket::handle, TO_SERVER);
        // dev9 TITANFIST ground repair (appended, id 23).
        CHANNEL.registerMessage(id++, RepairGroundPacket.class,
                RepairGroundPacket::encode,
                RepairGroundPacket::decode,
                RepairGroundPacket::handle, TO_SERVER);
        // dev12 faceplate gesture (appended, id 24).
        CHANNEL.registerMessage(id++, SuitFaceplatePacket.class,
                SuitFaceplatePacket::encode,
                SuitFaceplatePacket::decode,
                SuitFaceplatePacket::handle, TO_SERVER);
        // dev12 Storm Fly (appended, id 25).
        CHANNEL.registerMessage(id++, StormFlySyncPacket.class,
                StormFlySyncPacket::encode,
                StormFlySyncPacket::decode,
                StormFlySyncPacket::handle, TO_CLIENT);
        // dev15 hidden abilities wheel (appended, id 26).
        CHANNEL.registerMessage(id++, WheelActionPacket.class,
                WheelActionPacket::encode,
                WheelActionPacket::decode,
                WheelActionPacket::handle, TO_SERVER);
        // dev47 power reveal (appended, id 27): screen-only
        // power name on grant/awakening, zero chat text.
        CHANNEL.registerMessage(id++, PowerRevealPacket.class,
                PowerRevealPacket::encode,
                PowerRevealPacket::decode,
                PowerRevealPacket::handle, TO_CLIENT);
    }
}
