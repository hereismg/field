package com.mg.field.core.geom;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 并集表面的几何数据。
 *
 * <p>M1 只提取棱：每个组件取 12 条边，完全相同的边去重。贴面相邻的两个组件在
 * 交界处仍会留下接缝——真正的“暴露面 + 外轮廓边”留到 M2，但这里已经把
 * 棱 → 细长方体（{@link Edge#prism(double)}）的链路定下来。</p>
 *
 * <p>纯 Java，不依赖 Minecraft，可以直接单测。</p>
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
         * <p>两端各多伸出半个厚度，让相邻两条棱在拐角处实心相接，而不是只在一个
         * 点上碰到。Ponder 的 {@code bufferCuboidLine} 不做这一步，靠视觉掩盖；
         * 我们补上更稳。</p>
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

    private final List<Edge> edges;

    private UnionSurface(List<Edge> edges) {
        this.edges = List.copyOf(edges);
    }

    public static UnionSurface of(BoxUnion union) {
        Objects.requireNonNull(union, "union");
        Set<Edge> unique = new LinkedHashSet<>();
        for (Box box : union.components()) {
            addBoxEdges(box, unique);
        }
        return new UnionSurface(new ArrayList<>(unique));
    }

    public List<Edge> edges() {
        return edges;
    }

    private static void addBoxEdges(Box box, Set<Edge> out) {
        if (box.isEmpty()) {
            return;
        }
        double minX = box.minX();
        double maxX = box.maxX();
        double minY = box.minY();
        double maxY = box.maxY();
        double minZ = box.minZ();
        double maxZ = box.maxZ();

        // 沿 X 的 4 条：固定 y、z 的两个取值
        out.add(new Edge(Axis.X, minX, minY, minZ, maxX - minX));
        out.add(new Edge(Axis.X, minX, minY, maxZ, maxX - minX));
        out.add(new Edge(Axis.X, minX, maxY, minZ, maxX - minX));
        out.add(new Edge(Axis.X, minX, maxY, maxZ, maxX - minX));

        // 沿 Y 的 4 条
        out.add(new Edge(Axis.Y, minX, minY, minZ, maxY - minY));
        out.add(new Edge(Axis.Y, minX, minY, maxZ, maxY - minY));
        out.add(new Edge(Axis.Y, maxX, minY, minZ, maxY - minY));
        out.add(new Edge(Axis.Y, maxX, minY, maxZ, maxY - minY));

        // 沿 Z 的 4 条
        out.add(new Edge(Axis.Z, minX, minY, minZ, maxZ - minZ));
        out.add(new Edge(Axis.Z, minX, maxY, minZ, maxZ - minZ));
        out.add(new Edge(Axis.Z, maxX, minY, minZ, maxZ - minZ));
        out.add(new Edge(Axis.Z, maxX, maxY, minZ, maxZ - minZ));
    }
}
