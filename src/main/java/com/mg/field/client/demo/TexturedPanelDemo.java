package com.mg.field.client.demo;

import com.mg.field.FieldMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Util;
import org.joml.Quaternionf;

/**
 * {@code RenderTypes.entityCutout(贴图)} 的完整用例。
 *
 * <p>在铁球上方挂一块 0.7×0.7 的贴图面板：始终朝向相机、在屏幕平面内缓慢自转、
 * 顶点色做呼吸染色。它比 {@code lightning} 多要三个属性——UV、光照、法线，
 * 这也是 entityCutout 与纯色管线最本质的区别。</p>
 *
 * <p>贴图在 {@code assets/field/textures/entity/demo_panel.png}：圆环和刻度是实心，
 * 外围光晕的 alpha 压到 0.04（低于管线 0.1 的裁切阈值），所以会被整片丢弃——
 * 这正是 cutout 与"半透明"的区别。</p>
 */
public final class TexturedPanelDemo {

    /** 关掉就不画。现在默认让位给 {@link WandModelDemo}（JSON 模型案例）。 */
    public static final boolean ENABLED = false;

    private static final Identifier TEXTURE =
            Identifier.fromNamespaceAndPath(FieldMod.MODID, "textures/entity/demo_panel.png");

    /** 面板半边长（格）。 */
    private static final float HALF_SIZE = 0.35f;
    /** 挂在球上方多远。 */
    private static final float OFFSET_Y = 0.85f;

    /** 自转一圈的毫秒数。 */
    private static final float SPIN_PERIOD_MS = 8000.0f;
    /** 染色呼吸的周期。 */
    private static final float TINT_PERIOD_MS = 4000.0f;

    private TexturedPanelDemo() {
    }

    /**
     * 提交面板。必须在实体渲染器里调用（需要 {@link SubmitNodeCollector}）。
     *
     * @param poseStack 原点为实体位置
     * @param camera    用来把面板转向镜头（entityCutout 本身不是 billboard）
     */
    public static void submit(SubmitNodeCollector collector, PoseStack poseStack, CameraRenderState camera) {
        float spin = (Util.getMillis() % (long) SPIN_PERIOD_MS) / SPIN_PERIOD_MS * 360.0f;
        int tint = tintColor();

        poseStack.pushPose();
        poseStack.translate(0.0f, OFFSET_Y, 0.0f);
        // 朝向相机：把相机的朝向作为旋转叠到当前 pose 上
        poseStack.rotate(new Quaternionf(camera.orientation));
        // 然后在屏幕平面内自转
        poseStack.rotateDegrees(Axis.ZP, spin);

        collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(TEXTURE), (pose, buffer) -> {
            // 四个角：左下 → 右下 → 右上 → 左上；v 轴翻转让贴图正立
            vertex(buffer, pose, -HALF_SIZE, -HALF_SIZE, 0.0f, 0.0f, 1.0f, tint);
            vertex(buffer, pose, HALF_SIZE, -HALF_SIZE, 0.0f, 1.0f, 1.0f, tint);
            vertex(buffer, pose, HALF_SIZE, HALF_SIZE, 0.0f, 1.0f, 0.0f, tint);
            vertex(buffer, pose, -HALF_SIZE, HALF_SIZE, 0.0f, 0.0f, 0.0f, tint);
        });

        poseStack.popPose();
    }

    /** POSITION_COLOR 只有两个属性，而 ENTITY 格式要求六个，缺一个就会画错。 */
    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose,
                               float x, float y, float z, float u, float v, int argb) {
        buffer.addVertex(pose, x, y, z)
              .setColor(argb)
              .setUv(u, v)
              .setLight(LightCoordsUtil.FULL_BRIGHT)
              .setOverlay(OverlayTexture.NO_OVERLAY)
              .setNormal(pose, 0.0f, 0.0f, 1.0f);
    }

    /** 顶点色会乘到贴图上，这里做一个很轻的青色呼吸，用来验证"染色"而不是"叠加"。 */
    private static int tintColor() {
        float t = (Util.getMillis() % (long) TINT_PERIOD_MS) / TINT_PERIOD_MS;
        float k = (float) (0.5 - 0.5 * Math.cos(t * Math.PI * 2.0));
        int red = 0xFF;
        int green = (int) (0xF2 + 13.0f * k);
        int blue = (int) (0xFF - 24.0f * k);
        return (0xFF << 24) | (red << 16) | (green << 8) | blue;
    }
}
