package com.mg.field.client.visual;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

import com.mg.field.core.geom.Box;
import com.mg.field.core.geom.BoxUnion;
import com.mg.field.core.geom.UnionSurface;
import com.mg.field.visual.UnionVisualProvider;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * 客户端侧的区域聚合：所有 {@code union_frame}（以及任何实现
 * {@link UnionVisualProvider} 的方块）贡献的 Box 在这里合成一个 {@link BoxUnion}，
 * 再缓存成 {@link UnionSurface} 供渲染器使用。
 */
public final class ClientUnionVisuals {

    /** 一个方块贡献的区域 + 样式。 */
    public record Region(Box box, int color, double edgeThickness) {
    }

    private record Cache(UnionSurface surface, int color, double edgeThickness) {
    }

    private static final Map<Level, Map<BlockPos, Region>> REGIONS = new WeakHashMap<>();
    private static final Map<Level, Cache> CACHES = new WeakHashMap<>();

    private ClientUnionVisuals() {
    }

    public static void register(Level level, BlockPos pos, Box box, int color, double edgeThickness) {
        Map<BlockPos, Region> regions = REGIONS.computeIfAbsent(level, key -> new HashMap<>());
        regions.put(pos.immutable(), new Region(box, color, edgeThickness));
        CACHES.remove(level);
    }

    public static void unregister(Level level, BlockPos pos) {
        Map<BlockPos, Region> regions = REGIONS.get(level);
        if (regions != null && regions.remove(pos) != null) {
            CACHES.remove(level);
        }
    }

    public static int regionCount(Level level) {
        Map<BlockPos, Region> regions = REGIONS.get(level);
        return regions == null ? 0 : regions.size();
    }

    /** 所有区域的包围盒；没有区域时返回 null。 */
    public static Box bounds(Level level) {
        Map<BlockPos, Region> regions = REGIONS.get(level);
        if (regions == null || regions.isEmpty()) {
            return null;
        }
        Box bounds = null;
        for (Region region : regions.values()) {
            bounds = bounds == null ? region.box() : bounds.union(region.box());
        }
        return bounds;
    }

    public static UnionSurface surface(Level level) {
        return cache(level).surface();
    }

    public static int color(Level level) {
        return cache(level).color();
    }

    public static double edgeThickness(Level level) {
        return cache(level).edgeThickness();
    }

    private static Cache cache(Level level) {
        Cache cache = CACHES.get(level);
        if (cache != null) {
            return cache;
        }

        BoxUnion union = new BoxUnion();
        int color = UnionVisualProvider.DEFAULT_COLOR;
        double edgeThickness = UnionVisualProvider.DEFAULT_EDGE_THICKNESS;

        Map<BlockPos, Region> regions = REGIONS.get(level);
        if (regions != null) {
            boolean first = true;
            for (Region region : regions.values()) {
                union.add(region.box());
                if (first) {
                    color = region.color();
                    edgeThickness = region.edgeThickness();
                    first = false;
                }
            }
        }

        cache = new Cache(UnionSurface.of(union), color, edgeThickness);
        CACHES.put(level, cache);
        return cache;
    }
}
