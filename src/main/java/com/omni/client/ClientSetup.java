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

/** Keybinds (R/V/K/H/B) + compact stamina HUD. Client only. */
public class ClientSetup {
    public static final KeyMapping USE_ABILITY = new KeyMapping(
            "key.omni.use_ability", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_R, "key.categories.omni");
    public static final KeyMapping CYCLE_SLOT = new KeyMapping(
            "key.omni.cycle_slot", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_V, "key.categories.omni");
    public static final KeyMapping OPEN_SCREEN = new KeyMapping(
            "key.omni.open_screen", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_K, "key.categories.omni");
    public static final KeyMapping HEAL = new KeyMapping(
            "key.omni.heal", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_H, "key.categories.omni");
    public static final KeyMapping TOGGLE_MODE = new KeyMapping(
            "key.omni.toggle_mode", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_B, "key.categories.omni");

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
        });
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            e.register(USE_ABILITY);
            e.register(CYCLE_SLOT);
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
        MinecraftForge.EVENT_BUS.addListener(CastAnimations::onRenderPlayerPre);
        MinecraftForge.EVENT_BUS.addListener(CastAnimations::onRenderPlayerPost);
        MinecraftForge.EVENT_BUS.addListener(CastAnimations::onRenderHand);
        MinecraftForge.EVENT_BUS.addListener(ClientSetup::clientTick);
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

    private static void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) return;
        while (USE_ABILITY.consumeClick()) {
            ModNetwork.CHANNEL.sendToServer(new UseAbilityPacket());
        }
        while (CYCLE_SLOT.consumeClick()) {
            ModNetwork.CHANNEL.sendToServer(new CycleSlotPacket());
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
     * COMPACT bottom-right ability bar (v2.0.0: ~65% of the old size
     * so it stops eating the screen). Small 18px slots, thin stamina
     * bar, tiny name plate, heal indicator. Shows COMMON + chosen
     * branch abilities only. Nothing over the hotbar/chat.
     */
    private static final IGuiOverlay ABILITY_HUD = (gui, graphics, partialTick, width, height) -> {
        OmniData data = ClientData.DATA;
        if (!data.isAwakened()) return;
        Power power = Powers.byId(data.powerId);
        if (power == null || power.abilities().isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui) return;

        java.util.List<Ability> visible =
                com.omni.power.Branches.visible(power, data.branchFor(power.id()));
        int count = visible.size();
        int mastery = data.masteryLevel(power.id());
        int selected = Math.floorMod(data.selectedSlot, count);
        int slot = 18, gap = 2;
        int barH = count * slot + (count - 1) * gap;
        int right = width - 6;
        int slotX = right - slot;
        int bottom = height - 18;
        int top = bottom - barH;
        int accent = 0xFF000000 | power.color();

        // tiny power plate above the slots
        String title = power.displayName() + " M" + mastery
                + " Lv" + data.peakLevel
                + (data.battleMode ? " ⚔BATTLE" : " 🕊NORMAL");
        int titleW = mc.font.width(title);
        int plateX = right - titleW - 16;
        graphics.fill(plateX, top - 14, right, top - 2, 0xB0101016);
        graphics.fill(plateX, top - 14, plateX + 2, top - 2, accent);
        graphics.blit(new net.minecraft.resources.ResourceLocation("omni",
                        "textures/gui/power/" + power.id() + ".png"),
                plateX + 3, top - 13, 10, 10, 0f, 0f, 32, 32, 32, 32);
        graphics.drawString(mc.font, title, plateX + 15, top - 12, 0xFFFFFFFF, true);

        // thin vertical stamina bar
        int stamW = 4;
        int stamX = slotX - gap - stamW;
        graphics.fill(stamX - 1, top - 1, stamX + stamW + 1, bottom + 1, 0xFF000000);
        graphics.fill(stamX, top, stamX + stamW, bottom, 0xB01A1A22);
        float frac = Math.max(0f, Math.min(1f, data.stamina / data.maxStamina()));
        int fillH = (int) (barH * frac);
        graphics.fill(stamX, bottom - fillH, stamX + stamW, bottom, accent);

        // ability slots (icon index = position in full ability list)
        for (int i = 0; i < count; i++) {
            Ability ability = visible.get(i);
            int iconIdx = com.omni.power.Branches.iconIndex(power, ability);
            boolean unlocked = mastery >= ability.unlockMastery();
            boolean isSelected = i == selected;
            int y = top + i * (slot + gap);
            graphics.fill(slotX - 1, y - 1, slotX + slot + 1, y + slot + 1,
                    isSelected ? accent : 0xFF3A3A44);
            graphics.fill(slotX, y, slotX + slot, y + slot,
                    isSelected ? 0xE62A2A35 : 0xC614141B);
            graphics.blit(new net.minecraft.resources.ResourceLocation("omni",
                            "textures/gui/ability/" + power.id() + "_" + iconIdx + ".png"),
                    slotX + 2, y + 1, 14, 14, 0f, 0f, 32, 32, 32, 32);
            String label = unlocked
                    ? String.valueOf((int) OmniData.effectiveCost(
                            ability.staminaCost(), mastery))
                    : "M" + ability.unlockMastery();
            // cost in tiny plate to the left of the slot
            graphics.drawString(mc.font, label,
                    stamX - 3 - mc.font.width(label), y + 5,
                    unlocked ? 0xFFFFFFFF : 0xFF888892, true);
            if (!unlocked) {
                graphics.fill(slotX, y, slotX + slot, y + slot, 0x66000000);
            }
            if (!data.battleMode && ability.violent()) {
                // Attack locked in Normal Mode: heavy dim + red tint.
                graphics.fill(slotX, y, slotX + slot, y + slot, 0x99551111);
            }
            if (isSelected) {
                String name = ability.name() + (unlocked ? " [R]" : " LOCKED");
                int nameW = mc.font.width(name);
                int nameX = stamX - 22 - nameW;
                graphics.fill(nameX - 3, y + 3, stamX - 18, y + 15, 0xB0101016);
                graphics.drawString(mc.font, name, nameX, y + 5, 0xFFFFFFFF, true);
            }
        }

        // heal indicator + branch hint + key hints (one small line)
        String heal;
        int healColor;
        if (!data.healUnlocked) {
            heal = "[H] heal " + data.witchKills + "/3W " + data.golemKills + "/2G";
            healColor = 0xFF9999A3;
        } else {
            long now = mc.level != null ? mc.level.getGameTime() : 0;
            long left = data.healCooldownEnd - now;
            heal = left > 0 ? "[H] heal " + ((left + 19) / 20) + "s"
                    : "[H] heal +" + (int) OmniData.healAmount(data.peakLevel);
            healColor = left > 0 ? 0xFFCCAA55 : 0xFF55FF88;
        }
        String branchHint = data.branchFor(power.id()) == null
                && mastery >= com.omni.power.Branches.BRANCH_MASTERY
                ? "  CHOOSE BRANCH [K]" : "";
        String hints = heal + branchHint
                + (data.battleMode ? "  [B] normal" : "  [B] BATTLE")
                + "  [V] [K]";
        graphics.drawString(mc.font, hints,
                right - mc.font.width(hints), bottom + 3, healColor, true);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    };

}
