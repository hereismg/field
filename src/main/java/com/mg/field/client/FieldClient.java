package com.mg.field.client;

import com.mg.field.FieldMod;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * 客户端入口。M0 只打印一行日志；箭头可视化在 M3。
 */
@Mod.EventBusSubscriber(modid = FieldMod.MODID, value = Dist.CLIENT)
public final class FieldClient {

    private FieldClient() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        FieldMod.LOGGER.info("[field] client setup（场可视化留给 M3）");
    }
}
