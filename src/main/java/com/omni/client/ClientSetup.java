package com.omni.client;

import com.omni.OmniMod;
import com.omni.capability.OmniData;
import com.omni.network.CycleSlotPacket;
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

/** Keybinds (R/V/K) + stamina HUD. Client only. */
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
        });
        modBus.addListener((RegisterGuiOverlaysEvent e) ->
                e.registerAbove(VanillaGuiOverlay.EXPERIENCE_BAR.id(),
                        "omni_ability_bar", ABILITY_HUD));
        MinecraftForge.EVENT_BUS.addListener(ClientSetup::clientTick);
        MinecraftForge.EVENT_BUS.addListener(ClientFx::onCameraAngles);
        MinecraftForge.EVENT_BUS.addListener(ClientFx::onFov);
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
    }

    /**
     * Bottom-right vertical ability bar (original code-drawn frames):
     * one dark framed slot per ability stacked vertically, selected slot
     * highlighted in the power colour, locked slots dimmed with their
     * mastery requirement, a bordered vertical stamina bar beside the
     * slots, power name plate on top and R/V key hints underneath.
     * Nothing is drawn over the hotbar or chat area.
     */
    private static final IGuiOverlay ABILITY_HUD = (gui, graphics, partialTick, width, height) -> {
        OmniData data = ClientData.DATA;
        if (!data.isAwakened()) return;
        Power power = Powers.byId(data.powerId);
        if (power == null || power.abilities().isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui) return;

        int count = power.abilities().size();
        int mastery = data.masteryLevel(power.id());
        int selected = Math.floorMod(data.selectedSlot, count);
        int slot = 26, gap = 3;
        int barH = count * slot + (count - 1) * gap;
        int right = width - 8;                 // right edge of the slots
        int slotX = right - slot;
        int bottom = height - 26;              // room for key hints below
        int top = bottom - barH;
        int accent = 0xFF000000 | power.color();

        // --- power name plate above the slots ---
        String title = power.displayName() + "  M" + mastery + "  " + (int) data.stamina + "/" + (int) data.maxStamina();
        int titleW = mc.font.width(title);
        int plateX = right - titleW - 26; // room for the 16px power logo
        graphics.fill(plateX, top - 20, right, top - 3, 0xB0101016);
        graphics.fill(plateX, top - 20, plateX + 3, top - 3, accent);
        graphics.blit(new net.minecraft.resources.ResourceLocation("omni",
                        "textures/gui/power/" + power.id() + ".png"),
                plateX + 5, top - 19, 16, 16, 0f, 0f, 32, 32, 32, 32);
        graphics.drawString(mc.font, title, plateX + 23, top - 15, 0xFFFFFFFF, true);

        // --- vertical stamina bar, left of the slots ---
        int stamW = 7;
        int stamX = slotX - gap - stamW;
        graphics.fill(stamX - 1, top - 1, stamX + stamW + 1, bottom + 1, 0xFF000000);
        graphics.fill(stamX, top, stamX + stamW, bottom, 0xB01A1A22);
        float frac = Math.max(0f, Math.min(1f, data.stamina / data.maxStamina()));
        int fillH = (int) (barH * frac);
        graphics.fill(stamX, bottom - fillH, stamX + stamW, bottom, accent);
        // tick marks every quarter
        for (int i = 1; i < 4; i++) {
            int ty = top + barH * i / 4;
            graphics.fill(stamX, ty, stamX + stamW, ty + 1, 0x66000000);
        }

        // --- ability slots, top = slot 0 ---
        for (int i = 0; i < count; i++) {
            Ability ability = power.abilities().get(i);
            boolean unlocked = mastery >= ability.unlockMastery();
            boolean isSelected = i == selected;
            int y = top + i * (slot + gap);

            // dark frame + inner panel
            graphics.fill(slotX - 1, y - 1, slotX + slot + 1, y + slot + 1,
                    isSelected ? accent : 0xFF3A3A44);
            graphics.fill(slotX, y, slotX + slot, y + slot,
                    isSelected ? 0xE62A2A35 : 0xC614141B);
            if (isSelected) { // bright inner highlight edge
                graphics.fill(slotX, y, slotX + slot, y + 1, 0xFFFFFFFF);
            }

            // glowing ability icon (dark bg + framed silhouette)
            int cx = slotX + slot / 2;
            graphics.blit(new net.minecraft.resources.ResourceLocation("omni",
                            "textures/gui/ability/" + power.id() + "_" + i + ".png"),
                    slotX + 4, y + 1, 18, 18, 0f, 0f, 32, 32, 32, 32);

            // stamina cost (or lock requirement) at slot bottom
            String label = unlocked
                    ? String.valueOf((int) OmniData.effectiveCost(
                            ability.staminaCost(), mastery))
                    : "M" + ability.unlockMastery();
            graphics.drawString(mc.font, label,
                    cx - mc.font.width(label) / 2, y + slot - 9,
                    unlocked ? 0xFFFFFFFF : 0xFF888892, true);
            if (!unlocked) { // dim veil over locked slots
                graphics.fill(slotX, y, slotX + slot, y + slot, 0x66000000);
            }

            // selected ability name plate to the left of its slot
            if (isSelected) {
                String name = ability.name() + (unlocked ? "  [R]" : "  LOCKED");
                int nameW = mc.font.width(name);
                int nameX = stamX - 6 - nameW - 8;
                graphics.fill(nameX, y + 4, stamX - 6, y + 20, 0xB0101016);
                graphics.fill(stamX - 9, y + 4, stamX - 6, y + 20, accent);
                graphics.drawString(mc.font, name, nameX + 4, y + 8, 0xFFFFFFFF, true);
            }
        }

        // --- key hints under the bar ---
        String hints = "[V] switch   [K] stats";
        graphics.drawString(mc.font, hints,
                right - mc.font.width(hints), bottom + 3, 0xFF9999A3, true);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    };

}
