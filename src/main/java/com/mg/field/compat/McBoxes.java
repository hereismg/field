package com.mg.field.compat;

import com.mg.field.core.geom.Box;
import com.mg.field.core.geom.BoxUnion;
import net.minecraft.world.phys.AABB;

/**
 * 纯算法层与 Minecraft 之间的唯一桥梁。
 *
 * <p>只有这个类 import Minecraft；{@code core.geom} 保持零依赖，
 * 因此它的测试不需要 MC 的类加载。</p>
 */
public final class McBoxes {

    private McBoxes() {
    }

    /** MC 的 AABB 转成 core 的 {@link Box}（会顺便规范化坐标）。 */
    public static Box box(AABB aabb) {
        return Box.of(aabb.minX, aabb.minY, aabb.minZ, aabb.maxX, aabb.maxY, aabb.maxZ);
    }

    /** core 的 {@link Box} 转回 MC 的 AABB。 */
    public static AABB aabb(Box box) {
        return new AABB(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ());
    }

    /** 一组 AABB 融合成一个并集。 */
    public static BoxUnion unionOf(Iterable<AABB> boxes) {
        BoxUnion union = new BoxUnion();
        for (AABB aabb : boxes) {
            union.add(box(aabb));
        }
        return union;
    }
}
