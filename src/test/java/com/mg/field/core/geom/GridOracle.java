package com.mg.field.core.geom;

import java.util.List;
import java.util.TreeSet;

/**
 * 测试专用：坐标压缩网格 oracle。
 *
 * <p>把所有盒的坐标轴收集成有序唯一数组，划分成小格；每个小格的覆盖情况是常量，
 * 因此用格心做判定就能得到与具体实现无关的<b>精确</b>体积与点集。</p>
 */
final class GridOracle {

    private GridOracle() {
    }

    static double volume(List<Box> boxes) {
        return measure(boxes, null);
    }

    /** 并集里扣掉 {@code cut} 之后的体积。 */
    static double volumeExcluding(List<Box> boxes, Box cut) {
        return measure(boxes, cut);
    }

    static boolean contains(List<Box> boxes, double x, double y, double z) {
        for (Box box : boxes) {
            if (box.contains(x, y, z)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 整数对齐盒并集的表面积：按单位格逐面统计。
     *
     * <p>只适用于所有坐标都是整数的盒；用来给 {@code UnionSurface.area()} 做独立对照。</p>
     */
    static double surfaceArea(List<Box> boxes) {
        List<Box> live = boxes.stream().filter(box -> !box.isEmpty()).toList();
        if (live.isEmpty()) {
            return 0;
        }
        int x0 = (int) Math.floor(live.stream().mapToDouble(Box::minX).min().orElseThrow());
        int x1 = (int) Math.ceil(live.stream().mapToDouble(Box::maxX).max().orElseThrow());
        int y0 = (int) Math.floor(live.stream().mapToDouble(Box::minY).min().orElseThrow());
        int y1 = (int) Math.ceil(live.stream().mapToDouble(Box::maxY).max().orElseThrow());
        int z0 = (int) Math.floor(live.stream().mapToDouble(Box::minZ).min().orElseThrow());
        int z1 = (int) Math.ceil(live.stream().mapToDouble(Box::maxZ).max().orElseThrow());

        double area = 0;
        for (int x = x0; x < x1; x++) {
            for (int y = y0; y < y1; y++) {
                for (int z = z0; z < z1; z++) {
                    if (!covered(live, x, y, z)) {
                        continue;
                    }
                    if (!covered(live, x + 1, y, z)) {
                        area++;
                    }
                    if (!covered(live, x - 1, y, z)) {
                        area++;
                    }
                    if (!covered(live, x, y + 1, z)) {
                        area++;
                    }
                    if (!covered(live, x, y - 1, z)) {
                        area++;
                    }
                    if (!covered(live, x, y, z + 1)) {
                        area++;
                    }
                    if (!covered(live, x, y, z - 1)) {
                        area++;
                    }
                }
            }
        }
        return area;
    }

    private static boolean covered(List<Box> boxes, int x, int y, int z) {
        return contains(boxes, x + 0.5, y + 0.5, z + 0.5);
    }

    private static double measure(List<Box> boxes, Box exclude) {
        List<Box> live = boxes.stream().filter(box -> !box.isEmpty()).toList();
        if (live.isEmpty()) {
            return 0;
        }
        // 切割盒的坐标也必须进入网格，否则会有格子跨过切割面，格心判定失真
        List<Box> forAxis = live;
        if (exclude != null && !exclude.isEmpty()) {
            forAxis = new java.util.ArrayList<>(live);
            forAxis.add(exclude);
        }
        double[] xs = axis(forAxis, 0);
        double[] ys = axis(forAxis, 1);
        double[] zs = axis(forAxis, 2);
        double sum = 0;
        for (int i = 0; i + 1 < xs.length; i++) {
            for (int j = 0; j + 1 < ys.length; j++) {
                for (int k = 0; k + 1 < zs.length; k++) {
                    double cx = (xs[i] + xs[i + 1]) * 0.5;
                    double cy = (ys[j] + ys[j + 1]) * 0.5;
                    double cz = (zs[k] + zs[k + 1]) * 0.5;
                    if (!contains(live, cx, cy, cz)) {
                        continue;
                    }
                    if (exclude != null && exclude.contains(cx, cy, cz)) {
                        continue;
                    }
                    sum += (xs[i + 1] - xs[i]) * (ys[j + 1] - ys[j]) * (zs[k + 1] - zs[k]);
                }
            }
        }
        return sum;
    }

    private static double[] axis(List<Box> boxes, int which) {
        TreeSet<Double> values = new TreeSet<>();
        for (Box box : boxes) {
            switch (which) {
                case 0 -> {
                    values.add(box.minX());
                    values.add(box.maxX());
                }
                case 1 -> {
                    values.add(box.minY());
                    values.add(box.maxY());
                }
                default -> {
                    values.add(box.minZ());
                    values.add(box.maxZ());
                }
            }
        }
        return values.stream().mapToDouble(Double::doubleValue).toArray();
    }
}
