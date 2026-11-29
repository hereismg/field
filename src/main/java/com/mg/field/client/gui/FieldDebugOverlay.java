package com.mg.field.client.gui;

import com.mg.field.FieldMod;
import com.mg.field.config.FieldConfig;
import com.mg.field.core.Vec3f;
import com.mg.field.world.FieldSampler;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.AddGuiOverlayLayersEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 左上角的调试读数：随时显示玩家脚下的 A / B。
 *
 * <p>由配置项 {@code showDebug} 控制开关，配置页里可以切。</p>
 */
@Mod.EventBusSubscriber(modid = FieldMod.MODID, value = Dist.CLIENT)
public final class FieldDebugOverlay {

    private static final Identifier LAYER = Identifier.fromNamespaceAndPath(FieldMod.MODID, "debug_hud");
    private static final Identifier LENS_LAYER = Identifier.fromNamespaceAndPath(FieldMod.MODID, "lens_overlay");

    private FieldDebugOverlay() {
    }

    @SubscribeEvent
    public static void onAddLayers(AddGuiOverlayLayersEvent event) {
        event.getLayeredDraw().addWithCondition(
                LAYER,
                FieldDebugOverlay::render,
                () -> FieldConfig.showDebug);

        event.getLayeredDraw().addWithCondition(
                LENS_LAYER,
                LensOverlay::render,
                LensOverlay::isActive);
    }

    private static void render(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            return;
        }
        FieldSampler.Sample sample = FieldSampler.sample(
                minecraft.level,
                minecraft.player.getX(),
                minecraft.player.getY(),
                minecraft.player.getZ());
        Vec3f a = sample.vector();
        graphics.text(minecraft.font,
                Component.literal(String.format("A = (%.2f, %.2f)   |A| = %.2f   B = %.2f",
                        a.x(), a.y(), a.length(), sample.scalar())),
                6, 6, 0xFFFFFFFF);
    }
}
