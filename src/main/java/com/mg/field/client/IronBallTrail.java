package com.mg.field.client;

import com.mg.field.FieldMod;
import com.mg.field.entity.IronBall;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 铁球轨迹采样（纯客户端，不参与存档与同步）。
 *
 * <p>每 tick 把每颗铁球的位置压进一个环形缓冲，保留 {@link #MAX_POINTS} 个点。
 * 渲染侧通过 {@link #snapshot(int)} 拿走一份不可变副本——因为
 * {@code submitCustomGeometry} 的回调是延迟执行的，不能让它读到会变的集合。</p>
 *
 * <p>放置态的铁球不采样（它不动，画出来只会是一条静止的线）。</p>
 */
@Mod.EventBusSubscriber(modid = FieldMod.MODID, value = Dist.CLIENT)
public final class IronBallTrail {

    /** 保留多少个 tick 的采样（40 tick = 2 秒）。 */
    public static final int MAX_POINTS = 40;

    private static final Map<Integer, ArrayDeque<Vec3>> TRAILS = new HashMap<>();
    private static final Set<Integer> SEEN = new HashSet<>();

    private static boolean logged;

    private IronBallTrail() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            TRAILS.clear();
            return;
        }

        // 先拷一份，避免在遍历世界实体表时被其它逻辑并发修改
        List<Entity> entities = new ArrayList<>();
        minecraft.level.entitiesForRendering().forEach(entities::add);

        SEEN.clear();
        for (Entity entity : entities) {
            if (!(entity instanceof IronBall ball)) {
                continue;
            }
            int id = ball.getId();

            // 命中后的淡出阶段：冻结采样，但保留数据，让光柱能继续淡出
            if (ball.isFading()) {
                SEEN.add(id);
                continue;
            }
            // 放置态不动，没有轨迹
            if (ball.isPlaced()) {
                continue;
            }
            SEEN.add(id);

            ArrayDeque<Vec3> trail = TRAILS.computeIfAbsent(id, key -> new ArrayDeque<>(MAX_POINTS + 1));
            trail.addLast(ball.position());
            while (trail.size() > MAX_POINTS) {
                trail.removeFirst();
            }

            if (!logged && trail.size() >= 2) {
                logged = true;
                FieldMod.LOGGER.info("[field] 铁球轨迹采样已启动（每球最多 {} 点）", MAX_POINTS);
            }
        }

        // 球没了就把它的轨迹一起删掉，避免 Map 无限增长
        TRAILS.keySet().removeIf(id -> !SEEN.contains(id));
    }

    /**
     * 取某颗铁球的轨迹快照，顺序为「旧 → 新」。
     *
     * @return 不可变列表；点不足 2 个时返回空列表
     */
    public static List<Vec3> snapshot(int entityId) {
        ArrayDeque<Vec3> trail = TRAILS.get(entityId);
        if (trail == null || trail.size() < 2) {
            return List.of();
        }
        return List.copyOf(trail);
    }

    public static void clear() {
        TRAILS.clear();
    }
}
