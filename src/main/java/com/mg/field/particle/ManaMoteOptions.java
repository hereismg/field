package com.mg.field.particle;

import com.mg.field.registry.FieldParticles;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * 魔力光点：携带目标点与颜色，粒子自己朝目标飞，到达后淡出。
 */
public record ManaMoteOptions(float targetX, float targetY, float targetZ, int color)
        implements ParticleOptions {

    public static final MapCodec<ManaMoteOptions> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.FLOAT.fieldOf("tx").forGetter(ManaMoteOptions::targetX),
            Codec.FLOAT.fieldOf("ty").forGetter(ManaMoteOptions::targetY),
            Codec.FLOAT.fieldOf("tz").forGetter(ManaMoteOptions::targetZ),
            Codec.INT.fieldOf("color").forGetter(ManaMoteOptions::color)
    ).apply(instance, ManaMoteOptions::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, ManaMoteOptions> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.FLOAT, ManaMoteOptions::targetX,
                    ByteBufCodecs.FLOAT, ManaMoteOptions::targetY,
                    ByteBufCodecs.FLOAT, ManaMoteOptions::targetZ,
                    ByteBufCodecs.INT, ManaMoteOptions::color,
                    ManaMoteOptions::new);

    @Override
    public ParticleType<?> getType() {
        return FieldParticles.MANA_MOTE.get();
    }
}
