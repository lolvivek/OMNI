package com.omni;

import com.omni.capability.OmniCapability;
import com.omni.client.ClientSetup;
import com.omni.item.CatalystItem;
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
 * Awakened - a random superpower awakens when a hit drops you to 3 hearts or less.
 * Original code written for learning / personal use.
 */
@Mod(OmniMod.MODID)
public class OmniMod {
    public static final String MODID = "omni";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MODID);

    /** Right-click to reroll your awakened power (mastery per power is kept). */
    public static final RegistryObject<Item> CATALYST = ITEMS.register("catalyst",
            () -> new CatalystItem(new Item.Properties().stacksTo(16)));

    public OmniMod() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(modBus);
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
        }
    }
}
