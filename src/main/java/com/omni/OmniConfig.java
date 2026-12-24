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
    public static final double DEF_MASTERY_RATE = 1.0;
    public static final double DEF_CATCH_UP_RATE = 1.75; // +75% below Lv30/M40
    public static final int DEF_SPAWN_PROTECTION = 0; // OFF
    public static final int DEF_PARTICLE_CAP = 1800;
    public static final double DEF_HUD_SCALE = 1.0;

    public static ForgeConfigSpec SERVER_SPEC;
    public static ForgeConfigSpec CLIENT_SPEC;
    private static ForgeConfigSpec.DoubleValue awakeningBase;
    private static ForgeConfigSpec.DoubleValue awakeningPityCap;
    private static ForgeConfigSpec.IntValue awakeningCooldownMin;
    private static ForgeConfigSpec.BooleanValue ultDestruction;
    private static ForgeConfigSpec.DoubleValue pvpScale;
    private static ForgeConfigSpec.DoubleValue masteryRate;
    private static ForgeConfigSpec.DoubleValue catchUpRate;
    private static ForgeConfigSpec.IntValue spawnProtection;
    private static ForgeConfigSpec.IntValue particleCap;
    private static ForgeConfigSpec.IntValue woodBuildCap;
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
        masteryRate = s.comment("Mastery XP rate multiplier")
                .defineInRange("masteryRate", DEF_MASTERY_RATE, 0.1, 10.0);
        catchUpRate = s.comment("Catch-up XP/mastery multiplier below char Lv30 / mastery 40 (1.5-2.0)")
                .defineInRange("catchUpRate", DEF_CATCH_UP_RATE, 1.0, 3.0);
        s.pop();
        s.push("building");
        woodBuildCap = s.comment(
                "Max permanent Wood Build pieces per player "
                + "(at cap placement is refused, oldest is "
                + "never auto-removed)")
                .defineInRange("woodBuildCap", 256, 0, 100000);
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
    public static double masteryRate() {
        return get(masteryRate, DEF_MASTERY_RATE); }
    public static double catchUpRate() {
        return get(catchUpRate, DEF_CATCH_UP_RATE); }
    public static int spawnProtection() {
        return get(spawnProtection, DEF_SPAWN_PROTECTION); }
    public static int woodBuildCap() {
        return get(woodBuildCap, 256); }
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
