package dev.oneforallsurvival.smoking.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

/** Une volute blanche : elle part devant le fumeur, freine, monte lentement, grossit puis se dissipe. */
final class SmokePuffParticle extends TextureSheetParticle {

    private static final float ALPHA = 0.55F;

    private final SpriteSet sprites;
    private final float startSize;

    private SmokePuffParticle(ClientLevel level, double x, double y, double z, double vx, double vy, double vz,
            SpriteSet sprites) {
        super(level, x, y, z);
        this.sprites = sprites;
        this.xd = vx;
        this.yd = vy;
        this.zd = vz;
        this.friction = 0.9F;
        this.gravity = -0.012F;
        this.lifetime = 60 + random.nextInt(50);
        this.startSize = 0.07F + random.nextFloat() * 0.05F;
        this.quadSize = startSize;
        float grey = 0.88F + random.nextFloat() * 0.12F;
        setColor(grey, grey, grey);
        this.alpha = ALPHA;
        setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        float life = age / (float) lifetime;
        quadSize = startSize * (1.0F + 2.4F * life);
        alpha = ALPHA * (life < 0.4F ? 1.0F : Math.max(0.0F, 1.0F - (life - 0.4F) / 0.6F));
        setSpriteFromAge(sprites);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
        return (type, level, x, y, z, vx, vy, vz) -> (Particle) new SmokePuffParticle(level, x, y, z, vx, vy, vz, sprites);
    }
}
