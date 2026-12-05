package com.mg.field.core.geom;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 固定种子的随机属性测试：用 {@link GridOracle} 做与实现无关的精确对照。
 *
 * <p>没有引入 jqwik，是为了让「抽象层测试」在任何 JDK 上都能直接跑；
 * 真要上更强的属性生成器，把随机部分换成 jqwik 的 {@code @Property} 即可。</p>
 */
class BoxUnionRandomTest {

    @Test
    void volumeAndCoverageMatchGridOracle() {
        Random random = new Random(20261205L);
        for (int iter = 0; iter < 150; iter++) {
            List<Box> boxes = randomBoxes(random, 1 + random.nextInt(8));
            BoxUnion union = BoxUnion.of(boxes);
            List<Box> components = union.components();

            assertEquals(GridOracle.volume(boxes), union.volume(), 1e-9, "volume mismatch at iter " + iter);
            assertDisjoint(components);

            for (int sample = 0; sample < 80; sample++) {
                double x = -6 + random.nextDouble() * 24;
                double y = -6 + random.nextDouble() * 24;
                double z = -6 + random.nextDouble() * 24;
                boolean expected = GridOracle.contains(boxes, x, y, z);
                assertEquals(expected, union.contains(x, y, z), "raw coverage at iter " + iter);
                assertEquals(expected, GridOracle.contains(components, x, y, z),
                        "component coverage at iter " + iter);
            }
        }
    }

    @Test
    void orderDoesNotChangeVolume() {
        Random random = new Random(42L);
        for (int iter = 0; iter < 100; iter++) {
            List<Box> boxes = randomBoxes(random, 2 + random.nextInt(6));
            double expected = GridOracle.volume(boxes);
            List<Box> shuffled = new ArrayList<>(boxes);
            Collections.shuffle(shuffled, random);

            assertEquals(expected, BoxUnion.of(shuffled).volume(), 1e-9, "order changed volume at iter " + iter);
        }
    }

    @Test
    void subtractMatchesOracle() {
        Random random = new Random(7L);
        for (int iter = 0; iter < 100; iter++) {
            List<Box> boxes = randomBoxes(random, 1 + random.nextInt(6));
            Box cut = randomBox(random);
            BoxUnion union = BoxUnion.of(boxes);
            BoxUnion carved = union.subtract(cut);

            assertEquals(GridOracle.volumeExcluding(boxes, cut), carved.volume(), 1e-9,
                    "subtract mismatch at iter " + iter);
            assertEquals(GridOracle.volume(boxes), union.volume(), 1e-9,
                    "subtract 不应修改原并集，iter " + iter);
            assertTrue(union.contains(carved),
                    "subtract 的结果必须是原并集的子集，iter " + iter);
        }
    }

    @Test
    void unionAndIntersectionVolumesMatchOracle() {
        Random random = new Random(99L);
        for (int iter = 0; iter < 100; iter++) {
            List<Box> a = randomBoxes(random, 1 + random.nextInt(5));
            List<Box> b = randomBoxes(random, 1 + random.nextInt(5));
            List<Box> both = new ArrayList<>(a);
            both.addAll(b);

            assertEquals(GridOracle.volume(both),
                    BoxUnion.of(a).union(BoxUnion.of(b)).volume(), 1e-9, "union mismatch at iter " + iter);

            // vol(A∩B) = vol(A) + vol(B) - vol(A∪B)
            double expected = GridOracle.volume(a) + GridOracle.volume(b) - GridOracle.volume(both);
            assertEquals(expected,
                    BoxUnion.of(a).intersection(BoxUnion.of(b)).volume(), 1e-9, "intersection mismatch at iter " + iter);
        }
    }

    private static void assertDisjoint(List<Box> boxes) {
        for (int i = 0; i < boxes.size(); i++) {
            for (int j = i + 1; j < boxes.size(); j++) {
                assertFalse(boxes.get(i).overlaps(boxes.get(j)),
                        "components overlap: " + boxes.get(i) + " / " + boxes.get(j));
            }
        }
    }

    private static List<Box> randomBoxes(Random random, int count) {
        List<Box> boxes = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            boxes.add(randomBox(random));
        }
        return boxes;
    }

    private static Box randomBox(Random random) {
        double x = round(random.nextDouble() * 10 - 5);
        double y = round(random.nextDouble() * 10 - 5);
        double z = round(random.nextDouble() * 10 - 5);
        double sizeX = 0.2 + round(random.nextDouble() * 3);
        double sizeY = 0.2 + round(random.nextDouble() * 3);
        double sizeZ = 0.2 + round(random.nextDouble() * 3);
        return Box.of(x, y, z, x + sizeX, y + sizeY, z + sizeZ);
    }

    private static double round(double value) {
        return Math.round(value * 10) / 10.0;
    }
}
