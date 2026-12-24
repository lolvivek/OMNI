package com.omni.event;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashSet;
import java.util.Set;

/**
 * Server-wide admin settings (v3.6.5), persisted in the
 * overworld SavedData so they survive restart:
 *  - disabledPowers: Main Powers new players CANNOT awaken
 *    into (admin /omni power set still equips them, and
 *    players who already have a disabled power keep using
 *    it normally - only new awakenings are blocked).
 *  - cooldownsEnabled: false = all ability cooldowns are
 *    0 (stamina still limits casting).
 * Toggled from the /omni admin panel only.
 */
public class AdminSettings extends SavedData {
    private Set<String> disabledPowers = new HashSet<>();
    private boolean cooldownsEnabled = true;

    // One canonical in-memory copy for the whole server.
    // MinecraftServer.overworld()/getLevel() have no mapping
    // in the manual reobf pipeline, so persistence is
    // write-through: the cache is loaded from the first
    // dimension that asks (login warms it, usually the
    // overworld), an overworld access reloads the
    // authoritative overworld copy, and every access
    // mirrors the cache into that dimension's SavedData so
    // all dimension copies converge and survive restart.
    private static AdminSettings cache;
    private static boolean cacheFromOverworld;

    public static AdminSettings get(ServerLevel level) {
        boolean overworld = level.dimension()
                == net.minecraft.world.level.Level.OVERWORLD;
        AdminSettings stored = level.getDataStorage().computeIfAbsent(
                AdminSettings::load, AdminSettings::new,
                "omni_admin_settings");
        if (cache == null || (overworld && !cacheFromOverworld)) {
            cache = stored;
            cacheFromOverworld = overworld;
        } else if (stored != cache
                && (!stored.disabledPowers.equals(cache.disabledPowers)
                        || stored.cooldownsEnabled
                                != cache.cooldownsEnabled)) {
            stored.disabledPowers = new HashSet<>(cache.disabledPowers);
            stored.cooldownsEnabled = cache.cooldownsEnabled;
            stored.setDirty();
        }
        return cache;
    }

    public static AdminSettings get(ServerPlayer player) {
        return get((ServerLevel) player.level());
    }

    public boolean isDisabled(String powerId) {
        return disabledPowers.contains(powerId);
    }

    public Set<String> disabledPowers() {
        return Set.copyOf(disabledPowers);
    }

    /** @return true if the power is now DISABLED. */
    public boolean togglePower(String powerId) {
        boolean nowDisabled;
        if (disabledPowers.contains(powerId)) {
            disabledPowers.remove(powerId);
            nowDisabled = false;
        } else {
            disabledPowers.add(powerId);
            nowDisabled = true;
        }
        setDirty();
        return nowDisabled;
    }

    public boolean cooldownsEnabled() { return cooldownsEnabled; }

    public boolean toggleCooldowns() {
        cooldownsEnabled = !cooldownsEnabled;
        setDirty();
        return cooldownsEnabled;
    }

    /** Convenience for cast gates. */
    public static boolean cooldownsOn(ServerPlayer player) {
        return get(player).cooldownsEnabled();
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (String id : disabledPowers) list.add(StringTag.valueOf(id));
        tag.put("disabledPowers", list);
        tag.putBoolean("cooldownsEnabled", cooldownsEnabled);
        return tag;
    }

    public static AdminSettings load(CompoundTag tag) {
        AdminSettings s = new AdminSettings();
        ListTag list = tag.getList("disabledPowers", Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) {
            s.disabledPowers.add(list.getString(i));
        }
        // Default true when an old save has no key yet.
        s.cooldownsEnabled = !tag.contains("cooldownsEnabled")
                || tag.getBoolean("cooldownsEnabled");
        return s;
    }
}
