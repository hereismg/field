package com.mg.field.client;

import com.mg.field.FieldMod;
import com.mg.field.client.particle.ManaMoteProvider;
import com.mg.field.registry.FieldEntities;
import com.mg.field.registry.FieldParticles;
import net.minecraft.client.model.monster.slime.SmallSulfurCubeModel;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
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
    public static void onRegisterLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        // 铁球暂时化用硫方怪的"小号"模型
        event.registerLayerDefinition(FieldModelLayers.IRON_BALL, SmallSulfurCubeModel::createOuterBodyLayer);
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
        FieldMod.LOGGER.info("[field] client setup：实体渲染器已注册");
    }
}
