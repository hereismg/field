package com.mg.field.entity.ai;

import com.mg.field.FieldMod;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.MoveToBlockGoal;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 找附近的绿宝石块，然后走过去；中间隔着一道沟时，会自己助跑跳过去。
 *
 * <p><b>普通情况</b>：复用原版 {@link MoveToBlockGoal}，一圈圈向外扫描、交给 {@code PathNavigation} 寻路，
 * 走到绿宝石块上方。</p>
 *
 * <p><b>跨沟</b>：原版 A* 不会把"沟对面"当邻居，寻路到沟边就结束了。这里补一个三阶段状态机：</p>
 * <ol>
 *   <li>{@code APPROACH}：直接驱动 {@code MoveControl} 朝对岸落脚点走，同时 {@code setSprinting(true)}
 *       （移速 ×1.3，起跳时还会多 0.2 格/tick 的前冲）；</li>
 *   <li>{@code AIRBORNE}：在边缘调用 {@code JumpControl.jump()} 起跳，空中保持朝落脚点的输入；</li>
 *   <li>{@code LAND}：落地后关掉疾跑，恢复原版寻路继续走向绿宝石；掉沟/超时就冷却 100 tick 再试。</li>
 * </ol>
 *
 * <p>跳跃相关的两个原版事实：{@code setSprinting(true)} 会加 {@code +30%} 移速并在
 * {@code LivingEntity.jumpFromGround()} 里补 0.2 水平前冲；{@code JumpControl.jump()} 只是置一个标记，
 * 真正起跳发生在同一 tick 的 {@code aiStep()} 里（要求站在地面）。</p>
 */
public class SeekEmeraldBlockGoal extends MoveToBlockGoal {

    private enum Phase {
        /** 正常寻路。 */
        PATHING,
        /** 朝沟边/落脚点走，准备起跳。 */
        APPROACH,
        /** 已经起跳，空中。 */
        AIRBORNE
    }

    /** 搜索间隔：goal 每 2 tick 被问一次，20 次 ≈ 2 秒。 */
    private static final int SEARCH_INTERVAL = 20;

    /** 三类日志各自最多打几条，避免刷屏。 */
    private static final int MAX_LOGS = 5;
    private static int foundLogs;
    private static int arrivedLogs;
    private static int jumpLogs;

    /* ---- 跨沟参数 ---- */

    /** 沿目标方向采样沟的步长（格）。 */
    private static final double SAMPLE_STEP = 0.25;
    /** 可跳的沟宽范围（格）。比这窄多半是台阶，比这宽跳不过去。 */
    private static final double MIN_GAP_WIDTH = 0.4;
    private static final double MAX_GAP_WIDTH = 3.0;
    /** 目标超过这个水平距离就不考虑跨沟，交给普通寻路。与搜索半径保持一致。 */
    private static final double MAX_CROSS_DISTANCE = 16.0;
    /** 起跳判据：前方这个距离已经是"悬空"就跳。 */
    private static final double JUMP_LOOKAHEAD = 0.45;
    /** 走到边缘的最长时间（tick），超时放弃这一次。 */
    private static final int APPROACH_TIMEOUT = 80;
    /** 起跳后最长滞空时间（tick）。 */
    private static final int AIRBORNE_TIMEOUT = 40;
    /** 跨沟失败后的冷却（tick）。 */
    private static final int FAIL_COOLDOWN = 100;
    /** 落地后多久才允许下一次跨沟判断，避免连跳。 */
    private static final int LAND_COOLDOWN = 20;

    /* ---- 运行状态 ---- */

    private Phase phase = Phase.PATHING;
    private int phaseTicks;
    private int airborneTicks;
    /** 下一次允许尝试跨沟的游戏时间。 */
    private long nextJumpAttempt;
    /** 起跳瞬间的 Y，用来判断是不是掉进沟里了。 */
    private double jumpStartY;
    /** 当前是否已经开着疾跑（避免每 tick 重复加/移除修饰符）。 */
    private boolean sprinting;
    /** 对岸的落脚点（脚下是实地的位置）。 */
    private @Nullable Vec3 landingPoint;
    /** 这一次运行里是否已经播报过"到达"，防止每 tick 重复。 */
    private boolean announcedArrival;

    public SeekEmeraldBlockGoal(PathfinderMob mob, double speedModifier, int searchRange, int verticalSearchRange) {
        super(mob, speedModifier, searchRange, verticalSearchRange);
    }

    @Override
    protected int nextStartTick(PathfinderMob mob) {
        // 原版默认 200–400 tick（10–20 秒）才找一次，对新行为来说太迟钝了
        return SEARCH_INTERVAL;
    }

    @Override
    protected boolean isValidTarget(LevelReader level, BlockPos pos) {
        return level.getBlockState(pos).is(Blocks.EMERALD_BLOCK);
    }

    @Override
    public void start() {
        super.start();
        this.phase = Phase.PATHING;
        this.phaseTicks = 0;
        this.airborneTicks = 0;
        this.landingPoint = null;
        this.announcedArrival = false;
        this.nextJumpAttempt = 0L;
        this.setSprinting(false);

        if (foundLogs < MAX_LOGS) {
            foundLogs++;
            BlockPos target = this.blockPos;
            int distance = (int) Math.sqrt(this.mob.distanceToSqr(
                    target.getX() + 0.5, target.getY() + 1.0, target.getZ() + 0.5));
            FieldMod.LOGGER.info("[field] field_villager 发现绿宝石块 {}（约 {} 格），走过去", target, distance);
        }
    }

    @Override
    public void tick() {
        switch (this.phase) {
            case PATHING -> this.tickPathing();
            case APPROACH -> this.tickApproach();
            case AIRBORNE -> this.tickAirborne();
        }
    }

    @Override
    public void stop() {
        this.setSprinting(false);
        this.phase = Phase.PATHING;
        this.landingPoint = null;
        super.stop();
    }

    /* --------------------------------------------------------------------- */
    /* 阶段 1：正常寻路                                                        */
    /* --------------------------------------------------------------------- */

    private void tickPathing() {
        // 只有"寻路到不了 + 中间确实隔着一条沟 + 没在冷却"时才自己接管移动
        if (this.mob.onGround()
                && !this.mob.isInWater()
                && !this.mob.isInLava()
                && this.mob.level().getGameTime() >= this.nextJumpAttempt
                && this.mob.tickCount % 4 == 0
                && !this.isReachedTarget()
                && !this.hasUsablePath()
                && this.findLandingAcrossGap()) {
            this.beginApproach();
            return;
        }

        super.tick();

        if (!this.announcedArrival && this.isReachedTarget()) {
            this.announcedArrival = true;
            if (arrivedLogs < MAX_LOGS) {
                arrivedLogs++;
                FieldMod.LOGGER.info("[field] field_villager 到达绿宝石块 {}", this.blockPos);
            }
        }
    }

    /** 当前路径能真正到达目标吗？能就别折腾跨沟了。 */
    private boolean hasUsablePath() {
        Path path = this.mob.getNavigation().getPath();
        return path != null && path.canReach();
    }

    /**
     * 沿"村民 → 绿宝石块"的直线采样，找一条宽度在 1–3 格之间、且对岸有实地的沟。
     *
     * <p>找到时把落脚点写进 {@link #landingPoint} 并返回 true。</p>
     */
    private boolean findLandingAcrossGap() {
        BlockPos targetBlock = this.blockPos;
        if (targetBlock.equals(BlockPos.ZERO)) {
            return false;
        }

        // 只处理"站在差不多同一高度"的沟；高差交给原版跳跃/寻路
        if (Math.abs((targetBlock.getY() + 1) - this.mob.getY()) > 1.01) {
            return false;
        }

        double dx = (targetBlock.getX() + 0.5) - this.mob.getX();
        double dz = (targetBlock.getZ() + 0.5) - this.mob.getZ();
        double distance = Math.sqrt(dx * dx + dz * dz);
        if (distance < 1.0 || distance > MAX_CROSS_DISTANCE) {
            return false;
        }

        int steps = (int) Math.ceil(distance / SAMPLE_STEP);
        boolean inGap = false;
        int run = 0;
        int maxRun = 0;
        Vec3 landing = null;

        for (int i = 1; i <= steps; i++) {
            double t = (double) i / steps;
            double x = this.mob.getX() + dx * t;
            double z = this.mob.getZ() + dz * t;
            BlockPos feet = BlockPos.containing(x, this.mob.getY(), z);
            boolean feetAir = this.mob.level().getBlockState(feet).isAir();
            boolean hasSupport = this.mob.level().getBlockState(feet.below()).isSolidRender();
            boolean gap = feetAir && !hasSupport;

            if (gap) {
                inGap = true;
                run++;
                maxRun = Math.max(maxRun, run);
            } else {
                // 刚跨过沟的第一块"脚下是空气、下面有实地"的格子 = 落脚点
                if (inGap && landing == null && feetAir && hasSupport) {
                    landing = new Vec3(x, this.mob.getY(), z);
                }
                inGap = false;
                run = 0;
            }
        }

        double gapWidth = maxRun * SAMPLE_STEP;
        if (landing == null || gapWidth < MIN_GAP_WIDTH || gapWidth > MAX_GAP_WIDTH) {
            return false;
        }

        this.landingPoint = landing;
        return true;
    }

    /* --------------------------------------------------------------------- */
    /* 阶段 2：走到沟边、起跳                                                 */
    /* --------------------------------------------------------------------- */

    private void beginApproach() {
        this.phase = Phase.APPROACH;
        this.phaseTicks = 0;
        this.mob.getNavigation().stop();
        this.setSprinting(true);

        if (jumpLogs < MAX_LOGS) {
            jumpLogs++;
            FieldMod.LOGGER.info("[field] field_villager 发现一条沟，加速接近边缘准备起跳（落脚点 {}）", this.landingPoint);
        }
    }

    private void tickApproach() {
        this.phaseTicks++;
        this.tryTicks++;   // 借用基类的超时计数，卡住也会最终放弃

        Vec3 landing = this.landingPoint;
        if (landing == null) {
            this.failApproach("落脚点丢失");
            return;
        }

        if (!this.mob.onGround()) {
            // 没起跳就走出边缘了（或被 MoveControl 自动跳了），按空中处理。
            // 这里的 jumpStartY 应该是"最后一次站在地面上"的高度，由上一 tick 记录。
            this.enterAirborne();
            return;
        }
        this.jumpStartY = this.mob.getY();

        if (this.phaseTicks > APPROACH_TIMEOUT) {
            this.failApproach("走到边缘超时");
            return;
        }

        // 直接驱动 MoveControl，不依赖寻路（沟对面本来就没有路）
        this.mob.getMoveControl().setWantedPosition(landing.x, landing.y, landing.z, this.speedModifier);

        if (this.isGapAhead(landing)) {
            this.jump(landing);
        }
    }

    /** 前方 {@link #JUMP_LOOKAHEAD} 格处是不是已经悬空了。 */
    private boolean isGapAhead(Vec3 landing) {
        Vec3 dir = horizontalDirectionTo(landing);
        if (dir == null) {
            return false;
        }

        double x = this.mob.getX() + dir.x * JUMP_LOOKAHEAD;
        double z = this.mob.getZ() + dir.z * JUMP_LOOKAHEAD;
        BlockPos front = BlockPos.containing(x, this.mob.getY(), z);
        return this.mob.level().getBlockState(front).isAir()
                && !this.mob.level().getBlockState(front.below()).isSolidRender();
    }

    private void jump(Vec3 landing) {
        Vec3 dir = horizontalDirectionTo(landing);
        if (dir != null) {
            // jumpFromGround() 用的是身体朝向，起跳前先对准沟对面
            float yaw = (float) (Mth.atan2(dir.z, dir.x) * (180.0 / Math.PI)) - 90.0F;
            this.mob.setYRot(yaw);
            this.mob.setYHeadRot(yaw);
        }

        this.jumpStartY = this.mob.getY();
        this.mob.getJumpControl().jump();   // 同一 tick 的 aiStep 里真正起跳
        this.mob.getNavigation().stop();
        this.enterAirborne();

        if (jumpLogs < MAX_LOGS) {
            jumpLogs++;
            FieldMod.LOGGER.info("[field] field_villager 起跳，目标落脚点 {}", landing);
        }
    }

    private void enterAirborne() {
        this.phase = Phase.AIRBORNE;
        this.airborneTicks = 0;
    }

    /* --------------------------------------------------------------------- */
    /* 阶段 3：空中与落地                                                     */
    /* --------------------------------------------------------------------- */

    private void tickAirborne() {
        this.airborneTicks++;

        // 空中继续朝落脚点给输入，避免 MoveControl 把 zza 清零后丢掉水平距离
        Vec3 landing = this.landingPoint;
        if (landing != null) {
            this.mob.getMoveControl().setWantedPosition(landing.x, this.mob.getY(), landing.z, this.speedModifier);
        }

        if (this.airborneTicks > 2 && this.mob.onGround()) {
            this.finishLanding();
        } else if (this.airborneTicks > AIRBORNE_TIMEOUT || this.mob.getY() < this.jumpStartY - 3.0) {
            this.failJump("掉进沟里/滞空太久");
        }
    }

    private void finishLanding() {
        this.setSprinting(false);
        this.phase = Phase.PATHING;
        this.phaseTicks = 0;
        this.nextJumpAttempt = this.mob.level().getGameTime() + LAND_COOLDOWN;

        // 比起跳点低太多 = 其实是掉下去了
        if (this.mob.getY() < this.jumpStartY - 1.0) {
            this.failJump("落点太低");
            return;
        }

        // 落点还在沟的近侧（跳得太早/太短）= 这次没跨过去
        if (this.findLandingAcrossGap()) {
            this.failJump("落点仍在沟的近侧");
            return;
        }

        // 落地后重新走原版寻路：最后几格（比如爬上绿宝石块）交给它
        this.tryTicks = 0;
        this.moveMobToBlock();
        if (jumpLogs < MAX_LOGS) {
            jumpLogs++;
            FieldMod.LOGGER.info("[field] field_villager 跨沟落地 {}", this.mob.blockPosition());
        }
    }

    private void failApproach(String reason) {
        this.setSprinting(false);
        this.phase = Phase.PATHING;
        this.phaseTicks = 0;
        this.tryTicks += 20;
        this.nextJumpAttempt = this.mob.level().getGameTime() + FAIL_COOLDOWN;
        if (jumpLogs < MAX_LOGS) {
            jumpLogs++;
            FieldMod.LOGGER.warn("[field] field_villager 跨沟放弃：{}", reason);
        }
    }

    private void failJump(String reason) {
        this.setSprinting(false);
        this.phase = Phase.PATHING;
        this.phaseTicks = 0;
        this.tryTicks += 40;
        this.nextJumpAttempt = this.mob.level().getGameTime() + FAIL_COOLDOWN;
        if (jumpLogs < MAX_LOGS) {
            jumpLogs++;
            FieldMod.LOGGER.warn("[field] field_villager 跨沟失败：{}", reason);
        }
    }

    /* --------------------------------------------------------------------- */
    /* 小工具                                                                 */
    /* --------------------------------------------------------------------- */

    private @Nullable Vec3 horizontalDirectionTo(Vec3 target) {
        double dx = target.x - this.mob.getX();
        double dz = target.z - this.mob.getZ();
        double length = Math.sqrt(dx * dx + dz * dz);
        if (length < 1.0E-4) {
            return null;
        }
        return new Vec3(dx / length, 0.0, dz / length);
    }

    private void setSprinting(boolean value) {
        if (this.sprinting == value) {
            return;
        }
        this.sprinting = value;
        this.mob.setSprinting(value);
    }
}
