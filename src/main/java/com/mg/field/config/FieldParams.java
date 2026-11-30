package com.mg.field.config;

import com.mg.field.mana.ManaNoise;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.Mth;

/**
 * 数据包驱动的玩法参数：{@code data/field/params/params.json}。
 *
 * <p>文件里的字段<b>全部可选</b>，缺失的沿用默认值；加载后统一 clamp 到安全范围。
 * 修改后 {@code /reload} 即可生效，不需要重启游戏。</p>
 */
public final class FieldParams {

    // ------------------------------------------------------------------ 默认值

    public static final double DEFAULT_GAIN = 0.015;
    public static final double DEFAULT_DRAG = 0.85;
    public static final int DEFAULT_RADIUS = 3;
    public static final boolean DEFAULT_AFFECT_MOBS = false;

    public static final double DEFAULT_BALL_INFLUENCE = 0.1;
    public static final double DEFAULT_BALL_MAX_SPEED = 20.0;
    public static final double DEFAULT_BALL_MAX_ACCEL = 0.5;
    public static final int DEFAULT_BALL_DAMAGE = 5;
    public static final double DEFAULT_BALL_IMPACT_MULTIPLIER = 4.0;
    public static final double DEFAULT_BALL_MIN_IMPACT_SPEED = 0.3;
    public static final double DEFAULT_BALL_GROUND_FRICTION = 0.9;

    public static final int DEFAULT_WAND_RADIUS = 1;
    public static final int DEFAULT_WAND_COST = 1;

    public static final int DEFAULT_LENS_RADIUS = 24;
    public static final int DEFAULT_LENS_MAX_EACH = 48;
    public static final int DEFAULT_LENS_REFRESH_TICKS = 40;
    public static final int DEFAULT_LENS_DISPLAY_MS = 6000;

    public static final double DEFAULT_MANA_LOW_FREQ = 0.002;
    public static final double DEFAULT_MANA_MID_FREQ = 0.008;
    public static final double DEFAULT_MANA_HIGH_FREQ = 0.03;
    public static final double DEFAULT_MANA_LOW_WEIGHT = 0.6;
    public static final double DEFAULT_MANA_MID_WEIGHT = 0.3;
    public static final double DEFAULT_MANA_HIGH_WEIGHT = 0.05;
    public static final int DEFAULT_MANA_LOW_OCTAVES = 3;
    public static final int DEFAULT_MANA_MID_OCTAVES = 3;
    public static final int DEFAULT_MANA_HIGH_OCTAVES = 2;
    public static final int DEFAULT_LENS_MIN_SEPARATION = 6;
    public static final boolean DEFAULT_LENS_SHOW_VALUES = true;
    public static final boolean DEFAULT_LENS_SHOW_FLOW = true;
    public static final int DEFAULT_LENS_FLOW_STEP = 3;
    public static final int DEFAULT_LENS_FLOW_RADIUS = 12;
    public static final int DEFAULT_LENS_FLOW_STRIDE = 2;

    // ------------------------------------------------------------------ 数据

    public record FieldSection(double gain, double drag, int radius, boolean affectMobs) {
        public static final Codec<FieldSection> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("gain", DEFAULT_GAIN).forGetter(FieldSection::gain),
                Codec.DOUBLE.optionalFieldOf("drag", DEFAULT_DRAG).forGetter(FieldSection::drag),
                Codec.INT.optionalFieldOf("radius", DEFAULT_RADIUS).forGetter(FieldSection::radius),
                Codec.BOOL.optionalFieldOf("affectMobs", DEFAULT_AFFECT_MOBS).forGetter(FieldSection::affectMobs)
        ).apply(i, FieldSection::new));

        public static FieldSection defaults() {
            return new FieldSection(DEFAULT_GAIN, DEFAULT_DRAG, DEFAULT_RADIUS, DEFAULT_AFFECT_MOBS);
        }
    }

    public record IronBallSection(double fieldInfluence, double maxSpeed, double maxAccel,
                                  int baseDamage, double impactMultiplier, double minImpactSpeed,
                                  double groundFriction) {
        public static final Codec<IronBallSection> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("fieldInfluence", DEFAULT_BALL_INFLUENCE).forGetter(IronBallSection::fieldInfluence),
                Codec.DOUBLE.optionalFieldOf("maxSpeed", DEFAULT_BALL_MAX_SPEED).forGetter(IronBallSection::maxSpeed),
                Codec.DOUBLE.optionalFieldOf("maxAccel", DEFAULT_BALL_MAX_ACCEL).forGetter(IronBallSection::maxAccel),
                Codec.INT.optionalFieldOf("baseDamage", DEFAULT_BALL_DAMAGE).forGetter(IronBallSection::baseDamage),
                Codec.DOUBLE.optionalFieldOf("impactMultiplier", DEFAULT_BALL_IMPACT_MULTIPLIER).forGetter(IronBallSection::impactMultiplier),
                Codec.DOUBLE.optionalFieldOf("minImpactSpeed", DEFAULT_BALL_MIN_IMPACT_SPEED).forGetter(IronBallSection::minImpactSpeed),
                Codec.DOUBLE.optionalFieldOf("groundFriction", DEFAULT_BALL_GROUND_FRICTION).forGetter(IronBallSection::groundFriction)
        ).apply(i, IronBallSection::new));

        public static IronBallSection defaults() {
            return new IronBallSection(DEFAULT_BALL_INFLUENCE, DEFAULT_BALL_MAX_SPEED, DEFAULT_BALL_MAX_ACCEL,
                    DEFAULT_BALL_DAMAGE, DEFAULT_BALL_IMPACT_MULTIPLIER, DEFAULT_BALL_MIN_IMPACT_SPEED,
                    DEFAULT_BALL_GROUND_FRICTION);
        }
    }

    public record WandSection(int radius, int cost) {
        public static final Codec<WandSection> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("radius", DEFAULT_WAND_RADIUS).forGetter(WandSection::radius),
                Codec.INT.optionalFieldOf("cost", DEFAULT_WAND_COST).forGetter(WandSection::cost)
        ).apply(i, WandSection::new));

        public static WandSection defaults() {
            return new WandSection(DEFAULT_WAND_RADIUS, DEFAULT_WAND_COST);
        }
    }

    public record LensSection(int radius, int maxEach, int refreshTicks, int displayMs,
                              int minSeparation, boolean showValues,
                              boolean showFlow, int flowStep, int flowRadius, int flowStride) {
        public static final Codec<LensSection> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("radius", DEFAULT_LENS_RADIUS).forGetter(LensSection::radius),
                Codec.INT.optionalFieldOf("maxEach", DEFAULT_LENS_MAX_EACH).forGetter(LensSection::maxEach),
                Codec.INT.optionalFieldOf("refreshTicks", DEFAULT_LENS_REFRESH_TICKS).forGetter(LensSection::refreshTicks),
                Codec.INT.optionalFieldOf("displayMs", DEFAULT_LENS_DISPLAY_MS).forGetter(LensSection::displayMs),
                Codec.INT.optionalFieldOf("minSeparation", DEFAULT_LENS_MIN_SEPARATION).forGetter(LensSection::minSeparation),
                Codec.BOOL.optionalFieldOf("showValues", DEFAULT_LENS_SHOW_VALUES).forGetter(LensSection::showValues),
                Codec.BOOL.optionalFieldOf("showFlow", DEFAULT_LENS_SHOW_FLOW).forGetter(LensSection::showFlow),
                Codec.INT.optionalFieldOf("flowStep", DEFAULT_LENS_FLOW_STEP).forGetter(LensSection::flowStep),
                Codec.INT.optionalFieldOf("flowRadius", DEFAULT_LENS_FLOW_RADIUS).forGetter(LensSection::flowRadius),
                Codec.INT.optionalFieldOf("flowStride", DEFAULT_LENS_FLOW_STRIDE).forGetter(LensSection::flowStride)
        ).apply(i, LensSection::new));

        public static LensSection defaults() {
            return new LensSection(DEFAULT_LENS_RADIUS, DEFAULT_LENS_MAX_EACH,
                    DEFAULT_LENS_REFRESH_TICKS, DEFAULT_LENS_DISPLAY_MS, DEFAULT_LENS_MIN_SEPARATION,
                    DEFAULT_LENS_SHOW_VALUES, DEFAULT_LENS_SHOW_FLOW, DEFAULT_LENS_FLOW_STEP,
                    DEFAULT_LENS_FLOW_RADIUS, DEFAULT_LENS_FLOW_STRIDE);
        }
    }

    public record ManaSection(double lowFreq, double midFreq, double highFreq,
                              double lowWeight, double midWeight, double highWeight,
                              int lowOctaves, int midOctaves, int highOctaves) {
        public static final Codec<ManaSection> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("lowFreq", DEFAULT_MANA_LOW_FREQ).forGetter(ManaSection::lowFreq),
                Codec.DOUBLE.optionalFieldOf("midFreq", DEFAULT_MANA_MID_FREQ).forGetter(ManaSection::midFreq),
                Codec.DOUBLE.optionalFieldOf("highFreq", DEFAULT_MANA_HIGH_FREQ).forGetter(ManaSection::highFreq),
                Codec.DOUBLE.optionalFieldOf("lowWeight", DEFAULT_MANA_LOW_WEIGHT).forGetter(ManaSection::lowWeight),
                Codec.DOUBLE.optionalFieldOf("midWeight", DEFAULT_MANA_MID_WEIGHT).forGetter(ManaSection::midWeight),
                Codec.DOUBLE.optionalFieldOf("highWeight", DEFAULT_MANA_HIGH_WEIGHT).forGetter(ManaSection::highWeight),
                Codec.INT.optionalFieldOf("lowOctaves", DEFAULT_MANA_LOW_OCTAVES).forGetter(ManaSection::lowOctaves),
                Codec.INT.optionalFieldOf("midOctaves", DEFAULT_MANA_MID_OCTAVES).forGetter(ManaSection::midOctaves),
                Codec.INT.optionalFieldOf("highOctaves", DEFAULT_MANA_HIGH_OCTAVES).forGetter(ManaSection::highOctaves)
        ).apply(i, ManaSection::new));

        public static ManaSection defaults() {
            return new ManaSection(DEFAULT_MANA_LOW_FREQ, DEFAULT_MANA_MID_FREQ, DEFAULT_MANA_HIGH_FREQ,
                    DEFAULT_MANA_LOW_WEIGHT, DEFAULT_MANA_MID_WEIGHT, DEFAULT_MANA_HIGH_WEIGHT,
                    DEFAULT_MANA_LOW_OCTAVES, DEFAULT_MANA_MID_OCTAVES, DEFAULT_MANA_HIGH_OCTAVES);
        }
    }

    public record All(FieldSection field, IronBallSection ironBall, WandSection wand,
                      LensSection lens, ManaSection mana) {
        public static final Codec<All> CODEC = RecordCodecBuilder.create(i -> i.group(
                FieldSection.CODEC.optionalFieldOf("field", FieldSection.defaults()).forGetter(All::field),
                IronBallSection.CODEC.optionalFieldOf("ironBall", IronBallSection.defaults()).forGetter(All::ironBall),
                WandSection.CODEC.optionalFieldOf("wand", WandSection.defaults()).forGetter(All::wand),
                LensSection.CODEC.optionalFieldOf("lens", LensSection.defaults()).forGetter(All::lens),
                ManaSection.CODEC.optionalFieldOf("mana", ManaSection.defaults()).forGetter(All::mana)
        ).apply(i, All::new));

        public static All defaults() {
            return new All(FieldSection.defaults(), IronBallSection.defaults(), WandSection.defaults(),
                    LensSection.defaults(), ManaSection.defaults());
        }
    }

    // ------------------------------------------------------------------ 运行时镜像

    public static volatile FieldSection field = FieldSection.defaults();
    public static volatile IronBallSection ironBall = IronBallSection.defaults();
    public static volatile WandSection wand = WandSection.defaults();
    public static volatile LensSection lens = LensSection.defaults();
    public static volatile ManaSection mana = ManaSection.defaults();

    private FieldParams() {
    }

    /** 应用一组参数（已经过 clamp）。 */
    public static void apply(All all) {
        field = new FieldSection(
                clamp(all.field().gain(), 0.0, 0.5),
                clamp(all.field().drag(), 0.0, 1.0),
                (int) clamp(all.field().radius(), 1, 8),
                all.field().affectMobs());

        ironBall = new IronBallSection(
                clamp(all.ironBall().fieldInfluence(), 0.0, 5.0),
                clamp(all.ironBall().maxSpeed(), 0.0, 100.0),
                clamp(all.ironBall().maxAccel(), 0.0, 5.0),
                (int) clamp(all.ironBall().baseDamage(), 0, 200),
                clamp(all.ironBall().impactMultiplier(), 0.0, 100.0),
                clamp(all.ironBall().minImpactSpeed(), 0.0, 10.0),
                clamp(all.ironBall().groundFriction(), 0.0, 1.0));

        wand = new WandSection(
                (int) clamp(all.wand().radius(), 0, 4),
                (int) clamp(all.wand().cost(), 0, 100));

        lens = new LensSection(
                (int) clamp(all.lens().radius(), 2, 32),
                (int) clamp(all.lens().maxEach(), 1, 256),
                (int) clamp(all.lens().refreshTicks(), 5, 400),
                (int) clamp(all.lens().displayMs(), 200, 60000),
                (int) clamp(all.lens().minSeparation(), 0, 32),
                all.lens().showValues(),
                all.lens().showFlow(),
                (int) clamp(all.lens().flowStep(), 1, 8),
                (int) clamp(all.lens().flowRadius(), 2, 32),
                (int) clamp(all.lens().flowStride(), 1, 8));

        mana = new ManaSection(
                clamp(all.mana().lowFreq(), 0.0001, 1.0),
                clamp(all.mana().midFreq(), 0.0001, 1.0),
                clamp(all.mana().highFreq(), 0.0001, 1.0),
                clamp(all.mana().lowWeight(), -10.0, 10.0),
                clamp(all.mana().midWeight(), -10.0, 10.0),
                clamp(all.mana().highWeight(), -10.0, 10.0),
                (int) clamp(all.mana().lowOctaves(), 1, 8),
                (int) clamp(all.mana().midOctaves(), 1, 8),
                (int) clamp(all.mana().highOctaves(), 1, 8));

        ManaNoise.invalidate();
    }

    /** 恢复默认（数据包缺少文件时使用）。 */
    public static void reset() {
        apply(All.defaults());
    }

    private static double clamp(double value, double min, double max) {
        return Mth.clamp(value, min, max);
    }
}
