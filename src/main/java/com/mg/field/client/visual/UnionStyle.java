package com.mg.field.client.visual;

import java.util.Objects;

import net.minecraft.core.Direction;

/**
 * 并集可视化的外观参数。
 *
 * @param color          ARGB；没写 alpha 时视为不透明
 * @param edgeThickness  棱柱厚度（世界单位）
 * @param faceAlphaScale 填充面 alpha 相对描边色的比例，0 表示只画线框
 * @param alwaysOnTop    是否穿透地形显示（调试用）
 * @param highlight      要高亮的朝向；null 表示不高亮
 */
public record UnionStyle(int color, double edgeThickness, float faceAlphaScale,
                         boolean alwaysOnTop, Direction highlight) {

    public static final UnionStyle DEFAULT = new UnionStyle(0xFF66CCFF, 1.0 / 32.0, 0.28f, false, null);

    public UnionStyle {
        if ((color >>> 24) == 0) {
            color |= 0xFF000000;
        }
        if (!(edgeThickness > 0)) {
            throw new IllegalArgumentException("edgeThickness must be > 0: " + edgeThickness);
        }
        faceAlphaScale = Math.max(0.0f, Math.min(1.0f, faceAlphaScale));
    }

    public UnionStyle withColor(int color) {
        return new UnionStyle(color, edgeThickness, faceAlphaScale, alwaysOnTop, highlight);
    }

    public UnionStyle withEdgeThickness(double edgeThickness) {
        return new UnionStyle(color, edgeThickness, faceAlphaScale, alwaysOnTop, highlight);
    }

    public UnionStyle withFaceAlphaScale(float faceAlphaScale) {
        return new UnionStyle(color, edgeThickness, faceAlphaScale, alwaysOnTop, highlight);
    }

    public UnionStyle withAlwaysOnTop(boolean alwaysOnTop) {
        return new UnionStyle(color, edgeThickness, faceAlphaScale, alwaysOnTop, highlight);
    }

    public UnionStyle withHighlight(Direction highlight) {
        return new UnionStyle(color, edgeThickness, faceAlphaScale, alwaysOnTop, highlight);
    }

    /** 只画线框，不填充面（最接近 Ponder 默认的观感）。 */
    public UnionStyle wireframeOnly() {
        return withFaceAlphaScale(0.0f);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof UnionStyle style
                && color == style.color
                && Double.compare(edgeThickness, style.edgeThickness) == 0
                && Float.compare(faceAlphaScale, style.faceAlphaScale) == 0
                && alwaysOnTop == style.alwaysOnTop
                && highlight == style.highlight;
    }

    @Override
    public int hashCode() {
        return Objects.hash(color, edgeThickness, faceAlphaScale, alwaysOnTop, highlight);
    }
}
