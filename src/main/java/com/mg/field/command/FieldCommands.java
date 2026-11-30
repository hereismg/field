package com.mg.field.command;

import com.mg.field.FieldMod;
import com.mg.field.core.Vec3f;
import com.mg.field.config.FieldParams;
import com.mg.field.mana.ManaField;
import com.mg.field.mana.ManaNoise;
import com.mg.field.world.FieldSampler;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
                                    () -> Component.literal("[field] 子命令：info / mana <pos>"),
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
}
