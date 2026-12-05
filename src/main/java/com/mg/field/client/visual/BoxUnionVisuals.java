package com.mg.field.client.visual;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import com.mg.field.FieldMod;
import com.mg.field.compat.McBoxes;
import com.mg.field.core.geom.Box;
import com.mg.field.core.geom.BoxUnion;
import com.mg.field.core.geom.UnionSurface;

import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.SimpleGizmoCollector;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 把 {@link BoxUnion} 画成 Ponder 风格的线框。
 *
 * <p>每条棱用 {@link UnionSurface.Edge#prism(double)} 变成一根细长方体，再交给
 * {@link Gizmos#cuboid} —— 和 Ponder 的 {@code bufferCuboidLine} 一样，是真正的
 * 6 面几何，不是 GL 线段。</p>
 *
 * <p>M1 的已知限制：贴面相邻的组件在交界处仍会出现接缝（M2 做暴露面后消除）。</p>
 */
@Mod.EventBusSubscriber(modid = FieldMod.MODID, value = Dist.CLIENT)
public final class BoxUnionVisuals {

    /** 棱的厚度（世界单位），与 Ponder 的默认 lineWidth 1/32 一致。 */
    public static final double EDGE_THICKNESS = 1.0 / 32.0;

    /** 整体外扩，避免棱柱和方块表面共面时 z-fighting（Ponder 同款做法）。 */
    public static final double OUTWARD_OFFSET = 1.0 / 128.0;

    /** 最后多少 tick 淡出。 */
    private static final int FADE_TICKS = 8;

    private record Visual(UnionSurface surface, int color, long endTick) {
    }

    private static final Map<Object, Visual> VISUALS = new HashMap<>();

    private BoxUnionVisuals() {
    }

    /**
     * 展示一个并集。
     *
     * <p>并集会在调用时被拍成 {@link UnionSurface}，之后再修改原对象不影响显示。</p>
     *
     * @param slot         槽位，同一槽位复用，重复 show 会覆盖
     * @param union        要显示的并集
     * @param argb         颜色；没写 alpha（如 {@code 0x66CCFF}）时按不透明处理
     * @param durationTicks 持续多少个游戏 tick
     */
    public static void show(Object slot, BoxUnion union, int argb, int durationTicks) {
        Objects.requireNonNull(slot, "slot");
        Objects.requireNonNull(union, "union");
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        long now = minecraft.level.getGameTime();
        int color = (argb >>> 24) == 0 ? (argb | 0xFF000000) : argb;
        VISUALS.put(slot, new Visual(UnionSurface.of(union), color, now + Math.max(1, durationTicks)));
    }

    public static void remove(Object slot) {
        VISUALS.remove(slot);
    }

    public static void clear() {
        VISUALS.clear();
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            VISUALS.clear();
            return;
        }
        if (VISUALS.isEmpty()) {
            return;
        }

        long now = minecraft.level.getGameTime();
        VISUALS.entrySet().removeIf(entry -> entry.getValue().endTick() <= now);
        if (VISUALS.isEmpty()) {
            return;
        }

        // 每一帧都要重新发。addMainThreadGizmos 会进 renderThreadGizmos 的 temporary 列表，
        // 而 LevelRenderer 每帧 finalize 后都会 clear 它；靠 persistForMillis 撑不住，
        // 只按 tick 发就会变成 20Hz 闪烁。
        SimpleGizmoCollector collector = new SimpleGizmoCollector();
        try (var ignored = Gizmos.withCollector(collector)) {
            for (Visual visual : VISUALS.values()) {
                long remaining = visual.endTick() - now;
                float fade = remaining >= FADE_TICKS
                        ? 1.0f
                        : Math.max(0.0f, remaining / (float) FADE_TICKS);
                int argb = withAlpha(visual.color(), fade);
                for (UnionSurface.Edge edge : visual.surface().edges()) {
                    Box prism = edge.prism(EDGE_THICKNESS).expand(OUTWARD_OFFSET);
                    Gizmos.cuboid(McBoxes.aabb(prism), GizmoStyle.fill(argb));
                }
            }
        }
        minecraft.levelRenderer.addMainThreadGizmos(collector.drainGizmos());
    }

    private static int withAlpha(int argb, float factor) {
        int alpha = (int) (((argb >>> 24) & 0xFF) * factor);
        return (alpha << 24) | (argb & 0x00FFFFFF);
    }
}
