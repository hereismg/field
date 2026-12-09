package com.mg.field.command;

import com.mg.field.FieldMod;
import com.mg.field.core.Vec3f;
import com.mg.field.config.FieldParams;
import com.mg.field.entity.FieldZombie;
import com.mg.field.mana.ManaField;
import com.mg.field.mana.ManaNoise;
import com.mg.field.world.FieldSampler;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * {@code /field} 调试命令：场采样与魔力场读数。
 */
@Mod.EventBusSubscriber(modid = FieldMod.MODID)
public final class FieldCommands {

    private FieldCommands() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(
                Commands.literal("field")
                        .executes(ctx -> {
                            ctx.getSource().sendSuccess(
                                    () -> Component.literal("[field] 子命令：info / mana <pos> / zombie inventory|give <zombie>"),
                                    false);
                            return 1;
                        })
                        .then(Commands.literal("info").executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            double x = player.getX();
                            double y = player.getY();
                            double z = player.getZ();
                            Vec3f a = FieldSampler.vectorAt(player.level(), x, y, z);
                            float b = FieldSampler.scalarAt(player.level(), x, y, z);
                            ctx.getSource().sendSuccess(
                                    () -> Component.literal(String.format(
                                            "[field] pos=(%.2f, %.2f, %.2f)  A=(%.3f, %.3f, %.3f)  B=%.3f",
                                            x, y, z, a.x(), a.y(), a.z(), b)),
                                    false);
                            return 1;
                        }))
                        .then(Commands.literal("params").executes(ctx -> {
                            ctx.getSource().sendSuccess(() -> Component.literal(String.format(
                                    "[field] 参数: gain=%.3f drag=%.2f radius=%d | 铁球 speed=%.1f accel=%.2f dmg=%d x%.1f | 魔杖 r=%d cost=%d | 透镜 r=%d max=%d",
                                    FieldParams.field.gain(), FieldParams.field.drag(), FieldParams.field.radius(),
                                    FieldParams.ironBall.maxSpeed(), FieldParams.ironBall.maxAccel(),
                                    FieldParams.ironBall.baseDamage(), FieldParams.ironBall.impactMultiplier(),
                                    FieldParams.wand.radius(), FieldParams.wand.cost(),
                                    FieldParams.lens.radius(), FieldParams.lens.maxEach())), false);
                            return 1;
                        }))
                        .then(Commands.literal("mana")
                                .executes(ctx -> {
                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                    return reportMana(ctx.getSource(), player.blockPosition());
                                })
                                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                        .executes(ctx -> reportMana(ctx.getSource(),
                                                BlockPosArgument.getBlockPos(ctx, "pos")))))
                        .then(Commands.literal("zombie")
                                .then(Commands.literal("inventory")
                                        .then(Commands.argument("zombie", EntityArgument.entity())
                                                .executes(ctx -> reportZombieInventory(ctx.getSource(),
                                                        EntityArgument.getEntity(ctx, "zombie")))))
                                .then(Commands.literal("give")
                                        .then(Commands.argument("zombie", EntityArgument.entity())
                                                .executes(ctx -> giveHeldItem(ctx.getSource(),
                                                        EntityArgument.getEntity(ctx, "zombie"))))))
        );
    }

    private static int reportMana(CommandSourceStack source, BlockPos pos) {
        ServerLevel level = source.getLevel();
        int base = ManaNoise.base(level.getSeed(), pos.getX(), pos.getY(), pos.getZ());
        int value = ManaField.get(level, pos);
        int delta = value - base;
        source.sendSuccess(
                () -> Component.literal(String.format(
                        "[field] 魔力 @ (%d, %d, %d) = %d   (基础 %d, 差量 %+d)",
                        pos.getX(), pos.getY(), pos.getZ(), value, base, delta)),
                false);
        return 1;
    }

    private static int reportZombieInventory(CommandSourceStack source, Entity entity) {
        if (!(entity instanceof FieldZombie zombie)) {
            source.sendFailure(Component.literal("[field] 目标不是 field_zombie"));
            return 0;
        }

        source.sendSuccess(() -> Component.literal(String.format(
                "[field] %s @ %s | 主手: %s",
                entity.getName().getString(), entity.blockPosition(), describe(zombie.getMainHandItem()))), false);

        for (int i = 0; i < zombie.getInventory().getContainerSize(); i++) {
            int slot = i;
            ItemStack stack = zombie.getInventory().getItem(i);
            source.sendSuccess(() -> Component.literal(String.format("  [%d] %s", slot, describe(stack))), false);
        }
        return 1;
    }

    private static int giveHeldItem(CommandSourceStack source, Entity entity) {
        if (!(entity instanceof FieldZombie zombie)) {
            source.sendFailure(Component.literal("[field] 目标不是 field_zombie"));
            return 0;
        }
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("[field] 这个命令需要玩家执行"));
            return 0;
        }

        ItemStack held = player.getMainHandItem();
        if (held.isEmpty()) {
            source.sendFailure(Component.literal("[field] 你主手没有物品"));
            return 0;
        }

        String itemName = held.getHoverName().getString();
        ItemStack toInsert = held.copy();
        ItemStack remainder = zombie.getInventory().addItem(toInsert);
        int inserted = held.getCount() - remainder.getCount();
        if (inserted <= 0) {
            source.sendFailure(Component.literal("[field] " + entity.getName().getString() + " 的物品栏满了"));
            return 0;
        }

        held.shrink(inserted);
        player.setItemInHand(InteractionHand.MAIN_HAND, held.isEmpty() ? ItemStack.EMPTY : held);
        source.sendSuccess(() -> Component.literal(String.format(
                "[field] 已把 %d 个 %s 放进 %s 的物品栏",
                inserted, itemName, entity.getName().getString())), false);
        return inserted;
    }

    private static String describe(ItemStack stack) {
        if (stack.isEmpty()) {
            return "--";
        }
        return stack.getCount() + "x " + stack.getHoverName().getString()
                + " (" + BuiltInRegistries.ITEM.getKey(stack.getItem()) + ")";
    }
}
