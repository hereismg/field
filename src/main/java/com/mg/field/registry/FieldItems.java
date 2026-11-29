package com.mg.field.registry;

import com.mg.field.FieldMod;
import com.mg.field.item.IronBallItem;
import com.mg.field.item.ManaWandItem;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraftforge.registries.RegistryObject;

/** 物品注册。 */
public final class FieldItems {

    /** 场域目镜：头部槽装备，没有护甲值，只是"看见场"的开关。 */
    public static final RegistryObject<Item> FIELD_GOGGLES = FieldBlocks.ITEMS.register("field_goggles",
            () -> new Item(new Item.Properties()
                    .setId(FieldBlocks.ITEMS.key("field_goggles"))
                    .stacksTo(1)
                    .component(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.HEAD)
                            .setSwappable(true)
                            .build())));

    /** 铁球：可投掷，飞行中受场影响，命中造成固定伤害。 */
    public static final RegistryObject<Item> IRON_BALL = FieldBlocks.ITEMS.register("iron_ball",
            () -> new IronBallItem(new Item.Properties()
                    .setId(FieldBlocks.ITEMS.key("iron_ball"))
                    .stacksTo(16)));

    /** 魔力魔杖：外形与使用方式沿用弓，松手时消耗周围 3×3×3 的魔力。 */
    public static final RegistryObject<Item> MANA_WAND = FieldBlocks.ITEMS.register("mana_wand",
            () -> new ManaWandItem(new Item.Properties()
                    .setId(FieldBlocks.ITEMS.key("mana_wand"))
                    .stacksTo(1)));

    /** 魔力透镜：手持时显示周围魔力场的峰谷（单人可用）。 */
    public static final RegistryObject<Item> MANA_LENS = FieldBlocks.ITEMS.register("mana_lens",
            () -> new Item(new Item.Properties()
                    .setId(FieldBlocks.ITEMS.key("mana_lens"))
                    .stacksTo(1)));

    private FieldItems() {
    }

    /**
     * 触发类初始化。
     *
     * <p>DeferredRegister 的 {@code register} 必须在 {@code RegisterEvent} 之前调用；
     * 如果这个类直到第一次被引用（比如客户端 tick 里查装备槽）才加载，
     * 静态初始化就发生在注册事件之后，会抛
     * "Cannot register new entries to DeferredRegister after RegisterEvent has been fired"。
     * 所以模组构造时要主动调一次。</p>
     */
    public static void init() {
        FieldMod.LOGGER.info("[field] 物品已注册: {}, {}", FIELD_GOGGLES.getId(), IRON_BALL.getId());
    }
}
