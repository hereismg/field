package com.mg.field.visual;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 自带 Union 线框的方块基类。
 *
 * <p>子类只需要提供方块属性；想改区域/颜色/线宽，覆盖
 * {@link UnionVisualProvider} 的默认方法即可。</p>
 */
public class UnionVisualBlock extends Block implements EntityBlock, UnionVisualProvider {

    public UnionVisualBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new UnionVisualBlockEntity(pos, state);
    }
}
