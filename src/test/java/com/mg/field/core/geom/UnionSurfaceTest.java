package com.mg.field.core.geom;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UnionSurfaceTest {

    @Test
    void emptyUnionHasNoEdges() {
        assertTrue(UnionSurface.of(new BoxUnion()).edges().isEmpty());
    }

    @Test
    void unitBoxHasTwelveEdges() {
        UnionSurface surface = UnionSurface.of(BoxUnion.of(Box.unit(0, 0, 0)));

        assertEquals(12, surface.edges().size());
        // 每个轴 4 条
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
    void sharedEdgeIsDeduplicated() {
        // 两个立方体只共享一条棱（对角相接），组件不会合并
        BoxUnion union = BoxUnion.of(
                Box.of(0, 0, 0, 1, 1, 1),
                Box.of(1, 1, 0, 2, 2, 1));

        assertEquals(2, union.componentCount(), "对角相接不应被 merge 掉");
        // 12 + 12 − 1 条重合的 Z 向棱
        assertEquals(23, UnionSurface.of(union).edges().size());
    }

    @Test
    void disjointBoxesHaveTwentyFourEdges() {
        BoxUnion union = BoxUnion.of(
                Box.of(0, 0, 0, 1, 1, 1),
                Box.of(10, 0, 0, 11, 1, 1));

        assertEquals(24, UnionSurface.of(union).edges().size());
    }

    @Test
    void prismOfEachEdgeSurroundsTheBox() {
        Box box = Box.of(0, 0, 0, 2, 3, 4);
        double thickness = 0.25;

        for (UnionSurface.Edge edge : UnionSurface.of(BoxUnion.of(box)).edges()) {
            Box prism = edge.prism(thickness);
            // 棱柱必须落在「盒外扩半个厚度」的范围里
            assertTrue(box.expand(thickness).contains(prism),
                    "prism outside inflated box: " + edge + " -> " + prism);
        }
    }
}
