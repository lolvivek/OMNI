package com.omni.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Server -> clients: "spawn this particle emitter here".
 * One small packet per effect; the client simulates every particle
 * locally (zero server cost, no entities). Shapes/params are defined
 * in docs/PARTICLES.md; spawning lives in client/particle/Emitters.
 */
public class EmitterPacket {
    // Emitter shapes (keep ids stable)
    public static final int BURST = 0;   // sphere burst from a point
    public static final int RING = 1;    // flat ring, expands outward
    public static final int SPIRAL = 2;  // helix rising around centre
    public static final int VORTEX = 3;  // swirl + pull into centre
    public static final int LINE = 4;    // points along pos -> dir(end)
    public static final int SPOKES = 5;  // ground crack spokes from centre
    public static final int COLUMN = 6;  // vertical column (afterimage/aura)
    public static final int GATHER = 7;  // charge-up: stream into centre
    public static final int CONE = 8;    // cone along dir (dash trails)
    public static final int SPHERE = 9;  // shell of points, slow drift
    // Geometry ribbon beam (dev21): pos = palm/start,
    // dir = end-start, colorStart = sheath, colorEnd =
    // core, count = white mote count, radius = sheath
    // half-width, size = core half-width, aux = mote
    // size, alpha = peak alpha, lifetime = beam ticks,
    // sprite = 1 for spiral-wrapped (charged Twin).
    // Rendered by client/BeamRenderer, not particles
    // (motes aside). Same wire format as every kind.
    public static final int BEAM = 10;

    public final int kind, sprite, count, lifetime, gravityMode;
    public final double x, y, z, dx, dy, dz;
    public final int colorStart, colorEnd;
    public final float radius, speed, size, gravity, drag, roll, alpha, aux;

    public EmitterPacket(int kind, int sprite, double x, double y, double z,
            double dx, double dy, double dz, int colorStart, int colorEnd,
            int count, float radius, float speed, float size, int lifetime,
            int gravityMode, float gravity, float drag, float roll,
            float alpha, float aux) {
        this.kind = kind; this.sprite = sprite;
        this.x = x; this.y = y; this.z = z;
        this.dx = dx; this.dy = dy; this.dz = dz;
        this.colorStart = colorStart; this.colorEnd = colorEnd;
        this.count = count; this.radius = radius; this.speed = speed;
        this.size = size; this.lifetime = lifetime;
        this.gravityMode = gravityMode; this.gravity = gravity;
        this.drag = drag; this.roll = roll; this.alpha = alpha; this.aux = aux;
    }

    public static void encode(EmitterPacket p, FriendlyByteBuf buf) {
        buf.writeByte(p.kind); buf.writeByte(p.sprite);
        buf.writeDouble(p.x); buf.writeDouble(p.y); buf.writeDouble(p.z);
        buf.writeFloat((float) p.dx); buf.writeFloat((float) p.dy);
        buf.writeFloat((float) p.dz);
        buf.writeInt(p.colorStart); buf.writeInt(p.colorEnd);
        buf.writeVarInt(p.count); buf.writeFloat(p.radius);
        buf.writeFloat(p.speed); buf.writeFloat(p.size);
        buf.writeVarInt(p.lifetime); buf.writeByte(p.gravityMode);
        buf.writeFloat(p.gravity); buf.writeFloat(p.drag);
        buf.writeFloat(p.roll); buf.writeFloat(p.alpha); buf.writeFloat(p.aux);
    }

    public static EmitterPacket decode(FriendlyByteBuf buf) {
        return new EmitterPacket(buf.readByte(), buf.readByte(),
                buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readFloat(), buf.readFloat(), buf.readFloat(),
                buf.readInt(), buf.readInt(), buf.readVarInt(),
                buf.readFloat(), buf.readFloat(), buf.readFloat(),
                buf.readVarInt(), buf.readByte(), buf.readFloat(),
                buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat());
    }

    public static void handle(EmitterPacket p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.omni.client.particle.Emitters.spawn(p)));
        ctx.get().setPacketHandled(true);
    }
}
