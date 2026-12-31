package com.omni.client;

import com.omni.OmniMod;
import com.omni.item.SuitCoreItem;
import com.omni.power.armor.SuitDesign;
import com.omni.power.armor.SuitRenderContext;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import software.bernie.geckolib.renderer.GeoArmorRenderer;

/**
 * Full-body suit renderer: GeckoLib's GeoArmorRenderer does
 * the hard part (armor bones follow the vanilla player
 * model's head/body/arms/legs, incl. cast poses written back
 * by CastLayer), but normally it draws ONE equipment slot's
 * bones per render. The suit is one piece, not four armor
 * items, so applyBoneVisibilityBySlot is overridden to show
 * every bone in a single render - no 4x animation processing,
 * no seams between separately-rendered pieces.
 *
 * Glow: SuitLayer runs a second pass with the
 * <texture>_glowmask.png texture (visor/core/trim) through
 * this same renderer; getRenderType swaps in GlowType
 * (eyes shader, LEQUAL) during that pass - see its comment
 * for the measured root-cause chain. Dead ends: GeckoLib
 * AutoGlowingGeoLayer (black visor holes), vanilla
 * RenderType.eyes (EQUAL depth), entity shaders (diffuse
 * cap), FULL_SKY packedLight (dark at night).
 * Distance-culled + flicker-strobed via
 * SuitRenderContext.glowVisible.
 * CLIENT ONLY.
 */
public class SuitArmorRenderer extends GeoArmorRenderer<SuitCoreItem> {

    public SuitArmorRenderer() {
        super(new SuitGeoModel());
        // No GeoRenderLayer glow: it never drew in night proof.
        // SuitLayer runs a second fullbright glowmask pass.
    }

    /** Glow pass texture switch at the renderer level (the
     *  GeoModel-level switch alone did not take in proof). */
    @Override
    public ResourceLocation getTextureLocation(SuitCoreItem animatable) {
        if (SuitRenderContext.glowPass) {
            SuitDesign design = SuitRenderContext.design != null
                    ? SuitRenderContext.design : SuitDesign.MODEL22;
            return new ResourceLocation(OmniMod.MODID,
                    "textures/entity/suit/" + design.id
                            + "_glowmask.png");
        }
        return super.getTextureLocation(animatable);
    }

    /** Glow pass render type: custom eyes-shader type (see
     *  GlowType). Root cause chain, measured in night proof:
     *  (1) old packedLight literal 15728640 = FULL_SKY
     *  (block 0), whose lightmap column is dark at night -
     *  dim grey visor/core. (2) Even FULL_BRIGHT and
     *  entityTranslucentEmissive cap front faces at ~51%
     *  (white core 131/255) because every entity shader
     *  multiplies by minecraft_mix_light directional diffuse
     *  (ambient 0.4); side faces hit full 255. The eyes
     *  shader has neither lightmap nor diffuse, so the
     *  glowmask draws at full texture brightness. Vanilla
     *  RenderType.eyes itself fails here only on its EQUAL
     *  depth test vs the proud 1.012 shell; GlowType keeps
     *  the shader and uses LEQUAL. */
    @Override
    public net.minecraft.client.renderer.RenderType getRenderType(
            SuitCoreItem animatable, ResourceLocation texture,
            net.minecraft.client.renderer.MultiBufferSource bufferSource,
            float partialTick) {
        if (SuitRenderContext.glowPass) {
            return GlowType.of(texture);
        }
        return super.getRenderType(animatable, texture,
                bufferSource, partialTick);
    }

    /** Eyes shader + translucent blending (glowmask alpha 0
     *  = invisible, alpha 1 = full-bright glow replacing the
     *  base pixel) + LEQUAL depth + no depth write + no
     *  cull/lightmap/overlay. Subclass only to reach the
     *  protected RenderStateShard constants. Cached per
     *  texture: a fresh RenderType per frame would leak
     *  buffers in the BufferSource. */
    private static final class GlowType
            extends net.minecraft.client.renderer.RenderType {
        private static final java.util.Map<ResourceLocation,
                net.minecraft.client.renderer.RenderType> CACHE =
                new java.util.concurrent.ConcurrentHashMap<>();

        private GlowType() {
            super("omni_suit_glow",
                    com.mojang.blaze3d.vertex.DefaultVertexFormat
                            .NEW_ENTITY,
                    com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS,
                    256, false, true, () -> {}, () -> {});
        }

        static net.minecraft.client.renderer.RenderType of(
                ResourceLocation texture) {
            return CACHE.computeIfAbsent(texture, tex -> create(
                    "omni_suit_glow",
                    com.mojang.blaze3d.vertex.DefaultVertexFormat
                            .NEW_ENTITY,
                    com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS,
                    256, false, true,
                    CompositeState.builder()
                            .setShaderState(RENDERTYPE_EYES_SHADER)
                            .setTextureState(new TextureStateShard(
                                    tex, false, false))
                            .setTransparencyState(
                                    TRANSLUCENT_TRANSPARENCY)
                            .setDepthTestState(LEQUAL_DEPTH_TEST)
                            .setCullState(NO_CULL)
                            .setLightmapState(NO_LIGHTMAP)
                            .setOverlayState(NO_OVERLAY)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)));
        }
    }

    @Override
    protected void applyBoneVisibilityBySlot(EquipmentSlot slot) {
        // Whole suit, every time (see class comment). Bones
        // were grabbed in preRender before this is called;
        // setAllBonesVisible null-checks each bone, and child
        // bones (faceplate, pods, wings) follow their parent.
        setAllBonesVisible(true);
    }

}
