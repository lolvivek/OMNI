package com.omni;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;

/**
 * Server/client config v3.1.0 (docs/SERVER.md table).
 * SERVER config = omni-server.toml in world/serverconfig,
 * defaults = current balanced values. CLIENT = hud scale.
 * Getters are safe before config load / in unit tests:
 * they fall back to the defaults.
 */
public final class OmniConfig {
    private OmniConfig() {}

    // Defaults (unit-tested). Spawn protection is OFF by
    // default (owner rule: players save their own base);
    // admins may opt in via config.
    public static final double DEF_AWAKENING_BASE = 0.03;
    public static final double DEF_AWAKENING_PITY_CAP = 0.50;
    public static final int DEF_AWAKENING_COOLDOWN_MIN = 10;
    public static final boolean DEF_ULT_DESTRUCTION = true;
    public static final double DEF_PVP_SCALE = 0.60;
    public static final double DEF_CATCH_UP_RATE = 1.75; // +75% char XP below Lv30
    public static final int DEF_SPAWN_PROTECTION = 0; // OFF
    public static final int DEF_PARTICLE_CAP = 1800;
    public static final double DEF_HUD_SCALE = 1.0;
    // TITANFIST ground repair (dev9): destroyed blocks are
    // tracked per dimension so they can be restored as
    // their original type. Cap + expiry bound the storage.
    public static final boolean DEF_GROUND_REPAIR = true;
    public static final int DEF_GROUND_REPAIR_MAX_TRACKED = 20000;
    public static final int DEF_GROUND_REPAIR_MAX_AGE_DAYS = 7;

    public static ForgeConfigSpec SERVER_SPEC;
    public static ForgeConfigSpec CLIENT_SPEC;
    private static ForgeConfigSpec.DoubleValue awakeningBase;
    private static ForgeConfigSpec.DoubleValue awakeningPityCap;
    private static ForgeConfigSpec.IntValue awakeningCooldownMin;
    private static ForgeConfigSpec.BooleanValue ultDestruction;
    private static ForgeConfigSpec.DoubleValue pvpScale;
    private static ForgeConfigSpec.DoubleValue catchUpRate;
    private static ForgeConfigSpec.IntValue spawnProtection;
    private static ForgeConfigSpec.IntValue particleCap;
    private static ForgeConfigSpec.IntValue woodBuildCap;
    private static ForgeConfigSpec.BooleanValue groundRepair;
    private static ForgeConfigSpec.IntValue groundRepairMaxTracked;
    private static ForgeConfigSpec.IntValue groundRepairMaxAgeDays;
    private static ForgeConfigSpec.DoubleValue hudScale;

    static {
        ForgeConfigSpec.Builder s = new ForgeConfigSpec.Builder();
        s.push("awakening");
        awakeningBase = s.comment("First-roll awakening chance (0-1)")
                .defineInRange("baseChance", DEF_AWAKENING_BASE, 0.0, 1.0);
        awakeningPityCap = s.comment("Pity chance cap after many fails")
                .defineInRange("pityCap", DEF_AWAKENING_PITY_CAP, 0.0, 1.0);
        awakeningCooldownMin = s.comment("Minutes between awakening rolls")
                .defineInRange("cooldownMinutes",
                        DEF_AWAKENING_COOLDOWN_MIN, 0, 1440);
        s.pop();
        s.push("protection");
        ultDestruction = s.comment("Ultimates destroy blocks")
                .define("ultBlockDestruction", DEF_ULT_DESTRUCTION);
        // Key renamed v3.6.0: old spawnProtectionRadius=64 in
        // existing worlds is ignored, so protection turns OFF
        // everywhere unless an admin deliberately sets this.
        spawnProtection = s.comment(
                "OPT-IN radius around world spawn where ult/passive "
                + "block destruction is disabled. Default 0 = OFF: "
                + "ults/thrown weapons work at spawn, players "
                + "protect their own base.")
                .defineInRange("spawnProtectionRadiusOptIn",
                        DEF_SPAWN_PROTECTION, 0, 10000);
        pvpScale = s.comment("Ability damage vs players (1 = full)")
                .defineInRange("pvpDamageScale", DEF_PVP_SCALE, 0.0, 2.0);
        s.pop();
        s.push("progression");
        catchUpRate = s.comment("Catch-up character XP multiplier below char Lv30 (1.5-2.0)")
                .defineInRange("catchUpRate", DEF_CATCH_UP_RATE, 1.0, 3.0);
        s.pop();
        s.push("building");
        woodBuildCap = s.comment(
                "Max permanent Wood Build pieces per player "
                + "(at cap placement is refused, oldest is "
                + "never auto-removed)")
                .defineInRange("woodBuildCap", 256, 0, 100000);
        s.pop();
        s.push("repair");
        groundRepair = s.comment(
                "TITANFIST ground repair: blocks Omni abilities "
                + "destroy are tracked (per dimension) and a "
                + "TITANFIST player can restore them as their "
                + "original type from the K menu. Ores/valuables "
                + "restore as safe substitutes, containers and "
                + "bedrock never restore. Off = nothing tracked, "
                + "repair refused.")
                .define("groundRepairEnabled", DEF_GROUND_REPAIR);
        groundRepairMaxTracked = s.comment(
                "Max destroyed blocks tracked per dimension "
                + "(oldest forgotten first)")
                .defineInRange("groundRepairMaxTracked",
                        DEF_GROUND_REPAIR_MAX_TRACKED, 0, 200000);
        groundRepairMaxAgeDays = s.comment(
                "Days (game time) a destroyed block stays "
                + "repairable. 0 = never expires")
                .defineInRange("groundRepairMaxAgeDays",
                        DEF_GROUND_REPAIR_MAX_AGE_DAYS, 0, 365);
        s.pop();
        s.push("performance");
        particleCap = s.comment("Client particle budget cap")
                .defineInRange("particleCap", DEF_PARTICLE_CAP, 100, 10000);
        s.pop();
        SERVER_SPEC = s.build();

        ForgeConfigSpec.Builder c = new ForgeConfigSpec.Builder();
        hudScale = c.comment("Ability HUD scale (0.5 - 2.0)")
                .defineInRange("hudScale", DEF_HUD_SCALE, 0.5, 2.0);
        CLIENT_SPEC = c.build();
    }

    public static void register() {
        ModLoadingContext.get().registerConfig(
                ModConfig.Type.SERVER, SERVER_SPEC, "omni-server.toml");
        ModLoadingContext.get().registerConfig(
                ModConfig.Type.CLIENT, CLIENT_SPEC, "omni-client.toml");
    }

    private static double get(ForgeConfigSpec.DoubleValue v, double def) {
        try { return v.get(); } catch (Exception e) { return def; }
    }
    private static int get(ForgeConfigSpec.IntValue v, int def) {
        try { return v.get(); } catch (Exception e) { return def; }
    }
    private static boolean get(ForgeConfigSpec.BooleanValue v, boolean def) {
        try { return v.get(); } catch (Exception e) { return def; }
    }

    public static double awakeningBase() {
        return get(awakeningBase, DEF_AWAKENING_BASE); }
    public static double awakeningPityCap() {
        return get(awakeningPityCap, DEF_AWAKENING_PITY_CAP); }
    public static long awakeningCooldownTicks() {
        return get(awakeningCooldownMin, DEF_AWAKENING_COOLDOWN_MIN)
                * 60L * 20L; }
    public static boolean ultDestruction() {
        return get(ultDestruction, DEF_ULT_DESTRUCTION); }
    public static double pvpScale() { return get(pvpScale, DEF_PVP_SCALE); }
    public static double catchUpRate() {
        return get(catchUpRate, DEF_CATCH_UP_RATE); }
    public static int spawnProtection() {
        return get(spawnProtection, DEF_SPAWN_PROTECTION); }
    public static int woodBuildCap() {
        return get(woodBuildCap, 256); }
    public static boolean groundRepairEnabled() {
        return get(groundRepair, DEF_GROUND_REPAIR); }
    public static int groundRepairMaxTracked() {
        return get(groundRepairMaxTracked,
                DEF_GROUND_REPAIR_MAX_TRACKED); }
    /** Max tracked age in ticks; 0 = never expires. */
    public static long groundRepairMaxAgeTicks() {
        return get(groundRepairMaxAgeDays,
                DEF_GROUND_REPAIR_MAX_AGE_DAYS) * 24000L; }
    public static int particleCap() {
        return get(particleCap, DEF_PARTICLE_CAP); }
    public static double hudScale() { return get(hudScale, DEF_HUD_SCALE); }

    /** Pure: inside spawn protection radius? (XZ distance) */
    public static boolean inSpawnProtection(double x, double z,
            double spawnX, double spawnZ, int radius) {
        if (radius <= 0) return false;
        double dx = x - spawnX, dz = z - spawnZ;
        return dx * dx + dz * dz <= (double) radius * radius;
    }

    /** Pure: PvP-scaled ability damage. */
    public static float pvpDamage(float amount, double scale) {
        return (float) (amount * scale);
    }
}
