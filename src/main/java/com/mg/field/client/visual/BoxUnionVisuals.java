package com.mg.field.client.visual;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.mg.field.FieldMod;
import com.mg.field.compat.McBoxes;
import com.mg.field.core.geom.Box;
import com.mg.field.core.geom.BoxUnion;
import com.mg.field.core.geom.UnionSurface;

import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.SimpleGizmoCollector;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 把 {@link BoxUnion} 画成 Ponder 风格的实体轮廓。
 *
 * <p>面来自 {@link UnionSurface#faces()}（同一平面上的暴露面已经过并集边界处理，
 * 不会出现内部接缝），用 {@link Gizmos#rect} 画成半透明四边形。</p>
 *
 * <p>棱用 {@link UnionSurface.Edge#prism(double)} 变成细长方体，再交给
 * {@link Gizmos#cuboid} —— 和 Ponder 的 {@code bufferCuboidLine} 一样，是真正的
 * 6 面几何，不是 GL 线段。</p>
 *
 * <p>注意：gizmo 的 temporary 列表每帧都会被清空，所以这里每一帧都重新提交。</p>
 */
@Mod.EventBusSubscriber(modid = FieldMod.MODID, value = Dist.CLIENT)
public final class BoxUnionVisuals {

    /**
     * 填充面沿法线外扩的距离。
     *
     * <p>gizmo 的四边形不写深度、按深度排序，填充面和棱柱共面时会把线洗淡。
     * 所以面只外扩 1/256，棱柱保持 1/128：棱始终比面更靠外，排序时压在上面，
     * 同时不改变棱的粗细。</p>
     */
    public static final double FACE_OUTWARD_OFFSET = 1.0 / 256.0;

    /** 棱柱的外扩距离；必须明显大于 {@link #FACE_OUTWARD_OFFSET}。 */
    public static final double EDGE_OUTWARD_OFFSET = 1.0 / 128.0;

    /** 最后多少 tick 淡出。 */
    private static final int FADE_TICKS = 8;

    /** 跟随动画每 tick 向目标靠拢的比例。 */
    private static final double CHASE_STEP = 0.35;

    /** 认为“已经到达”的阈值。 */
    private static final double CHASE_EPSILON = 1e-4;

    private static final class Visual {
        private List<Box> current;
        private List<Box> target;
        private UnionSurface surface;
        private UnionStyle style;
        private long endTick;
        private boolean chasing;

        Visual(List<Box> boxes, UnionStyle style, long endTick) {
            this.target = List.copyOf(boxes);
            this.current = this.target;
            this.surface = UnionSurface.of(rebuild(this.current));
            this.style = style;
            this.endTick = endTick;
        }

        void retarget(List<Box> boxes, UnionStyle style, long endTick) {
            this.target = List.copyOf(boxes);
            this.style = style;
            this.endTick = Math.max(this.endTick, endTick);
            if (this.current.size() != this.target.size()) {
                // 结构变了，插值没有意义，直接切换
                snap();
            } else {
                this.chasing = true;
            }
        }

        void advance() {
            if (!chasing) {
                return;
            }
            List<Box> next = new ArrayList<>(current.size());
            boolean arrived = true;
            for (int i = 0; i < current.size(); i++) {
                Box from = current.get(i);
                Box to = target.get(i);
                Box lerped = Box.lerp(from, to, CHASE_STEP);
                if (isClose(lerped, to)) {
                    next.add(to);
                } else {
                    next.add(lerped);
                    arrived = false;
                }
            }
            current = next;
            surface = UnionSurface.of(rebuild(current));
            if (arrived) {
                snap();
            }
        }

        void snap() {
            current = target;
            surface = UnionSurface.of(rebuild(current));
            chasing = false;
        }
    }

    private static final Map<Object, Visual> VISUALS = new HashMap<>();
    private static long lastAdvanceTick = Long.MIN_VALUE;

    private BoxUnionVisuals() {
    }

    /** 展示一个并集（默认样式）。 */
    public static void show(Object slot, BoxUnion union, int durationTicks) {
        show(slot, union, UnionStyle.DEFAULT, durationTicks);
    }

    /**
     * 展示一个并集。
     *
     * <p>并集会在调用时被拍成表面数据，之后再修改原对象不影响显示。</p>
     */
    public static void show(Object slot, BoxUnion union, UnionStyle style, int durationTicks) {
        Objects.requireNonNull(slot, "slot");
        Objects.requireNonNull(union, "union");
        Objects.requireNonNull(style, "style");
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        long endTick = minecraft.level.getGameTime() + Math.max(1, durationTicks);
        VISUALS.put(slot, new Visual(union.rawBoxes(), style, endTick));
    }

    /** 兼容旧调用：直接给颜色。 */
    public static void show(Object slot, BoxUnion union, int argb, int durationTicks) {
        show(slot, union, UnionStyle.DEFAULT.withColor(argb), durationTicks);
    }

    /**
     * 平滑移动到新的并集。
     *
     * <p>只有在“当前盒数量 == 目标盒数量”时才做插值；数量变化会立即切换。
     * 盒按 {@link BoxUnion#rawBoxes()} 的顺序一一对应。</p>
     */
    public static void chase(Object slot, BoxUnion union, UnionStyle style, int durationTicks) {
        Objects.requireNonNull(slot, "slot");
        Objects.requireNonNull(union, "union");
        Objects.requireNonNull(style, "style");
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        long endTick = minecraft.level.getGameTime() + Math.max(1, durationTicks);
        Visual existing = VISUALS.get(slot);
        if (existing == null) {
            show(slot, union, style, durationTicks);
            return;
        }
        existing.retarget(union.rawBoxes(), style, endTick);
    }

    public static void chase(Object slot, BoxUnion union, int durationTicks) {
        chase(slot, union, UnionStyle.DEFAULT, durationTicks);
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
        if (now != lastAdvanceTick) {
            lastAdvanceTick = now;
            for (Visual visual : VISUALS.values()) {
                visual.advance();
            }
        }

        VISUALS.entrySet().removeIf(entry -> entry.getValue().endTick <= now);
        if (VISUALS.isEmpty()) {
            return;
        }

        // 每一帧都要重新发。addMainThreadGizmos 会进 renderThreadGizmos 的 temporary 列表，
        // 而 LevelRenderer 每帧 finalize 后都会 clear 它；靠 persistForMillis 撑不住，
        // 只按 tick 发就会变成 20Hz 闪烁。
        SimpleGizmoCollector collector = new SimpleGizmoCollector();
        try (var ignored = Gizmos.withCollector(collector)) {
            for (Visual visual : VISUALS.values()) {
                long remaining = visual.endTick - now;
                float fade = remaining >= FADE_TICKS
                        ? 1.0f
                        : Math.max(0.0f, remaining / (float) FADE_TICKS);
                UnionStyle style = visual.style;
                int strokeArgb = withAlpha(style.color(), fade);
                if (style.faceAlphaScale() > 0) {
                    float highlightScale = Math.min(1.0f, style.faceAlphaScale() * 2.4f);
                    for (UnionSurface.Face face : visual.surface.faces()) {
                        Direction direction = faceDirection(face);
                        boolean highlighted = style.highlight() == direction;
                        float shade = style.directionalShading() ? faceShade(direction) : 1.0f;
                        float alphaScale = highlighted ? highlightScale : style.faceAlphaScale();
                        int faceArgb = withAlpha(shade(style.color(), shade), fade * alphaScale);
                        var properties = Gizmos.rect(faceCorner(face, true), faceCorner(face, false), direction,
                                GizmoStyle.fill(faceArgb));
                        if (style.alwaysOnTop()) {
                            properties.setAlwaysOnTop();
                        }
                    }
                }
                for (UnionSurface.Edge edge : visual.surface.edges()) {
                    Box prism = edge.prism(style.edgeThickness()).expand(EDGE_OUTWARD_OFFSET);
                    var properties = Gizmos.cuboid(McBoxes.aabb(prism), GizmoStyle.fill(strokeArgb));
                    if (style.alwaysOnTop()) {
                        properties.setAlwaysOnTop();
                    }
                }
            }
        }
        minecraft.levelRenderer.addMainThreadGizmos(collector.drainGizmos());
    }

    private static BoxUnion rebuild(List<Box> boxes) {
        BoxUnion union = new BoxUnion();
        union.addAll(boxes);
        return union;
    }

    private static boolean isClose(Box a, Box b) {
        return Math.abs(a.minX() - b.minX()) < CHASE_EPSILON
                && Math.abs(a.minY() - b.minY()) < CHASE_EPSILON
                && Math.abs(a.minZ() - b.minZ()) < CHASE_EPSILON
                && Math.abs(a.maxX() - b.maxX()) < CHASE_EPSILON
                && Math.abs(a.maxY() - b.maxY()) < CHASE_EPSILON
                && Math.abs(a.maxZ() - b.maxZ()) < CHASE_EPSILON;
    }

    /** 面的两个对角点（沿法线外扩一点，避免和方块表面 z-fighting）。 */
    private static Vec3 faceCorner(UnionSurface.Face face, boolean min) {
        double plane = face.plane() + (face.positive() ? FACE_OUTWARD_OFFSET : -FACE_OUTWARD_OFFSET);
        double u = min ? face.u0() : face.u1();
        double v = min ? face.v0() : face.v1();
        return switch (face.normal()) {
            case X -> new Vec3(plane, u, v);
            case Y -> new Vec3(u, plane, v);
            case Z -> new Vec3(u, v, plane);
        };
    }

    private static Direction faceDirection(UnionSurface.Face face) {
        return switch (face.normal()) {
            case X -> face.positive() ? Direction.EAST : Direction.WEST;
            case Y -> face.positive() ? Direction.UP : Direction.DOWN;
            case Z -> face.positive() ? Direction.SOUTH : Direction.NORTH;
        };
    }

    /** MC 常用的方向光照系数：上 1.0、下 0.5、南北 0.8、东西 0.6。 */
    private static float faceShade(Direction direction) {
        return switch (direction) {
            case UP -> 1.0f;
            case DOWN -> 0.5f;
            case NORTH, SOUTH -> 0.8f;
            case EAST, WEST -> 0.6f;
        };
    }

    /** 只压暗 RGB，保留 alpha。 */
    private static int shade(int argb, float factor) {
        int alpha = (argb >>> 24) & 0xFF;
        int red = (int) (((argb >> 16) & 0xFF) * factor);
        int green = (int) (((argb >> 8) & 0xFF) * factor);
        int blue = (int) ((argb & 0xFF) * factor);
        return (alpha << 24) | (red << 16) | (green << 8) | blue;
    }

    private static int withAlpha(int argb, float factor) {
        int alpha = (int) (((argb >>> 24) & 0xFF) * factor);
        return (alpha << 24) | (argb & 0x00FFFFFF);
    }
}
