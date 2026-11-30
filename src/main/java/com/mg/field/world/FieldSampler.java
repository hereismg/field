package com.mg.field.world;

import com.mg.field.config.FieldParams;
import com.mg.field.core.FieldSpec;
import com.mg.field.core.Vec3f;
import com.mg.field.registry.FieldBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 场的采样入口：把"世界里有哪些场方块"翻译成"这一点的 A / B 值"。
 *
 * <p>场是<b>立体</b>的：覆盖范围是 {@code (2r+1)³} 的立方体（默认 7×7×7），
 * 向量是三维的，指向方块中心。判距用三维切比雪夫距离，强度用三维欧氏距离。</p>
 *
 * <p>和 demo 一样：所有贡献逐格相加，场是方块布局的纯函数，不做缓存、不走网络同步。</p>
 */
public final class FieldSampler {

    /** 距方块中心多近开始软化（格）。方向在中心没有定义。 */
    public static final float SOFTEN_RADIUS = 0.7f;

    private FieldSampler() {
    }

    /** 一次采样的结果。 */
    public record Sample(Vec3f vector, float scalar) {
    }

    /**
     * 在连续坐标处采样。
     *
     * @return 向量场 A（三维）与标量场 B（0..1）
     */
    public static Sample sample(Level level, double x, double y, double z) {
        BlockPos mid = BlockPos.containing(x, y, z);
        int radius = FieldParams.field.radius();

        float fx = 0f;
        float fy = 0f;
        float fz = 0f;
        double scalar = 0.0;

        for (BlockPos cursor : BlockPos.betweenClosed(
                mid.offset(-radius, -radius, -radius),
                mid.offset(radius, radius, radius))) {
            BlockState state = level.getBlockState(cursor);
            if (!(state.getBlock() instanceof FieldBlock block)) {
                continue;
            }

            FieldSpec spec = block.kind().spec();
            double dx = cursor.getX() + 0.5 - x;
            double dy = cursor.getY() + 0.5 - y;
            double dz = cursor.getZ() + 0.5 - z;

            if (spec.mode() == FieldSpec.Mode.SCALAR) {
                double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                scalar += spec.gain() * weight(spec, dist, radius);
                continue;
            }

            Vec3f c = contribution(spec, dx, dy, dz);
            fx += c.x();
            fy += c.y();
            fz += c.z();
        }

        return new Sample(new Vec3f(fx, fy, fz), (float) Math.min(1.0, Math.max(0.0, scalar)));
    }

    /** 只要向量场的便捷入口。 */
    public static Vec3f vectorAt(Level level, double x, double y, double z) {
        return sample(level, x, y, z).vector();
    }

    /** 只要标量场的便捷入口。 */
    public static float scalarAt(Level level, double x, double y, double z) {
        return sample(level, x, y, z).scalar();
    }

    /**
     * 单个源对某一点的贡献。
     *
     * <p>给可视化用：一帧只收集一次源方块，然后对每个显示格调用它，
     * 避免每格都重新扫一遍世界。</p>
     *
     * @param dx 方块中心 − 采样点的 X（dy、dz 同理）
     */
    public static Vec3f contribution(FieldSpec spec, double dx, double dy, double dz) {
        if (spec.mode() == FieldSpec.Mode.SCALAR) {
            return Vec3f.ZERO;
        }
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist < 1e-6) {
            return Vec3f.ZERO;
        }

        int radius = FieldParams.field.radius();
        if (Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz))) > radius + 0.5) {
            return Vec3f.ZERO;
        }

        double magnitude = spec.gain() * weight(spec, dist, radius) * spec.sign();
        if (spec.mode() == FieldSpec.Mode.TANGENTIAL) {
            // 绕 Y 轴旋转：水平面内切向
            double horizontal = Math.hypot(dx, dz);
            if (horizontal < 1e-6) {
                return Vec3f.ZERO;
            }
            return new Vec3f(
                    (float) (dz / horizontal * magnitude),
                    0f,
                    (float) (-dx / horizontal * magnitude));
        }
        return new Vec3f(
                (float) (dx / dist * magnitude),
                (float) (dy / dist * magnitude),
                (float) (dz / dist * magnitude));
    }

    private static double weight(FieldSpec spec, double d, int radius) {
        double w = switch (spec.falloff()) {
            case CONSTANT -> 1.0;
            case INVERSE -> 1.0 / d;
            case INVERSE_SQUARE -> 1.0 / (d * d);
            case LINEAR -> Math.max(0.0, 1.0 - d / (radius + 0.5));
        };
        if (d < SOFTEN_RADIUS) {
            w *= d / SOFTEN_RADIUS;
        }
        return w;
    }
}
