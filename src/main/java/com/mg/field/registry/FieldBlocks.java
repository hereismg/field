package com.mg.field.registry;

import com.mg.field.FieldMod;
import com.mg.field.core.FieldKind;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 方块与物品注册。
 *
 * <p>目前只有一个种类 {@link FieldKind#A}（吸引）。M2 会按 {@link FieldKind}
 * 把 R / C / L / S / B 逐个注册进来，采样逻辑不用改。</p>
 */
public final class FieldBlocks {

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, FieldMod.MODID);
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, FieldMod.MODID);

    /** 吸引方块：覆盖范围内产生指向自己的单位向量。 */
    public static final RegistryObject<Block> FIELD_CORE = BLOCKS.register("field_core",
            () -> new FieldBlock(FieldKind.A, BlockBehaviour.Properties.of()
                    .setId(BLOCKS.key("field_core"))
                    .mapColor(MapColor.COLOR_PURPLE)
                    .strength(1.5f)));

    public static final RegistryObject<Item> FIELD_CORE_ITEM = ITEMS.register("field_core",
            () -> new BlockItem(FIELD_CORE.get(),
                    new Item.Properties().setId(ITEMS.key("field_core"))));

    private FieldBlocks() {
    }
}
