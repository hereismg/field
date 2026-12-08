package com.mg.field.registry;

import com.mg.field.FieldMod;
import com.mg.field.entity.FieldVillager;
import com.mg.field.entity.FieldZombie;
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

    /**
     * 场域村民：继承原版村民（模型/贴图/声音都复用），AI 由模组接管。
     *
     * <p>尺寸照抄 {@code EntityTypes.VILLAGER}（0.6×1.95，眼高 1.62），
     * 分类也用 {@code MISC} —— 和原版村民一样不占生物生成上限、不会自然刷新。</p>
     */
    public static final RegistryObject<EntityType<FieldVillager>> FIELD_VILLAGER = ENTITIES.register("field_villager",
            () -> EntityType.Builder.<FieldVillager>of(FieldVillager::new, MobCategory.MISC)
                    .sized(0.6f, 1.95f)
                    .eyeHeight(1.62f)
                    .clientTrackingRange(10)
                    .build(ResourceKey.create(Registries.ENTITY_TYPE,
                            Identifier.fromNamespaceAndPath(FieldMod.MODID, "field_villager"))));

    /**
     * 场域僵尸：继承原版僵尸（模型/贴图/声音都复用），AI 由模组接管，当前无 AI。
     *
     * <p>尺寸照抄 {@code EntityTypes.ZOMBIE}（0.6×1.95，眼高 1.74），分类 MONSTER，
     * 和原版僵尸一样会在和平难度消失、不会被刷怪上限之外的机制保留。</p>
     */
    public static final RegistryObject<EntityType<FieldZombie>> FIELD_ZOMBIE = ENTITIES.register("field_zombie",
            () -> EntityType.Builder.<FieldZombie>of(FieldZombie::new, MobCategory.MONSTER)
                    .sized(0.6f, 1.95f)
                    .eyeHeight(1.74f)
                    .passengerAttachments(2.0125f)
                    .ridingOffset(-0.7f)
                    .clientTrackingRange(8)
                    .notInPeaceful()
                    .build(ResourceKey.create(Registries.ENTITY_TYPE,
                            Identifier.fromNamespaceAndPath(FieldMod.MODID, "field_zombie"))));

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
