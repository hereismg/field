package com.mg.field.client.gui;

import com.mg.field.config.FieldClientConfig;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * 目镜设置浮层（不打开 Screen 的版本）。
 *
 * <p>按住 Alt 时手动释放鼠标：光标可见、视角锁住，但键盘始终归游戏，
 * 所以 WASD 照常驱动玩家。面板用 HUD 层绘制，点击由
 * {@code InputEvent.MouseButton.Pre} 处理。</p>
 */
public final class LensOverlay {

    private static final int PANEL_W = 180;
    private static final int ROW_H = 24;
    private static final int ROWS = 4;
    private static final int PANEL_H = 20 + ROWS * ROW_H + 8;

    private static boolean active;

    private LensOverlay() {
    }

    /** 只有在游戏内、且没有别的界面打开时才算激活（主菜单/背包里一律视为关闭）。 */
    public static boolean isActive() {
        if (!active) {
            return false;
        }
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.player != null && minecraft.gui.screen() == null;
    }

    public static void open() {
        if (active) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.gui.screen() != null) {
            return;
        }
        active = true;
        minecraft.mouseHandler.releaseMouse();
    }

    /**
     * 每 tick 维持"鼠标未捕获"的状态：
     * 原版在某些点击路径里会重新 grabMouse，打开了别的界面也要自动收起。
     */
    public static void keepReleased() {
        if (!active) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gui.screen() != null) {
            close();
            return;
        }
        if (minecraft.mouseHandler.isMouseGrabbed()) {
            minecraft.mouseHandler.releaseMouse();
        }
    }

    public static void close() {
        if (!active) {
            return;
        }
        active = false;
        FieldClientConfig.save();
        Minecraft minecraft = Minecraft.getInstance();
        // 只在游戏内、且没有别的界面时重新抓鼠标；主菜单里抓鼠标会让光标消失
        if (minecraft.player != null && minecraft.gui.screen() == null) {
            minecraft.mouseHandler.grabMouse();
        }
    }

    // ------------------------------------------------------------------ 绘制

    public static void render(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        if (!active) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }

        int x = panelX(minecraft);
        int y = panelY(minecraft);
        graphics.fill(x, y, x + PANEL_W, y + PANEL_H, 0xC8101018);
        graphics.centeredText(minecraft.font, Component.literal("目镜设置"),
                x + PANEL_W / 2, y + 6, 0xFFFFFFFF);

        int mouseX = (int) mouseX(minecraft);
        int mouseY = (int) mouseY(minecraft);
        row(graphics, minecraft, x, y + 20, 0, "线框", FieldClientConfig.frame, mouseX, mouseY);
        row(graphics, minecraft, x, y + 20 + ROW_H, 1, "填充面", FieldClientConfig.faces, mouseX, mouseY);
        row(graphics, minecraft, x, y + 20 + ROW_H * 2, 2, "箭头", FieldClientConfig.arrows, mouseX, mouseY);
        row(graphics, minecraft, x, y + 20 + ROW_H * 3, 3, "穿透方块", FieldClientConfig.throughBlocks, mouseX, mouseY);
    }

    private static void row(GuiGraphicsExtractor graphics, Minecraft minecraft, int panelX, int y, int index,
                            String label, boolean value, int mouseX, int mouseY) {
        int x = panelX + 10;
        int w = PANEL_W - 20;
        boolean hovered = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + ROW_H - 4;
        graphics.fill(x, y, x + w, y + ROW_H - 4, hovered ? 0x66FFFFFF : 0x40FFFFFF);
        Component text = Component.literal(label + "： " + (value ? "开" : "关"));
        graphics.centeredText(minecraft.font, text, x + w / 2, y + 4, value ? 0xFFB8FFB8 : 0xFF909098);
    }

    /** 光标在 GUI 缩放坐标系下的位置（xpos() 是原始像素，不能直接用）。 */
    public static double mouseX(Minecraft minecraft) {
        return minecraft.mouseHandler.getScaledXPos(minecraft.getWindow());
    }

    public static double mouseY(Minecraft minecraft) {
        return minecraft.mouseHandler.getScaledYPos(minecraft.getWindow());
    }

    private static int panelX(Minecraft minecraft) {
        return (minecraft.getWindow().getGuiScaledWidth() - PANEL_W) / 2;
    }

    private static int panelY(Minecraft minecraft) {
        return (minecraft.getWindow().getGuiScaledHeight() - PANEL_H) / 2;
    }

    // ------------------------------------------------------------------ 输入

    /** @return 是否点到了面板里的某一行 */
    public static boolean handleClick() {
        Minecraft minecraft = Minecraft.getInstance();
        double mouseX = mouseX(minecraft);
        double mouseY = mouseY(minecraft);
        int x = panelX(minecraft) + 10;
        int w = PANEL_W - 20;
        int top = panelY(minecraft) + 20;

        if (mouseX < x || mouseX >= x + w) {
            return false;
        }
        for (int i = 0; i < ROWS; i++) {
            int y = top + i * ROW_H;
            if (mouseY < y || mouseY >= y + ROW_H - 4) {
                continue;
            }
            switch (i) {
                case 0 -> FieldClientConfig.setFrame(!FieldClientConfig.frame);
                case 1 -> FieldClientConfig.setFaces(!FieldClientConfig.faces);
                case 2 -> FieldClientConfig.setArrows(!FieldClientConfig.arrows);
                default -> FieldClientConfig.setThroughBlocks(!FieldClientConfig.throughBlocks);
            }
            return true;
        }
        return false;
    }
}
