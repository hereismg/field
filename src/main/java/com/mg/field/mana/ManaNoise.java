package com.mg.field.mana;

import com.mg.field.config.FieldParams;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.synth.Noise;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 魔力场的基础值：由世界种子决定的确定性标量场，范围 -128~127。
 *
 * <p>仿照原版地形生成的做法——不是单一噪声，而是把<b>三个不同频率的 NormalNoise</b>
 * 按权重叠加，再用 smoothstep 整形（等价于原版的 spline），最后量化到 byte 范围。</p>
 *
 * <pre>
 *   低频  (baseOctave -6) × 0.6   → 大陆尺度的"魔力富集区"
 *   中频  (baseOctave -3) × 0.3   → 区域起伏
 *   高频  (baseOctave  0) × 0.1   → 局部纹理
 * </pre>
 *
 * <p>纯函数、无共享可变状态；噪声实例按种子缓存，可以在任意线程并发调用。</p>
 */
public final class ManaNoise {

    private static final long SALT_LOW = 0x243F6A8885A308D3L;
    private static final long SALT_MID = 0x13198A2E03707344L;
    private static final long SALT_HIGH = 0xA4093822299F31D0L;

    private static final Map<Long, Samplers> CACHE = new ConcurrentHashMap<>();

    private ManaNoise() {
    }

    /** 某个种子下的三个噪声采样器。 */
    private record Samplers(Noise low, Noise mid, Noise high) {
    }

    /** 基础魔力值（不含消耗差量）。 */
    public static int base(long seed, int x, int y, int z) {
        Samplers s = CACHE.computeIfAbsent(seed, ManaNoise::create);

        var mana = FieldParams.mana;
        double v = s.low().get(x * mana.lowFreq(), y * mana.lowFreq(), z * mana.lowFreq()) * mana.lowWeight()
                + s.mid().get(x * mana.midFreq(), y * mana.midFreq(), z * mana.midFreq()) * mana.midWeight()
                + s.high().get(x * mana.highFreq(), y * mana.highFreq(), z * mana.highFreq()) * mana.highWeight();

        // 噪声大致落在 [-1,1]，先夹紧再压到 [0,1]，然后 smoothstep 整形
        // 放大系数从 1.5 降到 0.7：避免大量采样被压到 -128/+127 两端
        float t = Mth.smoothstep((float) Mth.clamp(0.5 + v * 0.7, 0.0, 1.0));
        return Mth.clamp(Math.round(t * 255.0f) - 128, -128, 127);
    }

    /** 参数变化后清空缓存，下次采样用新参数重建。 */
    public static void invalidate() {
        CACHE.clear();
    }

    private static Samplers create(long seed) {
        var mana = FieldParams.mana;
        NormalNoise lowDef = NormalNoise.builder()
                .setBaseOctave(-6).setOctaveCount(mana.lowOctaves()).build();
        NormalNoise midDef = NormalNoise.builder()
                .setBaseOctave(-3).setOctaveCount(mana.midOctaves()).build();
        NormalNoise highDef = NormalNoise.builder()
                .setBaseOctave(0).setOctaveCount(mana.highOctaves()).build();
        return new Samplers(
                lowDef.create(RandomSource.create(seed ^ SALT_LOW)),
                midDef.create(RandomSource.create(seed ^ SALT_MID)),
                highDef.create(RandomSource.create(seed ^ SALT_HIGH)));
    }
}
