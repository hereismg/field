package com.mg.field.world;

import com.mg.field.core.FieldKind;
import com.mg.field.core.FieldSpec;
import com.mg.field.core.Vec2;
import com.mg.field.registry.FieldBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 场的采样入口：把"世界里有哪些场方块"翻译成"这一点的 A / B 值"。
 *
 * <p>和 Python demo 的 {@code field_at_point} 一致：遍历附近的场方块，
 * 按各自 {@link FieldSpec} 求贡献再相加。场是方块布局的纯函数，
 * 所以不做缓存、不存档、也不走网络同步。</p>
 *
 * <p>范围是"水平 7×7（切比雪夫半径 3）+ 垂直 ±1 层"，向量只有 X/Z 分量。</p>
 */
public final class FieldSampler {

    /** 垂直方向覆盖的层数：方块所在层 ±1。 */
    public static final int VERTICAL_RANGE = 1;

    /** 距方块中心多近开始软化（格）。方向在中心没有定义。 */
    public static final float SOFTEN_RADIUS = 0.7f;

    private FieldSampler() {
    }

    /** 一次采样的结果。 */
    public record Sample(Vec2 vector, float scalar) {
    }

    /**
     * 在连续坐标 {@code (x, y, z)} 处采样。
     *
     * @return 向量场 A（水平分量）与标量场 B（0..1）
     */
    public static Sample sample(Level level, double x, double y, double z) {
        BlockPos mid = BlockPos.containing(x, y, z);
        int reach = maxRadius();

        float fx = 0f;
        float fz = 0f;
        double scalar = 0.0;

        for (BlockPos cursor : BlockPos.betweenClosed(
                mid.offset(-reach, -VERTICAL_RANGE, -reach),
                mid.offset(reach, VERTICAL_RANGE, reach))) {
            BlockState state = level.getBlockState(cursor);
            if (!(state.getBlock() instanceof FieldBlock block)) {
                continue;
            }
            if (Math.abs(cursor.getY() - mid.getY()) > VERTICAL_RANGE) {
                continue;
            }

            FieldSpec spec = block.kind().spec();
            double dx = cursor.getX() + 0.5 - x;
            double dz = cursor.getZ() + 0.5 - z;
            double dist = Math.hypot(dx, dz);

            if (spec.mode() == FieldSpec.Mode.SCALAR) {
                scalar += spec.gain() * weight(spec, dist);
                continue;
            }
            if (dist < 1e-6) {
                continue;
            }
            // 和 demo 一样：先按切比雪夫距离判断是否在覆盖范围内
            if (Math.max(Math.abs(dx), Math.abs(dz)) > spec.radius() + 0.5) {
                continue;
            }

            double magnitude = spec.gain() * weight(spec, dist) * spec.sign();
            if (spec.mode() == FieldSpec.Mode.TANGENTIAL) {
                // 逆时针切向，与格点规则一致
                fx += (float) (dz / dist * magnitude);
                fz += (float) (-dx / dist * magnitude);
            } else {
                fx += (float) (dx / dist * magnitude);
                fz += (float) (dz / dist * magnitude);
            }
        }

        return new Sample(new Vec2(fx, fz), (float) Math.min(1.0, Math.max(0.0, scalar)));
    }

    /** 只要向量场的便捷入口。 */
    public static Vec2 vectorAt(Level level, double x, double y, double z) {
        return sample(level, x, y, z).vector();
    }

    /** 只要标量场的便捷入口。 */
    public static float scalarAt(Level level, double x, double y, double z) {
        return sample(level, x, y, z).scalar();
    }

    /** 所有已知种类的最大覆盖半径，决定扫描方框的大小。 */
    private static int maxRadius() {
        int max = 0;
        for (FieldSpec spec : FieldKind.specs()) {
            max = Math.max(max, spec.radius());
        }
        return max;
    }

    private static double weight(FieldSpec spec, double d) {
        double w = switch (spec.falloff()) {
            case CONSTANT -> 1.0;
            case INVERSE -> 1.0 / d;
            case INVERSE_SQUARE -> 1.0 / (d * d);
            case LINEAR -> Math.max(0.0, 1.0 - d / (spec.radius() + 0.5));
        };
        if (d < SOFTEN_RADIUS) {
            w *= d / SOFTEN_RADIUS;
        }
        return w;
    }
}

