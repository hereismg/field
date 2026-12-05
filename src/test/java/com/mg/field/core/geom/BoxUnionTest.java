package com.mg.field.core.geom;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BoxUnionTest {

    @Test
    void emptyUnion() {
        BoxUnion union = new BoxUnion();
        assertTrue(union.isEmpty());
        assertEquals(0.0, union.volume(), 0.0);
        assertEquals(Box.EMPTY, union.hull());
        assertFalse(union.contains(0, 0, 0));
        assertFalse(union.intersects(Box.unit(0, 0, 0)));
        assertTrue(union.contains(Box.EMPTY));
    }

    @Test
    void nestedBoxIsAbsorbed() {
        Box big = Box.of(0, 0, 0, 4, 4, 4);
        Box small = Box.of(1, 1, 1, 2, 2, 2);
        BoxUnion union = BoxUnion.of(big, small);

        assertEquals(1, union.size(), "被包含的盒不应留在 raw 里");
        assertEquals(1, union.componentCount());
        assertEquals(64.0, union.volume(), 1e-9);
    }

    @Test
    void adjacentBoxesMergeIntoSingleComponent() {
        BoxUnion union = BoxUnion.of(
                Box.of(0, 0, 0, 1, 1, 1),
                Box.of(1, 0, 0, 2, 1, 1));

        assertEquals(1, union.componentCount());
        assertEquals(2.0, union.volume(), 1e-9);
    }

    @Test
    void overlappingBoxesCountVolumeOnce() {
        BoxUnion union = BoxUnion.of(
                Box.of(0, 0, 0, 1, 1, 1),
                Box.of(0.5, 0, 0, 1.5, 1, 1));

        assertEquals(1.5, union.volume(), 1e-9);
    }

    @Test
    void addingSameBoxTwiceIsIdempotent() {
        Box box = Box.of(0, 0, 0, 1, 1, 1);
        BoxUnion union = new BoxUnion().add(box).add(box);

        assertEquals(1, union.size());
        assertEquals(1.0, union.volume(), 1e-9);
    }

    @Test
    void containsBoxAcrossSeam() {
        BoxUnion union = BoxUnion.of(
                Box.of(0, 0, 0, 1, 1, 1),
                Box.of(1, 0, 0, 2, 1, 1));

        assertTrue(union.contains(Box.of(0.2, 0.2, 0.2, 1.8, 0.8, 0.8)),
                "跨接缝的盒应由多个组件拼起来覆盖");
        assertFalse(union.contains(Box.of(-0.5, 0.2, 0.2, 1.8, 0.8, 0.8)));
    }

    @Test
    void subtractRemovesVolume() {
        BoxUnion union = BoxUnion.of(Box.of(0, 0, 0, 2, 2, 2));
        BoxUnion carved = union.subtract(Box.unit(0, 0, 0));

        assertEquals(7.0, carved.volume(), 1e-9);
        assertEquals(8.0, union.volume(), 1e-9, "subtract 不应修改原对象");
        assertFalse(carved.contains(0.5, 0.5, 0.5));
        assertTrue(carved.contains(1.5, 1.5, 1.5));
    }

    @Test
    void unionAndIntersectionOfTwoUnions() {
        BoxUnion left = BoxUnion.of(Box.of(0, 0, 0, 2, 1, 1));
        BoxUnion right = BoxUnion.of(Box.of(1, 0, 0, 3, 1, 1));

        assertEquals(3.0, left.union(right).volume(), 1e-9);
        assertEquals(1.0, left.intersection(right).volume(), 1e-9);

        BoxUnion apart = BoxUnion.of(Box.of(10, 0, 0, 11, 1, 1));
        assertTrue(left.intersection(apart).isEmpty());
        assertEquals(2, left.union(apart).components().size());
    }

    @Test
    void intersectsTests() {
        BoxUnion union = BoxUnion.of(Box.of(0, 0, 0, 1, 1, 1));

        assertTrue(union.intersects(Box.of(0.5, 0.5, 0.5, 2, 2, 2)));
        assertFalse(union.intersects(Box.of(1, 0, 0, 2, 1, 1)), "贴面不算相交");
        assertTrue(union.intersects(BoxUnion.of(Box.of(0.5, 0.5, 0.5, 1.5, 1.5, 1.5))));
        assertFalse(union.intersects(BoxUnion.of(Box.of(1, 0, 0, 2, 1, 1))));
    }

    @Test
    void containsCoverageByUnion() {
        BoxUnion union = BoxUnion.of(
                Box.of(0, 0, 0, 1, 1, 1),
                Box.of(1, 0, 0, 2, 1, 1));
        BoxUnion inside = BoxUnion.of(Box.of(0.25, 0.25, 0.25, 1.75, 0.75, 0.75));

        assertTrue(union.contains(inside));
        assertFalse(inside.contains(union));
        assertTrue(union.contains(new BoxUnion()));
    }

    @Test
    void addingAfterComponentsInvalidatesCache() {
        BoxUnion union = BoxUnion.of(Box.unit(0, 0, 0));
        assertEquals(1, union.componentCount());

        union.add(Box.unit(1, 0, 0));

        assertEquals(2.0, union.volume(), 1e-9);
        assertEquals(1, union.componentCount(), "相邻的两个单位盒应再次合并");
    }

    @Test
    void diagonalTouchDoesNotMerge() {
        BoxUnion union = BoxUnion.of(
                Box.of(0, 0, 0, 1, 1, 1),
                Box.of(1, 1, 0, 2, 2, 1));

        assertEquals(2, union.componentCount());
        assertEquals(2.0, union.volume(), 1e-9);
    }

    @Test
    void unionContainsItsOwnSubset() {
        BoxUnion union = BoxUnion.of(
                Box.of(0, 0, 0, 2, 2, 2),
                Box.of(2, 0, 0, 4, 1, 2));

        assertTrue(union.contains(union));
        assertTrue(union.contains(union.subtract(Box.of(0.5, 0.5, 0.5, 1, 1, 1))));
        assertFalse(union.contains(Box.of(-1, 0, 0, 5, 1, 1)));
    }

    @Test
    void clearResetsEverything() {
        BoxUnion union = BoxUnion.of(Box.unit(0, 0, 0));
        union.clear();

        assertTrue(union.isEmpty());
        assertEquals(0.0, union.volume(), 0.0);
        assertTrue(union.copy().isEmpty());
    }
}
