package com.mg.field.registry;

import com.mg.field.FieldMod;
import com.mg.field.entity.IronBall;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** 实体类型注册。 */
public final class FieldEntities {

    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, FieldMod.MODID);

    public static final RegistryObject<EntityType<IronBall>> IRON_BALL = ENTITIES.register("iron_ball",
            () -> EntityType.Builder.<IronBall>of(IronBall::new, MobCategory.MISC)
                    .sized(0.25f, 0.25f)
                    .clientTrackingRange(4)
                    .updateInterval(2)
                    .build(ResourceKey.create(Registries.ENTITY_TYPE,
                            Identifier.fromNamespaceAndPath(FieldMod.MODID, "iron_ball"))));

    private FieldEntities() {
    }
}
