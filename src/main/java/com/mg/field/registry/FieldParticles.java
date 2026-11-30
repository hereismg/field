package com.mg.field.registry;

import com.mg.field.FieldMod;
import com.mg.field.particle.ManaMoteOptions;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** 粒子类型注册。 */
public final class FieldParticles {

    public static final DeferredRegister<ParticleType<?>> PARTICLE_TYPES =
            DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, FieldMod.MODID);

    /** 朝目标点飞行的魔力光点。 */
    public static final RegistryObject<ParticleType<ManaMoteOptions>> MANA_MOTE =
            PARTICLE_TYPES.register("mana_mote", () -> new ParticleType<>(false) {
                @Override
                public MapCodec<ManaMoteOptions> codec() {
                    return ManaMoteOptions.CODEC;
                }

                @Override
                public StreamCodec<? super RegistryFriendlyByteBuf, ManaMoteOptions> streamCodec() {
                    return ManaMoteOptions.STREAM_CODEC;
                }
            });

    private FieldParticles() {
    }
}
