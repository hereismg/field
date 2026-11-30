package com.mg.field.config;

import com.mg.field.FieldMod;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;

/**
 * 读取数据包里的 {@code data/field/params/params.json}。
 *
 * <p>由 {@link AddReloadListenerEvent} 注册，{@code /reload} 或开服时触发；
 * 文件缺失或字段缺失都会回落到默认值。</p>
 */
@Mod.EventBusSubscriber(modid = FieldMod.MODID)
public final class FieldParamsReload extends SimpleJsonResourceReloadListener<FieldParams.All> {

    private static final Identifier PARAMS_ID = Identifier.fromNamespaceAndPath(FieldMod.MODID, "params");
    private static final FieldParamsReload INSTANCE = new FieldParamsReload();

    private FieldParamsReload() {
        super(FieldParams.All.CODEC, FileToIdConverter.json("params"));
    }

    @SubscribeEvent
    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(INSTANCE);
    }

    @Override
    protected void apply(Map<Identifier, FieldParams.All> entries, ResourceManager resources,
                         ProfilerFiller profiler) {
        FieldParams.All all = entries.get(PARAMS_ID);
        if (all == null) {
            FieldParams.reset();
            FieldMod.LOGGER.warn("[field] 未找到 data/field/params/params.json，使用默认参数");
        } else {
            FieldParams.apply(all);
        }
        FieldMod.LOGGER.info(
                "[field] 参数已加载: gain={} drag={} radius={} | ball.maxSpeed={} ball.maxAccel={} ball.damage={} | wand.radius={} cost={} | lens.radius={} maxEach={}",
                FieldParams.field.gain(), FieldParams.field.drag(), FieldParams.field.radius(),
                FieldParams.ironBall.maxSpeed(), FieldParams.ironBall.maxAccel(), FieldParams.ironBall.baseDamage(),
                FieldParams.wand.radius(), FieldParams.wand.cost(),
                FieldParams.lens.radius(), FieldParams.lens.maxEach());
    }
}
