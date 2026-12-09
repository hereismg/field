package com.mg.field.entity.ai;

import com.mg.field.FieldMod;
import com.mg.field.entity.FieldZombie;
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
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 当前锁定的目标是村民、有视线、<b>9 格物品栏里有末影珍珠</b>时，朝村民扔珍珠把自己传送过去。
 *
 * <p>和最初版本相比，这里的瞄准改成了<b>抛物线解</b>：给定珍珠速度 1.5、重力 0.03，
 * 解出命中村民胸口所需的仰角。这样既覆盖平地上的村民，也覆盖<b>高处</b>的村民
 * （比如站在柱子/悬崖上）——只要弹道够得着，就会明显抬头把珍珠扔上去。</p>
 *
 * <p>够不着（判别式 &lt; 0）时不会放弃，而是按约 63° 的陡角尽量往高处扔：
 * 珍珠会打在崖壁/柱子上，原版传送仍然会把僵尸送到命中点，多扔几颗就能往上爬。</p>
 *
 * <p>水平距离限制在 1–12 格（高处目标允许更近），太高/太远的目标交给走路追击。
 * 目标由 {@code NearestAttackableTargetGoal} 选定，扔完后近战 goal 会接着用同一个目标。</p>
 */
public class ThrowEnderPearlAtVillagerGoal extends Goal {

    /** 两次投掷之间的冷却。 */
    private static final int COOLDOWN_TICKS = 100;
    /** 平地上比这更近就交给近战，不浪费珍珠。 */
    private static final double MIN_FLAT_HORIZONTAL = 4.0;
    /** 高处目标（比如近处的柱子）允许更近。 */
    private static final double MIN_HIGH_HORIZONTAL = 1.0;
    /** 水平距离上限：再远珍珠就够不到了。 */
    private static final double MAX_HORIZONTAL = 12.0;
    /** 目标比脚高多少算"高处"，改用抬头弹道。 */
    private static final double HIGH_TARGET_DY = 1.5;
    /** 允许的垂直范围（格）。 */
    private static final double MAX_UP = 32.0;
    private static final double MAX_DOWN = -8.0;
    /** 弹道无解时的陡角（tan 63°），用来尽量往崖壁上砸。 */
    private static final double FALLBACK_TAN = 2.0;
    /** 珍珠重力（ThrowableProjectile 默认 0.03 格/tick²）。 */
    private static final double PEARL_GRAVITY = 0.03;
    /** 日志上限，避免刷屏。 */
    private static final int MAX_LOGS = 5;
    private static int throwLogs;

    private final Mob mob;
    private final float power;
    private @Nullable Villager target;
    private boolean highTarget;

    public ThrowEnderPearlAtVillagerGoal(Mob mob, float power) {
        this.mob = mob;
        this.power = power;
        // 故意不占任何 flag：否则会打断正在追击的 ZombieAttackGoal，
        // 让它进入 20 tick 的 canUse 冷却，传送落地后干等一秒才重新开打。
    }

    @Override
    public boolean canUse() {
        if (!(this.mob.level() instanceof ServerLevel level)) {
            return false;
        }
        if (!(this.mob instanceof FieldZombie zombie)
                || zombie.isGolemTacticActive()
                || !zombie.hasItem(Items.ENDER_PEARL)
                || !zombie.canThrowPearl(level.getGameTime())) {
            return false;
        }
        if (!(this.mob.getTarget() instanceof Villager villager) || !villager.isAlive()) {
            return false;
        }

        double dx = villager.getX() - this.mob.getX();
        double dz = villager.getZ() - this.mob.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        double dy = villager.getY() - this.mob.getY();

        this.highTarget = dy > HIGH_TARGET_DY;
        double minHorizontal = this.highTarget ? MIN_HIGH_HORIZONTAL : MIN_FLAT_HORIZONTAL;
        if (horizontal < minHorizontal || horizontal > MAX_HORIZONTAL) {
            return false;
        }
        if (dy < MAX_DOWN || dy > MAX_UP) {
            return false;
        }
        // 高处目标允许"看不到也扔"：珍珠打到崖壁/塔身，原版传送会把僵尸送到命中点，
        // 多试几颗有机会爬上去；平地目标仍然要求视线。
        if (!this.highTarget && !this.mob.getSensing().hasLineOfSight(villager)) {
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
        if (!(this.mob instanceof FieldZombie zombie) || zombie.isGolemTacticActive()) {
            return;
        }
        Villager villager = this.target;

        this.mob.getLookControl().setLookAt(villager, 30.0F, 30.0F);

        // 从 9 格物品栏里取一颗珍珠；主手可以继续拿着剑
        ItemStack projectileStack = zombie.takeItem(Items.ENDER_PEARL, 1);
        if (projectileStack.isEmpty()) {
            return;
        }

        // 珍珠从眼睛略下方生成。平地瞄胸口；高处目标瞄得比村民高 2 格，
        // 让弹道从崖沿/塔沿上方越过去，而不是砸在正下方的墙面上。
        Vec3 from = new Vec3(this.mob.getX(), this.mob.getEyeY() - 0.1, this.mob.getZ());
        double aimY = villager.getY() + (this.highTarget ? 2.0 : 1.0);
        Vec3 to = new Vec3(villager.getX(), aimY, villager.getZ());
        Vec3 aim = solveAim(from, to, this.power, PEARL_GRAVITY);

        level.playSound(null, this.mob.getX(), this.mob.getY(), this.mob.getZ(),
                SoundEvents.ENDER_PEARL_THROW, SoundSource.NEUTRAL,
                0.5F, 0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));

        Projectile.spawnProjectileUsingShoot(ThrownEnderpearl::new, level, projectileStack, this.mob,
                aim.x, aim.y, aim.z, this.power, 1.0F);

        zombie.markPearlThrown(level.getGameTime(), COOLDOWN_TICKS);

        if (throwLogs < MAX_LOGS) {
            throwLogs++;
            int angle = (int) Math.round(Math.toDegrees(Math.atan(aim.y / Math.sqrt(aim.x * aim.x + aim.z * aim.z))));
            FieldMod.LOGGER.info("[field] field_zombie 朝{}村民 {} 扔出末影珍珠（仰角 {}°，物品栏剩余 {} 颗）",
                    this.highTarget ? "高处的" : "",
                    villager.blockPosition(), angle,
                    zombie.countItem(Items.ENDER_PEARL));
        }
    }

    /**
     * 抛物线解：给定速度与重力，求命中目标所需的发射方向（水平分量归一，竖直分量为 tanθ）。
     *
     * <p>解的是低伸弹道：{@code tanθ = (v² - sqrt(v⁴ - g(g·d² + 2h·v²))) / (g·d)}。
     * 判别式 &lt; 0 表示这个速度够不着，返回按 {@link #FALLBACK_TAN} 尽量抬头的方向。</p>
     */
    private static Vec3 solveAim(Vec3 from, Vec3 to, float power, double gravity) {
        double dx = to.x - from.x;
        double dz = to.z - from.z;
        double d = Math.sqrt(dx * dx + dz * dz);
        if (d < 1.0E-4) {
            return new Vec3(0.0, 1.0, 0.0);
        }

        double h = to.y - from.y;
        double v2 = (double) power * power;
        double discriminant = v2 * v2 - gravity * (gravity * d * d + 2.0 * h * v2);

        double tan = discriminant < 0.0
                ? FALLBACK_TAN
                : (v2 - Math.sqrt(discriminant)) / (gravity * d);

        return new Vec3(dx / d, tan, dz / d);
    }
}
