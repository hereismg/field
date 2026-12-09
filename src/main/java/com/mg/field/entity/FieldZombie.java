package com.mg.field.entity;

import com.mg.field.FieldMod;
import com.mg.field.entity.ai.GolemTacticsGoal;
import com.mg.field.entity.ai.HuntAttackGoal;
import com.mg.field.entity.ai.ThrowEnderPearlAtVillagerGoal;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * 场域僵尸：外观、碰撞箱、声音、属性全部沿用原版 {@link Zombie}，AI 由本模组接管。
 *
 * <p><b>当前状态：一个完整的"猎村民"循环：</b></p>
 * <ol>
 *   <li>附近有铁傀儡时优先脱战/绕行（{@link GolemTacticsGoal}）；</li>
 *   <li>用 {@code NearestAttackableTargetGoal} 锁定 35 格内看得见的村民；</li>
 *   <li>距离 4–12 格时扔末影珍珠传送过去（{@link ThrowEnderPearlAtVillagerGoal}）；</li>
 *   <li>贴近后用 {@link HuntAttackGoal} 近战打死；</li>
 *   <li>目标死亡后重新锁下一个村民，循环。</li>
 * </ol>
 * <p>出生时物品栏自带 4–8 颗珍珠（见 {@link #populateDefaultEquipmentSlots}），并会自动把
 * 攻击伤害最高的武器拿到主手；珍珠由投掷 goal 直接从物品栏消耗。</p>
 * <p><b>物品栏：</b>9 格 {@link SimpleContainer}，随 NBT 保存、死亡掉落；调试命令见
 * {@code /field zombie inventory|give}。</p>
 * <ul>
 *   <li>goal 写在 {@link #registerGoals()}：{@link ThrowEnderPearlAtVillagerGoal} 和 {@link HuntAttackGoal}；</li>
 *   <li>{@link #customServerAiStep(ServerLevel)} 负责把当前 goal 同步给客户端（F3 头顶标签）。</li>
 * </ul>
 * <p>僵尸没有 Brain，它的 AI 全在 goal 里；清空其他 goal 就只剩这一个行为。</p>
 *
 * <p>仍然保留原版僵尸的被动特性：白天会烧、泡水会变溺尸、被冻会变 Frostbite、被打会叫增援、
 * 击杀村民会转化 —— 这些不是 goal，是 {@code Zombie} 自带的钩子。要关掉的话单独覆写对应方法即可。</p>
 */
public class FieldZombie extends Zombie {

    /** 同步给客户端的"当前 goal"字符串；只用于 F3 头顶标签。 */
    private static final EntityDataAccessor<String> DATA_GOALS =
            SynchedEntityData.defineId(FieldZombie.class, EntityDataSerializers.STRING);

    /** 出生日志最多打几条，避免刷屏。 */
    private static int spawnLogs;

    /** 9 格物品栏；装备栏（主手/盔甲）是另一套，物品栏负责"备选物品"。 */
    private final SimpleContainer inventory = new SimpleContainer(9);

    /** 第一次 tick 时把 /summon NBT 放在主手的物品收进物品栏（默认生成时已经是空的）。 */
    private boolean inventoryInitialized;

    /** 上一次生成的 goal 文本，避免每 tick 都往 entityData 里写。 */
    private String lastGoalText = "";

    /** 是否正在执行铁傀儡战术（脱战或越傀儡）；珍珠投掷 goal 会读这个标记来暂停。 */
    private boolean golemTacticActive;

    /** 共享的珍珠冷却：常规投掷和战术投掷共用，避免同一 tick 扔两颗。 */
    private long nextPearlThrowTick;

    public FieldZombie(EntityType<? extends FieldZombie> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_GOALS, "");
    }

    public SimpleContainer getInventory() {
        return this.inventory;
    }

    public boolean hasItem(Item item) {
        return this.findItemSlot(item) >= 0;
    }

    public int findItemSlot(Item item) {
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            if (this.inventory.getItem(i).is(item)) {
                return i;
            }
        }
        return -1;
    }

    public int countItem(Item item) {
        int total = 0;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            ItemStack stack = this.inventory.getItem(i);
            if (stack.is(item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    /** 从物品栏取走指定数量，返回取出的副本；不够就取现有的。 */
    public ItemStack takeItem(Item item, int amount) {
        int slot = this.findItemSlot(item);
        if (slot < 0) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = this.inventory.getItem(slot);
        int taken = Math.min(amount, stack.getCount());
        ItemStack result = stack.copyWithCount(taken);
        stack.shrink(taken);
        if (stack.isEmpty()) {
            this.inventory.setItem(slot, ItemStack.EMPTY);
        }
        return result;
    }

    /** 第一次 tick：把 /summon 时放在主手的物品收进物品栏，保证 NBT 召唤也能用。 */
    private void initializeInventory() {
        if (this.inventoryInitialized) {
            return;
        }
        this.inventoryInitialized = true;
        if (!this.inventory.isEmpty()) {
            return;
        }
        ItemStack held = this.getMainHandItem();
        if (held.isEmpty()) {
            return;
        }
        ItemStack remainder = this.inventory.addItem(held.copy());
        this.setItemSlot(EquipmentSlot.MAINHAND, remainder);
    }

    /**
     * 从物品栏里自动挑一件"最适合拿在手上"的物品：攻击伤害最高的武器。
     * 珍珠不打仗，交给投掷 goal 从物品栏里取；武器才需要占主手，影响近战伤害。
     */
    private void updateHeldItem() {
        int bestSlot = -1;
        double bestScore = 0.0;
        for (int i = 0; i < this.inventory.getContainerSize(); i++) {
            double score = attackScore(this.inventory.getItem(i));
            if (score > bestScore) {
                bestScore = score;
                bestSlot = i;
            }
        }

        ItemStack held = this.getMainHandItem();
        if (bestSlot >= 0 && bestScore > attackScore(held)) {
            ItemStack best = this.inventory.getItem(bestSlot);
            this.inventory.setItem(bestSlot, held);
            this.setItemSlot(EquipmentSlot.MAINHAND, best);
        }
    }

    private static double attackScore(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0.0;
        }
        return stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY)
                .compute(Attributes.ATTACK_DAMAGE, 0.0, EquipmentSlot.MAINHAND);
    }

    /**
     * 新僵尸的行为都在这里注册。
     *
     * <p>优先级 0 是躲铁傀儡（MOVE+LOOK），1 是珍珠传送（不占任何 flag，不会打断近战），
     * 2 是近战（MOVE+LOOK）：铁傀儡靠得太近时先跑，安全后再继续猎村民。</p>
     */
    @Override
    protected void registerGoals() {
        // 30 秒内看不见也保持目标，给"砸墙爬上去"的珍珠尝试留时间
        this.targetSelector.addGoal(1,
                new NearestAttackableTargetGoal<>(this, Villager.class, true).setUnseenMemoryTicks(600));
        this.goalSelector.addGoal(0, new GolemTacticsGoal(this, 1.6));
        this.goalSelector.addGoal(1, new ThrowEnderPearlAtVillagerGoal(this, 1.5F));
        this.goalSelector.addGoal(2, new HuntAttackGoal(this, 2.0));
    }

    /**
     * 每 tick 在 goals 之后调用：初始化物品栏、自动选武器、同步 goal 文本给 F3 标签。
     */
    @Override
    protected void customServerAiStep(ServerLevel level) {
        this.initializeInventory();
        this.updateHeldItem();

        String goalText = this.buildGoalDebugText();
        if (!goalText.equals(this.lastGoalText)) {
            this.lastGoalText = goalText;
            this.getEntityData().set(DATA_GOALS, goalText);
        }
    }

    /** 客户端读这个字符串，在 F3 打开时画到僵尸头顶。 */
    public String getGoalDebugText() {
        return this.getEntityData().get(DATA_GOALS);
    }

    public boolean isGolemTacticActive() {
        return this.golemTacticActive;
    }

    public void setGolemTacticActive(boolean active) {
        this.golemTacticActive = active;
    }

    public boolean canThrowPearl(long gameTime) {
        return gameTime >= this.nextPearlThrowTick;
    }

    public void markPearlThrown(long gameTime, int cooldownTicks) {
        this.nextPearlThrowTick = gameTime + cooldownTicks;
    }

    private String buildGoalDebugText() {
        StringBuilder sb = new StringBuilder();
        appendRunningGoals(sb, this.goalSelector);

        LivingEntity target = this.getTarget();
        if (target != null) {
            if (!sb.isEmpty()) {
                sb.append(" → ");
            }
            sb.append(target.getType().getDescription().getString());
        } else {
            for (WrappedGoal wrapped : this.targetSelector.getAvailableGoals()) {
                if (wrapped.isRunning()) {
                    if (!sb.isEmpty()) {
                        sb.append(" → ");
                    }
                    sb.append('?');
                    break;
                }
            }
        }

        return sb.isEmpty() ? "idle" : sb.toString();
    }

    private static void appendRunningGoals(StringBuilder sb, GoalSelector selector) {
        for (WrappedGoal wrapped : selector.getAvailableGoals()) {
            if (!wrapped.isRunning()) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append(" | ");
            }
            sb.append(wrapped.getPriority()).append(' ').append(shortGoalName(wrapped.getGoal()));
        }
    }

    private static String shortGoalName(Goal goal) {
        String name = goal.getClass().getSimpleName();
        return switch (name) {
            case "GolemTacticsGoal" -> "Golem";
            case "ThrowEnderPearlAtVillagerGoal" -> "Pearl";
            case "HuntAttackGoal" -> "Melee";
            case "NearestAttackableTargetGoal" -> "Target";
            default -> name.endsWith("Goal") ? name.substring(0, name.length() - 4) : name;
        };
    }

    /**
     * 出生装备：原版装备收进 9 格物品栏，主手留空；珍珠也放进物品栏，
     * 之后由 {@link #updateHeldItem()} 自动决定主手拿什么。
     *
     * <p>原版 {@code /summon} 不带 NBT 时才会走 {@code finalizeSpawn} → 这里；
     * 带 NBT 的 {@code /summon} 会跳过 finalize，主手物品会在第一次 tick 由
     * {@link #initializeInventory()} 收进物品栏。</p>
     */
    @Override
    protected void populateDefaultEquipmentSlots(RandomSource random, DifficultyInstance difficulty) {
        super.populateDefaultEquipmentSlots(random, difficulty);

        // 原版可能给了铁剑/铁锹，先收进物品栏，让 updateHeldItem 去挑
        ItemStack held = this.getMainHandItem();
        if (!held.isEmpty()) {
            this.inventory.addItem(held.copy());
            this.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        }

        // 主手不再直接发珍珠，珍珠进物品栏，由投掷 goal 取用
        this.inventory.addItem(new ItemStack(Items.ENDER_PEARL, 4 + random.nextInt(5)));
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        ContainerHelper.saveAllItems(output, this.inventory.getItems(), true);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.inventory.getItems().clear();
        ContainerHelper.loadAllItems(input, this.inventory.getItems());
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean killedByPlayer) {
        super.dropCustomDeathLoot(level, source, killedByPlayer);
        Containers.dropContents(level, this, this.inventory);
        this.inventory.clearContent();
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
