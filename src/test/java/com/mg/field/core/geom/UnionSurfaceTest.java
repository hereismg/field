package com.mg.field.core.geom;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UnionSurfaceTest {

    @Test
    void emptyUnionHasNoSurface() {
        UnionSurface surface = UnionSurface.of(new BoxUnion());

        assertTrue(surface.faces().isEmpty());
        assertTrue(surface.edges().isEmpty());
        assertEquals(0.0, surface.area(), 0.0);
    }

    @Test
    void unitBoxHasSixFacesAndTwelveEdges() {
        UnionSurface surface = UnionSurface.of(BoxUnion.of(Box.unit(0, 0, 0)));

        assertEquals(6, surface.faces().size());
        assertEquals(12, surface.edges().size());
        assertEquals(6.0, surface.area(), 1e-9);
        for (UnionSurface.Axis axis : UnionSurface.Axis.values()) {
            long count = surface.edges().stream().filter(e -> e.axis() == axis).count();
            assertEquals(4, count, "axis " + axis);
        }
    }

    @Test
    void prismIsThinBoxAroundEdge() {
        UnionSurface.Edge edge = new UnionSurface.Edge(UnionSurface.Axis.X, 0, 0, 0, 2);

        Box prism = edge.prism(0.5);

        assertEquals(Box.of(-0.25, -0.25, -0.25, 2.25, 0.25, 0.25), prism);
        // 截面 0.5×0.5，轴向长度 2 + 两端各 0.25
        assertEquals(0.5 * 0.5 * 2.5, prism.volume(), 1e-9);
    }

    @Test
    void prismSupportsAllAxes() {
        assertEquals(Box.of(-0.1, -0.1, -0.1, 0.1, 2.1, 0.1),
                new UnionSurface.Edge(UnionSurface.Axis.Y, 0, 0, 0, 2).prism(0.2));
        assertEquals(Box.of(-0.1, -0.1, -0.1, 0.1, 0.1, 2.1),
                new UnionSurface.Edge(UnionSurface.Axis.Z, 0, 0, 0, 2).prism(0.2));
    }

    @Test
    void nonPositiveThicknessOrLengthGivesEmpty() {
        UnionSurface.Edge edge = new UnionSurface.Edge(UnionSurface.Axis.X, 0, 0, 0, 1);

        assertTrue(edge.prism(0).isEmpty());
        assertTrue(edge.prism(-1).isEmpty());
        assertTrue(new UnionSurface.Edge(UnionSurface.Axis.X, 0, 0, 0, 0).prism(0.1).isEmpty());
    }

    @Test
    void stackedCubesMergeIntoSingleBoxSurface() {
        // 两个单位立方体上下贴面，BoxUnion 会把它们合并成一个 1×1×2 的盒
        BoxUnion union = BoxUnion.of(
                Box.of(0, 0, 0, 1, 1, 1),
                Box.of(0, 1, 0, 1, 2, 1));

        assertEquals(1, union.componentCount());
        UnionSurface surface = UnionSurface.of(union);

        assertEquals(6, surface.faces().size());
        assertEquals(12, surface.edges().size());
        // 2 个 1×1 端面 + 4 个 1×2 侧面
        assertEquals(10.0, surface.area(), 1e-9);
    }

    @Test
    void lShapeHasNoCoplanarSeam() {
        // L 形：A 是底座，B 坐在 A 的左半边
        BoxUnion union = BoxUnion.of(
                Box.of(0, 0, 0, 2, 1, 1),
                Box.of(0, 1, 0, 1, 2, 1));
        assertEquals(2, union.componentCount());

        UnionSurface surface = UnionSurface.of(union);

        assertEquals(11, surface.faces().size());
        // 凹凸两半的侧面积：2×3(前后) + 4(上下左右)
        assertEquals(14.0, surface.area(), 1e-9);

        // x=0 平面上 A 的左面与 B 的左面共面相邻，y=1 处的接缝不应出现
        assertFalse(surface.edges().stream().anyMatch(e ->
                        e.axis() == UnionSurface.Axis.Z
                                && e.x() == 0 && e.y() == 1),
                "共面相邻的接缝不应被画出来");
    }

    @Test
    void diagonalTouchKeepsNoHiddenEdge() {
        // 两个立方体只共享一条棱
        BoxUnion union = BoxUnion.of(
                Box.of(0, 0, 0, 1, 1, 1),
                Box.of(1, 1, 0, 2, 2, 1));

        UnionSurface surface = UnionSurface.of(union);

        assertEquals(12, surface.faces().size(), "两个立方体各自 6 个面");
        assertEquals(12.0, surface.area(), 1e-9, "共享一条棱没有面积");
        assertEquals(18, surface.edges().size());
    }

    @Test
    void disjointBoxesKeepSeparateSurface() {
        BoxUnion union = BoxUnion.of(
                Box.of(0, 0, 0, 1, 1, 1),
                Box.of(10, 0, 0, 11, 1, 1));

        UnionSurface surface = UnionSurface.of(union);

        assertEquals(12, surface.faces().size());
        assertEquals(24, surface.edges().size());
    }

    @Test
    void randomIntegerUnionsMatchVoxelSurfaceArea() {
        java.util.Random random = new java.util.Random(20261205L);
        for (int iter = 0; iter < 120; iter++) {
            int count = 1 + random.nextInt(5);
            java.util.List<Box> boxes = new java.util.ArrayList<>();
            BoxUnion union = new BoxUnion();
            for (int i = 0; i < count; i++) {
                int x = random.nextInt(7) - 3;
                int y = random.nextInt(7) - 3;
                int z = random.nextInt(7) - 3;
                Box box = Box.of(x, y, z,
                        x + 1 + random.nextInt(3),
                        y + 1 + random.nextInt(3),
                        z + 1 + random.nextInt(3));
                boxes.add(box);
                union.add(box);
            }

            assertEquals(GridOracle.surfaceArea(boxes), UnionSurface.of(union).area(), 1e-9,
                    "surface area mismatch at iter " + iter);
        }
    }

    @Test
    void prismOfEachEdgeSurroundsTheBox() {
        Box box = Box.of(0, 0, 0, 2, 3, 4);
        double thickness = 0.25;

        for (UnionSurface.Edge edge : UnionSurface.of(BoxUnion.of(box)).edges()) {
            Box prism = edge.prism(thickness);
            assertTrue(box.expand(thickness).contains(prism),
                    "prism outside inflated box: " + edge + " -> " + prism);
        }
    }
}
