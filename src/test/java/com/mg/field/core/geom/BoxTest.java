package com.mg.field.core.geom;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BoxTest {

    @Test
    void sortsCornersOnConstruction() {
        assertEquals(Box.of(0, 0, 0, 1, 2, 3), Box.of(1, 2, 3, 0, 0, 0));
        assertEquals(0.0, Box.of(1, 0, 0, 0, 0, 0).minX(), 0.0);
        assertEquals(1.0, Box.of(1, 0, 0, 0, 0, 0).maxX(), 0.0);
    }

    @Test
    void rejectsNonFiniteCoordinates() {
        assertThrows(IllegalArgumentException.class, () -> Box.of(Double.NaN, 0, 0, 1, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> Box.of(0, 0, 0, Double.POSITIVE_INFINITY, 1, 1));
    }

    @Test
    void unitBoxHasVolumeOneAndHalfOpenBounds() {
        Box box = Box.unit(3, -2, 7);
        assertEquals(1.0, box.volume(), 0.0);
        assertTrue(box.contains(3, -2, 7));
        assertTrue(box.contains(3.999, -1.001, 7.999));
        assertFalse(box.contains(4, -2, 7));
        assertFalse(box.contains(2.999, -2, 7));
    }

    @Test
    void emptyBoxContainsNothing() {
        assertTrue(Box.EMPTY.isEmpty());
        assertEquals(0.0, Box.EMPTY.volume(), 0.0);
        assertFalse(Box.EMPTY.contains(0, 0, 0));
        assertTrue(Box.EMPTY.contains(Box.EMPTY));
        assertTrue(Box.unit(0, 0, 0).contains(Box.EMPTY));
    }

    @Test
    void zeroThicknessBoxIsEmpty() {
        assertTrue(Box.of(0, 0, 0, 0, 2, 2).isEmpty());
        assertFalse(Box.of(0, 0, 0, 0, 2, 2).contains(0, 1, 1));
    }

    @Test
    void touchingBoxesDoNotOverlap() {
        Box left = Box.of(0, 0, 0, 1, 1, 1);
        Box right = Box.of(1, 0, 0, 2, 1, 1);
        assertFalse(left.overlaps(right));
        assertTrue(left.intersection(right).isEmpty());
        assertTrue(left.overlaps(Box.of(0.5, 0, 0, 2, 1, 1)));
    }

    @Test
    void unionIsHullAndIntersectionIsOverlap() {
        Box left = Box.of(0, 0, 0, 1, 1, 1);
        Box right = Box.of(1, 0, 0, 2, 1, 1);
        assertEquals(Box.of(0, 0, 0, 2, 1, 1), left.union(right));
        assertEquals(Box.of(0.5, 0, 0, 1, 1, 1),
                Box.of(0, 0, 0, 1, 1, 1).intersection(Box.of(0.5, 0, 0, 1.5, 1, 1)));
    }

    @Test
    void expandMoveAndExpandTowards() {
        Box box = Box.of(0, 0, 0, 2, 2, 2);
        assertEquals(Box.of(-1, -1, -1, 3, 3, 3), box.expand(1));
        assertEquals(Box.of(0, 0, 0, 4, 2, 2), box.expandTowards(2, 0, 0));
        assertEquals(Box.of(-2, 0, 0, 2, 2, 2), box.expandTowards(-2, 0, 0));
        assertEquals(Box.of(1, 2, 3, 3, 4, 5), box.move(1, 2, 3));
        assertTrue(box.expand(-1).isEmpty());
    }

    @Test
    void copyWithCollapsesToEmpty() {
        Box box = Box.of(0, 0, 0, 2, 2, 2);
        assertEquals(Box.of(1, 0, 0, 2, 2, 2), box.withMinX(1));
        assertTrue(box.withMinX(2).isEmpty());
        assertTrue(box.withMaxX(0).isEmpty());
    }

    @Test
    void centeredBoxHasGivenSize() {
        assertEquals(Box.of(-4, -4, -4, 5, 5, 5), Box.centered(0.5, 0.5, 0.5, 9));
        assertEquals(Box.of(0, 0, 0, 2, 2, 2), Box.centered(1, 1, 1, 2));
        assertTrue(Box.centered(0, 0, 0, 0).isEmpty());
        assertTrue(Box.centered(0, 0, 0, -1).isEmpty());
    }

    @Test
    void lerpInterpolatesCornersAndClamps() {
        Box from = Box.of(0, 0, 0, 2, 2, 2);
        Box to = Box.of(4, 4, 4, 6, 6, 6);

        assertEquals(Box.of(2, 2, 2, 4, 4, 4), Box.lerp(from, to, 0.5));
        assertEquals(from, Box.lerp(from, to, -1));
        assertEquals(to, Box.lerp(from, to, 2));
    }

    @Test
    void subtractOfInnerBoxGivesSixDisjointPieces() {
        Box outer = Box.of(0, 0, 0, 4, 4, 4);
        Box inner = Box.of(1, 1, 1, 3, 3, 3);
        List<Box> pieces = outer.subtract(inner);

        assertEquals(6, pieces.size());
        for (int i = 0; i < pieces.size(); i++) {
            for (int j = i + 1; j < pieces.size(); j++) {
                assertFalse(pieces.get(i).overlaps(pieces.get(j)));
            }
        }
        double sum = pieces.stream().mapToDouble(Box::volume).sum();
        assertEquals(outer.volume() - inner.volume(), sum, 1e-9);
    }

    @Test
    void subtractEdgeCases() {
        Box outer = Box.of(0, 0, 0, 2, 2, 2);
        assertEquals(List.of(outer), outer.subtract(Box.of(5, 5, 5, 6, 6, 6)));
        assertTrue(outer.subtract(outer).isEmpty());
        assertEquals(2, outer.subtract(Box.of(0.5, -1, -1, 1.5, 3, 3)).size());
        assertTrue(outer.subtract(Box.EMPTY).contains(outer));
    }
}
