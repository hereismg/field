package com.mg.field.registry;

import com.mg.field.FieldMod;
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
 * <p>M0 只有一个没有任何行为的占位方块 {@code field:field_core}，
 * 用来验证 Block → BlockItem → blockstate → model → 语言文件这条链路。
 * M1 起按 {@link com.mg.field.core.FieldKind} 逐个替换成真正的场方块。</p>
 */
public final class FieldBlocks {

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, FieldMod.MODID);
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, FieldMod.MODID);

    public static final RegistryObject<Block> FIELD_CORE = BLOCKS.register("field_core",
            () -> new Block(BlockBehaviour.Properties.of()
                    .setId(BLOCKS.key("field_core"))
                    .mapColor(MapColor.COLOR_PURPLE)
                    .strength(1.5f)));

    public static final RegistryObject<Item> FIELD_CORE_ITEM = ITEMS.register("field_core",
            () -> new BlockItem(FIELD_CORE.get(),
                    new Item.Properties().setId(ITEMS.key("field_core"))));

    private FieldBlocks() {
    }
}
