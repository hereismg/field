package com.mg.field.visual;

import com.mg.field.registry.FieldBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 只负责“告诉客户端我在这里”的方块实体。
 *
 * <p>不存数据、不发包；区域由方块自己通过 {@link UnionVisualProvider} 计算，
 * 生命周期交给 {@link UnionVisualBridge}（服务端为空实现）。</p>
 */
public class UnionVisualBlockEntity extends BlockEntity {

    public UnionVisualBlockEntity(BlockPos pos, BlockState state) {
        super(FieldBlockEntities.UNION_FRAME.get(), pos, state);
    }

    @Override
    public void setLevel(Level level) {
        super.setLevel(level);
        publish(level);
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        if (level != null) {
            publish(level);
        }
    }

    @Override
    public void setRemoved() {
        if (level != null) {
            UnionVisualBridge.removed(level, worldPosition);
        }
        super.setRemoved();
    }

    private void publish(Level level) {
        if (getBlockState().getBlock() instanceof UnionVisualProvider provider) {
            UnionVisualBridge.loaded(level, worldPosition,
                    provider.visualRegion(level, worldPosition, getBlockState()),
                    provider.visualColor(getBlockState()),
                    provider.visualEdgeThickness(getBlockState()));
        }
    }
}
