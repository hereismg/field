package com.mg.field.client.gui;

import com.mg.field.config.FieldConfig;
import com.mg.field.core.Vec3f;
import com.mg.field.world.FieldSampler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import java.util.function.DoubleConsumer;

/**
 * 场核心参数页。
 *
 * <p>拖动滑条时只改内存里的静态镜像（{@code FieldConfig.gain} 等），热路径立即读到新值；
 * 关闭页面时才 {@link FieldConfig#save()} 落盘。单机下整合服务器与客户端同进程，两边同时生效。</p>
 */
public class FieldConfigScreen extends Screen {

    private final Screen parent;

    public FieldConfigScreen(Screen parent) {
        super(Component.literal("场核心参数"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int w = 220;
        int x = cx - w / 2;

        addRenderableWidget(new ValueSlider(x, 56, w, 20, "牵引强度",
                FieldConfig.gain, 0.0, 0.2, 0.001, "%.3f", FieldConfig::setGain));

        addRenderableWidget(new ValueSlider(x, 80, w, 20, "覆盖半径",
                FieldConfig.radius, 1, 8, 1, "%.0f", v -> FieldConfig.setRadius((int) Math.round(v))));

        addRenderableWidget(new ValueSlider(x, 104, w, 20, "描边宽度",
                FieldConfig.outlineWidth, 0.02, 5.0, 0.05, "%.2f", FieldConfig::setOutlineWidth));

        addRenderableWidget(new ValueSlider(x, 128, w, 20, "填充透明度",
                FieldConfig.fillAlpha, 0, 255, 5, "%.0f", v -> FieldConfig.setFillAlpha((int) Math.round(v))));

        addRenderableWidget(new ValueSlider(x, 152, w, 20, "箭头密度",
                FieldConfig.arrowDensity, 0.0, 1.0, 0.01, "%.2f", FieldConfig::setArrowDensity));

        addRenderableWidget(Button.builder(debugLabel(), b -> {
            FieldConfig.setShowDebug(!FieldConfig.showDebug);
            b.setMessage(debugLabel());
        }).bounds(x, 176, w, 20).build());

        addRenderableWidget(Button.builder(Component.literal("恢复默认"), b -> {
            FieldConfig.resetToDefaults();
            rebuildWidgets();
        }).bounds(x, 204, 104, 20).build());

        addRenderableWidget(Button.builder(Component.literal("完成"), b -> onClose())
                .bounds(x + w - 104, 204, 104, 20).build());
    }

    private static Component debugLabel() {
        return Component.literal("调试信息: " + (FieldConfig.showDebug ? "开" : "关"));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        graphics.centeredText(this.font, this.title, this.width / 2, 26, 0xFFFFFFFF);
        graphics.centeredText(this.font, Component.literal("修改立即生效，关闭页面时写入配置"),
                this.width / 2, 42, 0xFF8A94A6);

        Player player = Minecraft.getInstance().player;
        if (player != null) {
            FieldSampler.Sample s = FieldSampler.sample(player.level(), player.getX(), player.getY(), player.getZ());
            Vec3f a = s.vector();
            graphics.centeredText(this.font,
                    Component.literal(String.format("此处 A = (%.3f, %.3f)   |A| = %.2f   B = %.2f",
                            a.x(), a.y(), a.length(), s.scalar())),
                    this.width / 2, 232, 0xFF9FD0FF);
        }
    }

    @Override
    public boolean isPauseScreen() {
        // 不暂停：拖着滑条就能看到场的变化
        return false;
    }

    @Override
    public void onClose() {
        FieldConfig.save();
        if (this.minecraft != null) {
            this.minecraft.setScreenAndShow(parent);
        }
    }

    /** 通用滑条：内部 0..1，对外是 min..max 并吸附到 step。 */
    private static final class ValueSlider extends AbstractSliderButton {

        private final String label;
        private final double min;
        private final double max;
        private final double step;
        private final String format;
        private final DoubleConsumer onChange;

        ValueSlider(int x, int y, int w, int h, String label, double current,
                    double min, double max, double step, String format, DoubleConsumer onChange) {
            super(x, y, w, h, Component.empty(), (current - min) / (max - min));
            this.label = label;
            this.min = min;
            this.max = max;
            this.step = step;
            this.format = format;
            this.onChange = onChange;
            updateMessage();
        }

        private double actualValue() {
            double raw = min + this.value * (max - min);
            double snapped = Math.round(raw / step) * step;
            return Math.max(min, Math.min(max, snapped));
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(label + ": " + String.format(format, actualValue())));
        }

        @Override
        protected void applyValue() {
            onChange.accept(actualValue());
        }
    }
}
