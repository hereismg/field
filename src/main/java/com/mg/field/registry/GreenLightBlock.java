package com.mg.field.registry;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 绿光方块：复用红石火把的光效技巧。
 *
 * <p>视觉上分三层，与原版红石火把完全一致：</p>
 * <ul>
 *   <li>模型：绿宝石块本体 + 一圈略微外扩的“光环”四边形；</li>
 *   <li>着色：{@code ambientocclusion: false} + {@code shade_direction_override: "up"}，
 *       所有面亮度一致、没有阴影；</li>
 *   <li>粒子：每 tick 在方块表面生成绿色尘粒。</li>
 * </ul>
 */
public class GreenLightBlock extends Block {

    /** 光环粒子颜色（绿宝石绿）。 */
    private static final int PARTICLE_COLOR = 0x4BFF94;
    private static final float PARTICLE_SCALE = 0.9f;

    public GreenLightBlock(Properties properties) {
        super(properties);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        // 每 tick 两个粒子，随机分布在方块表面附近
        for (int i = 0; i < 2; i++) {
            double x = pos.getX() + random.nextDouble();
            double y = pos.getY() + random.nextDouble();
            double z = pos.getZ() + random.nextDouble();
            level.addParticle(new DustParticleOptions(PARTICLE_COLOR, PARTICLE_SCALE),
                    x, y, z, 0.0, 0.0, 0.0);
        }
    }
}
