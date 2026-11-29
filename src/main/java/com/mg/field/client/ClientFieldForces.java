package com.mg.field.client;

import com.mg.field.FieldMod;
import com.mg.field.world.FieldForces;
import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 客户端侧的场作用。
 *
 * <p>玩家的实际位移由客户端决定，所以本地玩家必须在这里被拽，
 * 否则只能看到服务端发来的动量包、然后被自己的输入立刻覆盖。
 * 客户端手上就有方块数据，采样结果和服务端一致，不需要额外同步。</p>
 */
@Mod.EventBusSubscriber(modid = FieldMod.MODID, value = Dist.CLIENT)
public final class ClientFieldForces {

    private ClientFieldForces() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent.Post event) {
        if (event.player() instanceof LocalPlayer local) {
            FieldForces.apply(local);
        }
    }
}
