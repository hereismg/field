package com.mg.field.client;

import com.mg.field.FieldMod;
import com.mg.field.client.particle.ManaMoteProvider;
import com.mg.field.client.visual.ClientUnionVisuals;
import com.mg.field.client.visual.UnionVisualRenderer;
import com.mg.field.core.geom.Box;
import com.mg.field.registry.FieldBlockEntities;
import com.mg.field.registry.FieldEntities;
import com.mg.field.registry.FieldParticles;
import com.mg.field.visual.UnionVisualBridge;
import net.minecraft.client.model.monster.slime.SmallSulfurCubeModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** 客户端入口：实体渲染器与模型层注册。 */
@Mod.EventBusSubscriber(modid = FieldMod.MODID, value = Dist.CLIENT)
public final class FieldClient {

    private FieldClient() {
    }

    @SubscribeEvent
    public static void onRegisterLayerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        // 铁球暂时化用硫方怪的"小号"模型
        event.registerLayerDefinition(FieldModelLayers.IRON_BALL, SmallSulfurCubeModel::createOuterBodyLayer);
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(FieldBlockEntities.UNION_FRAME.get(), UnionVisualRenderer::new);
    }

    @SubscribeEvent
    public static void onRegisterParticleProviders(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(FieldParticles.MANA_MOTE.get(), ManaMoteProvider::new);
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        EntityRenderers.register(FieldEntities.IRON_BALL.get(), IronBallRenderer::new);
        EntityRenderers.register(FieldEntities.MANA_ORB.get(),
                context -> new ThrownItemRenderer<>(context, 1.0f, true));

        // 方块实体的区域注册转交给客户端聚合层；服务端不会安装这个 sink
        UnionVisualBridge.install(new UnionVisualBridge.Sink() {
            @Override
            public void loaded(Level level, BlockEntity blockEntity, Box region, int color, double edgeThickness) {
                if (!(level instanceof ClientLevel clientLevel)) {
                    return; // 单机里服务端线程也会走到这里，必须挡掉
                }
                // 显式加入全局渲染集合：不依赖 onBlockEntityAdded 的时序
                clientLevel.getGloballyRenderedBlockEntities().add(blockEntity);
                ClientUnionVisuals.register(level, blockEntity.getBlockPos(), region, color, edgeThickness);
            }

            @Override
            public void removed(Level level, BlockEntity blockEntity) {
                if (!(level instanceof ClientLevel clientLevel)) {
                    return;
                }
                clientLevel.getGloballyRenderedBlockEntities().remove(blockEntity);
                ClientUnionVisuals.unregister(level, blockEntity.getBlockPos());
            }
        });

        FieldMod.LOGGER.info("[field] client setup：实体渲染器已注册");
    }
}
