package com.mg.field.command;

import com.mg.field.FieldMod;
import com.mg.field.client.visual.BoxUnionVisuals;
import com.mg.field.client.visual.ClientUnionVisuals;
import com.mg.field.client.visual.UnionStyle;
import com.mg.field.compat.McBoxes;
import com.mg.field.core.geom.Box;
import com.mg.field.core.geom.BoxUnion;
import com.mg.field.core.geom.UnionSurface;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.SimpleGizmoCollector;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 纯客户端的调试命令：
 *
 * <ul>
 *   <li>{@code /fieldvis demo} —— 脚下生成示例并集的线框，显示 10 秒；</li>
 *   <li>{@code /fieldvis demo face} —— 同上，并高亮玩家朝向的那一面；</li>
 *   <li>{@code /fieldvis demo fill} —— 带半透明填充；</li>
 *   <li>{@code /fieldvis chase} —— 从原位平滑移动到 +3 格处；</li>
 *   <li>{@code /fieldvis block} —— 用 gizmo 路径把方块并集画成红色，作为对照；</li>
 *   <li>{@code /fieldvis trace} —— 开关坐标/视角追踪日志（每 5 帧一条）；</li>
 *   <li>{@code /fieldvis clear} —— 清除。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = FieldMod.MODID, value = Dist.CLIENT)
public final class FieldVisualCommands {

    private static final Object DEMO_SLOT = new Object();
    private static final int DEMO_TICKS = 200;

    /** /fieldvis block：用 gizmo 路径把同一个方块并集画成红色，作为对照。 */
    private static boolean blockOverlay;

    /** /fieldvis trace：每 5 帧把玩家坐标、视角、维度、并集规模写进日志。 */
    private static boolean traceEnabled;
    private static long traceFrame;

    private FieldVisualCommands() {
    }

    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("fieldvis")
                .then(Commands.literal("demo")
                        .executes(ctx -> runDemo(ctx, null, false))
                        .then(Commands.literal("face").executes(ctx -> {
                            Minecraft minecraft = Minecraft.getInstance();
                            return runDemo(ctx, minecraft.player == null ? null : minecraft.player.getDirection(), false);
                        }))
                        .then(Commands.literal("fill").executes(ctx -> runDemo(ctx, null, true))))
                .then(Commands.literal("chase").executes(FieldVisualCommands::runChase))
                .then(Commands.literal("block").executes(ctx -> {
                    blockOverlay = !blockOverlay;
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            "[field] 并集 gizmo 对照：" + (blockOverlay ? "开（红色）" : "关")), false);
                    return 1;
                }))
                .then(Commands.literal("trace").executes(ctx -> {
                    traceEnabled = !traceEnabled;
                    traceFrame = 0;
                    if (traceEnabled) {
                        logTrace();
                    }
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            "[field] 坐标/视角追踪：" + (traceEnabled ? "开（约 12 条/秒）" : "关")), false);
                    return 1;
                }))
                .then(Commands.literal("clear").executes(ctx -> {
                    BoxUnionVisuals.clear();
                    ctx.getSource().sendSuccess(() -> Component.literal("[field] 已清除并集可视化"), false);
                    return 1;
                })));
    }

    private static int runDemo(CommandContext<CommandSourceStack> ctx, Direction highlight, boolean fill) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return 0;
        }
        BoxUnion union = demoUnion(minecraft);
        UnionStyle style = fill
                ? UnionStyle.DEFAULT.withFaceAlphaScale(0.28f)
                : UnionStyle.DEFAULT;
        if (highlight != null) {
            style = style.withHighlight(highlight);
        }
        BoxUnionVisuals.show(DEMO_SLOT, union, style, DEMO_TICKS);

        FieldMod.LOGGER.info("[field] BoxUnion demo：{} 个盒，{} 秒，fill={}，highlight={}",
                union.size(), DEMO_TICKS / 20, fill, highlight);
        ctx.getSource().sendSuccess(() -> Component.literal(
                "[field] 并集可视化：3 个盒，显示 " + (DEMO_TICKS / 20) + " 秒"
                        + (fill ? "，带填充" : "，线框")
                        + (highlight == null ? "" : "，高亮 " + highlight)), false);
        return 1;
    }

    private static int runChase(CommandContext<CommandSourceStack> ctx) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return 0;
        }
        BoxUnion start = demoUnion(minecraft);
        BoxUnion target = new BoxUnion();
        for (Box box : start.rawBoxes()) {
            target.add(box.move(3, 0, 0));
        }

        BoxUnionVisuals.show(DEMO_SLOT, start, UnionStyle.DEFAULT, DEMO_TICKS);
        BoxUnionVisuals.chase(DEMO_SLOT, target, UnionStyle.DEFAULT, DEMO_TICKS);

        FieldMod.LOGGER.info("[field] BoxUnion chase：{} 个盒，向 +X 移动 3 格", start.size());
        ctx.getSource().sendSuccess(() -> Component.literal("[field] 并集跟随：向 +X 移动 3 格"), false);
        return 1;
    }

    /** 对照用：用 gizmo（不经过 BE 提取）把方块并集的棱画成红色。 */
    @SubscribeEvent
    public static void onRenderTickPost(TickEvent.RenderTickEvent.Post event) {
        if (!blockOverlay) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        Level level = minecraft.level;
        if (level == null) {
            return;
        }
        UnionSurface surface = ClientUnionVisuals.surface(level);
        if (surface.edges().isEmpty()) {
            return;
        }
        SimpleGizmoCollector collector = new SimpleGizmoCollector();
        try (var ignored = Gizmos.withCollector(collector)) {
            for (UnionSurface.Edge edge : surface.edges()) {
                Box prism = edge.prism(1.0 / 32.0).expand(1.0 / 128.0);
                Gizmos.cuboid(McBoxes.aabb(prism), GizmoStyle.fill(0xFFFF5555));
            }
        }
        minecraft.levelRenderer.addMainThreadGizmos(collector.drainGizmos());
    }

    /** 追踪日志：坐标、视角、维度、并集规模，每 5 帧一条。 */
    @SubscribeEvent
    public static void onTraceRenderTick(TickEvent.RenderTickEvent.Pre event) {
        if (!traceEnabled || ++traceFrame % 5 != 0) {
            return;
        }
        logTrace();
    }

    private static void logTrace() {
        Minecraft minecraft = Minecraft.getInstance();
        Level level = minecraft.level;
        LocalPlayer player = minecraft.player;
        if (level == null || player == null) {
            return;
        }
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1.0f);
        Vec3 camera = minecraft.gameRenderer.mainCamera().position();
        FieldMod.LOGGER.info(
                "[field][trace] dim={} pos=({}, {}, {}) eye=({}, {}, {}) yaw={} pitch={} look=({}, {}, {}) "
                        + "camera=({}, {}, {}) regions={} edges={}",
                level.dimension().identifier(),
                player.getX(), player.getY(), player.getZ(),
                eye.x, eye.y, eye.z,
                player.getYRot(), player.getXRot(),
                look.x, look.y, look.z,
                camera.x, camera.y, camera.z,
                ClientUnionVisuals.regionCount(level),
                ClientUnionVisuals.surface(level).edges().size());
    }

    /** 在玩家脚下摆一个带重叠、贴面、悬空的结构，方便看表面提取效果。 */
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
