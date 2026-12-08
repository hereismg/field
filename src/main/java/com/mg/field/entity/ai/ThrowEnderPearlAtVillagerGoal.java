package com.mg.field.entity.ai;

import com.mg.field.FieldMod;
import java.util.EnumSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/**
 * 当前锁定的目标是村民、距离在 4–12 格、有视线、主手有末影珍珠时，朝村民扔一颗珍珠把自己传送过去。
 *
 * <p>传送交给原版：{@link ThrownEnderpearl#onHit} 对非玩家 owner 也会执行
 * {@code owner.teleport(oldPosition)}。这个 goal 只负责瞄准、消耗珍珠和发射。</p>
 *
 * <p>目标由 {@code NearestAttackableTargetGoal} 选定（存在 {@code mob.getTarget()} 里），
 * 所以扔完之后近战 goal 会接着用同一个目标；太近（&lt; 4 格）时直接交给近战，不浪费珍珠。</p>
 */
public class ThrowEnderPearlAtVillagerGoal extends Goal {

    /** 两次投掷之间的冷却。 */
    private static final int COOLDOWN_TICKS = 100;
    /** 比这更近就不扔了，交给近战。 */
    private static final double MIN_THROW_DISTANCE = 4.0;
    /** 珍珠重力（ThrowableProjectile 默认 0.03 格/tick²），用来补偿下坠。 */
    private static final double PEARL_GRAVITY = 0.03;
    /** 日志上限，避免刷屏。 */
    private static final int MAX_LOGS = 5;
    private static int throwLogs;

    private final Mob mob;
    private final float power;
    private final double range;
    private @Nullable Villager target;
    private long nextThrowTick;

    public ThrowEnderPearlAtVillagerGoal(Mob mob, float power, double range) {
        this.mob = mob;
        this.power = power;
        this.range = range;
        this.setFlags(EnumSet.of(Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!(this.mob.level() instanceof ServerLevel level)) {
            return false;
        }
        if (level.getGameTime() < this.nextThrowTick) {
            return false;
        }
        if (!this.mob.getMainHandItem().is(Items.ENDER_PEARL)) {
            return false;
        }
        if (!(this.mob.getTarget() instanceof Villager villager) || !villager.isAlive()) {
            return false;
        }

        double distanceSqr = this.mob.distanceToSqr(villager);
        if (distanceSqr < MIN_THROW_DISTANCE * MIN_THROW_DISTANCE || distanceSqr > this.range * this.range) {
            return false;
        }
        if (!this.mob.getSensing().hasLineOfSight(villager)) {
            return false;
        }

        this.target = villager;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        // 一次性动作：start() 里扔完就结束，近战 goal 接着处理
        return false;
    }

    @Override
    public void start() {
        if (!(this.mob.level() instanceof ServerLevel level) || this.target == null) {
            return;
        }
        Villager villager = this.target;

        // 朝村民看，至少看起来是"对着他扔"
        this.mob.getLookControl().setLookAt(villager, 30.0F, 30.0F);

        ItemStack held = this.mob.getMainHandItem();
        if (!held.is(Items.ENDER_PEARL)) {
            return;
        }

        // 珍珠实体需要一份 ItemStack（用于渲染/附魔），先复制再消耗手上的
        ItemStack projectileStack = held.copyWithCount(1);
        held.consume(1, this.mob);

        level.playSound(null, this.mob.getX(), this.mob.getY(), this.mob.getZ(),
                SoundEvents.ENDER_PEARL_THROW, SoundSource.NEUTRAL,
                0.5F, 0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));

        // 原版发射器要的是"方向向量"（target - shooter），不是目标坐标。
        // 竖直方向额外抬高 0.5*g*t^2，补偿珍珠飞行期间的下坠。
        double dx = villager.getX() - this.mob.getX();
        double dz = villager.getZ() - this.mob.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        double flightTicks = horizontal / Math.max(0.01F, this.power);
        double drop = 0.5 * PEARL_GRAVITY * flightTicks * flightTicks;
        double dy = villager.getEyeY() - (this.mob.getEyeY() - 0.1) + drop;

        Projectile.spawnProjectileUsingShoot(ThrownEnderpearl::new, level, projectileStack, this.mob,
                dx, dy, dz, this.power, 1.0F);

        this.nextThrowTick = level.getGameTime() + COOLDOWN_TICKS;

        if (throwLogs < MAX_LOGS) {
            throwLogs++;
            FieldMod.LOGGER.info("[field] field_zombie 朝村民 {} 扔出末影珍珠（剩余 {} 颗）",
                    villager.blockPosition(), Math.max(0, this.mob.getMainHandItem().getCount()));
        }
    }
}
