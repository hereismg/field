package com.mg.field.world;

import com.mg.field.core.Vec2;
import net.minecraft.world.level.Level;

/**
 * 场的采样入口：把"世界里有哪些源方块"翻译成"这一点的 A / B 值"。
 *
 * <p>M0 只留接口。M1 的实现思路（和 demo 的 {@code field_at_point} 一致）：</p>
 * <ol>
 *   <li>以采样点为中心，遍历方圆 {@code config.radius} 格内的方块；</li>
 *   <li>命中 {@code FieldKind} 就按它的 {@code FieldSpec} 求贡献；</li>
 *   <li>所有贡献相加，径向/切向进 A，标量进 B。</li>
 * </ol>
 *
 * <p>注意这里不做缓存：场是方块布局的纯函数，而"附近有哪些方块"本来就是世界数据。</p>
 */
public final class FieldSampler {

    private FieldSampler() {
    }

    /**
     * 采样某点的向量场 A（只有水平分量）。
     *
     * @return 该点的 A 向量；M0 阶段恒为 {@link Vec2#ZERO}
     */
    public static Vec2 vectorAt(Level level, double x, double y, double z) {
        // TODO(M1): 遍历附近源方块，按 FieldKind.spec() 累加向量贡献
        return Vec2.ZERO;
    }

    /**
     * 采样某点的标量场 B。
     *
     * @return 0..1 的强度；M0 阶段恒为 0
     */
    public static float scalarAt(Level level, double x, double y, double z) {
        // TODO(M1): 遍历附近源方块，累加标量贡献并 clamp 到 0..1
        return 0f;
    }
}
