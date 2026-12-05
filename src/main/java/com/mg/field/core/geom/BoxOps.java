package com.mg.field.core.geom;

import java.util.ArrayList;
import java.util.List;

/**
 * 并集算法的内核：盒减盒、不相交分解、贪心合并。
 *
 * <p>全部是包内实现细节，对外只暴露 {@link BoxUnion} 与 {@link Box#subtract(Box)}。</p>
 */
final class BoxOps {

    private BoxOps() {
    }

    /**
     * {@code a \ b} 的不相交分解：最多 6 块，且并集恰好是差集。
     *
     * <p>做法是沿 X、Y、Z 逐轴切板：先切出 b 在 X 两侧的部分，再把 b 在 Y 上
     * 夹到剩余区间，最后 Z 同理。每一步都用上一步裁剪后的 {@code cur}，
     * 保证六块两两不相交。</p>
     */
    static List<Box> subtract(Box a, Box b) {
        if (a.isEmpty()) {
            return List.of();
        }
        if (b.isEmpty() || !a.overlaps(b)) {
            return List.of(a);
        }

        double cx0 = Math.max(a.minX(), b.minX());
        double cx1 = Math.min(a.maxX(), b.maxX());
        double cy0 = Math.max(a.minY(), b.minY());
        double cy1 = Math.min(a.maxY(), b.maxY());
        double cz0 = Math.max(a.minZ(), b.minZ());
        double cz1 = Math.min(a.maxZ(), b.maxZ());

        List<Box> out = new ArrayList<>(6);

        // X 方向的两块：完整的 Y、Z 范围
        if (a.minX() < cx0) {
            out.add(Box.of(a.minX(), a.minY(), a.minZ(), cx0, a.maxY(), a.maxZ()));
        }
        if (cx1 < a.maxX()) {
            out.add(Box.of(cx1, a.minY(), a.minZ(), a.maxX(), a.maxY(), a.maxZ()));
        }
        // Y 方向的两块：X 已夹在 [cx0, cx1]
        if (a.minY() < cy0) {
            out.add(Box.of(cx0, a.minY(), a.minZ(), cx1, cy0, a.maxZ()));
        }
        if (cy1 < a.maxY()) {
            out.add(Box.of(cx0, cy1, a.minZ(), cx1, a.maxY(), a.maxZ()));
        }
        // Z 方向的两块：X、Y 都已夹住
        if (a.minZ() < cz0) {
            out.add(Box.of(cx0, cy0, a.minZ(), cx1, cy1, cz0));
        }
        if (cz1 < a.maxZ()) {
            out.add(Box.of(cx0, cy0, cz1, cx1, cy1, a.maxZ()));
        }

        out.removeIf(Box::isEmpty);
        return out;
    }

    /**
     * 把一串可能重叠的盒变成两两不重叠的组件。
     *
     * <p>逐个插入：新盒先与已插入的每个组件做差集，剩下的碎片再追加。
     * 因为已有组件两两不相交，插完仍然满足不变量。</p>
     */
    static List<Box> buildComponents(List<Box> raw) {
        List<Box> components = new ArrayList<>();
        for (Box box : raw) {
            if (box.isEmpty()) {
                continue;
            }
            List<Box> pieces = new ArrayList<>(1);
            pieces.add(box);
            for (Box existing : components) {
                if (pieces.isEmpty()) {
                    break;
                }
                List<Box> next = new ArrayList<>(pieces.size() * 2);
                for (Box piece : pieces) {
                    next.addAll(subtract(piece, existing));
                }
                pieces = next;
            }
            components.addAll(pieces);
        }
        mergeInPlace(components);
        return components;
    }

    /** 用组件裁剪目标盒，返回是否被完全覆盖。 */
    static boolean covers(List<Box> components, Box target) {
        if (target.isEmpty()) {
            return true;
        }
        List<Box> pieces = new ArrayList<>(1);
        pieces.add(target);
        for (Box component : components) {
            if (pieces.isEmpty()) {
                return true;
            }
            List<Box> next = new ArrayList<>(pieces.size() * 2);
            for (Box piece : pieces) {
                next.addAll(subtract(piece, component));
            }
            pieces = next;
        }
        return pieces.isEmpty();
    }

    /** 贪心合并：同轴相邻且另外两轴区间相同的组件合成一个。 */
    static void mergeInPlace(List<Box> boxes) {
        if (boxes.size() < 2) {
            return;
        }
        boolean changed = true;
        int guard = 0;
        while (changed && guard++ < 8) {
            changed = mergePass(boxes);
        }
    }

    private static boolean mergePass(List<Box> boxes) {
        boolean changed = false;
        for (int i = 0; i < boxes.size(); i++) {
            Box head = boxes.get(i);
            for (int j = boxes.size() - 1; j > i; j--) {
                Box merged = tryMerge(head, boxes.get(j));
                if (merged != null) {
                    boxes.set(i, merged);
                    boxes.remove(j);
                    head = merged;
                    changed = true;
                }
            }
        }
        return changed;
    }

    /** 两个盒能否合成一个盒；不能则返回 null。 */
    private static Box tryMerge(Box a, Box b) {
        if (a.isEmpty() || b.isEmpty()) {
            return null;
        }
        // 沿 X 相邻
        if (sameRangeYZ(a, b)) {
            if (a.maxX() == b.minX()) {
                return Box.of(a.minX(), a.minY(), a.minZ(), b.maxX(), a.maxY(), a.maxZ());
            }
            if (b.maxX() == a.minX()) {
                return Box.of(b.minX(), a.minY(), a.minZ(), a.maxX(), a.maxY(), a.maxZ());
            }
        }
        // 沿 Y 相邻
        if (sameRangeXZ(a, b)) {
            if (a.maxY() == b.minY()) {
                return Box.of(a.minX(), a.minY(), a.minZ(), a.maxX(), b.maxY(), a.maxZ());
            }
            if (b.maxY() == a.minY()) {
                return Box.of(a.minX(), b.minY(), a.minZ(), a.maxX(), a.maxY(), a.maxZ());
            }
        }
        // 沿 Z 相邻
        if (sameRangeXY(a, b)) {
            if (a.maxZ() == b.minZ()) {
                return Box.of(a.minX(), a.minY(), a.minZ(), a.maxX(), a.maxY(), b.maxZ());
            }
            if (b.maxZ() == a.minZ()) {
                return Box.of(a.minX(), a.minY(), b.minZ(), a.maxX(), a.maxY(), a.maxZ());
            }
        }
        return null;
    }

    private static boolean sameRangeYZ(Box a, Box b) {
        return a.minY() == b.minY() && a.maxY() == b.maxY()
                && a.minZ() == b.minZ() && a.maxZ() == b.maxZ();
    }

    private static boolean sameRangeXZ(Box a, Box b) {
        return a.minX() == b.minX() && a.maxX() == b.maxX()
                && a.minZ() == b.minZ() && a.maxZ() == b.maxZ();
    }

    private static boolean sameRangeXY(Box a, Box b) {
        return a.minX() == b.minX() && a.maxX() == b.maxX()
                && a.minY() == b.minY() && a.maxY() == b.maxY();
    }
}
