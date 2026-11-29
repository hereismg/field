package com.mg.field.client;

import com.mg.field.FieldMod;
import com.mg.field.client.gui.FieldConfigScreen;
import com.mg.field.client.gui.LensOverlay;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 按键：O 打开场核心配置页；按住 Alt 打开目镜浮层（可在「按键设置 → 杂项」里改 O）。
 */
@Mod.EventBusSubscriber(modid = FieldMod.MODID, value = Dist.CLIENT)
public final class FieldKeybinds {

    public static final KeyMapping OPEN_CONFIG = new KeyMapping(
            "key.field.open_config",
            InputConstants.Type.KEYBOARD,
            InputConstants.KEY_O,
            KeyMapping.Category.MISC);

    private FieldKeybinds() {
    }

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(OPEN_CONFIG);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        while (OPEN_CONFIG.consumeClick()) {
            minecraft.setScreenAndShow(new FieldConfigScreen(null));
        }

        if (minecraft.player == null) {
            // 主菜单/加载界面：确保浮层状态被清掉，否则鼠标点击会被它吞掉
            LensOverlay.close();
            return;
        }

        boolean alt = InputConstants.isKeyDown(InputConstants.KEY_LALT)
                || InputConstants.isKeyDown(InputConstants.KEY_RALT);
        if (alt) {
            LensOverlay.open();
            LensOverlay.keepReleased();
        } else {
            LensOverlay.close();
        }
    }
}
