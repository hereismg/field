package com.mg.field.mana;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 魔力场的粗粒度流场：在扫描时顺便算出 ∇f 的网格，供粒子/线段做三线性插值。
 *
 * <p>纯数据、只读，可以在任意线程安全使用。粒子每 tick 只查这张表，不再采样噪声。</p>
 */
public final class ManaFlowField {

    private final int originX;
    private final int originY;
    private final int originZ;
    private final int step;
    private final int dim;
    /** dim³ × 3 的梯度分量。 */
    private final float[] flow;
    /** dim³ 的魔力值。 */
    private final short[] values;

    private ManaFlowField(int originX, int originY, int originZ, int step, int dim,
                          float[] flow, short[] values) {
        this.originX = originX;
        this.originY = originY;
        this.originZ = originZ;
        this.step = step;
        this.dim = dim;
        this.flow = flow;
        this.values = values;
    }

    /**
     * 构建流场。
     *
     * @param radius 覆盖半径（格）
     * @param step   网格步长（格），建议 2~4
     */
    public static ManaFlowField build(int cx, int cy, int cz, int radius, int step,
                                      ManaScanner.ValueSource source) {
        int safeStep = Math.max(1, step);
        int dim = (2 * radius) / safeStep + 1;
        int originX = cx - radius;
        int originY = cy - radius;
        int originZ = cz - radius;

        float[] flow = new float[dim * dim * dim * 3];
        short[] values = new short[dim * dim * dim];
        double h = Math.max(0.5, safeStep / 2.0);

        for (int i = 0; i < dim; i++) {
            int x = originX + i * safeStep;
            for (int j = 0; j < dim; j++) {
                int y = originY + j * safeStep;
                for (int k = 0; k < dim; k++) {
                    int z = originZ + k * safeStep;

                    int value = Mth.clamp(source.value(x, y, z), ManaField.MIN, ManaField.MAX);
                    int index = index(i, j, k, dim);
                    values[index] = (short) value;

                    double gx = (source.value(
                            (int) Math.floor(x + h), y, z) - source.value((int) Math.floor(x - h), y, z));
                    double gy = (source.value(
                            x, (int) Math.floor(y + h), z) - source.value(x, (int) Math.floor(y - h), z));
                    double gz = (source.value(
                            x, y, (int) Math.floor(z + h)) - source.value(x, y, (int) Math.floor(z - h)));

                    int base = index * 3;
                    flow[base] = (float) (gx / (2 * h));
                    flow[base + 1] = (float) (gy / (2 * h));
                    flow[base + 2] = (float) (gz / (2 * h));
                }
            }
        }
        return new ManaFlowField(originX, originY, originZ, safeStep, dim, flow, values);
    }

    /** 三线性插值取梯度。 */
    public Vec3 flowAt(double x, double y, double z) {
        double fx = Mth.clamp((x - originX) / step, 0.0, dim - 1.0);
        double fy = Mth.clamp((y - originY) / step, 0.0, dim - 1.0);
        double fz = Mth.clamp((z - originZ) / step, 0.0, dim - 1.0);

        int i0 = Math.min((int) fx, dim - 2 < 0 ? 0 : dim - 2);
        int j0 = Math.min((int) fy, dim - 2 < 0 ? 0 : dim - 2);
        int k0 = Math.min((int) fz, dim - 2 < 0 ? 0 : dim - 2);
        int i1 = Math.min(i0 + 1, dim - 1);
        int j1 = Math.min(j0 + 1, dim - 1);
        int k1 = Math.min(k0 + 1, dim - 1);

        double tx = fx - i0;
        double ty = fy - j0;
        double tz = fz - k0;

        double gx = lerp3(i0, j0, k0, i1, j1, k1, tx, ty, tz, 0);
        double gy = lerp3(i0, j0, k0, i1, j1, k1, tx, ty, tz, 1);
        double gz = lerp3(i0, j0, k0, i1, j1, k1, tx, ty, tz, 2);
        return new Vec3(gx, gy, gz);
    }

    /** 三线性插值取魔力值。 */
    public int valueAt(double x, double y, double z) {
        double fx = Mth.clamp((x - originX) / step, 0.0, dim - 1.0);
        double fy = Mth.clamp((y - originY) / step, 0.0, dim - 1.0);
        double fz = Mth.clamp((z - originZ) / step, 0.0, dim - 1.0);

        int i0 = Math.min((int) fx, Math.max(0, dim - 2));
        int j0 = Math.min((int) fy, Math.max(0, dim - 2));
        int k0 = Math.min((int) fz, Math.max(0, dim - 2));
        int i1 = Math.min(i0 + 1, dim - 1);
        int j1 = Math.min(j0 + 1, dim - 1);
        int k1 = Math.min(k0 + 1, dim - 1);

        double tx = fx - i0;
        double ty = fy - j0;
        double tz = fz - k0;

        double v = 0;
        v += values[index(i0, j0, k0, dim)] * (1 - tx) * (1 - ty) * (1 - tz);
        v += values[index(i1, j0, k0, dim)] * tx * (1 - ty) * (1 - tz);
        v += values[index(i0, j1, k0, dim)] * (1 - tx) * ty * (1 - tz);
        v += values[index(i1, j1, k0, dim)] * tx * ty * (1 - tz);
        v += values[index(i0, j0, k1, dim)] * (1 - tx) * (1 - ty) * tz;
        v += values[index(i1, j0, k1, dim)] * tx * (1 - ty) * tz;
        v += values[index(i0, j1, k1, dim)] * (1 - tx) * ty * tz;
        v += values[index(i1, j1, k1, dim)] * tx * ty * tz;
        return (int) Math.round(v);
    }

    public int originX() {
        return originX;
    }

    public int originY() {
        return originY;
    }

    public int originZ() {
        return originZ;
    }

    public int step() {
        return step;
    }

    public int dim() {
        return dim;
    }

    private double lerp3(int i0, int j0, int k0, int i1, int j1, int k1,
                         double tx, double ty, double tz, int component) {
        double c000 = component(i0, j0, k0, component);
        double c100 = component(i1, j0, k0, component);
        double c010 = component(i0, j1, k0, component);
        double c110 = component(i1, j1, k0, component);
        double c001 = component(i0, j0, k1, component);
        double c101 = component(i1, j0, k1, component);
        double c011 = component(i0, j1, k1, component);
        double c111 = component(i1, j1, k1, component);

        double x00 = c000 + (c100 - c000) * tx;
        double x10 = c010 + (c110 - c010) * tx;
        double x01 = c001 + (c101 - c001) * tx;
        double x11 = c011 + (c111 - c011) * tx;
        double y0 = x00 + (x10 - x00) * ty;
        double y1 = x01 + (x11 - x01) * ty;
        return y0 + (y1 - y0) * tz;
    }

    private double component(int i, int j, int k, int component) {
        return flow[index(i, j, k, dim) * 3 + component];
    }

    private static int index(int i, int j, int k, int dim) {
        return (i * dim + j) * dim + k;
    }
}
