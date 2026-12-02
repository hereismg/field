package com.mg.field.client;

import com.mg.field.client.demo.TexturedPanelDemo;
import com.mg.field.client.demo.WandModelDemo;
import com.mg.field.entity.IronBall;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.monster.slime.SmallSulfurCubeModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

import java.util.List;

/**
 * 铁球的渲染：暂时化用硫方怪的模型和贴图。
 *
 * <p>用的是"小号"那一套（{@link SmallSulfurCubeModel} + {@code sulfur_cube_outer_small.png}），
 * 因为我们这个实体只有 0.5 格。如果看起来偏大/偏小，只改 {@link #SCALE} 这一个常量。</p>
 *
 * <p>另外在模型之外提交了一条发光轨迹（见 {@link IronBallTrailRenderer}）。
 * 轨迹数据在 {@link #extractRenderState} 里拷进渲染状态，因为 {@code submit} 阶段
 * 拿不到实体本体。</p>
 */
public class IronBallRenderer extends EntityRenderer<IronBall, IronBallRenderState> {

    private static final Identifier TEXTURE = Identifier.withDefaultNamespace(
            "textures/entity/sulfur_cube/sulfur_cube_outer_small.png");
    /** 模型本身的尺寸是 1 格，缩到 0.5 格。 */
    private static final float SCALE = 1.0f;

    private final SmallSulfurCubeModel model;

    public IronBallRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.model = new SmallSulfurCubeModel(context.bakeLayer(FieldModelLayers.IRON_BALL));
        this.shadowRadius = 0.2f;
    }

    @Override
    public IronBallRenderState createRenderState() {
        return new IronBallRenderState();
    }

    @Override
    public void extractRenderState(IronBall entity, IronBallRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.ageInTicks = entity.tickCount + partialTick;
        state.fading = entity.isFading();
        state.fade = entity.fadeProgress();
        state.placed = entity.isPlaced();
        // 延迟执行的回调不能读会变的集合，这里先拷好快照；放置态不动，不需要轨迹
        state.trail = entity.isPlaced() ? List.of() : IronBallTrail.snapshot(entity.getId());
    }

    @Override
    public void submit(IronBallRenderState state, PoseStack poseStack, SubmitNodeCollector collector,
                       CameraRenderState camera) {
        poseStack.pushPose();
        // 此时 poseStack 原点正好是实体位置，轨迹用它做局部坐标原点
        IronBallTrailRenderer.render(collector, poseStack, state);

        // demo：entityCutout 贴图面板（飞行中的球上方，放置态与收束阶段不显示）
        if (TexturedPanelDemo.ENABLED && !state.placed && !state.fading) {
            TexturedPanelDemo.submit(collector, poseStack, camera);
        }
        // demo：把 JSON 模型（魔力魔杖）交给模型系统烘好后绘制
        if (WandModelDemo.ENABLED && !state.placed && !state.fading) {
            WandModelDemo.submit(collector, poseStack, camera);
        }

        // 淡出阶段球体已经"消失"了，只留轨迹继续渲染
        if (!state.fading) {
            // 模型中心在碰撞箱底面中心，先抬高半个碰撞箱再缩放
            poseStack.translate(0.0f, 0.25f, 0.0f);
            poseStack.scale(SCALE, SCALE, SCALE);
            collector.submitModel(this.model, state, poseStack, TEXTURE,
                    state.lightCoords, OverlayTexture.NO_OVERLAY, -1);
        }
        poseStack.popPose();
        super.submit(state, poseStack, collector, camera);
    }
}
