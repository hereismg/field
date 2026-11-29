package com.mg.field.item;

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

    /** 3×3×3 的半径。 */
    private static final int AREA_RADIUS = 1;
    /** 每格消耗的点数。 */
    private static final int COST_PER_BLOCK = 1;
    /** 至少拉弓多少 tick 才算施法。 */
    private static final int MIN_CHARGE = 5;

    public ManaWandItem(Properties properties) {
        super(properties);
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
        if (!ManaField.consumeArea(server, center, AREA_RADIUS, COST_PER_BLOCK)) {
            if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                serverPlayer.sendSystemMessage(
                        Component.literal("周围魔力不足").withStyle(ChatFormatting.RED), true);
            }
            server.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.PLAYERS, 1.0f, 0.5f);
            return false;
        }

        // 成功：粒子 + 音效
        server.sendParticles(ParticleTypes.END_ROD,
                player.getX(), player.getY() + 1.0, player.getZ(),
                24, 1.2, 1.2, 1.2, 0.02);
        server.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 1.2f);
        return true;
    }
}
