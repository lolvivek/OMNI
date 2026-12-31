package com.omni;

import com.omni.capability.OmniCapability;
import com.omni.client.ClientSetup;
import com.omni.network.ModNetwork;
import com.mojang.logging.LogUtils;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.slf4j.Logger;

/**
 * Omni - survive near death, awaken 1 of 8 Main Powers
 * (rare cause-based Awakening), cast bare-handed.
 * Scrolls deleted entirely in v3.6.4 (owner).
 * Original code written for learning / personal use.
 */
@Mod(OmniMod.MODID)
public class OmniMod {
    public static final String MODID = "omni";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final DeferredRegister<net.minecraft.world.level.block.Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, MODID);

    /** Invisible redstone source for the Storm chunk connection. */
    public static final RegistryObject<net.minecraft.world.level.block.Block> STORM_CHARGE =
            BLOCKS.register("storm_charge", () ->
                    new com.omni.block.StormChargeBlock(
                            net.minecraft.world.level.block.state.BlockBehaviour
                                    .Properties.of()
                                    .noCollission()
                                    .instabreak()
                                    .noLootTable()
                                    .lightLevel(s -> 0)
                                    .replaceable()));

    public static final DeferredRegister<net.minecraft.world.entity.EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MODID);

    /** Frost ice-crystal model entity (shard projectile + spikes). */
    public static final RegistryObject<net.minecraft.world.entity.EntityType<com.omni.entity.IceCrystalEntity>> ICE_CRYSTAL =
            ENTITIES.register("ice_crystal", () ->
                    net.minecraft.world.entity.EntityType.Builder
                            .<com.omni.entity.IceCrystalEntity>of(
                                    com.omni.entity.IceCrystalEntity::new,
                                    net.minecraft.world.entity.MobCategory.MISC)
                            .sized(0.6f, 0.6f)
                            .clientTrackingRange(64)
                            .updateInterval(1)
                            .noSave()
                            .build("ice_crystal"));

    /** Thrown held weapon in thunder (v3.5.0, Storm slot 2). */
    public static final RegistryObject<net.minecraft.world.entity.EntityType<com.omni.entity.ThunderWeaponEntity>> THUNDER_WEAPON =
            ENTITIES.register("thunder_weapon", () ->
                    net.minecraft.world.entity.EntityType.Builder
                            .<com.omni.entity.ThunderWeaponEntity>of(
                                    com.omni.entity.ThunderWeaponEntity::new,
                                    net.minecraft.world.entity.MobCategory.MISC)
                            .sized(0.7f, 0.7f)
                            .clientTrackingRange(96)
                            .updateInterval(1)
                            .noSave()
                            .build("thunder_weapon"));

    /** Wood model entity (vine arm / root column / poison flower). */
    public static final RegistryObject<net.minecraft.world.entity.EntityType<com.omni.entity.WoodModelEntity>> WOOD_MODEL =
            ENTITIES.register("wood_model", () ->
                    net.minecraft.world.entity.EntityType.Builder
                            .<com.omni.entity.WoodModelEntity>of(
                                    com.omni.entity.WoodModelEntity::new,
                                    net.minecraft.world.entity.MobCategory.MISC)
                            .sized(0.6f, 0.6f)
                            .clientTrackingRange(64)
                            .updateInterval(1)
                            .noSave()
                            .build("wood_model"));

    /** Spectral weapon models (v3.4.0: sword/spear/chakram/etc). */
    public static final RegistryObject<net.minecraft.world.entity.EntityType<com.omni.entity.SpectralModelEntity>> SPECTRAL_MODEL =
            ENTITIES.register("spectral_model", () ->
                    net.minecraft.world.entity.EntityType.Builder
                            .<com.omni.entity.SpectralModelEntity>of(
                                    com.omni.entity.SpectralModelEntity::new,
                                    net.minecraft.world.entity.MobCategory.MISC)
                            .sized(0.8f, 0.8f)
                            .clientTrackingRange(80)
                            .updateInterval(1)
                            .noSave()
                            .build("spectral_model"));

    public static final DeferredRegister<net.minecraft.world.item.Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MODID);

    /** Hidden render-only GeoItem for the suit renderer
     *  (armor stage 1). Never given to players: no creative
     *  tab, recipe or loot. See item/SuitCoreItem. */
    public static final RegistryObject<com.omni.item.SuitCoreItem> SUIT_CORE =
            ITEMS.register("suit_core", com.omni.item.SuitCoreItem::new);

    /** Physical built suit (Workshop stage 2): BuiltSuit in
     *  NBT, drop/give/trade/stand display. No recipe, no
     *  creative tab - suits come from the Workshop only.
     *  See item/SuitItem. */
    public static final RegistryObject<com.omni.item.SuitItem> SUIT_ITEM =
            ITEMS.register("suit_item", com.omni.item.SuitItem::new);

    public OmniMod() {
        OmniConfig.register();
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        com.omni.registry.ModParticles.TYPES.register(modBus);
        com.omni.registry.ModSounds.SOUNDS.register(modBus);
        modBus.addListener(OmniCapability::register);
        ModNetwork.register();

        // Client-only stuff (keybinds, HUD, screen) must never load on a server.
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientSetup.init(modBus));
    }

}
