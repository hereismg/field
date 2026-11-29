package com.mg.field.item;

import com.mg.field.entity.IronBall;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Position;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 铁球物品：右键像雪球一样扔出去。
 *
 * <p>实现 {@link ProjectileItem} 之后，发射器也能发射它（默认 {@code DispenseConfig}）。</p>
 */
public class IronBallItem extends Item implements ProjectileItem {

    public IronBallItem(Properties properties) {
        super(properties);
    }

    @Override
    public Projectile asProjectile(Level level, Position pos, ItemStack stack, Direction direction) {
        return new IronBall(level, pos.x(), pos.y(), pos.z(), stack);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        // 不潜行就交给 use() 去投掷
        if (player == null || !player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }

        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Direction face = context.getClickedFace();

        // 方块表面中心
        Vec3 faceCenter = Vec3.atCenterOf(pos)
                .add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
        // 球心沿法线外移一个半径，使球面正好与表面中心重合
        Vec3 ballCenter = faceCenter.add(
                face.getStepX() * IronBall.RADIUS,
                face.getStepY() * IronBall.RADIUS,
                face.getStepZ() * IronBall.RADIUS);

        if (!level.isClientSide()) {
            IronBall ball = new IronBall(level,
                    ballCenter.x, ballCenter.y - IronBall.RADIUS, ballCenter.z,
                    context.getItemInHand());
            ball.setPlaced(true);
            level.addFreshEntity(ball);
            if (!player.getAbilities().instabuild) {
                context.getItemInHand().shrink(1);
            }
            level.playSound(null, ballCenter.x, ballCenter.y, ballCenter.z,
                    SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 0.8f, 1.2f);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.SNOWBALL_THROW, SoundSource.NEUTRAL,
                0.5f, 0.4f / (level.getRandom().nextFloat() * 0.4f + 0.8f));

        if (!level.isClientSide()) {
            IronBall ball = new IronBall(level, player, stack);
            ball.setItem(stack);
            ball.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0f, 1.5f, 1.0f);
            level.addFreshEntity(ball);
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
        }
        return InteractionResult.SUCCESS;
    }
}
