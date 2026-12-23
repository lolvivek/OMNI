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
                ;
    }

    public static void init(IEventBus modBus) {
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
        });
        modBus.addListener((RegisterGuiOverlaysEvent e) ->
                e.registerAbove(VanillaGuiOverlay.EXPERIENCE_BAR.id(),
                        "omni_ability_bar", ABILITY_HUD));
        // Casting animations (v1.6.0): pose layer on player renderers
        // + arm hiding + first-person hand lift.
        modBus.addListener(ClientSetup::addCastLayer);
        modBus.addListener((net.minecraftforge.client.event.EntityRenderersEvent.RegisterRenderers e) -> {
                e.registerEntityRenderer(com.omni.OmniMod.ICE_CRYSTAL.get(),
                        IceCrystalRenderer::new);
                e.registerEntityRenderer(com.omni.OmniMod.WOOD_MODEL.get(),
                        WoodModelRenderer::new);
        });
        MinecraftForge.EVENT_BUS.addListener(CastAnimations::onRenderPlayerPre);
        MinecraftForge.EVENT_BUS.addListener(CastAnimations::onRenderPlayerPost);
        MinecraftForge.EVENT_BUS.addListener(CastAnimations::onRenderHand);
        MinecraftForge.EVENT_BUS.addListener(ClientSetup::clientTick);
        MinecraftForge.EVENT_BUS.addListener(ClientSetup::wardenRenderPre);
        MinecraftForge.EVENT_BUS.addListener(ClientSetup::wardenRenderPost);
        MinecraftForge.EVENT_BUS.addListener(
                (net.minecraftforge.client.event.RenderLevelStageEvent e) ->
                        WardenClient.renderSenses(e));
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

    private static void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        WardenClient.clientTick();
        if (mc.player == null || mc.screen != null) return;
        while (USE_ABILITY.consumeClick()) {
            ModNetwork.CHANNEL.sendToServer(new UseAbilityPacket());
        }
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
        while (HEAL.consumeClick()) {
            ModNetwork.CHANNEL.sendToServer(new HealPacket());
        }
        while (TOGGLE_MODE.consumeClick()) {
            ModNetwork.CHANNEL.sendToServer(new ToggleModePacket());
        }
    }

    /**
     * COMPACT bottom-right ability bar. Small 18px slots, thin stamina
     * bar, tiny name plate. Always the power's 5 real moves
     * (v2.1.0: no branching tree), locked ones dimmed with their
     * mastery requirement. No hint text lines (v2.0.1) - heal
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

    private static final IGuiOverlay ABILITY_HUD = (gui, graphics, partialTick, width, height) -> {
        OmniData data = ClientData.DATA;
        if (!data.isAwakened()) return;
        Power power = Powers.byId(data.powerId);
        if (power == null || power.abilities().isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui) return;

        java.util.List<Ability> visible = power.abilities(); // 5 moves
        int count = visible.size();
        int mastery = data.masteryLevel(power.id());
        int selected = Math.floorMod(data.selectedSlot, visible.size());
        String selectionKey = data.powerId + ":" + selected;
        if (!selectionKey.equals(lastSelectionKey)) {
            lastSelectionKey = selectionKey;
            selectionChangedAt = System.currentTimeMillis();
        }
        float nameAlpha = fadeAlpha(System.currentTimeMillis() - selectionChangedAt,
                150, 2000, 2500);
        int slot = 18, gap = 2;
        int barH = count * slot + (count - 1) * gap;
        int right = width - 6;
        int slotX = right - slot;
        int bottom = height - 18;
        int top = bottom - barH;
        int accent = 0xFF000000 | power.color();

        // NO power name plate / mastery / level text on HUD
        // (v2.1.0 clean HUD - that info lives in the K screen).
        // Just: 5 move icons, charge bar + number, selected name,
        // and a tiny mode dot (red = Battle, green = Normal).
        // Warden BLINDNESS (v2.3.0): you see NOTHING of the world.
        // Heavy black overlay; v2.4.0 only vibration-lit blocks
        // (drawn in the world) and this HUD remain. No outlines.
        // Server also applies real Blindness + Darkness effects.
        if (WardenClient.localInForm()) {
            graphics.fill(0, 0, width, height, 0xA8000000);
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
        int dotColor = data.battleMode ? 0xFFFF4444 : 0xFF44DD77;
        graphics.fill(right - 5, top - 9, right, top - 4, dotColor);
        if (data.healUnlocked) {
            long now = mc.level != null ? mc.level.getGameTime() : 0;
            int heartColor = data.healCooldownEnd > now ? 0xFF888892 : 0xFF55FF88;
            graphics.drawString(mc.font, "\u2665", right - 15, top - 11, heartColor, true);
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
            boolean unlocked = mastery >= ability.unlockMastery();
            boolean isSelected = i == selected;
            int y = top + i * (slot + gap);
            graphics.fill(slotX - 1, y - 1, slotX + slot + 1, y + slot + 1,
                    0xFF3A3A44);
            graphics.fill(slotX, y, slotX + slot, y + slot,
                    isSelected ? 0xE62A2A35 : 0xC614141B);
            graphics.blit(new net.minecraft.resources.ResourceLocation("omni",
                            "textures/gui/ability/" + power.id() + "_" + iconIdx + ".png"),
                    slotX + 2, y + 1, 14, 14, 0f, 0f, 64, 64, 64, 64);
            // No cost numbers beside slots (clean HUD). Dim the
            // icon if locked or not enough charge to cast it.
            float cost = OmniData.effectiveCost(ability.staminaCost(), mastery);
            if (unlocked && shownStamina < cost) {
                // Smooth cooldown sweep: dark veil shrinks from the
                // top as charge refills toward this move's cost.
                float missing = 1f - Math.max(0f, shownStamina / cost);
                int veilH = Math.round(slot * missing);
                graphics.fill(slotX, y, slotX + slot, y + veilH, 0xAA000000);
            }
            if (!unlocked) {
                graphics.fill(slotX, y, slotX + slot, y + slot, 0x66000000);
            }
            if (!data.battleMode && ability.violent()) {
                // Attack locked in Normal Mode: heavy dim + red tint.
                graphics.fill(slotX, y, slotX + slot, y + slot, 0x99551111);
            }
            if (isSelected && nameAlpha > 0.03f) {
                String name = ability.name() + (unlocked
                        ? " [" + keyName(USE_ABILITY) + "] \u00b7 " + (int) cost
                        : " \u00b7 M" + ability.unlockMastery());
                // Meteor Call: cooldown timer on the selected slot.
                if (power.id().equals("emberheart") && i == 2 && unlocked) {
                    long nowTick = mc.level != null ? mc.level.getGameTime() : 0;
                    if (data.meteorCooldownEnd > nowTick) {
                        long sec = (data.meteorCooldownEnd - nowTick + 19) / 20;
                        name = "Meteor Call \u00b7 ready in " + sec + "s";
                    }
                }
                int nameW = mc.font.width(name);
                int nameX = stamX - 8 - nameW;
                int nameY = top + Math.round(shownSlot * (slot + gap));
                int bgA = (int) (0xB0 * nameAlpha);
                int txA = (int) (0xFF * nameAlpha);
                graphics.fill(nameX - 3, nameY + 3, stamX - 4, nameY + 15,
                        (bgA << 24) | 0x101016);
                graphics.drawString(mc.font, name, nameX, nameY + 5,
                        (txA << 24) | 0xFFFFFF, true);
            }
        }

        // Sliding selection frame (drawn last, over slot borders).
        int frameY = top + Math.round(shownSlot * (slot + gap));
        graphics.fill(slotX - 1, frameY - 1, slotX + slot + 1, frameY, accent);
        graphics.fill(slotX - 1, frameY + slot, slotX + slot + 1, frameY + slot + 1, accent);
        graphics.fill(slotX - 1, frameY, slotX, frameY + slot, accent);
        graphics.fill(slotX + slot, frameY, slotX + slot + 1, frameY + slot, accent);

        // Cast announcement: SMALL (0.6x) and LOW (just above the
        // hotbar), smooth fade, never blocks the view centre.
        float castAlpha = fadeAlpha(System.currentTimeMillis() - castLabelAt,
                120, 1100, 1600);
        if (!castLabel.isEmpty() && castAlpha > 0.03f) {
            float scale = 0.6f;
            int tw = mc.font.width(castLabel);
            graphics.pose().pushPose();
            graphics.pose().translate(width / 2f, height - 56, 0);
            graphics.pose().scale(scale, scale, 1f);
            int a = (int) (0xFF * castAlpha);
            graphics.drawString(mc.font, castLabel, -tw / 2, 0,
                    (a << 24) | (power.color() & 0xFFFFFF), true);
            graphics.pose().popPose();
        }

        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    };

}
