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
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.SimpleGizmoCollector;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 戴上「场域目镜」后看到的世界内可视化。
 *
 * <p>内容：附近 {@link #SEARCH_RADIUS} 格内所有场核心，各画一个 <b>立体范围盒</b>
 * （7×7×3，对应水平半径与垂直 ±1 层），盒内画方向箭头表示场向量，颜色随 |A| 变化。</p>
 *
 * <p>刷新节奏分两层：</p>
 * <ul>
 *   <li>{@code ClientTickEvent}（20Hz）：扫区块找场核心、撒粒子；</li>
 *   <li>{@code RenderTickEvent.Post}（每帧）：提交 gizmo。按 tick 提交会变成 20Hz 频闪。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = FieldMod.MODID, value = Dist.CLIENT)
public final class FieldWorldView {

    /** 显示范围：玩家周围多少格内的场核心。 */
    private static final int SEARCH_RADIUS = 100;
    /** 最多画多少个范围盒，防止范围里有几十个核心时卡死。 */
    private static final int MAX_BOXES = 48;
    /** 箭头只给最近的这么多个核心画，同样是为了控制 gizmo 数量。 */
    private static final int MAX_ARROW_CORES = 8;
    /** 多少 tick 重扫一次区块。 */
    private static final int RESCAN_TICKS = 40;
    /** 玩家移动超过这个距离就提前重扫。 */
    private static final double RESCAN_DISTANCE = 16.0;
    /** 保持时长（ms）。每帧重发，这里只兜底帧抖动。 */
    private static final int PERSIST_MS = 50;

    private static final int COLOR_DIM = 0x3E7A52;
    private static final int COLOR_MID = 0x68C586;
    private static final int COLOR_HOT = 0xFFC66B;
    private static final int COLOR_FRAME = 0x9D86E0;

    private static List<Core> cores = List.of();
    private static int rescanCountdown;
    private static Vec3 lastScanPos = Vec3.ZERO;
    private static int tickCounter;
    private static boolean reportedFailure;
    private static boolean reportedState;

    private FieldWorldView() {
    }

    private record Core(BlockPos pos, FieldSpec spec) {
    }

    // ------------------------------------------------------------------ 每 tick

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        if (player == null || minecraft.level == null
                || !player.getItemBySlot(EquipmentSlot.HEAD).is(FieldItems.FIELD_GOGGLES.get())) {
            cores = List.of();
            return;
        }

        tickCounter++;
        Vec3 pos = player.position();
        boolean needScan = cores.isEmpty()
                || --rescanCountdown <= 0
                || pos.distanceToSqr(lastScanPos) > RESCAN_DISTANCE * RESCAN_DISTANCE;
        if (needScan) {
            cores = scan(minecraft, player.blockPosition());
            lastScanPos = pos;
            rescanCountdown = RESCAN_TICKS;
            if (!reportedState && !cores.isEmpty()) {
                reportedState = true;
                FieldMod.LOGGER.info("[field] 场可视化：{} 格内发现 {} 个场核心", SEARCH_RADIUS, cores.size());
            }
        }

        if (!cores.isEmpty() && tickCounter % 6 == 0) {
            for (Core core : cores) {
                if (core.pos().distSqr(player.blockPosition()) > 32 * 32) {
                    continue;
                }
                minecraft.level.addParticle(
                        new DustParticleOptions(COLOR_MID, 0.8f),
                        core.pos().getX() + 0.5, core.pos().getY() + 1.2, core.pos().getZ() + 0.5,
                        0.0, 0.01, 0.0);
            }
        }
    }

    // ------------------------------------------------------------------ 每帧

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        List<Core> snapshot = cores;
        if (snapshot.isEmpty() || minecraft.level == null || minecraft.player == null) {
            return;
        }

        SimpleGizmoCollector collector = new SimpleGizmoCollector();
        try (var ignored = Gizmos.withCollector(collector)) {
            draw(minecraft, snapshot);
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

    private static void draw(Minecraft minecraft, List<Core> snapshot) {
        int radius = FieldConfig.radius;
        Vec3 eye = minecraft.player.getEyePosition();

        List<Core> nearest = new ArrayList<>(snapshot);
        nearest.sort(Comparator.comparingDouble(c -> c.pos().distToCenterSqr(eye)));

        int boxes = Math.min(nearest.size(), MAX_BOXES);
        int arrowCores = Math.min(nearest.size(), MAX_ARROW_CORES);

        for (int i = 0; i < boxes; i++) {
            Core core = nearest.get(i);
            BlockPos pos = core.pos();

            // 立体范围盒：水平 2r+1，垂直 ±1 层
            double x0 = pos.getX() - radius;
            double x1 = pos.getX() + radius + 1;
            double z0 = pos.getZ() - radius;
            double z1 = pos.getZ() + radius + 1;
            double y0 = pos.getY() - 1;
            double y1 = pos.getY() + 2;

            // 填充面 + 描边都走"始终置顶"，把它们放进同一个叠加层，避免半透明面排序闪烁。
            // 粗细与透明度由配置页控制。
            AABB box = new AABB(x0, y0, z0, x1, y1, z1);
            int fillAlpha = FieldConfig.fillAlpha;
            if (fillAlpha > 0) {
                Gizmos.cuboid(box, GizmoStyle.fill((fillAlpha << 24) | COLOR_FRAME))
                        .setAlwaysOnTop()
                        .persistForMillis(PERSIST_MS);
            }
            Gizmos.cuboid(box, GizmoStyle.stroke(0xFFA98CFF, (float) FieldConfig.outlineWidth))
                    .setAlwaysOnTop()
                    .persistForMillis(PERSIST_MS);

            // 场核心本体：再套一圈更亮的粗框，方便找到中心
            Gizmos.cuboid(pos, GizmoStyle.stroke(0xFFE8DCFF, 0.09f))
                    .setAlwaysOnTop()
                    .persistForMillis(PERSIST_MS);

            if (i >= arrowCores) {
                continue;
            }

            // 盒内箭头：只画在核心所在层，按半径决定采样步长
            int step = Math.max(2, radius / 2);
            for (int dx = -radius; dx <= radius; dx += step) {
                for (int dz = -radius; dz <= radius; dz += step) {
                    double cx = pos.getX() + 0.5 + dx;
                    double cz = pos.getZ() + 0.5 + dz;
                    Vec2 field = evaluate(snapshot, cx, cz);
                    float m = field.length();
                    if (m < 0.03f) {
                        continue;
                    }
                    double len = Math.min(0.7, 0.35 * m);
                    Vec3 from = new Vec3(cx, pos.getY() + 0.55, cz);
                    Vec3 to = from.add(field.x() / m * len, 0.0, field.y() / m * len);
                    Gizmos.arrow(from, to, 0xFF000000 | colorOf(m)).persistForMillis(PERSIST_MS);
                }
            }
        }
    }

    // ------------------------------------------------------------------ 数据

    /** 扫附近已加载区块里的场方块。 */
    private static List<Core> scan(Minecraft minecraft, BlockPos center) {
        int chunkRadius = (SEARCH_RADIUS + 15) / 16;
        int originChunkX = center.getX() >> 4;
        int originChunkZ = center.getZ() >> 4;
        List<Core> found = new ArrayList<>();
        int limitSq = SEARCH_RADIUS * SEARCH_RADIUS;

        for (int cx = originChunkX - chunkRadius; cx <= originChunkX + chunkRadius; cx++) {
            for (int cz = originChunkZ - chunkRadius; cz <= originChunkZ + chunkRadius; cz++) {
                LevelChunk chunk;
                try {
                    chunk = minecraft.level.getChunkSource().getChunk(cx, cz, false);
                } catch (RuntimeException e) {
                    continue;
                }
                if (chunk == null) {
                    continue;
                }
                chunk.findBlocks(
                        (state, pos) -> state.getBlock() instanceof FieldBlock,
                        (pos, state) -> {
                            if (pos.distSqr(center) <= limitSq) {
                                found.add(new Core(pos.immutable(), ((FieldBlock) state.getBlock()).kind().spec()));
                            }
                        });
                if (found.size() > MAX_BOXES * 4) {
                    return found;
                }
            }
        }
        return found;
    }

    private static Vec2 evaluate(List<Core> snapshot, double x, double z) {
        float fx = 0f;
        float fz = 0f;
        for (Core core : snapshot) {
            Vec2 c = FieldSampler.contribution(core.spec(), core.pos().getX() + 0.5 - x, core.pos().getZ() + 0.5 - z);
            fx += c.x();
            fz += c.y();
        }
        return new Vec2(fx, fz);
    }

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
