package com.omni.registry;

import com.omni.OmniMod;
import com.omni.particle.OmniParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Custom particle types. Each has a hand-made sprite in
 * assets/omni/textures/particle/<name>.png (white, tinted at spawn)
 * and a definition in assets/omni/particles/<name>.json.
 * Behaviour (colour/size over life, gravity modes) lives in
 * client/particle/OmniParticle.java; see docs/PARTICLES.md.
 */
public final class ModParticles {
    public static final DeferredRegister<ParticleType<?>> TYPES =
            DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, OmniMod.MODID);

    /** Soft radial glow dot — the workhorse. Additive. */
    public static final RegistryObject<ParticleType<OmniParticleOptions>> GLOW =
            reg("glow");
    /** Elongated streak — sparks, lightning tendrils, speed lines. */
    public static final RegistryObject<ParticleType<OmniParticleOptions>> SPARK =
            reg("spark");
    /** Crystal shard — stone/earth debris. Translucent, spins. */
    public static final RegistryObject<ParticleType<OmniParticleOptions>> SHARD =
            reg("shard");
    /** Expanding shockwave ring sprite. Additive. */
    public static final RegistryObject<ParticleType<OmniParticleOptions>> RING =
            reg("ring");
    /** Soft smoke puff — linger/scorch. Translucent, darkens. */
    public static final RegistryObject<ParticleType<OmniParticleOptions>> SMOKE =
            reg("smoke");
    /** Four-point sparkle — flashes, capstone/aura accents. */
    public static final RegistryObject<ParticleType<OmniParticleOptions>> STAR =
            reg("star");
    /** Pixel-art flame sprite (v2.5.0, 4 flicker frames, full colour
     *  - NOT tinted). All Emberheart fire uses this. */
    public static final RegistryObject<ParticleType<OmniParticleOptions>> FLAME =
            reg("flame");

    private static RegistryObject<ParticleType<OmniParticleOptions>> reg(String name) {
        return TYPES.register(name, () -> new ParticleType<OmniParticleOptions>(
                false, OmniParticleOptions.DESERIALIZER) {
            @Override public com.mojang.serialization.Codec<OmniParticleOptions> codec() {
                return OmniParticleOptions.codec(this);
            }
        });
    }

    /** Sprite ids used in EmitterPacket (keep order stable). */
    public static final int S_GLOW = 0, S_SPARK = 1, S_SHARD = 2,
            S_RING = 3, S_SMOKE = 4, S_STAR = 5, S_FLAME = 6;

    @SuppressWarnings("unchecked")
    public static ParticleType<OmniParticleOptions> byId(int id) {
        return switch (id) {
            case S_SPARK -> SPARK.get();
            case S_SHARD -> SHARD.get();
            case S_RING -> RING.get();
            case S_SMOKE -> SMOKE.get();
            case S_STAR -> STAR.get();
            case S_FLAME -> FLAME.get();
            default -> GLOW.get();
        };
    }

    private ModParticles() {}
}
