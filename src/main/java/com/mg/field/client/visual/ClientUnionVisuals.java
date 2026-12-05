package com.mg.field.client.visual;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

import com.mg.field.FieldMod;
import com.mg.field.core.geom.Box;
import com.mg.field.core.geom.BoxUnion;
import com.mg.field.core.geom.UnionSurface;
import com.mg.field.visual.UnionVisualProvider;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 客户端侧的区域聚合：所有 {@code union_frame}（以及任何实现
 * {@link UnionVisualProvider} 的方块）贡献的 Box 在这里合成一个 {@link BoxUnion}，
 * 再缓存成 {@link UnionSurface} 供渲染器使用。
 *
 * <p>每个 BE 的 renderer 每帧都会被调用一次，但整个并集只需要画一次：
 * {@link #claimSubmission()} 用帧 token 保证第一个可见的 BE 负责提交。</p>
 */
@Mod.EventBusSubscriber(modid = FieldMod.MODID, value = Dist.CLIENT)
public final class ClientUnionVisuals {

    /** 一个方块贡献的区域 + 样式。 */
    public record Region(Box box, int color, double edgeThickness) {
    }

    private record Cache(UnionSurface surface, int color, double edgeThickness) {
    }

    private static final Map<Level, Map<BlockPos, Region>> REGIONS = new WeakHashMap<>();
    private static final Map<Level, Cache> CACHES = new WeakHashMap<>();

    private static long frameToken;
    private static long lastSubmittedFrame = Long.MIN_VALUE;

    private ClientUnionVisuals() {
    }

    public static void register(Level level, BlockPos pos, Box box, int color, double edgeThickness) {
        Map<BlockPos, Region> regions = REGIONS.computeIfAbsent(level, key -> new HashMap<>());
        regions.put(pos.immutable(), new Region(box, color, edgeThickness));
        CACHES.remove(level);
        FieldMod.LOGGER.info("[field][union] region+ {} ({} total)", pos, regions.size());
    }

    public static void unregister(Level level, BlockPos pos) {
        Map<BlockPos, Region> regions = REGIONS.get(level);
        if (regions != null && regions.remove(pos) != null) {
            CACHES.remove(level);
            FieldMod.LOGGER.info("[field][union] region- {} ({} left)", pos, regions.size());
        }
    }

    public static int regionCount(Level level) {
        Map<BlockPos, Region> regions = REGIONS.get(level);
        return regions == null ? 0 : regions.size();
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

    /** 每个渲染帧只允许第一个 BE 提交整个并集。 */
    public static boolean claimSubmission() {
        if (lastSubmittedFrame == frameToken) {
            return false;
        }
        lastSubmittedFrame = frameToken;
        return true;
    }

    @SubscribeEvent
    public static void onRenderTickPre(TickEvent.RenderTickEvent.Pre event) {
        frameToken++;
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
