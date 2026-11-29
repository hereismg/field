package com.mg.field.client;

import com.mg.field.FieldMod;
import com.mg.field.mana.ManaScanner;
import com.mg.field.registry.FieldItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.SimpleGizmoCollector;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * 魔力透镜的可视化：手持透镜时定期扫描周围魔力场，把局部峰/谷画成标记。
 *
 * <p>扫描在主线程之外执行（{@code IntegratedServer#execute} 的队列里），
 * 结果通过 volatile 字段交给渲染线程。当前只在单人（集成服务器）下工作，
 * 多人需要额外的网络包同步。</p>
 */
@Mod.EventBusSubscriber(modid = FieldMod.MODID, value = Dist.CLIENT)
public final class ManaLensView {

    private static final int RADIUS = 12;
    private static final int MAX_EACH = 48;
    private static final int SCAN_INTERVAL = 40;
    private static final long DISPLAY_MS = 6000;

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

    private static volatile List<ManaScanner.Extremum> current = List.of();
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
        if (tickCounter % SCAN_INTERVAL != 0) {
            return;
        }

        IntegratedServer server = minecraft.getSingleplayerServer();
        if (server == null) {
            return;
        }
        BlockPos center = minecraft.player.blockPosition();
        var dimension = minecraft.player.level().dimension();

        server.execute(() -> {
            ServerLevel level = server.getLevel(dimension);
            if (level == null) {
                return;
            }
            List<ManaScanner.Extremum> found = ManaScanner.scan(level, center, RADIUS, MAX_EACH);
            current = found;
            scannedAt = System.currentTimeMillis();
            FieldMod.LOGGER.info("[field] 魔力扫描半径 {}: 峰谷共 {} 个", RADIUS, found.size());
        });
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent.Post event) {
        List<ManaScanner.Extremum> extremums = current;
        if (extremums.isEmpty() || System.currentTimeMillis() - scannedAt > DISPLAY_MS) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }

        SimpleGizmoCollector collector = new SimpleGizmoCollector();
        try (var ignored = Gizmos.withCollector(collector)) {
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
            }
        }
        minecraft.levelRenderer.addMainThreadGizmos(collector.drainGizmos());
    }
}
