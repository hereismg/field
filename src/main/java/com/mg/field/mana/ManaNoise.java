package com.mg.field.mana;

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

    private static final NormalNoise LOW_DEF = NormalNoise.builder()
            .setBaseOctave(-6).setOctaveCount(4).build();
    private static final NormalNoise MID_DEF = NormalNoise.builder()
            .setBaseOctave(-3).setOctaveCount(5).build();
    private static final NormalNoise HIGH_DEF = NormalNoise.builder()
            .setBaseOctave(0).setOctaveCount(3).build();

    private static final Map<Long, Samplers> CACHE = new ConcurrentHashMap<>();

    private ManaNoise() {
    }

    /** 某个种子下的三个噪声采样器。 */
    private record Samplers(Noise low, Noise mid, Noise high) {
    }

    /** 基础魔力值（不含消耗差量）。 */
    public static int base(long seed, int x, int y, int z) {
        Samplers s = CACHE.computeIfAbsent(seed, ManaNoise::create);

        double v = s.low().get(x * 0.004, y * 0.004, z * 0.004) * 0.6
                + s.mid().get(x * 0.02, y * 0.02, z * 0.02) * 0.3
                + s.high().get(x * 0.08, y * 0.08, z * 0.08) * 0.1;

        // 噪声大致落在 [-1,1]，先夹紧再压到 [0,1]，然后 smoothstep 整形
        float t = Mth.smoothstep((float) Mth.clamp(0.5 + v * 1.5, 0.0, 1.0));
        return Mth.clamp(Math.round(t * 255.0f) - 128, -128, 127);
    }

    private static Samplers create(long seed) {
        return new Samplers(
                LOW_DEF.create(RandomSource.create(seed ^ SALT_LOW)),
                MID_DEF.create(RandomSource.create(seed ^ SALT_MID)),
                HIGH_DEF.create(RandomSource.create(seed ^ SALT_HIGH)));
    }
}
