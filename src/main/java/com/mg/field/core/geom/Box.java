package com.mg.field.core.geom;

import java.util.Objects;

/**
 * 不可变的轴对齐盒，等价于 Minecraft {@code net.minecraft.world.phys.AABB} 的数据层。
 *
 * <p>与 MC 的 AABB 的差异（有意为之）：</p>
 * <ul>
 *   <li>构造时把两个对角点<b>排序</b>，传反坐标不会静默失效；</li>
 *   <li>拒绝 NaN / 无穷，避免脏数据污染后续并集与分解算法；</li>
 *   <li>不依赖 Minecraft，{@code core} 层可以脱离游戏单测。</li>
 * </ul>
 *
 * <p>区间语义：{@link #contains(double, double, double)} 每轴半开（含 min、不含 max），
 * 与方块占位一致；{@link #overlaps(Box)} 要求<b>正体积</b>重叠，贴面不算重叠。</p>
 *
 * <p>所有“修改”都返回新实例；空盒（任一轴 size &lt;= 0）用一个公共常量
 * {@link #EMPTY} 表示，空盒不包含任何点。</p>
 */
public record Box(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {

    /** 空盒：零体积，位于原点。 */
    public static final Box EMPTY = new Box(0, 0, 0, 0, 0, 0);

    public Box {
        requireFinite(minX, "minX");
        requireFinite(minY, "minY");
        requireFinite(minZ, "minZ");
        requireFinite(maxX, "maxX");
        requireFinite(maxY, "maxY");
        requireFinite(maxZ, "maxZ");

        double x0 = Math.min(minX, maxX);
        double x1 = Math.max(minX, maxX);
        double y0 = Math.min(minY, maxY);
        double y1 = Math.max(minY, maxY);
        double z0 = Math.min(minZ, maxZ);
        double z1 = Math.max(minZ, maxZ);

        minX = normalizeZero(x0);
        maxX = normalizeZero(x1);
        minY = normalizeZero(y0);
        maxY = normalizeZero(y1);
        minZ = normalizeZero(z0);
        maxZ = normalizeZero(z1);
    }

    /** 用两个对角点构造，坐标顺序无所谓。 */
    public static Box of(double x1, double y1, double z1, double x2, double y2, double z2) {
        return new Box(x1, y1, z1, x2, y2, z2);
    }

    /**
     * 在两个盒之间线性插值，{@code t} 会被夹在 [0, 1]。
     *
     * <p>两个盒不需要有相同的尺寸或位置；结果按分量插值，用于“平滑跟随”
     * 这类动画。</p>
     */
    public static Box lerp(Box from, Box to, double t) {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        double k = Math.max(0.0, Math.min(1.0, t));
        return of(
                lerp(from.minX, to.minX, k), lerp(from.minY, to.minY, k), lerp(from.minZ, to.minZ, k),
                lerp(from.maxX, to.maxX, k), lerp(from.maxY, to.maxY, k), lerp(from.maxZ, to.maxZ, k));
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    /** 方块 (x, y, z) 占据的 1×1×1 盒。 */
    public static Box unit(double x, double y, double z) {
        requireFinite(x, "x");
        requireFinite(y, "y");
        requireFinite(z, "z");
        return new Box(x, y, z, x + 1, y + 1, z + 1);
    }

    /**
     * 以给定点为中心、边长为 {@code size} 的立方体。
     *
     * <p>用于“方块周围 N×N×N”的区域：例如方块中心 (x+0.5, y+0.5, z+0.5)、
     * 边长 9，得到 {@code [x-4, x+5]}。</p>
     */
    public static Box centered(double centerX, double centerY, double centerZ, double size) {
        requireFinite(centerX, "centerX");
        requireFinite(centerY, "centerY");
        requireFinite(centerZ, "centerZ");
        requireFinite(size, "size");
        if (!(size > 0)) {
            return EMPTY;
        }
        double half = size * 0.5;
        return of(centerX - half, centerY - half, centerZ - half,
                centerX + half, centerY + half, centerZ + half);
    }

    // ---------- 尺寸 ----------

    public double sizeX() {
        return maxX - minX;
    }

    public double sizeY() {
        return maxY - minY;
    }

    public double sizeZ() {
        return maxZ - minZ;
    }

    public double centerX() {
        return (minX + maxX) * 0.5;
    }

    public double centerY() {
        return (minY + maxY) * 0.5;
    }

    public double centerZ() {
        return (minZ + maxZ) * 0.5;
    }

    public double volume() {
        return isEmpty() ? 0 : sizeX() * sizeY() * sizeZ();
    }

    public boolean isEmpty() {
        return sizeX() <= 0 || sizeY() <= 0 || sizeZ() <= 0;
    }

    // ---------- 判定 ----------

    /** 点是否在盒内；每轴半开，[min, max)。 */
    public boolean contains(double x, double y, double z) {
        return x >= minX && x < maxX
                && y >= minY && y < maxY
                && z >= minZ && z < maxZ;
    }

    /**
     * 盒是否完全包含另一个盒。
     *
     * <p>空盒视为“没有点”，因此恒为 true（vacuous truth）。</p>
     */
    public boolean contains(Box other) {
        if (other.isEmpty()) {
            return true;
        }
        return other.minX >= minX && other.maxX <= maxX
                && other.minY >= minY && other.maxY <= maxY
                && other.minZ >= minZ && other.maxZ <= maxZ;
    }

    /** 两个盒是否有正体积重叠；贴面（零体积接触）不算。 */
    public boolean overlaps(Box other) {
        return minX < other.maxX && other.minX < maxX
                && minY < other.maxY && other.minY < maxY
                && minZ < other.maxZ && other.minZ < maxZ;
    }

    // ---------- 变换 ----------

    /** 包住两个盒的最小盒。 */
    public Box union(Box other) {
        if (isEmpty()) {
            return other;
        }
        if (other.isEmpty()) {
            return this;
        }
        return new Box(
                Math.min(minX, other.minX), Math.min(minY, other.minY), Math.min(minZ, other.minZ),
                Math.max(maxX, other.maxX), Math.max(maxY, other.maxY), Math.max(maxZ, other.maxZ));
    }

    /** 两盒的交；没有重叠时返回 {@link #EMPTY}。 */
    public Box intersection(Box other) {
        double nx0 = Math.max(minX, other.minX);
        double nx1 = Math.min(maxX, other.maxX);
        double ny0 = Math.max(minY, other.minY);
        double ny1 = Math.min(maxY, other.maxY);
        double nz0 = Math.max(minZ, other.minZ);
        double nz1 = Math.min(maxZ, other.maxZ);
        if (nx0 >= nx1 || ny0 >= ny1 || nz0 >= nz1) {
            return EMPTY;
        }
        return new Box(nx0, ny0, nz0, nx1, ny1, nz1);
    }

    /** 四周同时外扩 d；d 为负数时收缩，收缩到没有体积则返回 {@link #EMPTY}。 */
    public Box expand(double d) {
        return expand(d, d, d);
    }

    /** 各轴分别外扩；负数收缩，收缩到没有体积则返回 {@link #EMPTY}。 */
    public Box expand(double dx, double dy, double dz) {
        if (isEmpty()) {
            return EMPTY;
        }
        double x0 = minX - dx;
        double x1 = maxX + dx;
        double y0 = minY - dy;
        double y1 = maxY + dy;
        double z0 = minZ - dz;
        double z1 = maxZ + dz;
        if (x0 >= x1 || y0 >= y1 || z0 >= z1) {
            return EMPTY;
        }
        return new Box(x0, y0, z0, x1, y1, z1);
    }

    /** 只朝一个方向拉伸：正数扩 max，负数扩 min。 */
    public Box expandTowards(double dx, double dy, double dz) {
        if (isEmpty()) {
            return EMPTY;
        }
        double x0 = minX + Math.min(0, dx);
        double x1 = maxX + Math.max(0, dx);
        double y0 = minY + Math.min(0, dy);
        double y1 = maxY + Math.max(0, dy);
        double z0 = minZ + Math.min(0, dz);
        double z1 = maxZ + Math.max(0, dz);
        if (x0 >= x1 || y0 >= y1 || z0 >= z1) {
            return EMPTY;
        }
        return new Box(x0, y0, z0, x1, y1, z1);
    }

    public Box move(double dx, double dy, double dz) {
        if (isEmpty()) {
            return EMPTY;
        }
        return new Box(minX + dx, minY + dy, minZ + dz, maxX + dx, maxY + dy, maxZ + dz);
    }

    // ---------- copy-with ----------

    public Box withMinX(double value) {
        return value >= maxX ? EMPTY : new Box(value, minY, minZ, maxX, maxY, maxZ);
    }

    public Box withMinY(double value) {
        return value >= maxY ? EMPTY : new Box(minX, value, minZ, maxX, maxY, maxZ);
    }

    public Box withMinZ(double value) {
        return value >= maxZ ? EMPTY : new Box(minX, minY, value, maxX, maxY, maxZ);
    }

    public Box withMaxX(double value) {
        return value <= minX ? EMPTY : new Box(minX, minY, minZ, value, maxY, maxZ);
    }

    public Box withMaxY(double value) {
        return value <= minY ? EMPTY : new Box(minX, minY, minZ, maxX, value, maxZ);
    }

    public Box withMaxZ(double value) {
        return value <= minZ ? EMPTY : new Box(minX, minY, minZ, maxX, maxY, value);
    }

    // ---------- 差集 ----------

    /** {@code this \ other} 的不相交分解，最多 6 块；完全被包含时返回空列表。 */
    public java.util.List<Box> subtract(Box other) {
        return BoxOps.subtract(this, other);
    }

    // ---------- 内部 ----------

    private static void requireFinite(double v, String name) {
        if (!Double.isFinite(v)) {
            throw new IllegalArgumentException(name + " must be finite: " + v);
        }
    }

    private static double normalizeZero(double v) {
        return v == 0.0 ? 0.0 : v;
    }

    @Override
    public String toString() {
        return "Box[(" + minX + ", " + minY + ", " + minZ + ") -> (" + maxX + ", " + maxY + ", " + maxZ + ")]";
    }
}
