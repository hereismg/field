package com.mg.field.client;

import com.mg.field.FieldMod;
import com.mg.field.client.gui.LensOverlay;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 目镜浮层的鼠标输入。
 *
 * <p>浮层不打开 Screen，所以点击不经过 GUI 系统，必须自己处理。
 * 返回 {@code true} 表示吞掉这次点击（{@code MouseHandler.onButton} 收到 true 会直接 return），
 * {@code false} 表示放行。</p>
 *
 * <p>注意：这个版本里左键上报的按钮编号是 1（不是 0），所以这里不按具体按键过滤，
 * 按下即视为一次点击。</p>
 */
@Mod.EventBusSubscriber(modid = FieldMod.MODID, value = Dist.CLIENT)
public final class LensInputHandler {

    private LensInputHandler() {
    }

    @SubscribeEvent
    public static boolean onMouseButtonPre(InputEvent.MouseButton.Pre event) {
        if (!LensOverlay.isActive()) {
            return false;
        }
        if (event.getAction() == 1) {
            LensOverlay.handleClick();
        }
        // 浮层打开期间吞掉所有鼠标点击：既避免误挖方块，也避免原版在点击路径里重新抓鼠标
        return true;
    }
}
