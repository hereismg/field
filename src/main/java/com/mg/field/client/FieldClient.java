package com.mg.field.client;

import com.mg.field.FieldMod;
import com.mg.field.registry.FieldEntities;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** 客户端入口：实体渲染器注册。 */
@Mod.EventBusSubscriber(modid = FieldMod.MODID, value = Dist.CLIENT)
public final class FieldClient {

    private FieldClient() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        // 铁球用物品图标做 billboard，和雪球/鸡蛋一致，不需要额外模型
        EntityRenderers.register(FieldEntities.IRON_BALL.get(),
                context -> new ThrownItemRenderer<>(context, 1.0f, false));
        FieldMod.LOGGER.info("[field] client setup：实体渲染器已注册");
    }
}
