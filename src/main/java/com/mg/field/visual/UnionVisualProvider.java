package com.mg.field.visual;

import com.mg.field.core.geom.Box;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 方块侧的“我可以被可视化”契约。
 *
 * <p>任何方块实现这个接口，并从 {@code newBlockEntity} 返回
 * {@link UnionVisualBlockEntity}，就自动获得 Union 线框效果；渲染层完全通用。</p>
 *
 * <p>默认区域是**以方块为中心、边长 9 的立方体**，即 {@code [x-4, x+5]}。</p>
 */
public interface UnionVisualProvider {

    /** 默认线框边长（格）。 */
    double DEFAULT_SIZE = 9.0;

    /** 默认颜色。 */
    int DEFAULT_COLOR = 0xFF66CCFF;

    /** 默认线宽（世界单位）。 */
    double DEFAULT_EDGE_THICKNESS = 1.0 / 32.0;

    /** 这个方块贡献给并集的可视化区域。 */
    default Box visualRegion(Level level, BlockPos pos, BlockState state) {
        return Box.centered(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, DEFAULT_SIZE);
    }

    /** 这个方块的颜色；并集整体使用区域列表里第一个方块的颜色。 */
    default int visualColor(BlockState state) {
        return DEFAULT_COLOR;
    }

    /** 棱柱厚度（世界单位）。 */
    default double visualEdgeThickness(BlockState state) {
        return DEFAULT_EDGE_THICKNESS;
    }
}
