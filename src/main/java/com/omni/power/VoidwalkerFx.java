package com.omni.power;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** Shared Voidwalker teleport visuals (Blink + Blink Mark passenger). */
public final class VoidwalkerFx {
    private VoidwalkerFx() {}

    public static final DustParticleOptions VOID_DUST = Fx.dust(0x9B5DE5, 1.9f);
    public static final DustParticleOptions VOID_DUST_BIG = Fx.dust(0xC77DFF, 2.6f);
    public static final DustParticleOptions VOID_DARK = Fx.dust(0x3C096C, 2.2f);

    /** Imploding vortex: rings + spiral arms collapse into the point. */
    public static void implode(ServerLevel level, Vec3 center, int tier) {
        double r = 2.4 * Fx.sizeMul(tier);
        Fx.expandingRing(level, ParticleTypes.PORTAL,
                center.add(0, 0.4, 0), r, 0.15, 7, 1);
        Fx.expandingRing(level, VOID_DUST, center.add(0, 1.3, 0),
                r * 0.8, 0.1, 7, 1);
        Fx.expandingRing(level, VOID_DARK, center.add(0, 0.9, 0),
                r * 0.6, 0.1, 6, 1);
        Fx.vortex(level, ParticleTypes.REVERSE_PORTAL, VOID_DUST,
                center, 1.1 * Fx.sizeMul(tier), 2.4, 3, 10);
        Fx.burst(level, ParticleTypes.REVERSE_PORTAL, center.add(0, 1, 0),
                Fx.n(55, tier), 0.55, 0.12);
        Fx.burst(level, VOID_DUST_BIG, center.add(0, 1, 0),
                Fx.n(20, tier), 0.5, 0.08);
    }

    /** Exploding vortex: rings burst outward, spiral arms unwind. */
    public static void explodeOut(ServerLevel level, Vec3 center, int tier) {
        double r = 2.6 * Fx.sizeMul(tier);
        Fx.flash(level, center.add(0, 1.2, 0), 0x9B5DE5, tier);
        Fx.expandingRing(level, ParticleTypes.PORTAL,
                center.add(0, 0.4, 0), 0.15, r, 7, 1);
        Fx.expandingRing(level, VOID_DUST, center.add(0, 1.3, 0),
                0.1, r * 0.8, 7, 1);
        Fx.burst(level, ParticleTypes.PORTAL, center.add(0, 1, 0),
                Fx.n(75, tier), 0.55, 0.14);
        Fx.burst(level, VOID_DUST_BIG, center.add(0, 1, 0),
                Fx.n(26, tier), 0.5, 0.1);
        Fx.vortex(level, VOID_DUST, ParticleTypes.PORTAL,
                center, 1.2 * Fx.sizeMul(tier), 2.8, 3, 12);
        Fx.afterglow(level, ParticleTypes.PORTAL, center, 1.8, 45, Fx.n(3, tier));
    }
}
