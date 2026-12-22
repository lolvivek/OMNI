package com.omni.particle;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.FriendlyByteBuf;

import java.util.Locale;

/**
 * Parameters for one custom Omni particle. Common code (no client
 * imports) so the server can build these; rendering is client-only.
 *
 * Colour language: colorStart (usually white-hot) -> colorEnd (power
 * colour darkening to smoke) over the particle's life, with fade
 * in/out and a grow-then-shrink size curve. See docs/PARTICLES.md.
 */
public class OmniParticleOptions implements ParticleOptions {
    // Gravity modes
    public static final int G_NONE = 0;    // drift with velocity + drag
    public static final int G_DOWN = 1;    // fall (strength = accel/tick)
    public static final int G_ATTRACT = 2; // pulled toward centre point
    public static final int G_SWIRL = 3;   // orbit centre Y axis + pull in
    public static final int G_RISE = 4;    // float upward (embers)

    public final ParticleType<OmniParticleOptions> type;
    public final int colorStart, colorEnd;
    public final float size;          // quad size in blocks at peak
    public final int lifetime;        // ticks
    public final int gravityMode;
    public final float gravity;       // strength for the mode above
    public final float drag;          // velocity kept per tick (0.9 = mild)
    public final float rollSpeed;     // radians/tick spin
    public final float alpha;         // peak opacity 0..1
    public final double cx, cy, cz;   // centre for attract/swirl

    public OmniParticleOptions(ParticleType<OmniParticleOptions> type,
            int colorStart, int colorEnd, float size, int lifetime,
            int gravityMode, float gravity, float drag, float rollSpeed,
            float alpha, double cx, double cy, double cz) {
        this.type = type; this.colorStart = colorStart; this.colorEnd = colorEnd;
        this.size = size; this.lifetime = lifetime;
        this.gravityMode = gravityMode; this.gravity = gravity;
        this.drag = drag; this.rollSpeed = rollSpeed; this.alpha = alpha;
        this.cx = cx; this.cy = cy; this.cz = cz;
    }

    @Override public ParticleType<OmniParticleOptions> getType() { return type; }

    @Override public void writeToNetwork(FriendlyByteBuf buf) {
        buf.writeInt(colorStart); buf.writeInt(colorEnd);
        buf.writeFloat(size); buf.writeVarInt(lifetime);
        buf.writeByte(gravityMode); buf.writeFloat(gravity);
        buf.writeFloat(drag); buf.writeFloat(rollSpeed); buf.writeFloat(alpha);
        buf.writeDouble(cx); buf.writeDouble(cy); buf.writeDouble(cz);
    }

    public static OmniParticleOptions read(ParticleType<OmniParticleOptions> type,
                                           FriendlyByteBuf buf) {
        return new OmniParticleOptions(type, buf.readInt(), buf.readInt(),
                buf.readFloat(), buf.readVarInt(), buf.readByte(),
                buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                buf.readDouble(), buf.readDouble(), buf.readDouble());
    }

    public static final Codec<OmniParticleOptions> codec(
            ParticleType<OmniParticleOptions> type) {
        return RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("color_start").forGetter(o -> o.colorStart),
                Codec.INT.fieldOf("color_end").forGetter(o -> o.colorEnd),
                Codec.FLOAT.fieldOf("size").forGetter(o -> o.size),
                Codec.INT.fieldOf("lifetime").forGetter(o -> o.lifetime)
        ).apply(i, (a, b, s, l) -> new OmniParticleOptions(
                type, a, b, s, l, G_NONE, 0f, 0.92f, 0f, 1f, 0, 0, 0)));
    }

    public static final ParticleOptions.Deserializer<OmniParticleOptions> DESERIALIZER =
            new ParticleOptions.Deserializer<>() {
                @Override public OmniParticleOptions fromCommand(
                        ParticleType<OmniParticleOptions> type, StringReader reader)
                        throws CommandSyntaxException {
                    return new OmniParticleOptions(type, 0xFFFFFF, 0xFF7A1A,
                            0.3f, 20, G_NONE, 0f, 0.92f, 0f, 1f, 0, 0, 0);
                }
                @Override public OmniParticleOptions fromNetwork(
                        ParticleType<OmniParticleOptions> type, FriendlyByteBuf buf) {
                    return read(type, buf);
                }
            };

    @Override public String writeToString() {
        return String.format(Locale.ROOT, "omni particle #%06X->#%06X",
                colorStart, colorEnd);
    }
}
