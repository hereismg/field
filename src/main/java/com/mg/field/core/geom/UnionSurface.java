package com.mg.field.core.geom;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;

/**
 * 并集的表面数据：暴露面 + 外轮廓边。
 *
 * <p>算法分两步：</p>
 * <ol>
 *   <li><b>暴露面</b>：对每个组件的 6 个方向，把该面减去所有「贴在这一面外侧」的
 *       组件的覆盖面（2D 矩形减法），剩下的矩形就是真正露在外面的面；</li>
 *   <li><b>外轮廓边</b>：把同一平面上的暴露面取并集，只保留并集的边界。这样
 *       同一平面上被切成多块的面之间不会画出多余的接缝线，垂直面相交处的棱
 *       也只会出现一次。</li>
 * </ol>
 *
 * <p>纯 Java，不依赖 Minecraft，可直接单测。</p>
 */
public final class UnionSurface {

    /** 轴。不直接用 Minecraft 的 {@code Direction.Axis}，保持 core 纯净。 */
    public enum Axis {
        X,
        Y,
        Z
    }

    /**
     * 一条轴对齐的棱：起点 + 轴向 + 长度。
     *
     * <p>渲染时用 {@link #prism(double)} 把它变成一根有厚度的长方体，
     * 对应 Ponder 的 {@code bufferCuboidLine}——不是 GL 线段。</p>
     */
    public record Edge(Axis axis, double x, double y, double z, double length) {

        /**
         * 以这条棱为轴，生成截面 {@code thickness × thickness} 的长方体。
         *
         * <p>两端各多伸出半个厚度，让相邻两条棱在拐角处实心相接。</p>
         *
         * @return 棱柱；厚度或长度非正时返回 {@link Box#EMPTY}
         */
        public Box prism(double thickness) {
            if (!(thickness > 0) || !(length > 0)) {
                return Box.EMPTY;
            }
            double half = thickness * 0.5;
            return switch (axis) {
                case X -> Box.of(x - half, y - half, z - half,
                        x + length + half, y + half, z + half);
                case Y -> Box.of(x - half, y - half, z - half,
                        x + half, y + length + half, z + half);
                case Z -> Box.of(x - half, y - half, z - half,
                        x + half, y + half, z + length + half);
            };
        }
    }

    /**
     * 一个暴露面：法线轴、朝向、所在平面坐标，以及另外两轴上的矩形范围。
     *
     * <p>{@code u/v} 是切线轴，顺序固定：</p>
     * <ul>
     *   <li>法线 X → u=Y，v=Z</li>
     *   <li>法线 Y → u=X，v=Z</li>
     *   <li>法线 Z → u=X，v=Y</li>
     * </ul>
     */
    public record Face(Axis normal, boolean positive, double plane,
                       double u0, double v0, double u1, double v1) {

        public double area() {
            return (u1 - u0) * (v1 - v0);
        }
    }

    private record PlaneKey(Axis axis, double plane) {
    }

    private record LineKey(Axis axis, double c1, double c2) {
    }

    private final List<Face> faces;
    private final List<Edge> edges;

    private UnionSurface(List<Face> faces, List<Edge> edges) {
        this.faces = List.copyOf(faces);
        this.edges = List.copyOf(edges);
    }

    public static UnionSurface of(BoxUnion union) {
        Objects.requireNonNull(union, "union");
        List<Box> components = union.components();
        List<Face> faces = computeFaces(components);
        List<Edge> edges = mergeCollinear(computeBoundaryEdges(faces));
        return new UnionSurface(faces, edges);
    }

    /** 暴露面（同一平面上可能被切成多块）。 */
    public List<Face> faces() {
        return faces;
    }

    /** 外轮廓边，已经按共线合并。 */
    public List<Edge> edges() {
        return edges;
    }

    /** 暴露面总面积；理论上等于并集的表面积。 */
    public double area() {
        double sum = 0;
        for (Face face : faces) {
            sum += face.area();
        }
        return sum;
    }

    // ------------------------------------------------------------------ 暴露面

    private static List<Face> computeFaces(List<Box> components) {
        List<Face> faces = new ArrayList<>();
        for (Box box : components) {
            if (box.isEmpty()) {
                continue;
            }
            for (Axis axis : Axis.values()) {
                addFaces(box, components, axis, true, faces);
                addFaces(box, components, axis, false, faces);
            }
        }
        return faces;
    }

    private static void addFaces(Box box, List<Box> components, Axis axis, boolean positive, List<Face> out) {
        double plane = positive ? max(box, axis) : min(box, axis);
        Axis uAxis = uAxis(axis);
        Axis vAxis = vAxis(axis);
        double u0 = min(box, uAxis);
        double u1 = max(box, uAxis);
        double v0 = min(box, vAxis);
        double v1 = max(box, vAxis);

        List<double[]> rects = new ArrayList<>(1);
        rects.add(new double[]{u0, v0, u1, v1});

        for (Box other : components) {
            if (other == box || other.isEmpty()) {
                continue;
            }
            // 只有贴在“这一面外侧”的组件才会遮住它
            boolean touching = positive
                    ? min(other, axis) == plane
                    : max(other, axis) == plane;
            if (!touching) {
                continue;
            }
            double ou0 = min(other, uAxis);
            double ou1 = max(other, uAxis);
            double ov0 = min(other, vAxis);
            double ov1 = max(other, vAxis);

            List<double[]> next = new ArrayList<>();
            for (double[] rect : rects) {
                next.addAll(subtractRect(rect, ou0, ov0, ou1, ov1));
            }
            rects = next;
            if (rects.isEmpty()) {
                break;
            }
        }

        for (double[] rect : rects) {
            out.add(new Face(axis, positive, plane, rect[0], rect[1], rect[2], rect[3]));
        }
    }

    /** 2D 矩形减法：{@code rect \ cut}，最多 4 块。 */
    private static List<double[]> subtractRect(double[] rect, double cutU0, double cutV0, double cutU1, double cutV1) {
        double u0 = rect[0];
        double v0 = rect[1];
        double u1 = rect[2];
        double v1 = rect[3];
        if (u1 <= cutU0 || cutU1 <= u0 || v1 <= cutV0 || cutV1 <= v0) {
            return List.of(rect);
        }
        double cu0 = Math.max(u0, cutU0);
        double cu1 = Math.min(u1, cutU1);
        double cv0 = Math.max(v0, cutV0);
        double cv1 = Math.min(v1, cutV1);

        List<double[]> out = new ArrayList<>(4);
        if (u0 < cu0) {
            out.add(new double[]{u0, v0, cu0, v1});
        }
        if (cu1 < u1) {
            out.add(new double[]{cu1, v0, u1, v1});
        }
        if (v0 < cv0) {
            out.add(new double[]{cu0, v0, cu1, cv0});
        }
        if (cv1 < v1) {
            out.add(new double[]{cu0, cv1, cu1, v1});
        }
        return out;
    }

    // ------------------------------------------------------------------ 轮廓边

    private static List<Edge> computeBoundaryEdges(List<Face> faces) {
        Map<PlaneKey, List<Face>> planes = new LinkedHashMap<>();
        for (Face face : faces) {
            planes.computeIfAbsent(new PlaneKey(face.normal(), face.plane()), key -> new ArrayList<>()).add(face);
        }

        List<Edge> raw = new ArrayList<>();
        for (Map.Entry<PlaneKey, List<Face>> entry : planes.entrySet()) {
            addPlaneBoundary(entry.getKey().axis(), entry.getKey().plane(), entry.getValue(), raw);
        }
        return raw;
    }

    /**
     * 取一个平面上所有暴露面并集的边界。
     *
     * <p>沿 v 轴切成若干条带，每个条带里暴露面覆盖的 u 区间是常量；
     * 条带之间覆盖发生变化的地方就是水平边，条带内部的区间端点就是竖直边。</p>
     */
    private static void addPlaneBoundary(Axis normal, double plane, List<Face> faceRects, List<Edge> out) {
        TreeSet<Double> vSet = new TreeSet<>();
        for (Face face : faceRects) {
            vSet.add(face.v0());
            vSet.add(face.v1());
        }
        double[] vs = vSet.stream().mapToDouble(Double::doubleValue).toArray();
        if (vs.length < 2) {
            return;
        }

        List<List<double[]>> slabs = new ArrayList<>(vs.length - 1);
        for (int i = 0; i + 1 < vs.length; i++) {
            double lo = vs[i];
            double hi = vs[i + 1];
            List<double[]> intervals = new ArrayList<>();
            for (Face face : faceRects) {
                if (face.v0() <= lo && face.v1() >= hi) {
                    intervals.add(new double[]{face.u0(), face.u1()});
                }
            }
            slabs.add(mergeIntervals(intervals));
        }

        // 水平边：条带下方和上方的覆盖区间做对称差
        for (int i = 0; i < vs.length; i++) {
            List<double[]> below = i == 0 ? List.<double[]>of() : slabs.get(i - 1);
            List<double[]> above = i == slabs.size() ? List.<double[]>of() : slabs.get(i);
            for (double[] seg : symmetricDifference(below, above)) {
                addEdgeAlongU(normal, plane, vs[i], seg[0], seg[1], out);
            }
        }

        // 竖直边：每个条带内覆盖区间的端点
        for (int i = 0; i < slabs.size(); i++) {
            double lo = vs[i];
            double hi = vs[i + 1];
            for (double[] seg : slabs.get(i)) {
                addEdgeAlongV(normal, plane, seg[0], lo, hi, out);
                addEdgeAlongV(normal, plane, seg[1], lo, hi, out);
            }
        }
    }

    private static void addEdgeAlongU(Axis normal, double plane, double v, double u0, double u1, List<Edge> out) {
        if (u1 - u0 <= 0) {
            return;
        }
        double length = u1 - u0;
        switch (normal) {
            case X -> out.add(new Edge(Axis.Y, plane, u0, v, length));
            case Y -> out.add(new Edge(Axis.X, u0, plane, v, length));
            case Z -> out.add(new Edge(Axis.X, u0, v, plane, length));
        }
    }

    private static void addEdgeAlongV(Axis normal, double plane, double u, double v0, double v1, List<Edge> out) {
        if (v1 - v0 <= 0) {
            return;
        }
        double length = v1 - v0;
        switch (normal) {
            case X -> out.add(new Edge(Axis.Z, plane, u, v0, length));
            case Y -> out.add(new Edge(Axis.Z, u, plane, v0, length));
            case Z -> out.add(new Edge(Axis.Y, u, v0, plane, length));
        }
    }

    /** 把共线且相接/重叠的边合并成一条，同时去掉重复。 */
    private static List<Edge> mergeCollinear(Collection<Edge> raw) {
        Map<LineKey, List<double[]>> lines = new LinkedHashMap<>();
        for (Edge edge : raw) {
            LineKey key;
            double start;
            switch (edge.axis()) {
                case X -> {
                    key = new LineKey(Axis.X, edge.y(), edge.z());
                    start = edge.x();
                }
                case Y -> {
                    key = new LineKey(Axis.Y, edge.x(), edge.z());
                    start = edge.y();
                }
                default -> {
                    key = new LineKey(Axis.Z, edge.x(), edge.y());
                    start = edge.z();
                }
            }
            lines.computeIfAbsent(key, k -> new ArrayList<>()).add(new double[]{start, start + edge.length()});
        }

        List<Edge> out = new ArrayList<>();
        for (Map.Entry<LineKey, List<double[]>> entry : lines.entrySet()) {
            LineKey key = entry.getKey();
            for (double[] interval : mergeIntervals(entry.getValue())) {
                double length = interval[1] - interval[0];
                if (length <= 0) {
                    continue;
                }
                out.add(switch (key.axis()) {
                    case X -> new Edge(Axis.X, interval[0], key.c1(), key.c2(), length);
                    case Y -> new Edge(Axis.Y, key.c1(), interval[0], key.c2(), length);
                    case Z -> new Edge(Axis.Z, key.c1(), key.c2(), interval[0], length);
                });
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ 区间工具

    private static List<double[]> mergeIntervals(List<double[]> input) {
        List<double[]> sorted = new ArrayList<>(input);
        sorted.sort(Comparator.comparingDouble(interval -> interval[0]));
        List<double[]> out = new ArrayList<>();
        for (double[] interval : sorted) {
            if (interval[1] - interval[0] <= 0) {
                continue;
            }
            if (out.isEmpty() || interval[0] > out.get(out.size() - 1)[1]) {
                out.add(new double[]{interval[0], interval[1]});
            } else {
                double[] last = out.get(out.size() - 1);
                last[1] = Math.max(last[1], interval[1]);
            }
        }
        return out;
    }

    private static List<double[]> subtractIntervals(List<double[]> from, List<double[]> cut) {
        List<double[]> current = new ArrayList<>(from);
        for (double[] cutInterval : cut) {
            List<double[]> next = new ArrayList<>();
            for (double[] interval : current) {
                double lo = Math.max(interval[0], cutInterval[0]);
                double hi = Math.min(interval[1], cutInterval[1]);
                if (hi <= lo) {
                    next.add(interval);
                    continue;
                }
                if (interval[0] < lo) {
                    next.add(new double[]{interval[0], lo});
                }
                if (hi < interval[1]) {
                    next.add(new double[]{hi, interval[1]});
                }
            }
            current = next;
            if (current.isEmpty()) {
                return current;
            }
        }
        return current;
    }

    private static List<double[]> symmetricDifference(List<double[]> a, List<double[]> b) {
        List<double[]> out = new ArrayList<>();
        out.addAll(subtractIntervals(a, b));
        out.addAll(subtractIntervals(b, a));
        return mergeIntervals(out);
    }

    // ------------------------------------------------------------------ 轴工具

    private static double min(Box box, Axis axis) {
        return switch (axis) {
            case X -> box.minX();
            case Y -> box.minY();
            case Z -> box.minZ();
        };
    }

    private static double max(Box box, Axis axis) {
        return switch (axis) {
            case X -> box.maxX();
            case Y -> box.maxY();
            case Z -> box.maxZ();
        };
    }

    private static Axis uAxis(Axis normal) {
        return switch (normal) {
            case X -> Axis.Y;
            case Y -> Axis.X;
            case Z -> Axis.X;
        };
    }

    private static Axis vAxis(Axis normal) {
        return switch (normal) {
            case X -> Axis.Z;
            case Y -> Axis.Z;
            case Z -> Axis.Y;
        };
    }
}
