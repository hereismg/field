package com.mg.field.client;

import com.mg.field.entity.FieldVillager;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.npc.BabyVillagerModel;
import net.minecraft.client.model.npc.VillagerModel;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.VillagerRenderer;
import net.minecraft.client.renderer.entity.layers.CrossedArmsItemLayer;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.layers.VillagerProfessionLayer;
import net.minecraft.client.renderer.entity.state.HoldingEntityRenderState;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import net.minecraft.resources.Identifier;

/**
 * 场域村民的渲染：模型、贴图、头部/职业/持物图层全部照抄原版 {@link VillagerRenderer}，
 * 只是把渲染器的泛型固定成 {@link FieldVillager}，这样注册时可以类型安全地绑定到自定义 EntityType。
 *
 * <p>以后要给新村民换专属贴图，只改 {@link #getTextureLocation} 即可。</p>
 */
@SuppressWarnings("deprecation") // AgeableMobRenderer 在 26.x 被标记为 deprecated，但原版村民自己还在用
public class FieldVillagerRenderer extends AgeableMobRenderer<FieldVillager, VillagerRenderState, VillagerModel> {

    private static final Identifier VILLAGER_BASE = Identifier.withDefaultNamespace("textures/entity/villager/villager.png");
    private static final Identifier VILLAGER_BABY = Identifier.withDefaultNamespace("textures/entity/villager/villager_baby.png");

    public FieldVillagerRenderer(EntityRendererProvider.Context context) {
        super(context,
                new VillagerModel(context.bakeLayer(ModelLayers.VILLAGER)),
                new BabyVillagerModel(context.bakeLayer(ModelLayers.VILLAGER_BABY)),
                0.5F);
        this.addLayer(new CustomHeadLayer<>(this, context.getModelSet(), context.getPlayerSkinRenderCache(),
                VillagerRenderer.CUSTOM_HEAD_TRANSFORMS));
        this.addLayer(new VillagerProfessionLayer<>(this, context.getResourceManager(), "villager",
                new VillagerModel(context.bakeLayer(ModelLayers.VILLAGER_NO_HAT)),
                new BabyVillagerModel(context.bakeLayer(ModelLayers.VILLAGER_BABY_NO_HAT))));
        this.addLayer(new CrossedArmsItemLayer<>(this));
    }

    @Override
    public Identifier getTextureLocation(VillagerRenderState state) {
        return state.isBaby ? VILLAGER_BABY : VILLAGER_BASE;
    }

    @Override
    protected float getShadowRadius(VillagerRenderState state) {
        float radius = super.getShadowRadius(state);
        return state.isBaby ? radius * 0.5F : radius;
    }

    @Override
    public VillagerRenderState createRenderState() {
        return new VillagerRenderState();
    }

    @Override
    public void extractRenderState(FieldVillager entity, VillagerRenderState state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        HoldingEntityRenderState.extractHoldingEntityRenderState(entity, state, this.itemModelResolver);
        state.isUnhappy = entity.getUnhappyCounter() > 0;
        state.villagerData = entity.getVillagerData();
    }
}
