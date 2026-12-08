package com.mg.field.entity;

import com.mg.field.FieldMod;
import com.mg.field.entity.ai.HuntAttackGoal;
import com.mg.field.entity.ai.ThrowEnderPearlAtVillagerGoal;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import org.jspecify.annotations.Nullable;

/**
 * 场域僵尸：外观、碰撞箱、声音、属性全部沿用原版 {@link Zombie}，AI 由本模组接管。
 *
 * <p><b>当前状态：一个完整的"猎村民"循环：</b></p>
 * <ol>
 *   <li>用 {@code NearestAttackableTargetGoal} 锁定 35 格内看得见的村民；</li>
 *   <li>距离 4–12 格时扔末影珍珠传送过去（{@link ThrowEnderPearlAtVillagerGoal}）；</li>
 *   <li>贴近后用 {@code ZombieAttackGoal} 近战打死；</li>
 *   <li>目标死亡后重新锁下一个村民，循环。</li>
 * </ol>
 * <p>出生时主手自带 4–8 颗珍珠（见 {@link #populateDefaultEquipmentSlots}），扔完就只剩走位近战。</p>
 * <ul>
 *   <li>goal 写在 {@link #registerGoals()}：{@link ThrowEnderPearlAtVillagerGoal}；</li>
 *   <li>{@link #customServerAiStep(ServerLevel)} 留空 —— 预留给以后的自定义 AI。</li>
 * </ul>
 * <p>僵尸没有 Brain，它的 AI 全在 goal 里；清空其他 goal 就只剩这一个行为。</p>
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
     * 新僵尸的行为都在这里注册。
     *
     * <p>优先级 1 是珍珠传送（只占 LOOK），2 是近战（MOVE+LOOK）：
     * 水平 4–12 格时先用珍珠拉近（高处村民会抬头扔），贴脸后近战接管；targetSelector 负责找下一个村民。</p>
     */
    @Override
    protected void registerGoals() {
        // 30 秒内看不见也保持目标，给"砸墙爬上去"的珍珠尝试留时间
        this.targetSelector.addGoal(1,
                new NearestAttackableTargetGoal<>(this, Villager.class, true).setUnseenMemoryTicks(600));
        this.goalSelector.addGoal(1, new ThrowEnderPearlAtVillagerGoal(this, 1.5F));
        this.goalSelector.addGoal(2, new HuntAttackGoal(this, 2.0));
    }

    /** 原版 {@code Zombie} 没有覆写这个方法；留空即是"没有 AI 逻辑"。以后的新 AI 写在这里。 */
    @Override
    protected void customServerAiStep(ServerLevel level) {
        // TODO: 新僵尸的 AI 写在这里。
    }

    /**
     * 出生装备：主手固定带 4–8 颗末影珍珠，这样一召唤出来就满足投掷行为的前提。
     *
     * <p>原版 {@code /summon} 不带 NBT 时才会走 {@code finalizeSpawn} → 这里；
     * 带 NBT 的 {@code /summon} 会跳过 finalize，需要自己在 HandItems 里给珍珠。</p>
     */
    @Override
    protected void populateDefaultEquipmentSlots(RandomSource random, DifficultyInstance difficulty) {
        super.populateDefaultEquipmentSlots(random, difficulty);
        this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.ENDER_PEARL, 4 + random.nextInt(5)));
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                                  EntitySpawnReason spawnReason, @Nullable SpawnGroupData groupData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, spawnReason, groupData);
        if (level instanceof ServerLevel && spawnLogs < 3) {
            spawnLogs++;
            FieldMod.LOGGER.info("[field] field_zombie 生成于 {}（AI 由模组接管）", this.blockPosition());
        }
        return data;
    }
}
