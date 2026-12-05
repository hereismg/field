package com.mg.field.visual;

import com.mg.field.core.geom.Box;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 方块与客户端可视化之间的桥。
 *
 * <p>BlockEntity 在公共代码里调用这里，服务端默认是空实现；客户端在启动时
 * {@link #install(Sink)} 一个真正的实现。这样 BE 不需要 import 任何客户端类，
 * 也不会在专用服务器上触发客户端类加载。</p>
 */
public final class UnionVisualBridge {

    /** 客户端实现：注册/注销一个方块的区域。 */
    public interface Sink {
        void loaded(Level level, BlockEntity blockEntity, Box region, int color, double edgeThickness);

        void removed(Level level, BlockEntity blockEntity);
    }

    private static final Sink NOOP = new Sink() {
        @Override
        public void loaded(Level level, BlockEntity blockEntity, Box region, int color, double edgeThickness) {
        }

        @Override
        public void removed(Level level, BlockEntity blockEntity) {
        }
    };

    private static volatile Sink sink = NOOP;

    private UnionVisualBridge() {
    }

    /** 客户端启动时安装；传 null 会恢复成空实现。 */
    public static void install(Sink newSink) {
        sink = newSink == null ? NOOP : newSink;
    }

    public static void loaded(Level level, BlockEntity blockEntity, Box region, int color, double edgeThickness) {
        sink.loaded(level, blockEntity, region, color, edgeThickness);
    }

    public static void removed(Level level, BlockEntity blockEntity) {
        sink.removed(level, blockEntity);
    }
}
