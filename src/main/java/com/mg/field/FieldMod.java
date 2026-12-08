package com.mg.field;

import com.mg.field.config.FieldClientConfig;
import com.mg.field.config.FieldConfig;
import com.mg.field.registry.FieldBlockEntities;
import com.mg.field.registry.FieldBlocks;
import com.mg.field.registry.FieldEntities;
import com.mg.field.registry.FieldParticles;
import com.mg.field.registry.FieldItems;
import com.mojang.logging.LogUtils;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

/**
 * Field —— 把 A 场 / B 场从二维 demo 搬进 Minecraft 的骨架。
 *
 * <p>M0 阶段只做三件事：注册方块、注册配置、把事件总线接上。
 * 真正的场计算在 {@link com.mg.field.world.FieldSampler}。</p>
 */
@Mod(FieldMod.MODID)
public final class FieldMod {
    public static final String MODID = "field";
    public static final Logger LOGGER = LogUtils.getLogger();

    public FieldMod(FMLJavaModLoadingContext context) {
        var modBusGroup = context.getModBusGroup();

        FieldBlocks.BLOCKS.register(modBusGroup);
        FieldBlocks.ITEMS.register(modBusGroup);
        FieldBlockEntities.BLOCK_ENTITIES.register(modBusGroup);
        FieldEntities.ENTITIES.register(modBusGroup);
        FieldParticles.PARTICLE_TYPES.register(modBusGroup);
        // 必须在 RegisterEvent 之前强制加载 FieldItems，否则它的静态初始化会晚到注册事件之后
        FieldItems.init();

        FMLCommonSetupEvent.getBus(modBusGroup).addListener(this::commonSetup);

        BuildCreativeModeTabContentsEvent.BUS.addListener(FieldMod::addCreative);

        // 自定义生物的属性必须在实体注册之后、common setup 之前挂上去
        EntityAttributeCreationEvent.BUS.addListener(FieldMod::addEntityAttributes);

        context.registerConfig(ModConfig.Type.COMMON, FieldConfig.SPEC);
        context.registerConfig(ModConfig.Type.CLIENT, FieldClientConfig.SPEC);

        LOGGER.info("[field] 场系统已加载（M1）：吸引方块会拉扯附近玩家");
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        LOGGER.info("[field] common setup: 方块 {} 个，实体类型 {} 个",
                FieldBlocks.BLOCKS.getEntries().size(), FieldEntities.ENTITIES.getEntries().size());
        // 魔力场自检：验证噪声管线可用且确定性
        LOGGER.info("[field] 魔力场自检: {} {} {} {} {}",
                com.mg.field.mana.ManaNoise.base(0L, 0, 64, 0),
                com.mg.field.mana.ManaNoise.base(0L, 100, 64, -50),
                com.mg.field.mana.ManaNoise.base(0L, -300, 64, 220),
                com.mg.field.mana.ManaNoise.base(0L, 800, 64, 800),
                com.mg.field.mana.ManaNoise.base(0L, -1200, 64, 40));
    }

    private static void addEntityAttributes(EntityAttributeCreationEvent event) {
        // 场域村民：沿用原版村民的属性（移速 0.5、跟随距离 16）
        event.put(FieldEntities.FIELD_VILLAGER.get(), Villager.createAttributes().build());
        // 场域僵尸：沿用原版僵尸的属性（移速 0.23、跟随距离 35、攻击 3）
        event.put(FieldEntities.FIELD_ZOMBIE.get(), Zombie.createAttributes().build());
    }

    private static void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.BUILDING_BLOCKS) {
            event.accept(FieldBlocks.FIELD_CORE_ITEM);
            event.accept(FieldBlocks.FIELD_REPEL_ITEM);
            event.accept(FieldBlocks.FIELD_CURL_ITEM);
            event.accept(FieldBlocks.FIELD_LONG_ITEM);
            event.accept(FieldBlocks.FIELD_SHORT_ITEM);
            event.accept(FieldBlocks.FIELD_STICKY_ITEM);
            event.accept(FieldBlocks.GREEN_LIGHT_ITEM);
            event.accept(FieldBlocks.UNION_FRAME_ITEM);
        }
        if (event.getTabKey() == CreativeModeTabs.COMBAT) {
            event.accept(FieldItems.FIELD_GOGGLES);
            event.accept(FieldItems.IRON_BALL);
            event.accept(FieldItems.MANA_WAND);
            event.accept(FieldItems.MANA_LENS);
        }
    }
}
