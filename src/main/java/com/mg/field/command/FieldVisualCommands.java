package com.mg.field.command;

import com.mg.field.FieldMod;
import com.mg.field.client.visual.BoxUnionVisuals;
import com.mg.field.core.geom.Box;
import com.mg.field.core.geom.BoxUnion;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 纯客户端的调试命令：{@code /fieldvis demo} 在脚下摆一个示例并集并显示 10 秒。
 *
 * <p>用 {@code fieldvis} 而不是 {@code field union}，避免和服务端的 {@code /field}
 * 命令树相互覆盖。</p>
 */
@Mod.EventBusSubscriber(modid = FieldMod.MODID, value = Dist.CLIENT)
public final class FieldVisualCommands {

    private static final Object DEMO_SLOT = new Object();
    private static final int DEMO_COLOR = 0xFF66CCFF;
    private static final int DEMO_TICKS = 200;

    private FieldVisualCommands() {
    }

    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("fieldvis")
                .then(Commands.literal("demo").executes(ctx -> {
                    Minecraft minecraft = Minecraft.getInstance();
                    if (minecraft.player == null) {
                        return 0;
                    }
                    BoxUnion union = demoUnion(minecraft);
                    BoxUnionVisuals.show(DEMO_SLOT, union, DEMO_COLOR, DEMO_TICKS);
                    FieldMod.LOGGER.info("[field] BoxUnion demo：{} 个盒，{} 秒",
                            union.size(), DEMO_TICKS / 20);
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            "[field] 并集可视化：3 个盒，显示 " + (DEMO_TICKS / 20) + " 秒"), false);
                    return 1;
                }))
                .then(Commands.literal("clear").executes(ctx -> {
                    BoxUnionVisuals.clear();
                    ctx.getSource().sendSuccess(() -> Component.literal("[field] 已清除并集可视化"), false);
                    return 1;
                })));
    }

    /** 在玩家脚下摆一个带重叠、贴面、悬空的结构，方便看棱柱观感。 */
    private static BoxUnion demoUnion(Minecraft minecraft) {
        double x = Math.floor(minecraft.player.getX());
        double y = Math.floor(minecraft.player.getY());
        double z = Math.floor(minecraft.player.getZ());
        return new BoxUnion()
                .add(Box.of(x, y, z, x + 2, y + 1, z + 2))
                .add(Box.of(x, y + 1, z, x + 1, y + 3, z + 1))
                .add(Box.of(x + 2, y, z + 1, x + 4, y + 2, z + 2));
    }
}
