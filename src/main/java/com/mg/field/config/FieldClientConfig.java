package com.mg.field.config;

import com.mg.field.FieldMod;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.config.ModConfigEvent;

/**
 * 客户端配置：目镜里三个可视层的开关。
 *
 * <p>只影响渲染，所以单独放 CLIENT 配置，不进服务端同步。</p>
 */
@Mod.EventBusSubscriber(modid = FieldMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class FieldClientConfig {

    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    public static final ForgeConfigSpec.BooleanValue LENS_FRAME = BUILDER
            .comment("显示场范围的线框（折边）")
            .define("lensFrame", true);

    public static final ForgeConfigSpec.BooleanValue LENS_FACES = BUILDER
            .comment("显示场范围的填充面")
            .define("lensFaces", true);

    public static final ForgeConfigSpec.BooleanValue LENS_THROUGH = BUILDER
            .comment("场范围是否穿透方块显示（关闭后会被方块遮挡）")
            .define("lensThroughBlocks", true);

    public static final ForgeConfigSpec.BooleanValue LENS_ARROWS = BUILDER
            .comment("显示场向量箭头")
            .define("lensArrows", true);

    public static final ForgeConfigSpec.IntValue MAX_CELLS = BUILDER
            .comment("场可视化最多合并多少个格子，超出会被截断（表现为线框缺失）")
            .defineInRange("maxCells", 48000, 1000, 200000);

    public static final ForgeConfigSpec.IntValue MAX_FACES = BUILDER
            .comment("场可视化最多绘制多少个表面")
            .defineInRange("maxFaces", 20000, 1000, 200000);

    public static final ForgeConfigSpec.IntValue MAX_EDGES = BUILDER
            .comment("场可视化最多绘制多少条折边")
            .defineInRange("maxEdges", 24000, 1000, 200000);

    public static final ForgeConfigSpec SPEC = BUILDER.build();

    public static volatile boolean frame = true;
    public static volatile boolean faces = true;
    public static volatile boolean arrows = true;
    public static volatile boolean throughBlocks = true;
    public static volatile int maxCells = 48000;
    public static volatile int maxFaces = 20000;
    public static volatile int maxEdges = 24000;

    private FieldClientConfig() {
    }

    @SubscribeEvent
    static void onLoad(final ModConfigEvent event) {
        if (event.getConfig().getType() != net.minecraftforge.fml.config.ModConfig.Type.CLIENT) {
            return;
        }
        frame = LENS_FRAME.get();
        faces = LENS_FACES.get();
        arrows = LENS_ARROWS.get();
        throughBlocks = LENS_THROUGH.get();
        maxCells = MAX_CELLS.get();
        maxFaces = MAX_FACES.get();
        maxEdges = MAX_EDGES.get();
    }

    public static void setFrame(boolean value) {
        frame = value;
        write(LENS_FRAME, value);
    }

    public static void setFaces(boolean value) {
        faces = value;
        write(LENS_FACES, value);
    }

    public static void setArrows(boolean value) {
        arrows = value;
        write(LENS_ARROWS, value);
    }

    public static void setThroughBlocks(boolean value) {
        throughBlocks = value;
        write(LENS_THROUGH, value);
    }

    public static void save() {
        try {
            SPEC.save();
        } catch (IllegalStateException ignored) {
            FieldMod.LOGGER.warn("[field] client config 尚未加载，跳过保存");
        }
    }

    private static void write(ForgeConfigSpec.ConfigValue<Boolean> spec, boolean value) {
        try {
            spec.set(value);
        } catch (IllegalStateException ignored) {
            // 配置没加载时不能写，内存镜像已经更新过了
        }
    }
}
