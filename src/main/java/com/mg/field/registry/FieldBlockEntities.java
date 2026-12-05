package com.mg.field.registry;

import java.util.Set;

import com.mg.field.FieldMod;
import com.mg.field.visual.UnionVisualBlockEntity;

import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** 方块实体类型注册。 */
public final class FieldBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, FieldMod.MODID);

    /** union_frame 的方块实体：只用于挂载客户端 Union 线框。 */
    public static final RegistryObject<BlockEntityType<UnionVisualBlockEntity>> UNION_FRAME =
            BLOCK_ENTITIES.register("union_frame", () -> new BlockEntityType<>(
                    UnionVisualBlockEntity::new, Set.of(FieldBlocks.UNION_FRAME.get())));

    private FieldBlockEntities() {
    }
}
