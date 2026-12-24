package com.omni.event;

import com.omni.capability.OmniCapability;
import com.omni.capability.OmniData;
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
 * Admin GUI backend (v3.6.4): /omni admin [player] opens a
 * menu for everything that used to be messy subcommands
 * (points / awakening / reset / cleanup / respec / ...).
 * Essential commands stay in chat; the rest lives here.
 * Every action re-checks admin permission server-side and
 * clamps values - the client only sends intent.
 */
public final class AdminLogic {
    private AdminLogic() {}

    // Action ids (AdminActionPacket.action)
    public static final int SET_POWER = 0;      // text = new name / "none"
    public static final int MASTERY_SET = 1;    // value 0..100
    public static final int LEVEL_SET = 2;      // value 0..999
    public static final int POINTS_DELTA = 3;   // value +/-
    public static final int RESPEC = 4;
    public static final int HEAL_TOGGLE = 5;
    public static final int AWAKEN_FORCE = 6;
    public static final int RESET = 7;
    public static final int BATTLE_TOGGLE = 8;
    public static final int STAMINA_REFILL = 9;
    public static final int COOLDOWN_CLEAR = 10;
    public static final int CLEANUP = 11;
    public static final int SWITCH_TARGET = 12; // text = player name

    /** Same rule as admin commands: op 2, or singleplayer,
     *  or creative (so cheats-off SP can still test). */
    public static boolean canAdmin(ServerPlayer player) {
        return player.hasPermissions(2)
                || !player.server.isDedicatedServer()
                || player.isCreative();
    }

    /** Online players by UUID, tracked on login/logout
     *  (ModEvents) - MinecraftServer.getAllLevels /
     *  getPlayerList have no reliable mapping in the manual
     *  reobf pipeline, so we never call them. */
    private static final Map<UUID, ServerPlayer> ONLINE =
            new LinkedHashMap<>();

    public static void register(ServerPlayer player) {
        ONLINE.put(player.getUUID(), player);
    }

    public static void unregister(ServerPlayer player) {
        ONLINE.remove(player.getUUID());
    }

    private static Map<UUID, ServerPlayer> online(ServerPlayer any) {
        register(any);
        return new LinkedHashMap<>(ONLINE);
    }

    /** Open / refresh the GUI for admin, targeting target. */
    public static void open(ServerPlayer admin, ServerPlayer target) {
        OmniCapability.get(target).ifPresent(data -> {
            StringBuilder names = new StringBuilder();
            for (ServerPlayer p : online(admin).values()) {
                if (names.length() > 0) names.append('\n');
                names.append(p.getGameProfile().getName());
            }
            ModNetwork.CHANNEL.send(
                    PacketDistributor.PLAYER.with(() -> admin),
                    new OpenAdminPacket(target.getUUID(),
                            target.getGameProfile().getName(),
                            data.serializeNBT(), names.toString()));
        });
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
        Map<UUID, ServerPlayer> online = online(admin);
        if (p.action == SWITCH_TARGET) {
            for (ServerPlayer t : online.values()) {
                if (t.getGameProfile().getName()
                        .equalsIgnoreCase(p.text)) {
                    open(admin, t);
                    return;
                }
            }
            feedback(admin, "Player not online: " + p.text);
            return;
        }
        ServerPlayer target = online.get(p.targetId);
        if (target == null) {
            feedback(admin, "Target went offline.");
            return;
        }
        String name = target.getGameProfile().getName();
        switch (p.action) {
            case SET_POWER -> {
                if (p.text.equals("none")) {
                    OmniLogic.clearPassives(target);
                    OmniCapability.get(target).ifPresent(d -> {
                        d.powerId = "";
                        d.learnedPowers.clear();
                        d.selectedSlot = 0;
                        d.veilEndTick = 0;
                    });
                    feedback(admin, name + ": Main Power removed.");
                } else {
                    Power power = Powers.byCommandName(p.text);
                    if (power == null) {
                        feedback(admin, "Unknown power: " + p.text);
                        return;
                    }
                    OmniLogic.grantPower(target, power, false);
                    feedback(admin, name + " is now "
                            + power.displayName() + ".");
                }
            }
            case MASTERY_SET -> OmniCapability.get(target).ifPresent(d -> {
                if (!d.isAwakened()) {
                    feedback(admin, name + " has no Main Power yet.");
                    return;
                }
                int v = Math.max(0, Math.min(OmniData.MAX_MASTERY, p.value));
                d.mastery.put(d.powerId, new int[]{v, 0});
                OmniLogic.applyPassives(target, d);
                feedback(admin, name + " mastery = " + v + ".");
            });
            case LEVEL_SET -> OmniCapability.get(target).ifPresent(d -> {
                int v = Math.max(0, Math.min(999, p.value));
                d.peakLevel = v;
                d.charLevel = Math.max(1, v);
                OmniLogic.applyHealthBonus(target, d);
                feedback(admin, name + " level = " + v + ".");
            });
            case POINTS_DELTA -> OmniCapability.get(target).ifPresent(d -> {
                d.statPoints = Math.max(0, Math.min(999,
                        d.statPoints + p.value));
                feedback(admin, name + " stat points = "
                        + d.statPoints + ".");
            });
            case RESPEC -> OmniCapability.get(target).ifPresent(d -> {
                int refund = d.spentStatPoints();
                d.statPoints += refund;
                d.statHealth = d.statStamina = 0;
                d.statRegen = d.statPower = 0;
                d.statStrength = d.statDexterity = 0;
                d.stamina = Math.min(d.stamina, d.maxStamina());
                OmniLogic.applyStatAttributes(target, d);
                OmniLogic.applyHealthBonus(target, d);
                feedback(admin, name + " respec: +" + refund
                        + " points refunded.");
            });
            case HEAL_TOGGLE -> OmniCapability.get(target).ifPresent(d -> {
                d.healUnlocked = !d.healUnlocked;
                d.witchKills = d.healUnlocked
                        ? OmniData.HEAL_WITCHES_NEEDED : 0;
                d.golemKills = d.healUnlocked
                        ? OmniData.HEAL_GOLEMS_NEEDED : 0;
                feedback(admin, name + " heal "
                        + (d.healUnlocked ? "UNLOCKED." : "locked."));
            });
            case AWAKEN_FORCE -> OmniCapability.get(target).ifPresent(d -> {
                if (d.isAwakened()) {
                    feedback(admin, name + " already awakened.");
                    return;
                }
                d.awakeningForceNext = true;
                d.awakeningArmed = true;
                d.awakeningCooldownEnd = 0;
                feedback(admin, name
                        + ": next near-death awakening will succeed.");
            });
            case RESET -> {
                com.omni.power.VoidGrab.release(target);
                com.omni.power.BoulderThrow.release(target);
                com.omni.power.WardenForm.cleanup(target);
                com.omni.power.SpectralArsenal.cleanup(target);
                com.omni.power.ThunderWeapon.cleanup(target);
                OmniCapability.get(target).ifPresent(d -> {
                    d.copyFrom(new OmniData());
                    OmniLogic.clearPassives(target);
                    OmniLogic.applyStatAttributes(target, d);
                    OmniLogic.applyHealthBonus(target, d);
                });
                feedback(admin, name + ": all Omni data reset.");
            }
            case BATTLE_TOGGLE -> {
                OmniCapability.get(target).ifPresent(d -> {
                    d.modeCooldownEnd = 0;
                    d.wardenWeaknessEnd = 0;
                });
                OmniLogic.toggleMode(target);
                feedback(admin, name + " mode toggled.");
            }
            case STAMINA_REFILL -> OmniCapability.get(target)
                    .ifPresent(d -> {
                        d.stamina = d.maxStamina();
                        feedback(admin, name + " stamina refilled.");
                    });
            case COOLDOWN_CLEAR -> OmniCapability.get(target)
                    .ifPresent(d -> {
                        java.util.Arrays.fill(d.abilityCooldownEnd, 0);
                        d.meteorCooldownEnd = 0;
                        d.healCooldownEnd = 0;
                        d.punchCooldownEnd = 0;
                        d.grabCooldownEnd = 0;
                        d.spectralSwordCooldownEnd = 0;
                        d.spectralSwordCooldownSeconds = 0;
                        d.castLockoutEnd = 0;
                        d.modeCooldownEnd = 0;
                        feedback(admin, name + " cooldowns cleared.");
                    });
            case CLEANUP -> {
                int removed = com.omni.power.ThunderWeapon.dedupe(target);
                feedback(admin, name + " cleanup: removed " + removed
                        + " duplicate thrown-weapon cop"
                        + (removed == 1 ? "y." : "ies."));
            }
            default -> { return; }
        }
        OmniLogic.sync(target);
        open(admin, target); // refresh snapshot in the GUI
    }
}
