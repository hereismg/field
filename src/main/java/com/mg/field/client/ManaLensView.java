package com.mg.field.client;

import com.mg.field.FieldMod;
import com.mg.field.config.FieldParams;
import com.mg.field.mana.ManaField;
import com.mg.field.mana.ManaFlowField;
import com.mg.field.mana.ManaNoise;
import com.mg.field.mana.ManaOverrides;
import com.mg.field.mana.ManaScanner;
import com.mg.field.particle.ManaMoteOptions;
import com.mg.field.registry.FieldItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.SimpleGizmoCollector;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 魔力透镜的可视化：手持透镜时定期扫描周围魔力场，把局部峰/谷画成标记。
 *
 * <p>扫描在主线程之外执行（{@code IntegratedServer#execute} 的队列里），
 * 结果通过 volatile 字段交给渲染线程。当前只在单人（集成服务器）下工作，
 * 多人需要额外的网络包同步。</p>
 */
@Mod.EventBusSubscriber(modid = FieldMod.MODID, value = Dist.CLIENT)
public final class ManaLensView {


    private static final int PEAK_COLOR = 0xFFFFB347;
    private static final int VALLEY_COLOR = 0xFF6BC8FF;
    /** 标记保持时长（ms）。 */
    private static final int PERSIST_MS = 200;
    /** 方块轮廓线宽。 */
    private static final float OUTLINE_WIDTH = 0.3f;
    /** 竖线线宽。 */
    private static final float BEAM_WIDTH = 0.25f;
    /** 竖线高度。 */
    private static final double BEAM_HEIGHT = 2.2;

    /** 单线程池：一次只跑一个扫描，避免重叠。 */
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "field-mana-scan");
        thread.setDaemon(true);
        return thread;
    });
    private static final AtomicBoolean BUSY = new AtomicBoolean(false);

    private static volatile List<ManaScanner.Extremum> current = List.of();
    private static volatile ManaFlowField currentFlow;
    private static volatile long scannedAt;
    private static int tickCounter;

    private ManaLensView() {
    }

    private static boolean holdingLens(Player player) {
        return player.getMainHandItem().is(FieldItems.MANA_LENS.get())
                || player.getOffhandItem().is(FieldItems.MANA_LENS.get());
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null || !holdingLens(minecraft.player)) {
            current = List.of();
            return;
        }

        tickCounter++;
        spawnFlowParticles(minecraft, tickCounter);
        spawnMotes(minecraft, tickCounter);

        if (tickCounter % FieldParams.lens.refreshTicks() != 0) {
            return;
        }

        IntegratedServer server = minecraft.getSingleplayerServer();
        if (server == null) {
            return;
        }
        if (!BUSY.compareAndSet(false, true)) {
            return;
        }

        BlockPos center = minecraft.player.blockPosition();
        var dimension = minecraft.player.level().dimension();
        int radius = FieldParams.lens.radius();
        int maxEach = FieldParams.lens.maxEach();
        int minSeparation = FieldParams.lens.minSeparation();

        // 第一步：在服务器线程上把需要的只读数据抓成快照
        server.execute(() -> {
            ServerLevel level = server.getLevel(dimension);
            if (level == null) {
                BUSY.set(false);
                return;
            }
            long seed = level.getSeed();
            Map<Long, Integer> deltas = ManaOverrides.get(level)
                    .snapshot(center.getX(), center.getY(), center.getZ(), radius);

            // 第二步：丢到后台线程，只用快照计算，不碰世界
            WORKER.submit(() -> {
                try {
                    ManaScanner.ValueSource source = (x, y, z) -> {
                        int base = ManaNoise.base(seed, x, y, z);
                        int delta = deltas.getOrDefault(BlockPos.asLong(x, y, z), 0);
                        return net.minecraft.util.Mth.clamp(base + delta, ManaField.MIN, ManaField.MAX);
                    };
                    List<ManaScanner.Extremum> found = ManaScanner.scan(
                            center.getX(), center.getY(), center.getZ(), radius, maxEach, minSeparation, source);
                    // 只展示峰，谷不显示
                    current = found.stream().filter(ManaScanner.Extremum::peak).toList();

                    if (FieldParams.lens.flow().show()) {
                        ManaFlowField flow = ManaFlowField.build(center.getX(), center.getY(), center.getZ(),
                                radius, FieldParams.lens.flow().step(), source);
                        currentFlow = flow;
                        FieldMod.LOGGER.info("[field] 流场已构建: {}³ 网格, step={}",
                                flow.dim(), flow.step());
                    } else {
                        currentFlow = null;
                    }
                    scannedAt = System.currentTimeMillis();
                } finally {
                    BUSY.set(false);
                }
            });
        });
    }

    /** 在峰周围生成朝峰心飞行的蓝色光点。 */
    private static void spawnMotes(Minecraft minecraft, int tick) {
        if (!FieldParams.lens.motes().show() || minecraft.player == null || minecraft.level == null) {
            return;
        }
        List<ManaScanner.Extremum> peaks = current;
        if (peaks.isEmpty()) {
            return;
        }
        int interval = Math.max(1, FieldParams.lens.motes().interval());
        if (tick % interval != 0) {
            return;
        }

        int perPeak = FieldParams.lens.motes().perPeak();
        if (perPeak <= 0) {
            return;
        }
        double radius = FieldParams.lens.motes().radius();
        var random = minecraft.level.getRandom();

        int peaksToUse = Math.min(peaks.size(), 6);
        for (int i = 0; i < peaksToUse; i++) {
            BlockPos peak = peaks.get(i).pos();
            double tx = peak.getX() + 0.5;
            double ty = peak.getY() + 0.5;
            double tz = peak.getZ() + 0.5;

            for (int j = 0; j < perPeak; j++) {
                double angle = random.nextDouble() * Math.PI * 2;
                double distance = radius * (0.5 + random.nextDouble() * 0.5);
                double sx = tx + Math.cos(angle) * distance;
                double sy = ty + (random.nextDouble() - 0.5) * radius;
                double sz = tz + Math.sin(angle) * distance;

                int color = 0x4FA8FF;   // 蓝色光点
                minecraft.level.addParticle(
                        new ManaMoteOptions((float) tx, (float) ty, (float) tz, color),
                        sx, sy, sz, 0.0, 0.0, 0.0);
            }
        }
    }

    /** 沿梯度撒短命尘粒，制造"流动"的观感。 */
    private static void spawnFlowParticles(Minecraft minecraft, int tick) {
        ManaFlowField flow = currentFlow;
        if (flow == null || minecraft.player == null || minecraft.level == null
                || !FieldParams.lens.flow().particles()) {
            return;
        }
        int rate = FieldParams.lens.flow().rate();
        if (rate <= 0) {
            return;
        }

        int radius = FieldParams.lens.flow().radius();
        var random = minecraft.level.getRandom();
        for (int i = 0; i < rate; i++) {
            int ox = random.nextInt(radius * 2 + 1) - radius;
            int oy = random.nextInt(radius * 2 + 1) - radius;
            int oz = random.nextInt(radius * 2 + 1) - radius;
            double px = minecraft.player.getX() + ox + 0.5;
            double py = minecraft.player.getY() + oy + 0.5;
            double pz = minecraft.player.getZ() + oz + 0.5;

            Vec3 gradient = flow.flowAt(px, py, pz);
            double length = gradient.length();
            if (length < 0.5) {
                continue;
            }
            double speed = FieldParams.lens.flow().speed();
            Vec3 velocity = gradient.scale(speed / length);
            int value = flow.valueAt(px, py, pz);
            int rgb = value >= 0 ? PEAK_COLOR : VALLEY_COLOR;

            minecraft.level.addParticle(
                    new DustParticleOptions(rgb, (float) FieldParams.lens.flow().scale()),
                    px, py, pz, velocity.x, velocity.y, velocity.z);
        }
    }

    /** 用短线段画出 ∇f 方向，验证流场是否正确。 */
    private static void renderFlow(List<ManaScanner.Extremum> extremums) {
        ManaFlowField flow = currentFlow;
        if (flow == null || !FieldParams.lens.flow().show()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }

        int radius = FieldParams.lens.flow().radius();
        int stride = Math.max(1, FieldParams.lens.flow().stride());
        int cell = flow.step() * stride;

        // 采样点锚定在世界坐标上（对齐到 cell 的整数倍），
        // 这样玩家移动时箭头不会跟着平移，只会在地图边缘出现/消失。
        double px0 = minecraft.player.getX();
        double py0 = minecraft.player.getY();
        double pz0 = minecraft.player.getZ();
        int startX = net.minecraft.util.Mth.floor((px0 - radius) / cell) * cell;
        int startY = net.minecraft.util.Mth.floor((py0 - radius) / cell) * cell;
        int startZ = net.minecraft.util.Mth.floor((pz0 - radius) / cell) * cell;

        for (int wx = startX; wx <= px0 + radius; wx += cell) {
            for (int wy = startY; wy <= py0 + radius; wy += cell) {
                for (int wz = startZ; wz <= pz0 + radius; wz += cell) {
                    double px = wx + 0.5;
                    double py = wy + 0.5;
                    double pz = wz + 0.5;

                    Vec3 gradient = flow.flowAt(px, py, pz);
                    double length = gradient.length();
                    if (length < 0.01) {
                        continue;
                    }
                    int value = flow.valueAt(px, py, pz);
                    int color = value >= 0 ? PEAK_COLOR : VALLEY_COLOR;
                    Vec3 start = new Vec3(px, py, pz);
                    Vec3 end = start.add(gradient.scale(1.2 / length));
                    // 原生箭头：自带箭头头，方向一目了然
                    Gizmos.arrow(start, end, color, 3.0f)
                            .setAlwaysOnTop()
                            .persistForMillis(PERSIST_MS);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent.Post event) {
        List<ManaScanner.Extremum> extremums = current;
        if (extremums.isEmpty() || System.currentTimeMillis() - scannedAt > FieldParams.lens.displayMs()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }

        SimpleGizmoCollector collector = new SimpleGizmoCollector();
        try (var ignored = Gizmos.withCollector(collector)) {
            renderFlow(extremums);
            for (ManaScanner.Extremum extremum : extremums) {
                int color = extremum.peak() ? PEAK_COLOR : VALLEY_COLOR;
                BlockPos pos = extremum.pos();
                int fill = (0x66 << 24) | (color & 0xFFFFFF);
                // 半透明色块 + 粗轮廓 + 竖线，远处也能看清
                Gizmos.cuboid(pos, GizmoStyle.fill(fill))
                        .setAlwaysOnTop()
                        .persistForMillis(PERSIST_MS);
                Gizmos.cuboid(pos, GizmoStyle.stroke(color, OUTLINE_WIDTH))
                        .setAlwaysOnTop()
                        .persistForMillis(PERSIST_MS);
                Vec3 center = new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                Gizmos.line(center, center.add(0.0, BEAM_HEIGHT, 0.0), color, BEAM_WIDTH)
                        .setAlwaysOnTop()
                        .persistForMillis(PERSIST_MS);

                if (FieldParams.lens.showValues()) {
                    String label = (extremum.peak() ? "+" : "") + extremum.value();
                    Gizmos.billboardText(label,
                                    center.add(0.0, BEAM_HEIGHT + 0.35, 0.0),
                                    TextGizmo.Style.forColor(color).withScale(1.0f))
                            .setAlwaysOnTop()
                            .persistForMillis(PERSIST_MS);
                }
            }
        }
        minecraft.levelRenderer.addMainThreadGizmos(collector.drainGizmos());
    }
}
