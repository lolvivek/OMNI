package com.omni.client.particle;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.omni.particle.OmniParticleOptions;
import com.omni.registry.ModParticles;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.util.Mth;

/**
 * One custom Omni particle (client-only simulation — the server only
 * sends an emitter packet, so effects cost zero server tick time and
 * there are no entities; see docs/PARTICLES.md).
 *
 * Look: fullbright, colour gradient white-hot -> power colour -> dark,
 * fade in/out, grow-then-shrink size, optional spin. Glow/spark/ring/
 * star render ADDITIVE (light adds up = glow); smoke/shard translucent.
 */
public class OmniParticle extends TextureSheetParticle {
    /** Live particle count for the global budget in Emitters. */
    public static int activeCount = 0;
    public static final int BUDGET = 1800; // low-end friendly (was 6000)

    private static final ParticleRenderType ADDITIVE = new ParticleRenderType() {
        @Override public void begin(BufferBuilder b, TextureManager tm) {
            RenderSystem.depthMask(false);
            RenderSystem.setShader(GameRenderer::getParticleShader);
            RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_PARTICLES);
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(770, 1); // SRC_ALPHA, ONE (additive)
            b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
        }
        @Override public void end(Tesselator t) {
            t.end();
            RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(true);
        }
        @Override public String toString() { return "omni:additive"; }
    };

    private final OmniParticleOptions o;
    private final boolean additive;
    private final boolean flame;
    private final SpriteSet sprites;
    private final float peakSize, peakAlpha;
    private final float r0, g0, b0, r1, g1, b1;

    protected OmniParticle(ClientLevel level, double x, double y, double z,
                           double vx, double vy, double vz,
                           OmniParticleOptions o, SpriteSet sprites) {
        super(level, x, y, z, vx, vy, vz);
        this.o = o;
        this.lifetime = Math.max(1, o.lifetime);
        this.peakSize = o.size;
        this.peakAlpha = o.alpha;
        this.quadSize = o.size * 0.4f;
        this.alpha = 0f;
        this.hasPhysics = false;
        this.gravity = 0f;
        this.friction = 1f; // we apply o.drag ourselves
        this.roll = random.nextFloat() * (float) Math.PI * 2f;
        this.oRoll = roll;
        r0 = ((o.colorStart >> 16) & 255) / 255f;
        g0 = ((o.colorStart >> 8) & 255) / 255f;
        b0 = (o.colorStart & 255) / 255f;
        r1 = ((o.colorEnd >> 16) & 255) / 255f;
        g1 = ((o.colorEnd >> 8) & 255) / 255f;
        b1 = (o.colorEnd & 255) / 255f;
        setColor(r0, g0, b0);
        this.sprites = sprites;
        this.flame = o.type == ModParticles.FLAME.get();
        pickSprite(sprites);
        if (flame) {
            // Pixel flames stay upright (tiny wobble, no spinning).
            this.roll = (random.nextFloat() - 0.5f) * 0.5f;
            this.oRoll = roll;
        }
        additive = o.type != ModParticles.SMOKE.get()
                && o.type != ModParticles.SHARD.get() && !flame;
        activeCount++;
    }

    @Override public void remove() {
        if (!removed) activeCount = Math.max(0, activeCount - 1);
        super.remove();
    }

    @Override public void tick() {
        xo = x; yo = y; zo = z;
        float t = (float) age / lifetime; // 0..1 life fraction
        if (age++ >= lifetime) { remove(); return; }

        // --- motion by gravity mode ---
        switch (o.gravityMode) {
            case OmniParticleOptions.G_DOWN -> yd -= o.gravity;
            case OmniParticleOptions.G_RISE -> yd += o.gravity;
            case OmniParticleOptions.G_ATTRACT, OmniParticleOptions.G_SWIRL -> {
                double dx = o.cx - x, dy = o.cy - y, dz = o.cz - z;
                double d = Math.sqrt(dx * dx + dy * dy + dz * dz) + 0.001;
                double pull = o.gravity / Math.max(0.6, d);
                xd += dx / d * pull; yd += dy / d * pull; zd += dz / d * pull;
                if (o.gravityMode == OmniParticleOptions.G_SWIRL) {
                    // tangential push around the centre's Y axis = vortex
                    double horiz = Math.sqrt(dx * dx + dz * dz) + 0.001;
                    double tang = o.gravity * 1.6 / Math.max(0.6, horiz);
                    xd += -dz / horiz * tang;
                    zd += dx / horiz * tang;
                }
            }
            default -> { }
        }
        xd *= o.drag; yd *= o.drag; zd *= o.drag;
        move(xd, yd, zd);
        oRoll = roll;
        roll += flame ? Math.sin(age * 0.35f) * 0.004f : o.rollSpeed;
        if (flame) {
            // Animated flicker: cycle the 4 hand-made frames.
            setSprite(sprites.get((age / 2) % 4, 3));
        }

        // --- colour: start -> end, easing so the hot core lingers ---
        float ct = t * t * (3f - 2f * t); // smoothstep
        setColor(Mth.lerp(ct, r0, r1), Mth.lerp(ct, g0, g1), Mth.lerp(ct, b0, b1));

        // --- alpha: fade in fast, fade out over last 45% ---
        float fi = Math.min(1f, t / 0.12f);
        float fadeIn = fi * fi * (3f - 2f * fi); // smoothstep, no pop-in
        float fadeOut = t < 0.55f ? 1f : 1f - (t - 0.55f) / 0.45f;
        alpha = peakAlpha * fadeIn * Math.max(0f, fadeOut);

        // --- size: grow in, shrink out ---
        float grow = Math.min(1f, t / 0.18f);
        float shrink = t < 0.6f ? 1f : 1f - 0.75f * (t - 0.6f) / 0.4f;
        quadSize = peakSize * (0.35f + 0.65f * grow) * shrink;
    }

    /** Near-camera cap (dev14 QA): never let a particle
     *  drifting/spawning close to the eye render as a giant
     *  screen-filling quad in first person. */
    @Override public float getQuadSize(float partial) {
        var cam = net.minecraft.client.Minecraft.getInstance()
                .gameRenderer.getMainCamera().getPosition();
        double dx = x - cam.x, dy = y - cam.y, dz = z - cam.z;
        double distSqr = dx * dx + dy * dy + dz * dz;
        // Jet-stream sprites (angularCap, dev21 QA): hard
        // angular cap at every distance, so a particle
        // trailing toward the third-person camera keeps its
        // at-the-sole screen size instead of ballooning
        // into a giant detached orb. Binds only inside
        // ~4 blocks for jet sprite sizes.
        // Beam/charge motes (moteCap, dev21 QA loop3):
        // tighter cap - white star motes at a palm near
        // the eye were huge bubbles in first person.
        // Binds only inside ~2.7 blocks; TP untouched.
        if (o.moteCap) {
            if (distSqr > 16.0) return quadSize;
            return com.omni.power.armor.JetParticleMath
                    .moteAngularCap(quadSize,
                            Math.sqrt(distSqr));
        }
        if (o.angularCap) {
            if (distSqr > 25.0) return quadSize;
            return com.omni.power.armor.JetParticleMath
                    .angularCap(quadSize, Math.sqrt(distSqr));
        }
        // dev19: cap only binds within ~4 blocks; skip the
        // sqrt for the overwhelmingly common far particle.
        if (distSqr > 16.0) return quadSize;
        return OmniParticleOptions.nearCameraCap(quadSize,
                Math.sqrt(distSqr));
    }

    @Override public int getLightColor(float partial) {
        return 0xF000F0; // fullbright: glow reads at night and in caves
    }

    @Override public ParticleRenderType getRenderType() {
        return additive ? ADDITIVE : ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    /** Spawn bypassing vanilla particle setting.
     *  Dev68: used ONLY for PYREHEART fire (flame sprite
     *  in Emitters) so fire stays visible with particles
     *  off; every other effect uses level.addParticle
     *  and the old quality scaling (owner: dev67 excess
     *  reverted, rest old peak). */
    public static void spawn(net.minecraft.client.Minecraft mc,
            OmniParticleOptions o, double x, double y, double z,
            double vx, double vy, double vz) {
        if (mc.level == null) return;
        mc.particleEngine.createParticle(o, x, y, z, vx, vy, vz);
    }

    public static class Provider implements ParticleProvider<OmniParticleOptions> {
        private final SpriteSet sprites;
        public Provider(SpriteSet sprites) { this.sprites = sprites; }
        @Override public Particle createParticle(OmniParticleOptions o,
                ClientLevel level, double x, double y, double z,
                double vx, double vy, double vz) {
            return new OmniParticle(level, x, y, z, vx, vy, vz, o, sprites);
        }
    }
}
