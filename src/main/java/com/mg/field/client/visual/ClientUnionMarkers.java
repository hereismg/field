package com.mg.field.client.visual;

import java.util.Map;
import java.util.WeakHashMap;

import com.mg.field.FieldMod;
import com.mg.field.core.geom.Box;
import com.mg.field.entity.UnionMarker;
import com.mg.field.registry.FieldEntities;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 维护每个 {@link ClientLevel} 一个客户端本地的 {@link UnionMarker}。
 *
 * <p>Marker 只做触发：只要并集非空，它就存在于客户端实体列表里，
 * {@link UnionMarkerRenderer#shouldRender} 恒 true，于是渲染器每帧都会被调用，
 * 与任何 {@code union_frame} 是否在视锥内无关。</p>
 *
 * <p>完全客户端本地：服务端不知道这个实体，也没有网络同步。</p>
 */
@Mod.EventBusSubscriber(modid = FieldMod.MODID, value = Dist.CLIENT)
public final class ClientUnionMarkers {

    private static final Map<ClientLevel, UnionMarker> MARKERS = new WeakHashMap<>();

    /**
     * 客户端本地实体的 id 计数器从 0 开始，{@code Entity.getId()} 对 0 会抛异常。
     * 用负数避开服务端分配的正数 id。
     */
    private static int nextMarkerId = -1;

    private ClientUnionMarkers() {
    }

    @SubscribeEvent
    public static void onRenderTickPre(TickEvent.RenderTickEvent.Pre event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!(minecraft.level instanceof ClientLevel level)) {
            return;
        }

        Box bounds = ClientUnionVisuals.bounds(level);
        UnionMarker marker = MARKERS.get(level);
        LocalPlayer player = minecraft.player;

        if (bounds == null || player == null) {
            if (marker != null) {
                level.removeEntity(marker.getId(), Entity.RemovalReason.DISCARDED);
                MARKERS.remove(level);
            }
            return;
        }

        // Marker 必须待在“玩家所在 section”：LevelExtractor.isEntityVisible 会检查
        // isSectionCompiledAndVisible(marker.blockPos)，而玩家所在 section 一定在渲染距离内。
        // 它的位置不参与几何计算（渲染器用 camera 相对坐标画整个并集）。
        if (marker == null || marker.isRemoved()) {
            marker = new UnionMarker(FieldEntities.UNION_MARKER.get(), level);
            marker.setId(nextMarkerId--);
            marker.setPos(player.getX(), player.getY(), player.getZ());
            level.addEntity(marker);
            MARKERS.put(level, marker);
        } else {
            marker.setPos(player.getX(), player.getY(), player.getZ());
        }
    }
}
