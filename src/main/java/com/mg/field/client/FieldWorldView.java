package com.mg.field.client;

import com.mg.field.FieldMod;
import com.mg.field.config.FieldClientConfig;
import com.mg.field.config.FieldConfig;
import com.mg.field.core.FieldSpec;
import com.mg.field.core.Vec3f;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 戴上「场域目镜」后看到的世界内可视化。
 *
 * <p>场是立体的（{@code (2r+1)³}，默认 7×7×7），所以可视化也是立体的：
 * 把所有核心的三维覆盖格合并成一张表，只画<b>并集的表面</b>，重叠区按层数着色。</p>
 *
 * <p>线框只画"折边"：两个相邻面共面时跳过，所以 7×7×7 的方块看起来就是一个干净的立方体框，
 * 而不是 7×7 的网格。</p>
 */
@Mod.EventBusSubscriber(modid = FieldMod.MODID, value = Dist.CLIENT)
public final class FieldWorldView {

    private static final int SEARCH_RADIUS = 100;
    private static final int MAX_CORES = 48;
    private static final int MAX_ARROWS = 1200;
    private static final int RESCAN_TICKS = 40;
    private static final double RESCAN_DISTANCE = 16.0;
    private static final int PERSIST_MS = 50;

    private static final int COLOR_1 = 0x8C6FD6;
    private static final int COLOR_2 = 0xE08A3C;
    private static final int COLOR_3 = 0xD9534F;
    private static final int COLOR_EDGE = 0xFFE0D4FF;
    private static final int COLOR_CORE = 0xFF9D86E0;

    private static List<Core> cores = List.of();
    private static Map<Long, Integer> coverage = Map.of();
    private static List<Face> faces = List.of();
    private static List<Edge> edges = List.of();
    private static List<Cell> cells = List.of();
    private static int rescanCountdown;
    private static Vec3 lastScanPos = Vec3.ZERO;
    private static int tickCounter;
    private static boolean reportedFailure;
    private static boolean reportedState;

    private FieldWorldView() {
    }

    private record Core(BlockPos pos, FieldSpec spec) {
    }

    private record Face(int x, int y, int z, Direction dir, int count) {
    }

    /** 一条折边（端点已按字典序归一化，方便去重）。 */
    private record Edge(int x1, int y1, int z1, int x2, int y2, int z2) {
    }

    private record Cell(int x, int y, int z, int count) {
    }

    // ------------------------------------------------------------------ 每 tick

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        if (player == null || minecraft.level == null
                || !player.getItemBySlot(EquipmentSlot.HEAD).is(FieldItems.FIELD_GOGGLES.get())) {
            clear();
            return;
        }

        tickCounter++;
        Vec3 pos = player.position();
        boolean needScan = cores.isEmpty()
                || --rescanCountdown <= 0
                || pos.distanceToSqr(lastScanPos) > RESCAN_DISTANCE * RESCAN_DISTANCE;
        if (needScan) {
            cores = scan(minecraft, player.blockPosition());
            build();
            lastScanPos = pos;
            rescanCountdown = RESCAN_TICKS;
            if (!reportedState && !coverage.isEmpty()) {
                reportedState = true;
                FieldMod.LOGGER.info(
                        "[field] 场可视化：{} 格内 {} 个核心，合并 {} 格，表面 {} 面，折边 {} 条",
                        SEARCH_RADIUS, cores.size(), coverage.size(), faces.size(), edges.size());
            }
        }

        if (!coverage.isEmpty() && tickCounter % 6 == 0) {
            for (Core core : cores) {
                minecraft.level.addParticle(
                        new DustParticleOptions(COLOR_CORE, 0.8f),
                        core.pos().getX() + 0.5, core.pos().getY() + 1.2, core.pos().getZ() + 0.5,
                        0.0, 0.01, 0.0);
            }
        }
    }

    private static void clear() {
        cores = List.of();
        coverage = Map.of();
        faces = List.of();
        edges = List.of();
        cells = List.of();
    }

    // ------------------------------------------------------------------ 每帧

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (faces.isEmpty() || minecraft.level == null || minecraft.player == null) {
            return;
        }

        // 三层由 Alt 浮层里的开关决定（客户端配置）
        boolean showFrame = FieldClientConfig.frame;
        boolean showFaces = FieldClientConfig.faces;
        boolean showArrows = FieldClientConfig.arrows;
        if (!showFrame && !showFaces && !showArrows) {
            return;
        }

        SimpleGizmoCollector collector = new SimpleGizmoCollector();
        try (var ignored = Gizmos.withCollector(collector)) {
            draw(minecraft, showFrame, showFaces, showArrows);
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

    private static void draw(Minecraft minecraft, boolean showFrame, boolean showFaces, boolean showArrows) {
        int baseAlpha = FieldConfig.fillAlpha;
        float width = (float) FieldConfig.outlineWidth;

        // 1. 表面填充（石头）
        if (showFaces) {
        for (Face face : faces) {
            int alpha = Math.min(255, baseAlpha + (face.count() - 1) * 24);
            int argb = (alpha << 24) | colorOf(face.count());
            Vec3 a;
            Vec3 b;
            double x = face.x();
            double y = face.y();
            double z = face.z();
            switch (face.dir()) {
                case UP -> {
                    a = new Vec3(x, y + 1, z);
                    b = new Vec3(x + 1, y + 1, z + 1);
                }
                case DOWN -> {
                    a = new Vec3(x, y, z);
                    b = new Vec3(x + 1, y, z + 1);
                }
                case NORTH -> {
                    a = new Vec3(x, y, z);
                    b = new Vec3(x + 1, y + 1, z);
                }
                case SOUTH -> {
                    a = new Vec3(x, y, z + 1);
                    b = new Vec3(x + 1, y + 1, z + 1);
                }
                case WEST -> {
                    a = new Vec3(x, y, z);
                    b = new Vec3(x, y + 1, z + 1);
                }
                default -> {
                    a = new Vec3(x + 1, y, z);
                    b = new Vec3(x + 1, y + 1, z + 1);
                }
            }
            style(Gizmos.rect(a, b, face.dir(), GizmoStyle.fill(argb)));
        }
        }

        // 2. 折边线框（玻璃）
        if (showFrame) {
        for (Edge edge : edges) {
            style(Gizmos.line(
                    new Vec3(edge.x1(), edge.y1(), edge.z1()),
                    new Vec3(edge.x2(), edge.y2(), edge.z2()),
                    COLOR_EDGE,
                    width));
        }
        }

        // 3. 箭头：全区域，按密度抽样（指南针）
        double density = FieldConfig.arrowDensity;
        if (!showArrows) {
            density = 0.0;
        }
        int arrows = 0;
        for (Cell cell : cells) {
            if (!picked(cell, density)) {
                continue;
            }
            Vec3f field = evaluate(cell.x() + 0.5, cell.y() + 0.5, cell.z() + 0.5);
            float m = field.length();
            if (m < 0.03f) {
                continue;
            }
            double len = Math.min(0.55, 0.35 * m);
            Vec3 from = new Vec3(cell.x() + 0.5, cell.y() + 0.5, cell.z() + 0.5);
            Vec3 to = from.add(field.x() / m * len, field.y() / m * len, field.z() / m * len);
            style(Gizmos.arrow(from, to, 0xFF000000 | colorOf(cell.count())));
            if (++arrows >= MAX_ARROWS) {
                break;
            }
        }

        // 4. 核心本体（跟随线框开关）
        if (showFrame) {
        for (Core core : cores) {
            style(Gizmos.cuboid(core.pos(), GizmoStyle.stroke(COLOR_CORE, 0.06f)));
        }
        }
    }

    /** 统一设置保持时长；是否穿透方块由配置决定。 */
    private static void style(net.minecraft.gizmos.GizmoProperties props) {
        props.persistForMillis(PERSIST_MS);
        if (FieldClientConfig.throughBlocks) {
            props.setAlwaysOnTop();
        }
    }

    /** 用格坐标做确定性哈希，密度变化时不会闪烁。 */
    private static boolean picked(Cell cell, double density) {
        if (density <= 0.0) {
            return false;
        }
        if (density >= 1.0) {
            return true;
        }
        int hash = (cell.x() * 73856093) ^ (cell.y() * 19349663) ^ (cell.z() * 83492791);
        return ((hash & 0xFFFF) / 65535.0) < density;
    }

    private static void build() {
        int radius = FieldConfig.radius;
        Map<Long, Integer> map = new HashMap<>();
        for (Core core : cores) {
            int cx = core.pos().getX();
            int cy = core.pos().getY();
            int cz = core.pos().getZ();
            cellLoop:
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dy = -radius; dy <= radius; dy++) {
                    for (int dz = -radius; dz <= radius; dz++) {
                        if (map.size() >= FieldClientConfig.maxCells) {
                            break cellLoop;
                        }
                        map.merge(BlockPos.asLong(cx + dx, cy + dy, cz + dz), 1, Integer::sum);
                    }
                }
            }
        }
        coverage = map;

        List<Face> faceList = new ArrayList<>();
        List<Cell> cellList = new ArrayList<>();
        for (Map.Entry<Long, Integer> entry : map.entrySet()) {
            long key = entry.getKey();
            int x = BlockPos.getX(key);
            int y = BlockPos.getY(key);
            int z = BlockPos.getZ(key);
            int count = entry.getValue();

            cellList.add(new Cell(x, y, z, count));
            for (Direction dir : Direction.values()) {
                if (faceList.size() >= FieldClientConfig.maxFaces) {
                    break;
                }
                long neighbour = BlockPos.asLong(
                        x + dir.getStepX(), y + dir.getStepY(), z + dir.getStepZ());
                if (!map.containsKey(neighbour)) {
                    faceList.add(new Face(x, y, z, dir, count));
                }
            }
        }
        faces = faceList;
        cells = cellList;

        // 折边：只保留"两个相邻面不共面"的边
        Set<Edge> edgeSet = new HashSet<>();
        for (Face face : faces) {
            for (Direction perp : Direction.values()) {
                if (perp.getAxis() == face.dir().getAxis()) {
                    continue;
                }
                int nx = face.x() + perp.getStepX();
                int ny = face.y() + perp.getStepY();
                int nz = face.z() + perp.getStepZ();
                boolean draw;
                if (!map.containsKey(BlockPos.asLong(nx, ny, nz))) {
                    draw = true;
                } else {
                    draw = map.containsKey(BlockPos.asLong(
                            nx + face.dir().getStepX(),
                            ny + face.dir().getStepY(),
                            nz + face.dir().getStepZ()));
                }
                if (draw) {
                    edgeSet.add(edgeFor(face, perp));
                    if (edgeSet.size() >= FieldClientConfig.maxEdges) {
                        break;
                    }
                }
            }
        }
        edges = new ArrayList<>(edgeSet);

        boolean truncated = map.size() >= FieldClientConfig.maxCells
                || faceList.size() >= FieldClientConfig.maxFaces
                || edgeSet.size() >= FieldClientConfig.maxEdges;
        if (truncated) {
            FieldMod.LOGGER.warn(
                    "[field] 场可视化被上限截断：格 {}/{}，面 {}/{}，边 {}/{}（可在 field-client.toml 调大）",
                    map.size(), FieldClientConfig.maxCells,
                    faceList.size(), FieldClientConfig.maxFaces,
                    edgeSet.size(), FieldClientConfig.maxEdges);
        }
    }

    /** 计算某个面在某个方向上的那条边。 */
    private static Edge edgeFor(Face face, Direction perp) {
        int[] a = {face.x(), face.y(), face.z()};
        int dAxis = face.dir().getAxis().ordinal();
        int pAxis = perp.getAxis().ordinal();
        int freeAxis = 3 - dAxis - pAxis;

        a[dAxis] += face.dir().getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0;
        a[pAxis] += perp.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0;

        int[] b = a.clone();
        b[freeAxis] += 1;

        // 归一化端点顺序，保证同一条边只出现一次
        if (lessOrEqual(a, b)) {
            return new Edge(a[0], a[1], a[2], b[0], b[1], b[2]);
        }
        return new Edge(b[0], b[1], b[2], a[0], a[1], a[2]);
    }

    private static boolean lessOrEqual(int[] a, int[] b) {
        for (int i = 0; i < 3; i++) {
            if (a[i] != b[i]) {
                return a[i] < b[i];
            }
        }
        return true;
    }

    private static Vec3f evaluate(double x, double y, double z) {
        float fx = 0f;
        float fy = 0f;
        float fz = 0f;
        for (Core core : cores) {
            Vec3f c = FieldSampler.contribution(core.spec(),
                    core.pos().getX() + 0.5 - x,
                    core.pos().getY() + 0.5 - y,
                    core.pos().getZ() + 0.5 - z);
            fx += c.x();
            fy += c.y();
            fz += c.z();
        }
        return new Vec3f(fx, fy, fz);
    }

    private static int colorOf(int count) {
        if (count <= 1) {
            return COLOR_1;
        }
        return count == 2 ? COLOR_2 : COLOR_3;
    }

    // ------------------------------------------------------------------ 扫描

    private static List<Core> scan(Minecraft minecraft, BlockPos center) {
        int chunkRadius = (SEARCH_RADIUS + 15) / 16;
        int originChunkX = center.getX() >> 4;
        int originChunkZ = center.getZ() >> 4;
        List<Core> found = new ArrayList<>();
        int limitSq = SEARCH_RADIUS * SEARCH_RADIUS;

        for (int cx = originChunkX - chunkRadius; cx <= originChunkX + chunkRadius; cx++) {
            for (int cz = originChunkZ - chunkRadius; cz <= originChunkZ + chunkRadius; cz++) {
                var chunk = minecraft.level.getChunkSource().getChunk(cx, cz, false);
                if (chunk == null) {
                    continue;
                }
                chunk.findBlocks(
                        (state, pos) -> state.getBlock() instanceof FieldBlock,
                        (pos, state) -> {
                            if (pos.distSqr(center) <= limitSq) {
                                found.add(new Core(pos.immutable(),
                                        ((FieldBlock) state.getBlock()).kind().spec()));
                            }
                        });
                if (found.size() > MAX_CORES) {
                    return found;
                }
            }
        }
        return found;
    }
}
