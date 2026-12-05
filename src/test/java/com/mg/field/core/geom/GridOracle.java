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
