package com.mg.field.entity;

import com.mg.field.FieldMod;
import com.mg.field.config.FieldConfig;
import com.mg.field.core.Vec3f;
import com.mg.field.registry.FieldEntities;
import com.mg.field.registry.FieldItems;
import com.mg.field.world.FieldSampler;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 铁球：像雪球一样被扔出去，飞行途中会被场改变方向，砸中生物造成固定伤害。
 *
 * <p>速度的修改必须在 {@code super.tick()} <b>之前</b>，这样本 tick 的位移就带着场的影响，
 * 而不是延迟一 tick 才生效。</p>
 */
public class IronBall extends ThrowableItemProjectile {

    /** 拖尾粒子的颜色（铁灰偏蓝）。 */
    private static final int TRAIL_COLOR = 0x9AA3B2;
    /** 命中爆发的粒子颜色。 */
    private static final int HIT_COLOR = 0xFF9C6B;
    /** 每 tick 允许的最大场加速度（格/tick²），防止大量核心叠加时把球甩飞。 */
    private static final double MAX_ACCEL = 0.12;
    /** 速度上限（格/tick）。超过这个速度看起来就像瞬移，也会穿墙。 */
    private static final double MAX_SPEED = 2.5;
    /** 调试日志次数上限。 */
    private static int debugLogs;

    public IronBall(EntityType<? extends IronBall> type, Level level) {
        super(type, level);
    }

    public IronBall(Level level, LivingEntity owner, ItemStack stack) {
        super(FieldEntities.IRON_BALL.get(), owner, level, stack);
    }

    public IronBall(Level level, double x, double y, double z, ItemStack stack) {
        super(FieldEntities.IRON_BALL.get(), x, y, z, level, stack);
    }

    @Override
    protected Item getDefaultItem() {
        return FieldItems.IRON_BALL.get();
    }

    @Override
    public void tick() {
        // 双端都施力：只在服务端施力的话，客户端会按旧速度外推，
        // 等 10 tick 后的位置修正一到就是"瞬移"。
        applyFieldForce();
        clampSpeed();
        super.tick();

        // 拖尾：客户端本地粒子，位置更连续
        if (level().isClientSide() && tickCount > 1) {
            level().addParticle(new DustParticleOptions(TRAIL_COLOR, 0.6f),
                    getX(), getY(), getZ(), 0.0, 0.0, 0.0);
        }
    }

    private void applyFieldForce() {
        Vec3f a = FieldSampler.vectorAt(level(), getX(), getY(), getZ());
        if (a.isZero()) {
            return;
        }
        double k = FieldConfig.ironBallFieldInfluence;
        Vec3 force = new Vec3(a.x() * k, a.y() * k, a.z() * k);
        double magnitude = force.length();
        if (magnitude > MAX_ACCEL) {
            force = force.scale(MAX_ACCEL / magnitude);
        }
        setDeltaMovement(getDeltaMovement().add(force));

        if (!level().isClientSide() && debugLogs < 5 && tickCount % 5 == 0) {
            debugLogs++;
            FieldMod.LOGGER.info("[field] 铁球场力: |A|={} 加速度={} 速度={}",
                    String.format("%.3f", a.length()),
                    String.format("%.3f", force.length()),
                    String.format("%.3f", getDeltaMovement().length()));
        }
    }

    private void clampSpeed() {
        Vec3 motion = getDeltaMovement();
        double speed = motion.length();
        if (speed > MAX_SPEED) {
            setDeltaMovement(motion.scale(MAX_SPEED / speed));
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (level().isClientSide()) {
            return;
        }
        Entity target = result.getEntity();
        target.hurt(damageSources().thrown(this, getOwner()), (float) FieldConfig.ironBallDamage);
        level().playSound(null, getX(), getY(), getZ(),
                SoundEvents.ANVIL_LAND, SoundSource.NEUTRAL, 0.6f, 1.4f);
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (level().isClientSide()) {
            return;
        }
        burst();
        // 命中任何东西都直接消失
        discard();
    }

    private void burst() {
        if (level() instanceof ServerLevel server) {
            server.sendParticles(new DustParticleOptions(HIT_COLOR, 1.0f),
                    getX(), getY(), getZ(), 18, 0.18, 0.18, 0.18, 0.05);
        }
        level().playSound(null, getX(), getY(), getZ(),
                SoundEvents.STONE_BREAK, SoundSource.NEUTRAL, 0.7f, 1.3f);
    }
}
