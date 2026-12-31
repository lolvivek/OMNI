package com.omni.event;

import com.omni.capability.OmniCapability;
import com.omni.network.AdminActionPacket;
import com.omni.network.ModNetwork;
import com.omni.network.OpenAdminPacket;
import com.omni.power.Power;
import com.omni.power.Powers;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Admin panel backend (v3.6.5 slim redesign, owner):
 * /omni admin shows ONLY the 8 Main Powers with an
 * Enable/Disable toggle each + a Cooldowns True/False
 * toggle. Disabled = new players cannot awaken into that
 * power; existing holders keep using it, and admin
 * /omni power set still equips it. Everything else that
 * was in the v3.6.4 menu (tier/level/points/respec/
 * heal/reset/battle/stamina/clear/cleanup/target/force
 * awakening) is removed - force awakening is a command:
 * /omni awakening force <player> [power].
 * Settings persist in AdminSettings (SavedData).
 * Every click re-checks admin permission server-side.
 */
public final class AdminLogic {
    private AdminLogic() {}

    // Action ids (AdminActionPacket.action)
    public static final int TOGGLE_POWER = 0;     // text = new name
    public static final int TOGGLE_COOLDOWNS = 1;

    /** Admin = op 2, or singleplayer/integrated server.
     *  Creative alone is NOT admin on a dedicated server
     *  (dev34 audit: builders given creative could
     *  re-power anyone / disable powers). */
    public static boolean canAdmin(ServerPlayer player) {
        return player.hasPermissions(2)
                || !player.server.isDedicatedServer();
    }

    /** Online players, tracked on login/logout (ModEvents)
     *  so toggling cooldowns off can clear live timers.
     *  getPlayerList has no reliable mapping in the manual
     *  reobf pipeline, so we never call it. */
    private static final Map<UUID, ServerPlayer> ONLINE =
            new LinkedHashMap<>();

    public static void register(ServerPlayer player) {
        ONLINE.put(player.getUUID(), player);
    }

    public static void unregister(ServerPlayer player) {
        ONLINE.remove(player.getUUID());
    }

    /** Open / refresh the panel for admin. */
    public static void open(ServerPlayer admin) {
        register(admin);
        AdminSettings settings = AdminSettings.get(admin);
        int mask = 0;
        var names = new java.util.ArrayList<>(
                Powers.COMMAND_NAMES.keySet());
        for (int i = 0; i < names.size(); i++) {
            Power p = Powers.byCommandName(names.get(i));
            if (p != null && settings.isDisabled(p.id())) {
                mask |= 1 << i;
            }
        }
        ModNetwork.CHANNEL.send(
                PacketDistributor.PLAYER.with(() -> admin),
                new OpenAdminPacket(mask, settings.cooldownsEnabled()));
    }

    private static void feedback(ServerPlayer admin, String msg) {
        admin.displayClientMessage(Component.literal("[Omni Admin] " + msg)
                .withStyle(ChatFormatting.GOLD), true);
    }

    public static void handle(ServerPlayer admin, AdminActionPacket p) {
        if (!canAdmin(admin)) {
            feedback(admin, "No permission (op 2 needed).");
            return;
        }
        AdminSettings settings = AdminSettings.get(admin);
        switch (p.action) {
            case TOGGLE_POWER -> {
                Power power = Powers.byCommandName(p.text);
                if (power == null) {
                    feedback(admin, "Unknown power: " + p.text);
                    return;
                }
                boolean disabled = settings.togglePower(power.id());
                feedback(admin, power.displayName() + (disabled
                        ? " DISABLED - new players cannot awaken it "
                                + "(existing holders keep it)."
                        : " ENABLED - new players can awaken it."));
            }
            case TOGGLE_COOLDOWNS -> {
                boolean on = settings.toggleCooldowns();
                if (!on) {
                    // Clear live ability timers for everyone
                    // online so False takes effect instantly.
                    for (ServerPlayer t : ONLINE.values()) {
                        OmniCapability.get(t).ifPresent(d -> {
                            java.util.Arrays.fill(
                                    d.abilityCooldownEnd, 0);
                            d.meteorCooldownEnd = 0;
                            d.grabCooldownEnd = 0;
                            d.punchCooldownEnd = 0;
                            d.boomCooldownEnd = 0;
                            d.suitAbilityCooldownEnd.clear();
                        });
                        OmniLogic.sync(t);
                    }
                }
                feedback(admin, "Ability cooldowns: "
                        + (on ? "TRUE (normal)." : "FALSE (all zero, stamina only)."));
            }
            default -> { return; }
        }
        open(admin); // refresh panel state
    }
}
