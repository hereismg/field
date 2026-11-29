package com.mg.field.registry;

import com.mg.field.core.FieldKind;
import net.minecraft.world.level.block.Block;

/**
 * 有场效应的方块：一个方块实例绑定一种 {@link FieldKind}。
 *
 * <p>没有 BlockEntity——种类是注册时固定的，不需要 NBT，也不需要每 tick 逻辑，
 * 场由 {@code FieldSampler} 在采样时按坐标现算。</p>
 */
public class FieldBlock extends Block {

    private final FieldKind kind;

    public FieldBlock(FieldKind kind, Properties properties) {
        super(properties);
        this.kind = kind;
    }

    public FieldKind kind() {
        return kind;
    }
}
