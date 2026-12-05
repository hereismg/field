package com.mg.field.core.geom;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 多个轴对齐盒的并集。
 *
 * <p>设计成两层：</p>
 * <ul>
 *   <li>{@code raw}：用户加进来的原始盒，写入是 O(1) 追加；</li>
 *   <li>{@code components}：严格两两不重叠的分解，惰性构建、缓存，任何 {@link #add} 都会作废。</li>
 * </ul>
 *
 * <p>点/盒的命中判断只需要 {@code raw}；体积、差集、集合包含才需要 {@code components}。
 * 所以纯命中场景永远不用付分解的钱。</p>
 *
 * <p><b>非线程安全</b>，需要快照请用 {@link #copy()}。</p>
 */
public final class BoxUnion {

    private final List<Box> raw = new ArrayList<>();
    /** 惰性缓存；null 表示需要重建。 */
    private List<Box> components;

    public BoxUnion() {
    }

    public static BoxUnion of(Iterable<Box> boxes) {
        BoxUnion union = new BoxUnion();
        union.addAll(boxes);
        return union;
    }

    public static BoxUnion of(Box... boxes) {
        BoxUnion union = new BoxUnion();
        for (Box box : boxes) {
            union.add(box);
        }
        return union;
    }

    // ---------- 写入 ----------

    /**
     * 添加一个盒，返回自身以便链式调用。
     *
     * <p>空盒直接忽略；如果新盒已被现有某个盒包含，也直接忽略（避免无意义的分解）。</p>
     */
    public BoxUnion add(Box box) {
        Objects.requireNonNull(box, "box");
        if (box.isEmpty()) {
            return this;
        }
        for (Box existing : raw) {
            if (existing.contains(box)) {
                return this;
            }
        }
        raw.add(box);
        components = null;
        return this;
    }

    public BoxUnion addAll(Iterable<Box> boxes) {
        Objects.requireNonNull(boxes, "boxes");
        for (Box box : boxes) {
            add(box);
        }
        return this;
    }

    public void clear() {
        raw.clear();
        components = null;
    }

    // ---------- 视图 ----------

    public boolean isEmpty() {
        return raw.isEmpty();
    }

    /** 原始输入的数量（未去重、未分解）。 */
    public int size() {
        return raw.size();
    }

    /** 分解后的组件数；会触发一次分解。 */
    public int componentCount() {
        return components().size();
    }

    /** 原始输入的只读快照。 */
    public List<Box> rawBoxes() {
        return List.copyOf(raw);
    }

    /** 两两不重叠的组件，惰性构建并缓存。返回不可变列表。 */
    public List<Box> components() {
        if (components == null) {
            components = List.copyOf(BoxOps.buildComponents(raw));
        }
        return components;
    }

    /** 所有盒的外包盒；空集合返回 {@link Box#EMPTY}。 */
    public Box hull() {
        Box hull = Box.EMPTY;
        for (Box box : raw) {
            if (box.isEmpty()) {
                continue;
            }
            hull = hull.isEmpty() ? box : hull.union(box);
        }
        return hull;
    }

    // ---------- 判定（不需要分解） ----------

    public boolean contains(double x, double y, double z) {
        for (Box box : raw) {
            if (box.contains(x, y, z)) {
                return true;
            }
        }
        return false;
    }

    /** 盒是否被并集完全覆盖（可能由多个盒拼起来覆盖）。 */
    public boolean contains(Box box) {
        if (box.isEmpty()) {
            return true;
        }
        for (Box existing : raw) {
            if (existing.contains(box)) {
                return true;
            }
        }
        return BoxOps.covers(components(), box);
    }

    /** 盒是否与并集有正体积重叠。 */
    public boolean intersects(Box box) {
        if (box.isEmpty()) {
            return false;
        }
        for (Box existing : raw) {
            if (existing.overlaps(box)) {
                return true;
            }
        }
        return false;
    }

    // ---------- 度量与集合运算（需要分解） ----------

    public double volume() {
        double volume = 0;
        for (Box component : components()) {
            volume += component.volume();
        }
        return volume;
    }

    public boolean intersects(BoxUnion other) {
        Objects.requireNonNull(other, "other");
        if (isEmpty() || other.isEmpty()) {
            return false;
        }
        if (!hull().overlaps(other.hull())) {
            return false;
        }
        List<Box> mine = components();
        List<Box> theirs = other.components();
        for (Box a : mine) {
            for (Box b : theirs) {
                if (a.overlaps(b)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 本并集是否完全覆盖另一个并集。 */
    public boolean contains(BoxUnion other) {
        Objects.requireNonNull(other, "other");
        if (other.isEmpty()) {
            return true;
        }
        List<Box> mine = components();
        for (Box box : other.rawBoxes()) {
            if (!BoxOps.covers(mine, box)) {
                return false;
            }
        }
        return true;
    }

    public BoxUnion union(BoxUnion other) {
        Objects.requireNonNull(other, "other");
        BoxUnion result = copy();
        result.addAll(other.raw);
        return result;
    }

    /** 从并集中挖掉一个盒，返回新实例。 */
    public BoxUnion subtract(Box cut) {
        Objects.requireNonNull(cut, "cut");
        BoxUnion result = new BoxUnion();
        for (Box box : raw) {
            result.raw.addAll(BoxOps.subtract(box, cut));
        }
        return result;
    }

    /** 两个并集的交，返回新实例。 */
    public BoxUnion intersection(BoxUnion other) {
        Objects.requireNonNull(other, "other");
        BoxUnion result = new BoxUnion();
        for (Box mine : components()) {
            for (Box theirs : other.components()) {
                Box overlap = mine.intersection(theirs);
                if (!overlap.isEmpty()) {
                    result.raw.add(overlap);
                }
            }
        }
        return result;
    }

    public BoxUnion copy() {
        BoxUnion copy = new BoxUnion();
        copy.raw.addAll(raw);
        return copy;
    }

    @Override
    public String toString() {
        return "BoxUnion[" + raw.size() + " boxes, hull=" + hull() + "]";
    }
}
