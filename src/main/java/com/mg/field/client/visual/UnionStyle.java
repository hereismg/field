package com.mg.field.client.visual;

import java.util.Objects;

import net.minecraft.core.Direction;

/**
 * 并集可视化的外观参数。
 *
 * @param color              ARGB；没写 alpha 时视为不透明
 * @param edgeThickness      棱柱厚度（世界单位）
 * @param faceAlphaScale     填充面 alpha 相对描边色的比例，0 表示只画线框
 * @param alwaysOnTop        是否穿透地形显示（调试用）
 * @param highlight          要高亮的朝向；null 表示不高亮
 * @param directionalShading 是否按面朝向加明暗（模拟 Ponder 的立体光照）
 */
public record UnionStyle(int color, double edgeThickness, float faceAlphaScale,
                         boolean alwaysOnTop, Direction highlight, boolean directionalShading) {

    /**
     * 默认只看线框：gizmo 的四边形走的是半透明、不写深度的管线，填充面会按深度
     * 排在棱前面把线洗淡，所以默认关掉填充，需要时再 {@link #withFaceAlphaScale(float)}。
     */
    public static final UnionStyle DEFAULT = new UnionStyle(
            0xFF66CCFF, 1.0 / 32.0, 0.0f, false, null, true);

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
        return new UnionStyle(color, edgeThickness, faceAlphaScale, alwaysOnTop, highlight, directionalShading);
    }

    public UnionStyle withEdgeThickness(double edgeThickness) {
        return new UnionStyle(color, edgeThickness, faceAlphaScale, alwaysOnTop, highlight, directionalShading);
    }

    public UnionStyle withFaceAlphaScale(float faceAlphaScale) {
        return new UnionStyle(color, edgeThickness, faceAlphaScale, alwaysOnTop, highlight, directionalShading);
    }

    public UnionStyle withAlwaysOnTop(boolean alwaysOnTop) {
        return new UnionStyle(color, edgeThickness, faceAlphaScale, alwaysOnTop, highlight, directionalShading);
    }

    public UnionStyle withHighlight(Direction highlight) {
        return new UnionStyle(color, edgeThickness, faceAlphaScale, alwaysOnTop, highlight, directionalShading);
    }

    public UnionStyle withDirectionalShading(boolean directionalShading) {
        return new UnionStyle(color, edgeThickness, faceAlphaScale, alwaysOnTop, highlight, directionalShading);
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
                && highlight == style.highlight
                && directionalShading == style.directionalShading;
    }

    @Override
    public int hashCode() {
        return Objects.hash(color, edgeThickness, faceAlphaScale, alwaysOnTop, highlight, directionalShading);
    }
}
