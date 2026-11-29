package com.mg.field.config;

import com.mg.field.FieldMod;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.config.ModConfigEvent;

/**
 * 模组配置。数值对应 demo 里 player.py 的常量，方便进游戏调手感。
 */
@Mod.EventBusSubscriber(modid = FieldMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class FieldConfig {

    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    public static final ForgeConfigSpec.DoubleValue GAIN = BUILDER
            .comment("场牵引强度：每 tick 叠加到玩家速度上的量（格/tick）。",
                    "0.015 大约相当于地面上被拽出 3 格/秒的稳定速度。")
            .defineInRange("gain", 0.015, 0.0, 0.2);

    public static final ForgeConfigSpec.DoubleValue DRAG = BUILDER
            .comment("黏滞上限：B 场取 1 时速度保留的比例（0.85 表示只剩 15%）")
            .defineInRange("drag", 0.85, 0.0, 1.0);

    public static final ForgeConfigSpec.IntValue RADIUS = BUILDER
            .comment("默认覆盖半径（切比雪夫距离，3 表示 7×7）")
            .defineInRange("radius", 3, 1, 8);

    public static final ForgeConfigSpec.BooleanValue AFFECT_MOBS = BUILDER
            .comment("场是否也作用于非玩家生物")
            .define("affectMobs", false);

    public static final ForgeConfigSpec SPEC = BUILDER.build();

    /** 加载后的镜像值：热路径直接读字段，避免每 tick 过一遍 ConfigValue。 */
    public static volatile double gain = 0.015;
    public static volatile double drag = 0.85;
    public static volatile int radius = 3;
    public static volatile boolean affectMobs = false;

    private FieldConfig() {
    }

    @SubscribeEvent
    static void onLoad(final ModConfigEvent event) {
        gain = GAIN.get();
        drag = DRAG.get();
        radius = RADIUS.get();
        affectMobs = AFFECT_MOBS.get();
        FieldMod.LOGGER.info("[field] config loaded: gain={} drag={} radius={} affectMobs={}",
                gain, drag, radius, affectMobs);
    }
}
