package com.mg.field.entity;

import com.mg.field.FieldMod;
import com.mg.field.entity.ai.SeekEmeraldBlockGoal;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import org.jspecify.annotations.Nullable;

/**
 * 场域村民：外观、碰撞箱、声音全部沿用原版 {@link Villager}，AI 由本模组接管。
 *
 * <p><b>当前状态：只有一个行为 —— 找到附近的绿宝石块并走过去；中间隔着 1–3 格的沟时会自己助跑跳过去。</b></p>
 * <ul>
 *   <li>goal 写在 {@link #registerGoals()}：{@link SeekEmeraldBlockGoal}；</li>
 *   <li>{@link #customServerAiStep(ServerLevel)} 仍然留空、<b>不调用 super</b> ——
 *       原版村民是在这里 tick {@code Brain} 的，不调用就意味着它的闲逛、作息、交易、恐慌全部不会发生。</li>
 * </ul>
 * <p>注意：不 tick Brain 不等于把 Brain 删掉。{@code Brain} 仍然照常构造（记忆、传感器都在），
 * 只是永远不跑，所以任何 {@code getBrain().getMemory(...)} 调用都不会抛
 * "Unregistered memory fetched"。以后要写 Brain 式 AI，可以直接把它接起来。</p>
 *
 * <p>物理照常：重力、碰撞、击退、被场推着走都有效。</p>
 */
public class FieldVillager extends Villager {

    /** 出生日志最多打几条，避免刷屏。 */
    private static int spawnLogs;

    public FieldVillager(EntityType<? extends FieldVillager> type, Level level) {
        super(type, level);
    }

    /**
     * 新村民的行为都在这里注册。
     *
     * <p>goal 由 {@code Mob.serverAiStep()} 驱动，和上面永远不 tick 的 Brain 互不相干。
     * 目前只有一个：找附近的绿宝石块并走过去，路上遇到沟会助跑跳过去。</p>
     */
    @Override
    protected void registerGoals() {
        // 优先级 1；16 格水平搜索、上下 4 格；0.5 是原版村民的步速
        this.goalSelector.addGoal(1, new SeekEmeraldBlockGoal(this, 0.5, 16, 4));
    }

    /**
     * 原版村民的 AI 入口：它在这里 {@code getBrain().tick(level, this)}，还顺带处理交易和袭击播报。
     *
     * <p>这里<b>故意什么都不做</b>：不调 super、不 tick brain，所以新村民完全不动。
     * 以后写新 AI 就从这里开始 —— 可以 tick 自己的 {@code Brain}，也可以在这里直接写逻辑。</p>
     */
    @Override
    protected void customServerAiStep(ServerLevel level) {
        // TODO: 新村民的 AI 写在这里。
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                                  EntitySpawnReason spawnReason, @Nullable SpawnGroupData groupData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, spawnReason, groupData);
        if (level instanceof ServerLevel && spawnLogs < 3) {
            spawnLogs++;
            FieldMod.LOGGER.info("[field] field_villager 生成于 {}（AI 由模组接管）", this.blockPosition());
        }
        return data;
    }
}
