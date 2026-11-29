package com.mg.field.core;

/**
 * 一种方块对场的贡献规则。纯数据，不依赖 Minecraft。
 *
 * <p>与 Python demo 里 {@code FieldSpec} 一一对应：半径、模式、符号、强度、衰减。</p>
 *
 * @param radius  覆盖半径（切比雪夫距离），1 表示 3×3
 * @param mode    贡献方向：径向 / 切向 / 标量
 * @param sign    +1 吸引，-1 排斥（对切向而言是顺/逆时针）
 * @param gain    强度系数
 * @param falloff 随距离的衰减方式
 */
public record FieldSpec(int radius, Mode mode, float sign, float gain, Falloff falloff) {

    public FieldSpec {
        if (radius < 0) {
            throw new IllegalArgumentException("radius must be >= 0");
        }
    }

    /** 贡献方向。 */
    public enum Mode {
        /** 指向源（或用 sign 反转）。 */
        RADIAL,
        /** 绕源切向旋转。 */
        TANGENTIAL,
        /** 只写标量场 B，不产生向量。 */
        SCALAR
    }

    /** 强度随距离的衰减。 */
    public enum Falloff {
        /** 范围内恒为 1（demo 里的 A / R / C）。 */
        CONSTANT,
        /** 1/r（长程）。 */
        INVERSE,
        /** 1/r²（短程）。 */
        INVERSE_SQUARE,
        /** 线性衰减到 0（标量场用）。 */
        LINEAR
    }
}
