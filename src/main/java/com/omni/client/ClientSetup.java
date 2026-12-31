package com.omni.client;

import com.omni.OmniMod;
import com.omni.capability.OmniData;
import com.omni.network.CycleSlotPacket;
import com.omni.network.HealPacket;
import com.omni.network.ToggleModePacket;
import com.omni.network.ModNetwork;
import com.omni.network.UseAbilityPacket;
import com.omni.power.Ability;
import com.omni.power.Power;
import com.omni.power.Powers;
import com.omni.power.armor.SuitAssemblyVisibility.Part;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import org.lwjgl.glfw.GLFW;

/** Keybinds (cast, Z/X + arrows + V select, stats/heal/battle; no power switch - Main Power is permanent) + compact stamina HUD. Client only. */
public class ClientSetup {
    public static final KeyMapping USE_ABILITY = new KeyMapping(
            "key.omni.use_ability", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_R, "key.categories.omni");
    public static final KeyMapping CYCLE_SLOT = new KeyMapping(
            "key.omni.cycle_slot", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_V, "key.categories.omni");
    // v2.7.0 move selection up/down. Forge allows one default key
    // per binding, so Z/X and the arrow keys are separate (all
    // rebindable in Controls > Omni).
    public static final KeyMapping PREV_SLOT = new KeyMapping(
            "key.omni.prev_slot", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_Z, "key.categories.omni");
    public static final KeyMapping NEXT_SLOT = new KeyMapping(
            "key.omni.next_slot", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_X, "key.categories.omni");
    public static final KeyMapping PREV_SLOT_ALT = new KeyMapping(
            "key.omni.prev_slot_alt", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_UP, "key.categories.omni");
    public static final KeyMapping NEXT_SLOT_ALT = new KeyMapping(
            "key.omni.next_slot_alt", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_DOWN, "key.categories.omni");
    public static final KeyMapping OPEN_SCREEN = new KeyMapping(
            "key.omni.open_screen", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_K, "key.categories.omni");
    public static final KeyMapping HEAL = new KeyMapping(
            "key.omni.heal", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_H, "key.categories.omni");
    public static final KeyMapping TOGGLE_MODE = new KeyMapping(
            "key.omni.toggle_mode", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_B, "key.categories.omni");
    // Hidden abilities radial wheel (dev15): hold + aim +
    // release, or tap + click (WheelScreen). Opens only
    // when the current state has wheel entries (today: a
    // worn ARCHEART suit - Leave Suit / Faceplate).
    public static final KeyMapping WHEEL = new KeyMapping(
            "key.omni.wheel", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_Y, "key.categories.omni");

    /**
     * Current assigned key name for HUD/screen hints (v2.7.0 bug
     * fix: never hardcode letters - the owner rebound cast R->E
     * and the HUD still said [R]). Unbound shows "Unbound".
     */
    public static String keyName(KeyMapping mapping) {
        if (mapping.isUnbound()) return "Unbound";
        return mapping.getTranslatedKeyMessage().getString();
    }

    /** Replace {cast}/{up}/{down}/{next}/{stats}/{heal}/{battle}/
     *  {power} in a hint/description with current key names. */
    public static String fillKeys(String text) {
        return text.replace("{cast}", keyName(USE_ABILITY))
                .replace("{up}", keyName(PREV_SLOT))
                .replace("{down}", keyName(NEXT_SLOT))
                .replace("{next}", keyName(CYCLE_SLOT))
                .replace("{stats}", keyName(OPEN_SCREEN))
                .replace("{heal}", keyName(HEAL))
                .replace("{battle}", keyName(TOGGLE_MODE))
                .replace("{wheel}", keyName(WHEEL))
                ;
    }

    public static void init(IEventBus modBus) {
        // Suit body animations (dev17): playerAnimator layer
        // registered once; state machine ticks client-side.
        SuitBodyAnimations.register();
        modBus.addListener((net.minecraftforge.client.event.RegisterParticleProvidersEvent e) -> {
            var reg = com.omni.registry.ModParticles.class;
            e.registerSpriteSet(com.omni.registry.ModParticles.GLOW.get(),
                    com.omni.client.particle.OmniParticle.Provider::new);
            e.registerSpriteSet(com.omni.registry.ModParticles.SPARK.get(),
                    com.omni.client.particle.OmniParticle.Provider::new);
            e.registerSpriteSet(com.omni.registry.ModParticles.SHARD.get(),
                    com.omni.client.particle.OmniParticle.Provider::new);
            e.registerSpriteSet(com.omni.registry.ModParticles.RING.get(),
                    com.omni.client.particle.OmniParticle.Provider::new);
            e.registerSpriteSet(com.omni.registry.ModParticles.SMOKE.get(),
                    com.omni.client.particle.OmniParticle.Provider::new);
            e.registerSpriteSet(com.omni.registry.ModParticles.STAR.get(),
                    com.omni.client.particle.OmniParticle.Provider::new);
            e.registerSpriteSet(com.omni.registry.ModParticles.FLAME.get(),
                    com.omni.client.particle.OmniParticle.Provider::new);
        });
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            e.register(USE_ABILITY);
            e.register(CYCLE_SLOT);
            e.register(PREV_SLOT);
            e.register(NEXT_SLOT);
            e.register(PREV_SLOT_ALT);
            e.register(NEXT_SLOT_ALT);
            e.register(OPEN_SCREEN);
            e.register(HEAL);
            e.register(TOGGLE_MODE);
            e.register(WHEEL);
        });
        modBus.addListener((RegisterGuiOverlaysEvent e) -> {
                e.registerAbove(VanillaGuiOverlay.EXPERIENCE_BAR.id(),
                        "omni_ability_bar", ABILITY_HUD);
                // ARCHEART visor HUD (dev8, UI workstream):
                // faceplate-closed suit overlay; it gates
                // itself on worn+closed and the ability bar
                // steps aside for a worn suit.
                e.registerAbove(VanillaGuiOverlay.EXPERIENCE_BAR.id(),
                        "omni_visor_hud", VisorHud.OVERLAY);
                // Heal usage bar (dev12): own overlay so it
                // shows in Normal/Battle, suit or not, power
                // or not - healing is independent of all three.
                e.registerAbove(VanillaGuiOverlay.EXPERIENCE_BAR.id(),
                        "omni_heal_bar", HEAL_HUD);
                // Power reveal (dev51): awakening SCREEN
                // (PowerRevealHud) opened by packet, stays
                // until OK click - no overlay, no chat text.
        });
        // Casting animations (v1.6.0): pose layer on player renderers
        // + arm hiding + first-person hand lift.
        modBus.addListener(ClientSetup::addCastLayer);
        modBus.addListener((net.minecraftforge.client.event.EntityRenderersEvent.RegisterRenderers e) -> {
                e.registerEntityRenderer(com.omni.OmniMod.ICE_CRYSTAL.get(),
                        IceCrystalRenderer::new);
                e.registerEntityRenderer(com.omni.OmniMod.WOOD_MODEL.get(),
                        WoodModelRenderer::new);
                e.registerEntityRenderer(com.omni.OmniMod.THUNDER_WEAPON.get(),
                        ThunderWeaponRenderer::new);
                e.registerEntityRenderer(com.omni.OmniMod.SPECTRAL_MODEL.get(),
                        SpectralModelRenderer::new);
        });
        MinecraftForge.EVENT_BUS.addListener(CastAnimations::onRenderPlayerPre);
        MinecraftForge.EVENT_BUS.addListener(CastAnimations::onRenderPlayerPost);
        MinecraftForge.EVENT_BUS.addListener(CastAnimations::onRenderHand);
        // First-person suit gauntlet (dev12): registered
        // AFTER the cast hand lift so the gauntlet inherits
        // the cast transform; RenderArmEvent cancels the
        // vanilla skin arm it replaces. See SuitHandRenderer.
        MinecraftForge.EVENT_BUS.addListener(SuitHandRenderer::onRenderHand);
        MinecraftForge.EVENT_BUS.addListener(SuitHandRenderer::onRenderArm);
        MinecraftForge.EVENT_BUS.addListener(ClientSetup::clientTick);
        MinecraftForge.EVENT_BUS.addListener(ClientSetup::wardenRenderPre);
        MinecraftForge.EVENT_BUS.addListener(ClientSetup::wardenRenderPost);
        MinecraftForge.EVENT_BUS.addListener(ClientSetup::suitRenderPre);
        MinecraftForge.EVENT_BUS.addListener(ClientSetup::suitRenderPost);
        MinecraftForge.EVENT_BUS.addListener(
                ClientSetup::standSuitRenderPre);
        MinecraftForge.EVENT_BUS.addListener(
                ClientSetup::standSuitRenderPost);
        MinecraftForge.EVENT_BUS.addListener(
                (net.minecraftforge.client.event.RenderLevelStageEvent e) ->
                        WardenClient.renderSenses(e));
        MinecraftForge.EVENT_BUS.addListener(WoodBuildPreview::render);
        MinecraftForge.EVENT_BUS.addListener(BeamRenderer::render);
        // Dev22 owner: jets are thrust PARTICLES again
        // (flare fire pushing out of soles/palms), not a
        // shaped geometry stream. JetStreamRenderer only
        // computes nozzle anchors for SuitFlames now.
        // Hearts (v3.5.0): EXACT vanilla sprites/rows - the
        // vanilla overlay is never cancelled or redrawn. High
        // Battle HP stacks vanilla rows upward like vanilla.
        MinecraftForge.EVENT_BUS.addListener(ClientFx::onCameraAngles);
        MinecraftForge.EVENT_BUS.addListener(ClientFx::onFov);
    }

    /**
     * Add the casting-pose layer to both player skin renderers.
     * It must run FIRST (before armor / held-item layers) so those
     * layers follow the raised arms, so we insert it at index 0 of
     * the renderer's layer list. That list is protected, hence the
     * small reflection; field name differs between dev (official
     * mappings: "layers") and the shipped game (SRG: "f_115291_"),
     * so try both. If reflection ever fails we fall back to a
     * normal appended layer - arms still pose, armor may lag.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void addCastLayer(
            net.minecraftforge.client.event.EntityRenderersEvent.AddLayers event) {
        for (String skin : event.getSkins()) {
            var renderer = event.getSkin(skin);
            if (renderer == null) continue;
            CastLayer layer = new CastLayer(
                    (net.minecraft.client.renderer.entity.RenderLayerParent) renderer);
            ((net.minecraft.client.renderer.entity.LivingEntityRenderer) renderer)
                    .addLayer(new WardenLayer(
                            (net.minecraft.client.renderer.entity.RenderLayerParent) renderer));
            // Armor stage 1: suit layer appended last so it
            // draws over the body (vanilla armor is hidden
            // while suited, see suitRenderPre/Post).
            ((net.minecraft.client.renderer.entity.LivingEntityRenderer) renderer)
                    .addLayer(new SuitLayer(
                            (net.minecraft.client.renderer.entity.RenderLayerParent) renderer));
            boolean inserted = false;
            for (String fieldName : new String[]{"layers", "f_115291_"}) {
                try {
                    java.lang.reflect.Field field = net.minecraft.client.renderer
                            .entity.LivingEntityRenderer.class.getDeclaredField(fieldName);
                    field.setAccessible(true);
                    ((java.util.List) field.get(renderer)).add(0, layer);
                    inserted = true;
                    break;
                } catch (ReflectiveOperationException ignored) {
                    // try the next name / fall back below
                }
            }
            if (!inserted) ((net.minecraft.client.renderer.entity.LivingEntityRenderer) renderer).addLayer(layer);
        }
        // Armor-stand suit display (dev8): geo suit from the
        // chest suit_item's builtSuit NBT, straight idle,
        // faceplate closed (SuitStandLayer).
        var standRenderer = event.getRenderer(
                net.minecraft.world.entity.EntityType.ARMOR_STAND);
        if (standRenderer != null) {
            var living = (net.minecraft.client.renderer.entity
                    .LivingEntityRenderer) standRenderer;
            living.addLayer(new SuitStandLayer(
                    (net.minecraft.client.renderer.entity
                            .RenderLayerParent) living));
        }
    }

    /** In Warden form hide the human model; WardenLayer draws the warden. */
    private static void wardenRenderPre(
            net.minecraftforge.client.event.RenderPlayerEvent.Pre event) {
        if (!WardenClient.inForm(event.getEntity().getId())) return;
        var model = event.getRenderer().getModel();
        model.head.visible = model.hat.visible = false;
        model.body.visible = model.jacket.visible = false;
        model.rightArm.visible = model.rightSleeve.visible = false;
        model.leftArm.visible = model.leftSleeve.visible = false;
        model.rightLeg.visible = model.rightPants.visible = false;
        model.leftLeg.visible = model.leftPants.visible = false;
    }
    private static void wardenRenderPost(
            net.minecraftforge.client.event.RenderPlayerEvent.Post event) {
        var model = event.getRenderer().getModel();
        model.head.visible = model.hat.visible = true;
        model.body.visible = model.jacket.visible = true;
        model.rightArm.visible = model.rightSleeve.visible = true;
        model.leftArm.visible = model.leftSleeve.visible = true;
        model.rightLeg.visible = model.rightPants.visible = true;
        model.leftLeg.visible = model.leftPants.visible = true;
    }

    // ---- ARCHEART suit: hide skin + vanilla armor while suited ----
    // Skin/clothes showed through every plate gap in proof
    // (jacket slabs at torso sides, pants stripe at crotch,
    // arms at waist, hair through helmet back), so once the
    // suit is ASSEMBLED the whole vanilla player model hides
    // - the suit + its dark undersuit cubes are the body.
    // Head/hat show ONLY with the faceplate open (real face);
    // closed faceplate = helmet covers it.
    // dev4 (owner playtest: invisible before suit-up
    // finishes): hiding is PER PART against the assembly
    // clip - a body part stays visible until its plate locks
    // over it, and reappears as its plate leaves while
    // folding (SuitAssemblyVisibility thresholds, shared
    // age via SuitClientState). No frame has neither body
    // nor plate, self third-person and other viewers alike.
    // Cast pose active: CastAnimations.Pre already hid the
    // whole model and CastLayer redraws the still-visible
    // parts POSED, so here we keep everything hidden then -
    // re-showing here would draw them unposed in the main
    // pass AND posed in CastLayer (ghost limbs).
    // Visibility flags survive setupAnim (it does not reset
    // them; setModelProperties already ran), and Post
    // restores them, so first-person hand rendering
    // (separate path, after Post) is normal.
    // Warden form is checked first and owns its own hiding;
    // the suit never draws in Warden form (SuitLayer).
    // Vanilla armor stacks are swapped out for the render
    // call only (no Forge event skips the armor layer) and
    // restored in Post - server inventory/stats never change.
    // Elytra hides with the chestplate slot. Held items stay.
    // NOTE: suit JOINT pose is applied in CastLayer, not
    // here - Pre part rotations are overwritten by vanilla
    // setupAnim. The dev6 root PoseStack transform above
    // is different: setupAnim never touches the stack, so
    // whole-body pitch/roll applied here survives and
    // carries every layer rigidly.
    private static final net.minecraft.world.entity
            .EquipmentSlot[] SUIT_ARMOR_SLOTS = {
            net.minecraft.world.entity.EquipmentSlot.HEAD,
            net.minecraft.world.entity.EquipmentSlot.CHEST,
            net.minecraft.world.entity.EquipmentSlot.LEGS,
            net.minecraft.world.entity.EquipmentSlot.FEET};
    private static final net.minecraft.world.item.ItemStack[]
            hiddenArmor = new net.minecraft.world.item.ItemStack[4];
    private static int hiddenArmorEntity = -1;
    // Dev30 render-depth guard: only the OUTERMOST suited
    // Pre pushes the root transform / hides armor, only its
    // matching Post pops/restores. A nested render of the
    // same player (doll/shadow/reflection passes) used to
    // hit the hiddenArmorEntity early-return in Pre, then
    // its Post matched the entity id and popped the OUTER
    // transform mid-render - upright body, jets anchored
    // flat. Depth makes Pre/Post strictly LIFO.
    private static int suitRenderDepth;
    private static long suitRenderPreNanos;

    private static void suitRenderPre(
            net.minecraftforge.client.event.RenderPlayerEvent.Pre event) {
        var player = event.getEntity();
        long nowNanos = System.nanoTime();
        if (suitRenderDepth > 0
                && nowNanos - suitRenderPreNanos > 100_000_000L) {
            // Leaked depth (a Post never ran): nested renders
            // are same-frame microseconds, so >100ms means
            // the previous render is gone. Reset instead of
            // blocking every future root transform.
            suitRenderDepth = 0;
            hiddenArmorEntity = -1;
        }
        if (suitRenderDepth > 0) {
            suitRenderDepth++; // nested: outer owns transform
            return;
        }
        if (WardenClient.inForm(player.getId())) return;
        if (!SuitClientState.isWorn(player.getId())) return;
        suitRenderDepth = 1;
        suitRenderPreNanos = nowNanos;
        // Dev6 whole-body flight root transform: ONE rigid
        // pitch/roll/slip around the pelvis on the
        // PoseStack (here in Pre, stack at entity feet in
        // world axes, before vanilla yaw/scale), popped in
        // suitRenderPost. Skin, suit, held item and cape
        // share it, so flight cannot separate at the
        // joints. Identity on ground (straight idle
        // unchanged); skipped in container screens.
        boolean flightTransform = SuitPoseClient
                .applyWholeBodyTransform(event);
        var model = event.getRenderer().getModel();
        int id = player.getId();
        // Cast pose: main pass stays fully hidden, CastLayer
        // redraws the per-part-visible skin posed (above).
        // Flight transform: main-pass head would draw with
        // vanilla look rotation under the root pitch (face
        // down inside counter-pitched helmet), so hide it
        // here; SuitLayer redraws it posed, faceplate open.
        boolean castPosing = CastAnimations.isPosing(
                player, event.getPartialTick());
        // Wearable hero in flight: suit joints pose in
        // CastLayer AFTER the main pass, so main-pass base
        // parts would draw unposed beside the suit arms
        // (dev39 proof: brown arms hanging in hover). Hide
        // main pass only; CastLayer redraws the base body
        // posed under the underlayer - never invisible.
        // Dev40: assembled wearable suit ALWAYS redraws
        // posed (CastLayer), ground included. Main-pass
        // skin carries vanilla crouch/gait offsets the geo
        // suit does not, so shirt/arms/pants poked out of
        // the underlayer in sneak/run (owner proof).
        boolean posedRedraw = SuitClientState
                .wearableSuitActive(id)
                && !SuitClientState.isFolding(id)
                && SuitClientState.assemblyAgeTicks(id)
                        >= com.omni.power.armor
                                .SuitRenderContext
                                .ASSEMBLY_TICKS;
        boolean head = !castPosing && !flightTransform
                && SuitClientState.bodyPartVisible(id, Part.HEAD);
        boolean body = !castPosing && !posedRedraw
                && SuitClientState.bodyPartVisible(id, Part.BODY);
        boolean rightArm = !castPosing && !posedRedraw
                && SuitClientState.bodyPartVisible(id, Part.RIGHT_ARM);
        boolean leftArm = !castPosing && !posedRedraw
                && SuitClientState.bodyPartVisible(id, Part.LEFT_ARM);
        boolean rightLeg = !castPosing && !posedRedraw
                && SuitClientState.bodyPartVisible(id, Part.RIGHT_LEG);
        boolean leftLeg = !castPosing && !posedRedraw
                && SuitClientState.bodyPartVisible(id, Part.LEFT_LEG);
        // Overlay layers (hat/jacket/sleeves/pants) follow
        // their base part AND the player's skin-customization
        // toggles, like CastLayer already did. Wearable
        // hero: overlays are inflated past the suit
        // underlayer, so they would leak skin through the
        // armor - hide overlays only, base body stays.
        boolean overlays = !SuitClientState
                .wearableSuitActive(id);
        model.head.visible = head;
        model.hat.visible = overlays && head && player.isModelPartShown(
                net.minecraft.world.entity.player
                        .PlayerModelPart.HAT);
        model.body.visible = body;
        model.jacket.visible = overlays && body && player.isModelPartShown(
                net.minecraft.world.entity.player
                        .PlayerModelPart.JACKET);
        model.rightArm.visible = rightArm;
        model.rightSleeve.visible = overlays && rightArm
                && player.isModelPartShown(
                        net.minecraft.world.entity.player
                                .PlayerModelPart.RIGHT_SLEEVE);
        model.leftArm.visible = leftArm;
        model.leftSleeve.visible = overlays && leftArm
                && player.isModelPartShown(
                        net.minecraft.world.entity.player
                                .PlayerModelPart.LEFT_SLEEVE);
        model.rightLeg.visible = rightLeg;
        model.rightPants.visible = overlays && rightLeg
                && player.isModelPartShown(
                        net.minecraft.world.entity.player
                                .PlayerModelPart.RIGHT_PANTS_LEG);
        model.leftLeg.visible = leftLeg;
        model.leftPants.visible = overlays && leftLeg
                && player.isModelPartShown(
                        net.minecraft.world.entity.player
                                .PlayerModelPart.LEFT_PANTS_LEG);
        for (int i = 0; i < SUIT_ARMOR_SLOTS.length; i++) {
            hiddenArmor[i] = player.getItemBySlot(
                    SUIT_ARMOR_SLOTS[i]);
            if (!hiddenArmor[i].isEmpty()) {
                player.setItemSlot(SUIT_ARMOR_SLOTS[i],
                        net.minecraft.world.item.ItemStack.EMPTY);
            }
        }
        hiddenArmorEntity = player.getId();
    }

    private static void suitRenderPost(
            net.minecraftforge.client.event.RenderPlayerEvent.Post event) {
        if (suitRenderDepth > 1) {
            suitRenderDepth--; // nested Post: outer still owns
            return;
        }
        suitRenderDepth = 0;
        if (hiddenArmorEntity == -1
                || event.getEntity().getId() != hiddenArmorEntity) {
            // Still pop a pushed root transform even if the
            // armor bookkeeping was reset by the leak heal.
            SuitPoseClient.clearWholeBodyTransform(event);
            return;
        }
        // Pop the dev6 flight root transform pushed in Pre
        // (no-op when it was identity/skipped).
        SuitPoseClient.clearWholeBodyTransform(event);
        var player = event.getEntity();
        for (int i = 0; i < SUIT_ARMOR_SLOTS.length; i++) {
            if (hiddenArmor[i] != null
                    && !hiddenArmor[i].isEmpty()) {
                player.setItemSlot(SUIT_ARMOR_SLOTS[i],
                        hiddenArmor[i]);
            }
            hiddenArmor[i] = null;
        }
        // Restore skin visibility (next frame's
        // setModelProperties also does; explicit here keeps
        // first-person hand + inventory doll correct).
        var model = event.getRenderer().getModel();
        model.head.visible = model.hat.visible = true;
        model.body.visible = model.jacket.visible = true;
        model.rightArm.visible = model.rightSleeve.visible = true;
        model.leftArm.visible = model.leftSleeve.visible = true;
        model.rightLeg.visible = model.rightPants.visible = true;
        model.leftLeg.visible = model.leftPants.visible = true;
        hiddenArmorEntity = -1;
    }

    // ---- Armor-stand suit display: vanilla duplication guard ----
    // The suit item is not inventory armor, so vanilla's
    // armor layer draws nothing for it and SuitStandLayer
    // reads the chest NBT directly. Only if the chest stack
    // IS an ArmorItem (vanilla would draw it under/through
    // the geo suit) do we swap it out for the render call,
    // stashing the design for SuitStandLayer - same pattern
    // as suited-player armor hiding above.
    private static net.minecraft.world.item.ItemStack
            hiddenStandChest;
    private static int hiddenStandEntity = -1;

    @SuppressWarnings("rawtypes")
    private static void standSuitRenderPre(
            net.minecraftforge.client.event.RenderLivingEvent.Pre event) {
        if (hiddenStandEntity != -1) return; // re-entrant
        if (!(event.getEntity() instanceof net.minecraft.world
                .entity.decoration.ArmorStand stand)) return;
        var chest = stand.getItemBySlot(
                net.minecraft.world.entity.EquipmentSlot.CHEST);
        var design = SuitStandLayer.designOf(chest);
        if (design == null) return;
        if (!(chest.getItem() instanceof net.minecraft.world
                .item.ArmorItem)) return;
        SuitStandLayer.stash(stand.getId(), design);
        hiddenStandChest = chest;
        stand.setItemSlot(
                net.minecraft.world.entity.EquipmentSlot.CHEST,
                net.minecraft.world.item.ItemStack.EMPTY);
        hiddenStandEntity = stand.getId();
    }

    @SuppressWarnings("rawtypes")
    private static void standSuitRenderPost(
            net.minecraftforge.client.event.RenderLivingEvent.Post event) {
        if (hiddenStandEntity == -1
                || event.getEntity().getId() != hiddenStandEntity) {
            return;
        }
        if (event.getEntity() instanceof net.minecraft.world
                .entity.decoration.ArmorStand stand
                && hiddenStandChest != null) {
            stand.setItemSlot(
                    net.minecraft.world.entity.EquipmentSlot.CHEST,
                    hiddenStandChest);
        }
        SuitStandLayer.clearStash(hiddenStandEntity);
        hiddenStandChest = null;
        hiddenStandEntity = -1;
    }

    /** Universal suit ability fixed to a slot (dev22):
     *  slots 1-3 always, 4-5 empty. Mirrors the server. */
    public static com.omni.power.armor.SuitAbility
            universalAbility(int slot) {
        return com.omni.power.armor.SuitAbility.forSlot(slot);
    }

    /** Locked suit design for HUD/K, MODEL22 fallback. */
    public static com.omni.power.armor.SuitDesign
            lockedSuitDesign(OmniData data) {
        if (data != null) {
            var built = data.lockedBuiltSuit();
            String id = built != null && built.designId != null
                    && !built.designId.isEmpty()
                    ? built.designId : data.lockedSuit;
            var design = com.omni.power.armor.SuitDesign
                    .byId(id);
            if (design != null) return design;
        }
        return com.omni.power.armor.SuitDesign.MODEL22;
    }

    /** Dev28 per-suit slot4/ult exclusive, else null. */
    public static com.omni.power.armor.SuitExclusive
            suitExclusive(OmniData data, int slot) {
        return com.omni.power.armor.SuitExclusive
                .forDesign(lockedSuitDesign(data), slot);
    }

    /** ARCHEART HUD/K slot label: universal slots 1-3,
     *  per-suit exclusive name on slots 4-5 (dev28). */
    public static String suitSlotDisplayName(OmniData data,
                                             int slot) {
        var exclusive = suitExclusive(data, slot);
        if (exclusive != null) return exclusive.displayName;
        var ability = universalAbility(slot);
        return ability != null ? ability.displayName
                : "Empty Slot";
    }

    public static String suitSlotShortName(OmniData data,
                                           int slot) {
        var exclusive = suitExclusive(data, slot);
        if (exclusive != null) return exclusive.shortName;
        return switch (slot) {
            case 0 -> "Repulsor";
            case 1 -> "Missiles";
            case 2 -> "Twin";
            default -> "Empty";
        };
    }

    /** Ability Power cost (exclusive-aware), or -1 empty. */
    public static int suitSlotPowerCost(OmniData data, int slot) {
        var exclusive = suitExclusive(data, slot);
        if (exclusive != null) {
            return Math.round(exclusive.powerCost);
        }
        var ability = universalAbility(slot);
        return ability != null
                ? Math.round(ability.powerCost) : -1;
    }

    public static int suitSlotCooldownTicks(OmniData data,
                                            int slot) {
        var exclusive = suitExclusive(data, slot);
        if (exclusive != null) return exclusive.cooldownTicks;
        var ability = universalAbility(slot);
        return ability != null ? ability.cooldownTicks : 0;
    }

    public static String suitSlotCooldownId(OmniData data,
                                            int slot) {
        var exclusive = suitExclusive(data, slot);
        if (exclusive != null) return exclusive.id;
        var ability = universalAbility(slot);
        return ability != null ? ability.id : "";
    }

    /** Per-suit-variant ability icon (dev26): each of the
     *  4 kept suits has its own detailed icon for all 5
     *  abilities. Falls back to MODEL22 art when no suit
     *  is locked yet, so HUD/K always show all 5. */
    public static String suitAbilityIcon(OmniData data,
                                         int slot) {
        var exclusive = suitExclusive(data, slot);
        if (exclusive != null) return exclusive.iconPath();
        String designId = lockedSuitDesign(data).id
                .replace("skin", "suit");
        String key = switch (slot) {
            case 0 -> "repulsor";
            case 1 -> "missiles";
            default -> "twin";
        };
        return "textures/gui/ability/" + designId + "_"
                + key + ".png";
    }

    private static boolean castWasDown = false;
    private static boolean whipHolding = false;
    private static boolean castPressSent = false;
    private static boolean attackWasDown = false;
    private static boolean useWasDown = false;
    private static boolean dropWasDown = false;
    private static boolean healWasDown = false;
    private static boolean jumpWasDown = false;
    private static long clientTickCount = 0;
    private static long lastBuildRepeatTick = -100;
    // Suit-flight double-jump tracking (dev12 flight fix).
    // Press TIMES (ms), not ticks: the double-tap window
    // is SuitFlightMath.DOUBLE_TAP_WINDOW_MS (400ms).
    // lastJumpPressMs = last Jump press while NOT flying
    // (grounded first jump included, so an early second
    // tap still counts); lastFlyingJumpPressMs = last
    // Jump press while flying, for double-tap-to-land.
    // It is reset on every takeoff/landing transition, so
    // the takeoff press itself can never pair with an
    // ascend press and cancel the flight just started
    // (the old code stamped the takeoff tick and treated
    // any Jump press within 12 ticks as the land toggle).
    private static long lastJumpPressMs = -1;
    private static long lastFlyingJumpPressMs = -1;
    private static boolean wasSuitFlying = false;
    /** Start/stop packet sent, waiting for the server's
     *  authoritative SuitSyncPacket to confirm (null =
     *  none). Taps while pending send nothing: the packet
     *  is desired-state now, and this stops a triple-tap
     *  racing the sync. Cleared on confirm or 1s timeout. */
    private static Boolean pendingFlightStart = null;
    private static long pendingFlightSinceMs = 0;
    /** "Why you cannot fly" hint (Normal mode / no suit /
     *  Power too low...), shown by the HUDs for ~2.6s
     *  after a blocked double-jump attempt. */
    private static String flightHint = "";
    private static long flightHintUntilMs = 0;

    /** Active blocked-flight hint, or null. VisorHud
     *  (suit worn) and the ability HUD (Normal/no suit)
     *  both read this, so the reason shows either way. */
    public static String flightHint() {
        return System.currentTimeMillis() < flightHintUntilMs
                && !flightHint.isEmpty() ? flightHint : null;
    }

    private static void showFlightHint(String text) {
        flightHint = text;
        flightHintUntilMs = System.currentTimeMillis() + 2600;
    }

    /** Transient "[Sneak]+[Jump] faceplate open/close"
     *  confirmation after a sneak+jump toggle, actual
     *  bindings; VisorHud shows it as a top pill while
     *  the plate is open (open = suit HUD off, so this
     *  is the only close hint) and the closed visor's
     *  key line teaches the combo permanently. */
    private static String faceplateHint = "";
    private static long faceplateHintUntilMs = 0;
    private static boolean faceplateHintOpen = false;

    public static String faceplateHint() {
        return System.currentTimeMillis() < faceplateHintUntilMs
                && !faceplateHint.isEmpty() ? faceplateHint : null;
    }
    // Suit-flight held-key intent last sent to the server
    // (SuitFlightInputPacket, change-only): Sprint key =
    // boost, Jump key = sneak+jump hover cancel. Sneak
    // descend needs no packet (server-observed).
    private static boolean lastBoostSent = false;
    private static boolean lastJumpSent = false;
    // Afterburner TOGGLE (dev26 owner): press run/sprint
    // key once = on, press again = off (not hold).
    // Sneak (land) or leaving flight resets it off.
    private static boolean boostToggle = false;
    private static boolean sprintWasDown = false;

    /**
     * Suit-flight held-key intent, change-only (never per
     * tick): press Sprint key = afterburner toggle on/off
     * toward aim, Jump key held = sneak+jump hover cancel
     * (server SuitLogic.tickFlight decides everything else;
     * Sneak descend is server-observed, no packet). Vanilla
     * isSprinting cannot report a pure Sprint hold (it needs
     * forward impulse), hence this intent packet. Effective
     * state requires suit worn + actually flying + no screen,
     * so landing / suit off / opening a screen flips both to
     * false and that change is the clear the server needs;
     * starting flight with Sprint already held flips true.
     * Actual key BINDINGS are read (keySprint/keyJump), so
     * rebinding Sprint/Sneak/Jump just works.
     */
    private static boolean physical(Minecraft mc,
            net.minecraft.client.KeyMapping key) {
        var k = key.getKey();
        if (k.getType() != com.mojang.blaze3d.platform
                .InputConstants.Type.KEYSYM) {
            return key.isDown();
        }
        return com.mojang.blaze3d.platform.InputConstants
                .isKeyDown(mc.getWindow().getWindow(),
                        k.getValue());
    }

    private static void sendSuitFlightInput(Minecraft mc) {
        if (mc.player == null) {
            lastBoostSent = false;
            lastJumpSent = false;
            boostToggle = false;
            sprintWasDown = false;
            return;
        }
        // Authoritative suit-flying (SuitSyncPacket), not
        // abilities.flying: in creative vanilla flight can
        // be on without the suit, and suit flight must
        // work in creative too (only spectator is out).
        // Suit flight OR Storm Fly (TEMPEST slot 4): same
        // held-key claim, same packet - Sprint = surge
        // toward aim, Jump = sneak+jump hover cancel.
        boolean active = mc.screen == null
                && ((ClientData.DATA.canUseSuitAbilities()
                        && SuitClientState.isFlying(
                                mc.player.getId()))
                    || StormFlyClient.isFlying(
                            mc.player.getId()))
                && !mc.player.isSpectator();
        // Dev26 owner: afterburner is a TOGGLE - press
        // run/sprint once on, press again off, no hold.
        // Sneak = descend/land and stops afterburner;
        // leaving flight/screen resets the toggle off.
        boolean suitActive = mc.screen == null
                && ClientData.DATA.canUseSuitAbilities()
                && SuitClientState.isFlying(mc.player.getId())
                && !mc.player.isSpectator();
        boolean sprintDown = physical(mc,
                mc.options.keySprint);
        boolean sneakDown = physical(mc,
                mc.options.keyShift);
        if (!suitActive || sneakDown) {
            boostToggle = false;
        } else if (sprintDown && !sprintWasDown) {
            boostToggle = !boostToggle;
        }
        sprintWasDown = sprintDown;
        boolean stormActive = mc.screen == null
                && StormFlyClient.isFlying(mc.player.getId())
                && !mc.player.isSpectator();
        boolean boost = (suitActive && boostToggle
                && !sneakDown)
                || (stormActive && sprintDown);
        boolean jump = active && physical(mc,
                mc.options.keyJump);
        if (boost != lastBoostSent || jump != lastJumpSent) {
            lastBoostSent = boost;
            lastJumpSent = jump;
            ModNetwork.CHANNEL.sendToServer(
                    new com.omni.network.SuitFlightInputPacket(
                            boost, jump));
        }
    }

    /** Authoritative suit flight for the local player:
     *  server-synced state, never abilities.flying alone
     *  (creative vanilla flight is not suit flight). */
    private static boolean suitFlying(Minecraft mc) {
        return mc.player != null
                && ClientData.DATA.canUseSuitAbilities()
                && SuitClientState.isFlying(mc.player.getId());
    }

    /**
     * Universal suit flight input (dev12 flight fix).
     * Actual Jump BINDING (mc.options.keyJump), survival
     * and creative. Takeoff: double-tap Jump within
     * 400ms (second tap may still be grounded - early
     * tap) OR Jump again at any point while airborne.
     * Flight then persists (hover/cruise) until Sneak
     * descend + touchdown, double-tap Jump to land, or
     * dead Power (server). Jump presses while flying
     * with Sprint held (boost+ascend) or Sneak held
     * (descend+ascend = hover) never count toward the
     * land double-tap. Blocked attempts (Normal mode /
     * no suit / Power too low / water / riding) show a
     * HUD hint with the actual keys instead of silence.
     * Server decides everything; this only sends intent.
     */
    private static void handleSuitFlightJump(Minecraft mc,
                                             int jumpPresses) {
        // Storm Fly owns Jump while it lasts (ascend):
        // never a suit takeoff/land toggle, and restore
        // vanilla flying if a double-tap toggled it off.
        if (mc.player != null
                && StormFlyClient.isFlying(mc.player.getId())) {
            if (!mc.player.getAbilities().flying) {
                mc.player.getAbilities().mayfly = true;
                mc.player.getAbilities().flying = true;
            }
            lastJumpPressMs = -1;
            lastFlyingJumpPressMs = -1;
            return;
        }
        long now = System.currentTimeMillis();
        boolean flying = suitFlying(mc);
        if (flying != wasSuitFlying) {
            wasSuitFlying = flying;
            lastJumpPressMs = -1;
            lastFlyingJumpPressMs = -1;
        }
        if (pendingFlightStart != null
                && flying == pendingFlightStart) {
            pendingFlightStart = null;
        } else if (pendingFlightStart != null
                && now - pendingFlightSinceMs > 1000) {
            // Server never confirmed: say why (or to retry)
            // instead of the takeoff silently not happening.
            boolean wasStart = pendingFlightStart;
            pendingFlightStart = null;
            if (wasStart && !flying) {
                var data = ClientData.DATA;
                var block = com.omni.power.armor.SuitFlightMath
                        .flightBlock(data.battleMode,
                                !data.suitStowed
                                        && data.hasLiveLockedSuit(),
                                data.totalSuitPower(),
                                mc.player.isSpectator(),
                                mc.player.isInWater(),
                                mc.player.isPassenger());
                showFlightHint(block == com.omni.power.armor
                        .SuitFlightMath.FlightBlock.NONE
                        ? "\u26a0 Takeoff failed \u00b7 double-tap ["
                                + keyName(mc.options.keyJump)
                                + "] again"
                        : flightBlockHint(block));
            }
        }
        if (flying && !mc.player.getAbilities().flying) {
            // Vanilla double-tap toggled abilities off
            // locally (ascend taps); suit flight is still
            // authoritative, so restore hover at once -
            // the server re-asserts it too (tickFlight).
            mc.player.getAbilities().mayfly = true;
            mc.player.getAbilities().flying = true;
        }
        for (int i = 0; i < jumpPresses; i++) {
            if (pendingFlightStart != null) return;
            if (flying) {
                // Dev22: double-jump STARTS flight only,
                // never toggles off. Jump = ascend (vanilla
                // flight steering), Sneak = descend/land.
                lastFlyingJumpPressMs = -1;
                continue;
            }
            if (mc.player.isFallFlying()) {
                lastJumpPressMs = now;
                continue; // elytra owns this press
            }
            boolean airborne = !mc.player.onGround();
            long prevPressMs = lastJumpPressMs;
            lastJumpPressMs = now;
            if (!com.omni.power.armor.SuitFlightMath
                    .shouldStartFlight(prevPressMs, now,
                            airborne)) {
                continue; // plain grounded jump
            }
            var data = ClientData.DATA;
            // Stowed by a power switch = not a suit player
            // right now: double-jump stays a plain jump.
            boolean hasSuit = !data.suitStowed
                    && data.hasLiveLockedSuit();
            if (!hasSuit && !"archeart".equals(data.powerId)) {
                continue; // not a suit player: stay silent
            }
            var block = com.omni.power.armor.SuitFlightMath
                    .flightBlock(data.battleMode, hasSuit,
                            data.totalSuitPower(),
                            mc.player.isSpectator(),
                            mc.player.isInWater(),
                            mc.player.isPassenger());
            if (block == com.omni.power.armor.SuitFlightMath
                    .FlightBlock.NONE) {
                ModNetwork.CHANNEL.sendToServer(
                        new com.omni.network
                                .SuitFlightPacket(true));
                pendingFlightStart = true;
                pendingFlightSinceMs = now;
                flightHintUntilMs = 0;
            } else {
                showFlightHint(flightBlockHint(block));
            }
        }
    }

    /** HUD text for a blocked takeoff, actual bindings. */
    private static String flightBlockHint(
            com.omni.power.armor.SuitFlightMath.FlightBlock block) {
        return switch (block) {
            case NORMAL_MODE -> "\u26a0 Normal mode \u00b7 ["
                    + keyName(TOGGLE_MODE) + "] Battle to fly";
            case NO_SUIT -> "\u26a0 No suit locked \u00b7 "
                    + "Workshop [" + keyName(OPEN_SCREEN) + "]";
            case LOW_POWER -> "\u26a0 Power too low to fly "
                    + "\u00b7 reload dust ["
                    + keyName(OPEN_SCREEN) + "]";
            case IN_WATER -> "\u26a0 Cannot take off in water";
            case PASSENGER -> "\u26a0 Cannot take off "
                    + "while riding";
            case SPECTATOR -> "\u26a0 Spectator cannot suit-fly";
            case NONE -> "";
        };
    }

    private static void clientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END) return;
        sendSuitFlightInput(mc);
        WardenClient.clientTick();
        SuitBodyAnimations.clientTick();
        SuitFlames.clientTick(); // tiny jet sparks + snap
        if (mc.player == null || mc.screen != null) {
            // Release while a screen is open still ends a
            // hold (Twin charge / whip); server validates.
            if (mc.player != null && castPressSent
                    && !USE_ABILITY.isDown()) {
                ModNetwork.CHANNEL.sendToServer(
                        new com.omni.network.CastReleasePacket());
                castPressSent = false;
                whipHolding = false;
            }
            castWasDown = USE_ABILITY.isDown();
            // No stale wheel press may open the wheel the
            // moment another screen closes.
            while (WHEEL.consumeClick()) { }
            // No stale Jump edge/clicks or half a double-tap
            // may survive a screen or a logout.
            while (mc.options.keyJump.consumeClick()) { }
            jumpWasDown = mc.options.keyJump.isDown();
            lastJumpPressMs = -1;
            lastFlyingJumpPressMs = -1;
            if (mc.player == null) {
                wasSuitFlying = false;
                pendingFlightStart = null;
                flightHintUntilMs = 0;
                faceplateHintUntilMs = 0;
            }
            return;
        }
        // Cast is EDGE-triggered (v3.3.0 bug fix): one press =
        // one cast; holding never recasts (key-repeat clicks
        // drained + ignored). Only whitelist: Wood Build
        // repeat-building while held, every 14 ticks
        // (placement is immediate since v3.6.4; piece change
        // is double-sneak only, never cast).
        while (USE_ABILITY.consumeClick()) { /* drain repeats */ }
        boolean castDown = USE_ABILITY.isDown();
        var cdata = ClientData.DATA;
        boolean buildRepeat = cdata.isAwakened()
                && cdata.powerId.equals("wood")
                && cdata.selectedSlot == 3
                && mc.player != null && !mc.player.isShiftKeyDown();
        clientTickCount++;
        boolean whipSlot = cdata.isAwakened()
                && cdata.powerId.equals("wood")
                && cdata.selectedSlot == 0;
        if (castDown && !castWasDown) {
            ModNetwork.CHANNEL.sendToServer(new UseAbilityPacket());
            lastBuildRepeatTick = clientTickCount;
            whipHolding = whipSlot;
            castPressSent = true;
        }
        boolean jumpDown = mc.options.keyJump.isDown();
        // Jump presses: queued clicks catch a tap released
        // (or release+re-press) between two client ticks,
        // which isDown polling alone merges into one hold
        // and the double-jump vanishes. Vanilla jump reads
        // isDown/input, never this click queue.
        int jumpClicks = 0;
        while (mc.options.keyJump.consumeClick()) jumpClicks++;
        int jumpPresses = Math.max(jumpClicks,
                jumpDown && !jumpWasDown ? 1 : 0);
        // Sneak held + Jump press edge = faceplate toggle
        // (dev12 fix: designed since stage 1, never wired).
        // Actual Sneak/Jump BINDINGS, ground/air/flying,
        // dead suit included. The press is consumed for
        // flight (FaceplateCombo.flightPresses) and clears
        // any half double-tap, so it can never take off,
        // land, or pair with the next plain Jump; Jump
        // alone and Sneak-alone descend are untouched.
        // Holding both after the toggle keeps the sneak+
        // jump hover cancel until Jump is released.
        boolean sneakHeld = mc.options.keyShift.isDown();
        int faceplateToggles = com.omni.power.armor
                .FaceplateCombo.toggles(cdata.canUseSuitAbilities(),
                        mc.player.isSpectator(), sneakHeld,
                        jumpPresses);
        if (faceplateToggles > 0) {
            for (int i = 0; i < faceplateToggles; i++) {
                ModNetwork.CHANNEL.sendToServer(
                        new com.omni.network
                                .SuitFaceplatePacket());
                // Flip the hint word per press (the sync
                // may lag a fast repeat); seed from the
                // synced state when the last hint expired.
                faceplateHintOpen = faceplateHint() == null
                        ? !cdata.faceplateOpen
                        : !faceplateHintOpen;
            }
            faceplateHint = "[" + keyName(mc.options.keyShift)
                    + "]+[" + keyName(mc.options.keyJump)
                    + "] faceplate "
                    + (faceplateHintOpen ? "open" : "closed");
            faceplateHintUntilMs =
                    System.currentTimeMillis() + 2600;
            lastJumpPressMs = -1;
            lastFlyingJumpPressMs = -1;
        }
        handleSuitFlightJump(mc, com.omni.power.armor
                .FaceplateCombo.flightPresses(
                        cdata.canUseSuitAbilities(),
                        mc.player.isSpectator(), sneakHeld,
                        jumpPresses));
        // Suit sounds + low/empty Power warnings (dev12).
        if (clientTickCount % 5 == 0) SuitSounds.clientTick();
        // Dev12 gait keep-alive: in first person the own
        // player model never renders, so SuitPoseClient
        // .update would stall and foot-plant dust/step sound
        // would stop. Tick it at partial 0 (render calls with
        // partial>0 continue the same clock, dt guard makes
        // repeats idempotent). Worn-gated like suitRenderPre.
        if (mc.player != null
                && SuitClientState.isWorn(mc.player.getId())) {
            SuitPoseClient.update(mc.player, 0f);
        }
        if (whipHolding && faceplateToggles == 0
                && jumpDown && !jumpWasDown) {
            // Jump while grappling = launch with momentum.
            ModNetwork.CHANNEL.sendToServer(
                    new com.omni.network.CastReleasePacket(true));
            whipHolding = false;
        }
        jumpWasDown = jumpDown;
        if (!castDown && castWasDown
                && (whipHolding || castPressSent)) {
            // Cast release intent: Twin charge fires,
            // Wood Whip throws/detaches; server decides,
            // no-op if nothing was held.
            ModNetwork.CHANNEL.sendToServer(
                    new com.omni.network.CastReleasePacket());
            whipHolding = false;
            castPressSent = false;
        } else if (castDown && buildRepeat
                && clientTickCount - lastBuildRepeatTick >= 14) {
            ModNetwork.CHANNEL.sendToServer(new UseAbilityPacket());
            lastBuildRepeatTick = clientTickCount;
        }
        castWasDown = castDown;
        // Boulder Throw: LEFT CLICK throws the floating
        // boulder (server checks hold state; no stamina).
        boolean attackDown = mc.options.keyAttack.isDown();
        if (attackDown && !attackWasDown && cdata.isAwakened()
                && cdata.powerId.equals("stonefist")) {
            ModNetwork.CHANNEL.sendToServer(
                    new com.omni.network.BoulderThrowPacket());
        }
        // Spectral controls (v3.5.0): attack throws held spear /
        // punches with spectral hands; right-click shoots
        // chakrams / grabs with hands (release throws carried,
        // sneak+right-click puts it down); drop dismisses spear.
        // Server validates state, so vanilla clicks are safe.
        boolean spectral = cdata.isAwakened()
                && cdata.powerId.equals("spectral");
        if (spectral && attackDown && !attackWasDown) {
            ModNetwork.CHANNEL.sendToServer(
                    new com.omni.network.SpectralInputPacket(
                            com.omni.network.SpectralInputPacket.ATTACK));
        }
        attackWasDown = attackDown;
        boolean useDown = mc.options.keyUse.isDown();
        if (spectral && useDown && !useWasDown) {
            ModNetwork.CHANNEL.sendToServer(
                    new com.omni.network.SpectralInputPacket(
                            com.omni.network.SpectralInputPacket.USE_PRESS));
        } else if (spectral && !useDown && useWasDown) {
            ModNetwork.CHANNEL.sendToServer(
                    new com.omni.network.SpectralInputPacket(
                            com.omni.network.SpectralInputPacket.USE_RELEASE));
        }
        useWasDown = useDown;
        boolean dropDown = mc.options.keyDrop.isDown();
        if (spectral && dropDown && !dropWasDown) {
            ModNetwork.CHANNEL.sendToServer(
                    new com.omni.network.SpectralInputPacket(
                            com.omni.network.SpectralInputPacket.DROP));
        }
        dropWasDown = dropDown;
        while (CYCLE_SLOT.consumeClick()) {
            ModNetwork.CHANNEL.sendToServer(new CycleSlotPacket(1));
        }
        while (NEXT_SLOT.consumeClick() || NEXT_SLOT_ALT.consumeClick()) {
            ModNetwork.CHANNEL.sendToServer(new CycleSlotPacket(1));
        }
        while (PREV_SLOT.consumeClick() || PREV_SLOT_ALT.consumeClick()) {
            ModNetwork.CHANNEL.sendToServer(new CycleSlotPacket(-1));
        }
        while (OPEN_SCREEN.consumeClick()) {
            mc.setScreen(new OmniScreen());
        }
        // Hold-to-heal: press starts channel, release stops.
        boolean healDown = HEAL.isDown();
        if (healDown && !healWasDown) {
            ModNetwork.CHANNEL.sendToServer(new HealPacket(true));
        } else if (!healDown && healWasDown) {
            ModNetwork.CHANNEL.sendToServer(new HealPacket(false));
        }
        healWasDown = healDown;
        while (TOGGLE_MODE.consumeClick()) {
            ModNetwork.CHANNEL.sendToServer(new ToggleModePacket());
        }
        // Hidden abilities wheel (dev15): press opens it
        // only when the current state contributes entries
        // (worn suit today); otherwise the key is inert.
        // Confirm/cancel live in WheelScreen.
        while (WHEEL.consumeClick()) {
            WheelScreen.openIfAny();
        }
    }

    /**
     * COMPACT bottom-right ability bar. Small 18px slots, thin stamina
     * bar, tiny name plate. Always the power's 5 real moves
     * (v2.1.0: no branching tree), locked ones dimmed with their
     * tier requirement. No hint text lines (v2.0.1) - heal
     * progress lives in the K screen.
     * Nothing over the hotbar/chat/hearts.
     */
    /** Client-side smoothed charge display (lerps every frame). */
    private static float shownStamina = -1f;
    /** Animated highlight position (slot units, slides up/down). */
    private static float shownSlot = -1f;
    // v2.7.0 HUD text: selected-move name shows ~2.5s after the
    // selection changes (fade in/out), then disappears completely.
    private static String lastSelectionKey = "";
    private static long selectionChangedAt = 0L;
    /** Normal-pill auto-hide (dev14 top-right hint). */
    private static String normalPillSignature = "";
    private static long normalPillShownAtMs = 0L;
    // Small, low cast announcement (move name after using a move).
    private static String castLabel = "";
    private static long castLabelAt = 0L;

    /** Called from CastAnimPacket when the LOCAL player casts. */
    public static void announceCast(int entityId, String label) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.getId() != entityId) return;
        castLabel = label;
        castLabelAt = System.currentTimeMillis();
    }

    /** Fade curve: in over fadeInMs, hold, out ending at totalMs. */
    static float fadeAlpha(long ageMs, long fadeInMs, long holdEndMs, long totalMs) {
        if (ageMs < 0 || ageMs >= totalMs) return 0f;
        if (ageMs < fadeInMs) return ageMs / (float) fadeInMs;
        if (ageMs > holdEndMs) return 1f - (ageMs - holdEndMs) / (float) (totalMs - holdEndMs);
        return 1f;
    }

    private static long lastFrameNanos = 0L;

    /**
     * Normal mode pill: the ONLY ability-related HUD in
     * Normal - no icons, no stamina/Power bar, for every
     * power (ARCHEART included: suit is not worn in
     * Normal). Dev14: TOP-RIGHT corner with the other
     * controls/buttons hints (was bottom-right), actual
     * binding, auto-hides a few seconds after it appears
     * or changes; the no-suit Battle form is a warning
     * and stays. Stacks under the flight hint when both
     * show, and below vanilla effect icons. Width-capped
     * (172 GUI2 / 122 GUI3) with scale-to-fit text, so it
     * never reaches mid-screen. Heal heart rides along
     * when unlocked.
     */
    private static void drawNormalPill(
            net.minecraft.client.gui.GuiGraphics graphics,
            Minecraft mc, OmniData data, int width, int height) {
        boolean hasSuit = !data.suitStowed
                && data.hasLiveLockedSuit();
        boolean noSuitBattle = data.battleMode
                && "archeart".equals(data.powerId)
                && !data.hasLiveLockedSuit();
        String text = noSuitBattle
                ? "No suit \u00b7 [" + keyName(OPEN_SCREEN)
                        + "] Workshop"
                : "Normal \u00b7 ["
                        + keyName(TOGGLE_MODE) + "] Battle"
                        + (hasSuit ? " to fly" : "");
        // Auto-hide temporary hint; warning stays.
        String signature = text + "|" + data.powerId;
        long nowMs = System.currentTimeMillis();
        if (!signature.equals(normalPillSignature)) {
            normalPillSignature = signature;
            normalPillShownAtMs = nowMs;
        }
        float alpha = HudLayout.hintAlpha(
                nowMs - normalPillShownAtMs, noSuitBattle);
        if (alpha <= 0.03f) return;
        int heartW = data.healUnlocked ? 12 : 0;
        int capW = HudLayout.panelWidthCap(width);
        int pillW = Math.min(capW,
                mc.font.width(text) + heartW + 18);
        if (pillW < mc.font.width(text) + 18) heartW = 0;
        int x = HudLayout.panelLeft(width, pillW);
        int y = HudLayout.stackTop(mc.player != null
                && !mc.player.getActiveEffects().isEmpty())
                + (flightHint() != null ? 18 : 0);
        int bg = ((int) (0xB0 * alpha) << 24) | 0x101016;
        int dot = ((int) (0xFF * alpha) << 24)
                | (noSuitBattle ? 0xFFAA22 : 0x44DD77);
        int fg = ((int) (0xFF * alpha) << 24) | 0xCCCCCC;
        graphics.fill(x, y, x + pillW, y + 13, bg);
        graphics.fill(x + pillW - 2, y, x + pillW, y + 13,
                dot);
        graphics.fill(x + 4, y + 4, x + 9, y + 9, dot);
        // Scale-to-fit exact (never truncate a key name).
        int textMax = pillW - 13 - heartW - 4;
        int textW = mc.font.width(text);
        if (textW <= textMax) {
            graphics.drawString(mc.font, text, x + 13,
                    y + 2, fg, true);
        } else {
            float scale = textMax / (float) textW;
            graphics.pose().pushPose();
            graphics.pose().translate(x + 13, y + 2, 0);
            graphics.pose().scale(scale, scale, 1f);
            graphics.drawString(mc.font, text, 0, 0, fg,
                    false); // scaled: no ghost shadow
            graphics.pose().popPose();
            textW = textMax;
        }
        if (heartW > 0) {
            int heartColor = ((int) (0xFF * alpha) << 24)
                    | (com.omni.power.HealUse
                            .isFull(data.healUse)
                            ? 0xFFB347 : 0x55FF88);
            graphics.drawString(mc.font, "\u2665",
                    x + 13 + textW + 3, y + 2, heartColor,
                    true);
        }
    }

    /**
     * Cast announcement: SMALL (0.6x), centre, above the
     * high-HP heart/armor rows (dev9: was height-56, on the
     * rows at max Battle HP), smooth fade, both modes
     * (non-violent moves cast in Normal too).
     */
    private static void drawCastLabel(
            net.minecraft.client.gui.GuiGraphics graphics,
            Minecraft mc, Power power, int width, int height) {
        float castAlpha = fadeAlpha(
                System.currentTimeMillis() - castLabelAt,
                120, 1100, 1600);
        if (castLabel.isEmpty() || castAlpha <= 0.03f) return;
        float scale = 0.6f;
        int tw = mc.font.width(castLabel);
        graphics.pose().pushPose();
        graphics.pose().translate(width / 2f, height - 88, 0);
        graphics.pose().scale(scale, scale, 1f);
        int a = (int) (0xFF * castAlpha);
        graphics.drawString(mc.font, castLabel, -tw / 2, 0,
                (a << 24) | (power.color() & 0xFFFFFF), true);
        graphics.pose().popPose();
    }

    // ---------- Heal usage bar (dev12 remake) ----------
    // NOT an HP bar (hearts own HP): this is the healing
    // LIMIT. Starts empty, fills while hold-healing, stops
    // healing at full, drains over ~20s when not healing
    // (power/HealUse, server-authoritative). Auto-hide:
    // fades in on heal press/channel, stays while healing
    // and while FULL (warning), fades out ~2.5s after the
    // last heal activity even though the drain continues
    // hidden. Centre pill at height-111..-92:
    // clear of hearts/armor rows (top ~height-76 at max
    // Battle HP), hotbar/XP, the cast label (height-88)
    // and the right ability column at GUI scale 2 and 3.
    private static float healShownUse = -1f;
    private static float healBarAlpha = 0f;
    private static float healSnapUse = -1f;
    private static boolean healSnapChanneling = false;
    private static long healSnapNanos = 0L;
    private static long healFrameNanos = 0L;
    private static long healActivityNanos = 0L;

    /** ARGB with alpha scaled 0..1. */
    private static int healAlpha(int rgb, float a) {
        int alpha = Math.max(0, Math.min(255,
                Math.round(255f * a)));
        return (alpha << 24) | (rgb & 0xFFFFFF);
    }

    /** Lerp two RGB colours, t 0..1. */
    private static int healLerpColor(int from, int to, float t) {
        float k = Math.max(0f, Math.min(1f, t));
        int r = Math.round(((from >> 16) & 0xFF)
                + (((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * k);
        int g = Math.round(((from >> 8) & 0xFF)
                + (((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * k);
        int b = Math.round((from & 0xFF)
                + ((to & 0xFF) - (from & 0xFF)) * k);
        return (r << 16) | (g << 8) | b;
    }

    /** Fill colour along the bar: emerald -> gold -> amber. */
    private static int healFillColor(float frac) {
        return frac < 0.65f
                ? healLerpColor(0x2FE07A, 0xFFD873, frac / 0.65f)
                : healLerpColor(0xFFD873, 0xFF8A3D,
                        (frac - 0.65f) / 0.35f);
    }

    private static final IGuiOverlay HEAL_HUD = (gui, graphics, partialTick, width, height) -> {
        Minecraft mc = Minecraft.getInstance();
        OmniData data = ClientData.DATA;
        if (mc.player == null || mc.options.hideGui
                || !data.healUnlocked) {
            healBarAlpha = 0f;
            healShownUse = -1f;
            healSnapUse = -1f;
            healFrameNanos = 0L;
            healActivityNanos = 0L;
            return;
        }
        long nowNanos = System.nanoTime();
        float dt = healFrameNanos == 0L ? 0.016f
                : Math.min(0.1f,
                        (nowNanos - healFrameNanos) / 1e9f);
        healFrameNanos = nowNanos;
        // New sync snapshot? Extrapolate from it between
        // the server's 2/sec syncs (fill 1/6s, drain 1/20s)
        // and lerp the shown value toward that moving
        // target every frame - smooth, never tick-jumpy.
        if (data.healUse != healSnapUse
                || data.healChanneling != healSnapChanneling) {
            healSnapUse = data.healUse;
            healSnapChanneling = data.healChanneling;
            healSnapNanos = nowNanos;
        }
        float target = com.omni.power.HealUse.extrapolated(
                healSnapUse, healSnapChanneling,
                mc.player.hurtTime > 0,
                (nowNanos - healSnapNanos) / 1e9f);
        healShownUse = com.omni.power.HealUse.smoothStep(
                healShownUse, target, dt);
        // Server at the limit: snap the shown value to
        // full NOW (DEFECT3). Smoothing lags the fill and
        // extrapolation drains from the stop sync, so the
        // full state could render black/empty with no
        // Full text; displayUse below also forces it.
        if (com.omni.power.HealUse.isFull(data.healUse)) {
            healShownUse = 1f;
        }
        // Auto-hide idle fade: activity = channeling,
        // holding the key, or sitting at full (warning
        // stays). Idle + partly drained = fade out; the
        // server drain keeps running while hidden.
        if (data.healChanneling || HEAL.isDown()
                || com.omni.power.HealUse.isFull(data.healUse)) {
            healActivityNanos = nowNanos;
        }
        float idleSeconds = healActivityNanos == 0L
                ? 999f
                : (nowNanos - healActivityNanos) / 1e9f;
        boolean visible = com.omni.power.HealUse.barVisible(
                data.healChanneling, HEAL.isDown(),
                Math.max(healShownUse, data.healUse),
                idleSeconds);
        healBarAlpha = com.omni.power.HealUse.fadeStep(
                healBarAlpha, visible, dt);
        if (healBarAlpha < 0.02f) return;
        float a = healBarAlpha;
        // Display state from the SERVER value first
        // (DEFECT3): full = full fill + "Full", never a
        // black/empty track; label always drawn (0% too).
        float use = com.omni.power.HealUse.displayUse(
                data.healUse, healShownUse);
        boolean full = com.omni.power.HealUse.displayFull(
                data.healUse, healShownUse);

        String label = "\u2665 Heal [" + keyName(HEAL) + "]";
        String state = com.omni.power.HealUse.stateLabel(
                data.healUse, healShownUse);
        int pillW = Math.min(width - 12, Math.max(124,
                mc.font.width(label) + mc.font.width(state) + 30));
        int pillH = 19;
        int x = width / 2 - pillW / 2;
        int y = height - 111;

        // Near-full glow: soft amber halo, breathing pulse.
        float pulse = com.omni.power.HealUse.pulse(
                use, System.currentTimeMillis());
        if (pulse > 0.01f) {
            graphics.fill(x - 4, y - 4, x + pillW + 4,
                    y + pillH + 4,
                    healAlpha(0xFF9A3D, a * pulse * 0.16f));
            graphics.fill(x - 2, y - 2, x + pillW + 2,
                    y + pillH + 2,
                    healAlpha(0xFFB347, a * pulse * 0.28f));
        }
        // Pill body (corner-cut) + border that warms as
        // the bar fills.
        graphics.fill(x + 1, y, x + pillW - 1, y + pillH,
                healAlpha(0x101612, a * 0.88f));
        graphics.fill(x, y + 1, x + pillW, y + pillH - 1,
                healAlpha(0x101612, a * 0.88f));
        int border = healLerpColor(0x2E5C40, 0xFFB347,
                Math.max(0f, (use - 0.55f) / 0.45f));
        int borderCol = healAlpha(border,
                a * (0.75f + 0.25f * pulse));
        graphics.fill(x + 1, y, x + pillW - 1, y + 1, borderCol);
        graphics.fill(x + 1, y + pillH - 1, x + pillW - 1,
                y + pillH, borderCol);
        graphics.fill(x, y + 1, x + 1, y + pillH - 1, borderCol);
        graphics.fill(x + pillW - 1, y + 1, x + pillW,
                y + pillH - 1, borderCol);

        graphics.drawString(mc.font, label, x + 7, y + 3,
                healAlpha(full ? 0xFFB347 : 0xE8F5E9, a), true);
        // State text always: "Full" at the limit, else
        // the percent including 0% (DEFECT3).
        graphics.drawString(mc.font, state,
                x + pillW - 7 - mc.font.width(state), y + 3,
                healAlpha(full ? 0xFFB347 : 0xB9D8C0, a),
                true);

        // Track + gradient fill with a sub-pixel leading
        // edge (partial-alpha last column), sheen on top,
        // quarter notches. Width is a float end to end.
        int tx = x + 7, tw = pillW - 14;
        int ty = y + 13, th = 4;
        graphics.fill(tx, ty, tx + tw, ty + th,
                healAlpha(0x1C2A20, a * 0.95f));
        if (full) {
            // Full state: the whole track is filled amber
            // under the gradient, so it can never read as
            // a black/empty bar (DEFECT3).
            graphics.fill(tx, ty, tx + tw, ty + th,
                    healAlpha(0xFF8A3D, a));
        }
        float fillW = full ? tw : tw * use;
        int fullCols = (int) Math.floor(fillW);
        for (int i = 0; i < fullCols && i < tw; i++) {
            graphics.fill(tx + i, ty, tx + i + 1, ty + th,
                    healAlpha(healFillColor(
                            (i + 0.5f) / tw), a));
        }
        float edge = fillW - fullCols;
        if (edge > 0.02f && fullCols < tw) {
            graphics.fill(tx + fullCols, ty,
                    tx + fullCols + 1, ty + th,
                    healAlpha(healFillColor(
                            (fullCols + 0.5f) / tw), a * edge));
        }
        if (fillW > 1f) {
            int sheenW = Math.min(tw, Math.round(fillW));
            graphics.fill(tx, ty, tx + sheenW, ty + 1,
                    healAlpha(0xFFFFFF, a * 0.28f));
            graphics.fill(tx, ty + th - 1, tx + sheenW,
                    ty + th, healAlpha(0x000000, a * 0.22f));
        }
        for (int q = 1; q <= 3; q++) {
            int nx = tx + tw * q / 4;
            graphics.fill(nx, ty, nx + 1, ty + th,
                    healAlpha(0x101612, a * 0.55f));
        }
        // Bright leading cap while actively healing.
        if (data.healChanneling && fillW > 0.5f
                && fillW < tw - 0.5f) {
            int capX = tx + Math.round(fillW) - 1;
            graphics.fill(capX, ty - 1, capX + 2, ty + th + 1,
                    healAlpha(0xFFF3C4, a * 0.9f));
        }
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    };

    private static final IGuiOverlay ABILITY_HUD = (gui, graphics, partialTick, width, height) -> {
        OmniData data = ClientData.DATA;
        Minecraft mc0 = Minecraft.getInstance();
        if (mc0.player != null && !mc0.options.hideGui
                && !data.canUseSuitAbilities()) {
            String hint = flightHint();
            if (hint != null) {
                // Dev14: top-right stack (was top-centre),
                // actual bindings in the text, timed
                // auto-hide; Normal pill stacks below it.
                int capW = HudLayout.panelWidthCap(width);
                int w = Math.min(capW,
                        mc0.font.width(hint) + 14);
                int x = HudLayout.panelLeft(width, w);
                int y = HudLayout.stackTop(mc0.player != null
                        && !mc0.player.getActiveEffects()
                                .isEmpty());
                graphics.fill(x, y, x + w, y + 15,
                        0xB0101016);
                graphics.fill(x + w - 2, y, x + w, y + 15,
                        0xFFFFB347);
                int textMax = w - 14;
                int textW = mc0.font.width(hint);
                if (textW <= textMax) {
                    graphics.drawString(mc0.font, hint,
                            x + w - 7 - textW, y + 3,
                            0xFFFFB347, true);
                } else {
                    float scale = textMax / (float) textW;
                    graphics.pose().pushPose();
                    graphics.pose().translate(x + 7, y + 3, 0);
                    graphics.pose().scale(scale, scale, 1f);
                    graphics.drawString(mc0.font, hint, 0, 0,
                            0xFFFFB347, false);
                    graphics.pose().popPose();
                }
            }
        }
        // Worn suit (Battle + locked suit, ANY Main Power or
        // none - shared suits included): VisorHud owns the
        // suit HUD with the faceplate closed, and faceplate
        // open hides suit HUD entirely (dead-suit hint only,
        // in VisorHud). The generic bar always steps aside
        // so icons/Power are never double-drawn (dev9).
        if (data.canUseSuitAbilities()) return;
        if (!data.isAwakened()) return;
        Power power = Powers.byId(data.powerId);
        if (power == null || power.abilities().isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui) return;
        // ARCHEART with no live locked suit: HUD is the
        // clean pill only (Normal pill, or the no-suit
        // Workshop pill in Battle) - no slot icons, no
        // selected-feature name, no stamina/Power bar.
        if (power.id().equals("archeart")
                && !data.hasLiveLockedSuit()) {
            drawNormalPill(graphics, mc, data, width, height);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            return;
        }

        java.util.List<Ability> visible = power.abilities(); // 5 moves
        int count = visible.size();
        int selected = Math.floorMod(data.selectedSlot, visible.size());
        String selectionKey = data.powerId + ":" + selected
                + ":" + data.battleMode
                + (power.id().equals("wood") && selected == 3
                        ? ":" + data.buildPiece : "");
        if (!selectionKey.equals(lastSelectionKey)) {
            lastSelectionKey = selectionKey;
            selectionChangedAt = System.currentTimeMillis();
        }
        float nameAlpha = fadeAlpha(System.currentTimeMillis() - selectionChangedAt,
                150, 2000, 2500);
        // Client HUD scale config (omni-client.toml, default 1).
        double hudScale = com.omni.OmniConfig.hudScale();
        int slot = Math.max(10, (int) Math.round(18 * hudScale));
        int gap = Math.max(1, (int) Math.round(2 * hudScale));
        int barH = count * slot + (count - 1) * gap;
        int right = width - 6;
        int slotX = right - slot;
        int bottom = height - 18;
        int top = bottom - barH;
        int accent = 0xFF000000 | power.color();

        // NO power name plate / tier / level text on HUD
        // (v2.1.0 clean HUD - that info lives in the K screen).
        // BATTLE: 5 move icons (bottom-right column, same
        // anchor as VisorHud), charge bar + number, selected
        // name pill above the column, red mode dot.
        // NORMAL (dev9, owner: abilities were showing in
        // Normal and hiding/moving in Battle): NO ability
        // icons, NO stamina bar - one small mode pill in the
        // bottom-right corner saying how to enter Battle.
        // Status timers (Soul Sword / Giant Tree), the heal
        // channel bar and the cast announcement still show
        // in both modes; they are feedback, not clutter.
        // Warden BLINDNESS (v2.3.0): you see NOTHING of the world.
        // Heavy black overlay; v2.4.0 only vibration-lit blocks
        // (drawn in the world) and this HUD remain. No outlines.
        // Server also applies real Blindness + Darkness effects.
        if (WardenClient.localInForm()) {
            graphics.fill(0, 0, width, height, 0xA8000000); // dev60 old masterpiece heavy black (dev44 0x55 clearer REJECTED - ground showed)
            // Extra-dark edges so even the centre glow reads blind.
            int edge = 70;
            for (int i = 0; i < edge; i += 5) {
                int alpha = (int) (40 * (1f - (float) i / edge));
                int col = (alpha << 24);
                graphics.fill(i, 0, i + 5, height, col);
                graphics.fill(width - i - 5, 0, width - i, height, col);
                graphics.fill(0, i, width, i + 5, col);
                graphics.fill(0, height - i - 5, width, height - i, col);
            }
        }
        // Numeric HP beside hearts ONLY above 20 hearts
        // (max HP > 40); hearts themselves are pure vanilla.
        if (mc.player != null && mc.player.getMaxHealth() > 40f) {
            int rows = (int) Math.ceil(mc.player.getMaxHealth() / 20f);
            int rowH = Math.max(10 - (rows - 2), 3);
            String hpText = (int) Math.ceil(mc.player.getHealth())
                    + "/" + (int) mc.player.getMaxHealth();
            // Above the armor row (armor sits 10px above the
            // top heart row; dev9 fix - text used to sit ON
            // the armor icons at high HP).
            graphics.drawString(mc.font, hpText, width / 2 - 91,
                    height - 39 - (rows - 1) * rowH - 20,
                    0xFFFFFFFF, true);
        }
        if (data.battleMode) {
            graphics.fill(right - 5, top - 9, right, top - 4,
                    0xFFFF4444);
        }
        if (data.battleMode && data.healUnlocked) {
            int heartColor = com.omni.power.HealUse
                    .isFull(data.healUse)
                    ? 0xFFFFB347 : 0xFF55FF88;
            graphics.drawString(mc.font, "\u2665", right - 15, top - 11, heartColor, true);
        }
        // Spectral Soul Sword timer/cooldown (v3.4.0): small
        // sword icon + seconds above the ability bar. Lilac =
        // active, grey = cooling down, hidden when ready.
        if (data.battleMode && power.id().equals("spectral")) {
            boolean active = data.spectralSwordSeconds > 0;
            String label = !data.soulSwordEnabled
                    ? "\u25c6 Sword OFF (double-sneak)"
                    : active
                    ? "\u25c6 Sword ON " + data.spectralSwordSeconds + "s"
                    : data.spectralSwordCooldownSeconds > 0
                    ? "\u25c6 Sword CD " + data.spectralSwordCooldownSeconds + "s"
                    : "\u25c6 Sword ON ready (double-sneak)";
            int labelW = mc.font.width(label);
            int pillX = right - labelW - 22;
            int pillY = top - 48;
            graphics.fill(pillX - 3, pillY - 2, right + 1, pillY + 15,
                    0xB0141020);
            graphics.blit(new net.minecraft.resources.ResourceLocation(
                            "omni", "textures/gui/power/spectral.png"),
                    pillX, pillY, 13, 13, 0f, 0f, 64, 64, 64, 64);
            if (!active) {
                graphics.fill(pillX, pillY, pillX + 13, pillY + 13,
                        0xAA000000);
            }
            graphics.drawString(mc.font, label, pillX + 16, pillY + 3,
                    active ? 0xFFD8BFF6 : 0xFF9A93AD, true);
        }

        // Giant Tree domain timer pill (Wood ult active).
        if (data.battleMode && power.id().equals("wood") && data.treeSeconds > 0) {
            String label = "Giant Tree " + data.treeSeconds
                    + "s - recast ult = collapse";
            int labelW = mc.font.width(label);
            int pillX = right - labelW - 22;
            int pillY = top - 48;
            graphics.fill(pillX - 3, pillY - 2, right + 1, pillY + 15,
                    0xB0102010);
            graphics.blit(new net.minecraft.resources.ResourceLocation(
                            "omni", "textures/gui/ability/wood_4.png"),
                    pillX, pillY, 13, 13, 0f, 0f, 64, 64, 64, 64);
            graphics.drawString(mc.font, label, pillX + 16, pillY + 3,
                    0xFF9BE15D, true);
        }

        // Storm Fly timer pill (both modes - flight is
        // usable in Normal): seconds left + actual
        // surge/land bindings, short (HelpTip rule).
        if (power.id().equals("stormborn") && mc.player != null
                && StormFlyClient.isFlying(mc.player.getId())) {
            String label = "\u26a1 Storm Fly "
                    + StormFlyClient.remainingSeconds(
                            mc.player.getId())
                    + "s \u00b7 [" + keyName(mc.options.keySprint)
                    + "] surge \u00b7 ["
                    + keyName(mc.options.keyShift) + "] land";
            int labelW = mc.font.width(label);
            int pillX = right - labelW - 22;
            int pillY = top - 48;
            graphics.fill(pillX - 3, pillY - 2, right + 1,
                    pillY + 15, 0xB0101826);
            graphics.blit(new net.minecraft.resources.ResourceLocation(
                            "omni",
                            "textures/gui/ability/stormborn_3.png"),
                    pillX, pillY, 13, 13, 0f, 0f, 64, 64, 64, 64);
            graphics.drawString(mc.font, label, pillX + 16,
                    pillY + 3, 0xFF9BE7FF, true);
        }

        if (!data.battleMode) {
            // Normal GUI only: pill, NO Battle ability
            // slots / stamina / selected name. Battle
            // shows the full ability column below.
            drawNormalPill(graphics, mc, data, width, height);
            return;
        }

        // charge (stamina) bar: wider, number under it
        int stamW = 7;
        int stamX = slotX - gap - stamW;
        graphics.fill(stamX - 1, top - 1, stamX + stamW + 1, bottom + 1, 0xFF000000);
        graphics.fill(stamX, top, stamX + stamW, bottom, 0xB01A1A22);
        // Smooth charge: exponential lerp toward server value using
        // real frame dt, so regen/spend never jumps (sync is 2/sec).
        long nowNanos = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016f
                : Math.min(0.1f, (nowNanos - lastFrameNanos) / 1e9f);
        lastFrameNanos = nowNanos;
        if (shownStamina < 0f) shownStamina = data.stamina;
        float k = 1f - (float) Math.exp(-dt * 10f);
        shownStamina += (data.stamina - shownStamina) * k;
        if (Math.abs(data.stamina - shownStamina) < 0.05f) {
            shownStamina = data.stamina;
        }
        // Exact full: never display 99/100 or a 1px gap.
        if (data.stamina >= data.maxStamina() - 0.01f) {
            shownStamina = data.maxStamina();
        }
        // Highlight slide (v2.7.0 Z/X/arrows): glide toward the
        // selected slot; wrap jumps snap instead of sliding across.
        if (shownSlot < 0f || Math.abs(selected - shownSlot) > 1.5f) {
            shownSlot = selected;
        } else {
            float ks = 1f - (float) Math.exp(-dt * 14f);
            shownSlot += (selected - shownSlot) * ks;
            if (Math.abs(selected - shownSlot) < 0.01f) shownSlot = selected;
        }
        float frac = Math.max(0f, Math.min(1f, shownStamina / data.maxStamina()));
        int fillH = Math.round(barH * frac);
        graphics.fill(stamX, bottom - fillH, stamX + stamW, bottom, accent);
        String charge = Math.round(shownStamina) + "/" + (int) data.maxStamina();
        graphics.drawString(mc.font, charge,
                stamX + stamW - mc.font.width(charge), bottom + 3,
                0xFFFFFFFF, true);
        // ability slots (icon index = position in ability list)
        for (int i = 0; i < visible.size(); i++) {
            Ability ability = visible.get(i);
            int iconIdx = i; // icon index = list position
            // ARCHEART slots 1-3 are universal abilities,
            // all open from the start (no tier gate).
            boolean archeart = power.id().equals("archeart");
            boolean unlocked = true; // dev26: no mastery
            boolean isSelected = i == selected;
            int y = top + i * (slot + gap);
            // Yellow/gold border = ULTIMATE ONLY (dev32,
            // owner), every power + suit. Slots 1-4 keep
            // the plain dark border even when selected;
            // selection itself uses the power accent below.
            graphics.fill(slotX - 1, y - 1, slotX + slot + 1, y + slot + 1,
                    AbilityOutline.borderColor(i, isSelected,
                            0xFF3A3A44, 0xFF3A3A44));
            graphics.fill(slotX, y, slotX + slot, y + slot,
                    isSelected ? 0xE62A2A35 : 0xC614141B);
            graphics.blit(new net.minecraft.resources.ResourceLocation("omni",
                            archeart ? suitAbilityIcon(data, i)
                                    : "textures/gui/ability/" + power.id() + "_" + iconIdx + ".png"),
                    slotX + 2, y + 1, 14, 14, 0f, 0f, 64, 64, 64, 64);
            // No cost numbers beside slots (clean HUD). Dim the
            // icon if locked or not enough charge to cast it.
            float cost = OmniData.effectiveCost(ability.staminaCost());
            if (archeart) {
                // Dim empty slots / dead suit; veil by suit
                // Power vs ability cost (stamina never pays).
                int suitCost = suitSlotPowerCost(data, i);
                if (suitCost < 0 || data.isSuitDead()) {
                    graphics.fill(slotX, y, slotX + slot,
                            y + slot, 0x99000000);
                } else if (data.totalSuitPower() < suitCost) {
                    graphics.fill(slotX, y, slotX + slot,
                            y + slot, 0xAA331111);
                }
            } else if (unlocked && shownStamina < cost) {
                // Smooth cooldown sweep: dark veil shrinks from the
                // top as charge refills toward this move's cost.
                float missing = 1f - Math.max(0f, shownStamina / cost);
                int veilH = Math.round(slot * missing);
                graphics.fill(slotX, y, slotX + slot, y + veilH, 0xAA000000);
            }
            // Cooldown sweep (v3.5.0): dark veil + seconds.
            long cdEnd = i < data.abilityCooldownEnd.length
                    ? data.abilityCooldownEnd[i] : 0;
            long cdNow = mc.level != null ? mc.level.getGameTime() : 0;
            if (unlocked && cdEnd > cdNow) {
                float cdFrac = Math.min(1f, (cdEnd - cdNow)
                        / (float) Math.max(1, ability.cooldownTicks()));
                int veilH = Math.round(slot * cdFrac);
                graphics.fill(slotX, y + slot - veilH,
                        slotX + slot, y + slot, 0xB0000000);
                long cdSec = (cdEnd - cdNow + 19) / 20;
                if (cdSec >= 2) {
                    String cdTxt = cdSec + "s";
                    graphics.drawString(mc.font, cdTxt,
                            slotX + slot / 2 - mc.font.width(cdTxt) / 2,
                            y + 5, 0xFFFFFFFF, true);
                }
            }
            if (!unlocked) {
                graphics.fill(slotX, y, slotX + slot, y + slot, 0x66000000);
            }
        }
        // Selected-move name pill ABOVE the column (dev9: it
        // used to sit left of the selected slot, which put it
        // over the hunger bar at GUI scale 3 for bottom
        // slots). Right-aligned, fades after ~2.5s, re-shows
        // on selection change and on entering Battle.
        if (nameAlpha > 0.03f) {
            Ability ability = visible.get(selected);
            boolean archeart = power.id().equals("archeart");
            boolean unlocked = true; // dev26: no mastery
            float cost = OmniData.effectiveCost(
                    ability.staminaCost());
            String name = archeart
                    ? suitSlotDisplayName(data, selected)
                            + (suitSlotPowerCost(data, selected) >= 0
                                    ? " [" + keyName(USE_ABILITY)
                                            + "] \u00b7 \u26a1"
                                            + suitSlotPowerCost(
                                                    data, selected)
                                    : " \u00b7 assign in Workshop ["
                                            + keyName(OPEN_SCREEN)
                                            + "]")
                    : ability.name()
                    + " [" + keyName(USE_ABILITY) + "] \u00b7 "
                            + (int) cost;
            // Wood Build: current piece + double-sneak hint.
            if (power.id().equals("wood") && selected == 3
                    && unlocked) {
                int piece = Math.floorMod(data.buildPiece,
                        com.omni.power.WoodBuild.NAMES.length);
                name = "Wood Build: "
                        + com.omni.power.WoodBuild.NAMES[piece]
                        + " [" + keyName(USE_ABILITY) + "] \u00b7 "
                        + (int) com.omni.power.WoodBuild
                                .costOf(piece)
                        + " \u00b7 double-sneak = change";
            }
            // Meteor Call: cooldown timer on the selected slot.
            if (power.id().equals("emberheart") && selected == 2
                    && unlocked) {
                long nowTick = mc.level != null
                        ? mc.level.getGameTime() : 0;
                if (data.meteorCooldownEnd > nowTick) {
                    long sec = (data.meteorCooldownEnd - nowTick
                            + 19) / 20;
                    name = "Meteor Call \u00b7 ready in " + sec + "s";
                }
            }
            int nameW = mc.font.width(name);
            int nameY = top - 28;
            int bgA = (int) (0xB0 * nameAlpha);
            int txA = (int) (0xFF * nameAlpha);
            graphics.fill(right - nameW - 6, nameY - 2,
                    right + 1, nameY + 11,
                    (bgA << 24) | 0x101016);
            graphics.drawString(mc.font, name,
                    right - nameW - 2, nameY,
                    (txA << 24) | 0xFFFFFF, true);
        }

        // Sliding selection frame (drawn last, over slot
        // borders). Yellow/gold only when the ultimate is
        // selected (dev32); slots 1-4 use the power accent,
        // never the ultimate outline.
        int frameY = top + Math.round(shownSlot * (slot + gap));
        int frame = AbilityOutline.selectionFrameColor(
                selected, accent);
        graphics.fill(slotX - 1, frameY - 1, slotX + slot + 1, frameY, frame);
        graphics.fill(slotX - 1, frameY + slot, slotX + slot + 1, frameY + slot + 1, frame);
        graphics.fill(slotX - 1, frameY, slotX, frameY + slot, frame);
        graphics.fill(slotX + slot, frameY, slotX + slot + 1, frameY + slot, frame);

        drawCastLabel(graphics, mc, power, width, height);

        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    };

}
