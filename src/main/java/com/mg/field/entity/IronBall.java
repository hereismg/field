package com.mg.field.entity;

import com.mg.field.FieldMod;
import com.mg.field.config.FieldParams;
import com.mg.field.core.Vec3f;
import com.mg.field.registry.FieldEntities;
import com.mg.field.registry.FieldItems;
import com.mg.field.world.FieldSampler;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 铁球：既可以扔出去打人，也可以（潜行右键方块）<b>放置</b>成实体。
 *
 * <p>放置态有重力、有阻力、可以被玩家推开、可以被左键击飞；被场加速后
 * 撞到生物按长矛的动能公式结算伤害：{@code floor(速度 × 系数)}。</p>
 */
public class IronBall extends ThrowableItemProjectile {

    private static final int TRAIL_COLOR = 0x9AA3B2;
    private static final int HIT_COLOR = 0xFF9C6B;
    private static final double MAX_ACCEL = 0.12;
    private static final double MAX_SPEED = 2.5;
    public static final double RADIUS = 0.25;
    /** 被左键击打时获得的速度（格/tick）。 */
    private static final double HIT_KNOCKBACK = 0.8;
    /** 放置态重力加速度（格/tick²）。 */
    private static final double PLACED_GRAVITY = 0.04;
    /** 放置态空气阻力。 */
    private static final double PLACED_DRAG = 0.98;
    /** 落地后的地面摩擦。 */
    private static final double GROUND_FRICTION = 0.9; // 已迁到数据包，占位保留
    /** 被玩家身体挤压时每 tick 获得的推速。 */
    private static final double PLAYER_PUSH = 0.08;
    private static int debugLogs;
    private static int placedDebugLogs;

    /** 放置态必须同步到客户端，否则客户端射线打不中它。 */
    private static final EntityDataAccessor<Boolean> DATA_PLACED =
            SynchedEntityData.defineId(IronBall.class, EntityDataSerializers.BOOLEAN);

    /** 命中之后的淡出剩余 tick 数。0 表示正常飞行；&gt;0 表示正在消失。 */
    private static final EntityDataAccessor<Integer> DATA_FADE_REMAINING =
            SynchedEntityData.defineId(IronBall.class, EntityDataSerializers.INT);

    /** 消失过程持续多少 tick（20 = 1 秒）。 */
    public static final int FADE_TICKS = 20;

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
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PLACED, false);
        builder.define(DATA_FADE_REMAINING, 0);
    }

    /** 是否处于命中后的淡出阶段：模型不再绘制，但轨迹还会继续渲染一小段时间。 */
    public boolean isFading() {
        return entityData.get(DATA_FADE_REMAINING) > 0;
    }

    /** 剩余淡出比例：正常状态为 1，淡出过程中从 1 递减到 0。 */
    public float fadeProgress() {
        int remaining = entityData.get(DATA_FADE_REMAINING);
        return remaining <= 0 ? 1.0f : remaining / (float) FADE_TICKS;
    }

    /**
     * 开始淡出，而不是立刻 {@code discard()}。
     *
     * <p>轨迹的渲染挂在实体渲染器上，实体一没就什么都画不出来了。所以命中后先把
     * 实体保留 {@link #FADE_TICKS} tick：这段时间里它不参与物理、不可交互，
     * 渲染器只画轨迹并逐渐变透明，结束后再真正移除。</p>
     */
    private void startFade() {
        if (isFading()) {
            return;
        }
        entityData.set(DATA_FADE_REMAINING, FADE_TICKS);
        setNoGravity(true);
        setDeltaMovement(Vec3.ZERO);
    }

    public boolean isPlaced() {
        return entityData.get(DATA_PLACED);
    }

    public void setPlaced(boolean value) {
        entityData.set(DATA_PLACED, value);
        // 放置态同样受重力，只是刚放下时是静止的
        setNoGravity(false);
        if (value) {
            setDeltaMovement(Vec3.ZERO);
        }
    }

    // ------------------------------------------------------------------ 物理

    @Override
    public void tick() {
        if (isFading()) {
            fadingTick();
            return;
        }
        if (isPlaced()) {
            placedTick();
            return;
        }
        applyFieldForce();
        clampSpeed();
        super.tick();

        if (level().isClientSide() && tickCount > 1) {
            level().addParticle(new DustParticleOptions(TRAIL_COLOR, 0.6f),
                    getX(), getY(), getZ(), 0.0, 0.0, 0.0);
        }
    }

    /**
     * 淡出阶段：不参与物理、不再触发碰撞，只推进倒计时。
     *
     * <p>倒计时只在服务端推进，客户端靠同步值渲染——两端各自倒计时会提前把实体删掉，
     * 光柱尾巴就会闪一下。</p>
     */
    private void fadingTick() {
        if (level().isClientSide()) {
            return;
        }
        int remaining = entityData.get(DATA_FADE_REMAINING);
        if (remaining <= 1) {
            discard();
        } else {
            entityData.set(DATA_FADE_REMAINING, remaining - 1);
        }
    }

    /**
     * 放置态走标准实体移动：重力 + 阻力 + 碰撞。
     *
     * <p>不能用 {@link ThrowableItemProjectile#tick()}：它在移动前先做一次射线检测，
     * 贴地时每 tick 都命中脚下方块，然后把位置钉回碰撞点，横向速度也会一起被吃掉。</p>
     */
    private void placedTick() {
        baseTick();
        applyFieldForce();
        if (!level().isClientSide()) {
            pushAwayFromPlayers();
            damageTouchedEntities();
        }
        clampSpeed();

        setDeltaMovement(getDeltaMovement().add(0.0, -PLACED_GRAVITY, 0.0).scale(PLACED_DRAG));
        move(MoverType.SELF, getDeltaMovement());

        if (!level().isClientSide() && placedDebugLogs < 20 && tickCount % 20 == 0) {
            placedDebugLogs++;
            FieldMod.LOGGER.info("[field] 放置球 tick: pos=({},{},{}) delta=({},{},{}) onGround={}",
                    String.format("%.2f", getX()), String.format("%.2f", getY()), String.format("%.2f", getZ()),
                    String.format("%.3f", getDeltaMovement().x),
                    String.format("%.3f", getDeltaMovement().y),
                    String.format("%.3f", getDeltaMovement().z), onGround());
        }

        Vec3 motion = getDeltaMovement();
        if (onGround()) {
            setDeltaMovement(motion.x * FieldParams.ironBall.groundFriction(), 0.0, motion.z * FieldParams.ironBall.groundFriction());
        }
    }

    /** 有速度地撞到生物时按动能结算伤害。 */
    private void damageTouchedEntities() {
        double speed = getDeltaMovement().length();
        if (speed < FieldParams.ironBall.minImpactSpeed()) {
            return;
        }
        float damage = damageFor(speed);
        if (damage <= 0) {
            return;
        }
        for (Entity target : level().getEntities(this, getBoundingBox().inflate(0.05))) {
            if (target instanceof LivingEntity living && !target.isSpectator()) {
                living.hurt(damageSources().thrown(this, getOwner()), damage);
                setDeltaMovement(getDeltaMovement().scale(-0.4));
                burst();
                break;
            }
        }
    }

    /** 玩家碰到球时把它挤开（服务端结算）。 */
    private void pushAwayFromPlayers() {
        for (Player player : level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(0.05))) {
            Vec3 diff = position().subtract(player.position());
            double horizontal = Math.hypot(diff.x, diff.z);
            if (horizontal < 1.0E-3) {
                continue;
            }
            setDeltaMovement(getDeltaMovement().add(
                    diff.x / horizontal * PLAYER_PUSH, 0.0, diff.z / horizontal * PLAYER_PUSH));
        }
    }

    private void applyFieldForce() {
        Vec3f a = FieldSampler.vectorAt(level(), getX(), getY(), getZ());
        if (a.isZero()) {
            return;
        }
        double k = FieldParams.ironBall.fieldInfluence();
        Vec3 force = new Vec3(a.x() * k, a.y() * k, a.z() * k);
        double magnitude = force.length();
        double maxAccel = FieldParams.ironBall.maxAccel();
        if (maxAccel > 0 && magnitude > maxAccel) {
            force = force.scale(maxAccel / magnitude);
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
        double maxSpeed = FieldParams.ironBall.maxSpeed();
        if (maxSpeed > 0 && speed > maxSpeed) {
            setDeltaMovement(motion.scale(maxSpeed / speed));
        }
    }

    // ------------------------------------------------------------------ 交互

    /** 放置态参与实体碰撞，可以被踩。 */
    @Override
    public boolean canBeCollidedWith(Entity other) {
        return isPlaced();
    }

    /** 参照 AbstractBoat.canVehicleCollide：对方可碰撞或可推动，且不是同车乘客。 */
    @Override
    public boolean canCollideWith(Entity other) {
        if (!isPlaced()) {
            return false;
        }
        return (other.canBeCollidedWith(this) || other.isPushable())
                && !isPassengerOfSameVehicle(other);
    }

    /** 放置态可以被玩家推开。 */
    @Override
    public boolean isPushable() {
        return isPlaced();
    }

    @Override
    public void push(Vec3 vec) {
        if (isPlaced()) {
            super.push(vec);
        }
    }

    @Override
    public void push(Entity entity) {
        if (isPlaced()) {
            super.push(entity);
        }
    }

    /** 放置态可以被左键打中（客户端射线也要能命中）。 */
    @Override
    public boolean isPickable() {
        return isPlaced();
    }

    /** 原版给可拾取弹射物留了 1 格容差，会导致准星偏一点也能打中；放置态不需要。 */
    @Override
    public float getPickRadius() {
        return isPlaced() ? 0.0F : super.getPickRadius();
    }

    /** 潜行右键把它捡起来。 */
    @Override
    public net.minecraft.world.InteractionResult interact(Player player,
                                                           net.minecraft.world.InteractionHand hand,
                                                           Vec3 location) {
        if (!isPlaced() || level().isClientSide() || !player.isShiftKeyDown()) {
            return net.minecraft.world.InteractionResult.PASS;
        }
        ItemStack stack = new ItemStack(FieldItems.IRON_BALL.get());
        if (!player.getInventory().add(stack)) {
            level().addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(level(), getX(), getY() + 0.5, getZ(), stack));
        }
        level().playSound(null, getX(), getY(), getZ(),
                SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.6f, 1.4f);
        discard();
        return net.minecraft.world.InteractionResult.SUCCESS;
    }

    /** 被玩家左键击打时，沿玩家→球的方向被推开。 */
    @Override
    public boolean hurtServer(ServerLevel serverLevel,
                              net.minecraft.world.damagesource.DamageSource source, float amount) {
        if (!isPlaced()) {
            return false;
        }
        Entity attacker = source.getEntity();
        Vec3 dir = attacker != null
                ? position().subtract(attacker.position())
                : getDeltaMovement().reverse();
        if (dir.lengthSqr() < 1.0E-4) {
            dir = new Vec3(0.0, 1.0, 0.0);
        }
        setDeltaMovement(dir.normalize().scale(HIT_KNOCKBACK));
        FieldMod.LOGGER.info("[field] 放置球被击打: dir=({},{},{}) 速度={}",
                String.format("%.2f", dir.x), String.format("%.2f", dir.y), String.format("%.2f", dir.z),
                String.format("%.2f", getDeltaMovement().length()));
        level().playSound(null, getX(), getY(), getZ(),
                SoundEvents.STONE_HIT, SoundSource.NEUTRAL, 0.8f, 1.2f);
        return true;
    }

    // ------------------------------------------------------------------ 命中

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (level().isClientSide()) {
            return;
        }
        Entity target = result.getEntity();
        if (isPlaced()) {
            double speed = getDeltaMovement().length();
            if (speed >= FieldParams.ironBall.minImpactSpeed()) {
                float damage = damageFor(speed);
                if (damage > 0) {
                    target.hurt(damageSources().thrown(this, getOwner()), damage);
                }
            }
            setDeltaMovement(getDeltaMovement().scale(-0.4));
            burst();
            return;
        }
        target.hurt(damageSources().thrown(this, getOwner()), damageFor(getDeltaMovement().length()));
        level().playSound(null, getX(), getY(), getZ(),
                SoundEvents.ANVIL_LAND, SoundSource.NEUTRAL, 0.6f, 1.4f);
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (level().isClientSide()) {
            return;
        }
        if (isPlaced()) {
            // 不要再手动清零速度：贴地时这个分支每 tick 都会触发，
            // 会把左键/推挤给的速度直接抹掉。垂直方向由原版碰撞解算。
            if (result.getType() == HitResult.Type.BLOCK
                    && getDeltaMovement().length() > 0.5) {
                burst();
            }
            return;
        }
        burst();
        // 不立刻移除：留一小段时间让轨迹光柱逐渐淡出（见 startFade）
        startFade();
    }

    /**
     * 撞击伤害：基础伤害 + floor(速度 × 系数)，速度越快越疼。
     *
     * <p>参考长矛的动能结算，把「基础攻击力」换成了配置里的固定基础伤害。</p>
     */
    private static float damageFor(double speed) {
        float base = (float) FieldParams.ironBall.baseDamage();
        float fromSpeed = (float) Math.floor(Math.max(0.0, speed) * FieldParams.ironBall.impactMultiplier());
        return base + fromSpeed;
    }

    private void burst() {
        if (level() instanceof ServerLevel server) {
            server.sendParticles(new DustParticleOptions(HIT_COLOR, 1.0f),
                    getX(), getY(), getZ(), 18, 0.18, 0.18, 0.18, 0.05);
        }
        level().playSound(null, getX(), getY(), getZ(),
                SoundEvents.STONE_BREAK, SoundSource.NEUTRAL, 0.7f, 1.3f);
    }

    // ------------------------------------------------------------------ 存档

    @Override
    public void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Placed", isPlaced());
    }

    @Override
    public void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        super.readAdditionalSaveData(input);
        setPlaced(input.getBooleanOr("Placed", false));
    }
}
