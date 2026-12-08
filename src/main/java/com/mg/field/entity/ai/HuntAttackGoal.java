package com.mg.field.entity.ai;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.ZombieAttackGoal;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.pathfinder.Path;

/**
 * 近战 goal：逻辑沿用 {@link ZombieAttackGoal}，只改 {@code canUse} 的入口。
 *
 * <p>原版 {@code MeleeAttackGoal.canUse()} 有一个 20 tick 的节流：每次检查都会先记下时间，
 * 哪怕这次因为 target 还是 null 而返回 false，也要再等 20 tick 才会重新检查。
 * 僵尸刚锁定村民、扔完珍珠传送过去时，正好会撞上这个冷却，表现为"传送后站着不动、
 * 转头看村民却不挥刀"，等一秒后才开打。</p>
 *
 * <p>这里把节流改成 2 tick，并且不再有"空检查也记时间"的问题：
 * 传送落地后只要进入了近战范围，下一 tick 就能开打。</p>
 */
public class HuntAttackGoal extends ZombieAttackGoal {

    private static final int CHECK_INTERVAL = 2;
    /** 比原版近战判定略宽，追击逃跑村民时更容易够到。 */
    private static final double ATTACK_RANGE = 2.8;

    private final double speed;
    private long lastCheck;

    public HuntAttackGoal(Zombie zombie, double speed) {
        super(zombie, speed, true);
        this.speed = speed;
    }

    @Override
    public boolean canUse() {
        long now = this.mob.level().getGameTime();
        if (now - this.lastCheck < CHECK_INTERVAL) {
            return false;
        }
        this.lastCheck = now;

        LivingEntity target = this.mob.getTarget();
        if (target == null || !target.isAlive()) {
            return false;
        }
        if (this.mob.isWithinMeleeAttackRange(target)) {
            return true;
        }
        return this.mob.getNavigation().createPath(target, 0) != null;
    }

    @Override
    public void start() {
        LivingEntity target = this.mob.getTarget();
        if (target == null) {
            return;
        }
        Path path = this.mob.getNavigation().createPath(target, 0);
        if (path != null) {
            this.mob.getNavigation().moveTo(path, this.speed);
        }
        this.mob.setAggressive(true);
    }

    @Override
    protected boolean canPerformAttack(LivingEntity target) {
        return this.isTimeToAttack()
                && this.mob.distanceToSqr(target) <= ATTACK_RANGE * ATTACK_RANGE
                && this.mob.getSensing().hasLineOfSight(target);
    }
}
