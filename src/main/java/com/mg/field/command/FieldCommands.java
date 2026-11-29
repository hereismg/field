package com.mg.field.command;

import com.mg.field.FieldMod;
import com.mg.field.core.Vec3f;
import com.mg.field.world.FieldSampler;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * {@code /field} 调试命令。M0 只有 help 和 info 两个，info 目前恒为 0。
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
                                    () -> Component.literal("[field] 可用子命令：info（采样子系统 M1 才实现）"),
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
                                            "[field] pos=(%.2f, %.2f, %.2f)  A=(%.3f, %.3f)  B=%.3f",
                                            x, y, z, a.x(), a.y(), b)),
                                    false);
                            return 1;
                        }))
        );
    }
}
