package com.mg.field.client.demo;

import com.mg.field.FieldMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.SimpleGizmoCollector;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 1×1×1 白色立方体 demo —— 同一件事的两种画法。
 *
 * <p><b>路径 A（{@link #onRenderTick}）</b>：用 gizmos 在世界坐标画。任意时刻可调，
 * 但只能画引擎内置的几种图元（点/线/面/体/文字）。适合调试图标、范围提示。</p>
 *
 * <p><b>路径 B（{@link #submitCube}）</b>：用 {@code submitCustomGeometry} 自己写顶点。
 * 只能在渲染器回调里用（那时才有 {@link SubmitNodeCollector}），但顶点完全自由，
 * 是画光束、拖尾、自定义网格的正规入口。铁球轨迹光带就是这么画的
 * （见 {@code IronBallTrailRenderer}）。</p>
 *
 * <p>两条路都走各自的 feature 通道，都会被地形正确遮挡（除非额外要求置顶）。</p>
 *
 * <p>默认关闭：现在真正启用的是铁球轨迹光带，这个 demo 只是留作参考。</p>
 */
@Mod.EventBusSubscriber(modid = FieldMod.MODID, value = Dist.CLIENT)
public final class WhiteCubeDemo {

    /** 路径 A 的总开关。改成 true 就会在准星前方画一个白方块。 */
    public static final boolean SHOW_WORLD_CUBE = false;

    /** true = 画在真正的世界中心 (0, 65, 0)；false = 画在玩家准星前方 3 格，方便立刻看到。 */
    private static final boolean AT_WORLD_CENTER = false;

    /** 纯白不透明。改成 0x66FFFFFF 就是半透明白。 */
    private static final int WHITE = 0xFFFFFFFF;

    private static final int PERSIST_MS = 50;

    private static boolean logged;

    private WhiteCubeDemo() {
    }

    // ------------------------------------------------------------------ 路径 A：gizmos

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent.Post event) {
        if (!SHOW_WORLD_CUBE) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            return;
        }

        BlockPos target = targetPos(minecraft);
        // new AABB(BlockPos) 正好就是 (x..x+1, y..y+1, z..z+1)，即 1×1×1
        AABB box = new AABB(target);

        SimpleGizmoCollector collector = new SimpleGizmoCollector();
        try (var ignored = Gizmos.withCollector(collector)) {
            // fill = 只填充；想要白边用 GizmoStyle.strokeAndFill(WHITE, 2.0f, WHITE)
            Gizmos.cuboid(box, GizmoStyle.fill(WHITE))
                  .persistForMillis(PERSIST_MS);
        }
        minecraft.levelRenderer.addMainThreadGizmos(collector.drainGizmos());

        if (!logged) {
            logged = true;
            FieldMod.LOGGER.info(
                "[field] 白方块 demo（gizmos）目标格: ({}, {}, {})",
                target.getX(), target.getY(), target.getZ()
            );
        }
    }

    private static BlockPos targetPos(Minecraft minecraft) {
        if (AT_WORLD_CENTER) {
            return new BlockPos(0, 65, 0);
        }
        Vec3 eye = minecraft.player.getEyePosition();
        Vec3 look = minecraft.player.getLookAngle();
        Vec3 point = eye.add(look.scale(3.0));
        return BlockPos.containing(point.x, point.y, point.z);
    }

    // ------------------------------------------------------------------ 路径 B：submitCustomGeometry

    /**
     * 提交一个以 pose 原点为中心、边长为 {@code size} 的立方体。
     *
     * <p>注意三件事：</p>
     * <ul>
     *   <li>顶点格式必须是 {@code POSITION_COLOR}——这里用 {@code debugFilledBox()} 的管线；</li>
     *   <li>姿势在<b>调用这一刻</b>就被快照了，之后的 push/pop 不再影响它；</li>
     *   <li>lambda 是延迟执行的，里面不要读实体/世界的实时状态。</li>
     * </ul>
     *
     * @param collector 渲染器回调里拿到的那个，不能自己 new
     * @param poseStack 调用处的姿势，决定立方体画在哪
     * @param size      边长（格）
     * @param argb      颜色，alpha &lt; 255 时为半透明
     */
    public static void submitCube(SubmitNodeCollector collector, PoseStack poseStack,
                                  float size, int argb) {
        float h = size * 0.5f;
        // debugFilledBox 的管线是 cull=false，所以顶点绕序不重要，双面都会画
        collector.submitCustomGeometry(poseStack, RenderTypes.debugFilledBox(), (pose, buffer) -> {
            // -Z / +Z
            quad(buffer, pose, argb, -h, -h, -h, h, -h, -h, h, h, -h, -h, h, -h);
            quad(buffer, pose, argb, -h, -h, h, h, -h, h, h, h, h, -h, h, h);
            // -X / +X
            quad(buffer, pose, argb, -h, -h, -h, -h, -h, h, -h, h, h, -h, h, -h);
            quad(buffer, pose, argb, h, -h, -h, h, -h, h, h, h, h, h, h, -h);
            // -Y / +Y
            quad(buffer, pose, argb, -h, -h, -h, h, -h, -h, h, -h, h, -h, -h, h);
            quad(buffer, pose, argb, -h, h, -h, h, h, -h, h, h, h, -h, h, h);
        });
    }

    private static void quad(VertexConsumer buffer, PoseStack.Pose pose, int argb,
                             float x0, float y0, float z0,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3) {
        buffer.addVertex(pose, x0, y0, z0).setColor(argb);
        buffer.addVertex(pose, x1, y1, z1).setColor(argb);
        buffer.addVertex(pose, x2, y2, z2).setColor(argb);
        buffer.addVertex(pose, x3, y3, z3).setColor(argb);
    }
}
