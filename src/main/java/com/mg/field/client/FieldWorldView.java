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
import net.minecraft.world.phys.AABB;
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
 * <p>26.3 没有 Create 的 Outliner，用 {@link Gizmos} 的 rect / cuboid 近似。
 * gizmo 不支持自定义贴图，所以膜是纯色而不是 glue.png。</p>
 */
@Mod.EventBusSubscriber(modid = FieldMod.MODID, value = Dist.CLIENT)
public final class FieldWorldView {

    /** 两次提交之间保持可见的时长（ms）。 */
    private static final int PERSIST_MS = 120;
    /** 每几个 tick 撒一次粒子（只做点缀）。 */
    private static final int PARTICLE_INTERVAL = 5;

    /** 弱场：Create 的 passive 绿。 */
    private static final int COLOR_DIM = 0x3E7A52;
    /** |A| = 1：Create 的 highlight 绿。 */
    private static final int COLOR_MID = 0x68C586;
    /** |A| = 2：暖黄，表示这里是叠加最强处。 */
    private static final int COLOR_HOT = 0xFFC66B;
    /** 场方块本身的描边色。 */
    private static final int COLOR_FRAME = 0x9D86E0;

    private static int tickCounter;
    private static boolean reportedFailure;

    private FieldWorldView() {
    }

    /** 一个场方块压平成可视化需要的字段。 */
    private record Source(BlockPos pos, double x, double z, FieldSpec spec) {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        if (player == null || minecraft.level == null) {
            return;
        }
        if (!player.getItemBySlot(EquipmentSlot.HEAD).is(FieldItems.FIELD_GOGGLES.get())) {
            return;
        }
        tickCounter++;
        draw(minecraft, player, tickCounter % PARTICLE_INTERVAL == 0);
    }

    private static void draw(Minecraft minecraft, Player player, boolean spawnParticles) {
        int radius = FieldConfig.radius;
        BlockPos center = player.blockPosition();
        double baseY = player.getY() + 0.02;

        List<Source> sources = gather(minecraft, center, radius);
        if (sources.isEmpty()) {
            return;
        }

        // 呼吸：0.72 ~ 1.0
        float pulse = 0.72f + 0.28f * (float) Math.sin(tickCounter * 0.09);

        SimpleGizmoCollector collector = new SimpleGizmoCollector();
        try (var ignored = Gizmos.withCollector(collector)) {
            collectGizmos(minecraft, center, radius, baseY, pulse, sources, spawnParticles, collector);
        } catch (RuntimeException e) {
            // gizmo 是调试级 API，出了问题不该把整个游戏带崩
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

    private static void collectGizmos(Minecraft minecraft, BlockPos center, int radius, double baseY,
                                      float pulse, List<Source> sources, boolean spawnParticles,
                                      SimpleGizmoCollector collector) {
        double minX = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double minZ = Double.MAX_VALUE;
        double maxZ = -Double.MAX_VALUE;
        boolean any = false;

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                double cx = center.getX() + dx + 0.5;
                double cz = center.getZ() + dz + 0.5;
                Vec2 field = evaluate(sources, cx, cz);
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

                if (spawnParticles && m > 0.6f && ((dx * 7 + dz * 13) % 17 == 0)) {
                    minecraft.level.addParticle(
                            new DustParticleOptions(rgb, 0.8f),
                            cx, baseY + 0.12, cz,
                            field.x() * 0.03, 0.004, field.y() * 0.03);
                }
            }
        }

        if (any) {
            // 整片区域的外框（对应 Create 的 cluster outline）
            Gizmos.cuboid(
                            new AABB(minX, baseY - 0.01, minZ, maxX, baseY + 0.02, maxZ),
                            GizmoStyle.stroke(0xCC9CE8B4, 0.03f))
                    .persistForMillis(PERSIST_MS);
        }

        // 场方块本体
        for (Source source : sources) {
            Gizmos.cuboid(source.pos(), GizmoStyle.stroke(0xFF000000 | COLOR_FRAME, 0.025f))
                    .persistForMillis(PERSIST_MS);
        }
    }

    /** 扫一次范围内的场方块（水平方向多留一个余量）。 */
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

    private static Vec2 evaluate(List<Source> sources, double x, double z) {
        float fx = 0f;
        float fz = 0f;
        for (Source source : sources) {
            Vec2 c = FieldSampler.contribution(source.spec(), source.x() - x, source.z() - z);
            fx += c.x();
            fz += c.y();
        }
        return new Vec2(fx, fz);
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
