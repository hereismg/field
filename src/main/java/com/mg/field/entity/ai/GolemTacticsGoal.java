package com.mg.field.entity.ai;

import com.mg.field.FieldMod;
import com.mg.field.entity.FieldZombie;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 铁傀儡战术：
 * <ul>
 *   <li>傀儡挡在僵尸和村民之间时，尝试用高抛珍珠越过傀儡群，落到村民后侧；</li>
 *   <li>傀儡太近且越不过去时，用珍珠脱战；没有珍珠/没有安全落点就走路逃；</li>
 *   <li>所有投掷都先做落点检查 + 弹道模拟，避免珍珠撞到傀儡、把僵尸传到傀儡脸上。</li>
 * </ul>
 *
 * <p>优先级 0，占 {@code MOVE + LOOK}，会压住近战；珍珠飞行期间继续保持占用。</p>
 */
public class GolemTacticsGoal extends Goal {

    private static final double SCAN_RADIUS = 24.0;
    private static final double DANGER_RADIUS = 10.0;
    private static final double SAFE_RADIUS = 18.0;
    private static final double PATH_CLEARANCE = 6.0;

    private static final double BYPASS_MIN_HORIZONTAL = 4.0;
    private static final double BYPASS_MAX_HORIZONTAL = 12.0;

    private static final double ESCAPE_MIN = 10.0;
    private static final double ESCAPE_MAX = 14.0;
    private static final int RECALC_TICKS = 10;
    private static final int PEARL_COOLDOWN = 60;
    private static final int PEARL_FLIGHT_TIMEOUT = 45;

    private static final int MAX_LOGS = 8;
    private static int logs;

    private final FieldZombie zombie;
    private final double walkSpeed;
    private List<IronGolem> golems = List.of();
    private @Nullable Villager target;
    private int recalc;
    private long pearlFlightUntil;
    private long bypassGraceUntil;

    public GolemTacticsGoal(FieldZombie zombie, double walkSpeed) {
        this.zombie = zombie;
        this.walkSpeed = walkSpeed;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!(this.zombie.level() instanceof ServerLevel level)) {
            return false;
        }
        this.refresh(level);
        if (this.golems.isEmpty()) {
            return false;
        }
        long now = level.getGameTime();
        if (now < this.bypassGraceUntil && !this.hasVeryCloseGolem()) {
            return false;
        }

        this.target = this.currentVillagerTarget();
        if (this.target != null && this.zombie.distanceToSqr(this.target) < 9.0) {
            return false; // 已经贴脸，交给近战
        }
        if (this.hasImmediateDanger()) {
            return true;
        }
        return this.target != null && this.isPathDangerous(this.target);
    }

    @Override
    public boolean canContinueToUse() {
        long now = this.zombie.level().getGameTime();
        if (now < this.pearlFlightUntil) {
            return true;
        }
        if (!(this.zombie.level() instanceof ServerLevel level)) {
            return false;
        }
        this.refresh(level);
        if (this.golems.isEmpty()) {
            return false;
        }
        if (now < this.bypassGraceUntil && !this.hasVeryCloseGolem()) {
            return false;
        }

        this.target = this.currentVillagerTarget();
        if (this.target != null && this.zombie.distanceToSqr(this.target) < 9.0) {
            return false; // 已经贴脸，交给近战
        }
        if (this.hasImmediateDanger()) {
            return true;
        }
        return this.target != null && this.isPathDangerous(this.target);
    }

    @Override
    public void start() {
        this.zombie.setGolemTacticActive(true);
        this.zombie.setSprinting(true);
        this.recalc = 0;
    }

    @Override
    public void stop() {
        this.zombie.setGolemTacticActive(false);
        this.zombie.setSprinting(false);
        this.zombie.getNavigation().stop();
        this.pearlFlightUntil = 0L;
        this.golems = List.of();
        this.target = null;
    }

    @Override
    public void tick() {
        long now = this.zombie.level().getGameTime();
        if (now < this.pearlFlightUntil) {
            IronGolem nearest = this.nearestGolem();
            if (nearest != null) {
                this.zombie.getLookControl().setLookAt(nearest, 30.0F, 30.0F);
            }
            return;
        }

        if (!(this.zombie.level() instanceof ServerLevel level)) {
            return;
        }
        this.refresh(level);
        this.target = this.currentVillagerTarget();
        IronGolem nearest = this.nearestGolem();
        if (nearest != null) {
            this.zombie.getLookControl().setLookAt(nearest, 30.0F, 30.0F);
        }
        if (this.golems.isEmpty() || --this.recalc > 0) {
            return;
        }
        this.recalc = RECALC_TICKS;

        if (this.target != null && this.shouldBypass(this.target)) {
            if (this.throwBypass(this.target, now)) {
                return;
            }
        }

        if (nearest != null && this.hasImmediateDanger()) {
            if (this.throwEscape(nearest, now)) {
                return;
            }
            this.runAway(nearest);
            return;
        }

        // 路径危险但越不过去：不要直着走进傀儡群，先离线撤退
        if (this.target != null && this.isPathDangerous(this.target) && nearest != null) {
            if (this.throwEscape(nearest, now)) {
                return;
            }
            this.runAway(nearest);
        }
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    private void refresh(ServerLevel level) {
        this.golems = level.getEntitiesOfClass(IronGolem.class, this.zombie.getBoundingBox().inflate(SCAN_RADIUS),
                golem -> golem.isAlive()
                        && !golem.isSpectator()
                        && this.zombie.distanceToSqr(golem) <= SCAN_RADIUS * SCAN_RADIUS);
    }

    private @Nullable Villager currentVillagerTarget() {
        return this.zombie.getTarget() instanceof Villager villager && villager.isAlive() ? villager : null;
    }

    private @Nullable IronGolem nearestGolem() {
        IronGolem best = null;
        double bestDistance = Double.MAX_VALUE;
        for (IronGolem golem : this.golems) {
            double distance = this.zombie.distanceToSqr(golem);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = golem;
            }
        }
        return best;
    }

    /** 傀儡是否在僵尸和村民之间；村民身后的傀儡不算“挡路威胁”。 */
    private boolean isBetweenZombieAndTarget(IronGolem golem) {
        if (this.target == null) {
            return true;
        }
        Vec3 axis = this.target.position().subtract(this.zombie.position());
        double lengthSqr = axis.lengthSqr();
        if (lengthSqr < 1.0E-4) {
            return true;
        }
        double t = golem.position().subtract(this.zombie.position()).dot(axis) / lengthSqr;
        return t > -0.05 && t < 1.05;
    }

    private boolean hasImmediateDanger() {
        for (IronGolem golem : this.golems) {
            if (this.zombie.distanceTo(golem) <= DANGER_RADIUS && this.isBetweenZombieAndTarget(golem)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasVeryCloseGolem() {
        for (IronGolem golem : this.golems) {
            if (this.zombie.distanceTo(golem) < 3.0) {
                return true;
            }
        }
        return false;
    }

    private boolean shouldBypass(Villager villager) {
        double horizontal = Math.sqrt(this.zombie.distanceToSqr(villager));
        if (horizontal < BYPASS_MIN_HORIZONTAL || horizontal > BYPASS_MAX_HORIZONTAL) {
            return false;
        }
        return this.isPathDangerous(villager);
    }

    private boolean isPathDangerous(Villager villager) {
        Vec3 a = this.zombie.position();
        Vec3 axis = villager.position().subtract(a);
        double lengthSqr = axis.lengthSqr();
        if (lengthSqr < 1.0E-4) {
            return false;
        }

        for (IronGolem golem : this.golems) {
            double t = golem.position().subtract(a).dot(axis) / lengthSqr;
            if (t <= 0.05 || t >= 0.95) {
                continue;
            }
            Vec3 closest = a.add(axis.scale(t));
            if (golem.position().distanceToSqr(closest) < PATH_CLEARANCE * PATH_CLEARANCE) {
                return true;
            }
        }
        return false;
    }

    private boolean throwBypass(Villager villager, long now) {
        if (!(this.zombie.level() instanceof ServerLevel level)
                || !this.zombie.canThrowPearl(now)
                || !this.zombie.hasItem(Items.ENDER_PEARL)) {
            return false;
        }

        Vec3 from = new Vec3(this.zombie.getX(), this.zombie.getEyeY() - 0.1, this.zombie.getZ());
        PearlPath.BypassShot shot = PearlPath.searchBypass(level, from, villager.position(),
                this.zombie.position(), this.golems, point -> this.isStandable(point.x, point.y, point.z));
        if (shot == null) {
            return false;
        }

        ItemStack pearl = this.zombie.takeItem(Items.ENDER_PEARL, 1);
        if (pearl.isEmpty()) {
            return false;
        }

        this.zombie.markPearlThrown(now, PEARL_COOLDOWN);
        this.zombie.getNavigation().stop();
        this.zombie.setSprinting(false);
        this.pearlFlightUntil = now + PEARL_FLIGHT_TIMEOUT;
        this.bypassGraceUntil = now + 160;

        level.playSound(null, this.zombie.getX(), this.zombie.getY(), this.zombie.getZ(),
                SoundEvents.ENDER_PEARL_THROW, SoundSource.NEUTRAL,
                0.5F, 0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));

        Projectile.spawnProjectileUsingShoot(ThrownEnderpearl::new, level, pearl, this.zombie,
                shot.direction().x, shot.direction().y, shot.direction().z, shot.power(), 1.0F);

        if (logs < MAX_LOGS) {
            logs++;
            FieldMod.LOGGER.info("[field] field_zombie 铁傀儡战术：越过傀儡投掷到 {}（力度 {}，剩余珍珠 {}）",
                    shot.impact(), shot.power(), this.zombie.countItem(Items.ENDER_PEARL));
        }
        return true;
    }

    private @Nullable Vec3 findEscapeLanding(IronGolem golem) {
        Vec3 away = new Vec3(this.zombie.getX() - golem.getX(), 0.0, this.zombie.getZ() - golem.getZ());
        if (away.lengthSqr() < 1.0E-4) {
            away = new Vec3(1.0, 0.0, 0.0);
        }
        away = away.normalize();

        Vec3 best = null;
        double bestScore = -Double.MAX_VALUE;
        for (int i = 0; i < 5; i++) {
            double angle = i == 0 ? 0.0 : (i % 2 == 1 ? 1 : -1) * (Math.PI / 4.0) * ((i + 1) / 2);
            Vec3 dir = away.yRot((float) angle);
            for (double distance = ESCAPE_MIN; distance <= ESCAPE_MAX; distance += 2.0) {
                double x = this.zombie.getX() + dir.x * distance;
                double y = this.zombie.getY();
                double z = this.zombie.getZ() + dir.z * distance;
                if (!this.isStandable(x, y, z)) {
                    continue;
                }
                double score = this.minGolemDistance(new Vec3(x, y, z));
                if (score > bestScore) {
                    bestScore = score;
                    best = new Vec3(x, y, z);
                }
            }
        }
        return best;
    }

    private boolean throwEscape(IronGolem golem, long now) {
        Vec3 landing = this.findEscapeLanding(golem);
        return landing != null && this.throwAt(landing, now);
    }

    private boolean throwAt(Vec3 landing, long now) {
        if (!(this.zombie.level() instanceof ServerLevel level)
                || !this.zombie.canThrowPearl(now)
                || !this.zombie.hasItem(Items.ENDER_PEARL)) {
            return false;
        }

        Vec3 from = new Vec3(this.zombie.getX(), this.zombie.getEyeY() - 0.1, this.zombie.getZ());
        Vec3 to = landing.add(0.0, 0.2, 0.0);
        PearlPath.Shot shot = PearlPath.aim(level, from, to, 1.5F, this.golems);
        if (shot == null) {
            return false;
        }

        ItemStack pearl = this.zombie.takeItem(Items.ENDER_PEARL, 1);
        if (pearl.isEmpty()) {
            return false;
        }

        this.zombie.markPearlThrown(now, PEARL_COOLDOWN);
        this.zombie.getNavigation().stop();
        this.zombie.setSprinting(false);
        this.pearlFlightUntil = now + PEARL_FLIGHT_TIMEOUT;

        level.playSound(null, this.zombie.getX(), this.zombie.getY(), this.zombie.getZ(),
                SoundEvents.ENDER_PEARL_THROW, SoundSource.NEUTRAL,
                0.5F, 0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));

        Projectile.spawnProjectileUsingShoot(ThrownEnderpearl::new, level, pearl, this.zombie,
                shot.direction().x, shot.direction().y, shot.direction().z, 1.5F, 1.0F);

        if (logs < MAX_LOGS) {
            logs++;
            FieldMod.LOGGER.info("[field] field_zombie 铁傀儡战术：{}投掷到 {}（剩余珍珠 {}）",
                    shot.highArc() ? "高抛" : "低抛", landing, this.zombie.countItem(Items.ENDER_PEARL));
        }
        return true;
    }

    private void runAway(IronGolem golem) {
        Vec3 away = new Vec3(this.zombie.getX() - golem.getX(), 0.0, this.zombie.getZ() - golem.getZ());
        if (away.lengthSqr() < 1.0E-4) {
            away = new Vec3(1.0, 0.0, 0.0);
        }
        away = away.normalize();

        for (int i = 0; i < 5; i++) {
            double angle = i == 0 ? 0.0 : (i % 2 == 1 ? 1 : -1) * (Math.PI / 4.0) * ((i + 1) / 2);
            Vec3 dir = away.yRot((float) angle);
            double x = this.zombie.getX() + dir.x * ESCAPE_MAX;
            double z = this.zombie.getZ() + dir.z * ESCAPE_MAX;
            if (this.zombie.getNavigation().moveTo(x, this.zombie.getY(), z, this.walkSpeed)) {
                this.zombie.setSprinting(true);
                return;
            }
        }
    }

    private boolean isStandable(double x, double y, double z) {
        if (!(this.zombie.level() instanceof ServerLevel level)) {
            return false;
        }
        BlockPos pos = BlockPos.containing(x, y, z);
        if (!level.getFluidState(pos).isEmpty() || !level.getFluidState(pos.above()).isEmpty()) {
            return false;
        }
        if (level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()) {
            return false;
        }
        AABB box = this.zombie.getBoundingBox()
                .move(x - this.zombie.getX(), y - this.zombie.getY(), z - this.zombie.getZ());
        return level.noCollision(this.zombie, box);
    }

    private double minGolemDistance(Vec3 point) {
        double min = Double.MAX_VALUE;
        for (IronGolem golem : this.golems) {
            min = Math.min(min, golem.position().distanceTo(point));
        }
        return min;
    }
}
