package com.mg.field.registry;

import com.mg.field.FieldMod;
import com.mg.field.entity.IronBall;
import com.mg.field.entity.ManaOrb;
import com.mg.field.entity.UnionMarker;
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
                    .sized(0.5f, 0.5f)
                    .clientTrackingRange(4)
                    .updateInterval(2)
                    .build(ResourceKey.create(Registries.ENTITY_TYPE,
                            Identifier.fromNamespaceAndPath(FieldMod.MODID, "iron_ball"))));

    public static final RegistryObject<EntityType<ManaOrb>> MANA_ORB = ENTITIES.register("mana_orb",
            () -> EntityType.Builder.<ManaOrb>of(ManaOrb::new, MobCategory.MISC)
                    .sized(0.35f, 0.35f)
                    .clientTrackingRange(6)
                    .updateInterval(2)
                    .build(ResourceKey.create(Registries.ENTITY_TYPE,
                            Identifier.fromNamespaceAndPath(FieldMod.MODID, "mana_orb"))));

    /** 客户端本地的并集触发器；不存档、不可召唤、不做网络追踪。 */
    public static final RegistryObject<EntityType<UnionMarker>> UNION_MARKER = ENTITIES.register("union_marker",
            () -> EntityType.Builder.<UnionMarker>of(UnionMarker::new, MobCategory.MISC)
                    .sized(0.1f, 0.1f)
                    .noSave()
                    .noSummon()
                    .clientTrackingRange(1)
                    .noUpdateInterval()
                    .build(ResourceKey.create(Registries.ENTITY_TYPE,
                            Identifier.fromNamespaceAndPath(FieldMod.MODID, "union_marker"))));

    private FieldEntities() {
    }
}
