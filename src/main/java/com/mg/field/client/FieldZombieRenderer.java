package com.mg.field.client;

import com.mg.field.entity.FieldZombie;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.monster.zombie.BabyZombieModel;
import net.minecraft.client.model.monster.zombie.ZombieModel;
import net.minecraft.client.renderer.entity.AbstractZombieRenderer;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.phys.Vec3;

/**
 * 场域僵尸的渲染：模型、贴图、盔甲图层全部沿用原版僵尸，只是把渲染器的泛型固定成 {@link FieldZombie}，
 * 注册时可以类型安全地绑定到自定义 EntityType。
 */
public class FieldZombieRenderer extends AbstractZombieRenderer<FieldZombie, ZombieRenderState, ZombieModel<ZombieRenderState>> {

    public FieldZombieRenderer(EntityRendererProvider.Context context) {
        this(context, ModelLayers.ZOMBIE, ModelLayers.ZOMBIE_BABY, ModelLayers.ZOMBIE_ARMOR, ModelLayers.ZOMBIE_BABY_ARMOR);
    }

    public FieldZombieRenderer(EntityRendererProvider.Context context,
                               ModelLayerLocation body,
                               ModelLayerLocation babyBody,
                               ArmorModelSet<ModelLayerLocation> armorSet,
                               ArmorModelSet<ModelLayerLocation> babyArmorSet) {
        super(context,
                new ZombieModel<ZombieRenderState>(context.bakeLayer(body)),
                new BabyZombieModel<>(context.bakeLayer(babyBody)),
                ArmorModelSet.bake(armorSet, context.getModelSet(), ZombieModel::new),
                ArmorModelSet.bake(babyArmorSet, context.getModelSet(), BabyZombieModel::new));
    }

    @Override
    public ZombieRenderState createRenderState() {
        return new ZombieRenderState();
    }

    /**
     * F3 打开时，把 {@link FieldZombie#getGoalDebugText()} 塞进原版名字标签的渲染状态，
     * 于是它会在僵尸头顶显示成和名字标签一样的文字；F3 关闭时恢复原状。
     */
    @Override
    public void extractRenderState(FieldZombie entity, ZombieRenderState state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);

        Minecraft minecraft = Minecraft.getInstance();
        if (!minecraft.getDebugOverlay().showDebugScreen()) {
            if (!entity.hasCustomName()) {
                state.nameTag = null;
            }
            return;
        }

        String goalText = entity.getGoalDebugText();
        if (goalText.isEmpty()) {
            state.nameTag = null;
            return;
        }

        state.nameTag = Component.literal(goalText);
        if (state.nameTagAttachment == null) {
            state.nameTagAttachment = entity.getAttachments()
                    .getNullable(EntityAttachment.NAME_TAG, 0, entity.getYRot(partialTicks));
        }
        if (state.nameTagAttachment == null) {
            state.nameTagAttachment = new Vec3(0.0, entity.getBbHeight(), 0.0);
        }
    }
}
