package com.omni.item;

import com.omni.power.armor.SuitAnimations;
import net.minecraft.world.item.Item;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Hidden render-only item (omni:suit_core). The suit is NOT
 * inventory armor - players never hold, craft or equip this.
 * It exists because GeckoLib's GeoArmorRenderer animates a
 * GeoItem, and an UNREGISTERED Item cannot be created safely
 * in 1.20.1 (Item's constructor makes an intrusive registry
 * holder; creating one after registry freeze throws, and an
 * unregistered holder makes freeze() itself throw). So the
 * one shared animatable is a properly registered item that
 * is never given out: no creative tab, no recipe, no loot.
 * SuitLayer renders it on the player in Battle mode; which
 * design it draws comes from SuitRenderContext.
 *
 * Per-player animation state: GeoArmorRenderer.getInstanceId
 * derives the instance from the rendered entity (our stack
 * has no GeckoLib id NBT), and the singleton cache keeps one
 * AnimatableManager per instance id - so two suited players
 * animate independently.
 */
public class SuitCoreItem extends Item implements GeoItem {
    private final AnimatableInstanceCache cache =
            GeckoLibUtil.createInstanceCache(this);

    public SuitCoreItem() {
        super(new Item.Properties().stacksTo(1));
    }

    @Override
    public void registerControllers(
            AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(SuitAnimations.mainController(this),
                SuitAnimations.faceplateController(this),
                SuitAnimations.castController(this));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
