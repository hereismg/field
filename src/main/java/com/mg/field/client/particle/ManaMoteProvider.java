package com.mg.field.client.particle;

import com.mg.field.particle.ManaMoteOptions;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.util.RandomSource;

/** 魔力光点的 provider。 */
public class ManaMoteProvider implements ParticleProvider<ManaMoteOptions> {

    private final SpriteSet sprites;

    public ManaMoteProvider(SpriteSet sprites) {
        this.sprites = sprites;
    }

    @Override
    public Particle createParticle(ManaMoteOptions options, ClientLevel level,
                                   double x, double y, double z,
                                   double xSpeed, double ySpeed, double zSpeed,
                                   RandomSource random) {
        return new ManaMoteParticle(level, x, y, z, sprites.get(random), options);
    }
}
