package com.mg.field.config;

import com.mg.field.FieldMod;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;

/**
 * 模组配置。数值对应 demo 里 player.py 的常量，方便进游戏调手感。
 *
 * <p>配置页（{@code FieldConfigScreen}）通过 setter 修改，
 * 静态镜像立刻生效，{@link #save()} 才落盘。</p>
 */
@Mod.EventBusSubscriber(modid = FieldMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class FieldConfig {

    public static final double DEFAULT_GAIN = 0.015;
    public static final int DEFAULT_RADIUS = 3;
    public static final boolean DEFAULT_DEBUG = true;
    public static final double DEFAULT_OUTLINE_WIDTH = 0.3;
    public static final int DEFAULT_FILL_ALPHA = 40;
    public static final double DEFAULT_ARROW_DENSITY = 0.15;
    public static final int DEFAULT_IRON_BALL_DAMAGE = 5;
    public static final double DEFAULT_IRON_BALL_INFLUENCE = 0.1;
    public static final double DEFAULT_IRON_BALL_IMPACT_MULTIPLIER = 4.0;
    public static final double DEFAULT_IRON_BALL_MIN_IMPACT_SPEED = 0.3;
    public static final double DEFAULT_IRON_BALL_MAX_SPEED = 20.0;
    public static final double DEFAULT_IRON_BALL_MAX_ACCEL = 0.5;

    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    public static final ForgeConfigSpec.DoubleValue GAIN = BUILDER
            .comment("场牵引强度：每 tick 叠加到玩家速度上的量（格/tick）。",
                    "0.015 大约相当于地面上被拽出 3 格/秒的稳定速度。")
            .defineInRange("gain", DEFAULT_GAIN, 0.0, 0.5);

    public static final ForgeConfigSpec.DoubleValue DRAG = BUILDER
            .comment("黏滞上限：B 场取 1 时速度保留的比例（0.85 表示只剩 15%）")
            .defineInRange("drag", 0.85, 0.0, 1.0);

    public static final ForgeConfigSpec.IntValue RADIUS = BUILDER
            .comment("覆盖半径（三维切比雪夫距离，3 表示 7×7×7）")
            .defineInRange("radius", DEFAULT_RADIUS, 1, 8);

    public static final ForgeConfigSpec.BooleanValue AFFECT_MOBS = BUILDER
            .comment("场是否也作用于非玩家生物")
            .define("affectMobs", false);

    public static final ForgeConfigSpec.BooleanValue SHOW_DEBUG = BUILDER
            .comment("在屏幕左上角显示脚下的 A / B")
            .define("showDebug", DEFAULT_DEBUG);

    public static final ForgeConfigSpec.DoubleValue OUTLINE_WIDTH = BUILDER
            .comment("场范围盒的描边宽度（单位：格）。0.05 很细，0.3 很粗")
            .defineInRange("outlineWidth", DEFAULT_OUTLINE_WIDTH, 0.01, 5.0);

    public static final ForgeConfigSpec.IntValue FILL_ALPHA = BUILDER
            .comment("场范围盒的填充透明度 0-255。0 表示只画线框")
            .defineInRange("fillAlpha", DEFAULT_FILL_ALPHA, 0, 255);

    public static final ForgeConfigSpec.DoubleValue ARROW_DENSITY = BUILDER
            .comment("箭头密度：0 不画箭头，1 每个被覆盖的格子都画一个")
            .defineInRange("arrowDensity", DEFAULT_ARROW_DENSITY, 0.0, 1.0);

    public static final ForgeConfigSpec.DoubleValue IRON_BALL_FIELD_INFLUENCE = BUILDER
            .comment("铁球受场影响的系数：每 tick 叠加 A * 该值到速度上。0 表示不受场影响")
            .defineInRange("ironBallFieldInfluence", DEFAULT_IRON_BALL_INFLUENCE, 0.0, 2.0);

    public static final ForgeConfigSpec.IntValue IRON_BALL_DAMAGE = BUILDER
            .comment("铁球命中生物造成的固定伤害（点，2 点 = 1 颗心）")
            .defineInRange("ironBallDamage", DEFAULT_IRON_BALL_DAMAGE, 0, 40);

    public static final ForgeConfigSpec.DoubleValue IRON_BALL_IMPACT_MULTIPLIER = BUILDER
            .comment("放置态铁球的撞击伤害系数：伤害 = floor(速度 × 系数)，参考长矛的动能结算")
            .defineInRange("ironBallImpactMultiplier", DEFAULT_IRON_BALL_IMPACT_MULTIPLIER, 0.0, 50.0);

    public static final ForgeConfigSpec.DoubleValue IRON_BALL_MIN_IMPACT_SPEED = BUILDER
            .comment("放置态铁球造成伤害所需的最低速度（格/tick）")
            .defineInRange("ironBallMinImpactSpeed", DEFAULT_IRON_BALL_MIN_IMPACT_SPEED, 0.0, 5.0);

    public static final ForgeConfigSpec.DoubleValue IRON_BALL_MAX_SPEED = BUILDER
            .comment("铁球的速度上限（格/tick）。0 表示不限制")
            .defineInRange("ironBallMaxSpeed", DEFAULT_IRON_BALL_MAX_SPEED, 0.0, 100.0);

    public static final ForgeConfigSpec.DoubleValue IRON_BALL_MAX_ACCEL = BUILDER
            .comment("铁球每 tick 能获得的场加速度上限（格/tick²）。越大加速越快")
            .defineInRange("ironBallMaxAccel", DEFAULT_IRON_BALL_MAX_ACCEL, 0.0, 5.0);

    public static final ForgeConfigSpec SPEC = BUILDER.build();

    /** 加载后的镜像值：热路径直接读字段，避免每 tick 过一遍 ConfigValue。 */
    public static volatile double gain = DEFAULT_GAIN;
    public static volatile double drag = 0.85;
    public static volatile int radius = DEFAULT_RADIUS;
    public static volatile boolean affectMobs = false;
    public static volatile boolean showDebug = DEFAULT_DEBUG;
    public static volatile double outlineWidth = DEFAULT_OUTLINE_WIDTH;
    public static volatile int fillAlpha = DEFAULT_FILL_ALPHA;
    public static volatile double arrowDensity = DEFAULT_ARROW_DENSITY;
    public static volatile double ironBallFieldInfluence = DEFAULT_IRON_BALL_INFLUENCE;
    public static volatile int ironBallDamage = DEFAULT_IRON_BALL_DAMAGE;
    public static volatile double ironBallImpactMultiplier = DEFAULT_IRON_BALL_IMPACT_MULTIPLIER;
    public static volatile double ironBallMinImpactSpeed = DEFAULT_IRON_BALL_MIN_IMPACT_SPEED;
    public static volatile double ironBallMaxSpeed = DEFAULT_IRON_BALL_MAX_SPEED;
    public static volatile double ironBallMaxAccel = DEFAULT_IRON_BALL_MAX_ACCEL;

    private FieldConfig() {
    }

    @SubscribeEvent
    static void onLoad(final ModConfigEvent event) {
        // 这个事件对每个配置文件都会触发一次，必须只处理 common
        if (event.getConfig().getType() != ModConfig.Type.COMMON) {
            return;
        }
        gain = GAIN.get();
        drag = DRAG.get();
        radius = RADIUS.get();
        affectMobs = AFFECT_MOBS.get();
        showDebug = SHOW_DEBUG.get();
        outlineWidth = OUTLINE_WIDTH.get();
        fillAlpha = FILL_ALPHA.get();
        arrowDensity = ARROW_DENSITY.get();
        ironBallFieldInfluence = IRON_BALL_FIELD_INFLUENCE.get();
        ironBallDamage = IRON_BALL_DAMAGE.get();
        ironBallImpactMultiplier = IRON_BALL_IMPACT_MULTIPLIER.get();
        ironBallMinImpactSpeed = IRON_BALL_MIN_IMPACT_SPEED.get();
        ironBallMaxSpeed = IRON_BALL_MAX_SPEED.get();
        ironBallMaxAccel = IRON_BALL_MAX_ACCEL.get();
        FieldMod.LOGGER.info(
                "[field] config loaded: gain={} drag={} radius={} mobs={} debug={} outline={} fill={} arrows={}",
                gain, drag, radius, affectMobs, showDebug, outlineWidth, fillAlpha, arrowDensity);
    }

    // ------------------------------------------------------------------ 写入

    public static void setGain(double value) {
        gain = clamp(value, 0.0, 0.5);
        write(GAIN, gain);
    }

    public static void setRadius(int value) {
        radius = Math.max(1, Math.min(8, value));
        write(RADIUS, radius);
    }

    public static void setShowDebug(boolean value) {
        showDebug = value;
        write(SHOW_DEBUG, value);
    }

    public static void setOutlineWidth(double value) {
        outlineWidth = clamp(value, 0.01, 5.0);
        write(OUTLINE_WIDTH, outlineWidth);
    }

    public static void setFillAlpha(int value) {
        fillAlpha = Math.max(0, Math.min(255, value));
        write(FILL_ALPHA, fillAlpha);
    }

    public static void setArrowDensity(double value) {
        arrowDensity = clamp(value, 0.0, 1.0);
        write(ARROW_DENSITY, arrowDensity);
    }

    public static void setIronBallFieldInfluence(double value) {
        ironBallFieldInfluence = clamp(value, 0.0, 2.0);
        write(IRON_BALL_FIELD_INFLUENCE, ironBallFieldInfluence);
    }

    public static void setIronBallDamage(int value) {
        ironBallDamage = Math.max(0, Math.min(40, value));
        write(IRON_BALL_DAMAGE, ironBallDamage);
    }

    public static void setIronBallImpactMultiplier(double value) {
        ironBallImpactMultiplier = clamp(value, 0.0, 50.0);
        write(IRON_BALL_IMPACT_MULTIPLIER, ironBallImpactMultiplier);
    }

    public static void setIronBallMinImpactSpeed(double value) {
        ironBallMinImpactSpeed = clamp(value, 0.0, 5.0);
        write(IRON_BALL_MIN_IMPACT_SPEED, ironBallMinImpactSpeed);
    }

    public static void setIronBallMaxSpeed(double value) {
        ironBallMaxSpeed = clamp(value, 0.0, 100.0);
        write(IRON_BALL_MAX_SPEED, ironBallMaxSpeed);
    }

    public static void setIronBallMaxAccel(double value) {
        ironBallMaxAccel = clamp(value, 0.0, 5.0);
        write(IRON_BALL_MAX_ACCEL, ironBallMaxAccel);
    }

    /** 恢复默认值（只改内存，落盘由 {@link #save()} 负责）。 */
    public static void resetToDefaults() {
        setGain(DEFAULT_GAIN);
        setRadius(DEFAULT_RADIUS);
        setShowDebug(DEFAULT_DEBUG);
        setOutlineWidth(DEFAULT_OUTLINE_WIDTH);
        setFillAlpha(DEFAULT_FILL_ALPHA);
        setArrowDensity(DEFAULT_ARROW_DENSITY);
        setIronBallFieldInfluence(DEFAULT_IRON_BALL_INFLUENCE);
        setIronBallDamage(DEFAULT_IRON_BALL_DAMAGE);
        setIronBallImpactMultiplier(DEFAULT_IRON_BALL_IMPACT_MULTIPLIER);
        setIronBallMinImpactSpeed(DEFAULT_IRON_BALL_MIN_IMPACT_SPEED);
        setIronBallMaxSpeed(DEFAULT_IRON_BALL_MAX_SPEED);
        setIronBallMaxAccel(DEFAULT_IRON_BALL_MAX_ACCEL);
    }

    /** 写入配置文件。配置尚未加载时静默跳过。 */
    public static void save() {
        try {
            SPEC.save();
        } catch (IllegalStateException ignored) {
            FieldMod.LOGGER.warn("[field] config 尚未加载，跳过保存");
        }
    }

    private static <T> void write(ForgeConfigSpec.ConfigValue<T> spec, T value) {
        try {
            spec.set(value);
        } catch (IllegalStateException ignored) {
            // 配置没加载时不能写，内存镜像已经更新过了
        }
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}
