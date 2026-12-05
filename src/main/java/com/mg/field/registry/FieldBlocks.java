package com.mg.field.registry;

import com.mg.field.FieldMod;
import com.mg.field.core.FieldKind;
import com.mg.field.visual.UnionVisualBlock;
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
 * <p>六种场方块分别在 {@link FieldKind} 里定义规格：吸引 / 排斥 / 旋度 / 长程 / 短程 / 黏滞。</p>
 */
public final class FieldBlocks {

    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, FieldMod.MODID);
    public static final DeferredRegister<Item>  ITEMS  = DeferredRegister.create(ForgeRegistries.ITEMS, FieldMod.MODID);

    /** 吸引：指向方块，恒定强度。 */
    public static final RegistryObject<Block> FIELD_CORE = register("field_core", FieldKind.A, MapColor.COLOR_PURPLE);
    /** 排斥：背离方块。 */
    public static final RegistryObject<Block> FIELD_REPEL = register("field_repel", FieldKind.R, MapColor.COLOR_RED);
    /** 旋度：绕方块切向。 */
    public static final RegistryObject<Block> FIELD_CURL = register("field_curl", FieldKind.C, MapColor.COLOR_CYAN);
    /** 长程：1/r 衰减。 */
    public static final RegistryObject<Block> FIELD_LONG = register("field_long", FieldKind.L, MapColor.COLOR_BLUE);
    /** 短程：1/r² 衰减。 */
    public static final RegistryObject<Block> FIELD_SHORT = register("field_short", FieldKind.S, MapColor.COLOR_YELLOW);
    /** 黏滞：只写标量场 B。 */
    public static final RegistryObject<Block> FIELD_STICKY = register("field_sticky", FieldKind.B, MapColor.COLOR_GREEN);

    /** 绿光方块：绿宝石材质 + 红石火把式光环。 */
    public static final RegistryObject<Block> GREEN_LIGHT = BLOCKS.register("green_light",
            () -> new GreenLightBlock(BlockBehaviour.Properties.of()
                    .setId(BLOCKS.key("green_light"))
                    .mapColor(MapColor.EMERALD)
                    .strength(1.5f)
                    .lightLevel(state -> 15)));

    /** 可视化方块：放置后以自身为中心画 9×9×9 的 Union 线框。 */
    public static final RegistryObject<Block> UNION_FRAME = BLOCKS.register("union_frame",
            () -> new UnionVisualBlock(BlockBehaviour.Properties.of()
                    .setId(BLOCKS.key("union_frame"))
                    .mapColor(MapColor.COLOR_CYAN)
                    .strength(1.5f)));

    public static final RegistryObject<Item> FIELD_CORE_ITEM = item("field_core", FIELD_CORE);
    public static final RegistryObject<Item> FIELD_REPEL_ITEM = item("field_repel", FIELD_REPEL);
    public static final RegistryObject<Item> FIELD_CURL_ITEM = item("field_curl", FIELD_CURL);
    public static final RegistryObject<Item> FIELD_LONG_ITEM = item("field_long", FIELD_LONG);
    public static final RegistryObject<Item> FIELD_SHORT_ITEM = item("field_short", FIELD_SHORT);
    public static final RegistryObject<Item> FIELD_STICKY_ITEM = item("field_sticky", FIELD_STICKY);
    public static final RegistryObject<Item> GREEN_LIGHT_ITEM = item("green_light", GREEN_LIGHT);
    public static final RegistryObject<Item> UNION_FRAME_ITEM = item("union_frame", UNION_FRAME);

    private FieldBlocks() {
    }

    private static RegistryObject<Block> register(String name, FieldKind kind, MapColor color) {
        return BLOCKS.register(name, () -> new FieldBlock(kind, BlockBehaviour.Properties.of()
                .setId(BLOCKS.key(name))
                .mapColor(color)
                .strength(1.5f)));
    }

    private static RegistryObject<Item> item(String name, RegistryObject<Block> block) {
        return ITEMS.register(name, () -> new BlockItem(block.get(),
                new Item.Properties().setId(ITEMS.key(name))));
    }
}
