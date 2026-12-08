package com.mg.field.entity;

import com.mg.field.FieldMod;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import org.jspecify.annotations.Nullable;

/**
 * 场域僵尸：外观、碰撞箱、声音、属性全部沿用原版 {@link Zombie}，AI 由本模组接管。
 *
 * <p><b>当前状态：没有任何 AI，站着不动。</b>做法和场域村民一致：</p>
 * <ul>
 *   <li>{@link #registerGoals()} 留空 —— 原版僵尸的追人、闲逛、看玩家、拆门全部不注册；</li>
 *   <li>{@link #customServerAiStep(ServerLevel)} 留空 —— 预留给以后的自定义 AI。</li>
 * </ul>
 * <p>僵尸没有 Brain，它的 AI 全在 goal 里，所以清空 goals 就等于 AI 全消失。</p>
 *
 * <p>仍然保留原版僵尸的被动特性：白天会烧、泡水会变溺尸、被冻会变 Frostbite、被打会叫增援、
 * 击杀村民会转化 —— 这些不是 goal，是 {@code Zombie} 自带的钩子。要关掉的话单独覆写对应方法即可。</p>
 */
public class FieldZombie extends Zombie {

    /** 出生日志最多打几条，避免刷屏。 */
    private static int spawnLogs;

    public FieldZombie(EntityType<? extends FieldZombie> type, Level level) {
        super(type, level);
    }

    /**
     * 初始没有 AI：一个 goal 都不注册。
     *
     * <p>以后写新 AI 可以从这里 {@code goalSelector.addGoal(...)} 开始，
     * 也可以在 {@link #customServerAiStep(ServerLevel)} 里写。父类的 {@code registerGoals} 不需要调用。</p>
     */
    @Override
    protected void registerGoals() {
    }

    /** 原版 {@code Zombie} 没有覆写这个方法；留空即是"没有 AI 逻辑"。以后的新 AI 写在这里。 */
    @Override
    protected void customServerAiStep(ServerLevel level) {
        // TODO: 新僵尸的 AI 写在这里。
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                                  EntitySpawnReason spawnReason, @Nullable SpawnGroupData groupData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, spawnReason, groupData);
        if (level instanceof ServerLevel && spawnLogs < 3) {
            spawnLogs++;
            FieldMod.LOGGER.info("[field] field_zombie 生成于 {}（初始无 AI，站着不动）", this.blockPosition());
        }
        return data;
    }
}
