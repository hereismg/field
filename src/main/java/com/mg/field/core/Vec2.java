package com.mg.field.core;

/**
 * 水平面上的二维向量（场只影响 X/Z 方向的移动，Y 方向留给重力和跳跃）。
 *
 * <p>用 record 而不是 Minecraft 的 {@code Vec3}，是为了让 core 包保持纯 Java、可单测。</p>
 */
public record Vec2(float x, float y) {

    public static final Vec2 ZERO = new Vec2(0f, 0f);

    public Vec2 add(Vec2 other) {
        return new Vec2(x + other.x, y + other.y);
    }

    public Vec2 scale(float k) {
        return new Vec2(x * k, y * k);
    }

    public float length() {
        return (float) Math.sqrt(x * x + y * y);
    }

    public boolean isZero() {
        return x == 0f && y == 0f;
    }
}
