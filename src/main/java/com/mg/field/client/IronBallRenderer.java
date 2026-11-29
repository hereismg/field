package com.mg.field.client;

import com.mg.field.entity.IronBall;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.monster.slime.SmallSulfurCubeModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.SulfurCubeRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

/**
 * 铁球的渲染：暂时化用硫方怪的模型和贴图。
 *
 * <p>用的是"小号"那一套（{@link SmallSulfurCubeModel} + {@code sulfur_cube_outer_small.png}），
 * 因为我们这个实体只有 0.5 格。如果看起来偏大/偏小，只改 {@link #SCALE} 这一个常量。</p>
 */
public class IronBallRenderer extends EntityRenderer<IronBall, SulfurCubeRenderState> {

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
    public SulfurCubeRenderState createRenderState() {
        return new SulfurCubeRenderState();
    }

    @Override
    public void extractRenderState(IronBall entity, SulfurCubeRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.ageInTicks = entity.tickCount + partialTick;
    }

    @Override
    public void submit(SulfurCubeRenderState state, PoseStack poseStack, SubmitNodeCollector collector,
                       CameraRenderState camera) {
        poseStack.pushPose();
        // 模型中心在碰撞箱底面中心，先抬高半个碰撞箱再缩放
        poseStack.translate(0.0f, 0.25f, 0.0f);
        poseStack.scale(SCALE, SCALE, SCALE);
        collector.submitModel(this.model, state, poseStack, TEXTURE,
                state.lightCoords, OverlayTexture.NO_OVERLAY, -1);
        poseStack.popPose();
        super.submit(state, poseStack, collector, camera);
    }
}
