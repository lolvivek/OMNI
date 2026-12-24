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
                e.registerEntityRenderer(com.omni.OmniMod.THUNDER_WEAPON.get(),
                        ThunderWeaponRenderer::new);
                e.registerEntityRenderer(com.omni.OmniMod.SPECTRAL_MODEL.get(),
                        SpectralModelRenderer::new);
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
        MinecraftForge.EVENT_BUS.addListener(WoodBuildPreview::render);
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

    private static boolean castWasDown = false;
    private static boolean whipHolding = false;
    private static boolean attackWasDown = false;
    private static boolean useWasDown = false;
    private static boolean dropWasDown = false;
    private static boolean healWasDown = false;
    private static boolean jumpWasDown = false;
    private static long clientTickCount = 0;
    private static long lastBuildRepeatTick = -100;

    private static void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        WardenClient.clientTick();
        if (mc.player == null || mc.screen != null) {
            castWasDown = USE_ABILITY.isDown();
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
                && cdata.masteryLevel("wood") >= 60
                && mc.player != null && !mc.player.isShiftKeyDown();
        clientTickCount++;
        boolean whipSlot = cdata.isAwakened()
                && cdata.powerId.equals("wood")
                && cdata.selectedSlot == 0;
        if (castDown && !castWasDown) {
            ModNetwork.CHANNEL.sendToServer(new UseAbilityPacket());
            lastBuildRepeatTick = clientTickCount;
            whipHolding = whipSlot;
        }
        boolean jumpDown = mc.options.keyJump.isDown();
        if (whipHolding && jumpDown && !jumpWasDown) {
            // Jump while grappling = launch with momentum.
            ModNetwork.CHANNEL.sendToServer(
                    new com.omni.network.CastReleasePacket(true));
            whipHolding = false;
        }
        jumpWasDown = jumpDown;
        if (!castDown && castWasDown && whipHolding) {
            // Wood Whip release: throw / detach grapple.
            ModNetwork.CHANNEL.sendToServer(
                    new com.omni.network.CastReleasePacket());
            whipHolding = false;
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
        String selectionKey = data.powerId + ":" + selected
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
        // Numeric HP beside hearts ONLY above 20 hearts
        // (max HP > 40); hearts themselves are pure vanilla.
        if (mc.player != null && mc.player.getMaxHealth() > 40f) {
            int rows = (int) Math.ceil(mc.player.getMaxHealth() / 20f);
            int rowH = Math.max(10 - (rows - 2), 3);
            String hpText = (int) Math.ceil(mc.player.getHealth())
                    + "/" + (int) mc.player.getMaxHealth();
            graphics.drawString(mc.font, hpText, width / 2 - 91,
                    height - 39 - (rows - 1) * rowH - 10,
                    0xFFFFFFFF, true);
        }
        // Hold-to-heal channel bar (small, above hotbar centre).
        if (HEAL.isDown() && data.healUnlocked && mc.player != null) {
            int bw = 64, bx = width / 2 - bw / 2, by = height - 58;
            float frac = mc.player.getHealth()
                    / Math.max(1f, mc.player.getMaxHealth());
            graphics.fill(bx - 1, by - 1, bx + bw + 1, by + 6, 0xC0000000);
            graphics.fill(bx, by, bx + bw, by + 5, 0xB01A2A1A);
            graphics.fill(bx, by, bx + (int) (bw * frac), by + 5,
                    0xFF55FF88);
            graphics.drawString(mc.font, "\u2665",
                    bx - 11, by - 2, 0xFF55FF88, true);
        }
        int dotColor = data.battleMode ? 0xFFFF4444 : 0xFF44DD77;
        graphics.fill(right - 5, top - 9, right, top - 4, dotColor);
        if (data.healUnlocked) {
            long now = mc.level != null ? mc.level.getGameTime() : 0;
            int heartColor = data.healCooldownEnd > now ? 0xFF888892 : 0xFF55FF88;
            graphics.drawString(mc.font, "\u2665", right - 15, top - 11, heartColor, true);
        }
        // Spectral Soul Sword timer/cooldown (v3.4.0): small
        // sword icon + seconds above the ability bar. Lilac =
        // active, grey = cooling down, hidden when ready.
        if (power.id().equals("spectral")) {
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
            int pillY = top - 27;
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
        if (power.id().equals("wood") && data.treeSeconds > 0) {
            String label = "Giant Tree " + data.treeSeconds
                    + "s - recast ult = collapse";
            int labelW = mc.font.width(label);
            int pillX = right - labelW - 22;
            int pillY = top - 27;
            graphics.fill(pillX - 3, pillY - 2, right + 1, pillY + 15,
                    0xB0102010);
            graphics.blit(new net.minecraft.resources.ResourceLocation(
                            "omni", "textures/gui/ability/wood_4.png"),
                    pillX, pillY, 13, 13, 0f, 0f, 64, 64, 64, 64);
            graphics.drawString(mc.font, label, pillX + 16, pillY + 3,
                    0xFF9BE15D, true);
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
            boolean unlocked = mastery >= ability.unlockMastery();
            boolean isSelected = i == selected;
            int y = top + i * (slot + gap);
            boolean isUlt = i == visible.size() - 1;
            graphics.fill(slotX - 1, y - 1, slotX + slot + 1, y + slot + 1,
                    isUlt ? 0xFFFFC94D : 0xFF3A3A44);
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
            if (!data.battleMode && ability.violent()) {
                // Attack locked in Normal Mode: heavy dim + red tint.
                graphics.fill(slotX, y, slotX + slot, y + slot, 0x99551111);
            }
            if (isSelected && nameAlpha > 0.03f) {
                String name = ability.name() + (unlocked
                        ? " [" + keyName(USE_ABILITY) + "] \u00b7 " + (int) cost
                        : " \u00b7 M" + ability.unlockMastery());
                // Wood Build: current piece + double-sneak hint.
                if (power.id().equals("wood") && i == 3 && unlocked) {
                    int piece = Math.floorMod(data.buildPiece,
                            com.omni.power.WoodBuild.NAMES.length);
                    name = "Wood Build: "
                            + com.omni.power.WoodBuild.NAMES[piece]
                            + " [" + keyName(USE_ABILITY) + "] \u00b7 "
                            + (int) com.omni.power.WoodBuild.costOf(piece)
                            + " \u00b7 double-sneak = change";
                }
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
