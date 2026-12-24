package com.omni;

import com.omni.capability.OmniCapability;
import com.omni.client.ClientSetup;
import com.omni.item.CatalystItem;
import com.omni.item.PowerScrollItem;
import com.omni.network.ModNetwork;
import com.mojang.logging.LogUtils;
import net.minecraft.world.item.Item;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.slf4j.Logger;

/**
 * Omni - learn superpowers from Power Scrolls (chests, mob drops,
 * crafting), switch learned powers with G, cast bare-handed.
 * Original code written for learning / personal use.
 */
@Mod(OmniMod.MODID)
public class OmniMod {
    public static final String MODID = "omni";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MODID);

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

    /** Crafting ingredient for Power Scrolls (no longer rerolls). */
    public static final RegistryObject<Item> CATALYST = ITEMS.register("catalyst",
            () -> new CatalystItem(new Item.Properties().stacksTo(16)));

    /** Power Scrolls: right-click to learn that power (only way). */
    public static final RegistryObject<Item> EMBERHEART_SCROLL = ITEMS.register(
            "emberheart_scroll",
            () -> new PowerScrollItem(new Item.Properties().stacksTo(16), "emberheart"));
    public static final RegistryObject<Item> STORMBORN_SCROLL = ITEMS.register(
            "stormborn_scroll",
            () -> new PowerScrollItem(new Item.Properties().stacksTo(16), "stormborn"));
    public static final RegistryObject<Item> VOIDWALKER_SCROLL = ITEMS.register(
            "voidwalker_scroll",
            () -> new PowerScrollItem(new Item.Properties().stacksTo(16), "voidwalker"));
    public static final RegistryObject<Item> STONEFIST_SCROLL = ITEMS.register(
            "stonefist_scroll",
            () -> new PowerScrollItem(new Item.Properties().stacksTo(16), "stonefist"));

    public static final RegistryObject<Item> WARDEN_SCROLL = ITEMS.register(
            "warden_scroll",
            () -> new PowerScrollItem(new Item.Properties().stacksTo(16), "warden"));

    public static final RegistryObject<Item> FROST_SCROLL = ITEMS.register(
            "frost_scroll",
            () -> new PowerScrollItem(new Item.Properties().stacksTo(16), "frost"));

    public static final RegistryObject<Item> WOOD_SCROLL = ITEMS.register(
            "wood_scroll",
            () -> new PowerScrollItem(new Item.Properties().stacksTo(16), "wood"));

    public static final RegistryObject<Item> SPECTRAL_SCROLL = ITEMS.register(
            "spectral_scroll",
            () -> new PowerScrollItem(new Item.Properties().stacksTo(16), "spectral"));



    public OmniMod() {
        OmniConfig.register();
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(modBus);
        BLOCKS.register(modBus);
        ENTITIES.register(modBus);
        com.omni.registry.ModParticles.TYPES.register(modBus);
        modBus.addListener(this::addCreativeTabItems);
        modBus.addListener(OmniCapability::register);
        ModNetwork.register();

        // Client-only stuff (keybinds, HUD, screen) must never load on a server.
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientSetup.init(modBus));
    }

    private void addCreativeTabItems(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().location().getPath().equals("ingredients")) {
            event.accept(CATALYST);
            event.accept(EMBERHEART_SCROLL);
            event.accept(STORMBORN_SCROLL);
            event.accept(VOIDWALKER_SCROLL);
            event.accept(STONEFIST_SCROLL);
            event.accept(WARDEN_SCROLL);
            event.accept(FROST_SCROLL);
            event.accept(WOOD_SCROLL);
            event.accept(SPECTRAL_SCROLL);
        }
    }
}
