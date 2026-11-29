package com.mg.field.client;

import com.mg.field.FieldMod;
import com.mg.field.config.FieldConfig;
import com.mg.field.core.FieldSpec;
import com.mg.field.core.Vec2;
import com.mg.field.registry.FieldBlock;
import com.mg.field.registry.FieldItems;
import com.mg.field.world.FieldSampler;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.SimpleGizmoCollector;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * 戴上「场域目镜」后，在世界里看到的场。
 *
 * <p>视觉参考 Create 的强力胶：不画箭头，而是给范围内的方块盖一层半透明的"膜" +
 * 细描边，整片区域再加一圈外框；颜色随 |A| 从暗绿走到暖黄，alpha 做呼吸。</p>
 *
 * <p><b>为什么分两个事件：</b>每 tick（20Hz）采集一次源方块，但 gizmo 必须<b>每帧</b>提交
 * （{@code RenderTickEvent.Post}）—— 按 tick 提交的话，60fps 下每 3 帧才有一帧有图，
 * 看起来就是 20Hz 的频闪。</p>
 *
 * <p>26.3 没有 Create 的 Outliner，用 {@link Gizmos} 的 rect / line 近似；
 * gizmo 不支持自定义贴图，所以膜是纯色而不是 glue.png。</p>
 */
@Mod.EventBusSubscriber(modid = FieldMod.MODID, value = Dist.CLIENT)
public final class FieldWorldView {

    /** 保持时长（ms）。每帧都会重发，这里只做帧间抖动兜底。 */
    private static final int PERSIST_MS = 50;
    /** 每几个 tick 撒一次粒子。 */
    private static final int PARTICLE_INTERVAL = 6;

    /** 弱场：Create 的 passive 绿。 */
    private static final int COLOR_DIM = 0x3E7A52;
    /** |A| = 1：Create 的 highlight 绿。 */
    private static final int COLOR_MID = 0x68C586;
    /** |A| = 2：暖黄，表示叠加最强处。 */
    private static final int COLOR_HOT = 0xFFC66B;
    /** 场方块本体的描边色。 */
    private static final int COLOR_FRAME = 0x9D86E0;

    private static int tickCounter;
    private static boolean reportedFailure;
    private static boolean reportedState;

    /** 每 tick 采集一次的帧数据；null 表示当前不该显示。 */
    private static FrameState frameState;

    private FieldWorldView() {
    }

    private record Source(BlockPos pos, double x, double z, FieldSpec spec) {
    }

    private record FrameState(List<Source> sources, int centerX, int centerY, int centerZ,
                              double baseY, int radius) {
    }

    // ------------------------------------------------------------------ 每 tick：采集

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        if (player == null || minecraft.level == null
                || !player.getItemBySlot(EquipmentSlot.HEAD).is(FieldItems.FIELD_GOGGLES.get())) {
            frameState = null;
            return;
        }

        tickCounter++;
        int radius = FieldConfig.radius;
        BlockPos center = player.blockPosition();
        List<Source> sources = gather(minecraft, center, radius);
        if (sources.isEmpty()) {
            frameState = null;
            return;
        }

        frameState = new FrameState(
                List.copyOf(sources),
                center.getX(), center.getY(), center.getZ(),
                player.getY() + 0.05,
                radius);

        if (!reportedState) {
            reportedState = true;
            FieldMod.LOGGER.info("[field] 场可视化开始：半径 {}，源方块 {} 个，脚部 Y={}",
                    radius, sources.size(), String.format("%.2f", player.getY()));
        }

        if (tickCounter % PARTICLE_INTERVAL == 0) {
            spawnParticles(minecraft, sources, player.getY() + 0.05);
        }
    }

    // ------------------------------------------------------------------ 每帧：提交 gizmo

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        FrameState state = frameState;
        if (state == null || minecraft.level == null) {
            return;
        }

        // 呼吸：0.72 ~ 1.0，约 2.5 秒一个周期，用真实时间而不是 tick，帧间才连续
        float pulse = 0.72f + 0.28f * (float) Math.sin(System.currentTimeMillis() * 0.0025);

        SimpleGizmoCollector collector = new SimpleGizmoCollector();
        try (var ignored = Gizmos.withCollector(collector)) {
            collect(state, pulse);
        } catch (RuntimeException e) {
            if (!reportedFailure) {
                reportedFailure = true;
                FieldMod.LOGGER.error("[field] 场可视化绘制失败，已跳过本帧", e);
            }
            return;
        }

        try {
            minecraft.levelRenderer.addMainThreadGizmos(collector.drainGizmos());
        } catch (RuntimeException e) {
            if (!reportedFailure) {
                reportedFailure = true;
                FieldMod.LOGGER.error("[field] 场可视化提交失败", e);
            }
        }
    }

    private static void collect(FrameState state, float pulse) {
        double minX = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double minZ = Double.MAX_VALUE;
        double maxZ = -Double.MAX_VALUE;
        boolean any = false;

        int radius = state.radius();
        double baseY = state.baseY();

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                double cx = state.centerX() + dx + 0.5;
                double cz = state.centerZ() + dz + 0.5;
                Vec2 field = evaluate(state, cx, cz);
                float m = field.length();
                if (m < 0.02f) {
                    continue;
                }

                int rgb = colorOf(m);
                int stroke = 0xFF000000 | rgb;
                int alpha = (int) ((0x24 + 0x38 * Math.min(1f, m / 2f)) * pulse);
                int fill = (Math.min(0xFF, alpha) << 24) | rgb;

                // 方块顶面上的"膜"
                Gizmos.rect(
                                new Vec3(cx - 0.5, baseY, cz - 0.5),
                                new Vec3(cx + 0.5, baseY, cz + 0.5),
                                Direction.UP,
                                GizmoStyle.strokeAndFill(stroke, 0.02f, fill))
                        .persistForMillis(PERSIST_MS);

                minX = Math.min(minX, cx - 0.5);
                maxX = Math.max(maxX, cx + 0.5);
                minZ = Math.min(minZ, cz - 0.5);
                maxZ = Math.max(maxZ, cz + 0.5);
                any = true;
            }
        }

        if (any) {
            // 区域外框：用四条线，避免退化盒子（厚度为 0）导致的边线抖动
            double y = baseY + 0.01;
            int color = 0xCC9CE8B4;
            Gizmos.line(new Vec3(minX, y, minZ), new Vec3(maxX, y, minZ), color).persistForMillis(PERSIST_MS);
            Gizmos.line(new Vec3(maxX, y, minZ), new Vec3(maxX, y, maxZ), color).persistForMillis(PERSIST_MS);
            Gizmos.line(new Vec3(maxX, y, maxZ), new Vec3(minX, y, maxZ), color).persistForMillis(PERSIST_MS);
            Gizmos.line(new Vec3(minX, y, maxZ), new Vec3(minX, y, minZ), color).persistForMillis(PERSIST_MS);
        }

        // 场方块本体
        for (Source source : state.sources()) {
            Gizmos.cuboid(source.pos(), GizmoStyle.stroke(0xFF000000 | COLOR_FRAME, 0.025f))
                    .persistForMillis(PERSIST_MS);
        }
    }

    // ------------------------------------------------------------------ 数据

    private static List<Source> gather(Minecraft minecraft, BlockPos center, int radius) {
        int reach = radius + 3;
        List<Source> sources = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(
                center.offset(-reach, -1, -reach),
                center.offset(reach, 1, reach))) {
            if (minecraft.level.getBlockState(pos).getBlock() instanceof FieldBlock block) {
                sources.add(new Source(pos.immutable(), pos.getX() + 0.5, pos.getZ() + 0.5, block.kind().spec()));
            }
        }
        return sources;
    }

    private static Vec2 evaluate(FrameState state, double x, double z) {
        float fx = 0f;
        float fz = 0f;
        for (Source source : state.sources()) {
            Vec2 c = FieldSampler.contribution(source.spec(), source.x() - x, source.z() - z);
            fx += c.x();
            fz += c.y();
        }
        return new Vec2(fx, fz);
    }

    private static void spawnParticles(Minecraft minecraft, List<Source> sources, double y) {
        for (Source source : sources) {
            minecraft.level.addParticle(
                    new DustParticleOptions(COLOR_MID, 0.8f),
                    source.x(), y + 0.2, source.z(),
                    0.0, 0.01, 0.0);
        }
    }

    /** |A| → RGB：0 附近暗绿，1 亮绿，2 暖黄。 */
    private static int colorOf(float m) {
        if (m <= 1f) {
            return lerp(COLOR_DIM, COLOR_MID, m);
        }
        return lerp(COLOR_MID, COLOR_HOT, Math.min(1f, m - 1f));
    }

    private static int lerp(int a, int b, float t) {
        int ar = (a >> 16) & 0xFF;
        int ag = (a >> 8) & 0xFF;
        int ab = a & 0xFF;
        int br = (b >> 16) & 0xFF;
        int bg = (b >> 8) & 0xFF;
        int bb = b & 0xFF;
        int r = (int) (ar + (br - ar) * t);
        int g = (int) (ag + (bg - ag) * t);
        int bl = (int) (ab + (bb - ab) * t);
        return (r << 16) | (g << 8) | bl;
    }
}
