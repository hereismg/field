package com.mg.field.client.visual;

import com.mg.field.FieldMod;
import com.mg.field.core.geom.Box;
import com.mg.field.core.geom.UnionSurface;
import com.mg.field.entity.UnionMarker;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Marker 的渲染器：只要 Marker 存在，每帧都会被调用，和任何
 * {@code union_frame} 是否在视锥内无关。
 */
public final class UnionMarkerRenderer extends EntityRenderer<UnionMarker, UnionMarkerRenderState> {

    private static final Identifier WHITE =
            Identifier.fromNamespaceAndPath(FieldMod.MODID, "textures/special/white.png");

    public UnionMarkerRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public UnionMarkerRenderState createRenderState() {
        return new UnionMarkerRenderState();
    }

    /**
     * 完全跳过视锥/距离剔除。
     *
     * <p>Marker 的职责就是“常驻触发器”，可见性由它渲染的并集几何自己决定：
     * 并集在画面里就有东西，不在画面里 GPU 自然裁掉。</p>
     */
    @Override
    public boolean shouldRender(UnionMarker entity, Frustum culler,
                                double camX, double camY, double camZ, float partialTicks) {
        return true;
    }

    @Override
    public void submit(UnionMarkerRenderState state, PoseStack poseStack,
                       SubmitNodeCollector collector, CameraRenderState camera) {
        Minecraft minecraft = Minecraft.getInstance();
        Level level = minecraft.level;
        if (level == null) {
            return;
        }
        UnionSurface surface = ClientUnionVisuals.surface(level);
        if (surface.edges().isEmpty()) {
            return;
        }

        int color = ClientUnionVisuals.color(level);
        double thickness = ClientUnionVisuals.edgeThickness(level);
        RenderType renderType = RenderTypes.entitySolid(WHITE);
        Vec3 cameraPos = camera.pos;

        collector.submitCustomGeometry(new PoseStack(), renderType, (pose, buffer) -> {
            for (UnionSurface.Edge edge : surface.edges()) {
                emitPrism(buffer, pose, edge.prism(thickness), color, cameraPos);
            }
        });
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
