package com.mg.field.client.visual;

import com.mg.field.FieldMod;
import com.mg.field.core.geom.Box;
import com.mg.field.core.geom.UnionSurface;
import com.mg.field.visual.UnionVisualBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 用 {@code submitCustomGeometry} 把客户端聚合出的并集画成棱柱线框。
 *
 * <p>和 gizmo 方案的关键区别：这里用 {@link RenderTypes#entitySolid} 管线，
 * 顶点带法线，参与方向光照；管线是 opaque + 深度测试/写入，所以会被方块遮挡。</p>
 */
public final class UnionVisualRenderer
        implements BlockEntityRenderer<UnionVisualBlockEntity, BlockEntityRenderState> {

    /** entitySolid 需要一张纹理；用自家 16×16 纯白贴图。 */
    private static final Identifier WHITE =
            Identifier.fromNamespaceAndPath(FieldMod.MODID, "textures/special/white.png");

    /** 线框范围 9×9×9，从中心算出去 4.5 格，需要比默认 64 更远。 */
    private static final int VIEW_DISTANCE = 128;

    private static long lastLogMillis;

    public UnionVisualRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public BlockEntityRenderState createRenderState() {
        return new BlockEntityRenderState();
    }

    @Override
    public void submit(BlockEntityRenderState state, PoseStack poseStack,
                       SubmitNodeCollector collector, CameraRenderState camera) {
        Minecraft minecraft = Minecraft.getInstance();
        Level level = minecraft.level;
        if (level == null) {
            return;
        }
        if (!ClientUnionVisuals.claimSubmission()) {
            return;
        }

        UnionSurface surface = ClientUnionVisuals.surface(level);
        if (surface.edges().isEmpty()) {
            return;
        }

        int color = ClientUnionVisuals.color(level);
        double thickness = ClientUnionVisuals.edgeThickness(level);
        RenderType renderType = RenderTypes.entitySolid(WHITE);

        long nowMillis = System.currentTimeMillis();
        if (nowMillis - lastLogMillis > 5000) {
            lastLogMillis = nowMillis;
            FieldMod.LOGGER.info("[field][union] submit edges={}, regions={}",
                    surface.edges().size(), ClientUnionVisuals.regionCount(level));
        }

        // 直接用相机坐标把世界坐标平移到相机空间，和 GizmoFeatureRenderer 的做法一致；
        // 不依赖 BER 传来的 poseStack（它只包含 blockPos - camera，语义容易搞混）。
        Vec3 cameraPos = camera.pos;
        PoseStack geometryPose = new PoseStack();
        collector.submitCustomGeometry(geometryPose, renderType, (pose, buffer) -> {
            for (UnionSurface.Edge edge : surface.edges()) {
                emitPrism(buffer, pose, edge.prism(thickness), color, cameraPos);
            }
        });
    }

    @Override
    public int getViewDistance() {
        return VIEW_DISTANCE;
    }

    /**
     * 不按单个方块的距离剔除。
     *
     * <p>并集可能由多个方块拼成，某个 BE 离相机很远，但它贡献的区域可能就在相机
     * 附近；是否绘制应该由几何自己决定，而不是由这个 BE 的坐标决定。</p>
     */
    @Override
    public boolean shouldRender(UnionVisualBlockEntity blockEntity, Vec3 cameraPosition) {
        return true;
    }

    /**
     * 强制走“全局渲染”路径。
     *
     * <p>26.3 的方块实体只从**可见 section** 里提取（LevelExtractor.extractVisibleBlockEntities），
     * section 一离开视锥，renderer 就不会被调用——但 9×9×9 的线框从中心延伸 4.5 格，
     * 完全可能在方块所在 section 被剔除时仍然出现在屏幕里，于是表现为“转视角线框消失”。</p>
     *
     * <p>返回 true 会让 {@code ClientLevel.onBlockEntityAdded} 把它加入
     * {@code globallyRenderedBlockEntities}，之后即使 section 不可见也会提取和提交。</p>
     */
    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }

    /** 一根棱柱：6 个面 × 4 顶点，绕序与 Ponder 的 bufferCuboid 一致。 */
    private static void emitPrism(VertexConsumer buffer, PoseStack.Pose pose, Box box, int argb, Vec3 cameraPos) {
        double x0 = box.minX() - cameraPos.x;
        double y0 = box.minY() - cameraPos.y;
        double z0 = box.minZ() - cameraPos.z;
        double x1 = box.maxX() - cameraPos.x;
        double y1 = box.maxY() - cameraPos.y;
        double z1 = box.maxZ() - cameraPos.z;

        // down
        quad(buffer, pose, argb, 0, -1, 0,
                x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1);
        // up
        quad(buffer, pose, argb, 0, 1, 0,
                x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        // north
        quad(buffer, pose, argb, 0, 0, -1,
                x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0);
        // south
        quad(buffer, pose, argb, 0, 0, 1,
                x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1);
        // west
        quad(buffer, pose, argb, -1, 0, 0,
                x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1);
        // east
        quad(buffer, pose, argb, 1, 0, 0,
                x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0);
    }

    private static void quad(VertexConsumer buffer, PoseStack.Pose pose, int argb,
                             float nx, float ny, float nz,
                             double ax, double ay, double az,
                             double bx, double by, double bz,
                             double cx, double cy, double cz,
                             double dx, double dy, double dz) {
        vertex(buffer, pose, argb, nx, ny, nz, ax, ay, az);
        vertex(buffer, pose, argb, nx, ny, nz, bx, by, bz);
        vertex(buffer, pose, argb, nx, ny, nz, cx, cy, cz);
        vertex(buffer, pose, argb, nx, ny, nz, dx, dy, dz);
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, int argb,
                               float nx, float ny, float nz,
                               double x, double y, double z) {
        buffer.addVertex(pose, (float) x, (float) y, (float) z)
                .setColor(argb)
                .setUv(0.0f, 0.0f)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightCoordsUtil.FULL_BRIGHT)
                .setNormal(pose, nx, ny, nz);
    }
}
