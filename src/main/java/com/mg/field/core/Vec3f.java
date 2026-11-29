package com.mg.field.core;

/**
 * 三维向量。场现在是立体（7×7×7），向量也带 Y 分量。
 *
 * <p>用 record 而不是 Minecraft 的 {@code Vec3}，让 core 包保持纯 Java、可单测。</p>
 */
public record Vec3f(float x, float y, float z) {

    public static final Vec3f ZERO = new Vec3f(0f, 0f, 0f);

    public Vec3f add(Vec3f other) {
        return new Vec3f(x + other.x, y + other.y, z + other.z);
    }

    public Vec3f scale(float k) {
        return new Vec3f(x * k, y * k, z * k);
    }

    public float length() {
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    public boolean isZero() {
        return x == 0f && y == 0f && z == 0f;
    }
}
