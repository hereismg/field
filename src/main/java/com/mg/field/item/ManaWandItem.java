package com.mg.field.item;

import com.mg.field.config.FieldParams;
import com.mg.field.mana.ManaField;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 魔杖：表现形式完全沿用弓（拉弓、蓄力、松手），但松手时消耗玩家周围 3×3×3 的魔力。
 *
 * <p>规则：区域内每个方块至少要有 1 点魔力，否则整次施法失败、不消耗。</p>
 */
public class ManaWandItem extends BowItem {

    /** 至少拉弓多少 tick 才算施法。 */
    private static final int MIN_CHARGE = 5;

    public ManaWandItem(Properties properties) {
        super(properties);
    }

    /**
     * 原版弓在 {@code use} 时会检查箭袋，没有箭就拒绝拉弓。
     * 魔杖不需要弹药，所以这里直接开始使用。
     */
    @Override
    public net.minecraft.world.InteractionResult use(Level level, net.minecraft.world.entity.player.Player player,
                                                      net.minecraft.world.InteractionHand hand) {
        player.startUsingItem(hand);
        return net.minecraft.world.InteractionResult.CONSUME;
    }

    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity user, int timeLeft) {
        if (!(user instanceof Player player)) {
            return false;
        }
        if (!(level instanceof ServerLevel server)) {
            return true;
        }
        int charge = this.getUseDuration(stack, user) - timeLeft;
        if (charge < MIN_CHARGE) {
            return false;
        }

        BlockPos center = player.blockPosition();
        int areaRadius = FieldParams.wand.radius();
        if (!ManaField.consumeArea(server, center, areaRadius, FieldParams.wand.cost())) {
            int total = ManaField.total(server, center, areaRadius);
            com.mg.field.FieldMod.LOGGER.info("[field] 魔杖失败: 区域魔力总和={}（需要 >0）", total);
            if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                serverPlayer.sendSystemMessage(
                        Component.literal("周围魔力不足").withStyle(ChatFormatting.RED), true);
            }
            server.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.PLAYERS, 1.0f, 0.5f);
            return false;
        }

        // 在玩家面前生成光球
        net.minecraft.world.phys.Vec3 look = player.getLookAngle();
        net.minecraft.world.phys.Vec3 spawn = player.getEyePosition().add(look.scale(1.2));
        com.mg.field.entity.ManaOrb orb = new com.mg.field.entity.ManaOrb(level, player);
        orb.setPos(spawn.x, spawn.y, spawn.z);
        orb.shoot(look.x, look.y, look.z, (float) FieldParams.orb.speed(), 0.0f);
        server.addFreshEntity(orb);

        int after = ManaField.total(server, center, areaRadius);
        com.mg.field.FieldMod.LOGGER.info("[field] 魔杖施法成功: 剩余区域魔力总和={}", after);

        // 成功：粒子 + 音效
        server.sendParticles(ParticleTypes.END_ROD,
                player.getX(), player.getY() + 1.0, player.getZ(),
                24, 1.2, 1.2, 1.2, 0.02);
        server.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 1.2f);
        return true;
    }
}
