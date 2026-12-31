package com.omni.client;

import com.omni.OmniMod;
import com.omni.item.SuitCoreItem;
import com.omni.power.armor.SuitDesign;
import com.omni.power.armor.SuitRenderContext;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * One GeoModel for all 30 models: the design being drawn
 * comes from SuitRenderContext (set by SuitLayer just before
 * the render call), so geo/texture switch per player without
 * 18 item/renderer pairs. Animation file is shared.
 * Assets contract: geo/suit/<id>.geo.json,
 * textures/entity/suit/<id>.png (+ <id>_glowmask.png for
 * AutoGlowingGeoLayer), animations/suit/suit.animation.json.
 * CLIENT ONLY.
 */
public class SuitGeoModel extends GeoModel<SuitCoreItem> {

    private static SuitDesign design() {
        // Fallback only if something renders the core item
        // outside SuitLayer (never in normal play): a real
        // design beats a missing-model crash/purple box.
        return SuitRenderContext.design != null
                ? SuitRenderContext.design : SuitDesign.MODEL22;
    }

    // Dev19: cached ResourceLocations (was new RL + string
    // concat per pass per player per frame).
    private static final java.util.Map<String, ResourceLocation>
            MODEL_RL = new java.util.HashMap<>();
    private static final java.util.Map<String, ResourceLocation>
            TEXTURE_RL = new java.util.HashMap<>();
    private static final ResourceLocation ANIM_RL =
            new ResourceLocation(OmniMod.MODID,
                    "animations/suit/suit.animation.json");

    @Override
    public ResourceLocation getModelResource(SuitCoreItem animatable) {
        return MODEL_RL.computeIfAbsent(design().id, id ->
                new ResourceLocation(OmniMod.MODID,
                        "geo/suit/" + id + ".geo.json"));
    }

    @Override
    public ResourceLocation getTextureResource(SuitCoreItem animatable) {
        String key = design().id
                + (SuitRenderContext.glowPass ? "_glow" : "");
        return TEXTURE_RL.computeIfAbsent(key, k ->
                new ResourceLocation(OmniMod.MODID,
                        "textures/entity/suit/" + design().id
                                + (k.endsWith("_glow")
                                        ? "_glowmask.png"
                                        : ".png")));
    }

    @Override
    public ResourceLocation getAnimationResource(SuitCoreItem animatable) {
        return ANIM_RL;
    }

    /** A missing bone in one suit model must not crash the
     *  client for everyone looking at that player. */
    @Override
    public boolean crashIfBoneMissing() {
        return false;
    }
}
